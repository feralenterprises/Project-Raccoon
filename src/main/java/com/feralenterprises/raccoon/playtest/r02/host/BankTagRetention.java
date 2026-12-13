package com.feralenterprises.raccoon.playtest.r02.host;

import com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation;
import java.util.Arrays;

/** Pure decisions for an already-owned Best in Bank view. The client supplies the native facts. */
public final class BankTagRetention {
	public static final int PENDING_LIMIT = 50;
	public static final int VERIFYING_LIMIT = 10;

	public enum Decision { MAINTAIN, REPLACE, HOLD_PENDING, HOLD_UNVERIFIED, CLOSE }

	private BankTagRetention() {}

	public static final class Episode {
		private final long authorizationEpoch, lastTick, adoptedRevision;
		private final int pendingTicks, verifyingTicks;
		private final boolean closed;

		/** Begin after an explicit successful open, with the publication actually installed. */
		public Episode(long authorizationEpoch, long tick, long installedRevision) {
			this(authorizationEpoch, tick, installedRevision, 0, 0, false);
		}

		private Episode(long epoch, long tick, long revision, int pending, int verifying, boolean closed) {
			this.authorizationEpoch = epoch;
			this.lastTick = tick;
			this.adoptedRevision = revision;
			this.pendingTicks = pending;
			this.verifyingTicks = verifying;
			this.closed = closed;
		}

		/** Installed is the exact visible slot layout. Qualification is for the current opening and publication. */
		public Step evaluate(long tick, BankPreparation.Publication publication, boolean sameOwnedOpening,
				boolean qualified, int[] installed) {
			if (closed || !sameOwnedOpening || tick < lastTick || publication == null
					|| publication.source != BankPreparation.Source.BEST_IN_BANK
					|| publication.authorizationEpoch != authorizationEpoch || publication.revision < adoptedRevision) {
				return finish(tick, pendingTicks, verifyingTicks, Decision.CLOSE, -1);
			}

			int elapsed = tick == lastTick ? 0 : 1;
			if (!qualified || publication.state == BankPreparation.State.VERIFYING) {
				int verifying = verifyingTicks + elapsed;
				return finish(tick, pendingTicks, verifying,
					verifying >= VERIFYING_LIMIT ? Decision.CLOSE : Decision.HOLD_UNVERIFIED, -1);
			}
			if (publication.state == BankPreparation.State.PENDING) {
				int pending = pendingTicks + elapsed;
				return finish(tick, pending, verifyingTicks, pending >= PENDING_LIMIT ? Decision.CLOSE : Decision.HOLD_PENDING, -1);
			}
			int[] target = publication.preparation.outfit();
			Decision decision = Arrays.equals(installed, target) ? Decision.MAINTAIN : Decision.REPLACE;
			return finish(tick, pendingTicks, verifyingTicks, decision, publication.revision);
		}

		private Step finish(long tick, int pending, int verifying, Decision decision, long candidateRevision) {
			return new Step(decision, new Episode(authorizationEpoch, tick, adoptedRevision, pending, verifying,
				decision == Decision.CLOSE), candidateRevision);
		}
	}

	public static final class Step {
		public final Decision decision;
		public final Episode next;
		private final long candidateRevision;

		private Step(Decision decision, Episode next, long candidateRevision) {
			this.decision = decision;
			this.next = next;
			this.candidateRevision = candidateRevision;
		}

		/** After confirming the same publication and ownership, including after a successful native replacement. */
		public Episode adopted() {
			if (candidateRevision <= next.adoptedRevision) return next;
			return new Episode(next.authorizationEpoch, next.lastTick, candidateRevision, 0, 0, false);
		}
	}
}
