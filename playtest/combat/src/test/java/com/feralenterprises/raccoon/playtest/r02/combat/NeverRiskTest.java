package com.feralenterprises.raccoon.playtest.r02.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Cell;
import com.feralenterprises.raccoon.playtest.r02.shared.WildernessCheck;
import gg.feral.burrow.core.BankEvidence;
import gg.feral.burrow.core.BestBankPlanner;
import gg.feral.burrow.core.BestBankPreloader;
import gg.feral.burrow.core.HybridRosters;
import gg.feral.burrow.core.ItemFacts;
import gg.feral.burrow.core.NeverRisk;
import gg.feral.burrow.core.OwnedGearStats;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

/**
 * WILD-001 Never Risk (owner decision 2026-11-30): an absolute, account-wide exclusion from every Wilderness activity,
 * objective, equipment, inventory and switch, whatever the budget or protection; variants cannot bypass it; new accounts
 * start empty; non-Wilderness planning is unaffected; saved setups are flagged, never changed.
 */
public class NeverRiskTest {
	private static final int WHIP = 4151, DEFENDER = 12954, SHARK = 385;
	/** Worn-list index of the ammunition slot (GearKnowledge.Slot order: head, cape, neck, ammo, weapon, ...). */
	private static final int AMMO = 3;

	@Test
	public void variantsCannotBypassTheExclusion() throws Exception {
		NeverRisk none = NeverRisk.of(List.of());
		assertTrue(none.isEmpty() && !none.covers(WHIP), "a new account's list is empty");
		// Charged jewellery is grouped by RuneLite's variation mapping: every variant of a chosen item is covered.
		int glory = 1712; // Amulet of glory(4)
		NeverRisk never = NeverRisk.of(List.of(glory));
		Class<?> mapping = Class.forName("net.runelite.client.game.ItemVariationMapping");
		int base = (Integer) mapping.getMethod("map", int.class).invoke(null, glory);
		@SuppressWarnings("unchecked") java.util.Collection<Integer> variants = (java.util.Collection<Integer>) mapping.getMethod("getVariations", int.class).invoke(null, base);
		assertTrue(variants.size() > 1, "glory has charge variants: " + variants);
		for (int v : variants) assertTrue(never.covers(v), "variant " + v + " of a Never Risk item is covered");
		assertTrue(!never.covers(WHIP), "an unrelated item is not covered");
	}

