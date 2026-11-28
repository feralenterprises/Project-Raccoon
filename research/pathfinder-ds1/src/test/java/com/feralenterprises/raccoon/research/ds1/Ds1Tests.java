package com.feralenterprises.raccoon.research.ds1;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Permanent DS1 regression suite. Self-contained (no test framework dependency): exits non-zero on any failure.
 * Every fixture is synthetic; no real account data is used.
 */
public final class Ds1Tests {
	private static final Catalog CAT = Catalog.loadDefault();
	private static final Planner P = new Planner(CAT);
	private static int run = 0, failed = 0;
	private static final List<String> failures = new ArrayList<>();

	interface Body { void run() throws Exception; }

	static void test(String id, Body b) {
		run++;
		try {
			b.run();
			System.out.println("ok   " + id);
		} catch (Throwable t) {
			failed++;
			failures.add(id + ": " + t.getMessage());
			System.out.println("FAIL " + id + " :: " + t);
		}
	}

	static void check(boolean cond, String msg) { if (!cond) throw new AssertionError(msg); }
	static void eq(Object exp, Object act, String msg) { if (exp == null ? act != null : !exp.equals(act)) throw new AssertionError(msg + " expected <" + exp + "> got <" + act + ">"); }

	// ---------------------------------------------------------------- fixtures

	static Map<String, Object> fixture(String name) throws Exception {
		return Json.parseObject(Files.readString(Paths.get("fixtures", name + ".json"), StandardCharsets.UTF_8));
	}

	static Map<String, Object> ev(String status, Object value) {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("status", status);
		if (value != null) m.put("value", value);
		m.put("observedAt", "2026-11-28T12:00:00Z");
		m.put("source", "synthetic test");
		return m;
	}

	@SuppressWarnings("unchecked")
	static Map<String, Object> sub(Map<String, Object> m, String... path) {
		Map<String, Object> cur = m;
		for (String p : path) cur = (Map<String, Object>) cur.computeIfAbsent(p, k -> new LinkedHashMap<String, Object>());
		return cur;
	}

	static void setCoins(Map<String, Object> m, long v) {
		m.put("coins", ev(v == 0 ? "VERIFIED_ZERO" : "VERIFIED", v));
		sub(m, "bank", "items").put("995", v);
	}

	static void setXp(Map<String, Object> m, String skill, long xp) { sub(m, "skills", "xp").put(skill, xp); }

	static void complete(Map<String, Object> m, String... quests) {
		long qp = Json.num(Json.map(m, "questPoints"), "value", 0);
		for (String q : quests) {
			sub(m, "quests", "states").put(q, "COMPLETE");
			Catalog.QuestDef d = CAT.quest(q);
			qp += d == null ? 2 : d.qp;
		}
		m.put("questPoints", ev("VERIFIED", qp));
	}

	static Plan plan(Map<String, Object> m) { return P.plan(Account.fromJson(m)); }

	// ---------------------------------------------------------------- structural invariants every plan must satisfy

	static void invariants(Plan p) {
		Set<String> seen = new HashSet<>();
		for (Step s : p.steps) {
			check(seen.add(s.id), "duplicate step id " + s.id);
			for (String d : s.dependsOn) check(seen.contains(d) && !d.equals(s.id), s.id + " depends on later/unknown step " + d + " (circular or out of order)");
			check(!s.why.isBlank(), "step without why " + s.id);
			if (s.status == Step.Status.BLOCKED) check(!s.missing.isEmpty(), "blocked without missing " + s.id);
			if (s.status == Step.Status.READY && s.kind != Step.Kind.QUEST_STAGE) check(!s.how.isEmpty(), "ready without how " + s.id);
			for (Step.Alternative a : s.alternatives) check(!"opt:plank-crandor".equals(a.id) || !a.available, "circular Crandor plank offered as available");
			String text = (s.title + " " + String.join(" ", s.how)).toLowerCase();
			if (s.kind == Step.Kind.ACQUIRE) for (String banned : List.of("rune platebody", "green d'hide body", "dragon platebody"))
				check(!s.title.toLowerCase().contains(banned), "quest reward recommended as a prerequisite: " + banned);
			if (s.phase == Step.Phase.DRAGON_SLAYER) for (String d : s.dependsOn) check(!d.startsWith("prep:"), "recommendation gates the quest: " + s.id + " <- " + d);
			check(!text.contains("null"), "null leaked into text of " + s.id);
		}
		Map<String, Object> routes = Json.map(p.summary, "routeChoices");
		check(!routes.containsValue("opt:plank-crandor"), "circular plank route chosen");
		eq(Json.write(p.toJson()), Json.write(P.plan(lastAccount).toJson()), "plan is not deterministic");
	}

