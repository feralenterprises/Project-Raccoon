package com.feralenterprises.raccoon.playtest.r02.combat;

import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.host.AccountStore;
import gg.feral.burrow.core.CompletedSessionHistory;
import gg.feral.burrow.core.activity.Activities;
import gg.feral.burrow.core.activity.ActivityAdapter;
import gg.feral.burrow.core.activity.ActivityEngine;
import gg.feral.burrow.core.activity.Bosses;
import gg.feral.burrow.core.activity.ActivitySession;
import gg.feral.burrow.core.activity.CurrentActivitySnapshot;
import gg.feral.burrow.core.activity.CurrentActivityText;
import gg.feral.burrow.core.activity.Observation;
import gg.feral.burrow.core.activity.RaeunAdapter;
import gg.feral.burrow.core.activity.RuleAdapter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import javax.swing.SwingUtilities;
import net.runelite.api.gameval.AnimationID;

/**
 * PLAY: Current Activity through Burrow's own engine ({@link ActivityEngine} with {@link Activities#all}), fed plain
 * values by the plugin glue on the client thread, exactly as Burrow's CurrentActivityFeed fed it (that class read
 * RuneLite itself; here the glue does, so every client read stays in the scanned, read-only glue). The engine decides
 * what is active, idle, paused or unknown; nothing here infers an activity. The scope object is new for each login and
 * compared by reference inside the engine, so a late event from an earlier account cannot write into the current one.
 * Views go to the EDT only when Burrow's words change, tagged with the account they describe.
 */
