package pf;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * PF-01d. {@code pathfinder.interface/1}: the minimal versioned boundary between Pathfinder and an independent
 * world/verification laboratory. Four exchanges, each a single JSON object in and out:
 *
 * <ul>
 * <li>{@code DESCRIBE} → {@code DESCRIPTION}: goals and every action (requirements, consumption, production,
 *     restrictions, checkpoints, outcome class, duration range, evidence), pinned by digests.</li>
 * <li>{@code PLAN_REQUEST} (account state + goal + limits) → {@code PLAN_RESPONSE} (recommendation and projected
 *     route, observation requests, certainty, estimate, search report).</li>
 * <li>{@code OUTCOME_REPORT} (account state + observed receipt) → {@code OUTCOME_DECISION} (ledger verdict and, when
 *     accepted, the next account frame).</li>
 * <li>Any malformed or unsupported message → {@code ERROR} with a stable code.</li>
 * </ul>
 *
 * The account state is {@code pathfinder.engine.account/1} unchanged and remains the only carrier of facts; the
 * engine never writes a forecast into it. This class adds no planning logic: it calls the existing Planner and
 * Ledger and labels their output.
 */
public final class Interface {
    public static final String SCHEMA = "pathfinder.interface/1";
    public static final String ENGINE = "pf-01d";
    private static final Pattern OBSERVE = Pattern.compile("^observe ([a-z][a-z0-9:_-]*)");
    private static final Set<String> REQUEST_FIELDS = Set.of("schema", "type", "requestId", "account", "goal", "limits", "receipt");

    private final Catalog catalog;
    private final ActionModel model;
    private final String catalogSha, modelSha;

    public Interface(Catalog catalog, ActionModel model, String catalogSha, String modelSha) {
        this.catalog = catalog;
        this.model = model;
        this.catalogSha = catalogSha;
        this.modelSha = modelSha;
    }

    public Map<String, Object> handle(Map<String, Object> message) {
        String requestId = null;
        try {
            if (message.get("requestId") instanceof String) requestId = Catalog.key(message.get("requestId"));
            if (!SCHEMA.equals(message.get("schema"))) return error(requestId, "SCHEMA", "expected schema " + SCHEMA);
            for (String key : message.keySet())
                if (!REQUEST_FIELDS.contains(key)) return error(requestId, "MALFORMED", "unknown field " + key);
            String type = message.get("type") instanceof String ? (String) message.get("type") : "";
            switch (type) {
                case "DESCRIBE": return describe(requestId);
                case "PLAN_REQUEST": return plan(requestId, message);
                case "OUTCOME_REPORT": return outcome(requestId, message);
                default: return error(requestId, "UNSUPPORTED_TYPE", "type must be DESCRIBE, PLAN_REQUEST or OUTCOME_REPORT");
            }
        } catch (IllegalArgumentException | ArithmeticException | IllegalStateException e) {
            return error(requestId, "MALFORMED", e.getMessage());
        }
    }

