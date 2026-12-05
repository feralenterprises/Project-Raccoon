package com.feralenterprises.raccoon.playtest.r02.panel.friends;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.ArchiveRecord;
import com.feralenterprises.raccoon.playtest.r02.fixture.ArchiveRecord.PetRollBatch;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.Ownership;
import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed;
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

	/** Burrow PetCollection precedence: a positive on any exact variant wins over a listed empty slot. */
	static Evidence<Ownership> ownership(FixtureSnapshot snapshot, String pet, List<Integer> ids) {
		var prior = snapshot.ownership(pet);
		if (prior.status() == EvidenceStatus.NOT_APPLICABLE) return prior;
		Evidence<Ownership> best = prior;
		for (int id : ids) {
			var row = snapshot.collectionItemStatus(id);
			if (!row.hasValue()) continue;
			var value = row.value() ? Ownership.OBTAINED : Ownership.NOT_OBTAINED;
			boolean bestObtained = best.hasValue() && best.value() == Ownership.OBTAINED;
			boolean candidateObtained = value == Ownership.OBTAINED;
			if (bestObtained && !candidateObtained) continue;
			if ((best.hasValue() || best.status() == EvidenceStatus.VERIFIED_ABSENT)
				&& bestObtained == candidateObtained && (!verified(row) || verified(best)
					&& !newer(row, best))) continue;
			best = row.status() == EvidenceStatus.STALE
				? Evidence.stale(value, row.observedAt(), row.source())
				: Evidence.verified(value, row.observedAt(), row.source());
		}
		return best;
	}

	private static boolean newer(Evidence<?> a, Evidence<?> b) {
		return a.observedAt() != null && (b.observedAt() == null || a.observedAt().isAfter(b.observedAt()));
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
		var rate = RATES.stream().filter(r -> r.pet.equals(pet) && r.option.equals(option)).findFirst();
		if (!snapshot.scope().signedIn() || rate.isEmpty()) return "Unknown";
		var skill = snapshot.skill(rate.get().skill);
		int d = verified(skill.level()) && verified(skill.exactXp())
			? rate.get().denominator(skill.level().value(), skill.exactXp().value()) : 0;
		return d > 0 ? String.format(Locale.ROOT, "1 / %,d per eligible action", d) : "Unknown";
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
