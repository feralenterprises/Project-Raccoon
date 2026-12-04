package pf;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

public final class Catalog {
    private static final Set<String> KINDS = Set.of("EXACT", "QUEST", "ATTEMPT", "EARN", "TRAIN");

    public static final class Action {
        public final String id, label, access, mode, kind, once, source, choice, priceKey;
        public final Map<String, Long> needs, spend, grants;
        /** PF-E02: resources an observed failed attempt may also lose (beyond spend), e.g. leaving Crandor after a death. */
        public final Map<String, Long> onFailure;
        /**
         * PF-E02-R1: progress-bounded action. It raises the observed counter {@code progressKey} to {@code progressTarget};
         * spend and the counter grant are per remaining unit (target minus the exactly observed counter), other grants
         * are fixed. Empty when the action is not progress-bounded.
         */
        public final String progressKey;
        public final long progressTarget;
        public final long priceQuantity;
        public final int effort;
        public final boolean risk, partner, batch;

        Action(Map<String, Object> row) {
            id = key(row.get("id"));
            label = text(row.get("label"));
            source = text(row.get("source"));
            access = allowed(row, "access", "ANY", "MEMBERS");
            mode = allowed(row, "mode", "ANY", "MAIN", "IRONMAN");
            kind = text(row.get("kind"));
            if (!KINDS.contains(kind)) throw new IllegalArgumentException("action kind: " + id);
            once = optionalKey(row.get("once"));
            choice = optionalKey(row.get("choice"));
            priceKey = optionalKey(row.get("priceKey"));
            priceQuantity = priceKey.isEmpty() ? 0 : positive(row.get("priceQuantity"));
            effort = Math.toIntExact(positive(row.get("effort")));
            risk = flag(row, "risk");
            partner = flag(row, "partner");
            batch = flag(row, "batch");
            if (batch && (!once.isEmpty() || !kind.equals("EXACT")))
                throw new IllegalArgumentException("invalid batching: " + id);
            needs = amounts(row.get("needs"), true);
            spend = amounts(row.get("spend"), true);
            grants = amounts(row.get("grants"), false);
            onFailure = amounts(row.get("onFailure"), true);
            if (row.get("progress") == null) {
                progressKey = "";
                progressTarget = 0;
            } else {
                Map<String, Object> progress = object(row.get("progress"));
                progressKey = key(progress.get("key"));
                progressTarget = positive(progress.get("target"));
                if (!progressKey.startsWith("state:") || batch || !kind.equals("EXACT") || !priceKey.isEmpty()
                        || grants.getOrDefault(progressKey, 0L) != 1 || spend.isEmpty() || spend.containsKey(progressKey))
                    throw new IllegalArgumentException("invalid progress contract: " + id);
            }
            if (grants.isEmpty()) throw new IllegalArgumentException("empty effects: " + id);
            if (!once.isEmpty() && grants.getOrDefault(once, 0L) != 1)
                throw new IllegalArgumentException("one-time token must be granted: " + id);
            if (kind.equals("EARN") && (!grants.keySet().equals(Set.of("gp")) || spend.containsKey("gp")))
                throw new IllegalArgumentException("earn grant/capital contract: " + id);
            if (kind.equals("TRAIN") && (grants.size() != 1 || !grants.keySet().iterator().next().startsWith("xp:")))
                throw new IllegalArgumentException("training target contract: " + id);
            if (kind.equals("QUEST") && once.isEmpty())
                throw new IllegalArgumentException("quest needs idempotency token: " + id);
        }

        public boolean progressive() { return !progressKey.isEmpty(); }

        /** Remaining units from the current counter: -1 when not exactly known, 0 when already at target. */
        public long remaining(Snapshot.Quantity current) {
            if (!current.exact) return -1;
            return Math.max(0, progressTarget - current.lower);
        }

        /** Spend for {@code units} executions (batch) or remaining units (progress); price added by callers. */
        public Map<String, Long> spendFor(long units) {
            Map<String, Long> out = new TreeMap<>();
            spend.forEach((k, v) -> out.put(k, Math.multiplyExact(v, units)));
            return out;
        }