public final class BurrowActivityFeed implements ActivityFeed {
	/** Burrow's CurrentActivityFeed sets, verbatim (RuneLite's own woodcutting, fishing and mining animations). */
	static final Set<Integer> CHOPPING = Set.of(AnimationID.HUMAN_WOODCUTTING_BRONZE_AXE, AnimationID.HUMAN_WOODCUTTING_IRON_AXE,
        AnimationID.HUMAN_WOODCUTTING_STEEL_AXE, AnimationID.HUMAN_WOODCUTTING_BLACK_AXE,
        AnimationID.HUMAN_WOODCUTTING_MITHRIL_AXE, AnimationID.HUMAN_WOODCUTTING_ADAMANT_AXE,
        AnimationID.HUMAN_WOODCUTTING_RUNE_AXE, AnimationID.HUMAN_WOODCUTTING_GILDED_AXE,
        AnimationID.HUMAN_WOODCUTTING_DRAGON_AXE, AnimationID.HUMAN_WOODCUTTING_TRAILBLAZER_AXE_NO_INFERNAL,
        AnimationID.HUMAN_WOODCUTTING_INFERNAL_AXE, AnimationID.HUMAN_WOODCUTTING_3A_AXE,
        AnimationID.HUMAN_WOODCUTTING_CRYSTAL_AXE, AnimationID.HUMAN_WOODCUTTING_TRAILBLAZER_RELOADED_AXE_NO_INFERNAL,
        AnimationID.HUMAN_WOODCUTTING_TRAILBLAZER_AXE, AnimationID.HUMAN_WOODCUTTING_TRAILBLAZER_RELOADED_AXE,
        AnimationID.FORESTRY_2H_AXE_CHOPPING_BRONZE, AnimationID.FORESTRY_2H_AXE_CHOPPING_IRON,
        AnimationID.FORESTRY_2H_AXE_CHOPPING_STEEL, AnimationID.FORESTRY_2H_AXE_CHOPPING_BLACK,
        AnimationID.FORESTRY_2H_AXE_CHOPPING_MITHRIL, AnimationID.FORESTRY_2H_AXE_CHOPPING_ADAMANT,
        AnimationID.FORESTRY_2H_AXE_CHOPPING_RUNE, AnimationID.FORESTRY_2H_AXE_CHOPPING_DRAGON,
        AnimationID.FORESTRY_2H_AXE_CHOPPING_CRYSTAL, AnimationID.FORESTRY_2H_AXE_CHOPPING_CRYSTAL_INACTIVE,
        AnimationID.FORESTRY_2H_AXE_CHOPPING_3A);
	static final Set<Integer> FISHING = Set.of(AnimationID.HUMAN_SMALLNET, AnimationID.HUMAN_LARGENET, AnimationID.HUMAN_LOBSTER, AnimationID.HUMAN_OCTOPUS_POT,
        AnimationID.HUMAN_HARPOON, AnimationID.HUMAN_HARPOON_BARBED, AnimationID.HUMAN_HARPOON_DRAGON,
        AnimationID.HUMAN_HARPOON_TRAILBLAZER_NO_INFERNAL, AnimationID.HUMAN_HARPOON_INFERNAL,
        AnimationID.HUMAN_HARPOON_CRYSTAL, AnimationID.HUMAN_HARPOON_LEAGUE_TRAILBLAZER,
        AnimationID.HUMAN_HARPOON_TRAILBLAZER_RELOADED_NO_INFERNAL, AnimationID.HUMAN_HARPOON_TRAILBLAZER,
        AnimationID.HUMAN_HARPOON_TRAILBLAZER_RELOADED, AnimationID.HUMAN_FISHING_CASTING,
        AnimationID.BRUT_PLAYER_HAND_FISHING_END_BLANK, AnimationID.HUMAN_FISHING_CASTING_PEARL,
        AnimationID.HUMAN_FISHING_CASTING_PEARL_FLY, AnimationID.HUMAN_FISHING_CASTING_PEARL_BRUT,
        AnimationID.HUMAN_FISHING_CASTING_PEARL_OILY, AnimationID.HUMAN_FISH_ONSPOT, AnimationID.HUMAN_FISH_ONSPOT_PEARL,
        AnimationID.HUMAN_FISH_ONSPOT_PEARL_FLY, AnimationID.HUMAN_FISH_ONSPOT_PEARL_BRUT,
        AnimationID.HUMAN_FISHING_ONSPOT_BRUT);
	static final Set<Integer> MINING = Set.of(AnimationID.HUMAN_MINING_3A_PICKAXE, AnimationID.HUMAN_MINING_3A_PICKAXE_NOREACHFORWARD,
        AnimationID.HUMAN_MINING_3A_PICKAXE_WALL, AnimationID.HUMAN_MINING_ADAMANT_PICKAXE,
        AnimationID.HUMAN_MINING_ADAMANT_PICKAXE_NOREACHFORWARD, AnimationID.HUMAN_MINING_ADAMANT_PICKAXE_WALL,
        AnimationID.HUMAN_MINING_BLACK_PICKAXE, AnimationID.HUMAN_MINING_BLACK_PICKAXE_NOREACHFORWARD,
        AnimationID.HUMAN_MINING_BLACK_PICKAXE_WALL, AnimationID.HUMAN_MINING_BRONZE_PICKAXE,
        AnimationID.HUMAN_MINING_BRONZE_PICKAXE_NOREACHFORWARD, AnimationID.HUMAN_MINING_BRONZE_PICKAXE_WALL,
        AnimationID.HUMAN_MINING_CRYSTAL_PICKAXE, AnimationID.HUMAN_MINING_CRYSTAL_PICKAXE_NOREACHFORWARD,
        AnimationID.HUMAN_MINING_CRYSTAL_PICKAXE_WALL, AnimationID.HUMAN_MINING_DRAGON_PICKAXE,
        AnimationID.HUMAN_MINING_DRAGON_PICKAXE_NOREACHFORWARD, AnimationID.HUMAN_MINING_DRAGON_PICKAXE_PRETTY,
        AnimationID.HUMAN_MINING_DRAGON_PICKAXE_PRETTY_NOREACHFORWARD,
        AnimationID.HUMAN_MINING_DRAGON_PICKAXE_PRETTY_WALL, AnimationID.HUMAN_MINING_DRAGON_PICKAXE_WALL,
        AnimationID.HUMAN_MINING_GILDED_PICKAXE, AnimationID.HUMAN_MINING_GILDED_PICKAXE_NOREACHFORWARD,
        AnimationID.HUMAN_MINING_GILDED_PICKAXE_WALL, AnimationID.HUMAN_MINING_INFERNAL_PICKAXE,
        AnimationID.HUMAN_MINING_INFERNAL_PICKAXE_NOREACHFORWARD,
        AnimationID.HUMAN_MINING_INFERNAL_PICKAXE_WALL, AnimationID.HUMAN_MINING_IRON_PICKAXE,
        AnimationID.HUMAN_MINING_IRON_PICKAXE_NOREACHFORWARD, AnimationID.HUMAN_MINING_IRON_PICKAXE_WALL,
        AnimationID.HUMAN_MINING_LEAGUE_TRAILBLAZER_PICKAXE,
        AnimationID.HUMAN_MINING_LEAGUE_TRAILBLAZER_PICKAXE_NOREACHFORWARD,
        AnimationID.HUMAN_MINING_LEAGUE_TRAILBLAZER_PICKAXE_WALL, AnimationID.HUMAN_MINING_MITHRIL_PICKAXE,
        AnimationID.HUMAN_MINING_MITHRIL_PICKAXE_NOREACHFORWARD, AnimationID.HUMAN_MINING_MITHRIL_PICKAXE_WALL,
        AnimationID.HUMAN_MINING_RUNE_PICKAXE, AnimationID.HUMAN_MINING_RUNE_PICKAXE_NOREACHFORWARD,
        AnimationID.HUMAN_MINING_RUNE_PICKAXE_WALL, AnimationID.HUMAN_MINING_STEEL_PICKAXE,
        AnimationID.HUMAN_MINING_STEEL_PICKAXE_NOREACHFORWARD, AnimationID.HUMAN_MINING_STEEL_PICKAXE_WALL,
        AnimationID.HUMAN_MINING_TRAILBLAZER_PICKAXE,
        AnimationID.HUMAN_MINING_TRAILBLAZER_PICKAXE_NOREACHFORWARD,
        AnimationID.HUMAN_MINING_TRAILBLAZER_PICKAXE_NO_INFERNAL,
        AnimationID.HUMAN_MINING_TRAILBLAZER_PICKAXE_NO_INFERNAL_NOREACHFORWARD,
        AnimationID.HUMAN_MINING_TRAILBLAZER_PICKAXE_NO_INFERNAL_WALL,
        AnimationID.HUMAN_MINING_TRAILBLAZER_PICKAXE_WALL,
        AnimationID.HUMAN_MINING_TRAILBLAZER_RELOADED_PICKAXE,
        AnimationID.HUMAN_MINING_TRAILBLAZER_RELOADED_PICKAXE_NOREACHFORWARD,
        AnimationID.HUMAN_MINING_TRAILBLAZER_RELOADED_PICKAXE_NO_INFERNAL,
        AnimationID.HUMAN_MINING_TRAILBLAZER_RELOADED_PICKAXE_NO_INFERNAL_NOREACHFORWARD,
        AnimationID.HUMAN_MINING_TRAILBLAZER_RELOADED_PICKAXE_NO_INFERNAL_WALL,
        AnimationID.HUMAN_MINING_TRAILBLAZER_RELOADED_PICKAXE_WALL, AnimationID.HUMAN_MINING_ZALCANO_PICKAXE,
        AnimationID.HUMAN_MINING_ZALCANO_PICKAXE_NOREACHFORWARD, AnimationID.HUMAN_MINING_ZALCANO_PICKAXE_WALL,
        AnimationID.PICKAXE_POWER_SWING_3A, AnimationID.PICKAXE_POWER_SWING_ADAMANT,
        AnimationID.PICKAXE_POWER_SWING_BLACK, AnimationID.PICKAXE_POWER_SWING_BRONZE,
        AnimationID.PICKAXE_POWER_SWING_CRYSTAL, AnimationID.PICKAXE_POWER_SWING_DRAGON,
        AnimationID.PICKAXE_POWER_SWING_GILDED, AnimationID.PICKAXE_POWER_SWING_INFERNAL,
        AnimationID.PICKAXE_POWER_SWING_IRON, AnimationID.PICKAXE_POWER_SWING_LEAGUE_TRAILBLAZER,
        AnimationID.PICKAXE_POWER_SWING_MITHRIL, AnimationID.PICKAXE_POWER_SWING_PRETTY,
        AnimationID.PICKAXE_POWER_SWING_RUNE, AnimationID.PICKAXE_POWER_SWING_STEEL,
        AnimationID.PICKAXE_POWER_SWING_TRAILBLAZER, AnimationID.PICKAXE_POWER_SWING_TRAILBLAZER_NO_INFERNAL,
        AnimationID.PICKAXE_POWER_SWING_ZALCANO);

