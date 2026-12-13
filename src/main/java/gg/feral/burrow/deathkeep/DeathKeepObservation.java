package gg.feral.burrow.deathkeep;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * TPT-WILD-NATIVE-S2: the parts of one COMPLETE native capture that the rule table learns from and the parity
 * test compares against. Built from a live {@link DeathKeepCapture} or from a stored capture JSON file.
 *
 * <p>Only COMPLETE captures with readable toggles, carried snapshot and guide risk become observations;
 * anything else returns null, so an incomplete window can never teach a rule.
 */
public final class DeathKeepObservation {
	private final String id;
	private final Scenario scenario;
	private final Integer ironman;
	private final List<Integer> protectedIds;
	private final Map<Integer, Integer> carried;
	private final Map<Integer, Outcome> outcomes;
	private final long fee;
	private final long guideRisk;
	public String id() { return id; }
	public Scenario scenario() { return scenario; }
	public Integer ironman() { return ironman; }
	public List<Integer> protectedIds() { return protectedIds; }
	public Map<Integer, Integer> carried() { return carried; }
	public Map<Integer, Outcome> outcomes() { return outcomes; }
	public long fee() { return fee; }
	public long guideRisk() { return guideRisk; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof DeathKeepObservation)) return false;
		DeathKeepObservation o = (DeathKeepObservation) other;
		return java.util.Objects.equals(id, o.id) && java.util.Objects.equals(scenario, o.scenario) && java.util.Objects.equals(ironman, o.ironman) && java.util.Objects.equals(protectedIds, o.protectedIds) && java.util.Objects.equals(carried, o.carried) && java.util.Objects.equals(outcomes, o.outcomes) && fee == o.fee && guideRisk == o.guideRisk;
	}
	@Override public int hashCode() { return java.util.Objects.hash(id, scenario, ironman, protectedIds, carried, outcomes, fee, guideRisk); }
	@Override public String toString() { return "DeathKeepObservation[" + "id=" + id + ", " + "scenario=" + scenario + ", " + "ironman=" + ironman + ", " + "protectedIds=" + protectedIds + ", " + "carried=" + carried + ", " + "outcomes=" + outcomes + ", " + "fee=" + fee + ", " + "guideRisk=" + guideRisk + "]"; }


    public DeathKeepObservation(String id, Scenario scenario, Integer ironman, List<Integer> protectedIds, Map<Integer, Integer> carried, Map<Integer, Outcome> outcomes, long fee, long guideRisk) {
        protectedIds = List.copyOf(protectedIds);
        carried = Collections.unmodifiableMap(new TreeMap<>(carried));
        outcomes = Collections.unmodifiableMap(new TreeMap<>(outcomes));
		this.id = id;
		this.scenario = scenario;
		this.ironman = ironman;
		this.protectedIds = protectedIds;
		this.carried = carried;
		this.outcomes = outcomes;
		this.fee = fee;
		this.guideRisk = guideRisk;
	}

    /** The four native toggles. {@code wildernessLevel} is the raw int2 argument of script 972. */
    public static final class Scenario {
	private final boolean skulled;
	private final boolean protectItem;
	private final boolean pvp;
	private final int wildernessLevel;
	public Scenario(boolean skulled, boolean protectItem, boolean pvp, int wildernessLevel) {
		this.skulled = skulled;
		this.protectItem = protectItem;
		this.pvp = pvp;
		this.wildernessLevel = wildernessLevel;
	}
	public boolean skulled() { return skulled; }
	public boolean protectItem() { return protectItem; }
	public boolean pvp() { return pvp; }
	public int wildernessLevel() { return wildernessLevel; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Scenario)) return false;
		Scenario o = (Scenario) other;
		return skulled == o.skulled && protectItem == o.protectItem && pvp == o.pvp && wildernessLevel == o.wildernessLevel;
	}
	@Override public int hashCode() { return java.util.Objects.hash(skulled, protectItem, pvp, wildernessLevel); }
	@Override public String toString() { return "Scenario[" + "skulled=" + skulled + ", " + "protectItem=" + protectItem + ", " + "pvp=" + pvp + ", " + "wildernessLevel=" + wildernessLevel + "]"; }

        public boolean beyond20() { return wildernessLevel >= 21; }
        /** Native protection slots for ordinary and non-ultimate Ironman accounts (research P1). */
        public int slots() { return (skulled ? 0 : 3) + (protectItem ? 1 : 0); }
    }

    /** What the window did with one carried item that was not protected. */
    public static final class Outcome {
	private final int itemId;
	private final int quantity;
	private final DeathKeepCategory category;
	private final Long perUnitValue;
	public Outcome(int itemId, int quantity, DeathKeepCategory category, Long perUnitValue) {
		this.itemId = itemId;
		this.quantity = quantity;
		this.category = category;
		this.perUnitValue = perUnitValue;
	}
	public int itemId() { return itemId; }
	public int quantity() { return quantity; }
	public DeathKeepCategory category() { return category; }
	public Long perUnitValue() { return perUnitValue; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Outcome)) return false;
		Outcome o = (Outcome) other;
		return itemId == o.itemId && quantity == o.quantity && java.util.Objects.equals(category, o.category) && java.util.Objects.equals(perUnitValue, o.perUnitValue);
	}
	@Override public int hashCode() { return java.util.Objects.hash(itemId, quantity, category, perUnitValue); }
	@Override public String toString() { return "Outcome[" + "itemId=" + itemId + ", " + "quantity=" + quantity + ", " + "category=" + category + ", " + "perUnitValue=" + perUnitValue + "]"; }
}

    /** From a live capture. Null unless the capture is COMPLETE and every needed field was read. */
    public static DeathKeepObservation of(String id, DeathKeepCapture c) {
        if (c == null || c.state() != DeathKeepCapture.State.COMPLETE) return null;
        DeathKeepCapture.Toggles t = c.toggles();
        if (t.source() != DeathKeepCapture.ToggleSource.SCRIPT_972_ARGS || c.guideRisk() == null
            || c.inventory() == null || c.equipment() == null || c.feeHeader().fee() == null && c.feeHeader().mode() == DeathKeepCapture.FeeHeader.Mode.FEE)
            return null;
        Map<Integer, Integer> carried = new TreeMap<>();
        for (DeathKeepCapture.Slot s : c.equipment()) carried.merge(s.itemId(), s.quantity(), Integer::sum);
        for (DeathKeepCapture.Slot s : c.inventory()) carried.merge(s.itemId(), s.quantity(), Integer::sum);
        Map<Integer, Outcome> outcomes = new TreeMap<>();
        for (DeathKeepCapture.Entry e : c.entries()) {
            if (outcomes.containsKey(e.itemId())) return null; // one item in two slots: not modelled yet
            outcomes.put(e.itemId(), new Outcome(e.itemId(), e.quantity(), e.category(), e.perUnitValue()));
        }
        long fee = c.feeHeader().fee() == null ? 0L : c.feeHeader().fee();
        Scenario sc = new Scenario(Boolean.TRUE.equals(t.skulled()), Boolean.TRUE.equals(t.protectItem()), Boolean.TRUE.equals(t.pvp()), t.wildernessLevel());
        return new DeathKeepObservation(id, sc, c.context().ironmanVarbit(), t.protectedIds(), carried, outcomes, fee, c.guideRisk());
    }

    /** From a capture file written by {@link DeathKeepCaptureStore}. Null unless it is a usable COMPLETE capture. */
    public static DeathKeepObservation fromJson(String id, String json) {
        return fromJson(id, json, null);
    }

    /** Account-folder loader: reject a missing or foreign embedded key before admitting any learned evidence. */
    @SuppressWarnings("unchecked")
    public static DeathKeepObservation fromJson(String id, String json, String expectedAccountKey) {
        Map<String, Object> m = (Map<String, Object>) MiniJson.parse(json);
        if (!"COMPLETE".equals(m.get("state")) || !"TPT_NATIVE_DEATHKEEP_CAPTURE".equals(m.get("kind"))) return null;
        Map<String, Object> ctx = (Map<String, Object>) m.get("context");
        if (expectedAccountKey != null && (ctx == null || !expectedAccountKey.equals(ctx.get("accountKey"))))
            throw new IllegalArgumentException("CAPTURE_ACCOUNT_MISMATCH");
        Map<String, Object> t = (Map<String, Object>) m.get("toggles");
        if (!"SCRIPT_972_ARGS".equals(t.get("source")) || m.get("guideRisk") == null
            || m.get("inventory") == null || m.get("equipment") == null) return null;
        Map<String, Object> feeHeader = (Map<String, Object>) m.get("feeHeader");
        if ("FEE".equals(feeHeader.get("mode")) && feeHeader.get("fee") == null) return null;
        Map<Integer, Integer> carried = new TreeMap<>();
        for (String k : List.of("equipment", "inventory"))
            for (Object o : (List<Object>) m.get(k)) {
                Map<String, Object> s = (Map<String, Object>) o;
                carried.merge(i(s.get("itemId")), i(s.get("quantity")), Integer::sum);
            }
        Map<Integer, Outcome> outcomes = new TreeMap<>();
        for (Object o : (List<Object>) m.get("entries")) {
            Map<String, Object> e = (Map<String, Object>) o;
            int item = i(e.get("itemId"));
            if (outcomes.containsKey(item)) return null;
            outcomes.put(item, new Outcome(item, i(e.get("quantity")), DeathKeepCategory.valueOf((String) e.get("category")),
                (Long) e.get("perUnitValue")));
        }
        List<Integer> prot = new ArrayList<>();
        for (Object o : (List<Object>) t.get("protectedIds")) prot.add(i(o));
        Integer ironman = ctx.get("ironmanVarbit") == null ? null : i(ctx.get("ironmanVarbit"));
        Scenario sc = new Scenario((Long) t.get("skullValue") > 0, (Boolean) t.get("protectItem"), (Boolean) t.get("pvp"), i(t.get("wildernessLevel")));
        Long fee = (Long) feeHeader.get("fee");
        return new DeathKeepObservation(id, sc, ironman, prot, carried, outcomes, fee == null ? 0L : fee, (Long) m.get("guideRisk"));
    }

    private static int i(Object o) { return Math.toIntExact((Long) o); }
}
