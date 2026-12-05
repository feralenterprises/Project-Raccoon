package gg.feral.burrow.core.activity;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.regex.Matcher;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Prison of Ræun: exact course-object interaction plus accepted Agility XP.
 * Object IDs are from RuneLite ba34df51158d41e86365be1250ae018e62b96d14,
 * generated ObjectID1 (added after the locked 1.13.8 API). No dependency bump.
 * The pairing windows are conservative candidate bounds, not native timing measurements.
 * No inventory-only reward claims, scene-only activity, or XP-size lap heuristic.
 */
public final class RaeunAdapter implements ActivityAdapter {
    public static final String ID = "prison_of_raeun";
    private static final int END = 63583;
    private static final int LAPS = -63583;
    /**
     * Ticks a course click may wait for its Agility XP. Low-intensity obstacles auto-complete 18-38 s after the click
     * (OSRS Wiki, Prison of Ræun), so XP can land up to ~64 ticks later; 75 leaves a margin. Any other object click
     * still cancels the pending course click immediately.
     */
    public static final int CLICK_WINDOW = 75;
    private static final int FINISH_WINDOW = 3;
    private static final Set<Integer> OBSTACLES = Set.of(
        63570,63571,63572,63573,63574,63575,63576,63577,63578,63579,63580,63581,63582,
        END,63584,63585,63586,63587,63588,63589,63590,63591,63592,63593,63594,63595,63596);
    /**
     * The reward chest as pinned by PR #79's chest-rejection test (63481). Unverified in client: a chest open is counted
     * only from Thieving XP that follows a click on this object, never from the click alone.
     */
    static final int CHEST = 63481;
    /** RuneLite ba34df5 gamevals and the Plugin Hub Ræun observer d17abb0 identify this carried reward. */
    public static final int SUNKEN_TREASURE = 35033;
    private static final int REWARD_WINDOW = 1;
    /** Ticks a chest click may wait for its Thieving XP (provisional bound, not a native measurement). */
    static final int CHEST_WINDOW = 20;
    /** Slow gap IDs independently identified by the Ræun Plugin Hub observer at d17abb0. */
    private static final Set<Integer> SLOW_GAPS = Set.of(63573, 63577, 63581, 63582);
    /** The RuneLite ba34df5 gamevals group fast and advanced variants in this inclusive range. */
    private static final int FIRST_FAST_VARIANT = 63584, LAST_FAST_VARIANT = 63594;
    /** Unmatched Agility XP is a course diagnostic only this close to course activity (other Agility is not ours). */
    static final int CONTEXT_WINDOW = 200;
    /** Unmatched Agility XP this soon after a claimed drop may be a chained auto-complete. */
    static final int CHAIN_WINDOW = 6;
    static final int STRAY_KEEP = 16;
    /** A lap with no course evidence for this long (5 min) is abandoned when the next course click starts a new one. */
    static final int ABANDON_TICKS = 500;
    static final int HISTORY_KEEP = 200;
    private static final Pattern DURATION = Pattern.compile("Lap duration:\\s*(?:@\\w+@)?(?:([0-9]{1,2}):)?([0-9]{1,2}):([0-5][0-9])(?:\\.([0-9]{1,2}))?");
    private static final Pattern LAP = Pattern.compile("^Lap duration:\\s*(?:@\\w+@)?(?:[0-9]{1,2}:)?[0-9]{1,2}:[0-5][0-9](?:\\.[0-9]{1,2})?(?=\\s|[.,!]|$).*");

    public String id() { return ID; }
    public String displayName() { return "Prison of Ræun"; }
    public int iconItemId() { return 11849; }
    public Set<String> attributableSkills() { return Set.of("Agility"); }
    public boolean gathers() { return false; }
    public String unitLabel() { return "Laps"; }
    public String itemLabel(int key) {
        if (key == LAPS) return "Laps";
        return key == SUNKEN_TREASURE ? "Sunken treasure" : null;
    }
    public boolean logs(int key) { return key == LAPS; }
    public Tracker newTracker() { return new CourseTracker(); }
    /** Ræun has no bank trips: its rates use active course time only. */
    public String rateBasis() { return "Per hour of active course time"; }
    public String rateBasisLabel() { return "Active course time"; }

    public static boolean isLapReceipt(String text) {
        return text != null && LAP.matcher(text.replaceAll("<[^>]*>", "").trim()).matches();
    }

    /** Milliseconds from a lap-duration receipt ("Lap duration: 1:58.20"), or -1 when it cannot be read. */
    static long lapMillis(String text) {
        if (text == null) return -1;
        Matcher m = DURATION.matcher(text.replaceAll("<[^>]*>", "").trim());
        if (!m.find()) return -1;
        long h = m.group(1) == null ? 0 : Long.parseLong(m.group(1));
        long min = Long.parseLong(m.group(2)), s = Long.parseLong(m.group(3));
        String f = m.group(4);
        long frac = f == null ? 0 : f.length() == 1 ? Long.parseLong(f) * 100 : Long.parseLong(f) * 10;
        return ((h * 60 + min) * 60 + s) * 1000 + frac;
    }