	static Account lastAccount;

	static Plan checked(Map<String, Object> m) {
		lastAccount = Account.fromJson(m);
		Plan p = P.plan(lastAccount);
		invariants(p);
		return p;
	}

	static Map<String, Object> funding(Plan p) { return Json.map(p.summary, "funding"); }

	static Set<String> plannedQuests(Plan p) {
		Set<String> s = new HashSet<>();
		for (Object o : (List<?>) p.summary.get("plannedQuests")) s.add(String.valueOf(o));
		return s;
	}

	static String route(Plan p, String item) { return Json.str(Json.map(p.summary, "routeChoices"), item); }

	// ---------------------------------------------------------------- tests

	public static void main(String[] args) throws Exception {
		catalogTests();
		accountTypeTests();
		progressTests();
		fundingTests();
		supplyTests();
		unknownAndStaleTests();
		membershipTests();
		prerequisiteTests();
		alternativeTests();
		xpTests();
		completionTests();
		replayTests();

		System.out.println();
		System.out.println("catalog " + CAT.version + " sha256 " + CAT.sha256);
		System.out.println(run + " tests, " + (run - failed) + " passed, " + failed + " failed");
		if (failed > 0) { for (String f : failures) System.out.println("  " + f); System.exit(1); }
	}

	static void catalogTests() {
		test("CAT-01 free-to-play pool: 24 quests + DS1 = 25 quests, 47 QP (Quests/List 2026-11-28)", () -> {
			int n = 0, qp = 0;
			for (Catalog.QuestDef d : CAT.quests()) if (!d.members) { n++; qp += d.qp; }
			eq(24, n, "F2P quests excluding DS1");
			eq(45, qp, "F2P QP excluding DS1");
			eq(32, CAT.goalQuestPoints(), "DS1 quest point requirement");
		});
		test("CAT-02 every quest and item cites the OSRS Wiki", () -> {
			for (Catalog.QuestDef d : CAT.quests()) check(d.source.startsWith("https://oldschool.runescape.wiki/w/"), d.name);
			for (Map<String, Object> i : CAT.items) check(Json.str(i, "source").startsWith("https://oldschool.runescape.wiki/w/"), Json.str(i, "id"));
		});
		test("CAT-03 DS1 rewards and gates match the Wiki", () -> {
			Map<String, Object> rw = Json.map(CAT.goal, "rewards");
			eq(2L, Json.num(rw, "questPoints"), "DS1 QP reward");
			eq(2, Json.maps(rw, "xp").size(), "DS1 xp grants");
			for (Map<String, Object> g : Json.maps(rw, "xp")) eq(18650L, Json.num(g, "xp"), "DS1 xp amount");
			eq(0, Json.maps(Json.map(CAT.goal, "mandatory"), "skills").size(), "DS1 has no mandatory skill");
		});
		test("CAT-04 item ids are the native ids", () -> {
			Map<String, Long> expect = Map.of("item:anti-dragon-shield", 1540L, "item:unfired-bowl", 1791L, "item:wizards-mind-bomb", 1907L,
				"item:lobster-pot", 301L, "item:silk", 950L, "item:hammer", 2347L, "item:steel-nails", 1539L, "item:plank", 960L);
			for (Map<String, Object> i : CAT.items) eq(expect.get(Json.str(i, "id")), Json.num(i, "itemId"), Json.str(i, "id"));
		});
		test("CAT-05 every money method states basis, date source and accounts", () -> {
			for (Map<String, Object> m : Json.maps(CAT.moneyMaking, "methods")) {
				check(List.of("GE_SNAPSHOT", "DIRECT_COINS").contains(Json.str(m, "basis")), Json.str(m, "id"));
				check(!Json.strings(m, "accounts").isEmpty(), Json.str(m, "id"));
				if ("GE_SNAPSHOT".equals(Json.str(m, "basis"))) check(!Json.strings(m, "accounts").contains("IRONMAN"), "GE method offered to Ironmen");
			}
		});
	}

