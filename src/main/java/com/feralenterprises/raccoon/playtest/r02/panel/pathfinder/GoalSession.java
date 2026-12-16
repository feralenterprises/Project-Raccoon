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
	/** The Ascent atlas view of the same plan (with previews applied when any are set). */
	private volatile AscentModel ascent;
	/** Sidebar and atlas share one selection, focus, lead and preview state for this page's account. */
	private AscentState ascentState;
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

	/** Lazy so catalogue loading and allocation stay on the live-account planner worker. */
	private static final class TrainingStock {
		static final com.feralenterprises.raccoon.playtest.r02.panel.xpstash.XpEngine ENGINE = load();

		private static com.feralenterprises.raccoon.playtest.r02.panel.xpstash.XpEngine load() {
			try {
				var inputs = com.feralenterprises.raccoon.playtest.r02.panel.bank.LaneInputs.bundled();
				return new com.feralenterprises.raccoon.playtest.r02.panel.xpstash.XpEngine(
					com.feralenterprises.raccoon.playtest.r02.panel.xpstash.XpData.load(inputs));
			} catch (java.io.IOException unavailable) {
				return null;
			}
		}
	}

	static Account withTrainingStock(FixtureSnapshot snapshot, Map<String, Object> evidence) {
		var engine = TrainingStock.ENGINE;
		if (engine == null || !snapshot.scope().live()) return new Account(evidence);
        Map<String, Double> totals = new java.util.LinkedHashMap<>();
        var options = new com.feralenterprises.raccoon.playtest.r02.panel.xpstash.XpEngine.Options(snapshot);
        options.sources.put("inventory", true);
        options.sources.put("vault", false);
        for (String skill : engine.supportedSkills()) {
            String key = skill.toLowerCase(java.util.Locale.ROOT);
            var level = snapshot.skill(key).level();
            if (level.status() != com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus.VERIFIED) continue;
            options.skill = skill;
            Double xp = engine.trainableXp(snapshot, options);
            if (xp != null && xp > 0) totals.put(skill.toUpperCase(java.util.Locale.ROOT), xp);
        }
        if (totals.isEmpty()) return new Account(evidence);
        Map<String, Object> enriched = new java.util.LinkedHashMap<>(evidence);
        enriched.put("trainableBySkill", totals);
        return new Account(enriched);
	}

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
		adopt(snapshot);
		rebuild();
	}

	// ------------------------------------------------------------------ the climb kept across log-outs

	/** A live account's destination, destination history and Ascent state. */
	private static final class Saved {
		final String goal;
		final java.util.List<String> history;
		final AscentState state;
		Saved(String goal, java.util.List<String> history, AscentState state) { this.goal = goal; this.history = history; this.state = state; }
	}

	/**
	 * Per live account, for this client run only (never written): every account scope change discards the
	 * Pathfinder page, so without this a log-out, world hop or relog would forget the destination and the climb.
	 * Keyed by account, so nothing ever crosses accounts; signed out and fixture accounts keep nothing.
	 */
	private static final Map<String, Saved> MEMORY = new java.util.concurrent.ConcurrentHashMap<>();

	private static String liveAccount(FixtureSnapshot s) {
		return s != null && s.scope().signedIn() && s.scope().live() ? s.scope().account() : null;
	}

	/** Takes up the account's saved climb, or a fresh state for an account seen for the first time. */
	private void adopt(FixtureSnapshot s) {
		String live = liveAccount(s);
		Saved m = live == null ? null : MEMORY.get(live);
		if (m != null) {
			goal = m.goal;
			goalHistory.clear();
			for (int i = m.history.size() - 1; i >= 0; i--) goalHistory.push(m.history.get(i));
			ascentState = m.state;
			return;
		}
		ascentState = new AscentState(s == null || !s.scope().signedIn() ? null : s.scope().account());
		if (live != null) MEMORY.put(live, new Saved(goal, new ArrayList<>(goalHistory), ascentState));
	}

	private void remember() {
		String live = liveAccount(snapshot);
		if (live != null) MEMORY.put(live, new Saved(goal, new ArrayList<>(goalHistory), ascentState));
	}

	/** Test hook: forget every saved climb (the memory is process-wide by design). */
	static void forgetForTests() { MEMORY.clear(); }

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
	AscentModel ascent() { return ascent; }
	AscentState ascentState() { return ascentState; }
	/** Signed in (live or a playtest fixture). Signed out shows no plan: no previous or sample account is ever shown. */
	boolean signedIn() { return snapshot != null && snapshot.scope().signedIn(); }
	/** A playtest fixture account rather than the player's live account. */
	boolean demo() { return snapshot != null && snapshot.scope().signedIn() && !snapshot.scope().live(); }

	/** Sets or clears ({@code level <= 0}) a hypothetical skill level and re-plans through the planner. */
	void preview(String skill, int level) {
		if (level <= 0) { if (ascentState.previews.remove(skill) == null) return; }
		else ascentState.previews.put(skill, level);
		rebuild();
	}

	void clearPreviews() {
		if (ascentState.previews.isEmpty()) return;
		ascentState.previews.clear();
		rebuild();
	}

	/** Tells sidebar and atlas that shared Ascent state (selection, focus, lead) changed without a re-plan. */
	void ascentChanged() { notifyListeners(); }
	boolean canGoBack() { return !goalHistory.isEmpty(); }

	List<Map<String, Object>> goals() {
		return planner == null ? new ArrayList<>() : planner.goals();
	}

	void onChange(Runnable r) { listeners.add(r); }
	void removeListener(Runnable r) { listeners.remove(r); }

	/** Evidence behind the current plan; an unchanged reading (most live snapshots) needs no re-plan. */
	private java.util.Map<String, Object> planned;

	void snapshot(FixtureSnapshot s) {
		String before = snapshot == null || !snapshot.scope().signedIn() ? null : snapshot.scope().account();
		String now = s == null || !s.scope().signedIn() ? null : s.scope().account();
		// A different account (or signing out) never inherits selection, focus or previews.
		if (!java.util.Objects.equals(before, now)) { adopt(s); planned = null; }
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
		ascentState.goalChanged();
		remember();
		rebuild();
	}

	void back() {
		if (goalHistory.isEmpty()) return;
		goal = goalHistory.pop();
		ascentState.goalChanged();
		remember();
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
		Map<String, Integer> pv = new java.util.TreeMap<>(ascentState.previews);
		Account hypothetical = pv.isEmpty() || planned == null ? null : new Account(withLevels(planned, pv));
		boolean signedIn = signedIn();
		if (!background || snapshot == null || !snapshot.scope().live()) {
			Map<String, Object> real = planner.plan(g, account, false);
			model = new GoalMapModel(real, hd, ex);
			ascent = !signedIn ? null : hypothetical == null ? new AscentModel(real, null, pv) : new AscentModel(planner.plan(g, hypothetical, false), real, pv);
			notifyListeners();
			return;
		}
		FixtureSnapshot acceptedSnapshot = snapshot;
		Map<String, Object> currentEvidence = planned;
		PLANNER.execute(() -> {
			if (gen != generation) return; // a newer request supersedes this one
			GoalMapModel m;
			AscentModel am;
			try {
				Map<String, Object> real = planner.plan(g, withTrainingStock(acceptedSnapshot, currentEvidence), false);
				m = new GoalMapModel(real, hd, ex);
				am = hypothetical == null ? new AscentModel(real, null, pv) : new AscentModel(planner.plan(g, hypothetical, false), real, pv);
			} catch (RuntimeException failed) {
				return; // keep the current map; the next evidence change plans again
			}
			javax.swing.SwingUtilities.invokeLater(() -> {
				if (gen != generation) return;
				model = m;
				ascent = am;
				notifyListeners();
			});
		});
	}

	/**
	 * The same evidence with some skills at hypothetical levels, for a preview plan through the real planner. Only the
	 * named skills change; everything else, including unknowns, stays exactly as observed.
	 */
	@SuppressWarnings("unchecked")
	static Map<String, Object> withLevels(Map<String, Object> evidence, Map<String, Integer> levels) {
		Map<String, Object> copy = new java.util.LinkedHashMap<>(evidence);
		Map<String, Object> skills = new java.util.LinkedHashMap<>();
		if (evidence.get("skills") instanceof Map) for (Map.Entry<String, Object> e : ((Map<String, Object>) evidence.get("skills")).entrySet())
			skills.put(e.getKey(), new java.util.LinkedHashMap<>((Map<String, Object>) e.getValue()));
		for (Map.Entry<String, Integer> e : levels.entrySet()) {
			Map<String, Object> s = new java.util.LinkedHashMap<>();
			s.put("level", (long) e.getValue());
			s.put("xp", GoalPlanner.xpForLevel(e.getValue()));
			skills.put(e.getKey(), s);
		}
		copy.put("skills", skills);
		return copy;
	}

	private void notifyListeners() {
		for (Runnable r : new ArrayList<>(listeners)) r.run();
	}
}
