package pf;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;

/**
 * PF-01d. Route discovery from arbitrary supported account states through Dragon Slayer I completion.
 *
 * <p>M: exhaustive matrix. 4 account cells (F2P/members x main/Ironman) x 20 consistent DS1 progress states x 3
 * funding levels x 2 supply levels = 480 closed loops. Each turn the planner proposes, the separate transition
 * interpreter {@link Audit} (no planner state code) checks legality and applies the first step, and the account is
 * re-observed. Elvarg fails once on every supplied lane. A loop must reach the observed goal with no illegal step,
 * no duplicate award, no overdraw, no stage regression and no repeated state.
 *
 * <p>F: seeded fuzz over partially observed, inconsistent-looking and restricted accounts, checking invariants rather
 * than routes. R: targeted replanning when circumstances change. Audit is engine-team code: this is internal
 * consistency evidence, not independent Laboratory evidence.
 */
public final class Pf01dRouteMatrixTests {
    private static final String DS1 = EngineTests.DS1;
    private static final List<String> PIECES = List.of("melzar", "thalzar", "lozar", "ship");
    private static final List<String> CELLS = List.of("f2p-main-fresh", "f2p-ironman-fresh", "members-main-fresh", "members-ironman-fresh");
    private static final Map<String, Long> SUPPLIES = new TreeMap<>(Map.of("item:1540", 1L, "item:960", 3L, "item:1539", 90L,
            "item:2347", 1L, "item:1791", 1L, "item:1907", 1L, "item:950", 1L, "item:301", 1L));
    private static int passed, failed;
    private static final List<Long> micros = new ArrayList<>();
    private static final Map<String, Integer> tally = new TreeMap<>();

    private Pf01dRouteMatrixTests() {}

    private static void check(String id, boolean ok, Object detail) {
        if (ok) { passed++; System.out.println("PASS " + id); }
        else { failed++; System.out.println("FAIL " + id + " :: " + detail); }
    }

    // ---------- frame construction

    static Map<String, Object> copy(Map<String, Object> frame) { return Json.parseObject(Json.write(frame)); }

    /** Highest progress code; see {@link #state}. */
    static final int LAST = 32;

    /**
     * progress: -1 not started; 0..15 bitmask over PIECES (ship bit = bought and repaired); 16 captain hired with a
     * seaworthy ship; 17 Elvarg killed; 18 complete. PF-E02 adds: 19..26 the eight masks without the ship bit but with
     * the ship bought; 27 on Crandor, wall unopened; 28 back on the mainland after a failed fight with the wall open;
     * 29 back on the mainland after a failed fight without the wall (ship wrecked). PF-E02-R1 adds partial hulls:
     * 30 and 31 three pieces done with the ship bought and one or two patches applied; 32 the wreck of 29 with two
     * patches re-applied. Hull progress is observed as state:ds1:hull-patches (0-3).
     */
    static Map<String, Object> state(String cell, int progress, long coins, boolean supplied) throws Exception {
        Map<String, Object> frame = copy(EngineTests.read(cell));
        Map<String, Object> facts = EngineTests.facts(frame);
        if (progress >= 0) {
            boolean bought = false;
            int mask;
            if (progress <= 15) mask = progress;
            else if (progress >= 19 && progress <= 26) {
                int k = progress - 19;
                mask = (k & 7);  // melzar, thalzar, lozar bits; ship bit stays 0
                bought = true;
            } else if (progress == 30 || progress == 31) {
                mask = 7;
                bought = true;
            } else mask = 15;
            boolean captain = progress == 16 || progress == 17 || progress == 18 || (progress >= 27 && progress <= 29) || progress == 32;
            boolean elvarg = progress == 17 || progress == 18;
            facts.put("qp", EngineTests.verified(32));
            facts.put("stage:ds1:start", EngineTests.verified(1));
            for (int i = 0; i < PIECES.size(); i++) facts.put("stage:ds1:" + PIECES.get(i), EngineTests.verified((mask >> i) & 1));
            boolean repaired = ((mask >> 3) & 1) == 1;
            facts.put("stage:ds1:ship-bought", EngineTests.verified(bought || repaired ? 1 : 0));
            facts.put("stage:ds1:f2p-planks", EngineTests.verified(0));
            facts.put("stage:ds1:captain", EngineTests.verified(captain ? 1 : 0));
            facts.put("stage:ds1:elvarg", EngineTests.verified(elvarg ? 1 : 0));
            facts.put("stage:ds1:finish", EngineTests.verified(progress == 18 ? 1 : 0));
            facts.put(DS1, EngineTests.verified(progress == 18 ? 1 : 0));
            boolean wall = progress == 17 || progress == 18 || progress == 28;
            long hull;
            boolean onIsland = progress == 17 || progress == 27;
            if (progress == 30) hull = 1;
            else if (progress == 31 || progress == 32) hull = 2;
            else hull = (repaired && !captain) || progress == 16 ? 3 : 0;
            facts.put("stage:ds1:crandor-wall", EngineTests.verified(wall ? 1 : 0));
            facts.put("state:ds1:on-crandor", EngineTests.verified(onIsland ? 1 : 0));
            facts.put("state:ds1:hull-patches", EngineTests.verified(hull));
        }
        Map<String, Long> bank = new TreeMap<>();
        if (supplied) bank.putAll(SUPPLIES);
        setHoldings(frame, bank, coins);
        return frame;
    }

