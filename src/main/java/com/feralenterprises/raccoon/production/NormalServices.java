package com.feralenterprises.raccoon.production;

import com.feralenterprises.raccoon.playtest.r02.assembly.R02Composition;
import com.feralenterprises.raccoon.playtest.r02.combat.BurrowCombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.combat.BurrowActivityFeed;
import com.feralenterprises.raccoon.playtest.r02.host.AccountStore;
import com.feralenterprises.raccoon.playtest.r02.host.LiveFrame;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.intelligence.AccountHistory;
import com.feralenterprises.raccoon.playtest.r02.intelligence.AccountHistoryWorker;
import com.feralenterprises.raccoon.playtest.r02.intelligence.NativeAccountIntelligence;
import com.feralenterprises.raccoon.playtest.r02.runelite.R02PvpSignals;
import com.feralenterprises.raccoon.playtest.r02.runelite.NativeBankSession;
import com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.ui.overlay.OverlayManager;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.FightRecord;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.LivePvpFeed;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.PvpFightCodec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Hitsplat;
import net.runelite.api.Skill;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.client.plugins.loottracker.LootReceived;
import net.runelite.client.util.Filepath;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.game.ItemManager;
import net.runelite.client.hiscore.HiscoreClient;

/** Services whose evidence arrives independently of navigation. */
final class NormalServices implements AutoCloseable {
	private static final BiConsumer<String, String> NO_RECEIPT = (event, detail) -> { };
	private static final int MAX_LOADOUT_BYTES = 2 * 1024 * 1024;
	private static final int MAX_PVP_BYTES = 2 * 1024 * 1024;

	private final Client client;
	private final EventBus eventBus;
	private final HiscoreClient hiscores;
	private final R02PvpSignals pvpSignals;
	private final BurrowActivityFeed activity = new BurrowActivityFeed(NO_RECEIPT);
	private final ActivitySignals activitySignals;
	private volatile RuneLiteLootImport lootImport;
	private final LivePvpFeed pvp = new LivePvpFeed(NO_RECEIPT);
	private NativeAccountIntelligence intelligence;
	private BurrowCombatAdvisor planner;
	private volatile boolean active;
	private final RaccoonPlugin plugin;
	private final ClientThread clientThread;
	private final ConfigManager config;
	private final PluginManager plugins;
	private final OverlayManager overlays;
	private final LiveAccountReader reader;
	private final BankPreparation.Live board = new BankPreparation.Live();
	private NativeBankSession bank;
	private final ItemManager items;
	private com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveService objectives;
	private R02SwapOverlay swapOverlay;
	private WildernessService wilderness;
	private final java.util.concurrent.atomic.AtomicLong activityFence = new java.util.concurrent.atomic.AtomicLong();
	/** Playtest configuration groups, so selections carry over from the R02 playtest on the same RuneLite profile. */
	private static final String FRIENDS_GROUP = "raccoonFeralFriends", OUTFIT_GROUP = "raccoonOutfitter",
		TYPOGRAPHY_GROUP = "raccoon-r02-appearance", BURROW_APPEARANCE_GROUP = "trashpanda-appearance";

	NormalServices(RaccoonPlugin plugin, Client client, ItemManager items, EventBus eventBus, HiscoreClient hiscores,
			ClientThread clientThread, ConfigManager config, PluginManager plugins, OverlayManager overlays, LiveAccountReader reader) {
		this.plugin = plugin;
		this.clientThread = clientThread;
		this.config = config;
		this.plugins = plugins;
		this.overlays = overlays;
		this.reader = reader;
		this.items = items;
		this.client = client;
		this.eventBus = eventBus;
		this.hiscores = hiscores;
		this.pvpSignals = new R02PvpSignals(client, items);
		this.activitySignals = new ActivitySignals(client, items, activity);
	}

