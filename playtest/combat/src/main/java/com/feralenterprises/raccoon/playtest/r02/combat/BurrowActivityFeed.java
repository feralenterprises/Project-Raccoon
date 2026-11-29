package com.feralenterprises.raccoon.playtest.r02.combat;

import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed;
import gg.feral.burrow.core.activity.Activities;
import gg.feral.burrow.core.activity.ActivityAdapter;
import gg.feral.burrow.core.activity.ActivityEngine;
import gg.feral.burrow.core.activity.ActivitySession;
import gg.feral.burrow.core.activity.CurrentActivitySnapshot;
import gg.feral.burrow.core.activity.CurrentActivityText;
import gg.feral.burrow.core.activity.Observation;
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
	private CurrentActivityText.View lastText;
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

	@Override public synchronized void login(String accountKey, long tick) {
		if (closed) return;
		if (accountKey == null) { logout(); return; }
		if (accountKey.equals(account) && scope != null) return;
		if (scope != null) engine.clear(scope);
		scope = new Object();
		account = accountKey;
		lastText = null;
		epoch.incrementAndGet();
		engine.bind(scope, tick);
		// The glue forwards XP only from the game's own skill totals: the feed is available while signed in.
		engine.observe(scope, new Observation.XpFeed(tick, true, ""));
		publish(null);
		record.accept("activity", "bound to the signed-in account");
	}

	@Override public synchronized void logout() {
		if (scope != null) engine.clear(scope);
		scope = null;
		account = null;
		lastText = null;
		epoch.incrementAndGet();
		publish(null);
	}

	@Override public synchronized void close() {
		if (closed) return;
		logout();
		closed = true;
		epoch.incrementAndGet();
		listeners.clear();
		SwingUtilities.invokeLater(() -> view = null);
		record.accept("activity", "Current Activity engine closed");
	}

	@Override public synchronized void xp(long tick, String eventId, String skill, long delta, long total) {
		if (scope == null || eventId == null || skill == null || delta <= 0) return;
		engine.observe(scope, new Observation.XpGain(tick, eventId, skill, delta, Math.max(-1, total)));
	}

	@Override public synchronized void chat(long tick, String eventId, String message) {
		if (scope == null || message == null) return;
		engine.observe(scope, new Observation.Chat(tick, eventId, message));
	}

	@Override public synchronized void inventory(long tick, Map<Integer, Integer> carried, Map<Integer, String> names) {
		if (scope == null || carried == null) return;
		engine.observe(scope, new Observation.Inventory(tick, carried, names == null ? Collections.emptyMap() : names));
	}

	@Override public synchronized void tick(long tick, boolean bankOpen, int[] regions, int x, int y, int plane, int animation, Map<Long, Integer> vars) {
		if (scope == null) return;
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
		CurrentActivityText.View text = CurrentActivityText.of(snap);
		if (text.equals(lastText)) return;
		lastText = text;
		publish(text.visible() ? convert(account, snap, text) : null);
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
	static View convert(String account, CurrentActivitySnapshot snap, CurrentActivityText.View t) {
		List<Row> rows = new ArrayList<>();
		for (CurrentActivityText.Row r : t.rows()) rows.add(new Row(r.label(), r.value(), r.tag(), r.itemId(), r.indent()));
		List<String> notes = new ArrayList<>(t.notes());
		if (t.rateBasis() != null && !t.rateBasis().isEmpty()) notes.add(t.rateBasis());
		return new View(account, t.title(), t.state(), snap.state() == ActivitySession.State.ACTIVE, rows, notes, t.iconItemId());
	}
}
