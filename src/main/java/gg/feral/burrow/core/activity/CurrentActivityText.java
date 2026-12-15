package gg.feral.burrow.core.activity;

import gg.feral.burrow.core.activity.ActivitySession.State;
import gg.feral.burrow.core.activity.CurrentActivitySnapshot.Metric;
import gg.feral.burrow.core.activity.CurrentActivitySnapshot.SkillXp;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * CA-BUILD-02: turns a {@link CurrentActivitySnapshot} into the words a minimal sidebar view shows. Pure Java,
 * no Swing, so the wording and the evidence tags are unit-tested. The view only draws these rows.
 *
 * <p>Tag vocabulary (never upgraded on the way to the screen): empty = observed; "at least" = partial lower
 * bound; "est." = arithmetic projection; any other tag is the reason a value is missing or set aside.
 */
public final class CurrentActivityText {
    private CurrentActivityText() {}

    public static final String ACTIVE_TIME = "Active time";
    public static final String AT_LEAST = "at least", ESTIMATE = "est.", NOT_COUNTED = "not counted";
    /** Shown instead of a number TPT does not have. */
    public static final String DASH = "—";

    /** {@code itemId} is 0 unless the row is an item. {@code indent} marks a breakdown row under a total. */
    public static final class Row {
	private final String label;
	private final String value;
	private final String tag;
	private final int itemId;
	private final boolean indent;
	public Row(String label, String value, String tag, int itemId, boolean indent) {
		this.label = label;
		this.value = value;
		this.tag = tag;
		this.itemId = itemId;
		this.indent = indent;
	}
	public String label() { return label; }
	public String value() { return value; }
	public String tag() { return tag; }
	public int itemId() { return itemId; }
	public boolean indent() { return indent; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Row)) return false;
		Row o = (Row) other;
		return java.util.Objects.equals(label, o.label) && java.util.Objects.equals(value, o.value) && java.util.Objects.equals(tag, o.tag) && itemId == o.itemId && indent == o.indent;
	}
	@Override public int hashCode() { return java.util.Objects.hash(label, value, tag, itemId, indent); }
	@Override public String toString() { return "Row[" + "label=" + label + ", " + "value=" + value + ", " + "tag=" + tag + ", " + "itemId=" + itemId + ", " + "indent=" + indent + "]"; }
}

    /**
     * {@code visible} false means no activity is tracked. {@link #HIDDEN} (signed out) has no button text;
     * {@link #IDLE} (signed in, nothing tracked) keeps the button so the view is always reachable.
     */
    /** A count the player may set a goal for: {@code key} is the snapshot metric key. */
    public static final class GoalChoice {
	private final String key;
	private final String label;
	public GoalChoice(String key, String label) {
		this.key = key;
		this.label = label;
	}
	public String key() { return key; }
	public String label() { return label; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof GoalChoice)) return false;
		GoalChoice o = (GoalChoice) other;
		return java.util.Objects.equals(key, o.key) && java.util.Objects.equals(label, o.label);
	}
	@Override public int hashCode() { return java.util.Objects.hash(key, label); }
	@Override public String toString() { return "GoalChoice[" + "key=" + key + ", " + "label=" + label + "]"; }
}

    /** An item to draw with its in-game sprite: a rare (count may be 0) or a notable drop. */
    public static final class Icon {
	private final int itemId;
	private final String label;
	private final String value;
	private final boolean highlight;
	public Icon(int itemId, String label, String value, boolean highlight) {
		this.itemId = itemId;
		this.label = label;
		this.value = value;
		this.highlight = highlight;
	}
	public int itemId() { return itemId; }
	public String label() { return label; }
	public String value() { return value; }
	public boolean highlight() { return highlight; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Icon)) return false;
		Icon o = (Icon) other;
		return itemId == o.itemId && java.util.Objects.equals(label, o.label) && java.util.Objects.equals(value, o.value) && highlight == o.highlight;
	}
	@Override public int hashCode() { return java.util.Objects.hash(itemId, label, value, highlight); }
	@Override public String toString() { return "Icon[" + "itemId=" + itemId + ", " + "label=" + label + ", " + "value=" + value + ", " + "highlight=" + highlight + "]"; }
}

    /**
     * {@code iconItemId}: the activity's own item sprite. {@code rares}: every rare for the activity, zero included,
     * the player's goal highlighted. {@code drops}: loot lines worth showing (estimated value). {@code timeline}:
     * "m:ss text" lines, oldest first.
     */
    public static final class View {
	private final boolean visible;
	private final String banner;
	private final String title;
	private final String state;
	private final List<Row> rows;
	private final String rateBasis;
	private final List<String> notes;
	private final List<GoalChoice> goalChoices;
	private final boolean hasGoal;
	private final int iconItemId;
	private final List<Icon> rares;
	private final List<Icon> drops;
	private final List<String> timeline;
	public boolean visible() { return visible; }
	public String banner() { return banner; }
	public String title() { return title; }
	public String state() { return state; }
	public List<Row> rows() { return rows; }
	public String rateBasis() { return rateBasis; }
	public List<String> notes() { return notes; }
	public List<GoalChoice> goalChoices() { return goalChoices; }
	public boolean hasGoal() { return hasGoal; }
	public int iconItemId() { return iconItemId; }
	public List<Icon> rares() { return rares; }
	public List<Icon> drops() { return drops; }
	public List<String> timeline() { return timeline; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof View)) return false;
		View o = (View) other;
		return visible == o.visible && java.util.Objects.equals(banner, o.banner) && java.util.Objects.equals(title, o.title) && java.util.Objects.equals(state, o.state) && java.util.Objects.equals(rows, o.rows) && java.util.Objects.equals(rateBasis, o.rateBasis) && java.util.Objects.equals(notes, o.notes) && java.util.Objects.equals(goalChoices, o.goalChoices) && hasGoal == o.hasGoal && iconItemId == o.iconItemId && java.util.Objects.equals(rares, o.rares) && java.util.Objects.equals(drops, o.drops) && java.util.Objects.equals(timeline, o.timeline);
	}
	@Override public int hashCode() { return java.util.Objects.hash(visible, banner, title, state, rows, rateBasis, notes, goalChoices, hasGoal, iconItemId, rares, drops, timeline); }
	@Override public String toString() { return "View[" + "visible=" + visible + ", " + "banner=" + banner + ", " + "title=" + title + ", " + "state=" + state + ", " + "rows=" + rows + ", " + "rateBasis=" + rateBasis + ", " + "notes=" + notes + ", " + "goalChoices=" + goalChoices + ", " + "hasGoal=" + hasGoal + ", " + "iconItemId=" + iconItemId + ", " + "rares=" + rares + ", " + "drops=" + drops + ", " + "timeline=" + timeline + "]"; }

        public View(boolean visible, String banner, String title, String state, List<Row> rows, String rateBasis, List<String> notes, List<GoalChoice> goalChoices, boolean hasGoal, int iconItemId, List<Icon> rares, List<Icon> drops, List<String> timeline) {
            rows = List.copyOf(rows); notes = List.copyOf(notes); goalChoices = List.copyOf(goalChoices);
            rares = List.copyOf(rares); drops = List.copyOf(drops); timeline = List.copyOf(timeline);
		this.visible = visible;
		this.banner = banner;
		this.title = title;
		this.state = state;
		this.rows = rows;
		this.rateBasis = rateBasis;
		this.notes = notes;
		this.goalChoices = goalChoices;
		this.hasGoal = hasGoal;
		this.iconItemId = iconItemId;
		this.rares = rares;
		this.drops = drops;
		this.timeline = timeline;
	}
        public View(boolean visible, String banner, String title, String state, List<Row> rows, String rateBasis,
                    List<String> notes) {
            this(visible, banner, title, state, rows, rateBasis, notes, List.of(), false, 0, List.of(), List.of(), List.of());
        }
        public View(boolean visible, String banner, String title, String state, List<Row> rows, String rateBasis,
                    List<String> notes, List<GoalChoice> goalChoices, boolean hasGoal) {
            this(visible, banner, title, state, rows, rateBasis, notes, goalChoices, hasGoal, 0, List.of(), List.of(), List.of());
        }
        public static final View HIDDEN = new View(false, "", "", "", List.of(), "", List.of());
        public static final View IDLE = new View(false, "CURRENT ACTIVITY \u00b7 none yet", "", "", List.of(), "", List.of());
        public Row row(String label) {
            for (Row r : rows) if (r.label().equals(label)) return r;
            return null;
        }
    }

    public static View of(CurrentActivitySnapshot s) {
        if (s == null) return View.HIDDEN;
        if (s.inactive()) return View.IDLE;
        List<Row> rows = new ArrayList<>();
        CurrentActivitySnapshot.Goal goal = s.goal();
        if (goal != null) {
            long have = goal.current().present() ? goal.current().value() : 0;
            String plus = goal.current().evidence() == Evidence.PARTIAL ? "+" : "";
            rows.add(new Row("Goal", number(goal.target()) + " " + goal.label().toLowerCase(Locale.ROOT), "", 0, false));
            rows.add(new Row("Progress", number(Math.min(have, goal.target())) + plus + " / " + number(goal.target())
                + " (" + Math.min(100, have * 100 / goal.target()) + "%)",
                goal.current().evidence() == Evidence.PARTIAL ? AT_LEAST : "", 0, true));
            Fact left = goal.secondsLeft();
            rows.add(goal.reached() ? new Row("Time left", "Goal reached", "", 0, true)
                : left.present() ? new Row("Time left", duration(left.value()), ESTIMATE, 0, true)
                : new Row("Time left", DASH, shortReason(left.note()), 0, true));
        }
        for (Assignment a : s.assignments()) {
            if (!a.adapterId().equals(s.activityId())) continue;
            rows.add(new Row("Task", a.label(), a.state() == Assignment.State.COMPLETED ? "complete" : "", 0, false));
            if (a.original().present() && a.remaining().present() && a.original().value() > 0) {
                long size = a.original().value(), done = Math.max(0, size - a.remaining().value());
                rows.add(new Row("Progress", number(done) + " / " + number(size) + " (" + (done * 100 / size) + "%)", "", 0, true));
            } else if (a.remaining().present()) rows.add(new Row("Left", number(a.remaining().value()), "", 0, true));
        }
        rows.add(new Row(ACTIVE_TIME, duration(s.activeSeconds()), "", 0, false));
        if (s.bankingSeconds() > 0 || s.tripCount() > 1)
            rows.add(new Row("Bank trips", duration(s.bankingSeconds()), (s.tripCount() - 1) + " completed", 0, false));
        if (s.bankingSeconds() > 0 || bankPause(s))
            rows.add(new Row("Rate time", duration(s.rateSeconds()), rateTimeTag(s), 0, false));

        Metric total = s.detail("gathered");
        String unit = total == null ? "Gathered" : total.label();
        if (total != null) {
            rows.add(row(unit, total.value(), 0, false));
            for (Metric m : s.details())
                if (m.key().startsWith("gathered:")) rows.add(row(m.label(), m.value(), m.itemId(), true));
            rows.add(row(unit + "/hr", total.perHour(), 0, false));
        }
        for (Metric m : s.details()) {
            if (m.key().startsWith("count:")) {
                rows.add(row(m.label(), m.value(), 0, false));
                if (m.perHour().present()) rows.add(row(m.label() + "/hr", m.perHour(), 0, true));
            } else if (m.key().startsWith("reading:")) {
                boolean time = BossAdapter.TIME_READINGS.contains(m.label());
                rows.add(new Row(m.label(), time ? gameTime(m.value().value()) : number(m.value().value()),
                    time ? "game" : "now", 0, false));
            }
        }
        // Cooking attempts are only complete when both message counters are observed.
        // This is a UI statistic, not a new tracking source or inferred burn event.
        if ("cooking".equals(s.activityId())) {
            Metric cooked = null, burnt = null;
            for (Metric metric : s.details()) {
                if (metric.key().startsWith("count:") && "Cooked".equals(metric.label())) cooked = metric;
                if (metric.key().startsWith("count:") && "Burnt".equals(metric.label())) burnt = metric;
            }
            if (cooked != null && burnt != null
                    && cooked.value().evidence() == Evidence.OBSERVED
                    && burnt.value().evidence() == Evidence.OBSERVED) {
                long successes = cooked.value().value(), failures = burnt.value().value();
                if (successes >= 0 && failures >= 0 && successes <= Long.MAX_VALUE - failures
                        && successes + failures > 0) {
                    rows.add(new Row("Burn rate", String.format(Locale.US, "%.1f%%",
                        failures * 100.0 / (successes + failures)), "of observed attempts", 0, false));
                }
            }
        }
        if (s.course() != null) {
            if (s.elapsedSeconds() >= 0) rows.add(new Row("Elapsed course time", duration(s.elapsedSeconds()), "", 0, false));
            var course = s.course();
            rows.add(new Row("XP-matched traversals", number(course.completedTraversals), "", 0, false));
            if (course.fastObstacles > 0) rows.add(new Row("Fast / advanced", number(course.fastObstacles)
                + " · " + duration(course.fastTicks * 3 / 5), "", 0, false));
            if (course.slowGaps > 0) rows.add(new Row("Slow gaps", number(course.slowGaps)
                + " · " + duration(course.slowTicks * 3 / 5), "", 0, false));
        }
        if (s.estimatedValue().present()) {
            rows.add(new Row("Est. value", gp(s.estimatedValue().value()), ESTIMATE, 0, false));
            if (s.valuePerHour().present()) rows.add(new Row("Value/hr", gp(s.valuePerHour().value()), ESTIMATE, 0, true));
        }
        Metric dropped = s.detail("dropped");
        // Counts every dropped item of this kind, including ones carried before this session began.
        if (dropped != null) rows.add(new Row(unit + " dropped", number(dropped.value().value()), "any", 0, false));

        for (SkillXp xp : s.xp().skills()) {
            rows.add(row(xp.skill() + " XP", xp.activityXp(), 0, false));
            rows.add(row("XP/hr", xp.xpPerHour(), 0, true));
            if (xp.currentLevel().present()) {
                String level = Long.toString(xp.currentLevel().value())
                    + (xp.progressPercent().present() ? " (" + xp.progressPercent().value() + "%)" : "");
                rows.add(new Row("Level", level, "", 0, true));
                // The engine already provides observed XP remaining. Do not derive it from ETA or XP/hr.
                if (xp.xpToNextLevel().evidence() != Evidence.NOT_APPLICABLE)
                    rows.add(row("XP left", xp.xpToNextLevel(), 0, true));
                Fact eta = xp.secondsToNextLevel();
                if (eta.evidence() != Evidence.NOT_APPLICABLE)
                    rows.add(eta.present() ? new Row("Next level in", duration(eta.value()), ESTIMATE, 0, true)
                        : new Row("Next level in", DASH, shortReason(eta.note()), 0, true));
            }
        }
        for (Map.Entry<String, Long> e : s.xp().unattributed().entrySet())
            rows.add(new Row("Unmatched " + e.getKey() + " XP", number(e.getValue()), NOT_COUNTED, 0, false));
        for (Map.Entry<String, Long> e : s.xp().otherDuringActivity().entrySet())
            rows.add(new Row("Other: " + e.getKey() + " XP", number(e.getValue()), NOT_COUNTED, 0, false));

        Metric headline = total;
        if (headline == null) for (Metric m : s.details()) if (m.key().startsWith("count:")) { headline = m; break; }
        String count = headline == null ? "" : " · " + value(headline.value()) + " " + headline.label().toLowerCase(Locale.ROOT);
        String banner = s.displayName().toUpperCase(Locale.ROOT) + (s.state() == State.ACTIVE ? count
            : " · " + shortState(s));
        List<GoalChoice> choices = new ArrayList<>();
        if (s.state() != State.ENDED && s.state() != State.PREPARING) {
            for (Metric m : s.details())
                if (m.key().equals("gathered") || m.key().startsWith("gathered:") || m.key().startsWith("count:"))
                    choices.add(new GoalChoice(m.key(), m.label()));
            for (CurrentActivitySnapshot.Rare r : s.rares()) choices.add(new GoalChoice("rare:" + r.itemId(), r.label()));
        }
        List<Icon> rares = new ArrayList<>();
        for (CurrentActivitySnapshot.Rare r : s.rares()) rares.add(new Icon(r.itemId(), r.label(), number(r.count()), r.goal()));
        List<Icon> drops = new ArrayList<>();
        for (CurrentActivitySnapshot.Drop d : s.loot()) {
            if (drops.size() == 8) break;
            drops.add(new Icon(d.itemId(), d.label() + (d.quantity() > 1 ? " x" + number(d.quantity()) : ""),
                d.value().present() ? gp(d.value().value()) : DASH, false));
        }
        List<String> timeline = new ArrayList<>();
        for (CurrentActivitySnapshot.Event e : s.timeline()) timeline.add(clock(e.secondsIn()) + "  " + e.text());
        List<String> notes = new ArrayList<>(s.notices());
        if (bankPause(s) && !s.bankOpen())
            notes.add(0, "Open bank trip is excluded from the rate time until you resume.");
        return new View(true, banner, s.displayName(), state(s), rows,
            s.rateBasis().isBlank() ? "" : "Rates: " + s.rateBasis(), notes, choices, goal != null,
            s.iconItemId(), rares, drops, timeline);
    }

    private static Row row(String label, Fact fact, int itemId, boolean indent) {
        return gg.feral.burrow.Java11Compat.on(fact.evidence(), __sel3 -> { switch (__sel3) {
case OBSERVED: return new Row(label, number(fact.value()), "", itemId, indent);
case PARTIAL: return new Row(label, number(fact.value()) + "+", AT_LEAST, itemId, indent);
case ESTIMATED: return new Row(label, number(fact.value()), ESTIMATE, itemId, indent);
case UNAVAILABLE: case NOT_APPLICABLE: return new Row(label, DASH, shortReason(fact.note()), itemId, indent);
default: throw new IncompatibleClassChangeError();
} });
    }

    private static String value(Fact fact) {
        return !fact.present() ? DASH : number(fact.value()) + (fact.evidence() == Evidence.PARTIAL ? "+" : "");
    }

    /** One short phrase that fits beside a value in a 225 px sidebar; the full reason stays in the notes. */
    static String shortReason(String note) {
        if (note == null || note.isBlank()) return "unavailable";
        String lower = note.toLowerCase(Locale.ROOT);
        if (lower.startsWith("needs ")) return "warming up";
        if (lower.contains("xp")) return "XP unavailable";
        if (lower.contains("not a rate")) return "";
        return note.length() <= 18 ? note : "unavailable";
    }

    static String state(CurrentActivitySnapshot s) {
        return gg.feral.burrow.Java11Compat.on(s.state(), __sel6 -> { switch (__sel6) {
case INACTIVE: return "";
case PREPARING: return "Detecting… (not confirmed)";
case ACTIVE: return "Active";
case SUSPENDED: return gg.feral.burrow.Java11Compat.on(s.suspendReason(), __sel4 -> { switch (__sel4) {
case BANKING: return s.bankOpen() ? "Banking · clock paused" : "Bank trip · clock paused";
case TRAVEL: return "Travelling · clock paused";
case SWITCHED: return "Set aside · clock paused";
default: return "Idle · clock paused";
} });
case PAUSED: return "Paused (hop, loading or manual)";
case ENDED: return gg.feral.burrow.Java11Compat.on(s.endReason(), __sel5 -> { switch (__sel5) {
case EXPIRED: return "Ended · no activity for 5 minutes";
case INTERRUPTED: return "Ended · logged out";
case REPLACED: return "Ended · replaced by another activity";
case DISMISSED: return "Ended · dismissed";
default: return "Ended";
} });
default: throw new IncompatibleClassChangeError();
} });
    }

    /** Shown after a bank trip until the activity resumes. */
    static String away(String activityId) {
        return gg.feral.burrow.Java11Compat.on(activityId, __sel7 -> { switch (__sel7) {
case WoodcuttingAdapter.ID: return "Away from trees";
case FishingAdapter.ID: return "Away from the spot";
case MiningAdapter.ID: return "Away from the rocks";
default: return "Away";
} });
    }

    private static boolean bankPause(CurrentActivitySnapshot s) {
        return s.state() == State.SUSPENDED && s.suspendReason() == ActivitySession.SuspendReason.BANKING;
    }

    /** The per-hour divisor. Measured from ticks, never an estimate. */
    private static String rateTimeTag(CurrentActivitySnapshot s) {
        return s.rateBasis().toLowerCase(Locale.ROOT).contains("excluding") ? "working only" : "working + banks";
    }

    private static String shortState(CurrentActivitySnapshot s) {
        return gg.feral.burrow.Java11Compat.on(s.state(), __sel8 -> { switch (__sel8) {
case PREPARING: return "detecting";
case SUSPENDED: return s.suspendReason() == ActivitySession.SuspendReason.BANKING
                ? (s.bankOpen() ? "banking" : "bank trip") : "paused";
case PAUSED: return "paused";
case ENDED: return "ended";
default: return "";
} });
    }

    /**
     * Collapse a run of bank, return, idle and resume lines into one note. A single line is kept verbatim.
     * The caller still has every original line; this is only the narrow-sidebar reading.
     */
    public static List<String> condenseNotes(List<String> lines) {
        if (lines == null || lines.isEmpty()) return List.of();
        List<String> out = new ArrayList<>();
        int i = 0;
        while (i < lines.size()) {
            if (!routineNote(lines.get(i))) { out.add(lines.get(i)); i++; continue; }
            int j = i + 1;
            while (j < lines.size() && routineNote(lines.get(j))) j++;
            out.add(j - i == 1 ? lines.get(i) : summarizeRoutine(lines.subList(i, j)));
            i = j;
        }
        return List.copyOf(out);
    }

    private static boolean routineNote(String line) {
        String text = noteText(line);
        return text.startsWith("Banking (") || text.equals("Back from the bank")
            || text.equals("Idle") || text.equals("Moved away") || text.equals("Resumed");
    }

    private static String noteText(String line) {
        int split = line.indexOf("  ");
        return split < 0 ? line : line.substring(split + 2);
    }

    private static String noteClock(String line) {
        int split = line.indexOf("  ");
        return split < 0 ? line : line.substring(0, split);
    }

    private static String summarizeRoutine(List<String> run) {
        int banks = 0, idles = 0;
        boolean resumed = false;
        for (String line : run) {
            String text = noteText(line);
            if (text.startsWith("Banking (")) banks++;
            else if (text.equals("Idle") || text.equals("Moved away")) idles++;
            else resumed = true;
        }
        String span = noteClock(run.get(0));
        String end = noteClock(run.get(run.size() - 1));
        if (!span.equals(end)) span = span + "\u2013" + end;
        StringBuilder body = new StringBuilder();
        if (banks > 0) body.append(banks).append(banks == 1 ? " bank trip" : " bank trips");
        if (idles > 0) {
            if (body.length() > 0) body.append(" \u00b7 ");
            body.append(idles).append(idles == 1 ? " idle" : " idles");
        }
        if (resumed && banks == 0) {
            if (body.length() > 0) body.append(" \u00b7 ");
            body.append("resumed");
        }
        // The first/last clocks mark an observation span, NOT total time spent banking.
        // The measured banking duration is displayed separately in the efficiency panel.
        return body.length() == 0 ? span : body + " between " + noteClock(run.get(0))
            + " and " + noteClock(run.get(run.size() - 1));
    }

    static String number(long value) { return String.format(Locale.US, "%,d", value); }

    /**
     * Adds "Today" and "All time" totals (saved finished sessions plus this one) under the session rows. Only the
     * activity's headline count, its XP and working time are shown; a total containing a partial value is "at least".
     */
    public static View withTotals(View v, CurrentActivitySnapshot s, gg.feral.burrow.core.ActivityTotals.Totals today,
                                  gg.feral.burrow.core.ActivityTotals.Totals allTime) {
        if (!v.visible() || s == null || s.inactive()) return v;
        List<Row> rows = new ArrayList<>(v.rows());
        addTotals(rows, "Today", s, today);
        addTotals(rows, "All time", s, allTime);
        return new View(v.visible(), v.banner(), v.title(), v.state(), rows, v.rateBasis(), v.notes(), v.goalChoices(),
            v.hasGoal(), v.iconItemId(), v.rares(), v.drops(), v.timeline());
    }

    private static void addTotals(List<Row> rows, String heading, CurrentActivitySnapshot s,
                                  gg.feral.burrow.core.ActivityTotals.Totals t) {
        if (t.get("sessions") == 0) return;
        rows.add(new Row(heading, t.get("sessions") + (t.get("sessions") == 1 ? " session" : " sessions"), "", 0, false));
        Metric headline = s.detail("gathered");
        if (headline == null) for (Metric m : s.details()) if (m.key().startsWith("count:")) { headline = m; break; }
        if (headline != null) {
            String key = headline.key().startsWith("count:") ? "count:" + headline.label() : headline.key();
            rows.add(new Row(headline.label(), number(t.get(key)) + (t.isPartial(key) ? "+" : ""),
                t.isPartial(key) ? AT_LEAST : "", 0, true));
        }
        for (SkillXp xp : s.xp().skills()) {
            String key = "xp:" + xp.skill();
            if (t.get(key) > 0) rows.add(new Row(xp.skill() + " XP", number(t.get(key)) + (t.isPartial(key) ? "+" : ""),
                t.isPartial(key) ? AT_LEAST : "", 0, true));
        }
        rows.add(new Row("Time", duration(t.get("seconds")), "working time", 0, true));
    }

    /** ~1.2M gp, ~287k gp, ~950 gp: always an estimate, so always prefixed with "~". */
    static String gp(long value) {
        long v = Math.max(0, value);
        if (v >= 10_000_000) return "~" + (v / 1_000_000) + "M gp";
        if (v >= 1_000_000) return String.format(Locale.US, "~%.1fM gp", v / 1_000_000.0);
        if (v >= 10_000) return "~" + (v / 1_000) + "k gp";
        return "~" + number(v) + " gp";
    }

    /** m:ss or h:mm:ss since the session started. */
    static String clock(long seconds) {
        long s = Math.max(0, seconds);
        return s >= 3600 ? String.format(Locale.US, "%d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)
            : String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }

    /** 59s, 4m 05s, 1h 02m. */
    static String duration(long seconds) {
        long s = Math.max(0, seconds);
        if (s < 60) return s + "s";
        if (s < 3600) return String.format(Locale.US, "%dm %02ds", s / 60, s % 60);
        return String.format(Locale.US, "%dh %02dm", s / 3600, (s % 3600) / 60);
    }

    /** ACT-BOSS-01: a game-reported time in milliseconds, as the game shows it (1:23 or 1:23.40). */
    static String gameTime(long millis) {
        if (millis <= 0) return "\u2014";
        long centis = Math.round(millis / 10.0), seconds = centis / 100, rest = centis % 100;
        String base = seconds >= 3600
            ? String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
            : String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
        return rest == 0 ? base : base + String.format(Locale.ROOT, ".%02d", rest);
    }
}
