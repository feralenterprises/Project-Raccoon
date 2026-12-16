package com.feralenterprises.raccoon.playtest.r02.shared;

import com.feralenterprises.raccoon.playtest.r02.fixture.EncounterDef;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Account-scoped cumulative odds backed by the playtest combat model. */
@FunctionalInterface
public interface DropOdds {
	DropOdds NONE = (encounter, itemId, kills) -> Optional.empty();

	/** A null item selects the modeled rare-drop set for the encounter. */
	Optional<Result> byKills(String encounter, Integer itemId, long kills);

	static Optional<Result> forAccount(RouteContext context, String encounter, Integer itemId) {
		return forAccount(context, encounter, itemId, false);
	}

	/** Pet attempts require a current game count. Hiscores calibration is insufficient for this view. */
	static Optional<Result> forPetAccount(RouteContext context, String encounter, int itemId) {
		return forAccount(context, encounter, itemId, true);
	}

	private static Optional<Result> forAccount(RouteContext context, String encounter, Integer itemId, boolean inGameOnly) {
		var snapshot = context.snapshot();
		if (!snapshot.scope().signedIn()) return Optional.empty();
		String key = context.registry().encounter(encounter).map(EncounterDef::kcKey).orElse(null);
		if (key == null) return Optional.empty();
		var count = snapshot.officialKc(key);
		if (count.status() != EvidenceStatus.VERIFIED && count.status() != EvidenceStatus.VERIFIED_ZERO)
			return Optional.empty();
		if (inGameOnly && !Set.of("Game chat count", "Personal Collection Log count", "In-game Kill Log page").contains(count.source()))
			return Optional.empty();
		return context.combatAdvisor().dropOdds().byKills(encounter, itemId, count.value());
	}

	/** Bound to the verified KC and exact unconditional table used for the parent result. */
	@FunctionalInterface
	interface Targets {
		List<String> describe(Set<String> selectedKeys, boolean requireAll);
	}

	final class Result {
		public final List<String> keys;
		public final Targets targets;
		public final String byKc;
		public final List<String> includedDrops;
		public final String eligibleRollRate;
		public final String expected;
		public final String nextEligible;
		/** Numerical model probability for a single item; NaN when not provided. */
		public final double probability;

		public Result(String byKc, List<String> includedDrops) {
			this(byKc, includedDrops, "");
		}

		public Result(String byKc, List<String> includedDrops, String eligibleRollRate) {
			this(byKc, includedDrops, eligibleRollRate, List.of(), null);
		}

		public Result(String byKc, List<String> includedDrops, String eligibleRollRate, List<String> keys, Targets targets) {
			this(byKc, includedDrops, eligibleRollRate, keys, targets, "", "");
        }

        public Result(String byKc, List<String> includedDrops, String eligibleRollRate, List<String> keys, Targets targets,
                String expected, String nextEligible) {
            this(byKc, includedDrops, eligibleRollRate, keys, targets, expected, nextEligible, Double.NaN);
        }

        public Result(String byKc, List<String> includedDrops, String eligibleRollRate, List<String> keys, Targets targets,
                String expected, String nextEligible, double probability) {
            this.probability = probability;
            this.expected = expected;
            this.nextEligible = nextEligible;
            this.keys = List.copyOf(keys);
			this.targets = targets;
			this.byKc = byKc;
			this.eligibleRollRate = eligibleRollRate;
			this.includedDrops = List.copyOf(includedDrops);
		}
	}
}
