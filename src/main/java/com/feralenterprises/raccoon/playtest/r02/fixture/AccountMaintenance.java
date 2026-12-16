package com.feralenterprises.raccoon.playtest.r02.fixture;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;

/** Optional account observations from Central Account Intelligence, with independent claim and unlock evidence. */
public final class AccountMaintenance {
	public static final AccountMaintenance UNKNOWN = new AccountMaintenance(Map.of(),
		Evidence.unknown(), Evidence.unknown(), Evidence.unknown());

	public enum Benefit { BATTLESTAVES, FLAX, WILDERNESS_RUNES, TEARS_OF_GUTHIX }
	public enum Confidence { VERIFIED, ESTIMATED, MANUALLY_CONFIRMED, SAVED }
	public enum Status { AVAILABLE, CLAIMED, COOLDOWN, INELIGIBLE }

	public static final class Claim {
		public final Confidence confidence;
		public final Status status;
		public final Instant observedAt, validUntil, nextCheck;
		public final String evidence;

		public Claim(Confidence confidence, Status status, Instant observedAt, Instant validUntil, Instant nextCheck,
				String evidence) {
			this.confidence = Objects.requireNonNull(confidence);
			this.status = Objects.requireNonNull(status);
			this.observedAt = Objects.requireNonNull(observedAt);
			this.validUntil = Objects.requireNonNull(validUntil);
			if (!validUntil.isAfter(observedAt)) throw new IllegalArgumentException("claim validity");
			this.nextCheck = nextCheck;
			this.evidence = Objects.requireNonNull(evidence);
		}
	}

	private final Map<Benefit, Claim> claims;
	public final Evidence<Long> coffer;
	public final Evidence<Integer> approval;
	public final Evidence<Boolean> reducedYield;
	public final boolean kingdomEstimated;

	public AccountMaintenance(Map<Benefit, Claim> claims, Evidence<Long> coffer, Evidence<Integer> approval,
			Evidence<Boolean> reducedYield) {
		this(claims, coffer, approval, reducedYield, false);
	}

	public AccountMaintenance(Map<Benefit, Claim> claims, Evidence<Long> coffer, Evidence<Integer> approval,
			Evidence<Boolean> reducedYield, boolean kingdomEstimated) {
		this.kingdomEstimated = kingdomEstimated;
		this.claims = Map.copyOf(claims);
		this.coffer = Objects.requireNonNull(coffer);
		this.approval = Objects.requireNonNull(approval);
		this.reducedYield = Objects.requireNonNull(reducedYield);
	}

	public Claim claim(Benefit benefit) { return claims.get(benefit); }
}