    /** One counted lap: immutable, built only from its own observations. */
    public static final class Lap {
        public final int index, clicks, chestOpens;
        /** From the game's lap-duration receipt; -1 when the receipt could not be read. */
        public final long millis, agilityXp, courseTicks, endTick;
        Lap(int index, long millis, long agilityXp, int clicks, long courseTicks, int chestOpens, long endTick) {
            this.index = index; this.millis = millis; this.agilityXp = agilityXp; this.clicks = clicks; this.courseTicks = courseTicks;
            this.chestOpens = chestOpens; this.endTick = endTick;
        }
    }

    /** Course-adjacent Agility XP the course did not claim, with the context that explains why. */
    public static final class Stray {
        public final long tick, amount;
        public final int lastObject;
        public final String reason;
        Stray(long tick, long amount, int lastObject, String reason) { this.tick = tick; this.amount = amount; this.lastObject = lastObject; this.reason = reason; }
    }

    /** Immutable projection of this session's course evidence (no account identifiers). */
    public static final class CourseDetail {
        public final int laps, partialLaps, courseClicks, chestOpens, pendingObject, lapClicks, strayCount;
        public final int fastObstacles, slowGaps, completedTraversals;
        public final long fastTicks, slowTicks;
        public final long bestLapMillis, timedLapMillis, timedLaps, courseTicks, chestThievingXp, pendingSinceTick,
            lapAgilityXp, lapTicks, strayXp, tick;
        public final List<Lap> history;
        public final List<Stray> strays;
        CourseDetail(CourseTracker t, long tick) {
            this.tick = tick;
            laps = t.laps; partialLaps = t.partialLaps; courseClicks = t.courseClicks; chestOpens = t.chestOpens;
            bestLapMillis = t.bestLapMillis; timedLapMillis = t.timedLapMillis; timedLaps = t.timedLaps;
            // The lap in progress runs to its latest course evidence, not the clock: no value changes without an event.
            long current = t.lapStart >= 0 && t.lastCourse >= t.lapStart ? t.lastCourse - t.lapStart : 0;
            courseTicks = t.courseTicks + current;
            fastObstacles = t.fastObstacles; slowGaps = t.slowGaps; completedTraversals = t.completedTraversals;
            fastTicks = t.fastTicks; slowTicks = t.slowTicks;
            chestThievingXp = t.chestXp;
            pendingObject = t.click >= 0 && tick - t.click <= CLICK_WINDOW ? t.object : 0;
            pendingSinceTick = pendingObject != 0 ? t.click : -1;
            lapClicks = t.lapClicks; lapAgilityXp = t.lapXp; lapTicks = current;
            strayCount = t.strayCount; strayXp = t.strayXp;
            history = Collections.unmodifiableList(new ArrayList<>(t.history));
            strays = Collections.unmodifiableList(new ArrayList<>(t.strays));
        }

        @Override public boolean equals(Object other) {
            if (!(other instanceof CourseDetail)) return false;
            CourseDetail c = (CourseDetail) other;
            return laps == c.laps && partialLaps == c.partialLaps && courseClicks == c.courseClicks
                && chestOpens == c.chestOpens && pendingObject == c.pendingObject && lapClicks == c.lapClicks
                && strayCount == c.strayCount && bestLapMillis == c.bestLapMillis && timedLapMillis == c.timedLapMillis
                && timedLaps == c.timedLaps && courseTicks == c.courseTicks && fastObstacles == c.fastObstacles
                && completedTraversals == c.completedTraversals && slowGaps == c.slowGaps && fastTicks == c.fastTicks && slowTicks == c.slowTicks
                && chestThievingXp == c.chestThievingXp && pendingSinceTick == c.pendingSinceTick
                && lapAgilityXp == c.lapAgilityXp && lapTicks == c.lapTicks && strayXp == c.strayXp && tick == c.tick
                && history.equals(c.history) && strays.equals(c.strays);
        }
        @Override public int hashCode() {
            return java.util.Objects.hash(laps, partialLaps, courseClicks, chestOpens, pendingObject, lapClicks, strayCount,
                bestLapMillis, timedLapMillis, timedLaps, courseTicks, fastObstacles, slowGaps, completedTraversals, fastTicks, slowTicks,
                chestThievingXp, pendingSinceTick,
                lapAgilityXp, lapTicks, strayXp, tick, history, strays);
        }
    }

