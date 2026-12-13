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
	/** Consecutive failed routine writes after which this login stops routine history writes (file left as it is). */
	static final int MAX_ROUTINE_FAILURES = 3;
	private final AccountStore store;
	private final AccountPublication bridge;
	private final AccountScope scope;
	private final int generation;
	private final Consumer<String> receipt;
	private boolean requested, writing, retired, disabled;
	private int failures;
	private Instant lastQueued;
	private final HistoryFiles files;

	public interface HistoryFiles {
		java.util.Optional<AccountHistory> read(String account) throws IOException;
		boolean merge(AccountHistory history) throws IOException;
	}

	public AccountHistoryWorker(AccountStore store, AccountPublication bridge, AccountScope scope, int generation,
			Consumer<String> receipt) {
		this(store, bridge, scope, generation, receipt, null);
	}

	AccountHistoryWorker(AccountStore store, AccountPublication bridge, AccountScope scope, int generation,
			Consumer<String> receipt, HistoryFiles files) {
		requireEdt();
		this.store = Objects.requireNonNull(store);
		this.bridge = Objects.requireNonNull(bridge);
		this.scope = Objects.requireNonNull(scope);
		this.generation = generation;
		this.receipt = Objects.requireNonNull(receipt);
		this.files = files;
		if (!scope.live()) throw new IllegalArgumentException("live scope required");
	}

	/** One asynchronous load per adapter; restore on EDT only if this login and store still accept it. */
	public boolean request(Runnable onRestored) {
		requireEdt();
		Objects.requireNonNull(onRestored);
		if (requested || retired || bridge.retired()) return false;
		boolean accepted = submit(false, storage -> {
			try {
				java.util.Optional<AccountHistory> found = storage.read(scope.account());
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
	 * not the worker capacity. BUSY is explicit: caller retains responsibility for a later attempt or disposition.
	 * A failed write keeps the interval (no retry on every checkpoint); after {@value #MAX_ROUTINE_FAILURES} consecutive
	 * failures routine writes stop for this login with an explicit receipt, and the saved file is left untouched. */
	static final String WRITE_FAILED = "history write failed";

	public Result checkpoint(Instant now, boolean finalCheckpoint) {
		requireEdt();
		Objects.requireNonNull(now);
		if (retired || disabled || bridge.retired() || !store.intelligenceOpen()) return Result.RETIRED;
		if (writing) return Result.BUSY;
		if (!finalCheckpoint && lastQueued != null && now.isBefore(lastQueued.plus(WRITE_INTERVAL)))
			return Result.THROTTLED;
		java.util.Optional<AccountHistory> captured = bridge.history();
		if (captured.isEmpty()) return Result.EMPTY;
		AccountHistory history = captured.get();
		if (!scope.account().equals(history.account())) return Result.RETIRED;
		boolean accepted = submit(false, storage -> {
			String outcome;
			String cause = null;
			try {
				// write() is a locked read-merge-replace: prior rows survive even before a load callback reaches the EDT.
				outcome = storage.merge(history) ? "history saved" : "history unchanged";
			} catch (IOException | RuntimeException failure) {
				// STABILITY-002B: the receipt stays exactly "history write failed"; the privacy-safe cause (class name,
				// replace retries; never a path) follows on its own line.
				outcome = WRITE_FAILED;
				cause = AccountHistory.diagnostic(failure);
			}
			String result = outcome, why = cause;
			SwingUtilities.invokeLater(() -> {
				writing = false;
				boolean failed = WRITE_FAILED.equals(result);
				failures = failed ? failures + 1 : 0;
				boolean disposition = failed && failures >= MAX_ROUTINE_FAILURES && !disabled;
				if (disposition) disabled = true;
				if (!retired && store.intelligenceOpen() && !bridge.retired()) {
					receipt.accept(result);
					if (why != null) receipt.accept("history write failure cause (" + why + ")");
					if (disposition) receipt.accept("history disabled for this login after " + failures + " failed writes; saved file left unchanged");
				}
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
		boolean accepted = submit(true, storage -> {
			boolean success = false;
			String cause = null;
			try {
				storage.merge(history);
				success = true;
			} catch (IOException | RuntimeException failure) {
				// Explicit terminal receipt; do not overwrite a damaged record or retry indefinitely.
				cause = AccountHistory.diagnostic(failure);
			} finally { store.intelligenceFinalReceipt(success, cause); }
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

	private boolean submit(boolean terminal, Consumer<HistoryFiles> work) {
		if (files != null) {
			Runnable job = () -> work.accept(files);
			return terminal ? store.submitFinalStorageWork(job) : store.submitStorageWork(job);
		}
		Consumer<java.nio.file.Path> job = dir -> work.accept(new HistoryFiles() {
			@Override public java.util.Optional<AccountHistory> read(String account) throws IOException {
				return AccountHistory.read(dir, account);
			}
			@Override public boolean merge(AccountHistory history) throws IOException { return history.write(dir); }
		});
		return terminal ? store.submitFinalIntelligenceWork(job) : store.submitIntelligenceWork(job);
	}

	private static void requireEdt() {
		if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("history adapter EDT only");
	}
}
