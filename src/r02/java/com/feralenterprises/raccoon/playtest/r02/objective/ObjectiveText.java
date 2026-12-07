package com.feralenterprises.raccoon.playtest.r02.objective;

import com.feralenterprises.raccoon.playtest.r02.objective.Objective.Requirement;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveProgress.Line;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveProgress.LineState;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveProgress.Outstanding;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveProgress.Status;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * OBJ-001: the shared words for objective progress, so Feral Files and Current Activity say the same thing. Short values
 * that fit the 225 px column; null where a panel shows its own "Unavailable". Nothing here computes progress.
 */
public final class ObjectiveText {
	private ObjectiveText() { }

	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM", Locale.UK).withZone(ZoneId.systemDefault());

	/** A label and value pair; {@code value} null means unavailable. */
	public static final class Row {
		public final String label, value;
		public final boolean met;
		Row(String label, String value, boolean met) { this.label = label; this.value = value; this.met = met; }
	}

	public static String number(long n) { return String.format(Locale.US, "%,d", n); }

	/** The headline value: pieces or experience. */
	public static String summary(ObjectiveProgress p) {
		Requirement r = p.objective.requirements.get(0);
		if (r.kind == Requirement.Kind.ITEMS) {
			int unknown = 0;
			for (Line l : p.lines) if (l.state == LineState.UNKNOWN) unknown++;
			return p.met + " / " + p.total + " pieces" + (unknown > 0 && p.met < p.total ? " · " + unknown + " unread" : "");
		}
		Line l = p.lines.get(0);
		if (p.objective.goal != null) {
			String separator = " / ";
			String suffix = p.objective.goal.metric == PersonalGoal.Metric.SKILL_LEVEL
				|| p.objective.goal.metric == PersonalGoal.Metric.XP_GAIN ? " XP" : "";
			return (l.have == null ? "?" : number(l.have)) + separator + number(l.need) + suffix;
		}
		String unit = r.kind == Requirement.Kind.SKILL_XP ? " XP" : "";
		if (l.have == null) return "? / " + compact(l.need) + unit;
		return compact(Math.min(l.have, l.need)) + " / " + compact(l.need) + unit;
	}

	/** Progress fraction 0..1, or -1 when nothing was observed. */
	public static double fraction(ObjectiveProgress p) {
		if (p.complete()) return 1;
		Requirement r = p.objective.requirements.get(0);
		if (r.kind == Requirement.Kind.ITEMS) {
			boolean any = false;
			for (Line l : p.lines) if (l.state != LineState.UNKNOWN) any = true;
			return any ? p.met / (double) p.total : -1;
		}
		Line l = p.lines.get(0);
		if (l.have == null) return -1;
		Long base = p.objective.baseline.get((r.kind == Requirement.Kind.SKILL_XP ? "xp:" : "kc:") + r.key);
		long from = base == null || base >= l.need ? 0 : base;
		return Math.max(0, Math.min(1, (l.have - from) / (double) Math.max(1, l.need - from)));
	}

	public static String status(ObjectiveProgress p) {
		if (p.objective.state == Objective.State.ARCHIVED) return "Archived";
		if (p.objective.state == Objective.State.PAUSED) return "Paused";
		if (p.objective.state == Objective.State.ENDED_INCOMPLETE) return "Login ended · incomplete";
		if (p.objective.state == Objective.State.ABANDONED) return "Abandoned";
		if (p.objective.goal != null && p.status == Status.IN_PROGRESS) {
			Line line = p.lines.get(0);
			return number(Math.max(0, line.need - line.have)) + " remaining";
		}
		switch (p.status) {
			case VERIFIED_COMPLETE: return "Complete";
			case RECORDED_COMPLETE: return p.completedAt == null ? "Complete" : "Completed " + DATE.format(p.completedAt);
			case LIKELY_COMPLETE: return "Likely complete · confirm in game";
			case IN_PROGRESS: return "In progress";
			default: return "Waiting for evidence";
		}
	}

	/** One row per requirement or piece. */
	public static List<Row> requirements(ObjectiveProgress p) {
		List<Row> out = new ArrayList<>();
		Requirement r = p.objective.requirements.get(0);
		for (Line l : p.lines) {
			boolean met = l.state == LineState.MET || l.state == LineState.MET_SAVED;
			if (r.kind == Requirement.Kind.ITEMS) {
				String v;
				switch (l.state) {
					case MET: v = "Owned"; break;
					case MET_SAVED: v = "Owned · saved"; break;
					case NOT_SEEN: v = "Not seen"; break;
					default: v = null;
				}
				out.add(new Row(l.label, v, met));
			} else {
				out.add(new Row(l.label, l.have == null ? null : number(l.have) + " / " + number(l.need), met));
				if (l.have != null && l.have < l.need) out.add(new Row("Remaining", number(l.need - l.have), false));
				if (r.kind == Requirement.Kind.SKILL_XP && l.have != null)
					out.add(new Row("Level", Integer.toString(Math.min(99, ObjectiveTemplates.levelForXp(l.have))), false));
			}
		}
		return out;
	}

