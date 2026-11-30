package com.feralenterprises.raccoon.playtest.r02.shared;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * BIB-001.4 (PAR-05): what the Outfitter is showing, for the player's own bank controls. It is a layout of item IDs in
 * Burrow's 8x7 bank geometry (equipment at {@link #GEAR_POSITIONS}, inventory in the right-hand 4x7 block) and an
 * optional pre-pot shelf. The player withdraws by hand: nothing here, or in the host that shows it, withdraws, equips,
 * drinks or clicks anything. Only owned items are placed; an unknown or missing slot stays empty, never a guess.
 */
public final class BankPreparation {
	public static final int COLUMNS = 8, ROWS = 7, SLOTS = COLUMNS * ROWS;
	/** Burrow's historical L01 equipment positions (Outfitter.GEAR_POSITIONS), in Outfitter gear order. */
	public static final List<Integer> GEAR_POSITIONS = List.of(1, 8, 9, 10, 16, 17, 18, 25, 32, 33, 34);

	public static int inventoryPosition(int slot) {
		if (slot < 0 || slot >= 28) throw new IllegalArgumentException("slot");
		return 4 + (slot % 4) + COLUMNS * (slot / 4);
	}

	/** The opaque live account key this was offered for; the host shows it only to that signed-in account. */
	public final String account;
	/** The R02 login (scope epoch) it was offered in. */
	public final int epoch;
	/**
	 * The world the plan was made for (true = members): the host shows it only while the client is on the same kind of
	 * world, so a hop never shows a members plan on a free world. Null = no world requirement (a saved setup).
	 */
	public final Boolean membersWorld;
	/** What the player sees on the button and tab, for example "Vorkath · Ranged · Best in Bank (DPS)". */
	public final String label;
	private final int[] outfit;
	private final int[] prePot;

	private BankPreparation(String account, int epoch, Boolean membersWorld, String label, int[] outfit, int[] prePot) {
		this.account = Objects.requireNonNull(account);
		this.epoch = epoch;
		this.membersWorld = membersWorld;
		this.label = label == null ? "" : label;
		this.outfit = outfit;
		this.prePot = prePot;
	}

	/** 56 item IDs (-1 = empty), or null when nothing owned is shown. */
	public int[] outfit() { return outfit == null ? null : outfit.clone(); }

	/** The pre-pot shelf in complete 8-column rows (-1 = empty), or null when there is no routine to prepare. */
	public int[] prePot() { return prePot == null ? null : prePot.clone(); }

	/**
	 * From the cells the Outfitter shows (11 equipment in Outfitter order, 28 inventory) and its pre-pot routine. Only
	 * OWNED cells are placed. Null when neither an outfit nor a routine has anything owned to prepare.
	 */
	public static BankPreparation of(String account, int epoch, Boolean membersWorld, String label, List<CombatAdvisor.Cell> gear,
			List<CombatAdvisor.Cell> inventory, CombatAdvisor.PrePot routine) {
		if (account == null || gear == null || inventory == null || gear.size() != 11 || inventory.size() != 28) return null;
		int[] ids = new int[SLOTS];
		Arrays.fill(ids, -1);
		boolean any = false;
		for (int i = 0; i < 11; i++) any |= place(ids, GEAR_POSITIONS.get(i), gear.get(i));
		for (int i = 0; i < 28; i++) any |= place(ids, inventoryPosition(i), inventory.get(i));
		int[] shelf = shelf(routine);
		if (!any && shelf == null) return null;
		return new BankPreparation(account, epoch, membersWorld, label, any ? ids : null, shelf);
	}

	private static boolean place(int[] ids, int position, CombatAdvisor.Cell c) {
		if (c == null || c.kind != CombatAdvisor.Cell.Kind.OWNED || c.itemId <= 0) return false;
		ids[position] = c.itemId;
		return true;
	}

	/** Owned routine items once each, in routine order, in complete 8-column rows; null when none. */
	static int[] shelf(CombatAdvisor.PrePot routine) {
		if (routine == null) return null;
		java.util.LinkedHashSet<Integer> items = new java.util.LinkedHashSet<>();
		for (CombatAdvisor.PrePot.Step s : routine.steps)
			if (s.itemId > 0 && ("Owned".equals(s.stock) || "Saved bank".equals(s.stock))) items.add(s.itemId);
		if (items.isEmpty()) return null;
		int[] out = new int[((items.size() + COLUMNS - 1) / COLUMNS) * COLUMNS];
		Arrays.fill(out, -1);
		int i = 0;
		for (int id : items) out[i++] = id;
		return out;
	}

	@Override public boolean equals(Object o) {
		if (!(o instanceof BankPreparation)) return false;
		BankPreparation p = (BankPreparation) o;
		return account.equals(p.account) && epoch == p.epoch && Objects.equals(membersWorld, p.membersWorld) && label.equals(p.label)
			&& Arrays.equals(outfit, p.outfit) && Arrays.equals(prePot, p.prePot);
	}

	@Override public int hashCode() { return Objects.hash(account, epoch, membersWorld, label, Arrays.hashCode(outfit), Arrays.hashCode(prePot)); }

	/** One immutable read of the board: the offer and its version together (Solis review of #34: never torn). */
	public static final class Offered {
		public final BankPreparation preparation;
		public final long version;

		Offered(BankPreparation preparation, long version) { this.preparation = preparation; this.version = version; }
	}

	/**
	 * The one shared offer: written on the EDT by the page that shows a kit, read on the RuneLite client thread by the
	 * host's bank controls. Immutable values behind a volatile reference; a reader only ever sees its own account's.
	 */
	public interface Board {
		/** Offers what the page shows now (EDT). Replaces any earlier offer. */
		void offer(BankPreparation preparation);
		/** Withdraws the offer, whatever it was (EDT): a plan updating, another mode, another account, the page closing. */
		void retract();
		/** The current offer for {@code account} with its version, in one read (any thread), or null. Never another account's. */
		Offered current(String account);

		Board NONE = new Board() {
			@Override public void offer(BankPreparation preparation) { }
			@Override public void retract() { }
			@Override public Offered current(String account) { return null; }
		};
	}

	/** The PLAY board: one immutable (offer, version) pair behind an atomic reference; every change gets a new version. */
	public static final class Live implements Board {
		private final java.util.concurrent.atomic.AtomicReference<Offered> shown = new java.util.concurrent.atomic.AtomicReference<>(new Offered(null, 0));

		@Override public void offer(BankPreparation preparation) {
			shown.updateAndGet(o -> Objects.equals(o.preparation, preparation) ? o : new Offered(preparation, o.version + 1));
		}

		@Override public void retract() {
			shown.updateAndGet(o -> o.preparation == null ? o : new Offered(null, o.version + 1));
		}

		@Override public Offered current(String account) {
			Offered o = shown.get();
			return o.preparation != null && account != null && o.preparation.account.equals(account) ? o : null;
		}

		/** Every change's version (tests). */
		public long version() { return shown.get().version; }
	}
}