    static void setHoldings(Map<String, Object> frame, Map<String, Long> items, long coins) {
        Map<String, Long> bank = new TreeMap<>(items);
        if (coins > 0) bank.put("item:995", coins); else bank.remove("item:995");
        EngineTests.items(frame, "bank", "COMPLETE", bank);
        EngineTests.items(frame, "inventory", "COMPLETE", Map.of());
        EngineTests.items(frame, "equipment", "COMPLETE", Map.of());
        EngineTests.fact(frame, "gp", coins);
    }

    // ---------- closed loop

    static final class Loop {
        boolean complete;
        int turns, failures;
        String stop = "";
        final List<String> actions = new ArrayList<>();
    }

    /** Independent re-observation of the account after one interpreted step (complete containers). */
    static Map<String, Object> observeAfter(Map<String, Object> frame, Snapshot input, Audit oracle) {
        Map<String, Object> next = copy(frame);
        // PF-E02: the observer reports the DS1 cells it can see, including zeros the engine derived for this frame.
        EngineTests.CATALOG.derivedIncomplete(input).forEach((id, q) -> EngineTests.fact(next, id, q.lower));
        Map<String, Long> holdings = new TreeMap<>();
        input.values.forEach((id, q) -> { if (id.startsWith("item:") && !id.equals("item:995")) holdings.put(id, q.lower); });
        Map<String, Long> changed = oracle.changed();
        changed.forEach((id, value) -> {
            if (id.startsWith("item:")) holdings.put(id, value);
            else if (!id.equals("gp")) EngineTests.fact(next, id, value);
        });
        holdings.values().removeIf(v -> v == 0);
        setHoldings(next, holdings, oracle.value("gp"));
        next.put("revision", input.revision + 1);
        return next;
    }

