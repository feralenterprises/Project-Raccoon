package com.feralenterprises.raccoon.playtest.r02.panel.bounties;

import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.QuestState;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor;

/**
 * The live board uses the same preparation result as Outfitter, never an archived example weapon. The isolated
 * review retains its frozen fixture behavior. An incomplete verified access gate always wins over a plan.
 */
final class BountiesModel {
	enum Readiness {
		READY("Ready"), FIT("Good fit"), EXPERIENCED("Previously cleared"), PREPARE("Trip prep"), BELOW("Gear gap"), TASK("Slayer task required"), SETUP("Setup found"), REACH("Within reach"), NOT_READY("Needs preparation"), LOCKED("Locked"), UNKNOWN("Unverified"), OUTGROWN("Past this stage"), PENDING("Checking setups"), UNSUPPORTED("Not evaluated yet");

		final String label;

		Readiness(String label) { this.label = label; }
	}

	/** Frozen section order. */
	static final Readiness[] SECTIONS = {Readiness.READY, Readiness.REACH, Readiness.NOT_READY, Readiness.LOCKED, Readiness.UNKNOWN, Readiness.OUTGROWN};

	static final class Result {
		final BountiesData.Entry entry;
		final Readiness readiness;
		final String reason;

		Result(BountiesData.Entry entry, Readiness readiness, String reason) {
			this.entry = entry;
			this.readiness = readiness;
			this.reason = reason;
		}
	}

	final String accountLine;
	final List<Result> results = new ArrayList<>();

	private BountiesModel(FixtureSnapshot s, BountiesData data, Map<String, CombatAdvisor.Plan> plans) {
		accountLine = !s.scope().signedIn() ? "Account unavailable" : s.scope().live() ? "Live account" : "Account " + s.scope().account() + " · Offline";
		for (BountiesData.Entry e : s.scope().live() ? data.live : data.entries) results.add(status(s, data, e, plans.get(e.key)));
	}

	static BountiesModel of(FixtureSnapshot s, BountiesData data) { return of(s, data, Map.of()); }

	static BountiesModel of(FixtureSnapshot s, BountiesData data, Map<String, CombatAdvisor.Plan> plans) {
		return new BountiesModel(s, data, plans);
	}

    static boolean ultimate(FixtureSnapshot snapshot) {
        var mode = snapshot.accountType();
        return mode.status() == EvidenceStatus.VERIFIED && mode.value() == FixtureSnapshot.AccountType.ULTIMATE;
    }

    static boolean membersOnlyOnFreeWorld(FixtureSnapshot snapshot, BountiesData.Entry entry) {
        var membership = snapshot.membersWorld();
        return membership.status() == EvidenceStatus.VERIFIED && !membership.value()
            && !gg.feral.burrow.core.BossRegistry.freeToPlay(entry.name);
    }

	private static Result status(FixtureSnapshot s, BountiesData data, BountiesData.Entry e, CombatAdvisor.Plan plan) {
		if (!s.scope().signedIn()) return new Result(e, Readiness.UNKNOWN, "Account evidence unavailable.");
        if (s.scope().live() && membersOnlyOnFreeWorld(s, e))
            return new Result(e, Readiness.LOCKED, "Requires a members world.");
        if (e.gate != null) {
			Evidence<QuestState> q = s.quest(e.gate);
			boolean verified = q.status() == EvidenceStatus.VERIFIED && q.value() != null;
			if (s.scope().live() && verified && "Regicide".equals(e.gate) && q.value() == QuestState.IN_PROGRESS)
				return new Result(e, Readiness.UNKNOWN, "Verify Port Tyras access and boarding permission.");
			if (verified && q.value() != QuestState.COMPLETE) return new Result(e, Readiness.LOCKED, e.gate + " is incomplete.");
			if (!verified) return new Result(e, Readiness.UNKNOWN, e.gate + " completion is unverified.");
		}
		if (s.scope().live()) {
            if (ultimate(s)) return new Result(e, Readiness.UNKNOWN, "Ultimate Ironman · Bank-based readiness is unavailable.");
            ContainerState state = s.container(Container.BANK).state();
			if (state == ContainerState.UNAVAILABLE || state == ContainerState.INCOMPLETE)
				return new Result(e, Readiness.UNKNOWN, "Open your bank for a full gear and supply scan.");
			return liveStatus(e, plan);
		}
		ContainerObservation bank = s.container(Container.BANK);
		if (bank == null || bank.state() != ContainerState.CURRENT)
			return new Result(e, Readiness.UNKNOWN, "A current bank observation is required to check gear readiness.");
		if (e.exampleWeapon == null) return new Result(e, Readiness.UNKNOWN, "No archived loadout is available for this encounter.");
		EvidenceStatus held = bank.quantity(e.exampleWeapon).status();
		if (held == EvidenceStatus.VERIFIED_ABSENT || held == EvidenceStatus.VERIFIED_ZERO)
			return new Result(e, Readiness.REACH, data.itemName(e.exampleWeapon) + " is absent from the observed bank. Equipped and carried items are unknown.");
		return new Result(e, Readiness.UNKNOWN, "Account equipment, access or supply requirements are incomplete.");
	}


