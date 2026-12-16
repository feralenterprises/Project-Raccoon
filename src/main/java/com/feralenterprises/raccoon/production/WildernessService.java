package com.feralenterprises.raccoon.production;

import com.feralenterprises.raccoon.playtest.r02.host.BankCapture;
import com.feralenterprises.raccoon.playtest.r02.shared.WildernessSettings;
import gg.feral.burrow.core.AccountModePreference;
import gg.feral.burrow.core.WildernessBestInBankPolicy;
import gg.feral.burrow.core.WildernessDeathRisk;
import gg.feral.burrow.deathkeep.DeathKeepCapture;
import java.util.HashMap;
import java.util.Objects;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.game.ItemManager;
import net.runelite.client.util.Filepath;

/**
 * Wilderness Best in Bank, ported from Project Burrow (TPT-WILD-NATIVE-S3): off by default; on, Wilderness bosses get
 * Best in Bank with death outcomes judged only from this account's own Items Kept on Death captures, the per-item GP
 * limit (Main) and the number of high-value items the kit may use. Logout, hop or another account turns it off again.
 */
final class WildernessService extends WildernessSettings {
	static final String GROUP = "raccoon-r02-wilderness", BURROW_GROUP = "trashpanda-appearance";
	static final String ENABLED = "wildernessBestInBank", ITEM_BUDGET = "wildernessItemBudget", KEEP = "wildernessKeepCount";
	private static final String ESCAPE_SWITCHES = "wildernessEscapeSwitches";
	private static final int DEFAULT_BUDGET = 100_000, DEFAULT_KEEP = 3;

