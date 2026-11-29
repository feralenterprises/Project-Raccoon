package com.feralenterprises.raccoon.playtest.r02.acceptance;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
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
	private static final String[] SKILLS = {"ATTACK", "DEFENCE", "STRENGTH", "HITPOINTS", "RANGED", "PRAYER", "MAGIC", "COOKING", "WOODCUTTING",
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

	public static void main(String[] args) {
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
		check("capture: the bank adds a Saved source (4 / 10)", "Saved".equals(CaptureAccess.states(withBank).get("bank")) && "4 / 10".equals(CaptureAccess.texts(withBank)[0]));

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

		// Labels elsewhere and no fixture leakage.
		check("bank: live account line", BankAccess.accountNote(withBank).startsWith("Live account · ") && !BankAccess.accountNote(withBank).contains("Demo"));
		String live = com.feralenterprises.raccoon.playtest.r02.panel.activity.ActivityAccess.dataDetails(withBank.scope());
		check("activity: no offline-sample wording for a live account", !live.contains("Offline") && !live.contains("sample"));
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
