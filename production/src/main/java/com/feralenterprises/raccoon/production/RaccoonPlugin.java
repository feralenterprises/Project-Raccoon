package com.feralenterprises.raccoon.production;

import com.feralenterprises.raccoon.playtest.r02.runelite.NativeAssets;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.StatChanged;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SpriteManager;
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
	@Inject private ClientThread clientThread;
	@Inject private ItemManager items;
	@Inject private SpriteManager sprites;

	private volatile LiveAccountReader reader;
	private NavigationButton navigation;
	private BundledSidebar sidebar;
	private ExecutorService catalogWorker;

	@Override protected void startUp() {
		RaccoonPanel panel = new RaccoonPanel();
		NativeAssets assets = new NativeAssets(sprites, items);
		BundledSidebar session = new BundledSidebar();
		LiveAccountReader account = new LiveAccountReader(client, items, session.dispatch);
		sidebar = session;
		reader = account;
		navigation = NavigationButton.builder()
			.tooltip("Trash Panda Tracker").icon(toolbarIcon()).panel(panel).build();
		toolbar.addNavigation(navigation);
		catalogWorker = Executors.newSingleThreadExecutor(runnable -> {
			Thread worker = new Thread(runnable, "tpt-catalog-load");
			worker.setDaemon(true);
			return worker;
		});
		catalogWorker.execute(() -> {
			try {
				BundledSidebar.Catalogs catalogs = BundledSidebar.Catalogs.load();
				Filepath directory = getPluginDirectory().joinSegment("accounts");
				SwingUtilities.invokeLater(() -> {
					if (sidebar == session) session.mount(catalogs, directory, assets, panel);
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
		BundledSidebar session = sidebar;
		sidebar = null;
		if (catalogWorker != null) catalogWorker.shutdownNow();
		catalogWorker = null;
		if (session != null) session.close();
		if (navigation != null) toolbar.removeNavigation(navigation);
		navigation = null;
	}

	@Subscribe public void onGameStateChanged(GameStateChanged event) {
		LiveAccountReader account = reader;
		if (account != null) account.gameState(event.getGameState());
	}

	@Subscribe public void onGameTick(GameTick event) {
		LiveAccountReader account = reader;
		if (account != null) account.gameTick();
	}

	@Subscribe public void onStatChanged(StatChanged event) {
		LiveAccountReader account = reader;
		if (account != null) account.changed();
	}

	@Subscribe public void onItemContainerChanged(ItemContainerChanged event) {
		LiveAccountReader account = reader;
		if (account != null) account.containerChanged(event);
	}

	private static BufferedImage toolbarIcon() {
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
