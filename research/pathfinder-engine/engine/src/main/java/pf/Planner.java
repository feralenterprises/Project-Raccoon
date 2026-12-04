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
    /** Default node cap; {@link Limits} may only lower it. */
    public static final int MAX_EXPANSIONS = 2400;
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

    /** Readiness basis: ROUTE = first step of a projected full route, IMMEDIATE = verified local action only. */
    public enum Basis { ROUTE, IMMEDIATE, NONE }

    public static final class Result {
        public final String goal;
        public final Status status;
        public final Basis basis;
        /** FEASIBLE, COMPLETE, NEEDS_EVIDENCE, UNSUPPORTED, SEARCH_BUDGET or CONFLICT for the whole route. */
        public final String feasibility;
        public final List<Step> steps;
        public final List<String> reasons, feasibilityReasons, derived;
        public final Map<String, List<String>> alternatives;
        public final int expansions;
        public final boolean forecastGoal, capped;
        /** PF-01d: first bound that stopped the search (NONE, EXPANSIONS, DEPTH, STEPS, DEADLINE, INTERRUPTED). Not in plan/2. */
        public final String cutoff;
        public final int expansionLimit;
        private final Snapshot input;

        Result(String goal, Status status, Basis basis, String feasibility, Snapshot input, List<Step> steps, Search search,
               boolean reached, List<String> reasons, List<String> feasibilityReasons,
               Map<String, List<String>> alternatives, List<String> derived) {
            this.goal = goal;
            this.status = status;
            this.basis = basis;
            this.feasibility = feasibility;
            this.steps = List.copyOf(steps);
            expansions = search.expansions;
            capped = search.capped;
            cutoff = search.cutoff;
            expansionLimit = search.maxExpansions;
            forecastGoal = reached;
            this.reasons = List.copyOf(reasons);
            this.feasibilityReasons = List.copyOf(feasibilityReasons);
            this.alternatives = Map.copyOf(alternatives);
            this.derived = List.copyOf(derived);
            this.input = input;
        }

        public Map<String, Object> json() {
            Map<String, Object> root = new LinkedHashMap<>();
            root.put("schema", "pathfinder.engine.plan/2");
            root.put("fence", new TreeMap<>(input.fence()));
            root.put("goal", goal);
            root.put("status", status.name());
            Map<String, Object> readiness = new LinkedHashMap<>();
            readiness.put("status", steps.isEmpty() ? "NONE" : status.name());
            readiness.put("basis", basis.name());
            readiness.put("action", steps.isEmpty() ? null : steps.get(0).action.id);
            root.put("readiness", readiness);
            Map<String, Object> route = new LinkedHashMap<>();
            route.put("status", feasibility);
            route.put("reasons", feasibilityReasons);
            root.put("feasibility", route);
            root.put("forecastGoal", forecastGoal);
            root.put("capped", capped);
            root.put("expansions", expansions);
            root.put("reasons", reasons);
            root.put("derived", derived);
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
        String cutoff = "NONE";
        final int maxExpansions;
        final long deadline;
        final boolean timed;
        final Set<String> blockers = new LinkedHashSet<>();
        final Map<String, List<String>> alternatives = new TreeMap<>();

        Search(Limits limits) {
            maxExpansions = limits.maxExpansions;
            timed = limits.deadlineMillis > 0;
            deadline = timed ? System.nanoTime() + limits.deadlineMillis * 1_000_000L : 0;
        }

        void issue(String message) { if (blockers.size() < 48) blockers.add(message); }

        void cut(String reason) {
            capped = true;
            if ("NONE".equals(cutoff)) cutoff = reason;
        }

        boolean spend(int depth) {
            if (expansions >= maxExpansions) { cut("EXPANSIONS"); return false; }
            if (depth >= MAX_DEPTH) { cut("DEPTH"); return false; }
            if (Thread.currentThread().isInterrupted()) { cut("INTERRUPTED"); return false; }
            if (timed && System.nanoTime() - deadline > 0) { cut("DEADLINE"); return false; }
            expansions++;
            return true;
        }
    }

    /**
     * PF-01d. Caller-supplied search bounds. The node cap is deterministic and may only be lowered from
     * {@link #MAX_EXPANSIONS}; an optional wall-clock deadline is a safety stop and makes the cut-off point
     * timing-dependent, so it is reported separately as cutoff DEADLINE.
     */
    public static final class Limits {
        public static final Limits DEFAULT = new Limits(MAX_EXPANSIONS, 0);
        public final int maxExpansions;
        public final long deadlineMillis;

        public Limits(int maxExpansions, long deadlineMillis) {
            if (maxExpansions < 1 || maxExpansions > MAX_EXPANSIONS)
                throw new IllegalArgumentException("maxExpansions must be 1.." + MAX_EXPANSIONS);
            if (deadlineMillis < 0 || deadlineMillis > 60_000) throw new IllegalArgumentException("deadlineMillis must be 0..60000");
            this.maxExpansions = maxExpansions;
            this.deadlineMillis = deadlineMillis;
        }
    }

    private final Catalog catalog;

    public Planner(Catalog catalog) { this.catalog = catalog; }

    public Result plan(Snapshot observed, String goal) { return plan(observed, goal, Limits.DEFAULT); }

    public Result plan(Snapshot observed, String goal, Limits limits) {
        List<String> targets = catalog.goals.get(goal);
        if (targets == null) throw new IllegalArgumentException("unknown goal " + goal);
        Search search = new Search(limits);
        if (!observed.conflicts.isEmpty())
            return stop(goal, Status.CONFLICT, observed, search, new ArrayList<>(new java.util.TreeSet<>(observed.conflicts)), Map.of(), List.of());
        List<String> progressionConflicts = catalog.progressionConflicts(observed);
        if (!progressionConflicts.isEmpty())
            return stop(goal, Status.CONFLICT, observed, search, progressionConflicts, Map.of(), List.of());
        for (String target : targets) {
            if (observed.read(target).lower >= 1)
                return new Result(goal, Status.COMPLETE, Basis.NONE, "COMPLETE", observed, List.of(), search, true,
                        List.of(), List.of(), Map.of(), List.of());
        }
        // RC2: sound contrapositive of permanent progression rules; listed in the response, never written back.
        Map<String, Snapshot.Quantity> implied = catalog.derivedIncomplete(observed);
        List<String> derived = new ArrayList<>(implied.keySet());
        Snapshot input = observed.withDerived(implied);
        State initial = new State(input);
        State winner = solve(initial, targets, search, Map.of(), false);
        if (winner == null && search.expansions < search.maxExpansions)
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
                if (trials++ >= MAX_TRIALS || search.expansions >= search.maxExpansions) break;
                State candidate = solve(initial, targets, search, Map.of(key, id), false);
                if (candidate != null && candidate.betterThan(winner)) winner = candidate;
            }
            if (trials >= MAX_TRIALS || search.expansions >= search.maxExpansions) break;
        }
        if (winner == null) {
            boolean unknown = search.blockers.stream().anyMatch(x -> x.startsWith("observe "));
            Status route = search.capped ? Status.SEARCH_BUDGET : (unknown ? Status.NEEDS_EVIDENCE : Status.UNSUPPORTED);
            List<String> blockers = new ArrayList<>(search.blockers);
            // RC1: an unresolved route (not a proven-unsupported one) may still have a verified local next action.
            Step local = route == Status.UNSUPPORTED ? null : immediate(input, targets);
            if (local == null) return stop(goal, route, input, search, blockers, search.alternatives, derived);
            List<String> reasons = checkpointReasons(input, local);
            Status status = readinessOf(input, local);
            reasons.add("Full route is unresolved (" + route.name() + "). Observe the listed facts and replan after this action.");
            reasons.addAll(blockers);
            return new Result(goal, status, Basis.IMMEDIATE, route.name(), input, List.of(local), search, false,
                    reasons, blockers, search.alternatives, derived);
        }
        Step first = winner.steps.get(0);
        return new Result(goal, readinessOf(input, first), Basis.ROUTE, "FEASIBLE", input, winner.steps, search, true,
                checkpointReasons(input, first), List.of(), search.alternatives, derived);
    }

    private static Result stop(String goal, Status status, Snapshot input, Search search, List<String> reasons,
                               Map<String, List<String>> alternatives, List<String> derived) {
        return new Result(goal, status, Basis.NONE, status.name(), input, List.of(), search, false, reasons, reasons,
                alternatives, derived);
    }

    private static List<String> checkpointReasons(Snapshot input, Step first) {
        List<String> reasons = new ArrayList<>();
        if (input.needsCurrentWorld(first.action)) reasons.add("Verify the current world is a members world before " + first.action.id);
        if ("QUEST".equals(first.action.kind) && !input.verifiedActions.contains(first.action.id))
            reasons.add("Confirm quest supplies and readiness: " + first.action.id);
        if (first.action.kind.equals("ATTEMPT")) reasons.add("Outcome must be observed before using the reward.");
        if (first.action.kind.equals("EARN")) reasons.add("Earn only the shown shortfall. Confirm proceeds and replan.");
        if (first.action.kind.equals("TRAIN")) reasons.add("Choose an eligible training method and observe the XP before replanning.");
        return reasons;
    }

    private static Status readinessOf(Snapshot input, Step first) {
        boolean pending = "QUEST".equals(first.action.kind) && !input.verifiedActions.contains(first.action.id);
        return input.needsCurrentWorld(first.action) || pending || Set.of("ATTEMPT", "EARN", "TRAIN").contains(first.action.kind)
                ? Status.CHECKPOINT : Status.READY;
    }

    /**
     * RC1. Verified-needed facts are found by walking back from an exactly-unmet goal through exactly-unmet gates only;
     * an unknown fact stops the walk because it may already be satisfied. A candidate must produce a verified-needed fact
     * and have every immediate gate, cost, quote and one-time token verified in the current frame. Quantity-dependent
     * work (EARN, TRAIN, batches) needs a resolved route and is never offered here.
     */
    private Step immediate(Snapshot input, List<String> targets) {
        Map<String, Long> needed = new TreeMap<>();
        java.util.ArrayDeque<String> work = new java.util.ArrayDeque<>();
        for (String target : targets)
            if (input.read(target).test(1) == Snapshot.Truth.UNMET && needed.putIfAbsent(target, 1L) == null) work.add(target);
        while (!work.isEmpty()) {
            String fact = work.removeFirst();
            // Descend only into gates shared by every eligible producer: work that is mandatory whichever
            // alternative the player later takes. Alternative-specific inputs are never treated as needed.
            Map<String, Long> common = null;
            for (Catalog.Action a : catalog.producers.getOrDefault(fact, List.of())) {
                if (!input.permission(a).isEmpty()) continue;
                Map<String, Long> gates = new TreeMap<>(a.needs);
                a.spend.forEach((k, n) -> gates.merge(k, n, Math::max));
                if (common == null) common = gates;
                else {
                    common.keySet().retainAll(gates.keySet());
                    common.replaceAll((k, n) -> Math.min(n, gates.get(k)));
                }
            }
            if (common == null) continue;
            for (Map.Entry<String, Long> g : common.entrySet()) {
                if (input.read(g.getKey()).test(g.getValue()) != Snapshot.Truth.UNMET) continue;
                Long had = needed.get(g.getKey());
                if (had == null || had < g.getValue()) {
                    needed.put(g.getKey(), g.getValue());
                    work.add(g.getKey());
                }
            }
        }
        State base = new State(input);
        Step best = null;
        long bestRank = Long.MAX_VALUE;
        for (Map.Entry<String, Long> want : needed.entrySet()) {
            for (Catalog.Action a : catalog.producers.getOrDefault(want.getKey(), List.of())) {
                if (!input.permission(a).isEmpty() || a.batch || !Set.of("EXACT", "QUEST", "ATTEMPT").contains(a.kind)) continue;
                if (!a.once.isEmpty() && input.read(a.once).test(1) != Snapshot.Truth.UNMET) continue;
                // PF-E02-R1: a progress action is offered only for an exactly observed, unfinished counter.
                long units = 1;
                if (a.progressive()) {
                    units = a.remaining(input.read(a.progressKey));
                    if (units <= 0) continue;
                }
                Map<String, Long> spend = a.spendFor(units);
                if (!a.priceKey.isEmpty()) {
                    Snapshot.Quantity quote = input.read(a.priceKey);
                    if (!quote.exact || quote.lower == 0) continue;
                    spend.merge("gp", Math.multiplyExact(quote.lower, a.priceQuantity), Math::addExact);
                }
                Map<String, Long> gates = new TreeMap<>(a.needs);
                spend.forEach((k, n) -> gates.merge(k, n, Math::max));
                boolean ready = true;
                for (Map.Entry<String, Long> g : gates.entrySet())
                    ready &= input.read(g.getKey()).test(g.getValue()) == Snapshot.Truth.MET;
                if (!ready) continue;
                long rank = priority(a, base, want.getKey(), want.getValue());
                if (best == null || rank < bestRank || (rank == bestRank && a.id.compareTo(best.action.id) < 0)) {
                    best = new Step(a, gates, spend, a.grantsFor(units));
                    bestRank = rank;
                }
            }
        }
        return best;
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
            if (state.steps.size() >= MAX_STEPS) { search.cut("STEPS"); return null; }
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
        } else if (action.progressive()) {
            // PF-E02-R1: charge exactly the remaining units of an exactly known counter; never guess progress.
            count = action.remaining(state.get(action.progressKey));
            if (count < 0) {
                search.issue("observe " + action.progressKey + " for " + action.id);
                return null;
            }
            if (count == 0) {
                search.issue(action.id + ": " + action.progressKey + " already at " + action.progressTarget);
                return null;
            }
        }
        final long batches = count;
        Map<String, Long> spending = action.spendFor(batches);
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
        Map<String, Long> grants = action.grantsFor(batches);
        if (action.kind.equals("EARN") || action.kind.equals("TRAIN")) {
            long gap = amount - projected.get(target).lower;
            if (gap <= 0) return projected;
            grants.put(target, Math.min(gap, grants.get(target)));
        }
        State result = new State(projected);
        result.apply(new Step(action, needs, spending, grants));
        return result;
    }

    /**
     * PF-01d (PF01D-F1). Ranking was blind to GP: with equal effort, a market producer quoted at 5,000 GP per nail
     * ranked ahead of 3 GP sawmill nails, and building that route (dozens of earning sessions) exhausted the search
     * budget before any alternative was tried. A producer whose GP cost (fixed spend plus observed quote, for the
     * units needed) exceeds the GP projected at this point is charged the effort of every earning session beyond the
     * first that the shortfall would need, using the best earning method this account may use. One session is free
     * so that small shortfalls later covered by quest rewards rank as before. Without an eligible earning method, or
     * without a verified quote, nothing changes here (the quote gate is enforced in apply()).
     */
    private long fundingPenalty(Catalog.Action a, State state, String target, long targetAmount) {
        // Executions (or batch units) needed for the remaining target quantity.
        long remaining = Math.max(1L, targetAmount - state.get(target).lower);
        long units = (remaining - 1) / a.grants.get(target) + 1;
        long cost = a.spend.getOrDefault("gp", 0L);
        if (!a.priceKey.isEmpty()) {
            Snapshot.Quantity quote = state.get(a.priceKey);
            if (!quote.exact || quote.lower == 0) return 0;
            cost = Math.addExact(cost, Math.multiplyExact(quote.lower, a.priceQuantity));
        }
        if (cost == 0) return 0;
        long shortfall = Math.multiplyExact(cost, units) - state.get("gp").lower;
        if (shortfall <= 0) return 0;
        long grant = 0, effort = 0;
        for (Catalog.Action earn : catalog.producers.getOrDefault("gp", List.of())) {
            if (!earn.kind.equals("EARN") || !state.input.permission(earn).isEmpty()) continue;
            long g = earn.grants.get("gp");
            if (g > grant || (g == grant && earn.effort < effort)) { grant = g; effort = earn.effort; }
        }
        if (grant == 0) return 0;
        long sessions = (shortfall - 1) / grant + 1;
        return Math.multiplyExact(sessions - 1, effort);
    }

    private long priority(Catalog.Action a, State state, String target, long targetAmount) {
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
        long clock = times * a.effort + unavailable + (a.risk ? 20 : 0) + fundingPenalty(a, state, target, targetAmount);
        return clock - reward;
    }
}
