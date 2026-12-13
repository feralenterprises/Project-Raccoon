package com.feralenterprises.raccoon.playtest.r02.fixture;

import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * One saved session record (for example {@code a1}: Vorkath, 12 trip kills). The record's own count is never the
 * account-wide official KC. Every metric is {@link Evidence}: an unobserved metric (a partial record, a progress
 * entry) is UNKNOWN or UNAVAILABLE, never zero. Loot and supplies are by exact item id; an unobserved ledger is
 * UNAVAILABLE, an observed empty one is VERIFIED_ABSENT.
 */
public final class ArchiveRecord {
	/** Frozen record kinds. */
	public enum Kind { COMBAT, SKILLING, PROGRESS }

	/** Tracked activities that are fights, not skilling, even without a boss kill (owner live audit 2026-12-12). */
	public static final java.util.Set<String> COMBAT_ACTIVITIES = java.util.Set.of("Slayer task", "Nightmare Zone");

	/** A recorded login's kind: boss evidence or a combat activity is combat; other tracked activity is skilling. */
	public static Kind kindOf(boolean bossEvidence, String primaryActivity, boolean anyActivity) {
		if (bossEvidence || primaryActivity != null && COMBAT_ACTIVITIES.contains(primaryActivity)) return Kind.COMBAT;
		return anyActivity ? Kind.SKILLING : Kind.PROGRESS;
	}

	private final String id, activityKey, encounterKey, title, unitLabel, notes;
	private final Kind kind;
	private final Instant started;
	private final Evidence<Duration> active, elapsed;
	private final Evidence<Integer> count, deaths;
	private final Evidence<Long> xp;
	private final Evidence<Map<Integer, Long>> loot, supplies;
	private final Map<String, Long> xpBySkill, bossLootEncounters, bossKills, activitySeconds;
	private final Map<String, Map<Integer, Long>> lootBySource;
	private final Map<Integer, String> itemNames;
	private final List<PetRollBatch> petRolls;
	private final CourseTiming courseTiming;
	private final GoalCounters goalCounters;

	/** Compact form for fully observed records (used by {@link TestFixtures}). */
	public ArchiveRecord(String id, String activityKey, String encounterKey, Instant started, Duration active, int units,
		String unitLabel, Evidence<Long> xp, Map<Integer, Long> loot) {
		this(id, activityKey, encounterKey, activityKey, encounterKey != null ? Kind.COMBAT : Kind.SKILLING, started,
			Evidence.verified(Objects.requireNonNull(active), started, "record " + id), Evidence.unknown(),
			Evidence.count(units, started, "record " + id), Evidence.unknown(), unitLabel, xp,
			Evidence.verified(Collections.unmodifiableMap(new LinkedHashMap<>(loot)), started, "record " + id),
			Evidence.unavailable(), null);
	}

	public ArchiveRecord(String id, String activityKey, String encounterKey, String title, Kind kind, Instant started,
		Evidence<Duration> active, Evidence<Duration> elapsed, Evidence<Integer> count, Evidence<Integer> deaths, String unitLabel,
		Evidence<Long> xp, Evidence<Map<Integer, Long>> loot, Evidence<Map<Integer, Long>> supplies, String notes) {
		this(id, activityKey, encounterKey, title, kind, started, active, elapsed, count, deaths, unitLabel,
			xp, loot, supplies, notes, Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of());
	}

	public ArchiveRecord(String id, String activityKey, String encounterKey, String title, Kind kind, Instant started,
		Evidence<Duration> active, Evidence<Duration> elapsed, Evidence<Integer> count, Evidence<Integer> deaths, String unitLabel,
		Evidence<Long> xp, Evidence<Map<Integer, Long>> loot, Evidence<Map<Integer, Long>> supplies, String notes,
		Map<String, Long> xpBySkill, Map<String, Long> bossLootEncounters, Map<String, Map<Integer, Long>> lootBySource,
		Map<Integer, String> itemNames, Map<String, Long> bossKills, Map<String, Long> activitySeconds) {
		this(id, activityKey, encounterKey, title, kind, started, active, elapsed, count, deaths, unitLabel,
			xp, loot, supplies, notes, xpBySkill, bossLootEncounters, lootBySource, itemNames, bossKills, activitySeconds, List.of());
	}

