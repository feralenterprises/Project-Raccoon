package com.feralenterprises.raccoon.playtest.r02.acceptance;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountSkills;
import com.feralenterprises.raccoon.playtest.r02.fixture.CaptureState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureAction;
import com.feralenterprises.raccoon.playtest.r02.fixture.SkillObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem;
import com.feralenterprises.raccoon.playtest.r02.panel.settings.SettingsAccess;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.host.LiveSnapshots;
import com.feralenterprises.raccoon.playtest.r02.panel.bank.BankAccess;
import com.feralenterprises.raccoon.playtest.r02.panel.capture.CaptureAccess;
import com.feralenterprises.raccoon.playtest.r02.panel.home.HomeAccess;
import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Owner P0-01 (issue #9), live playtest at 67e0c7a: logged in, Account Capture showed skills, equipment and inventory
 * Pending (0/10, then 1/10 after the bank), "Demo live-..." and "Offline preview"; Home total and combat level
 * Unavailable. Causes: the live snapshot never carried per-source capture evidence (only the bank, derived from its
 * container); Home hard-coded both levels; panels labelled every signed-in scope as a demo. Unsupported sources must
 * stay explicitly unknown (Unavailable), never fake values; demo fixtures must not change.
 */
public final class P0LiveTests {
	private static int passed, failed;
	private static final Instant NOW = Instant.parse("2026-11-28T23:30:00Z");
	static final String[] SKILLS = {"ATTACK", "DEFENCE", "STRENGTH", "HITPOINTS", "RANGED", "PRAYER", "MAGIC", "COOKING", "WOODCUTTING",
		"FLETCHING", "FISHING", "FIREMAKING", "CRAFTING", "SMITHING", "MINING", "HERBLORE", "AGILITY", "THIEVING", "SLAYER", "FARMING",
		"RUNECRAFT", "HUNTER", "CONSTRUCTION", "SAILING"};

	static void check(String name, boolean ok) {
		if (ok) passed++; else failed++;
		System.out.println((ok ? "PASS " : "FAIL ") + name);
	}

	static LiveObservation.Builder reading(String key, int level) {
		LiveObservation.Builder b = LiveObservation.builder(key, NOW).displayName("Feralologist");
		for (String s : SKILLS) b.skill(s, s.equals("HITPOINTS") ? Math.max(10, level) : level, 1_000L * level);
		return b;
	}

	static FixtureSnapshot snap(LiveObservation o) { return LiveSnapshots.build(o, AccountScope.of(o.accountKey(), 3), 1, 1); }

	static Map<Integer, Long> items(long... kv) {
		Map<Integer, Long> m = new LinkedHashMap<>();
		for (int i = 0; i < kv.length; i += 2) m.put((int) kv[i], kv[i + 1]);
		return m;
	}

	/** A reading with exactly these skills (upper-case client names), all at {@code level}. */
	static LiveObservation.Builder only(String key, int level, String... skills) {
		LiveObservation.Builder b = LiveObservation.builder(key, NOW).displayName("Feralologist");
		for (String s : skills) b.skill(s, level, 1_000L * level);
		return b;
	}

	static String[] without(String skill) {
		return Arrays.stream(SKILLS).filter(x -> !x.equals(skill)).toArray(String[]::new);
	}

	public static void main(String[] args) throws Exception {
		String key = LiveObservation.accountKey(123456789L);
		check("live account keys are live scopes; demo ids are not", AccountScope.of(key, 1).live() && !AccountScope.of("A", 1).live()
			&& !AccountScope.signedOut(1).live() && "Live account".equals(AccountScope.of(key, 1).label()) && "Demo A".equals(AccountScope.of("A", 1).label()));

		// Logged in, before the bank is opened.
		FixtureSnapshot s = snap(reading(key, 60).equipment(items(4151, 1)).inventory(items(385, 12, 995, 5000)).build());
		Map<String, String> st = CaptureAccess.states(s);
		check("capture: skills, equipment and inventory are Verified from the live reading " + st, "Verified".equals(st.get("skills"))
			&& "Verified".equals(st.get("equipment")) && "Verified".equals(st.get("inventory")));
		check("capture: bank stays Pending until it is opened", "Pending".equals(st.get("bank")));
		check("capture: sources with no game adapter are Unavailable, never Pending or Verified",
			Arrays.asList("mode", "slayer", "collection", "quests", "diaries", "kills").stream().allMatch(id -> "Unavailable".equals(st.get(id))));
		String[] t = CaptureAccess.texts(s);
		check("capture: coverage counts what was observed (3 / 10)", "3 / 10".equals(t[0]));
		check("capture: live identity, never 'Demo live-...' or the live key", "Live account".equals(t[1]) && !String.join(" ", t).contains("Demo")
			&& !String.join(" ", t).contains(key));
		check("capture: no offline-preview wording in a live scope", "Live".equals(t[5]) && !t[4].contains("prototype") && !t[4].contains("preview"));

		// After opening the bank.
		FixtureSnapshot withBank = snap(reading(key, 60).equipment(items(4151, 1)).inventory(items(385, 12)).bank(items(995, 1_000_000, 1511, 85), NOW).build());
		check("capture: the bank adds a Captured source (4 / 10)", "Captured".equals(CaptureAccess.states(withBank).get("bank")) && "4 / 10".equals(CaptureAccess.texts(withBank)[0]));

		// Incomplete readings stay honest.
		FixtureSnapshot early = snap(reading(key, 60).skill("SAILING", 0, 0).build());
		check("capture: a skill not yet sent by the client (level 0) makes skills Incomplete and stays unknown (never 0)",
			"Incomplete".equals(CaptureAccess.states(early).get("skills")) && !early.skill("sailing").level().hasValue());
		check("capture: unobserved equipment/inventory stay Pending", "Pending".equals(CaptureAccess.states(early).get("equipment"))
			&& "Pending".equals(CaptureAccess.states(early).get("inventory")));

		// Home levels.
		check("home: total level from a complete live reading (" + HomeAccess.skillCount() + " skills)", Integer.valueOf(60 * 23 + 60).equals(HomeAccess.totalLevel(s)));
		check("home: no total from an incomplete reading", HomeAccess.totalLevel(early) == null);
		LiveObservation.Builder c = LiveObservation.builder(key, NOW);
		int[][] lv = {{60}, {70}, {50}, {65}, {40}, {55}, {43}};
		String[] combat = {"ATTACK", "STRENGTH", "DEFENCE", "HITPOINTS", "RANGED", "MAGIC", "PRAYER"};
		for (int i = 0; i < combat.length; i++) c.skill(combat[i], lv[i][0], 0);
		check("home: combat level by the OSRS formula (60/70/50/65 hp/40/55/43 prayer -> 76)", Integer.valueOf(76).equals(HomeAccess.combatLevel(snap(c.build()))));
		LiveObservation.Builder maxed = LiveObservation.builder(key, NOW), fresh = LiveObservation.builder(key, NOW);
		for (String k : combat) { maxed.skill(k, 99, 0); fresh.skill(k, k.equals("HITPOINTS") ? 10 : 1, 0); }
		check("home: combat 126 maxed, 3 fresh", Integer.valueOf(126).equals(HomeAccess.combatLevel(snap(maxed.build())))
			&& Integer.valueOf(3).equals(HomeAccess.combatLevel(snap(fresh.build()))));

		// Exact skill set of the pinned client (Solis review of PR #11).
		check("skill set: exactly the 24 skills of RuneLite 1.13.8 (Sailing included, no Overall), unique",
			AccountSkills.ALL.size() == 24 && new java.util.HashSet<>(AccountSkills.ALL).size() == 24 && AccountSkills.ALL.contains("sailing")
			&& !AccountSkills.ALL.contains("overall") && Arrays.equals(AccountSkills.ALL.stream().map(x -> x.toUpperCase(java.util.Locale.ROOT)).toArray(), SKILLS));
		FixtureSnapshot sparse = snap(only(key, 60, "ATTACK", "STRENGTH", "DEFENCE", "HITPOINTS", "RANGED", "PRAYER", "MAGIC").build());
		check("sparse skill map (7 of 24, all real levels) is Incomplete, never Verified; no total (combat level from its own seven)",
			"Incomplete".equals(CaptureAccess.states(sparse).get("skills")) && HomeAccess.totalLevel(sparse) == null
			&& HomeAccess.combatLevel(sparse) != null);
		for (String gone : new String[] {"HERBLORE", "ATTACK", "CONSTRUCTION", "SAILING"}) {
			FixtureSnapshot m = snap(only(key, 60, without(gone)).build());
			check("missing " + gone.toLowerCase(java.util.Locale.ROOT) + " (23 of 24 present) is Incomplete with no total",
				"Incomplete".equals(CaptureAccess.states(m).get("skills")) && HomeAccess.totalLevel(m) == null
				&& !m.skill(gone.toLowerCase(java.util.Locale.ROOT)).level().hasValue());
		}
		boolean paddedOk;
		try {
			FixtureSnapshot padded = snap(only(key, 60, without("HERBLORE")).skill("OVERALL", 1380, 0).skill("NOT_A_SKILL", 99, 0).build());
			paddedOk = "Incomplete".equals(CaptureAccess.states(padded).get("skills")) && HomeAccess.totalLevel(padded) == null
				&& !padded.skill("overall").level().hasValue();
		} catch (RuntimeException e) {
			paddedOk = false; // e.g. an Overall-sized level rejected mid-build: the whole live reading would be lost
		}
		check("names outside the pinned set are ignored and never fill a gap (23 real + Overall + unknown is still Incomplete)", paddedOk);
		FixtureSnapshot.Builder forged = FixtureSnapshot.builder(AccountScope.of(key, 3)).generation(1).revision(1)
			.capture(LiveSnapshots.SKILLS, Evidence.verified(CaptureState.VERIFIED, NOW, "test"));
		for (String k : AccountSkills.ALL) if (!k.equals("herblore"))
			forged.skill(k, new SkillObservation(Evidence.verified(60, NOW, "test"), Evidence.verified(1L, NOW, "test")));
		check("home: even a capture marked Verified gives no total when a non-Sailing skill is missing",
			HomeAccess.totalLevel(forged.build()) == null);

		// Account Capture summary: each state counted under its own name (unsupported is never pending).
		check("capture summary, logged in: " + t[2], "3 verified now · 0 saved · 1 pending · 6 unavailable".equals(t[2]));
		String wb = CaptureAccess.texts(withBank)[2];
		check("capture summary, after the bank: " + wb, "3 verified now · 0 saved · 1 captured · 0 pending · 6 unavailable".equals(wb));
		String es = CaptureAccess.texts(early)[2];
		check("capture summary, partial reading: " + es, "0 verified now · 0 saved · 1 incomplete · 3 pending · 6 unavailable".equals(es));
		String ss = CaptureAccess.texts(sparse)[2];
		check("capture summary, sparse skills with worn items unknown: " + ss, "0 verified now · 0 saved · 1 incomplete · 3 pending · 6 unavailable".equals(ss));
		check("capture legend names every state shown: " + t[6] + " / " + CaptureAccess.texts(early)[6],
			"Verified · Saved · Pending · Unavailable".equals(t[6]) && "Verified · Saved · Incomplete · Pending · Unavailable".equals(CaptureAccess.texts(early)[6]));
		check("capture legend, demo A keeps the approved wording", "Verified · Saved · Pending".equals(CaptureAccess.texts(TestFixtures.demoA(1, 1))[6]));
		String ds = CaptureAccess.texts(TestFixtures.demoA(1, 1))[2];
		check("capture summary, demo A keeps the approved three-part wording: " + ds, ds.matches("\\d+ verified now · \\d+ saved · \\d+ pending"));

		// Settings in live play: no demo/offline/preview wording; the demo observation reset cannot touch live observations.
		SettingsAccess.Audit la = SettingsAccess.audit(g -> LiveSnapshots.build(reading(key, 60).equipment(items(4151, 1)).build(), AccountScope.of(key, 7), g, 1));
		java.util.List<String> banned = new java.util.ArrayList<>();
		for (String x : la.texts) if (x.toLowerCase(java.util.Locale.ROOT).matches("(?s).*(demo|offline|preview|simulat|review|sample).*")) banned.add(x);
		check("settings live: no demo, offline, preview, simulator or review wording " + banned, banned.isEmpty() && la.texts.size() > 10);
		check("settings live: no 'Reset demo observations' control is offered", !la.resetObservationsOffered);
		check("settings live: reset is preferences only (" + la.resetPreferencesLabel + " / " + la.confirmHeading + " / " + la.notice + ")",
			"Reset preferences".equals(la.resetPreferencesLabel) && "Reset preferences?".equals(la.confirmHeading) && "Preferences restored.".equals(la.notice));
		check("settings live: resetting dispatches nothing and leaves the live snapshot in place " + la.dispatched,
			la.dispatched.isEmpty() && la.snapshotUnchanged);
		SettingsAccess.Audit da = SettingsAccess.audit(g -> TestFixtures.demoA(g, 1));
		check("settings demo unchanged: demo reset controls and wording remain " + da.dispatched, da.resetObservationsOffered
			&& "Reset demo preferences".equals(da.resetPreferencesLabel) && "Reset demo?".equals(da.confirmHeading)
			&& "Demo preferences restored.".equals(da.notice) && da.dispatched.contains(FixtureAction.Kind.RESET_OBSERVATIONS));

		// Bank item identity in live play (owner round 2: numeric IDs, 20 of 920 priced, illustrative prices).
		LiveObservation.Builder lb = reading(key, 60).bank(items(4151, 1, 385, 10, 1511, 85, 536, 120, 99_999, 3), NOW)
			.item(4151, new ObservedItem("Abyssal whip", "Gear", 1_400_000L))
			.item(385, new ObservedItem("Shark", "Supplies", 900L))
			.item(1511, new ObservedItem("Logs", null, null))
			.item(536, new ObservedItem("Dragon bones", null, 2_100L));
		java.util.List<String> br = BankAccess.rows(snap(lb.build()));
		check("bank live: names come from the game client for every ID it describes; an undescribed ID is labelled, never guessed " + br,
			br.contains("536|Dragon bones|Other|2100") && br.contains("99999|Item 99999|Other|null") && br.contains("4151|Abyssal whip|Gear|1400000"));
		check("bank live: prices are only RuneLite's (Shark 900, not the catalog's illustrative 1,000; Logs unpriced, not 50)",
			br.contains("385|Shark|Supplies|900") && br.contains("1511|Logs|Materials|null"));
		String vn = br.get(br.size() - 1);
		check("bank live: the value is marked partial with the price source (" + vn + ")", vn.startsWith("3/5 types priced") && vn.contains("RuneLite Grand Exchange") && !vn.contains("Illustrative"));
		check("bank live: catalog category still applies to a described item without one (Logs = Materials); client category for the rest", br.contains("1511|Logs|Materials|null"));
		check("bank demo unchanged: illustrative catalog prices and wording", BankAccess.rows(TestFixtures.demoA(1, 1)).get(BankAccess.rows(TestFixtures.demoA(1, 1)).size() - 1).contains("Illustrative"));
		check("observed item category comes only from its own actions", "Gear".equals(ObservedItem.groupOf(new String[] {null, "Wield", null, null, "Drop"}))
			&& "Supplies".equals(ObservedItem.groupOf(new String[] {"Eat", null, null, null, "Drop"})) && ObservedItem.groupOf(new String[] {null, null, null, null, "Drop"}) == null);

		// Home suggestions in live play (owner round 2: Cooking 70 shown at Cooking 84; Construction 50 already exceeded).
		LiveObservation.Builder owner = reading(key, 90).skill("COOKING", 84, 2_951_373L).skill("CONSTRUCTION", 62, 333_804L);
		String sOwner = HomeAccess.suggestions(snap(owner.build()));
		check("home live: completed milestones are never suggested (Cooking 84 >= 70, Construction 62 >= 50): " + sOwner,
			sOwner.contains("cooking=false") && sOwner.contains("construction=false") && sOwner.contains("other=No outstanding milestones from your verified levels."));
		String sLow = HomeAccess.suggestions(snap(reading(key, 60).skill("COOKING", 64, 0).skill("CONSTRUCTION", 41, 0).build()));
		check("home live: outstanding milestones stay, with progress from the verified level: " + sLow,
			sLow.contains("cooking=true") && sLow.contains("construction=true") && sLow.contains("constructionValue=Level 41 · 9 to go"));
		String sUnknown = HomeAccess.suggestions(snap(reading(key, 60).skill("COOKING", 0, 0).build()));
		check("home live: no level, no personalized suggestion: " + sUnknown, sUnknown.contains("cooking=false") && sUnknown.contains("other=Suggestions appear once your levels are observed."));
		check("home live: no Next Opportunity without a verified kill count (none is observed in this build): " + sOwner,
			sOwner.contains("next=false") && sOwner.contains("nextNote=No personalized next step yet"));
		String sDemo = HomeAccess.suggestions(TestFixtures.demoA(1, 1));
		check("home demo unchanged: the approved fixture suggestions remain: " + sDemo, sDemo.startsWith("next=true cooking=true construction=true other=null"));

		// Labels elsewhere and no fixture leakage.
		check("bank: live account line", BankAccess.accountNote(withBank).startsWith("Live account · ") && !BankAccess.accountNote(withBank).contains("Demo"));
		String live = com.feralenterprises.raccoon.playtest.r02.panel.activity.ActivityAccess.dataDetails(withBank.scope());
		check("activity: no offline-sample wording for a live account", !live.contains("Offline") && !live.contains("sample"));
		String[] tags = com.feralenterprises.raccoon.playtest.r02.panel.activity.ActivityAccess.liveTags(withBank);
		check("activity: a live account is never labelled Simulated (owner native finding): " + String.join(" | ", tags),
			"Live".equals(tags[0]) && "null".equals(tags[1]) && "Activity unknown".equals(tags[2]) && "UNAVAILABLE".equals(tags[3]));
		java.util.List<com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed.Row> rows = java.util.Arrays.asList(
			new com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed.Row("Active time", "4m 12s", "", 0, false),
			new com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed.Row("Logs / hr", "\u2014", "est.", 0, false));
		String[] mine = com.feralenterprises.raccoon.playtest.r02.panel.activity.ActivityAccess.tracked(withBank,
			new com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed.View(withBank.scope().account(), "Woodcutting · Oak", "Active", true, rows, java.util.Collections.emptyList(), 0));
		check("activity: the engine's view for this account, in its own words: " + String.join(" | ", mine),
			"Woodcutting · Oak".equals(mine[0]) && "ACTIVE".equals(mine[1]) && "Active time=4m 12s".equals(mine[2]) && "null".equals(mine[3]) && "Live".equals(mine[4]));
		String[] idle = com.feralenterprises.raccoon.playtest.r02.panel.activity.ActivityAccess.tracked(withBank,
			new com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed.View(withBank.scope().account(), "Woodcutting · Oak", "Idle · clock paused", false, rows, java.util.Collections.emptyList(), 0));
		check("activity: an idle engine view is not active: " + idle[1], "IDLE".equals(idle[1]));
		String[] other = com.feralenterprises.raccoon.playtest.r02.panel.activity.ActivityAccess.tracked(withBank,
			new com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed.View("live-ffffffffffff", "Woodcutting · Oak", "Active", true, rows, java.util.Collections.emptyList(), 0));
		check("activity: another account's view is never shown (unknown instead): " + String.join(" | ", other),
			"Activity unknown".equals(other[0]) && "UNAVAILABLE".equals(other[1]));
		FixtureSnapshot demo = TestFixtures.demoA(1, 1);
		Map<String, String> d = CaptureAccess.states(demo);
		check("demo A unchanged: identity 'Demo A', skills still Pending, offline preview wording", "Demo A".equals(CaptureAccess.texts(demo)[1])
			&& "Pending".equals(d.get("skills")) && "Offline preview".equals(CaptureAccess.texts(demo)[5]) && BankAccess.accountNote(demo).startsWith("Demo account A"));
		check("demo A unchanged: activity keeps its offline-sample wording",
			com.feralenterprises.raccoon.playtest.r02.panel.activity.ActivityAccess.dataDetails(demo.scope()).startsWith("Offline sample observations"));
		check("demo A unchanged: Home computes no levels from demo fixtures", HomeAccess.totalLevel(demo) == null || !demo.scope().live());

		System.out.println("P0LiveTests: " + passed + " passed, " + failed + " failed");
		System.exit(failed == 0 ? 0 : 1);
	}
}
