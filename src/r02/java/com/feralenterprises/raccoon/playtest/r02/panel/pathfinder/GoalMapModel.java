package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * View model for the Pathfinder goal map: typed nodes from a planner plan, a layered layout (goal on top), the selected
 * route highlight, and the text of the selected-node dock. No Swing here so it can be tested headless.
 */
final class GoalMapModel {
	enum Status {
		DONE("Completed"), READY("Available"), BLOCKED("Locked"), UNKNOWN("Unknown"), INFO("Information"),
		/** A player choice not tracked by design: never missing evidence, never counted toward completion. */
		UNTRACKED("Your choice");
		final String label;
		Status(String label) { this.label = label; }
	}

	static final class MapNode {
		final String id, kind, label;
		String sub;
		Status status;
		int layer;
		final List<String> requires;
		final List<List<String>> alternatives;
		final List<String> alternativeLabels;
		final Map<String, Object> detail;
		/** Items to bring (needed later), optional branches, and rewards: drawn or listed, never gates. */
		final List<String> prepares = new ArrayList<>(), optional = new ArrayList<>(), rewards = new ArrayList<>();
		/** Living-map relevance from the planner: COMPLETE, RELEVANT, UNKNOWN, OPTIONAL, BENEFIT or UNNECESSARY. */
		String relevance = "RELEVANT";
		boolean actionable;
		double x, y, w, h;
		boolean goal;

		MapNode(String id, String kind, String label, String sub, Status status, int layer, List<String> requires,
			List<List<String>> alternatives, List<String> alternativeLabels, Map<String, Object> detail) {
			this.id = id;
			this.kind = kind;
			this.label = label;
			this.sub = sub;
			this.status = status;
			this.layer = layer;
			this.requires = new ArrayList<>(requires);
			this.alternatives = alternatives;
			this.alternativeLabels = alternativeLabels;
			this.detail = detail;
		}

		boolean big() { return goal; }
		double cx() { return x + w / 2; }
		double cy() { return y + h / 2; }
	}

	/** A dock section: a heading and its lines. Each line may start with a status marker (see {@link #mark}). */
	static final class Section {
		final String title;
		final List<String> lines = new ArrayList<>();
		Section(String title) { this.title = title; }
	}

	static final int ROW = 104, GAP = 22, MARGIN = 40;

	final String goalId, goalLabel;
	final Map<String, MapNode> nodes = new LinkedHashMap<>();
	/** Node id to ids of nodes that require it (what it unlocks). */
	final Map<String, List<String>> unlocks = new LinkedHashMap<>();
	final List<String> nextSteps, route;
	/** Best-case training time for the whole journey, labelled as such; null when no skill on it has a rate. */
	final String trainingText;
	/** Best-case training minutes left (0 when no skill on the journey has a rate). */
	final long trainingMinutes;

	final int done, total;
	/** Completion units without qualified evidence, and untracked player choices (outside the total). */
	final int unknown, untracked;
	final Map<String, Object> evidence;
	/** Skill groups shown expanded (their milestones drawn as separate nodes). */
	final Set<String> expanded;
	/** Every node in the plan, including those not drawn (collapsed skill milestones, hidden completed steps). */
	final Map<String, MapNode> all = new LinkedHashMap<>();
	double width, height;

	GoalMapModel(Map<String, Object> plan) {
		this(plan, false, Collections.emptySet());
	}

	GoalMapModel(Map<String, Object> plan, boolean hideDone) {
		this(plan, hideDone, Collections.emptySet());
	}

