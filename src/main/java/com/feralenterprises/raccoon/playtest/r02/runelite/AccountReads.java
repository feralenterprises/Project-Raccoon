package com.feralenterprises.raccoon.playtest.r02.runelite;

import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.WorldType;
import net.runelite.api.gameval.InventoryID;
import net.runelite.client.game.ItemManager;

/** Client-thread reads shared by the normal and isolated RuneLite hosts. */
public final class AccountReads {
	private static final int BANK_ROOT = 0x000c_0001, BANK_ITEMS = 0x000c_000c, BANK_PIN = 0x00d5_0000,
		BANK_TAB_1 = 4171, BANK_TABS = 9;

	private AccountReads() { }

	public static boolean persistentWorld(Client client) {
		java.util.EnumSet<WorldType> world = client.getWorldType();
		return world != null && !world.contains(WorldType.SEASONAL) && !world.contains(WorldType.TOURNAMENT_WORLD)
			&& !world.contains(WorldType.BETA_WORLD) && !world.contains(WorldType.DEADMAN) && !world.contains(WorldType.NOSAVE_MODE);
	}

	public static boolean bankOpen(Client client) {
		try {
			net.runelite.api.widgets.Widget root = client.getWidget(BANK_ROOT);
			return client.getGameState() == GameState.LOGGED_IN && root != null && !root.isHidden();
		} catch (RuntimeException e) { return false; }
	}

	/** The one reading of the bank's native slots. Every consumer must share it, or their stock never compares equal. */
	static java.util.List<com.feralenterprises.raccoon.playtest.r02.host.BankCapture.Slot> bankSlots(Item[] items,
			java.util.function.IntFunction<net.runelite.api.ItemComposition> definitions) {
		java.util.List<com.feralenterprises.raccoon.playtest.r02.host.BankCapture.Slot> slots = new java.util.ArrayList<>(items.length);
		for (Item i : items) {
			if (i == null) { slots.add(new com.feralenterprises.raccoon.playtest.r02.host.BankCapture.Slot(-1, 0, true)); continue; }
			boolean populated = i.getId() > 0 && i.getQuantity() > 0;
			net.runelite.api.ItemComposition definition = populated ? definitions.apply(i.getId()) : null;
			// Placeholders still occupy a native slot, but they never contribute physical stock.
			slots.add(new com.feralenterprises.raccoon.playtest.r02.host.BankCapture.Slot(i.getId(), i.getQuantity(),
				!populated || definition != null, definition != null && definition.getPlaceholderTemplateId() > 0));
		}
		return slots;
	}

	/** Raw client facts for the bank gate (client thread). A missing or unfilled container is null, never empty. */
	public static com.feralenterprises.raccoon.playtest.r02.host.BankCapture.Raw rawBank(Client client, ItemManager items) {
		try {
			boolean in = client.getGameState() == GameState.LOGGED_IN;
			long before = client.getAccountHash();
			net.runelite.api.widgets.Widget root = client.getWidget(BANK_ROOT), list = client.getWidget(BANK_ITEMS), pin = client.getWidget(BANK_PIN);
			ItemContainer c = client.getItemContainer(InventoryID.BANK);
			java.util.List<com.feralenterprises.raccoon.playtest.r02.host.BankCapture.Slot> slots = null;
			if (c != null && c.getItems() != null) {
				slots = bankSlots(c.getItems(), items::getItemComposition);
			}
			int tabs = 0;
			for (int k = 0; k < BANK_TABS; k++) { int v = client.getVarbitValue(BANK_TAB_1 + k); if (v < 0) { tabs = -1; break; } tabs += v; }
			boolean still = client.getGameState() == GameState.LOGGED_IN;
			long after = client.getAccountHash();
			return new com.feralenterprises.raccoon.playtest.r02.host.BankCapture.Raw(in && still, root != null && !root.isHidden(), list != null && !list.isHidden(),
				pin != null && !pin.isHidden(), before, after, slots, tabs);
		} catch (RuntimeException e) {
			return null;
		}
	}
	public static LiveObservation observe(Client client, Map<Integer, Long> bank, Instant bankAt, String bankAccount,
			Map<Integer, Long> wornEvent, Map<Integer, Long> invEvent, String carriedAccount,
			java.util.function.IntFunction<com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem> describe,
			Map<Integer, com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem> bankItems, boolean wornEmpty, boolean invEmpty, Instant now) {
		long hash = client.getAccountHash();
		if (hash == -1) return null;
		String key = LiveObservation.accountKey(hash);
		Player p = client.getLocalPlayer();
		LiveObservation.Builder b = LiveObservation.builder(key, now).displayName(p == null ? null : p.getName()).banking(bankOpen(client));
		// BIB-001: members equipment is usable only on a members world (a free world never; unread stays unknown).
		java.util.EnumSet<net.runelite.api.WorldType> world = client.getWorldType();
		if (world != null) b.membersWorld(world.contains(net.runelite.api.WorldType.MEMBERS));
		for (Skill s : Skill.values()) {
			int level = client.getRealSkillLevel(s);
			int xp = client.getSkillExperience(s);
			if (level > 0) b.skill(s.name(), level, xp == 0 && level > 1 ? -1 : xp);
		}
		// The client's own container first; otherwise the copy its change event delivered to this same account.
		boolean mine = key.equals(carriedAccount);
		Map<Integer, Long> worn = read(client.getItemContainer(InventoryID.WORN)), inv = read(client.getItemContainer(InventoryID.INV));
		if (worn == null && mine) worn = wornEvent;
		if (worn == null && wornEmpty) worn = java.util.Collections.emptyMap();
		if (inv == null && mine) inv = invEvent;
		if (inv == null && invEmpty) inv = java.util.Collections.emptyMap();
		if (worn != null) b.equipment(worn);
		if (inv != null) b.inventory(inv);
		boolean bankMine = bank != null && key.equals(bankAccount);
		if (bankMine) b.bank(bank, bankAt);
		// The bank's descriptions were made once when it was accepted (not on every XP drop); carried items are few.
		if (bankMine && bankItems != null) bankItems.forEach(b::item);
		else if (bankMine && describe != null) for (int id : bank.keySet()) { com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem d = describe.apply(id); if (d != null) b.item(id, d); }
		if (describe != null) {
			java.util.Set<Integer> ids = new java.util.LinkedHashSet<>();
			if (worn != null) ids.addAll(worn.keySet());
			if (inv != null) ids.addAll(inv.keySet());
			for (int id : ids) { com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem d = describe.apply(id); if (d != null) b.item(id, d); }
		}
		return b.build();
	}

	/** A container's items, or null when the client has not loaded it (missing is unknown, never empty). */
	public static Map<Integer, Long> read(ItemContainer c) {
		return c == null || c.getItems() == null ? null : items(c);
	}

	public static Map<Integer, Long> items(ItemContainer c) {
		Map<Integer, Long> out = new LinkedHashMap<>();
		if (c == null || c.getItems() == null) return out;
		for (Item i : c.getItems()) if (i != null && i.getId() > 0 && i.getQuantity() > 0) out.merge(i.getId(), (long) i.getQuantity(), Long::sum);
		return out;
	}
}
