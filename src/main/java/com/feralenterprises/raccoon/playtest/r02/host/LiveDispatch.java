package com.feralenterprises.raccoon.playtest.r02.host;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;

/**
 * The host's dispatch of client GameState changes and live readings to the EDT ({@link HostLifecycle#gameState},
 * {@link HostLifecycle#live}), package-independent so its ordering is testable with a held EDT. Readings are coalesced
 * (only the newest pending one in a slot is published); a phase fence gives readings taken after a state change their
 * own slot, so they drain only after that change was applied. Pending readings from the retired slot are discarded.
 * Both calls come from the client thread.
 */
public final class LiveDispatch {
	/** What the dispatch drives on the EDT (the host's session in production). */
	public interface Target {
		void phase(ClientPhase phase);
		void live(LiveObservation reading);
		default void accountUnavailable() { }
	}

	private final Target target;
	private final Consumer<Runnable> edt;
	private volatile AtomicReference<LiveObservation> pending = new AtomicReference<>();
	private volatile String lastState;
	private volatile String lastAccount;

	/** The newest client-thread binding, including raw transitions that have not reached Swing yet. */
	public boolean acceptsAccount(String account) {
		return account != null && account.equals(lastAccount) && canRead();
	}

	private boolean canRead() {
		String raw = lastState;
		return raw == null || "LOGGED_IN".equals(raw);
	}

	/** @param edt runs a task on the EDT, in submission order ({@link #swing()} in production) */
	public LiveDispatch(Target target, Consumer<Runnable> edt) {
		this.target = Objects.requireNonNull(target);
		this.edt = Objects.requireNonNull(edt);
	}

	/** On the EDT already: run now; otherwise queue with {@link SwingUtilities#invokeLater}. */
	public static Consumer<Runnable> swing() {
		return r -> { if (SwingUtilities.isEventDispatchThread()) r.run(); else SwingUtilities.invokeLater(r); };
	}

	/** The client's GameState name. */
	public void gameState(String name) {
		ClientPhase p = ClientPhase.ofGameState(name);
		// Fence on the raw state, not the phase: a hop (LOGGED_IN, HOPPING, LOADING, LOGGED_IN) stays SUSPENDED
		// throughout, yet a reading taken after it must not coalesce into a slot queued before it.
		if (!Objects.equals(name, lastState)) {
			lastState = name;
			retireReading();
		}
		edt.accept(() -> target.phase(p));
	}

	public void accountUnavailable() {
		retireReading();
		edt.accept(target::accountUnavailable);
	}

	private void retireReading() {
		lastAccount = null;
		pending = new AtomicReference<>();
	}

	/** A live reading. */
	public void live(LiveObservation o) {
		Objects.requireNonNull(o);
		if (!canRead()) return;
		if (!o.accountKey().equals(lastAccount)) {
			retireReading();
			lastAccount = o.accountKey();
		}
		AtomicReference<LiveObservation> slot = pending;
		if (slot.getAndSet(o) != null) return;
		edt.accept(() -> {
			LiveObservation latest = slot.getAndSet(null);
			if (latest != null && slot == pending && acceptsAccount(latest.accountKey())) target.live(latest);
		});
	}
}
