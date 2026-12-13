package com.feralenterprises.raccoon.playtest.r02.shared.pvp;

import com.feralenterprises.raccoon.playtest.r02.shared.pvp.FightRecord.DeathRecap;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.FightRecord.EndReason;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.FightRecord.Kind;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.FightRecord.TimelineEntry;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * PVP-001: turns the local player's own per-tick state and hitsplats into finished {@link FightRecord}s. Pure Java,
 * RuneLite-free and single-threaded; the feed calls it on the client thread.
 *
 * <p><b>Tick convention.</b> Hits, splashes and deaths are reported with the tick whose {@link Sample} is taken after
 * them, so the sample just before a hit's tick shows the HP before that hit.
 *
 * <p><b>What starts a fight.</b> Being in a PvP area while this character is attacking a player, or a player is
 * attacking this character. Damage from monsters with no player involved is never a PvP fight. Who the other player
 * is never reaches this class.
 */
public final class FightRecorder {
	/** About 30 seconds without contact or hits ends a fight. */
	public static final int QUIET_END_TICKS = 50;
	/** Death Recap covers the last six seconds. */
	public static final int RECAP_TICKS = 10;
	/** A hit counts as PvP when player contact was seen this recently. */
	public static final int CONTACT_WINDOW_TICKS = 8;
	/** A target death suggests a win only if this character hit it this recently. */
	public static final int WIN_DAMAGE_WINDOW_TICKS = 10;
	/** Reads used for the recap must be this fresh. */
	static final int RECAP_READ_TICKS = 2;
	public static final int MAX_TIMELINE = 80;

	public enum Protection {
		NONE("none"), MAGIC("Protect from Magic"), MISSILES("Protect from Missiles"), MELEE("Protect from Melee");
		public final String label;
		Protection(String label) { this.label = label; }
	}

	/**
	 * The local player's state read on one game tick. {@code area} is null outside any PvP area. Every boxed value is
	 * null when it could not be read. {@code playerContact}: this character is attacking a player or a player is
	 * attacking it. {@code frozen}/{@code teleblocked} are this character's own status.
	 */
	public static final class Sample {
		public final long tick, epochMs;
		public final PvpMode area;
		public final Integer wildernessLevel, hp;
		public final Protection protection;
		public final Integer food, brewDoses, otherDoses;
		public final String weapon;
		public final boolean playerContact, frozen, teleblocked;

		public Sample(long tick, long epochMs, PvpMode area, Integer wildernessLevel, Integer hp, Protection protection,
				Integer food, Integer brewDoses, Integer otherDoses, String weapon, boolean playerContact, boolean frozen,
				boolean teleblocked) {
			this.tick = tick;
			this.epochMs = epochMs;
			this.area = area;
			this.wildernessLevel = wildernessLevel;
			this.hp = hp;
			this.protection = protection;
			this.food = food;
			this.brewDoses = brewDoses;
			this.otherDoses = otherDoses;
			this.weapon = weapon;
			this.playerContact = playerContact;
			this.frozen = frozen;
			this.teleblocked = teleblocked;
		}
	}

	private static final class Hit {
		final long tick;
		final int amount;
		Hit(long tick, int amount) { this.tick = tick; this.amount = amount; }
	}

	private static final class Fight {
		final String id;
		final long startTick, startMs;
		final PvpMode mode;
		final Integer wilderness;
		long lastActivityTick, lastDealtTick = Long.MIN_VALUE / 4;
		int dealt, landed, zero, splashes, taken, hitsTaken;
		int food, brew, other;
		boolean foodKnown, brewKnown, otherKnown, timelineTrimmed;
		final Deque<TimelineEntry> timeline = new ArrayDeque<>();
		final Deque<Sample> recent = new ArrayDeque<>();
		final Deque<Hit> recentHitsTaken = new ArrayDeque<>();

