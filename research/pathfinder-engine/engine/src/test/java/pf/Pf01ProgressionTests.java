package pf;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * PF-01 permanent regressions: in-progress readiness after the 32-QP start (ENGINE-003 RC2 extended).
 *
 * <p>Finding PF01-F1: once {@code stage:ds1:start} is verified complete, RC2 can no longer settle an unobserved
 * {@code stage:ds1:captain}, because the reviewed catalog's progression rules list only the start as its prerequisite.
 * The catalog's own {@code ds1:captain} action requires the Melzar, Thalzar, Lozar and ship stages. On the frozen
 * SIM-006 post-start frames (1,441 distinct requests) ENGINE-003 offered nothing on 1,371; 1,277 named only the
 * captain stage. The guards (G*) pin the soundness limits of the producer-implied rule.
 */
public final class Pf01ProgressionTests {
    private static int passed, failed;

    private Pf01ProgressionTests() {}

    private static void check(String id, boolean ok, Object detail) {
        if (ok) { passed++; System.out.println("PASS " + id); }
        else { failed++; System.out.println("FAIL " + id + " :: " + detail); }
    }

    private static Map<String, Object> v(Object value) { return EngineTests.verified(value); }

    /** Frozen SIM-006 post-start shape (synthetic copy): start complete, later stages 0, captain omitted. */
    static Map<String, Object> postStart() {
        Map<String, Object> frame = Engine003PlannerTests.sim006StartFrame("MEMBERS", 34);
        EngineTests.facts(frame).put("stage:ds1:start", v(1));
        return frame;
    }

    /** Funded, supplied members main with complete containers and the captain stage unobserved. */
    static Map<String, Object> fundedPostStart() {
        Map<String, Object> frame = postStart();
        EngineTests.facts(frame).put("gp", v(20000));
        Map<String, Object> inventory = new TreeMap<>(Map.of("item:2347", 1, "item:960", 3, "item:1539", 90, "item:1791", 1,
                "item:1907", 1, "item:950", 1, "item:301", 1, "item:995", 20000));
        Map<String, Object> containers = new TreeMap<>();
        containers.put("inventory", Map.of("coverage", "COMPLETE", "items", inventory));
        containers.put("bank", Map.of("coverage", "COMPLETE", "items", Map.of("item:1540", 1)));
        containers.put("equipment", Map.of("coverage", "COMPLETE", "items", Map.of()));
        frame.put("containers", containers);
        frame.put("world", v("MEMBERS"));
        // PF-E02 migration: the observer also reports whether the ship is bought (not yet).
        EngineTests.facts(frame).put("stage:ds1:ship-bought", v(0));
        return frame;
    }

    @SuppressWarnings("unchecked")
    private static List<String> list(Object value) { return value == null ? List.of() : (List<String>) value; }

    private static boolean mentions(Map<String, Object> plan, String text) {
        for (String reason : list(Engine003PlannerTests.at(plan, "feasibility", "reasons"))) if (reason.contains(text)) return true;
        return false;
    }

    private static Map<String, Object> action(String id, String once, Map<String, Object> needs, Map<String, Object> grants) {
        Map<String, Object> row = new TreeMap<>(Map.of("id", id, "label", id, "access", "ANY", "mode", "ANY", "kind", "EXACT",
                "effort", 1, "source", "fixture", "needs", needs, "spend", Map.of(), "grants", grants));
        if (!once.isEmpty()) row.put("once", once);
        return row;
    }

    private static Catalog catalog(List<Map<String, Object>> actions, List<String> external) {
        return catalog(actions, external, "stage:m");
    }

    private static Catalog catalog(List<Map<String, Object>> actions, List<String> external, String goal) {
        List<String> facts = new ArrayList<>(List.of("stage:x", "stage:y", "stage:z", "gp"));
        facts.addAll(external);
        return new Catalog(Map.of("schema", "pathfinder.engine.catalog/1", "version", "pf01-test",
                "goals", Map.of("fixture:goal", List.of(goal)), "actions", actions, "questNames", Map.of(),
                "external", facts));
    }

    private static Snapshot frame(Map<String, Object> facts) {
        Map<String, Object> frame = new TreeMap<>();
        frame.put("schema", "pathfinder.engine.account/1");
        frame.put("authority", "fixture");
        frame.put("account", "pf01");
        frame.put("epoch", 1);
        frame.put("revision", 1);
        Map<String, Object> cells = new TreeMap<>();
        facts.forEach((k, value) -> cells.put(k, v(value)));
        frame.put("facts", cells);
        return new Snapshot(frame);
    }