	/** {@code hideDone} drops completed nodes (never the goal) to keep the future in view; rows are re-packed. */
	@SuppressWarnings("unchecked")
	GoalMapModel(Map<String, Object> plan, boolean hideDone, Set<String> expanded) {
		this.expanded = expanded;
		goalId = (String) plan.get("goal");
		goalLabel = (String) plan.get("goalLabel");
		nextSteps = (List<String>) plan.get("nextSteps");
		route = (List<String>) plan.get("route");
		trainingText = trainingText(plan.get("trainingEstimate"));
		Object est = plan.get("trainingEstimate");
		trainingMinutes = est instanceof Map && ((Map<?, ?>) est).get("minutesBestCase") instanceof Number
			? ((Number) ((Map<?, ?>) est).get("minutesBestCase")).longValue() : 0;

		Map<String, Object> progress = (Map<String, Object>) plan.get("progress");
		done = ((Number) progress.get("done")).intValue();
		total = ((Number) progress.get("total")).intValue();
		unknown = progress.get("unknown") instanceof Number ? ((Number) progress.get("unknown")).intValue() : 0;
		untracked = progress.get("untracked") instanceof Number ? ((Number) progress.get("untracked")).intValue() : 0;
		evidence = (Map<String, Object>) plan.get("evidence");
		for (Object o : (List<Object>) plan.get("nodes")) {
			Map<String, Object> m = (Map<String, Object>) o;
			MapNode n = new MapNode((String) m.get("id"), (String) m.get("kind"), (String) m.get("label"), (String) m.get("sub"),
				Status.valueOf((String) m.get("status")), ((Number) m.get("layer")).intValue(), (List<String>) m.get("requires"),
				m.get("alternatives") == null ? Collections.emptyList() : (List<List<String>>) m.get("alternatives"),
				m.get("alternativeLabels") == null ? Collections.emptyList() : (List<String>) m.get("alternativeLabels"),
				(Map<String, Object>) m.get("detail"));
			if (m.get("prepares") != null) n.prepares.addAll((List<String>) m.get("prepares"));
			if (m.get("optional") != null) n.optional.addAll((List<String>) m.get("optional"));
			if (m.get("unlocks") != null) n.rewards.addAll((List<String>) m.get("unlocks"));
			if (m.get("relevance") != null) n.relevance = (String) m.get("relevance");
			n.actionable = Boolean.TRUE.equals(m.get("actionable"));
			all.put(n.id, n);
		}
		if (all.get(goalId) != null) all.get(goalId).goal = true;
		groupSkills();
		// Draw only what the goal can reach through visible edges; collapsed milestones stay in the dock.
		java.util.Deque<String> todo = new ArrayDeque<>();
		todo.add(goalId);
		Set<String> seen = new HashSet<>();
		while (!todo.isEmpty()) {
			String id = todo.poll();
			MapNode n = all.get(id);
			if (n == null || !seen.add(id)) continue;
			if (hideDone && n.status == Status.DONE && !id.equals(goalId)) continue;
			nodes.put(id, n);
			todo.addAll(visibleRequires(n));
		}
		for (MapNode n : nodes.values()) for (String r : visibleRequires(n)) if (nodes.containsKey(r)) unlocks.computeIfAbsent(r, x -> new ArrayList<>()).add(n.id);
		for (MapNode n : all.values()) for (String r : allRequires(n)) allUnlocks.computeIfAbsent(r, x -> new ArrayList<>()).add(n.id);
		layer();
		layout();
	}

	/** Node id to every node that requires it, drawn or not (for the dock's Unlocks list). */
	final Map<String, List<String>> allUnlocks = new LinkedHashMap<>();

	static boolean isGroup(MapNode n) { return "SKILLS".equals(n.kind) || "ITEMS".equals(n.kind); }

	/**
	 * Each step with two or more skill requirements gets one "Skill levels" node instead of a row of milestones (the
	 * approved design's "Requirements 3/4"). Expanding a group draws its milestones; while collapsed, any non-skill gate
	 * on those milestones (e.g. Druidic Ritual before Herblore) is drawn under the group so the path stays visible.
	 */
	private void groupSkills() {
		group("SKILL", "SKILLS", "Skills for ", " levels met");
		group("ITEM", "ITEMS", "Items for ", " owned");
	}

	/** Collapses a step's two or more requirements of {@code kind} into one group node of {@code groupKind}. */
	private void group(String kind, String groupKind, String labelPrefix, String metSuffix) {
		for (MapNode n : new ArrayList<>(all.values())) {
			if (kind.equals(n.kind) || isGroup(n)) continue;
			List<String> skills = new ArrayList<>();
			for (String r : n.requires) { MapNode rn = all.get(r); if (rn != null && kind.equals(rn.kind)) skills.add(r); }
			if (skills.size() < 2) continue;
			int met = 0;
			Status worst = Status.DONE;
			for (String r : skills) {
				Status st = all.get(r).status;
				if (st == Status.DONE) met++;
				if (rank(st) > rank(worst)) worst = st;
			}
			Map<String, Object> d = new LinkedHashMap<>();
			d.put("for", n.id);
			d.put("skills", skills);
			String gid = groupKind.toLowerCase(java.util.Locale.ROOT) + ":" + n.id;
			MapNode g = new MapNode(gid, groupKind, labelPrefix + n.label, met + " / " + skills.size() + metSuffix, worst, n.layer - 1, skills,
				Collections.emptyList(), Collections.emptyList(), d);
			all.put(gid, g);
			List<String> keep = new ArrayList<>();
			for (String r : n.requires) if (!skills.contains(r)) keep.add(r);
			keep.add(gid);
			n.requires.clear();
			n.requires.addAll(keep);
		}
	}

	private static int rank(Status s) {
		return s == Status.DONE ? 0 : s == Status.READY ? 1 : s == Status.UNKNOWN ? 2 : 3;
	}

	/** Requirements drawn on the map: a collapsed group shows only the non-skill gates beneath its milestones. */
	/** An item with more ways to get it than this shows them on demand (dock and expand); none is dropped. */
	static final int ROUTES_SHOWN = 6;

