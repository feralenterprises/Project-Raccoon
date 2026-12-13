package com.feralenterprises.raccoon.production;

import com.feralenterprises.raccoon.playtest.r02.runelite.NativeAssets;
import com.feralenterprises.raccoon.playtest.r02.runelite.R02BankTabSettings;
import com.google.inject.Provides;
import com.google.gson.Gson;
import gg.feral.burrow.gearlab.TptOptimizerBridge;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.PluginInstantiationException;
import net.runelite.client.ui.overlay.OverlayManager;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.Skill;
import net.runelite.api.events.ActorDeath;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GraphicChanged;
import net.runelite.api.events.HitsplatApplied;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.StatChanged;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.ClientShutdown;
import net.runelite.client.plugins.loottracker.LootReceived;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.hiscore.HiscoreClient;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.util.Filepath;

@PluginDescriptor(
	name = "Trash Panda Tracker",
	internalName = "trash-panda-tracker",
	description = "An Old School RuneScape account and progression companion",
	tags = {"account", "progression", "bank"}
)
public final class RaccoonPlugin extends Plugin {
	@Inject private ClientToolbar toolbar;
	@Inject private Client client;
	@Inject private Gson gson;
	@Inject private ClientThread clientThread;
	@Inject private ItemManager items;
	@Inject private SpriteManager sprites;
	@Inject private SkillIconManager skillIcons;
	@Inject private EventBus events;
	@Inject private HiscoreClient hiscores;
	@Inject private ConfigManager config;
	@Inject private PluginManager plugins;
	@Inject private OverlayManager overlays;

	private volatile LiveAccountReader reader;
	private volatile NormalServices services;
	private NavigationButton navigation;
	private BundledSidebar sidebar;
	private ExecutorService catalogWorker;
	private SidebarWidthProfile sidebarPreferences;
	private ExecutorService lookDecoder;

	@Override protected void startUp() {
		TptOptimizerBridge.useGson(gson);
		RaccoonPanel panel = new RaccoonPanel();
		NativeAssets assets = new NativeAssets(sprites, items);
		BundledSidebar session = new BundledSidebar();
		LiveAccountReader account = new LiveAccountReader(client, items, session.dispatch);
		NormalServices integrations = new NormalServices(this, client, items, events, hiscores, clientThread, config, plugins, overlays, account);
		sidebar = session;
		services = integrations;
		reader = account;
		SidebarWidthProfile preferences = new SidebarWidthProfile(config, events);
		sidebarPreferences = preferences;
		preferences.start();
		navigation = NavigationButton.builder()
			.tooltip("Trash Panda Tracker").icon(toolbarIcon()).panel(panel).build();
		toolbar.addNavigation(navigation);
		catalogWorker = Executors.newSingleThreadExecutor(runnable -> {
			Thread worker = new Thread(runnable, "tpt-catalog-load");
			worker.setDaemon(true);
			return worker;
		});
		ExecutorService decoder = Executors.newSingleThreadExecutor(runnable -> {
			Thread worker = new Thread(runnable, "tpt-art-decode");
			worker.setDaemon(true);
			return worker;
		});
		lookDecoder = decoder;
		catalogWorker.execute(() -> {
			try {
				BundledSidebar.Catalogs catalogs = BundledSidebar.Catalogs.load();
				com.feralenterprises.raccoon.ui.r02.R02Look look = loadLook(decoder, assets, panel);
				Filepath directory = getPluginDirectory().joinSegment("accounts");
				SwingUtilities.invokeLater(() -> {
					if (sidebar != session) return;
					try {
						session.mount(catalogs, directory, assets, panel, integrations, this::skillImage, look);
						if (sidebarPreferences == preferences && session.shell() != null) preferences.mount(session.shell());
					}
					catch (RuntimeException failure) {
						session.close();
						panel.showStatus("Trash Panda Tracker could not start its live services.");
					}
				});
			} catch (IOException | RuntimeException e) {
				SwingUtilities.invokeLater(() -> {
					if (sidebar == session) panel.showStatus("Trash Panda Tracker could not load its catalogs.");
				});
			}
		});
		clientThread.invokeLater(() -> {
			if (reader == account) account.gameState(client.getGameState());
		});
	}

	@Override protected void shutDown() {
		reader = null;
		services = null;
		BundledSidebar session = sidebar;
		sidebar = null;
		if (catalogWorker != null) catalogWorker.shutdownNow();
		catalogWorker = null;
		if (lookDecoder != null) lookDecoder.shutdownNow();
		lookDecoder = null;
		if (session != null) session.close();
		if (sidebarPreferences != null) sidebarPreferences.stop();
		sidebarPreferences = null;
		if (navigation != null) toolbar.removeNavigation(navigation);
		navigation = null;
	}

	@Subscribe public void onGameStateChanged(GameStateChanged event) {
		LiveAccountReader account = reader;
		if (account != null) account.gameState(event.getGameState());
		NormalServices runtime = services;
		if (runtime != null) runtime.gameState(event.getGameState());
	}

	@Subscribe public void onGameTick(GameTick event) {
		LiveAccountReader account = reader;
		if (account != null) account.gameTick();
		NormalServices runtime = services;
		if (runtime != null) runtime.tick();
	}

