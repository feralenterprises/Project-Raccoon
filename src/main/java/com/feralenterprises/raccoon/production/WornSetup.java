package com.feralenterprises.raccoon.production;

import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Cell;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Loadout;
import net.runelite.api.Client;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.gameval.InventoryID;
import net.runelite.client.game.ItemManager;

/** Only called by the client thread after LiveAccountReader validates the current binding. */
final class WornSetup {
	static Loadout read(Client client, ItemManager items, String encounter, String style) {
		ItemContainer gear = client.getItemContainer(InventoryID.WORN);
		ItemContainer bag = client.getItemContainer(InventoryID.INV);
		if (gear == null || bag == null) return null;
		return SetupPositions.copy(gear.getItems(), bag.getItems(), encounter, style, item -> cell(items, item));
	}

	private static Cell cell(ItemManager items, Item item) {
		if (item == null) throw new IllegalArgumentException("Unreadable slot");
		int id = item.getId();
		if (id == -1) return new Cell(Cell.Kind.EMPTY, 0, 0, 0, "", "");
		var definition = items.getItemComposition(id);
		int bank = definition.getNote() == -1 ? id : definition.getLinkedNoteId();
		if (bank <= 0) throw new IllegalArgumentException("Unreadable bank item");
		return new Cell(Cell.Kind.OWNED, id, item.getQuantity(), id, definition.getName(), "", Cell.Warning.NONE, bank);
	}
}
