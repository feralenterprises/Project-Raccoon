package gg.feral.burrow.core;

/** Player-adjustable switching assumptions, never measured click speed or an invented mistake probability. */
public final class HybridExecution {
	private final int millisecondsPerItem;
	private final int styleChangesPerFight;
	public int millisecondsPerItem() { return millisecondsPerItem; }
	public int styleChangesPerFight() { return styleChangesPerFight; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof HybridExecution)) return false;
		HybridExecution o = (HybridExecution) other;
		return millisecondsPerItem == o.millisecondsPerItem && styleChangesPerFight == o.styleChangesPerFight;
	}
	@Override public int hashCode() { return java.util.Objects.hash(millisecondsPerItem, styleChangesPerFight); }
	@Override public String toString() { return "HybridExecution[" + "millisecondsPerItem=" + millisecondsPerItem + ", " + "styleChangesPerFight=" + styleChangesPerFight + "]"; }

    public static final HybridExecution DEFAULT=new HybridExecution(600,4);
    public HybridExecution(int millisecondsPerItem, int styleChangesPerFight) {
        millisecondsPerItem=Math.max(0,Math.min(10_000,millisecondsPerItem));
        styleChangesPerFight=Math.max(0,Math.min(100,styleChangesPerFight));
		this.millisecondsPerItem = millisecondsPerItem;
		this.styleChangesPerFight = styleChangesPerFight;
	}
    public double switchingSeconds(int cycleActions,int cycleTransitions){
        return cycleTransitions<=0?0:(double)cycleActions/cycleTransitions*styleChangesPerFight*millisecondsPerItem/1000;
    }
    public double adjustedDps(double rawDps,int hitpoints,int cycleActions,int cycleTransitions){
        if(rawDps<=0 || hitpoints<=0)return rawDps;
        return hitpoints/(hitpoints/rawDps+switchingSeconds(cycleActions,cycleTransitions));
    }
}
