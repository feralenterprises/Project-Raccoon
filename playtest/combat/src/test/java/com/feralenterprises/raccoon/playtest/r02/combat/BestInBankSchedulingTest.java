package com.feralenterprises.raccoon.playtest.r02.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.host.LiveSnapshots;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Mode;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Plan;
import gg.feral.burrow.core.AccountContext;
import gg.feral.burrow.core.BankEvidence;
import gg.feral.burrow.core.BestBankPreloader;
import gg.feral.burrow.core.FeralGearLabBestBank;
import gg.feral.burrow.core.TieredOutfitterCatalog;
import gg.feral.burrow.core.ItemFacts;
import gg.feral.burrow.core.RunePouchEvidence;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.gearlab.TptOptimizerBridge;
import gg.feral.burrow.gearlab.data.CombatClass;
import gg.feral.burrow.pathfinder.SuggestionEngine.WorldAccess;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

/**
 * Solis review of #32: newest-request scheduling with a real-size bank. Superseded requests (another boss, style, mode
 * or account) are never answered and never starve the newest one; a request under endless churn ends within a
 * wall-clock budget; and end to end through the advisor only the newest selection is delivered, for its own account.
 */
public class BestInBankSchedulingTest {
	/** The newest-request check and the callback are separate steps on the planner thread. */
	static final long TOLERANCE = TimeUnit.MILLISECONDS.toNanos(100);
	/** A real-size bank: the members test bank plus catalogued gear up to {@code cap} item types. */
	static Map<Integer, Integer> bigBank(int cap) {
		Map<Integer, Integer> bank = new LinkedHashMap<>();
		BestInBankRecoveryTest.bank().forEach((id, q) -> bank.put(id, (int) Math.min(Integer.MAX_VALUE, q)));
		for (int id = 1; id < 30000 && bank.size() < cap; id++) {
			var it = gg.feral.burrow.gearlab.TptOptimizerBridge.catalogItem(id);
			if (it != null) bank.putIfAbsent(id, it.getSlot() == gg.feral.burrow.gearlab.data.Slot.AMMO ? 1000 : 1);
		}
		return bank;
	}

	static BankEvidence evidence(Map<Integer, Integer> bank, int n) {
		Map<Integer, Integer> held = new LinkedHashMap<>(bank);
		held.put(995, 1_000_000 + n);
		return new BankEvidence(held, Map.of(), Map.of(), BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT, 1L + n, true, false);
	}

	static AccountContext members() {
		Map<String, Integer> lv = new LinkedHashMap<>();
		for (String s : new String[] {"Attack", "Strength", "Defence", "Ranged", "Magic", "Prayer", "Hitpoints", "Slayer"}) lv.put(s, 92);
		return new AccountContext(lv, Map.of(), RunePouchEvidence.UNKNOWN, AccountContext.Spellbook.UNKNOWN, WorldAccess.MEMBERS);
	}

	static BestBankPreloader.Key key(String boss, String style) {
		return new BestBankPreloader.Key(boss, BurrowCombatAdvisor.method(boss, style), Tier.RECOMMENDED);
	}

	/** Observes new evidence every few milliseconds on its own thread until stopped. */
	static Thread churn(BestBankPreloader pre, Map<Integer, Integer> bank, AccountContext ctx, AtomicBoolean on) {
		Thread t = new Thread(() -> {
			int n = 1;
			while (on.get()) {
				pre.observe(evidence(bank, n++), ctx, ItemFacts.catalogDerived(), Map.of());
				try { Thread.sleep(25); } catch (InterruptedException e) { return; }
			}
		});
		t.setDaemon(true);
		t.start();
		return t;
	}