        /** Grants for {@code units}: all scale for batch; only the progress counter scales for progress actions. */
        public Map<String, Long> grantsFor(long units) {
            Map<String, Long> out = new TreeMap<>();
            grants.forEach((k, v) -> out.put(k, progressive() && !k.equals(progressKey) ? v : Math.multiplyExact(v, units)));
            return out;
        }
    }

    public final String version;
    public final Map<String, List<String>> goals;
    public final Map<String, String> questNames;
    public final Map<String, Action> actions;
    final Map<String, List<Action>> producers;
    final Set<String> external;
    private final Map<String, Set<String>> progressionRequires;
    /** PF-01: progressionRequires plus producer-implied rules; used only to derive "exactly incomplete". */
    private final Map<String, Set<String>> inferenceRules;
    /** PF-E02: catalog-internal state facts that are exactly zero while a milestone every producer requires is incomplete. */
    private final Map<String, Set<String>> stateRules;
    /** PF-E02-R1: inclusive upper bounds of catalog-internal state facts; an observed value above is a conflict. */
    final Map<String, Long> bounds;
    /** PF-E02-R1: observation equivalences "observed == value iff implies == equals" (compatibility inputs). */
    final List<long[]> aliasValues;
    final List<String[]> aliasKeys;

    public Catalog(Map<String, Object> doc) {
        if (!"pathfinder.engine.catalog/1".equals(doc.get("schema"))) throw new IllegalArgumentException("catalog schema");
        version = text(doc.get("version"));
        Map<String, List<String>> targets = new TreeMap<>();
        object(doc.get("goals")).forEach((k, v) -> {
            List<String> alternatives = new ArrayList<>();
            for (Object target : list(v)) alternatives.add(key(target));
            if (alternatives.isEmpty() || Set.copyOf(alternatives).size() != alternatives.size())
                throw new IllegalArgumentException("invalid goal " + k);
            targets.put(key(k), List.copyOf(alternatives));
        });
        goals = Collections.unmodifiableMap(targets);
        Map<String, String> names = new TreeMap<>();
        object(doc.get("questNames")).forEach((k, v) -> names.put(text(k), key(v)));
        questNames = Collections.unmodifiableMap(names);
        Set<String> inputs = new TreeSet<>();
        for (Object entry : list(doc.get("external"))) {
            if (!inputs.add(key(entry))) throw new IllegalArgumentException("duplicate external fact");
        }
        external = Set.copyOf(inputs);
        Map<String, Action> all = new LinkedHashMap<>();
        Map<String, List<Action>> index = new TreeMap<>();
        for (Object row : list(doc.get("actions"))) {
            Action action = new Action(object(row));
            if (all.putIfAbsent(action.id, action) != null) throw new IllegalArgumentException("duplicate action " + action.id);
            for (String item : action.grants.keySet()) index.computeIfAbsent(item, k -> new ArrayList<>()).add(action);
        }
        actions = Collections.unmodifiableMap(all);
        index.replaceAll((k, v) -> List.copyOf(v));
        producers = Collections.unmodifiableMap(index);
        progressionRequires = readProgression(doc.get("progressionRequires"));
        Map<String, Long> limits = new TreeMap<>();
        if (doc.get("bounds") != null)
            object(doc.get("bounds")).forEach((k, v) -> {
                if (!k.startsWith("state:")) throw new IllegalArgumentException("bounds apply to state facts: " + k);
                limits.put(key(k), positive(v));
            });
        bounds = Collections.unmodifiableMap(limits);
        List<long[]> values = new ArrayList<>();
        List<String[]> keys = new ArrayList<>();
        if (doc.get("aliases") != null)
            for (Object raw : list(doc.get("aliases"))) {
                Map<String, Object> alias = object(raw);
                keys.add(new String[] {key(alias.get("observed")), key(alias.get("implies"))});
                values.add(new long[] {unsigned(alias.get("value")), unsigned(alias.get("equals"))});
            }
        aliasKeys = List.copyOf(keys);
        aliasValues = List.copyOf(values);
        inferenceRules = inferenceRules();
        stateRules = stateRules();
        validate();
    }

