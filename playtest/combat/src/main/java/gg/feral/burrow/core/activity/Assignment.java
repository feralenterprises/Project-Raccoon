package gg.feral.burrow.core.activity;

/**
 * CA-BUILD-01: a long-term task the game itself counts (for example a Slayer assignment). It outlives sessions and
 * trips: banking, idling, switching activity or ending a session never changes it. Only a new report from the
 * game, or an account change, does.
 */
public final class Assignment {
	private final String adapterId;
	private final String key;
	private final String label;
	private final State state;
	private final Fact remaining;
	private final Fact original;
	private final long firstSeenTick;
	private final long updatedTick;
	public Assignment(String adapterId, String key, String label, State state, Fact remaining, Fact original, long firstSeenTick, long updatedTick) {
		this.adapterId = adapterId;
		this.key = key;
		this.label = label;
		this.state = state;
		this.remaining = remaining;
		this.original = original;
		this.firstSeenTick = firstSeenTick;
		this.updatedTick = updatedTick;
	}
	public String adapterId() { return adapterId; }
	public String key() { return key; }
	public String label() { return label; }
	public State state() { return state; }
	public Fact remaining() { return remaining; }
	public Fact original() { return original; }
	public long firstSeenTick() { return firstSeenTick; }
	public long updatedTick() { return updatedTick; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Assignment)) return false;
		Assignment o = (Assignment) other;
		return java.util.Objects.equals(adapterId, o.adapterId) && java.util.Objects.equals(key, o.key) && java.util.Objects.equals(label, o.label) && java.util.Objects.equals(state, o.state) && java.util.Objects.equals(remaining, o.remaining) && java.util.Objects.equals(original, o.original) && firstSeenTick == o.firstSeenTick && updatedTick == o.updatedTick;
	}
	@Override public int hashCode() { return java.util.Objects.hash(adapterId, key, label, state, remaining, original, firstSeenTick, updatedTick); }
	@Override public String toString() { return "Assignment[" + "adapterId=" + adapterId + ", " + "key=" + key + ", " + "label=" + label + ", " + "state=" + state + ", " + "remaining=" + remaining + ", " + "original=" + original + ", " + "firstSeenTick=" + firstSeenTick + ", " + "updatedTick=" + updatedTick + "]"; }

    public enum State { OPEN, COMPLETED }
}
