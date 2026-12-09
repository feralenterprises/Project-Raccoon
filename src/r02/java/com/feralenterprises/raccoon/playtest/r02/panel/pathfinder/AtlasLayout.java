package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;

import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.GoalMapModel.MapNode;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.GoalMapModel.Status;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The Pathfinder Atlas: the planner's existing plan drawn at the level a player thinks in. Stops are the plan's quests,
 * miniquests, quest starts, quest point gates, diary tasks and tiers, and the destination. A stop needs another stop when
 * the planner's hard requirements lead from one to the other through non-stop steps (skills, items, checks); those steps
 * fold into the stop that needs them. Nothing is planned here: statuses, requirements and the recommended order all come
 * from the plan, and an edge is drawn only where the plan already has a requirement.
 *
 * <p>Columns run left to right towards the destination; each stop sits in the column just before the earliest stop
 * that needs it, so converging prerequisites gather beside what they unlock. Fog is presentation only: it sets how
 * prominent each stop is, from its place on the planner's route, and never changes a status.
 */
final class AtlasLayout {
	static final double COL = 270, ROW = 128, MARGIN = 150;

	private static final Set<String> STOP_KINDS = new HashSet<>(Arrays.asList(
		"QUEST", "MINIQUEST", "QUEST_START", "QUEST_POINTS", "DIARY_TIER", "DIARY_TASK", "GOAL"));

	/** Requirement kinds summarised on a stop: skills, items and other checks the account must meet. */
	private static final Set<String> COUNTED = new HashSet<>(Arrays.asList("SKILL", "ITEM", "CHECK", "COMBAT", "SPELLBOOK"));

	static final class Stop {
		final MapNode node;
		/** Stops this one needs (left of it) and stops that need it (right of it). */
		final List<String> needs = new ArrayList<>(), unlocks = new ArrayList<>();
		/** This stop's own requirements that are not stops, in the planner's order. */
		final List<MapNode> reqs = new ArrayList<>();
		int column, back;
		/** Place among the stops still to do on the planner's route (0 = next); -1 when done. */
		int rank = -1;
		double x, y, r;
		boolean primary;
		float prominence = 1f;

		Stop(MapNode node) { this.node = node; }

		String id() { return node.id; }
		boolean done() { return node.status == Status.DONE; }

		int left(String kind) {
			int c = 0;
			for (MapNode n : reqs) if (kind.equals(n.kind) && n.status != Status.DONE) c++;
			return c;
		}

		int otherLeft() {
			int c = 0;
			for (MapNode n : reqs) if (!"SKILL".equals(n.kind) && !"ITEM".equals(n.kind) && n.status != Status.DONE) c++;
			return c;
		}

		int reqsDone() {
			int c = 0;
			for (MapNode n : reqs) if (n.status == Status.DONE) c++;
			return c;
		}

		/** How many of the stops it needs are complete. */
		int needsDone(Map<String, Stop> all) {
			int c = 0;
			for (String id : needs) { Stop s = all.get(id); if (s != null && s.done()) c++; }
			return c;
		}
	}

	final GoalMapModel model;
	final Map<String, Stop> stops = new LinkedHashMap<>();
	/** Any plan step's id to the id of the stop it belongs to. */
	final Map<String, String> owner = new HashMap<>();
	final String goalId;
	Stop primary;
	double minX, minY, maxX, maxY;
	private int maxBack;

	static boolean isStop(MapNode n) { return n != null && (n.goal || STOP_KINDS.contains(n.kind)); }

	AtlasLayout(GoalMapModel m) {
		this.model = m;
		this.goalId = m.goalId;
		MapNode g = m.all.get(m.goalId);
		if (g == null) return;
		collect(g);
		for (Stop s : stops.values()) for (String n : s.needs) stops.get(n).unlocks.add(s.id());
		assignOwners();
		rank();
		columns();
		order();
		place();
	}

