package pf;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * PF-01d. Per-action outcome class, duration range and evidence, kept apart from the rules catalog so that rules
 * (requirements, costs, grants) and estimates (time, uncertainty) cannot be confused. Pinned to the catalog digest;
 * every catalog action must have exactly one entry. Read-only: the planner's route selection never uses it.
 */
public final class ActionModel {
    public static final String SCHEMA = "pathfinder.engine.action-model/1";

    /** DETERMINISTIC: fixed effects once requirements are met. PROBABILISTIC: may fail; failure grants nothing.
     *  VARIABLE_YIELD: amount per unit of time is uncertain (earning, training). None of these is ever "guaranteed":
     *  only an observed receipt changes the account. */
    public enum Outcome { DETERMINISTIC, PROBABILISTIC, VARIABLE_YIELD }

    public static final class Entry {
        public final String id;
        public final Outcome outcome;
        /** [low, expected, high] seconds per execution or batch unit; null for VARIABLE_YIELD. */
        public final long[] seconds;
        /** VARIABLE_YIELD only: seconds [low, expected, high] per rateQuantity of rateTarget. */
        public final String rateTarget;
        public final long rateQuantity;
        public final long[] rateSeconds;
        public final List<String> evidence;
        public final String note;
        public final Map<String, Object> failure;

        Entry(String id, Map<String, Object> row, Catalog.Action action) {
            this.id = id;
            outcome = Outcome.valueOf(Catalog.text(row.get("outcome")));
            evidence = List.copyOf(texts(row.get("evidence")));
            if (evidence.isEmpty()) throw new IllegalArgumentException("evidence required: " + id);
            note = Catalog.text(row.get("note"));
            if (outcome == Outcome.VARIABLE_YIELD) {
                if (!Set.of("EARN", "TRAIN").contains(action.kind))
                    throw new IllegalArgumentException("variable yield needs an EARN or TRAIN action: " + id);
                if (row.containsKey("seconds")) throw new IllegalArgumentException("variable yield uses rate: " + id);
                Map<String, Object> rate = Catalog.object(row.get("rate"));
                rateTarget = Catalog.key(rate.get("target"));
                if (!action.grants.containsKey(rateTarget)) throw new IllegalArgumentException("rate target not granted: " + id);
                rateQuantity = Catalog.positive(rate.get("quantity"));
                rateSeconds = range(rate.get("seconds"), id);
                seconds = null;
            } else {
                if (Set.of("EARN", "TRAIN").contains(action.kind))
                    throw new IllegalArgumentException("EARN/TRAIN must be VARIABLE_YIELD: " + id);
                if ("ATTEMPT".equals(action.kind) && outcome != Outcome.PROBABILISTIC)
                    throw new IllegalArgumentException("ATTEMPT must be PROBABILISTIC: " + id);
                if (action.risk && outcome != Outcome.PROBABILISTIC)
                    throw new IllegalArgumentException("risky action must be PROBABILISTIC: " + id);
                seconds = range(row.get("seconds"), id);
                rateTarget = null;
                rateQuantity = 0;
                rateSeconds = null;
            }
            if (outcome == Outcome.PROBABILISTIC) {
                failure = Collections.unmodifiableMap(new TreeMap<>(Catalog.object(row.get("failure"))));
                if (!Boolean.FALSE.equals(failure.get("grantsOnFailure")))
                    throw new IllegalArgumentException("a failed attempt never grants: " + id);
            } else {
                if (row.containsKey("failure")) throw new IllegalArgumentException("failure model on non-probabilistic action: " + id);
                failure = Map.of();
            }
        }

        /** Duration of a projected step: per unit (batch) or scaled by the forecast quantity (variable yield). */
        long[] estimate(Planner.Step step) {
            long units = 1;
            if (outcome == Outcome.VARIABLE_YIELD) {
                long quantity = step.forecast.getOrDefault(rateTarget, 0L);
                long[] out = new long[3];
                for (int i = 0; i < 3; i++) out[i] = ceilDiv(Math.multiplyExact(rateSeconds[i], quantity), rateQuantity);
                return out;
            }
            if (step.action.progressive()) units = step.forecast.getOrDefault(step.action.progressKey, 0L);
            else if (step.action.batch) {
                String first = step.action.grants.keySet().iterator().next();
                units = step.forecast.getOrDefault(first, 0L) / step.action.grants.get(first);
            }
            return new long[] {Math.multiplyExact(seconds[0], units), Math.multiplyExact(seconds[1], units),
                    Math.multiplyExact(seconds[2], units)};
        }
    }

    public final String version, catalogSha256, basis;
    public final boolean calibrated;
    public final Map<String, Entry> entries;

    public ActionModel(Map<String, Object> doc, Catalog catalog, String catalogDigest) {
        if (!SCHEMA.equals(doc.get("schema"))) throw new IllegalArgumentException("action model schema");
        version = Catalog.text(doc.get("version"));
        catalogSha256 = Catalog.text(doc.get("catalogSha256"));
        if (!catalogSha256.equals(catalogDigest)) throw new IllegalArgumentException("action model pinned to another catalog");
        basis = Catalog.text(doc.get("basis"));
        Object flag = doc.get("calibrated");
        if (!(flag instanceof Boolean)) throw new IllegalArgumentException("calibrated flag required");
        calibrated = (Boolean) flag;
        Map<String, Entry> rows = new TreeMap<>();
        Catalog.object(doc.get("actions")).forEach((id, raw) -> {
            Catalog.Action action = catalog.actions.get(id);
            if (action == null) throw new IllegalArgumentException("model entry for unknown action " + id);
            rows.put(id, new Entry(id, Catalog.object(raw), action));
        });
        for (String id : catalog.actions.keySet())
            if (!rows.containsKey(id)) throw new IllegalArgumentException("action without model entry: " + id);
        entries = Collections.unmodifiableMap(rows);
    }

    private static long[] range(Object raw, String id) {
        List<?> values = Catalog.list(raw);
        if (values.size() != 3) throw new IllegalArgumentException("range needs [low, expected, high]: " + id);
        long[] out = new long[3];
        for (int i = 0; i < 3; i++) out[i] = Catalog.positive(values.get(i));
        if (out[0] > out[1] || out[1] > out[2]) throw new IllegalArgumentException("range out of order: " + id);
        return out;
    }

    private static List<String> texts(Object raw) {
        List<String> out = new java.util.ArrayList<>();
        for (Object v : Catalog.list(raw)) out.add(Catalog.text(v));
        return out;
    }

    private static long ceilDiv(long a, long b) { return (a + b - 1) / b; }
}
