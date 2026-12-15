package com.feralenterprises.raccoon.playtest.r02.shared;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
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
		if (c == null || c.kind != CombatAdvisor.Cell.Kind.OWNED || c.bankItemId <= 0) return false;
		// Noted inventory stacks share a bank slot with the underlying item. Keep the saved item intact.
		ids[position] = c.bankItemId;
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

	public enum State { READY, PENDING, VERIFYING, RETRACTED }

	public enum Source { BEST_IN_BANK, SAVED_SETUP, LEGACY, NONE }

	/** The planner's input, independent of publication revision and native bank-opening qualification. */
	public static final class PlanInput {
		public final AccountScope scope;
		public final int bindingGeneration;
		public final long request;
		public final String selection, targetName;
		public final List<Object> evidence;
		public final Instant observedAt;
		public final Boolean membersWorld;

		public PlanInput(AccountScope scope, int bindingGeneration, long request, String selection,
				List<Object> evidence, Instant observedAt, Boolean membersWorld) {
			this(scope, bindingGeneration, request, selection, evidence, observedAt, membersWorld, "");
		}

		public PlanInput(AccountScope scope, int bindingGeneration, long request, String selection,
				List<Object> evidence, Instant observedAt, Boolean membersWorld, String targetName) {
			this.targetName = Objects.requireNonNull(targetName);
			this.scope = Objects.requireNonNull(scope);
			this.bindingGeneration = bindingGeneration;
			this.request = request;
			this.selection = Objects.requireNonNull(selection);
			this.evidence = Collections.unmodifiableList(new ArrayList<>(evidence));
			this.observedAt = observedAt;
			this.membersWorld = membersWorld;
		}

		@Override public boolean equals(Object other) {
			if (!(other instanceof PlanInput)) return false;
			PlanInput p = (PlanInput) other;
			return bindingGeneration == p.bindingGeneration && request == p.request && scope.equals(p.scope)
				&& selection.equals(p.selection) && targetName.equals(p.targetName) && evidence.equals(p.evidence)
				&& Objects.equals(observedAt, p.observedAt) && Objects.equals(membersWorld, p.membersWorld);
		}

		@Override public int hashCode() {
			return Objects.hash(scope, bindingGeneration, request, selection, targetName, evidence, observedAt, membersWorld);
		}
	}

	/** A single atomic read. Non-ready publications have no preparation payload. */
	public static final class Publication {
		public final State state;
		public final Source source;
		public final PlanInput input;
		public final BankPreparation preparation;
		public final long revision;
		public final long authorizationEpoch;
		private final long offerVersion;

		private Publication(State state, Source source, PlanInput input, BankPreparation preparation,
				long revision, long authorizationEpoch, long offerVersion) {
			this.state = state;
			this.source = source;
			this.input = input;
			this.preparation = preparation;
			this.revision = revision;
			this.authorizationEpoch = authorizationEpoch;
			this.offerVersion = offerVersion;
		}

		private String account() { return input == null ? preparation.account : input.scope.account(); }

		private boolean sameAuthorization(Source nextSource, PlanInput nextInput, BankPreparation next) {
			if (source != nextSource) return false;
			if (input == null) return next != null && preparation.account.equals(next.account) && preparation.epoch == next.epoch;
			return nextInput != null && input.scope.equals(nextInput.scope)
				&& input.bindingGeneration == nextInput.bindingGeneration
				&& (input.membersWorld == null || nextInput.membersWorld == null
					|| input.membersWorld.equals(nextInput.membersWorld));
		}
	}

	/**
	 * One EDT publisher and immutable reads on the client thread. The legacy offer version changes only with its payload.
	 */
	public interface Board {
		void offer(BankPreparation preparation);
		void retract();
		Offered current(String account);

		default void bestInBank(State state, PlanInput input, BankPreparation preparation) {
			if (state == State.READY) offer(preparation);
			else retract();
		}

		default void savedSetup(BankPreparation preparation) { offer(preparation); }

		/** Null for another account or a board without publication support. Retractions are payload-free. */
		default Publication publication(String account) { return null; }

		Board NONE = new Board() {
			@Override public void offer(BankPreparation preparation) { }
			@Override public void retract() { }
			@Override public Offered current(String account) { return null; }
		};
	}

	public static final class Live implements Board {
		private final java.util.concurrent.atomic.AtomicReference<Publication> shown =
			new java.util.concurrent.atomic.AtomicReference<>(new Publication(State.RETRACTED, Source.NONE, null, null, 0, 0, 0));

		@Override public void offer(BankPreparation preparation) {
			if (preparation == null) retract();
			else publish(State.READY, Source.LEGACY, null, preparation);
		}

		@Override public void savedSetup(BankPreparation preparation) {
			publish(State.READY, Source.SAVED_SETUP, null, Objects.requireNonNull(preparation));
		}

		@Override public void bestInBank(State state, PlanInput input, BankPreparation preparation) {
			Objects.requireNonNull(input);
			if (state == State.RETRACTED || (state == State.READY) != (preparation != null)
					|| preparation != null && (preparation.outfit == null || !input.scope.account().equals(preparation.account)
						|| input.scope.epoch() != preparation.epoch || input.membersWorld == null
						|| !input.membersWorld.equals(preparation.membersWorld))) {
				throw new IllegalArgumentException("invalid Best in Bank publication");
			}
			publish(Objects.requireNonNull(state), Source.BEST_IN_BANK, input, preparation);
		}

		@Override public void retract() { publish(State.RETRACTED, Source.NONE, null, null); }

		private void publish(State state, Source source, PlanInput input, BankPreparation preparation) {
			shown.updateAndGet(previous -> {
				if (previous.state == state && previous.source == source && Objects.equals(previous.input, input)
						&& Objects.equals(previous.preparation, preparation)) return previous;

				boolean retired = previous.state != State.RETRACTED && !previous.sameAuthorization(source, input, preparation);
				long offerVersion = previous.offerVersion + (Objects.equals(previous.preparation, preparation) ? 0 : 1);
				return new Publication(state, source, input, preparation, previous.revision + 1,
					previous.authorizationEpoch + (retired ? 1 : 0), offerVersion);
			});
		}

		@Override public Publication publication(String account) {
			Publication p = shown.get();
			return p.state == State.RETRACTED || Objects.equals(account, p.account()) ? p : null;
		}

		@Override public Offered current(String account) {
			Publication p = publication(account);
			return p != null && p.state == State.READY ? new Offered(p.preparation, p.offerVersion) : null;
		}

		/** The legacy version, kept separate from changes to publication metadata. */
		public long version() { return shown.get().offerVersion; }
	}
}
