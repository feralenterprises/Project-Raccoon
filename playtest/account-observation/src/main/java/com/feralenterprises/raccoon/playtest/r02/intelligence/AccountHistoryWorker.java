package com.feralenterprises.raccoon.playtest.r02.intelligence;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.host.AccountStore;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;

/** PAR-02.07: opt-in, one-login history adapter using the existing store worker.
 * Construct and call on EDT. No client calls, extra executor, recurring timer or automatic host activation. */
public final class AccountHistoryWorker {
	public enum Result { QUEUED, THROTTLED, BUSY, RETIRED, EMPTY }
	static final Duration WRITE_INTERVAL = Duration.ofMinutes(1);
	private final AccountStore store;
	private final AccountPublication bridge;
	private final AccountScope scope;
	private final int generation;
	private final Consumer<String> receipt;
	private boolean requested, writing, retired;
	private Instant lastQueued;

	public AccountHistoryWorker(AccountStore store, AccountPublication bridge, AccountScope scope, int generation,
			Consumer<String> receipt) {
		requireEdt();
		this.store = Objects.requireNonNull(store);
		this.bridge = Objects.requireNonNull(bridge);
		this.scope = Objects.requireNonNull(scope);
		this.generation = generation;
		this.receipt = Objects.requireNonNull(receipt);
		if (!scope.live()) throw new IllegalArgumentException("live scope required");
	}

	/** One asynchronous load per adapter; restore on EDT only if this login and store still accept it. */
	public boolean request(Runnable onRestored) {
		requireEdt();
		Objects.requireNonNull(onRestored);
		if (requested || retired || bridge.retired()) return false;
		boolean accepted = store.submitIntelligenceWork(dir -> {
			try {
				java.util.Optional<AccountHistory> found = AccountHistory.read(dir, scope.account());
				SwingUtilities.invokeLater(() -> {
					if (retired || !store.intelligenceOpen() || bridge.retired()) return;
					if (found.isPresent() && bridge.restore(found.get(), scope, generation)) onRestored.run();
					else receipt.accept(found.isPresent() ? "history restore refused" : "no saved intelligence");
				});
			} catch (IOException | RuntimeException failure) {
				SwingUtilities.invokeLater(() -> {
					if (!retired && store.intelligenceOpen() && !bridge.retired()) receipt.accept("history read failed");
				});
			}
		});
		requested = accepted;
		return accepted;
	}

	/** Caller-driven checkpoints, at most one write in flight per adapter. Final checkpoint bypasses the interval,
	 * not the worker capacity. BUSY is explicit: caller retains responsibility for a later attempt or disposition. */
	public Result checkpoint(Instant now, boolean finalCheckpoint) {
		requireEdt();
		Objects.requireNonNull(now);
		if (retired || bridge.retired() || !store.intelligenceOpen()) return Result.RETIRED;
		if (writing) return Result.BUSY;
		if (!finalCheckpoint && lastQueued != null && now.isBefore(lastQueued.plus(WRITE_INTERVAL)))
			return Result.THROTTLED;
		java.util.Optional<AccountHistory> captured = bridge.history();
		if (captured.isEmpty()) return Result.EMPTY;
		AccountHistory history = captured.get();
		if (!scope.account().equals(history.account())) return Result.RETIRED;
		boolean accepted = store.submitIntelligenceWork(dir -> {
			String outcome;
			try {
				// Read-before-write preserves prior rows even when a load callback has not yet reached EDT.
				AccountHistory merged = AccountHistory.read(dir, scope.account())
					.map(saved -> saved.mergeNewer(history)).orElse(history);
				outcome = merged.write(dir) ? "history saved" : "history unchanged";
			} catch (IOException | RuntimeException failure) { outcome = "history write failed"; }
			String result = outcome;
			SwingUtilities.invokeLater(() -> {
				writing = false;
				if ("history write failed".equals(result)) lastQueued = null;
				if (!retired && store.intelligenceOpen() && !bridge.retired()) receipt.accept(result);
			});
		});
		if (!accepted) return store.intelligenceOpen() ? Result.BUSY : Result.RETIRED;
		writing = true;
		lastQueued = now;
		return Result.QUEUED;
	}

	/** Terminal handoff before host reset/store close. Seals the bridge exactly once and uses reserved admission
	 * even if a routine write is in flight. No EDT wait; refusal/failure has an explicit run-record receipt. */
	public Result finish() {
		requireEdt();
		if (retired) return Result.RETIRED;
		retired = true;
		java.util.Optional<AccountHistory> captured = bridge.sealForHistory();
		if (captured.isEmpty()) {
			store.intelligenceFinalReceipt(false);
			return Result.EMPTY;
		}
		AccountHistory history = captured.get();
		if (!scope.account().equals(history.account())) {
			store.intelligenceFinalReceipt(false);
			return Result.RETIRED;
		}
		boolean accepted = store.submitFinalIntelligenceWork(dir -> {
			boolean success = false;
			try {
				AccountHistory merged = AccountHistory.read(dir, scope.account())
					.map(saved -> saved.mergeNewer(history)).orElse(history);
				merged.write(dir);
				success = true;
			} catch (IOException | RuntimeException failure) {
				// Explicit terminal receipt; do not overwrite a damaged record or retry indefinitely.
			} finally { store.intelligenceFinalReceipt(success); }
		});
		if (!accepted) {
			store.intelligenceFinalReceipt(false);
			return store.intelligenceOpen() ? Result.BUSY : Result.RETIRED;
		}
		return Result.QUEUED;
	}

	/** Cancels future work and load callbacks. Already accepted immutable writes finish on the store worker. */
	public void retire() {
		requireEdt();
		retired = true;
	}

	private static void requireEdt() {
		if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("history adapter EDT only");
	}
}
