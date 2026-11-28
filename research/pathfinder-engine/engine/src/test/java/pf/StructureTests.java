package pf;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Isolated capability probes. These synthetic rows are never loaded by the CLI catalog. */
public final class StructureTests {
    private static int passed;

    private StructureTests() {}

    private static Map<String, Object> action(String id, String kind, Map<String, Long> needs,
                                             Map<String, Long> grants) {
        return Map.of("id", id, "label", id, "access", "ANY", "mode", "ANY", "kind", kind,
                "effort", 1, "source", "structure-test", "needs", needs, "grants", grants);
    }

    private static Catalog catalog(Object goals, List<Map<String, Object>> actions) {
        return new Catalog(Map.of("schema", "pathfinder.engine.catalog/1", "version", "structure-test",
                "goals", goals, "actions", actions, "questNames", Map.of(),
                "external", List.of("unlock:bench", "unlock:a", "unlock:b", "unlock:joint",
                        "unlock:threshold", "xp:smithing", "gp")));
    }

    private static void check(String description, boolean condition) {
        EngineTests.check(condition, description);
        passed++;
        System.out.println("PASS " + description);
    }

    public static void main(String[] args) throws Exception {
        Map<String, Object> frame = EngineTests.read("f2p-main-fresh");
        for (String key : List.of("unlock:bench", "unlock:a", "unlock:b", "unlock:joint", "unlock:threshold"))
            EngineTests.fact(frame, key, 0);
        List<Map<String, Object>> shared = List.of(
                action("work:bench", "EXACT", Map.of(), Map.of("unlock:bench", 1L)),
                action("work:a", "EXACT", Map.of("unlock:bench", 1L), Map.of("unlock:a", 1L)),
                action("work:b", "EXACT", Map.of("unlock:bench", 1L), Map.of("unlock:b", 1L)),
                action("work:joint", "EXACT", Map.of("unlock:a", 1L, "unlock:b", 1L), Map.of("unlock:joint", 1L)));
        Planner planner = new Planner(catalog(Map.of("goal:one", List.of("unlock:a"), "goal:two", List.of("unlock:b"),
                "goal:either", List.of("unlock:a", "unlock:b"), "goal:joint", List.of("unlock:joint")), shared));
        Snapshot snapshot = new Snapshot(frame);
        List<String> either = EngineTests.ids(planner.plan(snapshot, "goal:either"));
        check("top-level OR picks one branch", either.size() == 2 && either.contains("work:bench"));
        List<String> joint = EngineTests.ids(planner.plan(snapshot, "goal:joint"));
        check("action AND requires both branches and shares verified projected bench",
                joint.size() == 4 && joint.containsAll(List.of("work:a", "work:b", "work:bench", "work:joint")));
        check("independent goal calls have no shared projection",
                EngineTests.ids(planner.plan(snapshot, "goal:one")).contains("work:bench") &&
                EngineTests.ids(planner.plan(snapshot, "goal:two")).contains("work:bench"));

        long smithing99 = Xp.forLevel(99);
        Planner numeric = new Planner(catalog(Map.of("goal:smithing", List.of("unlock:a"), "goal:cash", List.of("unlock:threshold")),
                List.of(action("train:smithing", "TRAIN", Map.of(), Map.of("xp:smithing", 200_000_000L)),
                        action("earn:test", "EARN", Map.of(), Map.of("gp", 10_000L)),
                        action("test:smithing", "EXACT", Map.of("xp:smithing", smithing99), Map.of("unlock:a", 1L)),
                        action("test:cash", "EXACT", Map.of("gp", 10_000_000L), Map.of("unlock:threshold", 1L)))));
        Planner.Result training = numeric.plan(snapshot, "goal:smithing");
        check("numeric XP threshold works in action requirements", training.forecastGoal
                && training.steps.get(0).forecast.get("xp:smithing") == smithing99);
        check("large funding gap reaches a bounded search result",
                numeric.plan(snapshot, "goal:cash").status == Planner.Status.SEARCH_BUDGET);
        EngineTests.fact(frame, "gp", 9_995_000);
        EngineTests.items(frame, "bank", "COMPLETE", Map.of("item:995", 9_995_000L));
        Planner.Result cash = numeric.plan(new Snapshot(frame), "goal:cash");
        check("near the cash threshold, projected earnings are exactly the shortfall",
                cash.forecastGoal && cash.steps.get(0).forecast.get("gp") == 5_000L);
        boolean thresholdGoalRejected = false;
        try {
            catalog(Map.of("goal:cash", Map.of("gp", 10_000_000L)), List.of());
        } catch (IllegalArgumentException expected) {
            thresholdGoalRejected = true;
        }
        check("v1 goal parser does not accept a native numeric goal shape", thresholdGoalRejected);
        for (String mode : List.of("ULTIMATE_IRONMAN", "GROUP_IRONMAN")) {
            Map<String, Object> legacy = Main.read(java.nio.file.Path.of("fixtures", "f2p-main-fresh.json"));
            legacy.put("accountType", EngineTests.verified(mode));
            Snapshot fallback = new Snapshot(LegacySnapshot.convert(legacy, EngineTests.CATALOG));
            Catalog.Action market = EngineTests.CATALOG.actions.get("market:inactive-bowfa");
            // Allow membership for this probe so mode is the relevant denial.
            Map<String, Object> member = new TreeMap<>(LegacySnapshot.convert(legacy, EngineTests.CATALOG));
            member.put("membership", EngineTests.verified("MEMBERS"));
            member.remove("world");
            check(mode + " does not inherit known main or iron account permissions",
                    fallback.type.equals("UNKNOWN") && new Snapshot(member).permission(market).equals("observe account type"));
        }
        System.out.println(passed + " structural checks passed.");
    }
}
