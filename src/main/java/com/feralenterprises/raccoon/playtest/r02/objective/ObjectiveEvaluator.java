package com.feralenterprises.raccoon.playtest.r02.objective;

import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.objective.Objective.Cost;
import com.feralenterprises.raccoon.playtest.r02.objective.Objective.Piece;
import com.feralenterprises.raccoon.playtest.r02.objective.Objective.Requirement;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveProgress.Cumulative;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveProgress.Line;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveProgress.LineState;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveProgress.Outstanding;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveProgress.Session;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveProgress.Status;
import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * OBJ-001: the single calculation of objective progress. Pure: the same objective, ledger, snapshot and view always
 * give the same result. Account evidence comes only from the Central Intelligence snapshot; activity evidence only from
 * ACT-02's typed {@link ActivityFeed.Course} (this login) and its archived sessions (credited in the ledger). Missing
 * evidence stays unknown; a saved value never verifies completion.
 */
public final class ObjectiveEvaluator {
	private ObjectiveEvaluator() { }

	/** Minimum rate evidence before an estimate is shown: 30 minutes of active course time over at least 5 laps. */
	public static final long ETA_MIN_ACTIVE_SECONDS = 1800, ETA_MIN_LAPS = 5;

	public static ObjectiveProgress evaluate(Objective objective, ObjectiveLedger ledger, FixtureSnapshot snapshot,
			ActivityFeed.View live) {
		if (objective.goal != null) return evaluateGoal(objective, ledger, snapshot);
		Holdings holdings = new Holdings(snapshot);
		List<Line> lines = new ArrayList<>();
		Map<String, Outstanding> outstanding = new LinkedHashMap<>();
		for (Requirement r : objective.requirements) {
			switch (r.kind) {
				case ITEMS: items(r, holdings, lines, outstanding); break;
				case SKILL_XP: lines.add(xp(r, snapshot)); break;
				case COUNT: lines.add(count(r, snapshot)); break;
				default: throw new IllegalStateException(r.kind.name());
			}
		}
		Session session = session(objective, snapshot, live);
		Cumulative cumulative = cumulative(objective, ledger, snapshot);
		Status status = status(ledger, lines);
		String evidence = ledger.completion != null ? ledger.completion.evidence
			: status == Status.VERIFIED_COMPLETE ? completionEvidence(objective, lines) : null;
		Instant completedAt = ledger.completion != null ? ledger.completion.at : null;
		Long eta = null;
		String etaReason = null;
		if (status == Status.IN_PROGRESS || status == Status.UNKNOWN) {
			Object[] e = eta(objective, ledger, lines, session);
			eta = (Long) e[0];
			etaReason = (String) e[1];
		}
		return new ObjectiveProgress(objective, status, lines, new ArrayList<>(outstanding.values()), session, cumulative,
			eta, etaReason, evidence, completedAt);
	}

	private static ObjectiveProgress evaluateGoal(Objective o, ObjectiveLedger ledger, FixtureSnapshot snapshot) {
		PersonalGoal goal = o.goal;
		Requirement target = o.requirements.get(0);
		PersonalGoal.Reading reading = PersonalGoal.read(goal.metric, target.key, snapshot);
		boolean waiting = o.state == Objective.State.ACTIVE && (reading == null
			|| goal.metric != PersonalGoal.Metric.SKILL_LEVEL && reading.value < goal.cursor);
		Long have = goal.progress < 0 ? null : goal.progress;
		LineState lineState = have == null || waiting ? LineState.UNKNOWN : have >= target.target ? LineState.MET : LineState.PARTIAL;
		Status status = ledger.completion != null ? Status.RECORDED_COMPLETE
			: lineState == LineState.MET && o.state == Objective.State.ACTIVE ? Status.VERIFIED_COMPLETE
			: lineState == LineState.UNKNOWN ? Status.UNKNOWN : Status.IN_PROGRESS;
		Line line = new Line(target.key, target.label, -1, lineState, have, target.target, goal.metric.source, goal.verifiedAt);
		return new ObjectiveProgress(o, status, List.of(line), List.of(), null,
			new Cumulative(0, 0, 0, 0, 0, null, false), null, null,
			ledger.completion == null ? null : ledger.completion.evidence, ledger.completion == null ? null : ledger.completion.at);
	}

	private static void items(Requirement r, Holdings holdings, List<Line> lines, Map<String, Outstanding> outstanding) {
		Map<String, long[]> needed = new LinkedHashMap<>();
		Map<String, Cost> costs = new LinkedHashMap<>();
		for (Piece p : r.pieces) {
			Holdings.Count c = holdings.count(p.acceptedIds());
			LineState state;
			if (c.unknown()) state = LineState.UNKNOWN;
			else if (c.quantity > 0) state = c.basis == Holdings.Basis.OBSERVED ? LineState.MET : LineState.MET_SAVED;
			else state = c.complete ? LineState.NOT_SEEN : LineState.UNKNOWN;
			lines.add(new Line(p.key, p.label, p.iconItemId, state, state == LineState.UNKNOWN ? null : c.quantity, 1L, c.source, c.asOf));
			if (state != LineState.NOT_SEEN) continue;
			for (Cost cost : p.costs) {
				needed.computeIfAbsent(cost.key, k -> new long[1])[0] += cost.amount;
				costs.putIfAbsent(cost.key, cost);
			}
		}
		for (Map.Entry<String, long[]> e : needed.entrySet()) {
			Cost cost = costs.get(e.getKey());
			Holdings.Count held = holdings.count(cost.unitIds());
			Long exchange = null;
			if (cost.exchangeIds().length > 0) {
				Holdings.Count x = holdings.count(cost.exchangeIds());
				exchange = x.unknown() ? null : x.quantity;
			}
			outstanding.put(cost.key, new Outstanding(cost.key, cost.label, e.getValue()[0], held.unknown() ? null : held.quantity,
				exchange, held.basis == Holdings.Basis.SAVED));
		}
	}

