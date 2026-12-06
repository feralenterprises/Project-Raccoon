package gg.feral.burrow.core.activity;

import gg.feral.burrow.core.activity.ActivitySession.Detection;
import gg.feral.burrow.core.activity.ActivitySession.EndReason;
import gg.feral.burrow.core.activity.ActivitySession.State;
import gg.feral.burrow.core.activity.ActivitySession.SuspendReason;
import java.util.List;
import java.util.Map;

/**
 * CA-BUILD-01: the immutable picture a UI renders. The UI interprets no game data: every number arrives with its
 * {@link Evidence}. Durations are derived from game ticks (0.6 s each), never wall-clock.
 *
 * <p>{@code activeSeconds} is time spent working; {@code bankingSeconds} is time spent on completed bank trips
 * (bank opened until the activity resumed). {@code rateSeconds} is the time base the per-hour figures use and
 * {@code rateBasis} says in words what that time base is. {@code bankOpen}: a bank or deposit box is open right now
 * (a BANKING suspension continues after it closes, until the activity resumes or expires).
 */
public final class CurrentActivitySnapshot {
	private final String sessionId;
	private final String activityId;
	private final String displayName;
	private final int iconItemId;
	private final State state;
	private final SuspendReason suspendReason;
	private final EndReason endReason;
	private final Detection detection;
	private final long activeSeconds;
	private final long elapsedSeconds;
	private final long bankingSeconds;
	private final long rateSeconds;
	private final String rateBasis;
	private final boolean bankOpen;
	private final XpSection xp;
	private final List<Metric> details;
	private final Trip.Summary currentTrip;
	private final int tripCount;
	private final List<Assignment> assignments;
	private final List<String> notices;
	private final Goal goal;
	private final List<Rare> rares;
	private final List<Drop> loot;
	private final Fact estimatedValue;
	private final Fact valuePerHour;
	private final List<Event> timeline;
	private final RaeunAdapter.CourseDetail course;
	public String sessionId() { return sessionId; }
	public String activityId() { return activityId; }
	public String displayName() { return displayName; }
	public int iconItemId() { return iconItemId; }
	public State state() { return state; }
	public SuspendReason suspendReason() { return suspendReason; }
	public EndReason endReason() { return endReason; }
	public Detection detection() { return detection; }
	/** Game-tick span from session start through its last observed or terminal tick, or -1 when unknown. */
	public long elapsedSeconds() { return elapsedSeconds; }
	public long activeSeconds() { return activeSeconds; }
	public long bankingSeconds() { return bankingSeconds; }
	public long rateSeconds() { return rateSeconds; }
	public String rateBasis() { return rateBasis; }
	public boolean bankOpen() { return bankOpen; }
	public XpSection xp() { return xp; }
	public List<Metric> details() { return details; }
	public Trip.Summary currentTrip() { return currentTrip; }
	public int tripCount() { return tripCount; }
	public List<Assignment> assignments() { return assignments; }
	public List<String> notices() { return notices; }
	public Goal goal() { return goal; }
	public List<Rare> rares() { return rares; }
	public List<Drop> loot() { return loot; }
	public long lootQuantity(int itemId) {
		return loot.stream().filter(drop -> drop.itemId() == itemId).mapToLong(Drop::quantity).findFirst().orElse(0L);
	}
	public Fact estimatedValue() { return estimatedValue; }
	public Fact valuePerHour() { return valuePerHour; }
	public List<Event> timeline() { return timeline; }
	public RaeunAdapter.CourseDetail course() { return course; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof CurrentActivitySnapshot)) return false;
		CurrentActivitySnapshot o = (CurrentActivitySnapshot) other;
		return java.util.Objects.equals(sessionId, o.sessionId) && java.util.Objects.equals(activityId, o.activityId) && java.util.Objects.equals(displayName, o.displayName) && iconItemId == o.iconItemId && java.util.Objects.equals(state, o.state) && java.util.Objects.equals(suspendReason, o.suspendReason) && java.util.Objects.equals(endReason, o.endReason) && java.util.Objects.equals(detection, o.detection) && activeSeconds == o.activeSeconds && elapsedSeconds == o.elapsedSeconds && bankingSeconds == o.bankingSeconds && rateSeconds == o.rateSeconds && java.util.Objects.equals(rateBasis, o.rateBasis) && bankOpen == o.bankOpen && java.util.Objects.equals(xp, o.xp) && java.util.Objects.equals(details, o.details) && java.util.Objects.equals(currentTrip, o.currentTrip) && tripCount == o.tripCount && java.util.Objects.equals(assignments, o.assignments) && java.util.Objects.equals(notices, o.notices) && java.util.Objects.equals(goal, o.goal) && java.util.Objects.equals(rares, o.rares) && java.util.Objects.equals(loot, o.loot) && java.util.Objects.equals(estimatedValue, o.estimatedValue) && java.util.Objects.equals(valuePerHour, o.valuePerHour) && java.util.Objects.equals(timeline, o.timeline) && java.util.Objects.equals(course, o.course);
	}
	@Override public int hashCode() { return java.util.Objects.hash(sessionId, activityId, displayName, iconItemId, state, suspendReason, endReason, detection, activeSeconds, elapsedSeconds, bankingSeconds, rateSeconds, rateBasis, bankOpen, xp, details, currentTrip, tripCount, assignments, notices, goal, rares, loot, estimatedValue, valuePerHour, timeline, course); }
	@Override public String toString() { return "CurrentActivitySnapshot[" + "sessionId=" + sessionId + ", " + "activityId=" + activityId + ", " + "displayName=" + displayName + ", " + "iconItemId=" + iconItemId + ", " + "state=" + state + ", " + "suspendReason=" + suspendReason + ", " + "endReason=" + endReason + ", " + "detection=" + detection + ", " + "activeSeconds=" + activeSeconds + ", " + "bankingSeconds=" + bankingSeconds + ", " + "rateSeconds=" + rateSeconds + ", " + "rateBasis=" + rateBasis + ", " + "bankOpen=" + bankOpen + ", " + "xp=" + xp + ", " + "details=" + details + ", " + "currentTrip=" + currentTrip + ", " + "tripCount=" + tripCount + ", " + "assignments=" + assignments + ", " + "notices=" + notices + ", " + "goal=" + goal + ", " + "rares=" + rares + ", " + "loot=" + loot + ", " + "estimatedValue=" + estimatedValue + ", " + "valuePerHour=" + valuePerHour + ", " + "timeline=" + timeline + "]"; }

    public CurrentActivitySnapshot(String sessionId, String activityId, String displayName, int iconItemId, State state, SuspendReason suspendReason, EndReason endReason, Detection detection, long activeSeconds, long bankingSeconds, long rateSeconds, String rateBasis, boolean bankOpen, XpSection xp, List<Metric> details, Trip.Summary currentTrip, int tripCount, List<Assignment> assignments, List<String> notices, Goal goal, List<Rare> rares, List<Drop> loot, Fact estimatedValue, Fact valuePerHour, List<Event> timeline, RaeunAdapter.CourseDetail course) {
        this(sessionId, activityId, displayName, iconItemId, state, suspendReason, endReason, detection,
            activeSeconds, bankingSeconds, rateSeconds, rateBasis, bankOpen, xp, details, currentTrip,
            tripCount, assignments, notices, goal, rares, loot, estimatedValue, valuePerHour, timeline, course, -1);
    }

    public CurrentActivitySnapshot(String sessionId, String activityId, String displayName, int iconItemId, State state, SuspendReason suspendReason, EndReason endReason, Detection detection, long activeSeconds, long bankingSeconds, long rateSeconds, String rateBasis, boolean bankOpen, XpSection xp, List<Metric> details, Trip.Summary currentTrip, int tripCount, List<Assignment> assignments, List<String> notices, Goal goal, List<Rare> rares, List<Drop> loot, Fact estimatedValue, Fact valuePerHour, List<Event> timeline, RaeunAdapter.CourseDetail course, long elapsedSeconds) {
        rares = List.copyOf(rares);
        loot = List.copyOf(loot);
        timeline = List.copyOf(timeline);
        details = List.copyOf(details);
        assignments = List.copyOf(assignments);
        notices = List.copyOf(notices);
		this.sessionId = sessionId;
		this.activityId = activityId;
		this.displayName = displayName;
		this.iconItemId = iconItemId;
		this.state = state;
		this.suspendReason = suspendReason;
		this.endReason = endReason;
		this.detection = detection;
		this.activeSeconds = activeSeconds;
		this.elapsedSeconds = elapsedSeconds;
		this.bankingSeconds = bankingSeconds;
		this.rateSeconds = rateSeconds;
		this.rateBasis = rateBasis;
		this.bankOpen = bankOpen;
		this.xp = xp;
		this.details = details;
		this.currentTrip = currentTrip;
		this.tripCount = tripCount;
		this.assignments = assignments;
		this.notices = notices;
		this.goal = goal;
		this.rares = rares;
		this.loot = loot;
		this.estimatedValue = estimatedValue;
		this.valuePerHour = valuePerHour;
		this.timeline = timeline;
		this.course = course;
	}

    /**
     * A player-set target for one count. {@code current} carries the count's own evidence (a partial count means
     * progress is at least this). {@code secondsLeft} is ESTIMATED from the current rate, or unavailable while the
     * rate is warming up, or NOT_APPLICABLE once reached.
     */
    public static final class Goal {
	private final String key;
	private final String label;
	private final long target;
	private final Fact current;
	private final Fact secondsLeft;
	public Goal(String key, String label, long target, Fact current, Fact secondsLeft) {
		this.key = key;
		this.label = label;
		this.target = target;
		this.current = current;
		this.secondsLeft = secondsLeft;
	}
	public String key() { return key; }
	public String label() { return label; }
	public long target() { return target; }
	public Fact current() { return current; }
	public Fact secondsLeft() { return secondsLeft; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Goal)) return false;
		Goal o = (Goal) other;
		return java.util.Objects.equals(key, o.key) && java.util.Objects.equals(label, o.label) && target == o.target && java.util.Objects.equals(current, o.current) && java.util.Objects.equals(secondsLeft, o.secondsLeft);
	}
	@Override public int hashCode() { return java.util.Objects.hash(key, label, target, current, secondsLeft); }
	@Override public String toString() { return "Goal[" + "key=" + key + ", " + "label=" + label + ", " + "target=" + target + ", " + "current=" + current + ", " + "secondsLeft=" + secondsLeft + "]"; }

        public boolean reached() { return current.present() && current.value() >= target; }
    }

    /** A rare for this activity: always listed, count may be zero. {@code goal} when it is the player's goal. */
    public static final class Rare {
	private final int itemId;
	private final String label;
	private final long count;
	private final boolean goal;
	public Rare(int itemId, String label, long count, boolean goal) {
		this.itemId = itemId;
		this.label = label;
		this.count = count;
		this.goal = goal;
	}
	public int itemId() { return itemId; }
	public String label() { return label; }
	public long count() { return count; }
	public boolean goal() { return goal; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Rare)) return false;
		Rare o = (Rare) other;
		return itemId == o.itemId && java.util.Objects.equals(label, o.label) && count == o.count && goal == o.goal;
	}
	@Override public int hashCode() { return java.util.Objects.hash(itemId, label, count, goal); }
	@Override public String toString() { return "Rare[" + "itemId=" + itemId + ", " + "label=" + label + ", " + "count=" + count + ", " + "goal=" + goal + "]"; }
}
    /** One NPC loot line this session. {@code value} is ESTIMATED (price x quantity) or UNAVAILABLE. */
    public static final class Drop {
	private final int itemId;
	private final String label;
	private final long quantity;
	private final Fact value;
	public Drop(int itemId, String label, long quantity, Fact value) {
		this.itemId = itemId;
		this.label = label;
		this.quantity = quantity;
		this.value = value;
	}
	public int itemId() { return itemId; }
	public String label() { return label; }
	public long quantity() { return quantity; }
	public Fact value() { return value; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Drop)) return false;
		Drop o = (Drop) other;
		return itemId == o.itemId && java.util.Objects.equals(label, o.label) && quantity == o.quantity && java.util.Objects.equals(value, o.value);
	}
	@Override public int hashCode() { return java.util.Objects.hash(itemId, label, quantity, value); }
	@Override public String toString() { return "Drop[" + "itemId=" + itemId + ", " + "label=" + label + ", " + "quantity=" + quantity + ", " + "value=" + value + "]"; }
}
    /** A timeline entry: seconds since the session started, and what happened. */
    public static final class Event {
	private final long secondsIn;
	private final String text;
	public Event(long secondsIn, String text) {
		this.secondsIn = secondsIn;
		this.text = text;
	}
	public long secondsIn() { return secondsIn; }
	public String text() { return text; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Event)) return false;
		Event o = (Event) other;
		return secondsIn == o.secondsIn && java.util.Objects.equals(text, o.text);
	}
	@Override public int hashCode() { return java.util.Objects.hash(secondsIn, text); }
	@Override public String toString() { return "Event[" + "secondsIn=" + secondsIn + ", " + "text=" + text + "]"; }
}

    /** One row. {@code itemId} is 0 when the row is not an item. {@code perHour} may be unavailable. */
    public static final class Metric {
	private final String key;
	private final String label;
	private final int itemId;
	private final Fact value;
	private final Fact perHour;
	public Metric(String key, String label, int itemId, Fact value, Fact perHour) {
		this.key = key;
		this.label = label;
		this.itemId = itemId;
		this.value = value;
		this.perHour = perHour;
	}
	public String key() { return key; }
	public String label() { return label; }
	public int itemId() { return itemId; }
	public Fact value() { return value; }
	public Fact perHour() { return perHour; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Metric)) return false;
		Metric o = (Metric) other;
		return java.util.Objects.equals(key, o.key) && java.util.Objects.equals(label, o.label) && itemId == o.itemId && java.util.Objects.equals(value, o.value) && java.util.Objects.equals(perHour, o.perHour);
	}
	@Override public int hashCode() { return java.util.Objects.hash(key, label, itemId, value, perHour); }
	@Override public String toString() { return "Metric[" + "key=" + key + ", " + "label=" + label + ", " + "itemId=" + itemId + ", " + "value=" + value + ", " + "perHour=" + perHour + "]"; }
}

    /**
     * {@code unattributed}: XP in the activity's own skill that arrived with no activity signal next to it (an XP
     * lamp, a source TPT cannot see). An accepted XP gain proves the XP, not where it came from, so it is shown
     * apart and never added. {@code otherDuringActivity}: XP in skills the activity does not train.
     */
    public static final class XpSection {
	private final boolean feedAvailable;
	private final String feedReason;
	private final List<SkillXp> skills;
	private final Map<String, Long> unattributed;
	private final Map<String, Long> otherDuringActivity;
	public boolean feedAvailable() { return feedAvailable; }
	public String feedReason() { return feedReason; }
	public List<SkillXp> skills() { return skills; }
	public Map<String, Long> unattributed() { return unattributed; }
	public Map<String, Long> otherDuringActivity() { return otherDuringActivity; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof XpSection)) return false;
		XpSection o = (XpSection) other;
		return feedAvailable == o.feedAvailable && java.util.Objects.equals(feedReason, o.feedReason) && java.util.Objects.equals(skills, o.skills) && java.util.Objects.equals(unattributed, o.unattributed) && java.util.Objects.equals(otherDuringActivity, o.otherDuringActivity);
	}
	@Override public int hashCode() { return java.util.Objects.hash(feedAvailable, feedReason, skills, unattributed, otherDuringActivity); }
	@Override public String toString() { return "XpSection[" + "feedAvailable=" + feedAvailable + ", " + "feedReason=" + feedReason + ", " + "skills=" + skills + ", " + "unattributed=" + unattributed + ", " + "otherDuringActivity=" + otherDuringActivity + "]"; }

        public XpSection(boolean feedAvailable, String feedReason, List<SkillXp> skills, Map<String, Long> unattributed, Map<String, Long> otherDuringActivity) {
            feedReason = feedReason == null ? "" : feedReason;
            skills = List.copyOf(skills);
            unattributed = Map.copyOf(unattributed);
            otherDuringActivity = Map.copyOf(otherDuringActivity);
		this.feedAvailable = feedAvailable;
		this.feedReason = feedReason;
		this.skills = skills;
		this.unattributed = unattributed;
		this.otherDuringActivity = otherDuringActivity;
	}
    }

    /** {@code drops} counts accepted XP gains. It is not an action count. */
    public static final class SkillXp {
	private final String skill;
	private final Fact activityXp;
	private final Fact xpPerHour;
	private final Fact drops;
	private final Fact currentLevel;
	private final Fact xpToNextLevel;
	private final Fact progressPercent;
	private final Fact secondsToNextLevel;
	public SkillXp(String skill, Fact activityXp, Fact xpPerHour, Fact drops, Fact currentLevel, Fact xpToNextLevel, Fact progressPercent, Fact secondsToNextLevel) {
		this.skill = skill;
		this.activityXp = activityXp;
		this.xpPerHour = xpPerHour;
		this.drops = drops;
		this.currentLevel = currentLevel;
		this.xpToNextLevel = xpToNextLevel;
		this.progressPercent = progressPercent;
		this.secondsToNextLevel = secondsToNextLevel;
	}
	public String skill() { return skill; }
	public Fact activityXp() { return activityXp; }
	public Fact xpPerHour() { return xpPerHour; }
	public Fact drops() { return drops; }
	public Fact currentLevel() { return currentLevel; }
	public Fact xpToNextLevel() { return xpToNextLevel; }
	public Fact progressPercent() { return progressPercent; }
	public Fact secondsToNextLevel() { return secondsToNextLevel; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof SkillXp)) return false;
		SkillXp o = (SkillXp) other;
		return java.util.Objects.equals(skill, o.skill) && java.util.Objects.equals(activityXp, o.activityXp) && java.util.Objects.equals(xpPerHour, o.xpPerHour) && java.util.Objects.equals(drops, o.drops) && java.util.Objects.equals(currentLevel, o.currentLevel) && java.util.Objects.equals(xpToNextLevel, o.xpToNextLevel) && java.util.Objects.equals(progressPercent, o.progressPercent) && java.util.Objects.equals(secondsToNextLevel, o.secondsToNextLevel);
	}
	@Override public int hashCode() { return java.util.Objects.hash(skill, activityXp, xpPerHour, drops, currentLevel, xpToNextLevel, progressPercent, secondsToNextLevel); }
	@Override public String toString() { return "SkillXp[" + "skill=" + skill + ", " + "activityXp=" + activityXp + ", " + "xpPerHour=" + xpPerHour + ", " + "drops=" + drops + ", " + "currentLevel=" + currentLevel + ", " + "xpToNextLevel=" + xpToNextLevel + ", " + "progressPercent=" + progressPercent + ", " + "secondsToNextLevel=" + secondsToNextLevel + "]"; }
}

    public boolean inactive() { return state == State.INACTIVE; }

    public Metric detail(String key) {
        for (Metric m : details) if (m.key().equals(key)) return m;
        return null;
    }

    public SkillXp skill(String name) {
        for (SkillXp s : xp.skills()) if (s.skill().equals(name)) return s;
        return null;
    }

    /** No tracked activity. Assignments are still reported: they do not depend on a session. */
    public static CurrentActivitySnapshot inactive(boolean feedAvailable, String feedReason,
                                                   List<Assignment> assignments) {
        return new CurrentActivitySnapshot("", "", "", 0, State.INACTIVE, SuspendReason.NONE, EndReason.NONE,
            Detection.CANDIDATE, 0, 0, 0, "", false, new XpSection(feedAvailable, feedReason, List.of(), Map.of(), Map.of()),
            List.of(), null, 0, assignments, List.of(), null, List.of(), List.of(),
            Fact.unavailable("Nothing tracked"), Fact.unavailable("Nothing tracked"), List.of(), null);
    }
}
