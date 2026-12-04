package pf;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Separate interpreter for catalog transitions. It does not call planner state code. */
final class Audit {
    private final Snapshot input;
    private final Map<String, Long> ledger = new TreeMap<>();
    private final Set<String> awarded = new HashSet<>();

    /**
     * PF-E02: the interpreter reads the frame with the same sound zero-derivation the Ledger applies to observed
     * receipts (Catalog.derivedIncomplete: only exact zeros implied by incomplete milestones, never forecasts).
     */
    Audit(Snapshot input) { this.input = input.withDerived(EngineTests.CATALOG.derivedIncomplete(input)); }

    long value(String key) { return ledger.getOrDefault(key, input.read(key).lower); }

    static void verify(Snapshot input, Planner.Result plan) {
        Audit audit = new Audit(input);
        for (Planner.Step step : plan.steps) audit.apply(step, true);
    }

    void apply(Planner.Step step, boolean outcomeSucceeded) {
        Catalog.Action method = step.action;
        require(input.permission(method).isEmpty(), "ineligible " + method.id);
        require(method.once.isEmpty() || (!awarded.contains(method.once)
                        && (input.read(method.once).exact && value(method.once) == 0)),
                "duplicate/unverified milestone " + method.id);
        method.needs.forEach((key, amount) -> require(value(key) >= amount, "unmet " + key));
        long multiplier = 1;
        if (method.batch) {
            String first = method.grants.keySet().iterator().next();
            Long actual = step.forecast.get(first);
            require(actual != null && actual > 0 && actual % method.grants.get(first) == 0, "bad batch");
            multiplier = actual / method.grants.get(first);
        }
        if (!method.progressKey.isEmpty()) {
            // PF-E02-R1, interpreted here independently: the counter must be exactly known (observed, derived or
            // changed by an earlier interpreted step), the action brings it to its target and is charged per patch.
            String key = method.progressKey;
            require(ledger.containsKey(key) || input.read(key).exact, "unverified progress " + key);
            long remaining = method.progressTarget - value(key);
            require(remaining > 0, "progress already complete " + key);
            multiplier = remaining;
        }
        final long units = multiplier;
        Map<String, Long> expectedCosts = new TreeMap<>();
        method.spend.forEach((key, amount) -> expectedCosts.put(key, Math.multiplyExact(amount, units)));
        if (!method.priceKey.isEmpty()) {
            Snapshot.Quantity quote = input.read(method.priceKey);
            require(quote.exact && quote.lower > 0, "price unverified");
            expectedCosts.merge("gp", Math.multiplyExact(Math.multiplyExact(quote.lower, method.priceQuantity), units), Math::addExact);
        }
        require(expectedCosts.equals(step.spend), "incorrect cost " + method.id);
        Map<String, Long> reward = new TreeMap<>();
        if (Set.of("TRAIN","EARN").contains(method.kind)) {
            require(step.forecast.keySet().equals(method.grants.keySet()), "bad variable reward identity");
            step.forecast.forEach((key, amount) -> {
                require(amount > 0 && amount <= method.grants.get(key), "bad variable reward amount");
                reward.put(key, amount);
            });
        } else {
            method.grants.forEach((key, amount) -> reward.put(key, method.progressKey.isEmpty() || key.equals(method.progressKey)
                    ? Math.multiplyExact(amount, units) : amount));
            require(reward.equals(step.forecast), "incorrect reward " + method.id);
        }
        expectedCosts.forEach((key, amount) -> require(value(key) >= amount, "overdraw " + key));
        expectedCosts.forEach((key, amount) -> ledger.put(key, Math.subtractExact(value(key), amount)));
        if (!outcomeSucceeded) {
            // PF-E02: an observed failure may also lose the declared onFailure resources (e.g. leaving Crandor).
            method.onFailure.forEach((key, amount) -> ledger.put(key, Math.max(0, Math.subtractExact(value(key), Math.multiplyExact(amount, units)))));
        }
        if (outcomeSucceeded) {
            reward.forEach((key, amount) -> {
                long total = Math.addExact(value(key), amount);
                ledger.put(key, key.startsWith("xp:") ? Math.min(total, 200_000_000L) : total);
            });
            if (!method.once.isEmpty()) awarded.add(method.once);
        }
    }

    Map<String, Long> changed() { return Map.copyOf(ledger); }

    private static void require(boolean test, String message) {
        if (!test) throw new AssertionError(message);
    }
}
