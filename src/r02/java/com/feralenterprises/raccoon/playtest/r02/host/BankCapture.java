package com.feralenterprises.raccoon.playtest.r02.host;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.AccountType;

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
		final boolean definitionOk;
		public Slot(int id, int quantity, boolean definitionOk) { this.id = id; this.quantity = quantity; this.definitionOk = definitionOk; }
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

	/** Ordinary-world classification supplied by the client-thread collector. */
	public enum World { FREE, MEMBERS }

	/** Source facts from one bank read. Forms map exact IDs to their base ID, or 0 for verified unrelated IDs.
	 * Missing entries stay unknown. The collector must establish world, mode and binding at the source. */
	public static final class Source {
		public final UUID run;
		public final long binding;
		public final World world;
		public final AccountType mode;
		public final Map<Integer, Integer> forms;

		public Source(UUID run, long binding, World world, AccountType mode, Map<Integer, Integer> forms) {
			this.run = Objects.requireNonNull(run);
			this.binding = binding;
			this.world = Objects.requireNonNull(world);
			this.mode = Objects.requireNonNull(mode);
			this.forms = Map.copyOf(forms);
			if (binding < 0 || this.forms.size() > MAX_ENTRIES
					|| this.forms.entrySet().stream().anyMatch(e -> e.getKey() < 1 || e.getValue() < 0))
				throw new IllegalArgumentException("invalid bank source");
		}

		private boolean sameSource(Source other) {
			return run.equals(other.run) && binding == other.binding && world == other.world
				&& mode == other.mode && forms.equals(other.forms);
		}
	}

	/** Producer-issued lineage. Persists with the original time and bank quantities in AccountStore. */
	public static final class Custody {
		public final UUID capture;
		public final String account;
		public final long tick;
		public final Source source;

		Custody(UUID capture, String account, long tick, Source source) {
			this.capture = capture;
			this.account = account;
			this.tick = tick;
			this.source = source;
		}
	}

	/** The accepted bank of one account. A display capture may have no planner custody. */
	public static final class Accepted {
		public final long account;
		public final Map<Integer, Long> items;
		public final Instant at;
		public final Custody custody;

		private Accepted(long account, Map<Integer, Long> items, Instant at, Custody custody) {
			this.account = account;
			this.items = Collections.unmodifiableMap(new LinkedHashMap<>(items));
			this.at = at;
			this.custody = custody;
		}
	}

	private Accepted accepted;
	private long candidateAccount = -1;
	private Map<Integer, Long> candidate;
	private int candidateSlots = -1, candidateTabs = -1, repeats;
	private long candidateTick = Long.MIN_VALUE;
	private boolean reopened;
	private Source candidateSource;
	private int sourceRepeats;
	private Source latestSource;
	private String latestSourceAccount;
	private long latestSourceTick;
	private Instant latestSourceAt;
	private Outcome last;

	/** As {@link #offer(Raw, long, Instant)}, each read counted as its own tick (tests of the pure rules). */
	public Outcome offer(Raw r, Instant now) { return offer(r, ++syntheticTick, now); }
	private long syntheticTick;

	/** Gate one read taken on game tick {@code tick}; returns its outcome. {@link #accepted()} changes only on ACCEPTED. */
	public Outcome offer(Raw r, long tick, Instant now) {
		return offer(r, tick, now, now, null);
	}

	/** Qualifies only advancing, stable source reads. Rejected custody never changes the existing display gate. */
	public Outcome offer(Raw r, long tick, Instant at, Instant checkedAt, Source source) {
		Outcome o = evaluate(r);
		last = o;
		if (o != null) { resetCandidate(); return o; }
		Map<Integer, Long> bank = usable(r.slots);
		boolean same = candidate != null && candidateAccount == r.accountBefore && candidateSlots == r.slots.size()
			&& candidateTabs == r.tabCountSum && candidate.equals(bank);
		advanceSource(r, bank, same, tick, at, checkedAt, source);
		if (same) { if (tick != candidateTick) { repeats++; candidateTick = tick; } }
		else { candidate = bank; candidateAccount = r.accountBefore; candidateSlots = r.slots.size(); candidateTabs = r.tabCountSum; repeats = 1; candidateTick = tick; }
		int need = bank.isEmpty() ? STABLE_EMPTY_READS : STABLE_READS;
		if (repeats < need) return last = Outcome.STABILIZING;
		boolean qualifies = sourceRepeats >= need;
		boolean displayChanged = accepted == null || reopened || accepted.account != r.accountBefore || !accepted.items.equals(bank);
		if (displayChanged || (qualifies && (accepted.custody == null || !accepted.custody.source.sameSource(source)))) {
			Custody custody = qualifies ? new Custody(UUID.randomUUID(), latestSourceAccount, tick, source) : null;
			accepted = new Accepted(r.accountBefore, bank, at, custody);
		}
		reopened = false;
		return last = Outcome.ACCEPTED;
	}

	private void advanceSource(Raw raw, Map<Integer, Long> bank, boolean same, long tick, Instant at,
			Instant checkedAt, Source source) {
		if (source == null || tick < 0 || at == null || checkedAt == null || at.isAfter(checkedAt)
				|| !bank.keySet().containsAll(source.forms.keySet())) {
			clearSourceCandidate();
			return;
		}
		String account = LiveObservation.accountKey(raw.accountBefore);
		if (latestSource != null) {
			if (!latestSource.run.equals(source.run) || source.binding < latestSource.binding || at.isBefore(latestSourceAt)
					|| (source.binding == latestSource.binding && !account.equals(latestSourceAccount))) {
				clearSourceCandidate();
				return;
			}
			if (source.binding == latestSource.binding && tick <= latestSourceTick) {
				if (tick < latestSourceTick || !same || candidateSource == null
						|| !candidateSource.sameSource(source) || !at.equals(latestSourceAt)) clearSourceCandidate();
				return;
			}
		}
		sourceRepeats = same && candidateSource != null && candidateSource.sameSource(source) ? Math.min(sourceRepeats + 1, STABLE_EMPTY_READS) : 1;
		candidateSource = source;
		latestSource = source;
		latestSourceAccount = account;
		latestSourceTick = tick;
		latestSourceAt = at;
	}

	private void clearSourceCandidate() { candidateSource = null; sourceRepeats = 0; }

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
	public void reset() { accepted = null; resetCandidate(); last = null; reopened = false; latestSource = null; latestSourceAt = null; }

	private void resetCandidate() { candidate = null; candidateAccount = -1; candidateSlots = -1; candidateTabs = -1; repeats = 0; candidateTick = Long.MIN_VALUE; clearSourceCandidate(); }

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

	private static Map<Integer, Long> usable(List<Slot> slots) {
		Map<Integer, Long> m = new LinkedHashMap<>();
		for (Slot s : slots) if (s != null && s.id > 0 && s.quantity > 0 && s.id != FILLER) m.merge(s.id, (long) s.quantity, Long::sum);
		return m;
	}

	@Override public String toString() { return "BankCapture[" + last + (accepted == null ? "" : " accepted=" + accepted.items.size()) + "]"; }
}
