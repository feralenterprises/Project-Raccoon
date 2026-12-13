package gg.feral.burrow.core;

import java.util.Map;

/** Current-login pouch contents. Separate from physical loose stock and withdrawal authority. */
public final class RunePouchEvidence {
	private final int itemId;
	private final Map<Integer,Integer> runes;
	public int itemId() { return itemId; }
	public Map<Integer,Integer> runes() { return runes; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof RunePouchEvidence)) return false;
		RunePouchEvidence o = (RunePouchEvidence) other;
		return itemId == o.itemId && java.util.Objects.equals(runes, o.runes);
	}
	@Override public int hashCode() { return java.util.Objects.hash(itemId, runes); }
	@Override public String toString() { return "RunePouchEvidence[" + "itemId=" + itemId + ", " + "runes=" + runes + "]"; }

    public static final RunePouchEvidence UNKNOWN=new RunePouchEvidence(0,Map.of());
    public RunePouchEvidence(int itemId, Map<Integer,Integer> runes) {
        runes=Map.copyOf(runes);
        if(itemId<0 || itemId==0 && !runes.isEmpty())throw new IllegalArgumentException("pouch witness");
        for(var e:runes.entrySet())if(e.getKey()<=0 || e.getValue()<=0)throw new IllegalArgumentException("positive runes");
		this.itemId = itemId;
		this.runes = runes;
	}
    public boolean usable(BankEvidence evidence) {
        // P10: observing a carried pouch does NOT prove it contains usable runes.
        // Keep physical pouch identity distinct from its witnessed nonempty contents.
        return itemId>0 && !runes.isEmpty() && evidence!=null
            && evidence.carriedObserved() && !evidence.stale()
            && evidence.inventory().getOrDefault(itemId,0)==1;
    }
}
