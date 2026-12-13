package gg.feral.burrow.core;

import gg.feral.burrow.deathkeep.DeathKeepCategory;
import gg.feral.burrow.deathkeep.DeathKeepModel;
import gg.feral.burrow.deathkeep.DeathKeepObservation;
import gg.feral.burrow.deathkeep.DeathKeepRuleTable;
import java.util.*;

/**
 * FGL-P0-FINAL-VERIFY: what the GAME does with each carried item on a Wilderness death, kept apart from what the kit
 * WANTS to protect. The kit's combat-value order ({@link WildernessCombatValue}) is a preference only; it never makes
 * an item protected.
 *
 * <p>Evidence, strongest first:
 * <ol>
 * <li>The owner's Items Kept on Death captures: a capture of this exact carried kit in this death scenario on both
 *     sides of level 20, or otherwise the learned ranking through {@link DeathKeepModel} (both sides must agree).</li>
 * <li>The OSRS Wiki locked-item rule: an unprotected Trouver-locked (l) item is not lost in a PvP death; it returns
 *     broken (level 20 and below) or mangled (above 20) and needs a Perdu repair. Not captured, so labelled as a rule.</li>
 * <li>The OSRS Wiki value rule: the protected items are the most valuable carried items (unskulled 3, skulled 0,
 *     Protect Item +1). Used only when a GE price is known for every carried item and the order is unambiguous
 *     (no tie at the boundary, no competing stack). The game uses its own effective value, so this stays EXPECTED.</li>
 * </ol>
 * Anything else is UNKNOWN. Ultimate Ironmen follow different rules and are always UNKNOWN here.
 */
public final class WildernessProtection {
    private WildernessProtection() {}

    public enum Fate {
        PROTECTED_CAPTURED("protected (your captures)", false, true),
        KEPT_CAPTURED("kept by rule (your captures)", false, true),
        LOCKED_NOT_LOST("not lost: locked (l); if unprotected, broken at level 20 or below, mangled above 20 (500,000 GP repair)", false, false),
        FIRE_CAPE_REPAIR("retained if unprotected: Fire cape breaks; 150,000 GP repair at Perdu", false, false),
        CHANGED_FORM_CAPTURED("retained in a changed form (your captures); check repair or replacement cost", false, true),
        EXPECTED_PROTECTED_BY_VALUE("expected protected by GE value (not captured)", false, false),
        AT_RISK_CAPTURED("at risk: not protected", true, true),
        AT_RISK_BY_VALUE("at risk: lower GE value than the protected items (not captured)", true, false),
        UNKNOWN("unknown", false, false);

        public final String label;
        private final boolean atRisk, captured;
        Fate(String label, boolean atRisk, boolean captured) { this.label = label; this.atRisk = atRisk; this.captured = captured; }
        public boolean atRisk() { return atRisk; }
        /** Established by the owner's own captures. */
        public boolean verified() { return captured && !atRisk; }
        /** Not lost by the best available evidence (captured, Wiki rule or value order). */
        public boolean notLost() { return !atRisk && this != UNKNOWN; }
    }