    static Loop run(Map<String, Object> initial, boolean failElvargOnce, int cap) {
        Loop loop = new Loop();
        Map<String, Object> frame = copy(initial);
        Set<String> seen = new HashSet<>();
        Set<String> awarded = new HashSet<>();
        boolean failedOnce = false;
        Map<String, Long> stages = new TreeMap<>();
        for (int turn = 0; turn < cap; turn++) {
            loop.turns = turn;
            Snapshot input = new Snapshot(frame);
            for (String s : List.of("start", "melzar", "thalzar", "lozar", "ship-bought", "ship", "captain", "crandor-wall", "elvarg", "finish")) {
                long now = input.read("stage:ds1:" + s).lower;
                Long before = stages.put(s, now);
                if (before != null && now < before) { loop.stop = "stage regressed " + s; return loop; }
            }
            long t0 = System.nanoTime();
            Planner.Result plan = EngineTests.PLANNER.plan(input, DS1);
            micros.add((System.nanoTime() - t0) / 1000);
            if (plan.status == Planner.Status.COMPLETE) { loop.complete = input.read(DS1).lower == 1; loop.stop = "COMPLETE"; return loop; }
            if (plan.steps.isEmpty()) { loop.stop = plan.status + " " + plan.reasons; return loop; }
            if ("FEASIBLE".equals(plan.feasibility)) {
                try { Audit.verify(input, plan); }
                catch (AssertionError e) { loop.stop = "forecast route illegal: " + e.getMessage(); return loop; }
                if (plan.basis != Planner.Basis.ROUTE) { loop.stop = "feasible but not route basis"; return loop; }
            }
            Planner.Step step = plan.steps.get(0);
            // A failed attempt is part of the observed state (the ledger appends its receipt), so a retry after an
            // observed failure is a state change; a repeat with no new observation is not.
            String key = Json.write(frame.get("facts")) + Json.write(frame.get("containers")) + step.action.id + "#" + loop.failures;
            if (!seen.add(key)) { loop.stop = "repeat without state change: " + step.action.id; return loop; }
            boolean succeed = !(failElvargOnce && !failedOnce && step.action.id.equals("ds1:elvarg"));
            Audit oracle = new Audit(input);
            try { oracle.apply(step, succeed); }
            catch (AssertionError e) { loop.stop = "illegal first step " + step.action.id + ": " + e.getMessage(); return loop; }
            if (!succeed) { failedOnce = true; loop.failures++; }
            if (succeed && !step.action.once.isEmpty() && !awarded.add(step.action.once)) { loop.stop = "duplicate award " + step.action.once; return loop; }
            if (oracle.value("gp") < 0) { loop.stop = "negative gp"; return loop; }
            loop.actions.add(step.action.id + (succeed ? "" : "(FAILED)"));
            frame = observeAfter(frame, input, oracle);
        }
        loop.stop = "turn cap";
        return loop;
    }

    // ---------- M: matrix

    static void matrix() throws Exception {
        int cases = 0, complete = 0;
        long[] coinsLevels = {-1, 0, 50_000};
        List<String> problems = new ArrayList<>();
        Map<String, Integer> turnsMax = new TreeMap<>();
        for (String cell : CELLS) {
            for (int progress = -1; progress <= LAST; progress++) {
                for (long coinsLevel : coinsLevels) {
                    for (boolean supplied : new boolean[] {false, true}) {
                        long coins = coinsLevel < 0 ? new Snapshot(EngineTests.read(cell)).read("gp").lower : coinsLevel;
                        Map<String, Object> frame = state(cell, progress, coins, supplied);
                        Loop loop = run(frame, supplied, 160);
                        cases++;
                        String label = cell + " p" + progress + " gp" + coins + (supplied ? " supplied" : "");
                        if (loop.complete) complete++;
                        else problems.add(label + " -> " + loop.stop + " after " + loop.actions);
                        if (supplied && progress != 17 && progress != 18 && loop.complete && loop.failures != 1)
                            problems.add(label + " -> Elvarg failure not exercised");
                        turnsMax.merge(cell, loop.turns, Math::max);
                        tally.merge(cell + (loop.complete ? " complete" : " stopped"), 1, Integer::sum);
                    }
                }
            }
        }
        int expected = CELLS.size() * (LAST + 2) * 3 * 2;
        check("PF1D-M01 " + expected + " closed loops from every consistent DS1 state reach the observed goal", complete == cases && cases == expected,
                complete + "/" + cases + " " + problems.subList(0, Math.min(5, problems.size())));
        check("PF1D-M02 no illegal step, duplicate award, overdraw, stage regression or repeat on any loop", problems.isEmpty(),
                problems.subList(0, Math.min(5, problems.size())));
        System.out.println("     matrix max turns per cell " + turnsMax);
    }

