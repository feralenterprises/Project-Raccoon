package com.feralenterprises.raccoon.playtest.r02.pathfinder.goals;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Read-only game knowledge for goal planning: the quest, miniquest and achievement-diary requirement graph
 * ({@code quest-helper-graph.json}) and skill methods, banked-XP recipes and boost ceilings ({@code methods.json}).
 * Both files are generated from pinned upstream open-source code; see their {@code upstream} blocks.
 */
public final class Knowledge {
	/** One requirement as extracted. Unclassified requirements keep kind {@code other} and their source text. */
	public static final class Req {
		public final String kind, quest, state, skill, name, text, logic, collection, sourceFile, spellbook;
		public final Integer level, points, sourceLine;
		public final Boolean boostable, consumed;
		public final long quantity;
		public final List<Integer> itemIds;
		public final List<Req> of;

		@SuppressWarnings("unchecked")
		public Req(Map<String, Object> m) {
			kind = (String) m.get("kind");
			quest = (String) m.get("quest");
			state = (String) m.get("state");
			skill = (String) m.get("skill");
			spellbook = (String) m.get("spellbook");
			name = (String) m.get("name");
			Object t = m.get("text") != null ? m.get("text") : m.get("class");
			text = t == null ? null : String.valueOf(t);
			logic = (String) m.get("logic");
			collection = (String) m.get("collection");
			level = m.get("level") == null ? null : ((Long) m.get("level")).intValue();
			points = m.get("points") == null ? null : ((Long) m.get("points")).intValue();
			boostable = (Boolean) m.get("boostable");
			consumed = (Boolean) m.get("consumed");
			quantity = m.get("quantity") == null ? 1 : ((Number) m.get("quantity")).longValue();
			List<Integer> ids = new ArrayList<>();
			if (m.get("itemIds") != null) for (Object o : (List<Object>) m.get("itemIds")) ids.add(((Long) o).intValue());
			itemIds = Collections.unmodifiableList(ids);
			List<Req> sub = new ArrayList<>();
			if (m.get("of") != null) for (Object o : (List<Object>) m.get("of")) sub.add(new Req((Map<String, Object>) o));
			of = Collections.unmodifiableList(sub);
			Map<String, Object> src = (Map<String, Object>) m.get("source");
			sourceFile = src == null ? null : (String) src.get("file");
			sourceLine = src == null || src.get("line") == null ? null : ((Long) src.get("line")).intValue();
		}
	}

	/** A diary task; {@code alternatives} holds more than one requirement set when the task can be done two ways. */
	public static final class Task {
		public final String title;
		public final List<List<Req>> alternatives;

		Task(String title, List<List<Req>> alternatives) {
			this.title = title;
			this.alternatives = alternatives;
		}
	}

	/** A quest, miniquest, diary tier or other Quest Helper entry. */
	public static final class Node {
		public final String id, name, type, difficulty, sourceFile;
		public final int questPointReward;
		/** Diary tiers: the client varbit Quest Helper reads for completion and the value that means complete; else null. */
		public final Integer completionVarbit, completionAtLeast;
		public final List<Req> requires;
		public final List<Task> tasks;
		/**
		 * Quest preparation facts as extracted from the helper (items, recommended, combat, rewards), raw. Read them through
		 * {@link Knowledge#factSheet}, which merges every source; never read both, or facts would be counted twice.
		 */
		final Map<String, Object> extras;