		Fight(String id, long startTick, long startMs, PvpMode mode, Integer wilderness) {
			this.id = id;
			this.startTick = startTick;
			this.startMs = startMs;
			this.mode = mode;
			this.wilderness = wilderness;
			this.lastActivityTick = startTick;
		}
	}

	private final Consumer<FightRecord> finished;
	private Sample last;
	private long lastContactTick = Long.MIN_VALUE / 4;
	private Fight fight;
	private int sequence;

	public FightRecorder(Consumer<FightRecord> finished) { this.finished = Objects.requireNonNull(finished); }

	public boolean fightActive() { return fight != null; }

	/** The area of the last sample, or null outside PvP areas or before the first sample. */
	public PvpMode currentArea() { return last == null ? null : last.area; }

	/** The Wilderness level of the last sample, or null. */
	public Integer currentWildernessLevel() { return last == null ? null : last.wildernessLevel; }

	// ---------------------------------------------------------------- inputs

	public void onSample(Sample s) {
		Objects.requireNonNull(s);
		if (s.playerContact) lastContactTick = s.tick;
		if (fight != null) {
			if (s.area == null) {
				finish(EndReason.LEFT_AREA, s.tick, s.epochMs, FightOutcome.UNTAGGED, false, null);
			} else {
				diff(last, s);
				remember(s);
				if (s.playerContact) fight.lastActivityTick = s.tick;
				if (s.tick - fight.lastActivityTick >= QUIET_END_TICKS)
					finish(EndReason.QUIET, s.tick, s.epochMs, FightOutcome.UNTAGGED, false, null);
			}
		} else if (s.area != null && s.playerContact) {
			start(s.tick, s.epochMs, s);
			remember(s);
		}
		last = s;
	}

	/** A hitsplat on this character. Heals are not hits. */
	public void onHitTaken(long tick, long epochMs, int amount) {
		if (amount < 0 || !ensureFight(tick, epochMs)) return;
		fight.taken += amount;
		fight.hitsTaken++;
		fight.lastActivityTick = tick;
		fight.recentHitsTaken.addLast(new Hit(tick, amount));
		while (fight.recentHitsTaken.size() > 32) fight.recentHitsTaken.removeFirst();
		add(tick, Kind.HIT_TAKEN, "Took " + amount);
	}

	/** This character's own hitsplat on a player. Zero is a hit that did no damage, never a splash. */
	public void onHitDealt(long tick, long epochMs, int amount) {
		if (amount < 0 || !ensureFight(tick, epochMs)) return;
		fight.lastActivityTick = tick;
		if (amount == 0) {
			fight.zero++;
			add(tick, Kind.ZERO_HIT, "Hit a 0");
		} else {
			fight.dealt += amount;
			fight.landed++;
			fight.lastDealtTick = tick;
			add(tick, Kind.HIT_DEALT, "Hit " + amount);
		}
	}

	/** A failed-spell (splash) graphic on the player this character was attacking. */
	public void onSplash(long tick, long epochMs) {
		if (!ensureFight(tick, epochMs)) return;
		fight.splashes++;
		fight.lastActivityTick = tick;
		add(tick, Kind.SPLASH, "Splash on your target");
	}

	/** This character died. Recorded only when it happened during, or right after, player contact. */
	public void onLocalDeath(long tick, long epochMs) {
		if (!ensureFight(tick, epochMs)) return;
		add(tick, Kind.DIED, "You died");
		DeathRecap recap = recap(tick);
		finish(EndReason.DIED, tick, epochMs, FightOutcome.DEATH, true, recap);
	}

	/** The player this character was attacking died. Suggests a win only after recent damage from this character. */
	public void onTargetDeath(long tick, long epochMs) {
		if (fight == null || tick - fight.lastDealtTick > WIN_DAMAGE_WINDOW_TICKS) return;
		finish(EndReason.TARGET_DIED, tick, epochMs, FightOutcome.WIN, true, null);
	}

