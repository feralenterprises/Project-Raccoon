package com.feralenterprises.raccoon.playtest.r02.runelite;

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
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.events.ItemContainerChanged;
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

/**
 * DEV-ONLY R02 native playtest host. Shows the R02 shell with simulated (frozen A/B) data in a real RuneLite sidebar,
 * plus a second tab of playtest controls. In the no-login REVIEW launch it reads exactly one thing from the game
 * client: the GameState, to hide every simulated value while an account may be signed in. In the PLAY launch (the
 * owner signs in through the developer client's own Jagex Accounts panel) it also reads, on the client thread and
 * only while LOGGED_IN, the signed-in account's own levels, experience, worn items, inventory and (when the bank is
 * open) bank, and shows only those as live values ({@link #observe}). Nothing is written, sent or logged by name. It reads item names and images from the game cache
 * (ItemManager / SpriteManager), never account state. It starts only inside a launcher-made isolated profile.
 * Never part of the framework, the foundation build or a Plugin Hub package.
 */
@PluginDescriptor(name = "Raccoon R02 Playtest (dev)", description = "R02 interface: simulated data at the login screen; in the play launch, your signed-in account's own live values",
	developerPlugin = true, enabledByDefault = true)
public class R02PlaytestPlugin extends Plugin {
	@Inject private ClientToolbar clientToolbar;
	@Inject private Client client;
	@Inject private ClientThread clientThread;
	@Inject private ItemManager itemManager;
	@Inject private SpriteManager spriteManager;

	private HostLifecycle host;
	private NavigationButton shellButton;
	private NavigationButton controlsButton;
	private volatile boolean audited;
	/** PLAY mode, client thread only: the bank as last read while open, for the account it was read from. */
	private Map<Integer, Long> bank;
	private Instant bankAt;
	private String bankAccount;

	@Override
	protected void startUp() throws Exception {
		// RuneLite 1.13.8 starts plugins on the EDT (PluginManager.startPlugins -> invokeAndWait).
		HostPanel shellPanel = new HostPanel();
		HostPanel controlsPanel = new HostPanel();
		NativeAssets natives = new NativeAssets(spriteManager, itemManager);
		host = new HostLifecycle(System.getProperties(), new RuneLiteFonts(), natives, getClass().getClassLoader(), shellPanel, controlsPanel);
		host.setNativeArtByName(natives::byName);
		host.start(RuneLite.RUNELITE_DIR.toPath(), () -> com.feralenterprises.raccoon.playtest.r02.host.ClientPhase.ofGameState(client.getGameState().name()));
		shellButton = NavigationButton.builder().tooltip("Raccoon R02 playtest").icon(icon(0xb39a62)).priority(98).panel(shellPanel).build();
		controlsButton = NavigationButton.builder().tooltip("R02 playtest controls").icon(icon(0x6f8f9a)).priority(99).panel(controlsPanel).build();
		clientToolbar.addNavigation(shellButton);
		clientToolbar.addNavigation(controlsButton);
		maybeAudit(client.getGameState());
	}

	@Override
	protected void shutDown() throws Exception {
		Runnable stop = () -> {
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
	public void onGameStateChanged(GameStateChanged e) {
		HostLifecycle h = host;
		if (h != null) h.gameState(e.getGameState().name());
		maybeAudit(e.getGameState());
		if (e.getGameState() == GameState.LOGGED_IN) clientThread.invokeLater(this::readLive);
		// Signed out or back at the login screen: forget the bank reading (it belongs to the previous session).
		if (e.getGameState() == GameState.LOGIN_SCREEN) { bank = null; bankAt = null; bankAccount = null; }
	}

	/** PLAY mode: a skill changed (client thread). */
	@Subscribe
	public void onStatChanged(StatChanged e) { readLive(); }

	/** PLAY mode: inventory, worn items or the open bank changed (client thread). */
	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged e) {
		int id = e.getContainerId();
		if (id != InventoryID.INV && id != InventoryID.WORN && id != InventoryID.BANK) return;
		HostLifecycle h = host;
		if (h == null || !h.play()) return;
		if (id == InventoryID.BANK) {
			bank = items(e.getItemContainer());
			bankAt = Instant.now();
			bankAccount = LiveObservation.accountKey(client.getAccountHash());
		}
		readLive();
	}

	/** Client thread: one live reading, forwarded to the EDT. Only in the PLAY launch and only while LOGGED_IN. */
	private void readLive() {
		HostLifecycle h = host;
		if (h == null || !h.play() || client.getGameState() != GameState.LOGGED_IN) return;
		LiveObservation o = observe(client, bank, bankAt, bankAccount, Instant.now());
		if (o != null) h.live(o);
	}

	/**
	 * Reads the signed-in account from the client (client thread), or null while the account is not identifiable yet.
	 * Levels and experience for every skill, worn items and inventory as observed now; the bank only if it was read
	 * for this same account.
	 */
	static LiveObservation observe(Client client, Map<Integer, Long> bank, Instant bankAt, String bankAccount, Instant now) {
		long hash = client.getAccountHash();
		if (hash == -1) return null;
		String key = LiveObservation.accountKey(hash);
		Player p = client.getLocalPlayer();
		LiveObservation.Builder b = LiveObservation.builder(key, now).displayName(p == null ? null : p.getName());
		for (Skill s : Skill.values()) b.skill(s.name(), client.getRealSkillLevel(s), client.getSkillExperience(s));
		ItemContainer worn = client.getItemContainer(InventoryID.WORN), inv = client.getItemContainer(InventoryID.INV);
		if (worn != null) b.equipment(items(worn));
		if (inv != null) b.inventory(items(inv));
		if (bank != null && key.equals(bankAccount)) b.bank(bank, bankAt);
		return b.build();
	}

	private static Map<Integer, Long> items(ItemContainer c) {
		Map<Integer, Long> out = new LinkedHashMap<>();
		if (c == null) return out;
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
}