    /**
     * PF-01 (PF01-F1). A one-time milestone that only the catalog can produce is complete only if one of its producers
     * ran, and each producer needed its milestone prerequisites at that time. So a stage/quest prerequisite that
     * EVERY producer needs is implied by the milestone, exactly like a progressionRequires entry, and its contrapositive
     * is sound. Restricted to stage:/quest: facts on both sides (monotonic milestones) and to milestones whose every
     * producer is the one-time action for that milestone; a milestone without a catalog producer is never derived. Quantity needs (coins, XP, items, QP) are never used. Used
     * only by {@link #derivedIncomplete}; conflict detection keeps the explicit rules.
     */
    private Map<String, Set<String>> inferenceRules() {
        Map<String, Set<String>> rules = new TreeMap<>();
        progressionRequires.forEach((fact, required) -> rules.put(fact, new TreeSet<>(required)));
        producers.forEach((fact, makers) -> {
            if (!milestone(fact)) return;
            Set<String> shared = null;
            for (Action maker : makers) {
                if (!maker.once.equals(fact)) return;
                Set<String> required = new TreeSet<>();
                maker.needs.forEach((need, amount) -> { if (milestone(need) && amount >= 1 && !need.equals(fact)) required.add(need); });
                if (shared == null) shared = required; else shared.retainAll(required);
            }
            if (shared != null && !shared.isEmpty()) rules.computeIfAbsent(fact, k -> new TreeSet<>()).addAll(shared);
        });
        rules.replaceAll((k, v) -> Collections.unmodifiableSet(v));
        return Collections.unmodifiableMap(rules);
    }

    /**
     * PF-E02. A {@code state:} fact is catalog-internal by declaration (prefix): it changes only through catalog
     * actions. If every producer requires, through its needs and the permanent progression closure, some milestone M,
     * then while M is exactly incomplete no producer can have run, so the state is exactly zero. Example: no one is on
     * Crandor before hiring Ned. Like RC2, only zeros are derived and observed values are never overwritten.
     */
    private Map<String, Set<String>> stateRules() {
        Map<String, Set<String>> rules = new TreeMap<>();
        producers.forEach((fact, makers) -> {
            // The catalog's "external" list names every referenced key, so the state: prefix is the declaration.
            if (!fact.startsWith("state:")) return;
            Set<String> shared = null;
            for (Action maker : makers) {
                Set<String> implied = new TreeSet<>();
                ArrayDeque<String> work = new ArrayDeque<>();
                maker.needs.forEach((need, amount) -> { if (milestone(need) && amount >= 1) work.add(need); });
                while (!work.isEmpty()) {
                    String m = work.removeFirst();
                    if (implied.add(m)) work.addAll(inferenceRules.getOrDefault(m, Set.of()));
                }
                if (shared == null) shared = implied; else shared.retainAll(implied);
            }
            if (shared != null && !shared.isEmpty()) rules.put(fact, Collections.unmodifiableSet(shared));
        });
        return Collections.unmodifiableMap(rules);
    }

    private static boolean milestone(String fact) { return fact.startsWith("stage:") || fact.startsWith("quest:"); }

    // These are permanent observation implications, independent of action costs and temporary gates.
    private Map<String, Set<String>> readProgression(Object input) {
        Map<String, Set<String>> rules = new TreeMap<>();
        optionalObject(input).forEach((fact, raw) -> {
            requireProgressionFact(fact);
            Set<String> required = new TreeSet<>();
            for (Object value : list(raw)) {
                String prerequisite = key(value);
                requireProgressionFact(prerequisite);
                if (fact.equals(prerequisite) || !required.add(prerequisite))
                    throw new IllegalArgumentException("invalid progression implication for " + fact);
            }
            if (required.isEmpty()) throw new IllegalArgumentException("empty progression rule for " + fact);
            rules.put(fact, Collections.unmodifiableSet(required));
        });
        return Collections.unmodifiableMap(rules);
    }