	List<String> visibleRequires(MapNode n) {
		if (!isGroup(n) && n.alternatives.size() > ROUTES_SHOWN && !expanded.contains(n.id)) {
			List<String> l = new ArrayList<>(n.requires);
			for (String r : n.prepares) if (!l.contains(r)) l.add(r);
			for (String r : n.optional) if (!l.contains(r)) l.add(r);
			return l;
		}
		if (!isGroup(n) || expanded.contains(n.id)) return allRequires(n);
		List<String> gates = new ArrayList<>();
		java.util.Deque<String> todo = new ArrayDeque<>(n.requires);
		Set<String> seen = new HashSet<>();
		while (!todo.isEmpty()) {
			MapNode m = all.get(todo.poll());
			if (m == null || !seen.add(m.id)) continue;
			for (String r : allRequires(m)) {
				MapNode rn = all.get(r);
				if (rn == null) continue;
				if ("SKILL".equals(rn.kind)) todo.add(r);
				else if (!gates.contains(r)) gates.add(r);
			}
		}
		return gates;
	}

	/** Rows from the drawn graph: a node sits one row above its highest drawn requirement. */
	private void layer() {
		Map<String, Integer> memo = new HashMap<>();
		for (MapNode n : nodes.values()) n.layer = layerOf(n, memo, new HashSet<>());
		int top = 0;
		for (MapNode n : nodes.values()) top = Math.max(top, n.layer);
		MapNode g = goal();
		if (g != null) g.layer = top;
	}

	private int layerOf(MapNode n, Map<String, Integer> memo, Set<String> stack) {
		Integer m = memo.get(n.id);
		if (m != null) return m;
		if (!stack.add(n.id)) return 0;
		int l = 0;
		for (String r : visibleRequires(n)) { MapNode rn = nodes.get(r); if (rn != null) l = Math.max(l, layerOf(rn, memo, stack) + 1); }
		stack.remove(n.id);
		memo.put(n.id, l);
		return l;
	}

	static List<String> allRequires(MapNode n) {
		List<String> l = new ArrayList<>(n.requires);
		for (String r : n.prepares) if (!l.contains(r)) l.add(r);
		for (String r : n.optional) if (!l.contains(r)) l.add(r);
		for (List<String> alt : n.alternatives) for (String r : alt) if (!l.contains(r)) l.add(r);
		return l;
	}

	@SuppressWarnings("unchecked")
	private static String trainingText(Object est) {
		if (!(est instanceof Map)) return null;
		Map<String, Object> e = (Map<String, Object>) est;
		long minutes = e.get("minutesBestCase") instanceof Number ? ((Number) e.get("minutesBestCase")).longValue() : 0;
		List<String> without = e.get("withoutRate") instanceof List ? (List<String>) e.get("withoutRate") : new ArrayList<>();
		int rated = (e.get("skills") instanceof List ? ((List<?>) e.get("skills")).size() : 0) - without.size();
		if (rated <= 0) return without.isEmpty() ? null : "No training time estimate for " + String.join(", ", without) + ".";
		double h = minutes / 60.0;
		String time = h < 1 ? "under 1 hour" : h < 10 ? String.format(java.util.Locale.ROOT, "about %.1f hours", h) : "about " + Math.round(h) + " hours";
		return "Training, best case: " + time + " across " + rated + (rated == 1 ? " skill" : " skills")
			+ " at efficient-player rates (Wise Old Man). Quest time not included."
			+ (without.isEmpty() ? "" : " No rate for " + String.join(", ", without) + ".");
	}

	/** What can be done right now: {quests to start, items to gather, distinct skills to train}. */
	int[] readyCounts() {
		int rq = 0, ri = 0;
		java.util.Set<Object> rs = new java.util.HashSet<>();
		for (String id : nextSteps) {
			MapNode n = all.get(id);
			if (n == null) continue;
			if ("QUEST".equals(n.kind) || "MINIQUEST".equals(n.kind) || "QUEST_START".equals(n.kind)) rq++;
			else if ("ITEM".equals(n.kind)) ri++;
			else if ("SKILL".equals(n.kind)) rs.add(n.detail.get("skill"));
		}
		return new int[]{rq, ri, rs.size()};
	}

	MapNode goal() { return nodes.get(goalId); }

	/** One chapter of the journey: the preparation, training and gates that lead to one quest (or the destination). */
	static final class Chapter {
		final String title;
		final MapNode milestone;
		final List<MapNode> steps = new ArrayList<>();
		Chapter(String title, MapNode milestone) { this.title = title; this.milestone = milestone; }
	}