    // ---------- F: fuzz

    static final List<String> F2P_QUESTS = new ArrayList<>();

    static Map<String, Object> randomFrame(Random r) throws Exception {
        String cell = CELLS.get(r.nextInt(CELLS.size()));
        int progress = r.nextInt(4) == 0 ? -1 + r.nextInt(LAST + 2) : -1;
        long coins = r.nextInt(3) == 0 ? 0 : (long) r.nextInt(30_000);
        Map<String, Object> frame = state(cell, progress, coins, r.nextBoolean());
        Map<String, Object> facts = EngineTests.facts(frame);
        if (progress < 0) {
            long qp = 1;
            for (String q : F2P_QUESTS) {
                if (r.nextInt(3) != 0) continue;
                Catalog.Action a = EngineTests.CATALOG.actions.get(q);
                facts.put(a.once, EngineTests.verified(1));
                qp += a.grants.getOrDefault("qp", 0L);
            }
            facts.put("qp", EngineTests.verified(qp));
        }
        for (String skill : List.of("xp:mining", "xp:smithing", "xp:crafting", "xp:magic", "xp:cooking", "xp:thieving"))
            if (r.nextInt(3) == 0) facts.put(skill, EngineTests.verified((long) r.nextInt(40_000)));
        // Evidence degradation: each independently.
        if (r.nextInt(8) == 0) frame.remove("membership");
        if (r.nextInt(8) == 0) frame.remove("accountType");
        if (r.nextInt(8) == 0) frame.remove("world");
        if (r.nextInt(6) == 0) facts.remove(List.of("stage:ds1:start", "stage:ds1:melzar", "stage:ds1:thalzar", "stage:ds1:lozar",
                "stage:ds1:ship", "stage:ds1:captain", "stage:ds1:elvarg", "stage:ds1:ship-bought", "stage:ds1:crandor-wall",
                "state:ds1:on-crandor", "state:ds1:hull-patches").get(r.nextInt(11)));
        if (r.nextInt(6) == 0) facts.remove("price:" + List.of("1539", "960", "1540", "950", "1791").get(r.nextInt(5)));
        if (r.nextInt(6) == 0) {
            Map<String, Object> bank = new TreeMap<>(Catalog.object(Catalog.object(frame.get("containers")).get("bank")));
            bank.put("coverage", "PARTIAL");
            Catalog.object(frame.get("containers")).put("bank", bank);
            facts.put("gp", Map.of("status", "PARTIAL", "value", coins));
        }
        if (r.nextInt(10) == 0) frame.put("questCoverage", "PARTIAL");
        if (r.nextInt(10) == 0) {
            Map<String, Object> prefs = new TreeMap<>();
            prefs.put("avoidMarket", true);
            prefs.put("allowWilderness", r.nextBoolean());
            frame.put("preferences", prefs);
        }
        return frame;
    }

