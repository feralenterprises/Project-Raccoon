package com.feralenterprises.raccoon.playtest.r02.panel.friends;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.ArchiveRecord;
import com.feralenterprises.raccoon.playtest.r02.fixture.ArchiveRecord.PetRollBatch;
import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.Ownership;
import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.Objects;
import java.util.OptionalLong;

/** Read-side projection of Central Intelligence and the session archive. */
final class PetHuntEvidence {
	static final String SQUIRREL = "giant_squirrel";
	private static final String RAEUN = "prison_of_raeun";
	private static final Map<Integer, Integer> ORDINARY_AXES = Map.of(1351, 1, 1349, 1, 1353, 6, 1361, 11,
		1355, 21, 1357, 31, 1359, 41, 6739, 61);

	// Burrow 67b7d848, PetRates.java. Keep the source rate versions with the captured levels.
	static final List<Rate> RATES = List.of(
		new Rate("beaver", "beaver.willow", "beaver-willow-v1", "Willow trees", "woodcutting", 30, 289286),
		new Rate("beaver", "beaver.yew", "beaver-yew-v1", "Yew trees", "woodcutting", 60, 145013),
		new Rate("heron", "heron.fly.trout", "heron-trout-salmon-v1", "Fly fishing", "fishing", 20, 923616),
		new Rate("heron", "heron.fly.salmon", "heron-trout-salmon-v1", "Fly fishing", "fishing", 30, 923616),
		new Rate("rocky", "rocky.fruit_stall", "rocky-fruit-stall-v1", "Fruit stall", "thieving", 25, 124066),
		new Rate("rocky", "rocky.seed_stall", "rocky-seed-stall-v1", "Seed stall", "thieving", 27, 36490));

	private PetHuntEvidence() { }

	static boolean verified(Evidence<?> evidence) {
		return evidence.status() == EvidenceStatus.VERIFIED || evidence.status() == EvidenceStatus.VERIFIED_ZERO;
	}

	/** Positive variant evidence wins. Only game-read collection slots can establish absence. */
	static Evidence<Ownership> ownership(FixtureSnapshot snapshot, String pet, List<Integer> ids) {
		if (!snapshot.scope().signedIn()) return Evidence.unknown();
		Evidence<Ownership> best = snapshot.ownership(pet);
		if (best.status() == EvidenceStatus.NOT_APPLICABLE) return best;
		var allPets = snapshot.collectionPages().getOrDefault("all pets", Map.of());
		var skillingPets = snapshot.collectionPages().getOrDefault("skilling pets", Map.of());
		Instant newestNotice = snapshot.collectionUnlockNames().values().stream()
			.map(Evidence::observedAt).filter(Objects::nonNull).max(Instant::compareTo).orElse(null);
		for (int id : ids) {
			best = prefer(best, snapshot.collectionItemStatus(id), newestNotice);
			best = prefer(best, allPets.get(id), newestNotice);
			best = prefer(best, skillingPets.get(id), newestNotice);
		}
		return best;
	}

	private static Evidence<Ownership> prefer(Evidence<Ownership> best, Evidence<Boolean> row, Instant newestNotice) {
		if (row == null || !row.hasValue() || row.observedAt() == null) return best;
		var value = row.value() ? Ownership.OBTAINED : Ownership.NOT_OBTAINED;
		boolean fresh = verified(row) && (row.value() || newestNotice == null || row.observedAt().isAfter(newestNotice));
		if (best.hasValue() || best.status() == EvidenceStatus.VERIFIED_ABSENT) {
			boolean obtained = best.hasValue() && best.value() == Ownership.OBTAINED;
			if (obtained && !row.value()) return best;
			if (obtained == row.value()) {
				boolean bestFresh = verified(best) || best.status() == EvidenceStatus.VERIFIED_ABSENT;
				if (bestFresh && !fresh || bestFresh == fresh && best.observedAt() != null
					&& !row.observedAt().isAfter(best.observedAt())) return best;
			}
		}
		return fresh ? Evidence.verified(value, row.observedAt(), row.source())
			: Evidence.stale(value, row.observedAt(), row.source());
	}

	static OptionalLong liveLaps(AccountScope scope, ActivityFeed.View live) {
		if (scope.live() && live != null && scope.account().equals(live.account)
			&& RAEUN.equals(live.activityId) && live.course != null && live.course.laps > 0)
			return OptionalLong.of(live.course.laps);
		return OptionalLong.empty();
	}

