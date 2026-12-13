package gg.feral.burrow.core.activity;

import gg.feral.burrow.core.activity.ActivityAdapter.SignalKind;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * CA-BUILD-01: one continuous stretch of one activity for one login. Survives bank trips, idle gaps and a
 * temporary switch to another activity; ends by expiry, replacement, dismissal or logout. Mutated only by
 * {@link ActivityEngine}; read through {@link CurrentActivitySnapshot}.
 */
public final class ActivitySession {
    public enum State { INACTIVE, PREPARING, ACTIVE, SUSPENDED, PAUSED, ENDED }
    /** Why a session is SUSPENDED. SWITCHED = parked while another activity is in front. */
    public enum SuspendReason { NONE, BANKING, IDLE, TRAVEL, SWITCHED }
    public enum EndReason { NONE, COMPLETED, EXPIRED, REPLACED, INTERRUPTED, DISMISSED }
    /** CANDIDATE: seen, below the confirmation threshold. CONFIRMED: threshold met on independent signals. */
    public enum Detection { CANDIDATE, CONFIRMED }

    static final class SkillXp { long gained; int drops; long currentXp = -1; int level = -1; }

    final String id;
    final ActivityAdapter adapter;
    final long startTick;
    State state = State.PREPARING;
    State stateBeforePause = State.PREPARING;
    SuspendReason suspend = SuspendReason.NONE;
    EndReason end = EndReason.NONE;
    Detection detection = Detection.CANDIDATE;
    long endTick = -1;
    long lastSignalTick;
    int latestGatheredItem;
    /** Tick of the last chat line or verified gain. XP is attributed only close to one of these. */
    long lastActionTick;
    private long lastChatTick = -1;
    long suspendTick = -1;
    /** Start of the open working segment, or -1 when the clock is stopped. */
    long segmentStart;
    long activeTicks;
    long bankingTicks;
    /** True once the verified XP feed was unavailable while this session was being tracked. */
    boolean xpGap;
    final Map<String, SkillXp> xp = new LinkedHashMap<>();
    /** XP in skills this activity does not train. */
    final Map<String, Long> otherXp = new TreeMap<>();
    /** XP in this activity's own skill that arrived with no activity signal (lamp, unknown source). Never counted. */
    final Map<String, Long> unattributedXp = new TreeMap<>();
    final Map<Integer, Long> gathered = new LinkedHashMap<>();
    /** Named events the game reported (COUNT resolutions), keyed like items. Never part of the gathered total. */
    final Map<Integer, Long> counters = new LinkedHashMap<>();
    long gainedTotal;
    /** Rares seen this session (item id to count), counted once each. */
    final Map<Integer, Long> rares = new LinkedHashMap<>();
    /** NPC loot this session (item id to quantity), only for activities that accept loot. */
    final Map<Integer, Long> loot = new LinkedHashMap<>();
    final Map<Integer, String> lootNames = new java.util.HashMap<>();
    /**
     * Timestamped log for this login, newest last. The sidebar condenses repeated bank and idle lines;
     * this list keeps each one until the cap, so a long cooking session does not drop its start or early trips.
     */
    static final class Event {
	private final long tick;
	private final String text;
	public Event(long tick, String text) {
		this.tick = tick;
		this.text = text;
	}
	public long tick() { return tick; }
	public String text() { return text; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Event)) return false;
		Event o = (Event) other;
		return tick == o.tick && java.util.Objects.equals(text, o.text);
	}
	@Override public int hashCode() { return java.util.Objects.hash(tick, text); }
	@Override public String toString() { return "Event[" + "tick=" + tick + ", " + "text=" + text + "]"; }
}
    final ArrayDeque<Event> events = new ArrayDeque<>();
    boolean goalAnnounced;
    void log(long tick, String text) {
        events.addLast(new Event(tick, text));
        while (events.size() > 200) events.pollFirst();
    }
    /** Player-set target for one of this session's counts (metric key), or null. Ends with the session. */
    String goalKey;
    long goalTarget;
    long unverifiedRises;
    long hiddenGains;
    long dropped;
    long unexplainedFalls;
    final List<Trip> trips = new ArrayList<>();
    final ArrayDeque<Long> actionTicks = new ArrayDeque<>();
    final EnumSet<SignalKind> kinds = EnumSet.noneOf(SignalKind.class);
    int chatActions;

    ActivitySession(String id, ActivityAdapter adapter, long tick) {
        this.id = id;
        this.adapter = adapter;
        this.startTick = tick;
        this.lastSignalTick = tick;
        this.lastActionTick = tick;
        this.segmentStart = tick;
        trips.add(new Trip(1, tick));
    }

    public String id() { return id; }
    public String adapterId() { return adapter.id(); }
    public State state() { return state; }

    void openSegment(long tick) { if (segmentStart < 0) segmentStart = tick; }
    void closeSegment(long tick) {
        if (segmentStart < 0) return;
        activeTicks += Math.max(0, tick - segmentStart);
        segmentStart = -1;
    }
    long activeTicksAt(long tick) { return activeTicks + (segmentStart < 0 ? 0 : Math.max(0, tick - segmentStart)); }

    Trip currentTrip() { return trips.get(trips.size() - 1); }
    void openTrip(long tick) { if (!currentTrip().open()) trips.add(new Trip(trips.size() + 1, tick)); }
    void closeTrip(Trip.CloseReason reason, long tick) { currentTrip().close(reason, tick); }

    /** Record one action tick and prune ticks that fell out of the confirmation window. */
    void noteAction(long tick, java.util.Set<SignalKind> seen, int windowTicks) {
        while (!actionTicks.isEmpty() && tick - actionTicks.peekFirst() > windowTicks) actionTicks.pollFirst();
        if (actionTicks.isEmpty() || tick > actionTicks.peekLast()) actionTicks.addLast(tick);
        if (seen.contains(SignalKind.CHAT) && tick > lastChatTick) { chatActions++; lastChatTick = tick; }
        kinds.addAll(seen);
        lastSignalTick = Math.max(lastSignalTick, tick);
        lastActionTick = Math.max(lastActionTick, tick);
    }

    void addXp(String skill, long delta, long currentXp, long tick) {
        SkillXp acc = xp.computeIfAbsent(skill, k -> new SkillXp());
        acc.gained = Math.addExact(acc.gained, delta);
        acc.drops++;
        if (currentXp >= 0) {
            acc.currentXp = currentXp;
            int level = gg.feral.burrow.core.VerifiedCounters.levelForXp(currentXp);
            if (acc.level > 0 && level > acc.level) log(tick, skill + " level " + level);
            acc.level = level;
        }
        kinds.add(SignalKind.XP);
        Trip trip = currentTrip();
        if (trip.open()) trip.xp = Math.addExact(trip.xp, delta);
    }
}
