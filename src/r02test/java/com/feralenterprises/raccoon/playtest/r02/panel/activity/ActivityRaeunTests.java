package com.feralenterprises.raccoon.playtest.r02.panel.activity;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed;
import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed.Course;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * ACT-02 public, headless, asset-free regressions of the Prison of Ræun presentation rules: every value comes from the
 * engine's typed {@link Course}; unknown stays unavailable (never zero); estimates say so; nothing is invented.
 */
public final class ActivityRaeunTests {
	private static int checks, failures;

	private static void check(String name, boolean ok) {
		checks++;
		if (!ok) { failures++; System.out.println("FAIL " + name); }
	}

	static Course course(int laps, int partial, long courseTicks, long handsFree, int chest, long chestXp, boolean pending, int lapClicks,
			long lapXp, List<Course.Lap> history, List<Course.Stray> strays) {
		long best = -1, timed = 0, timedSum = 0, clicks = 0;
		for (Course.Lap l : history) {
			clicks += l.clicks;
			if (l.millis >= 0) { timed++; timedSum += l.millis; best = best < 0 ? l.millis : Math.min(best, l.millis); }
		}
		long strayXp = 0;
		for (Course.Stray s : strays) strayXp += s.amount;
		return new Course(laps, partial, (int) clicks + lapClicks, chest, lapClicks, strays.size(), best, timedSum, timed, courseTicks, handsFree,
			chestXp, lapXp, 0, strayXp, pending, history, strays);
	}

	static Course.Lap lap(int i, long millis, long xp, int clicks, long ticks, long free, int chest) { return new Course.Lap(i, millis, xp, clicks, ticks, free, chest); }

	private static String value(List<ActivityModel.Line> lines, String label) {
		for (ActivityModel.Line l : lines) if (l.label.trim().equals(label)) return l.value;
		return "<missing " + label + ">";
	}

