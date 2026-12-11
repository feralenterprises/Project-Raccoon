package com.feralenterprises.raccoon.playtest.r02.objective;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountSkills;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.objective.Objective.Cost;
import com.feralenterprises.raccoon.playtest.r02.objective.Objective.Piece;
import com.feralenterprises.raccoon.playtest.r02.objective.Objective.Requirement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * OBJ-001 catalog: game facts an objective is built from, each with its source. Nothing here reads or assumes the
 * player's own account; ownership, XP and progress always come from observations at evaluation time.
 *
 * <p>Item ids: RuneLite gameval {@code ItemID} at runelite/runelite master {@code 53b7a5ec} (the pinned 1.13.8 client
 * predates the Fremennik graceful items, so they are literal here, as RaeunAdapter does for course objects). Inventory
 * and worn ids both count; bank placeholders ({@code ItemID.Placeholder}) never do. Mark costs: OSRS Wiki, Grace's
 * Graceful Clothing (stored copy 2 Dec 2026). Fremennik recolour: OSRS Wiki, Fremennik graceful ornament kit and Graceful
 * outfit (one kit plus one grey piece per Fremennik piece; the kit is consumed). Sunken treasure exchange: OSRS Wiki,
 * Prison of Ræun (Volf Olafson trades one Sunken treasure for one Mark of grace).
 */
public final class ObjectiveTemplates {
	private ObjectiveTemplates() { }

	public static final String GRACEFUL = "graceful-outfit", FREMENNIK = "graceful-fremennik", SKILL_LEVEL = "skill-level",
		KILL_COUNT = "kill-count";
	public static final String RAEUN = "prison_of_raeun";
	public static final int MARK_OF_GRACE = 11849, SUNKEN_TREASURE = 35033, FREMENNIK_KIT = 35027;
	static final String ITEM_SOURCE = "RuneLite gameval ItemID (runelite master 53b7a5ec)";
	static final String MARK_SOURCE = "OSRS Wiki: Grace's Graceful Clothing (2 Dec 2026)";
	static final String KIT_SOURCE = "OSRS Wiki: Fremennik graceful ornament kit";
	static final String XP_SOURCE = "OSRS experience table";

	/** Slot order used everywhere: hood, cape, top, legs, gloves, boots. */
	static final String[] SLOTS = {"hood", "cape", "top", "legs", "gloves", "boots"};
	static final String[] SLOT_LABELS = {"Hood", "Cape", "Top", "Legs", "Gloves", "Boots"};
	/** First-purchase Mark of grace price per slot (same order). */
	static final int[] MARK_COST = {35, 40, 55, 60, 30, 40};
	/** Grey pieces: item id per slot; worn variant is id + 1. */
	static final int[] GREY = {11850, 11852, 11854, 11856, 11858, 11860};
	/** Kourend recolour families: first id (hood); slot s item = base + 2s, worn = base + 2s + 1. */
	static final int[] KOUREND_FAMILIES = {13579, 13591, 13603, 13615, 13627, 13667};
	/** Later recolour families: first id (hood); slot s item = base + 3s, worn = base + 3s + 2 (base + 3s + 1 is a placeholder). */
	static final int[] LATER_FAMILIES = {21061, 24743, 25069, 27444, 30045};
	static final int FREMENNIK_FAMILY = 35039;

	/** What the player can create. Parameters are explicit; nothing defaults to the owner's own targets. */
	public static final class Template {
		public final String id, title, description;
		public final boolean offered;
		Template(String id, String title, String description, boolean offered) {
			this.id = id; this.title = title; this.description = description; this.offered = offered;
		}
	}

	/** Templates in display order. {@code offered} templates are shown in Feral Files during the Prison of Ræun pilot. */
	public static List<Template> all() {
		return List.of(
			new Template(GRACEFUL, "Full Graceful outfit", "All six Graceful pieces, in any colour", true),
			new Template(FREMENNIK, "Fremennik Graceful", "All six pieces in the Fremennik recolour", true),
			new Template(SKILL_LEVEL, "Skill level", "Reach a level in one skill", true),
			new Template(KILL_COUNT, "Kill count", "Reach an official kill count", false));
	}

