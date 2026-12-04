package pf;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Observed-outcome intake. A receipt is an independently observed action outcome from the frame's own authority;
 * this class validates it against the current frame and the catalog and either returns the next frame (revision + 1)
 * or refuses it. It has no Planner input: forecasts cannot reach the observed ledger through this API.
 *
 * Goal-agnostic: the same contract serves Dragon Slayer I, Bowfa and any catalog action.
 */
public final class Ledger {
    public enum Verdict { ACCEPTED, DUPLICATE, REJECTED, EVIDENCE_CHANGED, NEEDS_EVIDENCE }

    public static final String RECEIPT = "pathfinder.engine.receipt/1";
    public static final String DECISION = "pathfinder.engine.receipt-decision/1";
    private static final Set<String> FORBIDDEN = Set.of("steps", "forecastOnly", "spendIfSelected", "requires", "readiness", "feasibility");
    private static final Set<String> FIELDS = Set.of("schema", "source", "authority", "account", "epoch", "baseRevision", "actionId",
            "attemptId", "outcome", "units", "consumed", "rewards", "observedBefore", "observedAfter", "failureReason");
    private static final long XP_CAP = 200_000_000L;

    public static final class Decision {
        public final Verdict verdict;
        public final String reason, attemptId, actionId;
        public final Map<String, Object> frame;
        public final Map<String, Map<String, Object>> balances;

        Decision(Verdict verdict, String reason, String attemptId, String actionId, Map<String, Object> frame,
                 Map<String, Map<String, Object>> balances) {
            this.verdict = verdict; this.reason = reason; this.attemptId = attemptId; this.actionId = actionId;
            this.frame = frame; this.balances = balances;
        }

        public Map<String, Object> json() {
            Map<String, Object> root = new LinkedHashMap<>();
            root.put("schema", DECISION);
            root.put("verdict", verdict.name());
            root.put("reason", reason);
            root.put("attemptId", attemptId);
            root.put("actionId", actionId);
            root.put("balances", new TreeMap<>(balances));
            root.put("frame", frame);
            return root;
        }
    }

    private static final class Refusal extends RuntimeException {
        private static final long serialVersionUID = 1L;
        final Verdict verdict;
        Refusal(Verdict verdict, String message) { super(message, null, false, false); this.verdict = verdict; }
    }

    private final Catalog catalog;

    public Ledger(Catalog catalog) { this.catalog = catalog; }