	/** What the missing pieces still cost. */
	public static List<Row> outstanding(ObjectiveProgress p) {
		List<Row> out = new ArrayList<>();
		for (Outstanding o : p.outstanding) {
			Long left = o.remaining();
			String value;
			if (left == null) value = number(o.needed) + " needed";
			else if (left == 0) value = "Enough held";
			else value = number(left) + " more";
			out.add(new Row(o.label, value, left != null && left == 0));
			if (o.held != null) {
				String held = number(o.held) + (o.heldSaved ? " · saved" : "");
				if (o.exchangeable != null && o.exchangeable > 0) held += " + " + number(o.exchangeable) + " Sunken treasure";
				out.add(new Row("  Held", held, false));
			}
		}
		return out;
	}

	/**
	 * The live ACT-02 course shown whole (it has no session id or start time, so it is never described as credited) and
	 * credited archived sessions, kept apart. A paused objective's live session is marked as not counted.
	 */
	public static List<Row> contributions(ObjectiveProgress p) {
		List<Row> out = new ArrayList<>();
		boolean xpTarget = p.objective.requirements.get(0).kind == Requirement.Kind.SKILL_XP;
		if (p.session != null) {
			out.add(new Row(sessionLabel(p), laps(p.session.laps), false));
			if (xpTarget) out.add(new Row("  Agility XP", "+" + number(p.session.agilityXp), false));
			else out.add(new Row("  Sunken treasure", "+" + number(p.session.treasure), false));
		}
		ObjectiveProgress.Cumulative c = p.cumulative;
		if (c.sessions > 0) {
			out.add(new Row("Counted sessions", laps(c.laps) + (c.lapsComplete ? "" : "+") + " · " + c.sessions + (c.sessions == 1 ? " session" : " sessions"), false));
			if (xpTarget) out.add(new Row("  Course XP", "+" + number(c.agilityXp), false));
			else out.add(new Row("  Sunken treasure", "+" + number(c.treasure), false));
		}
		if (xpTarget && c.xpSinceCreated != null) out.add(new Row("XP since created", "+" + number(c.xpSinceCreated), false));
		return out;
	}

	/** "Activity session (whole)", or "(not counted)" while the objective is paused. */
	public static String sessionLabel(ObjectiveProgress p) {
		return p.objective.state == Objective.State.PAUSED ? "Activity session (not counted)" : "Activity session (whole)";
	}

	/** Shared note: how the live session relates to credited progress. */
	public static final String SESSION_NOTE = "The live activity session is shown whole. It counts once archived, if it started after this objective and outside any pause.";

	/** "4h 05m (estimate)" or the reason none is shown. */
	public static String eta(ObjectiveProgress p) {
		if (p.etaSeconds == null) return p.etaReason;
		long m = (p.etaSeconds + 59) / 60;
		return (m >= 60 ? m / 60 + "h " + String.format(Locale.US, "%02dm", m % 60) : m + "m") + " (estimate)";
	}

	/** Where the values came from, in one short line. */
	public static String evidence(ObjectiveProgress p) {
		if (p.completionEvidence != null && p.complete()) return p.completionEvidence;
		Line first = p.lines.get(0);
		for (Line l : p.lines) if (l.source != null) { first = l; break; }
		if (first.source == null || p.objective.goal != null && first.asOf == null) return "Not observed yet";
		return first.source + (first.asOf == null ? "" : " · " + time(first.asOf));
	}

	static String time(Instant at) {
		return DateTimeFormatter.ofPattern("d MMM HH:mm", Locale.UK).withZone(ZoneId.systemDefault()).format(at);
	}

	private static String laps(long n) { return number(n) + (n == 1 ? " lap" : " laps"); }

	public static String compact(long n) {
		if (n >= 10_000_000) return String.format(Locale.US, "%.1fM", n / 1_000_000.0);
		if (n >= 1_000_000) return String.format(Locale.US, "%.2fM", n / 1_000_000.0);
		if (n >= 100_000) return String.format(Locale.US, "%dk", n / 1000);
		return number(n);
	}

	/** True when the objective's presentation should use the completed (gold) treatment. */
	public static boolean gold(ObjectiveProgress p) { return p.complete(); }

	/** The status that needs the player's attention (saved-only completion). */
	public static boolean confirm(ObjectiveProgress p) { return p.status == Status.LIKELY_COMPLETE; }
}