    private Map<String, Object> envelope(String type, String requestId) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("schema", SCHEMA);
        root.put("type", type);
        root.put("requestId", requestId);
        return root;
    }

    private Map<String, Object> knowledge() {
        Map<String, Object> k = new LinkedHashMap<>();
        k.put("engine", ENGINE);
        k.put("catalogVersion", catalog.version);
        k.put("catalogSha256", catalogSha);
        k.put("actionModelVersion", model.version);
        k.put("actionModelSha256", modelSha);
        k.put("actionModelBasis", model.basis);
        k.put("actionModelCalibrated", model.calibrated);
        return k;
    }

    /** Insertion-ordered map: Map.of iteration order varies between JVM runs, which would break byte-level replay. */
    private static Map<String, Object> ordered(Object... pairs) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) out.put((String) pairs[i], pairs[i + 1]);
        return out;
    }

    static Map<String, Object> error(String requestId, String code, String message) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("schema", SCHEMA);
        root.put("type", "ERROR");
        root.put("requestId", requestId);
        root.put("code", code);
        root.put("message", message == null ? code : message);
        return root;
    }

    // ---- DESCRIBE

    private Map<String, Object> describe(String requestId) {
        Map<String, Object> root = envelope("DESCRIPTION", requestId);
        root.put("knowledge", knowledge());
        Map<String, Object> goals = new TreeMap<>();
        catalog.goals.forEach((id, targets) -> goals.put(id, Map.of("satisfiedByAnyOf", targets)));
        root.put("goals", goals);
        root.put("modes", List.of("GOAL"));
        List<Object> actions = new ArrayList<>();
        for (Catalog.Action a : catalog.actions.values()) actions.add(describe(a));
        root.put("actions", actions);
        return root;
    }

    private Map<String, Object> describe(Catalog.Action a) {
        ActionModel.Entry e = model.entries.get(a.id);
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", a.id);
        row.put("label", a.label);
        row.put("kind", a.kind);
        row.put("requires", new TreeMap<>(a.needs));
        Map<String, Object> consumes = new TreeMap<>(a.spend);
        if (!a.priceKey.isEmpty()) consumes.put("gp", ordered("priceKey", a.priceKey, "quantity", a.priceQuantity));
        row.put("consumes", consumes);
        row.put("produces", new TreeMap<>(a.grants));
        row.put("checkpoints", checkpoints(a));
        row.put("oneTime", a.once.isEmpty() ? null : a.once);
        // PF-E02-R1: a progress action is reported as batch (v1 meaning: consumes/produces are per unit); the plan step
        // gives the exact remaining units. No v1 shape change.
        row.put("batch", a.batch || a.progressive());
        row.put("restrictions", restrictions(a));
        row.put("choiceGroup", a.choice.isEmpty() ? null : a.choice);
        row.put("outcome", e.outcome.name());
        row.put("duration", duration(e));
        if (!e.failure.isEmpty()) row.put("failure", failure(a, e));
        row.put("evidence", evidence(a, e));
        return row;
    }

    private static List<String> checkpoints(Catalog.Action a) {
        List<String> out = new ArrayList<>();
        for (String k : a.grants.keySet()) if (k.startsWith("stage:") || k.startsWith("quest:") || k.startsWith("unlock:")) out.add(k);
        return out;
    }

    private static Map<String, Object> restrictions(Catalog.Action a) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("membership", a.access.equals("MEMBERS") ? "MEMBERS" : "ANY");
        r.put("accountType", a.mode);
        r.put("wilderness", a.risk);
        r.put("partner", a.partner);
        r.put("market", !a.priceKey.isEmpty());
        return r;
    }

    private Map<String, Object> duration(ActionModel.Entry e) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("basis", model.basis);
        d.put("calibrated", model.calibrated);
        if (e.outcome == ActionModel.Outcome.VARIABLE_YIELD) {
            d.put("per", ordered("target", e.rateTarget, "quantity", e.rateQuantity));
            d.put("seconds", seconds(e.rateSeconds));
        } else {
            d.put("per", "EXECUTION_OR_BATCH_UNIT");
            d.put("seconds", seconds(e.seconds));
        }
        return d;
    }

    private static List<Long> seconds(long[] v) { return List.of(v[0], v[1], v[2]); }

    /** Action-model failure description plus the catalog's observed-failure losses (PF-E02); same v1 object shape. */
    private static Map<String, Object> failure(Catalog.Action a, ActionModel.Entry e) {
        Map<String, Object> f = new TreeMap<>(e.failure);
        if (!a.onFailure.isEmpty()) f.put("consumesOnFailure", new TreeMap<>(a.onFailure));
        return f;
    }

    private static Map<String, Object> evidence(Catalog.Action a, ActionModel.Entry e) {
        Map<String, Object> ev = new LinkedHashMap<>();
        ev.put("rules", a.source);
        ev.put("model", e.evidence);
        ev.put("note", e.note);
        return ev;
    }

    // ---- PLAN

    private Map<String, Object> plan(String requestId, Map<String, Object> message) {
        Map<String, Object> goal = Catalog.object(message.get("goal"));
        String mode = goal.get("mode") instanceof String ? (String) goal.get("mode") : "";
        if (!"GOAL".equals(mode)) return error(requestId, "UNSUPPORTED_MODE", "only GOAL is implemented; DISCOVERY is PF-03");
        String goalId = Catalog.key(goal.get("id"));
        if (!catalog.goals.containsKey(goalId)) return error(requestId, "UNKNOWN_GOAL", goalId);
        if (goal.containsKey("target")) return error(requestId, "UNSUPPORTED_MODE", "numeric targets are PF-03");
        Planner.Limits limits = Planner.Limits.DEFAULT;
        if (message.get("limits") != null) {
            Map<String, Object> l = Catalog.object(message.get("limits"));
            for (String key : l.keySet())
                if (!Set.of("maxExpansions", "deadlineMillis").contains(key)) return error(requestId, "MALFORMED", "unknown limit " + key);
            long nodes = l.containsKey("maxExpansions") ? Catalog.positive(l.get("maxExpansions")) : Planner.MAX_EXPANSIONS;
            long deadline = l.containsKey("deadlineMillis") ? Catalog.unsigned(l.get("deadlineMillis")) : 0;
            if (nodes > Planner.MAX_EXPANSIONS) return error(requestId, "LIMIT", "maxExpansions above " + Planner.MAX_EXPANSIONS);
            if (deadline > 60_000) return error(requestId, "LIMIT", "deadlineMillis above 60000");
            limits = new Planner.Limits((int) nodes, deadline);
        }
        Map<String, Object> account = Catalog.object(message.get("account"));
        if ("pathfinder.account/1".equals(account.get("schema"))) account = LegacySnapshot.convert(account, catalog);
        Snapshot snapshot = new Snapshot(account);
        Planner.Result result = new Planner(catalog).plan(snapshot, goalId, limits);
        return response(requestId, goalId, snapshot, result, limits);
    }

    Map<String, Object> response(String requestId, String goalId, Snapshot snapshot, Planner.Result result, Planner.Limits limits) {
        Map<String, Object> root = envelope("PLAN_RESPONSE", requestId);
        root.put("fence", new TreeMap<>(snapshot.fence()));
        root.put("knowledge", knowledge());
        root.put("goal", ordered("mode", "GOAL", "id", goalId));
        Map<String, Object> engine = result.json();
        root.put("status", result.status.name());
        root.put("readiness", engine.get("readiness"));
        root.put("feasibility", engine.get("feasibility"));
        List<Object> route = new ArrayList<>();
        long[] total = new long[3];
        int probabilistic = 0, variable = 0;
        for (int i = 0; i < result.steps.size(); i++) {
            Planner.Step step = result.steps.get(i);
            ActionModel.Entry e = model.entries.get(step.action.id);
            long[] est = e.estimate(step);
            for (int j = 0; j < 3; j++) total[j] = Math.addExact(total[j], est[j]);
            if (e.outcome == ActionModel.Outcome.PROBABILISTIC) probabilistic++;
            if (e.outcome == ActionModel.Outcome.VARIABLE_YIELD) variable++;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("index", i);
            row.put("actionId", step.action.id);
            row.put("label", step.action.label);
            row.put("kind", step.action.kind);
            row.put("projection", i == 0 ? "RECOMMENDED" : "FORECAST");
            row.put("requires", new TreeMap<>(step.need));
            row.put("consumes", new TreeMap<>(step.spend));
            row.put("produces", new TreeMap<>(step.forecast));
            row.put("checkpoints", checkpoints(step.action));
            row.put("restrictions", restrictions(step.action));
            row.put("outcome", e.outcome.name());
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("seconds", seconds(est));
            d.put("basis", model.basis);
            d.put("calibrated", model.calibrated);
            row.put("duration", d);
            if (!e.failure.isEmpty()) row.put("failure", failure(step.action, e));
            row.put("evidence", evidence(step.action, e));
            route.add(row);
        }
        Map<String, Object> recommendation = null;
        if (!result.steps.isEmpty()) {
            recommendation = new LinkedHashMap<>();
            recommendation.put("actionId", result.steps.get(0).action.id);
            recommendation.put("readyNow", result.status == Planner.Status.READY);
            recommendation.put("basis", result.basis.name());
            recommendation.put("confirm", result.status == Planner.Status.CHECKPOINT ? result.reasons : List.of());
        }
        root.put("recommendation", recommendation);
        root.put("route", route);
        root.put("certainty", certainty(result, probabilistic, variable));
        Map<String, Object> estimate = new LinkedHashMap<>();
        estimate.put("seconds", seconds(total));
        estimate.put("aggregation", "SUM_OF_STEP_BOUNDS");
        estimate.put("scope", result.basis == Planner.Basis.ROUTE ? "FULL_ROUTE" : result.basis == Planner.Basis.IMMEDIATE ? "FIRST_ACTION_ONLY" : "NONE");
        estimate.put("calibrated", model.calibrated);
        estimate.put("probabilisticSteps", probabilistic);
        estimate.put("variableYieldSteps", variable);
        root.put("estimate", estimate);
        root.put("observe", observe(result));
        root.put("reasons", result.reasons);
        root.put("derived", result.derived);
        root.put("alternatives", engine.get("alternatives"));
        Map<String, Object> search = new LinkedHashMap<>();
        search.put("expansions", result.expansions);
        search.put("expansionLimit", result.expansionLimit);
        search.put("deadlineMillis", limits.deadlineMillis);
        search.put("capped", result.capped);
        search.put("cutoff", result.cutoff);
        root.put("search", search);
        return root;
    }

    /**
     * Never "guaranteed": the only certain state is one already observed. A projected route is CONDITIONAL when every
     * step is deterministic given its observed requirements, and PROBABILISTIC as soon as one step may fail or has
     * uncertain yield.
     */
    static String certainty(Planner.Result result, int probabilistic, int variable) {
        if ("COMPLETE".equals(result.feasibility)) return "OBSERVED_COMPLETE";
        if (!"FEASIBLE".equals(result.feasibility)) return "UNRESOLVED";
        return probabilistic + variable > 0 ? "PROBABILISTIC" : "CONDITIONAL";
    }

    static List<String> observe(Planner.Result result) {
        Set<String> keys = new LinkedHashSet<>();
        List<String> lines = new ArrayList<>(result.feasibilityReasons);
        lines.addAll(result.reasons);
        for (String line : lines) {
            if (line.startsWith("observe account type")) { keys.add("accountType"); continue; }
            Matcher m = OBSERVE.matcher(line);
            if (m.find()) keys.add(m.group(1));
            if (line.startsWith("Verify the current world")) keys.add("world");
        }
        return new ArrayList<>(keys);
    }

    // ---- OUTCOME

    private Map<String, Object> outcome(String requestId, Map<String, Object> message) {
        Map<String, Object> account = Catalog.object(message.get("account"));
        Map<String, Object> receipt = Catalog.object(message.get("receipt"));
        Ledger.Decision decision = new Ledger(catalog).apply(account, receipt);
        Map<String, Object> root = envelope("OUTCOME_DECISION", requestId);
        root.put("knowledge", knowledge());
        root.put("verdict", decision.verdict.name());
        root.put("reason", decision.reason);
        root.put("attemptId", decision.attemptId);
        root.put("actionId", decision.actionId);
        root.put("balances", new TreeMap<>(decision.balances));
        root.put("account", decision.frame);
        return root;
    }
}
