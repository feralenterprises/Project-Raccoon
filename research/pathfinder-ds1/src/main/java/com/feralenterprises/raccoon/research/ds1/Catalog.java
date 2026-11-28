package com.feralenterprises.raccoon.research.ds1;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Source-backed DS1 catalog (schema pathfinder.ds1.catalog/1). The JSON file is the single source of truth. */
public final class Catalog {
	public static final String GOAL_QUEST = "Dragon Slayer I";

	public static final class Grant {
		public final String skill; public final long xp;
		Grant(String skill, long xp) { this.skill = skill; this.xp = xp; }
	}

	public static final class Lamp {
		public final long xp; public final int count; public final String scope;
		Lamp(long xp, int count, String scope) { this.xp = xp; this.count = count; this.scope = scope; }
	}

	public static final class QuestDef {
		public final String id, name, length, source;
		public final boolean members, partnerRequired, tutorial;
		public final int qp, requiredQp, recommendedCombat, mustDefeatLevel;
		public final boolean safespot;
		public final long coins, cost;
		public final List<Grant> xp;
		public final List<Lamp> lamps;
		public final List<String> unlocks, items, notes;
		/** Reward items by native id (for simulators); only those verified on the Wiki. */
		public final Map<String, Object> itemGrants;
		/** Skills an Ironman needs to make this quest's items (mains can buy them instead). */
		public final List<Map<String, Object>> ironmanSkills;
		public final List<String> ironmanAlternatives;
		final int order;

		QuestDef(Map<String, Object> m, int order) {
			this.order = order;
			id = Json.str(m, "id"); name = Json.str(m, "name"); length = Json.str(m, "length"); source = Json.str(m, "source");
			members = Json.bool(m, "members"); tutorial = Json.bool(m, "tutorial");
			qp = (int) Json.num(m, "qp", 0);
			Map<String, Object> req = Json.map(m, "requirements");
			requiredQp = (int) Json.num(req, "questPoints", 0);
			partnerRequired = Json.bool(req, "partnerRequired");
			Map<String, Object> combat = Json.map(m, "combat");
			recommendedCombat = (int) Json.num(combat, "recommendedCombat", 0);
			int must = 0; boolean safe = false;
			for (Map<String, Object> en : Json.maps(combat, "enemies")) {
				if (Json.bool(en, "avoidable")) continue;
				int lvl = (int) Json.num(en, "level", 0);
				if (lvl > must) { must = lvl; safe = Json.bool(en, "safespot"); }
			}
			mustDefeatLevel = must; safespot = safe;
			Map<String, Object> rw = Json.map(m, "rewards");
			List<Grant> g = new ArrayList<>();
			for (Map<String, Object> x : Json.maps(rw, "xp")) g.add(new Grant(Json.str(x, "skill"), Json.num(x, "xp", 0)));
			xp = Collections.unmodifiableList(g);
			List<Lamp> l = new ArrayList<>();
			for (Map<String, Object> x : Json.maps(rw, "lamps")) l.add(new Lamp(Json.num(x, "xp", 0), (int) Json.num(x, "count", 1), Json.str(x, "scope")));
			lamps = Collections.unmodifiableList(l);
			coins = Json.num(rw, "coins", 0);
			cost = Json.num(Json.map(m, "costs"), "coins", 0);
			unlocks = Json.strings(rw, "unlocks");
			items = Json.strings(rw, "items");
			notes = Json.strings(m, "notes");
			Map<String, Object> ig = new java.util.LinkedHashMap<>();
			for (Map<String, Object> gr : Json.maps(rw, "itemGrants")) ig.put(String.valueOf(Json.num(gr, "itemId")), Json.num(gr, "quantity", 1));
			itemGrants = Collections.unmodifiableMap(ig);
			ironmanSkills = Json.maps(Json.map(m, "ironman"), "skills");
			ironmanAlternatives = Json.strings(Json.map(m, "ironman"), "alternatives");
			if (id == null || name == null || source == null || qp <= 0) throw new IllegalArgumentException("bad quest entry " + id);
		}

		public long xpFor(String skill) {
			long t = 0;
			for (Grant g : xp) if (g.skill.equals(skill)) t += g.xp;
			return t;
		}
	}

	final Map<String, Object> root;
	final Map<String, Object> goal;
	final List<QuestDef> quests;
	final List<Map<String, Object>> items;
	final List<Map<String, Object>> choices;
	final List<Map<String, Object>> coinCosts;
	final Map<String, Object> moneyMaking;
	final Set<String> combatSkills;
	public final String version;
	public final String sha256;

	private Catalog(String text) {
		root = Json.parseObject(text);
		if (!"pathfinder.ds1.catalog/1".equals(Json.str(root, "schema"))) throw new IllegalArgumentException("catalog schema");
		goal = Json.map(root, "goal");
		List<QuestDef> q = new ArrayList<>();
		Set<String> ids = new LinkedHashSet<>();
		int i = 0;
		for (Map<String, Object> m : Json.maps(root, "quests")) {
			QuestDef d = new QuestDef(m, i++);
			if (!ids.add(d.id) || !ids.add("name:" + d.name)) throw new IllegalArgumentException("duplicate quest " + d.id);
			if (d.name.equals(GOAL_QUEST)) throw new IllegalArgumentException("goal must not be in the quest-point pool");
			q.add(d);
		}
		quests = Collections.unmodifiableList(q);
		items = Json.maps(root, "items");
		choices = Json.maps(root, "choices");
		coinCosts = Json.maps(root, "coinCosts");
		moneyMaking = Json.map(root, "moneyMaking");
		combatSkills = Collections.unmodifiableSet(new LinkedHashSet<>(Json.strings(root, "combatSkills")));
		version = Json.str(root, "catalogVersion");
		sha256 = sha(text);
	}

	public static Catalog parse(String text) { return new Catalog(text); }

	public static Catalog load(Path p) throws IOException { return new Catalog(Files.readString(p, StandardCharsets.UTF_8)); }

	/** System property ds1.catalog, then the classpath resource, then catalog/ds1-catalog.json. */
	public static Catalog loadDefault() {
		try {
			String prop = System.getProperty("ds1.catalog");
			if (prop != null) return load(Paths.get(prop));
			try (InputStream in = Catalog.class.getResourceAsStream("/ds1-catalog.json")) {
				if (in != null) return new Catalog(new String(in.readAllBytes(), StandardCharsets.UTF_8));
			}
			return load(Paths.get("catalog", "ds1-catalog.json"));
		} catch (IOException e) {
			throw new IllegalStateException("DS1 catalog not found", e);
		}
	}

	public int goalQuestPoints() { return (int) Json.num(Json.map(goal, "mandatory"), "questPoints", -1); }

	public QuestDef quest(String name) {
		for (QuestDef d : quests) if (d.name.equals(name)) return d;
		return null;
	}

	public List<QuestDef> quests() { return quests; }

	Map<String, Object> raw() { return root; }

	private static String sha(String text) {
		try {
			byte[] d = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
			StringBuilder b = new StringBuilder();
			for (byte x : d) b.append(String.format("%02x", x));
			return b.toString();
		} catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}
}