    public static void main(String[] args) {
        // Readiness (red on c166175).
        Map<String, Object> frozenShape = Engine003PlannerTests.json(postStart(), EngineTests.DS1);
        check("PF01-P01 post-start frozen shape: unobserved captain settled from verified-incomplete stages",
                list(frozenShape.get("derived")).contains("stage:ds1:captain"), frozenShape.get("derived"));
        check("PF01-P02 post-start frozen shape: captain is no longer a route blocker",
                !mentions(frozenShape, "stage:ds1:captain"), Engine003PlannerTests.at(frozenShape, "feasibility"));
        Map<String, Object> funded = Engine003PlannerTests.json(fundedPostStart(), EngineTests.DS1);
        check("PF01-P03 funded post-start: full route FEASIBLE with a first step",
                "FEASIBLE".equals(Engine003PlannerTests.at(funded, "feasibility", "status"))
                        && "ROUTE".equals(Engine003PlannerTests.at(funded, "readiness", "basis")),
                List.of(Engine003PlannerTests.at(funded, "readiness"), Engine003PlannerTests.at(funded, "feasibility")));

        // Soundness guards (green before and after).
        Map<String, Object> allDone = postStart();
        for (String s : List.of("melzar", "thalzar", "lozar", "ship")) EngineTests.facts(allDone).put("stage:ds1:" + s, v(1));
        // PF-E02 migration: the observer also reports the player's location (mainland). Captain itself stays unobserved.
        EngineTests.facts(allDone).put("state:ds1:on-crandor", v(0));
        EngineTests.facts(allDone).put("stage:ds1:crandor-wall", v(0));
        EngineTests.facts(allDone).put("stage:ds1:ship-bought", v(1));
        EngineTests.facts(allDone).put("state:ds1:seaworthy", v(1));
        Map<String, Object> open = Engine003PlannerTests.json(allDone, EngineTests.DS1);
        check("PF01-G01 every captain prerequisite complete: captain stays unknown and is requested",
                !list(open.get("derived")).contains("stage:ds1:captain") && mentions(open, "observe stage:ds1:captain"),
                List.of(open.get("derived"), Engine003PlannerTests.at(open, "feasibility")));

        Map<String, Object> observed = postStart();
        EngineTests.facts(observed).put("stage:ds1:captain", v(1));
        Map<String, Object> kept = Engine003PlannerTests.json(observed, EngineTests.DS1);
        check("PF01-G02 an observed milestone is never derived or overwritten",
                !list(kept.get("derived")).contains("stage:ds1:captain"), kept.get("derived"));

        Catalog split = catalog(List.of(
                action("a", "stage:m", Map.of("stage:x", 1, "stage:z", 1), Map.of("stage:m", 1)),
                action("b", "stage:m", Map.of("stage:y", 1, "stage:z", 1), Map.of("stage:m", 1))), List.of());
        check("PF01-G03 a prerequisite of only one producer does not settle the milestone",
                !split.derivedIncomplete(frame(Map.of("stage:x", 0))).containsKey("stage:m"),
                split.derivedIncomplete(frame(Map.of("stage:x", 0))));
        check("PF01-G03b a prerequisite shared by every producer settles it",
                split.derivedIncomplete(frame(Map.of("stage:z", 0))).containsKey("stage:m"),
                split.derivedIncomplete(frame(Map.of("stage:z", 0))));

        Catalog observedOnly = catalog(List.of(action("a", "stage:n", Map.of("stage:x", 1), Map.of("stage:n", 1)),
                action("b", "stage:m2", Map.of("stage:n", 1), Map.of("stage:m2", 1))), List.of("stage:m"), "stage:m2");
        check("PF01-G04 a milestone with no catalog producer is never derived",
                !observedOnly.derivedIncomplete(frame(Map.of("stage:x", 0))).containsKey("stage:m"),
                observedOnly.derivedIncomplete(frame(Map.of("stage:x", 0))));
        check("PF01-G04b derivation chains through producer-implied rules",
                observedOnly.derivedIncomplete(frame(Map.of("stage:x", 0))).keySet().containsAll(List.of("stage:n", "stage:m2")),
                observedOnly.derivedIncomplete(frame(Map.of("stage:x", 0))));

        Catalog repeatable = catalog(List.of(action("a", "", Map.of("stage:x", 1), Map.of("stage:m", 1))), List.of());
        check("PF01-G05 a fact granted by a repeatable (non one-time) action is never derived",
                !repeatable.derivedIncomplete(frame(Map.of("stage:x", 0))).containsKey("stage:m"), "repeatable");

        Catalog quantity = catalog(List.of(action("a", "stage:m", Map.of("gp", 10, "stage:x", 1), Map.of("stage:m", 1))), List.of());
        check("PF01-G06 quantity needs (coins, XP, items) never imply progression",
                !quantity.derivedIncomplete(frame(Map.of("gp", 0, "stage:x", 1))).containsKey("stage:m"), "quantity");

        Catalog unlock = catalog(List.of(action("a", "unlock:m", Map.of("stage:x", 1), Map.of("unlock:m", 1))),
                List.of(), "unlock:m");
        check("PF01-G07 a one-time unlock (not a monotonic milestone) is never derived",
                !unlock.derivedIncomplete(frame(Map.of("stage:x", 0))).containsKey("unlock:m"),
                unlock.derivedIncomplete(frame(Map.of("stage:x", 0))));

        System.out.println(passed + " PF-01 progression checks passed, " + failed + " failed.");
        if (failed > 0) System.exit(1);
    }
}