	private static Line xp(Requirement r, FixtureSnapshot snapshot) {
		Evidence<Long> xp = snapshot.skill(r.key).exactXp();
		return measured(r, xp.hasValue() ? xp.value() : null, xp.status(), xp.source(), xp.observedAt());
	}

	private static Line count(Requirement r, FixtureSnapshot snapshot) {
		Evidence<Integer> kc = snapshot.officialKc(r.key);
		return measured(r, kc.hasValue() ? (long) kc.value() : null, kc.status(), kc.source(), kc.observedAt());
	}

	private static Line measured(Requirement r, Long have, EvidenceStatus status, String source, Instant at) {
		LineState state;
		if (have == null) state = LineState.UNKNOWN;
		else if (have >= r.target) state = status == EvidenceStatus.STALE ? LineState.MET_SAVED : LineState.MET;
		else state = LineState.PARTIAL;
		return new Line(r.key, r.label, -1, state, have, r.target, source, at);
	}

	private static Status status(ObjectiveLedger ledger, List<Line> lines) {
		if (ledger.completion != null) return Status.RECORDED_COMPLETE;
		boolean allMet = true, allMetOrSaved = true, unmet = false;
		for (Line l : lines) {
			if (l.state != LineState.MET) allMet = false;
			if (l.state != LineState.MET && l.state != LineState.MET_SAVED) allMetOrSaved = false;
			if (l.state == LineState.PARTIAL || l.state == LineState.NOT_SEEN) unmet = true;
		}
		if (allMet) return Status.VERIFIED_COMPLETE;
		if (allMetOrSaved) return Status.LIKELY_COMPLETE;
		return unmet ? Status.IN_PROGRESS : Status.UNKNOWN;
	}

	static String completionEvidence(Objective objective, List<Line> lines) {
		Line first = lines.get(0);
		if (objective.requirements.get(0).kind == Requirement.Kind.ITEMS)
			return lines.size() + " of " + lines.size() + " pieces observed (" + (first.source == null ? "live client" : first.source) + ")";
		return String.format(Locale.US, "%s %,d of %,d observed by the live client", first.label, first.have, first.need);
	}

	private static Session session(Objective objective, FixtureSnapshot snapshot, ActivityFeed.View live) {
		if (live == null || live.course == null || !objective.relevantTo(live.activityId)) return null;
		if (snapshot.scope().account() == null || !snapshot.scope().account().equals(live.account)) return null;
		ActivityFeed.Course c = live.course;
		long xp = c.lapAgilityXp;
		for (ActivityFeed.Course.Lap lap : c.history) xp += lap.agilityXp;
		return new Session(live.activityId, c.laps, xp, c.sunkenTreasure, c.courseTicks * 600 / 1000);
	}

	private static Cumulative cumulative(Objective objective, ObjectiveLedger ledger, FixtureSnapshot snapshot) {
		Long since = null;
		for (Requirement r : objective.requirements) {
			if (r.kind != Requirement.Kind.SKILL_XP) continue;
			Long base = objective.baseline.get("xp:" + r.key);
			Evidence<Long> now = snapshot.skill(r.key).exactXp();
			if (base != null && now.status() == EvidenceStatus.VERIFIED) since = Math.max(0, now.value() - base);
		}
		return new Cumulative(ledger.contributions.size(), ledger.total("laps", null), ledger.total("active", null),
			ledger.total("xp", "agility"), ledger.total("item", Integer.toString(ObjectiveTemplates.SUNKEN_TREASURE)), since,
			ledger.complete("laps"));
	}

	/** {eta seconds or null, reason or null}. Only for an Agility XP target with Prison of Ræun rate evidence. */
	private static Object[] eta(Objective objective, ObjectiveLedger ledger, List<Line> lines, Session session) {
		Requirement xp = null;
		Line line = null;
		for (int i = 0; i < objective.requirements.size(); i++)
			if (objective.requirements.get(i).kind == Requirement.Kind.SKILL_XP) { xp = objective.requirements.get(i); line = lines.get(i); }
		if (xp == null) return new Object[] {null, objective.requirements.get(0).kind == Requirement.Kind.ITEMS
			? "No estimate: chest drop rates are not published" : "No estimate: no rate evidence for this target"};
		if (!"agility".equals(xp.key) || !objective.relevantTo(ObjectiveTemplates.RAEUN))
			return new Object[] {null, "No estimate: no rate evidence for this skill yet"};
		if (line.state != LineState.PARTIAL || line.have == null) return new Object[] {null, "No estimate: current XP not read yet"};
		if (!ledger.complete("active")) return new Object[] {null, "No estimate: a credited session has no active time"};
		long active = ledger.total("active", null) + (session == null ? 0 : session.activeSeconds);
		long laps = ledger.total("laps", null) + (session == null ? 0 : session.laps);
		long gained = ledger.total("xp", "agility") + (session == null ? 0 : session.agilityXp);
		if (active < ETA_MIN_ACTIVE_SECONDS || laps < ETA_MIN_LAPS || gained <= 0)
			return new Object[] {null, "No estimate yet: needs 30 min of course time over 5 laps"};
		long remaining = line.need - line.have;
		long seconds = (long) Math.ceil(remaining * (double) active / gained);
		return new Object[] {seconds, null};
	}
}