	/** Logout, hop or account change. An open fight ends untagged. */
	public void endSession(long epochMs) {
		if (fight != null) {
			long tick = last == null ? fight.startTick : Math.max(fight.startTick, last.tick);
			finish(EndReason.LOGGED_OUT, tick, epochMs, FightOutcome.UNTAGGED, false, null);
		}
		last = null;
		lastContactTick = Long.MIN_VALUE / 4;
	}

	// ---------------------------------------------------------------- internals

	private boolean ensureFight(long tick, long epochMs) {
		if (fight != null) return true;
		if (last == null || last.area == null || tick - lastContactTick > CONTACT_WINDOW_TICKS) return false;
		start(tick, epochMs, last);
		remember(last);
		return true;
	}

	private void start(long tick, long epochMs, Sample context) {
		String id = Long.toString(epochMs, 36) + "-" + Integer.toString(++sequence, 36);
		fight = new Fight(id, tick, epochMs, context.area, context.wildernessLevel);
	}

	private void remember(Sample s) {
		if (!fight.recent.isEmpty() && fight.recent.peekLast() == s) return;
		fight.recent.addLast(s);
		while (fight.recent.size() > RECAP_TICKS + RECAP_READ_TICKS + 2) fight.recent.removeFirst();
	}

	private void add(long tick, Kind kind, String text) {
		fight.timeline.addLast(new TimelineEntry(Math.max(0, tick - fight.startTick), kind, text));
		while (fight.timeline.size() > MAX_TIMELINE) { fight.timeline.removeFirst(); fight.timelineTrimmed = true; }
	}

	private void diff(Sample before, Sample now) {
		if (before == null) return;
		long t = now.tick;
		if (before.food != null && now.food != null) {
			fight.foodKnown = true;
			int used = before.food - now.food;
			if (used > 0) { fight.food += used; add(t, Kind.ATE, used == 1 ? "Ate 1 food" : "Ate " + used + " food"); }
		}
		if (before.brewDoses != null && now.brewDoses != null) {
			fight.brewKnown = true;
			int used = before.brewDoses - now.brewDoses;
			if (used > 0) { fight.brew += used; add(t, Kind.DRANK, "Drank " + doses(used) + " of brew"); }
		}
		if (before.otherDoses != null && now.otherDoses != null) {
			fight.otherKnown = true;
			int used = before.otherDoses - now.otherDoses;
			if (used > 0) { fight.other += used; add(t, Kind.DRANK, "Drank " + doses(used) + " of another potion"); }
		}
		if (before.protection != null && now.protection != null && before.protection != now.protection)
			add(t, Kind.PRAYER, now.protection == Protection.NONE ? "Protection prayer off" : now.protection.label + " on");
		if (before.weapon != null && now.weapon != null && !before.weapon.equals(now.weapon))
			add(t, Kind.SWITCH, "Switched to " + now.weapon);
		if (!before.frozen && now.frozen) add(t, Kind.FROZEN, "You were frozen");
		if (!before.teleblocked && now.teleblocked) add(t, Kind.TELEBLOCKED, "You were teleblocked");
	}

	private static String doses(int n) { return n == 1 ? "1 dose" : n + " doses"; }