    public Decision apply(Map<String, Object> frame, Map<String, Object> receipt) {
        String attempt = null, actionId = null;
        try {
            Snapshot before = new Snapshot(frame);
            if (receipt == null) throw new Refusal(Verdict.REJECTED, "missing receipt");
            attempt = echo(receipt.get("attemptId"));
            actionId = echo(receipt.get("actionId"));
            for (String key : receipt.keySet()) {
                if (FORBIDDEN.contains(key)) throw new Refusal(Verdict.REJECTED, "forecast/plan content is not an observed receipt: " + key);
                if (!FIELDS.contains(key)) throw new Refusal(Verdict.REJECTED, "unknown receipt field " + key);
            }
            if (!RECEIPT.equals(receipt.get("schema"))) throw new Refusal(Verdict.REJECTED, "receipt schema");
            if (!"OBSERVED".equals(receipt.get("source"))) throw new Refusal(Verdict.REJECTED, "only OBSERVED outcomes update the ledger");
            attempt = Catalog.key(receipt.get("attemptId"));
            actionId = Catalog.key(receipt.get("actionId"));
            if (!before.authority.equals(receipt.get("authority")) || !before.account.equals(receipt.get("account")))
                throw new Refusal(Verdict.REJECTED, "receipt authority/account does not match the frame");
            if (Catalog.unsigned(receipt.get("epoch")) != before.epoch) throw new Refusal(Verdict.REJECTED, "receipt epoch does not match the frame");
            String digest = Main.digest(Json.write(canonical(receipt)).getBytes(StandardCharsets.UTF_8));
            for (Map<String, Object> past : log(frame)) {
                if (!attempt.equals(past.get("attemptId"))) continue;
                if (digest.equals(past.get("digest")))
                    return new Decision(Verdict.DUPLICATE, "attempt already applied; no second award", attempt, actionId, frame, Map.of());
                throw new Refusal(Verdict.REJECTED, "attempt ID reused with different content");
            }
            long base = Catalog.unsigned(receipt.get("baseRevision"));
            if (base < before.revision)
                throw new Refusal(Verdict.EVIDENCE_CHANGED, "receipt observed against revision " + base + "; frame is at " + before.revision + ". Re-observe and resubmit.");
            if (base > before.revision) throw new Refusal(Verdict.REJECTED, "receipt references a future revision");
            Catalog.Action action = catalog.actions.get(actionId);
            if (action == null) throw new Refusal(Verdict.REJECTED, "action outside the reviewed catalog: " + actionId);
            String outcome = Catalog.allowed(receipt, "outcome", "SUCCEEDED", "FAILED");
            boolean success = outcome.equals("SUCCEEDED");
            if (success == receipt.containsKey("failureReason"))
                throw new Refusal(Verdict.REJECTED, success ? "successful receipt carries a failure reason" : "failed receipt needs failureReason");
            if (!success) Catalog.text(receipt.get("failureReason"));
            if (!before.conflicts.isEmpty() || !catalog.progressionConflicts(before).isEmpty())
                throw new Refusal(Verdict.NEEDS_EVIDENCE, "frame is contradictory; observe a consistent frame first");
            // Same sound progression contrapositive as the planner (RC2); never overrides an observed value.
            Map<String, Snapshot.Quantity> derivedZeros = catalog.derivedIncomplete(before);
            before = before.withDerived(derivedZeros);
            long units = receipt.containsKey("units") ? Catalog.positive(receipt.get("units")) : 1;
            if (action.progressive()) {
                // PF-E02-R1: units are the remaining progress of an exactly observed counter, never a guess.
                long remaining = action.remaining(before.read(action.progressKey));
                if (remaining < 0) throw new Refusal(Verdict.NEEDS_EVIDENCE, "observe " + action.progressKey + " for " + action.id);
                if (remaining == 0) throw new Refusal(Verdict.REJECTED, action.progressKey + " already at " + action.progressTarget);
                if (receipt.containsKey("units") && units != remaining)
                    throw new Refusal(Verdict.REJECTED, "units " + units + " differ from remaining progress " + remaining);
                units = remaining;
            } else if (units != 1 && !action.batch) throw new Refusal(Verdict.REJECTED, "units apply only to batch actions");
            eligibility(before, action);
            // Definite refusals first: an exactly unmet gate rejects even if other evidence is missing.
            for (Map.Entry<String, Long> need : action.needs.entrySet())
                if (before.read(need.getKey()).test(need.getValue()) == Snapshot.Truth.UNMET)
                    throw new Refusal(Verdict.REJECTED, "immediate requirement unmet: " + need.getKey() + " >= " + need.getValue());
            if (!action.once.isEmpty() && before.read(action.once).test(1) == Snapshot.Truth.MET)
                throw new Refusal(Verdict.REJECTED, "one-time milestone already complete: " + action.once);
            for (Map.Entry<String, Long> need : action.needs.entrySet())
                if (before.read(need.getKey()).test(need.getValue()) == Snapshot.Truth.UNKNOWN)
                    throw new Refusal(Verdict.NEEDS_EVIDENCE, "observe " + need.getKey() + " (need " + need.getValue() + ")");
            if (!action.once.isEmpty() && success && before.read(action.once).test(1) == Snapshot.Truth.UNKNOWN)
                throw new Refusal(Verdict.NEEDS_EVIDENCE, "observe " + action.once + " before awarding it");
            Map<String, Long> consumed = Catalog.amounts(receipt.get("consumed"), true);
            Map<String, Long> rewards = Catalog.amounts(receipt.get("rewards"), true);
            consumption(action, units, success, consumed);
            rewards(action, units, success, rewards);
            for (Map.Entry<String, Long> c : consumed.entrySet()) {
                Snapshot.Quantity q = before.read(c.getKey());
                if (q.lower >= c.getValue()) continue;
                if (q.exact) throw new Refusal(Verdict.REJECTED, "overdraw " + c.getKey() + ": consumes " + c.getValue() + ", frame holds " + q.lower);
                throw new Refusal(Verdict.NEEDS_EVIDENCE, "cannot verify " + c.getKey() + " covers " + c.getValue() + " (verified lower bound " + q.lower + ")");
            }
            Map<String, Long> observedBefore = whole(receipt.get("observedBefore"));
            Map<String, Long> observedAfter = whole(receipt.get("observedAfter"));
            Set<String> touched = new java.util.TreeSet<>(consumed.keySet());
            touched.addAll(rewards.keySet());
            if (!observedBefore.keySet().equals(touched) || !observedAfter.keySet().equals(touched))
                throw new Refusal(Verdict.REJECTED, "observedBefore/observedAfter must list exactly the consumed and rewarded keys");
            Map<String, Map<String, Object>> balances = new TreeMap<>();
            for (String key : touched) {
                Snapshot.Quantity q = before.read(key);
                long seen = observedBefore.get(key);
                if (seen < 0 || observedAfter.get(key) < 0) throw new Refusal(Verdict.REJECTED, "negative observed balance for " + key);
                if (q.exact && seen != q.lower)
                    throw new Refusal(Verdict.EVIDENCE_CHANGED, key + " observed " + seen + " but the frame holds exactly " + q.lower + ". Re-observe and replan.");
                if (!q.exact && seen < q.lower)
                    throw new Refusal(Verdict.EVIDENCE_CHANGED, key + " observed " + seen + " below the frame's verified lower bound " + q.lower);
                long spent = consumed.getOrDefault(key, 0L);
                if (q.lower < spent) {
                    if (q.exact) throw new Refusal(Verdict.REJECTED, "overdraw " + key + ": consumes " + spent + ", frame holds " + q.lower);
                    throw new Refusal(Verdict.NEEDS_EVIDENCE, "cannot verify " + key + " covers " + spent + " (verified lower bound " + q.lower + ")");
                }
                long expected = Math.addExact(seen - spent, rewards.getOrDefault(key, 0L));
                if (key.startsWith("xp:")) expected = Math.min(expected, XP_CAP);
                if (observedAfter.get(key) != expected)
                    throw new Refusal(Verdict.REJECTED, "receipt arithmetic: " + key + " after " + observedAfter.get(key) + " != " + expected);
                if (bool(key) && expected > 1) throw new Refusal(Verdict.REJECTED, "boolean fact above 1: " + key);
            }
            Map<String, Object> next = deepCopy(frame);
            for (String key : touched) {
                long delta = rewards.getOrDefault(key, 0L) - consumed.getOrDefault(key, 0L);
                Snapshot.Quantity q = before.read(key);
                long lower = Math.addExact(q.lower, delta);
                if (key.startsWith("xp:")) lower = Math.min(lower, XP_CAP);
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("before", q.lower);
                row.put("after", lower);
                row.put("exact", q.exact);
                balances.put(key, row);
                if (key.startsWith("item:")) moveItem(next, key, delta);
                else writeFact(next, key, lower, q.exact);
                if (key.equals("gp") && holdsCoins(next)) moveItem(next, "item:995", delta);
            }
            // PF-E02: the next frame is this frame plus one receipt, so a value derived soundly at this revision (a zero, or
            // PF-E02-R1 an equivalent observation) and not touched by the receipt still holds; record it.
            for (Map.Entry<String, Snapshot.Quantity> z : derivedZeros.entrySet())
                if (!touched.contains(z.getKey())) writeFact(next, z.getKey(), z.getValue().lower, true);
            // PF-E02-R1: keep a binary compatibility observation consistent with the fact it stands for, so a receipt
            // that changes the counter (e.g. the crash ends three hull patches) does not leave a stale equivalent.
            for (int i = 0; i < catalog.aliasKeys.size(); i++) {
                String observed = catalog.aliasKeys.get(i)[0], implied = catalog.aliasKeys.get(i)[1];
                long value = catalog.aliasValues.get(i)[0], equals = catalog.aliasValues.get(i)[1];
                if (!touched.contains(implied) || touched.contains(observed) || value > 1) continue;
                if (!Catalog.object(next.get("facts")).containsKey(observed)) continue;
                Snapshot.Quantity now = new Snapshot(next).read(implied);
                if (now.exact) writeFact(next, observed, now.lower == equals ? value : 1 - value, true);
                else Catalog.object(next.get("facts")).remove(observed);
            }
            next.put("revision", before.revision + 1);
            List<Object> history = new ArrayList<>(log(frame));
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("attemptId", attempt);
            entry.put("actionId", actionId);
            entry.put("outcome", outcome);
            entry.put("baseRevision", base);
            entry.put("digest", digest);
            history.add(entry);
            next.put("receipts", history);
            Snapshot after = new Snapshot(next);
            if (!after.conflicts.isEmpty() || !catalog.progressionConflicts(after).isEmpty())
                throw new Refusal(Verdict.REJECTED, "receipt would create contradictory evidence: " + after.conflicts + catalog.progressionConflicts(after));
            return new Decision(Verdict.ACCEPTED, success ? "applied" : "failure recorded; consumption applied; no reward",
                    attempt, actionId, next, balances);
        } catch (Refusal r) {
            return new Decision(r.verdict, r.getMessage(), attempt, actionId, null, Map.of());
        } catch (IllegalArgumentException | ArithmeticException e) {
            return new Decision(Verdict.REJECTED, "malformed receipt: " + e.getMessage(), attempt, actionId, null, Map.of());
        }
    }

