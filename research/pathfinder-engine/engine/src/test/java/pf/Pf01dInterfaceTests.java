package pf;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** PF-01d: action model contract and the pathfinder.interface/1 boundary. */
public final class Pf01dInterfaceTests {
    private static int passed, failed;

    private Pf01dInterfaceTests() {}

    private static void check(String id, boolean ok, Object detail) {
        if (ok) { passed++; System.out.println("PASS " + id); }
        else { failed++; System.out.println("FAIL " + id + " :: " + detail); }
    }

    static Interface api;
    static Map<String, Object> modelDoc;
    static String catalogSha;

    static Map<String, Object> msg(String type) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("schema", Interface.SCHEMA);
        m.put("type", type);
        m.put("requestId", "t-1");
        return m;
    }

    static Map<String, Object> planRequest(Map<String, Object> account) {
        Map<String, Object> m = msg("PLAN_REQUEST");
        m.put("account", account);
        m.put("goal", Map.of("mode", "GOAL", "id", EngineTests.DS1));
        return m;
    }

    @SuppressWarnings("unchecked")
    static List<Map<String, Object>> rows(Object v) { return (List<Map<String, Object>>) v; }

    static boolean modelRejects(java.util.function.Consumer<Map<String, Object>> edit) {
        Map<String, Object> doc = Json.parseObject(Json.write(modelDoc));
        edit.accept(doc);
        try { new ActionModel(doc, EngineTests.CATALOG, catalogSha); return false; }
        catch (IllegalArgumentException expected) { return true; }
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> entry(Map<String, Object> doc, String id) {
        return (Map<String, Object>) Catalog.object(doc.get("actions")).get(id);
    }

    public static void main(String[] args) throws Exception {
        byte[] bytes = Main.catalogBytes();
        catalogSha = Main.digest(bytes);
        modelDoc = Json.parseObject(new String(Main.modelBytes(), java.nio.charset.StandardCharsets.UTF_8));
        ActionModel model = Main.model(EngineTests.CATALOG, bytes);
        api = new Interface(EngineTests.CATALOG, model, catalogSha, Main.digest(Main.modelBytes()));

        // ---- action model
        check("PF1D-A01 every catalog action has exactly one model entry", model.entries.keySet().equals(EngineTests.CATALOG.actions.keySet()),
                model.entries.size());
        boolean shapes = true;
        for (Catalog.Action a : EngineTests.CATALOG.actions.values()) {
            ActionModel.Entry e = model.entries.get(a.id);
            if (Set.of("EARN", "TRAIN").contains(a.kind)) shapes &= e.outcome == ActionModel.Outcome.VARIABLE_YIELD;
            if (a.kind.equals("ATTEMPT") || a.risk) shapes &= e.outcome == ActionModel.Outcome.PROBABILISTIC;
            if (e.outcome == ActionModel.Outcome.PROBABILISTIC) shapes &= Boolean.FALSE.equals(e.failure.get("grantsOnFailure"));
        }
        check("PF1D-A02 ATTEMPT/risk are PROBABILISTIC, EARN/TRAIN VARIABLE_YIELD, failure never grants", shapes, "");
        check("PF1D-A03 Elvarg and Melzar's maze are PROBABILISTIC; the model is labelled uncalibrated",
                model.entries.get("ds1:elvarg").outcome == ActionModel.Outcome.PROBABILISTIC
                        && model.entries.get("ds1:melzar").outcome == ActionModel.Outcome.PROBABILISTIC && !model.calibrated, "");
        check("PF1D-A04 model rejects: missing entry", modelRejects(d -> Catalog.object(d.get("actions")).remove("ds1:ship")), "");
        check("PF1D-A05 model rejects: unknown action", modelRejects(d -> Catalog.object(d.get("actions")).put("ds1:teleport", entry(d, "ds1:ship"))), "");
        check("PF1D-A06 model rejects: deterministic ATTEMPT", modelRejects(d -> {
            Map<String, Object> e = entry(d, "attempt:regular-gauntlet");
            e.put("outcome", "DETERMINISTIC");
            e.remove("failure");
        }), "");
        check("PF1D-A07 model rejects: failure that grants", modelRejects(d -> Catalog.object(entry(d, "ds1:elvarg").get("failure")).put("grantsOnFailure", true)), "");
        check("PF1D-A08 model rejects: range out of order", modelRejects(d -> entry(d, "ds1:ship").put("seconds", List.of(900, 480, 1800))), "");
        check("PF1D-A09 model rejects: pinned to another catalog", modelRejects(d -> d.put("catalogSha256", "0".repeat(64))), "");
        check("PF1D-A10 model rejects: EARN without rate", modelRejects(d -> {
            Map<String, Object> e = entry(d, "earn:varrock-coins");
            e.remove("rate");
            e.put("outcome", "DETERMINISTIC");
            e.put("seconds", List.of(1, 2, 3));
        }), "");

        // ---- DESCRIBE
        Map<String, Object> description = api.handle(msg("DESCRIBE"));
        List<Map<String, Object>> actions = rows(description.get("actions"));
        boolean complete = actions.size() == EngineTests.CATALOG.actions.size();
        for (Map<String, Object> a : actions)
            for (String field : List.of("requires", "consumes", "produces", "checkpoints", "restrictions", "outcome", "duration", "evidence"))
                complete &= a.containsKey(field);
        check("PF1D-I01 DESCRIBE lists every action with requirements, consumption, production, restrictions, checkpoints, outcome, duration, evidence",
                complete && "DESCRIPTION".equals(description.get("type")), actions.size());
        boolean guaranteed = Json.write(description).contains("GUARANTEED");
        check("PF1D-I02 nothing in DESCRIBE is labelled GUARANTEED", !guaranteed, "");

        // ---- PLAN
        Map<String, Object> fresh = EngineTests.read("members-main-fresh");
        Map<String, Object> reply = api.handle(planRequest(fresh));
        Map<String, Object> plan2 = EngineTests.plan(fresh, EngineTests.DS1).json();
        check("PF1D-I03 PLAN_RESPONSE carries plan/2 readiness and feasibility unchanged, and echoes the fence",
                "PLAN_RESPONSE".equals(reply.get("type")) && Json.write(reply.get("readiness")).equals(Json.write(plan2.get("readiness")))
                        && Json.write(reply.get("feasibility")).equals(Json.write(plan2.get("feasibility")))
                        && Json.write(reply.get("fence")).equals(Json.write(plan2.get("fence"))), reply.get("readiness"));
        List<Map<String, Object>> route = rows(reply.get("route"));
        boolean labelled = !route.isEmpty() && "RECOMMENDED".equals(route.get(0).get("projection"));
        for (int i = 1; i < route.size(); i++) labelled &= "FORECAST".equals(route.get(i).get("projection"));
        check("PF1D-I04 only the first step is RECOMMENDED; the rest are FORECAST", labelled, "");
        check("PF1D-I05 a DS1 route through Elvarg is PROBABILISTIC, never CONDITIONAL or GUARANTEED",
                "PROBABILISTIC".equals(reply.get("certainty")), reply.get("certainty"));
        Map<String, Object> estimate = Catalog.object(reply.get("estimate"));
        List<?> secs = Catalog.list(estimate.get("seconds"));
        check("PF1D-I06 route estimate is a low/expected/high range, uncalibrated, full-route scope",
                ((Number) secs.get(0)).longValue() <= ((Number) secs.get(1)).longValue()
                        && ((Number) secs.get(1)).longValue() <= ((Number) secs.get(2)).longValue()
                        && Boolean.FALSE.equals(estimate.get("calibrated")) && "FULL_ROUTE".equals(estimate.get("scope")), estimate);
        Map<String, Object> done = Pf01dRouteMatrixTests.state("members-main-fresh", 18, 0, false);
        Map<String, Object> doneReply = api.handle(planRequest(done));
        check("PF1D-I07 an observed-complete goal reports OBSERVED_COMPLETE with no recommendation",
                "OBSERVED_COMPLETE".equals(doneReply.get("certainty")) && doneReply.get("recommendation") == null, doneReply.get("certainty"));
        Map<String, Object> unseen = Pf01dRouteMatrixTests.state("members-main-fresh", 0b1111, 5_000, true);
        EngineTests.facts(unseen).remove("stage:ds1:captain");
        List<?> observe = Catalog.list(api.handle(planRequest(unseen)).get("observe"));
        check("PF1D-I08 observation requests are machine-readable keys", observe.contains("stage:ds1:captain"), observe);
        Map<String, Object> limited = planRequest(EngineTests.read("f2p-ironman-fresh"));
        limited.put("limits", Map.of("maxExpansions", 60));
        Map<String, Object> cut = Catalog.object(api.handle(limited).get("search"));
        check("PF1D-I09 limits are honoured and the cut-off is reported", "EXPANSIONS".equals(cut.get("cutoff"))
                && ((Number) cut.get("expansions")).longValue() <= 60, cut);

        // ---- errors
        Map<String, Object> wrongSchema = msg("DESCRIBE");
        wrongSchema.put("schema", "pathfinder.interface/2");
        Map<String, Object> discovery = planRequest(fresh);
        discovery.put("goal", Map.of("mode", "DISCOVERY"));
        Map<String, Object> unknownGoal = planRequest(fresh);
        unknownGoal.put("goal", Map.of("mode", "GOAL", "id", "quest:monkey-madness-ii"));
        Map<String, Object> extra = msg("DESCRIBE");
        extra.put("hint", "trust me");
        Map<String, Object> tooBig = planRequest(fresh);
        tooBig.put("limits", Map.of("maxExpansions", 100_000));
        Map<String, Object> badAccount = planRequest(Map.of("schema", "pathfinder.engine.account/1"));
        Map<String, String> expected = new TreeMap<>();
        List<Map<String, Object>> cases = new ArrayList<>(List.of(wrongSchema, msg("PLAN_RESULT"), discovery, unknownGoal, extra, tooBig, badAccount));
        List<String> codes = List.of("SCHEMA", "UNSUPPORTED_TYPE", "UNSUPPORTED_MODE", "UNKNOWN_GOAL", "MALFORMED", "LIMIT", "MALFORMED");
        boolean errors = true;
        for (int i = 0; i < cases.size(); i++) {
            Map<String, Object> r = api.handle(cases.get(i));
            boolean ok = "ERROR".equals(r.get("type")) && codes.get(i).equals(r.get("code"));
            if (!ok) expected.put(String.valueOf(i), String.valueOf(r.get("code")));
            errors &= ok;
        }
        check("PF1D-I10 version, type, mode, goal, field, limit and account errors return stable ERROR codes", errors, expected);

        // ---- OUTCOME
        Map<String, Object> frame = Pf01dRouteMatrixTests.state("f2p-main-fresh", 0b0000, 20_000, true);
        Map<String, Object> receipt = new LinkedHashMap<>();
        receipt.put("schema", Ledger.RECEIPT);
        receipt.put("source", "OBSERVED");
        receipt.put("authority", "fixture");
        receipt.put("account", "test-f2p-main-fresh");
        receipt.put("epoch", 1);
        receipt.put("baseRevision", 1);
        receipt.put("actionId", "opt:lozar-pay");
        receipt.put("attemptId", "lab-a-1");
        receipt.put("outcome", "SUCCEEDED");
        receipt.put("consumed", Map.of("gp", 10_000));
        receipt.put("rewards", Map.of("stage:ds1:lozar", 1));
        receipt.put("observedBefore", Map.of("gp", 20_000, "stage:ds1:lozar", 0));
        receipt.put("observedAfter", Map.of("gp", 10_000, "stage:ds1:lozar", 1));
        Map<String, Object> report = msg("OUTCOME_REPORT");
        report.put("account", frame);
        report.put("receipt", receipt);
        Map<String, Object> decision = api.handle(report);
        Map<String, Object> again = msg("OUTCOME_REPORT");
        again.put("account", decision.get("account"));
        again.put("receipt", receipt);
        Map<String, Object> duplicate = api.handle(again);
        Map<String, Object> forecast = msg("OUTCOME_REPORT");
        Map<String, Object> forged = new LinkedHashMap<>(receipt);
        forged.put("source", "FORECAST");
        forged.put("attemptId", "lab-a-2");
        forecast.put("account", frame);
        forecast.put("receipt", forged);
        check("PF1D-I11 OUTCOME_REPORT: observed receipt accepted once, resubmission DUPLICATE, forecast REJECTED",
                "ACCEPTED".equals(decision.get("verdict")) && "DUPLICATE".equals(duplicate.get("verdict"))
                        && "REJECTED".equals(api.handle(forecast).get("verdict")),
                decision.get("verdict") + " " + duplicate.get("verdict"));

        System.out.println(passed + " PF-01d interface checks passed, " + failed + " failed.");
        if (failed > 0) System.exit(1);
    }
}
