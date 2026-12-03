package pf;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * ENGINE-003 permanent planner regressions. Every case uses the public Planner.Result JSON contract so the same
 * file runs unchanged against ENGINE-002 for the red receipt (evidence/engine003-red.log).
 */
public final class Engine003PlannerTests {
    private static int passed, failed;

    private Engine003PlannerTests() {}

    private static void check(String id, boolean ok, Object detail) {
        if (ok) { passed++; System.out.println("PASS " + id); }
        else { failed++; System.out.println("FAIL " + id + " :: " + detail); }
    }

    /** Synthetic copy of the SIM-006 START_DS1-eligible frame shape (not a frozen cohort file). */
    static Map<String, Object> sim006StartFrame(String membership, long qp) {
        Map<String, Object> facts = new TreeMap<>();
        facts.put("gp", EngineTests.verified(975));
        facts.put("qp", EngineTests.verified(qp));
        for (String s : List.of("start", "melzar", "thalzar", "lozar", "ship", "elvarg", "finish"))
            facts.put("stage:ds1:" + s, EngineTests.verified(0));
        facts.put(EngineTests.DS1, EngineTests.verified(0));
        Map<String, Object> containers = new TreeMap<>();
        containers.put("inventory", Map.of("coverage", "PARTIAL", "items", Map.of()));
        Map<String, Object> frame = new TreeMap<>();
        frame.put("schema", "pathfinder.engine.account/1");
        frame.put("authority", "fixture");
        frame.put("account", "sim006-shape");
        frame.put("epoch", 1);
        frame.put("revision", 1);
        frame.put("accountType", EngineTests.verified("MAIN"));
        frame.put("membership", EngineTests.verified(membership));
        frame.put("questCoverage", "PARTIAL");
        frame.put("facts", facts);
        frame.put("containers", containers);
        return frame;
    }

    static Map<String, Object> json(Map<String, Object> frame, String goal) { return EngineTests.plan(frame, goal).json(); }

    @SuppressWarnings("unchecked")
    static Object at(Map<String, Object> root, String... path) {
        Object node = root;
        for (String p : path) {
            if (!(node instanceof Map)) return null;
            node = ((Map<String, Object>) node).get(p);
        }
        return node;
    }

    @SuppressWarnings("unchecked")
    static List<Map<String, Object>> steps(Map<String, Object> plan) { return (List<Map<String, Object>>) plan.get("steps"); }

    static List<Object> ids(Map<String, Object> plan) {
        List<Object> r = new java.util.ArrayList<>();
        for (Map<String, Object> s : steps(plan)) r.add(s.get("id"));
        return r;
    }

    static String first(Map<String, Object> plan) { return steps(plan).isEmpty() ? null : (String) steps(plan).get(0).get("id"); }