	static void accountTypeTests() throws Exception {
		test("ACC-01 F2P main: no members quests, market routes allowed, GE money methods", () -> {
			Plan p = checked(fixture("f2p-main-fresh"));
			eq(Plan.Status.PREPARING, p.status, "status");
			for (String q : plannedQuests(p)) check(!CAT.quest(q).members, "members quest planned on F2P: " + q);
			eq("opt:nails-ge", route(p, "item:steel-nails"), "nails route");
			check(p.step("skill:smithing:34") == null, "main should not be sent to train Smithing for nails");
		});
		test("ACC-02 F2P Ironman: never a market route; nails smithed; earning only direct coins", () -> {
			Plan p = checked(fixture("f2p-ironman-fresh"));
			for (Object v : Json.map(p.summary, "routeChoices").values()) check(!String.valueOf(v).endsWith("-ge"), "GE route for Ironman: " + v);
			eq("opt:nails-smith", route(p, "item:steel-nails"), "nails route");
			check(p.step("skill:smithing:34") != null && p.step("skill:mining:30") != null, "Smithing 34 / Mining 30 route skills");
			Step earn = p.step("funding:coins");
			for (String h : earn.how) check(!h.contains("Grand Exchange snapshot"), "GE money method shown to Ironman: " + h);
		});
		test("ACC-03 members main: members quests and members-only routes available", () -> {
			Plan p = checked(fixture("members-main-fresh"));
			boolean anyMembers = false;
			for (String q : plannedQuests(p)) anyMembers |= CAT.quest(q).members;
			check(anyMembers, "expected at least one members quest for a members account");
			eq("opt:nails-sawmill", route(p, "item:steel-nails"), "nails route");
		});
		test("ACC-04 members Ironman: no market; telegrab route brings Monk's Friend law runes into the plan", () -> {
			Plan p = checked(fixture("members-ironman-fresh"));
			for (Object v : Json.map(p.summary, "routeChoices").values()) check(!String.valueOf(v).endsWith("-ge"), "GE route for Ironman: " + v);
			eq("opt:lozar-telegrab", route(p, "choice:lozar-piece"), "lozar route");
			check(plannedQuests(p).contains("Monk's Friend"), "law rune source quest missing from plan");
			check(p.step("skill:magic:33") != null, "Magic 33 route skill");
		});
		test("ACC-05 Hardcore / Group Ironman are planned with Ironman restrictions", () -> {
			Map<String, Object> m = fixture("f2p-main-fresh");
			m.put("accountType", ev("VERIFIED", "GROUP_IRONMAN"));
			Plan p = checked(m);
			eq("IRONMAN", Json.str(Json.map(p.summary, "account"), "plannedAs"), "planned as");
			for (Object v : Json.map(p.summary, "routeChoices").values()) check(!String.valueOf(v).endsWith("-ge"), "GE route: " + v);
			check(String.join(" ", p.unknowns).contains("Group storage"), "group storage limitation stated");
		});
	}

	static void progressTests() throws Exception {
		test("PRG-01 partially progressed: completed quests are never re-recommended and QP math holds", () -> {
			Map<String, Object> m = fixture("f2p-main-fresh");
			complete(m, "Cook's Assistant", "Romeo & Juliet", "Goblin Diplomacy", "Ernest the Chicken", "Prince Ali Rescue");
			Plan p = checked(m);
			long have = Json.num(Json.map(m, "questPoints"), "value");
			eq(19L, have, "fixture qp");
			for (String q : plannedQuests(p)) check(!List.of("Cook's Assistant", "Romeo & Juliet", "Goblin Diplomacy", "Ernest the Chicken", "Prince Ali Rescue").contains(q), "re-recommended " + q);
			long added = 0;
			for (String q : plannedQuests(p)) added += CAT.quest(q).qp;
			check(have + added >= 32, "plan does not reach 32");
			check(have + added <= 32 + 4, "plan overshoots 32 by more than the largest single quest: " + (have + added));
		});
		test("PRG-02 quest-point gates respected in order (BKF 12, Below Ice Mountain 16)", () -> {
			Plan p = checked(fixture("f2p-ironman-fresh"));
			int running = 1;
			for (Step s : p.byPhase(Step.Phase.QUEST_POINTS)) {
				Catalog.QuestDef d = CAT.quest(s.title);
				if (d == null) continue;
				check(d.requiredQp <= running, s.title + " planned before its quest-point gate (" + running + ")");
				running += d.qp;
			}
		});
		test("PRG-03 in-progress quest is preferred over a fresh one of equal value", () -> {
			Map<String, Object> m = fixture("f2p-main-fresh");
			sub(m, "quests", "states").put("The Corsair Curse", "IN_PROGRESS");
			Plan p = checked(m);
			check(plannedQuests(p).contains("The Corsair Curse"), "started quest not used");
		});
	}

