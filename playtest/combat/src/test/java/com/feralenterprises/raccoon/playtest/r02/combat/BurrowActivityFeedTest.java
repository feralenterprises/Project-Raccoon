package com.feralenterprises.raccoon.playtest.r02.combat;

import gg.feral.burrow.core.activity.RaeunAdapter;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed;
import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed.View;
import gg.feral.burrow.core.activity.WoodcuttingAdapter;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

/**
 * Current Activity part B2: Burrow's engine behind R02's ActivityFeed, driven the way the plugin glue drives it (plain
 * values per game tick). Woodcutting becomes an active, observed session; idle time pauses it (not active); another
 * account never sees it; signals Burrow does not support produce no view (unknown, never simulated).
 */
public class BurrowActivityFeedTest {
	static final String A = "live-aaaaaaaaaaaa", B = "live-bbbbbbbbbbbb";

	static final class Glue {
		final BurrowActivityFeed feed = new BurrowActivityFeed((e, d) -> { });
		final Map<Integer, Integer> inv = new LinkedHashMap<>();
		long tick, xp = 100_000;
		int ids;

		void login(String key) { feed.login(key, tick); feed.inventory(tick, new LinkedHashMap<>(inv), Collections.emptyMap()); }
		void to(long target) { while (tick < target) { tick++; feed.tick(tick, false, new int[] {12850}, 3200, 3200, 0, -1, Collections.emptyMap()); } }
		void chop() {
			feed.chat(tick, "c" + (++ids), "You get some logs.");
			xp += 25;
			feed.xp(tick, "x" + (++ids), "Woodcutting", 25, xp);
			inv.merge(WoodcuttingAdapter.OAK_LOGS, 1, Integer::sum);
			feed.inventory(tick, new LinkedHashMap<>(inv), Collections.emptyMap());
		}
	}

