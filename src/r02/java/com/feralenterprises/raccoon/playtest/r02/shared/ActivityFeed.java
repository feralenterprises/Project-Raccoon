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
	default void previewLoot(String account, Map<String, String> raw,
			java.util.function.Consumer<com.feralenterprises.raccoon.playtest.r02.host.RuneLiteLootArchive.Preview> result) { result.accept(null); }
	default void saveLoot(String account, com.feralenterprises.raccoon.playtest.r02.host.RuneLiteLootArchive.Preview preview,
			java.util.function.BooleanSupplier current, java.util.function.Consumer<Boolean> result) { result.accept(false); }
	default void sessionCounts(String account, Map<String, Long> gameCounts) { }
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
		public final int iconItemId;

		public View(String account, String title, String state, boolean active, List<Row> rows, List<String> notes, int iconItemId) {
			this.account = Objects.requireNonNull(account);
			this.title = title == null ? "" : title; this.state = state == null ? "" : state; this.active = active;
			this.rows = Collections.unmodifiableList(rows); this.notes = Collections.unmodifiableList(notes); this.iconItemId = iconItemId;
		}

		@Override public boolean equals(Object o) {
			if (!(o instanceof View)) return false;
			View v = (View) o;
			return account.equals(v.account) && title.equals(v.title) && state.equals(v.state) && active == v.active && rows.equals(v.rows)
				&& notes.equals(v.notes) && iconItemId == v.iconItemId;
		}
		@Override public int hashCode() { return Objects.hash(account, title, state, active, rows, notes, iconItemId); }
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
