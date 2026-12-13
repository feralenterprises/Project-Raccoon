package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * The Ascent view model (approved Pathfinder atlas): the planner's plan read as a climb. No Swing, no planning of its own.
 *
 * <p>Elevation is the depth of unresolved start requirements between the player and a waypoint, never an effort or time
 * estimate. Waypoints with nothing open beneath them are "within reach"; each further leg needs one more step first.
 * Every level of one skill folds into one training track. The suggestion is the planner's own first within-reach step.
 * Statuses, requirements and evidence come from the plan unchanged; when a preview is active, {@code base} is the plan
 * on real evidence and every node whose state differs from it is marked as preview, never as real progress.
 */
final class AscentModel {
	/** Plan node kinds drawn as waypoints on the climb. */
	static final Set<String> WAYPOINT = new LinkedHashSet<>(Arrays.asList("QUEST", "MINIQUEST", "QUEST_START", "CHECK", "CHOICE",
		"SPELLBOOK", "DIARY_TIER", "DIARY_TASK"));
	/** Requirements shown as level gates on a waypoint rather than as waypoints of their own. */
	static final Set<String> GATE = new LinkedHashSet<>(Arrays.asList("SKILL", "QUEST_POINTS"));
	static final List<String> SKILL_ORDER = Arrays.asList("ATTACK", "STRENGTH", "DEFENCE", "RANGED", "PRAYER", "MAGIC", "RUNECRAFT",
		"CONSTRUCTION", "HITPOINTS", "AGILITY", "HERBLORE", "THIEVING", "CRAFTING", "FLETCHING", "SLAYER", "HUNTER", "MINING", "SMITHING",
		"FISHING", "COOKING", "FIREMAKING", "WOODCUTTING", "FARMING", "SAILING");
	static final String[] ROMAN = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII", "XIII", "XIV", "XV",
		"XVI", "XVII", "XVIII", "XIX", "XX"};
	static final String TRACK = "skillset:";

	enum St { DONE, READY, BLOCKED, UNKNOWN }

	static final class Node {
		final String id, kind, label, relevance;
		String sub, status;
		final List<String> requires, prepares, unlocks, alternativeLabels;
		final List<List<String>> alternatives;
		final Map<String, Object> detail;
		/** State differs from the plan on real evidence because of a preview: never real progress. */
		boolean preview;

		@SuppressWarnings("unchecked")
		Node(Map<String, Object> m) {
			id = (String) m.get("id");
			kind = (String) m.get("kind");
			label = (String) m.get("label");
			sub = (String) m.get("sub");
			status = (String) m.get("status");
			relevance = m.get("relevance") == null ? "RELEVANT" : (String) m.get("relevance");
			requires = list(m.get("requires"));
			prepares = list(m.get("prepares"));
			unlocks = list(m.get("unlocks"));
			alternativeLabels = list(m.get("alternativeLabels"));
			alternatives = m.get("alternatives") instanceof List ? (List<List<String>>) m.get("alternatives") : Collections.emptyList();
			detail = m.get("detail") instanceof Map ? (Map<String, Object>) m.get("detail") : Collections.emptyMap();
		}

		St st() {
			if ("DONE".equals(status)) return St.DONE;
			if ("READY".equals(status)) return St.READY;
			if ("BLOCKED".equals(status)) return St.BLOCKED;
			return St.UNKNOWN;
		}

		String str(String k) { Object v = detail.get(k); return v == null ? null : String.valueOf(v); }

		int num(String k) { Object v = detail.get(k); return v instanceof Number ? ((Number) v).intValue() : 0; }

		@SuppressWarnings("unchecked")
		static List<String> list(Object o) { return o instanceof List ? new ArrayList<>((List<String>) o) : new ArrayList<>(); }
	}

	/** One consolidated training track: every level of one skill this journey asks for. */
	static final class Track {
		final String id, skill;
		final List<Node> levels = new ArrayList<>();
		final List<String> lockBy = new ArrayList<>(), gated = new ArrayList<>(), gatedOpen = new ArrayList<>();
		int have, target, shown, previewLevel;
		boolean done, preview, haveKnown;
		long minutes;
		int ri;

		Track(String skill) { this.skill = skill; this.id = TRACK + skill; }

		boolean locked() { return !lockBy.isEmpty() && !done; }
	}

	final Map<String, Object> plan;
	final String goalId, goalLabel;
	final Node goal;
	final Map<String, Node> nodes = new LinkedHashMap<>();
	/** Everything the destination needs to start, transitively (requirements only, never supplies or rewards). */
	final Set<String> closure = new LinkedHashSet<>();
	/** Requirement id to the closure nodes that need it. */
	final Map<String, List<String>> dependents = new HashMap<>();
	private final Map<String, Integer> routeIndex = new HashMap<>();
	private final Map<String, Integer> depth = new HashMap<>();
	private final List<Integer> legDepths = new ArrayList<>();
	final Map<String, Track> tracks = new LinkedHashMap<>();
	final List<Track> skills = new ArrayList<>();
	/** Open waypoints by leg; leg 0 is within reach. */
	final List<List<String>> legs = new ArrayList<>();
	/** Completed waypoints on this journey (the road behind). */
	final List<String> done = new ArrayList<>();
	/** Legs between camp and the summit; -1 when the summit is reached. */
	final int summitLegs;
	/** The planner's first within-reach step (a waypoint or a training track), or null. */
	final String suggestion;
	final Integer combatLevel;
	final boolean anyPreview;
	final Map<String, Object> evidence;

	@SuppressWarnings("unchecked")
	AscentModel(Map<String, Object> plan, Map<String, Object> base, Map<String, Integer> previewLevels) {
		this.plan = plan;
		goalId = (String) plan.get("goal");
		goalLabel = (String) plan.get("goalLabel");
		evidence = plan.get("evidence") instanceof Map ? (Map<String, Object>) plan.get("evidence") : Collections.emptyMap();
		for (Object o : (List<Object>) plan.get("nodes")) { Node n = new Node((Map<String, Object>) o); nodes.put(n.id, n); }
		goal = nodes.get(goalId);
		boolean pv = false;
		if (base != null) {
			Map<String, String> real = new HashMap<>();
			for (Object o : (List<Object>) base.get("nodes")) { Map<String, Object> m = (Map<String, Object>) o; real.put((String) m.get("id"), (String) m.get("status")); }
			for (Node n : nodes.values()) {
				String r = real.get(n.id);
				if (r != null && !r.equals(n.status) && rank(n.status) < rank(r)) { n.preview = true; pv = true; }
			}
		}
		anyPreview = pv;
		List<String> route = plan.get("route") instanceof List ? (List<String>) plan.get("route") : Collections.emptyList();
		for (int i = 0; i < route.size(); i++) routeIndex.putIfAbsent(route.get(i), i);
		// closure over start requirements
		Deque<String> todo = new ArrayDeque<>();
		todo.push(goalId);
		while (!todo.isEmpty()) {
			String x = todo.pop();
			Node n = nodes.get(x);
			if (n == null || !closure.add(x)) continue;
			for (String r : n.requires) todo.push(r);
			for (List<String> alt : n.alternatives) for (String r : alt) todo.push(r);
		}
		for (String x : closure) for (String r : nodes.get(x).requires)
			if (closure.contains(r)) { List<String> d = dependents.computeIfAbsent(r, k -> new ArrayList<>()); if (!d.contains(x)) d.add(x); }
		for (String x : closure) depthOf(x);
		TreeSet<Integer> uniq = new TreeSet<>();
		for (String x : closure) { Node n = nodes.get(x); Integer d = depth.get(x); if (WAYPOINT.contains(n.kind) && !x.equals(goalId) && d != null && d >= 0) uniq.add(d); }
		legDepths.addAll(uniq);
		summitLegs = goal == null || goal.st() == St.DONE ? -1 : legOf(goalId);
		// consolidated training tracks
		for (String x : closure) {
			Node n = nodes.get(x);
			if (!"SKILL".equals(n.kind) || n.str("skill") == null) continue;
			Track t = tracks.computeIfAbsent(n.str("skill"), Track::new);
			t.levels.add(n);
			if (n.detail.get("haveLevel") instanceof Number) { t.haveKnown = true; t.have = Math.max(t.have, n.num("haveLevel")); }
		}
		for (Track t : tracks.values()) {
			t.levels.sort(Comparator.comparingInt(n -> n.num("level")));
			List<Node> open = new ArrayList<>();
			for (Node n : t.levels) if (n.st() != St.DONE && !"UNNECESSARY".equals(n.relevance)) open.add(n);
			t.done = open.isEmpty();
			Node top = open.isEmpty() ? t.levels.get(t.levels.size() - 1) : open.get(open.size() - 1);
			t.target = top.num("level");
			Integer pl = previewLevels == null ? null : previewLevels.get(t.skill);
			t.previewLevel = pl == null ? 0 : pl;
			t.shown = Math.max(t.have, t.previewLevel);
			Object mins = top.detail.get("bestCaseMinutes");
			t.minutes = open.isEmpty() || !(mins instanceof Number) ? 0 : ((Number) mins).longValue();
			for (Node lv : open) for (String r : lv.requires) {
				Node rn = nodes.get(r);
				if (rn != null && !"SKILL".equals(rn.kind) && rn.st() != St.DONE && !t.lockBy.contains(r)) t.lockBy.add(r);
			}
			t.ri = Integer.MAX_VALUE;
			for (Node lv : open) t.ri = Math.min(t.ri, ri(lv.id));
			for (Node lv : t.levels) if (lv.preview) t.preview = true;
			if (t.previewLevel > 0) t.preview = true;
			for (Node lv : t.levels) for (String g : dependents.getOrDefault(lv.id, Collections.emptyList())) {
				Node gn = nodes.get(g);
				if ((WAYPOINT.contains(gn.kind) || g.equals(goalId)) && !t.gated.contains(g)) t.gated.add(g);
			}
			for (String g : t.gated) if (nodes.get(g).st() != St.DONE) t.gatedOpen.add(g);
		}
		skills.addAll(tracks.values());
		skills.sort(Comparator.comparingInt(t -> { int i = SKILL_ORDER.indexOf(t.skill); return i < 0 ? 99 : i; }));
		// waypoints by leg
		for (int k = 0; k < Math.max(summitLegs, 0); k++) legs.add(new ArrayList<>());
		for (String x : closure) {
			Node n = nodes.get(x);
			if (!WAYPOINT.contains(n.kind) || x.equals(goalId)) continue;
			int d = legOf(x);
			if (d < 0) done.add(x);
			else if (d < legs.size()) legs.get(d).add(x);
			else if (!legs.isEmpty()) legs.get(legs.size() - 1).add(x);
			else { legs.add(new ArrayList<>()); legs.get(0).add(x); }
		}
		for (List<String> l : legs) l.sort(Comparator.comparingInt(this::ri).thenComparing(Comparator.naturalOrder()));
		done.sort(Comparator.comparingInt(this::ri).thenComparing(Comparator.naturalOrder()));
		// the planner's first within-reach step
		String sug = null;
		List<String> order = new ArrayList<>(plan.get("nextSteps") instanceof List ? (List<String>) plan.get("nextSteps") : Collections.emptyList());
		order.addAll(route);
		for (String id : order) {
			Node n = nodes.get(id);
			if (n == null || n.st() != St.READY || !closure.contains(id)) continue;
			if (WAYPOINT.contains(n.kind) && legOf(id) == 0) { sug = id; break; }
			if ("SKILL".equals(n.kind)) { Track t = tracks.get(n.str("skill")); if (t != null && !t.done && t.lockBy.isEmpty()) { sug = t.id; break; } }
		}
		suggestion = sug;
		Integer cb = null;
		for (Node n : nodes.values()) if ("FIGHT".equals(n.kind) && n.detail.get("playerCombat") instanceof Number) { cb = n.num("playerCombat"); break; }
		combatLevel = cb;
	}

	private static int rank(String s) { return "DONE".equals(s) ? 0 : "READY".equals(s) ? 1 : "BLOCKED".equals(s) ? 2 : 3; }

	int ri(String id) { Integer i = routeIndex.get(id); return i == null ? 1_000_000 : i; }

	private int depthOf(String id) {
		Integer m = depth.get(id);
		if (m != null) return m;
		depth.put(id, 0); // cycle guard
		Node n = nodes.get(id);
		int r;
		if (n == null) r = 0;
		else if (n.st() == St.DONE) r = -1;
		else {
			int mx = -1;
			for (String q : n.requires) {
				Node qn = nodes.get(q);
				if (qn == null) continue;
				if (GATE.contains(n.kind) && q.startsWith("skill:")) continue; // a level chain is one training track
				int dq = depthOf(q);
				if (dq >= 0) mx = Math.max(mx, dq);
			}
			r = mx < 0 ? 0 : mx + 1;
		}
		depth.put(id, r);
		return r;
	}

	/** Legs above camp before this can start; -1 when completed. Legs exist only where a waypoint stands. */
	int legOf(String id) {
		Integer d = depth.get(id);
		if (d == null) d = depthOf(id);
		if (d < 0) return d;
		int i = 0;
		while (i < legDepths.size() && legDepths.get(i) < d) i++;
		return i;
	}

	Node node(String id) { return nodes.get(id); }

	Track track(String id) { return id != null && id.startsWith(TRACK) ? tracks.get(id.substring(TRACK.length())) : null; }

	boolean exists(String id) { return id != null && (track(id) != null || nodes.containsKey(id)); }

	boolean summitReached() { return goal != null && goal.st() == St.DONE; }

	// ------------------------------------------------------------------ text

	static String title(String s) {
		if (s == null || s.isEmpty()) return "";
		String l = s.toLowerCase(Locale.ROOT).replace('_', ' ');
		return Character.toUpperCase(l.charAt(0)) + l.substring(1);
	}

	/** "Desert Treasure II - The Fallen Empire" to its name and subtitle. */
	static String[] splitGoal(String label) {
		int i = label == null ? -1 : label.indexOf(" - ");
		return i > 0 ? new String[]{label.substring(0, i), label.substring(i + 3)} : new String[]{label == null ? "" : label, ""};
	}

	String name(String id) {
		Track t = track(id);
		if (t != null) return title(t.skill);
		Node n = nodes.get(id);
		if (n == null) return "";
		if (id.equals(goalId)) return splitGoal(n.label)[0];
		if ("SKILL".equals(n.kind)) return n.num("level") + " " + title(n.str("skill"));
		return n.label;
	}

	static final class Stats { int met, total; final List<Node> reqs = new ArrayList<>(); }

	Stats reqStats(Node n) {
		Stats s = new Stats();
		for (String r : n.requires) { Node rn = nodes.get(r); if (rn == null) continue; s.reqs.add(rn); s.total++; if (rn.st() == St.DONE) s.met++; }
		return s;
	}

	List<Node> openGates(Node n) {
		List<Node> out = new ArrayList<>();
		for (String r : n.requires) { Node g = nodes.get(r); if (g != null && GATE.contains(g.kind) && g.st() != St.DONE) out.add(g); }
		return out;
	}

	String statusText(Node n) {
		St s = n.st();
		if (s == St.DONE) return n.preview ? "Done (preview)" : "Completed";
		if ("CHECK".equals(n.kind)) return Boolean.TRUE.equals(n.detail.get("computed")) ? "Account check" : "Check in game";
		if ("SPELLBOOK".equals(n.kind)) return s == St.UNKNOWN ? "Spellbook not read" : s == St.READY ? "Switch when needed" : "Not yet available";
		if (s == St.UNKNOWN) return n.sub != null && n.sub.toLowerCase(Locale.ROOT).contains("unknown") ? "Unverified" : n.sub == null ? "Unverified" : n.sub;
		if (s == St.READY) {
			String t = "QUEST_START".equals(n.kind) ? "Start it · finishing not needed" : "CHOICE".equals(n.kind) ? "Either path works" : "Can start";
			return n.preview ? t + " (preview)" : t;
		}
		Stats r = reqStats(n);
		return r.total > 0 ? r.met + " of " + r.total + " met" : n.sub == null ? "Blocked" : n.sub;
	}

	// ------------------------------------------------------------------ graph

	/** The quiet default trail: the dependent with the fewest legs above it (then the planner's order). */
	String primaryDependent(String id) {
		List<String> ds = new ArrayList<>();
		for (String d : dependents.getOrDefault(id, Collections.emptyList())) if (WAYPOINT.contains(nodes.get(d).kind) || d.equals(goalId)) ds.add(d);
		if (ds.isEmpty()) return null;
		ds.sort(Comparator.comparingInt((String d) -> d.equals(goalId) ? 99 : legOf(d)).thenComparingInt(this::ri).thenComparing(Comparator.naturalOrder()));
		return ds.get(0);
	}

	/** The quiet trail from a waypoint up to the summit. */
	List<String> leadsTo(String id) {
		List<String> chain = new ArrayList<>();
		String cur = id;
		int guard = 0;
		while (cur != null && !cur.equals(goalId) && guard++ < 40) { String d = primaryDependent(cur); if (d == null) break; chain.add(d); cur = d; }
		return chain;
	}

	static final class Req { final String id; final boolean met; Req(String id, boolean met) { this.id = id; this.met = met; } }

	/** Start requirements as map ids (skill levels fold into their track), each with its own met state. */
	List<Req> reqList(String id) {
		Track t = track(id);
		List<Req> out = new ArrayList<>();
		if (t != null) { for (String x : t.lockBy) out.add(new Req(x, false)); return out; }
		Node n = nodes.get(id);
		if (n == null) return out;
		Map<String, Boolean> m = new LinkedHashMap<>();
		for (String r : n.requires) {
			Node rn = nodes.get(r);
			if (rn == null) continue;
			String x = "SKILL".equals(rn.kind) ? TRACK + rn.str("skill") : r;
			boolean met = rn.st() == St.DONE;
			m.put(x, m.containsKey(x) ? m.get(x) && met : met);
		}
		for (Map.Entry<String, Boolean> e : m.entrySet()) out.add(new Req(e.getKey(), e.getValue()));
		return out;
	}

	/** A waypoint, everything beneath it, its quiet trail upward and the summit. */
	Set<String> branch(String id) {
		Set<String> b = new LinkedHashSet<>();
		b.add(id);
		Deque<String> todo = new ArrayDeque<>();
		todo.push(id);
		while (!todo.isEmpty()) {
			String x = todo.pop();
			for (Req r : reqList(x)) {
				if (b.contains(r.id)) continue;
				if (r.id.startsWith(TRACK)) { b.add(r.id); todo.push(r.id); continue; }
				Node m = nodes.get(r.id);
				if (m == null) continue;
				if (WAYPOINT.contains(m.kind) || r.id.equals(goalId)) { b.add(r.id); todo.push(r.id); }
				else if ("QUEST_POINTS".equals(m.kind)) for (String q : m.requires) { Node qn = nodes.get(q); if (qn != null && WAYPOINT.contains(qn.kind) && b.add(q)) todo.push(q); }
			}
		}
		Track t = track(id);
		if (t != null) b.addAll(t.gated);
		else b.addAll(leadsTo(id));
		if (goalId != null) b.add(goalId);
		return b;
	}

	static final class BranchStats { final List<String> waypoints = new ArrayList<>(), skills = new ArrayList<>(), now = new ArrayList<>(); }

	BranchStats branchStats(String id, Set<String> set) {
		BranchStats s = new BranchStats();
		for (String x : set) {
			if (x.equals(goalId) || x.equals(id)) continue;
			Track t = track(x);
			if (t != null) { if (!t.done) { s.skills.add(x); if (t.lockBy.isEmpty()) s.now.add(x); } continue; }
			Node n = nodes.get(x);
			if (n == null || n.st() == St.DONE) continue;
			s.waypoints.add(x);
			if (n.st() == St.READY && legOf(x) == 0) s.now.add(x);
		}
		return s;
	}

	/** What can start right now beneath a target: within-reach waypoints and trainable tracks, in planner order. */
	List<String> firstSteps(String id) {
		Set<String> b = branch(id);
		Set<String> up = new LinkedHashSet<>(leadsTo(id));
		List<String> out = new ArrayList<>();
		for (String x : b) {
			if (x.equals(id) || x.equals(goalId) || up.contains(x)) continue;
			Track t = track(x);
			if (t != null) { if (!t.done && t.lockBy.isEmpty()) out.add(x); continue; }
			Node n = nodes.get(x);
			if (n != null && n.st() == St.READY && legOf(x) == 0) out.add(x);
		}
		out.sort(Comparator.comparingInt(x -> { Track t = track(x); return t != null ? t.ri : ri(x); }));
		return out;
	}

	/** Open steps beneath a waypoint (its whole requirement tree, excluding the trail above it). */
	int openBeneath(String id) {
		Set<String> up = new LinkedHashSet<>(leadsTo(id));
		int c = 0;
		for (String x : branch(id)) {
			if (x.equals(id) || x.equals(goalId) || up.contains(x)) continue;
			Track t = track(x);
			if (t != null ? !t.done : nodes.get(x) != null && nodes.get(x).st() != St.DONE) c++;
		}
		return c;
	}

	List<Track> trainableNow() {
		List<Track> out = new ArrayList<>();
		for (Track t : skills) if (!t.done && t.lockBy.isEmpty()) out.add(t);
		return out;
	}

	/** Summit requirements still blocked, including open skill levels. */
	List<Node> holdingBack() {
		List<Node> out = new ArrayList<>();
		if (goal == null) return out;
		for (String r : goal.requires) {
			Node n = nodes.get(r);
			if (n != null && (n.st() == St.BLOCKED || "SKILL".equals(n.kind) && n.st() != St.DONE)) out.add(n);
		}
		return out;
	}

	/** Unverified waypoints in the climb (checks, unread spellbooks, quests whose state was not observed). */
	List<Node> needsChecking() {
		List<Node> out = new ArrayList<>();
		for (String x : closure) { Node n = nodes.get(x); if (n.st() == St.UNKNOWN && WAYPOINT.contains(n.kind) && !x.equals(goalId)) out.add(n); }
		out.sort(Comparator.comparingInt(n -> ri(n.id)));
		return out;
	}

	/** Items a waypoint needs later (bring along), and optional gear. */
	List<Node> supplies(Node n, boolean gear) {
		List<Node> out = new ArrayList<>();
		for (String p : n.prepares) { Node m = nodes.get(p); if (m != null && (gear ? "GEAR".equals(m.kind) : "ITEM".equals(m.kind))) out.add(m); }
		return out;
	}

	List<Node> fights(Node n) {
		for (String p : n.prepares) {
			Node f = nodes.get(p);
			if (f != null && "GROUP".equals(f.kind) && p.startsWith("fights:")) {
				List<Node> out = new ArrayList<>();
				for (String r : f.requires) { Node x = nodes.get(r); if (x != null) out.add(x); }
				return out;
			}
		}
		List<Node> out = new ArrayList<>();
		for (Node x : nodes.values()) if ("FIGHT".equals(x.kind) && n.id.equals(x.str("partOf"))) out.add(x);
		return out;
	}

	List<Node> rewards(Node n) {
		List<Node> out = new ArrayList<>();
		for (String u : n.unlocks) { Node r = nodes.get(u); if (r != null) out.add(r); }
		return out;
	}

	/** How many closure waypoints need this requirement to start. */
	int sharedBy(String id) { return dependents.getOrDefault(id, Collections.emptyList()).size(); }

	/** Item id variants that satisfy one item requirement (any of them counts). */
	static int variants(Node item) {
		Object ids = item.detail.get("itemIds");
		return ids instanceof List ? ((List<?>) ids).size() : 1;
	}

	// ------------------------------------------------------------------ ledger

	enum Filter {
		ALL("All"), REACH("Within reach"), BLOCKED("Blocked"), UNKNOWN("Unverified"), CLOUD("In cloud"), TRAINING("Training"),
		SUPPLIES("Supplies"), DONE("Completed");
		final String label;
		Filter(String label) { this.label = label; }
	}

	static final class Record {
		final String id, go, section, label, sub, type;
		final St st;
		final boolean preview;
		final int leg, order;
		boolean cloud;
		Record(String id, String go, String section, int order, String label, String sub, St st, boolean preview, String type, int leg) {
			this.id = id; this.go = go; this.section = section; this.order = order; this.label = label; this.sub = sub; this.st = st;
			this.preview = preview; this.type = type; this.leg = leg;
		}
	}

	/** Every record a player may look for: open waypoints by leg, training, supplies and the road behind. */
	List<Record> ledger(int charted) {
		List<Record> out = new ArrayList<>();
		for (int k = 0; k < legs.size(); k++) for (String id : legs.get(k)) {
			Node n = nodes.get(id);
			Record r = new Record(id, id, k == 0 ? "Within reach" : "Leg " + ROMAN[Math.min(k + 1, ROMAN.length - 1)], k, n.label, statusText(n),
				n.st(), n.preview, "wp", k);
			r.cloud = k > charted;
			out.add(r);
		}
		for (Track t : skills) if (!t.done || t.preview && t.previewLevel > 0)
			out.add(new Record(t.id, t.id, "Training", 50, title(t.skill), t.done ? "Met in preview" : t.shown + " → " + t.target + (t.locked() ? " · locked" : ""),
				t.done ? St.DONE : t.locked() ? St.BLOCKED : St.READY, t.preview, "skill", -1));
		Set<String> seen = new LinkedHashSet<>();
		for (String x : closure) {
			Node n = nodes.get(x);
			for (String p : n.prepares) {
				Node m = nodes.get(p);
				if (m == null || !seen.add(p) || !("ITEM".equals(m.kind) || "GEAR".equals(m.kind))) continue;
				List<String> fors = new ArrayList<>();
				Object f = m.detail.get("for");
				if (f instanceof List) for (Object o : (List<?>) f) if (closure.contains(String.valueOf(o))) fors.add(String.valueOf(o));
				String go = fors.isEmpty() ? x : fors.get(0);
				List<String> names = new ArrayList<>();
				for (String g : fors) { if (names.size() == 2) break; names.add(name(g)); }
				String fs = names.isEmpty() ? name(x) : String.join(", ", names) + (fors.size() > 2 ? " +" + (fors.size() - 2) : "");
				boolean gear = "GEAR".equals(m.kind);
				out.add(new Record(p, go, "Supplies", 60, m.label, (gear ? "Your choice · " : m.st() == St.DONE ? "In hand · " : m.st() == St.UNKNOWN ? "Unverified · "
					: (m.sub == null ? "Need" : m.sub) + " · ") + "for " + fs, gear ? St.UNKNOWN : m.st(), m.preview, gear ? "gear" : "item", -1));
			}
		}
		for (String id : done) { Node n = nodes.get(id); out.add(new Record(id, id, "Completed", 70, n.label, n.preview ? "Done in preview only" : "Completed", St.DONE, n.preview, "done", -1)); }
		for (Track t : skills) if (t.done && !t.preview) out.add(new Record(t.id, t.id, "Completed", 71, title(t.skill) + " " + t.target, "Level met", St.DONE, false, "done", -1));
		return out;
	}

	static boolean matches(Record r, Filter f) {
		switch (f) {
			// Owner live audit 2026-12-12: the chips count the same waypoints as the sidebar sections that link to them
			// ("Within reach 9" opened a ledger chip of 11, "Needs checking 6" one of 12). Ready skills are counted under
			// Training and unverified items under Supplies, each in its own chip.
			case REACH: return "wp".equals(r.type) && r.leg == 0;
			case BLOCKED: return r.st == St.BLOCKED && ("wp".equals(r.type) || "skill".equals(r.type));
			case UNKNOWN: return r.st == St.UNKNOWN && "wp".equals(r.type);
			case CLOUD: return r.cloud;
			case TRAINING: return "skill".equals(r.type);
			case SUPPLIES: return "item".equals(r.type) || "gear".equals(r.type);
			case DONE: return "done".equals(r.type);
			default: return true;
		}
	}

	static boolean matches(Record r, String query) {
		if (query == null || query.trim().isEmpty()) return true;
		String q = fold(query.trim());
		return fold(r.label).contains(q) || fold(r.sub).contains(q);
	}

	static String fold(String s) {
		return s == null ? "" : java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
	}
}
