package com.feralenterprises.raccoon.research.ds1;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Immutable synthetic account facts (schema pathfinder.account/1). Nothing is filled in:
 * a value that was not observed is UNKNOWN, and a list marked PARTIAL cannot prove absence.
 */
public final class Account {
	public enum Kind { MAIN, IRONMAN, UNKNOWN }
	public enum Coverage { COMPLETE, PARTIAL, NONE }

	public static final List<String> SKILLS = List.of(
		"Attack", "Strength", "Defence", "Ranged", "Prayer", "Magic", "Runecraft", "Construction", "Hitpoints",
		"Agility", "Herblore", "Thieving", "Crafting", "Fletching", "Slayer", "Hunter", "Mining", "Smithing",
		"Fishing", "Cooking", "Firemaking", "Woodcutting", "Farming", "Sailing");

	public static final int COINS = 995;

	final String label;
	final Evidence<String> accountType;
	final Evidence<Boolean> members;
	final Evidence<Integer> questPoints;
	final Coverage questCoverage;
	final String questObservedAt;
	final boolean questStale;
	final Map<String, String> questStates;
	final Map<String, Long> skillXp;
	final String skillObservedAt;
	final boolean skillStale;
	final Evidence<Long> coins;
	final Coverage bankCoverage;
	final String bankObservedAt;
	final boolean bankStale;
	final Map<Integer, Long> items;
	final Map<Integer, Evidence<Long>> prices;
	final Map<String, String> choices;
	final Set<String> avoid;
	final boolean ds1StagesKnown, ds1StagesStale;
	final Set<String> ds1Stages;
	private final Map<String, Object> raw;

	private Account(Map<String, Object> m) {
		this.raw = m;
		String schema = Json.str(m, "schema");
		if (!"pathfinder.account/1".equals(schema)) throw new IllegalArgumentException("unsupported account schema " + schema);
		label = Json.str(m, "label") == null ? "unnamed" : Json.str(m, "label");
		accountType = Evidence.fromJson(m.get("accountType"), String.class);
		if (accountType.hasValue() && !List.of("MAIN", "IRONMAN", "HARDCORE_IRONMAN", "ULTIMATE_IRONMAN", "GROUP_IRONMAN").contains(accountType.value()))
			throw new IllegalArgumentException("unknown account type " + accountType.value());
		members = Evidence.fromJson(m.get("members"), Boolean.class);
		questPoints = Evidence.fromJson(m.get("questPoints"), Integer.class);

		Map<String, Object> q = Json.map(m, "quests");
		questCoverage = coverage(Json.str(q, "coverage"));
		questObservedAt = Json.str(q, "observedAt");
		questStale = Json.bool(q, "stale");
		Map<String, String> qs = new LinkedHashMap<>();
		for (Map.Entry<String, Object> e : Json.map(q, "states").entrySet()) {
			String v = String.valueOf(e.getValue());
			if (!List.of("NOT_STARTED", "IN_PROGRESS", "COMPLETE").contains(v)) throw new IllegalArgumentException("quest state " + v);
			qs.put(e.getKey(), v);
		}
		questStates = Collections.unmodifiableMap(qs);

		Map<String, Object> s = Json.map(m, "skills");
		skillObservedAt = Json.str(s, "observedAt");
		skillStale = Json.bool(s, "stale");
		Map<String, Long> sx = new LinkedHashMap<>();
		for (Map.Entry<String, Object> e : Json.map(s, "xp").entrySet()) {
			if (!SKILLS.contains(e.getKey())) throw new IllegalArgumentException("unknown skill " + e.getKey());
			long xp = ((Number) e.getValue()).longValue();
			if (xp < 0 || xp > 200_000_000L) throw new IllegalArgumentException("xp out of range " + e.getKey());
			sx.put(e.getKey(), xp);
		}
		if (coverage(Json.str(s, "coverage")) == Coverage.COMPLETE)
			for (String sk : SKILLS) if (!sx.containsKey(sk)) throw new IllegalArgumentException("COMPLETE skill coverage missing " + sk);
		skillXp = Collections.unmodifiableMap(sx);

		Map<String, Object> b = Json.map(m, "bank");
		bankCoverage = coverage(Json.str(b, "coverage"));
		bankObservedAt = Json.str(b, "observedAt");
		bankStale = Json.bool(b, "stale");
		Map<Integer, Long> it = new LinkedHashMap<>();
		for (Map.Entry<String, Object> e : Json.map(b, "items").entrySet()) {
			long qty = ((Number) e.getValue()).longValue();
			if (qty < 0) throw new IllegalArgumentException("negative quantity");
			it.put(Integer.parseInt(e.getKey()), qty);
		}
		items = Collections.unmodifiableMap(it);
		if (m.containsKey("coins")) coins = Evidence.fromJson(m.get("coins"), Long.class);
		else coins = item(COINS);

		Map<Integer, Evidence<Long>> pr = new LinkedHashMap<>();
		for (Map.Entry<String, Object> e : Json.map(m, "prices").entrySet())
			pr.put(Integer.parseInt(e.getKey()), Evidence.fromJson(e.getValue(), Long.class));
		prices = Collections.unmodifiableMap(pr);

		Map<String, Object> stg = Json.map(Json.map(m, "questStages"), Catalog.GOAL_QUEST);
		String stStatus = Json.str(stg, "status");
		if (stStatus != null && (stStatus.equals("VERIFIED") || stStatus.equals("STALE"))) {
			ds1StagesKnown = true;
			ds1StagesStale = stStatus.equals("STALE");
			ds1Stages = Collections.unmodifiableSet(new LinkedHashSet<>(Json.strings(stg, "value")));
		} else {
			ds1StagesKnown = false;
			ds1StagesStale = false;
			ds1Stages = Set.of();
		}

		Map<String, Object> p = Json.map(m, "preferences");
		Map<String, String> ch = new LinkedHashMap<>();
		for (Map.Entry<String, Object> e : Json.map(p, "choices").entrySet()) ch.put(e.getKey(), String.valueOf(e.getValue()));
		choices = Collections.unmodifiableMap(ch);
		avoid = Collections.unmodifiableSet(new LinkedHashSet<>(Json.strings(p, "avoid")));
	}