		@SuppressWarnings("unchecked")
		Node(Map<String, Object> m) {
			id = (String) m.get("id");
			name = (String) m.get("name");
			type = (String) m.get("type");
			difficulty = (String) m.get("difficulty");
			questPointReward = m.get("questPointReward") == null ? 0 : ((Long) m.get("questPointReward")).intValue();
			Map<String, Object> cv = (Map<String, Object>) m.get("completionVarbit");
			completionVarbit = cv == null ? null : ((Long) cv.get("id")).intValue();
			completionAtLeast = cv == null ? null : ((Long) cv.get("completeAtLeast")).intValue();
			List<Req> r = new ArrayList<>();
			for (Object o : (List<Object>) m.get("requires")) r.add(new Req((Map<String, Object>) o));
			requires = Collections.unmodifiableList(r);
			List<Task> t = new ArrayList<>();
			if (m.get("tasks") != null) for (Object o : (List<Object>) m.get("tasks")) {
				Map<String, Object> tm = (Map<String, Object>) o;
				List<List<Req>> alts = new ArrayList<>();
				List<Object> raw = tm.get("alternatives") != null ? (List<Object>) tm.get("alternatives")
					: Collections.singletonList(Collections.singletonMap("requires", tm.get("requires")));
				for (Object a : raw) {
					List<Req> set = new ArrayList<>();
					for (Object ro : (List<Object>) ((Map<String, Object>) a).get("requires")) set.add(new Req((Map<String, Object>) ro));
					alts.add(Collections.unmodifiableList(set));
				}
				t.add(new Task((String) tm.get("title"), Collections.unmodifiableList(alts)));
			}
			tasks = Collections.unmodifiableList(t);
			Map<String, Object> src = (Map<String, Object>) m.get("source");
			sourceFile = src == null ? null : (String) src.get("file");
			Map<String, Object> ex = new LinkedHashMap<>();
			for (String key : new String[]{"items", "recommended", "combat", "rewards"}) if (m.get(key) != null) ex.put(key, m.get(key));
			extras = Collections.unmodifiableMap(ex);
		}

		public boolean isQuest() {
			return "F2P".equals(type) || "P2P".equals(type);
		}

		public boolean isMiniquest() {
			return "MINIQUEST".equals(type);
		}

		public boolean isDiary() {
			return "ACHIEVEMENT_DIARY".equals(type);
		}
	}

	/** A training method from the RuneLite skill calculator. XP is in exact tenths. */
	public static final class Method {
		public final String id, skill, name;
		public final int level;
		public final long xpTenths;

		Method(Map<String, Object> m) {
			id = (String) m.get("id");
			skill = (String) m.get("skill");
			name = (String) m.get("name");
			level = ((Long) m.get("level")).intValue();
			xpTenths = tenths(m.get("xp"));
		}
	}

	/** A Banked Experience recipe: consume bank items for XP. */
	public static final class Recipe {
		public final String id, skill, name, inputGroup;
		public final int level;
		public final long xpTenths;
		public final boolean rng, byDose, secondariesCustom;
		public final List<Integer> inputIds;
		/** Secondary item id to quantity in exact tenths of an item. */
		public final Map<Integer, Long> secondaries;
		/** Output item id when the recipe produces an item another recipe can use, else null. */
		public final Integer outputId;

		@SuppressWarnings("unchecked")
		Recipe(Map<String, Object> m) {
			id = (String) m.get("id");
			skill = (String) m.get("skill");
			name = (String) m.get("name");
			inputGroup = (String) m.get("inputGroup");
			level = ((Long) m.get("level")).intValue();
			xpTenths = tenths(m.get("xp"));
			rng = Boolean.TRUE.equals(m.get("rng"));
			byDose = Boolean.TRUE.equals(m.get("byDose"));
			secondariesCustom = Boolean.TRUE.equals(m.get("secondariesCustom"));
			List<Integer> in = new ArrayList<>();
			for (Object o : (List<Object>) m.get("inputItemIds")) in.add(((Long) o).intValue());
			inputIds = Collections.unmodifiableList(in);
			Map<Integer, Long> sec = new LinkedHashMap<>();
			for (Object o : (List<Object>) m.get("secondaries")) {
				Map<String, Object> s = (Map<String, Object>) o;
				sec.merge(((Long) s.get("itemId")).intValue(), tenths(s.get("quantity")), Long::sum);
			}
			secondaries = Collections.unmodifiableMap(sec);
			Map<String, Object> out = (Map<String, Object>) m.get("output");
			outputId = out == null || out.get("itemId") == null ? null : ((Long) out.get("itemId")).intValue();
		}
	}

	static long tenths(Object n) {
		if (n instanceof Long) return (Long) n * 10;
		return Math.round(((Double) n) * 10.0);
	}

