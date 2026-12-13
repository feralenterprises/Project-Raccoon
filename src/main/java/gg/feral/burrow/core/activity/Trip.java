package gg.feral.burrow.core.activity;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * CA-BUILD-01: one outing inside an {@link ActivitySession}, from starting (or leaving the bank) until the next
 * bank visit. A trip closes at the bank; the session it belongs to does not. Totals live on the session and are
 * never reset by a trip boundary.
 */
public final class Trip {
    public enum CloseReason { OPEN, BANKED, SWITCHED, SESSION_ENDED }

    /** Immutable view for the snapshot. {@code endTick} is -1 while open. */
    public static final class Summary {
	private final int index;
	private final long startTick;
	private final long endTick;
	private final CloseReason closeReason;
	private final Map<Integer, Long> gathered;
	private final long xp;
	public int index() { return index; }
	public long startTick() { return startTick; }
	public long endTick() { return endTick; }
	public CloseReason closeReason() { return closeReason; }
	public Map<Integer, Long> gathered() { return gathered; }
	public long xp() { return xp; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Summary)) return false;
		Summary o = (Summary) other;
		return index == o.index && startTick == o.startTick && endTick == o.endTick && java.util.Objects.equals(closeReason, o.closeReason) && java.util.Objects.equals(gathered, o.gathered) && xp == o.xp;
	}
	@Override public int hashCode() { return java.util.Objects.hash(index, startTick, endTick, closeReason, gathered, xp); }
	@Override public String toString() { return "Summary[" + "index=" + index + ", " + "startTick=" + startTick + ", " + "endTick=" + endTick + ", " + "closeReason=" + closeReason + ", " + "gathered=" + gathered + ", " + "xp=" + xp + "]"; }

        public Summary(int index, long startTick, long endTick, CloseReason closeReason, Map<Integer, Long> gathered, long xp) { gathered = Map.copyOf(gathered);
		this.index = index;
		this.startTick = startTick;
		this.endTick = endTick;
		this.closeReason = closeReason;
		this.gathered = gathered;
		this.xp = xp;
	}
        public boolean open() { return closeReason == CloseReason.OPEN; }
    }

    final int index;
    final long startTick;
    long endTick = -1;
    CloseReason closeReason = CloseReason.OPEN;
    final Map<Integer, Long> gathered = new LinkedHashMap<>();
    long xp;

    Trip(int index, long startTick) { this.index = index; this.startTick = startTick; }
    boolean open() { return closeReason == CloseReason.OPEN; }
    void close(CloseReason reason, long tick) {
        if (!open()) return;
        closeReason = reason;
        endTick = Math.max(startTick, tick);
    }
    Summary summary() { return new Summary(index, startTick, endTick, closeReason, gathered, xp); }
}