    static void fuzz(Interface api) throws Exception {
        for (Catalog.Action a : EngineTests.CATALOG.actions.values())
            if (a.kind.equals("QUEST") && a.access.equals("ANY") && a.mode.equals("ANY") && a.id.startsWith("quest:")) F2P_QUESTS.add(a.id);
        Random r = new Random(20261203L);
        int n = 600, offers = 0, feasible = 0, invalid = 0, nondeterministic = 0, certaintyErrors = 0, readyMembersOffWorld = 0;
        List<String> problems = new ArrayList<>();
        Map<String, Integer> statuses = new TreeMap<>();
        for (int i = 0; i < n; i++) {
            Map<String, Object> frame = randomFrame(r);
            Snapshot input;
            try { input = new Snapshot(frame); }
            catch (IllegalArgumentException rejected) { statuses.merge("INPUT_REJECTED", 1, Integer::sum); continue; }
            long t0 = System.nanoTime();
            Planner.Result plan = EngineTests.PLANNER.plan(input, DS1);
            micros.add((System.nanoTime() - t0) / 1000);
            statuses.merge(plan.status.name(), 1, Integer::sum);
            if (plan.expansions > Planner.MAX_EXPANSIONS) problems.add(i + " expansions " + plan.expansions);
            if (!Json.write(plan.json()).equals(Json.write(EngineTests.PLANNER.plan(new Snapshot(frame), DS1).json()))) nondeterministic++;
            boolean observedComplete = input.read(DS1).lower >= 1;
            if (observedComplete != (plan.status == Planner.Status.COMPLETE)) problems.add(i + " COMPLETE mismatch");
            if (!plan.steps.isEmpty()) {
                offers++;
                Snapshot derived = input.withDerived(EngineTests.CATALOG.derivedIncomplete(input));
                try { new Audit(derived).apply(plan.steps.get(0), true); }
                catch (AssertionError e) { invalid++; problems.add(i + " first step " + plan.steps.get(0).action.id + ": " + e.getMessage()); }
                if (plan.status == Planner.Status.READY && plan.steps.get(0).action.access.equals("MEMBERS") && !input.world.equals("MEMBERS"))
                    readyMembersOffWorld++;
            }
            if ("FEASIBLE".equals(plan.feasibility)) {
                feasible++;
                Snapshot derived = input.withDerived(EngineTests.CATALOG.derivedIncomplete(input));
                try { Audit.verify(derived, plan); }
                catch (AssertionError e) { invalid++; problems.add(i + " route: " + e.getMessage()); }
            }
            Map<String, Object> reply = api.response("f" + i, DS1, input, plan, Planner.Limits.DEFAULT);
            String certainty = (String) reply.get("certainty");
            boolean hasChance = false;
            for (Object row : (List<?>) reply.get("route")) hasChance |= !"DETERMINISTIC".equals(((Map<?, ?>) row).get("outcome"));
            if ("GUARANTEED".equals(certainty) || ("FEASIBLE".equals(plan.feasibility) && hasChance && !"PROBABILISTIC".equals(certainty)))
                certaintyErrors++;
        }
        check("PF1D-F01 fuzz 600 seeded partial/restricted accounts: no illegal first step or forecast route", invalid == 0,
                problems.subList(0, Math.min(5, problems.size())));
        check("PF1D-F02 fuzz: COMPLETE iff goal observed; expansions within cap", problems.stream().noneMatch(p -> p.contains("COMPLETE") || p.contains("expansions")), problems);
        check("PF1D-F03 fuzz: identical input gives byte-identical plan", nondeterministic == 0, nondeterministic);
        check("PF1D-F04 fuzz: probabilistic or variable routes are never CONDITIONAL or GUARANTEED", certaintyErrors == 0, certaintyErrors);
        check("PF1D-F05 fuzz: no READY members action off a verified members world", readyMembersOffWorld == 0, readyMembersOffWorld);
        System.out.println("     fuzz statuses " + statuses + " offers " + offers + " feasible " + feasible);
    }

    // ---------- R: replanning

    static List<String> ids(Planner.Result p) { return EngineTests.ids(p); }

