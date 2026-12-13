package com.feralenterprises.raccoon.playtest.r02.runelite;

import com.feralenterprises.raccoon.playtest.r02.shared.BankPlacement;
import com.feralenterprises.raccoon.playtest.r02.shared.FriendsPreferences;
import com.feralenterprises.raccoon.playtest.r02.shared.OutfitPreferences;
import com.feralenterprises.raccoon.playtest.r02.host.HostLifecycle;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.host.NameAudit;
import com.feralenterprises.raccoon.playtest.r02.host.PlaytestSession;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.inject.Inject;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.plugins.PluginInstantiationException;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ActorDeath;
import net.runelite.api.events.GraphicChanged;
import net.runelite.api.events.HitsplatApplied;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.client.game.ItemStack;
import net.runelite.client.plugins.loottracker.LootReceived;
import net.runelite.api.events.StatChanged;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.events.GameStateChanged;
import net.runelite.client.RuneLite;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.overlay.OverlayManager;

/**
 * DEV-ONLY R02 native playtest host. Shows the R02 shell with simulated (frozen A/B) data in a real RuneLite sidebar,
 * plus a second tab of playtest controls. In the no-login REVIEW launch it reads exactly one thing from the game
 * client: the GameState, to hide every simulated value while an account may be signed in. In the PLAY launch (the
 * owner signs in through the developer client's own Jagex Accounts panel) it also reads, on the client thread and
 * only while LOGGED_IN, the signed-in account's own levels, experience, worn items, inventory and (when the bank is
 * open) bank, and shows only those as live values ({@link #observe}). Only the optional public Hiscores lookup sends a player name to Jagex; it is not logged by Raccoon. It reads item names and images from the game cache
 * (ItemManager / SpriteManager), never account state. It starts only inside a launcher-made isolated profile.
 * Never part of the framework, the foundation build or a Plugin Hub package.
 */
@PluginDescriptor(name = "Raccoon R02 Playtest (dev)", description = "R02 interface with signed-in account information and an isolated offline review mode",
	developerPlugin = true, enabledByDefault = true)
public class R02PlaytestPlugin extends Plugin {
	@Inject private ClientToolbar clientToolbar;
	@Inject private Client client;
	@Inject private ClientThread clientThread;
	@Inject private ItemManager itemManager;
	@Inject private SpriteManager spriteManager;
	private R02SwapOverlay swapOverlay;
	private com.feralenterprises.raccoon.playtest.r02.shared.SwapHighlight swapHighlight;

	@Inject private OverlayManager overlayManager;
	@Inject private net.runelite.client.eventbus.EventBus eventBus;
	private SidebarWidthProfile sidebarWidth;
	@Inject private net.runelite.client.hiscore.HiscoreClient hiscoreClient;
	@Inject private net.runelite.client.config.ConfigManager configManager;
	@Inject private net.runelite.client.plugins.PluginManager pluginManager;
	/** BIB-001.4 (PAR-05): the player's own bank preparation controls (PLAY only; client thread). */
	private volatile com.feralenterprises.raccoon.playtest.r02.host.BankControls bankControls;
	private volatile R02BankNative bankNative;
	private volatile BankPlacement.Status effectiveBankPlacement;
	private volatile R02SavedBankTabs savedBankTabs;
	private R02BankIcons bankIcons;
	/** Kill switch: -Draccoon.r02.bankControls=off keeps the bank interface untouched. */
	static final String BANK_CONTROLS = "raccoon.r02.bankControls";
	/** ScriptID.BANKMAIN_FINISHBUILDING at the pinned RuneLite (StubSignatureCheck). */
	static final int BANKMAIN_FINISHBUILDING = 505;
	/** ScriptID.BANKMAIN_INIT at RuneLite 1.13.8. */
	static final int BANKMAIN_INIT = 274;
	static final int BANKMAIN_SEARCH_REFRESH = 283;

	private static final String TYPOGRAPHY_GROUP = "raccoon-r02-appearance", BURROW_APPEARANCE_GROUP = "trashpanda-appearance";

	private HostLifecycle host;
	private NavigationButton shellButton;
	private NavigationButton controlsButton;
	private volatile boolean audited;
	/** PLAY mode, client thread only: the bank as last read while open, for the account it was read from. */
	private Map<Integer, Long> bank;
	private Instant bankAt;
	private String bankAccount;
	/**
	 * PLAY mode, client thread only: worn items and inventory as last delivered by their own change events, for the
	 * account they were delivered to. RuneLite can deliver them while the game is still LOADING after login (when a
	 * reading is not taken), and the client's container table can be missing them on the first LOGGED_IN tick; this
	 * copy and the tick re-poll below mean the player never has to change an item to be observed (owner P0-01).
	 */
	private Map<Integer, Long> wornEvent, invEvent;
	private String carriedAccount;
	/** Container presence of the last reading ("worn=client inv=event" ...), recorded only when it changes. */
	private String lastPresence;
	/** Client thread: the bank capture gate (Burrow's semantics); its accepted bank is the only bank a reading carries. */
	private final com.feralenterprises.raccoon.playtest.r02.host.BankCapture bankCapture = new com.feralenterprises.raccoon.playtest.r02.host.BankCapture();
	/** Client thread: descriptions of the accepted bank's items, rebuilt only when it changes or prices refresh. */
	private Map<Integer, com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem> bankItems = java.util.Collections.emptyMap();
	private int ticksSincePrices;
	/** Client thread: game ticks seen (each stability read must come from a different tick) and the bank's open state. */
	private long tick;
	private boolean bankWasOpen;
	/**
	 * Client thread: game ticks logged in as this account. The server sends no worn-items container while nothing is
	 * worn (owner native: empty equipment stayed Pending), and the game itself then shows an empty equipment tab. After
	 * the login sync (the inventory has arrived) and {@value #WORN_SETTLE_TICKS} stable ticks, a missing worn container
	 * whose wearer's appearance shows no equipped item is read as verified empty; any equipped item in the appearance
	 * means it is still loading (unknown).
	 */
	private int ticksLoggedIn;
	private String ticksAccount;
	static final int WORN_SETTLE_TICKS = 8;
	static final int INVENTORY_ITEMS = 0x0095_0000;
	static final int EMPTY_SLOT_ITEM = 6512;
	/** RuneLite 1.13.8 gameval ids (pinned by StubSignatureCheck): bank root, bank items, bank PIN keypad, tab counts. */
	static final int BANK_ROOT = 0x000c_0001, BANK_ITEMS = 0x000c_000c, BANK_PIN = 0x00d5_0000, BANK_TAB_1 = 4171, BANK_TABS = 9;
	/** Prices refresh at most this often for the accepted bank (about ten minutes of game ticks). */
	static final int PRICE_REFRESH_TICKS = 1000;
	private com.feralenterprises.raccoon.playtest.r02.host.BankCapture.Outcome lastBankOutcome;