    /** The death the kit is planned for, from the owner's protected-item setting (3 = unskulled, no Protect Item). */
    public static final class DeathScenario {
	private final boolean skulled;
	private final boolean protectItem;
	public DeathScenario(boolean skulled, boolean protectItem) {
		this.skulled = skulled;
		this.protectItem = protectItem;
	}
	public boolean skulled() { return skulled; }
	public boolean protectItem() { return protectItem; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof DeathScenario)) return false;
		DeathScenario o = (DeathScenario) other;
		return skulled == o.skulled && protectItem == o.protectItem;
	}
	@Override public int hashCode() { return java.util.Objects.hash(skulled, protectItem); }
	@Override public String toString() { return "DeathScenario[" + "skulled=" + skulled + ", " + "protectItem=" + protectItem + "]"; }

        public int slots() { return (skulled ? 0 : 3) + (protectItem ? 1 : 0); }
        public String label() {
            return "PKed, " + (skulled ? "skulled" : "not skulled") + ", " + (protectItem ? "Protect Item" : "no Protect Item");
        }
        public static DeathScenario forKeep(int keep) {
            boolean skulled = keep <= 1;
            return new DeathScenario(skulled, keep == 4 || keep == 1);
        }
    }

    public static final class Report {
	private final DeathScenario scenario;
	private final Map<Integer, Fate> fates;
	private final Map<Integer, String> reasons;
	public Report(DeathScenario scenario, Map<Integer, Fate> fates, Map<Integer, String> reasons) {
		this.scenario = scenario;
		this.fates = fates;
		this.reasons = reasons;
	}
	public DeathScenario scenario() { return scenario; }
	public Map<Integer, Fate> fates() { return fates; }
	public Map<Integer, String> reasons() { return reasons; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Report)) return false;
		Report o = (Report) other;
		return java.util.Objects.equals(scenario, o.scenario) && java.util.Objects.equals(fates, o.fates) && java.util.Objects.equals(reasons, o.reasons);
	}
	@Override public int hashCode() { return java.util.Objects.hash(scenario, fates, reasons); }
	@Override public String toString() { return "Report[" + "scenario=" + scenario + ", " + "fates=" + fates + ", " + "reasons=" + reasons + "]"; }

        public Fate fate(int id) { return fates.getOrDefault(id, Fate.UNKNOWN); }
        public List<Integer> with(Fate f) {
            List<Integer> out = new ArrayList<>();
            fates.forEach((id, v) -> { if (v == f) out.add(id); });
            return out;
        }
        /** Every listed item is protected or kept according to the owner's captures. */
        public boolean verified(Collection<Integer> ids) {
            for (int id : ids) if (!fate(id).verified()) return false;
            return true;
        }
        /** One owner-readable line: which equipment is protected, risked or unknown, and on what evidence. */
        public String line(Map<Integer, String> names) {
            List<String> parts = new ArrayList<>();
            for (Fate f : Fate.values()) {
                List<String> items = new ArrayList<>();
                for (int id : with(f)) items.add(names.getOrDefault(id, "item " + id));
                if (!items.isEmpty()) parts.add(f.label + ": " + String.join(", ", items));
            }
            return "Protection if " + scenario.label() + " · " + (parts.isEmpty() ? "nothing carried" : String.join(" · ", parts));
        }
    }

    public static Report assess(WildernessDeathRisk risk, DeathScenario scenario, Map<Integer, Integer> carried, Map<Integer, String> names) {
        Map<Integer, Fate> fates = new TreeMap<>();
        Map<Integer, String> reasons = new TreeMap<>();
        Map<Integer, String> n = names == null ? Map.of() : names;
        if (risk == null) {
            for (int id : carried.keySet()) { fates.put(id, Fate.UNKNOWN); reasons.put(id, "no capture model"); }
            return new Report(scenario, fates, reasons);
        }
        Integer ironman = risk.ironman();
        if (ironman != null && ironman == 2) {
            for (int id : carried.keySet()) { fates.put(id, Fate.UNKNOWN); reasons.put(id, "Ultimate Ironman death rules are not modelled"); }
            return new Report(scenario, fates, reasons);
        }
        var low = DeathKeepModel.predict(risk.table(), new DeathKeepObservation.Scenario(scenario.skulled(), scenario.protectItem(), true, 0), ironman, carried);
        var high = DeathKeepModel.predict(risk.table(), new DeathKeepObservation.Scenario(scenario.skulled(), scenario.protectItem(), true, 21), ironman, carried);
        Set<Integer> captured = exactCapture(risk, scenario, carried, true);
        // When all items fit, the model can fill every slot by assumption alone. Only an exact
        // capture or a learned ranking that actually compares competing items supports this label.
        if (captured == null && carried.size() > scenario.slots() && risk.table().conflicts().isEmpty()
            && low.protectedIds() != null && low.protectedIds().equals(high.protectedIds())) captured = low.protectedIds();
        Map<Integer, Long> prices = risk.prices();
        for (int id : carried.keySet()) {
            Fate repair = !risk.repairableInPvp(id, n) ? null
                : id == WildernessDeathRisk.FIRE_CAPE ? Fate.FIRE_CAPE_REPAIR : Fate.LOCKED_NOT_LOST;
            if (captured != null && captured.contains(id)) { fates.put(id, Fate.PROTECTED_CAPTURED); continue; }
            boolean surelyUnprotected = captured != null || (low.outcomes().containsKey(id) && high.outcomes().containsKey(id));
            if (surelyUnprotected) {
                // An exact protected set establishes that the other items were unprotected,
                // even when the ranking model cannot infer the order or total guide risk.
                DeathKeepCategory a = observedUnprotectedFate(risk, id, false);
                DeathKeepCategory b = observedUnprotectedFate(risk, id, true);
                if (a != null && b != null && keptByRule(a) && keptByRule(b)) {
                    fates.put(id, a.changedForm() || b.changedForm() ? Fate.CHANGED_FORM_CAPTURED : Fate.KEPT_CAPTURED);
                } else if (repair != null) fates.put(id, repair);
                else {
                    fates.put(id, Fate.AT_RISK_CAPTURED);
                    reasons.put(id, a == null || b == null ? "unprotected; fate not captured on both sides of level 20" : "unprotected: " + a + " / " + b);
                }
                continue;
            }
            if (repair != null) { fates.put(id, repair); continue; }
            if (ironman == null) { fates.put(id, Fate.UNKNOWN); reasons.put(id, "account type not captured"); continue; }
            fates.put(id, byValue(id, carried, prices, scenario.slots(), reasons));
        }
        return new Report(scenario, Collections.unmodifiableMap(fates), Collections.unmodifiableMap(reasons));
    }

    /**
     * Wiki value rule, only when unambiguous. Every other carried item (locked ones included: whether they take a
     * protected slot is not captured) must have a GE price, or the answer is UNKNOWN.
     */
    private static Fate byValue(int id, Map<Integer, Integer> carried, Map<Integer, Long> prices, int slots, Map<Integer, String> reasons) {
        Long mine = prices.get(id);
        if (mine == null || mine <= 0) { reasons.put(id, "no GE price; the game's effective value is unknown"); return Fate.UNKNOWN; }
        if (slots == 0) return Fate.AT_RISK_BY_VALUE;
        int higher = 0, equal = 0;
        for (var e : carried.entrySet()) {
            int other = e.getKey();
            if (other == id) continue;
            Long p = prices.get(other);
            if (p == null || p <= 0) { reasons.put(id, "another carried item has no GE price"); return Fate.UNKNOWN; }
            int units = Math.max(1, e.getValue());
            if (units > 1 && p >= mine) { reasons.put(id, "a carried stack may compete for a protected slot"); return Fate.UNKNOWN; }
            if (p > mine) higher += units;
            else if (p.equals(mine)) equal += units;
        }
        if (carried.getOrDefault(id, 1) > 1) { reasons.put(id, "stack protection rule not captured"); return Fate.UNKNOWN; }
        if (higher + equal < slots) return Fate.EXPECTED_PROTECTED_BY_VALUE;
        if (higher >= slots) return Fate.AT_RISK_BY_VALUE;
        reasons.put(id, "tied GE value at the protection boundary");
        return Fate.UNKNOWN;
    }

    /**
     * The protected set of a native capture of exactly this carried kit and death toggles, when captures on both sides
     * of level 20 exist and agree. The learned ranking cannot settle kits that carry several copies of a supply (its
     * stack rule is unknown); a direct capture of the same kit can.
     */
    static Set<Integer> exactCapture(WildernessDeathRisk risk, DeathScenario scenario, Map<Integer, Integer> carried, boolean pvp) {
        Set<Integer> low = null, high = null;
        for (DeathKeepObservation o : risk.observations()) {
            var sc = o.scenario();
            if (sc.pvp() != pvp || sc.skulled() != scenario.skulled() || sc.protectItem() != scenario.protectItem()
                || !o.carried().equals(new TreeMap<>(carried))) continue;
            Set<Integer> prot = new TreeSet<>(o.protectedIds());
            if (sc.beyond20()) { if (high != null && !high.equals(prot)) return null; high = prot; }
            else { if (low != null && !low.equals(prot)) return null; low = prot; }
        }
        return low != null && low.equals(high) ? low : null;
    }

    private static DeathKeepCategory observedUnprotectedFate(WildernessDeathRisk risk, int id, boolean beyond20) {
        var fact = risk.table().fate(id, new DeathKeepRuleTable.FateKey(true, beyond20, risk.ironman()));
        return fact != null && fact.usable() ? fact.value() : null;
    }

    private static boolean keptByRule(DeathKeepCategory c) {
        return c == DeathKeepCategory.ALWAYS_KEPT || c == DeathKeepCategory.KEPT_DOWNGRADED
            || c == DeathKeepCategory.KEPT_ORNAMENT_LOST || c == DeathKeepCategory.CLIENT_BOND_KEPT;
    }
}
