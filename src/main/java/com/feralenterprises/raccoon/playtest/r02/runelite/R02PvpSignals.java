package com.feralenterprises.raccoon.playtest.r02.runelite;

import com.feralenterprises.raccoon.playtest.r02.shared.PvpFeed;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.FightRecorder;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.Hitsplat;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.Player;
import net.runelite.api.Prayer;
import net.runelite.api.Skill;
import net.runelite.api.WorldType;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.InventoryID;
import net.runelite.client.game.ItemManager;

/**
 * PVP-001, PLAY only, client thread: the signed-in character's own fight signals for the PvP page. Read-only; nothing
 * is written to the client or sent anywhere.
 *
 * <p>Other players are asked one thing: whether they are interacting with this character (so monster damage is never
 * called PvP). The player this character attacks is held for one tick, only to tell its splash and death from others;
 * it is never named, stored or shown. Ids below are pinned to RuneLite 1.13.8 and checked by {@code StubSignatureCheck}.
 */
public final class R02PvpSignals {
	/** HitsplatID.HEAL: never a hit taken. */
	private static final int HEAL_HITSPLAT = 6;
	/** SkullIcon.SKULL; -1 is no skull. Other icons (fight pit, loot keys) leave the skull unknown. */
	private static final int SKULL = 0, NO_SKULL = -1;
	/** SpotanimID.FAILEDSPELL_IMPACT (a splash). */
	private static final int SPLASH = 85;
	/** SpotanimID bind/snare/entangle and ice impacts on this character: it was frozen. */
	private static final int[] FREEZES = {181, 180, 179, 361, 363, 367, 369, 2375, 2376};
	/** EquipmentInventorySlot.WEAPON. */
	private static final int WEAPON_SLOT = 3;

	private final Client client;
	private final ItemManager items;
	private Actor target;
	private long splashTick = Long.MIN_VALUE, tick;

	public R02PvpSignals(Client client, ItemManager items) {
		this.client = client;
		this.items = items;
	}

	/** Once per game tick while LOGGED_IN, before any persistent-world gate (LMS and PvP Arena count). */
	public void tick(PvpFeed feed, String account) {
		if (feed == PvpFeed.NONE || account == null) return;
		tick++;
		feed.login(account);
		Player me = client.getLocalPlayer();
		if (me == null) return;
		Actor interacting = me.getInteracting();
		target = interacting instanceof Player ? interacting : null;
		EnumSet<WorldType> world = client.getWorldType();
		WorldPoint at = me.getWorldLocation();
		ItemContainer wornContainer = client.getItemContainer(InventoryID.WORN);
		Map<Integer, Long> inventory = read(client.getItemContainer(InventoryID.INV)), worn = read(wornContainer);
		// Wearing nothing leaves no worn container: after a short settle, an appearance with no equipment is an empty set.
		if (worn == null && tick > 5 && com.feralenterprises.raccoon.production.R02SwapOverlay.appearanceShowsNothingWorn(client)) worn = Map.of();
		if (inventory == null && tick > 5 && client.getItemContainer(InventoryID.INV) == null) inventory = Map.of();
		feed.tick(new PvpFeed.Tick(world != null && world.contains(WorldType.LAST_MAN_STANDING),
			world != null && world.contains(WorldType.PVP_ARENA), world != null && world.contains(WorldType.PVP),
			client.getVarbitValue(PvpFeed.VARBIT_INSIDE_WILDERNESS), client.getVarbitValue(PvpFeed.VARBIT_LMS_IN_GAME),
			client.getVarbitValue(PvpFeed.VARBIT_PVP_AREA), client.getVarbitValue(PvpFeed.VARBIT_TELEBLOCK),
			at == null ? null : at.getY(), client.getBoostedSkillLevel(Skill.HITPOINTS), protection(), inventory, worn,
			weapon(wornContainer), target != null || attacked(me), frozen(me), skulled(me), client.isPrayerActive(Prayer.PROTECT_ITEM)));
		if (feed.riskDue() && inventory != null && worn != null) {
			Map<Integer, Long> prices = new HashMap<>();
			Map<Integer, String> names = new HashMap<>();
			Map<Integer, Long> carried = new HashMap<>(inventory);
			carried.putAll(worn);
			for (Integer id : carried.keySet()) {
				long price = items.getItemPrice(id);
				if (price > 0) prices.put(id, price);
				String name = name(id);
				if (name != null) names.put(id, name);
			}
			feed.prices(prices, names);
		}
	}

