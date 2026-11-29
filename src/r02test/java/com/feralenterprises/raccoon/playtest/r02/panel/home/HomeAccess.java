package com.feralenterprises.raccoon.playtest.r02.panel.home;

import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;

/** P0-01 test access: Home's total and combat level rules. */
public final class HomeAccess {
	private HomeAccess() { }

	public static Integer totalLevel(FixtureSnapshot s) { return HomeModel.totalLevel(s); }
	public static Integer combatLevel(FixtureSnapshot s) { return HomeModel.combatLevel(s); }
	public static int skillCount() { return HomeModel.SKILLS.length; }

	/** {showNext, showCooking, showConstruction} and the notes, for a scope (synthetic milestone inputs). */
	public static String suggestions(FixtureSnapshot s) {
		HomeModel m = HomeModel.of(s, com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures.registry(),
			HomeInputs.synthetic("scurrius", 50, 359, 100, 7_000L));
		return "next=" + m.showNext + " cooking=" + m.showCooking + " construction=" + m.showConstruction
			+ " other=" + m.otherNote + " nextNote=" + m.nextNote + " constructionValue=" + m.constructionValue;
	}
}
