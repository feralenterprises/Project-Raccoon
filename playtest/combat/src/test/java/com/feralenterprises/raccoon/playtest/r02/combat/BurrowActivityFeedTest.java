package com.feralenterprises.raccoon.playtest.r02.combat;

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
		g.feed.xp(g.tick, "after-hop", "Agility", 950, 101900);
		g.feed.raeunLapReceipt(g.tick, "late", "Lap duration: 2:04.80");
		g.to(3);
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
