package com.feralenterprises.raccoon.playtest.r02.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gg.feral.burrow.core.AccountContext;
import gg.feral.burrow.core.BestBankPlanner;
import gg.feral.burrow.core.BestBankPreloader;
import gg.feral.burrow.core.CombatAssumptions;
import gg.feral.burrow.core.HybridRosters;
import gg.feral.burrow.core.ItemFacts;
import gg.feral.burrow.core.TieredOutfitterCatalog;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/**
 * BIB-003.2 (owner decision 2026-11-30): the player's maximum equipment actions per style change is enforced inside the
 * hybrid search. With a real-size bank, Zulrah's hybrid plan is planned with no limit, then with every lower limit:
 * each result either stays within the limit (counted independently from its own stages with the donor's transition
 * rules: two-handed displacement, offhand, ammunition) or is refused with the reason, never silently exceeded.
 */
public class BestInBankSwitchLimitTest {
	@Test
	public void theLimitIsAFeasibilityRuleInsideTheSearch() throws Exception {
		Map<Integer, Integer> bank = BestInBankSchedulingTest.bigBank(800);
		AccountContext ctx = BestInBankSchedulingTest.members();
		String hybrid = TieredOutfitterCatalog.methods("Zulrah").stream().filter(m -> m.startsWith("Hybrid")).findFirst().orElseThrow();
		try (BestBankPreloader pre = new BestBankPreloader(BestBankPreloader.knownProfiles())) {
			pre.pauseForOutfitter(true);
			pre.observe(BestInBankSchedulingTest.evidence(bank, 0), ctx, ItemFacts.catalogDerived(), Map.of());
			BestBankPlanner.Plan open = plan(pre, hybrid);
			int unlimited = HybridRosters.worstActions(open.hybridStages());
			assertTrue(unlimited > 1, "the unlimited hybrid plan changes several items in some style change: " + unlimited);
			assertTrue(open.options().stream().anyMatch(o -> o.startsWith("Equipment changes per style change: no limit set")), "stated: " + open.options());
			List<String> outcomes = new ArrayList<>();
			int feasible = 0;
			for (int limit = unlimited - 1; limit >= 1; limit--) {
				pre.setAssumptions(pre.assumptions().withSwitchLimit("Zulrah", limit));
				assertEquals(limit, pre.assumptions().switchLimit("Zulrah"));
				assertEquals(0, pre.assumptions().switchLimit("Vorkath"), "another boss has no limit");
				BestBankPlanner.Plan p = plan(pre, hybrid);
				int worst = HybridRosters.worstActions(p.hybridStages());
				String reason = "your limit: " + limit;
				boolean refused = p.blockers().stream().anyMatch(x -> x.contains(reason));
				outcomes.add(limit + " -> " + (refused ? "refused" : "worst " + worst));
				if (refused) continue;
				feasible++;
				assertTrue(worst >= 0 && worst <= limit, "limit " + limit + ": the selected setup needs " + worst + " actions: " + p.options());
				String stated = "Equipment changes per style change: at most " + limit;
				assertTrue(p.options().stream().anyMatch(o -> o.startsWith(stated)), "stated: " + p.options());
			}
			assertTrue(feasible > 0, "at least one lower limit is met by a different setup the search found: " + outcomes);
			System.out.println("BestInBankSwitchLimit Zulrah unlimited worst " + unlimited + "; " + outcomes);
			// Removing the limit restores the unlimited result.
			pre.setAssumptions(pre.assumptions().withSwitchLimit("Zulrah", 0));
			assertEquals(unlimited, HybridRosters.worstActions(plan(pre, hybrid).hybridStages()));
		}
	}

