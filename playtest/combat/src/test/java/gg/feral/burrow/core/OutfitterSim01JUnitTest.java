package gg.feral.burrow.core;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs the independent OUTFITTER-SIM-01 account and bank simulations and writes FERAL-VERIFY-001.
 * The assertion fails when a safety or research invariant fails. The report is written either way.
 */
class OutfitterSim01JUnitTest {
    static final String HEAD = "ae12866e39753196ae48efd57d8b42e63924fd24";

    @Test
    @Timeout(value = 45, unit = TimeUnit.MINUTES)
    void simulationsCoverEveryBossAndStyle() throws Exception {
        OutfitterSim01Harness.Report report = OutfitterSim01Harness.run();
        Path dir = Path.of("..", "docs", "agent-reports", "OUTFITTER-SIM-01");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("COVERAGE.tsv"), OutfitterSim01Harness.tsv(report.rows), StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("FERAL-VERIFY-001.md"), markdown(report), StandardCharsets.UTF_8);
        var hard = OutfitterSim01Harness.hardFailures(report);
        assertTrue(hard.isEmpty(), hard.size() + " invariant failures. First: "
            + (hard.isEmpty() ? "" : hard.get(0)) + ". See docs/agent-reports/OUTFITTER-SIM-01/FERAL-VERIFY-001.md");
    }

    private static String markdown(OutfitterSim01Harness.Report report) {
        Map<String, Integer> byCode = new TreeMap<>();
        for (var failure : report.failures) byCode.merge(failure.code(), 1, Integer::sum);
        Map<String, int[]> bosses = new LinkedHashMap<>();
        for (BossRegistry.Entry entry : BossRegistry.all()) bosses.put(entry.id(), new int[3]);
        for (var row : report.rows) {
            int[] counts = bosses.computeIfAbsent(row.boss(), key -> new int[3]);
            if ("FAIL".equals(row.result())) counts[1]++;
            else if ("LIMIT".equals(row.result())) counts[2]++;
            else counts[0]++;
        }
        long passRows = report.rows.stream().filter(row -> "PASS".equals(row.result())).count();
        long failRows = report.rows.stream().filter(row -> "FAIL".equals(row.result())).count();
        long limitRows = report.rows.stream().filter(row -> "LIMIT".equals(row.result())).count();
        StringBuilder out = new StringBuilder();
        out.append("# FERAL-VERIFY-001 — OUTFITTER-SIM-01\n\n");
        out.append("**Subject:** PR #174 `fix/outfitter-sweep-02-20261117` head `").append(HEAD).append("`.\n");
        out.append("**Isolated worktree.** Production code was not modified. Not merged. No gameplay automation.\n\n");
        out.append("## STATUS\n\n");
        if (report.failures.isEmpty()) {
            out.append("- 🟢 Independent planner simulations finished with no invariant failures.\n");
        } else {
            out.append("- 🔴 ").append(report.failures.size()).append(" invariant failures across ")
                .append(byCode.size()).append(" codes. Existing tests were not treated as proof.\n");
        }
        out.append("- 🟡 Native Windows, RuneLite, and a logged-in bank were not run.\n");
        out.append("- 🔵 Planner simulations: ").append(report.plannerCalls).append(". Fight simulations: ")
            .append(report.fightSimulations).append(".\n");
        out.append("- 🎯 NEXT MOVE: read the defects below before any merge of PR #174. Do not merge from this report.\n\n");
        out.append("## WHAT THIS IS\n\n");
        out.append("Synthetic accounts and banks are passed to `BestBankPlanner`, which asks Feral Gear Lab for worn gear. ");
        out.append("The harness does not rank a second equipment setup. It checks ownership, wear gates, ammunition, charges, ");
        out.append("Slayer flags, Dagannoth King targets, inventory geometry, and readiness. ");
        out.append("A fight simulation would resolve hits over time. None were run.\n\n");
        out.append("## SHOW RESULT\n\n");
        out.append("- Bosses in the registry: ").append(report.bosses).append(".\n");
        out.append("- Boss × combat-style cells: ").append(report.styleCells).append(".\n");
        out.append("- Planner calls: ").append(report.plannerCalls).append(". Elapsed ").append(report.millis).append(" ms.\n");
        out.append("- Coverage rows: ").append(passRows).append(" pass, ").append(failRows).append(" fail, ")
            .append(limitRows).append(" limited.\n");
        out.append("- Verdict counts: ").append(report.verdicts).append(".\n\n");
        out.append("Exact rows: [COVERAGE.tsv](./COVERAGE.tsv).\n\n");
        out.append("## SCENARIO RESULTS\n\n");
        Map<String, int[]> scenarios = new TreeMap<>();
        for (var row : report.rows) {
            int[] counts = scenarios.computeIfAbsent(family(row.scenario()), key -> new int[2]);
            if ("FAIL".equals(row.result())) counts[1]++;
            else counts[0]++;
        }
        out.append("| Scenario | Pass rows | Fail rows |\n| --- | ---: | ---: |\n");
        for (var entry : scenarios.entrySet()) {
            out.append("| ").append(entry.getKey()).append(" | ").append(entry.getValue()[0]).append(" | ")
                .append(entry.getValue()[1]).append(" |\n");
        }
        out.append('\n');
        out.append("## BOSS COVERAGE\n\n");
        out.append("| Boss | Pass rows | Fail rows | Limited |\n| --- | ---: | ---: | ---: |\n");
        for (var entry : bosses.entrySet()) {
            out.append("| ").append(entry.getKey()).append(" | ").append(entry.getValue()[0]).append(" | ")
                .append(entry.getValue()[1]).append(" | ").append(entry.getValue()[2]).append(" |\n");
        }
        out.append("\n## DEFECTS\n\n");
        if (byCode.isEmpty()) out.append("- 🟢 None.\n");
        for (var code : byCode.entrySet()) {
            out.append("- 🔴 `").append(code.getKey()).append("` × ").append(code.getValue()).append(". ")
                .append(explain(code.getKey())).append('\n');
        }
        out.append('\n');
        for (var failure : report.failures) {
            out.append("- ").append(failure.boss()).append(" / ").append(failure.style()).append(" / ")
                .append(failure.scenario()).append(": ").append(failure.detail().replace('\n', ' ')).append('\n');
        }
        out.append("\n## LIMITATIONS\n\n");
        for (String limitation : report.limitations) out.append("- 🟡 ").append(limitation).append('\n');
        out.append("\n## OWNER TEST STEPS\n\n");
        out.append("1. Stay off `main` and do not merge PR #174 from this report.\n");
        out.append("2. On `fix/outfitter-sweep-02-20261117` at `308f592`, open Dagannoth Kings and confirm Melee, Ranged, and Magic open Supreme, Prime, and Rex, and that re-clicking Melee keeps an explicit King.\n");
        out.append("3. On Brutus with a members bank, confirm Best in Bank shows no members equipment and does not pack shark or prayer potions while trout and swordfish are owned.\n");
        return out.toString();
    }

    private static String family(String scenario) {
        if (scenario == null) return "";
        if (scenario.startsWith("SLAYER")) return "SLAYER";
        if (scenario.startsWith("AMMO") || scenario.startsWith("KNIFE") || scenario.startsWith("F2P_AMMO")) return "AMMO";
        if (scenario.startsWith("DK_")) return "DK";
        if (scenario.startsWith("CHARGE") || scenario.startsWith("UNCHARGE")) return "CHARGES";
        return scenario;
    }

    private static String explain(String code) {
        return gg.feral.burrow.Java11Compat.on(code, __sel2 -> { switch (__sel2) {
case "F2P_MEMBERS_SUPPLY": return "F2P bosses wore no members equipment, and still packed members food or potions while F2P food was in the bank.";
case "F2P_MEMBERS_GEAR": return "A members item was worn for a free-to-play boss.";
case "UNCHARGED_HELM_WORN": return "The uncharged serpentine helm id was worn. The catalogue name did not keep the uncharged state out of the search.";
case "UNKNOWN_LEVELS_SILENT": return "Feral Gear Lab ran for an account with no observed levels and the plan did not say those levels were assumed 99.";
default: return "See the row detail.";
} });
    }
}