    private void requireProgressionFact(String fact) {
        if ((!fact.startsWith("stage:") && !fact.startsWith("quest:"))
                || (!external.contains(fact) && !producers.containsKey(fact))) {
            throw new IllegalArgumentException("unknown progression fact " + fact);
        }
    }

    List<String> progressionConflicts(Snapshot snapshot) {
        List<String> conflicts = new ArrayList<>();
        // PF-E02-R1: bounded state outside its range, and contradictory equivalent observations.
        bounds.forEach((fact, max) -> {
            Snapshot.Quantity q = snapshot.read(fact);
            if (q.lower > max) conflicts.add(fact + " is observed at " + q.lower + " but cannot exceed " + max);
        });
        for (int i = 0; i < aliasKeys.size(); i++) {
            Snapshot.Quantity a = snapshot.read(aliasKeys.get(i)[0]), b = snapshot.read(aliasKeys.get(i)[1]);
            if (!a.exact || !b.exact) continue;
            boolean left = a.lower == aliasValues.get(i)[0], right = b.lower == aliasValues.get(i)[1];
            if (left != right)
                conflicts.add(aliasKeys.get(i)[0] + "=" + a.lower + " contradicts " + aliasKeys.get(i)[1] + "=" + b.lower);
        }
        for (String observed : progressionRequires.keySet()) {
            if (snapshot.read(observed).test(1) != Snapshot.Truth.MET) continue;
            Set<String> visited = new TreeSet<>();
            visited.add(observed);
            ArrayDeque<String> pending = new ArrayDeque<>(progressionRequires.get(observed));
            while (!pending.isEmpty()) {
                String required = pending.removeFirst();
                if (!visited.add(required)) continue;
                if (snapshot.read(required).test(1) == Snapshot.Truth.UNMET)
                    conflicts.add(observed + " is observed complete but " + required + " is observed incomplete");
                pending.addAll(progressionRequires.getOrDefault(required, Set.of()));
            }
        }
        return conflicts;
    }

    /**
     * ENGINE-003 RC2. A progression rule states "X observed complete implies each prerequisite complete". Its
     * contrapositive is sound: when a prerequisite is exactly incomplete, X is exactly incomplete. Only facts that are
     * not exactly observed are derived; observed values are never overwritten. Runs after conflict checks.
     * PF-01: also applies the producer-implied rules from {@link #inferenceRules()}.
     */
    Map<String, Snapshot.Quantity> derivedIncomplete(Snapshot snapshot) {
        Map<String, Snapshot.Quantity> derived = new TreeMap<>();
        // PF-E02-R1: compatibility equivalences fill an unobserved fact from an exactly observed equivalent
        // (e.g. seaworthy = 1 -> three hull patches). Never overrides an observed value.
        for (int i = 0; i < aliasKeys.size(); i++) {
            Snapshot.Quantity a = snapshot.read(aliasKeys.get(i)[0]);
            String target = aliasKeys.get(i)[1];
            Snapshot.Quantity b = snapshot.read(target);
            if (a.exact && a.lower == aliasValues.get(i)[0] && !b.exact && b.lower <= aliasValues.get(i)[1])
                derived.put(target, new Snapshot.Quantity(aliasValues.get(i)[1], true));
        }
        Map<String, Set<String>> all = new TreeMap<>(inferenceRules);
        stateRules.forEach(all::putIfAbsent);
        boolean changed = true;
        while (changed) {
            changed = false;
            for (Map.Entry<String, Set<String>> rule : all.entrySet()) {
                String fact = rule.getKey();
                if (derived.containsKey(fact) || snapshot.read(fact).exact || snapshot.read(fact).lower > 0) continue;
                for (String prerequisite : rule.getValue()) {
                    Snapshot.Quantity q = derived.getOrDefault(prerequisite, snapshot.read(prerequisite));
                    if (q.exact && q.lower == 0) {
                        derived.put(fact, new Snapshot.Quantity(0, true));
                        changed = true;
                        break;
                    }
                }
            }
        }
        return derived;
    }

