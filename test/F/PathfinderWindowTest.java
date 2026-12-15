package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;

/** PF-WIN-01: a signed-out Pathfinder page never takes over the open atlas window. */
public final class PathfinderWindowTest {
	private static void require(boolean ok, String message) {
		if (!ok) throw new AssertionError(message);
	}

	public static void main(String[] args) {
		require(!PathfinderPanel.resumesAtlas(FixtureSnapshot.builder(AccountScope.signedOut(2)).build()),
			"signed out keeps the parked neutral view");
		require(PathfinderPanel.resumesAtlas(FixtureSnapshot.builder(AccountScope.of("live-aaaaaaaaaaaa", 3)).build()),
			"a live login takes the window back");
		require(!PathfinderPanel.resumesAtlas(FixtureSnapshot.builder(AccountScope.of("demo-fixture", 4)).build()),
			"a demo fixture never takes the window");
		System.out.println("PathfinderWindowTest passed");
	}
}
