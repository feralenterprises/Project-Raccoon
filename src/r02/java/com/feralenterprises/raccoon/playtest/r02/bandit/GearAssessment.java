package com.feralenterprises.raccoon.playtest.r02.bandit;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import java.util.List;
import java.util.Objects;

/** Result supplied by an existing account-aware Outfitter/Best in Bank evaluator. */
public final class GearAssessment {
	public enum Readiness { READY, BLOCKED }

	private final AccountScope scope;
	private final int generation;
	private final long revision;
	private final String encounter;
	private final Evidence<Readiness> readiness;
	private final List<String> reasons;

	public GearAssessment(AccountScope scope, int generation, long revision, String encounter,
		Evidence<Readiness> readiness, List<String> reasons) {
		this.scope = Objects.requireNonNull(scope);
		this.generation = generation;
		this.revision = revision;
		this.encounter = Objects.requireNonNull(encounter);
		this.readiness = Objects.requireNonNull(readiness);
		this.reasons = List.copyOf(reasons);
	}

	boolean matches(FixtureSnapshot snapshot, String key) {
		return encounter.equals(key) && scope.equals(snapshot.scope()) && generation == snapshot.generation() && revision == snapshot.revision();
	}

	Evidence<Readiness> readiness() { return readiness; }
	List<String> reasons() { return reasons; }
}