	static void fundingTests() throws Exception {
		test("GP-01 sufficient GP: funding DONE, no earning recommended", () -> {
			Map<String, Object> m = fixture("f2p-main-fresh");
			setCoins(m, 50_000);
			Plan p = checked(m);
			eq(Step.Status.DONE, p.step("funding:coins").status, "funding");
			for (Step s : p.steps) check(!(s.kind == Step.Kind.EARN && s.status == Step.Status.READY), "earning while funded");
			eq("opt:lozar-pay", route(p, "choice:lozar-piece"), "affordable payment");
		});
		test("GP-02 insufficient GP: exact shortfall = required - coins - planned quest income", () -> {
			Map<String, Object> m = fixture("f2p-ironman-fresh");
			Plan p = checked(m);
			Map<String, Object> f = funding(p);
			long req = Json.num(f, "requiredKnown"), inc = Json.num(f, "projectedQuestIncome"), have = Json.num(f, "coinsObserved");
			eq("SHORT", Json.str(f, "status"), "funding status");
			eq(req - have - inc, Json.num(f, "shortfall"), "shortfall");
			eq(Step.Status.READY, p.step("funding:coins").status, "earn step");
			check(String.join(" ", p.step("funding:coins").how).contains("then stop"), "earning must say when to stop");
		});
		test("GP-03 planned quest coin rewards cover the cost: no separate earning", () -> {
			Map<String, Object> m = fixture("f2p-ironman-fresh");
			sub(m, "preferences", "choices").put("choice:lozar-piece", "opt:lozar-telegrab");
			sub(m, "bank", "items").put("563", 1L);
			setXp(m, "Magic", Xp.forLevel(33));
			Plan p = checked(m);
			eq("FUNDED_BY_PLANNED_QUESTS", Json.str(funding(p), "status"), "funding");
			eq(Step.Status.PLANNED, p.step("funding:coins").status, "funding step");
		});
		test("GP-04 unpriced market purchase makes the requirement a lower bound, never a guess", () -> {
			Plan p = checked(fixture("f2p-main-fresh"));
			check(Json.bool(funding(p), "requiredIsLowerBound"), "lower bound flag");
			check(p.step("funding:coins").why.contains("Grand Exchange price of"), "unpriced items named");
		});
		test("GP-05 supplied price is used exactly (price x remaining quantity)", () -> {
			Map<String, Object> m = fixture("f2p-main-fresh");
			sub(m, "prices").put("1539", ev("VERIFIED", 22L));
			sub(m, "prices").put("1791", ev("VERIFIED", 100L));
			sub(m, "bank", "items").put("1539", 30L);
			Plan p = checked(m);
			eq(22L * 60, Json.num(Json.map(funding(p), "lines"), "Steel nails: Buy on the Grand Exchange"), "nails cost");
			check(!Json.bool(funding(p), "requiredIsLowerBound"), "all priced now");
		});
		test("GP-06 unknown coins: OBSERVE, not an invented balance", () -> {
			Map<String, Object> m = fixture("f2p-main-fresh");
			m.put("coins", ev("UNKNOWN", null));
			sub(m, "bank").put("coverage", "PARTIAL");
			sub(m, "bank", "items").remove("995");
			Plan p = checked(m);
			eq(Step.Status.UNKNOWN, p.step("funding:coins").status, "funding status");
			check(Json.map(funding(p), "coinsObserved").isEmpty() && funding(p).get("coinsObserved") == null, "coins invented");
		});
	}