    /** Identifier echoed in every decision, including refusals; invalid identifiers echo as null. */
    private static String echo(Object value) {
        return value instanceof String && ((String) value).matches("[a-z][a-z0-9:_-]{0,127}") ? (String) value : null;
    }

    private static void eligibility(Snapshot s, Catalog.Action a) {
        if (a.access.equals("MEMBERS")) {
            if (s.membership.equals("F2P") || s.world.equals("F2P")) throw new Refusal(Verdict.REJECTED, "members action on a verified F2P account or world: " + a.id);
            if (!s.membership.equals("MEMBERS")) throw new Refusal(Verdict.NEEDS_EVIDENCE, "observe membership before " + a.id);
            if (!s.world.equals("MEMBERS")) throw new Refusal(Verdict.NEEDS_EVIDENCE, "observe current world before " + a.id);
        }
        if (!a.mode.equals("ANY") && !a.mode.equals(s.type)) {
            if (s.type.equals("UNKNOWN")) throw new Refusal(Verdict.NEEDS_EVIDENCE, "observe account type before " + a.id);
            throw new Refusal(Verdict.REJECTED, "account type ineligible for " + a.id);
        }
    }

    private static void consumption(Catalog.Action a, long units, boolean success, Map<String, Long> consumed) {
        Map<String, Long> catalogSpend = new TreeMap<>();
        a.spend.forEach((k, n) -> catalogSpend.put(k, Math.multiplyExact(n, units)));
        for (Map.Entry<String, Long> c : consumed.entrySet()) {
            String k = c.getKey();
            boolean listed = catalogSpend.containsKey(k) || (k.equals("gp") && !a.priceKey.isEmpty())
                    || (!success && a.onFailure.containsKey(k));
            if (!listed && !k.startsWith("item:"))
                throw new Refusal(Verdict.REJECTED, "consumption of " + k + " is not part of " + a.id);
        }
        if (success) {
            for (Map.Entry<String, Long> s : catalogSpend.entrySet())
                if (!s.getValue().equals(consumed.get(s.getKey())))
                    throw new Refusal(Verdict.REJECTED, "successful " + a.id + " must consume exactly " + s.getValue() + " " + s.getKey());
            if (!a.priceKey.isEmpty() && !consumed.containsKey("gp"))
                throw new Refusal(Verdict.REJECTED, "market purchase must report the observed GP paid");
        } else {
            // PF-E02: a failure may lose up to spend plus the declared onFailure amount (per unit) of each key.
            Map<String, Long> limit = new TreeMap<>(catalogSpend);
            a.onFailure.forEach((k, n) -> limit.merge(k, Math.multiplyExact(n, units), Math::addExact));
            for (Map.Entry<String, Long> c : consumed.entrySet()) {
                Long max = limit.get(c.getKey());
                if (max != null && c.getValue() > max)
                    throw new Refusal(Verdict.REJECTED, "failed " + a.id + " consumed more " + c.getKey() + " than the action uses");
            }
        }
    }