	/**
	 * The whole remaining path, in the planner's recommended order, from where the player stands to the destination.
	 * Each chapter ends at a quest, miniquest, diary task, diary tier or the destination itself and holds the steps leading to it.
	 * Advice only: the player may take any available step in any order; alternatives stay on the map.
	 */
	List<Chapter> journey() {
		List<Chapter> out = new ArrayList<>();
		List<MapNode> pending = new ArrayList<>();
		for (String id : route) {
			MapNode n = all.get(id);
			if (n == null) continue;
			pending.add(n);
			// Each diary task closes its own chapter too, so a diary reads task by task, not as one long list.
			boolean milestone = "QUEST".equals(n.kind) || "MINIQUEST".equals(n.kind) || "DIARY_TIER".equals(n.kind) || "GOAL".equals(n.kind)
				|| "DIARY_TASK".equals(n.kind);
			if (milestone) {
				Chapter c = new Chapter("DIARY_TASK".equals(n.kind) ? "Task · " + n.label : n.label, n);
				c.steps.addAll(pending);
				out.add(c);
				pending.clear();
			}
		}
		if (!pending.isEmpty()) {
			Chapter c = new Chapter("Final preparation", null);
			c.steps.addAll(pending);
			out.add(c);
		}
		return out;
	}

	/** First actionable step, or null when nothing is actionable (all done, blocked by evidence, or unknown). */
	MapNode current() {
		for (String id : route) {
			MapNode n = nodes.get(id);
			if (n != null && n.status == Status.READY && !isGroup(n)) return n;
		}
		for (String id : route) {
			MapNode n = all.get(id);
			if (n != null && n.status == Status.READY) {
				// A collapsed milestone: point at the drawn group that holds it.
				for (MapNode g : nodes.values()) if (isGroup(g) && g.requires.contains(id)) return g;
			}
		}
		return null;
	}

	private void layout() {
		TreeMap<Integer, List<MapNode>> sparse = new TreeMap<>();
		for (MapNode n : nodes.values()) sparse.computeIfAbsent(n.layer, x -> new ArrayList<>()).add(n);
		// Re-pack rows so hidden layers leave no empty bands; start from the planner's order within a row.
		TreeMap<Integer, List<MapNode>> rows = new TreeMap<>();
		int rowRank = 0;
		for (List<MapNode> row : sparse.values()) rows.put(rowRank++, row);
		int top = rows.isEmpty() ? 0 : rows.lastKey();
		double widest = 0;
		Map<Integer, Double> rowWidth = new TreeMap<>();
		for (Map.Entry<Integer, List<MapNode>> e : rows.entrySet()) {
			double w = 0;
			for (MapNode n : e.getValue()) {
				n.w = n.big() ? 230 : "CHOICE".equals(n.kind) ? 120 : 170;
				n.h = n.big() ? 74 : "CHOICE".equals(n.kind) ? 46 : 58;
				w += n.w + GAP;
			}
			rowWidth.put(e.getKey(), w - GAP);
			widest = Math.max(widest, w - GAP);
		}
		// Reduce crossings: order each row by the mean slot of what it connects to, sweeping up then down.
		Map<String, Double> slot = new HashMap<>();
		for (List<MapNode> row : rows.values()) for (int i = 0; i < row.size(); i++) slot.put(row.get(i).id, i - row.size() / 2.0);
		for (int sweep = 0; sweep < 4; sweep++) {
			boolean up = sweep % 2 == 0;
			List<Integer> keys = new ArrayList<>(rows.keySet());
			if (!up) Collections.reverse(keys);
			for (int key : keys) {
				List<MapNode> row = rows.get(key);
				Map<String, Double> bary = new HashMap<>();
				for (MapNode n : row) {
					List<String> near = up ? visibleRequires(n) : unlocks.getOrDefault(n.id, Collections.emptyList());
					double sum = 0;
					int c = 0;
					for (String r : near) { Double sv = slot.get(r); if (sv != null && nodes.containsKey(r)) { sum += sv; c++; } }
					bary.put(n.id, c == 0 ? slot.get(n.id) : sum / c);
				}
				row.sort(java.util.Comparator.comparingDouble((MapNode n) -> bary.get(n.id)).thenComparing(n -> n.id));
				for (int i = 0; i < row.size(); i++) slot.put(row.get(i).id, i - row.size() / 2.0);
			}
		}
		// Wrap wide rows into stacked sub-rows so big goals grow taller rather than unreadably wide.
		double maxRow = 0;
		Map<Integer, List<List<MapNode>>> bands = new TreeMap<>();
		for (Map.Entry<Integer, List<MapNode>> e : rows.entrySet()) {
			List<MapNode> row = e.getValue();
			int lines = (row.size() + MAX_PER_ROW - 1) / MAX_PER_ROW;
			int per = (row.size() + lines - 1) / lines;
			List<List<MapNode>> split = new ArrayList<>();
			for (int i = 0; i < row.size(); i += per) split.add(row.subList(i, Math.min(row.size(), i + per)));
			bands.put(e.getKey(), split);
			for (List<MapNode> line : split) {
				double w = -GAP;
				for (MapNode n : line) w += n.w + GAP;
				maxRow = Math.max(maxRow, w);
			}
		}
		double y = MARGIN;
		for (int key = top; key >= 0; key--) {
			List<List<MapNode>> split = bands.get(key);
			if (split == null) continue;
			for (int li = 0; li < split.size(); li++) {
				List<MapNode> line = split.get(li);
				double w = -GAP;
				for (MapNode n : line) w += n.w + GAP;
				double x = MARGIN + (maxRow - w) / 2;
				for (MapNode n : line) {
					n.x = x;
					n.y = y + (ROW - 30 - n.h) / 2;
					x += n.w + GAP;
				}
				y += li == split.size() - 1 ? ROW : ROW * 0.72;
			}
		}
		width = maxRow + 2 * MARGIN;
		height = y + MARGIN - 30;
	}