	static void supplyTests() throws Exception {
		test("SUP-01 owned supplies are DONE and remove their route skills", () -> {
			Map<String, Object> m = fixture("f2p-ironman-fresh");
			sub(m, "bank", "items").put("1539", 90L);
			sub(m, "bank", "items").put("960", 3L);
			Plan p = checked(m);
			eq(Step.Status.DONE, p.step("item:steel-nails").status, "nails");
			eq(Step.Status.DONE, p.step("item:plank").status, "planks");
			check(p.step("skill:smithing:34") == null, "Smithing still demanded after nails owned");
		});
		test("SUP-02 partial stack: only the remainder is acquired", () -> {
			Map<String, Object> m = fixture("f2p-main-fresh");
			sub(m, "bank", "items").put("1539", 45L);
			Plan p = checked(m);
			eq(45L, Json.num(Json.map(p.step("item:steel-nails").effects, "addItems"), "1539"), "remainder");
		});
		test("SUP-03 owned steel bars skip the Mining requirement for nails", () -> {
			Map<String, Object> m = fixture("f2p-ironman-fresh");
			sub(m, "bank", "items").put("2353", 6L);
			Plan p = checked(m);
			check(p.step("skill:mining:30") == null && p.step("skill:smithing:34") != null, "bars owned: Smithing only");
		});
		test("SUP-04 Crandor planks are never used (circular)", () -> {
			Plan p = checked(fixture("f2p-ironman-fresh"));
			boolean listed = false;
			for (Step.Alternative a : p.step("item:plank").alternatives) if (a.id.equals("opt:plank-crandor")) { listed = true; check(!a.available, "available"); }
			check(listed, "exclusion should be explained to the player");
		});
		test("SUP-05 Wilderness planks are never the default unless the player allows it", () -> {
			Plan p = checked(fixture("f2p-ironman-fresh"));
			eq("opt:plank-sawmill", route(p, "item:plank"), "default");
			Map<String, Object> m = fixture("f2p-ironman-fresh");
			sub(m, "preferences").put("avoid", new ArrayList<Object>(List.of("ALLOW_WILDERNESS")));
			eq("opt:plank-graveyard", route(checked(m), "item:plank"), "opt-in");
		});
	}

	static void unknownAndStaleTests() throws Exception {
		test("UNK-01 nothing observed: NEEDS_OBSERVATION, first step is to check quest points", () -> {
			Plan p = checked(fixture("unknown-everything"));
			eq(Plan.Status.NEEDS_OBSERVATION, p.status, "status");
			eq("observe:quest-points", p.next().id, "next");
			for (Step s : p.steps) if (s.kind == Step.Kind.QUEST) check(s.status != Step.Status.READY, "quest marked ready without evidence: " + s.id);
			eq("UNKNOWN", Json.str(Json.map(p.summary, "account"), "type"), "account type invented");
		});
		test("UNK-02 unknown account type: market options are never the default", () -> {
			Map<String, Object> m = fixture("f2p-main-fresh");
			m.put("accountType", ev("UNKNOWN", null));
			Plan p = checked(m);
			for (Object v : Json.map(p.summary, "routeChoices").values()) check(!String.valueOf(v).endsWith("-ge"), "market default with unknown type: " + v);
		});
		test("UNK-03 partial bank: missing listing is UNKNOWN, not absent", () -> {
			Map<String, Object> m = fixture("f2p-main-fresh");
			sub(m, "bank").put("coverage", "PARTIAL");
			Plan p = checked(m);
			eq(Step.Status.UNKNOWN, p.step("item:hammer").status, "hammer");
			check(String.join(" ", p.step("item:hammer").how).contains("check it"), "should ask to check the bank");
		});
		test("UNK-04 stale 40 QP: ready to start, flagged stale", () -> {
			Map<String, Object> m = fixture("f2p-main-fresh");
			Map<String, Object> qp = ev("STALE", 40L);
			m.put("questPoints", qp);
			Plan p = checked(m);
			eq(Plan.Status.READY_TO_START, p.status, "status");
			eq(Step.Confidence.STALE, p.step("qp:gate").confidence, "confidence");
			check(String.join(" ", p.unknowns).contains("older snapshot"), "stale warning");
		});
		test("UNK-05 stale membership=true is treated as unknown (it may have lapsed)", () -> {
			Map<String, Object> m = fixture("members-main-fresh");
			m.put("members", ev("STALE", true));
			Plan p = checked(m);
			for (String q : plannedQuests(p)) check(!CAT.quest(q).members, "members quest planned on stale membership: " + q);
		});
		test("UNK-06 STALE evidence without a timestamp is rejected", () -> {
			Map<String, Object> m = fixture("f2p-main-fresh");
			Map<String, Object> qp = new LinkedHashMap<>();
			qp.put("status", "STALE"); qp.put("value", 10L);
			m.put("questPoints", qp);
			boolean threw = false;
			try { Account.fromJson(m); } catch (IllegalArgumentException e) { threw = true; }
			check(threw, "accepted stale without observedAt");
		});
		test("UNK-07 unknown skill on a route: OBSERVE step, no invented gap", () -> {
			Map<String, Object> m = fixture("f2p-ironman-fresh");
			sub(m, "skills").put("coverage", "PARTIAL");
			sub(m, "skills", "xp").remove("Smithing");
			Plan p = checked(m);
			eq(Step.Status.UNKNOWN, p.step("skill:smithing:34").status, "smithing");
			check(p.step("skill:smithing:34").missing.isEmpty(), "gap invented");
		});
	}

