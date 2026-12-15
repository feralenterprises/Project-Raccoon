package com.feralenterprises.raccoon.playtest.r02.combat;

import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.SlayerAssignment;
import gg.feral.burrow.core.ActivityTotals;
import gg.feral.burrow.core.activity.Activities;
import gg.feral.burrow.core.activity.ActivityEngine;
import gg.feral.burrow.core.activity.CurrentActivityText;
import gg.feral.burrow.core.activity.Observation;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Deterministic replay with no game client or filesystem. */
public final class ActivityRecoveryTest {
	private static void require(boolean ok, String why) {
		if (!ok) throw new AssertionError(why);
	}

	private static SlayerAssignment task(int remaining, String target) {
		Instant at = Instant.EPOCH;
		return new SlayerAssignment(Evidence.verified(true, at, "test"), Evidence.count(remaining, at, "test"),
			Evidence.count(100, at, "test"), Evidence.unknown(), Evidence.verified(target, at, "test"), Evidence.unknown());
	}

	public static void main(String[] args) throws Exception {
		ActivityEngine engine = new ActivityEngine(List.of(Activities.slayer()));
		Object a = new Object();
		engine.bind(a, 0);
		SlayerProgress progress = new SlayerProgress();
		for (int t = 1; t <= 8; ++t) {
			int remaining = 100 - t;
			var observation = progress.update(t, task(remaining, "Abyssal demons"), remaining);
			require(observation != null && engine.observe(a, observation), "task");
			require(progress.update(t, task(remaining, "Abyssal demons"), remaining) == null, "duplicate");
			engine.observe(a, new Observation.Var(t, true, 394, remaining));
			engine.observe(a, new Observation.Tick(t));
		}
		require(progress.matches("Abyssal demon") && !progress.matches("Goblin"), "target identity");
		engine.observe(a, new Observation.Loot(8, "Abyssal demon", Map.of(23083, 1), Map.of()));
		var view = CurrentActivityText.of(engine.snapshot(a));
		require(view.rows().stream().anyMatch(r -> r.label().equals("Progress") && r.value().contains("8 / 100")), "progress");
		require(progress.update(9, task(92, "Goblins"), 92) != null && !progress.matches("Abyssal demon"), "new target");
		require(progress.update(10, task(92, "Goblins"), 90) == null && !progress.available(), "mismatched evidence");
		engine.clearSlayerAssignment(a);
		require(engine.assignments(a).isEmpty(), "clear");
		var finished = engine.clear(a).get(0);
		LocalDate day = LocalDate.of(2026,12,14);
		ActivityTotals totals = ActivityTotals.decode(null);
		require(totals.record(finished, day), "first write");
		ActivityTotals reopened = ActivityTotals.decode(totals.encode());
		require(!reopened.record(finished, day.plusDays(1)), "duplicate after reload");
		require(reopened.day("slayer", day).get("sessions") == 1 && reopened.day("slayer", day.plusDays(1)).get("sessions") == 0, "day");
		require(reopened.allTime("slayer").get("rare:23083") == 1, "witnessed rare");
		var rows = CurrentActivityText.withTotals(view, finished, reopened.day("slayer", day), reopened.allTime("slayer")).rows();
		require(rows.stream().anyMatch(r -> r.label().equals("Today")) && rows.stream().anyMatch(r -> r.label().equals("All time")), "totals display");
		require(ActivityTotals.decode(null).allTime("slayer").get("sessions") == 0, "independent history");
		try { ActivityTotals.decode(new byte[]{65}); throw new AssertionError("damaged input"); }
		catch (IllegalArgumentException expected) { /* rejected */ }
		System.out.println("ActivityRecoveryTest passed");
	}
}
