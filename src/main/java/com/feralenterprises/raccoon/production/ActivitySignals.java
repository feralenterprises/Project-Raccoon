package com.feralenterprises.raccoon.production;

import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.runelite.AccountReads;
import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed;
import java.util.LinkedHashMap;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.ItemComposition;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.gameval.InventoryID;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemStack;
import net.runelite.client.plugins.loottracker.LootReceived;

final class ActivitySignals {
	private final Client client;
	private final ItemManager items;
	private final ActivityFeed feed;
	private final Map<String, Integer> activityXp = new LinkedHashMap<>();
	private String activityAccount;
	private long activityEventId;
	// Object identity distinguishes a repeated callback from two identical legitimate drops.
	private final java.util.ArrayDeque<LootReceived> recentLoot = new java.util.ArrayDeque<>();
	private long tick;

	ActivitySignals(Client client, ItemManager items, ActivityFeed feed) {
		this.client = client;
		this.items = items;
		this.feed = feed;
	}

	void gameState(GameState state) {
		if (state == GameState.LOGIN_SCREEN || state == GameState.LOGIN_SCREEN_AUTHENTICATOR) {
			activityAccount = null;
			recentLoot.clear();
			activityXp.clear();
			feed.logout();
		} else if (state == GameState.LOADING) {
			feed.pauseForLoading(tick);
		} else if (state != GameState.LOGGED_IN) {
			feed.pause(tick);
		}
	}

	void tick() {
		tick++;
		activityTick();
	}

	void inventoryChanged() {
		if (!activityBound()) return;
		witnessSupplies();
		activityInventory();
	}

	private String name(int id) {
		ItemComposition item = items.getItemComposition(id);
		return item == null ? null : item.getName();
	}

	void activityXp(Skill skill) {
		if (skill == null || !activityBound()) return;
		int total = readActivityXp(skill);
		if (total < 0) return;
		String name = skill.getName();
		Integer before = activityXp.get(name);
		// XP is monotonic for a bound account. Keep the baseline through transient lower readings.
		if (before != null && total <= before) return;
		activityXp.put(name, total);
		// A first readable total is a baseline, even if it arrives through a stat-change callback.
		if (before != null) {
			Player player = client.getLocalPlayer();
			var target = player == null ? null : player.getInteracting();
			var boss = target instanceof net.runelite.api.NPC
				? gg.feral.burrow.core.activity.Bosses.byGameName(target.getName()) : null;
			feed.xp(tick, "xp" + (++activityEventId), name, total - before, total, boss == null ? null : boss.key);
		}
	}

	private int readActivityXp(Skill skill) {
		try {
			int xp = client.getSkillExperience(skill);
			// A level-one skill can have zero XP. Zero with unreadable or higher base level is not a baseline.
			return xp == 0 && client.getRealSkillLevel(skill) != 1 ? -1 : xp;
		} catch (RuntimeException e) {
			return -1;
		}
	}

	/** PLAY, client thread: game messages only (game, spam and message-box channels), for the bound account. */
	void chat(ChatMessage e) {
		if (e == null || e.getMessage() == null || !activityBound()) return;
		net.runelite.api.ChatMessageType t = e.getType();
		if (t != net.runelite.api.ChatMessageType.SPAM && t != net.runelite.api.ChatMessageType.GAMEMESSAGE && t != net.runelite.api.ChatMessageType.MESBOX) return;
		String id;
		try { id = e.getMessageNode() == null ? null : "m" + e.getMessageNode().getId(); } catch (RuntimeException x) { id = null; }
		feed.chat(tick, id, e.getMessage());
		if (t == net.runelite.api.ChatMessageType.SPAM || t == net.runelite.api.ChatMessageType.GAMEMESSAGE)
			feed.raeunLapReceipt(tick, id, e.getMessage());
	}

	/** Client thread: Current Activity is bound to the signed-in account (bind on first sight; another account rebinds). */
	private boolean activityBound() {
		if (client.getGameState() != GameState.LOGGED_IN) return false;
		long hash = client.getAccountHash();
		if (hash == -1) return false;
		if (!AccountReads.persistentWorld(client)) return false;
		String key = LiveObservation.accountKey(hash);
		if (!key.equals(activityAccount)) {
			activityAccount = key;
			recentLoot.clear();
			activityXp.clear();
			feed.login(key, tick);
			for (Skill s : Skill.values()) {
				int xp = readActivityXp(s);
				if (xp >= 0) activityXp.put(s.getName(), xp);
			}
			activityInventory();
		}
		feed.resume(tick);
		return true;
	}