	private final Client client;
	private final ClientThread clientThread;
	private final ConfigManager config;
	private final ItemManager items;
	private final Supplier<BankCapture.Accepted> bank;
	private final Runnable replan;
	private final DeathKeepRecorder recorder;
	private final ExecutorService loader = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "tpt-wilderness-risk");
		t.setDaemon(true);
		return t;
	});
	private final AtomicLong generation = new AtomicLong();
	private volatile String status = "";
	private volatile boolean closed;
	private String accountKey;
	private String captureAccountKey;
	private WildernessDeathRisk capturedRisk;
	private BankCapture.Accepted pricedBank;

	WildernessService(Client client, ClientThread clientThread, ConfigManager config, ItemManager items, Filepath captures,
			Supplier<BankCapture.Accepted> bank, Runnable replan) {
		this.client = client;
		this.clientThread = clientThread;
		this.config = config;
		this.items = items;
		this.bank = bank;
		this.replan = replan;
		this.recorder = new DeathKeepRecorder(client, new DeathKeepFiles(captures));
		recorder.setOnCompleteWritten(() -> { if (!closed) clientThread.invoke(this::refresh); });
		WildernessBestInBankPolicy.disable();
		status = enabled() ? "Waiting for verified login" : "Off";
	}

	DeathKeepRecorder recorder() { return recorder; }

	@Override public boolean available() { return !closed; }
	@Override public boolean enabled() { return Boolean.parseBoolean(read(ENABLED)); }
	@Override public boolean escapeSwitches() { return Boolean.parseBoolean(config.getConfiguration(GROUP, ESCAPE_SWITCHES)); }
	@Override public void setEscapeSwitches(boolean on) { write(ESCAPE_SWITCHES, Boolean.toString(on)); }
	@Override public int itemBudget() { return Math.max(0, number(ITEM_BUDGET, DEFAULT_BUDGET)); }
	@Override public int protectedSlots() { return Math.max(0, Math.min(11, number(KEEP, DEFAULT_KEEP))); }
	@Override public String status() { return status; }

	@Override public void setEnabled(boolean on) { write(ENABLED, Boolean.toString(on)); }
	@Override public void setItemBudget(int gp) { write(ITEM_BUDGET, Integer.toString(Math.max(0, gp))); }
	@Override public void setProtectedSlots(int slots) { write(KEEP, Integer.toString(Math.max(0, Math.min(11, slots)))); }

	private String read(String key) {
		String saved = config.getConfiguration(GROUP, key);
		return saved != null ? saved : config.getConfiguration(BURROW_GROUP, key);
	}

	private int number(String key, int fallback) {
		try { String v = read(key); return v == null ? fallback : Integer.parseInt(v.trim()); }
		catch (RuntimeException unreadable) { return fallback; }
	}

	private void write(String key, String value) {
		config.setConfiguration(GROUP, key, value);
		clientThread.invoke(this::refresh);
	}

	/** Client thread. Off unless opted in, signed in and this account has COMPLETE captures. Files load off-thread. */
	void refresh() {
		if (closed) return;
		long gen = generation.incrementAndGet();
		long hash = client.getGameState() == GameState.LOGGED_IN ? client.getAccountHash() : -1L;
		String key = DeathKeepFiles.accountKey(hash);
		if (key == null) {
			captureAccountKey = null;
			capturedRisk = null;
			setPolicy(null, null);
			publish(!enabled() ? "Off" : "Waiting for verified login");
			return;
		}
		if (!key.equals(captureAccountKey)) capturedRisk = null;
		captureAccountKey = key;
		if (!enabled()) setPolicy(null, null);
		publish(enabled() ? "Checking saved Items Kept on Death captures…" : "Off");
		try {
			loader.execute(() -> {
				WildernessDeathRisk risk = WildernessDeathRisk.fromObservations(recorder.store().loadObservations(key));
				clientThread.invoke(() -> {
					if (closed || gen != generation.get() || !key.equals(currentKey())) return;
					capturedRisk = risk;
					if (!enabled()) return;
					// Owner decision 2026-12-13: no reading needed; standard death rules until one exists.
					setPolicy(priced(risk == null ? WildernessDeathRisk.standardRules() : risk), key);
					publish(risk == null ? "On · standard death rules" : "On · using your Items Kept on Death readings");
				});
			});
		} catch (java.util.concurrent.RejectedExecutionException stopped) { /* closed */ }
	}

	static String captureStatus(DeathKeepCapture.State state) {
		if (state == null) return "Open Items Kept on Death (Worn Equipment tab) once so TPT can see what you would keep";
		switch (state) {
			case PENDING: return "Keep the Items Kept on Death window open";
			case COMPLETE: return "Saving your Items Kept on Death capture…";
			case PARTIAL: case UNKNOWN: return "Items Kept on Death capture incomplete; reopen it";
			case STALE: case NO_RESPONSE: return "Reopen Items Kept on Death";
			default: return "Retry the Items Kept on Death capture";
		}
	}

	WildernessDeathRisk previewRisk(long accountHash) {
		return Objects.equals(captureAccountKey, DeathKeepFiles.accountKey(accountHash)) ? capturedRisk : null;
	}

	private String currentKey() {
		return DeathKeepFiles.accountKey(client.getGameState() == GameState.LOGGED_IN ? client.getAccountHash() : -1L);
	}

	private AccountModePreference.Mode mode() {
		try { return client.getVarbitValue(VarbitID.IRONMAN) > 0 ? AccountModePreference.Mode.IRONMAN : AccountModePreference.Mode.MAIN; }
		catch (RuntimeException unavailable) { return AccountModePreference.Mode.MAIN; }
	}

	/** Client thread. Kit limits plus a Grand Exchange price snapshot of the accepted bank; unpriced items count as over budget. */
	private WildernessDeathRisk priced(WildernessDeathRisk risk) {
		WildernessDeathRisk kit = risk.withKit(itemBudget(), protectedSlots()).withAccountMode(mode());
		BankCapture.Accepted accepted = bank.get();
		pricedBank = accepted;
		if (accepted == null) return kit;
		Map<Integer, Long> prices = new HashMap<>();
		// A carried pouch can contain rune types that have no loose stack in the accepted bank.
		java.util.Set<Integer> priceIds = new java.util.HashSet<>(accepted.items.keySet());
		for (var family : gg.feral.burrow.inventory.SupplyCatalog.families())
			if (family.role()==gg.feral.burrow.inventory.SupplyCatalog.Role.RUNES)
				for (var rune : family.items()) priceIds.add(rune.id());
		for (int id : priceIds) {
			try { long p = items.getItemPrice(id); if (p > 0) prices.put(id, p); }
			catch (RuntimeException unpriced) { /* unknown price: treated as over budget, never as free */ }
		}
		return kit.withPrices(prices);
	}

	/** Client thread, every tick: a new bank capture gets new prices while the policy is on. */
	void tick() {
		if (closed) return;
		long hash = client.getGameState() == GameState.LOGGED_IN ? client.getAccountHash() : -1L;
		recorder.onGameTick(hash);
		WildernessDeathRisk current = WildernessBestInBankPolicy.risk();
		if (current == null) return;
		String key = currentKey();
		if (key == null || !key.equals(accountKey)) { setPolicy(null, null); refresh(); return; }
		BankCapture.Accepted accepted = bank.get();
		if (accepted == null || accepted == pricedBank) return;
		WildernessDeathRisk updated = priced(current);
		if (!current.samePricing(updated)) setPolicy(updated, key);
	}

	void gameState(GameState state) {
		recorder.onGameStateChanged(state);
		if (state == GameState.LOGGED_IN) clientThread.invokeLater(this::refresh);
		else if (state != GameState.LOADING) { captureAccountKey = null; capturedRisk = null; setPolicy(null, null); if (!closed) publish(enabled() ? "Waiting for verified login" : "Off"); }
	}

	/** Client thread. Re-plans only when the policy actually changed. */
	private void setPolicy(WildernessDeathRisk risk, String key) {
		WildernessDeathRisk before = WildernessBestInBankPolicy.risk();
		if (risk == null) {
			accountKey = null;
			pricedBank = null;
			WildernessBestInBankPolicy.disable();
		} else {
			accountKey = key;
			WildernessBestInBankPolicy.enable(risk, escapeSwitches());
		}
		if (before != risk) SwingUtilities.invokeLater(replan);
	}

	private void publish(String next) {
		status = next;
		SwingUtilities.invokeLater(this::changed);
	}

	void close() {
		closed = true;
		generation.incrementAndGet();
		WildernessBestInBankPolicy.disable();
		recorder.shutDown();
		loader.shutdownNow();
	}
}
