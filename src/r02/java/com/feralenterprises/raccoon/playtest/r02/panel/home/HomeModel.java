package com.feralenterprises.raccoon.playtest.r02.panel.home;

import com.feralenterprises.raccoon.playtest.r02.fixture.ActivityObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ArchiveRecord;
import com.feralenterprises.raccoon.playtest.r02.fixture.CaptureState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.ui.shell.RouteRequest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Home's evidence-to-copy rules, one immutable value per snapshot. Mirrors the frozen R02 {@code home()} behaviour
 * exactly, and every value is conditioned on its own evidence: official KC (never archived trip kills, C-04/C-10), a
 * current bank observation (C-05), saved versus current-login activity (C-08/C-09) and partial quest coverage (C-06).
 * Nothing here is inferred from another account or another scope.
 */
final class HomeModel {
	static final String SAVED_REPLAY = "Saved session replay", CURRENT = "Current activity", SAVED = "Saved session";
	private static final Set<ActivityObservation.Mode> LIVE = EnumSet.of(ActivityObservation.Mode.IDLE,
		ActivityObservation.Mode.BANKING, ActivityObservation.Mode.TRAVEL, ActivityObservation.Mode.PAUSED);

	/** A Recent Activity row and its typed destination. */
	static final class Recent {
		/** {@code recordId}: the saved record this row shows (replay or archive), for its frozen icon; null for live rows. */
		final String title, subtitle, end, encounterKey, activityKey, recordId;
		final RouteId route;
		final RouteRequest.Param param;
		final String payload;

		Recent(String title, String subtitle, String end, String encounterKey, String activityKey, String recordId,
			RouteId route, RouteRequest.Param param, String payload) {
			this.title = title;
			this.subtitle = subtitle;
			this.end = end;
			this.encounterKey = encounterKey;
			this.activityKey = activityKey;
			this.recordId = recordId;
			this.route = route;
			this.param = param;
			this.payload = payload;
		}
	}

	final String goalTitle, goalValue, goalRemaining, reason, primaryLabel;
	/** Official KC, or null when no verified kill-log observation exists for this scope. */
	final Integer kc;
	final int target;
	final RouteId primaryRoute;
	final String encounterKey;
	final String tuna;
	final List<Recent> recent;
	final String totalLevel, combatLevel, questProgress;
	/** The approved skill milestones on Home ("Cooking 70", "Construction 50"). */
	static final int COOKING_TARGET = 70, CONSTRUCTION_TARGET = 50;
	/**
	 * Which suggestions this scope may show. A live account sees a skill milestone only while its verified level is
	 * below the target (never an already completed one, never without evidence) and the Next Opportunity only with a
	 * verified kill count below the goal; the demo keeps the approved fixture rows. Recomputed on every reading.
	 */
	final boolean showNext, showCooking, showConstruction;
	final String constructionValue, otherNote, nextNote;

	private HomeModel(FixtureSnapshot s, Registry r, HomeInputs in, com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed.View view) {
		boolean signedIn = s.scope().signedIn();
		encounterKey = in.milestoneEncounter;
		target = in.milestoneTarget;
		String encounter = r.encounter(encounterKey).map(e -> e.name()).orElse(titleCase(encounterKey));
		goalTitle = encounter + (s.scope().live() ? " KC milestone" : " KC goal");
		kc = signedIn && target > 0 ? verifiedCount(s.officialKc(encounterKey)) : null;
		goalValue = kc == null ? "Kill count unavailable" : kc >= target ? fmt(kc) + " kills"
			: fmt(kc) + " / " + target + " kills";
		goalRemaining = kc == null ? "Waiting for a kill-log observation"
			: kc >= target ? "Goal complete" : (target - kc) + " kills remaining";
		reason = "Reference target based on the observed " + encounter + " kill count.";
		primaryRoute = kc == null || kc >= target ? RouteId.CHRONICLE : RouteId.OUTFIT;
		primaryLabel = primaryRoute == RouteId.OUTFIT ? "Prepare loadout ›" : "View boss record ›";
		tuna = signedIn ? tuna(s.container(Container.BANK), in) : "Raw tuna availability unknown";
		recent = signedIn ? Collections.unmodifiableList(recent(s, r, view)) : Collections.emptyList();
		// Only from a complete verified skill observation of this scope (the live reading); demo fixtures carry none.
		boolean live = s.scope().live();
		Integer total = live ? totalLevel(s) : null, combat = live ? combatLevel(s) : null;
		totalLevel = total == null ? "Unavailable" : fmt(total);
		combatLevel = combat == null ? "Unavailable" : String.valueOf(combat);
		questProgress = signedIn && observedQuestCoverage(s.capture("quests")) ? "Partial" : "Unknown";
		Integer cooking = live ? level(s, "cooking") : null, construction = live ? level(s, "construction") : null;
		showNext = signedIn && target > 0 && (!live || kc != null && kc < target);
		showCooking = signedIn && (!live || cooking != null && cooking < COOKING_TARGET);
		showConstruction = signedIn && (!live || construction != null && construction < CONSTRUCTION_TARGET);
		constructionValue = live && construction != null ? "Level " + construction + " · " + (CONSTRUCTION_TARGET - construction) + " to go" : "XP remaining unavailable";
		otherNote = !live || showCooking || showConstruction ? null
			: cooking == null || construction == null ? "Suggestions appear once your levels are observed."
			: "No outstanding milestones from your verified levels.";
		nextNote = showNext ? null : kc != null ? encounter + " milestone complete · " + fmt(kc) + " kills (target " + target + ")."
			: "No kill count has been verified for this milestone.";
	}