	static void membershipTests() throws Exception {
		test("MEM-01 F2P never chooses members-only options; they are shown with the reason", () -> {
			for (String f : List.of("f2p-main-fresh", "f2p-ironman-fresh")) {
				Plan p = checked(fixture(f));
				for (Object v : Json.map(p.summary, "routeChoices").values())
					check(!List.of("opt:nails-sawmill", "opt:plank-members-spawn", "opt:silk-steal").contains(String.valueOf(v)), f + " members route " + v);
				boolean shown = false;
				for (Step.Alternative a : p.step("item:steel-nails").alternatives)
					if (a.id.equals("opt:nails-sawmill")) { shown = true; check(!a.available && a.because.contains("Members"), "reason"); }
				check(shown, "members alternative hidden");
				check(p.step("prep:antifire") == null, "members antifire shown to F2P");
			}
		});
		test("MEM-02 unknown membership: members quests listed as unavailable alternatives", () -> {
			Map<String, Object> m = fixture("members-main-fresh");
			m.put("members", ev("UNKNOWN", null));
			Plan p = checked(m);
			for (String q : plannedQuests(p)) check(!CAT.quest(q).members, "members quest planned: " + q);
			eq(Step.Status.UNKNOWN, p.step("prep:antifire").status, "antifire");
		});
	}

	static void prerequisiteTests() throws Exception {
		test("PRE-01 32+ QP: no quest-point quests, start is ready", () -> {
			Map<String, Object> m = fixture("f2p-main-fresh");
			m.put("questPoints", ev("VERIFIED", 33L));
			Plan p = checked(m);
			eq(Plan.Status.READY_TO_START, p.status, "status");
			check(plannedQuests(p).isEmpty(), "quests planned despite QP met");
			eq(Step.Status.READY, p.step("ds1:start").status, "start");
		});
		test("PRE-02 QP derived from a complete quest list when the total was not read", () -> {
			Map<String, Object> m = fixture("f2p-main-fresh");
			m.remove("questPoints");
			for (Catalog.QuestDef d : CAT.quests()) if (!d.members && !d.partnerRequired) sub(m, "quests", "states").put(d.name, "COMPLETE");
			Plan p = checked(m);
			eq("DERIVED_LOWER_BOUND", Json.str(Json.map(p.summary, "questPoints"), "evidence"), "evidence");
			eq(Plan.Status.READY_TO_START, p.status, "status");
		});
		test("PRE-03 DS1 in progress without stage evidence: stages UNKNOWN, not re-planned from scratch", () -> {
			Map<String, Object> m = fixture("f2p-main-fresh");
			sub(m, "quests", "states").put("Dragon Slayer I", "IN_PROGRESS");
			Plan p = checked(m);
			eq(Plan.Status.IN_PROGRESS, p.status, "status");
			eq(Step.Status.DONE, p.step("qp:gate").status, "qp gate");
			eq(Step.Status.DONE, p.step("ds1:start").status, "start");
			eq(Step.Status.UNKNOWN, p.step("ds1:melzar").status, "stage");
		});
		test("PRE-04 observed stage progress: used items are not re-acquired", () -> {
			Map<String, Object> m = fixture("f2p-main-fresh");
			setCoins(m, 20_000);
			sub(m, "quests", "states").put("Dragon Slayer I", "IN_PROGRESS");
			Map<String, Object> st = ev("VERIFIED", new ArrayList<Object>(List.of("ds1:start", "ds1:thalzar", "ds1:ship")));
			sub(m, "questStages").put("Dragon Slayer I", st);
			Plan p = checked(m);
			for (String id : List.of("item:unfired-bowl", "item:silk", "item:steel-nails", "item:plank", "ds1:thalzar", "ds1:ship"))
				eq(Step.Status.DONE, p.step(id).status, id);
			check(!Json.map(funding(p), "lines").containsKey("Buy the Lady Lumbridge from Klarense"), "ship paid twice");
		});
	}