	static final int MAX_PER_ROW = 8;

	/**
	 * Edges to highlight in gold for the selected node: the chain from it up to the goal (what it leads to) and its
	 * direct requirements. Returns "from>to" keys where {@code to} requires {@code from}.
	 */
	Set<String> selectedRoute(String selectedId) {
		Set<String> edges = new HashSet<>();
		if (selectedId == null || !nodes.containsKey(selectedId)) return edges;
		Deque<String> up = new ArrayDeque<>();
		up.add(selectedId);
		Set<String> seen = new HashSet<>();
		while (!up.isEmpty()) {
			String id = up.poll();
			if (!seen.add(id)) continue;
			for (String parent : unlocks.getOrDefault(id, Collections.emptyList())) {
				edges.add(id + ">" + parent);
				up.add(parent);
			}
		}
		for (String r : visibleRequires(nodes.get(selectedId))) edges.add(r + ">" + selectedId);
		return edges;
	}

	static String mark(Status s) {
		switch (s) {
			case DONE: return "✓ ";
			case READY: return "○ ";
			case BLOCKED: return "🔒 ";
			case INFO: return "· ";
			default: return "? ";
		}
	}

	String kindLabel(MapNode n) {
		switch (n.kind) {
			case "GOAL": return "Goal";
			case "QUEST": return "Quest" + (n.detail.get("difficulty") == null ? "" : " · " + title(String.valueOf(n.detail.get("difficulty"))));
			case "MINIQUEST": return "Miniquest";
			case "QUEST_START": return "Quest start";
			case "SKILL": return "Skill milestone";
			case "QUEST_POINTS": return "Quest points";
			case "COMBAT": return "Combat level";
			case "ITEM": return "Item";
			case "CHECK": return Boolean.TRUE.equals(n.detail.get("computed")) ? "Account check" : "Check in game";
			case "CHOICE": return "Alternative routes";
			case "SKILLS": return "Skill requirements";
			case "ITEMS": return "Item requirements";
			case "DIARY_TIER": return "Achievement diary";
			case "DIARY_TASK": return "Diary task";
			default: return n.kind;
		}
	}

	/** What the step accomplishes, in one line. */
	String accomplishes(MapNode n) {
		Map<String, Object> d = n.detail;
		switch (n.kind) {
			case "QUEST":
			case "MINIQUEST": {
				Object qp = d.get("questPoints");
				return "Complete " + n.label + (qp instanceof Number && ((Number) qp).intValue() > 0 ? " for " + qp + " quest point" + (((Number) qp).intValue() == 1 ? "" : "s") : "")
					+ ". Use Quest Helper for the step-by-step walkthrough.";
			}
			case "QUEST_START": return String.valueOf(d.get("note"));
			case "SKILL": return "Reach level " + d.get("level") + " " + title(String.valueOf(d.get("skill"))) + "."
				+ (d.get("unlock") != null ? " " + d.get("unlock") : "");
			case "QUEST_POINTS": return "Hold " + d.get("need") + (Integer.valueOf(1).equals(d.get("need")) ? " quest point." : " quest points.");
			case "COMBAT": return "Reach combat level " + d.get("need") + ".";
			case "ITEM": return "Have " + n.label + (Boolean.FALSE.equals(d.get("consumed")) ? " (kept, not used up)" : "") + ".";
			case "CHECK": return String.valueOf(d.getOrDefault("note", "Check this in game."));
			case "CHOICE": return "Any one of these routes satisfies the requirement.";
			case "SKILLS": {
				MapNode f = all.get(String.valueOf(d.get("for")));
				return "Every skill level " + (f == null ? "this step" : f.label) + " needs. "
					+ (expanded.contains(n.id) ? "Each level is drawn on the map below." : "Show them on the map to pick one, or read the list here.");
			}
			case "ITEMS": {
				MapNode f = all.get(String.valueOf(d.get("for")));
				return "Items to have for " + (f == null ? "this step" : f.label) + ", checked against your bank and carried items.";
			}
			case "DIARY_TASK": return "Complete this " + n.label.toLowerCase() + " task for its diary tier.";
			case "DIARY_TIER": return "Complete every task in " + n.label + ".";
			default: return "Finish everything below to reach this goal.";
		}
	}

