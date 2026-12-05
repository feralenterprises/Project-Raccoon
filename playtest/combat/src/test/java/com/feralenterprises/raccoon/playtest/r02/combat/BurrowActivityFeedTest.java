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
	@Test
	public void spindelIsEphemeralAndAccountScoped() throws Exception {
		Glue g = new Glue();
		g.login(A);
		g.feed.spindelTarget(1, 7);
		g.to(1);
		assertEquals("Spindel", view(g.feed).title);
		g.feed.spindelDefeat(1, 7);
		g.feed.spindelCountReceipt(1, "Your Spindel kill count is: 47.");
		g.feed.spindelTarget(2, -1);
		g.to(2);
		View end = view(g.feed);
		assertFalse(end.active);
		assertEquals("1", end.rows.get(1).value);
		g.feed.pause(2);
		g.feed.resume(2);
		g.to(3);
		assertNull(view(g.feed), "hop retires the encounter and any queued view");
		g.feed.spindelTarget(4, 8);
		g.to(4);
		assertEquals("—", view(g.feed).rows.get(1).value);
		g.login(B);
		g.to(5);
		assertNull(view(g.feed), "account switch retires the encounter");
	}

}