	/** Walks the plan's hard requirements from the destination, folding non-stop steps into the stop that needs them. */
	private void collect(MapNode goal) {
		Deque<MapNode> todo = new ArrayDeque<>();
		todo.add(goal);
		while (!todo.isEmpty()) {
			MapNode sn = todo.poll();
			if (stops.containsKey(sn.id)) continue;
			Stop s = new Stop(sn);
			stops.put(sn.id, s);
			Deque<String> walk = new ArrayDeque<>(sn.requires);
			Set<String> seen = new HashSet<>();
			while (!walk.isEmpty()) {
				String id = walk.pop();
				if (!seen.add(id)) continue;
				MapNode n = model.all.get(id);
				if (n == null) continue;
				if (isStop(n)) {
					if (!s.needs.contains(id)) s.needs.add(id);
					if (!stops.containsKey(id)) todo.add(n);
					continue;
				}
				owner.putIfAbsent(id, sn.id);
				if (COUNTED.contains(n.kind)) s.reqs.add(n);
				for (int i = n.requires.size() - 1; i >= 0; i--) walk.push(n.requires.get(i));
			}
		}
		Map<String, Integer> order = routeIndex();
		for (Stop s : stops.values()) s.reqs.sort(Comparator.comparingInt((MapNode n) -> n.status == Status.DONE ? 1 : 0)
			.thenComparingInt(n -> order.getOrDefault(n.id, Integer.MAX_VALUE)));
	}

	private Map<String, Integer> routeIndex() {
		Map<String, Integer> idx = new HashMap<>();
		for (int i = 0; i < model.route.size(); i++) idx.putIfAbsent(model.route.get(i), i);
		return idx;
	}

	/** The planner's own chapters say which stop each route step prepares for; requirements fill in the rest. */
	private void assignOwners() {
		for (String id : stops.keySet()) owner.put(id, id);
		for (GoalMapModel.Chapter c : model.journey()) {
			if (c.milestone == null || !stops.containsKey(c.milestone.id)) continue;
			for (MapNode n : c.steps) if (!stops.containsKey(n.id)) owner.put(n.id, c.milestone.id);
		}
	}

	/** Route ranks for stops still to do, and the primary stop: the one the planner's next step belongs to. */
	private void rank() {
		int r = 0;
		for (String id : model.route) {
			Stop s = stops.get(id);
			if (s != null && !s.done() && s.rank < 0) s.rank = r++;
		}
		for (Stop s : stops.values()) if (!s.done() && s.rank < 0) s.rank = r++;
		MapNode cur = model.current();
		String p = cur == null ? null : owner.get(cur.id);
		if (p == null && cur != null) {
			for (Stop s : stops.values()) for (MapNode q : s.reqs) if (q.requires.contains(cur.id) || q.id.equals(cur.id)) { p = s.id(); break; }
		}
		if (p == null) {
			Stop best = null;
			for (Stop s : stops.values()) if (s.node.status == Status.READY && (best == null || s.rank < best.rank)) best = s;
			p = best == null ? null : best.id();
		}
		primary = p == null ? null : stops.get(p);
		if (primary != null) primary.primary = true;
	}

	/** Each stop goes one column before the earliest stop that needs it; the destination is the last column. */
	private void columns() {
		Map<String, Integer> memo = new HashMap<>();
		for (Stop s : stops.values()) maxBack = Math.max(maxBack, back(s, memo, new HashSet<>()));
		for (Stop s : stops.values()) s.column = maxBack - s.back;
	}

	private int back(Stop s, Map<String, Integer> memo, Set<String> stack) {
		Integer m = memo.get(s.id());
		if (m != null) return m;
		if (!stack.add(s.id())) return 0;
		int b = 0;
		for (String u : s.unlocks) b = Math.max(b, back(stops.get(u), memo, stack) + 1);
		stack.remove(s.id());
		memo.put(s.id(), b);
		s.back = b;
		return b;
	}

	private final Map<Integer, List<Stop>> columns = new HashMap<>();

	/** Orders each column to keep lines short and uncrossed: planner order first, then neighbour averages. */
	private void order() {
		for (Stop s : stops.values()) columns.computeIfAbsent(s.column, c -> new ArrayList<>()).add(s);
		Map<String, Integer> route = routeIndex();
		for (List<Stop> col : columns.values())
			col.sort(Comparator.comparingInt((Stop s) -> route.getOrDefault(s.id(), Integer.MAX_VALUE)).thenComparing(Stop::id));
		Map<String, Double> pos = new HashMap<>();
		for (List<Stop> col : columns.values()) index(col, pos);
		for (int sweep = 0; sweep < 8; sweep++) {
			boolean fromGoal = sweep % 2 == 0;
			for (int i = 0; i <= maxBack; i++) {
				int c = fromGoal ? maxBack - i : i;
				List<Stop> col = columns.get(c);
				if (col == null) continue;
				Map<String, Double> bary = new HashMap<>();
				for (Stop s : col) {
					List<String> near = fromGoal ? s.unlocks : s.needs;
					double sum = 0;
					int k = 0;
					for (String n : near) { Double p = pos.get(n); if (p != null) { sum += p; k++; } }
					bary.put(s.id(), k == 0 ? pos.get(s.id()) : sum / k);
				}
				col.sort(Comparator.comparingDouble((Stop s) -> bary.get(s.id())));
				index(col, pos);
			}
		}
	}