	@Test
	public void onlyTheNewestOfRapidRequestsIsAnswered() throws Exception {
		Map<Integer, Integer> bank = bigBank(800);
		AccountContext ctx = members();
		String[][] selections = {{"Zulrah", "magic"}, {"Vorkath", "ranged"}, {"Grotesque Guardians", "melee"}, {"General Graardor", "melee"},
			{"Dagannoth Rex", "melee"}, {"Brutus", "ranged"}, {"Kalphite Queen", "melee"}, {"Kalphite Queen", "ranged"}};
		try (BestBankPreloader pre = new BestBankPreloader(BestBankPreloader.knownProfiles())) {
			pre.pauseForOutfitter(true);
			pre.observe(evidence(bank, 0), ctx, ItemFacts.catalogDerived(), Map.of());
			AtomicBoolean on = new AtomicBoolean(true);
			Thread hammer = churn(pre, bank, ctx, on);
			List<Integer> answered = new CopyOnWriteArrayList<>();
			long[] askedAt = new long[selections.length], answeredAt = new long[selections.length];
			CountDownLatch newest = new CountDownLatch(1);
			for (int i = 0; i < selections.length; i++) {
				int me = i;
				askedAt[i] = System.nanoTime();
				pre.request(key(selections[i][0], selections[i][1]), r -> {
					answeredAt[me] = System.nanoTime(); answered.add(me); if (me == selections.length - 1) newest.countDown();
				});
				Thread.sleep(60);
			}
			Thread.sleep(1500); // churn continues after the last selection
			on.set(false);
			hammer.join();
			long settled = System.nanoTime();
			assertTrue(newest.await(30, TimeUnit.SECONDS), "the newest selection is answered once the bank settles; answered " + answered);
			long ms = (System.nanoTime() - settled) / 1_000_000;
			assertTrue(ms < 30_000, "promptly (" + ms + " ms)");
			assertTrue(answered.contains(selections.length - 1));
			for (int i : answered) if (i < selections.length - 1)
				assertTrue(answeredAt[i] < askedAt[i + 1] + TOLERANCE, "selection " + i + " was answered only while it was the newest; answered " + answered);
		}
	}

	@Test
	public void aSlowOlderRequestNeverStarvesTheNewest() throws Exception {
		Map<Integer, Integer> bank = bigBank(800);
		AccountContext ctx = members();
		try (BestBankPreloader pre = new BestBankPreloader(BestBankPreloader.knownProfiles())) {
			pre.pauseForOutfitter(true);
			pre.observe(evidence(bank, 0), ctx, ItemFacts.catalogDerived(), Map.of());
			AtomicBoolean on = new AtomicBoolean(true);
			Thread hammer = churn(pre, bank, ctx, on);
			java.util.concurrent.atomic.AtomicLong olderAnsweredAt = new java.util.concurrent.atomic.AtomicLong();
			// The slowest plan (Zulrah hybrid) under continuous churn: retried against each new bank.
			String hybrid = gg.feral.burrow.core.TieredOutfitterCatalog.methods("Zulrah").stream().filter(m -> m.startsWith("Hybrid")).findFirst().orElseThrow();
			pre.request(new BestBankPreloader.Key("Zulrah", hybrid, Tier.RECOMMENDED), r -> olderAnsweredAt.set(System.nanoTime()));
			Thread.sleep(6000);
			on.set(false);
			hammer.join();
			CountDownLatch got = new CountDownLatch(1);
			long asked = System.nanoTime();
			pre.request(key("Vorkath", "ranged"), r -> got.countDown());
			assertTrue(got.await(20, TimeUnit.SECONDS), "the newest request is not queued behind the older request's retries");
			long ms = (System.nanoTime() - asked) / 1_000_000;
			assertTrue(olderAnsweredAt.get() == 0 || olderAnsweredAt.get() < asked + TOLERANCE, "the older request is never answered once superseded");
			assertTrue(ms < 20_000, "newest answered in " + ms + " ms");
		}
	}

	@Test
	public void activeHybridStopsBeforeAnotherSelectionAfterSupersession() throws Exception {
		var bank = bigBank(800);
		String method = TieredOutfitterCatalog.methods("Zulrah").stream().filter(m -> m.startsWith("Hybrid")).findFirst().orElseThrow();
		var hybrid = new BestBankPreloader.Key("Zulrah", method, Tier.RECOMMENDED);
		var newer = key("Vorkath", "ranged");
		var reachedPhase = new CountDownLatch(1);
		var release = new CountDownLatch(1);
		var latest = new CountDownLatch(1);
		var phases = new AtomicInteger();
		var retiredCallbacks = new AtomicInteger();
		var previousSink = FeralGearLabBestBank.auditSink;
		FeralGearLabBestBank.auditSink = trace -> {
			if (trace == null || !"Zulrah".equals(trace.boss()) || phases.incrementAndGet() != 1) return;
			reachedPhase.countDown();
			try { release.await(15, TimeUnit.SECONDS); }
			catch (InterruptedException stopped) { Thread.currentThread().interrupt(); }
		};
		try (var pre = new BestBankPreloader(List.of(hybrid, newer))) {
			pre.pauseForOutfitter(true);
			pre.observe(evidence(bank, 0), members(), ItemFacts.catalogDerived(), Map.of());
			pre.request(hybrid, ignored -> retiredCallbacks.incrementAndGet());
			assertTrue(reachedPhase.await(15, TimeUnit.SECONDS), "the first hybrid phase finished and parked");
			pre.request(newer, ignored -> latest.countDown());
			release.countDown();
			assertTrue(latest.await(20, TimeUnit.SECONDS), "the new request finished");
			assertEquals(1, phases.get(), "the retired hybrid did not start another phase");
			assertEquals(0, retiredCallbacks.get());
			assertTrue(pre.cached(hybrid).isEmpty(), "no partial plan was cached");
			assertEquals(0, pre.failedProfileCount(), "cancellation is not a planner failure");
		} finally {
			release.countDown();
			FeralGearLabBestBank.auditSink = previousSink;
		}
	}