	private DeathRecap recap(long deathTick) {
		long windowStart = Math.max(fight.startTick, deathTick - RECAP_TICKS);
		List<String> lines = new ArrayList<>();
		Sample atStart = latestAtOrBefore(windowStart, s -> s.hp != null);
		if (atStart == null) atStart = earliestWith(s -> s.hp != null);
		if (atStart != null) lines.add(seconds(deathTick - atStart.tick) + " before death: " + atStart.hp + " HP");
		List<TimelineEntry> moments = new ArrayList<>();
		for (TimelineEntry e : fight.timeline) {
			long absolute = fight.startTick + e.tick;
			if (absolute < windowStart || absolute > deathTick || e.kind == Kind.DIED) continue;
			lines.add((absolute == deathTick ? "At death" : "-" + seconds(deathTick - absolute)) + " · " + e.text);
			moments.add(new TimelineEntry(deathTick - absolute, e.kind, e.text));
		}
		List<int[]> trace = new ArrayList<>();
		for (Sample s : fight.recent)
			if (s.hp != null && s.tick <= deathTick && deathTick - s.tick <= RECAP_TICKS) trace.add(new int[] {(int) (deathTick - s.tick), s.hp});

		long finalTick = Long.MIN_VALUE;
		for (Hit h : fight.recentHitsTaken) if (h.tick <= deathTick && h.tick > finalTick) finalTick = h.tick;
		int finalDamage = 0;
		Integer hpBefore = null;
		if (finalTick != Long.MIN_VALUE) {
			for (Hit h : fight.recentHitsTaken) if (h.tick == finalTick) finalDamage += h.amount;
			Sample before = latestAtOrBefore(finalTick - 1, s -> s.hp != null);
			hpBefore = before == null ? null : before.hp;
		}
		Sample read = latestAtOrBefore(deathTick, s -> true);
		boolean fresh = read != null && deathTick - read.tick <= RECAP_READ_TICKS;
		Protection protection = fresh ? read.protection : null;
		Integer foodLeft = fresh ? read.food : null;
		Integer brewLeft = fresh ? read.brewDoses : null;

		StringBuilder summary = new StringBuilder();
		if (finalTick == Long.MIN_VALUE) summary.append("Died. No final hit was seen.");
		else if (hpBefore != null) summary.append(hpBefore).append(" HP → took ").append(finalDamage).append(" damage → died.");
		else summary.append("Took ").append(finalDamage).append(" damage → died (HP before that hit unknown).");
		summary.append(' ');
		if (protection == null) summary.append("Protection prayer unknown.");
		else if (protection == Protection.NONE) summary.append("No protection prayer was on.");
		else summary.append(protection.label).append(" was on.");
		summary.append(' ').append(suppliesLeft(foodLeft, brewLeft));
		return new DeathRecap(summary.toString(), lines, hpBefore, finalDamage, protection == null ? null : protection.label,
			foodLeft, brewLeft, trace, moments);
	}

	static String suppliesLeft(Integer food, Integer brew) {
		if (food == null && brew == null) return "Supplies left unknown.";
		List<String> parts = new ArrayList<>();
		if (brew != null) parts.add(brew + (brew == 1 ? " brew dose" : " brew doses"));
		if (food != null) parts.add(food + " food");
		return String.join(" and ", parts) + " left.";
	}

	private Sample latestAtOrBefore(long tick, Predicate<Sample> usable) {
		Sample best = null;
		for (Sample s : fight.recent) if (s.tick <= tick && usable.test(s)) best = s;
		return best;
	}

	private Sample earliestWith(Predicate<Sample> usable) {
		for (Sample s : fight.recent) if (usable.test(s)) return s;
		return null;
	}

	private static String seconds(long ticks) { return String.format(Locale.ROOT, "%.1fs", ticks * 0.6); }

	private void finish(EndReason reason, long tick, long epochMs, FightOutcome outcome, boolean auto, DeathRecap recap) {
		Fight f = fight;
		fight = null;
		List<TimelineEntry> timeline = new ArrayList<>(f.timeline);
		if (f.timelineTrimmed) timeline.add(0, new TimelineEntry(0, Kind.NOTE, "Earlier moments were trimmed"));
		FightRecord record = new FightRecord(f.id, f.mode, f.startMs, Math.max(f.startMs, epochMs), Math.max(1, tick - f.startTick),
			f.wilderness, f.dealt, f.landed, f.zero, f.splashes, f.taken, f.hitsTaken, f.foodKnown ? f.food : null,
			f.brewKnown ? f.brew : null, f.otherKnown ? f.other : null, outcome, auto, reason, timeline, recap);
		finished.accept(record);
	}
}