	void mount(R02Composition composition, LiveFrame frame, AccountStore store, AccountFiles files, Filepath directory) {
		intelligence = new NativeAccountIntelligence(client, store, NO_RECEIPT, frame::refresh,
			composition.fixtures().registry(), hiscores);
		intelligence.setHistoryFiles(new AccountHistoryWorker.HistoryFiles() {
			@Override public Optional<AccountHistory> read(String key) throws IOException {
				byte[] bytes = files.read(AccountHistory.storageName(key), AccountHistory.maximumBytes());
				return bytes == null ? Optional.empty() : Optional.of(AccountHistory.fromStorage(bytes, key));
			}

			@Override public boolean merge(AccountHistory history) throws IOException {
				return files.merge(history.storageName(), AccountHistory.maximumBytes(), history::mergeForStorage);
			}
		});
		activity.attachHistory(store, composition.fixtures().registry(), frame::refresh,
			new SessionFiles(directory.joinSegment("sessions")));
		intelligence.setSessionCounts(activity::sessionCounts);
		composition.setActivityFeed(activity);
		frame.setHistoryProjection(activity::projectHistory);
		frame.setIntelligence(intelligence);
		eventBus.register(intelligence);

		composition.setResync((key, result) -> {
			java.util.function.BooleanSupplier bound = reader.binding(key);
			clientThread.invokeLater(() -> {
				boolean sent = false;
				try { sent = active && bound.getAsBoolean() && reader.resync(key); }
				catch (RuntimeException unavailable) { /* fail closed */ }
				boolean ok = sent;
				javax.swing.SwingUtilities.invokeLater(() -> result.accept(ok && active && bound.getAsBoolean()));
			});
		});
		planner = BurrowCombatAdvisor.usingFiles(NO_RECEIPT, new BurrowCombatAdvisor.LoadoutFiles() {
			@Override public java.util.function.BooleanSupplier binding(String key) {
				java.util.function.BooleanSupplier bound = reader.binding(key);
				return () -> active && bound.getAsBoolean();
			}

			@Override public void capture(String key, String encounter, String style,
					java.util.function.Consumer<com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Loadout> done) {
				java.util.function.BooleanSupplier bound = binding(key);
				clientThread.invokeLater(() -> {
					com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Loadout captured = null;
					try {
						if (bound.getAsBoolean() && reader.matches(key)) {
							var setup = WornSetup.read(client, items, encounter, style);
							if (reader.matches(key)) captured = setup;
						}
					} catch (RuntimeException unreadable) { /* never interpret an incomplete read as an empty bag */ }
					var result = captured;
					javax.swing.SwingUtilities.invokeLater(() -> done.accept(bound.getAsBoolean() ? result : null));
				});
			}

			@Override public void compareAndReplace(String name, String expected, String value,
					java.util.function.BooleanSupplier valid) throws IOException {
				byte[] before = expected == null ? null : expected.getBytes(StandardCharsets.UTF_8);
				byte[] after = value.getBytes(StandardCharsets.UTF_8);
				files.merge(name, MAX_LOADOUT_BYTES, previous -> {
					if (!java.util.Arrays.equals(previous, before) || !valid.getAsBoolean())
						throw new IOException("Saved setups changed. Reload and retry.");
					return after;
				});
			}

			@Override public String read(String name) throws IOException {
				byte[] bytes = files.read(name, MAX_LOADOUT_BYTES);
				return bytes == null ? null : new String(bytes, StandardCharsets.UTF_8);
			}

			@Override public void replace(String name, String value) throws IOException {
				byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
				if (bytes.length > MAX_LOADOUT_BYTES) throw new IOException("loadout record too large");
				files.replace(name, bytes);
			}
		});
		composition.setCombatAdvisor(planner);
		bank = new NativeBankSession(client, clientThread, config, plugins, overlays, board, planner::prePotShelf,
			plugin::disableFromBankConsent, reader::currentTick, reader::acceptedBank, reader::beginBankCapture, detail -> { });
		composition.setBankPreparation(board);
		composition.setBankPlacement(bank);
		eventBus.register(bank);
		bank.start();
		pvp.attachStore(store, new LivePvpFeed.FightFiles() {
			@Override public List<FightRecord> read(String key) throws IOException {
				byte[] bytes = files.read(PvpFightCodec.storageName(key), MAX_PVP_BYTES);
				return bytes == null ? List.of() : PvpFightCodec.decode(new String(bytes, StandardCharsets.UTF_8));
			}

			@Override public void write(String key, List<FightRecord> fights) throws IOException {
				byte[] bytes = PvpFightCodec.encode(fights).getBytes(StandardCharsets.UTF_8);
				if (bytes.length > MAX_PVP_BYTES) throw new IOException("PvP record too large");
				files.replace(PvpFightCodec.storageName(key), bytes);
			}
		});
		composition.setPvpFeed(pvp);
		mountPreferences(composition);
		// Wilderness Best in Bank (ported from Project Burrow): opt-in, kit limits and Items Kept on Death captures.
		wilderness = new WildernessService(client, clientThread, config, items, directory.joinSegment("death-captures"),
			reader::acceptedBank, frame::refresh);
		composition.setWildernessSettings(wilderness);
		clientThread.invokeLater(wilderness::refresh);
		// OBJ-001: persistent objectives over account intelligence snapshots and activity evidence.
		objectives = new com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveService(store, composition.fixtures()::current,
			activity, java.time.Instant::now, NO_RECEIPT);
		com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveService goals = objectives;
		composition.fixtures().setOnPublication(snapshot -> { if (active) { activity.slayer(snapshot); goals.sync(); } });
		composition.setObjectives(goals);
		// HYBRID-SWAP-01: highlight Best in Bank gear swaps in the game inventory.
		com.feralenterprises.raccoon.playtest.r02.shared.SwapHighlight highlight = new com.feralenterprises.raccoon.playtest.r02.shared.SwapHighlight();
		swapOverlay = new R02SwapOverlay(client, items, highlight);
		eventBus.register(swapOverlay);
		overlays.add(swapOverlay);
		composition.setSwapHighlight(highlight);
		// Feral Files: import the selected RuneLite profile's Loot Tracker records on request.
		lootImport = new RuneLiteLootImport(client, clientThread, config, activityFence::get);
		activity.setLootImportAction((account, parent) -> lootImport.request(activity, account, parent));
		active = true;
	}