	/** The dock: requirements, what the account has, what is missing, alternatives, rewards/unlocks and the next action. */
	@SuppressWarnings("unchecked")
	List<Section> sections(MapNode n) {
		List<Section> out = new ArrayList<>();
		Map<String, Object> d = n.detail;
		Section req = new Section("SKILLS".equals(n.kind) ? "Skill levels" : "ITEMS".equals(n.kind) ? "Items" : "Requirements");
		for (String r : n.requires) {
			MapNode rn = all.get(r);
			if (rn != null) req.lines.add(mark(rn.status) + rn.label + (rn.sub == null ? "" : " — " + rn.sub));
		}
		if (!req.lines.isEmpty()) out.add(req);
		if ("SKILLS".equals(n.kind)) {
			Section ways = new Section("Ways to get there");
			for (String r : n.requires) {
				MapNode rn = all.get(r);
				if (rn == null || rn.status == Status.DONE) continue;
				ways.lines.add(mark(rn.status) + rn.label + ": " + skillSummary(rn));
			}
			if (!ways.lines.isEmpty()) out.add(ways);
			List<String> gates = visibleRequires(n);
			if (!expanded.contains(n.id) && !gates.isEmpty()) {
				Section gate = new Section("Unlock first");
				for (String gId : gates) { MapNode gn = all.get(gId); if (gn != null) gate.lines.add(mark(gn.status) + gn.label); }
				out.add(gate);
			}
		}
		if (!n.alternatives.isEmpty()) {
			Section alt = new Section("Alternative routes");
			List<String> st = (List<String>) d.getOrDefault("optionStatus", Collections.emptyList());
			for (int i = 0; i < n.alternatives.size(); i++) {
				List<String> names = new ArrayList<>();
				for (String r : n.alternatives.get(i)) { MapNode rn = nodes.get(r); if (rn != null) names.add(rn.label); }
				Status s = i < st.size() ? Status.valueOf(st.get(i)) : Status.UNKNOWN;
				String label = i < n.alternativeLabels.size() ? n.alternativeLabels.get(i) : "Way " + (i + 1);
				alt.lines.add(mark(s) + label + (names.isEmpty() ? ": no other requirements listed" : ": " + String.join(", ", names)));
			}
			out.add(alt);
		}
		Section have = new Section("Your account");
		switch (n.kind) {
			case "SKILL":
				have.lines.add(d.get("haveLevel") == null ? "? Level not observed yet — log in so skills can be read"
					: "Level " + d.get("haveLevel") + (d.get("haveXp") == null ? "" : " (" + fmt((Number) d.get("haveXp")) + " XP)"));
				if (d.get("xpNeeded") != null) have.lines.add((Boolean.TRUE.equals(d.get("xpNeededIsUpperBound")) ? "At most " : "")
					+ fmt((Number) d.get("xpNeeded")) + " XP to go");
				break;
			case "QUEST":
			case "MINIQUEST":
			case "QUEST_START": {
				Object s = d.get("questState");
				have.lines.add(s == null ? "? Quest state not observed — open the quest list in game" : "Quest state: " + title(String.valueOf(s)));
				break;
			}
			case "QUEST_POINTS":
				have.lines.add(d.get("have") == null ? "? Quest points need the full quest list" : "You have " + d.get("have") + " of " + d.get("need"));
				if (d.get("text") != null) have.lines.add(String.valueOf(d.get("text")));
				break;
			case "ITEM": {
				Object idsObj = d.get("itemIds");
				if (idsObj instanceof List && ((List<?>) idsObj).isEmpty()) {
					have.lines.add("? This item can't be identified from the source, so check it in game");
					break;
				}
				Object now = d.get("ownedNow"), seen = d.get("lastSeen"), note = d.get("bankNote");
				if (n.status == Status.DONE || n.status == Status.READY && now != null)
					have.lines.add("You have " + now + " in your bank and carried items" + (n.status == Status.DONE ? "" : " (not enough yet)"));
				else if (seen != null)
					have.lines.add("? Last seen: " + seen + (note == null ? "" : " · bank " + note) + " — open your bank in game to confirm");
				else have.lines.add("? No bank evidence yet — open your bank in game");
				break;
			}
			default:
				if (n.sub != null) have.lines.add(n.sub);
		}
		if (!have.lines.isEmpty()) out.add(have);
		Object opts = d.get("options");
		if (opts instanceof List && !((List<?>) opts).isEmpty()) {
			Section ways = new Section("QUEST_POINTS".equals(n.kind) ? "Quests that can add points" : "Ways to get there");
			for (Object o : (List<Object>) opts) {
				Map<String, Object> op = (Map<String, Object>) o;
				if (op.containsKey("questId")) {
					ways.lines.add("○ " + op.get("name") + " (+" + op.get("questPoints") + " QP, " + op.get("unmetRequirements") + " requirement(s) missing)");
					continue;
				}
				Object avail = op.get("available");
				String m = Boolean.TRUE.equals(avail) ? "○ " : avail == null && "bank".equals(op.get("id")) ? "? " : "· ";
				ways.lines.add(m + op.get("label") + ": " + op.get("text"));
				if (op.get("uses") instanceof List) for (Object u : (List<Object>) op.get("uses")) {
					Map<String, Object> um = (Map<String, Object>) u;
					ways.lines.add("    " + um.get("actions") + " × " + um.get("name") + " (" + fmtTenths(((Number) um.get("xpTenths")).longValue()) + " XP)");
				}
				// The planner reports every method; the dock pages them: the first few now, the rest counted, nothing dropped.
				List<Object> allMethods = op.get("methods") instanceof List ? (List<Object>) op.get("methods") : Collections.emptyList();
				int shownNow = 0, shownLater = 0, hiddenMethods = 0;
				for (Object mo : allMethods) {
					Map<String, Object> mm = (Map<String, Object>) mo;
					boolean nowAvail = Boolean.TRUE.equals(mm.get("availableNow"));
					if (nowAvail ? shownNow++ >= 6 : shownLater++ >= 4) { hiddenMethods++; continue; }
					ways.lines.add("    " + (Boolean.TRUE.equals(mm.get("availableNow")) ? "" : "at " + mm.get("level") + ": ") + mm.get("name") + " — "
						+ fmtTenths(((Number) mm.get("xpTenths")).longValue()) + " XP each"
						+ (mm.get("actionsForWholeGap") == null ? "" : ", " + fmt((Number) mm.get("actionsForWholeGap")) + " for the whole gap"));
				}
				if (hiddenMethods > 0) ways.lines.add("    +" + hiddenMethods + " more methods on the full map");
			}
			out.add(ways);
		}
		Object cmp = d.get("comparison");
		if (cmp instanceof Map && ((Map<String, Object>) cmp).get("routes") instanceof List) {
			// Advice only: every route stays open. Ranked by what the data supports; time is not estimated.
			Section c = new Section("Compare routes");
			List<Map<String, Object>> routes = new ArrayList<>((List<Map<String, Object>>) ((Map<String, Object>) cmp).get("routes"));
			routes.sort(Comparator.comparingInt(r -> ((Number) r.get("rank")).intValue()));
			for (Map<String, Object> r : routes) {
				StringBuilder line = new StringBuilder("#" + r.get("rank") + " " + r.get("label"));
				int needs = ((Number) r.get("stillNeeds")).intValue(), unk = ((Number) r.get("needsEvidence")).intValue();
				line.append(needs == 0 && unk == 0 ? " — nothing else needed" : " — needs " + needs + (unk > 0 ? " (+" + unk + " unverified)" : ""));
				if (r.get("coins") != null) line.append(" · ").append(fmt((Number) r.get("coins"))).append(" coins");
				Map<String, Object> xp = (Map<String, Object>) r.get("xpToTrain");
				if (xp != null && !xp.isEmpty()) line.append(" · train ").append(xp.keySet().size()).append(xp.size() == 1 ? " skill" : " skills");
				Map<String, Object> ben = (Map<String, Object>) r.get("secondaryBenefits");
				if (ben != null && !ben.isEmpty()) line.append(" · also gives ").append(benefitText(ben));
				c.lines.add(mark(Status.valueOf(String.valueOf(r.get("status")))) + line);
			}
			c.lines.add("Time is not estimated (no cleared rates data). The order is advice; every route stays open.");
			out.add(c);
		}
		if (!n.prepares.isEmpty()) {
			Section bring = new Section("Bring (needed later)");
			for (String r : n.prepares) { MapNode rn = all.get(r); if (rn != null) bring.lines.add(mark(rn.status) + rn.label + (rn.sub == null ? "" : " — " + rn.sub)); }
			out.add(bring);
		}
		if (!n.rewards.isEmpty()) {
			Section rw = new Section("Rewards & unlocks");
			for (String r : n.rewards) { MapNode rn = all.get(r); if (rn != null) rw.lines.add((rn.status == Status.DONE ? "✓ " : "· ") + rn.label); }
			out.add(rw);
		}
		List<String> ups = allUnlocks.getOrDefault(n.id, Collections.emptyList());
		if (!ups.isEmpty()) {
			Section rew = new Section("Unlocks");
			Set<String> shown = new HashSet<>();
			for (String u : ups) {
				MapNode un = all.get(u);
				if (un != null && isGroup(un)) un = all.get(String.valueOf(un.detail.get("for")));
				if (un != null && shown.add(un.id)) rew.lines.add("› " + un.label);
			}
			out.add(rew);
		}
		return out;
	}