	static PetHuntEvidence.Progress progress(FixtureSnapshot snapshot, String pet) {
		if (!snapshot.scope().signedIn() || !verified(snapshot.archiveAvailable()) || !Boolean.TRUE.equals(snapshot.archiveAvailable().value())) return new Progress(0, 0, false, 0);
		Map<List<String>, Attempt> byId = new HashMap<>();
		boolean conflict = false;
		for (ArchiveRecord row : snapshot.archive()) {
			if (row.kind() != ArchiveRecord.Kind.SKILLING) continue;
			if (SQUIRREL.equals(pet) && RAEUN.equals(row.activityKey()) && "Laps".equals(row.unitLabel())
				&& verified(row.count()) && row.count().value() >= 0) {
				conflict |= add(byId, List.of(row.id()), new Attempt(row.count().value(), 0, null));
			}
			for (PetRollBatch batch : row.petRolls()) {
				if (!pet.equals(batch.pet)) continue;
				// Ræun has one archived authority for laps. A pet batch cannot add those course rows again.
				if (SQUIRREL.equals(pet) && RAEUN.equals(row.activityKey())) continue;
				var rate = RATES.stream().filter(r -> r.pet.equals(pet) && r.method.equals(batch.method)
					&& r.version.equals(batch.rateVersion)).findFirst();
				int denominator = rate.map(r -> r.denominator(batch.level, batch.skillXp)).orElse(0);
				conflict |= add(byId, List.of(row.id(), batch.id), new Attempt(batch.rolls, denominator, batch));
			}
		}
		if (conflict) return new Progress(0, 0, false, 0);
		long recorded = 0, rated = 0;
		double logNone = 0;
		for (Attempt attempt : byId.values()) {
			if (Long.MAX_VALUE - recorded < attempt.count) return new Progress(0, 0, false, 0);
			recorded += attempt.count;
			if (attempt.denominator == 0) continue;
			rated += attempt.count;
			// Burrow ObservedPetChance: multiply the no-drop probabilities in log space.
			logNone += attempt.count * Math.log1p(-1.0 / attempt.denominator);
		}
		return new Progress(recorded, rated, !byId.isEmpty(), -Math.expm1(logNone));
	}

	private static boolean add(Map<List<String>, Attempt> byId, List<String> id, Attempt candidate) {
		Attempt prior = byId.putIfAbsent(id, candidate);
		return prior != null && !prior.sameEvidence(candidate);
	}

	static final class Progress {
		final long recorded, rated;
		final boolean observed;
		private final double chance;

		Progress(long recorded, long rated, boolean observed, double chance) {
			this.recorded = recorded;
			this.rated = rated;
			this.observed = observed;
			this.chance = chance;
		}

		OptionalDouble chance() {
			return observed && recorded == rated ? OptionalDouble.of(chance) : OptionalDouble.empty();
		}
	}

	private static final class Attempt {
		final long count;
		final int denominator;
		final PetRollBatch batch;

		Attempt(long count, int denominator, PetRollBatch batch) {
			this.count = count;
			this.denominator = denominator;
			this.batch = batch;
		}

		boolean sameEvidence(Attempt other) {
			if (count != other.count || denominator != other.denominator) return false;
			if (batch == null || other.batch == null) return batch == other.batch;
			return batch.level == other.batch.level && batch.skillXp == other.batch.skillXp
				&& Objects.equals(batch.method, other.batch.method) && Objects.equals(batch.rateVersion, other.batch.rateVersion);
		}
	}

	static String nextRate(FixtureSnapshot snapshot, String pet, String option) {
		var rate = rateForOption(pet, option);
		if (!snapshot.scope().signedIn() || rate.isEmpty()) return "Unknown";
		var skill = snapshot.skill(rate.get().skill);
		int d = verified(skill.level()) && verified(skill.exactXp())
			? rate.get().denominator(skill.level().value(), skill.exactXp().value()) : 0;
		return d > 0 ? String.format(Locale.ROOT, "1 / %,d per eligible action", d) : "Unknown";
	}

	private static java.util.Optional<Rate> rateForOption(String pet, String option) {
		return RATES.stream().filter(r -> r.pet.equals(pet) && r.option.equals(option)).findFirst();
	}

	/** The known requirements for the frozen ordinary methods. Worn/carried evidence is current only. */
	static String access(FixtureSnapshot snapshot, String pet, String option) {
		var rate = rateForOption(pet, option);
		if (!snapshot.scope().live() || rate.isEmpty()) return "Unconfirmed";
		var world = snapshot.membersWorld();
		var level = snapshot.skill(rate.get().skill).level();
		if (verified(world) && !world.value()) return "Members world required";
		if (verified(level) && level.value() < rate.get().minimum) return "Needs " + rate.get().minimum + " base " + rate.get().skill;
		if (!verified(world) || !verified(level) || !verified(snapshot.accountType())) return "Current account requirements unconfirmed";
		var carried = snapshot.container(Container.INVENTORY);
		var worn = snapshot.container(Container.EQUIPMENT);
		if ("heron".equals(pet)) {
			if (carried.state() != ContainerState.CURRENT) return "Rod and feathers unconfirmed";
			if (!carried.items().containsKey(309) || !carried.items().containsKey(314)) return "Carry a fly fishing rod and feathers";
			return level.value() >= 30 ? "Requirements met for trout and salmon" : "Requirements met for trout";
		}
		if ("beaver".equals(pet)) {
			if (!ordinaryAxe(carried, level.value()) && !ordinaryAxe(worn, level.value()))
				return "Usable ordinary axe unconfirmed";
		}
		return "Known requirements met";
	}

	private static boolean ordinaryAxe(ContainerObservation items, int level) {
		if (items.state() != ContainerState.CURRENT) return false;
		// Ordinary axes from pinned RuneLite ItemID; thresholds from the Beaver pilot's ordinary method.
		return items.items().keySet().stream().anyMatch(id -> ORDINARY_AXES.getOrDefault(id, 100) <= level);
	}

	static final class Rate {
		final String pet, method, version, option, skill;
		private final int minimum, base;

		Rate(String pet, String method, String version, String option, String skill, int minimum, int base) {
			this.pet = pet;
			this.method = method;
			this.version = version;
			this.option = option;
			this.skill = skill;
			this.minimum = minimum;
			this.base = base;
		}

		int denominator(int level, long xp) {
			return level < minimum || xp < 0 || xp >= 200_000_000L ? 0 : base - 25 * Math.min(99, level);
		}
	}
}