	static Result liveStatus(BountiesData.Entry e, CombatAdvisor.Plan plan) {
		if (plan == null)
			return new Result(e, Readiness.UNKNOWN, "Waiting for Best in Bank.");
		if (isReady(plan))
			return new Result(e, Readiness.READY, "Outfitter verified this setup: " + plan.method + ".");
		// Owner live audit 2026-12-12: a provisional recommendation is not Ready here or in Outfitter's badge; it says
		// what remains instead of only echoing the headline.
		// Saved objective descriptions are informational. They do not ask the player to verify anything.
		List<String> checks = plan.checks.stream().filter(c -> !c.startsWith("Balanced: ") && !c.startsWith("Defensive: "))
			.collect(java.util.stream.Collectors.toList());
		if (provisionalReady(plan))
			return new Result(e, Readiness.SETUP, "Outfitter recommends " + plan.method + ", provisionally"
				+ (checks.isEmpty() ? "." : ": " + checks.get(0)));
		boolean supplyGap = !plan.shortages.isEmpty() && (plan.status == CombatAdvisor.Plan.Status.RECOMMENDED
			|| plan.status == CombatAdvisor.Plan.Status.VIABLE_ALTERNATIVE);
		if (supplyGap && !checks.isEmpty() && plan.readiness.isEmpty() && plan.blockers.isEmpty())
			return new Result(e, Readiness.UNKNOWN, checks.get(0));
		if (supplyGap || plan.status == CombatAdvisor.Plan.Status.NOT_READY || plan.status == CombatAdvisor.Plan.Status.NOT_VIABLE) {
			List<String> issues = java.util.stream.Stream.of(plan.shortages, plan.readiness, plan.blockers)
				.flatMap(List::stream).filter(line -> !line.isBlank()).distinct().collect(java.util.stream.Collectors.toList());
			String why = issues.isEmpty() ? plan.headline : issues.get(0);
			if ((supplyGap || plan.status == CombatAdvisor.Plan.Status.NOT_READY) && issues.size() == 1
					&& plan.blockers.isEmpty() && checks.isEmpty()
					&& !why.contains(": using ") && !why.contains("travel teleport"))
				return new Result(e, Readiness.REACH, why);
			return new Result(e, Readiness.NOT_READY, why);
		}
		if (!checks.isEmpty()) return new Result(e, Readiness.UNKNOWN, checks.get(0));
		return new Result(e, Readiness.UNKNOWN, plan.headline == null || plan.headline.isBlank()
			? "Outfitter could not verify this setup." : plan.headline);
	}

	/** A short, actionable board hint. The detail view retains the planner's full explanation. */
	static String hint(String reason, CombatAdvisor.Plan plan) {
		List<String> checks = plan.checks.stream().filter(c -> !c.startsWith("Balanced: ") && !c.startsWith("Defensive: "))
			.collect(java.util.stream.Collectors.toList());
		for (String c : checks) {
			if (c.startsWith("Engine-only gear")) return "Gear only · Check supplies";
			if (c.contains("giant key")) return "Check giant key";
			if (c.contains("mossy key")) return "Check mossy key";
			if (c.contains("dark totem")) return "Check dark totem";
			if (c.contains("mimic casket")) return "Check Mimic casket";
			if (c.contains("brittle-key")) return "Check rooftop access";
			if (c.contains("grown Hespori")) return "Check Hespori patch";
			if (c.contains("sacrifice permission")) return "Check boat access";
			if (c.contains("Neypotzli")) return "Check Moons access";
			if (c.startsWith("Encounter access")) return "Check access";
		}
		for (String c : checks) {
			if (c.contains("Weapon: Feral Gear Lab chose ")) return "Confirm weapon choice";
			if (c.contains("spellbook")) return "Check spells and runes";
			if (c.contains("dragonfire")) return "Check dragonfire gear";
			if (c.contains("40 kg")) return "Check worn weight";
		}
		if (!plan.shortages.isEmpty()) return "Check supplies";
		if (checks.stream().anyMatch(c -> c.startsWith("Historical bank memory") || c.startsWith("Worn/inventory:")))
			return "Open bank and refresh";
		if (!checks.isEmpty()) reason = checks.get(0);
		else if (plan.provisionalReady()) return "Check " + plan.method;
		return reason.length() > 40 ? reason.substring(0, 39).stripTrailing() + "…" : reason;
	}

	static boolean isReady(CombatAdvisor.Plan p) { return p.verifiedReady(); }

	static boolean provisionalReady(CombatAdvisor.Plan p) { return p.provisionalReady(); }

	Result result(String key) { return results.stream().filter(r -> r.entry.key.equals(key)).findFirst().orElse(null); }

	List<Result> matches(Readiness filter, String search) {
		String q = search.toLowerCase(Locale.ROOT).trim();
		List<Result> out = new ArrayList<>();
		for (Result r : results) if ((filter == null || r.readiness == filter) && r.entry.name.toLowerCase(Locale.ROOT).contains(q)) out.add(r);
		return out;
	}
}