    private static final class CourseTracker implements Tracker {
        private long click = -1, finishXp = -1, receipt = -1;
        private int object;
        private boolean recentCourseAction;
        // ---- this session's evidence; bank and hop cancel the current lap
        private int laps, partialLaps, courseClicks, chestOpens, lapClicks, lapChest, strayCount;
        private long bestLapMillis = -1, timedLapMillis, timedLaps, courseTicks, chestXp, strayXp;
        private int fastObstacles, slowGaps, completedTraversals;
        private long fastTicks, slowTicks;
        private long lapStart = -1, lapXp, receiptMillis = -1, chestClick = -1;
        private long lastCourse = -1, lastMatch = -1, lastExpired = -1, lastCancel = -1;
        private int lastObject;
        private int treasureHeld = -1, rewardQuantity;
        private long rewardRise = -1, rewardXp = -1;
        private final Deque<Lap> history = new ArrayDeque<>();
        private final Deque<Stray> strays = new ArrayDeque<>();

        public Result observe(Observation o, boolean transfer) {
            long tick = o.tick();
            recentCourseAction = false;
            if (transfer || (o instanceof Observation.Bank && ((Observation.Bank)o).open())) {
                reset(); return Result.NONE;
            }
            if (click >= 0 && tick - click > CLICK_WINDOW) { click = -1; object = 0; lastExpired = tick; }
            if (chestClick >= 0 && tick - chestClick > CHEST_WINDOW) chestClick = -1;
            if (rewardXp >= 0 && tick - rewardXp > REWARD_WINDOW) rewardXp = -1;
            if (rewardRise >= 0 && tick - rewardRise > REWARD_WINDOW) rewardRise = -1;
            if (o instanceof Observation.Inventory) return observeTreasure((Observation.Inventory) o);
            if (finishXp >= 0 && tick - finishXp > FINISH_WINDOW) finishXp = -1;
            if (receipt >= 0 && tick - receipt > FINISH_WINDOW) receipt = -1;
            if (o instanceof Observation.RaeunClick) {
                int id = ((Observation.RaeunClick)o).objectId();
                if (click >= 0 && !OBSTACLES.contains(id)) lastCancel = tick;
                click = OBSTACLES.contains(id) ? tick : -1;
                object = click >= 0 ? id : 0;
                if (id == CHEST || chestClick >= 0) clearReward();
                chestClick = id == CHEST ? tick : -1;
                // A fresh final interaction is a new attempt, never a second count for old evidence.
                if (id == END) { finishXp = -1; receipt = -1; }
                if (click >= 0) {
                    // A lap left without course evidence for 5 minutes (a hop, a break) is reported unfinished, never merged.
                    if (lapStart >= 0 && lastCourse >= 0 && tick - lastCourse > ABANDON_TICKS) abandonLap();
                    if (lapStart < 0) lapStart = tick;
                    courseClicks++; lapClicks++;
                    lastCourse = tick; lastObject = id;
                }
                // The player's own click on a course object is evidence of activity at this tick (keep-alive only:
                // it never starts or promotes a session). Any other object click cancels the pending traversal.
                return click >= 0 ? new Result(Set.of(SignalKind.KEEPALIVE), List.of()) : Result.NONE;
            }
            if (o instanceof Observation.RaeunLapReceipt) {
                String text = ((Observation.RaeunLapReceipt)o).text();
                if (!isLapReceipt(text)) return Result.NONE;
                if (finishXp < 0 && object != END) return Result.NONE;
                receipt = tick;
                receiptMillis = lapMillis(text);
                return new Result(Set.of(), conclude(tick));
            }
            if (o instanceof Observation.XpGain) {
                Observation.XpGain xp = (Observation.XpGain)o;
                // The chest: Thieving XP that follows a click on it is a positive open; the click alone never is.
                // Only in a course context: a recent claimed obstacle. A chest click alone never starts or feeds a session.
                if ("Thieving".equals(xp.skill()) && chestClick >= 0 && tick >= chestClick && lastMatch >= 0 && tick - lastMatch <= CONTEXT_WINDOW) {
                    chestClick = -1;
                    chestOpens++; lapChest++; chestXp += xp.delta();
                    lastCourse = tick;
                    rewardXp = tick;
                    return new Result(Set.of(SignalKind.XP), reward(tick), xp);
                }
                if (!"Agility".equals(xp.skill())) return Result.NONE;
                if (click < 0 || tick < click) { stray(xp, tick); return Result.NONE; }
                int matched = object;
                long since = tick - click;
                click = -1; object = 0;
                recentCourseAction = true;
                completedTraversals++;
                if (matched >= FIRST_FAST_VARIANT && matched <= LAST_FAST_VARIANT) {
                    fastObstacles++;
                    fastTicks += since;
                } else if (SLOW_GAPS.contains(matched)) {
                    slowGaps++;
                    slowTicks += since;
                }
                lapXp += xp.delta();
                lastMatch = tick; lastCourse = tick;
                if (matched == END) finishXp = tick;
                return new Result(Set.of(SignalKind.XP, SignalKind.PRESENCE), conclude(tick), xp);
            }
            return Result.NONE;
        }