	private static Coverage coverage(String s) { return s == null ? Coverage.NONE : Coverage.valueOf(s); }

	public static Account fromJson(Map<String, Object> m) { return new Account(m); }

	public static Account parse(String json) { return new Account(Json.parseObject(json)); }

	/** A deep copy of the source map, for simulators that apply step effects and re-plan. */
	public Map<String, Object> copyJson() { return Json.parseObject(Json.write(raw)); }

	public String label() { return label; }

	public Kind kind() {
		if (!accountType.hasValue()) return Kind.UNKNOWN;
		return "MAIN".equals(accountType.value()) ? Kind.MAIN : Kind.IRONMAN;
	}

	/** Effective membership: a stale "members" may have lapsed, so only a fresh true counts. */
	public Boolean membersKnown() {
		if (!members.hasValue()) return null;
		if (members.isStale() && members.value()) return null;
		return members.value();
	}

	public Evidence<String> quest(String name) {
		String v = questStates.get(name);
		if (v != null) return questStale ? Evidence.stale(v, questObservedAt, "quest list") : Evidence.verified(v, questObservedAt, "quest list");
		if (questCoverage == Coverage.COMPLETE)
			return questStale ? Evidence.stale("NOT_STARTED", questObservedAt, "quest list")
				: Evidence.verified("NOT_STARTED", questObservedAt, "quest list");
		return Evidence.unknown();
	}

	public Evidence<Long> xp(String skill) {
		Long v = skillXp.get(skill);
		if (v == null) return Evidence.unknown();
		return skillStale ? Evidence.stale(v, skillObservedAt, "skills") : Evidence.verified(v, skillObservedAt, "skills");
	}

	/** Level, or null when the skill was not observed. */
	public Integer level(String skill) {
		Evidence<Long> e = xp(skill);
		return e.hasValue() ? Xp.levelFor(e.value()) : null;
	}

	public Evidence<Long> item(int id) {
		Long v = items.get(id);
		if (v != null && v > 0) return bankStale ? Evidence.stale(v, bankObservedAt, "bank") : Evidence.verified(v, bankObservedAt, "bank");
		if (bankCoverage == Coverage.COMPLETE)
			return bankStale ? Evidence.stale(0L, bankObservedAt, "bank") : Evidence.absent(bankObservedAt, "bank");
		return Evidence.unknown();
	}

	public Evidence<Long> price(int id) {
		Evidence<Long> e = prices.get(id);
		return e == null ? Evidence.unknown() : e;
	}

	/**
	 * Observed progress inside Dragon Slayer I (stage ids from the catalog). TRUE / FALSE when a stage list was
	 * observed, null when it was not. Stages only move forward, so a stale "done" still counts.
	 */
	public Boolean ds1StageDone(String stageId) {
		if (!ds1StagesKnown) return null;
		if (ds1Stages.contains(stageId)) return true;
		return ds1StagesStale ? null : false;
	}

	public Integer combatLevel() {
		Integer a = level("Attack"), s = level("Strength"), d = level("Defence"), h = level("Hitpoints"),
			r = level("Ranged"), p = level("Prayer"), mg = level("Magic");
		if (a == null || s == null || d == null || h == null || r == null || p == null || mg == null) return null;
		return Xp.combatLevel(a, s, d, h, r, p, mg);
	}
}