	public void hitsplat(PvpFeed feed, Actor actor, Hitsplat hitsplat) {
		if (feed == PvpFeed.NONE || actor == null || hitsplat == null) return;
		if (actor == client.getLocalPlayer()) {
			if (hitsplat.getHitsplatType() != HEAL_HITSPLAT && hitsplat.getAmount() > 0) feed.hitTaken(hitsplat.getAmount());
		} else if (actor instanceof Player && hitsplat.isMine()) {
			feed.hitDealt(hitsplat.getAmount());
		}
	}

	public void graphic(PvpFeed feed, Actor actor) {
		if (feed == PvpFeed.NONE || actor == null || actor != target || splashTick == tick || !actor.hasSpotAnim(SPLASH)) return;
		splashTick = tick;
		feed.splash();
	}

	public void death(PvpFeed feed, Actor actor) {
		if (feed == PvpFeed.NONE || actor == null) return;
		if (actor == client.getLocalPlayer()) feed.localDeath();
		else if (actor == target) feed.targetDeath();
	}

	public void clear() { target = null; }

	private FightRecorder.Protection protection() {
		if (client.isPrayerActive(Prayer.PROTECT_FROM_MAGIC)) return FightRecorder.Protection.MAGIC;
		if (client.isPrayerActive(Prayer.PROTECT_FROM_MISSILES)) return FightRecorder.Protection.MISSILES;
		if (client.isPrayerActive(Prayer.PROTECT_FROM_MELEE)) return FightRecorder.Protection.MELEE;
		return FightRecorder.Protection.NONE;
	}

	/** Whether any loaded player is interacting with this character. A yes/no; no player is remembered. */
	private boolean attacked(Player me) {
		if (client.getTopLevelWorldView() == null) return false;
		for (Player p : client.getTopLevelWorldView().players()) if (p != null && p != me && p.getInteracting() == me) return true;
		return false;
	}

	private static boolean frozen(Player me) {
		for (int id : FREEZES) if (me.hasSpotAnim(id)) return true;
		return false;
	}

	private static Boolean skulled(Player me) {
		int icon = me.getSkullIcon();
		return icon == NO_SKULL ? Boolean.FALSE : icon == SKULL ? Boolean.TRUE : null;
	}

	private String weapon(ItemContainer worn) {
		if (worn == null || worn.getItems() == null) return null;
		Item[] all = worn.getItems();
		if (all.length <= WEAPON_SLOT || all[WEAPON_SLOT] == null || all[WEAPON_SLOT].getId() <= 0) return "no weapon";
		String name = name(all[WEAPON_SLOT].getId());
		return name == null ? "item " + all[WEAPON_SLOT].getId() : name;
	}

	private String name(int id) {
		ItemComposition c = items.getItemComposition(id);
		String n = c == null ? null : c.getName();
		return n == null || n.isEmpty() || "null".equalsIgnoreCase(n) ? null : n;
	}

	/** Null when the container was not received (unknown is never empty). */
	private static Map<Integer, Long> read(ItemContainer c) {
		if (c == null || c.getItems() == null) return null;
		Map<Integer, Long> out = new HashMap<>();
		for (Item i : c.getItems()) if (i != null && i.getId() > 0 && i.getQuantity() > 0) out.merge(i.getId(), (long) i.getQuantity(), Long::sum);
		return out;
	}
}
