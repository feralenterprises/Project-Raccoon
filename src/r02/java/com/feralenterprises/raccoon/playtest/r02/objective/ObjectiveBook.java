package com.feralenterprises.raccoon.playtest.r02.objective;

import com.feralenterprises.raccoon.playtest.r02.fixture.ArchiveRecord;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.objective.Objective.State;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * OBJ-001: every objective of one account with its ledger. Immutable; each operation returns the next book (or the same
 * instance when nothing changed, so callers can skip a write). Objectives belong to the account, not to a login, an
 * activity session or a world: nothing here resets on logout, banking, hopping or restart.
 */
public final class ObjectiveBook {
	/** Open and closed objectives kept per account; creating beyond this is refused. */
	public static final int MAX_OBJECTIVES = 64;

	public final String account;
	public final List<Objective> objectives;
	public final Map<String, ObjectiveLedger> ledgers;

	public ObjectiveBook(String account, List<Objective> objectives, Map<String, ObjectiveLedger> ledgers) {
		if (account == null || !account.matches("(live-[0-9a-f]{12}|[A-Z])")) throw new IllegalArgumentException("account");
		if (objectives.size() > MAX_OBJECTIVES) throw new IllegalArgumentException("too many objectives");
		this.account = account;
		this.objectives = Collections.unmodifiableList(new ArrayList<>(objectives));
		Map<String, ObjectiveLedger> l = new LinkedHashMap<>();
		for (Objective o : objectives) {
			if (l.containsKey(o.id)) throw new IllegalArgumentException("duplicate objective");
			l.put(o.id, ledgers.getOrDefault(o.id, ObjectiveLedger.EMPTY));
		}
		this.ledgers = Collections.unmodifiableMap(l);
	}

	public static ObjectiveBook empty(String account) { return new ObjectiveBook(account, List.of(), Map.of()); }

	public Objective find(String id) {
		for (Objective o : objectives) if (o.id.equals(id)) return o;
		return null;
	}

	public ObjectiveLedger ledger(String id) { return ledgers.getOrDefault(id, ObjectiveLedger.EMPTY); }

	public boolean full() { return objectives.size() >= MAX_OBJECTIVES; }

	/** Adds a new objective; the same id twice is a no-op (a replayed create never duplicates). */
	public ObjectiveBook add(Objective o) {
		if (find(o.id) != null || full()) return this;
		List<Objective> next = new ArrayList<>(objectives);
		next.add(o);
		return new ObjectiveBook(account, next, ledgers);
	}

	/** Player lifecycle: pause, resume or archive. COMPLETED is set only by {@link #observe}. */
	public ObjectiveBook setState(String id, State to, Instant now) {
		Objective o = find(id);
		if (o == null || o.state == to || to == State.COMPLETED) return this;
		if (o.goal != null) throw new IllegalArgumentException("use the personal goal lifecycle");
		if (to == State.ENDED_INCOMPLETE || to == State.ABANDONED) return this;
		if (o.state == State.ARCHIVED) return this;
		if (o.state == State.COMPLETED && to != State.ARCHIVED) return this;
		ObjectiveLedger ledger = ledger(id);
		if (to == State.PAUSED) ledger = ledger.paused(now);
		if (o.state == State.PAUSED && to != State.PAUSED) ledger = ledger.resumed(now);
		return replace(o.withState(to, now), ledger);
	}

	/**
	 * Credits newly archived relevant sessions and records verified completion. Idempotent: observing the same snapshot
	 * again, or a restored or replayed archive, returns this same instance. Paused, completed and archived objectives are
	 * not credited; a session that overlaps a pause (or cannot be shown not to) is never credited, now or later.
	 */
	public ObjectiveBook observe(FixtureSnapshot snapshot, Instant now) {
		if (snapshot == null || !account.equals(snapshot.scope().account())) return this;
		ObjectiveBook book = this;
		for (Objective o : objectives) {
			if (o.goal != null) {
				if (o.state == State.ACTIVE || o.state == State.ENDED_INCOMPLETE) book = book.observeGoal(o, snapshot, now);
				continue;
			}
			if (o.state != State.ACTIVE) continue;
			ObjectiveLedger ledger = book.ledger(o.id);
			for (ArchiveRecord r : snapshot.archive()) {
				if (!o.relevantTo(r.activityKey()) || ledger.credited(r.id()) || r.started() == null) continue;
				if (!ledger.creditable(o.createdAt, r.started(), earliestEnd(r), knownEnd(r))) continue;
				ledger = ledger.credit(contribution(r));
			}
			ObjectiveProgress p = ObjectiveEvaluator.evaluate(o, ledger, snapshot, null);
			Objective next = o;
			if (p.status == ObjectiveProgress.Status.VERIFIED_COMPLETE) {
				ledger = ledger.completed(new ObjectiveLedger.Completion(now, ObjectiveEvaluator.completionEvidence(o, p.lines)));
				next = o.withState(State.COMPLETED, now);
			}
			if (next != o || !ledger.equals(book.ledger(o.id))) book = book.replace(next, ledger);
		}
		return book;
	}