	@Test
	public void limitsAreCarriedAndCompared() {
		CombatAssumptions a = CombatAssumptions.DEFAULT.withSwitchLimit("Zulrah", 2);
		assertEquals(2, a.switchLimit("Zulrah"));
		assertEquals(2, a.withSettings(true, false, false).switchLimit("Zulrah"), "kept by every copy");
		assertEquals(2, a.withHybridExecution(gg.feral.burrow.core.HybridExecution.DEFAULT).switchLimit("Zulrah"));
		assertTrue(!a.equals(CombatAssumptions.DEFAULT), "a limit is a planning input (new generation)");
		assertEquals(CombatAssumptions.DEFAULT, a.withSwitchLimit("Zulrah", 0), "0 = no limit");
		assertEquals(0, HybridRosters.worstActions(List.of(new HybridRosters.Stage("Only", gg.feral.burrow.core.CombatStyle.RANGED, "", java.util.Collections.nCopies(11, null)))),
			"a single style has no style change");
	}

	@Test
	public void limitsAreSavedPerAccountAndBossWithTheObjective() throws Exception {
		java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("bib-switch-limits");
		var a = BestInBankModesTest.live("live-aaaaaaaaaaaa");
		var b = BestInBankModesTest.live("live-bbbbbbbbbbbb");
		String acc = a.scope().account(), other = b.scope().account();
		BurrowCombatAdvisor first = new BurrowCombatAdvisor((e, d) -> { }, dir);
		try {
			BestInBankModesTest.await(done -> first.loadObjectives(a, done));
			javax.swing.SwingUtilities.invokeAndWait(() -> {
				assertEquals(0, first.switchLimit(acc, "Zulrah"), "no limit by default");
				assertTrue(first.switchesStyles("Zulrah", "magic") || first.switchesStyles("Zulrah", "ranged"), "Zulrah has a style-changing setup");
				assertTrue(!first.switchesStyles("Vorkath", "ranged"), "a single-style setup has no switch limit");
			});
			BestInBankModesTest.await(done -> first.setObjective(a, "Zulrah", com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Mode.DPS, done));
			BestInBankModesTest.await(done -> first.setSwitchLimit(a, "Zulrah", 2, done));
		} finally { first.close(); }
		BurrowCombatAdvisor second = new BurrowCombatAdvisor((e, d) -> { }, dir);
		try {
			BestInBankModesTest.await(done -> second.loadObjectives(a, done));
			BestInBankModesTest.await(done -> second.loadObjectives(b, done));
			javax.swing.SwingUtilities.invokeAndWait(() -> {
				assertEquals(2, second.switchLimit(acc, "Zulrah"), "kept for the account and boss");
				assertEquals(com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Mode.DPS, second.objective(acc, "Zulrah"), "with its objective");
				assertEquals(0, second.switchLimit(acc, "Vorkath"), "another boss has no limit");
				assertEquals(0, second.switchLimit(other, "Zulrah"), "never another account's");
			});
			BestInBankModesTest.await(done -> second.setSwitchLimit(a, "Zulrah", 0, done));
			javax.swing.SwingUtilities.invokeAndWait(() -> assertEquals(0, second.switchLimit(acc, "Zulrah"), "0 removes the limit"));
		} finally { second.close(); }
		assertEquals(Map.of("Zulrah", 3), BurrowCombatAdvisor.parseSwitchLimits("Zulrah\tDPS\t3\nVorkath\tBALANCED\nBad\tDPS\tx\nNone\tDPS\t0\n"));
		assertEquals("Vorkath\tBALANCED\t4\nZulrah\tDPS\n",
			BurrowCombatAdvisor.formatObjectives(Map.of("Zulrah", com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Mode.DPS), Map.of("Vorkath", 4)),
			"a limit without a chosen objective keeps Balanced");
	}

	private static BestBankPlanner.Plan plan(BestBankPreloader pre, String method) throws Exception {
		AtomicReference<BestBankPlanner.Plan> out = new AtomicReference<>();
		CountDownLatch got = new CountDownLatch(1);
		pre.request(new BestBankPreloader.Key("Zulrah", method, Tier.RECOMMENDED), r -> { out.set(r.plan()); got.countDown(); });
		assertTrue(got.await(120, TimeUnit.SECONDS), "a Zulrah hybrid plan arrives");
		assertNotNull(out.get());
		return out.get();
	}
}