        private Result observeTreasure(Observation.Inventory inventory) {
            int held = inventory.counts().getOrDefault(SUNKEN_TREASURE, 0);
            int before = treasureHeld;
            treasureHeld = held;
            if (before < 0 || chestClick < 0 && rewardXp < 0) return Result.NONE;
            if (held < before) clearReward();
            if (held <= before) return Result.NONE;
            rewardQuantity = held - before;
            rewardRise = inventory.tick();
            return new Result(Set.of(), reward(inventory.tick()));
        }

        private List<Resolution> reward(long tick) {
            if (rewardXp < 0 || rewardRise < 0 || Math.abs(rewardRise - rewardXp) > REWARD_WINDOW) return List.of();
            Resolution verified = new Resolution(ResolutionType.LOOT, SUNKEN_TREASURE, rewardQuantity, tick);
            clearReward();
            return List.of(verified);
        }

        private void clearReward() {
            rewardRise = -1;
            rewardXp = -1;
            rewardQuantity = 0;
        }

        private void stray(Observation.XpGain xp, long tick) {
            if (lastCourse < 0 || tick - lastCourse > CONTEXT_WINDOW) return;
            String reason = lastMatch >= 0 && tick - lastMatch <= CHAIN_WINDOW ? "follows a claimed obstacle (possible chained auto-complete)"
                : lastCancel >= 0 && lastCancel >= lastExpired && tick - lastCancel <= CONTEXT_WINDOW ? "after a non-course click cancelled the pending one"
                : lastExpired >= 0 && tick - lastExpired <= CONTEXT_WINDOW ? "the course click expired before XP arrived"
                : "no pending course click";
            strayCount++; strayXp += xp.delta();
            strays.addLast(new Stray(tick, xp.delta(), lastObject, reason));
            while (strays.size() > STRAY_KEEP) strays.removeFirst();
        }

        private List<Resolution> conclude(long tick) {
            if (finishXp < 0 || receipt < 0 || Math.abs(finishXp - receipt) > FINISH_WINDOW) return List.of();
            finishXp = -1; receipt = -1;
            laps++;
            long ticks = lapStart >= 0 ? Math.max(0, tick - lapStart) : 0;
            courseTicks += ticks;
            if (receiptMillis >= 0) {
                timedLaps++; timedLapMillis += receiptMillis;
                if (bestLapMillis < 0 || receiptMillis < bestLapMillis) bestLapMillis = receiptMillis;
            }
            history.addLast(new Lap(laps, receiptMillis, lapXp, lapClicks, ticks, lapChest, tick));
            while (history.size() > HISTORY_KEEP) history.removeFirst();
            lapStart = -1; lapXp = 0; lapClicks = 0; lapChest = 0; receiptMillis = -1;
            return List.of(new Resolution(ResolutionType.COUNT, LAPS, 1, tick));
        }
        // Only true for the observation currently being resolved, never an idle scene keepalive.
        public boolean present() { return recentCourseAction; }
        /**
         * A course click is waiting for its Agility XP: low-intensity obstacles run 18-38 s on their own after the
         * click. Bounded by CLICK_WINDOW; cleared by the matching XP, any other object click, a bank, hop or flush.
         */
        public boolean traversing(long tick) { return click >= 0 && tick >= click && tick - click <= CLICK_WINDOW; }
        public Object detail(long tick) { return new CourseDetail(this, tick); }
        /** A bank: pending pairings close and an unfinished lap is reported as partial, never counted. */
        private void reset() {
            click = -1; object = 0; finishXp = -1; receipt = -1; recentCourseAction = false; chestClick = -1; receiptMillis = -1;
            lastCourse = -1; lastMatch = -1; lastExpired = -1; lastCancel = -1; lastObject = 0;
            rebaseline();
            abandonLap();
        }
        public void interrupt() { reset(); }
        private void abandonLap() {
            if (lapStart < 0) return;
            partialLaps++;
            lapStart = -1; lapXp = 0; lapClicks = 0; lapChest = 0; receiptMillis = -1;
        }
        /**
         * The engine flushes and rebaselines on every pause, including the loading screens the course itself triggers.
         * A lap and its pending obstacle survive local loading; a hard interruption explicitly cancels them.
         * The click still expires after CLICK_WINDOW. Nothing here depends on carried items.
         */
        public List<Resolution> flush() { recentCourseAction = false; return List.of(); }
        public void rebaseline() {
            recentCourseAction = false;
            treasureHeld = -1;
            clearReward();
        }
    }
}