	private final BiConsumer<String, String> record;
	private final List<ActivityAdapter> adapters = Activities.all(new Activities.Animations(CHOPPING, FISHING, MINING));
	private final ActivityEngine engine = new ActivityEngine(adapters);
	private final int[][] polled;
	/** Client thread. */
	private Object scope;
	private String account;
	private SlayerProgress task = new SlayerProgress();
	private FixtureSnapshot.SlayerAssignment observed = FixtureSnapshot.SlayerAssignment.unknown();

	/** EDT delivery cannot advance the activity clock. Apply coherent observations on the next client tick. */
	public synchronized void slayer(FixtureSnapshot snapshot) {
		if (closed || scope == null) return;
		observed = snapshot.scope().live() && snapshot.scope().account().equals(account)
			? snapshot.slayer() : FixtureSnapshot.SlayerAssignment.unknown();
	}

	private void clearSlayer() {
		task = new SlayerProgress();
		observed = FixtureSnapshot.SlayerAssignment.unknown();
		// Boss loot pairing never crosses a login or account (ACT-BOSS-01).
		pendingLoot = null;
	}
	private volatile SessionRecorder sessions;
	private volatile BiConsumer<String, java.awt.Component> lootImport;
	private CurrentActivityText.View lastText;
	private ActivityFeed.Course lastCourse;
	private List<CurrentActivitySnapshot.Drop> lastBossLoot = List.of();
	/**
	 * Publication epoch: advanced at every login, logout and close (client thread or EDT). A view queued for the EDT is
	 * applied only if no epoch began since, so nothing from an earlier login (even of the same account) or after close
	 * is ever shown.
	 */
	private final java.util.concurrent.atomic.AtomicLong epoch = new java.util.concurrent.atomic.AtomicLong();
	private volatile boolean closed;
	/** EDT. */
	private View view;
	private final List<Runnable> listeners = new CopyOnWriteArrayList<>();

