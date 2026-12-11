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

	final class Result {
		public final String byKc;
		public final List<String> includedDrops;
		public final String eligibleRollRate;
		/** The game item id of each included drop, index-aligned with {@link #includedDrops} (empty when not supplied). */
		public final List<Integer> includedItemIds;

		public Result(String byKc, List<String> includedDrops) {
			this(byKc, includedDrops, "");
		}

		public Result(String byKc, List<String> includedDrops, String eligibleRollRate) {
			this(byKc, includedDrops, eligibleRollRate, List.of());
		}

		public Result(String byKc, List<String> includedDrops, String eligibleRollRate, List<Integer> includedItemIds) {
			this.byKc = byKc;
			this.eligibleRollRate = eligibleRollRate;
			this.includedDrops = List.copyOf(includedDrops);
			this.includedItemIds = includedItemIds.size() == includedDrops.size() ? List.copyOf(includedItemIds) : List.of();
		}
	}
}