	/**
	 * PLAY, client thread: Current Activity's feed (Burrow's engine). The glue reads the client read-only and passes
	 * plain values; the account it is bound to, and each skill's last experience total for XP deltas (that account only).
	 */
	private String activityAccount;
	private final Map<String, Integer> activityXp = new java.util.HashMap<>();
	private int activityEventId;
	private volatile long activityFence;
	private com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed activityImportFeed;
	private RuneLiteLootImport lootImport;

	/** The last reading forwarded to the host (client thread; for the stub glue test). */
	private volatile LiveObservation lastReading;
	private boolean liveIdentityUnavailable;
	private long liveAccountHash = -1;

	@Override
	protected void startUp() throws Exception {
		// RuneLite 1.13.8 starts plugins on the EDT (PluginManager.startPlugins -> invokeAndWait).
		HostPanel shellPanel = new HostPanel();
		HostPanel controlsPanel = new HostPanel();
		NativeAssets natives = new NativeAssets(spriteManager, itemManager);
		host = new HostLifecycle(System.getProperties(), new RuneLiteFonts(), natives, getClass().getClassLoader(), shellPanel, controlsPanel);
		host.setNativeArtByName(natives::byName);
		boolean inheritBurrow = host.play();
		if (configManager != null) host.setTypographyPreferences(key -> {
			String saved = configManager.getConfiguration(TYPOGRAPHY_GROUP, key);
			return saved != null || !inheritBurrow ? saved : configManager.getConfiguration(BURROW_APPEARANCE_GROUP, key);
		}, (key, value) -> configManager.setConfiguration(TYPOGRAPHY_GROUP, key, value));
		if (configManager != null && host.play()) {
			String group = "raccoonFeralFriends";
			host.setFriendsPreferences(new FriendsPreferences(
				key -> configManager.getConfiguration(group, key),
				(key, value) -> configManager.setConfiguration(group, key, value)));
			host.setOutfitPreferences(new OutfitPreferences(
				key -> configManager.getConfiguration("raccoonOutfitter", key),
				(key, value) -> configManager.setConfiguration("raccoonOutfitter", key, value)));
		}
		// PLAY: central account intelligence subscribes to the same event bus when the session mounts (EDT) and is
		// unregistered at stop; its native reads run only in its own client-thread handlers.
		if (eventBus != null) host.setNativeIntelligence(client, eventBus::register, eventBus::unregister);
		host.setNativeHiscores(hiscoreClient);
		if (configManager != null && eventBus != null) {
			sidebarWidth = new SidebarWidthProfile(configManager, eventBus);
			host.setSidebarWidthMount(sidebarWidth::mount);
		}
		if (configManager != null && host.play() && pluginManager != null && !"off".equals(System.getProperty(BANK_CONTROLS)))
			host.setBankPlacement(profileBankPlacement());
		if (host.play() && overlayManager != null && eventBus != null && itemManager != null) {
			swapHighlight = new com.feralenterprises.raccoon.playtest.r02.shared.SwapHighlight();
			swapOverlay = new R02SwapOverlay(client, itemManager, swapHighlight);
			host.setSwapHighlight(swapHighlight);
		}
		host.start(RuneLite.RUNELITE_DIR.toPath(), () -> com.feralenterprises.raccoon.playtest.r02.host.ClientPhase.ofGameState(client.getGameState().name()));
		if (swapOverlay != null) {
			eventBus.register(swapOverlay);
			overlayManager.add(swapOverlay);
		}
		if (sidebarWidth != null) sidebarWidth.start();
		shellButton = NavigationButton.builder().tooltip("Raccoon R02 playtest").icon(tptIcon()).priority(98).panel(shellPanel).build();
		controlsButton = NavigationButton.builder().tooltip("R02 playtest controls").icon(icon(0x6f8f9a)).priority(99).panel(controlsPanel).build();
		clientToolbar.addNavigation(shellButton);
		// The simulated-data controls exist only in the isolated REVIEW launch; PLAY shows the owner's account alone.
		if (host.play()) controlsButton = null;
		else clientToolbar.addNavigation(controlsButton);
		if (host.play() && pluginManager != null && !"off".equals(System.getProperty(BANK_CONTROLS))) {
			HostLifecycle h = host;
			java.util.function.Consumer<String> record = m -> SwingUtilities.invokeLater(() -> { if (h.record() != null) h.record().event("bank-controls", m); });
			bankNative = new R02BankNative(client, pluginManager, record);
			savedBankTabs = new R02SavedBankTabs(bankNative, h.bankPreparation(), h.prePotShelf(),
				this::askBankTabConsent, () -> disableFromBankConsent(record), record, () -> tick, bankCapture::accepted, bankCapture::closed);
			bankNative.savedTabs(savedBankTabs);
			R02SavedBankTabs tabs = savedBankTabs;
			clientThread.invokeLater(tabs::prepare);
			if (overlayManager != null) {
				bankIcons = new R02BankIcons(client, bankNative);
				overlayManager.add(bankIcons);
			}
			bankControls = new com.feralenterprises.raccoon.playtest.r02.host.BankControls(h.bankPreparation(), bankNative, record, h.prePotShelf());
		}
		maybeAudit(client.getGameState());
	}