	@Test
	public void optimizerBridgeRejectsPartialResultsWhenSearchIsCancelled() {
		var request = new TptOptimizerBridge.Request();
		request.monster = FeralGearLabBestBank.target("Vorkath", CombatClass.RANGED);
		request.combatClass = CombatClass.RANGED;
		request.holdings = Map.of(9185, 1L, 9244, 1000L);
		var complete = TptOptimizerBridge.optimize(request);
		assertTrue(complete.result != null, complete.failure);

		var polls = new AtomicInteger();
		assertThrows(CancellationException.class, () -> TptOptimizerBridge.optimize(request, () -> polls.incrementAndGet() >= 3));
		assertTrue(polls.get() >= 4, "the bridge passes cancellation to the optimizer and checks it again before returning");
	}

	/** End to end: rapid boss, style, mode and account changes with a real-size bank; only the newest selection arrives. */
	@Test
	public void throughTheAdvisorOnlyTheNewestSelectionIsDelivered() throws Exception {
		Map<Integer, Integer> bank = bigBank(800);
		BurrowCombatAdvisor adv = new BurrowCombatAdvisor((e, d) -> { });
		try {
			Object[][] seq = {
				{"live-aaaaaaaaaaaa", "Zulrah", "magic", Mode.DPS}, {"live-aaaaaaaaaaaa", "Vorkath", "ranged", Mode.BALANCED},
				{"live-aaaaaaaaaaaa", "Vorkath", "melee", Mode.DPS}, {"live-bbbbbbbbbbbb", "Grotesque Guardians", "melee", Mode.DPS},
				{"live-aaaaaaaaaaaa", "Dagannoth Rex", "melee", Mode.BALANCED}, {"live-bbbbbbbbbbbb", "Kalphite Queen", "ranged", Mode.BALANCED}};
			List<Integer> delivered = new CopyOnWriteArrayList<>();
			long[] askedAt = new long[seq.length], deliveredAt = new long[seq.length];
			AtomicReference<Plan> last = new AtomicReference<>();
			CountDownLatch newest = new CountDownLatch(1);
			for (int i = 0; i < seq.length; i++) {
				int me = i;
				FixtureSnapshot s = live((String) seq[i][0], bank, i);
				askedAt[i] = System.nanoTime();
				SwingUtilities.invokeAndWait(() -> adv.bestInBank(s, (String) seq[me][1], (String) seq[me][2], (Mode) seq[me][3], p -> {
					deliveredAt[me] = System.nanoTime();
					delivered.add(me);
					if (me == seq.length - 1) { last.set(p); newest.countDown(); }
				}));
				Thread.sleep(40);
			}
			assertTrue(newest.await(60, TimeUnit.SECONDS), "the newest selection arrives; delivered " + delivered);
			Plan p = last.get();
			assertTrue(p.trust.contains("Balanced"), "planned in the newest mode: " + p.trust);
			assertTrue(p.method.toLowerCase(java.util.Locale.ROOT).contains("ranged"), "for the newest style: " + p.method);
			Thread.sleep(500);
			// A fast answer may arrive while its selection is still the newest; nothing arrives after it is superseded.
			for (int i : delivered) if (i < seq.length - 1)
				assertTrue(deliveredAt[i] < askedAt[i + 1] + TOLERANCE, "selection " + i + " was delivered after it was superseded; delivered " + delivered);
		} finally { adv.close(); }
	}

	static FixtureSnapshot live(String key, Map<Integer, Integer> bank, int revision) {
		LiveObservation.Builder b = LiveObservation.builder(key, BestInBankRecoveryTest.T).displayName("Feralologist");
		for (String s : BurrowCombatAdvisorTest.SKILLS) b.skill(s, 92, 6_600_000L);
		Map<Integer, Long> held = new LinkedHashMap<>();
		bank.forEach((id, q) -> held.put(id, (long) q));
		held.put(995, 1_000_000L + revision);
		b.equipment(new LinkedHashMap<>()).inventory(new LinkedHashMap<>()).bank(held, BestInBankRecoveryTest.T).membersWorld(true);
		return LiveSnapshots.build(b.build(), AccountScope.of(key, 1), 1, 1 + revision);
	}
}
