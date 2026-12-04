package pf;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * PF-E02 regressions: Dragon Slayer I ship purchase versus repair, F2P sawmill ordering, transport to Crandor after a
 * failed fight, and repeated invalid recommendations.
 *
 * <p>Source (OSRS Wiki, Dragon Slayer I and Sawmill operator): Klarense sells the Lady Lumbridge for 2,000 coins as a
 * step separate from repair. The hull is patched three times, each with a plank and 30 steel nails, using a hammer. Ned
 * sails only with a repaired ship and the map. The ship crashes on Crandor. A wall reached from Crandor opens a return
 * through Karamja Volcano; without it, the ship must be repaired again to go back. On a free world the sawmill operator
 * converts planks only once the ship is owned. Reported by the independent Laboratory (dev/pathfinder-lab@0a4aed8,
 * REPORT.md items 2 and 3) on the public development cohort; these tests use engine-side frames only.
 */
public final class Pfe02ShipTransportTests {
    private static int passed, failed;

    private Pfe02ShipTransportTests() {}

    private static void check(String id, boolean ok, Object detail) {
        if (ok) { passed++; System.out.println("PASS " + id); }
        else { failed++; System.out.println("FAIL " + id + " :: " + detail); }
    }

    static final String SHIP_BOUGHT = "stage:ds1:ship-bought", WALL = "stage:ds1:crandor-wall", F2P_PLANKS = "stage:ds1:f2p-planks";
    static final String SEAWORTHY = "state:ds1:seaworthy", ON_CRANDOR = "state:ds1:on-crandor";

    static Map<String, Object> frame(String cell, int progress, long coins, Map<String, Long> bank) throws Exception {
        Map<String, Object> f = Pf01dRouteMatrixTests.state(cell, progress, coins, false);
        Pf01dRouteMatrixTests.setHoldings(f, bank, coins);
        return f;
    }

    static List<String> ids(Planner.Result p) { return EngineTests.ids(p); }

    static String first(Planner.Result p) { return p.steps.isEmpty() ? null : p.steps.get(0).action.id; }

    /** After a crash on Crandor and a failed fight: all stages up to captain done, back on the mainland. */
    static Map<String, Object> afterFailedFight(String cell, boolean wallOpen, Map<String, Long> bank) throws Exception {
        Map<String, Object> f = frame(cell, 16, 5_000, bank);
        EngineTests.fact(f, SHIP_BOUGHT, 1);
        EngineTests.fact(f, WALL, wallOpen ? 1 : 0);
        EngineTests.fact(f, "state:ds1:hull-patches", 0);  // PF-E02-R1: the wreck is observed as zero hull patches
        EngineTests.fact(f, ON_CRANDOR, 0);
        EngineTests.fact(f, F2P_PLANKS, 0);
        return f;
    }

    static boolean catalogHas(String id) { return EngineTests.CATALOG.actions.containsKey(id); }