	private BankPlacement profileBankPlacement() {
		return new BankPlacement() {
			@Override public Preference preference() {
				synchronized (configManager) {
					if (configManager.getProfile() == null) return null;
					String saved = configManager.getConfiguration(R02SavedBankTabs.GROUP, R02SavedBankTabs.PLACEMENT);
					return Preference.HEADER.name().equals(saved) ? Preference.HEADER : Preference.AUTO;
				}
			}

			@Override public boolean setPreference(Preference preference) {
				synchronized (configManager) {
					if (configManager.getProfile() == null) return false;
					configManager.setConfiguration(R02SavedBankTabs.GROUP, R02SavedBankTabs.PLACEMENT, preference.name());
					return true;
				}
			}

			@Override public Status effective() { return effectiveBankPlacement; }
		};
	}

	@com.google.inject.Provides
	R02BankTabSettings bankTabSettings(net.runelite.client.config.ConfigManager config) {
		return config.getConfig(R02BankTabSettings.class);
	}

	private void askBankTabConsent(java.util.List<String> tabs, java.util.function.Consumer<R02SavedBankTabs.Choice> answer) {
		SwingUtilities.invokeLater(() -> {
			Object[] choices = {"Keep my tabs", "Replace all my tabs", "Turn plugin off"};
			int selected = JOptionPane.showOptionDialog(null,
				"Raccoon can add Pre-Pot and Best in Bank to the RuneLite bank rail.\n"
					+ "Keep your " + tabs.size() + " existing tabs, or replace them and keep a backup.\n"
					+ "You can restore backed-up tabs in Raccoon's plugin settings.\n"
					+ "Your choice applies the next time you open the bank.",
				"Raccoon Bank Tags", JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, choices, choices[0]);
			if (selected >= 0) clientThread.invokeLater(() -> answer.accept(R02SavedBankTabs.Choice.values()[selected]));
			else clientThread.invokeLater(() -> answer.accept(null));
		});
	}

	private void disableFromBankConsent(java.util.function.Consumer<String> record) {
		SwingUtilities.invokeLater(() -> {
			pluginManager.setPluginEnabled(this, false);
			try { pluginManager.stopPlugin(this); }
			catch (PluginInstantiationException failure) { record.accept("Could not turn off Raccoon: " + failure.getMessage()); }
		});
	}

	@Override
	protected void shutDown() throws Exception {
		if (swapOverlay != null) {
			swapHighlight.retire();
			eventBus.unregister(swapOverlay);
			overlayManager.remove(swapOverlay);
			swapOverlay = null;
			swapHighlight = null;
		}
		com.feralenterprises.raccoon.playtest.r02.host.BankControls controls = bankControls;
		R02BankNative nat = bankNative;
		R02SavedBankTabs saved = savedBankTabs;
		savedBankTabs = null;
		bankControls = null;
		bankNative = null;
		effectiveBankPlacement = null;
		if (bankIcons != null) {
			overlayManager.remove(bankIcons);
			bankIcons = null;
		}
		if (controls != null) clientThread.invokeLater(() -> {
			try { controls.stop(); } finally { try { saved.stop(); } finally { nat.removeButtons(); } }
		});
		Runnable stop = () -> {
			if (sidebarWidth != null) {
				sidebarWidth.stop();
				sidebarWidth = null;
			}
			if (shellButton != null) clientToolbar.removeNavigation(shellButton);
			if (controlsButton != null) clientToolbar.removeNavigation(controlsButton);
			if (host != null) host.stop();
			shellButton = null;
			controlsButton = null;
			host = null;
		};
		if (SwingUtilities.isEventDispatchThread()) stop.run();
		else SwingUtilities.invokeAndWait(stop);
	}

	@Subscribe
	public void onClientShutdown(net.runelite.client.events.ClientShutdown event) {
		HostLifecycle h = host;
		if (h != null && h.play()) event.waitFor(h.activityFeed().finishForShutdown());
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged e) {
		HostLifecycle h = host;
		if (h != null) h.gameState(e.getGameState().name());
		maybeAudit(e.getGameState());
		if (e.getGameState() == GameState.LOGGED_IN) clientThread.invokeLater(this::readLive);
		else {
			// PVP-001: a hop or disconnect closes an open fight; a loading screen (teleport) does not; logout withdraws.
			if (h != null && h.play()) {
				if (e.getGameState() == GameState.HOPPING || e.getGameState() == GameState.CONNECTION_LOST) { h.pvpFeed().endSession(); pvp().clear(); }
				if (e.getGameState() == GameState.LOGIN_SCREEN) { h.pvpFeed().logout(); pvp().clear(); }
			}
			effectiveBankPlacement = null;
			retireActivityRequests();
			wornEvent = null; invEvent = null; carriedAccount = null; lastReading = null;
			ticksLoggedIn = 0; ticksAccount = null; lastGrid = null;
			bankCapture.closed();
			if (h != null && activityAccount != null) {
				if (e.getGameState() == GameState.LOADING) h.activityFeed().pauseForLoading(tick);
				else h.activityFeed().pause(tick);
			}
		}
		// Signed out or back at the login screen: forget the bank reading (it belongs to the previous session).
		if (e.getGameState() == GameState.LOGIN_SCREEN || e.getGameState() == GameState.LOGIN_SCREEN_AUTHENTICATOR) {
			R02BankNative nat = bankNative;
			com.feralenterprises.raccoon.playtest.r02.host.BankControls controls = bankControls;
			if (nat != null) nat.loggedOut();
			if (controls != null) clientThread.invokeLater(() -> {
				try { controls.loggedOut(); } catch (RuntimeException ignored) { /* retried on the next login's refresh */ }
			});
			if (h != null && activityAccount != null) h.activityFeed().logout();
			activityAccount = null; activityXp.clear();
			clearBankReading();
			lastPresence = null;
			liveIdentityUnavailable = false;
			liveAccountHash = -1;
		}
	}