	private static void index(List<Stop> col, Map<String, Double> pos) {
		for (int i = 0; i < col.size(); i++) pos.put(col.get(i).id(), i - (col.size() - 1) / 2.0);
	}

	/** Stops per column before it splits into interleaved sub-columns (tall columns would make long, steep lines). */
	static final int PER_COLUMN = 8;
	static final double SUB = 205;

	/**
	 * From the destination leftwards, each stop is drawn level with what it unlocks, packed without overlap. A column with
	 * more than {@link #PER_COLUMN} stops is dealt round-robin into sub-columns side by side, so it takes a fraction of
	 * the height and the lines from the far sub-column pass between the stops of the near one.
	 */
	private void place() {
		for (Stop s : stops.values())
			s.r = s.node.goal ? 34 : s.primary ? 24 : "QUEST".equals(s.node.kind) || "QUEST_POINTS".equals(s.node.kind)
				|| "DIARY_TIER".equals(s.node.kind) ? 20 : 16;
		double[] colX = new double[maxBack + 1];
		int[] subs = new int[maxBack + 1];
		double x = MARGIN;
		for (int c = 0; c <= maxBack; c++) {
			int n = column(c).size();
			subs[c] = Math.max(1, (n + PER_COLUMN - 1) / PER_COLUMN);
			x += (subs[c] - 1) * SUB;
			colX[c] = x; // the sub-column nearest the destination
			x += COL;
		}
		for (int c = maxBack; c >= 0; c--) {
			List<Stop> col = columns.get(c);
			if (col == null) continue;
			Map<String, Double> want = new HashMap<>();
			for (int i = 0; i < col.size(); i++) {
				Stop s = col.get(i);
				double sum = 0;
				int k = 0;
				for (String u : s.unlocks) { Stop us = stops.get(u); if (us != null && us.column > c) { sum += us.y; k++; } }
				want.put(s.id(), k == 0 ? (i - (col.size() - 1) / 2.0) * ROW : sum / k);
			}
			List<Stop> byWant = new ArrayList<>(col);
			byWant.sort(Comparator.comparingDouble((Stop s) -> want.get(s.id())));
			for (int j = 0; j < subs[c]; j++) {
				List<Stop> sub = new ArrayList<>();
				for (int i = j; i < byWant.size(); i += subs[c]) sub.add(byWant.get(i));
				// Pack downward without overlap, then centre the sub-column on its targets.
				double[] y = new double[sub.size()];
				for (int i = 0; i < sub.size(); i++) y[i] = i == 0 ? want.get(sub.get(0).id()) : Math.max(want.get(sub.get(i).id()), y[i - 1] + ROW);
				double shift = 0;
				for (int i = 0; i < sub.size(); i++) shift += want.get(sub.get(i).id()) - y[i];
				shift /= sub.size();
				double stagger = subs[c] > 1 ? (j % 2 == 0 ? -ROW / 4 : ROW / 4) : 0;
				for (int i = 0; i < sub.size(); i++) {
					Stop s = sub.get(i);
					s.y = y[i] + shift + stagger;
					s.x = colX[c] - j * SUB;
				}
			}
		}
		minX = minY = Double.MAX_VALUE;
		maxX = maxY = -Double.MAX_VALUE;
		for (Stop s : stops.values()) {
			minX = Math.min(minX, s.x - 110);
			maxX = Math.max(maxX, s.x + 110);
			minY = Math.min(minY, s.y - s.r - 30);
			maxY = Math.max(maxY, s.y + s.r + 60);
		}
		if (stops.isEmpty()) { minX = minY = 0; maxX = maxY = 1; }
	}

