package pf;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * PF-01d permanent comparisons, promoted from scripts to in-process regressions after mutation M2 (charging the first
 * earning session) changed two fresh fixtures and 227 matrix/fuzz states without failing any suite.
 * G01: plan/2 output for every fixture equals the PF-01 shipped jar (0e9b4ff4...) byte for byte, catalogSha256 aside.
 * G02: the 98 frozen SIM-006 START cases reproduce the pinned ENGINE-003 decision fields exactly (status, readiness,
 * feasibility, first action and kind) and still report every pinned reason (PF-E02: diagnostics may only grow).
 * G01 goldens were regenerated at PF-E02 after review; see pf-e02/GOLDEN-MIGRATION.md.
 */
public final class Pf01dGuardTests {
    private static int passed, failed;

    private Pf01dGuardTests() {}

    private static void check(String id, boolean ok, Object detail) {
        if (ok) { passed++; System.out.println("PASS " + id); }
        else { failed++; System.out.println("FAIL " + id + " :: " + detail); }
    }

    public static void main(String[] args) throws Exception {
        int same = 0, total = 0;
        StringBuilder differ = new StringBuilder();
        try (var files = Files.list(Path.of("pf01d", "golden"))) {
            for (Path golden : (Iterable<Path>) files.sorted()::iterator) {
                String name = golden.getFileName().toString().replace(".plan.json", "");
                String goal = name.contains("bowfa") ? EngineTests.BOW : EngineTests.DS1;
                Map<String, Object> expected = Json.parseObject(Files.readString(golden));
                expected.remove("catalogSha256");
                Map<String, Object> frame = Main.read(Path.of("fixtures", name + ".json"));
                if ("pathfinder.account/1".equals(frame.get("schema"))) frame = LegacySnapshot.convert(frame, EngineTests.CATALOG);
                String actual = Json.write(EngineTests.plan(frame, goal).json());
                total++;
                if (actual.equals(Json.write(expected))) same++; else differ.append(name).append(' ');
            }
        }
        check("PF1D-G01 plan/2 for all " + total + " fixtures is byte-identical to the reviewed goldens", same == total && total == 7, differ);

        // The 98 frames and pinned rows are FL-SIM-006 evaluator material and are not in the public tree (IMPORT.md).
        // PF_RESTRICTED_DIR may point at a private copy of evidence/sim006-replay; otherwise G02 is UNAVAILABLE, not passed.
        Path restricted = Path.of(System.getenv().getOrDefault("PF_RESTRICTED_DIR", "evidence/sim006-replay"));
        if (!Files.isRegularFile(restricted.resolve("cases98.json")) || !Files.isRegularFile(restricted.resolve("replay98-engine003.json"))) {
            System.out.println("UNAVAILABLE PF1D-G02 98 frozen SIM-006 START cases: restricted evaluator data not present (set PF_RESTRICTED_DIR)");
            System.out.println(passed + " PF-01d guard checks passed, " + failed + " failed, 1 unavailable.");
            if (failed > 0) System.exit(1);
            return;
        }
        List<?> cases = Catalog.list(Json.parse(Files.readString(restricted.resolve("cases98.json"))));
        List<?> rows = Catalog.list(Catalog.object(Json.parse(Files.readString(restricted.resolve("replay98-engine003.json")))).get("rows"));
        int match = 0;
        String firstDiff = "";
        for (int i = 0; i < cases.size(); i++) {
            Map<String, Object> c = Catalog.object(cases.get(i));
            Map<String, Object> row = Catalog.object(rows.get(i));
            Map<String, Object> plan = EngineTests.PLANNER.plan(new Snapshot(Catalog.object(c.get("request"))), EngineTests.DS1).json();
            List<?> steps = Catalog.list(plan.get("steps"));
            Map<String, Object> first = steps.isEmpty() ? null : Catalog.object(steps.get(0));
            boolean ok = row.get("case").equals(c.get("case")) && row.get("status").equals(plan.get("status"))
                    && row.get("readiness").equals(Catalog.object(plan.get("readiness")).get("status"))
                    && row.get("feasibility").equals(Catalog.object(plan.get("feasibility")).get("status"))
                    && java.util.Objects.equals(row.get("first_action"), first == null ? null : first.get("id"))
                    && java.util.Objects.equals(row.get("first_kind"), first == null ? null : first.get("kind"))
                    // PF-E02 migration: decision fields stay exact; the unresolved-route diagnostics may grow (the ship
                    // purchase is now a separate GP action, so funding is explored earlier) but must keep every pinned reason.
                    && Catalog.list(plan.get("reasons")).containsAll(Catalog.list(row.get("reasons")));
            if (ok) match++; else if (firstDiff.isEmpty()) firstDiff = String.valueOf(c.get("case"));
        }
        check("PF1D-G02 98 frozen SIM-006 START cases: decisions exact, pinned reasons retained", match == 98 && cases.size() == 98, match + " " + firstDiff);
        System.out.println(passed + " PF-01d guard checks passed, " + failed + " failed.");
        if (failed > 0) System.exit(1);
    }
}
