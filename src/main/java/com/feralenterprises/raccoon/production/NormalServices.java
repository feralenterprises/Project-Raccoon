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

	NormalServices(RaccoonPlugin plugin, Client client, ItemManager items, EventBus eventBus, HiscoreClient hiscores,
			ClientThread clientThread, ConfigManager config, PluginManager plugins, OverlayManager overlays, LiveAccountReader reader) {
		this.plugin = plugin;
		this.clientThread = clientThread;
		this.config = config;
		this.plugins = plugins;
		this.overlays = overlays;
		this.reader = reader;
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

		planner = BurrowCombatAdvisor.usingFiles(NO_RECEIPT, new BurrowCombatAdvisor.LoadoutFiles() {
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
		active = true;
	}

	void gameState(GameState state) {
		if (!active) return;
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
		activitySignals.tick();
		long hash = client.getAccountHash();
		if (client.getGameState() != GameState.LOGGED_IN || hash == -1) return;
		pvpSignals.tick(pvp, LiveObservation.accountKey(hash));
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
	void menu(MenuOptionClicked event) { if (active) activitySignals.menu(event); }
	void inventory() { if (active) activitySignals.inventoryChanged(); }
	java.util.concurrent.Future<?> finishForShutdown() { return activity.finishForShutdown(); }

	@Override public void close() {
		active = false;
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