    static void replanning() throws Exception {
        // R01 membership lapses mid-journey: the route switches to F2P methods with no members action.
        Map<String, Object> members = state("members-main-fresh", 0b0001, 30_000, false);
        Planner.Result before = EngineTests.plan(members, DS1);
        boolean usedMembers = false;
        for (Planner.Step s : before.steps) usedMembers |= s.action.access.equals("MEMBERS");
        Map<String, Object> lapsed = copy(members);
        lapsed.put("membership", EngineTests.verified("F2P"));
        lapsed.put("world", EngineTests.verified("F2P"));
        lapsed.put("revision", 2);
        Planner.Result after = EngineTests.plan(lapsed, DS1);
        boolean anyMembers = false;
        for (Planner.Step s : after.steps) anyMembers |= s.action.access.equals("MEMBERS");
        check("PF1D-R01 membership lapse mid-journey replans onto F2P methods", usedMembers && !anyMembers && "FEASIBLE".equals(after.feasibility),
                ids(before) + " -> " + ids(after));
        Loop lapsedLoop = run(lapsed, false, 120);
        check("PF1D-R01b lapsed account still completes in closed loop", lapsedLoop.complete, lapsedLoop.stop);

        // R02 supplies depleted (stolen/dropped/used elsewhere): re-acquire before Thalzar, never offer Thalzar first.
        Map<String, Object> stocked = state("f2p-main-fresh", 0b0000, 20_000, true);
        Map<String, Long> depleted = new TreeMap<>(SUPPLIES);
        depleted.remove("item:950");
        depleted.remove("item:1791");
        Map<String, Object> lost = copy(stocked);
        setHoldings(lost, depleted, 20_000);
        Planner.Result replanned = EngineTests.plan(lost, DS1);
        List<String> route = ids(replanned);
        int thalzar = route.indexOf("ds1:thalzar");
        boolean silkFirst = false, bowlFirst = false;
        for (int i = 0; i < Math.max(0, thalzar); i++) {
            silkFirst |= route.get(i).startsWith("opt:silk");
            bowlFirst |= route.get(i).startsWith("opt:bowl");
        }
        check("PF1D-R02 depleted supplies are re-acquired before the stage that consumes them", thalzar > 0 && silkFirst && bowlFirst, route);

        // R03 market price rises past the budget: no overdraw; the plan changes method or funds the gap.
        Map<String, Object> pricey = state("members-main-fresh", 0b0111, 2_500, false);
        EngineTests.fact(pricey, "price:960", 5_000);
        EngineTests.fact(pricey, "price:1539", 5_000);
        Planner.Result p3 = EngineTests.plan(pricey, DS1);
        boolean gePlank = ids(p3).contains("opt:plank-ge") || ids(p3).contains("opt:nails-ge");
        boolean ok3 = "FEASIBLE".equals(p3.feasibility) && !gePlank;
        if (ok3) Audit.verify(new Snapshot(pricey), p3);
        check("PF1D-R03 price spike (PF01D-F1): no 450k market nails funded by dozens of earning sessions when 270 GP sawmill nails exist",
                ok3, p3.expansions + " expansions " + ids(p3));

        // R04 new observation contradicts forecast: stage observed done elsewhere is never redone.
        Map<String, Object> elsewhere = state("f2p-ironman-fresh", 0b0000, 20_000, true);
        EngineTests.fact(elsewhere, "stage:ds1:lozar", 1);
        check("PF1D-R04 a stage completed outside the plan is not repeated", !ids(EngineTests.plan(elsewhere, DS1)).contains("opt:lozar-pay")
                && !ids(EngineTests.plan(elsewhere, DS1)).contains("opt:lozar-telegrab"), ids(EngineTests.plan(elsewhere, DS1)));

        // R05 account switch: a session never accepts another account's frame or an older revision.
        Snapshot.Session session = new Snapshot.Session("fixture", "test-members-main-fresh");
        Map<String, Object> mine = state("members-main-fresh", -1, 100, false);
        Map<String, Object> other = copy(mine);
        other.put("account", "someone-else");
        Map<String, Object> older = copy(mine);
        boolean first = session.accept(new Snapshot(mine));
        older.put("revision", 0);
        check("PF1D-R05 account switch and stale revision refused by the session fence",
                first && !session.accept(new Snapshot(other)) && !session.accept(new Snapshot(older)), "");

        // R06 deterministic bounds: a low node cap cuts the search the same way every time and says so.
        Snapshot fresh = new Snapshot(state("f2p-ironman-fresh", -1, 25, false));
        Planner.Result a = EngineTests.PLANNER.plan(fresh, DS1, new Planner.Limits(60, 0));
        Planner.Result b = EngineTests.PLANNER.plan(fresh, DS1, new Planner.Limits(60, 0));
        check("PF1D-R06 node cap: deterministic SEARCH_BUDGET cut-off reported as EXPANSIONS",
                a.capped && "EXPANSIONS".equals(a.cutoff) && a.expansions <= 60 && Json.write(a.json()).equals(Json.write(b.json()))
                        && !"FEASIBLE".equals(a.feasibility), a.cutoff + " " + a.expansions + " " + a.feasibility);
        Planner.Result full = EngineTests.PLANNER.plan(fresh, DS1);
        check("PF1D-R06b default limits reproduce the unbounded-call plan exactly",
                Json.write(full.json()).equals(Json.write(EngineTests.PLANNER.plan(fresh, DS1, Planner.Limits.DEFAULT).json()))
                        && "NONE".equals(full.cutoff), full.cutoff);
        boolean rejected = false;
        try { new Planner.Limits(Planner.MAX_EXPANSIONS + 1, 0); } catch (IllegalArgumentException e) { rejected = true; }
        check("PF1D-R06c limits can only lower the node cap", rejected, "");

        // R07 partially completed quest with missing stage evidence: ask for it rather than guess.
        Map<String, Object> unseen = state("members-main-fresh", 0b1111, 5_000, true);
        EngineTests.facts(unseen).remove("stage:ds1:captain");
        Planner.Result p7 = EngineTests.PLANNER.plan(new Snapshot(unseen), DS1);
        boolean asks = false;
        for (String reason : p7.feasibilityReasons) asks |= reason.startsWith("observe stage:ds1:captain");
        check("PF1D-R07 all pieces done, captain unobserved: no captain offer without evidence; asks for it",
                !ids(p7).contains("ds1:captain") && asks, ids(p7) + " " + p7.feasibilityReasons);

        // R08 F2P account never receives a members method anywhere in its route, from any progress state.
        boolean leak = false;
        for (int progress = -1; progress <= LAST; progress++)
            for (Planner.Step s : EngineTests.plan(state("f2p-main-fresh", progress, 0, false), DS1).steps)
                leak |= s.action.access.equals("MEMBERS");
        check("PF1D-R08 F2P routes contain no members action in any progress state", !leak, "");

        // R09 Ironman routes contain no market action in any progress state.
        boolean market = false;
        for (String cell : List.of("f2p-ironman-fresh", "members-ironman-fresh"))
            for (int progress = -1; progress <= LAST; progress++)
                for (Planner.Step s : EngineTests.plan(state(cell, progress, 50_000, false), DS1).steps)
                    market |= !s.action.priceKey.isEmpty() || s.action.mode.equals("MAIN");
        check("PF1D-R09 Ironman routes contain no market or main-only action in any progress state", !market, "");
    }

    static void timing() {
        long[] sorted = micros.stream().mapToLong(Long::longValue).sorted().toArray();
        if (sorted.length == 0) return;
        long p50 = sorted[sorted.length / 2], p95 = sorted[(int) (sorted.length * 0.95)], max = sorted[sorted.length - 1];
        System.out.println("     in-process plan timing (JIT warm after the first loops): n=" + sorted.length + " p50=" + p50
                + "us p95=" + p95 + "us max=" + max + "us");
        check("PF1D-T01 every plan finished under 2 s (expansion-bounded)", max < 2_000_000, max);
    }

    public static void main(String[] args) throws Exception {
        byte[] bytes = Main.catalogBytes();
        Catalog catalog = EngineTests.CATALOG;
        Interface api = new Interface(catalog, Main.model(catalog, bytes), Main.digest(bytes), Main.digest(Main.modelBytes()));
        matrix();
        fuzz(api);
        replanning();
        timing();
        System.out.println("     outcomes " + tally);
        System.out.println(passed + " PF-01d route checks passed, " + failed + " failed.");
        if (failed > 0) System.exit(1);
    }
}
