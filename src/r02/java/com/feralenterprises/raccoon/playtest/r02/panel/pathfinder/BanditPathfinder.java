package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;

import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;

/** Reuses Pathfinder's Bow of Faerdhinen route and account milestone projection. */
public final class BanditPathfinder {
	private BanditPathfinder() { }

	public static String route(FixtureSnapshot snapshot, PathfinderData data) {
		var route = PathfinderModel.of(snapshot, data);
		if (route.step == null)
			return "Pathfinder can't verify your current Bow of Faerdhinen milestone. Check the Elf quest evidence first.";
		var next = route.current();
		if (next == null) return "Pathfinder shows your Bow of Faerdhinen goal complete.";
		return "Pathfinder shows " + route.step + " of " + PathfinderModel.TOTAL + " grouped milestones. Its next milestone is "
			+ next.name + ". " + next.detail;
	}
}
