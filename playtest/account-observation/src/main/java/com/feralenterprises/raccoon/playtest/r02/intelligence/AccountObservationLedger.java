package com.feralenterprises.raccoon.playtest.r02.intelligence;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.intelligence.AccountObservation.Source;
import com.feralenterprises.raccoon.playtest.r02.intelligence.AccountObservation.State;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/** Optional single-consumer accumulator. The caller owns persistence and supplies trusted account keys. */
public final class AccountObservationLedger {
	private final AccountScope scope;
	private final long accountHash;
	private final Map<Source, SourceRows> sources = new EnumMap<>(Source.class);

	public AccountObservationLedger(AccountScope scope, long authenticatedHash) {
		if (authenticatedHash == -1 || !scope.live() || !scope.account().equals(LiveObservation.accountKey(authenticatedHash))) {
			throw new IllegalArgumentException("A matching authenticated live account is required");
		}
		this.scope = scope;
		this.accountHash = authenticatedHash;
	}

	/** Restore a trusted same-account record as stale. Late history cannot replace live evidence. */
	public boolean restore(long verifiedRecordAccount, Source source, Map<String, Evidence<?>> savedRows) {
		if (accountHash != verifiedRecordAccount) return false;
		SourceRows current = bucket(source);
		if (source == Source.COLLECTION_LOG_FULL && current.rows.containsKey("full:listed")) return true;
		for (Map.Entry<String, Evidence<?>> entry : savedRows.entrySet()) {
			Evidence<?> value = entry.getValue();
			if (value.hasValue() && value.observedAt() != null && value.source() != null) {
				current.rows.putIfAbsent(entry.getKey(), stale(value));
			}
		}
		return true;
	}

	/** Apply only on the account-cache consumer. Each successful row replaces only the matching key. */
	public boolean apply(AccountObservation observation) {
		if (!observation.belongsTo(scope, accountHash)) return false;
		SourceRows current = bucket(observation.source());
		if (observation.sequence() <= current.sequence) return false;
		current.sequence = observation.sequence();
		current.state = observation.state();
		if (observation.source() == Source.COLLECTION_LOG_FULL && current.state == State.VERIFIED) current.rows.clear();
		if (current.state == State.STALE) current.rows.replaceAll((key, value) -> stale(value));
		for (String key : observation.unread()) {
			current.rows.computeIfPresent(key, (id, old) -> stale(old));
		}
		current.rows.putAll(observation.rows());
		return true;
	}

	/** Scope fence for a same-consumer projection into the canonical snapshot builder. */
	public AccountScope scope() { return scope; }

	public State state(Source source) {
		SourceRows current = sources.get(source);
		if (current == null || (current.state == State.STALE && current.rows.isEmpty())) return State.UNAVAILABLE;
		if (current.state == State.UNAVAILABLE && !current.rows.isEmpty()) return State.STALE;
		return current.state;
	}

	public Map<String, Evidence<?>> rows(Source source) {
		SourceRows current = sources.get(source);
		return current == null ? Map.of() : Map.copyOf(current.rows);
	}

	private SourceRows bucket(Source source) {
		return sources.computeIfAbsent(Objects.requireNonNull(source), ignored -> new SourceRows());
	}

	private static Evidence<?> stale(Evidence<?> value) {
		return Evidence.stale(value.value(), value.observedAt(), value.source());
	}

	private static final class SourceRows {
		private final Map<String, Evidence<?>> rows = new HashMap<>();
		private State state = State.UNAVAILABLE;
		private long sequence;
	}
}
