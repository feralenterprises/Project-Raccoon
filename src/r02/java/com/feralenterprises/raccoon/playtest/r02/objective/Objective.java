package com.feralenterprises.raccoon.playtest.r02.objective;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * OBJ-001: what one player is trying to achieve, independent of any gameplay session. Immutable; a lifecycle change is
 * a new value. The requirements are stored in full (not re-derived from the template on load), so a later catalog
 * change never silently changes an objective the player already holds. Progress is never stored here: it is evaluated
 * from Central Intelligence evidence ({@link ObjectiveEvaluator}) and credited contributions ({@link ObjectiveLedger}).
 */
public final class Objective {
	/** ACTIVE and PAUSED are open; COMPLETED is set only from verified evidence; ARCHIVED is the player's own choice. */
	public enum State { ACTIVE, PAUSED, COMPLETED, ARCHIVED, ENDED_INCOMPLETE, ABANDONED;
		public boolean open() { return this == ACTIVE || this == PAUSED; }
	}

	public final String id, templateId, title;
	public final Instant createdAt, stateAt;
	public final State state;
	public final List<Requirement> requirements;
	/** Activity ids (ActivityFeed.View.activityId / ArchiveRecord.activityKey) whose evidence may contribute. */
	public final Set<String> relevantActivities;
	/** Verified values when the objective was created ({@code "xp:agility"}); a missing key means it was not known. */
	public final Map<String, Long> baseline;
	public final PersonalGoal goal;

	public Objective(String id, String templateId, String title, Instant createdAt, State state, Instant stateAt,
			List<Requirement> requirements, Set<String> relevantActivities, Map<String, Long> baseline) {
		this(id, templateId, title, createdAt, state, stateAt, requirements, relevantActivities, baseline, null);
	}

	Objective(String id, String templateId, String title, Instant createdAt, State state, Instant stateAt,
			List<Requirement> requirements, Set<String> relevantActivities, Map<String, Long> baseline, PersonalGoal goal) {
		this.goal = goal;
		if (id == null || !id.matches("obj-[0-9a-f]{16}")) throw new IllegalArgumentException("objective id");
		this.id = id;
		this.templateId = text(templateId, "template");
		this.title = text(title, "title");
		this.createdAt = Objects.requireNonNull(createdAt);
		this.state = Objects.requireNonNull(state);
		this.stateAt = Objects.requireNonNull(stateAt);
		if (requirements == null || requirements.isEmpty()) throw new IllegalArgumentException("requirements");
		boolean personal = ObjectiveTemplates.PERSONAL.equals(templateId);
		if (personal != (goal != null) || personal && (requirements.size() != 1 || requirements.get(0).kind
			!= (goal.metric == PersonalGoal.Metric.SKILL_LEVEL ? Requirement.Kind.SKILL_XP : Requirement.Kind.DELTA))
			|| !personal && requirements.stream().anyMatch(r -> r.kind == Requirement.Kind.DELTA))
			throw new IllegalArgumentException("goal requirement");
		this.requirements = Collections.unmodifiableList(new ArrayList<>(requirements));
		this.relevantActivities = Collections.unmodifiableSet(new LinkedHashSet<>(relevantActivities));
		this.baseline = Collections.unmodifiableMap(new LinkedHashMap<>(baseline));
		for (Long v : this.baseline.values()) if (v == null || v < 0) throw new IllegalArgumentException("baseline");
	}

	public Objective withState(State next, Instant at) {
		return new Objective(id, templateId, title, createdAt, next, at, requirements, relevantActivities, baseline, goal);
	}

	Objective withGoal(PersonalGoal updated) {
		return new Objective(id, templateId, title, createdAt, state, stateAt, requirements, relevantActivities, baseline, updated);
	}

	Objective withTarget(String name, Requirement target) {
		return new Objective(id, templateId, name, createdAt, state, stateAt, List.of(target), relevantActivities, baseline, goal);
	}

	public boolean relevantTo(String activityId) { return activityId != null && relevantActivities.contains(activityId); }

	/** One measurable condition. Exactly one shape per kind; the evaluator never guesses a missing value. */
	public static final class Requirement {
		public enum Kind {
			/** Reach {@code target} experience in {@code key} (a lower-case skill id from AccountSkills). */
			SKILL_XP,
			/** Hold every {@link Piece}: owned in the bank, inventory or worn. */
			ITEMS,
			/** Reach {@code target} on an observed account count ({@code key}: an official KC key). */
			COUNT,
			/** Verified gain from the live login recorder. */
			DELTA
		}

		public final Kind kind;
		public final String key, label;
		public final long target;
		public final List<Piece> pieces;

