package pf;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * PF-E02-R1: partial hull repair. The independent Laboratory (dev/pathfinder-lab@a11d086, PF-L04 receipt,
 * supplemental public probe e02-only-one-patch-left) found that with two of three hull patches applied and the
 * materials for the last patch in hand, PF-E02 kept recommending mining: binary seaworthiness hid the remaining work.
 * Rules (Laboratory PF-L04 "Rules used for verification", OSRS Wiki Dragon Slayer I): each patch consumes one plank
 * and 30 steel nails, a hammer is required and kept, only the remaining patches are charged, the crash on arrival
 * ends seaworthiness.
 */
public final class Pfe02r1HullTests {
    private static int passed, failed;

    private Pfe02r1HullTests() {}

    private static void check(String id, boolean ok, Object detail) {
        if (ok) { passed++; System.out.println("PASS " + id); }
        else { failed++; System.out.println("FAIL " + id + " :: " + detail); }
    }

    static final String HULL = "state:ds1:hull-patches", SEAWORTHY = "state:ds1:seaworthy";
    static final String PLANK = "item:960", NAILS = "item:1539", HAMMER = "item:2347";

    /** Map pieces done, ship bought, captain not hired, on the mainland, wall closed; hull as given (null = unobserved). */
    static Map<String, Object> bought(String cell, Long hull, long coins, Map<String, Long> bank) throws Exception {
        Map<String, Object> f = Pf01dRouteMatrixTests.state(cell, 0b0111, coins, false);
        Pf01dRouteMatrixTests.setHoldings(f, bank, coins);
        Map<String, Object> facts = EngineTests.facts(f);
        facts.remove(SEAWORTHY);
        facts.remove(HULL);
        EngineTests.fact(f, "stage:ds1:ship-bought", 1);
        if (hull != null) {
            EngineTests.fact(f, HULL, hull);
            EngineTests.fact(f, "stage:ds1:ship", hull == 3 ? 1 : 0);
        }
        return f;
    }

    static List<String> ids(Planner.Result p) { return EngineTests.ids(p); }

    static Planner.Step step(Planner.Result p, String id) {
        for (Planner.Step s : p.steps) if (s.action.id.equals(id)) return s;
        return null;
    }

    static boolean acquires(Planner.Result p) {
        for (Planner.Step s : p.steps)
            if (s.action.grants.containsKey(PLANK) || s.action.grants.containsKey(NAILS) || s.action.id.startsWith("mine:")
                    || s.action.id.startsWith("smelt:") || s.action.id.startsWith("train:")) return true;
        return false;
    }

