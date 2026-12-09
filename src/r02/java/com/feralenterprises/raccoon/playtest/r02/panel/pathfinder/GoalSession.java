package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;

import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.pathfinder.goals.Account;
import com.feralenterprises.raccoon.playtest.r02.pathfinder.goals.GoalPlanner;
import com.feralenterprises.raccoon.playtest.r02.pathfinder.goals.Knowledge;
import com.feralenterprises.raccoon.playtest.r02.pathfinder.goals.SnapshotAccount;
import java.time.Clock;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;

/**
 * The player's chosen Pathfinder goal and its current map, shared by the sidebar card and the full map. Rebuilds the
 * plan from the shared account snapshot whenever the planner's evidence or the goal changes.
 *
 * <p>For a live account, planning (tens of milliseconds for the largest goals, and evidence such as carried items can
 * change every game tick) runs on one shared background thread: only the newest request is planned, and the finished
 * map replaces the old one on the EDT, so RuneLite's input and painting never wait for Pathfinder. Fixture reviews and
 * tests plan on the caller's thread.
 */
final class GoalSession {
	static final String DEFAULT_GOAL = "GOAL:GRANDMASTER_QUESTS";

	private final Knowledge knowledge;
	private final GoalPlanner planner;
	private final String loadError;
	private final Clock clock;
	private final List<Runnable> listeners = new ArrayList<>();
	private final Deque<String> goalHistory = new ArrayDeque<>();
	private FixtureSnapshot snapshot;
	private String goal = DEFAULT_GOAL;
	private boolean hideDone;
	private final java.util.Set<String> expanded = new java.util.HashSet<>();
	private volatile GoalMapModel model;
	/** The signed-in account the current model was planned for (null when signed out), and when it was planned. */
	private volatile String modelAccount;
	private volatile java.time.Instant modelAt;
	/** Every rebuild request takes a new number; a background result is used only if it is still the newest. */
	private volatile long generation;
	/** Set by the plugin panel: live-account rebuilds go to the background planner. Off for previews and tests. */
	private boolean background;
	private static final java.util.concurrent.ExecutorService PLANNER = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "pathfinder-planner");
		t.setDaemon(true);
		t.setPriority(Thread.MIN_PRIORITY);
		return t;
	});

	GoalSession(FixtureSnapshot snapshot, Clock clock) {
		this(snapshot, clock, null);
	}

	/**
	 * With {@code knowledge} null the plugin's bundled knowledge is used. Previews and tests may pass knowledge with
	 * fact sheets ({@link Knowledge#withFacts}); the plugin itself never does until sheets are cleared to ship.
	 */
	GoalSession(FixtureSnapshot snapshot, Clock clock, Knowledge knowledge) {
		Knowledge k = knowledge;
		String err = null;
		if (k == null) {
			try {
				k = Knowledge.bundled();
			} catch (Exception e) {
				err = "Pathfinder knowledge could not be loaded: " + e.getMessage();
			}
		}
		this.knowledge = k;
		this.planner = k == null ? null : new GoalPlanner(k);
		this.loadError = err;
		this.clock = clock;
		this.snapshot = snapshot;
		rebuild();
	}

	/** Plans live-account rebuilds on the background planner from now on (the plugin panel turns this on). */
	GoalSession planInBackground() {
		background = true;
		return this;
	}

	/** Start readiness per quest, miniquest and diary tier from the current evidence (cheap: no plan). Empty without knowledge. */
	java.util.Map<String, String> readiness() {
		Account a = snapshot == null || knowledge == null ? null : SnapshotAccount.of(snapshot, knowledge, clock.instant());
		return a == null || planner == null ? java.util.Collections.emptyMap() : planner.readiness(a);
	}

	/** Whether a readiness id is an achievement diary tier (rather than a quest or miniquest). */
	boolean isDiary(String id) {
		Knowledge.Node n = knowledge == null ? null : knowledge.nodes.get(id);
		return n != null && n.isDiary();
	}

	String loadError() { return loadError; }
	String goal() { return goal; }
	boolean hideDone() { return hideDone; }
	GoalMapModel model() { return model; }
	/** The signed-in account behind {@link #model()}; null when it was planned without one (signed out). */
	String modelAccount() { return modelAccount; }
	/** When {@link #model()} was planned (the Atlas's "last synced"). */
	java.time.Instant modelAt() { return modelAt; }

	/** Plans again from the current snapshot now (the Atlas's Resync). */
	void resync() { rebuild(); }
	boolean canGoBack() { return !goalHistory.isEmpty(); }

	List<Map<String, Object>> goals() {
		return planner == null ? new ArrayList<>() : planner.goals();
	}

	void onChange(Runnable r) { listeners.add(r); }
	void removeListener(Runnable r) { listeners.remove(r); }

	/** Evidence behind the current plan; an unchanged reading (most live snapshots) needs no re-plan. */
	private java.util.Map<String, Object> planned;

	void snapshot(FixtureSnapshot s) {
		snapshot = s;
		java.util.Map<String, Object> e = s == null || knowledge == null ? null : SnapshotAccount.evidence(s, knowledge, clock.instant());
		if (e != null && e.equals(planned) && model != null) return;
		rebuild();
	}

	void setGoal(String id) {
		if (id == null || id.equals(goal)) return;
		goalHistory.push(goal);
		goal = id;
		expanded.clear();
		rebuild();
	}

	void back() {
		if (goalHistory.isEmpty()) return;
		goal = goalHistory.pop();
		rebuild();
	}

	boolean isExpanded(String groupId) { return expanded.contains(groupId); }

	void toggleGroup(String groupId) {
		if (!expanded.remove(groupId)) expanded.add(groupId);
		rebuild();
	}

	void setHideDone(boolean hide) {
		if (hide == hideDone) return;
		hideDone = hide;
		rebuild();
	}

	Account account() {
		if (snapshot == null || knowledge == null) return null;
		planned = SnapshotAccount.evidence(snapshot, knowledge, clock.instant());
		return new Account(planned);
	}

	private void rebuild() {
		long gen = ++generation;
		if (planner == null) {
			model = null;
			notifyListeners();
			return;
		}
		Account a = account();
		Account account = a == null ? new Account(new java.util.LinkedHashMap<>()) : a;
		String g = goal;
		boolean hd = hideDone;
		java.util.Set<String> ex = new java.util.HashSet<>(expanded);
		String acct = snapshot != null && snapshot.scope().signedIn() ? snapshot.scope().account() : null;
		java.time.Instant at = clock.instant();
		if (!background || snapshot == null || !snapshot.scope().live()) {
			model = new GoalMapModel(planner.plan(g, account, false), hd, ex);
			modelAccount = acct;
			modelAt = at;
			notifyListeners();
			return;
		}
		PLANNER.execute(() -> {
			if (gen != generation) return; // a newer request supersedes this one
			GoalMapModel m;
			try {
				m = new GoalMapModel(planner.plan(g, account, false), hd, ex);
			} catch (RuntimeException failed) {
				return; // keep the current map; the next evidence change plans again
			}
			javax.swing.SwingUtilities.invokeLater(() -> {
				if (gen != generation) return;
				model = m;
				modelAccount = acct;
				modelAt = at;
				notifyListeners();
			});
		});
	}

	private void notifyListeners() {
		for (Runnable r : new ArrayList<>(listeners)) r.run();
	}
}