	public BurrowActivityFeed(BiConsumer<String, String> record) {
		this.record = Objects.requireNonNull(record);
		Set<Long> seen = new HashSet<>();
		List<int[]> vars = new ArrayList<>();
		for (ActivityAdapter a : adapters)
			if (a instanceof RuleAdapter)
				for (int[] v : ((RuleAdapter) a).vars())
					if (seen.add(ActivityFeed.varKey(v[0], v[1]))) vars.add(v.clone());
		polled = vars.toArray(new int[0][]);
	}

	// ---------------------------------------------------------------- client thread

	public interface SessionFiles {
		/** Null update reads only. Changes require an atomic account-specific read/modify/write. */
		default byte[] mergeActivity(String account, java.util.function.UnaryOperator<byte[]> update) throws java.io.IOException {
			throw new java.io.IOException("Activity totals unavailable");
		}
		CompletedSessionHistory open(String account) throws java.io.IOException;
		List<com.feralenterprises.raccoon.playtest.r02.fixture.ImportedLoot> readLoot(String account) throws java.io.IOException;
        default java.time.Instant lootUpdated(String account) throws java.io.IOException { return null; }
		void writeLoot(String account, com.feralenterprises.raccoon.playtest.r02.host.RuneLiteLootArchive.Preview preview)
			throws java.io.IOException;
	}