	public final Map<String, Node> nodes = new LinkedHashMap<>();
	public final Map<String, List<Method>> methods = new LinkedHashMap<>();
	public final Map<String, List<Recipe>> recipes = new LinkedHashMap<>();
	public final Map<String, Integer> boosts = new LinkedHashMap<>();
	/** Skill to its unlock entry (requiresQuest, routeNote, alternativeQuest, source), from skill-unlocks.json. */
	public final Map<String, Map<String, Object>> skillUnlocks = new LinkedHashMap<>();
	public final String questHelperCommit;
	/** Item id to the Banked Experience recipes that make it: generic crafting routes for any item. */
	public final Map<Integer, List<Recipe>> producers = new LinkedHashMap<>();
	/**
	 * Quest id to its fact sheet ({@code pathfinder.reference-map/1}): start/later timing, items to bring with sources,
	 * optional combat prep, recommendations, rewards and unlocks. Empty in the bundled knowledge: sheets carry
	 * Wiki-derived facts that are held for owner clearance before they ship, so they are supplied with {@link #withFacts}.
	 */
	public final Map<String, Map<String, Object>> facts;

	@SuppressWarnings("unchecked")
	public Knowledge(String graphJson, String methodsJson) {
		this(graphJson, methodsJson, null);
	}

	@SuppressWarnings("unchecked")
	public Knowledge(String graphJson, String methodsJson, String unlocksJson) {
		facts = Collections.emptyMap();
		Map<String, Object> g = (Map<String, Object>) Json.parse(graphJson);
		questHelperCommit = (String) ((Map<String, Object>) g.get("upstream")).get("commit");
		for (Object o : (List<Object>) g.get("nodes")) {
			Node n = new Node((Map<String, Object>) o);
			nodes.put(n.id, n);
		}
		Map<String, Object> m = (Map<String, Object>) Json.parse(methodsJson);
		for (Object o : (List<Object>) m.get("methods")) {
			Method me = new Method((Map<String, Object>) o);
			methods.computeIfAbsent(me.skill, k -> new ArrayList<>()).add(me);
		}
		for (Object o : (List<Object>) m.get("bankedRecipes")) {
			Recipe r = new Recipe((Map<String, Object>) o);
			recipes.computeIfAbsent(r.skill, k -> new ArrayList<>()).add(r);
			if (r.outputId != null) producers.computeIfAbsent(r.outputId, k -> new ArrayList<>()).add(r);
		}
		for (Map.Entry<String, Object> e : ((Map<String, Object>) m.get("boosts")).entrySet())
			boosts.put(e.getKey(), ((Long) e.getValue()).intValue());
		if (unlocksJson != null) {
			Map<String, Object> u = (Map<String, Object>) Json.parse(unlocksJson);
			for (Map.Entry<String, Object> e : ((Map<String, Object>) u.get("skills")).entrySet())
				skillUnlocks.put(e.getKey(), (Map<String, Object>) e.getValue());
		}
	}

	/** A copy sharing this knowledge with added fact sheets; this instance (possibly the shared bundle) is unchanged. */
	private Knowledge(Knowledge base, Map<String, Map<String, Object>> sheets) {
		nodes.putAll(base.nodes);
		methods.putAll(base.methods);
		recipes.putAll(base.recipes);
		boosts.putAll(base.boosts);
		skillUnlocks.putAll(base.skillUnlocks);
		producers.putAll(base.producers);
		questHelperCommit = base.questHelperCommit;
		Map<String, Map<String, Object>> f = new LinkedHashMap<>(base.facts);
		f.putAll(sheets);
		facts = Collections.unmodifiableMap(f);
	}

	/** Adds fact sheets (parsed {@code pathfinder.reference-map/1} documents), keyed by their goal id. */
	@SuppressWarnings("unchecked")
	public Knowledge withFacts(List<Map<String, Object>> sheets) {
		Map<String, Map<String, Object>> byQuest = new LinkedHashMap<>();
		for (Map<String, Object> sheet : sheets) {
			if (!"pathfinder.reference-map/1".equals(sheet.get("schema"))) throw new IllegalArgumentException("not a reference map");
			String id = (String) ((Map<String, Object>) sheet.get("goal")).get("id");
			if (!nodes.containsKey(id)) throw new IllegalArgumentException("fact sheet for unknown quest " + id);
			byQuest.put(id, sheet);
		}
		return new Knowledge(this, byQuest);
	}