	static HomeModel of(FixtureSnapshot s, Registry r, HomeInputs in) { return of(s, r, in, null); }

	/** Every skill of the account: the pinned client's exact set (RuneLite 1.13.8, 24 including Sailing). */
	static final String[] SKILLS = com.feralenterprises.raccoon.playtest.r02.fixture.AccountSkills.ALL.toArray(new String[0]);

	private static Integer level(FixtureSnapshot s, String skill) {
		Evidence<Integer> e = s.skill(skill).level();
		return e.status() == EvidenceStatus.VERIFIED && e.value() != null && e.value() >= 1 ? e.value() : null;
	}

	/** Sum of the verified real levels; null unless the skills capture is complete and every skill of the set is verified. */
	static Integer totalLevel(FixtureSnapshot s) {
		Evidence<CaptureState> cap = s.capture("skills");
		if (cap.status() != EvidenceStatus.VERIFIED || cap.value() != CaptureState.VERIFIED) return null;
		int sum = 0, n = 0;
		for (String k : SKILLS) {
			Integer l = level(s, k);
			if (l != null) { sum += l; n++; }
		}
		// No partial totals: one missing skill (Sailing or any other) leaves the total unavailable.
		return n == SKILLS.length ? sum : null;
	}

	/** The OSRS combat level from verified real levels; null when any of the seven is not verified. */
	static Integer combatLevel(FixtureSnapshot s) {
		Integer at = level(s, "attack"), st = level(s, "strength"), de = level(s, "defence"), hp = level(s, "hitpoints"),
			ra = level(s, "ranged"), ma = level(s, "magic"), pr = level(s, "prayer");
		if (at == null || st == null || de == null || hp == null || ra == null || ma == null || pr == null) return null;
		double base = 0.25 * (de + hp + Math.floor(pr / 2.0));
		double melee = 0.325 * (at + st), range = 0.325 * Math.floor(ra * 1.5), mage = 0.325 * Math.floor(ma * 1.5);
		return (int) Math.floor(base + Math.max(melee, Math.max(range, mage)));
	}

	double fraction() { return kc == null ? 0 : Math.min(1.0, kc / (double) target); }

	/** Official KC only when verified for this scope; stale, unknown and unavailable are never shown as a count. */
	static Integer verifiedCount(Evidence<Integer> e) {
		return (e.status() == EvidenceStatus.VERIFIED || e.status() == EvidenceStatus.VERIFIED_ZERO)
			&& e.value() != null && e.value() >= 0 ? e.value() : null;
	}

