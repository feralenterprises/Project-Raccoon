package gg.feral.burrow.core.activity;

import java.util.List;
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
    static final int CLICK_WINDOW = 75;
    private static final int FINISH_WINDOW = 3;
    private static final Set<Integer> OBSTACLES = Set.of(
        63570,63571,63572,63573,63574,63575,63576,63577,63578,63579,63580,63581,63582,
        END,63584,63585,63586,63587,63588,63589,63590,63591,63592,63593,63594,63595,63596);
    private static final Pattern LAP = Pattern.compile("^Lap duration:\\s*(?:@\\w+@)?(?:[0-9]{1,2}:)?[0-9]{1,2}:[0-5][0-9](?:\\.[0-9]{1,2})?(?=\\s|[.,!]|$).*");

    public String id() { return ID; }
    public String displayName() { return "Prison of Ræun"; }
    public int iconItemId() { return 11849; }
    public Set<String> attributableSkills() { return Set.of("Agility"); }
    public boolean gathers() { return false; }
    public String unitLabel() { return "Laps"; }
    public String itemLabel(int key) { return key == LAPS ? "Laps" : null; }
    public boolean logs(int key) { return key == LAPS; }
    public Tracker newTracker() { return new CourseTracker(); }

    public static boolean isLapReceipt(String text) {
        return text != null && LAP.matcher(text.replaceAll("<[^>]*>", "").trim()).matches();
    }

    private static final class CourseTracker implements Tracker {
        private long click = -1, finishXp = -1, receipt = -1;
        private int object;
        private boolean recentCourseAction;
        public Result observe(Observation o, boolean transfer) {
            long tick = o.tick();
            recentCourseAction = false;
            if (transfer || (o instanceof Observation.Bank && ((Observation.Bank)o).open())) {
                reset(); return Result.NONE;
            }
            if (click >= 0 && tick - click > CLICK_WINDOW) { click = -1; object = 0; }
            if (finishXp >= 0 && tick - finishXp > FINISH_WINDOW) finishXp = -1;
            if (receipt >= 0 && tick - receipt > FINISH_WINDOW) receipt = -1;
            if (o instanceof Observation.RaeunClick) {
                int id = ((Observation.RaeunClick)o).objectId();
                click = OBSTACLES.contains(id) ? tick : -1;
                object = click >= 0 ? id : 0;
                // A fresh final interaction is a new attempt, never a second count for old evidence.
                if (id == END) { finishXp = -1; receipt = -1; }
                // The player's own click on a course object is evidence of activity at this tick (keep-alive only:
                // it never starts or promotes a session). Any other object click cancels the pending traversal.
                return click >= 0 ? new Result(Set.of(SignalKind.KEEPALIVE), List.of()) : Result.NONE;
            }
            if (o instanceof Observation.RaeunLapReceipt) {
                if (!isLapReceipt(((Observation.RaeunLapReceipt)o).text())) return Result.NONE;
                if (finishXp < 0 && object != END) return Result.NONE;
                receipt = tick;
                return new Result(Set.of(), conclude(tick));
            }
            if (o instanceof Observation.XpGain) {
                Observation.XpGain xp = (Observation.XpGain)o;
                if (!"Agility".equals(xp.skill()) || click < 0 || tick < click) return Result.NONE;
                int matched = object;
                click = -1; object = 0;
                recentCourseAction = true;
                if (matched == END) finishXp = tick;
                return new Result(Set.of(SignalKind.XP, SignalKind.PRESENCE), conclude(tick), xp);
            }
            return Result.NONE;
        }
        private List<Resolution> conclude(long tick) {
            if (finishXp < 0 || receipt < 0 || Math.abs(finishXp - receipt) > FINISH_WINDOW) return List.of();
            finishXp = -1; receipt = -1;
            return List.of(new Resolution(ResolutionType.COUNT, LAPS, 1, tick));
        }
        // Only true for the observation currently being resolved, never an idle scene keepalive.
        public boolean present() { return recentCourseAction; }
        /**
         * A course click is waiting for its Agility XP: low-intensity obstacles run 18-38 s on their own after the
         * click. Bounded by CLICK_WINDOW; cleared by the matching XP, any other object click, a bank, hop or flush.
         */
        public boolean traversing(long tick) { return click >= 0 && tick >= click && tick - click <= CLICK_WINDOW; }
        private void reset() { click = -1; object = 0; finishXp = -1; receipt = -1; recentCourseAction = false; }
        public List<Resolution> flush() { reset(); return List.of(); }
        public void rebaseline() { reset(); }
    }
}