	void loot(LootReceived event) {
		if (event.getType() == null
			|| (!"NPC".equals(event.getType().name()) && !"EVENT".equals(event.getType().name())) || event.getItems() == null || !activityBound()) return;
		for (LootReceived seen : recentLoot) if (seen == event) return;
		recentLoot.addLast(event);
		if (recentLoot.size() > 64) recentLoot.removeFirst();
		Map<Integer, Integer> items = new LinkedHashMap<>();
		Map<Integer, String> names = new LinkedHashMap<>();
		for (ItemStack item : event.getItems()) {
			int id = item.getId();
			if (id <= 0 || item.getQuantity() <= 0) continue;
			items.merge(id, item.getQuantity(), (a, b) -> (int) Math.min(Integer.MAX_VALUE, (long) a + b));
			String name = name(id);
			if (name != null) names.put(id, name);
		}
		feed.loot(tick, event.getType().name(), event.getName(), event.getAmount(), items, names);
	}

	void menu(MenuOptionClicked event) {
		if (event.isConsumed() || !activityBound()) return;
		String option = event.getMenuOption();
		// Read-only game-object evidence. Never consume or reprioritize a game action.
		String action = event.getMenuAction() == null ? "" : event.getMenuAction().name();
		if (action.startsWith("GAME_OBJECT_") && action.endsWith("_OPTION") && !AccountReads.bankOpen(client))
			feed.raeunInteraction(tick, event.getId());
		boolean eatOrDrink = "Eat".equalsIgnoreCase(option) || "Drink".equalsIgnoreCase(option);
		if (!eatOrDrink && !feed.pendingSupplies()) return;
		if (eatOrDrink && !event.isItemOp()) return;
		if (AccountReads.bankOpen(client)) {
			feed.observeSupplies(tick, Map.of(), true);
			return;
		}
		Map<Integer, Integer> before = eatOrDrink ? supplyInventory() : Map.of();
		if (before != null) feed.supplyAction(tick, option, event.getItemId(), before);
	}

	private Map<Integer, Integer> supplyInventory() {
		Map<Integer, Long> inventory = AccountReads.read(client.getItemContainer(InventoryID.INV));
		if (inventory == null) return null;
		Map<Integer, Integer> counts = new LinkedHashMap<>();
		inventory.forEach((id, quantity) -> counts.put(id, (int) Math.min(Integer.MAX_VALUE, quantity)));
		return counts;
	}

	private void witnessSupplies() {
		if (!feed.pendingSupplies()) return;
		Map<Integer, Integer> inventory = supplyInventory();
		if (inventory != null) feed.observeSupplies(tick, inventory, AccountReads.bankOpen(client));
	}

	/** Client thread: the carried inventory, with game-cache names where known, to Current Activity. */
	private void activityInventory() {
		Map<Integer, Long> inv = AccountReads.read(client.getItemContainer(InventoryID.INV));
		if (inv == null) return;
		Map<Integer, Integer> carried = new LinkedHashMap<>();
		Map<Integer, String> names = new LinkedHashMap<>();
		for (Map.Entry<Integer, Long> i : inv.entrySet()) {
			if (i.getKey() <= 0 || i.getValue() <= 0) continue;
			carried.put(i.getKey(), (int) Math.min(Integer.MAX_VALUE, i.getValue()));
			String name = name(i.getKey());
			if (name != null) names.put(i.getKey(), name);
		}
		feed.inventory(tick, carried, names);
	}

	/** Client thread, once per tick: bank open, map regions, tile, animation and the vars the engine reads. */
	private void activityTick() {
		if (!activityBound()) return;
		ActivityFeed f = feed;
		int[] regions = null;
		int x = -1, y = -1, plane = 0, animation = -1;
		try {
			regions = client.getMapRegions();
			Player me = client.getLocalPlayer();
			net.runelite.api.coords.WorldPoint at = me == null ? null : me.getWorldLocation();
			if (at != null) { x = at.getX(); y = at.getY(); plane = at.getPlane(); }
			if (me != null) animation = me.getAnimation();
		} catch (RuntimeException e) { /* nothing this tick; nothing is guessed */ }
		Map<Long, Integer> vars = new java.util.HashMap<>();
		for (int[] v : f.polledVars()) {
			try { vars.put(ActivityFeed.varKey(v[0], v[1]), v[0] == 1 ? client.getVarpValue(v[1]) : client.getVarbitValue(v[1])); }
			catch (RuntimeException e) { /* unreadable this tick */ }
		}
		witnessSupplies();
		f.tick(tick, AccountReads.bankOpen(client), regions, x, y, plane, animation, vars);
		if (f.needsInventory()) activityInventory();
	}

	/** PLAY mode: inventory, worn items or the open bank changed (client thread). */}