	public ArchiveRecord(String id, String activityKey, String encounterKey, String title, Kind kind, Instant started,
		Evidence<Duration> active, Evidence<Duration> elapsed, Evidence<Integer> count, Evidence<Integer> deaths, String unitLabel,
		Evidence<Long> xp, Evidence<Map<Integer, Long>> loot, Evidence<Map<Integer, Long>> supplies, String notes,
		Map<String, Long> xpBySkill, Map<String, Long> bossLootEncounters, Map<String, Map<Integer, Long>> lootBySource,
		Map<Integer, String> itemNames, Map<String, Long> bossKills, Map<String, Long> activitySeconds, List<PetRollBatch> petRolls) {
		this(id, activityKey, encounterKey, title, kind, started, active, elapsed, count, deaths, unitLabel, xp, loot, supplies,
			notes, xpBySkill, bossLootEncounters, lootBySource, itemNames, bossKills, activitySeconds, petRolls, null);
	}

	public ArchiveRecord(String id, String activityKey, String encounterKey, String title, Kind kind, Instant started,
		Evidence<Duration> active, Evidence<Duration> elapsed, Evidence<Integer> count, Evidence<Integer> deaths, String unitLabel,
		Evidence<Long> xp, Evidence<Map<Integer, Long>> loot, Evidence<Map<Integer, Long>> supplies, String notes,
		Map<String, Long> xpBySkill, Map<String, Long> bossLootEncounters, Map<String, Map<Integer, Long>> lootBySource,
		Map<Integer, String> itemNames, Map<String, Long> bossKills, Map<String, Long> activitySeconds,
		List<PetRollBatch> petRolls, CourseTiming courseTiming) {
		this(id, activityKey, encounterKey, title, kind, started, active, elapsed, count, deaths, unitLabel, xp, loot, supplies,
			notes, xpBySkill, bossLootEncounters, lootBySource, itemNames, bossKills, activitySeconds, petRolls, courseTiming, null);
	}

	private ArchiveRecord(String id, String activityKey, String encounterKey, String title, Kind kind, Instant started,
		Evidence<Duration> active, Evidence<Duration> elapsed, Evidence<Integer> count, Evidence<Integer> deaths, String unitLabel,
		Evidence<Long> xp, Evidence<Map<Integer, Long>> loot, Evidence<Map<Integer, Long>> supplies, String notes,
		Map<String, Long> xpBySkill, Map<String, Long> bossLootEncounters, Map<String, Map<Integer, Long>> lootBySource,
		Map<Integer, String> itemNames, Map<String, Long> bossKills, Map<String, Long> activitySeconds, List<PetRollBatch> petRolls,
		CourseTiming courseTiming, GoalCounters goalCounters) {
		this.goalCounters = goalCounters;
		this.id = Objects.requireNonNull(id);
		this.activityKey = activityKey;
		this.encounterKey = encounterKey;
		this.title = Objects.requireNonNull(title);
		this.kind = Objects.requireNonNull(kind);
		this.started = Objects.requireNonNull(started);
		this.active = Objects.requireNonNull(active);
		this.elapsed = Objects.requireNonNull(elapsed);
		this.count = Objects.requireNonNull(count);
		this.deaths = Objects.requireNonNull(deaths);
		this.unitLabel = Objects.requireNonNull(unitLabel);
		this.xp = Objects.requireNonNull(xp);
		this.loot = immutable(loot);
		this.supplies = immutable(supplies);
		this.notes = notes;
		this.xpBySkill = Map.copyOf(xpBySkill);
		this.bossLootEncounters = Map.copyOf(bossLootEncounters);
		Map<String, Map<Integer, Long>> sources = new LinkedHashMap<>();
		lootBySource.forEach((source, items) -> sources.put(source, Map.copyOf(items)));
		this.lootBySource = Collections.unmodifiableMap(sources);
		this.itemNames = Map.copyOf(itemNames);
		this.bossKills = Map.copyOf(bossKills);
		this.activitySeconds = Map.copyOf(activitySeconds);
		this.petRolls = List.copyOf(petRolls);
		this.courseTiming = courseTiming;
	}

	private static Evidence<Map<Integer, Long>> immutable(Evidence<Map<Integer, Long>> e) {
		Objects.requireNonNull(e);
		if (!e.hasValue()) return e;
		Map<Integer, Long> copy = Collections.unmodifiableMap(new LinkedHashMap<>(e.value()));
		return e.status() == EvidenceStatus.STALE ? Evidence.stale(copy, e.observedAt(), e.source()) : Evidence.verified(copy, e.observedAt(), e.source());
	}

