package com.feralenterprises.raccoon.playtest.r02.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.PrePot;
import gg.feral.burrow.core.BestBankPlanner;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * NATIVE-AUDIT-002 F-10: the pre-pot routine shown with a Best in Bank plan carries the plan's food. Owner native at
 * 8a14db6 (Grotesque Guardians, melee): the plan's inventory held Dark crab ×15 (11936) while the routine said
 * "4. Shark · Owned · Keep for the trip." (the archived Wiki profile's food).
 */
class PrePotPlanFoodTest {
	static final int SHARK = 385, DARK_CRAB = 11936, SUPER_RESTORE = 3024, RING_OF_DUELING = 2552;

	static PrePot routine() {
		List<PrePot.Step> steps = new ArrayList<>();
		steps.add(new PrePot.Step(1, "Ring of dueling", "Owned", "Rub for Ferox Enclave.", RING_OF_DUELING));
		steps.add(new PrePot.Step(2, "Ferox restoration pool", "", "Restores stats.", 0));
		steps.add(new PrePot.Step(3, "Super restore", "Owned", "Keep for the trip.", SUPER_RESTORE));
		steps.add(new PrePot.Step(4, "Shark", "Owned", "Keep for the trip.", SHARK));
		steps.add(new PrePot.Step(5, "Travel", "Unknown", "No researched route.", 0));
		return new PrePot(steps, List.of("Advisory: boosts not observed."));
	}

	static BestBankPlanner.SupplyCell cell(int id, String name, int amount, BestBankPlanner.SupplyStatus status) {
		Item i = new Item(id, name, amount);
		return new BestBankPlanner.SupplyCell(i, i, status, "");
	}

	@Test void planFoodReplacesTheProfileFoodInPlace() {
		List<BestBankPlanner.SupplyCell> inv = new ArrayList<>();
		for (int i = 0; i < 15; i++) inv.add(cell(DARK_CRAB, "Dark crab", 1, BestBankPlanner.SupplyStatus.STOCKED));
		inv.add(cell(SUPER_RESTORE, "Super restore(4)", 1, BestBankPlanner.SupplyStatus.STOCKED));
		PrePot out = BurrowCombatAdvisor.withPlanFood(routine(), inv, Map.of());
		assertTrue(out.steps.stream().noneMatch(s -> s.itemId == SHARK), "no food the plan does not carry");
		PrePot.Step crab = out.steps.stream().filter(s -> s.itemId == DARK_CRAB).findFirst().orElseThrow();
		assertEquals(4, crab.order, "in the profile food's place");
		assertEquals("Dark crab", crab.label);
		assertEquals("Owned", crab.stock);
		assertTrue(crab.detail.contains("15"), "the plan's quantity: " + crab.detail);
		assertEquals(5, out.steps.size(), "potions, restores, travel and rings unchanged");
		assertTrue(out.steps.stream().anyMatch(s -> s.itemId == SUPER_RESTORE), "potions kept");
		assertEquals(routine().warnings, out.warnings);
	}

	@Test void sameFoodIsKeptAsBurrowListedIt() {
		List<BestBankPlanner.SupplyCell> inv = List.of(cell(SHARK, "Shark", 1, BestBankPlanner.SupplyStatus.STOCKED));
		PrePot out = BurrowCombatAdvisor.withPlanFood(routine(), inv, Map.of());
		assertEquals(1, out.steps.stream().filter(s -> s.itemId == SHARK).count());
		assertEquals("Keep for the trip.", out.steps.stream().filter(s -> s.itemId == SHARK).findFirst().orElseThrow().detail);
	}

	@Test void planWithoutOwnedFoodLeavesTheRoutineUnchanged() {
		PrePot r = routine();
		List<BestBankPlanner.SupplyCell> inv = List.of(cell(DARK_CRAB, "Dark crab", 1, BestBankPlanner.SupplyStatus.SHORT),
			cell(SUPER_RESTORE, "Super restore(4)", 1, BestBankPlanner.SupplyStatus.STOCKED));
		assertSame(r, BurrowCombatAdvisor.withPlanFood(r, inv, Map.of()), "a short (unowned) food is never offered as owned");
	}

	@Test void twoPlanFoodsAreBothListed() {
		List<BestBankPlanner.SupplyCell> inv = List.of(cell(DARK_CRAB, "Dark crab", 1, BestBankPlanner.SupplyStatus.STOCKED),
			cell(SHARK + 1, "Unknown id", 1, BestBankPlanner.SupplyStatus.STOCKED));
		PrePot out = BurrowCombatAdvisor.withPlanFood(routine(), inv, Map.of(DARK_CRAB, "Dark crab (live name)"));
		assertTrue(out.steps.stream().anyMatch(s -> s.itemId == DARK_CRAB && s.label.equals("Dark crab (live name)")), "live names win");
		assertTrue(out.steps.stream().noneMatch(s -> s.itemId == SHARK + 1), "a non-food id is not a food step");
	}

	/** Owner live audit 2026-12-12 (Vorkath ranged): "8. Dark crab", "8. Cooked karambwan", "9. Cooked karambwan". */
	@Test void insertedPlanFoodIsNeverListedTwiceAndStepsAreNumberedInOrder() {
		final int KARAMBWAN = 3144;
		List<PrePot.Step> steps = new ArrayList<>(routine().steps);
		steps.add(4, new PrePot.Step(4, "Cooked karambwan", "Owned", "Keep for the trip.", KARAMBWAN));
		List<PrePot.Step> renumbered = new ArrayList<>();
		for (int i = 0; i < steps.size(); i++) { PrePot.Step st = steps.get(i); renumbered.add(new PrePot.Step(i + 1, st.label, st.stock, st.detail, st.itemId)); }
		PrePot r = new PrePot(renumbered, List.of());
		List<BestBankPlanner.SupplyCell> inv = new ArrayList<>();
		for (int i = 0; i < 15; i++) inv.add(cell(DARK_CRAB, "Dark crab", 1, BestBankPlanner.SupplyStatus.STOCKED));
		for (int i = 0; i < 4; i++) inv.add(cell(KARAMBWAN, "Cooked karambwan", 1, BestBankPlanner.SupplyStatus.STOCKED));
		PrePot out = BurrowCombatAdvisor.withPlanFood(r, inv, Map.of());
		assertEquals(1, out.steps.stream().filter(s -> s.itemId == KARAMBWAN).count(), "karambwan listed once");
		assertEquals(1, out.steps.stream().filter(s -> s.itemId == DARK_CRAB).count(), "dark crab listed once");
		for (int i = 0; i < out.steps.size(); i++) assertEquals(i + 1, out.steps.get(i).order, "steps numbered 1..n");
	}

	/** Owner live audit 2026-12-12: a Missing potion names the owned substitute the plan's inventory carries. */
	@Test void missingPotionNamesThePlansOwnedSubstitute() {
		final int EXT_SUPER_ANTIFIRE = 22209, ANTIFIRE = 2452;
		PrePot r = new PrePot(List.of(new PrePot.Step(1, "Extended super antifire", "Missing", "Drink 1 dose after the pool.", EXT_SUPER_ANTIFIRE)), List.of());
		List<BestBankPlanner.SupplyCell> inv = List.of(cell(ANTIFIRE, "Antifire potion(4)", 1, BestBankPlanner.SupplyStatus.STOCKED));
		PrePot out = BurrowCombatAdvisor.withPlanSubstitutes(r, inv, Map.of(ANTIFIRE, "Antifire potion(4)"));
		PrePot.Step st = out.steps.get(0);
		assertEquals("Missing", st.stock, "the named potion is still not owned");
		assertTrue(st.detail.contains("Antifire potion(4) instead") && st.detail.toLowerCase().contains("partial dragonfire protection"), st.detail);
		// Re-test 2026-12-12: with worn and inventory unreported the step is Unknown; the substitute is still named.
		PrePot unknown = BurrowCombatAdvisor.withPlanSubstitutes(new PrePot(List.of(new PrePot.Step(1, "Extended super antifire", "Unknown", "", EXT_SUPER_ANTIFIRE)), List.of()),
			inv, Map.of(ANTIFIRE, "Antifire potion(4)"));
		assertEquals("Unknown", unknown.steps.get(0).stock, "unknown stays unknown");
		assertTrue(unknown.steps.get(0).detail.startsWith("This plan carries owned Antifire potion(4) instead"), unknown.steps.get(0).detail);
		PrePot none = BurrowCombatAdvisor.withPlanSubstitutes(r, List.of(), Map.of());
		assertEquals("Drink 1 dose after the pool.", none.steps.get(0).detail, "no substitute: unchanged");
	}
}