    private static void rewards(Catalog.Action a, long units, boolean success, Map<String, Long> rewards) {
        if (!success) {
            if (!rewards.isEmpty()) throw new Refusal(Verdict.REJECTED, "failed action cannot award " + rewards.keySet());
            return;
        }
        Map<String, Long> grants = new TreeMap<>();
        grants.putAll(a.grantsFor(units));
        if (a.kind.equals("EXACT") || a.kind.equals("QUEST")) {
            if (!rewards.equals(grants)) throw new Refusal(Verdict.REJECTED, "rewards " + rewards + " differ from catalog grants " + grants + " for " + a.id);
            return;
        }
        for (Map.Entry<String, Long> r : rewards.entrySet()) {
            Long max = grants.get(r.getKey());
            if (max == null) throw new Refusal(Verdict.REJECTED, a.id + " cannot award " + r.getKey());
            if (r.getValue() > max) throw new Refusal(Verdict.REJECTED, a.id + " awarded " + r.getValue() + " " + r.getKey() + ", above the catalog bound " + max);
        }
        if (!a.kind.equals("ATTEMPT") && rewards.isEmpty())
            throw new Refusal(Verdict.REJECTED, "successful " + a.kind + " must report its observed proceeds");
    }

    private static boolean bool(String key) { return key.startsWith("stage:") || key.startsWith("quest:") || key.startsWith("unlock:"); }