	public synchronized void attachHistory(AccountStore store, Registry registry, Runnable refresh, SessionFiles files) {
		sessions = new SessionRecorder(store, registry, refresh, record, System::currentTimeMillis, files);
		if (!closed && account != null) sessions.login(account);
	}

	@Override public synchronized void attachHistory(AccountStore store, Registry registry, Runnable refresh) {
		sessions = new SessionRecorder(store, registry, refresh, record, System::currentTimeMillis);
		if (!closed && account != null) sessions.login(account);
	}

	@Override public void projectHistory(String accountKey, FixtureSnapshot.Builder snapshot) {
		SessionRecorder recorder = sessions;
		if (recorder != null) recorder.project(accountKey, snapshot);
	}

	@Override public void setLootImportAction(BiConsumer<String, java.awt.Component> action) { lootImport = action; }

    @Override public java.time.Instant lootUpdated(String account) {
        SessionRecorder recorder = sessions;
        return recorder == null ? null : recorder.lootUpdated(account);
    }

    @Override public List<com.feralenterprises.raccoon.playtest.r02.fixture.ImportedLoot> importedLoot(String account) {
        SessionRecorder recorder = sessions;
        return recorder == null ? List.of() : recorder.importedLoot(account);
    }

	@Override public void importLoot(String account, java.awt.Component parent) {
		BiConsumer<String, java.awt.Component> action = lootImport;
		if (!closed && action != null) action.accept(account, parent);
	}

	@Override public void previewLoot(String account, Map<String, String> raw,
			java.util.function.Consumer<com.feralenterprises.raccoon.playtest.r02.host.RuneLiteLootArchive.Preview> result) {
		SessionRecorder recorder = sessions;
		if (recorder == null) result.accept(null);
		else recorder.preview(account, raw, result);
	}

	@Override public void saveLoot(String account, com.feralenterprises.raccoon.playtest.r02.host.RuneLiteLootArchive.Preview preview,
			java.util.function.BooleanSupplier current, java.util.function.Consumer<Boolean> result) {
		SessionRecorder recorder = sessions;
		if (recorder == null) result.accept(false);
		else recorder.importLoot(account, preview, current, result);
	}

	@Override public synchronized void login(String accountKey, long tick) {
		if (closed) return;
		if (accountKey == null) { logout(); return; }
		if (accountKey.equals(account) && scope != null) return;
		if (scope != null) {
			List<CurrentActivitySnapshot> ended = engine.clear(scope);
			if (sessions != null) sessions.activities(ended);
		}
		clearSlayer();
		scope = new Object();
		account = accountKey;
		if (sessions != null) sessions.login(accountKey);
		lastText = null;
		lastCourse = null;
		lastBossLoot = List.of();
		epoch.incrementAndGet();
		engine.bind(scope, tick);
		// The glue forwards XP only from the game's own skill totals: the feed is available while signed in.
		engine.observe(scope, new Observation.XpFeed(tick, true, ""));
		publish(null);
		record.accept("activity", "bound to the signed-in account");
	}

	@Override public synchronized void logout() { finish(CompletedSessionHistory.CONFIRMED_LOGOUT); }

	private java.util.concurrent.Future<?> terminalWrite = java.util.concurrent.CompletableFuture.completedFuture(null);

	private void finish(String terminal) {
		List<CurrentActivitySnapshot> ended = scope == null ? List.of() : engine.clear(scope);
		if (sessions != null) {
			sessions.activities(ended);
			terminalWrite = sessions.finish(terminal);
		}
		clearSlayer();
		scope = null;
		account = null;
		lastText = null;
		lastCourse = null;
		lastBossLoot = List.of();
		epoch.incrementAndGet();
		publish(null);
	}

	@Override public synchronized java.util.concurrent.Future<?> finishForShutdown() {
		close();
		return terminalWrite;
	}