	static void alternativeTests() throws Exception {
		test("ALT-01 player preference wins over the default route", () -> {
			Map<String, Object> m = fixture("f2p-main-fresh");
			sub(m, "preferences", "choices").put("item:steel-nails", "opt:nails-smith");
			sub(m, "preferences", "choices").put("choice:lozar-piece", "opt:lozar-telegrab");
			Plan p = checked(m);
			eq("opt:nails-smith", route(p, "item:steel-nails"), "nails");
			eq("opt:lozar-telegrab", route(p, "choice:lozar-piece"), "lozar");
			check(p.step("skill:smithing:34") != null && p.step("skill:magic:33") != null, "route skills follow the choice");
		});
		test("ALT-02 an ineligible preference is ignored (Ironman cannot pick GE)", () -> {
			Map<String, Object> m = fixture("f2p-ironman-fresh");
			sub(m, "preferences", "choices").put("item:steel-nails", "opt:nails-ge");
			eq("opt:nails-smith", route(checked(m), "item:steel-nails"), "nails");
		});
		test("ALT-03 partner quests can be excluded; Shield of Arrav only planned if needed", () -> {
			Plan p = checked(fixture("f2p-main-fresh"));
			check(!plannedQuests(p).contains("Shield of Arrav"), "partner quest planned while others suffice");
			Map<String, Object> m = fixture("f2p-main-fresh");
			sub(m, "preferences").put("avoid", new ArrayList<Object>(List.of("PARTNER_QUESTS")));
			Plan q = checked(m);
			for (Step.Alternative a : q.step("qp:gate").alternatives) check(!a.id.equals("quest:shield-of-arrav") || !a.available, "partner quest offered");
		});
		test("ALT-04 every step with options lists alternatives (player choice preserved)", () -> {
			Plan p = checked(fixture("f2p-main-fresh"));
			for (String id : List.of("item:steel-nails", "item:plank", "item:silk", "item:unfired-bowl", "choice:lozar-piece", "qp:gate"))
				check(!p.step(id).alternatives.isEmpty(), id + " has no alternatives");
		});
		test("ALT-05 recommendations are never mandatory", () -> {
			Plan p = checked(fixture("f2p-ironman-fresh"));
			eq(Step.Requirement.RECOMMENDED, p.step("prep:combat-45").requirement, "combat");
			eq(Step.Requirement.RECOMMENDED, p.step("prep:prayer-37").requirement, "prayer");
			eq(Step.Requirement.RECOMMENDED, p.step("prep:equipment").requirement, "equipment");
			for (Step s : p.byPhase(Step.Phase.SKILLS)) eq(Step.Requirement.ROUTE, s.requirement, s.id + " skill is route-specific, not a quest requirement");
		});
	}

	static void xpTests() throws Exception {
		test("XP-01 experience table matches the Wiki values", () -> {
			eq(0L, Xp.forLevel(1), "1"); eq(801L, Xp.forLevel(8), "8"); eq(2411L, Xp.forLevel(15), "15");
			eq(13363L, Xp.forLevel(30), "30"); eq(18247L, Xp.forLevel(33), "33"); eq(20224L, Xp.forLevel(34), "34");
			eq(13034431L, Xp.forLevel(99), "99"); eq(29, Xp.levelFor(12725), "Knight's Sword from 1");
			eq(3, Xp.combatLevel(1, 1, 1, 10, 1, 1, 1), "fresh combat level");
		});
		test("XP-02 F2P Ironman reaches 8 Crafting from quest rewards alone", () -> {
			Plan p = checked(fixture("f2p-ironman-fresh"));
			eq(Step.Status.PLANNED, p.step("skill:crafting:8").status, "crafting");
		});
		test("XP-03 Smithing gap after quest XP is exact (Knight's Sword + Prince Ali)", () -> {
			Plan p = checked(fixture("f2p-ironman-fresh"));
			check(plannedQuests(p).contains("The Knight's Sword"), "Knight's Sword not chosen for a Smithing route");
			long expect = Xp.forLevel(34) - 12725 - (plannedQuests(p).contains("Prince Ali Rescue") ? 500 : 0);
			String miss = p.step("skill:smithing:34").missing.get(0);
			check(miss.startsWith(String.format(java.util.Locale.ROOT, "%,d", expect)), "gap " + miss + " expected " + expect);
		});
		test("XP-05 Ironman item-skill gates: Knight's Sword and Doric's Quest blocked until levels, mains unaffected (defect found 2026-11-28)", () -> {
			Plan iron = checked(fixture("f2p-ironman-fresh"));
			for (String q : List.of("quest:the-knights-sword", "quest:dorics-quest")) {
				Step s = iron.step(q);
				if (s == null) continue;
				eq(Step.Status.BLOCKED, s.status, q + " for a level-3 Ironman");
				check(String.join(" ", s.missing).contains("15"), q + " should name the level");
			}
			check(iron.step("quest:the-knights-sword") != null, "Knight's Sword still planned for its Smithing XP");
			check(String.join(" ", iron.step("skill:smithing:34").how).contains("Train to 15 Smithing first"), "sequencing hint");
			Plan main = checked(fixture("f2p-main-fresh"));
			Step ks = main.step("quest:the-knights-sword");
			if (ks != null) check(ks.status != Step.Status.BLOCKED, "main can buy iron bars");
			Map<String, Object> m = fixture("f2p-ironman-fresh");
			setXp(m, "Smithing", Xp.forLevel(15)); setXp(m, "Mining", Xp.forLevel(15)); setXp(m, "Cooking", Xp.forLevel(10));
			Step ok = checked(m).step("quest:the-knights-sword");
			if (ok != null) eq(Step.Status.READY, ok.status, "unblocked once levels are met");
		});
		test("XP-04 lamps are offered, never silently spent", () -> {
			Plan p = checked(fixture("f2p-ironman-fresh"));
			check(String.join(" ", p.step("skill:smithing:34").how).contains("if you choose"), "lamp choice wording");
			long cur = Json.num(Json.map(p.summary, "combatLevel"), "projectedAfterPlannedQuests");
			check(cur < 45, "combat projection must exclude unallocated lamps");
		});
	}

