package com.feralenterprises.raccoon.playtest.r02.objective;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.ui.shell.RouteRequest;
import java.time.Instant;
import java.util.Collections;
import java.util.Comparator;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.List;
import java.util.Map;

/**
 * OBJ-001: the one objective service every panel reads (Feral Files manages, Current Activity consumes, Home and
 * Pathfinder may read later). EDT only. It decides <em>what</em> the player is trying to achieve and records actual
 * progress; it never plans <em>how</em> (that is Pathfinder's). REVIEW, demo and tests without a host use {@link #NONE}.
 */
public interface Objectives {
	Objectives NONE = new Objectives() { };

	/** Whether objectives can be shown and changed for the current account. */
	enum Availability {
		/** No objective service in this mode (REVIEW, demo). */
		NONE,
		/** Signed out: nothing to show. */
		SIGNED_OUT,
		/** The account's saved objectives are being read; changes wait. */
		LOADING,
		/** Ready: objectives are shown and can be changed. */
		READY,
		/** Shown, but not saved (a newer build wrote the file, or saving failed repeatedly). */
		READ_ONLY
	}

	/** Every objective of the current account with its evaluated progress, open ones first. */
	final class Board {
		public static final Board NONE = new Board(Availability.NONE, null, List.of(), null);
		public final Availability availability;
		public final String account;
		public final List<ObjectiveProgress> entries;
		/** A plain-language note about loading or saving (for example "Saved objectives were recovered from backup"). */
		public final String notice;
		public Board(Availability availability, String account, List<ObjectiveProgress> entries, String notice) {
			this.availability = availability;
			this.account = account;
			this.entries = Collections.unmodifiableList(entries);
			this.notice = notice;
		}

		public List<GoalSummary> personalGoals() {
			return entries.stream().filter(p -> p.objective.goal != null).map(GoalSummary::new).collect(Collectors.toUnmodifiableList());
		}

		public Optional<GoalSummary> activeGoal(String activityId) {
			List<GoalSummary> active = personalGoals().stream().filter(g -> g.state == Objective.State.ACTIVE)
				.collect(Collectors.toUnmodifiableList());
			return active.stream().filter(g -> activityId != null && g.activities.contains(activityId)).findFirst()
				.or(() -> active.stream().findFirst());
		}
	}

	default Board board() { return Board.NONE; }

	/** Open objectives (active or paused) that the given activity can contribute to, for Current Activity. */
	default List<ObjectiveProgress> relevantTo(String activityId) { return List.of(); }

	/** Templates the player may create in this build. */
	default List<ObjectiveTemplates.Template> templates() { return List.of(); }

	/** Creates an objective for {@code scope}'s account; false when the scope is not current, not loaded, or invalid. */
	default boolean create(AccountScope scope, String templateId, Map<String, String> params) { return false; }

	/** Pause, resume ({@link Objective.State#ACTIVE}) or archive; false when refused. */
	default boolean setState(AccountScope scope, String objectiveId, Objective.State state) { return false; }

	default boolean editGoal(AccountScope scope, String id, String title, String target) { return false; }

	/** The Home read contract. A matching open goal takes priority, then a verified recent accomplishment. */
	default Optional<GoalSummary> homeGoal(String activityId, Instant since) {
		Board board = board();
		return board.activeGoal(activityId).or(() -> board.personalGoals().stream()
			.filter(g -> g.completedAt != null && !g.completedAt.isBefore(since) && g.state == Objective.State.COMPLETED)
			.max(Comparator.comparing(g -> g.completedAt)));
	}

	default List<GoalSummary> summaries() {
		return board().personalGoals();
	}

	/** Stable, replay-safe accomplishment read model. The objective ID is the achievement identity. */
	default List<GoalSummary> verifiedCompletions(Instant since) {
		return summaries().stream().filter(g -> g.completedAt != null && !g.completedAt.isBefore(since))
			.collect(Collectors.toUnmodifiableList());
	}

	final class GoalSummary {
		public final String id, title, metricLabel, evidence, loginId;
		public final Objective.State state;
		public final Set<String> activities;
		public final PersonalGoal.Scope scope;
		public final PersonalGoal.Metric metric;
		public final Long progress, remaining;
		public final long target;
		public final Double completionFraction;
		public final Instant lastVerifiedAt, completedAt;
		public final boolean evidenceAvailable;
		public final RouteRequest destination;

		GoalSummary(ObjectiveProgress entry) {
			Objective o = entry.objective;
			ObjectiveProgress.Line line = entry.lines.get(0);
			id = o.id;
			title = o.title;
			metricLabel = line.label;
			state = o.state;
			activities = o.relevantActivities;
			scope = o.goal.scope;
			metric = o.goal.metric;
			loginId = o.goal.loginId;
			progress = line.have;
			target = line.need;
			remaining = progress == null ? null : Math.max(0, target - progress);
			completionFraction = progress == null ? null : ObjectiveText.fraction(entry);
			lastVerifiedAt = line.asOf;
			completedAt = entry.completedAt;
			evidence = entry.completionEvidence;
			evidenceAvailable = line.state != ObjectiveProgress.LineState.UNKNOWN;
			destination = RouteRequest.of(RouteId.FILES.id(), RouteRequest.Param.OBJECTIVE, id);
		}
	}

	/** Runs on the EDT after any change to the board; returns a handle that removes the listener. */
	default Runnable onChange(Runnable listener) { return () -> { }; }
}
