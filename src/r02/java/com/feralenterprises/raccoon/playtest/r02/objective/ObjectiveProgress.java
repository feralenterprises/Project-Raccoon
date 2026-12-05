package com.feralenterprises.raccoon.playtest.r02.objective;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * OBJ-001: one evaluation of one objective against one snapshot. Typed, presentation-free values; panels (Feral Files,
 * Current Activity, later Home) format them. A value that was not observed is null, never zero.
 */
public final class ObjectiveProgress {
	/**
	 * VERIFIED_COMPLETE: every requirement is met by evidence the live client read. RECORDED_COMPLETE: completed earlier
	 * (kept in the ledger). LIKELY_COMPLETE: met only by values saved from an earlier run. IN_PROGRESS: at least one
	 * requirement is known to be unmet. UNKNOWN: not enough evidence to say.
	 */
	public enum Status { VERIFIED_COMPLETE, RECORDED_COMPLETE, LIKELY_COMPLETE, IN_PROGRESS, UNKNOWN }

	/** Per requirement line state. */
	public enum LineState { MET, MET_SAVED, NOT_SEEN, PARTIAL, UNKNOWN }

	/** One requirement or one piece. {@code have}/{@code need} are null when not observed. */
	public static final class Line {
		public final String key, label;
		public final int iconItemId;
		public final LineState state;
		public final Long have, need;
		public final String source;
		public final Instant asOf;
		Line(String key, String label, int iconItemId, LineState state, Long have, Long need, String source, Instant asOf) {
			this.key = key; this.label = label; this.iconItemId = iconItemId; this.state = state; this.have = have; this.need = need;
			this.source = source; this.asOf = asOf;
		}
	}

	/** A resource still to be obtained for the missing pieces: {@code held} counts exchangeable items separately. */
	public static final class Outstanding {
		public final String key, label;
		public final long needed;
		/** Held units and exchangeable items, or null when the containers could not be read. */
		public final Long held, exchangeable;
		public final boolean heldSaved;
		Outstanding(String key, String label, long needed, Long held, Long exchangeable, boolean heldSaved) {
			this.key = key; this.label = label; this.needed = needed; this.held = held; this.exchangeable = exchangeable; this.heldSaved = heldSaved;
		}
		/** Units still to acquire after spending what is held (and exchanging), or null when holdings are unknown. */
		public Long remaining() { return held == null ? null : Math.max(0, needed - held - (exchangeable == null ? 0 : exchangeable)); }
	}

	/**
	 * The current ACT-02 course for a relevant activity, as a whole activity session (the live view carries no session id
	 * or start time, so nothing here is qualified by creation or pauses). Never added into cumulative values; it is
	 * credited only through its archived record, under the ledger's pause rule.
	 */
	public static final class Session {
		public final String activityId;
		public final long laps, agilityXp, treasure, activeSeconds;
		Session(String activityId, long laps, long agilityXp, long treasure, long activeSeconds) {
			this.activityId = activityId; this.laps = laps; this.agilityXp = agilityXp; this.treasure = treasure; this.activeSeconds = activeSeconds;
		}
	}

	/** Credited completed sessions since the objective was created (from the ledger). */
	public static final class Cumulative {
		public final int sessions;
		public final long laps, activeSeconds, agilityXp, treasure;
		/** Experience gained since creation (current verified minus baseline), or null when either is unknown. */
		public final Long xpSinceCreated;
		public final boolean lapsComplete;
		Cumulative(int sessions, long laps, long activeSeconds, long agilityXp, long treasure, Long xpSinceCreated, boolean lapsComplete) {
			this.sessions = sessions; this.laps = laps; this.activeSeconds = activeSeconds; this.agilityXp = agilityXp; this.treasure = treasure;
			this.xpSinceCreated = xpSinceCreated; this.lapsComplete = lapsComplete;
		}
	}

	public final Objective objective;
	public final Status status;
	public final List<Line> lines;
	public final List<Outstanding> outstanding;
	public final Session session;
	public final Cumulative cumulative;
	/** Met lines out of all lines (pieces or targets). */
	public final int met, total;
	/** Estimated seconds to completion, or null with {@link #etaReason}. Always an estimate, never a verified value. */
	public final Long etaSeconds;
	public final String etaReason;
	/** Completion evidence recorded in the ledger, or the evidence that verifies it now; null otherwise. */
	public final String completionEvidence;
	public final Instant completedAt;

	ObjectiveProgress(Objective objective, Status status, List<Line> lines, List<Outstanding> outstanding, Session session,
			Cumulative cumulative, Long etaSeconds, String etaReason, String completionEvidence, Instant completedAt) {
		this.objective = objective;
		this.status = status;
		this.lines = Collections.unmodifiableList(new ArrayList<>(lines));
		this.outstanding = Collections.unmodifiableList(new ArrayList<>(outstanding));
		this.session = session;
		this.cumulative = cumulative;
		int m = 0;
		for (Line l : lines) if (l.state == LineState.MET || l.state == LineState.MET_SAVED) m++;
		this.met = m;
		this.total = lines.size();
		this.etaSeconds = etaSeconds;
		this.etaReason = etaReason;
		this.completionEvidence = completionEvidence;
		this.completedAt = completedAt;
	}

	public boolean complete() { return status == Status.VERIFIED_COMPLETE || status == Status.RECORDED_COMPLETE; }
}
