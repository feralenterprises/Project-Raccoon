package com.feralenterprises.raccoon.production;

import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Cell;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Loadout;
import gg.feral.burrow.core.CustomLoadout;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** Slot order is part of Burrow's persisted format. Never collapse identical IDs. */
final class SetupPositions {
	static <T> Loadout copy(T[] worn, T[] carried, String encounter, String style, Function<T, Cell> read) {
		if (worn == null || carried == null || carried.length != CustomLoadout.INVENTORY_SLOTS) return null;
		List<Cell> equipment = new ArrayList<>(), inventory = new ArrayList<>();
		for (int index : CustomLoadout.RUNELITE_EQUIPMENT_INDEX) {
			if (index >= worn.length) return null;
			equipment.add(read.apply(worn[index]));
		}
		for (T item : carried) inventory.add(read.apply(item));
		return new Loadout("", "", encounter, style, equipment, inventory);
	}
}