	/** Reads every {@code pathfinder.reference-map/1} JSON file under {@code dir} (other JSON files are ignored). */
	@SuppressWarnings("unchecked")
	public Knowledge withFacts(Path dir) throws IOException {
		List<Map<String, Object>> sheets = new ArrayList<>();
		List<Path> files;
		try (java.util.stream.Stream<Path> walk = Files.walk(dir)) {
			files = walk.filter(x -> x.toString().endsWith(".json")).sorted().collect(java.util.stream.Collectors.toList());
		}
		for (Path p : files) {
			Object o = Json.parse(Files.readString(p, StandardCharsets.UTF_8));
			if (o instanceof Map && "pathfinder.reference-map/1".equals(((Map<String, Object>) o).get("schema"))) sheets.add((Map<String, Object>) o);
		}
		return withFacts(sheets);
	}

	private final Map<String, Map<String, Object>> mergedSheets = new java.util.concurrent.ConcurrentHashMap<>();

	/**
	 * The single fact sheet for a quest: every source merged by {@link FactSheets#merge} (equivalent facts deduplicated,
	 * provenance kept, conflicts recorded). Null when no source has preparation facts for it.
	 */
	private Map<String, List<Integer>> itemIdsByName;

	/**
	 * Item names the source states with ids anywhere in the graph (items to bring and recommended), lower-cased, mapped
	 * to the union of their ids. Used to make an item named elsewhere without ids checkable against the bank.
	 */
	@SuppressWarnings("unchecked")
	public synchronized Map<String, List<Integer>> itemIdsByName() {
		if (itemIdsByName != null) return itemIdsByName;
		Map<String, java.util.TreeSet<Integer>> m = new java.util.HashMap<>();
		java.util.ArrayDeque<Object> q = new java.util.ArrayDeque<>();
		for (Node n : nodes.values()) {
			if (n.extras.get("items") instanceof List) q.addAll((List<Object>) n.extras.get("items"));
			if (n.extras.get("recommended") instanceof List) q.addAll((List<Object>) n.extras.get("recommended"));
		}
		while (!q.isEmpty()) {
			Object o = q.poll();
			if (!(o instanceof Map)) continue;
			Map<String, Object> it = (Map<String, Object>) o;
			if (it.get("of") instanceof List) q.addAll((List<Object>) it.get("of"));
			if (!(it.get("itemIds") instanceof List) || !(it.get("name") instanceof String)) continue;
			for (Object id : (List<Object>) it.get("itemIds"))
				if (id instanceof Number) m.computeIfAbsent(((String) it.get("name")).trim().toLowerCase(java.util.Locale.ROOT), x -> new java.util.TreeSet<>()).add(((Number) id).intValue());
		}
		// Names the source states only without ids, resolved by exact RuneLite display name (research/.../resolve_item_names.py).
		try (java.io.InputStream in = Knowledge.class.getResourceAsStream("item-names.json")) {
			if (in != null) {
				Object items = ((Map<String, Object>) Json.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8))).get("items");
				if (items instanceof Map) for (Map.Entry<String, Object> e : ((Map<String, Object>) items).entrySet())
					if (!m.containsKey(e.getKey()) && e.getValue() instanceof List)
						for (Object id : (List<Object>) e.getValue())
							if (id instanceof Number) m.computeIfAbsent(e.getKey(), x -> new java.util.TreeSet<>()).add(((Number) id).intValue());
			}
		} catch (IOException | RuntimeException unreadable) {
			// Optional: without the table these items stay unresolved (ownership unknown), never zero.
		}
		Map<String, List<Integer>> out = new java.util.HashMap<>();
		m.forEach((k2, v) -> { if (!v.isEmpty()) out.put(k2, new ArrayList<>(v)); });
		return itemIdsByName = Collections.unmodifiableMap(out);
	}

	private Map<String, Map<String, List<long[]>>> trainingRates;

	/**
	 * Best-case training rates by profile ("main", "ironman") and skill: rows of {start XP, XP per hour}, ascending.
	 * From Wise Old Man's efficient-player model (training-rates.json). Empty when the table is absent.
	 */
	@SuppressWarnings("unchecked")
	public synchronized Map<String, Map<String, List<long[]>>> trainingRates() {
		if (trainingRates != null) return trainingRates;
		Map<String, Map<String, List<long[]>>> out = new java.util.HashMap<>();
		try (java.io.InputStream in = Knowledge.class.getResourceAsStream("training-rates.json")) {
			if (in != null) {
				Map<String, Object> root = (Map<String, Object>) Json.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
				for (Map.Entry<String, Object> prof : ((Map<String, Object>) root.get("profiles")).entrySet()) {
					Map<String, List<long[]>> skills = new java.util.HashMap<>();
					for (Map.Entry<String, Object> sk : ((Map<String, Object>) prof.getValue()).entrySet()) {
						List<long[]> rows = new ArrayList<>();
						for (Object r : (List<Object>) sk.getValue()) {
							List<Object> row = (List<Object>) r;
							rows.add(new long[]{((Number) row.get(0)).longValue(), ((Number) row.get(1)).longValue()});
						}
						skills.put(sk.getKey(), Collections.unmodifiableList(rows));
					}
					out.put(prof.getKey(), Collections.unmodifiableMap(skills));
				}
			}
		} catch (IOException | RuntimeException unreadable) {
			out.clear(); // Optional: without the table no time estimates are shown.
		}
		return trainingRates = Collections.unmodifiableMap(out);
	}

	public Map<String, Object> factSheet(String questId) {
		Node n = nodes.get(questId);
		if (n == null) return null;
		Map<String, Object> cached = mergedSheets.get(questId);
		if (cached != null) return cached.isEmpty() ? null : cached;
		Map<String, Object> graph = n.extras.isEmpty() ? null : FactSheets.fromGraph(n, questHelperCommit);
		Map<String, Object> sheet = facts.get(questId);
		Map<String, Object> merged = sheet == null ? graph : graph == null ? FactSheets.merge(sheet, null) : FactSheets.merge(sheet, graph);
		if (sheet == null && graph != null) {
			List<Object> log = new ArrayList<>();
			FactSheets.foldEquivalents(graph, log);
			if (!log.isEmpty()) graph.put("deduplicated", log);
		}
		mergedSheets.put(questId, merged == null ? Collections.emptyMap() : merged);
		return merged;
	}

	private static volatile Knowledge bundled;

	/** The knowledge shipped with the plugin (classpath resources next to this class). Loaded once; safe to share. */
	public static Knowledge bundled() throws IOException {
		Knowledge k = bundled;
		if (k == null) {
			synchronized (Knowledge.class) {
				if (bundled == null) bundled = new Knowledge(resource("quest-helper-graph.json"), resource("methods.json"), resource("skill-unlocks.json"));
				k = bundled;
			}
		}
		return k;
	}

	private static String resource(String name) throws IOException {
		try (java.io.InputStream in = Knowledge.class.getResourceAsStream(name)) {
			if (in == null) throw new IOException("missing bundled Pathfinder knowledge: " + name);
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	public static Knowledge load(Path dir) throws IOException {
		Path unlocks = dir.resolve("skill-unlocks.json");
		return new Knowledge(Files.readString(dir.resolve("quest-helper-graph.json"), StandardCharsets.UTF_8),
			Files.readString(dir.resolve("methods.json"), StandardCharsets.UTF_8),
			Files.exists(unlocks) ? Files.readString(unlocks, StandardCharsets.UTF_8) : null);
	}

	/**
	 * Highest boost Quest Helper lists for a skill, applying its own Thieving rule (1 below 45, 2 below 65) and its
	 * optional spicy-stew floor of 5. Returns 0 for skills it does not list.
	 */
	public int highestBoost(String skill, int currentLevel, boolean spicyStew) {
		Integer b = boosts.get(skill);
		if (b == null) return 0;
		if (spicyStew && b < 5) return 5;
		if ("THIEVING".equals(skill)) {
			if (currentLevel < 45) return 1;
			if (currentLevel < 65) return 2;
		}
		return b;
	}
}