	@Test
	public void excludedFromEveryContainerAndNothingElseChanges() {
		BankEvidence ev = new BankEvidence(Map.of(WHIP, 1, SHARK, 20), Map.of(WHIP, 1, SHARK, 5), Map.of(WHIP, 1, DEFENDER, 1),
			BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT, 7L, true, false);
		BankEvidence out = NeverRisk.of(List.of(WHIP)).exclude(ev);
		assertEquals(Map.of(SHARK, 20), out.bank());
		assertEquals(Map.of(SHARK, 5), out.inventory());
		assertEquals(Map.of(DEFENDER, 1), out.equipment());
		assertEquals(ev.population(), out.population());
		assertEquals(ev.observedAtMillis(), out.observedAtMillis());
		assertTrue(NeverRisk.NONE.exclude(ev) == ev, "an empty list leaves the evidence untouched");
		assertTrue(ev.bank().containsKey(WHIP), "the account's own evidence is never changed");
		org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> BurrowCombatAdvisor.wildernessPlanningEvidence(ev, null),
			"no Wilderness plan while the account's Never Risk items are unknown");
	}

	/** Every objective plans without a Never Risk item, in any slot or the inventory, while it stays available elsewhere. */
	@Test
	public void noObjectiveCanChooseANeverRiskItem() {
		String boss = "Vorkath", method = "Ranged crossbow";
		BankEvidence ev = new BankEvidence(BestInBankModesTest.bank(), Map.of(), Map.of(), BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT, 1L, true, false);
		var dps = BestInBankModesTest.select(boss, method, OwnedGearStats.Focus.DPS, ev);
		assertTrue(dps.ok(), dps.failure());
		int weapon = BestInBankModesTest.weapon(dps);
		assertTrue(weapon > 0, "the unrestricted plan has a weapon");
		// Exclude every worn armour item (not the weapon or its bolts), so each objective must plan without them.
		List<Integer> chosen = new ArrayList<>();
		for (int slot = 0; slot < dps.worn().size(); slot++) {
			var item = dps.worn().get(slot);
			if (item != null && slot != AMMO && slot != BestInBankRecoveryTest.WEAPON) chosen.add(item.itemId());
		}
		assertTrue(!chosen.isEmpty(), "the unrestricted plan wears armour: " + dps.worn());
		NeverRisk never = NeverRisk.of(chosen);
		BankEvidence safe = never.exclude(ev);
		for (OwnedGearStats.Focus focus : List.of(OwnedGearStats.Focus.DPS, OwnedGearStats.Focus.BALANCED, OwnedGearStats.Focus.DEFENSIVE)) {
			var s = BestInBankModesTest.select(boss, method, focus, safe);
			assertTrue(s.ok(), focus + ": still plans without the Never Risk items: " + s.failure());
			for (var item : s.worn()) assertTrue(item == null || !never.covers(item.itemId()), focus + ": a Never Risk item is never worn: " + item);
			assertTrue(BestInBankModesTest.weapon(s) > 0, focus + ": the plan still has a weapon");
		}
		// Removing the only weapon leaves no plan rather than a plan with it.
		var noWeapon = BestInBankModesTest.select(boss, method, OwnedGearStats.Focus.DPS, NeverRisk.of(List.of(weapon)).exclude(ev));
		assertTrue(!noWeapon.ok() || BestInBankModesTest.weapon(noWeapon) != weapon, "the Never Risk weapon is never planned");
		var outside = BestInBankModesTest.select(boss, method, OwnedGearStats.Focus.DPS, ev);
		assertEquals(weapon, BestInBankModesTest.weapon(outside), "outside the Wilderness the same item is still planned");
	}

	/** Switches: a hybrid plan from evidence without a Never Risk item never carries it in any stage or the inventory. */
	@Test
	public void switchesAndInventoryNeverCarryANeverRiskItem() throws Exception {
		Map<Integer, Integer> bank = BestInBankSchedulingTest.bigBank(800);
		try (BestBankPreloader pre = new BestBankPreloader(BestBankPreloader.knownProfiles())) {
			pre.pauseForOutfitter(true);
			pre.observe(BestInBankSchedulingTest.evidence(bank, 0), BestInBankSchedulingTest.members(), ItemFacts.catalogDerived(), Map.of());
			BestBankPlanner.Plan open = plan(pre, "Phantom Muspah", "Hybrid · ranged + magic");
			List<Integer> used = new ArrayList<>();
			for (HybridRosters.Stage st : open.hybridStages()) for (var i : st.gear()) if (i != null) used.add(i.id());
			assertTrue(used.size() > 2, "the hybrid plan uses several items: " + used);
			int excluded = used.get(0);
			BankEvidence safe = NeverRisk.of(List.of(excluded)).exclude(BestInBankSchedulingTest.evidence(bank, 1));
			pre.observe(safe, BestInBankSchedulingTest.members(), ItemFacts.catalogDerived(), Map.of());
			BestBankPlanner.Plan p = plan(pre, "Phantom Muspah", "Hybrid · ranged + magic");
			for (HybridRosters.Stage st : p.hybridStages()) for (var i : st.gear()) assertTrue(i == null || i.id() != excluded, "no stage wears it");
			for (var c : p.inventory()) assertTrue(c.shown() == null || c.shown().id() != excluded, "no switch or supply carries it");
		}
	}

	@Test
	public void storedPerAccountEmptyByDefaultAndUnknownWhenUnreadable() throws Exception {
		Path dir = Files.createTempDirectory("never-risk");
		FixtureSnapshot a = BestInBankModesTest.live("live-aaaaaaaaaaaa"), b = BestInBankModesTest.live("live-bbbbbbbbbbbb");
		String acc = a.scope().account(), other = b.scope().account();
		BurrowCombatAdvisor first = new BurrowCombatAdvisor((e, d) -> { }, dir);
		try {
			SwingUtilities.invokeAndWait(() -> assertNull(first.neverRisk(acc), "unknown until read"));
			BestInBankModesTest.await(done -> first.loadWilderness(a, done));
			SwingUtilities.invokeAndWait(() -> {
				assertEquals(Set.of(), first.neverRisk(acc), "a new account is empty");
				assertNull(first.riskBudget(acc), "no budget by default (no invented default)");
			});
			BestInBankModesTest.await(done -> first.setNeverRisk(a, Set.of(WHIP), done));
			BestInBankModesTest.await(done -> first.setRiskBudget(a, 250_000L, done));
		} finally { first.close(); }
		List<Path> files = new ArrayList<>();
		try (var list = Files.list(dir)) { list.forEach(files::add); }
		assertEquals(1, files.size(), "one file for the account: " + files);
		assertTrue(files.get(0).getFileName().toString().matches("wilderness_risk_[0-9a-f]{1,16}\\.txt"), files.get(0).toString());
		BurrowCombatAdvisor second = new BurrowCombatAdvisor((e, d) -> { }, dir);
		try {
			BestInBankModesTest.await(done -> second.loadWilderness(a, done));
			BestInBankModesTest.await(done -> second.loadWilderness(b, done));
			SwingUtilities.invokeAndWait(() -> {
				assertEquals(Set.of(WHIP), second.neverRisk(acc), "kept for the account");
				assertTrue(Long.valueOf(250_000L).equals(second.riskBudget(acc)), "budget kept");
				assertEquals(Set.of(), second.neverRisk(other), "never another account's");
				assertNull(second.riskBudget(other));
				// A saved setup carrying the whip as a switch is flagged and left unchanged.
				List<Cell> gear = cells(11, 4, DEFENDER), inv = cells(28, 0, WHIP);
				WildernessCheck c = second.wildernessCheck(a, gear, inv);
				assertNotNull(c);
				assertEquals(WildernessCheck.Verdict.NEVER_RISK_CONFLICT, c.verdict);
				assertEquals(1, c.neverRisk.size(), "the switch item is flagged: " + c.neverRisk);
				assertEquals(WHIP, inv.get(0).itemId, "the setup is not changed");
				WildernessCheck clean = second.wildernessCheck(b, gear, inv);
				assertTrue(clean.verdict != WildernessCheck.Verdict.NEVER_RISK_CONFLICT && clean.verdict != WildernessCheck.Verdict.WITHIN_BUDGET,
					"another account has no Never Risk items, and nothing is certified safe: " + clean.verdict);
			});
		} finally { second.close(); }
		Files.writeString(files.get(0), "never\tnot-a-number\n");
		BurrowCombatAdvisor third = new BurrowCombatAdvisor((e, d) -> { }, dir);
		try {
			BestInBankModesTest.await(done -> third.loadWilderness(a, done));
			SwingUtilities.invokeAndWait(() -> {
				WildernessCheck c = third.wildernessCheck(a, cells(11, 4, DEFENDER), cells(28, 0, SHARK));
				assertEquals(WildernessCheck.Verdict.UNKNOWN, c.verdict, "unreadable Never Risk items are unknown, never none");
				assertNull(third.neverRiskOf(acc));
			});
		} finally { third.close(); }
		assertEquals(Set.of(WHIP, 12954), BurrowCombatAdvisor.parseNeverRisk(BurrowCombatAdvisor.formatWilderness(Set.of(12954, WHIP), 5L)));
		assertTrue(Long.valueOf(5L).equals(BurrowCombatAdvisor.parseRiskBudget(BurrowCombatAdvisor.formatWilderness(Set.of(), 5L))), "budget round trip");
		assertNull(BurrowCombatAdvisor.parseRiskBudget(BurrowCombatAdvisor.formatWilderness(Set.of(WHIP), null)));
	}

	static List<Cell> cells(int size, int slot, int id) {
		List<Cell> out = new ArrayList<>();
		for (int i = 0; i < size; i++) out.add(i == slot ? new Cell(Cell.Kind.OWNED, id, 1, id, "Item " + id, "") : new Cell(Cell.Kind.EMPTY, 0, 0, 0, "", ""));
		return out;
	}

	private static BestBankPlanner.Plan plan(BestBankPreloader pre, String boss, String method) throws Exception {
		AtomicReference<BestBankPlanner.Plan> out = new AtomicReference<>();
		CountDownLatch got = new CountDownLatch(1);
		pre.request(new BestBankPreloader.Key(boss, method, Tier.RECOMMENDED), r -> { out.set(r.plan()); got.countDown(); });
		assertTrue(got.await(120, TimeUnit.SECONDS), boss + " plan arrives");
		return out.get();
	}
}