	@Subscribe public void onStatChanged(StatChanged event) {
		LiveAccountReader account = reader;
		if (account != null) account.changed();
		NormalServices runtime = services;
		if (runtime != null) runtime.xp(event.getSkill());
	}

	@Subscribe public void onItemContainerChanged(ItemContainerChanged event) {
		LiveAccountReader account = reader;
		if (account != null) account.containerChanged(event);
		NormalServices runtime = services;
		if (runtime != null && event.getContainerId() == InventoryID.INV) runtime.inventory();
		if (runtime != null) runtime.container(event.getContainerId());
	}

	@Subscribe public void onHitsplatApplied(HitsplatApplied event) {
		NormalServices runtime = services;
		if (runtime != null) runtime.hitsplat(event.getActor(), event.getHitsplat());
	}

	@Subscribe public void onGraphicChanged(GraphicChanged event) {
		NormalServices runtime = services;
		if (runtime != null) runtime.graphic(event.getActor());
	}

	@Subscribe public void onActorDeath(ActorDeath event) {
		NormalServices runtime = services;
		if (runtime != null) runtime.death(event.getActor());
	}

	@Subscribe public void onClientShutdown(ClientShutdown event) {
		NormalServices runtime = services;
		if (runtime != null) event.waitFor(runtime.finishForShutdown());
	}

	@Subscribe public void onLootReceived(LootReceived event) {
		NormalServices runtime = services;
		if (runtime != null) runtime.loot(event);
	}

	@Subscribe public void onChatMessage(ChatMessage event) {
		NormalServices runtime = services;
		if (runtime != null) runtime.chat(event);
	}

	@Subscribe public void onWidgetLoaded(net.runelite.api.events.WidgetLoaded event) {
		NormalServices runtime = services;
		if (runtime != null) runtime.widgetLoaded(event.getGroupId());
	}

	@Subscribe public void onScriptPreFired(net.runelite.api.events.ScriptPreFired event) {
		NormalServices runtime = services;
		if (runtime == null || event.getScriptId() != gg.feral.burrow.deathkeep.DeathKeepDecoder.SCRIPT_INIT) return;
		Object[] args;
		try { args = event.getScriptEvent() == null ? null : event.getScriptEvent().getArguments(); }
		catch (RuntimeException unavailable) { args = null; }
		runtime.scriptPreFired(event.getScriptId(), args);
	}

	@Subscribe public void onScriptPostFired(net.runelite.api.events.ScriptPostFired event) {
		NormalServices runtime = services;
		if (runtime != null) runtime.scriptPostFired(event.getScriptId());
	}

	@Subscribe public void onMenuOptionClicked(MenuOptionClicked event) {
		NormalServices runtime = services;
		if (runtime != null) runtime.menu(event);
	}

	@Provides R02BankTabSettings bankTabSettings(ConfigManager manager) {
		return manager.getConfig(R02BankTabSettings.class);
	}

	void disableFromBankConsent() {
		SwingUtilities.invokeLater(() -> {
			plugins.setPluginEnabled(this, false);
			try { plugins.stopPlugin(this); }
			catch (PluginInstantiationException failure) {
				throw new IllegalStateException("Could not disable Trash Panda Tracker", failure);
			}
		});
	}

	/** The approved look, or null (prototype painting) if its bundled resources cannot be read. */
	private com.feralenterprises.raccoon.ui.r02.R02Look loadLook(ExecutorService decoder, NativeAssets assets, RaccoonPanel panel) {
		Runnable repaint = () -> SwingUtilities.invokeLater(panel::repaint);
		try {
			return BundledLook.load(decoder, name -> {
				if (name != null && name.startsWith("skill-")) return skillImage(name.substring(6));
				return assets.byName(name, repaint);
			});
		} catch (IOException | RuntimeException failure) {
			return null;
		}
	}

	private BufferedImage skillImage(String skill) {
		if (skill == null) return null;
		for (Skill entry : Skill.values()) {
			if (entry.name().equalsIgnoreCase(skill) || entry.getName().equalsIgnoreCase(skill))
				return skillIcons.getSkillImage(entry);
		}
		return null;
	}

	/** Owner-selected masked raccoon at native RuneLite toolbar size (16x16); the drawn mark is the fallback. */
	private static BufferedImage toolbarIcon() {
		try (java.io.InputStream in = RaccoonPlugin.class.getResourceAsStream("tpt-toolbar.png")) {
			if (in != null) {
				BufferedImage packaged = javax.imageio.ImageIO.read(in);
				if (packaged != null && packaged.getWidth() == 16 && packaged.getHeight() == 16) return packaged;
			}
		} catch (IOException ignored) { /* keep the drawn toolbar mark */ }
		BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = image.createGraphics();
		try {
			graphics.setColor(new Color(0xd3a467));
			graphics.fillRect(3, 3, 2, 11);
			graphics.drawRect(4, 3, 6, 5);
			graphics.drawLine(6, 8, 12, 14);
		} finally {
			graphics.dispose();
		}
		return image;
	}
}