	private void retireActivityRequests() {
		activityFence++;
		if (lootImport != null) lootImport.invalidate();
	}

	private void clearBankReading() {
		effectiveBankPlacement = null;
		bank = null;
		bankAt = null;
		bankAccount = null;
		bankCapture.reset();
		bankItems = java.util.Collections.emptyMap();
		bankWasOpen = false;
	}

	/** PLAY mode: a skill changed (client thread). */
	@Subscribe
	public void onStatChanged(StatChanged e) {
		readLive();
		activityXp(e.getSkill());
	}

	/** PLAY, client thread: an XP gain from the game's own skill total, for the bound account only. */
	private void activityXp(Skill skill) {
		HostLifecycle h = host;
		if (h == null || !h.play() || skill == null || !activityBound()) return;
		int total = readActivityXp(skill);
		if (total < 0) return;
		String name = skill.getName();
		Integer before = activityXp.get(name);
		// XP is monotonic for a bound account. Keep the baseline through transient lower readings.
		if (before != null && total <= before) return;
		activityXp.put(name, total);
		// A first readable total is a baseline, even if it arrives through a stat-change callback.
		if (before != null) h.activityFeed().xp(tick, "xp" + (++activityEventId), name, total - before, total);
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
	@Subscribe
	public void onChatMessage(ChatMessage e) {
		HostLifecycle h = host;
		if (h == null || !h.play() || e == null || e.getMessage() == null || !activityBound()) return;
		net.runelite.api.ChatMessageType t = e.getType();
		if (t != net.runelite.api.ChatMessageType.SPAM && t != net.runelite.api.ChatMessageType.GAMEMESSAGE && t != net.runelite.api.ChatMessageType.MESBOX) return;
		String id;
		try { id = e.getMessageNode() == null ? null : "m" + e.getMessageNode().getId(); } catch (RuntimeException x) { id = null; }
		h.activityFeed().chat(tick, id, e.getMessage());
		if (t == net.runelite.api.ChatMessageType.SPAM || t == net.runelite.api.ChatMessageType.GAMEMESSAGE)
			h.activityFeed().raeunLapReceipt(tick, id, e.getMessage());
	}

	/** Client thread: Current Activity is bound to the signed-in account (bind on first sight; another account rebinds). */
	private boolean activityBound() {
		HostLifecycle h = host;
		if (h == null || client.getGameState() != GameState.LOGGED_IN) return false;
		long hash = client.getAccountHash();
		if (hash == -1) return false;
		if (!RuneLiteLootImport.persistentWorld(client)) return false;
		String key = LiveObservation.accountKey(hash);
		com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed feed = h.activityFeed();
		if (feed != activityImportFeed) {
			activityImportFeed = feed;
			if (lootImport == null) lootImport = new RuneLiteLootImport(client, clientThread, configManager, () -> activityFence);
			feed.setLootImportAction((account, parent) -> lootImport.request(feed, account, parent));
			activityAccount = null;
		}
		if (!key.equals(activityAccount)) {
			retireActivityRequests();
			activityAccount = key;
			activityXp.clear();
			h.activityFeed().login(key, tick);
			for (Skill s : Skill.values()) {
				int xp = readActivityXp(s);
				if (xp >= 0) activityXp.put(s.getName(), xp);
			}
			activityInventory(h);
		}
		h.activityFeed().resume(tick);
		return true;
	}

	@Subscribe
	public void onLootReceived(LootReceived event) {
		HostLifecycle h = host;
		if (h == null || !h.play() || event.getType() == null
			|| (!"NPC".equals(event.getType().name()) && !"EVENT".equals(event.getType().name())) || event.getItems() == null || !activityBound()) return;
		Map<Integer, Integer> items = new LinkedHashMap<>();
		Map<Integer, String> names = new LinkedHashMap<>();
		for (ItemStack item : event.getItems()) {
			int id = item.getId();
			if (id <= 0 || item.getQuantity() <= 0) continue;
			items.merge(id, item.getQuantity(), (a, b) -> (int) Math.min(Integer.MAX_VALUE, (long) a + b));
			com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem description = describe(id);
			if (description != null && description.name() != null) names.put(id, description.name());
		}
		h.activityFeed().loot(tick, event.getType().name(), event.getName(), event.getAmount(), items, names);
	}

	@Subscribe
	public void onMenuOptionClicked(MenuOptionClicked event) {
		HostLifecycle h = host;
		if (h == null || !h.play() || event.isConsumed() || !activityBound()) return;
		com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed feed = h.activityFeed();
		String option = event.getMenuOption();
		// Read-only game-object evidence. Never consume or reprioritize a game action.
		String action = event.getMenuAction() == null ? "" : event.getMenuAction().name();
		if (action.startsWith("GAME_OBJECT_") && action.endsWith("_OPTION") && !bankOpen(client))
			feed.raeunInteraction(tick, event.getId());
		boolean eatOrDrink = "Eat".equalsIgnoreCase(option) || "Drink".equalsIgnoreCase(option);
		if (!eatOrDrink && !feed.pendingSupplies()) return;
		if (eatOrDrink && !event.isItemOp()) return;
		if (bankOpen(client)) {
			feed.observeSupplies(tick, Map.of(), true);
			return;
		}
		Map<Integer, Integer> before = eatOrDrink ? supplyInventory() : Map.of();
		if (before != null) feed.supplyAction(tick, option, event.getItemId(), before);
	}

	private Map<Integer, Integer> supplyInventory() {
		Map<Integer, Long> inventory = read(client.getItemContainer(InventoryID.INV));
		if (inventory == null) return null;
		Map<Integer, Integer> counts = new LinkedHashMap<>();
		inventory.forEach((id, quantity) -> counts.put(id, (int) Math.min(Integer.MAX_VALUE, quantity)));
		return counts;
	}

	private void witnessSupplies(HostLifecycle h) {
		com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed feed = h.activityFeed();
		if (!feed.pendingSupplies()) return;
		Map<Integer, Integer> inventory = supplyInventory();
		if (inventory != null) feed.observeSupplies(tick, inventory, bankOpen(client));
	}

	/** Client thread: the carried inventory, with game-cache names where known, to Current Activity. */
	private void activityInventory(HostLifecycle h) {
		Map<Integer, Long> inv = read(client.getItemContainer(InventoryID.INV));
		if (inv == null) inv = invEvent != null && activityAccount != null && activityAccount.equals(carriedAccount) ? invEvent : null;
		if (inv == null) return;
		Map<Integer, Integer> carried = new LinkedHashMap<>();
		Map<Integer, String> names = new LinkedHashMap<>();
		for (Map.Entry<Integer, Long> i : inv.entrySet()) {
			if (i.getKey() <= 0 || i.getValue() <= 0) continue;
			carried.put(i.getKey(), (int) Math.min(Integer.MAX_VALUE, i.getValue()));
			com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem d = describe(i.getKey());
			if (d != null && d.name() != null) names.put(i.getKey(), d.name());
		}
		h.activityFeed().inventory(tick, carried, names);
	}

	/** Client thread, once per tick: bank open, map regions, tile, animation and the vars the engine reads. */
	private void activityTick(HostLifecycle h) {
		if (!activityBound()) return;
		com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed f = h.activityFeed();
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
			try { vars.put(com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed.varKey(v[0], v[1]), v[0] == 1 ? client.getVarpValue(v[1]) : client.getVarbitValue(v[1])); }
			catch (RuntimeException e) { /* unreadable this tick */ }
		}
		witnessSupplies(h);
		f.tick(tick, bankOpen(client), regions, x, y, plane, animation, vars);
		if (f.needsInventory()) activityInventory(h);
	}