    public static void main(String[] args) throws Exception {
        Map<String, Long> lastPatch = new TreeMap<>(Map.of(PLANK, 1L, NAILS, 30L, HAMMER, 1L, "item:1540", 1L));

        // H01: the Laboratory's one-patch-left probe shape (Ironman, no GP, two patches applied, one patch of stock).
        Planner.Result one = EngineTests.plan(bought("members-ironman-fresh", 2L, 0, lastPatch), EngineTests.DS1);
        Planner.Step repair = step(one, "ds1:ship");
        check("PFE02R1-H01 two patches applied, stock for the last: repair is offered first, nothing acquired",
                one.status == Planner.Status.READY && repair != null && one.steps.get(0) == repair && !acquires(one)
                        && "FEASIBLE".equals(one.feasibility), one.status + " " + ids(one));
        check("PFE02R1-H02 the remaining repair consumes exactly one plank and 30 nails; the hammer is required, not consumed",
                repair != null && repair.spend.equals(Map.of(PLANK, 1L, NAILS, 30L)) && repair.need.getOrDefault(HAMMER, 0L) == 1
                        && repair.forecast.getOrDefault(HULL, 0L) == 1, repair == null ? null : repair.spend + " " + repair.need);

        // H03: zero to three patches already applied: the repair charges exactly the remainder.
        List<String> wrong = new ArrayList<>();
        Map<String, Long> plenty = new TreeMap<>(Map.of(PLANK, 3L, NAILS, 90L, HAMMER, 1L, "item:1540", 1L));
        for (long h = 0; h <= 3; h++) {
            Planner.Result p = EngineTests.plan(bought("members-main-fresh", h, 5_000, plenty), EngineTests.DS1);
            Planner.Step s = step(p, "ds1:ship");
            long remaining = 3 - h;
            boolean ok = h == 3 ? s == null && "FEASIBLE".equals(p.feasibility) && !acquires(p)
                    : s != null && s.spend.equals(Map.of(PLANK, remaining, NAILS, 30 * remaining)) && !acquires(p);
            if (!ok) wrong.add(h + " -> " + (s == null ? null : s.spend) + " " + ids(p));
        }
        check("PFE02R1-H03 zero, one, two and three patches applied: exactly the remaining patches are charged", wrong.isEmpty(), wrong);
        Planner.Result short1 = EngineTests.plan(bought("members-main-fresh", 1L, 20_000, Map.of(PLANK, 1L, NAILS, 30L, HAMMER, 1L)),
                EngineTests.DS1);
        Planner.Step s1 = step(short1, "ds1:ship");
        long nailsBought = 0, plankSteps = 0;
        for (Planner.Step s : short1.steps) {
            nailsBought += s.forecast.getOrDefault(NAILS, 0L);
            if (s.forecast.getOrDefault(PLANK, 0L) > 0) plankSteps++;
        }
        // Planks come in method-sized lots (a spawn trip yields three), so the check is one plank acquisition and
        // exactly the 30 missing nails, against the old behaviour of sourcing two patches (60 nails).
        check("PFE02R1-H04 one patch applied, one patch of stock: acquires only the one missing patch",
                s1 != null && s1.spend.equals(Map.of(PLANK, 2L, NAILS, 60L)) && nailsBought == 30 && plankSteps == 1, ids(short1));

        // H05: unknown, stale and conflicting evidence stays unresolved.
        Planner.Result unknown = EngineTests.plan(bought("members-ironman-fresh", null, 0, lastPatch), EngineTests.DS1);
        boolean asks = false;
        for (String r : unknown.feasibilityReasons) asks |= r.startsWith("observe " + HULL);
        check("PFE02R1-H05 hull progress unobserved after purchase: no repair offer; asks for hull progress",
                step(unknown, "ds1:ship") == null || unknown.status != Planner.Status.READY, unknown.status + " " + ids(unknown));
        check("PFE02R1-H05b the request names the hull progress fact", asks, unknown.feasibilityReasons);
        Map<String, Object> stale = bought("members-ironman-fresh", 2L, 0, lastPatch);
        EngineTests.facts(stale).put(HULL, Map.of("status", "STALE", "value", 2));
        Planner.Result staleP = EngineTests.plan(stale, EngineTests.DS1);
        check("PFE02R1-H06 stale hull progress is not used: no READY repair", !(staleP.status == Planner.Status.READY
                && "ds1:ship".equals(staleP.steps.isEmpty() ? null : staleP.steps.get(0).action.id)), staleP.status + " " + ids(staleP));
        Planner.Result over = EngineTests.plan(bought("members-main-fresh", 4L, 5_000, plenty), EngineTests.DS1);
        Map<String, Object> contradiction = bought("members-main-fresh", 2L, 5_000, plenty);
        EngineTests.fact(contradiction, SEAWORTHY, 1);
        Planner.Result contra = EngineTests.plan(contradiction, EngineTests.DS1);
        check("PFE02R1-H07 four patches, or seaworthy with two patches, is CONFLICT", over.status == Planner.Status.CONFLICT
                && contra.status == Planner.Status.CONFLICT, over.status + " / " + contra.status);

        // H08: compatibility: an observer that reports only seaworthiness (PF-L04 shape) still sails a repaired ship.
        Map<String, Object> legacy = bought("members-main-fresh", null, 5_000, plenty);
        EngineTests.fact(legacy, "stage:ds1:ship", 1);
        EngineTests.fact(legacy, SEAWORTHY, 1);
        List<String> legacyRoute = ids(EngineTests.plan(legacy, EngineTests.DS1));
        check("PFE02R1-H08 seaworthy=1 without hull progress is read as three patches (compatible observation)",
                !legacyRoute.contains("ds1:ship") && legacyRoute.contains("ds1:sail") && !legacyRoute.contains("ds1:repair-again"), legacyRoute);

        // H09: recovery after a wreck with one patch already re-applied: repair-again charges the remaining two.
        Map<String, Object> wreck = Pf01dRouteMatrixTests.state("f2p-ironman-fresh", 16, 0, false);
        Pf01dRouteMatrixTests.setHoldings(wreck, plenty, 0);
        EngineTests.facts(wreck).remove(SEAWORTHY);
        EngineTests.fact(wreck, "stage:ds1:ship-bought", 1);
        EngineTests.fact(wreck, "stage:ds1:crandor-wall", 0);
        EngineTests.fact(wreck, "state:ds1:on-crandor", 0);
        EngineTests.fact(wreck, HULL, 1);
        Planner.Result recover = EngineTests.plan(wreck, EngineTests.DS1);
        Planner.Step again = step(recover, "ds1:repair-again");
        check("PFE02R1-H09 wrecked, one patch re-applied: repair again charges two patches, then sail",
                again != null && again.spend.equals(Map.of(PLANK, 2L, NAILS, 60L)) && ids(recover).indexOf("ds1:sail") > ids(recover).indexOf("ds1:repair-again"),
                ids(recover));

        // H10-H12: ledger accounting for the remaining patches.
        Map<String, Object> frame = bought("members-ironman-fresh", 2L, 0, lastPatch);
        Ledger ledger = new Ledger(EngineTests.CATALOG);
        Ledger.Decision ok = ledger.apply(frame, receipt("ds1:ship", "r1", Map.of(PLANK, 1, NAILS, 30), Map.of("stage:ds1:ship", 1, HULL, 1),
                Map.of(PLANK, 1L, NAILS, 30L, "stage:ds1:ship", 0L, HULL, 2L), Map.of(PLANK, 0L, NAILS, 0L, "stage:ds1:ship", 1L, HULL, 3L)));
        Ledger.Decision tooMuch = ledger.apply(bought("members-main-fresh", 2L, 0, plenty), receipt("ds1:ship", "r2",
                Map.of(PLANK, 3, NAILS, 90), Map.of("stage:ds1:ship", 1, HULL, 1),
                Map.of(PLANK, 3L, NAILS, 90L, "stage:ds1:ship", 0L, HULL, 2L), Map.of(PLANK, 0L, NAILS, 0L, "stage:ds1:ship", 1L, HULL, 3L)));
        Ledger.Decision overfill = ledger.apply(frame, receipt("ds1:ship", "r3", Map.of(PLANK, 1, NAILS, 30), Map.of("stage:ds1:ship", 1, HULL, 2),
                Map.of(PLANK, 1L, NAILS, 30L, "stage:ds1:ship", 0L, HULL, 2L), Map.of(PLANK, 0L, NAILS, 0L, "stage:ds1:ship", 1L, HULL, 4L)));
        check("PFE02R1-H10 ledger accepts exactly the remaining patch and moves hull 2 -> 3",
                ok.verdict == Ledger.Verdict.ACCEPTED && ok.frame != null
                        && Pf01dRouteMatrixTests.copy(ok.frame) != null && new Snapshot(ok.frame).read(HULL).lower == 3
                        && new Snapshot(ok.frame).read(PLANK).lower == 0, ok.verdict + " " + ok.reason);
        check("PFE02R1-H11 ledger refuses charging three patches when two are applied, and a hull above three",
                tooMuch.verdict == Ledger.Verdict.REJECTED && overfill.verdict == Ledger.Verdict.REJECTED,
                tooMuch.verdict + " " + tooMuch.reason + " / " + overfill.verdict + " " + overfill.reason);
        Ledger.Decision blind = ledger.apply(bought("members-ironman-fresh", null, 0, lastPatch), receipt("ds1:ship", "r4",
                Map.of(PLANK, 1, NAILS, 30), Map.of("stage:ds1:ship", 1, HULL, 1),
                Map.of(PLANK, 1L, NAILS, 30L, "stage:ds1:ship", 0L), Map.of(PLANK, 0L, NAILS, 0L, "stage:ds1:ship", 1L)));
        check("PFE02R1-H12 ledger with unobserved hull progress needs evidence, not a guess", blind.verdict == Ledger.Verdict.NEEDS_EVIDENCE,
                blind.verdict + " " + blind.reason);

        // H13: closed loop from each partial state through quest completion (shared transition interpreter).
        List<String> loops = new ArrayList<>();
        for (long h = 0; h <= 2; h++) {
            Pf01dRouteMatrixTests.Loop loop = Pf01dRouteMatrixTests.run(bought("f2p-ironman-fresh", h, 0,
                    Map.of(PLANK, 3 - h, NAILS, 30 * (3 - h), HAMMER, 1L, "item:1540", 1L)), true, 80);
            boolean extra = loop.actions.stream().anyMatch(id -> id.startsWith("mine:") || id.startsWith("smelt:")
                    || id.startsWith("opt:plank") || id.startsWith("opt:nails") || id.startsWith("gather:") || id.startsWith("train:"));
            if (!loop.complete || extra) loops.add(h + ": " + loop.stop + " " + loop.actions);
        }
        check("PFE02R1-H13 closed loops from 0, 1 and 2 patches complete the quest without extra materials", loops.isEmpty(), loops);

        System.out.println(passed + " PF-E02-R1 hull checks passed, " + failed + " failed.");
        if (failed > 0) System.exit(1);
    }

    static Map<String, Object> receipt(String action, String attempt, Map<String, ?> consumed, Map<String, ?> rewards,
                                       Map<String, Long> before, Map<String, Long> after) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("schema", Ledger.RECEIPT);
        r.put("source", "OBSERVED");
        r.put("authority", "fixture");
        r.put("account", "test-members-ironman-fresh");
        r.put("epoch", 1);
        r.put("baseRevision", 1);
        r.put("actionId", action);
        r.put("attemptId", attempt);
        r.put("outcome", "SUCCEEDED");
        r.put("consumed", new TreeMap<>(consumed));
        r.put("rewards", new TreeMap<>(rewards));
        r.put("observedBefore", new TreeMap<>(before));
        r.put("observedAfter", new TreeMap<>(after));
        return r;
    }
}