    private static Map<String, Long> whole(Object value) {
        Map<String, Long> result = new TreeMap<>();
        Catalog.optionalObject(value).forEach((k, v) -> {
            if (!(v instanceof Long || v instanceof Integer)) throw new IllegalArgumentException("expected integer balance for " + k);
            result.put(Catalog.key(k), ((Number) v).longValue());
        });
        return result;
    }

    private static List<Map<String, Object>> log(Map<String, Object> frame) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Object row : Catalog.list(frame.getOrDefault("receipts", List.of()))) rows.add(Catalog.object(row));
        return rows;
    }

    private static void writeFact(Map<String, Object> frame, String key, long value, boolean exact) {
        Map<String, Object> facts = Catalog.object(frame.computeIfAbsent("facts", k -> new LinkedHashMap<String, Object>()));
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("status", exact ? "VERIFIED" : "PARTIAL");
        row.put("value", value);
        facts.put(key, row);
    }

    private static boolean holdsCoins(Map<String, Object> frame) {
        Map<String, Object> containers = Catalog.optionalObject(frame.get("containers"));
        boolean all = true;
        for (String name : List.of("bank", "inventory", "equipment")) {
            Map<String, Object> c = Catalog.optionalObject(containers.get(name));
            if (Catalog.optionalObject(c.get("items")).containsKey("item:995")) return true;
            all &= "COMPLETE".equals(c.get("coverage"));
        }
        return all;
    }

    /** Debits draw inventory, then bank, then equipment; credits land in inventory. Only listed counts are drawn. */
    private static void moveItem(Map<String, Object> frame, String key, long delta) {
        Map<String, Object> containers = Catalog.object(frame.computeIfAbsent("containers", k -> new LinkedHashMap<String, Object>()));
        if (delta > 0) {
            Map<String, Object> inv = Catalog.object(containers.computeIfAbsent("inventory", k -> {
                Map<String, Object> c = new LinkedHashMap<>();
                c.put("coverage", "PARTIAL");
                c.put("items", new LinkedHashMap<String, Object>());
                return c;
            }));
            if (!"COMPLETE".equals(inv.get("coverage")) && !"PARTIAL".equals(inv.get("coverage"))) inv.put("coverage", "PARTIAL");
            Map<String, Object> items = Catalog.object(inv.computeIfAbsent("items", k -> new LinkedHashMap<String, Object>()));
            items.put(key, Math.addExact(Catalog.unsigned(items.getOrDefault(key, 0L)), delta));
            return;
        }
        long owed = -delta;
        for (String name : List.of("inventory", "bank", "equipment")) {
            if (owed == 0) break;
            Map<String, Object> c = Catalog.optionalObject(containers.get(name));
            if (!c.containsKey("items")) continue;
            Map<String, Object> items = Catalog.object(c.get("items"));
            long have = Catalog.unsigned(items.getOrDefault(key, 0L));
            long take = Math.min(have, owed);
            if (take == 0) continue;
            if (have == take) items.remove(key); else items.put(key, have - take);
            owed -= take;
        }
        if (owed != 0) throw new Refusal(Verdict.REJECTED, "overdraw " + key + " across observed containers");
    }

    @SuppressWarnings("unchecked")
    static Object canonical(Object v) {
        if (v instanceof Map) {
            Map<String, Object> sorted = new TreeMap<>();
            ((Map<String, Object>) v).forEach((k, x) -> sorted.put(k, canonical(x)));
            return sorted;
        }
        if (v instanceof List) {
            List<Object> out = new ArrayList<>();
            for (Object x : (List<Object>) v) out.add(canonical(x));
            return out;
        }
        if (v instanceof Integer) return ((Integer) v).longValue();
        return v;
    }

    static Map<String, Object> deepCopy(Map<String, Object> frame) { return Json.parseObject(Json.write(frame)); }
}