	/** PLAY mode: inventory, worn items or the open bank changed (client thread). */
	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged e) {
		int id = e.getContainerId();
		if (id != InventoryID.INV && id != InventoryID.WORN && id != InventoryID.BANK) return;
		HostLifecycle h = host;
		if (h == null || !h.play() || !RuneLiteLootImport.persistentWorld(client)) return;
		long hash = client.getAccountHash();
		if (id == InventoryID.BANK) {
			// Never the event's container as such: only a gated, stable read may stand as the bank (Solis review of #14).
			offerBank(h);
			return;
		} else if (hash != -1 && e.getItemContainer() != null && e.getItemContainer().getItems() != null) {
			// Kept even while LOADING (no reading is taken then), for this account only.
			String key = LiveObservation.accountKey(hash);
			if (!key.equals(carriedAccount)) { wornEvent = null; invEvent = null; carriedAccount = key; }
			if (id == InventoryID.WORN) wornEvent = items(e.getItemContainer());
			else invEvent = items(e.getItemContainer());
		}
		readLive();
		if (id == InventoryID.INV && activityBound()) {
			witnessSupplies(h);
			activityInventory(h);
		}
	}

	/**
	 * PLAY mode, client thread: until a reading has both worn items and inventory, re-read every tick (Burrow's
	 * re-poll: a container that arrives without a change event would otherwise stay Pending). Stops once both are seen.
	 */
	@Subscribe
	public void onGameTick(GameTick e) {
		HostLifecycle h = host;
		if (h == null || !h.play() || client.getGameState() != GameState.LOGGED_IN) return;
		tick++;
		long hash = client.getAccountHash();
		String acct = hash == -1 ? null : LiveObservation.accountKey(hash);
		pvpTick(h, acct);
		if (acct == null || !RuneLiteLootImport.persistentWorld(client)) {
			readLive();
			return;
		}
		if (lastReading != null && !acct.equals(lastReading.accountKey())) readLive();
		bankControls();
		if (!acct.equals(ticksAccount)) { ticksAccount = acct; ticksLoggedIn = 0; }
		else if (ticksLoggedIn < Integer.MAX_VALUE) ticksLoggedIn++;
		activityTick(h);
		LiveObservation prior = lastReading;
		boolean settleNow = prior != null && (prior.equipment() == null && wornSettledEmpty() || prior.inventory() == null && inventorySettledEmpty());
		if (settleNow) readLive();
		// While the bank is open, read it on each later tick until the newest read is accepted: an opening whose first
		// read was rejected (not ready, populating, container not received) or that delivered no event at all is still
		// witnessed. Accepted and unchanged: no more reads, nothing republished. Closing discards an unfinished witness.
		boolean open = bankOpen(client);
		if (bankWasOpen && !open) bankCapture.closed();
		bankWasOpen = open;
		if (open && bankCapture.awaitingWitness()) offerBank(h);
		refreshSavedBankTabs(true);
		if (bank != null && ++ticksSincePrices >= PRICE_REFRESH_TICKS) { ticksSincePrices = 0; bankItems = describeAll(bank.keySet()); readLive(); return; }
		LiveObservation last = lastReading;
		// Only when something new became readable: an idle player is never re-published every tick.
		boolean wornNow = last != null && last.equipment() == null && read(client.getItemContainer(InventoryID.WORN)) != null;
		boolean invNow = last != null && last.inventory() == null && read(client.getItemContainer(InventoryID.INV)) != null;
		boolean bankCurrentNow = open && last != null && last.bank() != null && !bankCapture.awaitingWitness();
		if (last == null || wornNow || invNow || last.banking() != open || last.bankCurrent() != bankCurrentNow) readLive();
	}

	// ---- PVP-001 (owner, 2026-12-12): the PvP page's own-character fight signals (PLAY only; client thread; read-only).
	private volatile R02PvpSignals pvpSignals;

	private R02PvpSignals pvp() {
		R02PvpSignals s = pvpSignals;
		if (s == null) pvpSignals = s = new R02PvpSignals(client, itemManager);
		return s;
	}

	/** Runs before the persistent-world gate, so Last Man Standing and PvP Arena fights are recorded too. */
	private void pvpTick(HostLifecycle h, String account) {
		try { pvp().tick(h.pvpFeed(), account); }
		catch (RuntimeException failure) { /* nothing this tick; the PvP page never interrupts play */ }
	}

	@Subscribe
	public void onHitsplatApplied(HitsplatApplied e) {
		HostLifecycle h = host;
		if (h == null || !h.play() || client.getGameState() != GameState.LOGGED_IN) return;
		try { pvp().hitsplat(h.pvpFeed(), e.getActor(), e.getHitsplat()); } catch (RuntimeException failure) { /* not recorded */ }
	}

	@Subscribe
	public void onGraphicChanged(GraphicChanged e) {
		HostLifecycle h = host;
		if (h == null || !h.play() || client.getGameState() != GameState.LOGGED_IN) return;
		try { pvp().graphic(h.pvpFeed(), e.getActor()); } catch (RuntimeException failure) { /* not recorded */ }
	}

	@Subscribe
	public void onActorDeath(ActorDeath e) {
		HostLifecycle h = host;
		if (h == null || !h.play()) return;
		try { pvp().death(h.pvpFeed(), e.getActor()); } catch (RuntimeException failure) { /* not recorded */ }
	}

	@Subscribe(priority = 1)
	public void onScriptPreFired(net.runelite.api.events.ScriptPreFired event) {
		R02SavedBankTabs tabs = savedBankTabs;
		if (tabs == null || event.getScriptId() != BANKMAIN_INIT) return;
		try { tabs.beforeBankInit(); }
		catch (RuntimeException failure) { recordSavedBankFailure(failure); }
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event) {
		R02SavedBankTabs tabs = savedBankTabs;
		if (tabs != null) tabs.configChanged(event);
	}

	@Subscribe
	public void onProfileChanged(net.runelite.client.events.ProfileChanged event) {
		effectiveBankPlacement = null;
		R02SavedBankTabs tabs = savedBankTabs;
		if (tabs != null) tabs.profileChanged();
		HostLifecycle mounted = host;
		if (mounted != null) SwingUtilities.invokeLater(mounted::refreshTypographyPreferences);
	}

	/** Bank Tags has populated its native rail by the first completed bank build. */
	@Subscribe(priority = -1)
	public void onScriptPostFired(net.runelite.api.events.ScriptPostFired e) {
		if (e.getScriptId() == BANKMAIN_FINISHBUILDING || e.getScriptId() == BANKMAIN_SEARCH_REFRESH) {
			refreshSavedBankTabs(false);
			bankControls();
		}
	}

	private void refreshSavedBankTabs(boolean redraw) {
		R02SavedBankTabs tabs = savedBankTabs;
		if (tabs == null) return;
		try { tabs.refresh(redraw); }
		catch (RuntimeException failure) { recordSavedBankFailure(failure); }
	}

	private void recordSavedBankFailure(RuntimeException failure) {
		HostLifecycle h = host;
		SwingUtilities.invokeLater(() -> {
			if (h != null && h.record() != null) h.record().event("bank-controls", "saved rail failed " + failure.getClass().getSimpleName());
		});
	}

	/** Client thread: a failure here never disturbs the host's own readings. */
	private void bankControls() {
		com.feralenterprises.raccoon.playtest.r02.host.BankControls c = bankControls;
		if (c == null) return;
		try {
			c.refresh();
			R02BankNative nativeBank = bankNative;
			effectiveBankPlacement = nativeBank == null ? null : nativeBank.effectivePlacement();
		} catch (RuntimeException failure) {
			effectiveBankPlacement = null;
			HostLifecycle h = host;
			String what = failure.getClass().getSimpleName();
			SwingUtilities.invokeLater(() -> { if (h != null && h.record() != null) h.record().event("bank-controls", "refresh failed " + what); });
		}
	}

	/** Client thread: offer one raw bank read to the gate; publish only a newly accepted bank. */
	private void offerBank(HostLifecycle h) {
		com.feralenterprises.raccoon.playtest.r02.host.BankCapture.Accepted before = bankCapture.accepted();
		com.feralenterprises.raccoon.playtest.r02.host.BankCapture.Outcome o = bankCapture.offer(rawBank(client, itemManager), tick, Instant.now());
		if (o != lastBankOutcome) {
			lastBankOutcome = o;
			String detail = o.name();
			SwingUtilities.invokeLater(() -> { if (h.record() != null) h.record().event("bank-capture", detail); });
		}
		com.feralenterprises.raccoon.playtest.r02.host.BankCapture.Accepted a = bankCapture.accepted();
		if (a == null || a == before) return;
		bank = a.items;
		bankAt = a.at;
		bankAccount = LiveObservation.accountKey(a.account);
		bankItems = describeAll(a.items.keySet());
		ticksSincePrices = 0;
		readLive();
	}

	/** Client thread: see {@link #ticksLoggedIn}. */
	private boolean wornSettledEmpty() {
		if (ticksLoggedIn < WORN_SETTLE_TICKS || client.getGameState() != GameState.LOGGED_IN) return false;
		try {
			if (read(client.getItemContainer(InventoryID.WORN)) != null) return false;
			if (read(client.getItemContainer(InventoryID.INV)) == null && !inventorySettledEmpty()) return false;
			return appearanceShowsNothingWorn(client);
		} catch (RuntimeException e) { return false; }
	}

	/** Only a visible, fully built, empty 28-slot grid corroborates a missing inventory container. */
	private boolean inventorySettledEmpty() {
		if (ticksLoggedIn < WORN_SETTLE_TICKS || client.getGameState() != GameState.LOGGED_IN) return false;
		try {
			if (read(client.getItemContainer(InventoryID.INV)) != null) return false;
			long hash = client.getAccountHash();
			if (hash == -1 || !LiveObservation.accountKey(hash).equals(ticksAccount) || (invEvent != null && LiveObservation.accountKey(hash).equals(carriedAccount))) return false;
			recordGrid();
			return inventoryGridShowsNothing(client);
		} catch (RuntimeException e) { return false; }
	}
	private String lastGrid;
	private void recordGrid() {
		String g = inventoryGridSummary(client);
		if (g.equals(lastGrid)) return;
		lastGrid = g;
		HostLifecycle h = host;
		SwingUtilities.invokeLater(() -> { if (h != null && h.record() != null) h.record().event("inventory-grid", g); });
	}
	static String inventoryGridSummary(Client client) {
		net.runelite.api.widgets.Widget grid = client.getWidget(INVENTORY_ITEMS);
		if (grid == null) return "absent";
		net.runelite.api.widgets.Widget[] slots = grid.getDynamicChildren();
		if (slots == null) return "shown=" + !grid.isHidden() + " slots=unbuilt";
		int blank = 0, none = 0, other = 0, missing = 0;
		for (net.runelite.api.widgets.Widget w : slots) {
			if (w == null) { missing++; continue; }
			int id = w.getItemId();
			if (id == EMPTY_SLOT_ITEM) blank++; else if (id == -1) none++; else other++;
		}
		return "shown=" + !grid.isHidden() + " slots=" + slots.length + " blank6512=" + blank + " minus1=" + none + " item=" + other + (missing > 0 ? " null=" + missing : "");
	}
	static boolean inventoryGridShowsNothing(Client client) {
		net.runelite.api.widgets.Widget grid = client.getWidget(INVENTORY_ITEMS);
		if (grid == null || grid.isHidden()) return false;
		net.runelite.api.widgets.Widget[] slots = grid.getDynamicChildren();
		if (slots == null || slots.length != 28) return false;
		for (net.runelite.api.widgets.Widget w : slots) {
			if (w == null) return false;
			int id = w.getItemId();
			if (id != -1 && id != EMPTY_SLOT_ITEM) return false;
		}
		return true;
	}

	/** The local player's appearance has no item (only kits or nothing) in any equipment slot; unreadable: false. */
	static boolean appearanceShowsNothingWorn(Client client) {
		net.runelite.api.Player me = client.getLocalPlayer();
		net.runelite.api.PlayerComposition pc = me == null ? null : me.getPlayerComposition();
		int[] ids = pc == null ? null : pc.getEquipmentIds();
		if (ids == null) return false;
		for (int v : ids) if (v >= net.runelite.api.PlayerComposition.ITEM_OFFSET) return false;
		return true;
	}

	/** Client thread: the bank interface is open (its root widget is shown). */
	static boolean bankOpen(Client client) {
		try {
			net.runelite.api.widgets.Widget root = client.getWidget(BANK_ROOT);
			return client.getGameState() == GameState.LOGGED_IN && root != null && !root.isHidden();
		} catch (RuntimeException e) { return false; }
	}

	/** Raw client facts for the bank gate (client thread). A missing or unfilled container is null, never empty. */
	static com.feralenterprises.raccoon.playtest.r02.host.BankCapture.Raw rawBank(Client client, ItemManager items) {
		try {
			boolean in = client.getGameState() == GameState.LOGGED_IN;
			long before = client.getAccountHash();
			net.runelite.api.widgets.Widget root = client.getWidget(BANK_ROOT), list = client.getWidget(BANK_ITEMS), pin = client.getWidget(BANK_PIN);
			ItemContainer c = client.getItemContainer(InventoryID.BANK);
			java.util.List<com.feralenterprises.raccoon.playtest.r02.host.BankCapture.Slot> slots = null;
			if (c != null && c.getItems() != null) {
				slots = new java.util.ArrayList<>(c.getItems().length);
				for (Item i : c.getItems()) {
					if (i == null) { slots.add(new com.feralenterprises.raccoon.playtest.r02.host.BankCapture.Slot(-1, 0, true)); continue; }
					boolean def = i.getId() <= 0 || i.getQuantity() <= 0 || items.getItemComposition(i.getId()) != null;
					slots.add(new com.feralenterprises.raccoon.playtest.r02.host.BankCapture.Slot(i.getId(), i.getQuantity(), def));
				}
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

	/** Client thread: descriptions for a set of IDs (names and categories cached; prices read now). */
	private Map<Integer, com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem> describeAll(java.util.Set<Integer> ids) {
		Map<Integer, com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem> m = new LinkedHashMap<>();
		for (int id : ids) { com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem d = describe(id); if (d != null) m.put(id, d); }
		return java.util.Collections.unmodifiableMap(m);
	}

	/** Client thread: one live reading, forwarded to the EDT. Only in the PLAY launch and only while LOGGED_IN. */
	private void readLive() {
		HostLifecycle h = host;
		if (h == null || !h.play() || client.getGameState() != GameState.LOGGED_IN) return;
		long hash = client.getAccountHash();
		if (hash == -1 || !RuneLiteLootImport.persistentWorld(client)) {
			if (!liveIdentityUnavailable) {
				liveIdentityUnavailable = true;
				retireActivityRequests();
				lastReading = null;
				wornEvent = null; invEvent = null; carriedAccount = null;
				ticksLoggedIn = 0; ticksAccount = null; lastGrid = null;
				clearBankReading();
				h.liveAccountUnavailable();
			}
			return;
		}
		if (liveAccountHash != -1 && liveAccountHash != hash) {
			retireActivityRequests();
			clearBankReading();
		}
		liveAccountHash = hash;
		boolean invEmpty = inventorySettledEmpty();
		LiveObservation o = observe(client, bank, bankAt, bankAccount, wornEvent, invEvent, carriedAccount, this::describe, bankItems, wornSettledEmpty(), invEmpty, Instant.now());
		if (o == null) return;
		// Owner live audit 2026-12-12: the bank is current only while it is open and its newest read was accepted; a
		// withdrawal re-stabilizes it first, so carried and bank items are never counted from different moments.
		if (o.banking() && o.bank() != null && !bankCapture.awaitingWitness()) o = o.toBuilder(o.observedAt()).bankCurrent(true).build();
		liveIdentityUnavailable = false;
		lastReading = o;
		String presence = "worn=" + presence(client, InventoryID.WORN, o.equipment()) + " inv=" + (invEmpty && o.inventory() != null && o.inventory().isEmpty() ? "settled-empty" : presence(client, InventoryID.INV, o.inventory()));
		if (!presence.equals(lastPresence)) {
			lastPresence = presence;
			// Which source supplied each container: counts and ids are never recorded, only presence.
			SwingUtilities.invokeLater(() -> { if (h.record() != null) h.record().event("live-containers", presence); });
		}
		h.live(o);
	}

	private static String presence(Client client, int id, Map<Integer, Long> read) {
		if (read == null) return "absent";
		ItemContainer c = client.getItemContainer(id);
		return c != null && c.getItems() != null ? "client" : "event";
	}

	/** As below, without event copies (stub tests). */
	static LiveObservation observe(Client client, Map<Integer, Long> bank, Instant bankAt, String bankAccount, Instant now) {
		return observe(client, bank, bankAt, bankAccount, null, null, null, null, null, false, now);
	}

	/** Client thread: names and categories, once per item ID per session (game cache data, never account state). */
	private final Map<Integer, String[]> described = new java.util.HashMap<>();

	/**
	 * Client thread: the game cache's name and inventory-action category for an exact item ID, with RuneLite's Grand
	 * Exchange guide price read each time (the price feed can arrive after login) and the cache's tradeable flag (WILD-001). Null when the cache has no item.
	 */
	com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem describe(int id) {
		String[] d = described.get(id);
		if (d == null && !described.containsKey(id)) {
			try {
				ItemComposition c = itemManager.getItemComposition(id);
				d = c == null ? null : new String[] {c.getName(), com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem.groupOf(c.getInventoryActions()),
					Boolean.toString(c.isTradeable())};
			} catch (RuntimeException e) { d = null; }
			described.put(id, d);
		}
		if (d == null) return null;
		long price;
		try { price = itemManager.getItemPrice(id); } catch (RuntimeException e) { price = 0; }
		return new com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem(d[0], d[1], price > 0 ? price : null, Boolean.valueOf(d[2]));
	}

	/**
	 * Reads the signed-in account from the client (client thread), or null while the account is not identifiable yet.
	 * Levels and experience for every skill, worn items and inventory as observed now; the bank only if it was read
	 * for this same account.
	 */
	static LiveObservation observe(Client client, Map<Integer, Long> bank, Instant bankAt, String bankAccount,
			Map<Integer, Long> wornEvent, Map<Integer, Long> invEvent, String carriedAccount,
			java.util.function.IntFunction<com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem> describe,
			Map<Integer, com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem> bankItems, boolean wornEmpty, Instant now) {
		return observe(client, bank, bankAt, bankAccount, wornEvent, invEvent, carriedAccount, describe, bankItems, wornEmpty, false, now);
	}

	static LiveObservation observe(Client client, Map<Integer, Long> bank, Instant bankAt, String bankAccount,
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
	private static Map<Integer, Long> read(ItemContainer c) {
		return c == null || c.getItems() == null ? null : items(c);
	}

	private static Map<Integer, Long> items(ItemContainer c) {
		Map<Integer, Long> out = new LinkedHashMap<>();
		if (c == null || c.getItems() == null) return out;
		for (Item i : c.getItems()) if (i != null && i.getId() > 0 && i.getQuantity() > 0) out.merge(i.getId(), (long) i.getQuantity(), Long::sum);
		return out;
	}

	/** Native item naming check, once per run, when the game cache is loaded (login screen). Client thread. */
	private void maybeAudit(GameState state) {
		if (audited || state != GameState.LOGIN_SCREEN) return;
		audited = true;
		clientThread.invokeLater(() -> {
			HostLifecycle h = host;
			PlaytestSession s = h == null ? null : h.session();
			if (s == null) { audited = false; return; }
			NameAudit.Result r = NameAudit.run(s.data().registry(), id -> {
				ItemComposition c = itemManager.getItemComposition(id);
				return c == null ? null : c.getName();
			});
			SwingUtilities.invokeLater(() -> {
				try {
					h.record().file("native-name-audit.csv", r.csv);
					h.record().event("name-audit", "checked=" + r.checked + " mismatches=" + r.mismatches + " unresolved=" + r.unresolved);
				} catch (java.io.IOException ex) {
					h.record().event("name-audit", "not written");
				}
			});
		});
	}

	/** Unwrapped sidebar panel; as wide as its content asks (never narrower than RuneLite's 225 px). */
	static final class HostPanel extends PluginPanel {
		HostPanel() { super(false); setBackground(new Color(0x1e1b16)); }

		@Override public Dimension getPreferredSize() {
			Dimension d = super.getPreferredSize();
			int w = getComponentCount() == 0 ? PANEL_WIDTH : Math.max(PANEL_WIDTH, getComponent(0).getPreferredSize().width);
			return new Dimension(w, d.height);
		}
	}

	/** Owner-selected masked raccoon (Trash Panda Tracker), hand-placed at native RuneLite toolbar size (16x16). */
	static BufferedImage tptIcon() {
		try (java.io.InputStream in = R02PlaytestPlugin.class.getResourceAsStream("tpt-toolbar.png")) {
			if (in != null) {
				BufferedImage image = javax.imageio.ImageIO.read(in);
				if (image != null && image.getWidth() == 16 && image.getHeight() == 16) return image;
			}
		} catch (java.io.IOException ignored) { /* preserve the toolbar if the packaged asset is unreadable */ }
		return icon(0xb39a62);
	}

	private static BufferedImage icon(int rgb) {
		BufferedImage i = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = i.createGraphics();
		g.setColor(new Color(rgb));
		g.fillOval(1, 1, 14, 14);
		g.dispose();
		return i;
	}

	/** For the stub lifecycle test. */
	HostLifecycle host() { return host; }
	LiveObservation lastReading() { return lastReading; }
}