	@SuppressWarnings("unchecked")
	static String benefitText(Map<String, Object> ben) {
		List<String> parts = new ArrayList<>();
		if (ben.get("questPoints") != null) parts.add(ben.get("questPoints") + " QP");
		if (ben.get("xp") instanceof Map) for (Map.Entry<String, Object> e : ((Map<String, Object>) ben.get("xp")).entrySet())
			parts.add(fmt((Number) e.getValue()) + " " + e.getKey() + " XP");
		if (ben.get("unlocks") != null) parts.add(ben.get("unlocks") + (((Number) ben.get("unlocks")).intValue() == 1 ? " unlock" : " unlocks"));
		return String.join(", ", parts);
	}

	/** One line on the best-known way to close a skill gap: banked supplies, a boost, or the top training method. */
	@SuppressWarnings("unchecked")
	String skillSummary(MapNode skill) {
		Map<String, Object> d = skill.detail;
		if (d.get("haveLevel") == null) return "level not observed yet";
		if (skill.status == Status.BLOCKED && skill.sub != null) return skill.sub;
		List<String> parts = new ArrayList<>();
		if (d.get("xpNeeded") != null) parts.add(fmt((Number) d.get("xpNeeded")) + " XP");
		Object opts = d.get("options");
		if (opts instanceof List) for (Object o : (List<Object>) opts) {
			Map<String, Object> op = (Map<String, Object>) o;
			if ("boost".equals(op.get("id")) && Boolean.TRUE.equals(op.get("available"))) parts.add("boostable");
			if ("bank".equals(op.get("id")) && Boolean.TRUE.equals(op.get("available")))
				parts.add("bank gives " + fmtTenths(((Number) op.get("xpTenths")).longValue()) + " XP" + (Boolean.TRUE.equals(op.get("coversGap")) ? " (enough)" : ""));
			if ("train".equals(op.get("id")) && op.get("methods") instanceof List && !((List<?>) op.get("methods")).isEmpty()) {
				Map<String, Object> m = (Map<String, Object>) ((List<?>) op.get("methods")).get(0);
				parts.add("e.g. " + m.get("name"));
			}
		}
		return String.join(" · ", parts);
	}