	static View view(ActivityFeed f) throws Exception {
		AtomicReference<View> v = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> { });
		SwingUtilities.invokeAndWait(() -> v.set(f.view()));
		return v.get();
	}

	@Test
	public void woodcuttingBecomesAnActiveObservedSession() throws Exception {
		Glue g = new Glue();
		g.login(A);
		assertNull(view(g.feed), "nothing tracked yet: unknown, no view");
		for (int i = 0; i < 6; i++) { g.to(g.tick + 4); g.chop(); }
		g.to(g.tick + 1);
		View v = view(g.feed);
		assertNotNull(v, "Burrow's engine recognised woodcutting");
		assertEquals(A, v.account);
		assertTrue(v.active, "active: " + v.state);
		assertFalse(v.title.isEmpty());
		assertTrue(v.rows.stream().anyMatch(r -> r.label.equals("Active time")), "Burrow's active-time row: " + v.rows.size());
	}

	@Test
	public void idleTimeIsNotActive() throws Exception {
		Glue g = new Glue();
		g.login(A);
		for (int i = 0; i < 6; i++) { g.to(g.tick + 4); g.chop(); }
		g.to(g.tick + 1);
		assertTrue(view(g.feed).active);
		g.to(g.tick + 300); // three minutes with no action
		View idle = view(g.feed);
		assertNotNull(idle, "the session is retained");
		assertFalse(idle.active, "idle is not active: " + idle.state);
	}

	@Test
	public void anotherAccountNeverSeesTheSession() throws Exception {
		Glue g = new Glue();
		g.login(A);
		for (int i = 0; i < 6; i++) { g.to(g.tick + 4); g.chop(); }
		g.to(g.tick + 1);
		assertNotNull(view(g.feed));
		g.feed.login(B, g.tick);
		assertNull(view(g.feed), "account B starts with nothing");
		g.to(g.tick + 2);
		assertNull(view(g.feed), "and A's session is not delivered to B");
		g.feed.logout();
		assertNull(view(g.feed));
	}

	@Test
	public void raeunRecognisesMixedCourseAndCountsOneConfirmedLap() throws Exception {
		Glue g = new Glue();
		g.login(A);
		g.to(1);
		g.feed.raeunInteraction(g.tick, 63570);
		g.feed.xp(g.tick, "r1", "Agility", 50, 100050);
		g.to(3);
		g.feed.raeunInteraction(g.tick, 63589);
		g.feed.xp(g.tick, "r2", "Agility", 60, 100110);
		g.to(5);
		g.feed.raeunInteraction(g.tick, 63583);
		g.feed.raeunLapReceipt(g.tick, "lap1", "Lap duration: 2:04.80. Personal best: 2:04.80");
		g.feed.xp(g.tick, "r3", "Agility", 950, 101060);
		g.feed.raeunLapReceipt(g.tick, "lap1", "Lap duration: 2:04.80. Personal best: 2:04.80");
		g.feed.raeunLapReceipt(g.tick, "duplicate-message", "Lap duration: 2:04.80");
		g.to(6);
		View v = view(g.feed);
		assertNotNull(v);
		assertEquals("Prison of Ræun", v.title);
		assertTrue(v.active);
		assertTrue(v.rows.stream().anyMatch(r -> r.label.equals("Laps") && r.value.equals("1")));
		assertTrue(v.rows.stream().anyMatch(r -> r.label.equals("Agility XP") && r.value.equals("1,060")));
		g.feed.login(B, g.tick);
		assertNull(view(g.feed));
	}

	@Test
	public void raeunCountsLowIntensityLapWhoseXpArrivesAfterTheAutoComplete() throws Exception {
		Glue g = new Glue();
		g.login(A);
		g.to(1);
		// Low-intensity starting gap: XP arrives ~18 s (30 ticks) after the click.
		g.feed.raeunInteraction(g.tick, 63570);
		g.to(31);
		g.feed.xp(g.tick, "low1", "Agility", 175, 100175);
		// Final gap: XP and the lap receipt arrive ~38 s (64 ticks) after the click.
		g.to(33);
		g.feed.raeunInteraction(g.tick, 63583);
		g.to(97);
		g.feed.xp(g.tick, "low2", "Agility", 948, 101123);
		g.feed.raeunLapReceipt(g.tick, "lowlap", "Lap duration: 3:45.00");
		g.to(98);
		View v = view(g.feed);
		assertNotNull(v, "a low-intensity lap is recognised");
		assertEquals("Prison of Ræun", v.title);
		assertTrue(v.rows.stream().anyMatch(r -> r.label.equals("Laps") && r.value.equals("1")), "lap counted");
		assertTrue(v.rows.stream().anyMatch(r -> r.label.equals("Agility XP") && r.value.equals("1,123")), "both XP drops attributed");
	}

	@Test
	public void raeunDropsCourseClickThatOutlivesTheAutoCompleteWindow() throws Exception {
		Glue g = new Glue();
		g.login(A);
		g.to(1);
		g.feed.raeunInteraction(g.tick, 63583);
		g.to(1 + 76);
		g.feed.xp(g.tick, "stale", "Agility", 948, 100948);
		g.feed.raeunLapReceipt(g.tick, "stale-lap", "Lap duration: 3:45.00");
		g.to(g.tick + 1);
		View v = view(g.feed);
		assertTrue(v == null || v.rows.stream().noneMatch(r -> r.label.equals("Laps") && r.value.equals("1")), "stale click never counts a lap");
	}

	/** Two paired course actions: the Ræun session is confirmed and active by tick 6 (first signal at tick 2). */
	static Glue raeunStarted() throws Exception {
		Glue g = new Glue();
		g.login(A);
		g.to(1);
		g.feed.raeunInteraction(g.tick, 63570);
		g.to(2);
		g.feed.xp(g.tick, "s1", "Agility", 175, 100175);
		g.to(4);
		g.feed.raeunInteraction(g.tick, 63589);
		g.to(5);
		g.feed.xp(g.tick, "s2", "Agility", 110, 100285);
		g.to(6); // the feed publishes its view on the next game tick
		View v = view(g.feed);
		assertNotNull(v);
		assertTrue(v.active, "confirmed: " + v.state);
		return g;
	}

	static long activeSeconds(View v) {
		String s = v.rows.stream().filter(r -> r.label.equals("Active time")).findFirst().orElseThrow(AssertionError::new).value;
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(?:(\\d+)m )?(\\d+)s$").matcher(s);
		assertTrue(m.matches(), "active time format: " + s);
		return (m.group(1) == null ? 0 : Long.parseLong(m.group(1)) * 60) + Long.parseLong(m.group(2));
	}

	@Test
	public void raeunLongAutoCompletingObstacleStaysActiveWithoutChangingTheGlobalIdleThreshold() throws Exception {
		Glue g = raeunStarted();
		g.to(10);
		g.feed.raeunInteraction(g.tick, 63583); // low-intensity final gap: ~38 s of auto-complete
		g.to(10 + 55); // beyond the 50-tick global idle threshold, inside the traversal
		View during = view(g.feed);
		assertTrue(during.active, "a successful long obstacle is not idle: " + during.state);
		g.to(10 + 64);
		g.feed.xp(g.tick, "gap", "Agility", 948, 101233);
		g.feed.raeunLapReceipt(g.tick, "lap", "Lap duration: 3:45.00");
		g.to(g.tick + 1);
		View after = view(g.feed);
		assertTrue(after.active, "still active after the obstacle completes: " + after.state);
		// Continuous from the first signal (tick 2) to the obstacle's XP (tick 74): 72 ticks = 43.2 s.
		assertTrue(activeSeconds(after) >= 43, "the whole obstacle counts as active: " + activeSeconds(after));
		assertTrue(after.rows.stream().anyMatch(r -> r.label.equals("Laps") && r.value.equals("1")));
	}

	@Test
	public void raeunCancelledObstacleFallsBackToTheNormalIdleRule() throws Exception {
		Glue g = raeunStarted();
		g.to(10);
		g.feed.raeunInteraction(g.tick, 63583);
		g.to(12);
		g.feed.raeunInteraction(g.tick, 63481); // another object: the traversal claim is withdrawn at once
		g.to(10 + 51);
		View idle = view(g.feed);
		assertFalse(idle.active, "a cancelled obstacle does not hold the session awake: " + idle.state);
		long frozen = activeSeconds(idle);
		// The clock stops at the last real evidence, the course click at tick 10: 8 ticks = 4.8 s.
		assertTrue(frozen <= 5, "idle tail removed: " + frozen);
		g.to(g.tick + 100);
		assertEquals(frozen, activeSeconds(view(g.feed)), "no time accrues while idle");
	}

	@Test
	public void raeunCourseClickWithNoXpBecomesIdleAtTheClickOnceTheWindowLapses() throws Exception {
		Glue g = raeunStarted();
		g.to(10);
		g.feed.raeunInteraction(g.tick, 63583);
		g.to(10 + 60);
		assertTrue(view(g.feed).active, "still within the bounded traversal window");
		g.to(10 + RAEUN_WINDOW + 1);
		View idle = view(g.feed);
		assertFalse(idle.active, "no XP ever came: actual inactivity is idle: " + idle.state);
		assertTrue(activeSeconds(idle) <= 5, "nothing after the click is counted: " + activeSeconds(idle));
		g.feed.xp(g.tick, "late", "Agility", 948, 101233);
		g.to(g.tick + 1);
		assertFalse(view(g.feed).active, "XP after the window lapsed is not claimed by the stale click");
	}

	static final int RAEUN_WINDOW = 75;

	// ---------------------------------------------------------------- ACT-02 course evidence (typed projection)

	static ActivityFeed.Course course(View v) {
		assertNotNull(v, "a Ræun view");
		assertEquals("prison_of_raeun", v.activityId);
		assertNotNull(v.course, "the typed Ræun projection");
		return v.course;
	}

	@Test
	public void raeunLapIsRecordedFromTheGameReceiptWithItsOwnEvidence() throws Exception {
		Glue g = raeunStarted();
		g.to(12);
		g.feed.raeunInteraction(g.tick, 63583);
		g.to(12 + 64);
		g.feed.xp(g.tick, "gap", "Agility", 948, 101233);
		g.feed.raeunLapReceipt(g.tick, "lap", "Lap duration: <col=ff0000>2:04.80</col>");
		g.to(g.tick + 1);
		ActivityFeed.Course c = course(view(g.feed));
		assertEquals(1, c.laps);
		assertEquals(124_800, c.bestLapMillis, "PB from the game's own receipt");
		assertEquals(1, c.history.size());
		ActivityFeed.Course.Lap lap = c.history.get(0);
		assertEquals(1, lap.index);
		assertEquals(124_800, lap.millis);
		assertEquals(175 + 110 + 948, lap.agilityXp, "only the lap's claimed Agility XP");
		assertEquals(3, lap.clicks);
		assertEquals(0, lap.handsFreeTicks, "a long click-to-XP stretch does not establish hands-free time");
		assertEquals(0, c.lapClicks, "the next lap starts empty");
		assertFalse(c.obstaclePending);
	}

	@Test
	public void raeunWholeSecondReceiptIsTimed() throws Exception {
		Glue g = raeunStarted();
		g.to(10);
		g.feed.raeunInteraction(g.tick, 63583);
		g.to(14);
		g.feed.xp(g.tick, "gap", "Agility", 948, 101233);
		g.feed.raeunLapReceipt(g.tick, "lap", "Lap duration: 2:04.");
		g.to(g.tick + 1);
		ActivityFeed.Course c = course(view(g.feed));
		assertEquals(1, c.laps);
		assertEquals(124_000, c.bestLapMillis, "a receipt without hundredths is whole seconds");
		assertEquals(1, c.timedLaps);
	}

	@Test
	public void raeunChestIsCountedOnlyFromThievingXpAfterAChestClick() throws Exception {
		Glue g = raeunStarted();
		g.to(8);
		g.feed.raeunInteraction(g.tick, 63481);
		g.to(10);
		g.feed.xp(g.tick, "chest", "Thieving", 150, 50_150);
		g.to(11);
		View v = view(g.feed);
		ActivityFeed.Course c = course(v);
		assertEquals(1, c.chestOpens);
		assertEquals(150, c.chestThievingXp, "the observed amount, not a reference value");
		assertTrue(v.rows.stream().noneMatch(r -> r.label.startsWith("Other: Thieving")), "chest Thieving XP belongs to the course");
		g.to(20);
		g.feed.xp(g.tick, "pickpocket", "Thieving", 40, 50_190);
		g.to(24); // past the engine's one-tick pairing window, the parked gain is "other" XP
		v = view(g.feed);
		assertEquals(1, course(v).chestOpens, "Thieving XP without a chest click is not a chest");
		assertTrue(v.rows.stream().anyMatch(r -> r.label.startsWith("Other: Thieving")), "other Thieving XP stays apart");
	}

	@Test
	public void raeunChestWithoutCourseContextIsNotClaimed() throws Exception {
		Glue g = new Glue();
		g.login(A);
		g.to(1);
		g.feed.raeunInteraction(g.tick, 63481);
		g.to(2);
		g.feed.xp(g.tick, "chest", "Thieving", 150, 50_150);
		g.to(4);
		assertNull(view(g.feed), "a chest open with no course activity starts nothing");
	}

	@Test
	public void raeunChestClickAloneIsNeverLoot() throws Exception {
		Glue g = raeunStarted();
		g.to(8);
		g.feed.raeunInteraction(g.tick, 63481);
		g.to(40);
		g.feed.xp(g.tick, "late", "Thieving", 150, 50_150);
		g.to(41);
		assertEquals(0, course(view(g.feed)).chestOpens, "a click with no Thieving XP in the window is not an open");
	}

	@Test
	public void raeunStrayAgilityXpIsDiagnosedNotClaimed() throws Exception {
		Glue g = raeunStarted();
		g.to(7);
		g.feed.xp(g.tick, "three", "Agility", 3, 100_288);
		g.to(8);
		ActivityFeed.Course c = course(view(g.feed));
		assertEquals(1, c.strayCount);
		assertEquals(3, c.strayXp);
		assertEquals(3, c.strays.get(0).amount);
		assertEquals(63589, c.strays.get(0).lastObject, "the last course object for context");
		assertTrue(c.strays.get(0).reason.contains("chained"), c.strays.get(0).reason);
		assertEquals(175 + 110, c.lapAgilityXp, "the stray is not added to the lap");
	}

	@Test
	public void raeunStrayDiagnosticsAreBounded() throws Exception {
		Glue g = raeunStarted();
		for (int i = 0; i < 40; i++) { g.to(g.tick + 1); g.feed.xp(g.tick, "stray-" + i, "Agility", 1, 100_285 + i + 1); }
		g.to(g.tick + 1);
		ActivityFeed.Course c = course(view(g.feed));
		assertEquals(40, c.strayCount, "every stray is counted");
		assertEquals(16, c.strays.size(), "the diagnostic buffer keeps the newest 16");
	}

	@Test
	public void raeunBankMidLapIsAPartialLapNeverACount() throws Exception {
		Glue g = raeunStarted();
		g.to(8);
		g.feed.tick(g.tick + 1, true, new int[] {12850}, 3200, 3200, 0, -1, Collections.emptyMap());
		g.tick++;
		g.to(g.tick + 2);
		ActivityFeed.Course c = course(view(g.feed));
		assertEquals(0, c.laps);
		assertEquals(1, c.partialLaps);
		assertTrue(c.history.isEmpty(), "no fake lap rows");
	}

	@Test
	public void raeunLoadingScreenMidObstacleKeepsTheLapAndThePendingClick() throws Exception {
		Glue g = raeunStarted();
		g.to(10);
		g.feed.raeunInteraction(g.tick, 63583); // final gap; the course shows a loading screen while it runs
		g.to(12);
		g.feed.pauseForLoading(g.tick);
		g.feed.resume(g.tick + 2);
		g.to(30);
		g.feed.xp(g.tick, "gap", "Agility", 948, 101233);
		g.feed.raeunLapReceipt(g.tick, "lap", "Lap duration: 2:25.20");
		g.to(g.tick + 1);
		View v = view(g.feed);
		ActivityFeed.Course c = course(v);
		assertEquals(1, c.laps, "the lap still counts");
		assertEquals(0, c.partialLaps, "a loading screen is not an unfinished lap");
		assertEquals(0, c.strayCount, "the obstacle's XP still pairs with its click");
		assertEquals(175 + 110 + 948, c.history.get(0).agilityXp, "the whole lap's XP");
		assertTrue(v.rows.stream().noneMatch(r -> r.label.startsWith("Unmatched")), "no unmatched Agility XP: " + v.rows.size());
	}

	@Test
	public void raeunLocalLoadKeepsTheFirstConfirmedObstacleBeforePromotion() throws Exception {
		Glue g = new Glue();
		g.login(A);
		g.to(2);
		g.feed.raeunInteraction(g.tick, 63570);
		g.to(3);
		g.feed.xp(g.tick, "first-before-loading", "Agility", 175, 100175);
		g.feed.pauseForLoading(g.tick);
		g.feed.resume(g.tick);
		g.to(4);
		g.feed.raeunInteraction(g.tick, 63589);
		g.to(5);
		g.feed.xp(g.tick, "second-after-loading", "Agility", 110, 100285);
		g.to(6);
		View v = view(g.feed);
		assertEquals(285, course(v).lapAgilityXp);
		assertTrue(v.rows.stream().anyMatch(r -> r.label.equals("Agility XP") && r.value.equals("285")));
	}

	@Test
	public void raeunShortHopClearsTheFinalObstacleAndReceipt() throws Exception {
		Glue g = raeunStarted();
		g.to(10);
		g.feed.raeunInteraction(g.tick, 63583);
		g.feed.raeunLapReceipt(g.tick, "old-receipt", "Lap duration: 2:25.20");
		g.feed.pauseForLoading(g.tick);
		g.feed.pause(g.tick);
		g.feed.resume(g.tick);
		g.to(11);
		g.feed.xp(g.tick, "unrelated", "Agility", 948, 101233);
		g.feed.raeunLapReceipt(g.tick, "after-hop", "Lap duration: 2:25.20");
		g.to(12);
		ActivityFeed.Course c = course(view(g.feed));
		assertEquals(0, c.laps, "the hop breaks the finishing evidence");
		assertEquals(1, c.partialLaps, "the lap before the hop is unfinished");
	}

	@Test
	public void raeunLapLeftForFiveMinutesIsClosedByTheNextLap() throws Exception {
		Glue g = raeunStarted();
		g.to(5 + 501);
		ActivityFeed.Course ended = course(view(g.feed));
		assertEquals(1, ended.partialLaps, "the abandoned lap belongs to the ended session");
		g.feed.raeunInteraction(g.tick, 63570);
		g.to(g.tick + 2);
		g.feed.xp(g.tick, "again", "Agility", 175, 100460);
		g.to(g.tick + 2);
		g.feed.raeunInteraction(g.tick, 63589); // a second obstacle confirms the new session
		g.to(g.tick + 1);
		g.feed.xp(g.tick, "again-2", "Agility", 110, 100570);
		g.to(g.tick + 1);
		ActivityFeed.Course c = course(view(g.feed));
		assertEquals(0, c.partialLaps, "the new session starts with no abandoned laps");
		assertEquals(2, c.lapClicks, "the new lap starts from the first click after the break");
		assertEquals(175 + 110, c.lapAgilityXp);
	}

	@Test
	public void raeunLapsAndChestXpBelongToTheSameSessionAsTheProgressRows() throws Exception {
		Glue g = raeunStarted();
		g.to(9);
		g.feed.raeunInteraction(g.tick, 63481);
		g.to(10);
		g.feed.xp(g.tick, "chest-before-expiry", "Thieving", 150, 50150);
		g.to(11);
		g.feed.raeunInteraction(g.tick, 63583);
		g.to(12);
		g.feed.xp(g.tick, "finish-before-expiry", "Agility", 948, 101233);
		g.feed.raeunLapReceipt(g.tick, "lap-before-expiry", "Lap duration: 1:58.20");
		g.to(520);

		View ended = view(g.feed);
		assertEquals(1, course(ended).laps);
		assertEquals(150, course(ended).chestThievingXp);
		assertTrue(ended.rows.stream().anyMatch(r -> r.label.equals("Laps") && r.value.equals("1")));
		assertTrue(ended.rows.stream().anyMatch(r -> r.label.equals("Thieving XP") && r.value.equals("150")));

		g.feed.raeunInteraction(g.tick, 63570);
		g.to(521);
		g.feed.xp(g.tick, "first-after-expiry", "Agility", 175, 101408);
		g.feed.raeunInteraction(g.tick, 63589);
		g.to(522);
		g.feed.xp(g.tick, "second-after-expiry", "Agility", 110, 101518);
		g.to(523);

		View next = view(g.feed);
		assertEquals(0, course(next).laps);
		assertEquals(0, course(next).chestThievingXp);
		assertTrue(next.rows.stream().noneMatch(r -> r.label.equals("Laps") || r.label.equals("Thieving XP")));
		assertTrue(next.rows.stream().anyMatch(r -> r.label.equals("Agility XP") && r.value.equals("285")));
	}

	@Test
	public void raeunReceiptAndAttributedXpRestoreAsTheirOwnCourseRecord() throws Exception {
		java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("r02-course-archive");
		String account = "live-000000000001";
		var registry = new com.feralenterprises.raccoon.playtest.r02.fixture.Registry(List.of(), List.of());
		try {
			var store = new com.feralenterprises.raccoon.playtest.r02.host.AccountStore(dir, (e, d) -> { });
			try {
				Glue g = new Glue();
				g.feed.attachHistory(store, registry, () -> { });
				g.login(account);
				g.to(1);
				g.feed.raeunInteraction(g.tick, 63570);
				g.to(2);
				g.feed.xp(g.tick, "start", "Agility", 175, 100175);
				g.to(3);
				g.feed.raeunInteraction(g.tick, 63481);
				g.to(4);
				g.feed.xp(g.tick, "chest-xp", "Thieving", 150, 50150);
				g.feed.inventory(g.tick, Map.of(RaeunAdapter.SUNKEN_TREASURE, 2, 995, 1_000), Map.of());
				g.feed.inventory(g.tick, Map.of(RaeunAdapter.SUNKEN_TREASURE, 2, 995, 1_000), Map.of());
				g.to(5);
				g.feed.xp(g.tick, "other-xp", "Thieving", 40, 50190);
				g.feed.raeunInteraction(g.tick, 63583);
				g.to(50);
				g.feed.xp(g.tick, "finish", "Agility", 948, 101123);
				g.feed.raeunLapReceipt(g.tick, "receipt", "Lap duration: 1:58.20");
				g.to(51);
				assertEquals(1, course(view(g.feed)).laps);
				assertEquals(150, course(view(g.feed)).chestThievingXp);
				assertEquals(2, course(view(g.feed)).sunkenTreasure);
				assertEquals(Long.valueOf(1273), view(g.feed).attributedXp);
				assertTrue(view(g.feed).observedLoot.stream().noneMatch(row -> row.itemId == RaeunAdapter.SUNKEN_TREASURE),
					"the same reward is already visible in the chest section");
				g.feed.finishForShutdown().get(10, java.util.concurrent.TimeUnit.SECONDS);
			} finally {
				store.close();
			}
			var reopened = new com.feralenterprises.raccoon.playtest.r02.host.AccountStore(dir, (e, d) -> { });
			try {
				Glue restored = new Glue();
				restored.feed.attachHistory(reopened, registry, () -> { });
				restored.login(account);
				reopened.flush();
				var builder = com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(
					com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope.of(account, 1));
				restored.feed.projectHistory(account, builder);
				var records = builder.build().archive();
				var diskHistory = gg.feral.burrow.core.CompletedSessionHistory.open(dir.resolve("sessions"), account);
				assertEquals(2, records.size(), "course and login totals have separate records ("
					+ diskHistory.loadState() + ", " + diskHistory.lastError() + ")");
				var course = records.get(0);
				assertEquals("Prison of Ræun", course.title());
				assertEquals(1, course.count().value().intValue());
				assertEquals(Map.of("Agility", 1123L, "Thieving", 150L), course.xpBySkill());
				assertEquals(1273, course.xp().value().longValue());
				assertEquals(1313, records.get(1).xp().value().longValue());
				assertTrue(course.notes().contains("Chests opened 1") && course.notes().contains("1:58.20"));
				assertTrue(course.notes().contains("Observed obstacle clicks") && course.notes().contains("XP-matched traversals"));
				assertTrue(course.notes().contains("Average of 1 timed laps"));
				assertTrue(course.elapsedTime().hasValue());
				assertTrue(course.elapsedTime().value().compareTo(course.active()) >= 0);
				assertTrue(course.active().getSeconds() > 0);
				assertEquals(Map.of(RaeunAdapter.SUNKEN_TREASURE, 2L), course.loot());
				assertEquals(Map.of("Ræun reward chest", course.loot()), course.lootBySource());
				restored.feed.close();
			} finally {
				reopened.close();
			}
		} finally {
			try (var files = java.nio.file.Files.walk(dir)) {
				for (var file : files.sorted(java.util.Comparator.reverseOrder()).toArray(java.nio.file.Path[]::new))
					java.nio.file.Files.deleteIfExists(file);
			}
		}
	}

	@Test
	public void raeunTreasureRequiresAnInventoryRisePairedWithChestXp() throws Exception {
		Glue g = raeunStarted();
		int treasure = RaeunAdapter.SUNKEN_TREASURE;
		g.to(7);
		g.feed.inventory(g.tick, Map.of(treasure, 3), Map.of());
		g.to(8);
		assertEquals(0, course(view(g.feed)).sunkenTreasure, "a gain with no chest witness stays out");
		g.feed.raeunInteraction(g.tick, 63481);
		g.to(9);
		g.feed.inventory(g.tick, Map.of(treasure, 5), Map.of());
		g.to(10);
		g.feed.xp(g.tick, "before-xp", "Thieving", 150, 50150);
		g.to(11);
		assertEquals(2, course(view(g.feed)).sunkenTreasure, "inventory can arrive before XP");
		g.feed.raeunInteraction(g.tick, 63481);
		g.to(12);
		g.feed.xp(g.tick, "next", "Thieving", 150, 50300);
		g.to(15);
		g.feed.inventory(g.tick, Map.of(treasure, 8), Map.of());
		g.to(16);
		assertEquals(2, course(view(g.feed)).sunkenTreasure, "a late transfer or pickup remains unclaimed");
	}

	@Test
	public void raeunKnownRouteObstaclesMeasureTraversalWithoutGuessingAttention() throws Exception {
		Glue g = raeunStarted();
		g.to(10);
		g.feed.raeunInteraction(g.tick, 63577);
		g.feed.raeunInteraction(g.tick, 63577); // Retry is a click, not another completed traversal.
		g.to(40);
		g.feed.xp(g.tick, "slow", "Agility", 383, 100668);
		g.to(41);
		g.feed.raeunInteraction(g.tick, 63595);
		g.to(52);
		g.feed.xp(g.tick, "stone", "Agility", 3, 100671);
		g.to(53);
		g.feed.xp(g.tick, "unmatched", "Agility", 3, 100674);
		g.to(54);

		View v = view(g.feed);
		assertTrue(v.rows.stream().anyMatch(r -> r.label.equals("Slow gaps") && r.value.equals("1 · 18s")));
		assertTrue(v.rows.stream().anyMatch(r -> r.label.equals("Fast / advanced") && r.value.equals("1 · 0s")));
		assertEquals(0, course(v).handsFreeTicks);
		assertTrue(v.rows.stream().anyMatch(r -> r.label.equals("XP-matched traversals") && r.value.equals("4")));
		assertEquals(5, course(v).courseClicks);
		assertEquals(3, course(v).strayXp, "a subsequent no-click gain remains observed and unclaimed");
	}

	@Test
	public void raeunRatesAreAboutCourseTimeNotBankTrips() throws Exception {
		View v = view(raeunStarted().feed);
		assertTrue(v.notes.stream().noneMatch(n -> n.toLowerCase(java.util.Locale.ROOT).contains("bank trip")), String.valueOf(v.notes));
	}

	@Test
	public void raeunCourseDetailResetsOnANewLogin() throws Exception {
		Glue g = raeunStarted();
		g.to(10);
		g.feed.raeunInteraction(g.tick, 63583);
		g.to(14);
		g.feed.xp(g.tick, "gap", "Agility", 948, 101233);
		g.feed.raeunLapReceipt(g.tick, "lap", "Lap duration: 2:04.80");
		g.to(g.tick + 1);
		assertEquals(1, course(view(g.feed)).laps);
		g.feed.logout();
		g.login(B);
		g.to(g.tick + 2);
		assertNull(view(g.feed), "a new login starts with nothing");
	}

	@Test
	public void raeunRejectsChestGenericXpAndRetiredFinish() throws Exception {
		Glue g = new Glue();
		g.login(A);
		g.to(1);
		g.feed.raeunInteraction(g.tick, 63481);
		g.feed.xp(g.tick, "chest", "Thieving", 100, 100100);
		g.feed.xp(g.tick, "lamp", "Agility", 950, 100950);
		g.feed.raeunLapReceipt(g.tick, "other", "Lap duration: 1:00.00");
		g.to(2);
		assertNull(view(g.feed));
		g.feed.raeunInteraction(g.tick, 63583);
		g.feed.pause(g.tick);
		g.feed.resume(g.tick);
		// A world hop cancels the old click; late XP and a receipt must not count it.
		g.to(2 + RaeunAdapter.CLICK_WINDOW + 1);
		g.feed.xp(g.tick, "after-hop", "Agility", 950, 101900);
		g.feed.raeunLapReceipt(g.tick, "late", "Lap duration: 2:04.80");
		g.to(g.tick + 1);
		assertNull(view(g.feed));
	}

	@Test
	public void unsupportedSignalsProduceNoView() throws Exception {
		Glue g = new Glue();
		g.login(A);
		for (int i = 0; i < 20; i++) {
			g.to(g.tick + 3);
			g.feed.chat(g.tick, "c" + (++g.ids), "Welcome to Old School RuneScape.");
		}
		assertNull(view(g.feed), "no supported activity: unknown, never simulated");
		assertTrue(g.feed.polledVars().length > 0, "the engine names the vars the glue must poll");
	}
}
