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
}
