package com.feralenterprises.raccoon.playtest.r02.objective;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * OBJ-001: what one objective has been credited with, so cumulative progress survives logout, restart and the archive's
 * own retention limit. Immutable. Every contribution is keyed by the producer's own completed-session id (ACT-02's
 * {@code prison_of_raeun-<n>-<hex>}), so a repeated, restored or replayed record is credited at most once. Values are
 * copied from the record as observed; nothing is reconstructed. Pauses are kept as intervals. A session is credited only
 * when its whole known span lies outside every pause (PAR #96 review): the producer gives no lap split, so a session
 * that overlaps a pause, or might (its end is unknown and a pause began after it started), is not credited at all,
 * never in part. A session credited before a later pause keeps its credit.
 */
public final class ObjectiveLedger {
	/** Beyond this, new contributions are refused (and reported), never silently merged. */
	public static final int MAX_CONTRIBUTIONS = 4096;
	public static final ObjectiveLedger EMPTY = new ObjectiveLedger(Map.of(), List.of(), null);

	/** One credited completed session, as the producer archived it. */
	public static final class Contribution {
		public final String recordId, activityKey;
		public final Instant started;
		/** Counts the producer recorded; -1 when the record had no value (never zero by default). */
		public final long laps, activeSeconds;
		public final Map<String, Long> xp;
		public final Map<Integer, Long> items;

		public Contribution(String recordId, String activityKey, Instant started, long laps, long activeSeconds,
				Map<String, Long> xp, Map<Integer, Long> items) {
			if (recordId == null || !recordId.matches("[A-Za-z0-9_.:-]{1,96}")) throw new IllegalArgumentException("record id");
			this.recordId = recordId;
			this.activityKey = Objective.text(activityKey, "activity");
			this.started = Objects.requireNonNull(started);
			if (laps < -1 || activeSeconds < -1) throw new IllegalArgumentException("contribution value");
			this.laps = laps;
			this.activeSeconds = activeSeconds;
			this.xp = Collections.unmodifiableMap(new LinkedHashMap<>(xp));
			this.items = Collections.unmodifiableMap(new LinkedHashMap<>(items));
			this.xp.forEach((k, v) -> { if (v == null || v < 0 || !k.matches("[a-z]{3,16}")) throw new IllegalArgumentException("xp"); });
			this.items.forEach((k, v) -> { if (k == null || k <= 0 || v == null || v < 0) throw new IllegalArgumentException("items"); });
		}

		private List<Object> identity() { return Arrays.asList(recordId, activityKey, started, laps, activeSeconds, xp, items); }
		@Override public boolean equals(Object o) { return o instanceof Contribution && identity().equals(((Contribution) o).identity()); }
		@Override public int hashCode() { return identity().hashCode(); }
	}

	/** A paused interval; {@code to} is null while the pause lasts. */
	public static final class Pause {
		public final Instant from, to;
		public Pause(Instant from, Instant to) {
			this.from = Objects.requireNonNull(from);
			if (to != null && to.isBefore(from)) throw new IllegalArgumentException("pause order");
			this.to = to;
		}
		boolean covers(Instant t) { return !t.isBefore(from) && (to == null || t.isBefore(to)); }
		@Override public boolean equals(Object o) { return o instanceof Pause && from.equals(((Pause) o).from) && Objects.equals(to, ((Pause) o).to); }
		@Override public int hashCode() { return Objects.hash(from, to); }
	}

	/** The verified evidence that completed the objective, kept even after those items leave observation. */
	public static final class Completion {
		public final Instant at;
		public final String evidence;
		public Completion(Instant at, String evidence) {
			this.at = Objects.requireNonNull(at);
			this.evidence = Objective.text(evidence, "completion evidence");
		}
		@Override public boolean equals(Object o) { return o instanceof Completion && at.equals(((Completion) o).at) && evidence.equals(((Completion) o).evidence); }
		@Override public int hashCode() { return Objects.hash(at, evidence); }
	}

	public final Map<String, Contribution> contributions;
	public final List<Pause> pauses;
	public final Completion completion;

	public ObjectiveLedger(Map<String, Contribution> contributions, List<Pause> pauses, Completion completion) {
		if (contributions.size() > MAX_CONTRIBUTIONS) throw new IllegalArgumentException("too many contributions");
		contributions.forEach((k, v) -> { if (!k.equals(v.recordId)) throw new IllegalArgumentException("contribution key"); });
		this.contributions = Collections.unmodifiableMap(new LinkedHashMap<>(contributions));
		this.pauses = Collections.unmodifiableList(new ArrayList<>(pauses));
		this.completion = completion;
	}

	public boolean credited(String recordId) { return contributions.containsKey(recordId); }
	public boolean full() { return contributions.size() >= MAX_CONTRIBUTIONS; }

	/** True when a session starting at {@code t} may be credited (not before creation, not inside a pause). */
	public boolean creditable(Instant created, Instant t) { return creditable(created, t, t, null); }

	/**
	 * Conservative crossing rule. {@code earliestEnd} is the earliest instant the session can have ended (start plus its
	 * active time: active time never exceeds wall time); {@code knownEnd} is its end when the producer recorded elapsed
	 * wall time, else null. Credited only when it started at or after creation and, for every pause, the pause had ended
	 * by the start or provably began at or after the end. Unknown stays uncredited; nothing is split.
	 */
	public boolean creditable(Instant created, Instant start, Instant earliestEnd, Instant knownEnd) {
		if (start.isBefore(created)) return false;
		for (Pause p : pauses) {
			if (p.to != null && !p.to.isAfter(start)) continue;           // pause over before the session began
			if (p.covers(start)) return false;                            // started while paused
			if (p.from.isBefore(earliestEnd)) return false;               // still running when the pause began
			if (knownEnd == null || p.from.isBefore(knownEnd)) return false; // cannot show it ended before the pause
		}
		return true;
	}

	/** Idempotent: a record already credited (by id) leaves the ledger unchanged. */
	public ObjectiveLedger credit(Contribution c) {
		if (credited(c.recordId) || full()) return this;
		Map<String, Contribution> next = new LinkedHashMap<>(contributions);
		next.put(c.recordId, c);
		return new ObjectiveLedger(next, pauses, completion);
	}

	public ObjectiveLedger paused(Instant at) {
		if (!pauses.isEmpty() && pauses.get(pauses.size() - 1).to == null) return this;
		List<Pause> next = new ArrayList<>(pauses);
		next.add(new Pause(at, null));
		return new ObjectiveLedger(contributions, next, completion);
	}

	public ObjectiveLedger resumed(Instant at) {
		if (pauses.isEmpty() || pauses.get(pauses.size() - 1).to != null) return this;
		List<Pause> next = new ArrayList<>(pauses);
		Pause open = next.remove(next.size() - 1);
		next.add(new Pause(open.from, at.isBefore(open.from) ? open.from : at));
		return new ObjectiveLedger(contributions, next, completion);
	}

	/** Recorded once; a later verification never moves the completion time. */
	public ObjectiveLedger completed(Completion c) {
		return completion != null ? this : new ObjectiveLedger(contributions, pauses, Objects.requireNonNull(c));
	}

	/** Sum over credited contributions; -1 values are skipped and reported through {@link #complete(String)}. */
	public long total(String what, String key) {
		long n = 0;
		for (Contribution c : contributions.values()) {
			switch (what) {
				case "laps": if (c.laps > 0) n += c.laps; break;
				case "active": if (c.activeSeconds > 0) n += c.activeSeconds; break;
				case "xp": n += c.xp.getOrDefault(key, 0L); break;
				case "item": n += c.items.getOrDefault(Integer.parseInt(key), 0L); break;
				default: throw new IllegalArgumentException(what);
			}
		}
		return n;
	}

	/** True when every credited record carried {@code what} (laps or active time); otherwise the total is a lower bound. */
	public boolean complete(String what) {
		for (Contribution c : contributions.values()) if (("laps".equals(what) ? c.laps : c.activeSeconds) < 0) return false;
		return true;
	}

	@Override public boolean equals(Object o) {
		return o instanceof ObjectiveLedger && contributions.equals(((ObjectiveLedger) o).contributions)
			&& pauses.equals(((ObjectiveLedger) o).pauses) && Objects.equals(completion, ((ObjectiveLedger) o).completion);
	}
	@Override public int hashCode() { return Objects.hash(contributions, pauses, completion); }
}