	/**
	 * Sets every stop's prominence. With fog on, light falls around where you are (the next step) and around whatever
	 * you are exploring (the selection), fading with each connection away, and along the next few stops on the planner's
	 * route; the destination stays visible as a lantern; completed stops stay quiet. Fog off: everything lit.
	 */
	void fog(boolean on, String selectedStop) {
		Map<String, Integer> fromHere = hops(primary == null ? goalId : primary.id());
		Stop sel = selectedStop == null ? null : stops.get(selectedStop);
		Map<String, Integer> fromSel = sel == null ? Collections.emptyMap() : hops(sel.id());
		for (Stop s : stops.values()) {
			if (!on) { s.prominence = s.done() ? 0.78f : 1f; continue; }
			float p = light(fromHere.get(s.id()));
			p = Math.max(p, 0.95f * light(fromSel.get(s.id())));
			if (!s.done()) {
				if (s.rank >= 0 && s.rank <= 4) p = Math.max(p, 0.85f);
				else if (s.rank >= 0 && s.rank <= 9) p = Math.max(p, 0.62f);
				if (s.node.status == Status.READY) p = Math.max(p, 0.5f);
			} else {
				p = Math.max(0.3f, Math.min(p, 0.6f));
			}
			if (s.node.goal) p = Math.max(p, 0.75f);
			if (s.primary || s == sel) p = 1f;
			s.prominence = p;
		}
	}

	/** Light by connections away: here, next door, two away, three away, beyond. */
	private static float light(Integer hops) {
		if (hops == null) return 0.24f;
		switch (hops) {
			case 0: return 1f;
			case 1: return 0.86f;
			case 2: return 0.6f;
			case 3: return 0.42f;
			default: return 0.26f;
		}
	}

	/** Connections away from a stop, either direction (up to four). */
	private Map<String, Integer> hops(String from) {
		Map<String, Integer> d = new HashMap<>();
		if (from == null || !stops.containsKey(from)) return d;
		Deque<String> todo = new ArrayDeque<>();
		d.put(from, 0);
		todo.add(from);
		while (!todo.isEmpty()) {
			String id = todo.poll();
			int h = d.get(id);
			if (h >= 4) continue;
			Stop s = stops.get(id);
			List<String> near = new ArrayList<>(s.needs);
			near.addAll(s.unlocks);
			for (String n : near) if (!d.containsKey(n)) { d.put(n, h + 1); todo.add(n); }
		}
		return d;
	}

	private void raise(String id, float p) {
		Stop s = stops.get(id);
		if (s != null) s.prominence = Math.max(s.prominence, p);
	}

	/** Stops on any way from {@code from} to the destination (what it leads to). */
	Set<String> leadsTo(String from) {
		Set<String> out = new HashSet<>();
		Deque<String> todo = new ArrayDeque<>();
		if (from != null) todo.add(from);
		while (!todo.isEmpty()) {
			String id = todo.poll();
			Stop s = stops.get(id);
			if (s == null || !out.add(id)) continue;
			todo.addAll(s.unlocks);
		}
		return out;
	}

	/** World bounds of the primary stop, the next few on the route and the primary's prerequisites: "my position". */
	double[] positionBounds() {
		List<Stop> frame = new ArrayList<>();
		if (primary != null) {
			frame.add(primary);
			for (String n : primary.needs) frame.add(stops.get(n));
		}
		for (Stop s : stops.values()) if (!s.done() && s.rank >= 0 && s.rank <= 4) frame.add(s);
		if (frame.isEmpty()) frame.addAll(stops.values());
		double x0 = Double.MAX_VALUE, y0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y1 = -Double.MAX_VALUE;
		for (Stop s : frame) {
			x0 = Math.min(x0, s.x - 120);
			x1 = Math.max(x1, s.x + 120);
			y0 = Math.min(y0, s.y - s.r - 40);
			y1 = Math.max(y1, s.y + s.r + 70);
		}
		return new double[]{x0, y0, x1, y1};
	}

	/** Stops still to do that can be started now, in route order. */
	List<Stop> availableNow() {
		List<Stop> out = new ArrayList<>();
		for (Stop s : stops.values()) if (!s.done() && s.node.status == Status.READY) out.add(s);
		out.sort(Comparator.comparingInt(s -> s.rank));
		return out;
	}

	int doneCount() {
		int c = 0;
		for (Stop s : stops.values()) if (s.done()) c++;
		return c;
	}

	List<Stop> column(int c) { return columns.getOrDefault(c, Collections.emptyList()); }
}