	/** The single clearest next action for the selected node. */
	String nextAction(MapNode n) {
		switch (n.status) {
			case DONE: return "Done. Nothing to do here.";
			case UNTRACKED: return "Your choice: bring what suits you. Pathfinder doesn't track this, so it never counts as missing.";
			case UNKNOWN:
				if ("CHECK".equals(n.kind)) return "Check this in game; it can't be read from account evidence yet.";
				return "Needs evidence: log in and open the quest list, skills and bank so Pathfinder can see it.";
			case READY:
				switch (n.kind) {
					case "SKILLS": return "Train these levels — each has its own options below.";
					case "ITEMS": return "Get the missing items listed below.";
					case "SKILL": return "Train " + n.label + " — pick a way below.";
					case "QUEST": case "MINIQUEST": return "Do " + n.label + " now (open it in Quest Helper).";
					case "QUEST_START": return n.label + " now.";
					case "ITEM": {
						// Name the quest it is for (the first outstanding quest that needs it), so the step reads on its own.
						String forQuest = null;
						java.util.List<MapNode> order = new ArrayList<>();
						for (String id : route) if (all.get(id) != null) order.add(all.get(id));
						order.addAll(all.values());
						for (MapNode q : order)
							if ((q.prepares.contains(n.id) || q.requires.contains(n.id)) && q.status != Status.DONE
								&& ("QUEST".equals(q.kind) || "MINIQUEST".equals(q.kind) || "DIARY_TASK".equals(q.kind))) { forQuest = q.label; break; }
						return "Get " + n.label + (forQuest == null ? "" : " for " + forQuest) + ".";
					}
					case "DIARY_TASK": return "Do this task now.";
					default: return "Available now.";
				}
			default: {
				MapNode first = firstActionable(n, new HashSet<>());
				if (first == null && "CHECK".equals(n.kind) && n.sub != null && !n.sub.isEmpty()) return "Not met yet: " + n.sub + ".";
				return first == null ? "Locked: requirements below are missing." : "Locked. First do: " + first.label + ".";
			}
		}
	}

	private MapNode firstActionable(MapNode n, Set<String> seen) {
		if (!seen.add(n.id)) return null;
		for (String r : allRequires(n)) {
			MapNode rn = all.get(r);
			if (rn == null || rn.status == Status.DONE) continue;
			if (rn.status == Status.READY) return rn;
			MapNode deeper = firstActionable(rn, seen);
			if (deeper != null) return deeper;
		}
		return null;
	}

	static String title(String s) {
		StringBuilder b = new StringBuilder();
		for (String w : s.toLowerCase().split("_")) {
			if (w.isEmpty()) continue;
			if (b.length() > 0) b.append(' ');
			b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
		}
		return b.toString();
	}

	static String fmt(Number n) {
		return String.format("%,d", n.longValue());
	}

	static String fmtTenths(long t) {
		return t % 10 == 0 ? String.format("%,d", t / 10) : String.format("%,d.%d", t / 10, t % 10);
	}
}