	void gameState(GameState state) {
		if (!active) return;
		if (state != GameState.LOGGED_IN && state != GameState.LOADING) {
			activityFence.incrementAndGet();
			lootImport.invalidate();
		}
		if (wilderness != null) wilderness.gameState(state);
		activitySignals.gameState(state);
		if (state == GameState.HOPPING || state == GameState.CONNECTION_LOST) {
			pvp.endSession();
			pvpSignals.clear();
		} else if (state == GameState.LOGIN_SCREEN || state == GameState.LOGIN_SCREEN_AUTHENTICATOR) {
			pvp.logout();
			pvpSignals.clear();
		}
	}

	void tick() {
		if (!active) return;
		if (bank != null) bank.tick();
		if (wilderness != null) wilderness.tick();
		activitySignals.tick();
		long hash = client.getAccountHash();
		if (client.getGameState() != GameState.LOGGED_IN || hash == -1) return;
		String account = LiveObservation.accountKey(hash);
		pvp.login(account);
		pvp.deathRisk(account, wilderness == null ? null : wilderness.previewRisk(hash));
		pvpSignals.tick(pvp, account);
	}

	void hitsplat(Actor actor, Hitsplat hit) {
		if (active && client.getGameState() == GameState.LOGGED_IN) pvpSignals.hitsplat(pvp, actor, hit);
	}

	void graphic(Actor actor) {
		if (active && client.getGameState() == GameState.LOGGED_IN) pvpSignals.graphic(pvp, actor);
	}

	void death(Actor actor) { if (active) pvpSignals.death(pvp, actor); }