	ObjectiveBook changeGoalState(Objective o, State next, FixtureSnapshot snapshot, Instant now) {
		if (o.state == next) return this;
		if (o.state == State.COMPLETED && next == State.ARCHIVED) return replace(o.withState(next, now), ledger(o.id));
		if (!o.state.open()) return this;
		if (next == State.ABANDONED) return replace(o.withState(next, now), ledger(o.id));
		if (o.goal.scope != PersonalGoal.Scope.PERSISTENT) return this;
		if (next == State.PAUSED) return replace(o.withState(next, now), ledger(o.id));
		if (o.state == State.PAUSED && next == State.ACTIVE) {
			PersonalGoal rebased = o.goal.rebase(o.requirements.get(0).key, snapshot);
			return replace(o.withGoal(rebased).withState(next, now), ledger(o.id)).observe(snapshot, now);
		}
		return this;
	}

	ObjectiveBook endLogin(Instant now) {
		ObjectiveBook book = this;
		for (Objective o : objectives) {
			if (o.state.open() && o.goal != null && o.goal.scope == PersonalGoal.Scope.LOGIN_SESSION)
				book = book.replace(o.withState(State.ENDED_INCOMPLETE, now), ledger(o.id));
		}
		return book;
	}

	private ObjectiveBook observeGoal(Objective o, FixtureSnapshot snapshot, Instant now) {
		ObjectiveLedger ledger = ledger(o.id);
		Objective.Requirement target = o.requirements.get(0);
		boolean ended = o.state == State.ENDED_INCOMPLETE || o.goal.ended(snapshot);
		PersonalGoal observed = o.goal.reconcileLogin(target.key, snapshot, ended ? o.createdAt : o.stateAt);
		Objective next = observed == o.goal ? o : o.withGoal(observed);
		if (observed.progress >= target.target && observed.verifiedAt != null)
			return completeGoal(next, ledger, snapshot, observed != o.goal ? observed.verifiedAt : now);
		if (ended) {
			if (o.state == State.ACTIVE) next = next.withState(State.ENDED_INCOMPLETE, now);
			return next == o ? this : replace(next, ledger);
		}
		// Let the previous login's ordered archive handoff land before advancing to the next login UUID.
		ArchiveRecord live = PersonalGoal.login(snapshot);
		if (observed.metric != PersonalGoal.Metric.SKILL_LEVEL && observed.loginId != null && live != null
			&& !observed.loginId.equals(live.id()) && snapshot.archiveAvailable().status() != EvidenceStatus.VERIFIED
			&& now.isBefore(live.started().plusSeconds(10)))
			return next == o ? this : replace(next, ledger);
		PersonalGoal updated = observed.observe(target.key, snapshot, o.stateAt);
		if (updated != observed) next = next.withGoal(updated);
		if (updated.progress >= target.target && updated.verifiedAt != null) return completeGoal(next, ledger, snapshot, now);
		return next == o ? this : replace(next, ledger);
	}

	private ObjectiveBook completeGoal(Objective o, ObjectiveLedger ledger, FixtureSnapshot snapshot, Instant at) {
		ObjectiveProgress p = ObjectiveEvaluator.evaluate(o, ledger, snapshot, null);
		String evidence = ObjectiveEvaluator.completionEvidence(o, p.lines);
		return replace(o.withState(State.COMPLETED, at), ledger.completed(new ObjectiveLedger.Completion(at, evidence)));
	}

	/** Start plus recorded active time (a lower bound of the end: active time never exceeds wall time). */
	static Instant earliestEnd(ArchiveRecord r) {
		Evidence<java.time.Duration> active = r.activeTime();
		return active.hasValue() && !active.value().isNegative() ? r.started().plus(active.value()) : r.started();
	}

	/** Start plus recorded elapsed wall time, or null when the producer did not record it (ACT-02 Ræun courses). */
	static Instant knownEnd(ArchiveRecord r) {
		Evidence<java.time.Duration> elapsed = r.elapsedTime();
		return elapsed.status() == EvidenceStatus.VERIFIED && !elapsed.value().isNegative() ? r.started().plus(elapsed.value()) : null;
	}

	static ObjectiveLedger.Contribution contribution(ArchiveRecord r) {
		Map<String, Long> xp = new LinkedHashMap<>();
		r.xpBySkill().forEach((skill, v) -> { if (v != null && v > 0) xp.merge(skill.toLowerCase(Locale.ROOT), v, Long::sum); });
		Map<Integer, Long> items = new LinkedHashMap<>();
		Evidence<Map<Integer, Long>> loot = r.lootLedger();
		if (loot.status() == EvidenceStatus.VERIFIED) loot.value().forEach((id, n) -> { if (n != null && n > 0) items.put(id, n); });
		Evidence<Integer> count = r.count();
		Evidence<java.time.Duration> active = r.activeTime();
		return new ObjectiveLedger.Contribution(r.id(), r.activityKey(), r.started(),
			count.hasValue() ? count.value() : -1, active.hasValue() ? active.value().getSeconds() : -1, xp, items);
	}

	ObjectiveBook replace(Objective o, ObjectiveLedger ledger) {
		List<Objective> next = new ArrayList<>(objectives);
		for (int i = 0; i < next.size(); i++) if (next.get(i).id.equals(o.id)) next.set(i, o);
		Map<String, ObjectiveLedger> l = new LinkedHashMap<>(ledgers);
		l.put(o.id, ledger);
		return new ObjectiveBook(account, next, l);
	}

	@Override public boolean equals(Object other) {
		return other instanceof ObjectiveBook && account.equals(((ObjectiveBook) other).account)
			&& objectives.equals(((ObjectiveBook) other).objectives) && ledgers.equals(((ObjectiveBook) other).ledgers);
	}
	@Override public int hashCode() { return Objects.hash(account, objectives, ledgers); }
}
