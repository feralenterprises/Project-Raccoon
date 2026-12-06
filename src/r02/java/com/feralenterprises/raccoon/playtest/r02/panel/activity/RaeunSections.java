package com.feralenterprises.raccoon.playtest.r02.panel.activity;

import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed.Course;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * ACT-02 Prison of Ræun sections: words and values from the engine's typed {@link Course} only. Unknown is "Unavailable"
 * (never zero) and estimates say so. Pure functions, no Swing, so every rule is testable without private inputs.
 */
final class RaeunSections {
	private RaeunSections() { }

	static final String UNAVAILABLE = null;
	/** Laps needed before a laps-per-hour estimate is shown. */
	static final int RATE_MIN_LAPS = 2;
	static final int HISTORY_SHOWN = 6;

	/** "2:04.80" from receipt milliseconds; null when unread. */
	static String lapTime(long millis) {
		if (millis < 0) return UNAVAILABLE;
		long cs = millis / 10, s = cs / 100, m = s / 60;
		return String.format(Locale.US, "%d:%02d.%02d", m, s % 60, cs % 100);
	}

	/** "1m 04s" / "45s" from game ticks (0.6 s). */
	static String duration(long ticks) {
		long s = ticks * 3 / 5, m = s / 60;
		return m > 0 ? String.format(Locale.US, "%dm %02ds", m, s % 60) : s + "s";
	}

	static String number(long n) { return String.format(Locale.US, "%,d", n); }

	/** The "Right now" lines: the current obstacle's state and this lap's observed progress. */
	static List<ActivityModel.Line> now(Course c) {
		List<ActivityModel.Line> out = new ArrayList<>();
		out.add(new ActivityModel.Line("Lap", "Lap " + (c.laps + 1)));
		out.add(new ActivityModel.Line(c.obstaclePending ? "Obstacle" : "Obstacle · waiting for a click", c.obstaclePending ? "In progress" : "Idle"));
		// Detail goes in the wrapping label; the value stays short so nothing is clipped at 225 px and the largest text.
		out.add(new ActivityModel.Line(c.lapClicks == 0 ? "This lap" : "This lap · " + c.lapClicks + (c.lapClicks == 1 ? " observed click" : " observed clicks"),
			c.lapClicks == 0 ? "Not started" : number(c.lapAgilityXp) + " XP"));
		return out;
	}

	/** Completed-lap pace, average and personal best from readable lap receipts, not partial course ticks. */
	static List<ActivityModel.Line> laps(Course c) {
		List<ActivityModel.Line> out = new ArrayList<>();
		out.add(new ActivityModel.Line("Laps", number(c.laps)));
		out.add(new ActivityModel.Line("  Laps / hr", c.timedLaps >= RATE_MIN_LAPS && c.timedLapMillis > 0
			? String.format(Locale.US, "%.1f · est.", c.timedLaps * 3600000.0 / c.timedLapMillis) : c.laps > 0 ? "Warming up…" : UNAVAILABLE));
		out.add(new ActivityModel.Line("Average lap", c.timedLaps > 0 ? lapTime(c.timedLapMillis / c.timedLaps) : UNAVAILABLE));
		out.add(new ActivityModel.Line("Best lap", lapTime(c.bestLapMillis)));
		if (c.partialLaps > 0) out.add(new ActivityModel.Line("  Unfinished laps", number(c.partialLaps) + " · not counted"));
		return out;
	}

	/** Hands-on ticks: confirmed course time without the estimated hands-free stretches. */
	static long handsOn(Course c) { return Math.max(0, c.courseTicks - c.handsFreeTicks); }

	/** Share of confirmed course time, 0..100; -1 when there is no course time yet (unknown, not 0 %). */
	static int percent(long part, long whole) { return whole <= 0 ? -1 : (int) Math.round(100.0 * part / whole); }

	static List<ActivityModel.Line> split(Course c) {
		List<ActivityModel.Line> out = new ArrayList<>();
		// Click-to-XP gaps do not establish whether a route is hands-free. Withhold both shares until route evidence exists.
		out.add(new ActivityModel.Line("Hands-on", UNAVAILABLE));
		out.add(new ActivityModel.Line("Hands-free", UNAVAILABLE));
		out.add(new ActivityModel.Line("Unclassified lap time", c.timedLaps > 0 ? lapTime(c.timedLapMillis) : UNAVAILABLE));
		long clicks = 0;
		for (Course.Lap l : c.history) clicks += l.clicks;
		out.add(new ActivityModel.Line("Observed clicks / lap", !c.history.isEmpty() ? String.format(Locale.US, "%.1f", clicks / (double) c.history.size())
			: c.lapClicks > 0 ? "Warming up…" : UNAVAILABLE));
		return out;
	}

	static final String SPLIT_NOTE = "Fast / advanced and slow gaps use observed object variants paired with XP. Other matched objects are unclassified. "
		+ "Route evidence does not measure player attention.";
	static final String PACE_NOTE = "Pace from timed completed laps; not overall session throughput.";

	/** The chest uses a paired interaction and XP witness; item quantities require a matching acquisition. */
	static List<ActivityModel.Line> chest(Course c) {
		List<ActivityModel.Line> out = new ArrayList<>();
		out.add(new ActivityModel.Line("Chest opens", number(c.chestOpens)));
		out.add(new ActivityModel.Line("  Thieving XP", c.chestOpens == 0 ? UNAVAILABLE : number(c.chestThievingXp)));
		out.add(new ActivityModel.Line("Sunken treasure", c.sunkenTreasure > 0 ? number(c.sunkenTreasure) : UNAVAILABLE));
		return out;
	}

	static final String CHEST_NOTE = "A chest counts only when Thieving XP follows your click on it. "
		+ "Treasure requires a matching inventory gain.";

	/** Newest first, at most {@link #HISTORY_SHOWN}; the personal best is marked only on a lap with a readable receipt. */
	static List<ActivityModel.Line> history(Course c) {
		List<ActivityModel.Line> out = new ArrayList<>();
		for (int i = c.history.size() - 1; i >= 0 && out.size() < HISTORY_SHOWN; i--) {
			Course.Lap l = c.history.get(i);
			boolean pb = l.millis >= 0 && l.millis == c.bestLapMillis;
			String time = lapTime(l.millis);
			out.add(new ActivityModel.Line("Lap " + l.index + (pb ? " · PB" : "") + " · " + number(l.agilityXp) + " XP",
				time == null ? "No time" : time));
		}
		return out;
	}

	static String historyNote(Course c) {
		return c.history.size() > HISTORY_SHOWN ? "Showing the latest " + HISTORY_SHOWN + " of " + c.history.size() + " laps this login." : null;
	}

	/** Data details: unmatched course-adjacent Agility XP, newest three with context. */
	static List<String> diagnostics(Course c) {
		List<String> out = new ArrayList<>();
		if (c.strayCount == 0) return out;
		out.add("Unclaimed Agility XP near the course: " + number(c.strayCount) + (c.strayCount == 1 ? " drop, " : " drops, ")
			+ number(c.strayXp) + " XP. Not counted.");
		for (int i = c.strays.size() - 1, n = 0; i >= 0 && n < 3; i--, n++) {
			Course.Stray s = c.strays.get(i);
			out.add("• " + number(s.amount) + " XP: " + s.reason + (s.lastObject > 0 ? " (last object " + s.lastObject + ")" : ""));
		}
		return out;
	}
}