	static void completionTests() throws Exception {
		test("DONE-01 completed DS1: COMPLETE, one DONE step, nothing to do", () -> {
			Map<String, Object> m = fixture("f2p-main-fresh");
			sub(m, "quests", "states").put("Dragon Slayer I", "COMPLETE");
			Plan p = checked(m);
			eq(Plan.Status.COMPLETE, p.status, "status");
			eq(1, p.steps.size(), "steps");
			eq(null, p.next(), "next");
		});
		test("DONE-02 stale completion still counts (completion cannot be undone)", () -> {
			Map<String, Object> m = fixture("f2p-main-fresh");
			sub(m, "quests").put("stale", true);
			sub(m, "quests", "states").put("Dragon Slayer I", "COMPLETE");
			Plan p = checked(m);
			eq(Plan.Status.COMPLETE, p.status, "status");
			eq(Step.Confidence.STALE, p.steps.get(0).confidence, "confidence");
		});
	}

	static void replayTests() throws Exception {
		Replay r = new Replay(P, 120);
		for (String f : List.of("f2p-main-fresh", "f2p-ironman-fresh", "members-main-fresh", "members-ironman-fresh")) {
			test("REP-" + f + " journey completes without loops or endless earning", () -> {
				Replay.Result res = r.run(Account.fromJson(fixture(f)), null);
				check(res.completed, "stopped: " + res.stopReason + " after " + res.appliedStepIds);
				check(res.earnSteps <= 1, "earned " + res.earnSteps + " times");
				check(res.appliedStepIds.size() <= 60, "too many turns " + res.appliedStepIds.size());
				int firstQuestPointGain = -1;
				for (int i = 0; i < res.appliedStepIds.size(); i++) if (res.appliedStepIds.get(i).startsWith("quest:")) { firstQuestPointGain = i; break; }
				int firstEarn = res.appliedStepIds.indexOf("funding:coins");
				check(firstEarn < 0 || firstQuestPointGain < firstEarn, "earned coins before any quest progress");
			});
		}
		test("REP-unknown journey needs hidden truth; without it the replay stops instead of guessing", () -> {
			Replay.Result res = r.run(Account.fromJson(fixture("unknown-everything")), null);
			check(!res.completed && res.stopReason.contains("observation"), res.stopReason);
		});
		test("REP-reward items feed later routes: members Ironman uses Monk's Friend law runes and never earns (defect found 2026-11-28)", () -> {
			Replay.Result res = r.run(Account.fromJson(fixture("members-ironman-fresh")), null);
			check(res.completed, res.stopReason);
			check(res.appliedStepIds.contains("skill:magic:33"), "telegrab route abandoned: " + res.appliedStepIds);
			eq(0, res.earnSteps, "earn steps");
		});
		test("REP-funded journey never earns", () -> {
			Map<String, Object> m = fixture("f2p-main-fresh");
			setCoins(m, 100_000);
			Replay.Result res = r.run(Account.fromJson(m), null);
			check(res.completed, res.stopReason);
			eq(0, res.earnSteps, "earn steps");
		});
	}
}
