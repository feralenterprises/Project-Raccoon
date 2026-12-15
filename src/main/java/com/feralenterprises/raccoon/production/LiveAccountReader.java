package com.feralenterprises.raccoon.production;

import com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem;
import com.feralenterprises.raccoon.playtest.r02.host.BankCapture;
import com.feralenterprises.raccoon.playtest.r02.host.LiveDispatch;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.runelite.AccountReads;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.ItemComposition;
import net.runelite.api.events.ItemContainerChanged;
import gg.feral.burrow.core.RunePouchEvidence;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.game.ItemManager;

/** Client-thread account readings. Bank data requires the existing multi-tick witness. */
final class LiveAccountReader {
	private final Client client;
	private final ItemManager items;
	private final LiveDispatch dispatch;
	private final BankCapture bank = new BankCapture();
	private long account = -1;
	private long tick;
	private boolean open;
	private boolean dirty = true;
	private Map<Integer, Long> worn;
	private Map<Integer, Long> inventory;
	private Map<Integer, ObservedItem> bankItems = Map.of();
	private LiveObservation last;

	LiveAccountReader(Client client, ItemManager items, LiveDispatch dispatch) {
		this.client = client;
		this.items = items;
		this.dispatch = dispatch;
	}

	void gameState(GameState state) {
		dispatch.gameState(state.name());
		if (state != GameState.LOGGED_IN) reset(-1);
		else read();
	}

	long currentTick() { return tick; }
	BankCapture.Accepted acceptedBank() { return bank.accepted(); }
	void beginBankCapture() { bank.closed(); }

	void changed() { dirty = true; }

	void containerChanged(ItemContainerChanged event) {
		long identity = currentIdentity();
		if (identity == -1) return;
		bind(identity);
		int id = event.getContainerId();
		if (id == InventoryID.WORN) worn = AccountReads.read(event.getItemContainer());
		else if (id == InventoryID.INV) inventory = AccountReads.read(event.getItemContainer());
		else if (id == InventoryID.BANK) bank.closed();
		else return;
		dirty = true;
	}

	void gameTick() {
		tick++;
		read();
	}

	private static final int[] POUCH_TYPE = {VarbitID.RUNE_POUCH_TYPE_1,VarbitID.RUNE_POUCH_TYPE_2,
		VarbitID.RUNE_POUCH_TYPE_3,VarbitID.RUNE_POUCH_TYPE_4};
	private static final int[] POUCH_COUNT = {VarbitID.RUNE_POUCH_QUANTITY_1,VarbitID.RUNE_POUCH_QUANTITY_2,
		VarbitID.RUNE_POUCH_QUANTITY_3,VarbitID.RUNE_POUCH_QUANTITY_4};

	private RunePouchEvidence pouch() {
		try {
			return RunePouchEvidence.read(inventory, i -> client.getVarbitValue(POUCH_TYPE[i]),
				i -> client.getVarbitValue(POUCH_COUNT[i]), type -> client.getEnum(net.runelite.api.EnumID.RUNEPOUCH_RUNE).getIntValue(type));
		} catch (RuntimeException unavailable) {
			return RunePouchEvidence.UNKNOWN;
		}
	}

