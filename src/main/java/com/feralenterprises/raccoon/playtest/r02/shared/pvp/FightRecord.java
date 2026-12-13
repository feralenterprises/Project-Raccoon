package com.feralenterprises.raccoon.playtest.r02.shared.pvp;

import java.util.List;
import java.util.Objects;

/**
 * PVP-001: one finished fight, from the local player's side only. Nothing about the opponent is kept: no name, no
 * equipment, no prayers, no freeze timers. Counts are what the client showed this player.
 *
 * <p>{@code null} numbers mean <b>unknown</b>, never zero. A splash is a failed-spell graphic seen on the player this
 * character was attacking; in multi-combat another caster can cause one, so the panel words it that way.
 */
public final class FightRecord {
	/** Why recording stopped. Never used to guess an outcome other than death or a target death. */
	public enum EndReason {
		DIED("You died"),
		TARGET_DIED("Your target died"),
		LEFT_AREA("You left the PvP area"),
		QUIET("No combat for 30 seconds"),
		LOGGED_OUT("Logged out or hopped");

		public final String label;
		EndReason(String label) { this.label = label; }

		static EndReason parse(String value) {
			if (value != null) for (EndReason r : values()) if (r.name().equals(value)) return r;
			return QUIET;
		}
	}

	public enum Kind { HIT_TAKEN, HIT_DEALT, ZERO_HIT, SPLASH, ATE, DRANK, PRAYER, SWITCH, FROZEN, TELEBLOCKED, DIED, NOTE }

	/** One moment of the fight. {@code tick} counts game ticks from the first tick of the fight. */
	public static final class TimelineEntry {
		public final long tick;
		public final Kind kind;
		public final String text;

		public TimelineEntry(long tick, Kind kind, String text) {
			this.tick = tick;
			this.kind = Objects.requireNonNull(kind);
			this.text = text == null ? "" : text.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ');
		}
	}

	/**
	 * The seconds before a death, as facts. {@code protection} is the protection prayer active on the last read before
	 * death ("none" when none was active); null when that read is missing. Supplies left are null when not read.
	 */
	public static final class DeathRecap {
		public final String summary;
		public final List<String> lines;
		public final Integer hpBeforeFinalHit;
		public final int finalDamage;
		public final String protection;
		public final Integer foodLeft, brewDosesLeft;
		/** Hitpoints read in the recap window: {ticks before death, hp}, oldest first; empty when none was read. */
		public final List<int[]> trace;
		/** The recap window's moments; {@code tick} here counts ticks <b>before</b> death (0 = the death tick). */
		public final List<TimelineEntry> moments;

		public DeathRecap(String summary, List<String> lines, Integer hpBeforeFinalHit, int finalDamage, String protection,
				Integer foodLeft, Integer brewDosesLeft) {
			this(summary, lines, hpBeforeFinalHit, finalDamage, protection, foodLeft, brewDosesLeft, List.of(), List.of());
		}

		public DeathRecap(String summary, List<String> lines, Integer hpBeforeFinalHit, int finalDamage, String protection,
				Integer foodLeft, Integer brewDosesLeft, List<int[]> trace, List<TimelineEntry> moments) {
			this.summary = summary == null ? "" : summary;
			this.lines = lines == null ? List.of() : List.copyOf(lines);
			this.hpBeforeFinalHit = hpBeforeFinalHit;
			this.finalDamage = finalDamage;
			this.protection = protection;
			this.foodLeft = foodLeft;
			this.brewDosesLeft = brewDosesLeft;
			List<int[]> t = new java.util.ArrayList<>();
			if (trace != null) for (int[] p : trace) if (p != null && p.length == 2) t.add(new int[] {p[0], p[1]});
			this.trace = java.util.Collections.unmodifiableList(t);
			this.moments = moments == null ? List.of() : List.copyOf(moments);
		}
	}

	public final String id;
	public final PvpMode mode;
	public final long startedAtMs, endedAtMs, durationTicks;
	public final Integer wildernessLevel;
	public final int damageDealt, hitsLanded, zeroHits, splashes, damageTaken, hitsTaken;
	public final Integer foodEaten, brewDosesUsed, otherDosesUsed;
	public final FightOutcome outcome;
	public final boolean outcomeAuto;
	public final EndReason endReason;
	public final List<TimelineEntry> timeline;
	public final DeathRecap deathRecap;

	public FightRecord(String id, PvpMode mode, long startedAtMs, long endedAtMs, long durationTicks, Integer wildernessLevel,
			int damageDealt, int hitsLanded, int zeroHits, int splashes, int damageTaken, int hitsTaken, Integer foodEaten,
			Integer brewDosesUsed, Integer otherDosesUsed, FightOutcome outcome, boolean outcomeAuto, EndReason endReason,
			List<TimelineEntry> timeline, DeathRecap deathRecap) {
		this.id = Objects.requireNonNull(id);
		this.mode = mode == null ? PvpMode.UNKNOWN : mode;
		this.startedAtMs = startedAtMs;
		this.endedAtMs = endedAtMs;
		this.durationTicks = durationTicks;
		this.wildernessLevel = wildernessLevel;
		this.damageDealt = damageDealt;
		this.hitsLanded = hitsLanded;
		this.zeroHits = zeroHits;
		this.splashes = splashes;
		this.damageTaken = damageTaken;
		this.hitsTaken = hitsTaken;
		this.foodEaten = foodEaten;
		this.brewDosesUsed = brewDosesUsed;
		this.otherDosesUsed = otherDosesUsed;
		this.outcome = outcome == null ? FightOutcome.UNTAGGED : outcome;
		this.outcomeAuto = outcomeAuto;
		this.endReason = endReason == null ? EndReason.QUIET : endReason;
		this.timeline = timeline == null ? List.of() : List.copyOf(timeline);
		this.deathRecap = deathRecap;
	}

	/** The same fight with an outcome the player chose. A player tag is never replaced by detection. */
	public FightRecord withOutcome(FightOutcome next) {
		return new FightRecord(id, mode, startedAtMs, endedAtMs, durationTicks, wildernessLevel, damageDealt, hitsLanded,
			zeroHits, splashes, damageTaken, hitsTaken, foodEaten, brewDosesUsed, otherDosesUsed, next, false, endReason,
			timeline, deathRecap);
	}

	public long durationSeconds() { return Math.round(durationTicks * 0.6); }
}