    public static void main(String[] args) throws Exception {
        Map<String, Long> fightKit = new TreeMap<>(Map.of("item:1540", 1L, "item:2347", 1L));

        // E01: buying the ship and repairing it are distinct actions with distinct observed milestones.
        boolean split = catalogHas("ds1:buy-ship") && catalogHas("ds1:ship")
                && EngineTests.CATALOG.actions.get("ds1:buy-ship").grants.containsKey(SHIP_BOUGHT)
                && EngineTests.CATALOG.actions.get("ds1:ship").needs.containsKey(SHIP_BOUGHT)
                && !EngineTests.CATALOG.actions.get("ds1:ship").spend.containsKey("gp");
        check("PFE02-E01 ship purchase (2,000 GP) and hull repair are separate actions", split, "");

        // E02: free-world sawmill planks only after the ship is owned; every F2P route buys the ship first.
        List<String> order = new ArrayList<>();
        boolean ordered = true;
        for (String cell : List.of("f2p-main-fresh", "f2p-ironman-fresh")) {
            for (int progress : new int[] {-1, 0, 0b0111}) {
                Map<String, Object> f = frame(cell, progress, 20_000, Map.of("item:1511", 9L, "item:2347", 1L));
                if (progress >= 0) EngineTests.fact(f, SHIP_BOUGHT, 0);
                List<String> route = ids(EngineTests.plan(f, EngineTests.DS1));
                int buy = route.indexOf("ds1:buy-ship"), mill = -1;
                for (int i = 0; i < route.size(); i++) if (route.get(i).startsWith("opt:plank-sawmill")) { mill = i; break; }
                if (mill >= 0 && (buy < 0 || buy > mill)) { ordered = false; order.add(cell + " p" + progress + " " + route); }
            }
        }
        check("PFE02-E02 F2P routes buy the ship before any sawmill plank conversion", ordered, order);
        Map<String, Object> unowned = frame("f2p-main-fresh", 0b0111, 20_000, Map.of("item:1511", 9L, "item:2347", 1L));
        EngineTests.fact(unowned, SHIP_BOUGHT, 0);
        String offer = first(EngineTests.plan(unowned, EngineTests.DS1));
        check("PFE02-E03 F2P, ship not owned: the first offer is never sawmill planks (lab f2p-sawmill-order)",
                offer != null && !offer.startsWith("opt:plank-sawmill"), offer);
        boolean membersMill = false;
        if (catalogHas("opt:plank-sawmill")) {
            Catalog.Action mill = EngineTests.CATALOG.actions.get("opt:plank-sawmill");
            membersMill = mill.access.equals("MEMBERS") || mill.needs.containsKey(SHIP_BOUGHT);
        }
        check("PFE02-E04 the unrestricted sawmill service is a members-world action; the free-world service needs the ship",
                membersMill && catalogHas("opt:plank-sawmill:f2p")
                        && EngineTests.CATALOG.actions.get("opt:plank-sawmill:f2p").needs.containsKey(SHIP_BOUGHT), "");

        // E05/E06: after a failed fight on the mainland, Elvarg is not offered until transport is restored.
        for (boolean wall : new boolean[] {false, true}) {
            Map<String, Long> bank = new TreeMap<>(fightKit);
            if (!wall) { bank.put("item:960", 3L); bank.put("item:1539", 90L); }
            Planner.Result p = EngineTests.plan(afterFailedFight("f2p-main-fresh", wall, bank), EngineTests.DS1);
            List<String> route = ids(p);
            int fight = route.indexOf("ds1:elvarg");
            String expectFirst = wall ? "ds1:return-via-wall" : "ds1:repair-again";
            boolean ok = !"ds1:elvarg".equals(first(p)) && fight > 0 && route.subList(0, fight).contains(expectFirst)
                    && (wall || route.subList(0, fight).contains("ds1:sail")) && "FEASIBLE".equals(p.feasibility);
            check("PFE02-E0" + (wall ? "6" : "5") + " failed fight, " + (wall ? "wall open: return via the volcano" : "no wall: repair again and sail")
                    + " before Elvarg (lab fight-recovery-" + (wall ? "wall" : "repair") + ")", ok, p.status + " " + route);
        }

        // E07: first visit opens the wall before fighting, so a later failure has a cheap return.
        Map<String, Object> fresh = frame("members-main-fresh", 16, 20_000, fightKit);
        EngineTests.fact(fresh, SHIP_BOUGHT, 1);
        EngineTests.fact(fresh, SEAWORTHY, 1);
        EngineTests.fact(fresh, ON_CRANDOR, 0);
        EngineTests.fact(fresh, WALL, 0);
        List<String> firstVisit = ids(EngineTests.plan(fresh, EngineTests.DS1));
        check("PFE02-E07 first visit: sail, open the wall, then fight", firstVisit.indexOf("ds1:sail") >= 0
                && firstVisit.indexOf("ds1:sail") < firstVisit.indexOf("ds1:open-wall")
                && firstVisit.indexOf("ds1:open-wall") < firstVisit.indexOf("ds1:elvarg"), firstVisit);

        // E08: location unknown after the captain stage: ask, never guess (no false READY Elvarg).
        Map<String, Object> unknown = afterFailedFight("members-main-fresh", true, fightKit);
        EngineTests.facts(unknown).remove(ON_CRANDOR);
        Planner.Result p8 = EngineTests.plan(unknown, EngineTests.DS1);
        boolean asks = false;
        for (String r : p8.feasibilityReasons) asks |= r.startsWith("observe " + ON_CRANDOR);
        check("PFE02-E08 Crandor location unobserved: no Elvarg offer; asks for the location", !"ds1:elvarg".equals(first(p8)) && asks,
                first(p8) + " " + p8.feasibilityReasons);

        // E09: ledger accepts a failed fight that returned the player to the mainland, and nothing else.
        Map<String, Object> onIsland = afterFailedFight("members-main-fresh", true, fightKit);
        EngineTests.fact(onIsland, ON_CRANDOR, 1);
        Ledger ledger = new Ledger(EngineTests.CATALOG);
        Map<String, Object> died = receipt("death-1", "FAILED", Map.of(ON_CRANDOR, 1), Map.of(), Map.of(ON_CRANDOR, 1L), Map.of(ON_CRANDOR, 0L));
        died.put("failureReason", "DIED");
        Ledger.Decision d = ledger.apply(onIsland, died);
        // Item losses on death are incidental consumption the ledger already accepts (ENGINE-003 rule); an undeclared
        // non-item loss such as GP is not part of the action and must be refused.
        Map<String, Object> overdrawn = receipt("death-2", "FAILED", Map.of(ON_CRANDOR, 1, "gp", 100), Map.of(),
                Map.of(ON_CRANDOR, 1L, "gp", 5000L), Map.of(ON_CRANDOR, 0L, "gp", 4900L));
        overdrawn.put("failureReason", "DIED");
        Map<String, Object> wrongSuccess = receipt("win-1", "SUCCEEDED", Map.of(ON_CRANDOR, 1), Map.of("stage:ds1:elvarg", 1),
                Map.of(ON_CRANDOR, 1L, "stage:ds1:elvarg", 0L), Map.of(ON_CRANDOR, 0L, "stage:ds1:elvarg", 1L));
        Ledger.Decision w = ledger.apply(onIsland, wrongSuccess);
        check("PFE02-E09 ledger: failed fight may consume the island location; a success may not; undeclared GP loss refused",
                d.verdict == Ledger.Verdict.ACCEPTED && w.verdict == Ledger.Verdict.REJECTED
                        && ledger.apply(onIsland, overdrawn).verdict != Ledger.Verdict.ACCEPTED, d.verdict + " " + d.reason + " / " + w.verdict);
        if (d.frame != null) {
            Planner.Result after = EngineTests.plan(d.frame, EngineTests.DS1);
            check("PFE02-E10 after the accepted failure receipt the next offer restores transport, not Elvarg",
                    "ds1:return-via-wall".equals(first(after)), ids(after));
        } else check("PFE02-E10 after the accepted failure receipt the next offer restores transport, not Elvarg", false, "no frame");

        System.out.println(passed + " PF-E02 ship/transport checks passed, " + failed + " failed.");
        if (failed > 0) System.exit(1);
    }

    static Map<String, Object> receipt(String attempt, String outcome, Map<String, ?> consumed, Map<String, ?> rewards,
                                       Map<String, Long> before, Map<String, Long> after) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("schema", Ledger.RECEIPT);
        r.put("source", "OBSERVED");
        r.put("authority", "fixture");
        r.put("account", "test-members-main-fresh");
        r.put("epoch", 1);
        r.put("baseRevision", 1);
        r.put("actionId", "ds1:elvarg");
        r.put("attemptId", attempt);
        r.put("outcome", outcome);
        r.put("consumed", new TreeMap<>(consumed));
        r.put("rewards", new TreeMap<>(rewards));
        r.put("observedBefore", new TreeMap<>(before));
        r.put("observedAfter", new TreeMap<>(after));
        return r;
    }
}