	@Override public synchronized void close() {
		if (closed) return;
		finish(CompletedSessionHistory.CLIENT_CLOSED);
		closed = true;
		epoch.incrementAndGet();
		listeners.clear();
		SwingUtilities.invokeLater(() -> view = null);
		record.accept("activity", "Current Activity engine closed");
	}

	@Override public synchronized void xp(long tick, String eventId, String skill, long delta, long total) {
		xp(tick, eventId, skill, delta, total, null);
	}

	@Override public synchronized void xp(long tick, String eventId, String skill, long delta, long total, String boss) {
		if (scope == null || eventId == null || skill == null || delta <= 0) return;
		boolean accepted = engine.observe(scope, new Observation.XpGain(tick, eventId, skill, delta, Math.max(-1, total), boss));
		if (accepted && sessions != null) sessions.xp(skill, delta);
	}

	@Override public synchronized void sessionCounts(String account, Map<String, Long> counts) {
		if (sessions != null) sessions.gameCounts(account, counts);
	}

	@Override public synchronized void pauseForLoading(long tick) {
		if (scope != null) engine.pauseForLoading(scope, tick);
		if (sessions != null) sessions.pause();
	}

	@Override public synchronized void pause(long tick) {
		clearSlayer();
		if (scope != null) engine.pause(scope, tick);
		if (sessions != null) sessions.pause();
	}

	@Override public synchronized void resume(long tick) { if (scope != null) engine.resume(scope, tick); }

	@Override public synchronized void supplyAction(long tick, String option, int itemId, Map<Integer, Integer> before) {
		if (sessions != null) sessions.supplyAction(tick, option, itemId, before);
	}

	@Override public synchronized void observeSupplies(long tick, Map<Integer, Integer> after, boolean bankOpen) {
		if (sessions != null) sessions.observeSupplies(tick, after, bankOpen);
	}

	@Override public synchronized boolean pendingSupplies() { return sessions != null && sessions.pendingSupplies(); }

	@Override public synchronized void loot(long tick, String type, String name, int amount,
			Map<Integer, Integer> items, Map<Integer, String> names) {
		if (scope == null) return;
		String current = engine.snapshot(scope).activityId();
		Observation.Loot loot = new Observation.Loot(tick, name, items, names);
		if (("EVENT".equals(type) && "Guardians of the Rift".equalsIgnoreCase(name))
				|| ("NPC".equals(type) && "slayer".equals(current) && amount > 0 && task.matches(name))) {
			if (sessions != null) sessions.loot(type, name, amount, items, names);
			engine.observe(scope, loot);
			return;
		}
		boolean npc = "NPC".equals(type) || "EVENT".equals(type);
		Bosses.Spec source = npc ? Bosses.byGameName(name) : null;
		Bosses.Spec boss = current != null && current.startsWith("boss:") ? Bosses.all().get(current.substring(5)) : null;
		// ACT-BOSS-01: a demi-boss's own loot is its kill; otherwise boss loot follows the kill line it belongs to.
		boolean paired = npc && ((source != null && source.lootOnly) || (boss != null && boss == source));
		Bosses.Spec owner = source != null && source.lootOnly ? source : boss;
		// Saved under the encounter it was paired with, so Chronicle finds loot from differently named NPCs or chests.
		if (sessions != null) sessions.loot(type, paired && owner != null ? owner.name : name, amount, items, names);
		if (!npc) return;
		if (paired) {
			engine.observe(scope, loot);
			if (sessions != null) sessions.bossKills(engine.bossKills(scope));
			pendingLoot = null;
			publishSnapshot(engine.snapshot(scope));
		} else {
			pendingLoot = loot;
		}
	}

	/** ACT-BOSS-01: loot reported a few ticks before its own kill line is replayed once that kill starts the trip. */
	private static final int EARLY_LOOT_TICKS = 5;
	private Observation.Loot pendingLoot;