	private void read() {
		long identity = currentIdentity();
		if (identity == -1) {
			if (account != -1) {
				reset(-1);
				dispatch.accountUnavailable();
			}
			return;
		}
		bind(identity);
		catchUpContainers();
		boolean bankOpen = AccountReads.bankOpen(client);
		if (open != bankOpen) {
			if (!bankOpen) bank.closed();
			open = bankOpen;
			dirty = true;
		}
		Instant now = Instant.now();
		if (open && bank.awaitingWitness()) {
			BankCapture.Accepted before = bank.accepted();
			bank.offer(AccountReads.rawBank(client, items), tick, now);
			BankCapture.Accepted accepted = bank.accepted();
			if (accepted != null && accepted != before) {
				Map<Integer, ObservedItem> descriptions = new HashMap<>();
				for (int id : accepted.items.keySet()) {
					ObservedItem item = describe(id);
					if (item != null) descriptions.put(id, item);
				}
				bankItems = Map.copyOf(descriptions);
				dirty = true;
			}
		}
		BankCapture.Accepted accepted = bank.accepted();
		boolean current = open && accepted != null && !bank.awaitingWitness();
		RunePouchEvidence pouch = pouch();
		if (last != null && !dirty && last.bankCurrent() == current && last.runePouch().equals(pouch)
			&& (last.equipment() != null || AccountReads.read(client.getItemContainer(InventoryID.WORN)) == null)
			&& (last.inventory() != null || AccountReads.read(client.getItemContainer(InventoryID.INV)) == null)) return;
		String key = LiveObservation.accountKey(account);
		last = AccountReads.observe(client, accepted == null ? null : accepted.items, accepted == null ? null : accepted.at,
			accepted == null ? null : LiveObservation.accountKey(accepted.account), worn, inventory, key, this::describe,
			bankItems, false, false, now);
		if (last == null || currentIdentity() != identity || !key.equals(last.accountKey())) {
			reset(-1);
			dispatch.accountUnavailable();
			return;
		}
		dirty = false;
		last = last.toBuilder(now).bankCurrent(current).runePouch(pouch).build();
		dispatch.live(last);
	}

	private volatile Object binding;
	private volatile String boundKey;

	java.util.function.BooleanSupplier binding(String key) {
		Object expected = binding;
		return () -> expected != null && expected == binding && key.equals(boundKey);
	}

	boolean matches(String key) {
		return account != -1 && account == currentIdentity() && key.equals(boundKey);
	}

	boolean resync(String key) {
		if (!matches(key)) return false;
		// Re-read both containers on the same client tick. Keep the normal bank witness policy.
		worn = null;
		inventory = null;
		dirty = true;
		read();
		return last != null && matches(key);
	}

	private long currentIdentity() {
		return client.getGameState() == GameState.LOGGED_IN && AccountReads.persistentWorld(client)
			? client.getAccountHash() : -1;
	}

	/**
	 * Containers sent while the client was still logging in arrive before the account is bound and are ignored; read
	 * them directly once bound. Wearing nothing leaves no worn container: after a short settle the player's own
	 * appearance (no equipment shown) is read as an empty, observed set, as the playtest host does.
	 */
	private void catchUpContainers() {
		try {
			if (worn == null) {
				Map<Integer, Long> now = AccountReads.read(client.getItemContainer(InventoryID.WORN));
				if (now == null && tick - boundTick >= WORN_SETTLE_TICKS && R02SwapOverlay.appearanceShowsNothingWorn(client)) now = Map.of();
				if (now != null) { worn = now; dirty = true; }
			}
			if (inventory == null) {
				Map<Integer, Long> now = AccountReads.read(client.getItemContainer(InventoryID.INV));
				if (now != null) { inventory = now; dirty = true; }
			}
		} catch (RuntimeException unavailable) { /* not readable yet; try next tick */ }
	}

	private static final int WORN_SETTLE_TICKS = 5;
	private long boundTick;

	private void bind(long identity) {
		if (account == identity) return;
		if (account != -1) dispatch.accountUnavailable();
		reset(identity);
	}

	private void reset(long identity) {
		binding = null;
		account = identity;
		boundKey = identity == -1 ? null : LiveObservation.accountKey(identity);
		if (boundKey != null) binding = new Object();
		boundTick = tick;
		bank.reset();
		bankItems = Map.of();
		last = null;
		worn = null;
		inventory = null;
		open = false;
		dirty = true;
	}

	private ObservedItem describe(int id) {
		ItemComposition composition = items.getItemComposition(id);
		if (composition == null) return null;
		long price = items.getItemPrice(id);
		return new ObservedItem(composition.getName(), ObservedItem.groupOf(composition.getInventoryActions()),
			price > 0 ? price : null, composition.isTradeable());
	}
}