	public static void main(String[] args) {
		// formatting
		check("lap time from receipt millis", "2:04.80".equals(RaeunSections.lapTime(124_800)) && "0:59.05".equals(RaeunSections.lapTime(59_050)));
		check("unread receipt is unavailable, not 0:00", RaeunSections.lapTime(-1) == null);
		check("ticks to time", "45s".equals(RaeunSections.duration(75)) && "1m 04s".equals(RaeunSections.duration(107)));
		check("no course time is unknown (-1), never 0 %", RaeunSections.percent(0, 0) == -1);

		// empty course: nothing observed yet
		Course empty = course(0, 0, 0, 0, 0, 0, false, 0, 0, List.of(), List.of());
		List<ActivityModel.Line> laps = RaeunSections.laps(empty);
		check("no laps: count is an observed 0", "0".equals(value(laps, "Laps")));
		check("no laps: rate, average and best are unavailable", value(laps, "Laps / hr") == null && value(laps, "Average lap") == null
			&& value(laps, "Best lap") == null);
		List<ActivityModel.Line> split = RaeunSections.split(empty);
		check("zero course time: hands-on and hands-free are unavailable", value(split, "Hands-on") == null && value(split, "Hands-free") == null);
		check("zero course time: clicks per lap unavailable", value(split, "Observed clicks / lap") == null);
		check("unobserved chest XP and loot stay unavailable", value(RaeunSections.chest(empty), "Thieving XP") == null
			&& value(RaeunSections.chest(empty), "Sunken treasure") == null);
		check("no laps: no history rows (no fake rows)", RaeunSections.history(empty).isEmpty());
		check("no strays: no diagnostics", RaeunSections.diagnostics(empty).isEmpty());
		check("now: waiting before any click", "Idle".equals(value(RaeunSections.now(empty), "Obstacle · waiting for a click"))
			&& "Not started".equals(value(RaeunSections.now(empty), "This lap")) && "Lap 1".equals(value(RaeunSections.now(empty), "Lap")));

		// high intensity, two timed laps
		List<Course.Lap> high = List.of(lap(1, 124_800, 2_340, 34, 210, 16, 1), lap(2, 118_600, 2_340, 31, 200, 14, 1));
		Course h = course(2, 0, 410, 30, 2, 300, true, 12, 525, high, List.of());
		laps = RaeunSections.laps(h);
		check("lap pace from completed receipts, labelled estimated", "29.6 · est.".equals(value(laps, "Laps / hr")));
		Course brokenTicks = course(2, 26, 162, 120, 2, 300, true, 12, 525, high, List.of());
		check("partial course ticks cannot inflate completed-lap pace", "29.6 · est.".equals(value(RaeunSections.laps(brokenTicks), "Laps / hr")));
		Course mixedTiming = course(2, 0, 410, 30, 0, 0, false, 0, 0, List.of(high.get(0), lap(2, -1, 100, 4, 50, 20, 0)), List.of());
		check("two laps but only one timed receipt: rate remains unavailable", "Warming up…".equals(value(RaeunSections.laps(mixedTiming), "Laps / hr")));
		check("average and best from receipts", "2:01.70".equals(value(laps, "Average lap")) && "1:58.60".equals(value(laps, "Best lap")));
		split = RaeunSections.split(h);
		check("unqualified click gaps never appear as hands-on or hands-free percentages", value(split, "Hands-on") == null
			&& value(split, "Hands-free") == null);
		check("timed laps stay unclassified for attention", "4:03.40".equals(value(split, "Unclassified lap time")));
		check("clicks per lap from counted laps only", "32.5".equals(value(split, "Observed clicks / lap")));
		check("chest opens and observed Thieving XP", "2".equals(value(RaeunSections.chest(h), "Chest opens"))
			&& "300".equals(value(RaeunSections.chest(h), "Thieving XP")));
		List<ActivityModel.Line> hist = RaeunSections.history(h);
		check("history newest first with PB on the fastest timed lap", hist.size() == 2 && hist.get(0).label.equals("Lap 2 · PB · 2,340 XP")
			&& "1:58.60".equals(hist.get(0).value) && hist.get(1).label.equals("Lap 1 · 2,340 XP"));
		check("now: obstacle in progress with this lap's observed progress", "In progress".equals(value(RaeunSections.now(h), "Obstacle"))
			&& "525 XP".equals(value(RaeunSections.now(h), "This lap · 12 observed clicks")) && "Lap 3".equals(value(RaeunSections.now(h), "Lap")));

		// a lap without a readable receipt never becomes a PB
		Course untimed = course(1, 0, 200, 0, 0, 0, false, 0, 0, List.of(lap(1, -1, 2_960, 9, 380, 360, 0)), List.of());
		check("unreadable receipt: no PB, no average", value(RaeunSections.laps(untimed), "Best lap") == null
			&& value(RaeunSections.laps(untimed), "Average lap") == null && "No time".equals(RaeunSections.history(untimed).get(0).value)
			&& "Lap 1 · 2,960 XP".equals(RaeunSections.history(untimed).get(0).label));
		check("one lap: rate still warming up", "Warming up…".equals(value(RaeunSections.laps(untimed), "Laps / hr")));

		// partial laps are reported, never counted
		Course partial = course(0, 2, 40, 0, 0, 0, false, 0, 0, List.of(), List.of());
		check("unfinished laps reported apart", "2 · not counted".equals(value(RaeunSections.laps(partial), "Unfinished laps"))
			&& "0".equals(value(RaeunSections.laps(partial), "Laps")));

		// history is bounded on screen
		List<Course.Lap> many = new ArrayList<>();
		for (int i = 1; i <= 9; i++) many.add(lap(i, 120_000 + i, 2_340, 30, 200, 10, 0));
		Course m = course(9, 0, 1800, 90, 0, 0, false, 0, 0, many, List.of());
		check("only the latest six laps shown, with a note", RaeunSections.history(m).size() == 6
			&& RaeunSections.history(m).get(0).label.startsWith("Lap 9") && RaeunSections.historyNote(m).contains("6 of 9"));

		// stray diagnostics
		Course s = course(0, 0, 10, 0, 0, 0, false, 2, 285, List.of(), List.of(
			new Course.Stray(3, 63589, "follows a claimed obstacle (possible chained auto-complete)"), new Course.Stray(5, 0, "no pending course click")));
		List<String> d = RaeunSections.diagnostics(s);
		check("diagnostics summarise and list newest first", d.size() == 3 && d.get(0).contains("2 drops, 8 XP") && d.get(1).startsWith("• 5 XP")
			&& d.get(2).contains("last object 63589"));

		// model: the live view carries the course and no simulated footer; no private inputs needed
		AccountScope live = AccountScope.of("live-raeun", 1);
		ActivityFeed.View v = new ActivityFeed.View(live.account(), "Prison of Ræun", "Active", true, Collections.emptyList(),
			List.of("Active course time"), 11849, "prison_of_raeun", h);
		ActivityModel model = ActivityModel.of(FixtureSnapshot.builder(live).generation(1).revision(1).build(), null, null, Instant.EPOCH, v);
		check("engine notices move out of normal course progress", !model.notes.contains("Active course time")
			&& model.diagnostics.contains("Active course time"));
		check("live Ræun model keeps the engine's course projection", model.course == h && "prison_of_raeun".equals(model.activityId));
		check("live model is never labelled simulated", "Live".equals(model.sourceTag) && !"Session simulator".equals(model.footer));
		check("live details acknowledge supported observations without denying an adapter", ActivityModel.dataDetails(live).contains("supported game observations")
			&& !ActivityModel.dataDetails(live).contains("no activity adapter"));
		check("without any ActivityInputs the item portrait remains", model.heroImage == null && Integer.valueOf(11849).equals(model.portraitItem));
		ActivityFeed.View other = new ActivityFeed.View(live.account(), "Woodcutting", "Active", true, Collections.emptyList(), List.of(), 0);
		check("other activities carry no course", ActivityModel.of(FixtureSnapshot.builder(live).generation(1).revision(1).build(), null, null,
			Instant.EPOCH, other).course == null);

		// #94: the actual playtest resource must be present even without the optional override pack.
		java.awt.image.BufferedImage bundled = ActivityInputs.loadBundledRogue();
		check("Packaged Rogue PNG loads with its original dimensions and alpha", bundled != null
			&& bundled.getWidth() == 190 && bundled.getHeight() == 192 && bundled.getColorModel().hasAlpha());
		// #94: a shared verified portrait for the five existing live Agility/Thieving adapters.
		java.awt.image.BufferedImage rogue = new java.awt.image.BufferedImage(2, 2, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		java.awt.image.BufferedImage specific = new java.awt.image.BufferedImage(3, 3, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		for (String id : List.of("agility", "thieving", "sepulchre", "pyramid-plunder", "prison_of_raeun")) {
			check("Rogue default for " + id, ActivityModel.defaultRogue(ActivityModel.rogueActivity(id), null, rogue) == rogue);
		}
		for (String id : List.of("", "woodcutting", "spindel", "agility-unrecognized", "combat-thieving")) {
			check("Unrelated/unknown activity keeps its own portrait: " + id,
				ActivityModel.defaultRogue(ActivityModel.rogueActivity(id), null, rogue) == null);
		}
		check("Null activity identity is not eligible", !ActivityModel.rogueActivity(null));
		check("Future explicitly supplied activity hero wins", ActivityModel.defaultRogue(true, specific, rogue) == specific);
		check("Missing shared art preserves fallback", ActivityModel.defaultRogue(true, null, null) == null);
		check("Replay uses exact skill family", ActivityModel.rogueSkill("Agility") && ActivityModel.rogueSkill("Thieving")
			&& !ActivityModel.rogueSkill("Fishing") && !ActivityModel.rogueSkill(null));

		System.out.println("ACT-02 Raeun presentation: " + (checks - failures) + "/" + checks + " checks passed");
		if (failures > 0) System.exit(1);
	}
}