    public static void main(String[] args) throws Exception {
        // E3-P01 (SIM-006 issue #1, RC1+RC2): verified 32 QP start is offered although downstream shield/captain are unobserved.
        for (String membership : List.of("MEMBERS", "F2P")) {
            Map<String, Object> plan = json(sim006StartFrame(membership, 32), EngineTests.DS1);
            check("E3-P01 " + membership + " 32 QP verified start is READY with unresolved route",
                    "READY".equals(plan.get("status")) && "ds1:start".equals(first(plan)) && steps(plan).size() == 1
                            && "NEEDS_EVIDENCE".equals(at(plan, "feasibility", "status"))
                            && "IMMEDIATE".equals(at(plan, "readiness", "basis"))
                            && Boolean.FALSE.equals(plan.get("forecastGoal")), plan);
            check("E3-P02 " + membership + " route blocker stays visible (shield possession unknown)",
                    String.valueOf(at(plan, "feasibility", "reasons")).contains("item:1540"), plan);
        }
        // E3-P03: unknown immediate requirement still blocks READY.
        Map<String, Object> noQp = sim006StartFrame("MEMBERS", 32);
        EngineTests.facts(noQp).put("qp", Map.of("status", "UNKNOWN"));
        Map<String, Object> p3 = json(noQp, EngineTests.DS1);
        check("E3-P03 unknown QP never yields READY start", !"READY".equals(p3.get("status")) && !"ds1:start".equals(first(p3)), p3);
        EngineTests.facts(noQp).put("qp", Map.of("status", "STALE", "value", 40));
        Map<String, Object> p3b = json(noQp, EngineTests.DS1);
        check("E3-P03b stale QP never yields READY start", !"ds1:start".equals(first(p3b)), p3b);
        // E3-P04: insufficient verified QP never offers start.
        Map<String, Object> p4 = json(sim006StartFrame("MEMBERS", 31), EngineTests.DS1);
        check("E3-P04 31 QP does not offer ds1:start", !"ds1:start".equals(first(p4)), p4);
        // E3-P05: immediate offers never produce an output whose possession is unknown (no blind shield purchase).
        Map<String, Object> started = sim006StartFrame("MEMBERS", 32);
        EngineTests.fact(started, "stage:ds1:start", 1);
        Map<String, Object> p5 = json(started, EngineTests.DS1);
        check("E3-P05 unknown shield possession is not re-acquired blindly",
                first(p5) == null || !first(p5).startsWith("opt:shield"), p5);
        // E3-P06 (RC2): captain cannot be complete while start is verified incomplete; the planner derives it.
        Map<String, Object> derived = json(sim006StartFrame("MEMBERS", 32), EngineTests.DS1);
        check("E3-P06 derived incompleteness is reported", String.valueOf(derived.get("derived")).contains("stage:ds1:captain"), derived);
        // E3-P07: no derivation when the predecessor itself is unknown.
        // PF-01 migration (meaning unchanged): every captain prerequisite is unknown here. The original frame kept
        // Melzar/Thalzar/Lozar/ship verified incomplete, which since PF-01 soundly settles captain; see E3-P07b.
        Map<String, Object> unknownStart = sim006StartFrame("MEMBERS", 32);
        for (String s : List.of("start", "melzar", "thalzar", "lozar", "ship")) EngineTests.facts(unknownStart).remove("stage:ds1:" + s);
        Map<String, Object> p7 = json(unknownStart, EngineTests.DS1);
        check("E3-P07 unknown predecessor derives nothing", !String.valueOf(p7.get("derived")).contains("stage:ds1:captain")
                && !"READY".equals(p7.get("status")), p7);
        // E3-P07b (PF-01): the original E3-P07 frame. Start unknown, but a verified-incomplete captain prerequisite
        // (Melzar) settles captain; nothing becomes READY from the unknown start.
        Map<String, Object> originalP7 = sim006StartFrame("MEMBERS", 32);
        EngineTests.facts(originalP7).remove("stage:ds1:start");
        Map<String, Object> p7b = json(originalP7, EngineTests.DS1);
        check("E3-P07b verified-incomplete Melzar settles captain; unknown start offers nothing READY",
                String.valueOf(p7b.get("derived")).contains("stage:ds1:captain") && !"READY".equals(p7b.get("status")), p7b);
        // E3-P08 (RC2 on a complete route): removing only the unobserved captain stage gives the same full route.
        Map<String, Object> full = EngineTests.read("unknown-membership-preferred");
        Map<String, Object> withCaptain = json(full, EngineTests.DS1);
        EngineTests.facts(full).remove("stage:ds1:captain");
        Map<String, Object> withoutCaptain = json(full, EngineTests.DS1);
        check("E3-P08 unobserved captain with verified-incomplete predecessors keeps the full route",
                Boolean.TRUE.equals(withoutCaptain.get("forecastGoal")) && ids(withoutCaptain).equals(ids(withCaptain)),
                List.of(withCaptain.get("status"), withoutCaptain.get("status"), withoutCaptain.get("reasons")));
        // E3-P09: proven-infeasible routes do not get an immediate offer (verified F2P world, Bowfa members-only).
        Map<String, Object> f2pBow = EngineTests.bow("IRONMAN", true, 0, 150);
        f2pBow.put("world", EngineTests.verified("F2P"));
        Map<String, Object> p9 = json(f2pBow, EngineTests.BOW);
        check("E3-P09 UNSUPPORTED route has no immediate offer", steps(p9).isEmpty(), p9);
        // E3-P10: conflict still fails closed with no steps.
        Map<String, Object> conflict = sim006StartFrame("MEMBERS", 32);
        EngineTests.fact(conflict, "stage:ds1:captain", 1);
        Map<String, Object> p10 = json(conflict, EngineTests.DS1);
        check("E3-P10 contradictory stages still CONFLICT", "CONFLICT".equals(p10.get("status")) && steps(p10).isEmpty(), p10);
        // E3-P11: feasible routes keep the ENGINE-002 ROUTE basis and full forecast.
        Map<String, Object> p11 = json(EngineTests.read("unknown-membership-preferred"), EngineTests.DS1);
        check("E3-P11 feasible route keeps ROUTE basis", "ROUTE".equals(at(p11, "readiness", "basis"))
                && "FEASIBLE".equals(at(p11, "feasibility", "status")) && steps(p11).size() > 1, p11.get("status"));
        // E3-P12: Bowfa uses the same readiness/feasibility contract (shared observation and outcome contract).
        Map<String, Object> bow = EngineTests.bow("IRONMAN", true, 1, 150);
        Map<String, Object> p12 = json(bow, EngineTests.BOW);
        check("E3-P12 Bowfa plan carries readiness and feasibility", at(p12, "readiness", "status") != null
                && at(p12, "feasibility", "status") != null && "pathfinder.engine.plan/2".equals(p12.get("schema")), p12.get("schema"));
        // E3-P13 (mutation M11): a provably unsupported route gets no immediate work even when a local step is ready.
        Map<String, Object> paid = new TreeMap<>();
        paid.put("schema", "pathfinder.engine.account/1"); paid.put("authority", "fixture"); paid.put("account", "unsupported");
        paid.put("epoch", 1); paid.put("revision", 1);
        paid.put("facts", new TreeMap<>(Map.of("stage:paid", EngineTests.verified(0), "stage:x", EngineTests.verified(0))));
        Map<String, Object> boxes = new TreeMap<>();
        for (String c : List.of("bank", "inventory", "equipment")) boxes.put(c, Map.of("coverage", "COMPLETE", "items", Map.of()));
        paid.put("containers", boxes);
        Catalog tiny = new Catalog(Map.of("schema", "pathfinder.engine.catalog/1", "version", "test",
                "goals", Map.of("fixture:goal", List.of("stage:paid")), "questNames", Map.of(),
                "external", List.of("item:10", "stage:paid", "stage:x"),
                "actions", List.of(
                        Map.of("id", "c:pay", "label", "pay", "access", "ANY", "mode", "ANY", "kind", "EXACT", "effort", 1, "source", "fixture",
                                "needs", Map.of("item:10", 1, "stage:x", 1), "grants", Map.of("stage:paid", 1)),
                        Map.of("id", "x:make", "label", "make", "access", "ANY", "mode", "ANY", "kind", "EXACT", "effort", 1, "source", "fixture",
                                "grants", Map.of("stage:x", 1)))));
        Map<String, Object> p13 = new Planner(tiny).plan(new Snapshot(paid), "fixture:goal").json();
        check("E3-P13 UNSUPPORTED (item:10 has no producer) offers no immediate step",
                "UNSUPPORTED".equals(at(p13, "feasibility", "status")) && steps(p13).isEmpty(), p13);
        System.out.println(passed + " ENGINE-003 planner checks passed, " + failed + " failed.");
        if (failed > 0) System.exit(1);
    }
}
