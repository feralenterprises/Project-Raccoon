package com.feralenterprises.raccoon.playtest.r02.runelite;

import com.feralenterprises.raccoon.playtest.r02.host.BankCapture;
import com.feralenterprises.raccoon.playtest.r02.host.BankControls;
import com.feralenterprises.raccoon.playtest.r02.shared.BankPlacement;
import com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation;
import com.feralenterprises.raccoon.playtest.r02.shared.BankShelf;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.ui.overlay.OverlayManager;

/** Existing native bank controls and consent workflow for one normal client installation. */
public final class NativeBankSession implements BankPlacement, AutoCloseable {
	private static final int BANKMAIN_INIT = 274, BANKMAIN_FINISHBUILDING = 505, BANKMAIN_SEARCH_REFRESH = 283;
	private final ConfigManager config;
	private final ClientThread clientThread;
	private final OverlayManager overlays;
	private final R02BankNative bank;
	private final R02SavedBankTabs tabs;
	private final BankControls controls;
	private final R02BankIcons icons;
	private volatile BankPlacement.Status effective;
	private volatile boolean closed;

	public NativeBankSession(Client client, ClientThread clientThread, ConfigManager config, PluginManager plugins,
			OverlayManager overlays, BankPreparation.Board board, Function<Map<Integer, Long>, BankShelf> supplies,
			Runnable disable, LongSupplier ticks, Supplier<BankCapture.Accepted> accepted, Runnable beginCapture,
			Consumer<String> record) {
		this.clientThread = clientThread;
		this.config = config;
		this.overlays = overlays;
		bank = new R02BankNative(client, plugins, record);
		tabs = new R02SavedBankTabs(bank, board, supplies, this::ask, disable, record, ticks, accepted, beginCapture);
		bank.savedTabs(tabs);
		controls = new BankControls(board, bank, record, supplies);
		icons = new R02BankIcons(client, bank);
	}

	public void start() {
		overlays.add(icons);
		clientThread.invokeLater(() -> { if (!closed) tabs.prepare(); });
	}

	public void tick() { refresh(true); }

	private void refresh(boolean redraw) {
		if (closed) return;
		tabs.refresh(redraw);
		controls.refresh();
		effective = bank.effectivePlacement();
	}

	@Subscribe(priority = 1)
	public void onScriptPreFired(ScriptPreFired event) {
		if (!closed && event.getScriptId() == BANKMAIN_INIT) tabs.beforeBankInit();
	}

	@Subscribe(priority = -1)
	public void onScriptPostFired(ScriptPostFired event) {
		int id = event.getScriptId();
		if (id == BANKMAIN_FINISHBUILDING || id == BANKMAIN_SEARCH_REFRESH) refresh(false);
	}

	@Subscribe public void onConfigChanged(ConfigChanged event) {
		if (!closed) tabs.configChanged(event);
	}

	@Subscribe public void onProfileChanged(ProfileChanged event) {
		effective = null;
		if (!closed) tabs.profileChanged();
	}

	@Subscribe public void onGameStateChanged(GameStateChanged event) {
		if (!closed && (event.getGameState() == GameState.LOGIN_SCREEN
			|| event.getGameState() == GameState.LOGIN_SCREEN_AUTHENTICATOR)) {
			bank.loggedOut();
			controls.loggedOut();
		}
	}

	private void ask(List<String> existing, Consumer<R02SavedBankTabs.Choice> answer) {
		SwingUtilities.invokeLater(() -> {
			if (closed) return;
			Object[] choices = {"Keep my tabs", "Replace all my tabs", "Turn plugin off"};
			int choice = JOptionPane.showOptionDialog(null,
				"Add Pre-Pot and Best in Bank to the RuneLite bank rail.\n"
					+ "Keep your " + existing.size() + " tabs, or replace them and keep a backup.",
				"Trash Panda Tracker Bank Tags", JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE,
				null, choices, choices[0]);
			clientThread.invokeLater(() -> {
				if (!closed) answer.accept(choice < 0 ? null : R02SavedBankTabs.Choice.values()[choice]);
			});
		});
	}

	@Override public Preference preference() {
		synchronized (config) {
			if (config.getProfile() == null) return null;
			String value = config.getConfiguration(R02SavedBankTabs.GROUP, R02SavedBankTabs.PLACEMENT);
			return Preference.HEADER.name().equals(value) ? Preference.HEADER : Preference.AUTO;
		}
	}

	@Override public boolean setPreference(Preference preference) {
		synchronized (config) {
			if (config.getProfile() == null) return false;
			config.setConfiguration(R02SavedBankTabs.GROUP, R02SavedBankTabs.PLACEMENT, preference.name());
			return true;
		}
	}

	@Override public Status effective() { return effective; }

	@Override public void close() {
		if (closed) return;
		closed = true;
		effective = null;
		overlays.remove(icons);
		clientThread.invokeLater(() -> {
			try { controls.stop(); }
			finally { try { tabs.stop(); } finally { bank.removeButtons(); } }
		});
	}
}
