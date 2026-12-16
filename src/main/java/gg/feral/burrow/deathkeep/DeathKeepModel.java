package gg.feral.burrow.deathkeep;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * TPT-WILD-NATIVE-S2: predicts what the native Items Kept on Death window would show for a carried set, using only
 * the capture-learned {@link DeathKeepRuleTable}. Any part the captures do not determine is UNKNOWN, with a reason.
 *
 * <p>This is evidence tooling for the parity gate (research §6.2 item 7). It is not wired into any panel and must
 * not be shown as a recommendation until the owner approves S3.
 */
public final class DeathKeepModel {
    private DeathKeepModel() {}

    public enum Status { COMPLETE, PARTIAL }

    /**
     * {@code protectedIds} null = which items are protected is unknown. {@code outcomes} holds only items whose fate is
     * known; {@code unknownItems} the rest. {@code fee}/{@code guideRisk} null = unknown.
     */
    public static final class Prediction {
	private final Status status;
	private final Set<Integer> protectedIds;
	private final Map<Integer, DeathKeepCategory> outcomes;
	private final Set<Integer> unknownItems;
	private final Long fee;
	private final Long guideRisk;
	private final List<String> reasons;
	public Prediction(Status status, Set<Integer> protectedIds, Map<Integer, DeathKeepCategory> outcomes, Set<Integer> unknownItems, Long fee, Long guideRisk, List<String> reasons) {
		this.status = status;
		this.protectedIds = protectedIds;
		this.outcomes = outcomes;
		this.unknownItems = unknownItems;
		this.fee = fee;
		this.guideRisk = guideRisk;
		this.reasons = reasons;
	}
	public Status status() { return status; }
	public Set<Integer> protectedIds() { return protectedIds; }
	public Map<Integer, DeathKeepCategory> outcomes() { return outcomes; }
	public Set<Integer> unknownItems() { return unknownItems; }
	public Long fee() { return fee; }
	public Long guideRisk() { return guideRisk; }
	public List<String> reasons() { return reasons; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Prediction)) return false;
		Prediction o = (Prediction) other;
		return java.util.Objects.equals(status, o.status) && java.util.Objects.equals(protectedIds, o.protectedIds) && java.util.Objects.equals(outcomes, o.outcomes) && java.util.Objects.equals(unknownItems, o.unknownItems) && java.util.Objects.equals(fee, o.fee) && java.util.Objects.equals(guideRisk, o.guideRisk) && java.util.Objects.equals(reasons, o.reasons);
	}
	@Override public int hashCode() { return java.util.Objects.hash(status, protectedIds, outcomes, unknownItems, fee, guideRisk, reasons); }
	@Override public String toString() { return "Prediction[" + "status=" + status + ", " + "protectedIds=" + protectedIds + ", " + "outcomes=" + outcomes + ", " + "unknownItems=" + unknownItems + ", " + "fee=" + fee + ", " + "guideRisk=" + guideRisk + ", " + "reasons=" + reasons + "]"; }
}

    public static Prediction predict(DeathKeepRuleTable table, DeathKeepObservation.Scenario sc, Integer ironman,
                                     Map<Integer, Integer> carried) {
        List<String> reasons = new ArrayList<>(table.conflicts());
        Set<Integer> items = new TreeSet<>();
        carried.forEach((k, v) -> { if (v > 0) items.add(k); });

        // 1. Protection slots.
        Integer slots = sc.slots();
        if (ironman == null) { slots = null; reasons.add("ACCOUNT_TYPE_UNKNOWN"); }
        else if (ironman == 2) { slots = null; reasons.add("ULTIMATE_IRONMAN_UNVERIFIED"); }

        // The native window already answered for exactly this kit and scenario: report that, not an inference.
        if (slots != null && table.conflicts().isEmpty()) {
            Map<Integer, Integer> positive = new TreeMap<>(carried);
            positive.values().removeIf(n -> n <= 0);
            DeathKeepObservation seen = table.exact(sc, ironman, positive);
            if (seen != null) {
                Map<Integer, DeathKeepCategory> fates = new TreeMap<>();
                seen.outcomes().forEach((id, outcome) -> fates.put(id, outcome.category()));
                return new Prediction(Status.COMPLETE, new TreeSet<>(seen.protectedIds()), fates, Set.of(), seen.fee(),
                    seen.guideRisk(), reasons);
            }
        }

        // 2. Which items are protected.
        Set<Integer> prot = null;
        Set<Integer> surelyUnprotected = new TreeSet<>();
        if (slots != null) {
            int n = Math.min(slots, items.size());
            boolean stacks = items.stream().anyMatch(i -> carried.get(i) > 1);
            if (n == 0) { prot = Set.of(); surelyUnprotected.addAll(items); }
            else if (n == items.size() && !stacks) { prot = new TreeSet<>(items); }
            else if (stacks) reasons.add("STACK_RULE_UNKNOWN");
            else {
                Set<Integer> top = new TreeSet<>();
                for (int x : items) {
                    int beats = 0;
                    for (int y : items) if (table.outranks(x, y)) beats++;
                    if (beats >= items.size() - n) top.add(x);
                }
                boolean determined = top.size() == n;
                if (determined)
                    for (int t : top) for (int y : items) if (!top.contains(y) && !table.outranks(t, y)) determined = false;
                if (determined) prot = top;
                else reasons.add("RANKING_NOT_DETERMINED_BY_CAPTURES");
            }
            if (prot == null)
                for (int y : items) {
                    int above = 0;
                    for (int x : items) if (table.outranks(x, y)) above++;
                    if (above >= n) surelyUnprotected.add(y);
                }
            else for (int y : items) if (!prot.contains(y)) surelyUnprotected.add(y);
        }

        // 3. Fate of every unprotected item.
        DeathKeepRuleTable.FateKey key = new DeathKeepRuleTable.FateKey(sc.pvp(), sc.beyond20(), ironman);
        Map<Integer, DeathKeepCategory> outcomes = new TreeMap<>();
        Set<Integer> unknown = new TreeSet<>();
        for (int y : items) {
            if (prot != null && prot.contains(y)) continue;
            if (!surelyUnprotected.contains(y)) { unknown.add(y); continue; }
            DeathKeepRuleTable.Fact<DeathKeepCategory> f = table.fate(y, key);
            if (f == null || !f.usable()) { unknown.add(y); continue; }
            outcomes.put(y, f.value());
        }
        if (!unknown.isEmpty()) reasons.add("NO_CAPTURE_FOR_ITEMS " + unknown + " in " + key);

        // 4. Grave fee (procs 974/979).
        Long fee = null;
        Long cap = DeathKeepDecoder.feeCap(ironman);
        if (prot != null && unknown.isEmpty() && cap != null) {
            long total = 0;
            boolean ok = true;
            for (var e : outcomes.entrySet()) {
                if (e.getValue() != DeathKeepCategory.GRAVE && e.getValue() != DeathKeepCategory.GRAVE_DOWNGRADED) continue;
                DeathKeepRuleTable.Fact<Long> f = table.fee(e.getKey(), ironman);
                if (f == null || !f.usable()) { ok = false; reasons.add("NO_FEE_CAPTURE " + e.getKey()); break; }
                long entry = DeathKeepDecoder.entryFee(carried.get(e.getKey()), f.value(), cap);
                total = Math.min(cap, total + Math.min(cap, entry));
            }
            if (ok) fee = total;
        }

        // 5. Guide risk: non-kept items as one vector against the observed equations.
        Long risk = null;
        if (prot != null && unknown.isEmpty()) {
            Map<Integer, Integer> v = new TreeMap<>();
            boolean ok = true;
            for (int y : items) {
                if (prot.contains(y)) continue;
                if (DeathKeepRuleTable.keptByRule(outcomes.get(y))) { ok = false; break; }
                v.put(y, carried.get(y));
            }
            if (ok) risk = v.isEmpty() ? Long.valueOf(0L) : table.risk(v);
            if (risk == null) reasons.add("GUIDE_RISK_NOT_DETERMINED_BY_CAPTURES");
        }

        boolean complete = prot != null && unknown.isEmpty() && fee != null && risk != null && table.conflicts().isEmpty();
        return new Prediction(complete ? Status.COMPLETE : Status.PARTIAL, prot, outcomes, unknown, fee, risk, reasons);
    }

    /**
     * Parity check of a prediction against a native observation. Every KNOWN field must match exactly.
     * With {@code requireComplete}, an unknown field is also a failure.
     */
    public static List<String> mismatches(Prediction p, DeathKeepObservation o, boolean requireComplete) {
        List<String> out = new ArrayList<>();
        if (requireComplete && p.status() != Status.COMPLETE) out.add(o.id() + " not fully predicted: " + p.reasons());
        if (p.protectedIds() != null && !p.protectedIds().equals(new TreeSet<>(o.protectedIds())))
            out.add(o.id() + " protected " + p.protectedIds() + " != native " + new TreeSet<>(o.protectedIds()));
        for (var e : p.outcomes().entrySet()) {
            DeathKeepObservation.Outcome n = o.outcomes().get(e.getKey());
            DeathKeepCategory nativeCat = n == null ? null : n.category();
            if (e.getValue() != nativeCat) out.add(o.id() + " item " + e.getKey() + " " + e.getValue() + " != native " + nativeCat);
        }
        if (p.fee() != null && p.fee() != o.fee()) out.add(o.id() + " fee " + p.fee() + " != native " + o.fee());
        if (p.guideRisk() != null && p.guideRisk() != o.guideRisk()) out.add(o.id() + " risk " + p.guideRisk() + " != native " + o.guideRisk());
        return out;
    }
}
