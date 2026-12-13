package com.feralenterprises.raccoon.production;

import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.shared.SwapHighlight;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.util.LinkedHashMap;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetItem;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.game.ItemManager;
import net.runelite.client.ui.overlay.WidgetItemOverlay;

/** Read-only marks on the current RuneLite inventory item widgets. */
public final class R02SwapOverlay extends WidgetItemOverlay {
	private static final Color MARK = new Color(0xFFD66E);
	private final Client client;
	private final ItemManager items;
	private final SwapHighlight highlight;
	private long accountHash = -1;
	private String account;
	private Widget inventoryWidget;
	private SwapHighlight.Selection drawing;
	private Map<Integer, Integer> marks = Map.of();

	R02SwapOverlay(Client client, ItemManager items, SwapHighlight highlight) {
		this.client = client;
		this.items = items;
		this.highlight = highlight;
		showOnInterfaces(INVENTORY_ITEMS >>> 16);
	}

	@Subscribe
	public void onProfileChanged(ProfileChanged event) { highlight.retire(); }

	@Subscribe
	public void onGameStateChanged(GameStateChanged event) {
		GameState state = event.getGameState();
		if (state != GameState.LOGGED_IN && state != GameState.LOADING) highlight.retire();
	}

	@Override public Dimension render(Graphics2D graphics) {
		SwapHighlight.Selection selection = highlight.selected();
		if (selection == null || client.getGameState() != GameState.LOGGED_IN) return null;
		long hash = client.getAccountHash();
		if (hash == -1 || !RuneLiteLootImport.persistentWorld(client)) {
			highlight.retire(selection);
			return null;
		}
		if (accountHash != hash) {
			accountHash = hash;
			account = LiveObservation.accountKey(hash);
		}
		if (!selection.scope.account().equals(account)) {
			highlight.retire(selection);
			return null;
		}
		Widget grid = client.getWidget(INVENTORY_ITEMS);
		ItemContainer inventory = client.getItemContainer(InventoryID.INV);
		ItemContainer worn = client.getItemContainer(InventoryID.WORN);
		if (grid == null || grid.isHidden() || inventory == null) return null;
		if (worn == null && !appearanceShowsNothingWorn(client)) return null;
		marks = marks(selection.set, selection.variants, worn == null ? new Item[0] : worn.getItems(), inventory.getItems());
		if (marks.isEmpty()) return null;
		drawing = selection;
		inventoryWidget = grid;
		try {
			return super.render(graphics);
		} finally {
			drawing = null;
			inventoryWidget = null;
			marks = Map.of();
		}
	}

	@Override public void renderItemOverlay(Graphics2D graphics, int itemId, WidgetItem widgetItem) {
		Widget widget = widgetItem.getWidget();
		if (drawing == null || highlight.selected() != drawing || widget.getParent() != inventoryWidget
			|| !Integer.valueOf(itemId).equals(marks.get(widget.getIndex()))) return;
		var bounds = widgetItem.getCanvasBounds();
		var outline = items.getItemOutline(itemId, widgetItem.getQuantity(), MARK);
		if (outline != null) graphics.drawImage(outline, bounds.x, bounds.y, null);
		Graphics2D copy = (Graphics2D) graphics.create();
		try {
			copy.setColor(MARK);
			copy.fillRect(bounds.x + 1, bounds.y + 1, 6, 1);
			copy.fillRect(bounds.x + 1, bounds.y + 1, 1, 6);
		} finally {
			copy.dispose();
		}
	}

	/** Resolve current carried positions only after checking the intended worn slot. */
	static Map<Integer, Integer> marks(CombatAdvisor.SwapSet set, SwapHighlight.Variants variants, Item[] equipment, Item[] inventory) {
		Map<Integer, Integer> result = new LinkedHashMap<>();
		if (equipment == null || inventory == null) return result;
		Map<Integer, Integer> carriedSlots = new LinkedHashMap<>();
		for (int slot = 0; slot < Math.min(28, inventory.length); slot++) {
			int id = id(inventory[slot]);
			if (id > 0) carriedSlots.putIfAbsent(id, slot);
		}
		for (Map.Entry<Integer, Integer> part : set.equipment.entrySet()) {
			int slot = part.getKey(), target = part.getValue();
			int equipped = slot >= 0 && slot < equipment.length ? id(equipment[slot]) : -1;
			if (equipped > 0 && variants.resolve(target, java.util.Set.of(equipped)) == equipped) continue;
			int carried = variants.resolve(target, carriedSlots.keySet());
			Integer position = carriedSlots.get(carried);
			if (position != null) result.put(position, carried);
		}
		return result;
	}

	private static int id(Item item) { return item != null && item.getQuantity() > 0 ? item.getId() : -1; }

	/** The inventory item grid (interface 149, child 0), as in the playtest host. */
	static final int INVENTORY_ITEMS = 0x0095_0000;

	public static boolean appearanceShowsNothingWorn(Client client) {
		net.runelite.api.Player me = client.getLocalPlayer();
		net.runelite.api.PlayerComposition pc = me == null ? null : me.getPlayerComposition();
		int[] ids = pc == null ? null : pc.getEquipmentIds();
		if (ids == null) return false;
		for (int v : ids) if (v >= net.runelite.api.PlayerComposition.ITEM_OFFSET) return false;
		return true;
	}
}