		private Requirement(Kind kind, String key, String label, long target, List<Piece> pieces) {
			this.kind = Objects.requireNonNull(kind);
			this.key = text(key, "key");
			this.label = text(label, "label");
			this.target = target;
			this.pieces = Collections.unmodifiableList(new ArrayList<>(pieces));
			if (kind == Kind.ITEMS ? this.pieces.isEmpty() : target <= 0 || !this.pieces.isEmpty())
				throw new IllegalArgumentException("requirement shape " + kind);
		}

		public static Requirement skillXp(String skill, String label, long targetXp) {
			return new Requirement(Kind.SKILL_XP, skill, label, targetXp, List.of());
		}
		public static Requirement items(String key, String label, List<Piece> pieces) {
			return new Requirement(Kind.ITEMS, key, label, 0, pieces);
		}
		public static Requirement count(String key, String label, long target) {
			return new Requirement(Kind.COUNT, key, label, target, List.of());
		}

		static Requirement delta(String key, String label, long target) {
			return new Requirement(Kind.DELTA, key, label, target, List.of());
		}

		Requirement withTarget(long next) { return new Requirement(kind, key, label, next, pieces); }

		private List<Object> identity() { return Arrays.asList(kind, key, label, target, pieces); }
		@Override public boolean equals(Object o) { return o instanceof Requirement && identity().equals(((Requirement) o).identity()); }
		@Override public int hashCode() { return identity().hashCode(); }
	}

	/** One item the player must hold: any of {@code acceptedIds} counts. {@code costs} say how a missing one is obtained. */
	public static final class Piece {
		public final String key, label;
		public final int iconItemId;
		private final int[] acceptedIds;
		public final List<Cost> costs;

		public Piece(String key, String label, int iconItemId, int[] acceptedIds, List<Cost> costs) {
			this.key = text(key, "piece key");
			this.label = text(label, "piece label");
			this.iconItemId = iconItemId;
			if (acceptedIds == null || acceptedIds.length == 0) throw new IllegalArgumentException("accepted ids");
			for (int id : acceptedIds) if (id <= 0) throw new IllegalArgumentException("item id");
			this.acceptedIds = acceptedIds.clone();
			this.costs = Collections.unmodifiableList(new ArrayList<>(costs));
		}

		public int[] acceptedIds() { return acceptedIds.clone(); }

		private List<Object> identity() { return Arrays.asList(key, label, iconItemId, Arrays.toString(acceptedIds), costs); }
		@Override public boolean equals(Object o) { return o instanceof Piece && identity().equals(((Piece) o).identity()); }
		@Override public int hashCode() { return identity().hashCode(); }
	}

	/**
	 * What one missing piece consumes: {@code amount} units of a resource. A unit is satisfied by any {@code unitIds}
	 * entry; {@code exchangeIds} are items the game exchanges one-for-one into the resource (Sunken treasure into a Mark of
	 * grace at Volf Olafson). {@code consumesPiece} marks a cost paid with another held item (the grey piece a kit recolours).
	 */
	public static final class Cost {
		public final String key, label, source;
		public final long amount;
		private final int[] unitIds, exchangeIds;

		public Cost(String key, String label, long amount, int[] unitIds, int[] exchangeIds, String source) {
			this.key = text(key, "cost key");
			this.label = text(label, "cost label");
			if (amount <= 0) throw new IllegalArgumentException("cost amount");
			this.amount = amount;
			if (unitIds == null || unitIds.length == 0) throw new IllegalArgumentException("cost ids");
			this.unitIds = unitIds.clone();
			this.exchangeIds = exchangeIds == null ? new int[0] : exchangeIds.clone();
			this.source = text(source, "cost source");
		}

		public int[] unitIds() { return unitIds.clone(); }
		public int[] exchangeIds() { return exchangeIds.clone(); }

		private List<Object> identity() { return Arrays.asList(key, label, amount, Arrays.toString(unitIds), Arrays.toString(exchangeIds), source); }
		@Override public boolean equals(Object o) { return o instanceof Cost && identity().equals(((Cost) o).identity()); }
		@Override public int hashCode() { return identity().hashCode(); }
	}

	private List<Object> identity() {
		return Arrays.asList(id, templateId, title, createdAt, state, stateAt, requirements, relevantActivities, baseline, goal);
	}
	@Override public boolean equals(Object o) { return o instanceof Objective && identity().equals(((Objective) o).identity()); }
	@Override public int hashCode() { return identity().hashCode(); }
	@Override public String toString() { return "Objective[" + id + " " + title + " " + state + "]"; }

	static String text(String s, String what) {
		if (s == null || s.isBlank() || s.length() > 120 || s.indexOf('\n') >= 0 || s.indexOf('\t') >= 0)
			throw new IllegalArgumentException(what);
		return s;
	}
}
