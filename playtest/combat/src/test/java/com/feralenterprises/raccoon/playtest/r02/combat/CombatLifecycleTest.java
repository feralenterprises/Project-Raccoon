package com.feralenterprises.raccoon.playtest.r02.combat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Plan;
import gg.feral.burrow.core.TieredOutfitterCatalog;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

/**
 * Solis review of #17: start, stop with outstanding requests, restart. After close no planner or setup callback runs,
 * both workers are stopped (nothing waits on the EDT), and a new advisor plans normally. Current Activity: after close
 * nothing is published; a queued view from an earlier login of the same account is never shown.
 */
public class CombatLifecycleTest {
	static final String A = "live-aaaaaaaaaaaa";

	static FixtureSnapshot ownedKit() {
		String m = BurrowCombatAdvisor.method("Vorkath", "ranged");
		var p = TieredOutfitterCatalog.find("Vorkath", m, Tier.RECOMMENDED).profile();
		Map<Integer, Long> bank = new LinkedHashMap<>();
		Map<Integer, String> names = new LinkedHashMap<>();
		for (Item i : p.gear()) if (i != null && i.id() > 0) { bank.merge(i.id(), (long) Math.max(1, i.amount()), Long::sum); names.put(i.id(), i.name()); }
		for (Item i : p.inventory()) if (i != null && i.id() > 0) { bank.merge(i.id(), (long) Math.max(1, i.amount()) * 4, Long::sum); names.put(i.id(), i.name()); }
		return BurrowCombatAdvisorTest.snapshot(A, 1, bank, names);
	}

	static void drain() throws Exception { for (int i = 0; i < 3; i++) SwingUtilities.invokeAndWait(() -> { }); }

	@Test
	public void stopWithOutstandingRequestsDeliversNothingAndRestartPlans() throws Exception {
		BurrowCombatAdvisor first = new BurrowCombatAdvisor((e, d) -> { }, Files.createTempDirectory("r02-life"));
		AtomicInteger delivered = new AtomicInteger();
		FixtureSnapshot s = ownedKit();
		SwingUtilities.invokeAndWait(() -> {
			first.bestInBank(s, "Vorkath", "ranged", p -> delivered.incrementAndGet());           // outstanding on the worker
			first.loadouts(s, r -> delivered.incrementAndGet());                                   // outstanding on the IO thread
			first.close();                                                                           // host stop, on the EDT, no wait
		});
		Thread.sleep(3000);
		drain();
		assertTrue(delivered.get() == 0, "no delivery after disposal: " + delivered.get());
		assertTrue(first.workersStopped(), "both workers told to stop");
		assertFalse(first.storesLoadouts());
		SwingUtilities.invokeAndWait(() -> first.bestInBank(s, "Vorkath", "ranged", p -> delivered.incrementAndGet()));
		Thread.sleep(500);
		drain();
		assertTrue(delivered.get() == 0, "a request after close is ignored");
		SwingUtilities.invokeAndWait(first::close); // idempotent

		BurrowCombatAdvisor restarted = new BurrowCombatAdvisor((e, d) -> { }, Files.createTempDirectory("r02-life"));
		Plan p = BurrowCombatAdvisorTest.plan(restarted, s, "Vorkath", "ranged");
		assertNotNull(p, "the restarted planner delivers");
		SwingUtilities.invokeAndWait(restarted::close);
	}

	static final class Glue {
		final BurrowActivityFeed feed = new BurrowActivityFeed((e, d) -> { });
		final Map<Integer, Integer> inv = new LinkedHashMap<>();
		long tick, xp = 100_000;
		int ids;
		void to(long target) { while (tick < target) { tick++; feed.tick(tick, false, new int[] {12850}, 3200, 3200, 0, -1, Collections.emptyMap()); } }
		void chopFor(int cuts) {
			for (int i = 0; i < cuts; i++) {
				to(tick + 4);
				feed.chat(tick, "c" + (++ids), "You get some logs.");
				xp += 25;
				feed.xp(tick, "x" + (++ids), "Woodcutting", 25, xp);
				inv.merge(gg.feral.burrow.core.activity.WoodcuttingAdapter.OAK_LOGS, 1, Integer::sum);
				feed.inventory(tick, new LinkedHashMap<>(inv), Collections.emptyMap());
			}
			to(tick + 1);
		}
	}

	@Test
	public void aQueuedViewFromAnEarlierLoginOfTheSameAccountIsNeverShown() throws Exception {
		Glue g = new Glue();
		List<ActivityFeed.View> seen = Collections.synchronizedList(new ArrayList<>());
		SwingUtilities.invokeAndWait(() -> g.feed.onChange(() -> seen.add(g.feed.view())));
		// Everything below happens on this (client) thread before the EDT runs: the views are queued, not yet shown.
		SwingUtilities.invokeAndWait(() -> { });
		Runnable[] block = new Runnable[1];
		java.util.concurrent.CountDownLatch hold = new java.util.concurrent.CountDownLatch(1), held = new java.util.concurrent.CountDownLatch(1);
		SwingUtilities.invokeLater(() -> { held.countDown(); try { hold.await(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } });
		held.await();
		g.feed.login(A, g.tick);
		g.chopFor(6);            // a view for login 1 is queued
		g.feed.logout();
		g.feed.login(A, g.tick); // same account, new login: nothing tracked yet
		hold.countDown();
		drain();
		assertTrue(seen.stream().allMatch(v -> v == null), "login 1's queued session never reaches login 2: " + seen.size());
		assertNull(view(g.feed));
	}

	@Test
	public void afterCloseNothingIsPublished() throws Exception {
		Glue g = new Glue();
		AtomicInteger changes = new AtomicInteger();
		SwingUtilities.invokeAndWait(() -> g.feed.onChange(changes::incrementAndGet));
		g.feed.login(A, g.tick);
		g.chopFor(6);
		drain();
		assertNotNull(view(g.feed), "tracked before close");
		int before = changes.get();
		SwingUtilities.invokeAndWait(g.feed::close);
		g.chopFor(6);
		g.feed.login(A, g.tick);
		g.chopFor(6);
		drain();
		assertNull(view(g.feed), "closed: no view");
		assertTrue(changes.get() == before, "no listener runs after close");
		assertTrue(g.feed.polledVars().length > 0);
	}

	static ActivityFeed.View view(ActivityFeed f) throws Exception {
		ActivityFeed.View[] v = new ActivityFeed.View[1];
		SwingUtilities.invokeAndWait(() -> v[0] = f.view());
		return v[0];
	}
}
