package com.feralenterprises.raccoon.playtest.r02.panel.outfit;

import com.feralenterprises.raccoon.playtest.r02.panel.outfit.CombatCatalog.Slot;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Cell;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Plan;
import java.util.ArrayList;
import java.util.List;

/**
 * Combat recovery checkpoint 3, CI-runnable (no Lane Inputs archive): the Outfitter's Best in Bank slot rules. Only a
 * planner cell verified OWNED with an item becomes a sprite; NOT_OWNED and UNKNOWN stay "?"; EMPTY stays known empty;
 * only VERIFIED and PROVISIONAL plans are recommendable; the default advisor plans nothing.
 */
public final class BestInBankSlotsTests {
	private static int checks;

	public static void main(String[] args) {
		List<Cell> gear = new ArrayList<>();
		gear.add(new Cell(Cell.Kind.OWNED, 9185, 1, 9185, "Rune crossbow", ""));
		gear.add(new Cell(Cell.Kind.NOT_OWNED, 0, 0, 11785, "Armadyl crossbow", ""));
		gear.add(new Cell(Cell.Kind.UNKNOWN, 0, 0, 12926, "Toxic blowpipe", ""));
		gear.add(new Cell(Cell.Kind.EMPTY, 0, 0, 0, "", ""));
		gear.add(new Cell(Cell.Kind.OWNED, 892, 50, 892, "Rune arrow", ""));
		List<Slot> slots = OutfitPanel.slots(gear, 11);
		check("11 slots, padded with unknown", slots.size() == 11 && slots.get(10).state == Slot.State.UNKNOWN);
		check("an owned cell is a sprite slot of the observed item", slots.get(0).state == Slot.State.SUPPLIED && slots.get(0).id == 9185);
		check("a not-owned planned item is never a sprite", slots.get(1).state == Slot.State.UNKNOWN && slots.get(1).id == 0);
		check("an unknown planned item is never a sprite", slots.get(2).state == Slot.State.UNKNOWN);
		check("a planner-empty slot is known empty", slots.get(3).state == Slot.State.EMPTY);
		check("an owned cell keeps its observed quantity", slots.get(4).quantity == 50);
		check("28 inventory slots", OutfitPanel.slots(List.of(), 28).size() == 28);
		boolean threw = false;
		try { new Cell(Cell.Kind.OWNED, 0, 1, 0, "", ""); } catch (IllegalArgumentException e) { threw = true; }
		check("an owned cell requires an item", threw);
		for (Plan.Validity v : Plan.Validity.values()) {
			List<Cell> g = new ArrayList<>(), inv = new ArrayList<>();
			for (int i = 0; i < 11; i++) g.add(new Cell(Cell.Kind.UNKNOWN, 0, 0, 0, "", ""));
			for (int i = 0; i < 28; i++) inv.add(new Cell(Cell.Kind.UNKNOWN, 0, 0, 0, "", ""));
			Plan p = new Plan(v, "", "", "", g, inv, List.of(), List.of(), List.of());
			check(v + " recommendable only when verified or provisional",
				p.recommendable() == (v == Plan.Validity.VERIFIED || v == Plan.Validity.PROVISIONAL));
		}
		threw = false;
		try { new Plan(Plan.Validity.VERIFIED, "", "", "", List.of(), List.of(), List.of(), List.of(), List.of()); } catch (IllegalArgumentException e) { threw = true; }
		check("a plan has 11 gear and 28 inventory cells", threw);
		check("the default advisor supports nothing", !CombatAdvisor.NONE.supports("Vorkath", "ranged"));
		System.out.println("BestInBankSlotsTests: " + checks + " passed, 0 failed");
	}

	private static void check(String name, boolean ok) {
		if (!ok) throw new AssertionError(name);
		checks++;
	}
}
