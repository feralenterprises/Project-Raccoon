package com.feralenterprises.raccoon.playtest.r02.combat;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.shared.WildernessSafety.OwnedPlanning;
import com.feralenterprises.raccoon.playtest.r02.shared.WildernessSafety.Result;
import gg.feral.burrow.core.AccountModePreference.Mode;
import gg.feral.burrow.core.WildernessDeathRisk;
import gg.feral.burrow.core.WildernessProtection;
import gg.feral.burrow.deathkeep.DeathKeepCapture;
import gg.feral.burrow.deathkeep.DeathKeepCaptureStore;
import gg.feral.burrow.deathkeep.DeathKeepObservation;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Worker-side adapter for a future authenticated account-intelligence publisher. It reuses Burrow's
 * death model, without setting the donor's process-wide Wilderness Best in Bank switch.
 */
public final class ScopedWildernessRisk {
	private ScopedWildernessRisk() { }

	/**
	 * Testable projection envelope for the dormant adapter. A matching snapshot only fences delivery.
	 * Production use requires PAR-02 to attest the capture's authenticated login and freshness,
	 * and to publish mode, policy settings, carried stock and price provenance with that evidence.
	 */
	public static final class CapturePublication {
		private final AccountScope scope;
		private final int generation;
		private final long revision;
		private final Evidence<List<DeathKeepCapture>> evidence;

		public CapturePublication(FixtureSnapshot snapshot, Evidence<List<DeathKeepCapture>> evidence) {
			scope = snapshot.scope();
			generation = snapshot.generation();
			revision = snapshot.revision();
			this.evidence = evidence.status() == EvidenceStatus.VERIFIED
				? Evidence.verified(List.copyOf(evidence.value()), evidence.observedAt(), evidence.source())
				: evidence;
		}

		private boolean matches(FixtureSnapshot snapshot) {
			return scope.equals(snapshot.scope()) && generation == snapshot.generation() && revision == snapshot.revision();
		}
	}

	public static final class Assessment {
		public final Result encounter;
		public final Instant observedAt;
		public final String source;
		public final Mode mode;
		public final long budgetPerItem;
		public final int assumedKeepSlots;
		public final WildernessProtection.Report protection;
		public final List<WildernessDeathRisk.Line> scenarios;

		private Assessment(Result encounter, Evidence<?> evidence, WildernessDeathRisk risk,
				Map<Integer, Integer> carried, Map<Integer, String> names) {
			this.encounter = encounter;
			observedAt = evidence.observedAt();
			source = evidence.source();
			mode = risk.accountMode();
			budgetPerItem = risk.budgetPerItem();
			assumedKeepSlots = risk.keepCount();
			protection = WildernessProtection.assess(risk, WildernessProtection.DeathScenario.forKeep(assumedKeepSlots),
				carried, names);
			scenarios = List.copyOf(risk.assess(carried, names));
		}
	}

	/**
	 * The caller supplies the capture publication, immutable request inputs and the authenticated RuneLite
	 * identity and runs this off the EDT.
	 * The result describes the requested hypothetical kit, with no permission to recommend it.
	 */
	public static Optional<Assessment> assess(FixtureSnapshot snapshot, Result encounter, long accountHash,
			CapturePublication publication, Mode mode, long budgetPerItem, int assumedKeepSlots,
			Map<Integer, Long> prices, Map<Integer, Integer> carried, Map<Integer, String> names) {
		Evidence<List<DeathKeepCapture>> captures = publication.evidence;
		if (!publication.matches(snapshot) || !encounter.matches(snapshot) || encounter.ownedPlanning != OwnedPlanning.NEEDS_SCOPED_DEATH_EVIDENCE
				|| !snapshot.scope().live() || accountHash == -1 || !LiveObservation.accountKey(accountHash).equals(snapshot.scope().account())
				|| captures.status() != EvidenceStatus.VERIFIED || captures.observedAt() == null || mode == null
				|| budgetPerItem < 0 || assumedKeepSlots < 0 || assumedKeepSlots > 4) return Optional.empty();

		String donorAccount = DeathKeepCaptureStore.accountKey(accountHash);
		List<DeathKeepObservation> observations = new ArrayList<>();
		for (DeathKeepCapture capture : captures.value()) {
			if (capture.context() == null || !donorAccount.equals(capture.context().accountKey())
					|| capture.context().capturedAtMillis() <= 0
					|| Instant.ofEpochMilli(capture.context().capturedAtMillis()).isAfter(captures.observedAt())) return Optional.empty();
			if (capture.state() != DeathKeepCapture.State.COMPLETE) continue;
			DeathKeepCapture.Toggles toggles = capture.toggles();
			if (toggles == null || toggles.skullValue() == null || toggles.protectItem() == null
					|| toggles.wildernessLevel() == null || toggles.pvp() == null || toggles.protectedIds() == null
					|| capture.feeHeader() == null) continue;
			DeathKeepObservation observation = DeathKeepObservation.of(Integer.toString(observations.size()), capture);
			if (observation != null) observations.add(observation);
		}
		WildernessDeathRisk risk = WildernessDeathRisk.fromObservations(observations);
		if (risk == null || risk.ironman() == null || (risk.ironman() == 0) != (mode == Mode.MAIN)) return Optional.empty();
		risk = risk.withAccountMode(mode).withPrices(Map.copyOf(prices)).withKit(budgetPerItem, assumedKeepSlots);
		return Optional.of(new Assessment(encounter, captures, risk, Map.copyOf(carried), Map.copyOf(names)));
	}
}