	void xp(Skill skill) { if (active) activitySignals.activityXp(skill); }
	void loot(LootReceived event) { if (active) activitySignals.loot(event); }
	void chat(ChatMessage event) { if (active) activitySignals.chat(event); }
	void menu(MenuOptionClicked event) {
		if (!active) return;
		activitySignals.menu(event);
		if (wilderness != null) wilderness.recorder().onMenuOptionClicked(event.getParam1());
	}
    void resolveItemName(int id, java.util.function.Consumer<String> ready) {
        if (!active || id <= 0) return;
        clientThread.invokeLater(() -> {
            if (!active) return;
            try {
                var definition = items.getItemComposition(id);
                String name = definition == null ? null : definition.getName();
                if (name != null && !name.isBlank() && !"null".equalsIgnoreCase(name))
                    javax.swing.SwingUtilities.invokeLater(() -> { if (active) ready.accept(name); });
            } catch (RuntimeException unavailable) {
                // Cache metadata can be unavailable during a client transition.
            }
        });
    }

	void widgetLoaded(int groupId) { if (active && wilderness != null) wilderness.recorder().onWidgetLoaded(groupId, accountHash()); }
	void scriptPreFired(int scriptId, Object[] args) { if (active && wilderness != null) wilderness.recorder().onScriptPreFired(scriptId, args, accountHash()); }
	void scriptPostFired(int scriptId) { if (active && wilderness != null) wilderness.recorder().onScriptPostFired(scriptId); }
	void container(int containerId) { if (active && wilderness != null) wilderness.recorder().onItemContainerChanged(containerId); }
	private long accountHash() { return client.getGameState() == GameState.LOGGED_IN ? client.getAccountHash() : -1L; }
	void inventory() { if (active) activitySignals.inventoryChanged(); }
	java.util.concurrent.Future<?> finishForShutdown() { return activity.finishForShutdown(); }

	/** Account-scoped Outfitter selection, Feral Friends intent and typography in the active RuneLite profile. */
	private void mountPreferences(R02Composition composition) {
		composition.setFriendsPreferences(new com.feralenterprises.raccoon.playtest.r02.shared.FriendsPreferences(
			key -> config.getConfiguration(FRIENDS_GROUP, key), (key, value) -> config.setConfiguration(FRIENDS_GROUP, key, value)));
		composition.setDropPreferences(new com.feralenterprises.raccoon.playtest.r02.shared.DropPreferences(
			key -> config.getConfiguration("raccoonDropTargets", key), (key, value) -> config.setConfiguration("raccoonDropTargets", key, value)));
		composition.setOutfitPreferences(new com.feralenterprises.raccoon.playtest.r02.shared.OutfitPreferences(
			key -> config.getConfiguration(OUTFIT_GROUP, key), (key, value) -> config.setConfiguration(OUTFIT_GROUP, key, value)));
		new com.feralenterprises.raccoon.playtest.r02.host.TypographyPreferences(key -> {
			String saved = config.getConfiguration(TYPOGRAPHY_GROUP, key);
			return saved != null ? saved : config.getConfiguration(BURROW_APPEARANCE_GROUP, key);
		}, (key, value) -> config.setConfiguration(TYPOGRAPHY_GROUP, key, value)).bind(composition.fixtures());
	}

	@Override public void close() {
		active = false;
		if (lootImport != null) lootImport.invalidate();
		activityFence.incrementAndGet();
		if (wilderness != null) wilderness.close();
		try {
			if (swapOverlay != null) {
				try { overlays.remove(swapOverlay); }
				finally { eventBus.unregister(swapOverlay); }
			}
		} finally {
			try { if (objectives != null) objectives.close(); }
			catch (RuntimeException ignored) { /* objectives retire with the session */ }
		}
		try {
			if (intelligence != null) {
				try { eventBus.unregister(intelligence); }
				finally { intelligence.close(); }
			}
		} finally {
			try {
				board.retract();
				if (bank != null) {
					try { eventBus.unregister(bank); }
					finally { bank.close(); }
				}
			} finally { closeEngines(); }
		}
	}

	private void closeEngines() {
			try { if (planner != null) planner.close(); }
			finally {
				try { pvp.close(); }
				finally { activity.close(); }
			}
	}
}