	/**
	 * A new objective from a template. {@code params}: SKILL_LEVEL needs {@code skill} and {@code level} (2-99);
	 * KILL_COUNT needs {@code key}, {@code label} and {@code target}. {@code baseline} holds verified values at creation.
	 * Throws IllegalArgumentException for an unknown template or invalid parameters.
	 */
	public static Objective create(String id, String templateId, Map<String, String> params, Instant now, Map<String, Long> baseline) {
		switch (templateId) {
			case GRACEFUL:
				return new Objective(id, GRACEFUL, "Full Graceful outfit", now, Objective.State.ACTIVE, now,
					List.of(Requirement.items("graceful", "Graceful pieces", gracefulPieces())), Set.of(RAEUN), Map.of());
			case FREMENNIK:
				return new Objective(id, FREMENNIK, "Fremennik Graceful", now, Objective.State.ACTIVE, now,
					List.of(Requirement.items("graceful-fremennik", "Fremennik pieces", fremennikPieces())), Set.of(RAEUN), Map.of());
			case SKILL_LEVEL: {
				String skill = params.getOrDefault("skill", "").toLowerCase(Locale.ROOT);
				if (!AccountSkills.ALL.contains(skill)) throw new IllegalArgumentException("skill");
				int level = parse(params.get("level"), 2, 99);
				String name = Character.toUpperCase(skill.charAt(0)) + skill.substring(1);
				Long base = baseline.get("xp:" + skill);
				return new Objective(id, SKILL_LEVEL, "Level " + level + " " + name, now, Objective.State.ACTIVE, now,
					List.of(Requirement.skillXp(skill, name + " XP", xpForLevel(level))),
					"agility".equals(skill) ? Set.of(RAEUN) : Set.of(),
					base == null ? Map.of() : Map.of("xp:" + skill, base));
			}
			case KILL_COUNT: {
				String key = params.getOrDefault("key", "");
				String label = params.getOrDefault("label", "");
				int target = parse(params.get("target"), 1, 100_000);
				Long base = baseline.get("kc:" + key);
				return new Objective(id, KILL_COUNT, target + " " + label + " kills", now, Objective.State.ACTIVE, now,
					List.of(Requirement.count(key, label + " kill count", target)), Set.of(),
					base == null ? Map.of() : Map.of("kc:" + key, base));
			}
			default:
				throw new IllegalArgumentException("template " + templateId);
		}
	}

	public static final String PERSONAL = "personal-goal";

	/** Bosses with ordinary kill-count chat evidence and straightforward kill units in the encounter registry. */
	public static final List<String> PERSONAL_BOSSES = List.of("Sarachnis", "Scurrius", "Vorkath", "Zulrah");

	static Objective personal(String id, Map<String, String> params, Instant now, FixtureSnapshot snapshot) {
		PersonalGoal.Metric metric = PersonalGoal.Metric.valueOf(params.getOrDefault("metric", ""));
		PersonalGoal.Scope scope = PersonalGoal.Scope.valueOf(params.getOrDefault("scope", ""));
		String subject = params.getOrDefault("subject", "");
		String key, label;
		Set<String> activities;
		switch (metric) {
			case RAEUN_TREASURE:
			case RAEUN_LAPS:
				key = RAEUN;
				label = metric.label;
				activities = Set.of(RAEUN);
				break;
			case BOSS_KILLS:
				if (!PERSONAL_BOSSES.contains(subject)) throw new IllegalArgumentException("boss");
				key = subject.toLowerCase(Locale.ROOT);
				label = subject + " kills";
				activities = Set.of(key);
				break;
			default:
				key = subject.toLowerCase(Locale.ROOT);
				if (!AccountSkills.ALL.contains(key)) throw new IllegalArgumentException("skill");
				label = Character.toUpperCase(key.charAt(0)) + key.substring(1) + " XP";
				activities = key.equals("agility") || key.equals("thieving") ? Set.of(key, RAEUN) : Set.of(key);
		}
		long target = personalTarget(metric, params.get("target"));
		PersonalGoal goal = PersonalGoal.start(scope, metric, key, snapshot);
		String title = params.getOrDefault("name", "").strip();
		if (title.isEmpty()) title = metric == PersonalGoal.Metric.SKILL_LEVEL
			? label.substring(0, label.length() - 3) + " level " + params.get("target").strip() : label;
		Requirement requirement = metric == PersonalGoal.Metric.SKILL_LEVEL
			? Requirement.skillXp(key, label, target) : Requirement.delta(key, label, target);
		Map<String, Long> baseline = metric == PersonalGoal.Metric.SKILL_LEVEL && goal.initial >= 0
			? Map.of("xp:" + key, goal.initial) : Map.of();
		return new Objective(id, PERSONAL, title, now, Objective.State.ACTIVE, now, List.of(requirement), activities, baseline, goal);
	}

