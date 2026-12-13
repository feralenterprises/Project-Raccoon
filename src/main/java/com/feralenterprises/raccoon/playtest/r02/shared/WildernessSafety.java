package com.feralenterprises.raccoon.playtest.r02.shared;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import java.util.Locale;
import java.util.Set;

/** Read-only Wilderness policy. Account risk is unavailable until scoped native evidence is published. */
public final class WildernessSafety {
	public static final String WILDERNESS_SLAYER = "slayer-ranged-wilderness";
	private static final Set<String> FIGHTS = Set.of("chaosfanatic", "crazyarchaeologist", "scorpia", "chaoselemental",
		"vetion", "calvarion", "venenatis", "spindel", "callisto", "artio");
	private static final Set<String> STANDARD_CATEGORIES = Set.of("Regular", "Moons", "Demi");

	public enum Exposure { STANDARD, WILDERNESS_FIGHT, WILDERNESS_APPROACH, WILDERNESS_ACTIVITY, UNKNOWN }
	public enum OwnedPlanning { STANDARD_RULES, NEEDS_SCOPED_DEATH_EVIDENCE, ACTIVITY_REFERENCE_ONLY, UNKNOWN_ENCOUNTER }
	public enum Provenance { PINNED_BURROW_BOSS_REGISTRY, R02_ENCOUNTER_CATALOG, PINNED_BURROW_ACTIVITY_POLICY, UNKNOWN }

	public static final class Result {
		public final Exposure exposure;
		public final OwnedPlanning ownedPlanning;
		public final Provenance provenance;
		public final AccountScope scope;
		public final long snapshotRevision;
		public final int snapshotGeneration;

		private Result(FixtureSnapshot snapshot, Exposure exposure, Provenance provenance) {
			this.exposure = exposure;
			this.provenance = provenance;
			this.scope = snapshot.scope();
			this.snapshotRevision = snapshot.revision();
			this.snapshotGeneration = snapshot.generation();
			switch (exposure) {
				case STANDARD: ownedPlanning = OwnedPlanning.STANDARD_RULES; break;
				case WILDERNESS_FIGHT: case WILDERNESS_APPROACH:
					// The player's opt-in plus this account's verified Items Kept on Death captures lift the gate.
					ownedPlanning = gg.feral.burrow.core.WildernessBestInBankPolicy.active()
						? OwnedPlanning.STANDARD_RULES : OwnedPlanning.NEEDS_SCOPED_DEATH_EVIDENCE;
					break;
				case WILDERNESS_ACTIVITY: ownedPlanning = OwnedPlanning.ACTIVITY_REFERENCE_ONLY; break;
				default: ownedPlanning = OwnedPlanning.UNKNOWN_ENCOUNTER;
			}
		}

		public boolean wilderness() {
			return exposure == Exposure.WILDERNESS_FIGHT || exposure == Exposure.WILDERNESS_APPROACH
				|| exposure == Exposure.WILDERNESS_ACTIVITY;
		}

		public boolean matches(FixtureSnapshot snapshot) {
			return scope.equals(snapshot.scope()) && snapshotRevision == snapshot.revision()
				&& snapshotGeneration == snapshot.generation();
		}
	}

	private WildernessSafety() { }

	/** Category is a reviewed catalog fact. Pass null when the source supplies only an encounter identifier. */
	public static Result boss(FixtureSnapshot snapshot, String id, String category) {
		String key = id == null ? "" : id.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
		if (key.equals("kingblackdragon") || key.equals("kbd"))
			return new Result(snapshot, Exposure.WILDERNESS_APPROACH, Provenance.PINNED_BURROW_BOSS_REGISTRY);
		if (FIGHTS.contains(key)) return new Result(snapshot, Exposure.WILDERNESS_FIGHT, Provenance.PINNED_BURROW_BOSS_REGISTRY);
		if ("Wilderness access".equals(category)) return new Result(snapshot, Exposure.WILDERNESS_APPROACH, Provenance.R02_ENCOUNTER_CATALOG);
		if ("Wilderness".equals(category)) return new Result(snapshot, Exposure.WILDERNESS_FIGHT, Provenance.R02_ENCOUNTER_CATALOG);
		if (!key.isEmpty() && STANDARD_CATEGORIES.contains(category == null ? "" : category))
			return new Result(snapshot, Exposure.STANDARD, Provenance.R02_ENCOUNTER_CATALOG);
		return new Result(snapshot, Exposure.UNKNOWN, Provenance.UNKNOWN);
	}

	/** Port of Burrow ActivityOutfitterCatalog's Wilderness ID guard. Unknown activities receive no permission. */
	public static Result activity(FixtureSnapshot snapshot, String id) {
		if (id != null && id.toLowerCase(Locale.ROOT).contains("wilderness"))
			return new Result(snapshot, Exposure.WILDERNESS_ACTIVITY, Provenance.PINNED_BURROW_ACTIVITY_POLICY);
		return new Result(snapshot, Exposure.UNKNOWN, Provenance.UNKNOWN);
	}
}
