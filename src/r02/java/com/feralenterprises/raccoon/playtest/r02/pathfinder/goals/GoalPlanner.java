package com.feralenterprises.raccoon.playtest.r02.pathfinder.goals;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Builds the branching progression map for one goal against one account.
 *
 * <p>The map is a layered graph: the goal sits on the top row, every prerequisite below what needs it. Node status is
 * DONE (evidence shows it is complete or owned), READY (actionable now), BLOCKED (a prerequisite is missing) or UNKNOWN
 * (evidence is insufficient). Missing evidence never becomes zero or complete. Alternatives (OR requirements, diary
 * tasks with two ways, boost versus train, banked supplies versus training methods, extra quests for quest points) are
 * reported as options for the player to choose; the planner never forces one route.
 *
 * <p>Output is plain maps and lists (see {@link Json#write}); all XP values are exact integer tenths.
 */
public final class GoalPlanner {
	public static final String DONE = "DONE", READY = "READY", BLOCKED = "BLOCKED", UNKNOWN = "UNKNOWN";
	private static final int MAX_LEVEL = 99;
	private static final long[] XP_FOR_LEVEL = new long[127];

	static {
		// RuneLite Experience table (BSD-2-Clause): xp for level n = floor(sum_{l<n} floor(l + 300 * 2^(l/7)) / 4).
		long points = 0;
		for (int level = 1; level <= 126; level++) {
			XP_FOR_LEVEL[level] = points / 4;
			points += (long) ((double) level + 300.0 * Math.pow(2.0, (double) level / 7.0));
		}
	}

	public static long xpForLevel(int level) {
		return XP_FOR_LEVEL[Math.max(1, Math.min(126, level))];
	}

	public static int levelForXp(long xp) {
		int l = 1;
		while (l < MAX_LEVEL && XP_FOR_LEVEL[l + 1] <= xp) l++;
		return l;
	}

	private final Knowledge k;

	public GoalPlanner(Knowledge k) {
		this.k = k;
	}

	/** Goals the planner can map: every quest, miniquest and diary tier, plus composite goals. */
	public List<Map<String, Object>> goals() {
		List<Map<String, Object>> out = new ArrayList<>();
		out.add(goalEntry("GOAL:GRANDMASTER_QUESTS", "All grandmaster quests", "COMPOSITE", "GRANDMASTER"));
		out.add(goalEntry("GOAL:QUEST_CAPE", "Every quest (quest cape)", "COMPOSITE", null));
		for (Knowledge.Node n : k.nodes.values())
			if (n.isQuest() || n.isMiniquest() || n.isDiary()) out.add(goalEntry(n.id, n.name, n.type, n.difficulty));
		return out;
	}

	private static Map<String, Object> goalEntry(String id, String name, String type, String difficulty) {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("id", id);
		m.put("name", name);
		m.put("type", type);
		m.put("difficulty", difficulty);
		return m;
	}

	// ------------------------------------------------------------------ graph building

	/** A map node under construction. Requirements are node ids; an alternative group holds one id list per option. */
	private static final class N {
		final String id, kind;
		String label, status, sub;
		final List<String> requires = new ArrayList<>();
		final List<List<String>> alternatives = new ArrayList<>();
		final List<String> alternativeLabels = new ArrayList<>();
		final Map<String, Object> detail = new LinkedHashMap<>();
		int layer;
		double order;

		N(String id, String kind, String label) {
			this.id = id;
			this.kind = kind;
			this.label = label;
		}
	}

	private final class Build {
		final Account a;
		final Map<String, N> nodes = new LinkedHashMap<>();
		/** skill -> required level -> requiring node ids, with the requirement's boost flag. */
		final Map<String, TreeMap<Integer, List<Object[]>>> skillNeeds = new TreeMap<>();
		final Set<String> expanding = new HashSet<>();

		Build(Account a) {
			this.a = a;
		}

		N add(N n) {
			nodes.put(n.id, n);
			return n;
		}

		/** Node for a quest or miniquest that must be finished. Expands prerequisites only while it is not done. */
		String quest(String qid) {
			String id = "quest:" + qid;
			if (nodes.containsKey(id) || expanding.contains(id)) return id;
			Knowledge.Node kn = k.nodes.get(qid);
			N n = new N(id, kn != null && kn.isMiniquest() ? "MINIQUEST" : "QUEST", kn == null ? qid : kn.name);
			add(n);
			String st = a.questState(qid);
			n.detail.put("questId", qid);
			n.detail.put("questState", st);
			if (kn != null) {
				n.detail.put("difficulty", kn.difficulty);
				n.detail.put("membership", kn.type);
				n.detail.put("questPoints", kn.questPointReward);
				n.detail.put("source", kn.sourceFile);
			}
			if ("FINISHED".equals(st) || kn == null) return id;
			expanding.add(id);
			reqs(n, kn.requires);
			expanding.remove(id);
			return id;
		}

		/** A quest that only needs to be started. Quest Helper does not separate start requirements from the rest. */
		String questStart(String qid) {
			String id = "start:" + qid;
			if (nodes.containsKey(id)) return id;
			Knowledge.Node kn = k.nodes.get(qid);
			N n = add(new N(id, "QUEST_START", "Start " + (kn == null ? qid : kn.name)));
			n.detail.put("questId", qid);
			n.detail.put("questState", a.questState(qid));
			n.detail.put("note", "Needs the quest started, not finished. The source lists the quest's requirements together, so check its start requirements before relying on this step.");
			return id;
		}

		void reqs(N n, List<Knowledge.Req> rs) {
			for (Knowledge.Req r : rs) {
				String rid = req(n, r);
				if (rid != null && !n.requires.contains(rid)) n.requires.add(rid);
			}
		}

		/** Returns the node id a requirement maps to (creating it), or null when it is recorded only as a skill need. */
		@SuppressWarnings("unchecked")
		String req(N owner, Knowledge.Req r) {
			switch (r.kind) {
				case "quest":
					return "FINISHED".equals(r.state) ? quest(r.quest) : questStart(r.quest);
				case "skill":
					skillNeeds.computeIfAbsent(r.skill, s -> new TreeMap<>())
						.computeIfAbsent(r.level, l -> new ArrayList<>()).add(new Object[]{owner.id, r.boostable});
					return "skill:" + r.skill + ":" + r.level;
				case "questPoints": {
					String id = "qp:" + r.points;
					if (!nodes.containsKey(id)) {
						N n = add(new N(id, "QUEST_POINTS", r.points + " quest points"));
						n.detail.put("need", r.points);
					}
					((List<String>) nodes.get(id).detail.computeIfAbsent("for", x -> new ArrayList<String>())).add(owner.id);
					return id;
				}
				case "combatLevel": {
					String id = "combat:" + r.level;
					if (!nodes.containsKey(id)) {
						N n = add(new N(id, "COMBAT", "Combat level " + r.level));
						n.detail.put("need", r.level);
					}
					return id;
				}
				case "item": {
					String key = r.itemIds.isEmpty() ? "name:" + r.name : r.itemIds.toString().replace(" ", "");
					String id = "item:" + key + ":" + r.quantity;
					if (!nodes.containsKey(id)) {
						N n = add(new N(id, r.itemIds.isEmpty() ? "CHECK" : "ITEM", (r.quantity > 1 ? r.quantity + " × " : "") + r.name));
						n.detail.put("name", r.name);
						n.detail.put("quantity", r.quantity);
						n.detail.put("itemIds", r.itemIds);
						n.detail.put("consumed", r.consumed);
						if (r.collection != null) n.detail.put("collection", r.collection);
					}
					return id;
				}
				case "any":
				case "all": {
					String id = "choice:" + owner.id + ":" + (r.name == null ? owner.requires.size() : r.name);
					N n = add(new N(id, "CHOICE", r.name == null ? ("any".equals(r.kind) ? "One of these" : "All of these") : r.name));
					n.detail.put("logic", "any".equals(r.kind) ? "ANY" : "ALL");
					if ("any".equals(r.kind)) {
						for (Knowledge.Req sub : r.of) {
							String sid = req(n, sub);
							n.alternatives.add(sid == null ? new ArrayList<>() : new ArrayList<>(Collections.singletonList(sid)));
							n.alternativeLabels.add(describe(sub));
						}
					} else reqs(n, r.of);
					return id;
				}
				default: {
					String text = checkLabel(r.text);
					String id = "check:" + text;
					if (!nodes.containsKey(id)) {
						N n = add(new N(id, "CHECK", text));
						n.detail.put("note", "This requirement cannot be read from account evidence yet. Check it in game.");
						n.detail.put("source", r.sourceFile + (r.sourceLine == null ? "" : ":" + r.sourceLine));
					}
					return id;
				}
			}
		}

		String diaryTier(String did) {
			String id = "diary:" + did;
			if (nodes.containsKey(id)) return id;
			Knowledge.Node kn = k.nodes.get(did);
			N n = add(new N(id, "DIARY_TIER", kn.name));
			n.detail.put("diaryId", did);
			n.detail.put("complete", a.diaryComplete(did));
			n.detail.put("source", kn.sourceFile);
			if (Boolean.TRUE.equals(a.diaryComplete(did))) return id;
			reqs(n, kn.requires);
			for (Knowledge.Task t : kn.tasks) {
				String tid = "task:" + did + ":" + t.title;
				N tn = add(new N(tid, "DIARY_TASK", t.title));
				tn.detail.put("diaryId", did);
				if (t.alternatives.size() == 1) reqs(tn, t.alternatives.get(0));
				else {
					for (List<Knowledge.Req> alt : t.alternatives) {
						List<String> ids = new ArrayList<>();
						for (Knowledge.Req r : alt) {
							String rid = req(tn, r);
							if (rid != null && !ids.contains(rid)) ids.add(rid);
						}
						tn.alternatives.add(ids);
						tn.alternativeLabels.add("Way " + (tn.alternatives.size()));
					}
				}
				n.requires.add(tid);
			}
			return id;
		}
	}

	/** Readable label for an unclassified requirement: joins split string literals and turns class names into words. */
	static String checkLabel(String raw) {
		if (raw == null || raw.isEmpty()) return "Check requirement";
		String t = raw.replaceAll("\"\\s*\\+\\s*\"", "").replace("\\'", "'").trim();
		if (t.matches("[A-Z][A-Za-z0-9]+")) {
			t = t.replaceAll("Requirement$", "").replaceAll("([a-z0-9])([A-Z])", "$1 $2");
			t = t.isEmpty() ? "Check requirement" : t.charAt(0) + t.substring(1).toLowerCase();
		}
		return t;
	}

	private static String describe(Knowledge.Req r) {
		switch (r.kind) {
			case "quest": return ("FINISHED".equals(r.state) ? "" : "Start ") + r.quest;
			case "skill": return r.level + " " + r.skill;
			case "questPoints": return r.points + " quest points";
			case "item": return r.name;
			default: return r.text == null ? r.kind : r.text;
		}
	}

	// ------------------------------------------------------------------ planning

	/** Plan options: {@code spicyStew} allows Quest Helper's spicy-stew boost floor; {@code showCompleted} keeps done quests. */
	public Map<String, Object> plan(String goalId, Account a, boolean spicyStew) {
		Build b = new Build(a);
		N goal;
		if (goalId.equals("GOAL:GRANDMASTER_QUESTS") || goalId.equals("GOAL:QUEST_CAPE")) {
			boolean gm = goalId.equals("GOAL:GRANDMASTER_QUESTS");
			goal = b.add(new N(goalId, "GOAL", gm ? "All grandmaster quests" : "Every quest"));
			for (Knowledge.Node kn : k.nodes.values())
				if (kn.isQuest() && (!gm || "GRANDMASTER".equals(kn.difficulty))) goal.requires.add(b.quest(kn.id));
		} else {
			Knowledge.Node kn = k.nodes.get(goalId);
			if (kn == null) throw new IllegalArgumentException("unknown goal " + goalId);
			String id = kn.isDiary() ? b.diaryTier(goalId) : b.quest(goalId);
			goal = b.nodes.get(id);
		}
		addSkillMilestones(b, spicyStew);
		Ledger ledger = new Ledger(a);
		Map<String, Map<String, Object>> banked = new TreeMap<>();
		for (Map.Entry<String, TreeMap<Integer, List<Object[]>>> e : b.skillNeeds.entrySet()) {
			String skill = e.getKey();
			Integer have = a.levels.get(skill);
			int top = e.getValue().lastKey();
			if (have == null || have >= top || !k.recipes.containsKey(skill)) continue;
			long fromXp = a.xp.containsKey(skill) ? a.xp.get(skill) : xpForLevel(have);
			banked.put(skill, bankedXp(skill, have, fromXp, xpForLevel(top), ledger));
		}
		for (N n : new ArrayList<>(b.nodes.values())) if ("SKILL".equals(n.kind)) skillDetail(b, n, banked, spicyStew);
		evaluate(b);
		for (N n : b.nodes.values()) if ("QUEST_POINTS".equals(n.kind)) questPointOptions(b, n, goal);
		layout(b, goal);
		return output(b, goal, a);
	}

	/** One node per distinct (skill, level) required; each milestone requires the previous one for the same skill. */
	private void addSkillMilestones(Build b, boolean spicyStew) {
		for (Map.Entry<String, TreeMap<Integer, List<Object[]>>> e : b.skillNeeds.entrySet()) {
			String skill = e.getKey();
			String prev = null;
			for (Map.Entry<Integer, List<Object[]>> lv : e.getValue().entrySet()) {
				String id = "skill:" + skill + ":" + lv.getKey();
				N n = b.add(new N(id, "SKILL", lv.getKey() + " " + title(skill)));
				n.detail.put("skill", skill);
				n.detail.put("level", lv.getKey());
				Boolean anyBoost = null;
				boolean allBoostable = true;
				List<String> forIds = new ArrayList<>();
				for (Object[] o : lv.getValue()) {
					if (!forIds.contains((String) o[0])) forIds.add((String) o[0]);
					Boolean bo = (Boolean) o[1];
					if (!Boolean.TRUE.equals(bo)) allBoostable = false;
					if (bo != null) anyBoost = anyBoost == null ? bo : anyBoost || bo;
				}
				n.detail.put("for", forIds);
				// Boosting counts only when every requirement for this level allows it.
				n.detail.put("boostable", allBoostable ? Boolean.TRUE : anyBoost == null ? null : Boolean.FALSE);
				if (prev != null) n.requires.add(prev);
				else {
					// The first milestone carries any quest gate on training the skill at all.
					Map<String, Object> unlock = k.skillUnlocks.get(skill);
					if (unlock != null) {
						if (unlock.get("requiresQuest") != null) {
							Integer have = b.a.levels.get(skill);
							if (have == null || have < lv.getKey()) n.requires.add(b.quest((String) unlock.get("requiresQuest")));
							n.detail.put("unlock", unlock.get("text"));
						}
						if (unlock.get("routeNote") != null) n.detail.put("routeNote", unlock.get("routeNote"));
						n.detail.put("unlockSource", unlock.get("source"));
					}
				}
				prev = id;
			}
		}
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

	/**
	 * One stock ledger for the whole plan, so bank supplies counted toward one skill are not counted again for another.
	 * Quantities are in tenths of an item to keep fractional secondaries exact.
	 */
	private static final class Ledger {
		final Map<Integer, Long> tenths;
		final boolean known, complete;

		Ledger(Account a) {
			known = a.bank != null;
			complete = a.bankComplete;
			tenths = new TreeMap<>();
			if (a.bank != null) for (Map.Entry<Integer, Long> e : a.bank.entrySet()) tenths.merge(e.getKey(), e.getValue() * 10, Long::sum);
		}
	}

	private void skillDetail(Build b, N n, Map<String, Map<String, Object>> bankedBySkill, boolean spicyStew) {
		String skill = (String) n.detail.get("skill");
		int target = (Integer) n.detail.get("level");
		Integer have = b.a.levels.get(skill);
		Long xp = b.a.xp.get(skill);
		n.detail.put("haveLevel", have);
		n.detail.put("haveXp", xp);
		if (have == null) {
			n.status = UNKNOWN;
			n.sub = "Level unknown";
			return;
		}
		if (have >= target) {
			n.status = DONE;
			n.sub = "Level " + have;
			return;
		}
		n.status = READY;
		long fromXp = xp != null ? xp : xpForLevel(have);
		long needXp = xpForLevel(target) - fromXp;
		n.detail.put("xpNeeded", needXp);
		n.detail.put("xpNeededIsUpperBound", xp == null);
		n.sub = "Level " + have + " → " + target;
		List<Map<String, Object>> options = new ArrayList<>();
		// Option: boost, only where every requirement at this level allows it.
		Object boostable = n.detail.get("boostable");
		int boost = k.highestBoost(skill, have, spicyStew);
		Map<String, Object> bo = option("boost", "Boost");
		if (Boolean.TRUE.equals(boostable)) {
			bo.put("available", target - have <= boost);
			bo.put("text", target - have <= boost
				? "Boost +" + (target - have) + " (Quest Helper lists up to +" + boost + " for " + title(skill) + ")"
				: "A boost of up to +" + boost + " is listed; " + (target - have - boost) + " more levels must be trained first");
		} else {
			bo.put("available", false);
			bo.put("text", boostable == null ? "The source does not mark this requirement as boostable" : "Cannot be boosted for this requirement");
		}
		options.add(bo);
		// Option: banked supplies.
		if (bankedBySkill.containsKey(skill)) {
			// Computed once per skill toward its highest milestone, so supplies are never counted twice.
			Map<String, Object> banked = new LinkedHashMap<>(bankedBySkill.get(skill));
			if (banked.containsKey("reachesLevel")) banked.put("coversGap", (Integer) banked.get("reachesLevel") >= target);
			options.add(banked);
		}
		// Option: training methods available now and those unlocked along the way.
		List<Knowledge.Method> ms = k.methods.getOrDefault(skill, Collections.emptyList());
		Map<String, Object> train = option("train", "Train");
		if (ms.isEmpty()) {
			train.put("text", "Train " + title(skill) + " through combat or activities; the method source lists none for this skill");
			train.put("methods", new ArrayList<>());
		} else {
			List<Knowledge.Method> now = new ArrayList<>(), later = new ArrayList<>();
			for (Knowledge.Method m : ms) {
				if (m.level <= have) now.add(m);
				else if (m.level < target) later.add(m);
			}
			Comparator<Knowledge.Method> byXp = Comparator.comparingLong((Knowledge.Method m) -> -m.xpTenths).thenComparing(m -> m.id);
			now.sort(byXp);
			later.sort(Comparator.comparingInt((Knowledge.Method m) -> m.level).thenComparing(byXp));
			List<Map<String, Object>> list = new ArrayList<>();
			for (Knowledge.Method m : now.subList(0, Math.min(6, now.size()))) list.add(method(m, needXp, true));
			for (Knowledge.Method m : later.subList(0, Math.min(4, later.size()))) list.add(method(m, needXp, false));
			train.put("text", now.size() + " methods available at level " + have + "; " + later.size() + " unlock before " + target);
			train.put("methods", list);
			train.put("note", "Ordered by XP per action. Rates per hour, AFK suitability and costs are not in the source; slower or AFK methods remain valid choices.");
		}
		options.add(train);
		n.detail.put("options", options);
	}

	private static Map<String, Object> option(String id, String label) {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("id", id);
		m.put("label", label);
		return m;
	}

	private static Map<String, Object> method(Knowledge.Method m, long needXpTenths, boolean availableNow) {
		Map<String, Object> o = new LinkedHashMap<>();
		o.put("id", m.id);
		o.put("name", m.name);
		o.put("level", m.level);
		o.put("xpTenths", m.xpTenths);
		o.put("availableNow", availableNow);
		o.put("actionsForWholeGap", m.xpTenths <= 0 ? null : (needXpTenths * 10 + m.xpTenths - 1) / m.xpTenths);
		return o;
	}

	/**
	 * XP the bank can supply toward the target, using recipes usable at the level reached so far. Each input group is
	 * valued by its best recipe chain (e.g. herb to unfinished potion to potion), outputs feed later recipes, and every
	 * consumed item is debited from the plan-wide ledger. Stops once the target is reached so remaining supplies are kept.
	 */
	private Map<String, Object> bankedXp(String skill, int have, long fromXp, long targetXp, Ledger ledger) {
		Map<String, Object> o = option("bank", "Use bank supplies");
		if (!ledger.known) {
			o.put("available", null);
			o.put("text", "No bank evidence yet; open the bank in game so supplies can be counted");
			return o;
		}
		List<Knowledge.Recipe> rs = k.recipes.get(skill);
		Map<Integer, List<Knowledge.Recipe>> byInput = new HashMap<>();
		for (Knowledge.Recipe r : rs) if (!r.secondariesCustom && !r.rng) for (int id : r.inputIds) byInput.computeIfAbsent(id, x -> new ArrayList<>()).add(r);
		long gained = 0;
		int level = have;
		Map<String, long[]> used = new TreeMap<>();
		boolean progress = true;
		int guard = 0;
		while (progress && fromXp * 10 + gained < targetXp * 10 && guard++ < 64) {
			progress = false;
			Map<String, Long> memo = new HashMap<>();
			// Choose the stocked input with the best chain value at the current level.
			Knowledge.Recipe best = null;
			int bestInput = -1;
			long bestValue = 0;
			for (Map.Entry<Integer, Long> e : ledger.tenths.entrySet()) {
				if (e.getValue() < 10 || !byInput.containsKey(e.getKey())) continue;
				for (Knowledge.Recipe r : byInput.get(e.getKey())) {
					if (r.level > level || !secondariesAvailable(r, ledger, 1)) continue;
					long v = r.xpTenths + chainValue(r, level, byInput, memo, 0);
					if (v > bestValue || (v == bestValue && best != null && (r.id.compareTo(best.id) < 0))) {
						best = r;
						bestInput = e.getKey();
						bestValue = v;
					}
				}
			}
			if (best == null) break;
			long units = ledger.tenths.get(bestInput) / 10;
			for (Map.Entry<Integer, Long> s : best.secondaries.entrySet())
				units = Math.min(units, ledger.tenths.getOrDefault(s.getKey(), 0L) / Math.max(1, s.getValue()));
			if (best.xpTenths > 0) {
				long remaining = targetXp * 10 - (fromXp * 10 + gained);
				units = Math.min(units, (remaining + best.xpTenths - 1) / best.xpTenths);
			}
			if (units <= 0) break;
			ledger.tenths.merge(bestInput, -units * 10, Long::sum);
			for (Map.Entry<Integer, Long> s : best.secondaries.entrySet()) ledger.tenths.merge(s.getKey(), -units * s.getValue(), Long::sum);
			Integer out = best.outputId;
			if (out != null) ledger.tenths.merge(out, units * 10, Long::sum);
			gained += units * best.xpTenths;
			long[] u = used.computeIfAbsent(best.id + "|" + best.name + "|" + bestInput, x -> new long[2]);
			u[0] += units;
			u[1] += units * best.xpTenths;
			level = levelForXp((fromXp * 10 + gained) / 10);
			progress = true;
		}
		List<Map<String, Object>> list = new ArrayList<>();
		for (Map.Entry<String, long[]> e : used.entrySet()) {
			String[] p = e.getKey().split("\\|");
			Map<String, Object> m = new LinkedHashMap<>();
			m.put("recipe", p[0]);
			m.put("name", p[1]);
			m.put("inputItemId", Integer.parseInt(p[2]));
			m.put("actions", e.getValue()[0]);
			m.put("xpTenths", e.getValue()[1]);
			list.add(m);
		}
		long reach = (fromXp * 10 + gained) / 10;
		o.put("available", gained > 0);
		o.put("xpTenths", gained);
		o.put("reachesLevel", levelForXp(reach));
		o.put("coversGap", reach >= targetXp);
		o.put("uses", list);
		o.put("text", gained == 0 ? "No usable " + title(skill) + " supplies found in the bank"
			: "Bank supplies give " + fmtTenths(gained) + " XP, reaching level " + levelForXp(reach) + (reach >= targetXp ? " (enough)" : ""));
		o.put("note", "Supplies counted here are reserved and not counted again for other skills in this plan. Random-outcome and custom-secondary recipes are excluded."
			+ (ledger.complete ? "" : " The bank evidence is not current, so these supplies may have changed since it was seen."));
		return o;
	}

	private boolean secondariesAvailable(Knowledge.Recipe r, Ledger l, long units) {
		for (Map.Entry<Integer, Long> s : r.secondaries.entrySet())
			if (l.tenths.getOrDefault(s.getKey(), 0L) < s.getValue() * units) return false;
		return true;
	}

	private long chainValue(Knowledge.Recipe r, int level, Map<Integer, List<Knowledge.Recipe>> byInput, Map<String, Long> memo, int depth) {
		Integer out = r.outputId;
		if (out == null || depth > 4 || !byInput.containsKey(out)) return 0;
		String key = out + "@" + level;
		Long m = memo.get(key);
		if (m != null) return m;
		long best = 0;
		for (Knowledge.Recipe x : byInput.get(out)) if (x.level <= level) best = Math.max(best, x.xpTenths + chainValue(x, level, byInput, memo, depth + 1));
		memo.put(key, best);
		return best;
	}

	static String fmtTenths(long t) {
		return t % 10 == 0 ? String.format("%,d", t / 10) : String.format("%,d.%d", t / 10, t % 10);
	}

	// ------------------------------------------------------------------ status

	private void evaluate(Build b) {
		Map<String, String> memo = new HashMap<>();
		for (N n : b.nodes.values()) status(b, n, memo, new HashSet<>());
	}

	private String status(Build b, N n, Map<String, String> memo, Set<String> stack) {
		if (n.status != null && memo.containsKey(n.id)) return n.status;
		if (stack.contains(n.id)) return UNKNOWN;
		stack.add(n.id);
		String s;
		switch (n.kind) {
			case "SKILL":
				s = n.status;
				if (READY.equals(s)) for (String r : n.requires) {
					N rn = b.nodes.get(r);
					// A lower milestone of the same skill can be trained through; a quest gate blocks training.
					if (!"SKILL".equals(rn.kind) && !DONE.equals(status(b, rn, memo, stack))) { s = BLOCKED; n.sub = "Needs " + rn.label + " first"; }
				}
				break;
			case "QUEST":
			case "MINIQUEST": {
				String st = (String) n.detail.get("questState");
				if ("FINISHED".equals(st)) { s = DONE; n.sub = "Completed"; break; }
				if (st == null) { s = UNKNOWN; n.sub = "Quest state unknown"; break; }
				s = combine(b, n, memo, stack);
				n.sub = "IN_PROGRESS".equals(st) ? "In progress" : READY.equals(s) ? "Ready to start" : "Not started";
				break;
			}
			case "QUEST_START": {
				String st = (String) n.detail.get("questState");
				s = st == null ? UNKNOWN : "NOT_STARTED".equals(st) ? READY : DONE;
				n.sub = st == null ? "Quest state unknown" : "NOT_STARTED".equals(st) ? "Not started" : "Started";
				break;
			}
			case "QUEST_POINTS": {
				Integer have = b.a.questPoints(k);
				int need = (Integer) n.detail.get("need");
				n.detail.put("have", have);
				s = have == null ? UNKNOWN : have >= need ? DONE : BLOCKED;
				n.sub = have == null ? "Quest points unknown" : have + " / " + need;
				break;
			}
			case "COMBAT": {
				Integer have = b.a.combatLevel;
				int need = (Integer) n.detail.get("need");
				s = have == null ? UNKNOWN : have >= need ? DONE : READY;
				n.sub = have == null ? "Combat level unknown" : have + " / " + need;
				break;
			}
			case "ITEM": {
				@SuppressWarnings("unchecked") List<Integer> ids = (List<Integer>) n.detail.get("itemIds");
				long need = (Long) n.detail.get("quantity");
				Long have = b.a.owned(ids);
				n.detail.put("owned", have);
				if (have != null && have >= need) { s = DONE; n.sub = "Owned " + have; }
				else if (have != null && b.a.bankComplete && b.a.carriedComplete) { s = READY; n.sub = "Missing " + (need - have); }
				else { s = UNKNOWN; n.sub = have == null ? "No bank evidence" : "Not seen (" + have + " seen)"; }
				break;
			}
			case "CHECK":
				s = UNKNOWN;
				n.sub = "Check in game";
				break;
			case "CHOICE": {
				if ("ALL".equals(n.detail.get("logic"))) { s = combine(b, n, memo, stack); break; }
				s = bestAlternative(b, n, memo, stack);
				break;
			}
			case "DIARY_TASK": {
				Boolean tier = b.a.diaryComplete((String) n.detail.get("diaryId"));
				if (Boolean.TRUE.equals(tier)) { s = DONE; break; }
				s = n.alternatives.isEmpty() ? combine(b, n, memo, stack) : bestAlternative(b, n, memo, stack);
				if (tier == null && DONE.equals(s)) s = UNKNOWN;
				n.sub = DONE.equals(s) ? "Requirements met" : READY.equals(s) ? "Can do now" : UNKNOWN.equals(s) ? "Needs evidence" : "Missing requirements";
				if (READY.equals(s) && tier == null) n.sub = "Requirements met; task completion unknown";
				// Meeting a task's requirements does not complete it: only tier evidence marks it done.
				if (DONE.equals(s)) s = READY;
				break;
			}
			case "DIARY_TIER": {
				Boolean c = (Boolean) n.detail.get("complete");
				if (Boolean.TRUE.equals(c)) { s = DONE; n.sub = "Completed"; break; }
				s = combine(b, n, memo, stack);
				if (c == null) n.sub = "Completion unknown";
				else n.sub = READY.equals(s) ? "All tasks can be done now" : "Tasks need requirements";
				break;
			}
			default:
				s = combine(b, n, memo, stack);
		}
		n.status = s;
		memo.put(n.id, s);
		stack.remove(n.id);
		return s;
	}

	/** All requirements: DONE when all done; READY when the only unmet ones are actionable now; else BLOCKED or UNKNOWN. */
	private String combine(Build b, N n, Map<String, String> memo, Set<String> stack) {
		boolean allDone = true, anyBlocked = false, anyUnknown = false;
		for (String r : n.requires) {
			String rs = status(b, b.nodes.get(r), memo, stack);
			if (DONE.equals(rs)) continue;
			allDone = false;
			if (UNKNOWN.equals(rs)) anyUnknown = true;
			else anyBlocked = true;
		}
		if (allDone) return "GOAL".equals(n.kind) || "DIARY_TIER".equals(n.kind) || "CHOICE".equals(n.kind) ? DONE : READY;
		if (anyBlocked) return BLOCKED;
		return anyUnknown ? UNKNOWN : BLOCKED;
	}

	private String bestAlternative(Build b, N n, Map<String, String> memo, Set<String> stack) {
		String best = null;
		int bestRank = 99;
		List<String> perOption = new ArrayList<>();
		for (List<String> opt : n.alternatives) {
			String os = DONE;
			for (String r : opt) {
				String rs = status(b, b.nodes.get(r), memo, stack);
				if (rank(rs) > rank(os)) os = rs;
			}
			perOption.add(os);
			if (rank(os) < bestRank) { bestRank = rank(os); best = os; }
		}
		n.detail.put("optionStatus", perOption);
		if (best == null) return UNKNOWN;
		if ("CHOICE".equals(n.kind)) return DONE.equals(best) ? DONE : READY.equals(best) ? READY : best;
		return DONE.equals(best) ? DONE : best;
	}

	private static int rank(String s) {
		return DONE.equals(s) ? 0 : READY.equals(s) ? 1 : UNKNOWN.equals(s) ? 2 : 3;
	}

	/** Extra quests that would close a quest-point gap, after the quests already in this plan are counted. */
	private void questPointOptions(Build b, N n, N goal) {
		int need = (Integer) n.detail.get("need");
		Integer have = b.a.questPoints(k);
		Set<String> inPlan = new TreeSet<>();
		int planned = 0;
		@SuppressWarnings("unchecked") List<String> forIds = (List<String>) n.detail.get("for");
		Set<String> under = new HashSet<>();
		for (String f : forIds) collectRequires(b, f, under);
		for (String id : under) {
			N q = b.nodes.get(id);
			if (q != null && ("QUEST".equals(q.kind)) && !DONE.equals(q.status) && !forIds.contains(id)) {
				inPlan.add((String) q.detail.get("questId"));
				planned += (Integer) q.detail.get("questPoints");
			}
		}
		n.detail.put("plannedFromRequiredQuests", planned);
		if (have == null) {
			n.detail.put("options", new ArrayList<>());
			n.detail.put("text", "Quest points need complete quest evidence. The required quests below add " + planned + ".");
			return;
		}
		int shortBy = Math.max(0, need - have - planned);
		n.detail.put("shortAfterRequiredQuests", shortBy);
		List<Map<String, Object>> cands = new ArrayList<>();
		if (shortBy > 0) {
			for (Knowledge.Node q : k.nodes.values()) {
				if (!q.isQuest() || inPlan.contains(q.id) || q.questPointReward <= 0) continue;
				if (forIds.contains("quest:" + q.id) || "FINISHED".equals(b.a.questState(q.id))) continue;
				if (Boolean.FALSE.equals(b.a.members) && "P2P".equals(q.type)) continue;
				int unmet = 0;
				for (Knowledge.Req r : q.requires) if (!met(b.a, r)) unmet++;
				Map<String, Object> c = new LinkedHashMap<>();
				c.put("questId", q.id);
				c.put("name", q.name);
				c.put("questPoints", q.questPointReward);
				c.put("unmetRequirements", unmet);
				c.put("difficulty", q.difficulty);
				cands.add(c);
			}
			cands.sort(Comparator.comparingInt((Map<String, Object> c) -> (Integer) c.get("unmetRequirements"))
				.thenComparingInt(c -> -(Integer) c.get("questPoints")).thenComparing(c -> (String) c.get("questId")));
		}
		n.detail.put("options", cands.subList(0, Math.min(15, cands.size())));
		n.detail.put("text", shortBy == 0
			? "The required quests in this plan bring you to " + (have + planned) + " quest points, enough for " + need + "."
			: "After the required quests you will have " + (have + planned) + "; " + shortBy + " more quest points are needed. Pick any quests from the options.");
		if (BLOCKED.equals(n.status) && shortBy == 0) n.sub = have + " / " + need + " (reached by the required quests)";
	}

	private void collectRequires(Build b, String id, Set<String> out) {
		N n = b.nodes.get(id);
		if (n == null) return;
		for (String r : n.requires) if (out.add(r)) collectRequires(b, r, out);
		for (List<String> alt : n.alternatives) for (String r : alt) if (out.add(r)) collectRequires(b, r, out);
	}

	private boolean met(Account a, Knowledge.Req r) {
		switch (r.kind) {
			case "quest": return "FINISHED".equals(a.questState(r.quest)) || (!"FINISHED".equals(r.state) && "IN_PROGRESS".equals(a.questState(r.quest)));
			case "skill": { Integer l = a.levels.get(r.skill); return l != null && l >= r.level; }
			case "questPoints": { Integer q = a.questPoints(k); return q != null && q >= r.points; }
			default: return true;
		}
	}

	// ------------------------------------------------------------------ layout

	/** Layer 0 holds nodes with no requirements; each node sits one row above its highest requirement; the goal is on top. */
	private void layout(Build b, N goal) {
		Map<String, Integer> memo = new HashMap<>();
		for (N n : b.nodes.values()) n.layer = layer(b, n, memo, new HashSet<>());
		int top = 0;
		for (N n : b.nodes.values()) top = Math.max(top, n.layer);
		goal.layer = Math.max(goal.layer, top);
		// Order within rows: start by id, then two sweeps by the mean position of connected nodes.
		Map<Integer, List<N>> rows = new TreeMap<>();
		for (N n : b.nodes.values()) rows.computeIfAbsent(n.layer, x -> new ArrayList<>()).add(n);
		for (List<N> row : rows.values()) {
			row.sort(Comparator.comparing((N n) -> n.kind).thenComparing(n -> n.id));
			for (int i = 0; i < row.size(); i++) row.get(i).order = i;
		}
		for (int sweep = 0; sweep < 2; sweep++) {
			for (List<N> row : rows.values()) {
				Map<String, Double> bary = new HashMap<>();
				for (N n : row) {
					double sum = 0;
					int c = 0;
					for (String r : allReqs(n)) { N rn = b.nodes.get(r); if (rn != null) { sum += rn.order; c++; } }
					bary.put(n.id, c == 0 ? n.order : sum / c);
				}
				row.sort(Comparator.comparingDouble((N n) -> bary.get(n.id)).thenComparing(n -> n.id));
				for (int i = 0; i < row.size(); i++) row.get(i).order = i;
			}
		}
	}

	private static List<String> allReqs(N n) {
		List<String> l = new ArrayList<>(n.requires);
		for (List<String> alt : n.alternatives) for (String r : alt) if (!l.contains(r)) l.add(r);
		return l;
	}

	private int layer(Build b, N n, Map<String, Integer> memo, Set<String> stack) {
		Integer m = memo.get(n.id);
		if (m != null) return m;
		if (!stack.add(n.id)) return 0;
		int l = 0;
		for (String r : allReqs(n)) { N rn = b.nodes.get(r); if (rn != null) l = Math.max(l, layer(b, rn, memo, stack) + 1); }
		stack.remove(n.id);
		memo.put(n.id, l);
		return l;
	}

	// ------------------------------------------------------------------ output

	private Map<String, Object> output(Build b, N goal, Account a) {
		List<N> ordered = new ArrayList<>(b.nodes.values());
		ordered.sort(Comparator.comparingInt((N n) -> n.layer).thenComparingDouble(n -> n.order).thenComparing(n -> n.id));
		List<Map<String, Object>> nodes = new ArrayList<>();
		int done = 0, total = 0;
		for (N n : ordered) {
			Map<String, Object> m = new LinkedHashMap<>();
			m.put("id", n.id);
			m.put("kind", n.kind);
			m.put("label", n.label);
			m.put("status", n.status);
			m.put("sub", n.sub);
			m.put("layer", n.layer);
			m.put("order", (int) n.order);
			m.put("requires", n.requires);
			if (!n.alternatives.isEmpty()) {
				m.put("alternatives", n.alternatives);
				m.put("alternativeLabels", n.alternativeLabels);
			}
			m.put("detail", n.detail);
			nodes.add(m);
			if (!"CHOICE".equals(n.kind)) {
				total++;
				if (DONE.equals(n.status)) done++;
			}
		}
		// Recommended order: requirements first, actionable work before blocked, lower rows first. Player may pick any READY node.
		List<String> route = new ArrayList<>();
		Set<String> placed = new HashSet<>();
		List<N> pending = new ArrayList<>();
		for (N n : ordered) if (!DONE.equals(n.status) && !"CHOICE".equals(n.kind)) pending.add(n); else placed.add(n.id);
		while (!pending.isEmpty()) {
			N pick = null;
			for (N n : pending) {
				boolean ok = true;
				for (String r : n.requires) if (!placed.contains(r)) { ok = false; break; }
				if (ok && !n.alternatives.isEmpty()) {
					boolean any = false;
					for (List<String> alt : n.alternatives) if (placed.containsAll(alt)) { any = true; break; }
					ok = any;
				}
				if (ok) { pick = n; break; }
			}
			if (pick == null) pick = pending.get(0);
			pending.remove(pick);
			placed.add(pick.id);
			route.add(pick.id);
		}
		List<String> next = new ArrayList<>();
		for (N n : ordered) if (READY.equals(n.status) && !"CHOICE".equals(n.kind) && !"DIARY_TIER".equals(n.kind)) next.add(n.id);
		Map<String, Object> out = new LinkedHashMap<>();
		out.put("schema", "pathfinder.goals.plan/1");
		out.put("goal", goal.id);
		out.put("goalLabel", goal.label);
		out.put("goalStatus", goal.status);
		out.put("account", a.name);
		out.put("progress", map("done", done, "total", total));
		out.put("evidence", map("skills", a.levels.size(), "questsComplete", a.questsComplete, "bank", a.bank != null,
			"bankComplete", a.bankComplete, "bankNote", a.bankNote, "diariesComplete", a.diariesComplete));
		out.put("nextSteps", next);
		out.put("route", route);
		out.put("nodes", nodes);
		out.put("knowledge", map("questHelper", k.questHelperCommit));
		return out;
	}

	private static Map<String, Object> map(Object... kv) {
		Map<String, Object> m = new LinkedHashMap<>();
		for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
		return m;
	}
}