	static long personalTarget(PersonalGoal.Metric metric, String target) {
		if (metric == PersonalGoal.Metric.SKILL_LEVEL) return xpForLevel(parse(target, 2, 99));
		return parse(target, 1, metric == PersonalGoal.Metric.XP_GAIN ? 200_000_000 : 1_000_000);
	}

	/** Each slot accepts any recolour (inventory or worn id); a missing one costs its first-purchase marks. */
	static List<Piece> gracefulPieces() {
		List<Piece> out = new ArrayList<>();
		for (int s = 0; s < SLOTS.length; s++) {
			List<Integer> ids = new ArrayList<>(List.of(GREY[s], GREY[s] + 1));
			for (int base : KOUREND_FAMILIES) { ids.add(base + 2 * s); ids.add(base + 2 * s + 1); }
			for (int base : LATER_FAMILIES) { ids.add(base + 3 * s); ids.add(base + 3 * s + 2); }
			ids.add(FREMENNIK_FAMILY + 3 * s); ids.add(FREMENNIK_FAMILY + 3 * s + 2);
			out.add(new Piece(SLOTS[s], "Graceful " + SLOT_LABELS[s].toLowerCase(Locale.ROOT), GREY[s], ints(ids),
				List.of(new Cost("marks", "Marks of grace", MARK_COST[s], new int[] {MARK_OF_GRACE}, new int[] {SUNKEN_TREASURE}, MARK_SOURCE))));
		}
		return out;
	}

	/** Each slot accepts only the Fremennik recolour; a missing one consumes one kit and one grey piece of that slot. */
	static List<Piece> fremennikPieces() {
		List<Piece> out = new ArrayList<>();
		for (int s = 0; s < SLOTS.length; s++) {
			int item = FREMENNIK_FAMILY + 3 * s;
			out.add(new Piece(SLOTS[s], "Fremennik " + SLOT_LABELS[s].toLowerCase(Locale.ROOT), item, new int[] {item, item + 2}, List.of(
				new Cost("kit", "Fremennik graceful ornament kit", 1, new int[] {FREMENNIK_KIT}, null, KIT_SOURCE),
				new Cost("grey-" + SLOTS[s], "Grey graceful " + SLOT_LABELS[s].toLowerCase(Locale.ROOT), 1, new int[] {GREY[s], GREY[s] + 1}, null, KIT_SOURCE))));
		}
		return out;
	}

	/** Experience at the start of {@code level} (1-126), the standard table. */
	public static long xpForLevel(int level) {
		if (level < 1 || level > 126) throw new IllegalArgumentException("level");
		double points = 0;
		for (int l = 1; l < level; l++) points += Math.floor(l + 300.0 * Math.pow(2.0, l / 7.0));
		return (long) Math.floor(points / 4);
	}

	/** The level that {@code xp} experience reaches (1-99 cap ignored above 99 for display). */
	public static int levelForXp(long xp) {
		int level = 1;
		while (level < 126 && xpForLevel(level + 1) <= xp) level++;
		return level;
	}

	/** Every recolour id of every slot (inventory and worn), for the presentation and tests. */
	public static Set<Integer> allGracefulIds() {
		Set<Integer> ids = new LinkedHashSet<>();
		for (Piece p : gracefulPieces()) for (int id : p.acceptedIds()) ids.add(id);
		return Collections.unmodifiableSet(ids);
	}

	private static int parse(String value, int min, int max) {
		try {
			int n = Integer.parseInt(value == null ? "" : value.trim());
			if (n < min || n > max) throw new IllegalArgumentException("range");
			return n;
		} catch (NumberFormatException e) { throw new IllegalArgumentException("number"); }
	}

	private static int[] ints(List<Integer> ids) {
		int[] out = new int[ids.size()];
		for (int i = 0; i < out.length; i++) out[i] = ids.get(i);
		return out;
	}
}
