package com.feralenterprises.raccoon.playtest.r02.pathfinder.goals;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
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
	/** Status of nodes that carry information rather than a requirement: advice, rewards. */
	public static final String INFO = "INFO";
	/**
	 * A player choice Pathfinder does not track by design ("combat gear"): not missing evidence (UNKNOWN has a producer
	 * that has not reported), never a gate, never zero, and never part of the completion denominator.
	 */
	public static final String UNTRACKED = "UNTRACKED";
	/** Item text naming a free choice of equipment rather than one item: untracked by design. */
	private static final java.util.regex.Pattern PLAYER_CHOICE = java.util.regex.Pattern.compile(
		"(?i)\\b(gear|armou?r|weapons?|equipment|food|supplies)\\b");
	/**
	 * Living-map relevance, re-derived from evidence on every plan: COMPLETE (gold), RELEVANT (illuminated: needed and
	 * not yet satisfied), UNKNOWN (needed or possibly needed, evidence can't tell), OPTIONAL (preparation the player may
	 * choose), BENEFIT (rewards and unlocks still to earn), UNNECESSARY (faded: kept and explorable, but satisfied by
	 * another route or no longer needed). Nodes are never removed.
	 */
	public static final String COMPLETE = "COMPLETE", RELEVANT = "RELEVANT", OPTIONAL = "OPTIONAL", BENEFIT = "BENEFIT",
		UNNECESSARY = "UNNECESSARY";
	/** Quest Helper free-text requirements that are exactly one quest's completion (independently verified wording). */
	private static final Map<String, String> CHECK_IS_QUEST = Map.of(
		"Finished the 'Freeing King Awowogei' subquest of RFD", "RECIPE_FOR_DISASTER_MONKEY_AMBASSADOR",
		"Started Recipe for Disaster", "RECIPE_FOR_DISASTER_START");
	/** Free-text requirements that depend on a quest or miniquest (the check itself still can't be read). */
	private static final Map<String, String> CHECK_NEEDS_QUEST = Map.ofEntries(
		Map.entry("after Enter the Abyss", "ENTER_THE_ABYSS"),
		Map.entry("during Barbarian Training", "BARBARIAN_TRAINING"),
		Map.entry("Barbarian Firemaking", "BARBARIAN_TRAINING"),
		Map.entry("Barbarian Smithing", "BARBARIAN_TRAINING"),
		Map.entry("Barbarian fishing", "BARBARIAN_TRAINING"),
		Map.entry("Barbarian herblore", "BARBARIAN_TRAINING"),
		Map.entry("barbariantrainingfinished", "BARBARIAN_TRAINING"),
		Map.entry("Tree Gnome Stronghold balloon route", "ENLIGHTENED_JOURNEY"),
		Map.entry("Tai Bwo Wannai Cleanup", "JUNGLE_POTION"),
		Map.entry("Unlocked Saradomin Strike", "THE_MAGE_ARENA"),
		Map.entry("Unlocked Claws of Guthix", "THE_MAGE_ARENA"),
		Map.entry("Unlocked Flames of Zamorak", "THE_MAGE_ARENA"),
		Map.entry("Lunar spellbook", "LUNAR_DIPLOMACY"),
		Map.entry("Partial completion of Fairytale II", "start:FAIRYTALE_II__CURE_A_QUEEN"));
	private static final java.util.regex.Pattern CODE_SKILL = java.util.regex.Pattern.compile("SkillRequirement\\(Skill\\.([A-Z_]+),\\s*(\\d+)");
	private static final java.util.regex.Pattern CODE_SKILL_FULL = java.util.regex.Pattern.compile("new SkillRequirement\\([^)]*\\)");
	/** Quest Helper variable names that stand for a quest. */
	private static final Map<String, String> CODE_QUEST_VARS = Map.of("deathToDorg", "DEATH_TO_THE_DORGESHUUN");
	/** Momentary states and notes that are not progression requirements (kept as notes on the step). */
	private static final java.util.regex.Pattern NOT_A_REQUIREMENT = java.util.regex.Pattern.compile(
		"(?i)^(free inventory slot|prayer point|free port task slots?|conditions|a random item per player|no pet following you"
			+ "|you can get all the required items during the quest|attack and strength potions for boost)");
	/** "Started The Giant Dwarf", "Partial completion of Fairytale II…", "Finished RFD - Pirate Pete", "Completed …". */
	private static final java.util.regex.Pattern QUEST_STATE_TEXT = java.util.regex.Pattern.compile(
		"(?i)^(started|partial completion of|finished|completed)\\s+(?:the quest\\s+)?(.+)$");
	/** "60 Strength or Agility". */
	private static final java.util.regex.Pattern SKILL_EITHER = java.util.regex.Pattern.compile("(\\d{1,2})\\s+([A-Za-z]+)\\s+or\\s+([A-Za-z]+)");
	/** Free choices of how to fight or what to cast: untracked by design. */
	private static final java.util.regex.Pattern CHOICE_TEXT = java.util.regex.Pattern.compile(
		"(?i)(attack method|combat styles?|weapon style|\\bcasts? of\\b|\\brunes for\\b|^runes\\b|staff with runes|slashing weapon"
			+ "|ranged or magic|range or mage|one click teleport|item that is alch-able|god spell|\\bfor fighting\\b)");
	/** Lines that name a specific item even without an item id. */
	private static final java.util.regex.Pattern ITEM_TEXT = java.util.regex.Pattern.compile("(?i)\\bkey\\b");

	/**
	 * The OSRS combat level from verified levels (all seven combat skills read and current), else null. Base is a quarter
	 * of Defence + Hitpoints + half Prayer; add the best of 0.325 × (Attack + Strength), 0.325 × 1.5 Ranged and
	 * 0.325 × 1.5 Magic, rounded down.
	 */
	static Integer combatLevel(Account a) {
		String[] need = {"ATTACK", "STRENGTH", "DEFENCE", "HITPOINTS", "PRAYER", "RANGED", "MAGIC"};
		for (String sk : need) if (a.levels.get(sk) == null || a.levelsStale.contains(sk)) return null;
		int att = a.levels.get("ATTACK"), str = a.levels.get("STRENGTH"), def = a.levels.get("DEFENCE"), hp = a.levels.get("HITPOINTS"),
			pray = a.levels.get("PRAYER"), rng = a.levels.get("RANGED"), mag = a.levels.get("MAGIC");
		double base = 0.25 * (def + hp + Math.floor(pray / 2.0));
		double melee = 0.325 * (att + str), ranged = 0.325 * Math.floor(rng * 1.5), magic = 0.325 * Math.floor(mag * 1.5);
		return (int) Math.floor(base + Math.max(melee, Math.max(ranged, magic)));
	}

	/**
	 * Best-case hours to train from one XP total to another at Wise Old Man's efficient-player rates (the ironman table
	 * for ironman accounts), or null when the skill has no rate. An estimate only: never a gate or a completion input.
	 */
	Double bestCaseHours(Account a, String skill, long fromXp, long toXp) {
		String profile = a.accountType != null && a.accountType.contains("IRONMAN") ? "ironman" : "main";
		Map<String, List<long[]>> rates = k.trainingRates().get(profile);
		List<long[]> rows = rates == null ? null : rates.get(skill);
		if (rows == null || rows.isEmpty() || toXp <= fromXp) return null;
		double hours = 0;
		for (int i = 0; i < rows.size(); i++) {
			long start = rows.get(i)[0], end = i + 1 < rows.size() ? rows.get(i + 1)[0] : Long.MAX_VALUE;
			long lo = Math.max(start, fromXp), hi = Math.min(end, toXp);
			if (hi > lo) hours += (double) (hi - lo) / rows.get(i)[1];
		}
		return hours;
	}

	/**
	 * Best-case training time for the whole journey: for each skill, from the player's XP to the highest level the
	 * journey needs (milestones on the way are part of the same training, never added twice). Skills without a rate
	 * are listed separately, so the total never silently omits them.
	 */
	private Map<String, Object> trainingEstimate(Build b, List<String> route) {
		Map<String, N> top = new LinkedHashMap<>();
		for (String id : route) {
			N n = b.nodes.get(id);
			if (!"SKILL".equals(n.kind) || !(n.detail.get("level") instanceof Number) || !(n.detail.get("fromXp") instanceof Long)) continue;
			String sk = String.valueOf(n.detail.get("skill"));
			N cur = top.get(sk);
			if (cur == null || ((Number) n.detail.get("level")).intValue() > ((Number) cur.detail.get("level")).intValue()) top.put(sk, n);
		}
		double total = 0;
		List<Map<String, Object>> skills = new ArrayList<>();
		List<String> without = new ArrayList<>();
		for (Map.Entry<String, N> e : top.entrySet()) {
			int lvl = ((Number) e.getValue().detail.get("level")).intValue();
			Double h = bestCaseHours(b.a, e.getKey(), (Long) e.getValue().detail.get("fromXp"), xpForLevel(lvl));
			Map<String, Object> m = map("skill", e.getKey(), "toLevel", lvl);
			m.put("minutes", h == null ? null : Math.round(h * 60));
			skills.add(m);
			if (h == null) without.add(title(e.getKey()));
			else total += h;
		}
		Map<String, Object> out = map("minutesBestCase", Math.round(total * 60), "skills", skills);
		out.put("withoutRate", without);
		out.put("basis", "Best case at Wise Old Man efficient-player rates (optimal methods and supplies). Quest time is not included.");
		return out;
	}

	static String hoursText(double h) {
		if (h < 1) return "under 1 h";
		return h < 10 ? String.format(java.util.Locale.ROOT, "~%.1f h", h) : "~" + Math.round(h) + " h";
	}

	private static final java.util.regex.Pattern DURING_QUEST = java.util.regex.Pattern.compile("(?i)\\s*\\(obtainable (?:in|during) (?:the )?quest\\)");

	/**
	 * Items the source marks "(obtainable in quest)" are handed out by the quest itself: shown as part of the quest
	 * ("You get this during the quest"), never something to fetch beforehand, never a next step and never a completion
	 * unit. Already owned, they show as done.
	 */
	private static void duringQuest(Build b) {
		for (N n : b.nodes.values()) {
			if (!"ITEM".equals(n.kind)) continue;
			java.util.regex.Matcher m = DURING_QUEST.matcher(n.label);
			if (!m.find()) continue;
			n.label = m.replaceAll("").trim();
			n.detail.put("duringQuest", true);
			if (!DONE.equals(n.status)) {
				n.status = INFO;
				n.sub = "You get this during the quest";
			}
		}
	}

	/** 12930 → "12,930". */
	static String grouped(long n) { return String.format(java.util.Locale.ROOT, "%,d", n); }

	/** Item names as the player reads them: Quest Helper's "(UNNOTED)" tag becomes "(not noted)". */
	static String itemName(String name) { return name == null ? null : name.replace("(UNNOTED)", "(not noted)").replace("(NOTED)", "(noted)"); }

	/** "1 quest point", "16 quest points". */
	static String questPoints(int n) { return n + (n == 1 ? " quest point" : " quest points"); }

	private static String norm(String s) { return s.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", ""); }

	private static final Set<String> SKILLS = new HashSet<>(java.util.Arrays.asList("ATTACK", "STRENGTH", "DEFENCE", "RANGED",
		"PRAYER", "MAGIC", "RUNECRAFT", "CONSTRUCTION", "HITPOINTS", "AGILITY", "HERBLORE", "THIEVING", "CRAFTING", "FLETCHING",
		"SLAYER", "HUNTER", "MINING", "SMITHING", "FISHING", "COOKING", "FIREMAKING", "WOODCUTTING", "FARMING", "SAILING"));

	private static String skillName(String s) {
		String u = s.toUpperCase(java.util.Locale.ROOT);
		return SKILLS.contains(u) ? u : null;
	}

	/** Item-list lines that state an unlock or access rather than an item. */
	private static final java.util.regex.Pattern UNLOCK_LINE = java.util.regex.Pattern.compile("(?i)^(access to|unlocked|completed|finished|talked to)\\b");
	private static final int T_NEEDED = 4, T_CANDIDATE = 3, T_UNCERTAIN = 2, T_OPTIONAL = 1, T_NONE = 0;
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
	/** The authoritative numeric system, or null when no transport to it is wired (then every number is provisional). */
	private final NumericAuthority numeric;

	public GoalPlanner(Knowledge k) {
		this(k, null);
	}

	public GoalPlanner(Knowledge k, NumericAuthority numeric) {
		this.k = k;
		this.numeric = numeric;
	}

	private boolean authoritative(String skill) {
		return numeric != null && numeric.declaredSkills().contains(skill.toLowerCase(Locale.ROOT));
	}

	/** The authority's reply for one base-level goal of a declared skill; one request per (skill, level) per plan. */
	private Map<String, Object> authorityReply(Build b, String skill, int level) {
		return b.numericReplies.computeIfAbsent(skill + ":" + level, key ->
			numeric.handle(NumericRequests.baseLevel("pf-goals:" + skill.toLowerCase(Locale.ROOT) + ":" + level, skill, level, b.a)));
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

	/**
	 * Start readiness for every quest, miniquest and diary tier from the account's evidence, cheaply (no plan): DONE (finished),
	 * STARTED, READY (every start requirement verifiably met), LOCKED (one verifiably not met) or UNKNOWN (no quest
	 * evidence, or a requirement that can't be read). Items to bring are not start requirements and don't count.
	 */
	public Map<String, String> readiness(Account a) {
		Map<String, String> out = new LinkedHashMap<>();
		for (Knowledge.Node n : k.nodes.values()) {
			if (n.isDiary()) {
				// A diary tier: done from diary evidence; otherwise ready when every task requirement is verifiably met.
				Boolean c = a.diaryComplete(n.id);
				if (Boolean.TRUE.equals(c)) { out.put(n.id, "DONE"); continue; }
				String r = c == null ? "UNKNOWN" : "READY";
				// The tier's own list, and every task (some tiers state their requirements only per task). A task is met
				// when any one of its alternative requirement lists is met. Items to bring are not requirements here.
				List<Boolean> parts = new ArrayList<>();
				parts.add(allMet(a, n.requires));
				for (Knowledge.Task t : n.tasks) {
					Boolean task = t.alternatives.isEmpty() ? Boolean.TRUE : Boolean.FALSE;
					for (List<Knowledge.Req> alt : t.alternatives) {
						Boolean m = allMet(a, alt);
						if (Boolean.TRUE.equals(m)) { task = true; break; }
						if (m == null) task = null;
					}
					parts.add(task);
				}
				if (parts.contains(Boolean.FALSE)) r = "LOCKED";
				else if (parts.contains(null)) r = "UNKNOWN";
				out.put(n.id, r);
				continue;
			}
			if (!(n.isQuest() || n.isMiniquest())) continue;
			String st = a.questState(n.id);
			if ("FINISHED".equals(st)) { out.put(n.id, "DONE"); continue; }
			if ("IN_PROGRESS".equals(st)) { out.put(n.id, "STARTED"); continue; }
			if (st == null) { out.put(n.id, "UNKNOWN"); continue; }
			String r = "READY";
			for (Knowledge.Req q : n.requires) {
				Boolean m = metTri(a, q);
				if (Boolean.FALSE.equals(m)) { r = "LOCKED"; break; }
				if (m == null) r = "UNKNOWN";
			}
			out.put(n.id, r);
		}
		return out;
	}

	/** Every non-item requirement met (true), one not met (false), or unknown (null). */
	private Boolean allMet(Account a, List<Knowledge.Req> reqs) {
		Boolean all = true;
		for (Knowledge.Req q : reqs) {
			if ("item".equals(q.kind)) continue;
			Boolean m = metTri(a, q);
			if (Boolean.FALSE.equals(m)) return false;
			if (m == null) all = null;
		}
		return all;
	}

	/** Whether a start requirement is met: true, false, or null when the evidence can't tell. */
	private Boolean metTri(Account a, Knowledge.Req r) {
		switch (r.kind) {
			case "quest": {
				String st = a.questState(r.quest);
				if (st == null) return null;
				return "FINISHED".equals(st) || (!"FINISHED".equals(r.state) && "IN_PROGRESS".equals(st));
			}
			case "skill": {
				Integer l = a.levels.get(r.skill);
				if (l == null || r.level == null) return null;
				if (l >= r.level) return true;
				return a.levelsStale.contains(r.skill) ? null : false;
			}
			case "questPoints": { Integer q = a.questPoints(k); return q == null || r.points == null ? null : q >= r.points; }
			case "combatLevel": { Integer c = a.combatLevel != null ? a.combatLevel : combatLevel(a); return c == null || r.level == null ? null : c >= r.level; }
			case "spellbook": return a.spellbook == null || r.spellbook == null ? null : a.spellbook.equals(r.spellbook);
			case "item": {
				if (r.itemIds.isEmpty()) return null;
				if (a.ownedNow(r.itemIds) >= r.quantity) return true;
				return a.ownershipComplete() && !a.hasUnreadRuneStorage(r.itemIds) ? false : null;
			}
			case "any":
			case "all": {
				boolean or = "any".equals(r.kind) || "OR".equalsIgnoreCase(r.logic);
				boolean unknown = false;
				for (Knowledge.Req sub : r.of) {
					Boolean m = metTri(a, sub);
					if (m == null) unknown = true;
					else if (m == or) return or;
				}
				return unknown ? null : !or;
			}
			default: {
				String[] sub = new String[1];
				return computedCheck(k, a, r.text == null ? null : checkLabel(r.text), sub);
			}
		}
	}

	/** An item name that opens with its amount: "400+ coins". */
	private static final java.util.regex.Pattern STATED_AMOUNT = java.util.regex.Pattern.compile("^(\\d[\\d,]*)\\+?\\s+(\\S.*)$");

	/** Shorter wins; at equal length, fewer capitals ("Dusty key" over "Dusty Key"), then alphabetical. */
	static boolean plainer(String a, String b) {
		if (a.length() != b.length()) return a.length() < b.length();
		long ca = a.chars().filter(Character::isUpperCase).count(), cb = b.chars().filter(Character::isUpperCase).count();
		return ca != cb ? ca < cb : a.compareTo(b) < 0;
	}

	/** Free-text checks that the account evidence can answer, by their Quest Helper wording. */
	private static final java.util.regex.Pattern WARRIORS_GUILD = java.util.regex.Pattern.compile("(?i)^warriors'?\\s+guild access$");
	private static final String ALL_QUESTS = "All quests completed";

	/** Whether a free-text check is computable from evidence at all. */
	static boolean computable(String text) {
		return text != null && (WARRIORS_GUILD.matcher(text).matches() || ALL_QUESTS.equalsIgnoreCase(text));
	}

	/**
	 * A computable free-text check: true, false, or null when the evidence can't tell (or the text isn't computable).
	 * {@code sub[0]} receives a short line for the step. Warriors' Guild entry: Attack + Strength at least 130, or 99 in
	 * either. All quests: every quest finished (miniquests excluded).
	 */
	static Boolean computedCheck(Knowledge k, Account a, String text, String[] sub) {
		if (text == null) return null;
		if (WARRIORS_GUILD.matcher(text).matches()) {
			Integer at = a.levels.get("ATTACK"), st = a.levels.get("STRENGTH");
			if ((at != null && at >= 99) || (st != null && st >= 99)) { sub[0] = "99 reached"; return true; }
			if (at == null || st == null) { sub[0] = "Attack and Strength not read"; return null; }
			sub[0] = "Attack + Strength " + (at + st) + "/130";
			if (at + st >= 130) return true;
			return a.levelsStale.contains("ATTACK") || a.levelsStale.contains("STRENGTH") ? null : false;
		}
		if (ALL_QUESTS.equalsIgnoreCase(text)) {
			int left = 0;
			boolean unknown = false;
			for (Knowledge.Node n : k.nodes.values()) {
				if (!n.isQuest()) continue;
				String q = a.questState(n.id);
				if (q == null) unknown = true;
				else if (!"FINISHED".equals(q)) left++;
			}
			if (left > 0) { sub[0] = left + (left == 1 ? " quest left" : " quests left"); return false; }
			sub[0] = unknown ? "Quest list not fully read" : "Every quest completed";
			return unknown ? null : true;
		}
		return null;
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
		/** Needed to finish the owner but not to start it (items to bring). */
		final List<String> prepares = new ArrayList<>();
		/** Optional branches: combat prep and recommendations. Never a gate. */
		final List<String> optional = new ArrayList<>();
		/** Rewards and unlocks this node grants. */
		final List<String> unlocks = new ArrayList<>();
		final Map<String, Object> detail = new LinkedHashMap<>();
		int layer;
		double order;
		String relevance;
		int tag;
		boolean actionable;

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
		final Map<String, Map<String, Object>> numericReplies = new HashMap<>();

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
			if (kn == null) return id;
			// A finished quest still expands: its journey stays visible and explorable, evaluated as complete or no
			// longer needed rather than hidden.
			expanding.add(id);
			reqs(n, kn.requires);
			// One merged sheet per quest: every source, equivalent facts once, provenance and conflicts kept.
			Map<String, Object> f = k.factSheet(qid);
			if (f != null) facts(n, qid, f);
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
					// Level 1 is met by every account: not a requirement worth a node (recipe routes list it).
					if (r.level == null || r.level <= 1) return null;
					skillNeeds.computeIfAbsent(r.skill, s -> new TreeMap<>())
						.computeIfAbsent(r.level, l -> new ArrayList<>()).add(new Object[]{owner.id, r.boostable});
					return "skill:" + r.skill + ":" + r.level;
				case "questPoints": {
					String id = "qp:" + r.points;
					if (!nodes.containsKey(id)) {
						N n = add(new N(id, "QUEST_POINTS", questPoints(r.points)));
						n.detail.put("need", r.points);
					}
					((List<String>) nodes.get(id).detail.computeIfAbsent("for", x -> new ArrayList<String>())).add(owner.id);
					return id;
				}
				case "spellbook": {
					String id = "spellbook:" + r.spellbook;
					if (!nodes.containsKey(id)) {
						N n = add(new N(id, "SPELLBOOK", title(r.spellbook) + " spellbook"));
						n.detail.put("spellbook", r.spellbook);
						n.detail.put("note", "Read from the game while you are logged in. Switch spellbooks at an altar when the step needs it.");
					}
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
					// An item the source names without an id goes through the same reading as any other free text.
					if (r.itemIds.isEmpty()) return freeText(owner, r.name, null, true);
					// A stated amount the source left as quantity 1 ("400+ coins"): the amount is the requirement.
					java.util.regex.Matcher stated = r.quantity == 1 && r.name != null
						? STATED_AMOUNT.matcher(r.name.trim()) : null;
					if (stated != null && stated.matches()) {
						Map<String, Object> fixed = new LinkedHashMap<>();
						fixed.put("kind", "item");
						List<Object> ids = new ArrayList<>();
						for (Integer i : r.itemIds) ids.add(i.longValue());
						fixed.put("itemIds", ids);
						if (r.consumed != null) fixed.put("consumed", r.consumed);
						if (r.collection != null) fixed.put("collection", r.collection);
						fixed.put("quantity", Long.parseLong(stated.group(1).replace(",", "")));
						String rest = stated.group(2);
						fixed.put("name", Character.toUpperCase(rest.charAt(0)) + rest.substring(1));
						return req(owner, new Knowledge.Req(fixed));
					}
					String key = r.itemIds.toString().replace(" ", "");
					String id = "item:" + key + ":" + r.quantity;
					if (!nodes.containsKey(id)) {
						N n = add(new N(id, r.itemIds.isEmpty() ? "CHECK" : "ITEM", (r.quantity > 1 ? grouped(r.quantity) + " × " : "") + itemName(r.name)));
						n.detail.put("name", r.name);
						n.detail.put("quantity", r.quantity);
						n.detail.put("itemIds", r.itemIds);
						n.detail.put("consumed", r.consumed);
						if (r.collection != null) n.detail.put("collection", r.collection);
					} else {
						// The same item named differently by several steps ("Lockpick", "Many lockpicks"): keep the plainest
						// name, so the label doesn't depend on which step happened to be read first.
						N n = nodes.get(id);
						String label = (r.quantity > 1 ? grouped(r.quantity) + " × " : "") + itemName(r.name);
						if (plainer(label, n.label)) {
							n.label = label;
							n.detail.put("name", r.name);
						}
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
				default:
					return freeText(owner, r.text, r.sourceFile + (r.sourceLine == null ? "" : ":" + r.sourceLine), false);
			}
		}

		// ---------------------------------------------------------------- fact sheets

		/**
		 * Reads a requirement the source states only in words (or as unparsed code) and turns it into what it really is:
		 * a quest, a quest start, skill levels, an either/or between skills, an item whose ownership can't be checked, a
		 * free player choice (untracked), an Ironman-only condition, a note that is not a requirement at all (returns
		 * null), or, only when none of these fits, a check the player confirms in game.
		 */
		@SuppressWarnings("unchecked")
		String freeText(N owner, String raw, String source, boolean itemLine) {
			String text = checkLabel(raw);
			String code = raw == null ? "" : raw;
			// Unparsed source code: recover the skill levels and named prerequisites it contains.
			if (code.contains("SkillRequirement(") || code.startsWith("Arrays.asList(") || code.startsWith("Collections.singletonList(")) {
				java.util.regex.Matcher m = CODE_SKILL.matcher(code);
				List<String> ids = new ArrayList<>();
				while (m.find()) {
					Map<String, Object> sr = new LinkedHashMap<>();
					sr.put("kind", "skill");
					sr.put("skill", m.group(1));
					sr.put("level", Long.parseLong(m.group(2)));
					String id = req(owner, new Knowledge.Req(sr));
					if (id != null) ids.add(id);
				}
				String rest = CODE_SKILL_FULL.matcher(code).replaceAll("").replaceAll("Arrays\\.asList|Collections\\.singletonList|new |[(),\\s]+", " ").trim();
				for (String var : rest.split(" ")) {
					if (var.isEmpty()) continue;
					String quest = CODE_QUEST_VARS.get(var);
					if (quest != null && k.nodes.containsKey(quest)) { ids.add(quest(quest)); continue; }
					String name = var.replaceAll("([a-z])([A-Z])", "$1 $2").toLowerCase(java.util.Locale.ROOT);
					ids.add(unresolvedItem(owner, Character.toUpperCase(name.charAt(0)) + name.substring(1)));
				}
				for (int i = 1; i < ids.size(); i++) if (!owner.requires.contains(ids.get(i))) owner.requires.add(ids.get(i));
				return ids.isEmpty() ? null : ids.get(0);
			}
			if (NOT_A_REQUIREMENT.matcher(text).find()) {
				((List<String>) owner.detail.computeIfAbsent("notes", x -> new ArrayList<String>())).add(text);
				return null;
			}
			String same = CHECK_IS_QUEST.get(text);
			if (same != null && k.nodes.containsKey(same)) return quest(same);
			java.util.regex.Matcher qm = QUEST_STATE_TEXT.matcher(text);
			if (qm.find()) {
				String qid = questByName(qm.group(2));
				if (qid != null) return qm.group(1).toLowerCase(java.util.Locale.ROOT).matches("finished|completed") ? quest(qid) : questStart(qid);
			}
			java.util.regex.Matcher sc = SKILL_EITHER.matcher(text);
			if (sc.matches() && skillName(sc.group(2)) != null && skillName(sc.group(3)) != null) {
				List<Object> of = new ArrayList<>();
				for (String sk : new String[]{sc.group(2), sc.group(3)}) {
					Map<String, Object> sr = new LinkedHashMap<>();
					sr.put("kind", "skill");
					sr.put("skill", skillName(sk));
					sr.put("level", Long.parseLong(sc.group(1)));
					of.add(sr);
				}
				Map<String, Object> any = new LinkedHashMap<>();
				any.put("kind", "any");
				any.put("name", text);
				any.put("of", of);
				return req(owner, new Knowledge.Req(any));
			}
			if (text.matches("(?i).*\\bironman\\b.*")) {
				String id = "check:" + text;
				if (!nodes.containsKey(id)) {
					N n = add(new N(id, "CHECK", text));
					n.detail.put("ironmanOnly", true);
					n.detail.put("note", "Applies only to Ironman accounts.");
				}
				return id;
			}
			if (PLAYER_CHOICE.matcher(text).find() || CHOICE_TEXT.matcher(text).find()) {
				String id = "gear:" + owner.id.replaceFirst("^quest:", "") + ":" + text;
				if (!nodes.containsKey(id)) {
					N n = add(new N(id, "GEAR", text));
					n.detail.put("classification", "PLAYER_CHOICE");
				}
				if (!owner.prepares.contains(id)) owner.prepares.add(id);
				return null;
			}
			if (text.toLowerCase(java.util.Locale.ROOT).contains("spellbook")) return check(text, source);
			if (itemLine && !UNLOCK_LINE.matcher(text).find() || ITEM_TEXT.matcher(text).find()) return unresolvedItem(owner, text);
			return check(text, source);
		}

		/** A required item named without a resolvable id: mandatory, ownership can't be checked. */
		String unresolvedItem(N owner, String name) {
			// The same item named elsewhere in the source with ids (Quest Helper's own data) makes it checkable.
			List<Integer> known = itemIdsByName(name);
			if (known != null) {
				Map<String, Object> ir = new LinkedHashMap<>();
				ir.put("kind", "item");
				ir.put("name", name);
				ir.put("quantity", 1L);
				List<Object> longs = new ArrayList<>();
				for (Integer i : known) longs.add(i.longValue());
				ir.put("itemIds", longs);
				String id = req(owner, new Knowledge.Req(ir));
				nodes.get(id).detail.put("idsFrom", "the same item named with ids elsewhere in Quest Helper");
				return id;
			}
			String id = "item:name:" + name + ":1";
			if (!nodes.containsKey(id)) {
				N n = add(new N(id, "ITEM", name));
				n.detail.put("name", name);
				n.detail.put("quantity", 1L);
				n.detail.put("itemIds", new ArrayList<Integer>());
				n.detail.put("consumed", null);
				n.detail.put("classification", "UNRESOLVED_ITEM");
				List<Map<String, Object>> any = checkableAlternatives(name);
				if (any != null) n.detail.put("eitherOr", any);
			}
			return id;
		}

		/**
		 * "A or B" item lines ("… or 50 coins", "Dusty key, or another way …", "… (or Costume needle)"): the alternatives
		 * that are one plainly named item (or coins) with a quantity, or null when there are fewer than two
		 * alternatives or none is checkable. Owning any checkable one meets the line; the rest can't be read.
		 */
		List<Map<String, Object>> checkableAlternatives(String text) {
			List<String> alts = new ArrayList<>();
			String rest = text;
			java.util.regex.Matcher paren = java.util.regex.Pattern.compile("(?i)\\(or ([^)]+)\\)").matcher(rest);
			while (paren.find()) alts.add(paren.group(1));
			rest = paren.replaceAll("").trim();
			for (String part : rest.split("(?i)\\s*,?\\s+or\\s+")) alts.add(part);
			if (alts.size() < 2) return null;
			List<Map<String, Object>> out = new ArrayList<>();
			for (String alt : alts) {
				String a = alt.trim().replaceAll("(?i)^(either|a|an|some)\\s+", "").replaceAll("[.,;]+$", "").trim();
				java.util.regex.Matcher coins = java.util.regex.Pattern.compile("(?i)^([\\d,]+)\\s*(k)?\\s*(gp|coins)$").matcher(a);
				List<Integer> ids;
				long qty = 1;
				String label = a;
				if (coins.matches()) {
					qty = Long.parseLong(coins.group(1).replace(",", "")) * (coins.group(2) != null ? 1000 : 1);
					ids = java.util.Arrays.asList(995);
					label = grouped(qty) + " coins";
				} else {
					java.util.regex.Matcher count = java.util.regex.Pattern.compile("^(\\d+)\\s*(?:x\\s+)?(.+)$").matcher(a);
					String nm = a;
					if (count.matches()) { qty = Long.parseLong(count.group(1)); nm = count.group(2); }
					ids = nm.matches(".*[&+/].*|(?i).*\\band\\b.*") ? null : itemIdsByName(nm);
				}
				if (ids == null) continue;
				Map<String, Object> m = new LinkedHashMap<>();
				m.put("label", label);
				m.put("itemIds", new ArrayList<>(ids));
				m.put("quantity", qty);
				out.add(m);
			}
			return out.isEmpty() ? null : out;
		}

		/** A quest or miniquest id from its in-game name (punctuation and case ignored), or null. */
		String questByName(String name) {
			if (questNames == null) {
				questNames = new HashMap<>();
				for (Knowledge.Node kn : k.nodes.values()) if (kn.isQuest() && kn.name != null) questNames.put(norm(kn.name), kn.id);
			}
			String n = norm(name);
			String id = questNames.get(n);
			if (id != null) return id;
			// "Legends' Quest to access the Kharazi Jungle": the longest quest name the text starts with.
			String best = null;
			for (Map.Entry<String, String> e : questNames.entrySet())
				if (n.startsWith(e.getKey()) && e.getKey().length() >= 6 && (best == null || e.getKey().length() > norm(k.nodes.get(best).name).length())) best = e.getValue();
			return best;
		}

		private Map<String, String> questNames;

		/** Ids for an item name stated with ids elsewhere in the source (exact name, or "any …"), else null. */
		List<Integer> itemIdsByName(String raw) {
			String name = raw.replaceAll("\\s*\\([^)]*\\)\\s*$", "").trim().toLowerCase(java.util.Locale.ROOT);
			List<Integer> ids = k.itemIdsByName().get(name);
			if (ids == null) ids = k.itemIdsByName().get("any " + name);
			if (ids == null && name.replace(" ", "").equals("lightsource")) ids = k.itemIdsByName().get("light source");
			return ids;
		}

		/** A requirement that can't be read from evidence. A known prerequisite quest is linked so the journey includes it. */
		String check(String text, String source) {
			String id = "check:" + text;
			if (!nodes.containsKey(id)) {
				N n = add(new N(id, "CHECK", text));
				n.detail.put("note", computable(text) ? "Read from your account's levels and quests."
					: "This requirement cannot be read from account evidence yet. Check it in game.");
				if (source != null) n.detail.put("source", source);
				if (computable(text)) n.detail.put("computed", true);
				// "All quests completed" stands for every quest: plan them all, as the quest cape destination does.
				if (ALL_QUESTS.equalsIgnoreCase(text))
					for (Knowledge.Node kn : k.nodes.values()) if (kn.isQuest()) n.requires.add(quest(kn.id));
				for (Map.Entry<String, String> e : CHECK_NEEDS_QUEST.entrySet())
					if (text.contains(e.getKey()) && k.nodes.containsKey(e.getValue().replaceFirst("^start:", ""))) {
						String qid = e.getValue().startsWith("start:") ? questStart(e.getValue().substring(6)) : quest(e.getValue());
						if (!n.requires.contains(qid)) n.requires.add(qid);
					}
			}
			return id;
		}

		/** Attaches a fact sheet: requirement timing, items to bring and their routes, optional prep, rewards. */
		@SuppressWarnings("unchecked")
		void facts(N q, String qid, Map<String, Object> f) {
			Map<String, Object> pre = obj(f, "prerequisites"), start = obj(pre, "toStart");
			Map<String, Object> sb = obj(start, "spellbook");
			if (sb != null) {
				Map<String, Object> r = new LinkedHashMap<>();
				r.put("kind", "spellbook");
				r.put("spellbook", sb.get("spellbook"));
				String id = req(q, new Knowledge.Req(r));
				if (!q.requires.contains(id)) q.requires.add(id);
			}
			Map<String, Object> timing = new LinkedHashMap<>();
			for (String r : q.requires) timing.put(r, "NOT_STATED");
			for (Object o : arr(start, "skills")) {
				Map<String, Object> sk = (Map<String, Object>) o;
				String id = "skill:" + sk.get("skill") + ":" + sk.get("level");
				if (timing.containsKey(id)) timing.put(id, "START");
				// The sheet's boostable flag is the more specific fact: it replaces the extracted one for this quest.
				if (sk.get("boostable") instanceof Boolean) {
					TreeMap<Integer, List<Object[]>> byLevel = skillNeeds.get(String.valueOf(sk.get("skill")));
					List<Object[]> needs = byLevel == null ? null : byLevel.get(((Number) sk.get("level")).intValue());
					if (needs != null) for (Object[] need : needs) if (q.id.equals(need[0])) need[1] = sk.get("boostable");
				}
			}
			if (sb != null && timing.containsKey("spellbook:" + sb.get("spellbook"))) timing.put("spellbook:" + sb.get("spellbook"), "START");
			q.detail.put("requirementTiming", timing);
			// Which sources state each requirement: the graph lists all of them; a curated sheet confirms some.
			Map<String, Object> reqSources = new LinkedHashMap<>();
			for (String r : q.requires) reqSources.put(r, new ArrayList<>(Collections.singletonList(FactSheets.QUEST_HELPER)));
			if (f.get("upstream") != null) {
				List<String> confirmed = new ArrayList<>();
				for (Object o : arr(start, "skills")) { Map<String, Object> sk = (Map<String, Object>) o; confirmed.add("skill:" + sk.get("skill") + ":" + sk.get("level")); }
				if (sb != null) confirmed.add("spellbook:" + sb.get("spellbook"));
				for (Object o : arr(obj(pre, "quests"), "direct")) confirmed.add("quest:" + o);
				for (String id : confirmed) {
					@SuppressWarnings("unchecked") List<Object> l = (List<Object>) reqSources.get(id);
					if (l != null && !l.contains(FactSheets.WIKI)) l.add(FactSheets.WIKI);
				}
			}
			q.detail.put("requirementSources", reqSources);
			Map<String, Object> goal = obj(f, "goal");
			if (goal != null && goal.get("startPoint") != null) q.detail.put("startPoint", goal.get("startPoint"));
			q.detail.put("factSheet", f.get("merged") != null ? f.get("merged") : f.get("source") != null ? Collections.singletonList(f.get("source")) : f.get("schema"));
			if (f.get("scope") != null) q.detail.put("scope", f.get("scope"));
			if (f.get("deduplicated") instanceof List && !((List<?>) f.get("deduplicated")).isEmpty()) q.detail.put("deduplicatedFacts", ((List<?>) f.get("deduplicated")).size());

			Map<String, Object> items = obj(f, "itemsToBring");
			for (Object o : arr(items, "items")) {
				Map<String, Object> io = (Map<String, Object>) o;
				if (ids(io.get("itemIds")).isEmpty() && UNLOCK_LINE.matcher(String.valueOf(io.get("name"))).find()) {
					String cid = check(String.valueOf(io.get("name")), null);
					if (!q.requires.contains(cid)) q.requires.add(cid);
					continue;
				}
				String iid = factItem(q, io);
				if (!q.prepares.contains(iid)) q.prepares.add(iid);
			}
			for (Object o : arr(items, "general")) {
				Map<String, Object> g = (Map<String, Object>) o;
				String name = String.valueOf(g.get("name"));
				// Same reading as every other free-text requirement: item, choice, quest, check or a plain note.
				String id = freeText(q, name, null, true);
				String gid = "gear:" + q.id.replaceFirst("^quest:", "") + ":" + checkLabel(name);
				N n = id != null ? nodes.get(id) : nodes.get(gid);
				if (n == null) continue;
				if (id != null) {
					if ("ITEM".equals(n.kind)) { if (!q.prepares.contains(id)) q.prepares.add(id); }
					else if (!q.requires.contains(id)) q.requires.add(id);
				}
				if ("ITEM".equals(n.kind)) n.detail.putIfAbsent("timing", "NOT_STATED");
				n.detail.put("note", g.get("why"));
				n.detail.put("evidence", g.get("evidence"));
				n.detail.put("sources", g.get("sources"));
			}
			List<Object> during = arr(items, "obtainableDuringQuest");
			if (!during.isEmpty()) q.detail.put("obtainableDuringQuest", during);

			Map<String, Object> recs = obj(f, "recommendations");
			if (recs != null && !arr(recs, "items").isEmpty()) {
				N g = add(new N("recs:" + qid, "GROUP", "Recommended"));
				g.detail.put("note", recs.get("note") != null ? recs.get("note") : "Optional. Never a gate.");
				int i = 0;
				for (Object o : arr(recs, "items")) {
					Map<String, Object> r = (Map<String, Object>) o;
					N n = add(new N("rec:" + qid + ":" + (i++), "RECOMMENDATION", String.valueOf(r.get("name"))));
					n.detail.put("itemIds", ids(r.get("itemIds")));
					n.detail.put("quantity", r.get("quantity") == null ? 1L : r.get("quantity"));
					n.detail.put("singleSource", Boolean.TRUE.equals(r.get("singleSource")));
					n.detail.put("evidence", r.get("evidence"));
					n.detail.put("sources", r.get("sources"));
					if (r.get("anyOf") != null) n.detail.put("anyOf", r.get("anyOf"));
					if (r.get("crossCheckNote") != null) n.detail.put("note", r.get("crossCheckNote"));
					g.requires.add(n.id);
				}
				q.optional.add(g.id);
			}

			Map<String, Object> cp = obj(f, "combatPrep");
			if (cp != null && (!arr(cp, "hardGates").isEmpty() || !arr(cp, "bossAdvice").isEmpty())) {
				N prep = add(new N("prep:" + qid, "GROUP", "Combat prep"));
				prep.detail.put("note", cp.get("note"));
				if (!arr(cp, "hardGates").isEmpty()) {
					// Encounters the quest requires are mandatory parts of it, never optional preparation. Only advice is optional.
					N gates = add(new N("fights:" + qid, "GROUP", "Required fights"));
					gates.detail.put("note", cp.get("levelConflictNote"));
					gates.detail.put("evidence", cp.get("hardGateEvidence"));
					for (Object o : arr(cp, "hardGates")) {
						Map<String, Object> h = (Map<String, Object>) o;
						String fid = "fight:" + qid + ":" + h.get("enemy");
						if (nodes.containsKey(fid)) continue;
						N n = add(new N(fid, "FIGHT", String.valueOf(h.get("enemy"))));
						n.detail.putAll(h);
						n.detail.put("partOf", q.id);
						gates.requires.add(n.id);
					}
					if (!q.prepares.contains(gates.id)) q.prepares.add(gates.id);
				}
				List<Object> advice = new ArrayList<>(arr(cp, "bossAdvice"));
				for (Object o : arr(cp, "prayerAdviceCrossCheckOnly")) {
					Map<String, Object> m = new LinkedHashMap<>((Map<String, Object>) o);
					m.put("singleSource", true);
					advice.add(m);
				}
				for (Object o : arr(cp, "general")) {
					Map<String, Object> m = new LinkedHashMap<>((Map<String, Object>) o);
					m.put("boss", "General");
					advice.add(m);
				}
				int i = 0;
				for (Object o : advice) {
					Map<String, Object> a = (Map<String, Object>) o;
					N n = add(new N("advice:" + qid + ":" + (i++), "ADVICE", a.get("boss") + " · advice"));
					n.detail.putAll(a);
					n.detail.put("note", cp.get("bossAdviceNote"));
					prep.requires.add(n.id);
				}
				q.optional.add(prep.id);
			}

			Map<String, Object> rw = obj(f, "rewards");
			if (rw != null) {
				int i = 0;
				Map<String, Object> qp = obj(rw, "questPoints");
				if (qp != null) reward(q, qid, i++, qp.get("value") instanceof Number ? questPoints(((Number) qp.get("value")).intValue()) : qp.get("value") + " quest points", qp);
				for (Object o : arr(rw, "experience")) {
					Map<String, Object> xp = (Map<String, Object>) o;
					String label = xp.get("skill") != null ? String.format("%,d %s XP", ((Number) xp.get("xp")).longValue(), title(String.valueOf(xp.get("skill"))))
						: String.valueOf(xp.get("text"));
					reward(q, qid, i++, label, xp);
				}
				for (Object o : arr(rw, "items")) {
					Map<String, Object> it = (Map<String, Object>) o;
					long qty = it.get("quantity") instanceof Number ? ((Number) it.get("quantity")).longValue() : 1;
					reward(q, qid, i++, (qty > 1 ? qty + " × " : "") + it.get("name"), it);
				}
				for (Object o : arr(rw, "unlocks")) {
					Map<String, Object> u = (Map<String, Object>) o;
					N n = reward(q, qid, i++, String.valueOf(u.get("text")), u);
					n.detail.put("unlock", true);
				}
			}
		}

		private N reward(N q, String qid, int i, String label, Map<String, Object> d) {
			N n = add(new N("reward:" + qid + ":" + i, "REWARD", label));
			n.detail.putAll(d);
			n.detail.put("questId", qid);
			q.unlocks.add(n.id);
			return n;
		}

		/** An item to bring: owned quantity is judged on current evidence; every way to get it is an alternative route. */
		@SuppressWarnings("unchecked")
		String factItem(N q, Map<String, Object> it) {
			List<Integer> itemIds = ids(it.get("itemIds"));
			long qty = ((Number) it.get("quantity")).longValue();
			// A stated amount the source left as quantity 1 ("400+ coins"): the amount is the requirement.
			java.util.regex.Matcher stated = qty == 1 && it.get("name") != null && !itemIds.isEmpty()
				? STATED_AMOUNT.matcher(String.valueOf(it.get("name")).trim()) : null;
			if (stated != null && stated.matches()) {
				it = new LinkedHashMap<>(it);
				qty = Long.parseLong(stated.group(1).replace(",", ""));
				it.put("quantity", qty);
				String rest = stated.group(2);
				it.put("name", Character.toUpperCase(rest.charAt(0)) + rest.substring(1));
			}
			String key = itemIds.isEmpty() ? "name:" + it.get("name") : itemIds.toString().replace(" ", "");
			String id = "item:" + key + ":" + qty;
			N n = nodes.get(id);
			if (n != null) {
				// Owner live audit 2026-12-12: the same coins shared by The Grand Tree and A Taste of Hope kept the first
				// quest's wording ("...if you didn't help Femi previously") under A Taste of Hope. A shared item keeps the
				// plainest name, as requirement items already do, so one quest's condition never labels another's need.
				String label = (qty > 1 ? grouped(qty) + " × " : "") + itemName(String.valueOf(it.get("name")));
				if (plainer(label, n.label)) {
					n.label = label;
					n.detail.put("name", it.get("name"));
				}
			}
			if (n == null) {
				n = add(new N(id, "ITEM", (qty > 1 ? grouped(qty) + " × " : "") + itemName(String.valueOf(it.get("name")))));
				n.detail.put("name", it.get("name"));
				n.detail.put("quantity", qty);
				n.detail.put("itemIds", itemIds);
				n.detail.put("consumed", it.get("consumed"));
				n.detail.put("timing", Boolean.TRUE.equals(it.get("neededLater")) ? "LATER" : "NOT_STATED");
				n.detail.put("evidence", it.get("evidence"));
				for (String field : new String[]{"sources", "conflicts", "singleSource", "anyOf", "idsOnlyFrom"})
					if (it.get(field) != null) n.detail.put(field, it.get(field));
				int i = 0;
				for (Object o : arr(it, "whereToGet")) {
					Map<String, Object> w = (Map<String, Object>) o;
					N src = add(new N("source:" + key + ":" + (i++), "SOURCE", String.valueOf(w.get("how"))));
					src.detail.put("price", w.get("price"));
					src.detail.put("evidence", w.get("evidence"));
					src.detail.put("item", it.get("name"));
					if (w.get("notFor") != null) src.detail.put("notFor", w.get("notFor"));
					for (Object ro : arr(w, "requires")) {
						String rid = req(src, new Knowledge.Req((Map<String, Object>) ro));
						if (rid != null && !src.requires.contains(rid)) src.requires.add(rid);
					}
					n.alternatives.add(new ArrayList<>(Collections.singletonList(src.id)));
					n.alternativeLabels.add(src.label);
				}
				for (int itemId : itemIds) {
					for (Knowledge.Recipe r : k.producers.getOrDefault(itemId, Collections.emptyList())) {
						String sid = "make:" + r.id;
						if (!nodes.containsKey(sid)) {
							N src = add(new N(sid, "SOURCE", "Make: " + r.name));
							src.detail.put("recipe", r.id);
							src.detail.put("item", it.get("name"));
							src.detail.put("source", "Banked Experience recipe (BSD-2-Clause)");
							Map<String, Object> sr = new LinkedHashMap<>();
							sr.put("kind", "skill");
							sr.put("skill", r.skill);
							sr.put("level", (long) r.level);
							String rid = req(src, new Knowledge.Req(sr));
							if (rid != null) src.requires.add(rid);
						}
						n.alternatives.add(new ArrayList<>(Collections.singletonList(sid)));
						n.alternativeLabels.add("Make: " + r.name);
					}
				}
			}
			@SuppressWarnings("unchecked") List<String> forIds = (List<String>) n.detail.computeIfAbsent("for", x -> new ArrayList<String>());
			if (!forIds.contains(q.id)) forIds.add(q.id);
			return id;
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

	@SuppressWarnings("unchecked")
	private static Map<String, Object> obj(Map<String, Object> m, String key) {
		return m == null ? null : (Map<String, Object>) m.get(key);
	}

	@SuppressWarnings("unchecked")
	private static List<Object> arr(Map<String, Object> m, String key) {
		Object v = m == null ? null : m.get(key);
		return v == null ? Collections.emptyList() : (List<Object>) v;
	}

	@SuppressWarnings("unchecked")
	private static List<Integer> ids(Object v) {
		List<Integer> out = new ArrayList<>();
		if (v != null) for (Object o : (List<Object>) v) out.add(((Number) o).intValue());
		return out;
	}

	private static String describe(Knowledge.Req r) {
		switch (r.kind) {
			case "quest": return ("FINISHED".equals(r.state) ? "" : "Start ") + r.quest;
			case "skill": return r.level + " " + r.skill;
			case "questPoints": return questPoints(r.points);
			case "item": return r.name;
			case "spellbook": return title(r.spellbook) + " spellbook";
			default: return r.text == null ? r.kind : r.text;
		}
	}

	// ------------------------------------------------------------------ planning

	/** Plan options: {@code spicyStew} allows Quest Helper's spicy-stew boost floor; {@code showCompleted} keeps done quests. */
	public Map<String, Object> plan(String goalId, Account a, boolean spicyStew) {
		if (goalId.startsWith("skill:")) return planObjectives(Collections.singletonList(goalId), a, spicyStew);
		Build b = new Build(a);
		return plan(b, b.nodes.get(destination(b, goalId, null)), a, spicyStew);
	}

	/**
	 * Plans several destinations as one network: the player's saved objectives (read from Feral Files through the
	 * objectives contract) and any hypothetical goals being explored, which are planned identically but never saved.
	 * Shared requirements and shared stock are planned once, and {@code objectives} reports, for each destination, its own
	 * completion and, across destinations, the outstanding steps that advance more than one of them.
	 * Goal ids: a quest or diary id, a {@code GOAL:} aggregate, or {@code skill:SKILL:LEVEL}.
	 */
	public Map<String, Object> planObjectives(List<String> goalIds, Account a, boolean spicyStew) {
		if (goalIds == null || goalIds.isEmpty()) throw new IllegalArgumentException("no objectives");
		Build b = new Build(a);
		N set = b.add(new N("GOAL:OBJECTIVES", "GOAL", "Active objectives"));
		List<String> dests = new ArrayList<>();
		for (String g : new java.util.LinkedHashSet<>(goalIds)) {
			String id = destination(b, g, set);
			if (id != null && !set.requires.contains(id)) set.requires.add(id);
			dests.add(id);
		}
		Map<String, Object> out = plan(b, set, a, spicyStew);
		// Per objective: its own completion, and which outstanding steps it needs.
		Map<String, Set<String>> needs = new LinkedHashMap<>();
		Map<String, Object> per = new LinkedHashMap<>();
		for (int i = 0; i < dests.size(); i++) {
			String id = dests.get(i);
			Set<String> need = new HashSet<>();
			if (id != null) {
				java.util.ArrayDeque<String> q = new java.util.ArrayDeque<>(Collections.singletonList(id));
				while (!q.isEmpty()) {
					N n = b.nodes.get(q.poll());
					if (n == null || DONE.equals(n.status) || !need.add(n.id)) continue;
					q.addAll(n.requires);
					q.addAll(n.prepares);
				}
			}
			needs.put(goalIds.get(i), need);
			Map<String, Object> o = map("goal", goalIds.get(i), "node", id);
			if (id != null) {
				o.put("status", b.nodes.get(id).status);
				// Its own completion is its single-goal completion: never inflated by milestones other objectives add.
				o.put("progress", ownCompletion(goalIds.get(i), a, spicyStew));
			} else o.put("status", "NOT_IN_NETWORK");
			per.put(goalIds.get(i), o);
		}
		List<Map<String, Object>> shared = new ArrayList<>();
		for (N n : b.nodes.values()) {
			if ("CHOICE".equals(n.kind) || "GROUP".equals(n.kind) || "GOAL".equals(n.kind) || DONE.equals(n.status)) continue;
			List<String> serves = new ArrayList<>();
			for (Map.Entry<String, Set<String>> e : needs.entrySet())
				if (e.getValue().contains(n.id) && !n.id.equals(((Map<?, ?>) per.get(e.getKey())).get("node"))) serves.add(e.getKey());
			if (serves.size() < 2) continue;
			Map<String, Object> m = map("node", n.id, "label", n.label, "kind", n.kind, "status", n.status, "serves", serves);
			m.put("actionable", n.actionable);
			shared.add(m);
		}
		// A lower milestone of a skill is implied by a higher shared one serving at least the same objectives: show the top.
		shared.removeIf(m -> {
			if (!"SKILL".equals(m.get("kind"))) return false;
			String[] parts = String.valueOf(m.get("node")).split(":");
			for (Map<String, Object> o : shared) {
				String[] op = String.valueOf(o.get("node")).split(":");
				if (o != m && "SKILL".equals(o.get("kind")) && op[1].equals(parts[1]) && Integer.parseInt(op[2]) > Integer.parseInt(parts[2])
					&& ((List<?>) o.get("serves")).containsAll((List<?>) m.get("serves"))) return true;
			}
			return false;
		});
		shared.sort(java.util.Comparator.<Map<String, Object>>comparingInt(m -> -((List<?>) m.get("serves")).size())
			.thenComparing(m -> Boolean.TRUE.equals(m.get("actionable")) ? 0 : 1));
		out.put("objectives", map("schema", "pathfinder.objectives-plan/1", "goals", per, "sharedOpportunities", shared,
			"note", "Advice only. Every objective keeps its own full journey and alternatives; shared steps are planned once."));
		return out;
	}

	private Map<String, Object> ownCompletion(String goalId, Account a, boolean spicyStew) {
		Build b = new Build(a);
		N set = b.add(new N("GOAL:OBJECTIVES", "GOAL", "Objective"));
		String id = destination(b, goalId, set);
		set.requires.add(id);
		plan(b, set, a, spicyStew);
		return completion(b, b.nodes.get(id));
	}

	/**
	 * Recipe for Disaster is a Special quest in the game's own classification; Quest Helper tags its finale Grandmaster.
	 * The grandmaster destination follows the game (six quests, 27 quest points); RFD stays plannable on its own.
	 */
	private static boolean recipeForDisaster(Knowledge.Node kn) {
		return kn.id.startsWith("RECIPE_FOR_DISASTER") || kn.name != null && kn.name.startsWith("RFD");
	}

	/** The node id for one destination (creating it), or null for a skill level every account already meets. */
	private String destination(Build b, String goalId, N owner) {
		if (goalId.equals("GOAL:GRANDMASTER_QUESTS") || goalId.equals("GOAL:QUEST_CAPE")) {
			if (b.nodes.containsKey(goalId)) return goalId;
			boolean gm = goalId.equals("GOAL:GRANDMASTER_QUESTS");
			N goal = b.add(new N(goalId, "GOAL", gm ? "All grandmaster quests" : "Every quest"));
			for (Knowledge.Node kn : k.nodes.values())
				if (kn.isQuest() && (!gm || "GRANDMASTER".equals(kn.difficulty) && !recipeForDisaster(kn))) goal.requires.add(b.quest(kn.id));
			return goalId;
		}
		java.util.regex.Matcher sk = java.util.regex.Pattern.compile("skill:([A-Z_]+):(\\d{1,2})").matcher(goalId);
		if (sk.matches() && owner != null) {
			Map<String, Object> r = new LinkedHashMap<>();
			r.put("kind", "skill");
			r.put("skill", sk.group(1));
			r.put("level", Long.parseLong(sk.group(2)));
			return b.req(owner, new Knowledge.Req(r));
		}
		Knowledge.Node kn = k.nodes.get(goalId);
		if (kn == null) throw new IllegalArgumentException("unknown goal " + goalId);
		return kn.isDiary() ? b.diaryTier(goalId) : b.quest(goalId);
	}

	private Map<String, Object> plan(Build b, N goal, Account a, boolean spicyStew) {
		addQuestPointQuests(b, goal);
		addSkillMilestones(b, spicyStew);
		Ledger ledger = new Ledger(a);
		Map<String, Map<String, Object>> banked = new TreeMap<>();
		// Shared supplies are reserved only for levels the destination really requires now: a level asked for only by an
		// alternative route, or only by an already finished quest, must never consume the plan-wide ledger.
		Set<String> active = activeOwners(b, goal, a);
		planDemand(b, active);
		for (Map.Entry<String, TreeMap<Integer, List<Object[]>>> e : b.skillNeeds.entrySet()) {
			String skill = e.getKey();
			Integer have = a.levels.get(skill);
			int top = -1;
			for (Map.Entry<Integer, List<Object[]>> lv : e.getValue().entrySet())
				for (Object[] need : lv.getValue()) if (active.contains((String) need[0])) top = Math.max(top, lv.getKey());
			if (top < 0) continue;
			if (authoritative(skill)) {
				// The authority plans this skill's owned stock; reserve what its confirmed projection uses so no other
				// skill in the plan counts the same items again. The planner computes no projection of its own here.
				reserve(ledger, authorityReply(b, skill, top));
				continue;
			}
			if (have == null || have >= top || !k.recipes.containsKey(skill)) continue;
			long fromXp = a.xp.containsKey(skill) ? a.xp.get(skill) : xpForLevel(have);
			banked.put(skill, bankedXp(skill, have, fromXp, xpForLevel(top), ledger));
		}
		for (N n : new ArrayList<>(b.nodes.values())) if ("SKILL".equals(n.kind)) skillDetail(b, n, banked, spicyStew);
		evaluate(b);
		duringQuest(b);
		for (N n : b.nodes.values()) if ("QUEST_POINTS".equals(n.kind)) questPointOptions(b, n, goal);
		relevance(b, goal);
		compareRoutes(b);
		layout(b, goal);
		return output(b, goal, a);
	}

	/**
	 * Nodes on the destination's live mandatory path: reached through requirements and items to bring, never through
	 * alternatives or optional branches, and not below a quest already finished or a diary tier already complete.
	 */
	private Set<String> activeOwners(Build b, N goal, Account a) {
		Set<String> out = new HashSet<>();
		java.util.ArrayDeque<String> q = new java.util.ArrayDeque<>(Collections.singletonList(goal.id));
		while (!q.isEmpty()) {
			N n = b.nodes.get(q.poll());
			if (n == null || out.contains(n.id)) continue;
			// A finished quest or complete tier needs nothing more: neither it nor anything below it reserves supplies.
			if (("QUEST".equals(n.kind) || "MINIQUEST".equals(n.kind)) && "FINISHED".equals(n.detail.get("questState"))) continue;
			if ("DIARY_TIER".equals(n.kind) && Boolean.TRUE.equals(n.detail.get("complete"))) continue;
			out.add(n.id);
			q.addAll(n.requires);
			q.addAll(n.prepares);
		}
		return out;
	}

	/**
	 * Consumed items needed by several unfinished required quests add up: 8 and 2 death runes need 10, so one bank of 8
	 * cannot satisfy both. Items kept (not consumed) are needed once. Only owners on the live mandatory path count.
	 */
	@SuppressWarnings("unchecked")
	private void planDemand(Build b, Set<String> active) {
		Map<String, Long> demand = new HashMap<>();
		Map<String, List<String>> owners = new HashMap<>();
		for (N n : b.nodes.values()) {
			if (!"ITEM".equals(n.kind) || Boolean.FALSE.equals(n.detail.get("consumed"))) continue;
			List<Integer> ids = (List<Integer>) n.detail.get("itemIds");
			if (ids == null || ids.isEmpty()) continue;
			String key = new TreeSet<>(ids).toString();
			long qty = ((Number) n.detail.get("quantity")).longValue();
			for (Object o : (List<Object>) n.detail.getOrDefault("for", Collections.emptyList())) {
				if (!active.contains(String.valueOf(o))) continue;
				demand.merge(key, qty, Long::sum);
				owners.computeIfAbsent(key, x -> new ArrayList<>()).add(String.valueOf(o));
			}
		}
		for (N n : b.nodes.values()) {
			if (!"ITEM".equals(n.kind) || Boolean.FALSE.equals(n.detail.get("consumed"))) continue;
			List<Integer> ids = (List<Integer>) n.detail.get("itemIds");
			if (ids == null || ids.isEmpty()) continue;
			String key = new TreeSet<>(ids).toString();
			List<String> who = owners.getOrDefault(key, Collections.emptyList());
			if (who.size() > 1) {
				n.detail.put("planDemand", demand.get(key));
				n.detail.put("planDemandFrom", who);
			}
		}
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
	@SuppressWarnings("unchecked")
	private static void reserve(Ledger ledger, Map<String, Object> reply) {
		Object proj = reply == null ? null : reply.get("projection");
		Object conf = proj instanceof Map ? ((Map<String, Object>) proj).get("confirmed") : null;
		Object groups = conf instanceof Map ? ((Map<String, Object>) conf).get("groups") : null;
		if (!(groups instanceof List)) return;
		for (Object o : (List<Object>) groups) {
			Map<String, Object> g = (Map<String, Object>) o;
			String item = String.valueOf(g.get("item"));
			if (!item.startsWith("item:")) continue;
			ledger.tenths.merge(Integer.parseInt(item.substring(5)), -((Number) g.get("quantity")).longValue() * 10, Long::sum);
		}
	}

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
		Map<String, Object> auth = authoritative(skill) ? authorityReply(b, skill, target) : null;
		n.detail.put("numericBasis", auth != null ? "AUTHORITY" : "PROVISIONAL");
		if (auth != null) {
			// Completion comes only from the authority's observation of the goal's own kind (never from a projection).
			@SuppressWarnings("unchecked") Map<String, Object> obs = auth.get("observed") instanceof Map ? (Map<String, Object>) auth.get("observed") : null;
			String os = obs == null ? "ERROR" : String.valueOf(obs.get("status"));
			n.detail.put("numericAuthority", authoritySummary(auth));
			if ("COMPLETE".equals(os)) { n.status = DONE; n.sub = "Level " + target + " reached"; return; }
			if (!"NOT_COMPLETE".equals(os)) {
				n.status = UNKNOWN;
				n.sub = "ERROR".equals(os) ? "Numeric authority could not answer" : "Level not verified (" + os.toLowerCase(Locale.ROOT) + ")";
				List<Map<String, Object>> options = new ArrayList<>();
				options.add(authorityOption(auth));
				n.detail.put("options", options);
				return;
			}
		}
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
		if (b.a.levelsStale.contains(skill)) {
			// Saved level below the target proves nothing about now: the player may already have trained it.
			n.status = UNKNOWN;
			n.sub = "Saved level " + have + " · current level not read";
			n.detail.put("levelStale", true);
			return;
		}
		n.status = READY;
		long fromXp = xp != null ? xp : xpForLevel(have);
		long needXp = xpForLevel(target) - fromXp;
		n.detail.put("xpNeeded", needXp);
		n.detail.put("xpNeededIsUpperBound", xp == null);
		n.detail.put("fromXp", fromXp);
		n.sub = "Level " + have + " → " + target;
		Double hours = bestCaseHours(b.a, skill, fromXp, xpForLevel(target));
		if (hours != null) {
			n.detail.put("bestCaseMinutes", Math.round(hours * 60));
			n.sub += " · best case " + hoursText(hours);
		}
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
		if (auth != null) options.add(authorityOption(auth));
		else if (bankedBySkill.containsKey(skill)) {
			// Computed once per skill toward its highest level the destination requires now (never toward a level only
			// an alternative route asks for), so supplies are never counted twice or reserved for an optional path.
			Map<String, Object> banked = new LinkedHashMap<>(bankedBySkill.get(skill));
			if (banked.containsKey("reachesLevel")) {
				int reaches = (Integer) banked.get("reachesLevel");
				banked.put("coversGap", reaches >= target);
				if (reaches < target && banked.get("text") instanceof String)
					banked.put("text", ((String) banked.get("text")).replace(" (enough)", "") + "; not enough for " + target);
			}
			options.add(banked);
		}
		if ("FIREMAKING".equals(skill) && b.a.trainableFiremakingXp != null && b.a.trainableFiremakingXp > 0) {
			double verified = b.a.trainableFiremakingXp;
			Map<String, Object> stock = option("verified-bank-xp", "Verified Firemaking supplies");
			stock.put("text", fmtTenths(Math.round(verified * 10)) + " XP in observed supplies"
				+ (verified >= needXp ? " · enough to train to " + target : ""));
			stock.put("note", "Account-wide estimate. The route's supply allocation is shown separately.");
			options.add(stock);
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
			// Every method is reported (owner directive: no arbitrary limit on progression methods); views page them.
			for (Knowledge.Method m : now) list.add(method(m, needXp, true));
			for (Knowledge.Method m : later) list.add(method(m, needXp, false));
			train.put("text", now.size() + " methods available at level " + have + "; " + later.size() + " unlock before " + target);
			train.put("methods", list);
			train.put("note", "Ordered by XP per action. Rates per hour, AFK suitability and costs are not in the source; slower or AFK methods remain valid choices.");
		}
		options.add(train);
		n.detail.put("options", options);
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> authoritySummary(Map<String, Object> r) {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("schema", r.get("schema"));
		Object kn = r.get("knowledge");
		if (kn instanceof Map) {
			m.put("engine", ((Map<String, Object>) kn).get("engine"));
			m.put("methodsVersion", ((Map<String, Object>) kn).get("methodsVersion"));
			m.put("methodsSha256", ((Map<String, Object>) kn).get("methodsSha256"));
		}
		if (r.get("observed") instanceof Map) m.put("observed", ((Map<String, Object>) r.get("observed")).get("status"));
		m.put("remaining", r.get("remaining"));
		m.put("reachability", r.get("reachability"));
		if ("ERROR".equals(r.get("type")) || r.get("error") != null) m.put("error", r.get("error"));
		return m;
	}

	/** The authority's owned-stock projection as the skill's bank option: confirmed (current stock) and conditional. */
	@SuppressWarnings("unchecked")
	private static Map<String, Object> authorityOption(Map<String, Object> r) {
		Map<String, Object> o = option("bank", "Use owned supplies (authoritative)");
		o.put("authority", "pathfinder.numeric/1");
		Map<String, Object> proj = r.get("projection") instanceof Map ? (Map<String, Object>) r.get("projection") : null;
		if (proj == null) {
			o.put("available", null);
			o.put("text", "The numeric authority gave no projection" + (r.get("error") != null ? ": " + r.get("error") : ""));
			return o;
		}
		Map<String, Object> conf = (Map<String, Object>) proj.get("confirmed"), cond = (Map<String, Object>) proj.get("conditional");
		o.put("confirmed", conf);
		o.put("conditional", cond);
		o.put("reachability", r.get("reachability"));
		boolean reaches = conf != null && Boolean.TRUE.equals(conf.get("reachesTarget"));
		boolean condReaches = cond != null && Boolean.TRUE.equals(cond.get("reachesTarget"));
		o.put("available", reaches);
		o.put("coversGap", reaches);
		o.put("text", reaches ? "Current owned stock reaches the level (" + conf.get("burns") + " actions)"
			: condReaches ? "Only stock last seen in a saved bank would reach it; not confirmed now"
			: "Owned stock reaches level " + (conf == null ? "?" : conf.get("projectedLevel")) + " at most");
		o.put("note", proj.get("note"));
		return o;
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
					// A lower milestone of the same skill can be trained through; a quest gate blocks training, and a gate on
					// a lower milestone blocks every higher one too.
					String rs = status(b, rn, memo, stack);
					if (!"SKILL".equals(rn.kind) && !DONE.equals(rs)) { s = BLOCKED; n.sub = "Needs " + rn.label + " first"; }
					else if ("SKILL".equals(rn.kind) && BLOCKED.equals(rs)) { s = BLOCKED; n.sub = rn.sub; }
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
				// The client's combat level when stated, else the game formula over verified skills.
				Integer have = b.a.combatLevel != null ? b.a.combatLevel : combatLevel(b.a);
				int need = (Integer) n.detail.get("need");
				s = have == null ? UNKNOWN : have >= need ? DONE : READY;
				n.sub = have == null ? "Combat level unknown" : have + " / " + need;
				break;
			}
			case "ITEM":
			case "RECOMMENDATION": {
				@SuppressWarnings("unchecked") List<Integer> ids = (List<Integer>) n.detail.get("itemIds");
				if (ids == null || ids.isEmpty()) {
					@SuppressWarnings("unchecked") List<Map<String, Object>> any = (List<Map<String, Object>>) n.detail.get("eitherOr");
					if (any != null && "ITEM".equals(n.kind)) {
						// Either/or: owning a checkable alternative now meets it; otherwise the other routes can't be read.
						Map<String, Object> met = null;
						List<String> labels = new ArrayList<>();
						for (Map<String, Object> alt : any) {
							@SuppressWarnings("unchecked") List<Integer> altIds = (List<Integer>) alt.get("itemIds");
							labels.add((String) alt.get("label"));
							if (met == null && b.a.ownedNow(altIds) >= ((Number) alt.get("quantity")).longValue()) met = alt;
						}
						s = met != null ? DONE : UNKNOWN;
						n.sub = met != null ? "Have " + met.get("label") : "Check in game · or have " + String.join(" or ", labels);
						break;
					}
					s = "ITEM".equals(n.kind) ? UNKNOWN : INFO;
					n.sub = "ITEM".equals(n.kind) ? "Item not identified · check in game" : "Optional";
					break;
				}
				long need = ((Number) n.detail.get("quantity")).longValue();
				// Shared consumption across the plan: the whole demand must be on hand, not each quest's share.
				if (n.detail.get("planDemand") != null) need = Math.max(need, ((Number) n.detail.get("planDemand")).longValue());
				// Only current evidence proves anything about now: a saved bank never proves an item is owned or missing.
				long now = b.a.ownedNow(ids);
				Long seen = b.a.owned(ids);
				n.detail.put("ownedNow", now);
				n.detail.put("lastSeen", seen);
				n.detail.put("bankNote", b.a.bankNote);
				if (now >= need) { s = DONE; n.sub = "Have " + now; }
				else if (b.a.hasUnreadRuneStorage(ids)) {
					s = UNKNOWN;
					n.sub = "Rune pouch contents unread";
				}
				else if (b.a.ownershipComplete()) {
					s = READY;
					n.sub = "Need " + grouped(need - now) + " more" + (n.detail.get("planDemand") != null ? " (" + grouped(need) + " across " + ((List<?>) n.detail.get("planDemandFrom")).size() + " quests)" : "");
				}
				else {
					s = UNKNOWN;
					n.sub = seen == null ? "No bank evidence" : seen > 0 ? "Last seen " + seen + " · not proof of now" : "Bank not current";
				}
				if ("RECOMMENDATION".equals(n.kind) && !DONE.equals(s)) s = UNKNOWN.equals(s) ? UNKNOWN : INFO;
				break;
			}
			case "SPELLBOOK": {
				// Evaluated only from verified central evidence (VarbitID.SPELLBOOK via Native Account Intelligence).
				String want = (String) n.detail.get("spellbook");
				if (b.a.spellbook == null) { s = UNKNOWN; n.sub = "Spellbook not read"; }
				else if (b.a.spellbook.equals(want)) { s = DONE; n.sub = "On the " + title(want) + " spellbook"; }
				else { s = READY; n.sub = "Currently " + title(b.a.spellbook); }
				break;
			}
			case "GEAR":
				s = UNTRACKED;
				n.sub = "Your choice · not tracked";
				break;
			case "FIGHT": {
				// Readiness depends on gear, prayer and supplies, which aren't read: never assumed. The player's combat
				// level (from verified skills only) is shown beside the enemy's as context.
				s = UNKNOWN;
				Integer cb = combatLevel(b.a);
				Object lvl = n.detail.get("level"), max = n.detail.get("levelMax");
				String enemy = lvl == null ? null : "Level " + lvl + (max != null ? "–" + max : "");
				if (cb != null) n.detail.put("playerCombat", cb);
				n.sub = enemy == null && cb == null ? "Readiness can't be read"
					: (enemy == null ? "" : enemy + " · ") + (cb == null ? "readiness can't be read" : "your combat " + cb + " · "
						// Owner live audit 2026-12-12: worn and carried gear is read centrally; Pathfinder does not assess it.
						+ (b.a.carriedComplete ? "gear not assessed" : "gear not read"));
				break;
			}
			case "ADVICE":
				s = INFO;
				n.sub = Boolean.TRUE.equals(n.detail.get("singleSource")) ? "Advice · single source" : "Advice · never a gate";
				break;
			case "REWARD": {
				String qs = b.a.questState((String) n.detail.get("questId"));
				s = "FINISHED".equals(qs) ? DONE : INFO;
				n.sub = DONE.equals(s) ? "Earned" : Boolean.TRUE.equals(n.detail.get("unlock")) ? "Unlock" : "Reward";
				break;
			}
			case "SOURCE": {
				Object notFor = n.detail.get("notFor");
				if (notFor instanceof List && b.a.accountType != null && ((List<?>) notFor).contains(b.a.accountType)) {
					s = BLOCKED;
					n.sub = "Not available to " + title(b.a.accountType) + " accounts";
					break;
				}
				s = combine(b, n, memo, stack);
				n.sub = READY.equals(s) ? "Can do now" : UNKNOWN.equals(s) ? "Needs evidence" : BLOCKED.equals(s) ? "Needs requirements" : n.sub;
				if (n.detail.get("price") != null && !BLOCKED.equals(s)) n.sub = n.sub + " · " + n.detail.get("price");
				break;
			}
			case "GROUP": {
				// A branch is done only when something in it is actually done; a branch of advice or optional
				// recommendations with nothing owned is information, not a completed step.
				boolean anyDone = false, allInfo = true;
				for (String r : n.requires) {
					String rs = status(b, b.nodes.get(r), memo, stack);
					if (DONE.equals(rs)) anyDone = true;
					if (!INFO.equals(rs)) allInfo = false;
				}
				s = combine(b, n, memo, stack);
				if (allInfo) s = INFO;
				else if ((READY.equals(s) || DONE.equals(s)) && !anyDone) s = INFO;
				else if (READY.equals(s)) s = DONE;
				break;
			}
			case "CHECK":
				if (Boolean.TRUE.equals(n.detail.get("ironmanOnly")) && b.a.accountType != null && !b.a.accountType.contains("IRONMAN")) {
					s = DONE;
					n.sub = "Not needed: Ironman accounts only";
					break;
				}
				if (computable(n.label)) {
					String[] sub = new String[1];
					Boolean m = computedCheck(k, b.a, n.label, sub);
					s = m == null ? UNKNOWN : m ? DONE : BLOCKED;
					n.sub = sub[0];
					break;
				}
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
				n.sub = DONE.equals(s) || READY.equals(s) ? (tier == null ? "Can do now · completion unknown" : "Can do now")
					: UNKNOWN.equals(s) ? "Needs evidence" : "Missing requirements";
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
			if (DONE.equals(rs) || INFO.equals(rs)) continue;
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
		return DONE.equals(s) || INFO.equals(s) ? 0 : READY.equals(s) ? 1 : UNKNOWN.equals(s) ? 2 : 3;
	}

	/**
	 * Quest-point gates the journey can't reach with its own quests get the extra quests a player would do for points:
	 * fewest unmet requirements first, then most points. Points counted toward a gate are the account's verified points
	 * plus every unfinished quest on the mandatory journey that does not itself depend on that gate. The chosen quests
	 * become requirements of the gate (with their whole chains), so the journey includes them; every other candidate
	 * stays listed as an option and the player may swap any of them. Unknown quest points add nothing.
	 */
	private void addQuestPointQuests(Build b, N goal) {
		Integer have = b.a.questPoints(k);
		if (have == null) return;
		for (int round = 0; round < 4; round++) {
			Set<String> closure = new java.util.LinkedHashSet<>();
			java.util.ArrayDeque<String> q = new java.util.ArrayDeque<>(Collections.singletonList(goal.id));
			while (!q.isEmpty()) {
				N n = b.nodes.get(q.poll());
				if (n == null || !closure.add(n.id) || "FINISHED".equals(n.detail.get("questState"))) continue;
				q.addAll(n.requires);
				q.addAll(n.prepares);
			}
			List<N> gates = new ArrayList<>();
			for (String id : closure) { N n = b.nodes.get(id); if ("QUEST_POINTS".equals(n.kind)) gates.add(n); }
			gates.sort(Comparator.comparingInt(n -> (Integer) n.detail.get("need")));
			boolean added = false;
			for (N gate : gates) {
				int need = (Integer) gate.detail.get("need");
				if (have >= need) continue;
				// Quests that need this gate (directly or through other quests) can't count toward it.
				Set<String> after = new HashSet<>();
				for (String id : closure) if (reaches(b, id, gate.id, new HashSet<>())) after.add(id);
				int points = have;
				for (String id : closure) {
					N n = b.nodes.get(id);
					if (("QUEST".equals(n.kind) || "MINIQUEST".equals(n.kind)) && !"FINISHED".equals(n.detail.get("questState"))
						&& !after.contains(id) && n.detail.get("questPoints") instanceof Integer) points += (Integer) n.detail.get("questPoints");
				}
				if (points >= need) continue;
				List<Knowledge.Node> cands = new ArrayList<>();
				for (Knowledge.Node kn : k.nodes.values()) {
					if (!kn.isQuest() || kn.questPointReward <= 0 || closure.contains("quest:" + kn.id) || "FINISHED".equals(b.a.questState(kn.id))) continue;
					if (Boolean.FALSE.equals(b.a.members) && "P2P".equals(kn.type)) continue;
					if (recipeForDisaster(kn) && kn.id.endsWith("FINALE")) continue;
					cands.add(kn);
				}
				Map<String, Integer> unmet = new HashMap<>();
				for (Knowledge.Node kn : cands) {
					int u = 0;
					for (Knowledge.Req r : kn.requires) if (!met(b.a, r)) u++;
					unmet.put(kn.id, u);
				}
				cands.sort(Comparator.<Knowledge.Node>comparingInt(kn -> unmet.get(kn.id))
					.thenComparingInt(kn -> -kn.questPointReward).thenComparing(kn -> kn.id));
				List<String> chosen = new ArrayList<>();
				for (Knowledge.Node kn : cands) {
					if (points >= need) break;
					String qid = b.quest(kn.id);
					if (reaches(b, qid, gate.id, new HashSet<>())) continue;
					gate.requires.add(qid);
					chosen.add(kn.id);
					points += kn.questPointReward;
					added = true;
				}
				gate.detail.put("addedForPoints", chosen);
			}
			if (!added) break;
		}
	}

	/** Whether {@code target} is reachable from {@code from} through requirements and items to bring. */
	private static boolean reaches(Build b, String from, String target, Set<String> seen) {
		if (from.equals(target)) return true;
		if (!seen.add(from)) return false;
		N n = b.nodes.get(from);
		if (n == null) return false;
		for (String r : n.requires) if (reaches(b, r, target, seen)) return true;
		for (String r : n.prepares) if (reaches(b, r, target, seen)) return true;
		return false;
	}

	/**
	 * Explains a quest-point gate: points the journey's own quests bring (every unfinished quest on the destination's
	 * mandatory journey that does not itself need this gate), the quests Pathfinder added to close any gap, and every
	 * other quest the player could swap in instead, best first.
	 */
	private void questPointOptions(Build b, N n, N goal) {
		int need = (Integer) n.detail.get("need");
		Integer have = b.a.questPoints(k);
		@SuppressWarnings("unchecked") List<String> added = n.detail.get("addedForPoints") instanceof List
			? (List<String>) n.detail.get("addedForPoints") : new ArrayList<>();
		Set<String> addedIds = new HashSet<>();
		for (String q : added) addedIds.add("quest:" + q);
		Set<String> closure = new java.util.LinkedHashSet<>();
		java.util.ArrayDeque<String> walk = new java.util.ArrayDeque<>(Collections.singletonList(goal.id));
		while (!walk.isEmpty()) {
			N x = b.nodes.get(walk.poll());
			if (x == null || !closure.add(x.id) || DONE.equals(x.status)) continue;
			walk.addAll(x.requires);
			walk.addAll(x.prepares);
		}
		int planned = 0, addedPoints = 0;
		for (String id : closure) {
			N q = b.nodes.get(id);
			if (!("QUEST".equals(q.kind) || "MINIQUEST".equals(q.kind)) || DONE.equals(q.status) || !(q.detail.get("questPoints") instanceof Integer)) continue;
			int pts = (Integer) q.detail.get("questPoints");
			if (addedIds.contains(id)) { addedPoints += pts; continue; }
			if (reaches(b, id, n.id, new HashSet<>())) continue;
			planned += pts;
		}
		n.detail.put("plannedFromRequiredQuests", planned);
		if (have == null) {
			n.detail.put("options", new ArrayList<>());
			n.detail.put("text", "Quest points need complete quest evidence. The journey's quests add " + planned + ".");
			return;
		}
		int shortBy = Math.max(0, need - have - planned);
		n.detail.put("shortAfterRequiredQuests", shortBy);
		List<Map<String, Object>> cands = new ArrayList<>();
		if (shortBy > 0) {
			for (Knowledge.Node q : k.nodes.values()) {
				if (!q.isQuest() || closure.contains("quest:" + q.id) || q.questPointReward <= 0) continue;
				if ("FINISHED".equals(b.a.questState(q.id)) || b.nodes.containsKey("quest:" + q.id)) continue;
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
		n.detail.put("options", cands); // other quests the player could do instead, best first; views page them
		List<String> addedNames = new ArrayList<>();
		for (String q : added) { Knowledge.Node kn = k.nodes.get(q); addedNames.add(kn == null ? q : kn.name); }
		n.detail.put("text", shortBy == 0
			? "The quests on this journey bring you to " + (have + planned) + " quest points, enough for " + need + "."
			: "The journey's quests bring you to " + (have + planned) + ". Pathfinder added " + String.join(", ", addedNames)
				+ " (+" + addedPoints + ") to reach " + need + "; any other quests with enough points work too.");
		if (BLOCKED.equals(n.status)) n.sub = have + " / " + need + (shortBy == 0 ? " (reached on this journey)" : " (with " + added.size() + " added quest" + (added.size() == 1 ? "" : "s") + ")");
	}

	private void collectRequires(Build b, String id, Set<String> out) {
		N n = b.nodes.get(id);
		if (n == null) return;
		// Mandatory edges only: a quest reachable only through an alternative is not "planned" (owner directive).
		for (String r : n.requires) if (out.add(r)) collectRequires(b, r, out);
		for (String r : n.prepares) if (out.add(r)) collectRequires(b, r, out);
	}

	private boolean met(Account a, Knowledge.Req r) {
		switch (r.kind) {
			case "quest": return "FINISHED".equals(a.questState(r.quest)) || (!"FINISHED".equals(r.state) && "IN_PROGRESS".equals(a.questState(r.quest)));
			case "skill": { Integer l = a.levels.get(r.skill); return l != null && l >= r.level; }
			case "questPoints": { Integer q = a.questPoints(k); return q != null && q >= r.points; }
			default: return true;
		}
	}

	// ------------------------------------------------------------------ relevance (the living map)

	/**
	 * Tags every node by why it matters now. Need flows down from the destination through unfinished nodes only: a
	 * satisfied node stops it, so its routes and alternatives fade but stay. Alternatives of an unsatisfied choice or an
	 * item proven short are candidates; routes to an item whose ownership can't be proven are uncertain. Optional
	 * branches stay optional. When evidence changes (an item is used up, a level is gained) the next plan re-derives it.
	 */
	private void relevance(Build b, N goal) {
		Map<String, Integer> tag = new HashMap<>();
		java.util.ArrayDeque<Object[]> work = new java.util.ArrayDeque<>();
		work.add(new Object[]{goal.id, T_NEEDED});
		while (!work.isEmpty()) {
			Object[] w = work.poll();
			String id = (String) w[0];
			int t = (Integer) w[1];
			if (tag.getOrDefault(id, T_NONE) >= t) continue;
			tag.put(id, t);
			N n = b.nodes.get(id);
			if (n == null || DONE.equals(n.status)) continue;
			for (String r : n.requires) work.add(new Object[]{r, t});
			for (String r : n.prepares) work.add(new Object[]{r, t});
			int alt = "ITEM".equals(n.kind) && UNKNOWN.equals(n.status) ? Math.min(t, T_UNCERTAIN) : Math.min(t, T_CANDIDATE);
			for (List<String> opt : n.alternatives) for (String r : opt) work.add(new Object[]{r, alt});
			for (String r : n.optional) work.add(new Object[]{r, Math.min(t, T_OPTIONAL)});
		}
		for (N n : b.nodes.values()) {
			int t = tag.getOrDefault(n.id, T_NONE);
			n.tag = t;
			String rel;
			if ("REWARD".equals(n.kind)) {
				// A reward is a benefit to earn only while the quest granting it is part of the journey.
				N owner = b.nodes.get("quest:" + n.detail.get("questId"));
				int ot = owner == null ? T_NONE : tag.getOrDefault(owner.id, T_NONE);
				rel = DONE.equals(n.status) ? COMPLETE : ot >= T_CANDIDATE ? BENEFIT : UNNECESSARY;
			}
			else if (DONE.equals(n.status)) rel = COMPLETE;
			else if (t >= T_CANDIDATE) rel = UNKNOWN.equals(n.status) ? UNKNOWN : RELEVANT;
			else if (t == T_UNCERTAIN) rel = UNKNOWN;
			else if (t == T_OPTIONAL) rel = OPTIONAL;
			else rel = UNNECESSARY;
			n.relevance = rel;
			n.actionable = RELEVANT.equals(rel) && READY.equals(n.status) && !"CHOICE".equals(n.kind) && !"GROUP".equals(n.kind)
				&& !"DIARY_TIER".equals(n.kind);
		}
	}

	// ------------------------------------------------------------------ route comparison

	/**
	 * For each node with alternative routes, compares the routes on what the data supports: what each still needs,
	 * XP still to train, coin cost where a price is known, and secondary benefits gained on the way (quest points, XP
	 * rewards, unlocks, XP from making the item). Time is not estimated (no cleared rates data) and says so. The order
	 * is advice only; every route stays available and the player decides.
	 */
	@SuppressWarnings("unchecked")
	private void compareRoutes(Build b) {
		for (N n : b.nodes.values()) {
			if (n.alternatives.size() < 2) continue;
			List<Map<String, Object>> rows = new ArrayList<>();
			for (int i = 0; i < n.alternatives.size(); i++) {
				List<String> opt = n.alternatives.get(i);
				Set<String> closure = new LinkedHashSet<>();
				// A route's own node is the action itself (buy, craft); only what it requires counts as still needed.
				java.util.ArrayDeque<String> q = new java.util.ArrayDeque<>();
				for (String o : opt) {
					N on = b.nodes.get(o);
					if (on != null && "SOURCE".equals(on.kind)) { q.addAll(on.requires); q.addAll(on.prepares); }
					else q.add(o);
				}
				while (!q.isEmpty()) {
					N x = b.nodes.get(q.poll());
					if (x == null || !closure.add(x.id) || DONE.equals(x.status)) continue;
					q.addAll(x.requires);
					q.addAll(x.prepares);
				}
				int unmet = 0, unknown = 0, questPoints = 0, unlocks = 0;
				List<String> needs = new ArrayList<>();
				Map<String, Long> xpToTrain = new TreeMap<>(), xpGained = new TreeMap<>();
				Long coins = null;
				for (String id : closure) {
					N x = b.nodes.get(id);
					if ("CHOICE".equals(x.kind) || "GROUP".equals(x.kind) || DONE.equals(x.status) || INFO.equals(x.status)) continue;
					if (UNKNOWN.equals(x.status)) unknown++;
					else unmet++;
					if (needs.size() < 5) needs.add(x.label);
					if ("SKILL".equals(x.kind) && x.detail.get("xpNeeded") instanceof Number)
						xpToTrain.merge(String.valueOf(x.detail.get("skill")), ((Number) x.detail.get("xpNeeded")).longValue(), Math::max);
					if (("QUEST".equals(x.kind) || "MINIQUEST".equals(x.kind)) && x.detail.get("questPoints") instanceof Number)
						questPoints += ((Number) x.detail.get("questPoints")).intValue();
					for (String r : x.unlocks) {
						N rw = b.nodes.get(r);
						if (rw == null) continue;
						if (rw.detail.get("skill") != null && rw.detail.get("xp") instanceof Number)
							xpGained.merge(title(String.valueOf(rw.detail.get("skill"))), ((Number) rw.detail.get("xp")).longValue(), Long::sum);
						if (Boolean.TRUE.equals(rw.detail.get("unlock"))) unlocks++;
					}
				}
				for (String id : opt) {
					N x = b.nodes.get(id);
					if (x == null || !"SOURCE".equals(x.kind)) continue;
					long qty = n.detail.get("quantity") instanceof Number ? ((Number) n.detail.get("quantity")).longValue() : 1;
					Long c = coinCost(x.detail.get("price"), qty);
					if (c != null) coins = coins == null ? c : coins + c;
					Object recipe = x.detail.get("recipe");
					if (recipe != null) for (List<Knowledge.Recipe> rs : k.recipes.values()) for (Knowledge.Recipe r : rs)
						if (r.id.equals(recipe)) xpGained.merge(title(r.skill), r.xpTenths * qty / 10, Long::sum);
				}
				Map<String, Object> row = new LinkedHashMap<>();
				row.put("option", i);
				row.put("label", i < n.alternativeLabels.size() ? n.alternativeLabels.get(i) : "Way " + (i + 1));
				row.put("status", n.detail.get("optionStatus") instanceof List && i < ((List<?>) n.detail.get("optionStatus")).size()
					? ((List<?>) n.detail.get("optionStatus")).get(i) : worst(b, opt));
				row.put("stillNeeds", unmet);
				row.put("needsEvidence", unknown);
				row.put("firstNeeds", needs);
				row.put("xpToTrain", xpToTrain);
				row.put("coins", coins);
				Map<String, Object> benefits = new LinkedHashMap<>();
				if (questPoints > 0) benefits.put("questPoints", questPoints);
				if (!xpGained.isEmpty()) benefits.put("xp", xpGained);
				if (unlocks > 0) benefits.put("unlocks", unlocks);
				row.put("secondaryBenefits", benefits);
				row.put("time", null);
				rows.add(row);
			}
			List<Map<String, Object>> order = new ArrayList<>(rows);
			order.sort(Comparator.comparingInt((Map<String, Object> r) -> rank(String.valueOf(r.get("status"))))
				.thenComparingInt(r -> (Integer) r.get("stillNeeds") + (Integer) r.get("needsEvidence"))
				.thenComparingLong(r -> ((Map<String, Long>) r.get("xpToTrain")).values().stream().mapToLong(Long::longValue).sum())
				.thenComparingLong(r -> r.get("coins") == null ? Long.MAX_VALUE : (Long) r.get("coins")));
			for (int i = 0; i < order.size(); i++) order.get(i).put("rank", i + 1);
			Map<String, Object> cmp = new LinkedHashMap<>();
			cmp.put("routes", rows);
			cmp.put("orderedBy", "can do now, then fewest unmet requirements, then least XP to train, then fewest coins");
			cmp.put("timeNote", "Time is not estimated: no cleared rates data. Training methods list the actions each would take.");
			cmp.put("advisory", true);
			n.detail.put("comparison", cmp);
		}
	}

	private String worst(Build b, List<String> opt) {
		String os = DONE;
		for (String r : opt) { N x = b.nodes.get(r); if (x != null && rank(x.status) > rank(os)) os = x.status; }
		return os;
	}

	/** Coins for {@code qty} items from a price text: "free", "200 coins", "180 coins each", "400-560 coins each" (low end). */
	static Long coinCost(Object price, long qty) {
		if (price == null) return null;
		String t = String.valueOf(price).toLowerCase(Locale.ROOT).replace(",", "");
		if (t.startsWith("free")) return 0L;
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)(?:\\s*[-–]\\s*\\d+)?\\s*coins?(\\s+each)?").matcher(t);
		if (!m.find()) return null;
		long c = Long.parseLong(m.group(1));
		return m.group(2) != null ? c * qty : c;
	}

	// ------------------------------------------------------------------ layout

	/** Layer 0 holds nodes with no requirements; each node sits one row above its highest requirement; the goal is on top. */
	private void layout(Build b, N goal) {
		Map<String, Integer> memo = new HashMap<>();
		for (N n : b.nodes.values()) if (!"REWARD".equals(n.kind)) n.layer = layer(b, n, memo, new HashSet<>());
		int top = 0;
		for (N n : b.nodes.values()) if (!"REWARD".equals(n.kind)) top = Math.max(top, n.layer);
		goal.layer = Math.max(goal.layer, top);
		// Rewards sit one row above the node that grants them: what the journey opens up next.
		for (N n : b.nodes.values()) for (String r : n.unlocks) { N rn = b.nodes.get(r); if (rn != null) rn.layer = n.layer + 1; }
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
		for (String r : n.prepares) if (!l.contains(r)) l.add(r);
		for (String r : n.optional) if (!l.contains(r)) l.add(r);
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
			if (!n.prepares.isEmpty()) m.put("prepares", n.prepares);
			if (!n.optional.isEmpty()) m.put("optional", n.optional);
			if (!n.unlocks.isEmpty()) m.put("unlocks", n.unlocks);
			m.put("relevance", n.relevance);
			m.put("actionable", n.actionable);
			if (n.tag == T_CANDIDATE || n.tag == T_UNCERTAIN) m.put("alternative", true);
			m.put("detail", n.detail);
			nodes.add(m);
		}
		Map<String, Object> progress = completion(b, goal);
		done = ((Number) progress.get("done")).intValue();
		total = ((Number) progress.get("total")).intValue();
		// Recommended order (the journey): dependency-first from the destination, so each quest's missing prerequisites,
		// training and items to bring come just before it, and the destination is the last step. Siblings follow the
		// Close Goal priority. Advice only: the player may take any available step in any order.
		Set<String> eligible = new HashSet<>();
		java.util.Comparator<N> priority = priority(b);
		for (N n : ordered)
			// Player choices and required encounters are parts of preparation or of their quest, not separate work.
			if (!DONE.equals(n.status) && n.tag == T_NEEDED && !"CHOICE".equals(n.kind) && !"GROUP".equals(n.kind)
				&& !UNTRACKED.equals(n.status) && !"FIGHT".equals(n.kind) && !Boolean.TRUE.equals(n.detail.get("duringQuest"))) eligible.add(n.id);
		// Sibling order for the journey: prerequisite gates first (the smallest remaining subtree first, so quick quests
		// come early), then training (lowest level first, so skills rise as quests need them), then items to bring last.
		Map<String, Integer> size = new HashMap<>(), peak = new HashMap<>();
		java.util.Comparator<N> journeyOrder = java.util.Comparator.<N>comparingInt(c ->
				"SKILL".equals(c.kind) ? 1 : "ITEM".equals(c.kind) || "SOURCE".equals(c.kind) || "SPELLBOOK".equals(c.kind) ? 2
				: "QUEST_POINTS".equals(c.kind) ? 3 : 0)
			.thenComparingInt(c -> READY.equals(c.status) ? 0 : UNKNOWN.equals(c.status) ? 1 : 2)
			// Lower-level branches first, so the journey rises from early quests to endgame ones.
			.thenComparingInt(c -> "SKILL".equals(c.kind) || "ITEM".equals(c.kind) ? 0 : peakLevel(b, c, eligible, peak))
			.thenComparingInt(c -> "SKILL".equals(c.kind) || "ITEM".equals(c.kind) ? 0 : subtree(b, c, eligible, size))
			.thenComparingInt(c -> "SKILL".equals(c.kind) && c.detail.get("level") instanceof Number ? ((Number) c.detail.get("level")).intValue() : 0)
			.thenComparing(priority);
		List<String> route = new ArrayList<>();
		Set<String> visited = new HashSet<>();
		// Iterative post-order (deep requirement chains must not exhaust the stack).
		java.util.ArrayDeque<Object[]> stack = new java.util.ArrayDeque<>();
		stack.push(new Object[]{goal, null});
		visited.add(goal.id);
		while (!stack.isEmpty()) {
			Object[] top = stack.peek();
			N n = (N) top[0];
			@SuppressWarnings("unchecked") java.util.Iterator<N> it = (java.util.Iterator<N>) top[1];
			if (it == null) {
				List<N> kids = new ArrayList<>();
				if (!DONE.equals(n.status)) {
					for (String r : n.requires) { N c = b.nodes.get(r); if (c != null) kids.add(c); }
					for (String r : n.prepares) { N c = b.nodes.get(r); if (c != null && !kids.contains(c)) kids.add(c); }
				}
				kids.sort(journeyOrder);
				it = kids.iterator();
				top[1] = it;
			}
			N next = null;
			while (it.hasNext()) {
				N c = it.next();
				if (visited.add(c.id)) { next = c; break; }
			}
			if (next != null) stack.push(new Object[]{next, null});
			else {
				stack.pop();
				if (eligible.contains(n.id)) route.add(n.id);
			}
		}
		Integer qpHave = a.questPoints(k);
		route = itemsBeforeUse(b, stableOrder(b, scheduleQuestPoints(b, route, a, journeyOrder), qpHave == null ? 0 : qpHave));
		// Next steps follow the journey: actionable steps in route order first, then any other actionable step.
		Map<String, Integer> pos = new HashMap<>();
		for (int i = 0; i < route.size(); i++) pos.put(route.get(i), i);
		List<N> nextNodes = new ArrayList<>();
		for (N n : ordered) if (n.actionable && n.tag == T_NEEDED) nextNodes.add(n);
		// Items for a quest that can't start yet wait until everything else available has been listed.
		Set<String> bringNow = new HashSet<>();
		for (N o : b.nodes.values()) if (READY.equals(o.status)) bringNow.addAll(o.prepares);
		nextNodes.sort(java.util.Comparator.<N>comparingInt(n -> "ITEM".equals(n.kind) && !bringNow.contains(n.id) ? 1 : 0)
			.thenComparingInt(n -> pos.getOrDefault(n.id, Integer.MAX_VALUE)).thenComparing(priority));
		List<String> next = new ArrayList<>();
		for (N n : nextNodes) next.add(n.id);
		Map<String, Object> out = new LinkedHashMap<>();
		out.put("schema", "pathfinder.goals.plan/1");
		out.put("goal", goal.id);
		out.put("goalLabel", goal.label);
		out.put("goalStatus", goal.status);
		out.put("account", a.name);
		out.put("progress", progress);
		out.put("evidence", map("skills", a.levels.size(), "accountType", a.accountType, "questsComplete", a.questsComplete, "bank", a.bank != null,
			"bankComplete", a.bankComplete, "bankNote", a.bankNote, "diariesComplete", a.diariesComplete,
			"carriedComplete", a.carriedComplete));
		out.put("nextSteps", next);
		out.put("route", route);
		out.put("trainingEstimate", trainingEstimate(b, route));
		out.put("nodes", nodes);
		out.put("views", views(b, goal, ordered, next));
		out.put("knowledge", map("questHelper", k.questHelperCommit, "factSheets", new ArrayList<>(k.facts.keySet())));
		return out;
	}

	/**
	 * Keeps the journey's order wherever it is already consistent and otherwise moves a step just after the last of its
	 * own requirements and items: a stable topological order (earliest position first among the steps that are ready).
	 */
	private static List<String> stableOrder(Build b, List<String> route, int questPoints) {
		Map<String, Integer> pos = new HashMap<>();
		for (int i = 0; i < route.size(); i++) pos.put(route.get(i), i);
		Map<String, Integer> pending = new HashMap<>();
		Map<String, List<String>> dependents = new HashMap<>();
		for (String id : route) {
			N n = b.nodes.get(id);
			Set<String> deps = new HashSet<>();
			for (String r : n.requires) if (pos.containsKey(r)) deps.add(r);
			for (String r : n.prepares) if (pos.containsKey(r)) deps.add(r);
			deps.remove(id);
			pending.put(id, deps.size());
			for (String d : deps) dependents.computeIfAbsent(d, x -> new ArrayList<>()).add(id);
		}
		java.util.PriorityQueue<String> ready = new java.util.PriorityQueue<>(Comparator.comparingInt(pos::get));
		for (String id : route) if (pending.get(id) == 0) ready.add(id);
		List<String> out = new ArrayList<>();
		Set<String> placed = new HashSet<>();
		List<String> waiting = new ArrayList<>();
		int qp = questPoints;
		while (out.size() < route.size()) {
			String next = ready.poll();
			// A quest-point gate waits until enough quests are done, unless nothing else can be done first.
			while (next != null && "QUEST_POINTS".equals(b.nodes.get(next).kind)
					&& b.nodes.get(next).detail.get("need") instanceof Integer && (Integer) b.nodes.get(next).detail.get("need") > qp) {
				waiting.add(next);
				next = ready.poll();
			}
			if (next == null && !waiting.isEmpty()) next = waiting.remove(0);
			if (next == null) { // a cycle in the source data: keep the original order for what remains
				for (String id : route) if (!placed.contains(id)) { next = id; break; }
			}
			ready.addAll(waiting);
			waiting.clear();
			if (!placed.add(next)) continue;
			out.add(next);
			N placedNode = b.nodes.get(next);
			if (("QUEST".equals(placedNode.kind) || "MINIQUEST".equals(placedNode.kind)) && placedNode.detail.get("questPoints") instanceof Integer)
				qp += (Integer) placedNode.detail.get("questPoints");
			for (String d : dependents.getOrDefault(next, Collections.emptyList()))
				if (pending.merge(d, -1, Integer::sum) == 0 && !placed.contains(d)) ready.add(d);
		}
		return out;
	}

	/**
	 * Each item to bring goes directly before the first step on the route that uses it, keeping the order among items
	 * for the same step. Items depend on nothing on the route, so moving them later never breaks an order.
	 */
	private static List<String> itemsBeforeUse(Build b, List<String> route) {
		Map<String, Integer> pos = new HashMap<>();
		for (int i = 0; i < route.size(); i++) pos.put(route.get(i), i);
		Map<String, List<String>> before = new HashMap<>();
		Set<String> moved = new HashSet<>();
		for (String id : route) {
			N n = b.nodes.get(id);
			if (!"ITEM".equals(n.kind)) continue;
			String first = null;
			for (String other : route) {
				N o = b.nodes.get(other);
				if (o.prepares.contains(id) || o.requires.contains(id)) { first = other; break; }
			}
			if (first == null || pos.get(first) < pos.get(id)) continue;
			before.computeIfAbsent(first, x -> new ArrayList<>()).add(id);
			moved.add(id);
		}
		List<String> out = new ArrayList<>(route.size());
		for (String id : route) {
			if (moved.contains(id)) continue;
			out.addAll(before.getOrDefault(id, Collections.emptyList()));
			out.add(id);
		}
		return out;
	}

	private static boolean milestone(N n) {
		return "QUEST".equals(n.kind) || "MINIQUEST".equals(n.kind) || "DIARY_TIER".equals(n.kind) || "GOAL".equals(n.kind);
	}

	/**
	 * Orders the journey by quest. Quests (and miniquests, diary tiers and the destination) are scheduled first: each
	 * after every quest it depends on, and among those available the one needing the lowest skill levels, so the path
	 * rises from early quests to endgame ones across every destination at once; whenever possible a quest also waits
	 * until enough quests are done for its quest-point gate (the account's verified points plus those earned earlier
	 * on the route). Then each quest's chapter is built just in time: the training, items and other steps it still
	 * needs that no earlier chapter already covered, right before it. A skill level shared by many quests therefore
	 * appears with the first quest that needs it, never with an unrelated later quest.
	 */
	private List<String> scheduleQuestPoints(Build b, List<String> route, Account a, java.util.Comparator<N> journeyOrder) {
		Set<String> eligible = new java.util.LinkedHashSet<>(route);
		List<String> quests = new ArrayList<>();
		for (String id : route) if (milestone(b.nodes.get(id))) quests.add(id);
		int n = quests.size();
		Map<String, Integer> index = new HashMap<>();
		for (int i = 0; i < n; i++) index.put(quests.get(i), i);
		int[] need = new int[n], gain = new int[n], peak = new int[n];
		List<Set<String>> deps = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			N m = b.nodes.get(quests.get(i));
			if (m.detail.get("questPoints") instanceof Integer) gain[i] = (Integer) m.detail.get("questPoints");
			Set<String> d = new HashSet<>(), seen = new HashSet<>();
			java.util.ArrayDeque<String> q = new java.util.ArrayDeque<>();
			q.addAll(m.requires);
			q.addAll(m.prepares);
			while (!q.isEmpty()) {
				N x = b.nodes.get(q.poll());
				if (x == null || !seen.add(x.id) || DONE.equals(x.status)) continue;
				if (index.containsKey(x.id)) { d.add(x.id); continue; } // another quest: scheduled before this one
				if ("QUEST_POINTS".equals(x.kind) && x.detail.get("need") instanceof Integer) need[i] = Math.max(need[i], (Integer) x.detail.get("need"));
				if ("SKILL".equals(x.kind) && x.detail.get("level") instanceof Number) peak[i] = Math.max(peak[i], ((Number) x.detail.get("level")).intValue());
				q.addAll(x.requires);
				q.addAll(x.prepares);
			}
			deps.add(d);
		}
		Integer have = a.questPoints(k);
		int qp = have == null ? 0 : have;
		List<String> order = new ArrayList<>();
		Set<String> done = new HashSet<>();
		boolean[] used = new boolean[n];
		for (int placed = 0; placed < n; placed++) {
			int pick = -1, fallback = -1;
			for (int i = 0; i < n; i++) {
				if (used[i] || !done.containsAll(deps.get(i))) continue;
				if ("GOAL".equals(b.nodes.get(quests.get(i)).kind) && placed < n - 1) continue;
				if (fallback < 0 || peak[i] < peak[fallback]) fallback = i;
				if (need[i] <= qp && (pick < 0 || peak[i] < peak[pick])) pick = i;
			}
			if (pick < 0) pick = fallback;
			if (pick < 0) for (int i = 0; i < n; i++) if (!used[i]) { pick = i; break; } // a cycle in the source data
			used[pick] = true;
			order.add(quests.get(pick));
			done.add(quests.get(pick));
			qp += gain[pick];
		}
		// Build each chapter just in time: everything the quest still needs that no earlier chapter emitted.
		List<String> out = new ArrayList<>();
		Set<String> emitted = new HashSet<>();
		for (String quest : order) emitBefore(b, b.nodes.get(quest), eligible, index, emitted, out, journeyOrder);
		for (String id : route) if (emitted.add(id)) out.add(id); // anything not reached from a quest keeps its place at the end
		return out;
	}

	/** Post-order emission of a quest's outstanding needs (never another quest: those are already scheduled). */
	private static void emitBefore(Build b, N quest, Set<String> eligible, Map<String, Integer> quests, Set<String> emitted,
			List<String> out, java.util.Comparator<N> journeyOrder) {
		java.util.ArrayDeque<Object[]> stack = new java.util.ArrayDeque<>();
		Set<String> visited = new HashSet<>();
		stack.push(new Object[]{quest, null});
		visited.add(quest.id);
		while (!stack.isEmpty()) {
			Object[] top = stack.peek();
			N x = (N) top[0];
			@SuppressWarnings("unchecked") java.util.Iterator<N> it = (java.util.Iterator<N>) top[1];
			if (it == null) {
				List<N> kids = new ArrayList<>();
				if (!DONE.equals(x.status)) {
					for (String r : x.requires) { N c = b.nodes.get(r); if (c != null && (c == quest || !quests.containsKey(c.id))) kids.add(c); }
					for (String r : x.prepares) { N c = b.nodes.get(r); if (c != null && !kids.contains(c) && !quests.containsKey(c.id)) kids.add(c); }
				}
				kids.sort(journeyOrder);
				it = kids.iterator();
				top[1] = it;
			}
			N next = null;
			while (it.hasNext()) {
				N c = it.next();
				if (!emitted.contains(c.id) && visited.add(c.id)) { next = c; break; }
			}
			if (next != null) stack.push(new Object[]{next, null});
			else {
				stack.pop();
				if (eligible.contains(x.id) && emitted.add(x.id)) out.add(x.id);
			}
		}
	}

	/** The highest outstanding skill level needed at or below a node (0 when none), memoized. */
	private static int peakLevel(Build b, N root, Set<String> eligible, Map<String, Integer> memo) {
		Integer m = memo.get(root.id);
		if (m != null) return m;
		Set<String> seen = new HashSet<>();
		java.util.ArrayDeque<String> q = new java.util.ArrayDeque<>(Collections.singletonList(root.id));
		int top = 0;
		while (!q.isEmpty()) {
			N n = b.nodes.get(q.poll());
			if (n == null || !seen.add(n.id) || DONE.equals(n.status)) continue;
			if ("SKILL".equals(n.kind) && eligible.contains(n.id) && n.detail.get("level") instanceof Number)
				top = Math.max(top, ((Number) n.detail.get("level")).intValue());
			q.addAll(n.requires);
			q.addAll(n.prepares);
		}
		memo.put(root.id, top);
		return top;
	}

	/** Eligible (outstanding, needed) steps at or below a node, memoized; cycles count once. */
	private static int subtree(Build b, N root, Set<String> eligible, Map<String, Integer> memo) {
		Integer m = memo.get(root.id);
		if (m != null) return m;
		Set<String> seen = new HashSet<>();
		java.util.ArrayDeque<String> q = new java.util.ArrayDeque<>(Collections.singletonList(root.id));
		int count = 0;
		while (!q.isEmpty()) {
			N n = b.nodes.get(q.poll());
			if (n == null || !seen.add(n.id) || DONE.equals(n.status)) continue;
			if (eligible.contains(n.id)) count++;
			q.addAll(n.requires);
			q.addAll(n.prepares);
		}
		memo.put(root.id, count);
		return count;
	}

	/**
	 * Close Goal priority (advice only; the player may pick any available step). Actionable before not actionable. Then
	 * by class: gates on the mandatory path, and items to bring for a quest that can be started now (scheduled just
	 * before their consumer); then training; then ways to obtain items; then items for quests not yet startable. Within
	 * a class, the step that unblocks the most outstanding work first, then the larger level gap, then map order.
	 */
	private java.util.Comparator<N> priority(Build b) {
		Map<String, List<String>> up = new HashMap<>();
		for (N n : b.nodes.values()) {
			if (DONE.equals(n.status) || n.tag != T_NEEDED) continue;
			for (String r : n.requires) up.computeIfAbsent(r, x -> new ArrayList<>()).add(n.id);
			for (String r : n.prepares) up.computeIfAbsent(r, x -> new ArrayList<>()).add(n.id);
		}
		Map<String, Integer> unblocks = new HashMap<>(), cls = new HashMap<>(), gap = new HashMap<>();
		for (N n : b.nodes.values()) {
			if (n.tag != T_NEEDED || DONE.equals(n.status)) continue;
			Set<String> seen = new HashSet<>();
			java.util.ArrayDeque<String> q = new java.util.ArrayDeque<>(up.getOrDefault(n.id, Collections.emptyList()));
			while (!q.isEmpty()) {
				String id = q.poll();
				if (seen.add(id)) q.addAll(up.getOrDefault(id, Collections.emptyList()));
			}
			unblocks.put(n.id, seen.size());
			int c;
			switch (n.kind) {
				case "SKILL": c = 1; break;
				case "SOURCE": c = 2; break;
				case "ITEM": {
					boolean now = false;
					for (String o : up.getOrDefault(n.id, Collections.emptyList())) {
						N owner = b.nodes.get(o);
						if (owner.prepares.contains(n.id) && READY.equals(owner.status)) now = true;
					}
					c = now ? 0 : 3;
					break;
				}
				default: c = 0;
			}
			cls.put(n.id, c);
			if ("SKILL".equals(n.kind) && n.detail.get("level") instanceof Number && n.detail.get("haveLevel") instanceof Number)
				gap.put(n.id, ((Number) n.detail.get("level")).intValue() - ((Number) n.detail.get("haveLevel")).intValue());
		}
		return java.util.Comparator.<N>comparingInt(n -> n.actionable ? 0 : READY.equals(n.status) ? 1 : 2)
			.thenComparingInt(n -> cls.getOrDefault(n.id, 4))
			.thenComparingInt(n -> -unblocks.getOrDefault(n.id, 0))
			.thenComparingInt(n -> -gap.getOrDefault(n.id, 0));
	}

	/**
	 * The completion model. Units are the destination's mandatory journey: every node reached from it through
	 * requirements and items to bring (never alternatives, optional prep or rewards), completed parts included, so the
	 * denominator depends on the destination and the knowledge, never on the account: finishing work moves units from
	 * remaining to done and never shrinks the total. Each unit is in exactly one class:
	 * done (verified, or covered: reached only through finished work, which proves it was met), unknown (mandatory, but
	 * no qualified evidence yet) or remaining. done + unknown + remaining = total, so 100% means every unit is verified.
	 * Not units: structural nodes (choices, groups), player choices untracked by design (counted as {@code untracked}),
	 * and required encounters, which are parts of their quest and complete with it (counted as {@code encounters}).
	 */
	private Map<String, Object> completion(Build b, N goal) {
		Set<String> all = new java.util.LinkedHashSet<>(), open = new HashSet<>();
		java.util.ArrayDeque<String> q = new java.util.ArrayDeque<>(Collections.singletonList(goal.id));
		// Quests added to reach a quest-point gate are the player's choice (any quests with enough points will do): the
		// gate itself is the unit, so the denominator never depends on which quests fill it.
		while (!q.isEmpty()) {
			N n = b.nodes.get(q.poll());
			if (n == null || !all.add(n.id)) continue;
			if (!"QUEST_POINTS".equals(n.kind)) q.addAll(n.requires);
			q.addAll(n.prepares);
		}
		q.add(goal.id);
		while (!q.isEmpty()) {
			N n = b.nodes.get(q.poll());
			if (n == null || !open.add(n.id) || DONE.equals(n.status)) continue;
			if (!"QUEST_POINTS".equals(n.kind)) q.addAll(n.requires);
			q.addAll(n.prepares);
		}
		int done = 0, unknown = 0, remaining = 0, untracked = 0, encounters = 0;
		for (String id : all) {
			N n = b.nodes.get(id);
			if ("CHOICE".equals(n.kind) || "GROUP".equals(n.kind)) continue;
			if (UNTRACKED.equals(n.status)) { untracked++; continue; }
			if ("FIGHT".equals(n.kind)) { encounters++; continue; }
			if (Boolean.TRUE.equals(n.detail.get("duringQuest"))) continue; // handed out by the quest itself
			// A skill milestone counts only when a mandatory step needs that level (not only a quest chosen for points).
			if ("SKILL".equals(n.kind) && n.detail.get("for") instanceof List) {
				boolean mandatory = false;
				for (Object f : (List<?>) n.detail.get("for")) if (all.contains(String.valueOf(f))) { mandatory = true; break; }
				if (!mandatory) continue;
			}
			if (DONE.equals(n.status) || !open.contains(id)) done++;
			else if (UNKNOWN.equals(n.status)) unknown++;
			else remaining++;
		}
		Map<String, Object> m = map("done", done, "total", done + unknown + remaining, "remaining", remaining, "unknown", unknown);
		m.put("untracked", untracked);
		m.put("encounters", encounters);
		m.put("model", "pathfinder.completion/1");
		return m;
	}

	/**
	 * Two presentations of the same plan. The big tree is every node (the map draws them all, fading what is no longer
	 * needed). The close-goal view lists, by id, what matters now: actionable steps, the destination's outstanding
	 * requirements, needed nodes that offer alternatives, items still to bring, optional preparation, and benefits.
	 */
	private Map<String, Object> views(Build b, N goal, List<N> ordered, List<String> next) {
		List<String> outstanding = new ArrayList<>(), alternatives = new ArrayList<>(), bring = new ArrayList<>(),
			opportunities = new ArrayList<>(), benefits = new ArrayList<>(), unknown = new ArrayList<>(), shared = new ArrayList<>(),
			choices = new ArrayList<>(), fights = new ArrayList<>();
		for (String r : goal.requires) if (!DONE.equals(b.nodes.get(r).status)) outstanding.add(r);
		for (String r : goal.prepares) if (!DONE.equals(b.nodes.get(r).status)) bring.add(r);
		for (N n : ordered) {
			if (n.tag == T_NEEDED && !DONE.equals(n.status)) {
				boolean hasOptions = !n.alternatives.isEmpty() || ("SKILL".equals(n.kind) && n.detail.get("options") != null)
					|| ("QUEST_POINTS".equals(n.kind) && n.detail.get("options") != null);
				if (hasOptions) alternatives.add(n.id);
				if (UNKNOWN.equals(n.relevance) && !"FIGHT".equals(n.kind)) unknown.add(n.id);
				if (UNTRACKED.equals(n.status)) choices.add(n.id);
				if ("FIGHT".equals(n.kind)) fights.add(n.id);
				Object f = n.detail.get("for");
				if ("SKILL".equals(n.kind) && f instanceof List && ((List<?>) f).size() > 1) shared.add(n.id);
			}
			if (OPTIONAL.equals(n.relevance) && !"GROUP".equals(n.kind)) opportunities.add(n.id);
			if ("REWARD".equals(n.kind)) benefits.add(n.id);
		}
		Map<String, Object> close = new LinkedHashMap<>();
		close.put("destination", goal.id);
		close.put("actionable", next);
		close.put("outstanding", outstanding);
		close.put("itemsToBring", bring);
		close.put("alternatives", alternatives);
		close.put("needsEvidence", unknown);
		close.put("playerChoices", choices);
		close.put("requiredEncounters", fights);
		close.put("servesSeveral", shared);
		close.put("optionalPrep", opportunities);
		close.put("benefits", benefits);
		Map<String, Object> v = new LinkedHashMap<>();
		v.put("bigTree", map("nodes", ordered.size(), "note", "Every node is kept; relevance decides emphasis, never presence."));
		v.put("closeGoal", close);
		return v;
	}

	private static Map<String, Object> map(Object... kv) {
		Map<String, Object> m = new LinkedHashMap<>();
		for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
		return m;
	}
}
