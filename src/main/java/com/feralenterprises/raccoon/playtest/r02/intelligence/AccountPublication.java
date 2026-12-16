package com.feralenterprises.raccoon.playtest.r02.intelligence;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** PAR-02.05: one authenticated login and binding generation, bounded producer queue and one consumer.
 * Construct, project and retire on the same consumer thread. No client calls, IO or scheduled tasks. */
public final class AccountPublication {
	static final int MAX_PENDING = 128;
	private final AccountScope scope;
	private final long hash;
	private final int generation;
	private final Thread consumer = Thread.currentThread();
	private final AccountObservationLedger ledger;
	private final Map<String, String> reviewedKills;
	private final Map<Integer, String> reviewedPets;
	private final ArrayDeque<AccountObservation> pending = new ArrayDeque<>();
	private boolean retired, terminalCaptured;

	public AccountPublication(AccountScope scope, long authenticatedHash, int generation,
			Map<String, String> reviewedKills, Map<Integer, String> reviewedPets) {
		this.scope = Objects.requireNonNull(scope);
		this.hash = authenticatedHash;
		this.generation = generation;
		this.ledger = new AccountObservationLedger(scope, authenticatedHash);
		this.reviewedKills = Map.copyOf(reviewedKills);
		this.reviewedPets = Map.copyOf(reviewedPets);
	}

	/** Reject oversized or foreign batches without touching the current login. An authenticated queue overflow
	 * closes live delivery but preserves already accepted deltas for one terminal historical capture. */
	public boolean offer(List<AccountObservation> batch) {
		if (batch.size() > MAX_PENDING) return false;
		List<AccountObservation> copy = List.copyOf(batch);
		if (copy.size() > MAX_PENDING) return false;
		for (AccountObservation row : copy) if (!row.belongsTo(scope, hash)) return false;
		synchronized (this) {
			if (retired) return false;
			if (copy.size() > MAX_PENDING - pending.size()) {
				retired = true;
				return false;
			}
			pending.addAll(copy);
			return true;
		}
	}

	/** Drains at most the bounded queue once and projects into a fresh same-scope builder.
	 * False means the caller must discard the entire builder's intelligence projection. */
	public boolean project(FixtureSnapshot.Builder builder, int bindingGeneration) {
		requireConsumer();
		if (!scope.equals(builder.scope()) || generation != bindingGeneration) return false;
		List<AccountObservation> batch;
		synchronized (this) {
			if (retired) return false;
			batch = List.copyOf(pending);
			pending.clear();
		}
		for (AccountObservation row : batch) ledger.apply(row);
		boolean accepted = QuestDiaryProjection.project(ledger, builder)
			&& ModeSlayerProjection.project(ledger, builder)
			&& LogProjection.project(ledger, builder, reviewedKills, reviewedPets)
			&& CombatAchievementProjection.project(ledger, builder);
		synchronized (this) { return accepted && !retired; }
	}

    com.feralenterprises.raccoon.playtest.r02.fixture.Evidence<?> tearsReadiness() {
        requireConsumer();
        return ledger.rows(AccountObservation.Source.TEARS_READINESS).get("journal");
    }

	/** Immutable in-memory transfer for the existing background account-store worker. */
	public synchronized java.util.Optional<AccountHistory> history() {
		requireConsumer();
		return retired ? java.util.Optional.empty() : java.util.Optional.of(AccountHistory.capture(ledger));
	}

	/** Late asynchronous restore is fenced by the original request's login and binding generation.
	 * The ledger never replaces a live row with an older saved row. */
	public synchronized boolean restore(AccountHistory history, AccountScope requestedScope, int requestedGeneration) {
		requireConsumer();
		if (retired || !scope.equals(requestedScope) || generation != requestedGeneration) return false;
		return history.restore(ledger, hash);
	}

	/** Terminal handoff: fence producers, consume all already accepted deltas, then capture immutable history.
	 * No projection or UI refresh is necessary to save the last accepted observations. */
	public java.util.Optional<AccountHistory> sealForHistory() {
		requireConsumer();
		List<AccountObservation> batch;
		synchronized (this) {
			if (terminalCaptured) return java.util.Optional.empty();
			terminalCaptured = true;
			retired = true;
			batch = List.copyOf(pending);
			pending.clear();
		}
		for (AccountObservation row : batch) ledger.apply(row);
		return java.util.Optional.of(AccountHistory.capture(ledger));
	}

	/** Thread-safe immutable identity check for native producer attachment. */
	public synchronized boolean matches(AccountScope requestedScope, long authenticatedHash) {
		return !retired && scope.equals(requestedScope) && hash == authenticatedHash;
	}

	/** Any thread: close live delivery immediately, retaining accepted observations for terminal capture.
	 * Never touches the consumer-owned ledger or invokes callbacks while holding the monitor. */
	public synchronized void closeProducer() { retired = true; }

	public synchronized boolean retired() { return retired; }

	public synchronized void retire() {
		requireConsumer();
		retired = true;
		terminalCaptured = true;
		pending.clear();
	}

	private void requireConsumer() {
		if (Thread.currentThread() != consumer) throw new IllegalStateException("account publication consumer thread only");
	}
}
