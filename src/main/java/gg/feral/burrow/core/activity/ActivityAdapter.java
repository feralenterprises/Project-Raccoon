package gg.feral.burrow.core.activity;

import java.util.List;
import java.util.Set;

/**
 * CA-BUILD-01: what one activity looks like in plain observations. Adapters recognise signals and resolve
 * resource changes; the {@link ActivityEngine} owns lifecycle, time, XP attribution and account scope.
 */
public interface ActivityAdapter {
    /** Stable id, for example {@code "woodcutting"}. */
    String id();
    String displayName();
    /** Item id the UI may use as an icon; 0 when none. */
    int iconItemId();
    /** Skills whose accepted XP belongs to this activity while it is active. */
    Set<String> attributableSkills();
    /**
     * Rare items for this activity (item id to name), shown with their count even when zero. Counted when one
     * appears in the inventory outside a bank, or in loot this activity accepts. Item ids let the UI draw the
     * game's own sprite.
     */
    default java.util.Map<Integer, String> rares() { return java.util.Map.of(); }
    /** This activity's skilling pet, counted from the game's pet message only (never from an inventory change). */
    default int petItemId() { return 0; }
    /** True if NPC loot belongs to this activity (Slayer). */
    default boolean acceptsLoot() { return false; }
    /** True if one more of counter {@code key} is worth a timeline entry (a round won, a contract done). */
    default boolean logs(int key) { return false; }
    /** False for activities that count events instead of gathering items: no gathered-total row is shown. */
    default boolean gathers() { return true; }
    /** Rate wording for an activity whose rates are not about bank trips; null keeps the policy's wording. */
    default String rateBasis() { return null; }
    default String rateBasisLabel() { return null; }
    /** Short plural for what is gathered, for example {@code "Logs"}. */
    String unitLabel();
    /** Display name for a gathered item id, or null when this adapter does not gather it. */
    String itemLabel(int itemId);
    /** A fresh tracker for one login. The engine keeps exactly one per adapter per bound scope. */
    Tracker newTracker();

    /**
     * Kinds of evidence that an activity is happening. CHAT is reported by the tracker at once. ITEM is never
     * reported by a tracker: the engine raises it when a {@link ResolutionType#GAIN} is concluded, so an
     * unverified pickup can never start or resume anything. XP only corroborates. KEEPALIVE only keeps an
     * active session awake. KILL is the game's own count line for one encounter (ACT-BOSS-01): decisive on its own.
     */
    enum SignalKind { CHAT, ITEM, XP, KEEPALIVE, PRESENCE, KILL }

    /** What a finished pairing window concluded about carried items. */
    enum ResolutionType {
        /** A rise in a gathered item corroborated by a second witness. Counted. */
        GAIN,
        /** An activity-specific reward backed by a separate item observation. */
        LOOT,
        /** A rise with no second witness (pickup, unknown source). Not counted. */
        UNVERIFIED_RISE,
        /** The game announced a gain but no item appeared (container, full inventory, burned). Not counted. */
        HIDDEN_GAIN,
        /** A fall that followed a Drop or Destroy action. */
        DROPPED,
        /** A fall with no explanation while no bank was open. */
        UNEXPLAINED_FALL,
        /**
         * One more of a named event the game itself reported (a cooked fish, a lap, a kill). {@code itemId} is the
         * counter key; {@link ActivityAdapter#itemLabel(int)} names it. Not part of the gathered total.
         */
        COUNT
    }

    static final class Resolution {
	private final ResolutionType type;
	private final int itemId;
	private final long quantity;
	private final long tick;
	public Resolution(ResolutionType type, int itemId, long quantity, long tick) {
		this.type = type;
		this.itemId = itemId;
		this.quantity = quantity;
		this.tick = tick;
	}
	public ResolutionType type() { return type; }
	public int itemId() { return itemId; }
	public long quantity() { return quantity; }
	public long tick() { return tick; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Resolution)) return false;
		Resolution o = (Resolution) other;
		return java.util.Objects.equals(type, o.type) && itemId == o.itemId && quantity == o.quantity && tick == o.tick;
	}
	@Override public int hashCode() { return java.util.Objects.hash(type, itemId, quantity, tick); }
	@Override public String toString() { return "Resolution[" + "type=" + type + ", " + "itemId=" + itemId + ", " + "quantity=" + quantity + ", " + "tick=" + tick + "]"; }
}

    static final class Result {
	private final Set<SignalKind> signals;
	private final List<Resolution> resolutions;
	private final Observation.XpGain matchedXp;
	public Set<SignalKind> signals() { return signals; }
	public List<Resolution> resolutions() { return resolutions; }
	public Observation.XpGain matchedXp() { return matchedXp; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Result)) return false;
		Result o = (Result) other;
		return java.util.Objects.equals(signals, o.signals) && java.util.Objects.equals(resolutions, o.resolutions) && java.util.Objects.equals(matchedXp, o.matchedXp);
	}
	@Override public int hashCode() { return java.util.Objects.hash(signals, resolutions, matchedXp); }
	@Override public String toString() { return "Result[" + "signals=" + signals + ", " + "resolutions=" + resolutions + ", " + "matchedXp=" + matchedXp + "]"; }

        public Result(Set<SignalKind> signals, List<Resolution> resolutions) {
            this(signals, resolutions, null);
        }
        public static final Result NONE = new Result(Set.of(), List.of());
        public Result(Set<SignalKind> signals, List<Resolution> resolutions, Observation.XpGain matchedXp) { signals = Set.copyOf(signals); resolutions = List.copyOf(resolutions);
		this.signals = signals;
		this.resolutions = resolutions;
		this.matchedXp = matchedXp;
	}
    }

    /** Per-login observation state for one adapter. Not thread-safe; the engine serialises access. */
    interface Tracker {
        /**
         * @param transfer true while a bank or deposit interface is (or was this tick) open: carried-item changes
         *                 are transfers and only move the baseline
         */
        Result observe(Observation observation, boolean transfer);
        /** Conclude any pairing window still open (bank opened, pause, end). */
        List<Resolution> flush();
        /** Forget the carried-item baseline; the next inventory snapshot is a baseline, never a change. */
        void rebaseline();
        /** Break pending activity-specific evidence across a hop, a disconnect, or an explicit pause. */
        default void interrupt() { }
        /**
         * True while the player is in this activity's place. Then accepted XP in its skills counts as an activity
         * signal (it starts and corroborates the session). Place-free activities return false.
         */
        default boolean present() { return false; }
        /**
         * True while a specific, already-observed action of this activity is still legitimately in progress at
         * {@code tick} (for example a long auto-completing obstacle whose XP has not landed yet). The engine then
         * defers its idle check; the claim must be bounded and evidence-backed. Default: never.
         */
        default boolean traversing(long tick) { return false; }
        /** An immutable, activity-specific projection of this login's evidence at {@code tick}; null when none. */
        default Object detail(long tick) { return null; }
        /** Live values the game reports for this activity right now (label to value), shown as observed rows. */
        default java.util.Map<String, Long> readings() { return java.util.Map.of(); }
    }
}
