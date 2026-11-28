package pf;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Goal-directed construction, followed by bounded exploration of alternative producers and orderings. */
public final class Planner {
    private static final int MAX_TRIALS = 10;
    private static final int MAX_EXPANSIONS = 2400;
    private static final int MAX_STEPS = 96;
    private static final int MAX_DEPTH = 28;

    public enum Status { COMPLETE, READY, CHECKPOINT, NEEDS_EVIDENCE, UNSUPPORTED, SEARCH_BUDGET, CONFLICT }

    public static final class Step {
        public final Catalog.Action action;
        public final Map<String, Long> need, spend, forecast;

        Step(Catalog.Action action, Map<String, Long> need, Map<String, Long> spend, Map<String, Long> forecast) {
            this.action = action;
            this.need = Map.copyOf(need);
            this.spend = Map.copyOf(spend);
            this.forecast = Map.copyOf(forecast);
        }

        Map<String, Object> json(String status) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", action.id);
            row.put("label", action.label);
            row.put("kind", action.kind);
            row.put("status", status);
            row.put("source", action.source);
            row.put("requires", new TreeMap<>(need));
            row.put("spendIfSelected", new TreeMap<>(spend));
            row.put("forecastOnly", new TreeMap<>(forecast));
            return row;
        }
    }

    public static final class Result {
        public final String goal;
        public final Status status;
        public final List<Step> steps;
        public final List<String> reasons;
        public final Map<String, List<String>> alternatives;
        public final int expansions;
        public final boolean forecastGoal, capped;
        private final Snapshot input;

        Result(String goal, Status status, State state, Search search, boolean reached,
               List<String> reasons, Map<String, List<String>> alternatives) {
            this.goal = goal;
            this.status = status;
            steps = List.copyOf(state.steps);
            expansions = search.expansions;
            capped = search.capped;
            forecastGoal = reached;
            this.reasons = List.copyOf(reasons);
            this.alternatives = Map.copyOf(alternatives);
            input = state.input;
        }

        public Map<String, Object> json() {
            Map<String, Object> root = new LinkedHashMap<>();
            root.put("schema", "pathfinder.engine.plan/1");
            root.put("fence", new TreeMap<>(input.fence()));
            root.put("goal", goal);
            root.put("status", status.name());
            root.put("forecastGoal", forecastGoal);
            root.put("capped", capped);
            root.put("expansions", expansions);
            root.put("reasons", reasons);
            root.put("alternatives", new TreeMap<>(alternatives));
            List<Object> rows = new ArrayList<>();
            for (int i = 0; i < steps.size(); i++)
                rows.add(steps.get(i).json(i == 0 ? status.name() : "FORECAST"));
            root.put("steps", rows);
            return root;
        }
    }

    static final class State {
        final Snapshot input;
        final Map<String, Snapshot.Quantity> changes = new TreeMap<>();
        final List<Step> steps = new ArrayList<>();
        final Map<String, String> decisions = new LinkedHashMap<>();
        long effort, preferenceMisses, gpSpent;

        State(Snapshot input) { this.input = input; }

        State(State parent) {
            this(parent.input);
            changes.putAll(parent.changes);
            steps.addAll(parent.steps);
            decisions.putAll(parent.decisions);
            effort = parent.effort;
            gpSpent = parent.gpSpent;
            preferenceMisses = parent.preferenceMisses;
        }

        Snapshot.Quantity get(String key) { return changes.getOrDefault(key, input.read(key)); }

        void delta(String key, long amount) {
            Snapshot.Quantity was = get(key);
            long next = Math.addExact(was.lower, amount);
            if (next < 0) throw new IllegalStateException("negative balance: " + key);
            if (key.startsWith("xp:")) next = Math.min(200_000_000L, next);
            changes.put(key, new Snapshot.Quantity(next, was.exact));
        }

        void apply(Step step) {
            step.spend.forEach((key, n) -> delta(key, -n));
            step.forecast.forEach(this::delta);
            steps.add(step);
            effort += step.action.effort;
            gpSpent = Math.addExact(gpSpent, step.spend.getOrDefault("gp", 0L));
            String preferred = input.choices.get(step.action.choice);
            if (preferred != null && !preferred.equals(step.action.id)) preferenceMisses++;
        }

        long cost() { return effort + 500 * preferenceMisses; }

        boolean betterThan(State other) {
            return other == null || cost() < other.cost() || (cost() == other.cost() && gpSpent < other.gpSpent);
        }
    }

    private static final class Search {
        int expansions;
        boolean capped;
        final Set<String> blockers = new LinkedHashSet<>();
        final Map<String, List<String>> alternatives = new TreeMap<>();

        void issue(String message) { if (blockers.size() < 48) blockers.add(message); }

        boolean spend(int depth) {
            if (expansions >= MAX_EXPANSIONS || depth >= MAX_DEPTH || Thread.currentThread().isInterrupted()) {
                capped = true;
                return false;
            }
            expansions++;
            return true;
        }
    }

    private final Catalog catalog;

    public Planner(Catalog catalog) { this.catalog = catalog; }

    public Result plan(Snapshot input, String goal) {
        List<String> targets = catalog.goals.get(goal);
        if (targets == null) throw new IllegalArgumentException("unknown goal " + goal);
        State initial = new State(input);
        Search search = new Search();
        if (!input.conflicts.isEmpty())
            return new Result(goal, Status.CONFLICT, initial, search, false,
                    new ArrayList<>(new java.util.TreeSet<>(input.conflicts)), Map.of());
        List<String> progressionConflicts = catalog.progressionConflicts(input);
        if (!progressionConflicts.isEmpty())
            return new Result(goal, Status.CONFLICT, initial, search, false, progressionConflicts, Map.of());
        for (String target : targets) {
            if (input.read(target).lower >= 1)
                return new Result(goal, Status.COMPLETE, initial, search, true, List.of(), Map.of());
        }
        State winner = solve(initial, targets, search, Map.of(), false);
        if (winner == null && search.expansions < MAX_EXPANSIONS)
            winner = solve(initial, targets, search, Map.of(), true);
        // Keep an incumbent when available. Also explore branch deviations after
        // an initial dead end, such as a cheap input consuming a later fee.
        Map<String, List<String>> frontier = new TreeMap<>(search.alternatives);
        Map<String, String> decisions = winner == null ? Map.of() : new LinkedHashMap<>(winner.decisions);
        List<String> visited = new ArrayList<>(decisions.keySet());
        for (String key : frontier.keySet()) if (!decisions.containsKey(key)) visited.add(key);
        int trials = 0;
        for (String key : visited) {
            for (String id : frontier.getOrDefault(key, List.of())) {
                if (id.equals(decisions.get(key))) continue;
                if (trials++ >= MAX_TRIALS || search.expansions >= MAX_EXPANSIONS) break;
                State candidate = solve(initial, targets, search, Map.of(key, id), false);
                if (candidate != null && candidate.betterThan(winner)) winner = candidate;
            }
            if (trials >= MAX_TRIALS || search.expansions >= MAX_EXPANSIONS) break;
        }
        if (winner == null) {
            boolean unknown = search.blockers.stream().anyMatch(x -> x.startsWith("observe "));
            Status status = search.capped ? Status.SEARCH_BUDGET : (unknown ? Status.NEEDS_EVIDENCE : Status.UNSUPPORTED);
            return new Result(goal, status, initial, search, false, new ArrayList<>(search.blockers), search.alternatives);
        }
        List<String> reasons = new ArrayList<>();
        Step first = winner.steps.get(0);
        boolean pending = "QUEST".equals(first.action.kind) && !input.verifiedActions.contains(first.action.id);
        boolean worldUnverified = input.needsCurrentWorld(first.action);
        if (worldUnverified) reasons.add("Verify the current world is a members world before " + first.action.id);
        if (pending) reasons.add("Confirm quest supplies and readiness: " + first.action.id);
        if (first.action.kind.equals("ATTEMPT")) reasons.add("Outcome must be observed before using the reward.");
        if (first.action.kind.equals("EARN")) reasons.add("Earn only the shown shortfall. Confirm proceeds and replan.");
        if (first.action.kind.equals("TRAIN")) reasons.add("Choose an eligible training method and observe the XP before replanning.");
        Status status = worldUnverified || pending || Set.of("ATTEMPT", "EARN", "TRAIN").contains(first.action.kind) ? Status.CHECKPOINT : Status.READY;
        return new Result(goal, status, winner, search, true, reasons, search.alternatives);
    }

    private State solve(State initial, List<String> targets, Search search, Map<String, String> overrides, boolean reverse) {
        State winner = null;
        for (String target : targets) {
            State candidate = ensure(initial, target, 1, Set.of(), search, overrides, reverse, 0);
            if (candidate != null && candidate.betterThan(winner)) winner = candidate;
        }
        return winner;
    }

    private State ensure(State input, String target, long amount, Set<String> stack,
                         Search search, Map<String, String> overrides, boolean reverse, int depth) {
        State state = input;
        while (state.get(target).test(amount) != Snapshot.Truth.MET) {
            if (state.get(target).test(amount) == Snapshot.Truth.UNKNOWN) {
                search.issue("observe " + target + " (need " + amount + ", verified lower bound " + state.get(target).lower + ")");
                return null;
            }
            if (state.steps.size() >= MAX_STEPS) { search.capped = true; return null; }
            if (stack.contains(target) || !search.spend(depth)) return null;
            Set<String> path = new LinkedHashSet<>(stack);
            path.add(target);
            List<Catalog.Action> options = new ArrayList<>();
            for (Catalog.Action a : catalog.producers.getOrDefault(target, List.of())) {
                String exclusion = state.input.permission(a);
                if (!exclusion.isEmpty()) { search.issue(exclusion + ": " + a.id); continue; }
                if (a.kind.equals("EARN") && !target.equals("gp")) continue;
                options.add(a);
            }
            if (options.isEmpty()) search.issue("no supported producer for " + target);
            final State rankingState = state;
            options.sort(Comparator.comparingLong((Catalog.Action a) -> priority(a, rankingState, target, amount))
                    .thenComparing(a -> a.id));
            boolean branched = options.size() > 1;
            if (branched)
                search.alternatives.putIfAbsent(target, options.stream().map(a -> a.id).collect(java.util.stream.Collectors.toList()));
            String forced = overrides.get(target);
            if (forced != null && !state.decisions.containsKey(target)) options.removeIf(a -> !a.id.equals(forced));
            State next = null;
            for (Catalog.Action action : options) {
                if (!search.spend(depth)) return null;
                if (!action.once.isEmpty()) {
                    Snapshot.Truth taken = state.get(action.once).test(1);
                    if (taken == Snapshot.Truth.UNKNOWN) search.issue("observe " + action.once);
                    if (taken != Snapshot.Truth.UNMET) continue;
                }
                next = apply(state, action, target, amount, path, search, overrides, reverse, depth + 1);
                if (next != null && next.get(target).lower > state.get(target).lower) {
                    if (branched) next.decisions.putIfAbsent(target, action.id);
                    break;
                }
                next = null;
            }
            if (next == null) return null;
            state = next;
        }
        return state;
    }

    private State apply(State state, Catalog.Action action, String target, long amount, Set<String> path,
                        Search search, Map<String, String> overrides, boolean reverse, int depth) {
        long count = 1;
        if (action.batch) {
            long perBatch = action.grants.get(target);
            count = (amount - state.get(target).lower - 1) / perBatch + 1;
        }
        final long batches = count;
        Map<String, Long> spending = new TreeMap<>();
        action.spend.forEach((k, v) -> spending.put(k, Math.multiplyExact(v, batches)));
        if (!action.priceKey.isEmpty()) {
            Snapshot.Quantity quote = state.get(action.priceKey);
            if (!quote.exact || quote.lower == 0) {
                search.issue("observe " + action.priceKey + " for " + action.id);
                return null;
            }
            spending.merge("gp", Math.multiplyExact(Math.multiplyExact(quote.lower, action.priceQuantity), batches), Math::addExact);
        }
        Map<String, Long> needs = new TreeMap<>(action.needs);
        spending.forEach((k, n) -> needs.merge(k, n, Math::max));
        List<Map.Entry<String, Long>> gates = new ArrayList<>(needs.entrySet());
        if (reverse) java.util.Collections.reverse(gates);
        // Fund cash after quest/skill preparation, which can have real cash effects.
        gates.sort(Comparator.comparingInt(g -> g.getKey().equals("gp") ? 1 : 0));
        State projected = state;
        for (Map.Entry<String, Long> gate : gates) {
            projected = ensure(projected, gate.getKey(), gate.getValue(), path, search, overrides, reverse, depth);
            if (projected == null) return null;
        }
        // Earlier resource demands can be invalidated by later preparation.
        for (Map.Entry<String, Long> gate : gates)
            if (projected.get(gate.getKey()).test(gate.getValue()) != Snapshot.Truth.MET) return null;
        if (!action.once.isEmpty() && projected.get(action.once).test(1) != Snapshot.Truth.UNMET) return null;
        Map<String, Long> grants = new TreeMap<>();
        action.grants.forEach((k, v) -> grants.put(k, Math.multiplyExact(v, batches)));
        if (action.kind.equals("EARN") || action.kind.equals("TRAIN")) {
            long gap = amount - projected.get(target).lower;
            if (gap <= 0) return projected;
            grants.put(target, Math.min(gap, grants.get(target)));
        }
        State result = new State(projected);
        result.apply(new Step(action, needs, spending, grants));
        return result;
    }

    private static long priority(Catalog.Action a, State state, String target, long targetAmount) {
        boolean preferred = a.id.equals(state.input.choices.get(a.choice));
        if (preferred) return -1000L;
        long unavailable = 0;
        for (Map.Entry<String, Long> need : a.needs.entrySet()) {
            Snapshot.Truth truth = state.get(need.getKey()).test(need.getValue());
            if (truth != Snapshot.Truth.MET) unavailable += truth == Snapshot.Truth.UNKNOWN ? 25 : 12;
        }
        if (a.kind.equals("TRAIN")) return 170L + a.effort;
        if (a.kind.equals("EARN")) return 350L + a.effort;
        long reward = target.equals("qp") ? a.grants.getOrDefault("qp", 1L) * 5 : 0;
        long remaining = Math.max(1L, targetAmount - state.get(target).lower);
        long yield = a.grants.get(target);
        long times = a.batch ? 1 : 1 + (remaining - 1) / yield;
        long clock = times * a.effort + unavailable + (a.risk ? 20 : 0);
        return clock - reward;
    }
}
