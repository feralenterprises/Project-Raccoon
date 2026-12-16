package com.feralenterprises.raccoon.playtest.r02.host;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * PLAY mode: when a read of the BANK container may stand as this account's bank (Solis review of PR #14, adapted from
 * Burrow's AutomaticBankSnapshotReader / BankCaptureGate). RuneLite-free; the plugin copies raw client facts into a
 * {@link Raw} on the client thread. Every rule fails closed and never turns into absence evidence:
 * <ul>
 *   <li>signed in, the bank interface open with its item widget ready, and no bank PIN;</li>
 *   <li>the account is identifiable (only {@code -1} means unavailable) and identical before and after the read;</li>
 *   <li>the BANK container exists with readable items (a missing or unfilled container is not an empty bank);</li>
 *   <li>the container is at least as long as the sum of the nine bank-tab count varbits (still populating otherwise);</li>
 *   <li>every bank entry's item definition is readable;</li>
 *   <li>the same content is read {@value #STABLE_READS} times in a row ({@value #STABLE_EMPTY_READS} for an empty bank),
 *   each on a different game tick (two reads in one tick are one witness).</li>
 * </ul>
 * Closing the bank discards an unfinished witness; a reopen that is witnessed again refreshes the accepted bank's time
 * even when its contents are unchanged, while repeated reads within one opening keep the same accepted bank (nothing
 * to republish).
 * A rejected or not-yet-stable read keeps the previously accepted bank. A verified empty bank is accepted (after the
 * longer witness) and is distinct from "not observed".
 */
public final class BankCapture {
	public static final int STABLE_READS = 2, STABLE_EMPTY_READS = 3, MAX_ENTRIES = 4096, FILLER = 20594;

	public enum Outcome {
		ACCEPTED, STABILIZING, NOT_LOGGED_IN, WIDGET_NOT_READY, PIN_OPEN, IDENTITY_UNAVAILABLE, IDENTITY_CHANGED,
		CONTAINER_UNAVAILABLE, POPULATING, BAD_DEFINITION, TOO_LARGE
	}

	/** One raw bank slot: id, quantity and whether its item definition was readable. */
	public static final class Slot {
		final int id, quantity;
		final boolean definitionOk, placeholder;
		public Slot(int id, int quantity, boolean definitionOk) { this(id, quantity, definitionOk, false); }

        public Slot(int id, int quantity, boolean definitionOk, boolean placeholder) {
            this.id = id;
            this.quantity = quantity;
            this.definitionOk = definitionOk;
            this.placeholder = placeholder;
        }
	}

	/** Raw client facts for one read (client thread). {@code slots} null: the container is missing or unfilled. */
	public static final class Raw {
		final boolean loggedIn, rootVisible, itemsVisible, pinVisible;
		final long accountBefore, accountAfter;
		final List<Slot> slots;
		final int tabCountSum;
		public Raw(boolean loggedIn, boolean rootVisible, boolean itemsVisible, boolean pinVisible, long accountBefore, long accountAfter,
				List<Slot> slots, int tabCountSum) {
			this.loggedIn = loggedIn; this.rootVisible = rootVisible; this.itemsVisible = itemsVisible; this.pinVisible = pinVisible;
			this.accountBefore = accountBefore; this.accountAfter = accountAfter; this.slots = slots; this.tabCountSum = tabCountSum;
		}
	}

	/** The accepted bank of one account. */
	public static final class Accepted {
		public final long account;
		public final Map<Integer, Long> items;
		public final Instant at;
		Accepted(long account, Map<Integer, Long> items, Instant at) {
			this.account = account; this.items = Collections.unmodifiableMap(new LinkedHashMap<>(items)); this.at = at;
		}
	}

	private Accepted accepted;
	private long candidateAccount = -1;
	private Map<Integer, Long> candidate;
	private int candidateSlots = -1, candidateTabs = -1, repeats;
	private long candidateTick = Long.MIN_VALUE;
	private boolean reopened;
	private Outcome last;

	/** As {@link #offer(Raw, long, Instant)}, each read counted as its own tick (tests of the pure rules). */
	public Outcome offer(Raw r, Instant now) { return offer(r, ++syntheticTick, now); }
	private long syntheticTick;

	/** Gate one read taken on game tick {@code tick}; returns its outcome. {@link #accepted()} changes only on ACCEPTED. */
	public Outcome offer(Raw r, long tick, Instant now) {
		Outcome o = evaluate(r);
		last = o;
		if (o != null) { resetCandidate(); return o; }
		Map<Integer, Long> bank = usable(r.slots);
		boolean same = candidate != null && candidateAccount == r.accountBefore && candidateSlots == r.slots.size()
			&& candidateTabs == r.tabCountSum && candidate.equals(bank);
		if (same) { if (tick != candidateTick) { repeats++; candidateTick = tick; } }
		else { candidate = bank; candidateAccount = r.accountBefore; candidateSlots = r.slots.size(); candidateTabs = r.tabCountSum; repeats = 1; candidateTick = tick; }
		int need = bank.isEmpty() ? STABLE_EMPTY_READS : STABLE_READS;
		if (repeats < need) return last = Outcome.STABILIZING;
		if (accepted == null || reopened || accepted.account != r.accountBefore || !accepted.items.equals(bank)) accepted = new Accepted(r.accountBefore, bank, now);
		reopened = false;
		return last = Outcome.ACCEPTED;
	}

	/** The bank interface closed: an unfinished witness is discarded; the next witnessed opening refreshes the time. */
	public void closed() { resetCandidate(); reopened = true; last = null; }

	/** While the bank is open: keep reading (on later ticks) until the newest read is accepted. */
	public boolean awaitingWitness() { return last != Outcome.ACCEPTED; }

	/** The last accepted bank (any account; callers check {@link Accepted#account}), or null. */
	public Accepted accepted() { return accepted; }
	public Outcome lastOutcome() { return last; }
	/** A read is awaiting its stability witness (keep reading on the next tick while the bank stays open). */
	public boolean stabilizing() { return last == Outcome.STABILIZING; }

	/** Signed out or back at the login screen: forget everything read this session. */
	public void reset() { accepted = null; resetCandidate(); last = null; reopened = false; }

	private void resetCandidate() { candidate = null; candidateAccount = -1; candidateSlots = -1; candidateTabs = -1; repeats = 0; candidateTick = Long.MIN_VALUE; }

	/** Null when the read is source-qualified; otherwise why not. */
	static Outcome evaluate(Raw r) {
		if (r == null || !r.loggedIn) return Outcome.NOT_LOGGED_IN;
		if (r.pinVisible) return Outcome.PIN_OPEN;
		if (!r.rootVisible || !r.itemsVisible) return Outcome.WIDGET_NOT_READY;
		if (r.accountBefore == -1) return Outcome.IDENTITY_UNAVAILABLE;
		if (r.accountAfter != r.accountBefore) return Outcome.IDENTITY_CHANGED;
		if (r.slots == null) return Outcome.CONTAINER_UNAVAILABLE;
		if (r.slots.size() > MAX_ENTRIES) return Outcome.TOO_LARGE;
		if (r.tabCountSum < 0 || r.slots.size() < r.tabCountSum) return Outcome.POPULATING;
		for (Slot s : r.slots) if (s != null && s.id > 0 && s.quantity > 0 && s.id != FILLER && !s.definitionOk) return Outcome.BAD_DEFINITION;
		return null;
	}

	/** Physical stock by exact id: no fillers, empty slots or placeholders. */
	public static Map<Integer, Long> usable(List<Slot> slots) {
		Map<Integer, Long> m = new LinkedHashMap<>();
		for (Slot s : slots) if (s != null && s.id > 0 && s.quantity > 0 && s.id != FILLER && !s.placeholder) m.merge(s.id, (long) s.quantity, Long::sum);
		return m;
	}

	@Override public String toString() { return "BankCapture[" + last + (accepted == null ? "" : " accepted=" + accepted.items.size()) + "]"; }
}
