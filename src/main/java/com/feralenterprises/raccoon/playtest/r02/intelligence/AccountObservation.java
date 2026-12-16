package com.feralenterprises.raccoon.playtest.r02.intelligence;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import java.time.Instant;
import java.util.Map;
import java.util.Set;

/** An immutable delta for one authenticated account, login epoch and source. */
public final class AccountObservation {
	public enum Source { ACCOUNT_TYPE, QUESTS, DIARIES, SLAYER, COLLECTION_LOG, OFFICIAL_KC, HISCORE_KC, MANUAL_KC, COMBAT_ACHIEVEMENTS, COLLECTION_LOG_FULL, COLLECTION_LOG_SYNC,
		/** The active spellbook: current-only evidence, never written to the account history. */
		SPELLBOOK, TEARS_READINESS }
	public enum State { VERIFIED, INCOMPLETE, STALE, UNAVAILABLE }

	private final AccountScope scope;
	private final long accountHash;
	private final Source source;
	private final State state;
	private final long sequence;
	private final Instant observedAt;
	private final Map<String, Evidence<?>> rows;
	private final Set<String> unread;

	AccountObservation(AccountScope scope, long accountHash, Source source, State state, long sequence, Instant observedAt,
		Map<String, Evidence<?>> rows, Set<String> unread) {
		this.scope = scope;
		this.accountHash = accountHash;
		this.source = source;
		this.state = state;
		this.sequence = sequence;
		this.observedAt = observedAt;
		this.rows = Map.copyOf(rows);
		this.unread = Set.copyOf(unread);
	}

	boolean belongsTo(AccountScope active, long authenticatedHash) {
		return accountHash == authenticatedHash && scope.equals(active);
	}

	public AccountScope scope() { return scope; }
	public Source source() { return source; }
	public State state() { return state; }
	public long sequence() { return sequence; }
	public Instant observedAt() { return observedAt; }
	public Map<String, Evidence<?>> rows() { return rows; }
	/** A read was attempted for these keys, but no value could be confirmed. */
	public Set<String> unread() { return unread; }
}