	@Override public synchronized void chat(long tick, String eventId, String message) {
		if (scope == null || message == null) return;
		boolean accepted = engine.observe(scope, new Observation.Chat(tick, eventId, message));
		Bosses.Spec killed = accepted ? Bosses.killed(message) : null;
		if (killed == null) return;
		if (sessions != null) sessions.bossKills(engine.bossKills(scope));
		Observation.Loot early = pendingLoot;
		pendingLoot = null;
		if (early != null && Bosses.byGameName(early.source()) == killed && tick - early.tick() <= EARLY_LOOT_TICKS && ("boss:" + killed.key).equals(engine.snapshot(scope).activityId()))
			engine.observe(scope, new Observation.Loot(tick, early.source(), early.items(), early.names()));
		publishSnapshot(engine.snapshot(scope));
	}

	@Override public synchronized void raeunInteraction(long tick, int objectId) {
		if (scope != null) engine.observe(scope, new Observation.RaeunClick(tick, objectId));
	}

	@Override public synchronized void raeunLapReceipt(long tick, String eventId, String message) {
		if (scope != null && gg.feral.burrow.core.activity.RaeunAdapter.isLapReceipt(message))
			engine.observe(scope, new Observation.RaeunLapReceipt(tick, eventId, message));
	}

	@Override public synchronized void inventory(long tick, Map<Integer, Integer> carried, Map<Integer, String> names) {
		if (scope == null || carried == null) return;
		engine.observe(scope, new Observation.Inventory(tick, carried, names == null ? Collections.emptyMap() : names));
	}

	@Override public synchronized void tick(long tick, boolean bankOpen, int[] regions, int x, int y, int plane, int animation, Map<Long, Integer> vars) {
		if (scope == null) return;
		Observation.AssignmentProgress assignment = task.update(tick, observed,
			vars == null ? null : vars.get(ActivityFeed.varKey(1, 394)));
		if (assignment != null) engine.observe(scope, assignment);
		else if (!task.available()) engine.clearSlayerAssignment(scope);
		engine.observe(scope, new Observation.Bank(tick, bankOpen));
		if (regions != null) engine.observe(scope, new Observation.Place(tick, regions, plane));
		if (vars != null)
			for (int[] v : polled) {
				Integer value = vars.get(ActivityFeed.varKey(v[0], v[1]));
				if (value != null) engine.observe(scope, new Observation.Var(tick, v[0] == 1, v[1], value));
			}
		if (x >= 0 && y >= 0) engine.observe(scope, new Observation.Position(tick, x, y, plane));
		if (CHOPPING.contains(animation) || FISHING.contains(animation) || MINING.contains(animation))
			engine.observe(scope, new Observation.Animation(tick, animation));
		engine.observe(scope, new Observation.Tick(tick));
		CurrentActivitySnapshot snap = engine.snapshot(scope);
		if (sessions != null) {
			sessions.observedHistory(engine.history(scope));
			sessions.observeCourse(snap);
			sessions.tick(snap.displayName());
		}
		publishSnapshot(snap);
    }

    private void publishSnapshot(CurrentActivitySnapshot snap) {
        CurrentActivityText.View text = CurrentActivityText.of(snap);
		if (sessions != null) text = sessions.withTotals(text, snap);
		ActivityFeed.Course course = snap.course() == null ? null : course(snap.course(), snap.lootQuantity(RaeunAdapter.SUNKEN_TREASURE));
		List<CurrentActivitySnapshot.Drop> bossLoot = snap.activityId() != null && snap.activityId().startsWith("boss:")
            ? snap.loot() : List.of();
        if (text.equals(lastText) && Objects.equals(course, lastCourse) && lastBossLoot.equals(bossLoot)) return;
        lastBossLoot = bossLoot;
		lastText = text;
		lastCourse = course;
		publish(text.visible() ? convert(account, snap, text, course) : null);
	}

	@Override public int[][] polledVars() {
		int[][] out = new int[polled.length][];
		for (int i = 0; i < polled.length; i++) out[i] = polled[i].clone();
		return out;
	}

