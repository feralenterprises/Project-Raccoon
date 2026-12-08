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
 * plan from the shared account snapshot whenever the snapshot or goal changes. Planning is a few milliseconds even for
 * every quest, so it runs on the caller's thread (the EDT).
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
	private GoalMapModel model;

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

	String loadError() { return loadError; }
	String goal() { return goal; }
	boolean hideDone() { return hideDone; }
	GoalMapModel model() { return model; }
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
		if (planner == null) {
			model = null;
		} else {
			Account a = account();
			if (a == null) a = new Account(new java.util.LinkedHashMap<>());
			model = new GoalMapModel(planner.plan(goal, a, false), hideDone, new java.util.HashSet<>(expanded));
		}
		for (Runnable r : new ArrayList<>(listeners)) r.run();
	}
}
