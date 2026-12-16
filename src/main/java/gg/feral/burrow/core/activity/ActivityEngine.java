package gg.feral.burrow.core.activity;

import gg.feral.burrow.core.VerifiedCounters;
import gg.feral.burrow.core.activity.ActivityAdapter.Resolution;
import gg.feral.burrow.core.activity.ActivityAdapter.Result;
import gg.feral.burrow.core.activity.ActivityAdapter.SignalKind;
import gg.feral.burrow.core.activity.ActivityAdapter.Tracker;
import gg.feral.burrow.core.activity.ActivitySession.Detection;
import gg.feral.burrow.core.activity.ActivitySession.EndReason;
import gg.feral.burrow.core.activity.ActivitySession.State;
import gg.feral.burrow.core.activity.ActivitySession.SuspendReason;
import gg.feral.burrow.core.activity.CurrentActivitySnapshot.Metric;
import gg.feral.burrow.core.activity.CurrentActivitySnapshot.SkillXp;
import gg.feral.burrow.core.activity.CurrentActivitySnapshot.XpSection;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * CA-BUILD-01: the Current Activity engine. Pure Java: no RuneLite types, no event-bus subscriber, no client reads,
 * no persistence. The host forwards plain {@link Observation}s; the engine decides what the player is doing and
 * what was verifiably gained.
 *
 * <p>Three things are tracked with three separate lifecycles and must not be merged:
 * <ul>
 *   <li>an {@link ActivitySession}: one continuous stretch of one activity (survives bank trips and idle gaps);</li>
 *   <li>a {@link Trip}: one outing inside a session, closed by a bank visit;</li>
 *   <li>an {@link Assignment}: a long-term task the game counts, independent of sessions and trips.</li>
 * </ul>
 *
 * <p>Account isolation: every call names the host's scope object and is compared by reference, exactly like
 * {@code RuneLiteXpObservationAdapter}. A retired scope can never be bound again and nothing survives
 * {@link #clear(Object)}.
 *
 * <p>XP: the engine never reads or derives XP. It only attributes gains the host's existing verified pipeline has
 * already accepted, delivered as {@link Observation.XpGain}. An accepted gain proves the XP, not its source: it is
 * added to an activity only when that activity's chat line or a verified item gain sits within the pairing
 * window of it. XP with no such signal (an XP lamp, a source the engine cannot see) is reported apart as
 * unattributed. While the feed is unavailable XP is reported as unavailable, never as zero.
 *
 * <p>Thread-safe (all public methods synchronized). Not verified in a live RuneLite client.
 */
public final class ActivityEngine {
    private static final int SEEN_ID_CAP = 4096;

    private static final class Parked {
	private final long tick;
	private final String adapterId;
	private final String skill;
	private final long delta;
	private final long currentXp;
	public Parked(long tick, String adapterId, String skill, long delta, long currentXp) {
		this.tick = tick;
		this.adapterId = adapterId;
		this.skill = skill;
		this.delta = delta;
		this.currentXp = currentXp;
	}
	public long tick() { return tick; }
	public String adapterId() { return adapterId; }
	public String skill() { return skill; }
	public long delta() { return delta; }
	public long currentXp() { return currentXp; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Parked)) return false;
		Parked o = (Parked) other;
		return tick == o.tick && java.util.Objects.equals(adapterId, o.adapterId) && java.util.Objects.equals(skill, o.skill) && delta == o.delta && currentXp == o.currentXp;
	}
	@Override public int hashCode() { return java.util.Objects.hash(tick, adapterId, skill, delta, currentXp); }
	@Override public String toString() { return "Parked[" + "tick=" + tick + ", " + "adapterId=" + adapterId + ", " + "skill=" + skill + ", " + "delta=" + delta + ", " + "currentXp=" + currentXp + "]"; }
}

    private final List<ActivityAdapter> adapters;
    private final EnginePolicy policy;
    private final Set<Object> retired = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Map<String, Tracker> trackers = new LinkedHashMap<>();
    private final Map<String, ActivitySession> candidates = new LinkedHashMap<>();
    private final Map<String, Long> blocked = new LinkedHashMap<>();
    private final Map<String, Assignment> assignments = new LinkedHashMap<>();
    private final List<Parked> parked = new ArrayList<>();
    private final LinkedHashSet<String> seenIds = new LinkedHashSet<>();
    private final ArrayDeque<CurrentActivitySnapshot> history = new ArrayDeque<>();

    private Object scope;
    private long lastTick;
    private long sessionCounter;
    private boolean loginPaused, manualPaused;
    private long pauseTick;
    private boolean bankOpen;
    private long bankCloseTick = -1;
    private boolean xpFeed;
    private String xpFeedReason = "Signed out";
    /** True until the host has sent the carried inventory after login or after a pause. */
    private boolean awaitingInventory;
    private int[] position, signalPosition;
    /** The activity in front. */
    private ActivitySession foreground;
    /** At most one earlier activity that can still be resumed. */
    private ActivitySession slot;
    private CurrentActivitySnapshot lastEnded;
    /** Item price for estimates (GP each), or a negative number when unknown. Never treated as observed. */
    private java.util.function.IntToLongFunction prices = id -> -1;
    /** Carried counts of every adapter's rare items, so a rise can be told from what was already carried. */
    private Map<Integer, Integer> rareBaseline;
    private static final List<String> PET_MESSAGES = List.of("You have a funny feeling like you're being followed",
        "You feel something weird sneaking into your backpack", "You have a funny feeling like you would have been followed");
    /** A loot line at or above this estimated value is listed as notable. */
    private static final long NOTABLE_GP = 100_000;

    public ActivityEngine(List<ActivityAdapter> adapters) { this(adapters, EnginePolicy.defaults()); }

    public ActivityEngine(List<ActivityAdapter> adapters, EnginePolicy policy) {
        this.adapters = List.copyOf(adapters);
        this.policy = Objects.requireNonNull(policy, "policy");
        Set<String> ids = new LinkedHashSet<>();
        for (ActivityAdapter adapter : this.adapters)
            if (!ids.add(adapter.id())) throw new IllegalArgumentException("duplicate adapter id " + adapter.id());
    }

    /** Price source for estimates (the host passes RuneLite's item prices). Unknown prices are negative. */
    public synchronized void setPrices(java.util.function.IntToLongFunction lookup) {
        prices = lookup == null ? id -> -1 : lookup;
    }

    // ---- scope ----

    /**
     * Start tracking for a confirmed login. Same-object re-entry is a no-op. A different object first clears the
     * previous login. A retired object is refused. The XP feed starts unavailable until the host says otherwise.
     */
    public synchronized boolean bind(Object newScope, long tick) {
        Objects.requireNonNull(newScope, "scope");
        if (retired.contains(newScope)) return false;
        if (scope == newScope) return true;
        if (scope != null) clear(scope);
        scope = newScope;
        lastTick = tick;
        xpFeed = false;
        xpFeedReason = "XP feed not ready";
        awaitingInventory = true;
        for (ActivityAdapter adapter : adapters) trackers.put(adapter.id(), adapter.newTracker());
        return true;
    }

    /**
     * Confirmed logout or account change. Returns the final snapshots of this login (front session ended as
     * INTERRUPTED first, then earlier ended sessions) so the host may file them under that account; the engine
     * keeps none of it. Empty when {@code oldScope} is not the bound scope.
     */
    public synchronized List<CurrentActivitySnapshot> clear(Object oldScope) {
        if (!owns(oldScope)) return List.of();
        long tick = lastTick;
        flushAll();
        if (foreground != null) {
            if (foreground.state == State.PAUSED) foreground.state = foreground.stateBeforePause;
            end(foreground, EndReason.INTERRUPTED, tick);
        }
        if (slot != null) end(slot, EndReason.INTERRUPTED, tick);
        List<CurrentActivitySnapshot> out = List.copyOf(history);
        retired.add(scope);
        scope = null;
        trackers.clear(); bossKills.clear(); candidates.clear(); blocked.clear(); assignments.clear(); parked.clear(); rareBaseline = null;
        seenIds.clear(); history.clear();
        foreground = null; slot = null; lastEnded = null;
        loginPaused = false; manualPaused = false; bankOpen = false; bankCloseTick = -1;
        xpFeed = false; xpFeedReason = "Signed out";
        position = null; signalPosition = null;
        return out;
    }

    private boolean owns(Object candidate) { return scope != null && candidate == scope; }

    // ---- pause ----

    /** A hop or disconnect cancels evidence even if a loading pause already began. */
    public synchronized boolean pause(Object s, long tick) {
        if (!owns(s)) return false;
        interruptCourse();
        return pauseForLoading(s, tick);
    }

    /** A same-world scene load pauses the clock while preserving course evidence. */
    public synchronized boolean pauseForLoading(Object s, long tick) {
        if (!owns(s) || loginPaused) return false;
        if (!manualPaused) enterPause(advance(tick), true);
        loginPaused = true;
        return true;
    }

    private void interruptCourse() {
        Tracker course = trackers.get(RaeunAdapter.ID);
        if (course != null) course.interrupt();
        candidates.remove(RaeunAdapter.ID);
    }

    public synchronized boolean resume(Object s, long tick) {
        if (!owns(s) || !loginPaused) return false;
        loginPaused = false;
        long now = advance(tick);
        if (!manualPaused) leavePause(now);
        // A bank interface cannot survive a hop or reconnect.
        if (bankOpen) { bankOpen = false; bankCloseTick = now; }
        return true;
    }

    /** Player-requested pause. XP gained meanwhile is reported apart, never added to the activity. */
    public synchronized boolean manualPause(Object s, long tick) {
        if (!owns(s) || manualPaused) return false;
        interruptCourse();
        if (!loginPaused) enterPause(advance(tick), false);
        manualPaused = true;
        return true;
    }

    public synchronized boolean manualResume(Object s, long tick) {
        if (!owns(s) || !manualPaused) return false;
        manualPaused = false;
        if (!loginPaused) leavePause(advance(tick));
        return true;
    }

    private long advance(long tick) {
        lastTick = Math.max(lastTick, tick);
        return lastTick;
    }

    private void enterPause(long tick, boolean preserveCourse) {
        pauseTick = tick;
        flushAll();
        candidates.entrySet().removeIf(entry -> !preserveCourse || !RaeunAdapter.ID.equals(entry.getKey()));
        ActivitySession course = candidates.get(RaeunAdapter.ID);
        if (course != null) course.closeSegment(tick);
        for (Parked p : parked) stray(p.skill(), p.delta());
        parked.clear();
        if (foreground != null) {
            foreground.stateBeforePause = foreground.state;
            foreground.closeSegment(tick);
            foreground.state = State.PAUSED;
        }
    }

    private void leavePause(long tick) {
        long gap = Math.max(0, tick - pauseTick);
        shift(foreground, gap);
        shift(slot, gap);
        ActivitySession course = candidates.get(RaeunAdapter.ID);
        if (course != null) {
            course.lastSignalTick += gap;
            course.lastActionTick += gap;
            if (gap > 0) {
                int count = course.actionTicks.size();
                for (int i = 0; i < count; i++) course.actionTicks.addLast(course.actionTicks.removeFirst() + gap);
            }
            course.openSegment(tick);
        }
        if (bankCloseTick >= 0) bankCloseTick += gap;
        blocked.replaceAll((id, at) -> at + gap);
        if (foreground != null) {
            foreground.state = foreground.stateBeforePause;
            if (foreground.state == State.ACTIVE) foreground.openSegment(tick);
        }
        // Carried items may have changed unseen: the next inventory snapshot is a baseline, not a change.
        for (Tracker tracker : trackers.values()) tracker.rebaseline();
        rareBaseline = null;
        awaitingInventory = true;
    }

    private static void shift(ActivitySession s, long gap) {
        if (s == null) return;
        s.lastSignalTick += gap;
        s.lastActionTick += gap;
        if (s.suspendTick >= 0) s.suspendTick += gap;
        s.actionTicks.clear();
    }

    // ---- observations ----

    /**
     * Feed one observation. Returns false when it is refused: wrong or retired scope, login paused, an older tick
     * than the last accepted one, or a repeated event id.
     */
    public synchronized boolean observe(Object s, Observation o) {
        if (o == null || !owns(s) || loginPaused || o.tick() < lastTick) return false;
        String eventId = eventId(o);
        if (eventId != null) {
            if (!seenIds.add(eventId)) return false;
            if (seenIds.size() > SEEN_ID_CAP) { Iterator<String> it = seenIds.iterator(); it.next(); it.remove(); }
        }
        long tick = o.tick();
        lastTick = tick;
        if (o instanceof Observation.XpFeed) {
            xpFeed = ((Observation.XpFeed) o).available();
            xpFeedReason = ((Observation.XpFeed) o).available() ? "" : ((Observation.XpFeed) o).reason() == null || ((Observation.XpFeed) o).reason().isBlank()
                ? "XP feed unavailable" : ((Observation.XpFeed) o).reason();
            return true;
        }
        if (o instanceof Observation.AssignmentProgress) { assignment(((Observation.AssignmentProgress) o)); return true; }
        if (o instanceof Observation.Position) position = new int[] {((Observation.Position) o).x(), ((Observation.Position) o).y(), ((Observation.Position) o).plane()};
        if (o instanceof Observation.Bank) bank(((Observation.Bank) o).open(), tick);
        if (manualPaused) {
            if (o instanceof Observation.XpGain) stray(((Observation.XpGain) o).skill(), ((Observation.XpGain) o).delta());
            return true;
        }
        boolean transfer = bankOpen || bankCloseTick == tick;
        if (o instanceof Observation.Inventory) { awaitingInventory = false; rares(((Observation.Inventory) o), transfer); }
        if (o instanceof Observation.Chat) pet(((Observation.Chat) o));
        // A production tracker claims the exact XP event paired to its conversion.
        // Give an observed competing activity such as Nightmare Zone or Wintertodt its own XP.
        boolean productionSkill = o instanceof Observation.XpGain && adapters.stream()
            .anyMatch(adapter -> adapter instanceof ProductionAdapter && adapter.attributableSkills().contains(((Observation.XpGain) o).skill()));
        boolean conversionXp = productionSkill && o instanceof Observation.XpGain && adapters.stream().noneMatch(
            adapter -> !(adapter instanceof ProductionAdapter) && adapter.attributableSkills().contains(((Observation.XpGain) o).skill())
                && (trackers.get(adapter.id()).present() || recentlyActive(adapter, tick)));
        boolean raeunClaimed = false;
        for (ActivityAdapter adapter : adapters) {
            if (adapter instanceof RaeunAdapter && blocked.containsKey(adapter.id())) continue;
            if (adapter instanceof ProductionAdapter && o instanceof Observation.XpGain && !conversionXp) continue;
            Result result = trackers.get(adapter.id()).observe(o, transfer);
            // Exact course interaction plus the accepted XP is a paired activity signal, not simulated chat.
            if (adapter instanceof RaeunAdapter && result.matchedXp() != null) {
                raeunClaimed = true;
                action(adapter, result.signals(), tick);
            } else signals(adapter, result.signals(), tick);
            if (result.matchedXp() != null && blocked.containsKey(adapter.id())) continue;
            resolved(adapter, result.resolutions());
            if (result.matchedXp() != null) {
                ActivitySession session = sessionFor(adapter);
                Observation.XpGain gain = result.matchedXp();
                if (session != null) session.addXp(gain.skill(), gain.delta(), gain.currentXp(), gain.tick());
            }
        }
        // After the trackers: a boss trip a loot-only kill just started keeps that kill's own loot (ACT-BOSS-01).
        if (o instanceof Observation.Loot) loot(((Observation.Loot) o));
        if (o instanceof Observation.XpGain) {
            // Presence: accepted XP in the skill of an activity whose place the player is in is that activity's
            // signal. XP proves the XP; being in the place is the second witness.
            for (ActivityAdapter adapter : adapters)
                if (!(adapter instanceof RaeunAdapter) && !raeunClaimed && adapter.attributableSkills().contains(((Observation.XpGain) o).skill()) && trackers.get(adapter.id()).present())
                    action(adapter, Set.of(SignalKind.XP, SignalKind.PRESENCE), tick);
            if (!raeunClaimed && (!productionSkill || !conversionXp || transfer)) attribute(((Observation.XpGain) o));
        }
        housekeeping(tick);
        return true;
    }

    /** A rare item that appears outside a bank belongs to the activity in front. Pets count only by message. */
    private void rares(Observation.Inventory inventory, boolean transfer) {
        Map<Integer, Integer> now = new LinkedHashMap<>();
        for (ActivityAdapter a : adapters)
            for (Integer id : a.rares().keySet()) now.put(id, inventory.counts().getOrDefault(id, 0));
        Map<Integer, Integer> before = rareBaseline;
        rareBaseline = now;
        if (before == null || transfer || foreground == null || foreground.state == State.PAUSED
                || foreground.state == State.ENDED) return;
        ActivitySession s = foreground;
        // Loot activities (Slayer) count rares from the drop itself; picking the drop up must not count it again.
        if (s.adapter.acceptsLoot()) return;
        for (Map.Entry<Integer, String> rare : s.adapter.rares().entrySet()) {
            int id = rare.getKey();
            if (id == s.adapter.petItemId()) continue;
            int rise = now.getOrDefault(id, 0) - before.getOrDefault(id, 0);
            if (rise > 0) { s.rares.merge(id, (long) rise, Math::addExact); s.log(lastTick, "Rare: " + rare.getValue()); }
        }
    }

    private void pet(Observation.Chat chat) {
        if (foreground == null || foreground.adapter.petItemId() == 0) return;
        String text = chat.text().replaceAll("<[^>]*>", "").trim();
        for (String message : PET_MESSAGES)
            if (text.startsWith(message)) {
                int pet = foreground.adapter.petItemId();
                foreground.rares.merge(pet, 1L, Math::addExact);
                String name = foreground.adapter.rares().getOrDefault(pet, "Pet");
                foreground.log(chat.tick(), text.contains("would have been") ? "Pet (duplicate): " + name : "Pet: " + name);
                return;
            }
    }

    private final Map<String, Long> bossKills = new LinkedHashMap<>();

    public Map<String, Long> bossKills(Object scope) {
        return owns(scope) ? Map.copyOf(bossKills) : Map.of();
    }

    private void loot(Observation.Loot loot) {
        ActivitySession s = foreground;
        if (s == null || !s.adapter.acceptsLoot() || s.state == State.PAUSED || s.state == State.ENDED) return;
        if (s.adapter instanceof BossAdapter && !((BossAdapter) s.adapter).matches(loot.source())) return;
        for (Map.Entry<Integer, Integer> line : loot.items().entrySet()) {
            int id = line.getKey();
            long quantity = Math.max(0, line.getValue());
            lootLine(s, id, quantity, loot.names().get(id), loot.tick());
        }
    }

    private void lootLine(ActivitySession s, int id, long quantity, String itemName, long tick) {
        if (id <= 0 || quantity <= 0) return;
        s.loot.merge(id, quantity, Math::addExact);
        if (itemName != null) s.lootNames.put(id, itemName);
        String rare = s.adapter.rares().get(id);
        if (rare != null) {
            s.rares.merge(id, quantity, Math::addExact);
            s.log(tick, "Rare: " + rare);
        } else {
            long price = prices.applyAsLong(id);
            if (price > 0 && price * quantity >= NOTABLE_GP)
                s.log(tick, "Drop: " + (itemName == null ? "item " + id : itemName) + (quantity > 1 ? " x" + quantity : ""));
        }
    }

    private static String eventId(Observation o) {
        if (o instanceof Observation.XpGain) return "xp:" + ((Observation.XpGain) o).eventId();
        if (o instanceof Observation.Chat && ((Observation.Chat) o).eventId() != null) return "chat:" + ((Observation.Chat) o).eventId();
        if (o instanceof Observation.RaeunLapReceipt && ((Observation.RaeunLapReceipt)o).eventId() != null)
            return "raeun-lap:" + ((Observation.RaeunLapReceipt)o).eventId();
        return null;
    }

    private void bank(boolean open, long tick) {
        if (open == bankOpen) return;
        bankOpen = open;
        if (!open) {
            bankCloseTick = tick;
            awaitingInventory = true;
            return;
        }
        flushAll();
        if (manualPaused || foreground == null) return;
        if (foreground.state == State.ACTIVE) {
            foreground.log(tick, "Banking (trip " + foreground.currentTrip().index + " done)");
            foreground.closeSegment(tick);
            foreground.closeTrip(Trip.CloseReason.BANKED, tick);
            foreground.state = State.SUSPENDED;
            foreground.suspend = SuspendReason.BANKING;
            foreground.suspendTick = tick;
        } else if (foreground.state == State.SUSPENDED
                && (foreground.suspend == SuspendReason.IDLE || foreground.suspend == SuspendReason.TRAVEL)) {
            foreground.closeTrip(Trip.CloseReason.BANKED, tick);
            foreground.suspend = SuspendReason.BANKING;
            foreground.suspendTick = tick;
        }
    }

    private void flushAll() {
        for (ActivityAdapter adapter : adapters) {
            Tracker tracker = trackers.get(adapter.id());
            if (tracker != null) resolved(adapter, tracker.flush());
        }
    }

    private ActivitySession sessionFor(ActivityAdapter adapter) {
        if (foreground != null && foreground.adapter == adapter) return foreground;
        ActivitySession candidate = candidates.get(adapter.id());
        if (candidate != null) return candidate;
        return slot != null && slot.adapter == adapter ? slot : null;
    }

    /** A concluded pairing window. A verified GAIN is the ITEM signal, dated to the tick it happened. */
    private void resolved(ActivityAdapter adapter, List<Resolution> resolutions) {
        if (resolutions.isEmpty()) return;
        for (Resolution r : resolutions)
            if (r.type() == ActivityAdapter.ResolutionType.GAIN) action(adapter, Set.of(SignalKind.ITEM), r.tick());
        apply(adapter, resolutions);
    }

    private void apply(ActivityAdapter adapter, List<Resolution> resolutions) {
        if (resolutions.isEmpty()) return;
        ActivitySession s = sessionFor(adapter);
        if (s == null) return;
        for (Resolution r : resolutions) {
            if (r.tick() < s.startTick || r.quantity() <= 0) continue;
            switch (r.type()) {
case GAIN: {
                    s.gathered.merge(r.itemId(), r.quantity(), Math::addExact);
                    s.latestGatheredItem = r.itemId();
                    if (FishingAdapter.ID.equals(s.adapter.id()) && s.goalKey != null && s.goalKey.startsWith("rare:")
                        && !FishingAdapter.relevantRare(parseKey(s.goalKey), s.latestGatheredItem)) {
                        s.goalKey = null; s.goalTarget = 0; s.goalAnnounced = false;
                    }
                    if (FishingAdapter.ID.equals(s.adapter.id()) && s.goalKey != null && s.goalKey.startsWith("rare:")
                        && !FishingAdapter.relevantRare(parseKey(s.goalKey), s.latestGatheredItem)) {
                        s.goalKey = null;
                        s.goalTarget = 0;
                    }
                    s.gainedTotal = Math.addExact(s.gainedTotal, r.quantity());
                    Trip trip = s.currentTrip();
                    if (trip.open()) trip.gathered.merge(r.itemId(), r.quantity(), Math::addExact);
                } break;
case LOOT: lootLine(s, r.itemId(), r.quantity(), s.adapter.itemLabel(r.itemId()), r.tick()); break;
case UNVERIFIED_RISE: s.unverifiedRises += r.quantity(); break;
case HIDDEN_GAIN: s.hiddenGains += r.quantity(); break;
case DROPPED: s.dropped += r.quantity(); break;
case UNEXPLAINED_FALL: s.unexplainedFalls += r.quantity(); break;
case COUNT: {
                    if (s.adapter instanceof BossAdapter && r.itemId() == BossAdapter.KILLS)
                        bossKills.merge(((BossAdapter) s.adapter).spec().key, r.quantity(), Math::addExact);
                    s.counters.merge(r.itemId(), r.quantity(), Math::addExact);
                    if (s.adapter.logs(r.itemId())) {
                        String label = s.adapter.itemLabel(r.itemId());
                        s.log(r.tick(), (label == null ? "Event" : label) + ": " + s.counters.get(r.itemId()));
                    }
                } break;
}
        }
    }

    private void signals(ActivityAdapter adapter, Set<SignalKind> kinds, long tick) {
        if (kinds.isEmpty()) return;
        // ACT-BOSS-01: the game counted a kill of this encounter. That alone proves the boss trip.
        if (kinds.contains(SignalKind.KILL)) { action(adapter, Set.of(SignalKind.KILL), tick); return; }
        if (kinds.contains(SignalKind.CHAT)) { action(adapter, Set.of(SignalKind.CHAT), tick); return; }
        if (kinds.contains(SignalKind.ITEM)) {
            // A production adapter has already checked both the actual item
            // conversion and accepted skill XP. This is stronger than XP alone.
            action(adapter,kinds,tick);
            return;
        }
        // An animation keeps an active session awake between slow gains. XP alone does nothing here: it proves
        // XP, not what earned it.
        if (kinds.contains(SignalKind.KEEPALIVE) && !blocked.containsKey(adapter.id())
                && foreground != null && foreground.adapter == adapter && foreground.state == State.ACTIVE)
            foreground.lastSignalTick = Math.max(foreground.lastSignalTick, tick);
    }

    /** The activity's own chat line, or a verified item gain, happened at {@code at}. */
    private void action(ActivityAdapter adapter, Set<SignalKind> kinds, long at) {
        if (blocked.containsKey(adapter.id())) { blocked.put(adapter.id(), Math.max(blocked.get(adapter.id()), at)); return; }
        ActivitySession s;
        if (foreground != null && foreground.adapter == adapter) {
            s = foreground;
            if (s.state == State.SUSPENDED) resumeFront(s, at);
            s.noteAction(at, kinds, policy.promoteWindowTicks());
            signalPosition = position == null ? null : position.clone();
        } else if (slot != null && slot.adapter == adapter) {
            s = slot;
            s.noteAction(at, kinds, policy.promoteWindowTicks());
            if (s.actionTicks.size() >= policy.promoteActions() || kinds.contains(SignalKind.KILL)) bringBack(at);
        } else {
            s = candidates.get(adapter.id());
            if (s == null) {
                // Unique across logins and restarts: saved totals use it to record each session exactly once.
                s = new ActivitySession(adapter.id() + "-" + (++sessionCounter) + "-"
                    + java.util.UUID.randomUUID().toString().substring(0, 8), adapter, at);
                candidates.put(adapter.id(), s);
            }
            s.noteAction(at, kinds, policy.promoteWindowTicks());
        }
        // A gain was made while the verified XP feed was down: its XP was certainly missed.
        if (!xpFeed) s.xpGap = true;
        if (!(adapter instanceof ProductionAdapter) && !(adapter instanceof RaeunAdapter)) claimParked(adapter, s, at);
        if (candidates.get(adapter.id()) == s && promotable(s)) promote(s, at);
    }

    private boolean promotable(ActivitySession s) {
        if (s.kinds.contains(SignalKind.KILL)) return true;
        if (s.actionTicks.size() < policy.promoteActions()) return false;
        int kinds = 0;
        for (SignalKind kind : s.kinds) if (kind != SignalKind.KEEPALIVE) kinds++;
        // Two different kinds of evidence, or the activity's own chat line three times.
        return kinds >= 2 || s.chatActions >= 3;
    }

    private void promote(ActivitySession candidate, long tick) {
        // While the player is in a place-bound activity's place, a place-free activity cannot take over (cooking
        // harpoonfish at Tempoross is Tempoross, not Cooking). It stays a candidate and lapses unless the player leaves.
        if (foreground != null && foreground.state == State.ACTIVE && trackers.get(foreground.adapter.id()).present()
                && !trackers.get(candidate.adapter.id()).present() && !candidate.kinds.contains(SignalKind.KILL)) return;
        // A boss trip on a Slayer task stays the boss trip; repeated task-count lines must not take it over.
        if (foreground != null && foreground.adapter instanceof BossAdapter && foreground.state != State.ENDED
                && "slayer".equals(candidate.adapter.id())) return;
        candidates.remove(candidate.adapter.id());
        if (foreground != null) park(foreground, tick);
        foreground = candidate;
        candidate.state = State.ACTIVE;
        candidate.detection = Detection.CONFIRMED;
        candidate.log(candidate.startTick, "Started " + candidate.adapter.displayName());
        signalPosition = position == null ? null : position.clone();
        lastEnded = null;
    }

    /** Move the front session to the resumable slot because another activity took over. */
    private void park(ActivitySession s, long tick) {
        if (slot != null) end(slot, EndReason.REPLACED, tick);
        if (s.state == State.ACTIVE) {
            s.closeSegment(s.lastSignalTick);
            s.suspendTick = s.lastSignalTick;
        }
        s.closeTrip(Trip.CloseReason.SWITCHED, s.lastSignalTick);
        s.state = State.SUSPENDED;
        s.suspend = SuspendReason.SWITCHED;
        s.actionTicks.clear();
        slot = s;
    }

    /** The parked activity met the confirmation threshold again: it resumes with its totals. */
    private void bringBack(long tick) {
        ActivitySession back = slot;
        slot = null;
        long first = back.actionTicks.isEmpty() ? tick : back.actionTicks.peekFirst();
        if (foreground != null) park(foreground, tick);
        foreground = back;
        back.log(first, "Back to " + back.adapter.displayName());
        back.state = State.ACTIVE;
        back.suspend = SuspendReason.NONE;
        back.suspendTick = -1;
        back.openSegment(first);
        back.openTrip(first);
        signalPosition = position == null ? null : position.clone();
        lastEnded = null;
    }

    private void resumeFront(ActivitySession s, long tick) {
        s.log(tick, s.suspend == SuspendReason.BANKING ? "Back from the bank" : "Resumed");
        if (s.suspend == SuspendReason.BANKING) {
            s.bankingTicks += Math.max(0, tick - s.suspendTick);
            s.openTrip(tick);
        }
        s.state = State.ACTIVE;
        s.suspend = SuspendReason.NONE;
        s.suspendTick = -1;
        s.openSegment(tick);
    }

    private boolean recentlyActive(ActivityAdapter adapter, long tick) {
        ActivitySession session = sessionFor(adapter);
        return session != null && session.state != State.SUSPENDED
            && tick - session.lastActionTick <= policy.pairingWindowTicks();
    }

    private void attribute(Observation.XpGain gain) {
        if (gain.boss() != null && !bankOpen && bankCloseTick != gain.tick()) {
            String activity = "boss:" + gain.boss();
            if (foreground != null && activity.equals(foreground.adapter.id())
                    && foreground.state == State.ACTIVE && owns(foreground, gain.skill())) {
                foreground.addXp(gain.skill(), gain.delta(), gain.currentXp(), gain.tick());
                return;
            }
            if (adapters.stream().anyMatch(a -> activity.equals(a.id()) && a.attributableSkills().contains(gain.skill()))) {
                parked.add(new Parked(gain.tick(), activity, gain.skill(), gain.delta(), gain.currentXp()));
                return;
            }
        }
        ActivitySession target = null;
        // When several activities train this skill, the one with a signal right next to this gain gets it.
        for (ActivitySession s : sessionsOwning(gain.skill()))
            if (gain.tick() - s.lastActionTick <= policy.pairingWindowTicks() && s.state != State.SUSPENDED) {
                target = s; break;
            }
        if (target == null && foreground != null && ownsGenericXp(foreground, gain.skill())) target = foreground;
        if (target == null)
            for (ActivitySession candidate : candidates.values())
                if (ownsGenericXp(candidate, gain.skill())) { target = candidate; break; }
        if (target == null && slot != null && ownsGenericXp(slot, gain.skill())) target = slot;
        if (target != null) {
            // Corroborated: the activity's chat line or a verified gain is at most one pairing window old.
            // A suspended session has no recent action by definition, so XP at the bank is never added here.
            boolean corroborated = target.state != State.SUSPENDED || target == slot
                ? gain.tick() - target.lastActionTick <= policy.pairingWindowTicks() : false;
            if (corroborated) target.addXp(gain.skill(), gain.delta(), gain.currentXp(), gain.tick());
            else parked.add(new Parked(gain.tick(), target.adapter.id(), gain.skill(), gain.delta(), gain.currentXp()));
            return;
        }
        // No session yet. Hold the gain briefly in case the item's conversion
        // event arrives AFTER this XP event. Never assign it to the first
        // registered adapter (e.g. Nightmare Zone for all Magic XP): the first
        // verified activity-specific signal claims it within the pairing window.
        boolean anySupported=false;
        for (ActivityAdapter adapter:adapters)
            if(!(adapter instanceof ProductionAdapter) && adapter.attributableSkills().contains(gain.skill()) &&
               !blocked.containsKey(adapter.id())) {anySupported=true;break;}
        if(anySupported)parked.add(new Parked(gain.tick(),"",gain.skill(),gain.delta(),gain.currentXp()));
        else stray(gain.skill(),gain.delta());
    }

    private List<ActivitySession> sessionsOwning(String skill) {
        List<ActivitySession> out = new ArrayList<>();
        if (foreground != null && ownsGenericXp(foreground, skill)) out.add(foreground);
        for (ActivitySession c : candidates.values()) if (ownsGenericXp(c, skill)) out.add(c);
        if (slot != null && ownsGenericXp(slot, skill)) out.add(slot);
        return out;
    }

    private static boolean ownsGenericXp(ActivitySession session, String skill) {
        return !(session.adapter instanceof ProductionAdapter) && !(session.adapter instanceof RaeunAdapter) && owns(session, skill);
    }

    private static boolean owns(ActivitySession s, String skill) {
        return s.adapter.attributableSkills().contains(skill);
    }

    /** Parked XP whose activity signal has now arrived (in either order) joins the session. */
    private void claimParked(ActivityAdapter adapter, ActivitySession s, long at) {
        for (Iterator<Parked> it = parked.iterator(); it.hasNext();) {
            Parked p = it.next();
            if (!(p.adapterId().equals(adapter.id()) ||
                (p.adapterId().isEmpty() && adapter.attributableSkills().contains(p.skill())))
                || Math.abs(at - p.tick()) > policy.pairingWindowTicks()) continue;
            s.addXp(p.skill(), p.delta(), p.currentXp(), p.tick());
            it.remove();
        }
    }

    /**
     * XP that happened during the front activity but cannot be tied to it. In the activity's own skill it is
     * "unattributed" (lamp, unseen source); in any other skill it is "other". Shown apart, never summed in.
     */
    private void stray(String skill, long delta) {
        if (foreground == null) return;
        (owns(foreground, skill) ? foreground.unattributedXp : foreground.otherXp).merge(skill, delta, Math::addExact);
    }

    private void housekeeping(long tick) {
        for (Iterator<Parked> it = parked.iterator(); it.hasNext();) {
            Parked p = it.next();
            // One extra tick: a verified item gain is only concluded after its pairing window has closed.
            if (tick - p.tick() > 2L * policy.pairingWindowTicks() + 1) { stray(p.skill(), p.delta()); it.remove(); }
        }
        // A candidate that never got its confirming action is dropped silently (one stray log on the way past).
        candidates.values().removeIf(c -> {
            if (tick - c.lastSignalTick <= policy.promoteWindowTicks()) return false;
            if (c.adapter instanceof RaeunAdapter) {
                if (trackers.get(c.adapter.id()).traversing(tick)) return false;
                trackers.put(c.adapter.id(), c.adapter.newTracker());
            }
            return true;
        });
        for (ActivitySession candidate : new ArrayList<>(candidates.values()))
            if (promotable(candidate)) promote(candidate, tick);
        if (foreground != null) {
            ActivitySession s = foreground;
            // An activity-specific, bounded in-progress action (a Ræun auto-completing obstacle) defers idleness.
            // The global idle threshold is unchanged; when the claim lapses the tail is still cut at lastSignalTick.
            if (s.state == State.ACTIVE && tick - s.lastSignalTick >= policy.idleTicks()
                    && !trackers.get(s.adapter.id()).traversing(tick)) {
                // Remove the idle tail: the clock stops at the last real signal, not when idleness was noticed.
                s.closeSegment(s.lastSignalTick);
                s.suspendTick = s.lastSignalTick;
                s.state = State.SUSPENDED;
                s.suspend = travelled() ? SuspendReason.TRAVEL : SuspendReason.IDLE;
                s.log(s.lastSignalTick, s.suspend == SuspendReason.TRAVEL ? "Moved away" : "Idle");
            }
            if (s.state == State.SUSPENDED && !(s.suspend == SuspendReason.BANKING && bankOpen)) {
                long reference = s.suspend == SuspendReason.BANKING ? Math.max(s.lastSignalTick, bankCloseTick)
                    : s.lastSignalTick;
                if (tick - reference >= policy.graceTicks()) end(s, EndReason.EXPIRED, tick);
            }
        }
        if (slot != null && tick - slot.lastSignalTick >= policy.graceTicks()) end(slot, EndReason.EXPIRED, tick);
        blocked.values().removeIf(at -> tick - at >= policy.graceTicks());
    }

    private CurrentActivitySnapshot.Goal goal(ActivitySession s, List<Metric> details, long rateSeconds,
                                              boolean rateTime, String rateWait) {
        if (s.goalKey == null) return null;
        Metric metric = null;
        for (Metric m : details) if (m.key().equals(s.goalKey)) { metric = m; break; }
        if (metric == null && s.goalKey.startsWith("rare:")) {
            int id = parseKey(s.goalKey);
            metric = new Metric(s.goalKey, s.adapter.rares().getOrDefault(id, "Rare"), id,
                Fact.observed(s.rares.getOrDefault(id, 0L)), Fact.notApplicable("Not a rate"));
        }
        String label = metric != null ? metric.label()
            : s.goalKey.equals("gathered") ? s.adapter.unitLabel() : s.adapter.itemLabel(parseKey(s.goalKey));
        // A count not seen yet this session is zero so far, observed.
        Fact current = metric == null ? Fact.observed(0) : metric.value();
        long have = current.present() ? current.value() : 0;
        Fact left;
        if (have >= s.goalTarget) {
            left = Fact.notApplicable("Goal reached");
            if (!s.goalAnnounced) { s.goalAnnounced = true; s.log(lastTick, "Goal reached: " + s.goalTarget + " " + label); }
        }
        else if (rateTime && have >= policy.rateMinGains())
            // remaining / (have / rateSeconds), rounded up. A projection at the current pace, never a promise.
            left = Fact.estimated(((s.goalTarget - have) * rateSeconds + have - 1) / have, "At the current rate");
        else left = Fact.unavailable(rateWait);
        return new CurrentActivitySnapshot.Goal(s.goalKey, label == null ? "Goal" : label, s.goalTarget, current, left);
    }

    private List<CurrentActivitySnapshot.Rare> rareRows(ActivitySession s) {
        List<CurrentActivitySnapshot.Rare> out = new ArrayList<>();
        for (Map.Entry<Integer, String> r : s.adapter.rares().entrySet()) {
            if (FishingAdapter.ID.equals(s.adapter.id()) && !FishingAdapter.relevantRare(r.getKey(), s.latestGatheredItem)) continue;
            out.add(new CurrentActivitySnapshot.Rare(r.getKey(), r.getValue(), s.rares.getOrDefault(r.getKey(), 0L),
                ("rare:" + r.getKey()).equals(s.goalKey)));
        }
        return out;
    }

    /** Loot by estimated value, highest first; unpriced lines last. */
    private List<CurrentActivitySnapshot.Drop> drops(ActivitySession s) {
        List<CurrentActivitySnapshot.Drop> out = new ArrayList<>();
        for (Map.Entry<Integer, Long> line : s.loot.entrySet()) {
            long price = prices.applyAsLong(line.getKey());
            Fact value = price >= 0 ? Fact.estimated(price * line.getValue(), "Current price x quantity")
                : Fact.unavailable("No price");
            String label = s.lootNames.getOrDefault(line.getKey(), s.adapter.rares().getOrDefault(line.getKey(), "Item " + line.getKey()));
            out.add(new CurrentActivitySnapshot.Drop(line.getKey(), label, line.getValue(), value));
        }
        out.sort((a, b) -> Long.compare(b.value().present() ? b.value().value() : -1, a.value().present() ? a.value().value() : -1));
        return out;
    }

    /** Estimated GP of everything this session gathered, collected (item counters) or looted. */
    private Fact value(ActivitySession s) {
        Map<Integer, Long> items = new LinkedHashMap<>(s.gathered);
        s.counters.forEach((key, count) -> { if (key > 0) items.merge(key, count, Long::sum); });
        s.loot.forEach((id, q) -> items.merge(id, q, Long::sum));
        s.rares.forEach((id, q) -> { if (id != s.adapter.petItemId() && !s.loot.containsKey(id)) items.merge(id, q, Long::sum); });
        if (items.isEmpty()) return Fact.unavailable("Nothing priced yet");
        long total = 0;
        int unpriced = 0;
        for (Map.Entry<Integer, Long> e : items.entrySet()) {
            long price = prices.applyAsLong(e.getKey());
            if (price < 0) unpriced++;
            else total = Math.addExact(total, Math.multiplyExact(price, e.getValue()));
        }
        if (unpriced == items.size()) return Fact.unavailable("No prices available");
        return Fact.estimated(total, unpriced == 0 ? "Current prices" : unpriced + " item type(s) without a price left out");
    }

    private Fact valuePerHour(ActivitySession s, long rateSeconds, boolean rateTime, String rateWait) {
        Fact value = value(s);
        if (!value.present()) return value;
        if (!rateTime) return Fact.unavailable(rateWait);
        return Fact.estimated(value.value() * 3600 / rateSeconds, value.note());
    }

    private List<CurrentActivitySnapshot.Event> timeline(ActivitySession s) {
        List<CurrentActivitySnapshot.Event> out = new ArrayList<>();
        for (ActivitySession.Event e : s.events) out.add(new CurrentActivitySnapshot.Event(seconds(Math.max(0, e.tick() - s.startTick)), e.text()));
        return out;
    }

    private boolean travelled() {
        if (position == null || signalPosition == null) return false;
        if (position[2] != signalPosition[2]) return true;
        return Math.max(Math.abs(position[0] - signalPosition[0]), Math.abs(position[1] - signalPosition[1]))
            >= policy.travelTiles();
    }

    private void end(ActivitySession s, EndReason reason, long tick) {
        boolean cutTail = reason == EndReason.EXPIRED || reason == EndReason.REPLACED;
        s.closeSegment(cutTail ? s.lastSignalTick : tick);
        s.closeTrip(Trip.CloseReason.SESSION_ENDED, cutTail ? s.lastSignalTick : tick);
        s.state = State.ENDED;
        s.end = reason;
        s.endTick = tick;
        s.log(tick, "Ended (" + reason.name().toLowerCase(java.util.Locale.ROOT) + ")");
        boolean course = s.adapter instanceof RaeunAdapter;
        if (course) trackers.get(s.adapter.id()).interrupt();
        CurrentActivitySnapshot snapshot = build(s, tick);
        if (course) trackers.put(s.adapter.id(), s.adapter.newTracker());
        if (policy.historyCap() > 0) {
            history.addFirst(snapshot);
            while (history.size() > policy.historyCap()) history.pollLast();
        }
        if (s == foreground) {
            foreground = null;
            lastEnded = reason == EndReason.DISMISSED ? null : snapshot;
        }
        if (s == slot) slot = null;
    }

    public synchronized void clearSlayerAssignment(Object owner) {
        if (owns(owner)) assignments.remove("slayer");
    }

    private void assignment(Observation.AssignmentProgress a) {
        if (a.remaining() < 0 || a.original() < 0) return;
        Assignment previous = assignments.get(a.adapterId());
        long firstSeen = previous != null && previous.key().equals(a.key()) ? previous.firstSeenTick() : a.tick();
        assignments.put(a.adapterId(), new Assignment(a.adapterId(), a.key(), a.label(),
            a.remaining() == 0 ? Assignment.State.COMPLETED : Assignment.State.OPEN, Fact.observed(a.remaining()),
            a.original() > 0 ? Fact.observed(a.original()) : Fact.unavailable("Original amount not reported"),
            firstSeen, a.tick()));
    }

    // ---- player control ----

    /**
     * "This is not what I'm doing." Ends the front session and ignores that activity until its signals have been
     * quiet for one grace period.
     */
    public synchronized boolean dismiss(Object s, long tick) {
        if (!owns(s) || foreground == null) return false;
        long now = advance(tick);
        flushAll();
        ActivitySession ended = foreground;
        if (ended.state == State.PAUSED) ended.state = ended.stateBeforePause;
        end(ended, EndReason.DISMISSED, now);
        blocked.put(ended.adapter.id(), now);
        candidates.remove(ended.adapter.id());
        return true;
    }

    /**
     * Set a target for one of the front session's counts ({@code metricKey} as in its details: "gathered",
     * "gathered:&lt;item&gt;" or "count:&lt;key&gt;"). Refused for an unknown key, a non-positive target, or no live session.
     */
    public synchronized boolean setGoal(Object s, String metricKey, long target) {
        if (!owns(s) || foreground == null || foreground.state == State.ENDED || target <= 0 || metricKey == null)
            return false;
        boolean known = metricKey.equals("gathered") && foreground.adapter.gathers()
            || metricKey.startsWith("gathered:") && foreground.adapter.itemLabel(parseKey(metricKey)) != null
            || metricKey.startsWith("count:") && foreground.adapter.itemLabel(parseKey(metricKey)) != null
            || metricKey.startsWith("rare:") && foreground.adapter.rares().containsKey(parseKey(metricKey))
                && (!FishingAdapter.ID.equals(foreground.adapter.id())
                    || FishingAdapter.relevantRare(parseKey(metricKey), foreground.latestGatheredItem));
        if (!known) return false;
        foreground.goalKey = metricKey;
        foreground.goalTarget = target;
        foreground.goalAnnounced = false;
        return true;
    }

    public synchronized boolean clearGoal(Object s) {
        if (!owns(s) || foreground == null || foreground.goalKey == null) return false;
        foreground.goalKey = null;
        foreground.goalTarget = 0;
        return true;
    }

    private static int parseKey(String metricKey) {
        try { return Integer.parseInt(metricKey.substring(metricKey.indexOf(':') + 1)); }
        catch (RuntimeException bad) { return Integer.MIN_VALUE; }
    }

    /** Remove the finished-session summary that stays visible after a session ends. */
    public synchronized boolean clearSummary(Object s) {
        if (!owns(s) || lastEnded == null) return false;
        lastEnded = null;
        return true;
    }

    // ---- read side ----

    /** The front session, else the most recent finished one, else a candidate, else inactive. Never another login's. */
    public synchronized CurrentActivitySnapshot snapshot(Object s) {
        if (!owns(s)) return CurrentActivitySnapshot.inactive(false, "Signed out", List.of());
        if (foreground != null) return build(foreground, lastTick);
        if (lastEnded != null) return lastEnded;
        // An unconfirmed candidate is shown as PREPARING so a UI can say "detecting"; it has no standing yet.
        ActivitySession candidate = null;
        for (ActivitySession c : candidates.values()) candidate = c;
        if (candidate != null) return build(candidate, lastTick);
        return CurrentActivitySnapshot.inactive(xpFeed, xpFeedReason, List.copyOf(assignments.values()));
    }

    /** Observed count on the current foreground activity of this login. */
    public synchronized long observedCount(Object s, String activityId, String label) {
        if (!owns(s) || foreground == null || !foreground.adapter.id().equals(activityId)) return 0;
        for (var counter : foreground.counters.entrySet()) {
            if (label.equals(foreground.adapter.itemLabel(counter.getKey()))) return counter.getValue();
        }
        return 0;
    }

    /** Sessions that ended during this login, newest first. Empty for any other scope. */
    public synchronized List<CurrentActivitySnapshot> history(Object s) {
        return owns(s) ? List.copyOf(history) : List.of();
    }

    /**
     * True after login and after every pause until the host forwards the carried inventory. Until then the next
     * inventory snapshot can only be a baseline, so the host should send one as soon as it can read it.
     */
    public synchronized boolean needsInventory(Object s) { return owns(s) && awaitingInventory; }

    public synchronized List<Assignment> assignments(Object s) {
        return owns(s) ? List.copyOf(assignments.values()) : List.of();
    }

    private static long seconds(long ticks) { return ticks * 3 / 5; }

    private CurrentActivitySnapshot build(ActivitySession s, long tick) {
        long activeTicks = s.activeTicksAt(tick);
        long rateSeconds = seconds(activeTicks + (policy.includeBankingInRates() ? s.bankingTicks : 0));
        boolean rateTime = rateSeconds >= policy.rateMinSeconds();
        String rateBasis = s.adapter.rateBasis() != null ? s.adapter.rateBasis()
            : policy.includeBankingInRates() ? "Per hour of working time including bank trips"
            : "Per hour of working time excluding bank trips";
        String basisLabel = s.adapter.rateBasisLabel() != null ? s.adapter.rateBasisLabel()
            : policy.includeBankingInRates() ? "Working time including bank trips (provisional)"
            : "Working time excluding bank trips";
        String rateWait = "Needs " + policy.rateMinSeconds() + " s of activity and " + policy.rateMinGains() + " gains";
        List<String> notices = new ArrayList<>();

        Set<String> skillNames = new LinkedHashSet<>(new java.util.TreeSet<>(s.adapter.attributableSkills()));
        skillNames.addAll(s.xp.keySet());
        List<SkillXp> skills = new ArrayList<>();
        String gapNote = xpFeedReason.isBlank() ? "XP feed was unavailable" : xpFeedReason;
        for (String name : skillNames) {
            ActivitySession.SkillXp acc = s.xp.get(name);
            long gained = acc == null ? 0 : acc.gained;
            int drops = acc == null ? 0 : acc.drops;
            long unattributed = s.unattributedXp.getOrDefault(name, 0L);
            Fact xp = s.xpGap
                ? (gained > 0 ? Fact.partial(gained, "XP feed was unavailable for part of this activity")
                    : Fact.unavailable(gapNote))
                : unattributed > 0
                    ? Fact.partial(gained, unattributed + " XP in this skill had no matching activity signal")
                    : Fact.observed(gained);
            Fact dropFact = !s.xpGap ? Fact.observed(drops)
                : drops > 0 ? Fact.partial(drops, xp.note()) : Fact.unavailable(gapNote);
            boolean completeXp = xp.evidence() == Evidence.OBSERVED;
            String rateReason = completeXp ? rateWait : xp.note();
            boolean rated = completeXp && rateTime && rateSeconds > 0 && drops >= policy.rateMinGains();
            Fact perHour = rated ? Fact.estimated(gained * 3600 / rateSeconds, rateBasis) : Fact.unavailable(rateReason);
            Fact level, toNext, progress, eta;
            if (acc == null || acc.currentXp < 0) {
                level = toNext = progress = Fact.unavailable("Current XP not observed");
                eta = completeXp ? level : Fact.unavailable(rateReason);
            } else {
                int current = VerifiedCounters.levelForXp(acc.currentXp);
                level = Fact.observed(current);
                if (current >= VerifiedCounters.MAX_LEVEL) {
                    toNext = progress = eta = Fact.notApplicable("Level " + VerifiedCounters.MAX_LEVEL + " reached");
                } else {
                    long floor = VerifiedCounters.xpForLevel(current), ceiling = VerifiedCounters.xpForLevel(current + 1);
                    long remaining = ceiling - acc.currentXp;
                    toNext = Fact.observed(remaining);
                    progress = Fact.observed((acc.currentXp - floor) * 100 / (ceiling - floor));
                    // remaining / (gained / rateSeconds), rounded up. A projection, never a promise.
                    eta = rated && gained > 0
                        ? Fact.estimated((remaining * rateSeconds + gained - 1) / gained, "At the current rate")
                        : Fact.unavailable(rateReason);
                }
            }
            skills.add(new SkillXp(name, xp, perHour, dropFact, level, toNext, progress, eta));
        }
        if (s.xpGap) notices.add("XP: " + gapNote);
        s.unattributedXp.forEach((skill, amount) -> notices.add(String.format(java.util.Locale.US, "%,d", amount) + " " + skill
            + " XP arrived with no matching activity signal (XP lamp or a source TPT cannot see). Not counted."));

        boolean exact = s.unverifiedRises == 0 && s.hiddenGains == 0;
        boolean countRated = rateTime;
        String floorNote = "At least this many";
        boolean gatherRated = rateTime && s.gainedTotal >= policy.rateMinGains();
        List<Metric> details = new ArrayList<>();
        s.counters.forEach((key, count) -> {
            String label = s.adapter.itemLabel(key);
            details.add(new Metric("count:" + key, label == null ? "Count" : label, 0, Fact.observed(count),
                countRated && count >= policy.rateMinGains()
                    ? Fact.estimated(count * 3600 / rateSeconds, rateBasis) : Fact.unavailable(rateWait)));
        });
        Tracker tracker = trackers.get(s.adapter.id());
        if (tracker != null && s.state != State.ENDED)
            tracker.readings().forEach((label, value) -> details.add(new Metric("reading:" + label, label, 0,
                Fact.observed(value), Fact.notApplicable("Not a rate"))));
        if (s.adapter.gathers() || s.gainedTotal > 0) details.add(new Metric("gathered", s.adapter.unitLabel(), 0,
            exact ? Fact.observed(s.gainedTotal) : Fact.partial(s.gainedTotal, floorNote),
            gatherRated ? Fact.estimated(s.gainedTotal * 3600 / rateSeconds, rateBasis) : Fact.unavailable(rateWait)));
        s.gathered.forEach((item, quantity) -> {
            String label = s.adapter.itemLabel(item);
            details.add(new Metric("gathered:" + item, label == null ? "Item " + item : label, item,
                exact ? Fact.observed(quantity) : Fact.partial(quantity, floorNote),
                gatherRated ? Fact.estimated(quantity * 3600 / rateSeconds, rateBasis) : Fact.unavailable(rateWait)));
        });
        if (s.dropped > 0)
            details.add(new Metric("dropped", "Dropped", 0, Fact.observed(s.dropped),
                Fact.notApplicable("Not a rate")));
        if (s.hiddenGains > 0)
            notices.add(s.hiddenGains + " gain(s) were announced but never reached the inventory "
                + "(container, full inventory or burned). Totals are a minimum.");
        if (s.unverifiedRises > 0)
            notices.add(s.unverifiedRises + " item(s) appeared with no matching chat line or XP and were not counted.");
        if (s.unexplainedFalls > 0)
            notices.add(s.unexplainedFalls + " item(s) left the inventory without a bank or drop action. "
                + "Gathered totals are unaffected.");
        if (rateTime && rateSeconds < policy.earlySeconds())
            notices.add(s.state == State.ENDED ? "Rates are from a short session." : "Rates are early and will settle.");

        RaeunAdapter.CourseDetail course = s.adapter instanceof RaeunAdapter && tracker != null
            ? (RaeunAdapter.CourseDetail) tracker.detail(tick) : null;
        return new CurrentActivitySnapshot(s.id, s.adapter.id(), s.adapter.displayName(), s.adapter.iconItemId(),
            s.state, s.suspend, s.end, s.detection, seconds(activeTicks), seconds(s.bankingTicks), rateSeconds,
            basisLabel, bankOpen, new XpSection(xpFeed, xpFeedReason, skills, s.unattributedXp, s.otherXp), details, s.currentTrip().summary(),
            s.trips.size(), List.copyOf(assignments.values()), notices, goal(s, details, rateSeconds, rateTime, rateWait),
            rareRows(s), drops(s), value(s), valuePerHour(s, rateSeconds, rateTime, rateWait), timeline(s), course,
            seconds(Math.max(0, (s.endTick >= 0 ? s.endTick : tick) - s.startTick)));
    }
}