	/** Frozen raw-tuna wording; "fewer than" only from a current bank observation (absent counts as verified zero). */
	static String tuna(ContainerObservation bank, HomeInputs in) {
		String unknown = "Raw tuna availability unknown";
		if (bank == null || bank.state() == ContainerState.UNAVAILABLE) return unknown;
		Evidence<Long> q = bank.quantity(in.tunaItem);
		// a complete current observation without the item is a verified zero (C-05); anything else without a value is unknown
		boolean verifiedAbsent = q.status() == EvidenceStatus.VERIFIED_ABSENT && bank.state() == ContainerState.CURRENT;
		if (!q.hasValue() && !verifiedAbsent) return unknown;
		if (bank.state() == ContainerState.HISTORICAL) return "Raw tuna · only a saved observation";
		boolean enough = !verifiedAbsent && q.value() >= in.tunaRequired;
		if (enough) return "Cook " + in.tunaRequired + " tuna · " + fmt(in.tunaXpTotal) + " XP";
		return bank.state() == ContainerState.CURRENT ? "Verified bank has fewer than " + in.tunaRequired + " raw tuna" : unknown;
	}

	private static boolean observedQuestCoverage(Evidence<CaptureState> e) {
		return e.status() == EvidenceStatus.VERIFIED && (e.value() == CaptureState.VERIFIED || e.value() == CaptureState.PARTIAL);
	}

	static HomeModel of(FixtureSnapshot s, Registry r, HomeInputs in,
			com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed.View view) {
		return new HomeModel(s, r, in, view);
	}

	private static List<Recent> recent(FixtureSnapshot s, Registry r,
			com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed.View view) {
		List<Recent> rows = new ArrayList<>();
		ActivityObservation a = s.activity();
		String replayId = null;
		if (s.scope().live() && a.mode() != ActivityObservation.Mode.REPLAY && view != null
				&& view.account.equals(s.scope().account()) && !view.activityId.isEmpty() && !view.title.isBlank()) {
			rows.add(new Recent(view.title, view.active ? CURRENT : "Last activity",
				view.attributedXp == null ? "— XP" : fmt(view.attributedXp) + " XP",
				null, view.activityId, null, RouteId.ACTIVITY, null, null));
		} else if (a.mode() == ActivityObservation.Mode.REPLAY || (!s.scope().live() && LIVE.contains(a.mode()))) {
			boolean replay = a.mode() == ActivityObservation.Mode.REPLAY;
			ArchiveRecord rec = replay && a.replayRecordId() != null ? s.record(a.replayRecordId()).orElse(null) : null;
			replayId = replay ? a.replayRecordId() : null;
			String key = rec != null && rec.encounterKey() != null ? rec.encounterKey() : a.activityKey();
			// a current-login row carries no XP here: the fixture has no live XP observation (C-09)
			String xp = rec != null ? xp(rec.xp()) : "—";
			rows.add(new Recent(name(r, key), replay ? SAVED_REPLAY : CURRENT, xp + " XP",
				rec != null ? rec.encounterKey() : null, a.activityKey(), rec != null ? rec.id() : null, RouteId.ACTIVITY, null, null));
		}
		Evidence<Boolean> available = s.archiveAvailable();
		if (available.hasValue() && Boolean.TRUE.equals(available.value())) {
			int added = 0;
			for (ArchiveRecord rec : s.archive()) {
				if (rec.id().equals(replayId)) continue;
				if (added++ == 2) break;
				String key = rec.encounterKey() != null ? rec.encounterKey() : rec.activityKey();
				String title = key == null || s.scope().live() && rec.encounterKey() == null ? rec.title() : name(r, key);
				long rewardItems = "prison_of_raeun".equals(key) ? rec.loot().values().stream().mapToLong(Long::longValue).sum() : 0;
				String subtitle = rewardItems > 0 ? SAVED + " · " + fmt(rewardItems) + " loot" : SAVED;
				rows.add(new Recent(title, subtitle, xp(rec.xp()) + " XP", rec.encounterKey(), rec.activityKey(), rec.id(),
					RouteId.FILES, RouteRequest.Param.SESSION, rec.id()));
			}
		}
		return rows;
	}

	private static String xp(Evidence<Long> e) { return e.hasValue() ? fmt(e.value()) : "—"; }

	static String name(Registry r, String key) {
		if (key == null) return "Activity";
		return r.encounter(key).map(e -> e.name()).orElse(titleCase(key));
	}

	static String titleCase(String key) {
		StringBuilder b = new StringBuilder();
		for (String w : key.split("[-_ ]+")) {
			if (w.isEmpty()) continue;
			if (b.length() > 0) b.append(' ');
			b.append(w.substring(0, 1).toUpperCase(Locale.ROOT)).append(w.substring(1));
		}
		return b.toString();
	}

	static String fmt(long n) { return String.format(Locale.US, "%,d", n); }
}