	@Override public synchronized boolean needsInventory() { return scope != null && engine.needsInventory(scope); }

	// ---------------------------------------------------------------- EDT

	@Override public View view() {
		if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("EDT only");
		return view;
	}

	@Override public Runnable onChange(Runnable listener) {
		if (closed) return () -> { };
		listeners.add(listener);
		return () -> listeners.remove(listener);
	}

	private void publish(View next) {
		if (closed) return;
		long at = epoch.get();
		SwingUtilities.invokeLater(() -> {
			if (closed || at != epoch.get() || Objects.equals(view, next)) return;
			view = next;
			for (Runnable r : listeners) {
				try { r.run(); } catch (RuntimeException e) { record.accept("activity", "listener failed (" + e.getClass().getSimpleName() + ")"); }
			}
		});
	}

	/** Burrow's words and evidence tags, unchanged; active only in Burrow's ACTIVE state. */
	static View convert(String account, CurrentActivitySnapshot snap, CurrentActivityText.View t) { return convert(account, snap, t, null); }

	/** The engine's Ræun evidence, copied as plain values (no account identifiers, no engine types). */
	static ActivityFeed.Course course(RaeunAdapter.CourseDetail d, long sunkenTreasure) {
		List<ActivityFeed.Course.Lap> laps = new ArrayList<>();
		for (gg.feral.burrow.core.activity.RaeunAdapter.Lap l : d.history)
			laps.add(new ActivityFeed.Course.Lap(l.index, l.millis, l.agilityXp, l.clicks, l.courseTicks, 0, l.chestOpens));
		List<ActivityFeed.Course.Stray> strays = new ArrayList<>();
		for (gg.feral.burrow.core.activity.RaeunAdapter.Stray s : d.strays) strays.add(new ActivityFeed.Course.Stray(s.amount, s.lastObject, s.reason));
		return new ActivityFeed.Course(d.laps, d.partialLaps, d.courseClicks, d.chestOpens, d.lapClicks, d.strayCount, d.bestLapMillis,
			d.timedLapMillis, d.timedLaps, d.courseTicks, 0, d.chestThievingXp, d.lapAgilityXp, d.lapTicks, d.strayXp,
			d.pendingObject != 0, laps, strays, sunkenTreasure);
	}

	static View convert(String account, CurrentActivitySnapshot snap, CurrentActivityText.View t, ActivityFeed.Course course) {
		List<Row> rows = new ArrayList<>();
		for (CurrentActivityText.Row r : t.rows()) rows.add(new Row(r.label(), r.value(), r.tag(), r.itemId(), r.indent()));
		List<String> notes = new ArrayList<>(t.notes());
		if (t.rateBasis() != null && !t.rateBasis().isEmpty()) notes.add(t.rateBasis());
		List<Row> loot = new ArrayList<>();
        Map<Integer, Long> bossLoot = new java.util.LinkedHashMap<>();
        String activityId = snap.activityId() == null ? "" : snap.activityId();
		for (var drop : snap.loot()) {
			if (course != null && drop.itemId() == RaeunAdapter.SUNKEN_TREASURE) continue; // Reward chest already shows it.
			if (drop.itemId() <= 0 || drop.quantity() <= 0) continue;
			if (activityId.startsWith("boss:")) bossLoot.merge(drop.itemId(), drop.quantity(), Long::sum);
            if (loot.size() == 8) continue;
            loot.add(new Row(drop.label(), String.format(java.util.Locale.ROOT, "%,d", drop.quantity()), "", drop.itemId(), false));
		}
		Map<String, Long> xp = SessionRecorder.attributedXp(snap);
		Long attributed = xp.isEmpty() ? null : xp.values().stream().mapToLong(Long::longValue).sum();
		return new View(account, t.title(), t.state(), snap.state() == ActivitySession.State.ACTIVE, rows, notes, t.iconItemId(),
			activityId, course, attributed, loot, bossLoot);
	}
}