    private void validate() {
        Set<String> all = new TreeSet<>(external);
        all.addAll(producers.keySet());
        for (List<String> targets : goals.values()) {
            if (!all.containsAll(targets)) throw new IllegalArgumentException("unrecognized goal predicate");
        }
        for (String fact : bounds.keySet()) if (!all.contains(fact)) throw new IllegalArgumentException("unknown bounded fact " + fact);
        for (String[] alias : aliasKeys)
            if (!all.contains(alias[0]) || !all.contains(alias[1])) throw new IllegalArgumentException("unknown alias fact");
        for (Action a : actions.values()) {
            if (a.progressive() && a.progressTarget > bounds.getOrDefault(a.progressKey, -1L))
                throw new IllegalArgumentException("progress target outside declared bound: " + a.id);
            Set<String> deps = new TreeSet<>(a.needs.keySet());
            deps.addAll(a.spend.keySet());
            deps.addAll(a.onFailure.keySet());
            if (!a.priceKey.isEmpty()) deps.add(a.priceKey);
            if (!all.containsAll(deps)) throw new IllegalArgumentException("unknown dependency in " + a.id);
            // CP04: reject routes requiring their own target directly, or through
            // mandatory dependencies without an independent source. Deviations in
            // numeric thresholds may legitimately require previously earned GP/XP.
            for (String output : a.grants.keySet()) {
                if (!output.startsWith("item:") && !output.startsWith("stage:") && !output.startsWith("quest:")) continue;
                Set<String> grounded = new TreeSet<>(external);
                grounded.remove(output);
                boolean changed;
                do {
                    changed = false;
                    for (Action other : actions.values()) {
                        if (other.grants.containsKey(output)) continue;
                        if (grounded.containsAll(other.needs.keySet()) && grounded.containsAll(other.spend.keySet()))
                            changed |= grounded.addAll(other.grants.keySet());
                    }
                } while (changed);
                if (!grounded.containsAll(deps)) throw new IllegalArgumentException("ungrounded or circular route " + a.id);
            }
        }
    }

    static boolean flag(Map<String, Object> row, String key) {
        Object value = row.getOrDefault(key, Boolean.FALSE);
        if (!(value instanceof Boolean)) throw new IllegalArgumentException("invalid flag " + key);
        return (Boolean) value;
    }

    static String allowed(Map<String, Object> row, String key, String... options) {
        String value = text(row.get(key));
        if (!List.of(options).contains(value)) throw new IllegalArgumentException("invalid " + key + ": " + value);
        return value;
    }

    static String optionalKey(Object value) { return value == null ? "" : key(value); }

    static String text(Object value) {
        if (!(value instanceof String) || ((String) value).isBlank()) throw new IllegalArgumentException("expected nonblank text");
        return (String) value;
    }

    static String key(Object value) {
        String s = text(value);
        if (!s.matches("[a-z][a-z0-9:_-]{0,127}")) throw new IllegalArgumentException("invalid identifier " + s);
        return s;
    }

    static long unsigned(Object value) {
        if (!(value instanceof Long || value instanceof Integer)) throw new IllegalArgumentException("expected integer");
        long n = ((Number) value).longValue();
        if (n < 0 || n > 1_000_000_000_000L) throw new IllegalArgumentException("quantity out of range");
        return n;
    }

    static long positive(Object value) {
        long n = unsigned(value);
        if (n == 0) throw new IllegalArgumentException("expected positive amount");
        return n;
    }

    static Map<String, Long> amounts(Object value, boolean optional) {
        Map<String, Long> result = new TreeMap<>();
        if (value != null || !optional) object(value).forEach((k, v) -> result.put(key(k), positive(v)));
        return Collections.unmodifiableMap(result);
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> object(Object value) {
        if (!(value instanceof Map)) throw new IllegalArgumentException("expected object");
        return (Map<String, Object>) value;
    }

    static Map<String, Object> optionalObject(Object value) { return value == null ? Map.of() : object(value); }

    static List<?> list(Object value) {
        if (!(value instanceof List)) throw new IllegalArgumentException("expected array");
        return (List<?>) value;
    }
}
