package com.feralenterprises.raccoon.playtest.r02.shared;

import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.host.AccountStore;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * PLAY: Current Activity from the signed-in account's own game signals, RuneLite-free and dependency-free. The PLAY
 * host provides the implementation over the Java 11 port of Burrow's activity engine (playtest/combat); REVIEW and demo
 * fixtures use {@link #NONE}. The plugin glue reads the client (read-only, on the client thread) and passes plain values
 * here; the engine never touches RuneLite. Views are delivered on the EDT, tagged with the account they describe.
 * Unsupported activity is unknown (no view), never simulated; idle time is not active time (Burrow's engine).
 */
public interface ActivityFeed {
	ActivityFeed NONE = new ActivityFeed() { };

	// ---------------------------------------------------------------- client thread (plugin glue)

	/** Bind to a signed-in account (opaque key); anything from an earlier account is cleared. */
	default void login(String accountKey, long tick) { }
	/** Install shared account persistence and the same-scope publication callback before accepting live data. */
	default void attachHistory(AccountStore store, Registry registry, Runnable refresh) { }
	default void projectHistory(String accountKey, FixtureSnapshot.Builder snapshot) { }
	default void setLootImportAction(java.util.function.BiConsumer<String, java.awt.Component> action) { }
	default void importLoot(String account, java.awt.Component parent) { }
    default java.time.Instant lootUpdated(String account) { return null; }
    default List<com.feralenterprises.raccoon.playtest.r02.fixture.ImportedLoot> importedLoot(String account) { return List.of(); }
	default void previewLoot(String account, Map<String, String> raw,
			java.util.function.Consumer<com.feralenterprises.raccoon.playtest.r02.host.RuneLiteLootArchive.Preview> result) { result.accept(null); }
	default void saveLoot(String account, com.feralenterprises.raccoon.playtest.r02.host.RuneLiteLootArchive.Preview preview,
			java.util.function.BooleanSupplier current, java.util.function.Consumer<Boolean> result) { result.accept(false); }
	default void sessionCounts(String account, Map<String, Long> gameCounts) { }
	/** Pause for a same-world scene load, preserving pending course evidence. */
	default void pauseForLoading(long tick) { pause(tick); }
	default void pause(long tick) { }
	default void resume(long tick) { }
	default void supplyAction(long tick, String option, int itemId, Map<Integer, Integer> before) { }
	default void observeSupplies(long tick, Map<Integer, Integer> after, boolean bankOpen) { }
	default boolean pendingSupplies() { return false; }
	default void loot(long tick, String type, String name, int amount, Map<Integer, Integer> items, Map<Integer, String> names) { }

	/** Signed out or the account changed: the view is withdrawn. */
	default void logout() { }
	/** Host stop: withdraws the view, retires queued publications and listeners; afterwards nothing is published. */
	default void close() { }
	/** Future that RuneLite can await on its shutdown thread without blocking the EDT. */
	default java.util.concurrent.Future<?> finishForShutdown() { return java.util.concurrent.CompletableFuture.completedFuture(null); }
	/** An XP gain (delta > 0) with the skill's new total; skill is RuneLite's display name ("Woodcutting"). */
	default void xp(long tick, String eventId, String skill, long delta, long total) { }
	default void xp(long tick, String eventId, String skill, long delta, long total, String boss) {
		xp(tick, eventId, skill, delta, total);
	}
	/** A game message (game, spam or message-box channel only). */
	default void chat(long tick, String eventId, String message) { }
	/** Exact game-object menu interaction; non-course interactions cancel any pending course click. */
	default void raeunInteraction(long tick, int objectId) { }
	/** Game/spam lap-duration receipt, never a lap by itself. */
	default void raeunLapReceipt(long tick, String eventId, String message) { }
	/** The whole carried inventory (item id to quantity) with game-cache names where readable. */
	default void inventory(long tick, Map<Integer, Integer> carried, Map<Integer, String> names) { }
	/** Once per game tick while signed in: bank or deposit box open, map regions, tile, animation, polled var values. */
	default void tick(long tick, boolean bankOpen, int[] regions, int x, int y, int plane, int animation, Map<Long, Integer> vars) { }
	/** The varbits ({0, id}) and varps ({1, id}) the engine reads; the glue polls exactly these. */
	default int[][] polledVars() { return new int[0][]; }
	/** True when the engine wants a fresh inventory baseline (after login, a hop or a loading pause). */
	default boolean needsInventory() { return false; }

	// ---------------------------------------------------------------- EDT (page)

	/** The latest view for the signed-in account, or null when nothing is tracked. */
	default View view() { return null; }
	/** Runs on the EDT when the view changes; returns a handle that removes the listener. */
	default Runnable onChange(Runnable listener) { return () -> { }; }

	/** Key for a polled var: {@code kind} 0 varbit, 1 varp. */
	static long varKey(int kind, int id) { return ((long) kind << 32) | (id & 0xffffffffL); }

	/** What Current Activity shows: Burrow's own words and evidence tags, never upgraded on the way to the screen. */
	final class View {
		public final String account, title, state;
		public final boolean active;
		public final List<Row> rows;
		public final List<String> notes;
		public final Long attributedXp;
		public final List<Row> observedLoot;
		public final Map<Integer, Long> bossLoot;
		public final int iconItemId;
		/** The activity's engine identifier (for example {@code prison_of_raeun}); empty when the engine gave none. */
		public final String activityId;
		/** Prison of Ræun course evidence for this activity session; null for every other activity. */
		public final Course course;

		public View(String account, String title, String state, boolean active, List<Row> rows, List<String> notes, int iconItemId) {
			this(account, title, state, active, rows, notes, iconItemId, "", null);
		}

		public View(String account, String title, String state, boolean active, List<Row> rows, List<String> notes, int iconItemId,
				String activityId, Course course) {
			this(account, title, state, active, rows, notes, iconItemId, activityId, course, null, List.of());
		}

		public View(String account, String title, String state, boolean active, List<Row> rows, List<String> notes, int iconItemId,
				String activityId, Course course, Long attributedXp, List<Row> observedLoot) {
            this(account, title, state, active, rows, notes, iconItemId, activityId, course, attributedXp, observedLoot, Map.of());
        }

        public View(String account, String title, String state, boolean active, List<Row> rows, List<String> notes, int iconItemId,
                String activityId, Course course, Long attributedXp, List<Row> observedLoot, Map<Integer, Long> bossLoot) {
            this.bossLoot = Map.copyOf(bossLoot);
            this.attributedXp = attributedXp;
			this.observedLoot = List.copyOf(observedLoot);
			this.account = Objects.requireNonNull(account);
			this.title = title == null ? "" : title; this.state = state == null ? "" : state; this.active = active;
			this.rows = Collections.unmodifiableList(rows); this.notes = Collections.unmodifiableList(notes); this.iconItemId = iconItemId;
			this.activityId = activityId == null ? "" : activityId; this.course = course;
		}

		@Override public boolean equals(Object o) {
			if (!(o instanceof View)) return false;
			View v = (View) o;
			return account.equals(v.account) && title.equals(v.title) && state.equals(v.state) && active == v.active && rows.equals(v.rows)
				&& notes.equals(v.notes) && iconItemId == v.iconItemId && activityId.equals(v.activityId) && Objects.equals(course, v.course)
				&& Objects.equals(attributedXp, v.attributedXp) && observedLoot.equals(v.observedLoot) && bossLoot.equals(v.bossLoot);
		}
		@Override public int hashCode() { return Objects.hash(account, title, state, active, rows, notes, iconItemId, activityId, course, attributedXp, observedLoot, bossLoot); }
	}

	/**
	 * Prison of Ræun evidence, current login only, built by the engine from observations (no simulated values). Ticks are
	 * game ticks (0.6 s). Counts are what was observed; a value the engine does not observe is absent here, not zero.
	 */
	final class Course {
		public final int laps, partialLaps, courseClicks, chestOpens, lapClicks, strayCount;
		/** -1 when no lap receipt has been read. */
		public final long bestLapMillis;
		public final long timedLapMillis, timedLaps, courseTicks, handsFreeTicks, chestThievingXp, lapAgilityXp, lapTicks, strayXp;
		/** Acquired Sunken treasure units corroborated by a chest opening; 0 when no quantity was witnessed. */
		public final long sunkenTreasure;
		/** A course click is waiting for its XP (an obstacle in progress). */
		public final boolean obstaclePending;
		public final List<Lap> history;
		public final List<Stray> strays;

		public Course(int laps, int partialLaps, int courseClicks, int chestOpens, int lapClicks, int strayCount, long bestLapMillis,
				long timedLapMillis, long timedLaps, long courseTicks, long handsFreeTicks, long chestThievingXp, long lapAgilityXp,
				long lapTicks, long strayXp, boolean obstaclePending, List<Lap> history, List<Stray> strays) {
			this(laps, partialLaps, courseClicks, chestOpens, lapClicks, strayCount, bestLapMillis, timedLapMillis,
				timedLaps, courseTicks, handsFreeTicks, chestThievingXp, lapAgilityXp, lapTicks, strayXp, obstaclePending, history, strays, 0);
		}

		public Course(int laps, int partialLaps, int courseClicks, int chestOpens, int lapClicks, int strayCount, long bestLapMillis,
				long timedLapMillis, long timedLaps, long courseTicks, long handsFreeTicks, long chestThievingXp, long lapAgilityXp,
				long lapTicks, long strayXp, boolean obstaclePending, List<Lap> history, List<Stray> strays, long sunkenTreasure) {
			this.sunkenTreasure = sunkenTreasure;
			this.laps = laps; this.partialLaps = partialLaps; this.courseClicks = courseClicks; this.chestOpens = chestOpens;
			this.lapClicks = lapClicks; this.strayCount = strayCount; this.bestLapMillis = bestLapMillis; this.timedLapMillis = timedLapMillis;
			this.timedLaps = timedLaps; this.courseTicks = courseTicks; this.handsFreeTicks = handsFreeTicks;
			this.chestThievingXp = chestThievingXp; this.lapAgilityXp = lapAgilityXp; this.lapTicks = lapTicks; this.strayXp = strayXp;
			this.obstaclePending = obstaclePending;
			this.history = Collections.unmodifiableList(new java.util.ArrayList<>(history));
			this.strays = Collections.unmodifiableList(new java.util.ArrayList<>(strays));
		}

		private List<Object> key() {
			return java.util.Arrays.asList(laps, partialLaps, courseClicks, chestOpens, lapClicks, strayCount, bestLapMillis, timedLapMillis,
				timedLaps, courseTicks, handsFreeTicks, chestThievingXp, lapAgilityXp, lapTicks, strayXp, obstaclePending, history, strays, sunkenTreasure);
		}
		@Override public boolean equals(Object o) { return o instanceof Course && key().equals(((Course) o).key()); }
		@Override public int hashCode() { return key().hashCode(); }

		/** One counted lap: {@code millis} from the game's receipt (-1 unreadable). */
		public static final class Lap {
			public final int index, clicks, chestOpens;
			public final long millis, agilityXp, courseTicks, handsFreeTicks;
			public Lap(int index, long millis, long agilityXp, int clicks, long courseTicks, long handsFreeTicks, int chestOpens) {
				this.index = index; this.millis = millis; this.agilityXp = agilityXp; this.clicks = clicks; this.courseTicks = courseTicks;
				this.handsFreeTicks = handsFreeTicks; this.chestOpens = chestOpens;
			}
			private List<Long> key() { return java.util.Arrays.asList((long) index, millis, agilityXp, (long) clicks, courseTicks, handsFreeTicks, (long) chestOpens); }
			@Override public boolean equals(Object o) { return o instanceof Lap && key().equals(((Lap) o).key()); }
			@Override public int hashCode() { return key().hashCode(); }
		}

		/** Course-adjacent Agility XP the course did not claim, and why. */
		public static final class Stray {
			public final long amount;
			public final int lastObject;
			public final String reason;
			public Stray(long amount, int lastObject, String reason) { this.amount = amount; this.lastObject = lastObject; this.reason = reason == null ? "" : reason; }
			@Override public boolean equals(Object o) {
				return o instanceof Stray && amount == ((Stray) o).amount && lastObject == ((Stray) o).lastObject && reason.equals(((Stray) o).reason);
			}
			@Override public int hashCode() { return Objects.hash(amount, lastObject, reason); }
		}
	}

	/** One line: label, value (Burrow's dash when unknown) and its evidence tag (empty: observed). */
	final class Row {
		public final String label, value, tag;
		public final int itemId;
		public final boolean indent;

		public Row(String label, String value, String tag, int itemId, boolean indent) {
			this.label = label == null ? "" : label; this.value = value == null ? "" : value; this.tag = tag == null ? "" : tag;
			this.itemId = itemId; this.indent = indent;
		}

		@Override public boolean equals(Object o) {
			if (!(o instanceof Row)) return false;
			Row r = (Row) o;
			return label.equals(r.label) && value.equals(r.value) && tag.equals(r.tag) && itemId == r.itemId && indent == r.indent;
		}
		@Override public int hashCode() { return Objects.hash(label, value, tag, itemId, indent); }
	}
}
