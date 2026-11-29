package com.feralenterprises.raccoon.playtest.r02.panel.home;

import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;

/** P0-01 test access: Home's total and combat level rules. */
public final class HomeAccess {
	private HomeAccess() { }

	public static Integer totalLevel(FixtureSnapshot s) { return HomeModel.totalLevel(s); }
	public static Integer combatLevel(FixtureSnapshot s) { return HomeModel.combatLevel(s); }
	public static int skillCount() { return HomeModel.SKILLS.length; }
}