	public String id() { return id; }
	/** Current Activity key this record replays, or null. */
	public String activityKey() { return activityKey; }
	/** The Chronicle encounter this record links to, or null for skilling and progress entries. */
	public String encounterKey() { return encounterKey; }
	public String title() { return title; }
	public Kind kind() { return kind; }
	public Instant started() { return started; }
	public Evidence<Duration> activeTime() { return active; }
	public Evidence<Duration> elapsedTime() { return elapsed; }
	/** The record's own count (kills, chests, fish), in {@link #unitLabel()} units. */
	public Evidence<Integer> count() { return count; }
	public Evidence<Integer> deaths() { return deaths; }
	/** The registry unit ("Kills", "Chests", "Fish caught"). */
	public String unitLabel() { return unitLabel; }
	public Evidence<Long> xp() { return xp; }
	public Evidence<Map<Integer, Long>> lootLedger() { return loot; }
	public Evidence<Map<Integer, Long>> suppliesLedger() { return supplies; }
	/** Frozen record note, or null. */
	public String notes() { return notes; }
	public Map<String, Long> xpBySkill() { return xpBySkill; }
	/** Registry encounter key to witnessed Loot Tracker completions during this login. */
	public Map<String, Long> bossLootEncounters() { return bossLootEncounters; }
	/** Exact Loot Tracker source names, including sources outside the encounter registry. */
	public Map<String, Map<Integer, Long>> lootBySource() { return lootBySource; }
	public Map<Integer, String> itemNames() { return itemNames; }
	public Map<String, Long> bossKills() { return bossKills; }
	public Map<String, Long> activitySeconds() { return activitySeconds; }

	public CourseTiming courseTiming() { return courseTiming; }

	/** Timed game receipts, with only uniformly observed traversal styles eligible for comparison. */
	public static final class CourseTiming {
		public enum Style { FAST, SLOW }

		public final Style style;
		public final long laps, millis;

		public CourseTiming(Style style, long laps, long millis) {
			this.style = Objects.requireNonNull(style);
			if (laps < 1 || millis < laps) throw new IllegalArgumentException("course timing");
			this.laps = laps;
			this.millis = millis;
		}
	}

	/** Session recorder checkpoints. These are projected from native observations or the exact terminal login record. */
	public static final class GoalCounters {
		public final long raeunLaps, sunkenTreasure;
		public final boolean raeunObserved;
		public final Instant observedAt;
		private final Map<String, Instant> metricTimes;

		public GoalCounters(long raeunLaps, long sunkenTreasure, boolean raeunObserved, Instant observedAt) {
			this(raeunLaps, sunkenTreasure, raeunObserved, observedAt, Map.of());
		}

		public GoalCounters(long raeunLaps, long sunkenTreasure, boolean raeunObserved, Instant observedAt,
				Map<String, Instant> metricTimes) {
			if (raeunLaps < 0 || sunkenTreasure < 0) throw new IllegalArgumentException("course counters");
			this.raeunLaps = raeunLaps;
			this.sunkenTreasure = sunkenTreasure;
			this.raeunObserved = raeunObserved;
			this.observedAt = Objects.requireNonNull(observedAt);
			this.metricTimes = Map.copyOf(metricTimes);
		}

		public Instant metricTime(String key) { return metricTimes.getOrDefault(key, observedAt); }
	}

	public ArchiveRecord withGoalCounters(GoalCounters counters) {
		return new ArchiveRecord(id, activityKey, encounterKey, title, kind, started, active, elapsed, count, deaths, unitLabel,
			xp, loot, supplies, notes, xpBySkill, bossLootEncounters, lootBySource, itemNames, bossKills, activitySeconds,
			petRolls, courseTiming, Objects.requireNonNull(counters));
	}

	public GoalCounters goalCounters() { return goalCounters; }

	/** Qualified, non-overlapping skilling rolls in this saved session. Legacy sessions have no batches. */
	public List<PetRollBatch> petRolls() { return petRolls; }

	/** The producer must use exact method, world and success evidence. Split batches at level/rate changes.
	 * The rate version and level/XP refer to the recorded actions. Unread level or XP is represented by -1. */
	public static final class PetRollBatch {
		public final String id, pet, method, rateVersion;
		public final int level;
		public final long skillXp, rolls;

		public PetRollBatch(String id, String pet, String method, String rateVersion, int level, long skillXp, long rolls) {
			if (id == null || id.isBlank() || rolls < 1) throw new IllegalArgumentException("batch identity/count");
			this.id = id;
			this.pet = Objects.requireNonNull(pet);
			this.method = Objects.requireNonNull(method);
			this.rateVersion = Objects.requireNonNull(rateVersion);
			this.level = level;
			this.skillXp = skillXp;
			this.rolls = rolls;
		}
	}

	/**
	 * Active time, or null when it was not observed (never an invented zero). Legacy readers already treat null as
	 * unknown; prefer {@link #activeTime()}.
	 */
	public Duration active() { return active.hasValue() ? active.value() : null; }
	/** The record's count; throws when it was not observed (use {@link #count()}). */
	public int units() { return count.value(); }
	/** Observed loot, or an empty map when the ledger was not observed (use {@link #lootLedger()} to tell them apart). */
	public Map<Integer, Long> loot() { return loot.hasValue() ? loot.value() : Collections.emptyMap(); }
}
