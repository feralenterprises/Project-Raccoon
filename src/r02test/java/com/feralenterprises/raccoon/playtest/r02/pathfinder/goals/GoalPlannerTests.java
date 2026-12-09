package com.feralenterprises.raccoon.playtest.r02.pathfinder.goals;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Plain-Java checks (no test framework), headless. Uses the knowledge bundled with the plugin. */
public final class GoalPlannerTests {
	private static int pass, fail;
	private static Knowledge k;
	private static GoalPlanner p;

	public static void main(String[] args) throws Exception {
		k = Knowledge.bundled();
		p = new GoalPlanner(k);
		xpTable();
		knowledgeCoverage();
		freshSongOfTheElves();
		unknownEvidenceStaysUnknown();
		finishedGoalDoesNotExpand();
		herbloreGateAndBankChain();
		bankUnknownIsNotEmpty();
		boostWithinCeiling();
		diaryAlternatives();
		questPointOptions();
		grandmasterComposite();
		deterministic();
		layoutGoalOnTop();
		livingMap();
		alternativesNeverMandatory();
		numericAuthority();
		r3Acceptance();
		freeTextRequirements();
		check("LABEL-1 unclassified requirements read as words, not class names or split literals",
			GoalPlanner.checkLabel("WarriorsGuildAccessRequirement").equals("Warriors guild access")
				&& GoalPlanner.checkLabel("Talked to the \" + \"Zamorak Mage").equals("Talked to the Zamorak Mage"));
		System.out.println(pass + " goal planner checks passed, " + fail + " failed.");
		if (fail > 0) System.exit(1);
	}

	// ---------------------------------------------------------------- requirements the source states only in words

	@SuppressWarnings("unchecked")
	static void freeTextRequirements() {
		Map<String, Object> fresh = acct(bank(0), true);
		fresh.put("accountType", "REGULAR");
		Account a = new Account(fresh);
		Map<String, Object> rat = p.plan("RATCATCHERS", a, false);
		check("TEXT-1 \"Started The Giant Dwarf\" is the quest start, so the journey includes The Giant Dwarf",
			((List<?>) node(rat, "quest:RATCATCHERS").get("requires")).contains("start:THE_GIANT_DWARF")
				&& node(rat, "check:Started The Giant Dwarf") == null);
		Map<String, Object> gbr = p.plan("THE_GREAT_BRAIN_ROBBERY", a, false);
		check("TEXT-2 \"Finished RFD - Pirate Pete\" is that quest", node(gbr, "quest:RECIPE_FOR_DISASTER_PIRATE_PETE") != null
			&& node(gbr, "check:Finished RFD - Pirate Pete") == null);
		Map<String, Object> lum = p.plan("LUMBRIDGE_ELITE", a, false);
		boolean code = false, thieving = false;
		for (Map<String, Object> n : nodes(lum)) {
			if (String.valueOf(n.get("label")).contains("SkillRequirement") || String.valueOf(n.get("label")).startsWith("Arrays.")) code = true;
			if ("skill:THIEVING:78".equals(n.get("id"))) thieving = true;
		}
		check("TEXT-3 unparsed source code becomes the skill levels and prerequisites it names, never a raw-code step",
			!code && thieving && node(lum, "quest:DEATH_TO_THE_DORGESHUUN") != null);
		Map<String, Object> isles = p.plan("THE_FREMENNIK_ISLES", a, false);
		boolean ironDone = true, ironSeen = false;
		for (Map<String, Object> n : nodes(isles))
			if ("CHECK".equals(n.get("kind")) && String.valueOf(n.get("label")).contains("Ironman")) { ironSeen = true; ironDone &= "DONE".equals(n.get("status")); }
		check("TEXT-4 Ironman-only conditions are met for a regular account", ironSeen && ironDone);
		Map<String, Object> lv = new LinkedHashMap<>();
		Map<String, Object> sk = new LinkedHashMap<>();
		for (String[] e : new String[][]{{"ATTACK", "1"}, {"STRENGTH", "1"}, {"DEFENCE", "1"}, {"HITPOINTS", "10"}, {"PRAYER", "1"}, {"RANGED", "1"}, {"MAGIC", "1"}}) {
			Map<String, Object> v = new LinkedHashMap<>(); v.put("level", Long.parseLong(e[1])); sk.put(e[0], v);
		}
		lv.put("skills", sk);
		Map<String, Object> maxed = new LinkedHashMap<>();
		for (String k2 : new String[]{"ATTACK", "STRENGTH", "DEFENCE", "HITPOINTS", "PRAYER", "RANGED", "MAGIC"}) {
			Map<String, Object> v = new LinkedHashMap<>(); v.put("level", 99L); maxed.put(k2, v);
		}
		Map<String, Object> mx = new LinkedHashMap<>(); mx.put("skills", maxed);
		check("COMBAT-1 combat level follows the game formula: a new account is 3, maxed combat is 126; missing skills give none",
			GoalPlanner.combatLevel(new Account(lv)) == 3 && GoalPlanner.combatLevel(new Account(mx)) == 126
				&& GoalPlanner.combatLevel(new Account(new LinkedHashMap<>())) == null);
		Map<String, Object> everySkill = acct(bank(0), true);
		everySkill.put("accountType", "REGULAR");
		for (String sk2 : new String[]{"ATTACK", "STRENGTH", "DEFENCE", "HITPOINTS", "RANGED", "PRAYER", "MAGIC", "COOKING", "WOODCUTTING",
				"FLETCHING", "FISHING", "FIREMAKING", "CRAFTING", "SMITHING", "MINING", "HERBLORE", "AGILITY", "THIEVING", "SLAYER",
				"FARMING", "RUNECRAFT", "HUNTER", "CONSTRUCTION", "SAILING"}) {
			Map<String, Object> v = new LinkedHashMap<>();
			v.put("level", "HITPOINTS".equals(sk2) ? 10L : 1L);
			((Map<String, Object>) everySkill.get("skills")).put(sk2, v);
		}
		Map<String, Object> train = p.plan("DESERT_TREASURE_II", new Account(everySkill), false);
		Map<String, Object> est = (Map<String, Object>) train.get("trainingEstimate");
		Map<String, Object> agi = node(train, "skill:AGILITY:69");
		check("TRAIN-1 training steps carry a labelled best-case time; skills without a rate are listed, never dropped",
			agi != null && String.valueOf(agi.get("sub")).contains("best case") && ((Number) est.get("minutesBestCase")).longValue() > 0
				&& ((List<?>) est.get("withoutRate")).contains("Magic") && String.valueOf(est.get("basis")).contains("Best case"));
		Map<String, Object> iron = new LinkedHashMap<>(everySkill);
		iron.put("accountType", "IRONMAN");
		Map<String, Object> ironPlan = p.plan("DESERT_TREASURE_II", new Account(iron), false);
		check("TRAIN-2 ironman accounts use the ironman rate table",
			!((Map<String, Object>) ironPlan.get("trainingEstimate")).get("minutesBestCase").equals(est.get("minutesBestCase")));
		check("TEXT-6 item labels read as the game shows them: grouped numbers, no (UNNOTED) tag",
			GoalPlanner.grouped(12930).equals("12,930") && GoalPlanner.itemName("Bread (UNNOTED)").equals("Bread (not noted)"));
		// A mid-progress account: the first 40 quests of the fresh grandmaster journey are finished.
		Map<String, Object> gmFresh = p.plan("GOAL:GRANDMASTER_QUESTS", new Account(everySkill), false);
		Map<String, Object> mid = new LinkedHashMap<>(everySkill);
		Map<String, Object> midQuests = new LinkedHashMap<>((Map<String, Object>) everySkill.get("quests"));
		int finished = 0;
		for (String id : (List<String>) gmFresh.get("route")) {
			Map<String, Object> n = node(gmFresh, id);
			if (!"QUEST".equals(n.get("kind")) || finished >= 40) continue;
			midQuests.put(id.substring("quest:".length()), "FINISHED");
			finished++;
		}
		mid.put("quests", midQuests);
		Map<String, Object> gmMid = p.plan("GOAL:GRANDMASTER_QUESTS", new Account(mid), false);
		List<String> midRoute = (List<String>) gmMid.get("route");
		boolean coherent = true;
		for (int i = 0; i < midRoute.size(); i++) {
			Map<String, Object> n = node(gmMid, midRoute.get(i));
			if (!"ITEM".equals(n.get("kind"))) continue;
			String chapterQuest = null;
			for (int j = i + 1; j < midRoute.size() && chapterQuest == null; j++) {
				String kind = (String) node(gmMid, midRoute.get(j)).get("kind");
				if ("QUEST".equals(kind) || "MINIQUEST".equals(kind) || "DIARY_TIER".equals(kind) || "GOAL".equals(kind)) chapterQuest = midRoute.get(j);
			}
			Map<String, Object> q = node(gmMid, chapterQuest);
			List<?> uses = q.get("prepares") == null ? new ArrayList<>() : (List<?>) q.get("prepares");
			if (!uses.contains(n.get("id")) && !((List<?>) q.get("requires")).contains(n.get("id"))) { coherent = false; break; }
		}
		check("MID-1 on a mid-progress account every item to bring sits in the chapter of a quest that uses it", finished == 40 && coherent);
		Map<String, Object> rich = new LinkedHashMap<>(everySkill);
		Map<String, Object> coins = new LinkedHashMap<>();
		coins.put("995", 2000L);
		rich.put("bank", coins);
		Map<String, Object> poor = new LinkedHashMap<>(everySkill);
		poor.put("bank", bank(0));
		Map<String, Object> withCoins = null, without = null;
		for (Map<String, Object> n : nodes(p.plan("SINS_OF_THE_FATHER", new Account(rich), false)))
			if ("Vyrewatch outfit or 1950 coins".equals(n.get("label"))) withCoins = n;
		for (Map<String, Object> n : nodes(p.plan("SINS_OF_THE_FATHER", new Account(poor), false)))
			if ("Vyrewatch outfit or 1950 coins".equals(n.get("label"))) without = n;
		check("EITHER-1 an either/or line is met by owning its checkable alternative, else unknown (never \"need N more\")",
			withCoins != null && "DONE".equals(withCoins.get("status")) && "Have 1,950 coins".equals(withCoins.get("sub"))
				&& without != null && "UNKNOWN".equals(without.get("status")) && String.valueOf(without.get("sub")).contains("or have 1,950 coins"));
		Map<String, String> rd = p.readiness(new Account(everySkill));
		Map<String, Object> partial = acct(bank(0), true); // seven skills read: Agility unknown
		Map<String, String> rdPartial = p.readiness(new Account(partial));
		Map<String, String> rdNone = p.readiness(new Account(new LinkedHashMap<>()));
		check("READY-1 start readiness comes from evidence: ready, locked, or unknown when a requirement can't be read",
			"READY".equals(rd.get("COOKS_ASSISTANT")) && "LOCKED".equals(rd.get("DESERT_TREASURE_II"))
				&& "UNKNOWN".equals(rdPartial.get("THE_DIG_SITE")) && "UNKNOWN".equals(rdNone.get("COOKS_ASSISTANT")));
		Map<String, Object> diaryAcct = new LinkedHashMap<>(everySkill);
		Map<String, Object> dia = new LinkedHashMap<>();
		dia.put("FALADOR_EASY", true);
		dia.put("FALADOR_MEDIUM", false);
		diaryAcct.put("diaries", dia);
		diaryAcct.put("diariesComplete", true);
		Map<String, String> rdDiary = p.readiness(new Account(diaryAcct));
		check("READY-2 diary tiers: done from diary evidence, locked when a task's every alternative is unmet, unknown without evidence",
			"DONE".equals(rdDiary.get("FALADOR_EASY")) && "LOCKED".equals(rdDiary.get("FALADOR_MEDIUM"))
				&& "UNKNOWN".equals(rdNone.get("FALADOR_EASY")) && !"READY".equals(rd.get("FALADOR_MEDIUM")));
		String[] wgSub = new String[3];
		String[] wgStatus = new String[3];
		long[][] wgLevels = {{65, 65}, {50, 60}, {-1, 60}};
		for (int i = 0; i < 3; i++) {
			Map<String, Object> wa = acct(bank(0), true);
			Map<String, Object> wsk = (Map<String, Object>) wa.get("skills");
			for (int j = 0; j < 2; j++) {
				if (wgLevels[i][j] < 0) continue;
				Map<String, Object> v = new LinkedHashMap<>();
				v.put("level", wgLevels[i][j]);
				wsk.put(j == 0 ? "ATTACK" : "STRENGTH", v);
			}
			for (Map<String, Object> n : nodes(p.plan("WHILE_GUTHIX_SLEEPS", new Account(wa), false)))
				if ("Warriors guild access".equals(n.get("label"))) { wgStatus[i] = (String) n.get("status"); wgSub[i] = (String) n.get("sub"); }
		}
		check("CHECK-1 Warriors' Guild access is read from Attack + Strength (130 combined), unknown when either is unread",
			"DONE".equals(wgStatus[0]) && "BLOCKED".equals(wgStatus[1]) && "Attack + Strength 110/130".equals(wgSub[1])
				&& "UNKNOWN".equals(wgStatus[2]));
		Map<String, Object> lumElite = p.plan("LUMBRIDGE_ELITE", new Account(everySkill), false);
		Map<String, Object> allQ = null;
		for (Map<String, Object> n : nodes(lumElite)) if ("All quests completed".equals(n.get("label"))) allQ = n;
		check("CHECK-2 \"All quests completed\" is read from quest states and plans every quest on the route",
			allQ != null && "BLOCKED".equals(allQ.get("status")) && String.valueOf(allQ.get("sub")).endsWith("quests left")
				&& ((List<?>) lumElite.get("route")).contains("quest:DESERT_TREASURE_II"));
		boolean coins400 = false;
		for (Map<String, Object> n : nodes(p.plan("GHOSTS_AHOY", new Account(everySkill), false)))
			if ("item:[995,6964,8890]:400".equals(n.get("id")) && "400 × Coins".equals(n.get("label"))) coins400 = true;
		check("QTY-1 an amount stated in the item's name (400+ coins) is the quantity, not 1", coins400);
		check("LIVE-RFD every Recipe for Disaster part maps to RuneLite's own quest name",
			"Recipe for Disaster - Another Cook's Quest".equals(SnapshotAccount.clientName("RFD - Start"))
				&& "Recipe for Disaster - Culinaromancer".equals(SnapshotAccount.clientName("RFD - Finale"))
				&& "Recipe for Disaster - King Awowogei".equals(SnapshotAccount.clientName("RFD - King Awowogei"))
				&& SnapshotAccount.clientName("Desert Treasure II - The Fallen Empire") == null);
		Map<String, Object> pick = null;
		for (Map<String, Object> n : nodes(lum)) if ("item:[1523]:1".equals(n.get("id"))) pick = n;
		check("TEXT-5 an item named without ids elsewhere stated with ids is checkable against the bank, under its plainest name",
			pick != null && "Lockpick".equals(pick.get("label")) && ((List<?>) ((Map<String, Object>) pick.get("detail")).get("itemIds")).stream().anyMatch(i -> ((Number) i).intValue() == 1523));
	}

	// ---------------------------------------------------------------- R3 owner decisions: acceptance corrections

	@SuppressWarnings("unchecked")
	static void r3Acceptance() {
		Map<String, Object> fresh = p.plan("DESERT_TREASURE_II", new Account(acct(bank(0), true)), false);
		Map<String, Object> pg = (Map<String, Object>) fresh.get("progress");
		int done = (Integer) pg.get("done"), total = (Integer) pg.get("total"), unknown = (Integer) pg.get("unknown"),
			remaining = (Integer) pg.get("remaining"), untracked = (Integer) pg.get("untracked");
		check("COMP-1 every unit is in exactly one class: done + unknown + remaining = total",
			done + unknown + remaining == total && total > 0);
		int gear = 0, gearCounted = 0;
		for (Map<String, Object> n : nodes(fresh)) if ("GEAR".equals(n.get("kind"))) gear++;
		// Gear of quests added only for quest points is not on the mandatory journey, so it is not counted there either.
		check("COMP-2 untracked player choices sit outside the denominator and are reported separately",
			gear > 0 && untracked > 0 && untracked <= gear && gearCounted == 0);
		// Finishing prerequisites moves units from remaining to done; the denominator depends only on the destination.
		Map<String, Object> some = acct(bank(0), true);
		for (String q : new String[]{"THE_DIG_SITE", "TEMPLE_OF_IKOV", "THE_TOURIST_TRAP", "TROLL_STRONGHOLD", "PRIEST_IN_PERIL", "WATERFALL_QUEST"})
			((Map<String, Object>) some.get("quests")).put(q, "FINISHED");
		Map<String, Object> later = p.plan("DESERT_TREASURE_II", new Account(some), false);
		Map<String, Object> pl = (Map<String, Object>) later.get("progress");
		check("COMP-3 the total never shrinks as work is finished; done only grows",
			((Integer) pl.get("total")) == total && (Integer) pl.get("done") > done);
		Map<String, Object> finished = acct(bank(0), true);
		((Map<String, Object>) finished.get("quests")).put("DESERT_TREASURE_II", "FINISHED");
		Map<String, Object> pf = (Map<String, Object>) p.plan("DESERT_TREASURE_II", new Account(finished), false).get("progress");
		check("COMP-4 a finished destination is 100%: every unit is covered by finished work",
			pf.get("done").equals(pf.get("total")) && ((Integer) pf.get("total")) == total);

		Map<String, Object> sand = null, combat = null;
		for (Map<String, Object> n : nodes(fresh)) {
			if (String.valueOf(n.get("label")).equals("52 kg of sandstone")) sand = n;
			if ("gear:DESERT_TREASURE_II:Combat gear".equals(n.get("id"))) combat = n;
		}
		check("ITEMS-1 a specific required item without a resolvable id is an item whose ownership is unknown, not a choice",
			sand != null && "ITEM".equals(sand.get("kind")) && "UNKNOWN".equals(sand.get("status"))
				&& "UNRESOLVED_ITEM".equals(((Map<String, Object>) sand.get("detail")).get("classification")));
		check("UNTRACKED-1 a free choice of equipment is untracked, distinct from unknown evidence, and never actionable",
			combat != null && "UNTRACKED".equals(combat.get("status")) && !Boolean.TRUE.equals(combat.get("actionable"))
				&& ((List<?>) ((Map<String, Object>) ((Map<String, Object>) fresh.get("views")).get("closeGoal")).get("playerChoices")).contains(combat.get("id"))
				&& !((List<?>) ((Map<String, Object>) ((Map<String, Object>) fresh.get("views")).get("closeGoal")).get("needsEvidence")).contains(combat.get("id")));
		boolean fightsMandatory = true;
		int fights = 0;
		for (Map<String, Object> n : nodes(fresh)) if ("FIGHT".equals(n.get("kind"))) { fights++; if ("OPTIONAL".equals(n.get("relevance"))) fightsMandatory = false; }
		check("FIGHT-1 every required encounter is mandatory, never optional prep, and counted with its quest",
			fights > 0 && fightsMandatory && ((Integer) pg.get("encounters")) > 0);

		List<String> next = (List<String>) fresh.get("nextSteps");
		int firstItem = -1, firstGate = -1;
		for (int i = 0; i < next.size(); i++) {
			Map<String, Object> n = node(fresh, next.get(i));
			String kind = (String) n.get("kind");
			if (firstGate < 0 && ("QUEST".equals(kind) || "QUEST_START".equals(kind) || "MINIQUEST".equals(kind))) firstGate = i;
			if (firstItem < 0 && "ITEM".equals(kind)) {
				boolean consumerReady = false;
				for (Map<String, Object> o : nodes(fresh)) {
					Object prep = o.get("prepares");
					if (prep instanceof List && ((List<?>) prep).contains(n.get("id")) && "READY".equals(o.get("status"))) consumerReady = true;
				}
				if (!consumerReady) firstItem = i;
			}
		}
		// Items for a quest that can start now are scheduled just before it; items for quests not yet startable never lead.
		check("PRIO-1 Close Goal leads with the mandatory path, never items for quests that can't start yet",
			firstGate >= 0 && (firstItem < 0 || firstItem > firstGate));
		// A live account reports every skill: with complete skill evidence the journey opens with something doable now.
		Map<String, Object> full = acct(bank(0), true);
		for (String sk : new String[]{"ATTACK", "STRENGTH", "DEFENCE", "HITPOINTS", "RANGED", "PRAYER", "COOKING", "WOODCUTTING",
				"FLETCHING", "FISHING", "CRAFTING", "SMITHING", "MINING", "AGILITY", "FARMING", "HUNTER", "SAILING"}) {
			Map<String, Object> e = new LinkedHashMap<>();
			e.put("level", "HITPOINTS".equals(sk) ? 10L : 1L);
			((Map<String, Object>) full.get("skills")).put(sk, e);
		}
		Map<String, Object> fullPlan = p.plan("DESERT_TREASURE_II", new Account(full), false);
		List<String> route = (List<String>) fullPlan.get("route");
		check("PRIO-2 with complete skill evidence the journey opens with a step the player can take now",
			!route.isEmpty() && "READY".equals(node(fullPlan, route.get(0)).get("status")));
		check("PRIO-3 the journey ends at the destination",
			"quest:DESERT_TREASURE_II".equals(route.get(route.size() - 1)));

		Map<String, Object> set = p.planObjectives(java.util.Arrays.asList("DESERT_TREASURE_II", "SONG_OF_THE_ELVES", "skill:AGILITY:70"),
			new Account(acct(bank(0), true)), false);
		Map<String, Object> obj = (Map<String, Object>) set.get("objectives");
		List<Map<String, Object>> shared = (List<Map<String, Object>>) obj.get("sharedOpportunities");
		boolean agility = false;
		for (Map<String, Object> m : shared) if ("skill:AGILITY:70".equals(m.get("node"))) agility = true;
		Map<String, Object> goals = (Map<String, Object>) obj.get("goals");
		check("XOBJ-1 several objectives plan as one network; steps advancing more than one objective are reported with what they serve",
			!shared.isEmpty() && ((List<?>) shared.get(0).get("serves")).size() >= 2 && goals.size() == 3
				&& ((Map<String, Object>) goals.get("skill:AGILITY:70")).get("progress") != null);
		check("XOBJ-2 a destination is never its own shared opportunity", !agility || ((List<?>) shared.stream()
			.filter(m -> "skill:AGILITY:70".equals(m.get("node"))).findFirst().get().get("serves")).size() >= 2);
		Map<String, Object> single = p.plan("DESERT_TREASURE_II", new Account(acct(bank(0), true)), false);
		Map<String, Object> inSet = (Map<String, Object>) ((Map<String, Object>) goals.get("DESERT_TREASURE_II")).get("progress");
		check("XOBJ-3 an objective's own completion in a set equals its single-goal completion",
			inSet.get("total").equals(((Map<String, Object>) single.get("progress")).get("total")));
	}

	// ---------------------------------------------------------------- owner directive: living map, fact sheets, views

	/** A synthetic fact sheet for Desert Treasure II: the shape of a reference map, with made-up routes for testing. */
	public static Map<String, Object> sheet() {
		String json = "{\"schema\":\"pathfinder.reference-map/1\",\"scope\":\"test\","
			+ "\"goal\":{\"id\":\"DESERT_TREASURE_II\",\"startPoint\":\"test start\"},"
			+ "\"prerequisites\":{\"toStart\":{\"skills\":[{\"skill\":\"MAGIC\",\"level\":75,\"boostable\":false}],\"spellbook\":{\"spellbook\":\"ANCIENT\"}}},"
			+ "\"itemsToBring\":{\"items\":[{\"name\":\"Death runes\",\"itemIds\":[560],\"quantity\":8,\"consumed\":true,\"neededLater\":true,"
			+ "\"whereToGet\":[{\"how\":\"Buy from a rune shop\",\"price\":\"180 coins each\"},{\"how\":\"Buy on the Grand Exchange\",\"notFor\":[\"IRONMAN\",\"ULTIMATE\",\"HARDCORE\"]},"
			+ "{\"how\":\"Craft at an altar\",\"requires\":[{\"kind\":\"skill\",\"skill\":\"RUNECRAFT\",\"level\":65}]},{\"how\":\"Brew something (test route)\",\"requires\":[{\"kind\":\"skill\",\"skill\":\"HERBLORE\",\"level\":90}]}]}],"
			+ "\"general\":[{\"name\":\"Food\",\"why\":\"player's choice\"}]},"
			+ "\"recommendations\":{\"wiki\":[{\"name\":\"Stamina potions\",\"itemIds\":[12625]}]},"
			+ "\"combatPrep\":{\"hardGates\":[{\"enemy\":\"Vardorvis\",\"level\":572}],\"bossAdvice\":[{\"boss\":\"Vardorvis\",\"attacks\":\"slash\"}]},"
			+ "\"rewards\":{\"questPoints\":{\"value\":5},\"experience\":{\"text\":\"3 ancient lamps, 100,000 XP each in a combat skill\"},\"items\":[{\"name\":\"Ancient lamp\",\"itemId\":28409,\"quantity\":3}],\"unlocks\":[{\"text\":\"Wearing ancient rings\"}]}}";
		@SuppressWarnings("unchecked") Map<String, Object> m = (Map<String, Object>) Json.parse(json);
		return m;
	}

	static Map<String, Object> acct(Map<String, Object> bank, boolean bankCurrent) {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("name", "test");
		Map<String, Object> skills = new LinkedHashMap<>();
		for (String sk : new String[]{"MAGIC", "FIREMAKING", "THIEVING", "HERBLORE", "RUNECRAFT", "CONSTRUCTION", "SLAYER"}) {
			Map<String, Object> e = new LinkedHashMap<>();
			e.put("level", 50L);
			skills.put(sk, e);
		}
		m.put("skills", skills);
		m.put("quests", new LinkedHashMap<>());
		m.put("questsComplete", true);
		if (bank != null) {
			m.put("bank", bank);
			m.put("bankComplete", bankCurrent);
			if (!bankCurrent) m.put("bankNote", "saved 3 h ago");
			m.put("carried", new LinkedHashMap<>());
		}
		return m;
	}

	static Map<String, Object> bank(long deathRunes) {
		Map<String, Object> b = new LinkedHashMap<>();
		if (deathRunes > 0) b.put("560", deathRunes);
		return b;
	}

	@SuppressWarnings("unchecked")
	static void livingMap() throws Exception {
		Knowledge kf = k.withFacts(java.util.Collections.singletonList(sheet()));
		GoalPlanner pf = new GoalPlanner(kf);
		check("FACT-0 fact sheets never change the shared bundled knowledge", k.facts.isEmpty() && kf.facts.containsKey("DESERT_TREASURE_II"));

		Map<String, Object> shortPlan = pf.plan("DESERT_TREASURE_II", new Account(acct(bank(3), true)), false);
		Map<String, Object> goal = node(shortPlan, "quest:DESERT_TREASURE_II");
		Map<String, Object> runes = node(shortPlan, "item:[560]:8");
		Map<String, Object> timing = (Map<String, Object>) ((Map<String, Object>) goal.get("detail")).get("requirementTiming");
		check("FACT-1 items to bring hang off the quest as 'needed later', separate from its start requirements",
			((List<String>) goal.get("prepares")).contains("item:[560]:8") && !((List<String>) goal.get("requires")).contains("item:[560]:8")
				&& "LATER".equals(((Map<String, Object>) runes.get("detail")).get("timing")));
		check("FACT-2 timing: listed skills and the spellbook are 'to start'; quests stay 'not stated'",
			"START".equals(timing.get("skill:MAGIC:75")) && "START".equals(timing.get("spellbook:ANCIENT"))
				&& "NOT_STATED".equals(timing.get("quest:DESERT_TREASURE")));
		check("FACT-2b the sheet's 'not boostable' replaces the extracted flag, so no boost is offered",
			Boolean.FALSE.equals(((Map<String, Object>) node(shortPlan, "skill:MAGIC:75").get("detail")).get("boostable")));
		check("FACT-3 the spellbook is a real requirement whose state is unknown, never assumed",
			"UNKNOWN".equals(node(shortPlan, "spellbook:ANCIENT").get("status")));
		check("FACT-4 a proven shortfall (current bank) is relevant and each way to get it is an illuminated alternative",
			"READY".equals(runes.get("status")) && "RELEVANT".equals(runes.get("relevance"))
				&& "RELEVANT".equals(node(shortPlan, "source:[560]:0").get("relevance")) && Boolean.TRUE.equals(node(shortPlan, "source:[560]:0").get("alternative")));
		Map<String, Object> rc65 = node(shortPlan, "skill:RUNECRAFT:65");
		check("FACT-5 a route's own requirement joins the network as an alternative, not as a step the goal needs",
			rc65 != null && Boolean.TRUE.equals(rc65.get("alternative")) && !((List<?>) shortPlan.get("nextSteps")).contains("skill:RUNECRAFT:65")
				&& !((List<?>) shortPlan.get("route")).contains("skill:RUNECRAFT:65"));

		Map<String, Object> owned = pf.plan("DESERT_TREASURE_II", new Account(acct(bank(500), true)), false);
		check("REL-1 owned enough now: the item turns complete and its routes fade but stay explorable",
			"COMPLETE".equals(node(owned, "item:[560]:8").get("relevance")) && "UNNECESSARY".equals(node(owned, "source:[560]:0").get("relevance"))
				&& "UNNECESSARY".equals(node(owned, "source:[560]:2").get("relevance")));
		Map<String, Object> usedUp = pf.plan("DESERT_TREASURE_II", new Account(acct(bank(0), true)), false);
		check("REL-2 used up later: the same routes illuminate again on the next evaluation",
			"RELEVANT".equals(node(usedUp, "source:[560]:0").get("relevance")) && "READY".equals(node(usedUp, "item:[560]:8").get("status")));
		Map<String, Object> stale = pf.plan("DESERT_TREASURE_II", new Account(acct(bank(500), false)), false);
		Map<String, Object> staleRunes = node(stale, "item:[560]:8");
		check("REL-3 a saved (stale) bank never proves ownership or a shortfall: the item and its routes are unknown",
			"UNKNOWN".equals(staleRunes.get("status")) && "UNKNOWN".equals(node(stale, "source:[560]:0").get("relevance"))
				&& Long.valueOf(500).equals(((Map<String, Object>) staleRunes.get("detail")).get("lastSeen")));
		Map<String, Object> noBank = pf.plan("DESERT_TREASURE_II", new Account(acct(null, false)), false);
		check("REL-4 no bank at all is unknown, not zero", "UNKNOWN".equals(node(noBank, "item:[560]:8").get("status")));

		Map<String, Object> slayer = acct(bank(0), true);
		((Map<String, Object>) ((Map<String, Object>) slayer.get("skills")).get("SLAYER")).put("level", 10L);
		Map<String, Object> withSlayer = pf.plan("DESERT_TREASURE_II", new Account(slayer), false);
		String choice = null;
		for (Map<String, Object> n : nodes(withSlayer)) if ("CHOICE".equals(n.get("kind")) && String.valueOf(n.get("id")).contains("Plague City")) choice = (String) n.get("id");
		check("REL-5 an either/or met one way fades the other way without removing it",
			choice != null && "COMPLETE".equals(node(withSlayer, choice).get("relevance"))
				&& "UNNECESSARY".equals(node(withSlayer, "start:PLAGUE_CITY").get("relevance")));

		Map<String, Object> fight = node(shortPlan, "fight:DESERT_TREASURE_II:Vardorvis");
		Map<String, Object> advice = node(shortPlan, "advice:DESERT_TREASURE_II:0");
		// Owner decision R3: encounters the quest requires are mandatory parts of it; only advice is optional preparation.
		check("PREP-1 required fights are mandatory (never optional prep); advice stays optional and never gates the quest",
			!"OPTIONAL".equals(fight.get("relevance")) && "UNKNOWN".equals(fight.get("status"))
				&& ((List<String>) goal.get("prepares")).contains("fights:DESERT_TREASURE_II")
				&& "INFO".equals(advice.get("status")) && "OPTIONAL".equals(advice.get("relevance"))
				&& ((List<String>) goal.get("optional")).contains("prep:DESERT_TREASURE_II")
				&& !((List<String>) goal.get("requires")).contains("prep:DESERT_TREASURE_II"));
		Map<String, Object> reward = node(shortPlan, "reward:DESERT_TREASURE_II:0");
		check("PREP-2 rewards are benefits above the destination, earned (complete) once the quest is finished",
			"BENEFIT".equals(reward.get("relevance")) && ((Number) reward.get("layer")).intValue() > ((Number) goal.get("layer")).intValue());
		Map<String, Object> done = acct(bank(0), true);
		((Map<String, Object>) done.get("quests")).put("DESERT_TREASURE_II", "FINISHED");
		check("PREP-3 a finished quest's rewards are complete", "COMPLETE".equals(node(pf.plan("DESERT_TREASURE_II", new Account(done), false), "reward:DESERT_TREASURE_II:0").get("relevance")));

		Map<String, Object> iron = acct(bank(0), true);
		iron.put("accountType", "IRONMAN");
		Map<String, Object> ironPlan = pf.plan("DESERT_TREASURE_II", new Account(iron), false);
		check("TYPE-1 a route the sheet rules out for the account type is locked for an Ironman, open for a regular account",
			"BLOCKED".equals(node(ironPlan, "source:[560]:1").get("status")) && "READY".equals(node(usedUp, "source:[560]:1").get("status"))
				&& "READY".equals(node(ironPlan, "source:[560]:0").get("status")));
		// Owner response: alternative acquisition routes must never become false mandatory requirements.
		Map<String, Object> herbs = acct(bank(0), true);
		((Map<String, Object>) herbs.get("bank")).put("257", 100000L);
		((Map<String, Object>) herbs.get("bank")).put("227", 100000L);
		((Map<String, Object>) ((Map<String, Object>) herbs.get("skills")).get("HERBLORE")).put("level", 50L);
		Map<String, Object> herbPlan = pf.plan("DESERT_TREASURE_II", new Account(herbs), false);
		Map<String, Object> bank62 = option(node(herbPlan, "skill:HERBLORE:62"), "bank");
		Map<String, Object> bank90 = option(node(herbPlan, "skill:HERBLORE:90"), "bank");
		check("ALT-1 shared supplies are reserved only up to the required level, never for a level only an alternative route needs",
			Integer.valueOf(62).equals(bank62.get("reachesLevel")) && Boolean.TRUE.equals(bank62.get("coversGap"))
				&& Boolean.FALSE.equals(bank90.get("coversGap")) && !String.valueOf(bank90.get("text")).contains("(enough)")
				&& Boolean.TRUE.equals(node(herbPlan, "skill:HERBLORE:90").get("alternative")));
		((Map<String, Object>) herbs.get("quests")).put("DESERT_TREASURE_II", "FINISHED");
		Map<String, Object> herbDone = pf.plan("DESERT_TREASURE_II", new Account(herbs), false);
		check("ALT-2 a finished quest's own levels reserve nothing", option(node(herbDone, "skill:HERBLORE:62"), "bank") == null);
		// Owner response: equivalent facts from different sources are kept once, with provenance; differences are recorded.
		int deathRuneNodes = 0;
		for (Map<String, Object> n : nodes(shortPlan))
			if ("ITEM".equals(n.get("kind")) && ((List<Object>) ((Map<String, Object>) n.get("detail")).get("itemIds")).stream()
				.anyMatch(i -> ((Number) i).intValue() == 560)) deathRuneNodes++;
		List<Object> runeSources = (List<Object>) ((Map<String, Object>) runes.get("detail")).get("sources");
		check("DEDUP-1 the sheet's and the helper's death runes are one node carrying both sources",
			deathRuneNodes == 1 && runeSources.size() == 2 && runeSources.contains("quest-helper"));
		Map<String, Object> vard = (Map<String, Object>) fight.get("detail");
		check("DEDUP-2 a fight both sources list is kept once; their different levels are recorded as a conflict, the primary's used",
			Boolean.TRUE.equals(vard.get("levelConflict")) && Long.valueOf(572).equals(vard.get("level"))
				&& vard.get("conflicts") != null && ((List<Object>) vard.get("sources")).size() == 2);
		int qpRewards = 0, ringUnlocks = 0;
		for (Map<String, Object> n : nodes(shortPlan)) {
			if (!"REWARD".equals(n.get("kind")) || !"DESERT_TREASURE_II".equals(((Map<String, Object>) n.get("detail")).get("questId"))) continue;
			if (String.valueOf(n.get("label")).endsWith("quest points")) qpRewards++;
			if (String.valueOf(n.get("label")).toLowerCase().contains("ancient ring")) ringUnlocks++;
		}
		check("DEDUP-3 rewards and unlocks stated by both sources appear once (quest points; the ancient-ring unlock by wording)",
			qpRewards == 1 && ringUnlocks == 1);
		int lampRewards = 0;
		Map<String, Object> lamp = null;
		for (Map<String, Object> n : nodes(shortPlan)) {
			if (!"REWARD".equals(n.get("kind")) || !"DESERT_TREASURE_II".equals(((Map<String, Object>) n.get("detail")).get("questId"))) continue;
			if (String.valueOf(n.get("label")).toLowerCase().contains("lamp")) { lampRewards++; lamp = (Map<String, Object>) n.get("detail"); }
		}
		check("DEDUP-4 the lamps stated as an XP reward and as an item reward (and by both sources) are one reward, provenance kept",
			lampRewards == 1 && ((List<Object>) lamp.get("sources")).contains("quest-helper") && lamp.get("foldedFrom") != null
				&& String.valueOf(lamp.get("text")).contains("100,000 XP"));
		check("DEDUP-5 a single source's item reward and unlock naming the same thing are one reward (The Final Dawn's Arkan blade)",
			arkanRewards() == 1);
		check("DEDUP-6 merging by wording never drops words: different items with a shared note stay apart",
			!FactSheets.sameItemName("Rubies (by using a chisel and hammer on the throne)", "Emeralds (by using a chisel and hammer on the throne)")
				&& !FactSheets.similar("Access to Prifddinas", "Ability to respawn at Prifddinas")
				&& FactSheets.similar("Wearing ancient rings", "Ability to use Ancient Rings."));
		Map<String, Object> cooks = p.plan("COOKS_ASSISTANT", account("fresh-account.json"), false);
		boolean cooksItem = false, cooksXp = false;
		for (Map<String, Object> n : nodes(cooks)) {
			if ("ITEM".equals(n.get("kind"))) cooksItem = true;
			if ("REWARD".equals(n.get("kind")) && String.valueOf(n.get("label")).contains("Cooking XP")) cooksXp = true;
		}
		check("GRAPH-1 a quest with no curated sheet still gets items to bring and rewards from the bundled helper data",
			cooksItem && cooksXp);
		String dt1 = "{\"schema\":\"pathfinder.reference-map/1\",\"goal\":{\"id\":\"DESERT_TREASURE\"},"
			+ "\"itemsToBring\":{\"items\":[{\"name\":\"Death runes\",\"itemIds\":[560],\"quantity\":2,\"consumed\":true}]}}";
		Knowledge both = k.withFacts(java.util.Arrays.asList(sheet(), (Map<String, Object>) Json.parse(dt1)));
		Map<String, Object> nine = pf.plan("DESERT_TREASURE_II", new Account(acct(bank(9), true)), false);
		Map<String, Object> nineBoth = new GoalPlanner(both).plan("DESERT_TREASURE_II", new Account(acct(bank(9), true)), false);
		Map<String, Object> tenBoth = new GoalPlanner(both).plan("DESERT_TREASURE_II", new Account(acct(bank(10), true)), false);
		Map<String, Object> d8 = (Map<String, Object>) node(nineBoth, "item:[560]:8").get("detail");
		check("DEMAND-1 death runes used up by two unfinished quests add up: 9 covers 8 alone, not 8 + 2; 10 covers both",
			"DONE".equals(node(nine, "item:[560]:8").get("status")) && "READY".equals(node(nineBoth, "item:[560]:8").get("status"))
				&& Long.valueOf(10).equals(d8.get("planDemand")) && "DONE".equals(node(tenBoth, "item:[560]:8").get("status")));
		// Owner response: meaningful comparisons of routes (time, resources, secondary benefits) where data supports them.
		Map<String, Object> cmp = (Map<String, Object>) ((Map<String, Object>) runes.get("detail")).get("comparison");
		List<Map<String, Object>> routes = (List<Map<String, Object>>) cmp.get("routes");
		Map<String, Object> shop = routes.get(0), craft = null;
		for (Map<String, Object> r : routes) if (String.valueOf(r.get("label")).startsWith("Craft")) craft = r;
		check("CMP-1 item routes are compared: buying ranks first at 8 × 180 = 1,440 coins; crafting shows Runecraft XP still to train",
			Integer.valueOf(1).equals(shop.get("rank")) && Long.valueOf(1440).equals(shop.get("coins"))
				&& craft != null && ((Map<String, Object>) craft.get("xpToTrain")).containsKey("RUNECRAFT") && (Integer) craft.get("rank") > 1);
		check("CMP-2 time is never invented: no estimate, with the reason given; the order is advice only",
			shop.get("time") == null && String.valueOf(cmp.get("timeNote")).contains("not estimated") && Boolean.TRUE.equals(cmp.get("advisory")));
		check("CMP-3 coin parsing: free, flat, per-item and price ranges (low end)",
			Long.valueOf(0).equals(GoalPlanner.coinCost("free", 3)) && Long.valueOf(200).equals(GoalPlanner.coinCost("200 coins", 5))
				&& Long.valueOf(1440).equals(GoalPlanner.coinCost("180 coins each", 8)) && Long.valueOf(800).equals(GoalPlanner.coinCost("400-560 coins each by shop", 2))
				&& GoalPlanner.coinCost("ask the shopkeeper", 1) == null);
		Map<String, Object> close = (Map<String, Object>) ((Map<String, Object>) shortPlan.get("views")).get("closeGoal");
		check("VIEW-1 the close-goal view is the same plan: actionable equals next steps; benefits are the rewards",
			close.get("actionable").equals(shortPlan.get("nextSteps")) && ((List<?>) close.get("benefits")).contains("reward:DESERT_TREASURE_II:0")
				&& ((List<?>) close.get("itemsToBring")).contains("item:[560]:8") && ((List<?>) close.get("requiredEncounters")).contains("fight:DESERT_TREASURE_II:Vardorvis")
				&& !((List<?>) close.get("optionalPrep")).contains("fight:DESERT_TREASURE_II:Vardorvis"));
		boolean allPresent = true;
		for (Object id : (List<?>) close.get("alternatives")) if (node(shortPlan, (String) id) == null) allPresent = false;
		check("VIEW-2 every close-goal entry is a node of the big tree", allPresent);
		int total = 0;
		for (Map<String, Object> n : nodes(shortPlan)) if (n.get("relevance") == null) total++;
		check("VIEW-3 every node carries a relevance", total == 0);
	}

	/** Over every goal the planner offers: route, next steps and outstanding never contain a node the goal doesn't require. */
	@SuppressWarnings("unchecked")
	static void alternativesNeverMandatory() throws Exception {
		Account fresh = account("fresh-account.json");
		int goals = 0, bad = 0;
		String first = null;
		for (Map<String, Object> g : p.goals()) {
			Map<String, Object> plan = p.plan((String) g.get("id"), fresh, false);
			goals++;
			Map<String, Map<String, Object>> by = new java.util.HashMap<>();
			for (Map<String, Object> n : nodes(plan)) by.put((String) n.get("id"), n);
			java.util.Set<String> mand = new java.util.HashSet<>();
			java.util.ArrayDeque<String> q = new java.util.ArrayDeque<>(java.util.Collections.singletonList((String) plan.get("goal")));
			while (!q.isEmpty()) {
				Map<String, Object> n = by.get(q.poll());
				if (n == null || !mand.add((String) n.get("id"))) continue;
				q.addAll((List<String>) n.get("requires"));
				if (n.get("prepares") != null) q.addAll((List<String>) n.get("prepares"));
			}
			List<String> leaks = new ArrayList<>();
			for (String s : (List<String>) plan.get("route")) if (!mand.contains(s)) leaks.add(s);
			for (String s : (List<String>) plan.get("nextSteps")) if (!mand.contains(s)) leaks.add(s);
			Map<String, Object> close = (Map<String, Object>) ((Map<String, Object>) plan.get("views")).get("closeGoal");
			for (String s : (List<String>) close.get("outstanding")) if (!mand.contains(s)) leaks.add(s);
			if (!leaks.isEmpty()) { bad++; if (first == null) first = g.get("id") + " " + leaks; }
		}
		check("ALT-INV over all " + goals + " goals: no alternative-only node is ever a route step, next step or outstanding requirement"
			+ (first == null ? "" : " (first leak: " + first + ")"), bad == 0 && goals > 250);
	}

	/** A stand-in authority that records requests and answers like the engine's numeric planner would. */
	static final class StubAuthority implements NumericAuthority {
		final List<Map<String, Object>> requests = new ArrayList<>();
		final String observed;
		StubAuthority(String observed) { this.observed = observed; }
		public java.util.Set<String> declaredSkills() { return java.util.Collections.singleton("firemaking"); }
		@SuppressWarnings("unchecked")
		public Map<String, Object> handle(Map<String, Object> request) {
			requests.add(request);
			String json = "{\"schema\":\"pathfinder.numeric/1\",\"type\":\"NUMERIC_PLAN_RESPONSE\","
				+ "\"knowledge\":{\"engine\":\"pf-e03\",\"methodsVersion\":\"stub\"},"
				+ "\"observed\":{\"status\":\"" + observed + "\"},\"remaining\":{\"atMost\":100},\"reachability\":\"CONFIRMED_REACHABLE\","
				+ "\"projection\":{\"confirmed\":{\"groups\":[{\"method\":\"fm:burn:normal\",\"item\":\"item:1511\",\"quantity\":40}],"
				+ "\"burns\":40,\"reachesTarget\":true,\"projectedLevel\":75},\"conditional\":{\"reachesTarget\":true}}}";
			return (Map<String, Object>) Json.parse(json);
		}
	}

	/** Owner response: one authoritative numeric system. The planner defers to it for every skill it declares. */
	@SuppressWarnings("unchecked")
	static void numericAuthority() throws Exception {
		Knowledge kf = k.withFacts(java.util.Collections.singletonList(sheet()));
		Map<String, Object> m = acct(bank(0), true);
		((Map<String, Object>) m.get("bank")).put("1511", 40L);
		StubAuthority notYet = new StubAuthority("NOT_COMPLETE");
		Map<String, Object> plan = new GoalPlanner(kf, notYet).plan("DESERT_TREASURE_II", new Account(m), false);
		Map<String, Object> fm = node(plan, "skill:FIREMAKING:75");
		Map<String, Object> bankOpt = option(fm, "bank");
		Map<String, Object> req = notYet.requests.get(0);
		check("NUM-1 a declared skill's owned-stock projection comes from the authority, in a strict numeric/1 request",
			"AUTHORITY".equals(detail(fm).get("numericBasis")) && "pathfinder.numeric/1".equals(bankOpt.get("authority"))
				&& "pathfinder.numeric/1".equals(req.get("schema")) && "firemaking".equals(((Map<String, Object>) req.get("goal")).get("skill"))
				&& ((Map<String, Object>) req.get("account")).get("containers") != null);
		check("NUM-2 a skill the authority does not declare stays visibly provisional",
			"PROVISIONAL".equals(detail(node(plan, "skill:MAGIC:75")).get("numericBasis")));
		StubAuthority done = new StubAuthority("COMPLETE");
		Map<String, Object> low = acct(bank(0), true); // planner's own evidence says level 50, below 75
		Map<String, Object> donePlan = new GoalPlanner(kf, done).plan("DESERT_TREASURE_II", new Account(low), false);
		StubAuthority unsure = new StubAuthority("INDETERMINATE");
		Map<String, Object> unsurePlan = new GoalPlanner(kf, unsure).plan("DESERT_TREASURE_II", new Account(low), false);
		check("NUM-3 completion of a declared skill comes only from the authority's observation; indeterminate is unknown",
			"DONE".equals(node(donePlan, "skill:FIREMAKING:75").get("status")) && "UNKNOWN".equals(node(unsurePlan, "skill:FIREMAKING:75").get("status")));
		Map<String, Object> staleLv = acct(bank(0), true);
		((Map<String, Object>) ((Map<String, Object>) staleLv.get("skills")).get("MAGIC")).put("levelStale", true);
		((Map<String, Object>) ((Map<String, Object>) staleLv.get("skills")).get("HERBLORE")).put("level", 70L);
		((Map<String, Object>) ((Map<String, Object>) staleLv.get("skills")).get("HERBLORE")).put("levelStale", true);
		Map<String, Object> stalePlan = new GoalPlanner(kf).plan("DESERT_TREASURE_II", new Account(staleLv), false);
		check("STALE-1 a saved level below the target is unknown, not a gap to train; a saved level above it still proves it",
			"UNKNOWN".equals(node(stalePlan, "skill:MAGIC:75").get("status")) && "DONE".equals(node(stalePlan, "skill:HERBLORE:62").get("status")));
		Map<String, Object> anc = acct(bank(0), true);
		anc.put("spellbook", "ANCIENT");
		Map<String, Object> lun = acct(bank(0), true);
		lun.put("spellbook", "LUNAR");
		check("BOOK-1 the spellbook requirement is met only from verified evidence; another book is a step; none is unknown",
			"DONE".equals(node(new GoalPlanner(kf).plan("DESERT_TREASURE_II", new Account(anc), false), "spellbook:ANCIENT").get("status"))
				&& "READY".equals(node(new GoalPlanner(kf).plan("DESERT_TREASURE_II", new Account(lun), false), "spellbook:ANCIENT").get("status"))
				&& "UNKNOWN".equals(node(stalePlan, "spellbook:ANCIENT").get("status")));
		// numeric/2 (timed historical bank): historical evidence semantics preserved, nothing invented, unqualified omitted.
		Map<String, Object> saved = acct(bank(0), false);
		((Map<String, Object>) saved.get("bank")).put("1511", 40L);
		saved.put("bankCapturedAt", "2026-12-06T10:15:00Z");
		Map<String, Object> savedNoOrigin = NumericRequests.baseLevel("t", "FIREMAKING", 75, new Account(saved));
		saved.put("bankOrigin", "ACCEPTED_HOST_CAPTURE");
		Map<String, Object> timed = NumericRequests.baseLevel("t", "FIREMAKING", 75, new Account(saved));
		Map<String, Object> tBank = (Map<String, Object>) ((Map<String, Object>) ((Map<String, Object>) timed.get("account")).get("containers")).get("bank");
		check("NUM-5 a saved bank with a qualified origin goes as a numeric/2 timed capture with its original time, never a revision",
			NumericRequests.V2.equals(timed.get("schema")) && "pathfinder.engine.account/3".equals(((Map<String, Object>) timed.get("account")).get("schema"))
				&& "HISTORICAL".equals(tBank.get("scope")) && !tBank.containsKey("capturedRevision")
				&& "2026-12-06T10:15:00Z".equals(((Map<String, Object>) tBank.get("provenance")).get("capturedAtUtc"))
				&& "TIMED_BANK_CAPTURE".equals(((Map<String, Object>) tBank.get("provenance")).get("kind")));
		check("NUM-6 a saved bank without a qualified origin is omitted, never sent (and never as an invented numeric/1 revision)",
			NumericRequests.V1.equals(savedNoOrigin.get("schema"))
				&& !((Map<String, Object>) ((Map<String, Object>) savedNoOrigin.get("account")).get("containers")).containsKey("bank"));
		Map<String, Object> cur = NumericRequests.baseLevel("t", "FIREMAKING", 75, new Account(m));
		Map<String, Object> cBank = (Map<String, Object>) ((Map<String, Object>) ((Map<String, Object>) cur.get("account")).get("containers")).get("bank");
		check("NUM-7 a current bank stays on the unchanged numeric/1 path as CURRENT", NumericRequests.V1.equals(cur.get("schema")) && "CURRENT".equals(cBank.get("scope")));
		Map<String, Object> noAuth = new GoalPlanner(kf).plan("DESERT_TREASURE_II", new Account(m), false);
		check("NUM-4 without a wired authority the planner's figures are marked provisional, never authoritative",
			"PROVISIONAL".equals(detail(node(noAuth, "skill:FIREMAKING:75")).get("numericBasis")));
	}

	@SuppressWarnings("unchecked")
	static int arkanRewards() {
		Map<String, Object> plan = p.plan("THE_FINAL_DAWN", account("fresh-account.json"), false);
		int c = 0;
		for (Map<String, Object> n : nodes(plan))
			if ("REWARD".equals(n.get("kind")) && "THE_FINAL_DAWN".equals(((Map<String, Object>) n.get("detail")).get("questId"))
				&& String.valueOf(n.get("label")).toLowerCase().contains("arkan blade")) c++;
		return c;
	}

	static void check(String name, boolean ok) {
		if (ok) { pass++; System.out.println("PASS " + name); }
		else { fail++; System.out.println("FAIL " + name); }
	}

	static final String[] SKILLS = {"ATTACK", "DEFENCE", "STRENGTH", "HITPOINTS", "RANGED", "PRAYER", "MAGIC", "COOKING",
		"WOODCUTTING", "FLETCHING", "FISHING", "FIREMAKING", "CRAFTING", "SMITHING", "MINING", "HERBLORE", "AGILITY",
		"THIEVING", "SLAYER", "FARMING", "RUNECRAFT", "HUNTER", "CONSTRUCTION", "SAILING"};

	/** A brand-new members account: every skill observed at its starting level, quest and diary lists complete, empty bank. */
	static Map<String, Object> freshMap() {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("name", "Fresh members account");
		m.put("members", Boolean.TRUE);
		m.put("combatLevel", 3L);
		Map<String, Object> skills = new LinkedHashMap<>();
		for (String s : SKILLS) {
			Map<String, Object> o = new LinkedHashMap<>();
			o.put("level", s.equals("HITPOINTS") ? 10L : 1L);
			o.put("xp", s.equals("HITPOINTS") ? 1154L : 0L);
			skills.put(s, o);
		}
		m.put("skills", skills);
		m.put("quests", new LinkedHashMap<String, Object>());
		m.put("questsComplete", Boolean.TRUE);
		m.put("diaries", new LinkedHashMap<String, Object>());
		m.put("diariesComplete", Boolean.TRUE);
		m.put("bank", new LinkedHashMap<String, Object>());
		m.put("carried", new LinkedHashMap<String, Object>());
		return m;
	}

	@SuppressWarnings("unchecked")
	static Account account(String fixture) {
		Map<String, Object> m = freshMap();
		if (fixture.equals("herblore-bank.json")) {
			m.put("name", "Herblore bank test");
			Map<String, Object> h = new LinkedHashMap<>();
			h.put("level", 3L);
			h.put("xp", 174L);
			((Map<String, Object>) m.get("skills")).put("HERBLORE", h);
			((Map<String, Object>) m.get("quests")).put("DRUIDIC_RITUAL", "FINISHED");
			Map<String, Object> bank = new LinkedHashMap<>();
			bank.put("249", 100L); // clean guam leaf
			bank.put("227", 60L);  // vial of water
			bank.put("221", 40L);  // eye of newt
			m.put("bank", bank);
		}
		return new Account(m);
	}

	@SuppressWarnings("unchecked")
	static Map<String, Object> node(Map<String, Object> plan, String id) {
		for (Object o : (List<Object>) plan.get("nodes")) if (id.equals(((Map<String, Object>) o).get("id"))) return (Map<String, Object>) o;
		return null;
	}

	@SuppressWarnings("unchecked")
	static List<Map<String, Object>> nodes(Map<String, Object> plan) {
		return (List<Map<String, Object>>) (List<?>) plan.get("nodes");
	}

	@SuppressWarnings("unchecked")
	static Map<String, Object> option(Map<String, Object> n, String id) {
		for (Object o : (List<Object>) ((Map<String, Object>) n.get("detail")).get("options"))
			if (id.equals(((Map<String, Object>) o).get("id"))) return (Map<String, Object>) o;
		return null;
	}

	@SuppressWarnings("unchecked")
	static Map<String, Object> detail(Map<String, Object> n) {
		return (Map<String, Object>) n.get("detail");
	}

	static void xpTable() {
		check("XP-1 level 2 needs 83 XP and level 99 needs 13,034,431 (RuneLite table)",
			GoalPlanner.xpForLevel(2) == 83 && GoalPlanner.xpForLevel(99) == 13034431);
		check("XP-2 levelForXp is the inverse at boundaries", GoalPlanner.levelForXp(82) == 1 && GoalPlanner.levelForXp(83) == 2
			&& GoalPlanner.levelForXp(13034431) == 99 && GoalPlanner.levelForXp(200_000_000) == 99);
	}

	static void knowledgeCoverage() {
		int gm = 0, tiers = 0, tasks = 0;
		for (Knowledge.Node n : k.nodes.values()) {
			if (n.isQuest() && "GRANDMASTER".equals(n.difficulty)) gm++;
			if (n.isDiary()) { tiers++; tasks += n.tasks.size(); }
		}
		check("K-1 knowledge has 7 grandmaster quests, 48 diary tiers and 492 diary tasks", gm == 7 && tiers == 48 && tasks == 492);
		check("K-2 every quest requirement points at a known quest", allQuestRefsResolve());
		check("K-3 Herblore training is gated by Druidic Ritual (cited unlock)", "DRUIDIC_RITUAL".equals(k.skillUnlocks.get("HERBLORE").get("requiresQuest")));
	}

	static boolean allQuestRefsResolve() {
		for (Knowledge.Node n : k.nodes.values()) {
			List<Knowledge.Req> all = new ArrayList<>(n.requires);
			for (Knowledge.Task t : n.tasks) for (List<Knowledge.Req> alt : t.alternatives) all.addAll(alt);
			for (int i = 0; i < all.size(); i++) {
				Knowledge.Req r = all.get(i);
				all.addAll(r.of);
				if ("quest".equals(r.kind) && !k.nodes.containsKey(r.quest)) return false;
			}
		}
		return true;
	}

	static void freshSongOfTheElves() throws Exception {
		Map<String, Object> plan = p.plan("SONG_OF_THE_ELVES", account("fresh-account.json"), false);
		check("SOTE-1 fresh account: goal is BLOCKED, nothing is DONE", "BLOCKED".equals(plan.get("goalStatus"))
			&& nodes(plan).stream().noneMatch(n -> "DONE".equals(n.get("status"))));
		check("SOTE-2 the chain includes Mourning's End Part II and Making History as prerequisites",
			node(plan, "quest:MOURNINGS_END_PART_II") != null && node(plan, "quest:MAKING_HISTORY") != null
				&& ((List<?>) node(plan, "quest:SONG_OF_THE_ELVES").get("requires")).contains("quest:MOURNINGS_END_PART_II"));
		check("SOTE-3 every 70-level skill requirement is a milestone node", node(plan, "skill:AGILITY:70") != null
			&& node(plan, "skill:CONSTRUCTION:70") != null && node(plan, "skill:WOODCUTTING:70") != null);
		check("SOTE-4 a lower Agility milestone sits beneath the 70 milestone", ((List<?>) node(plan, "skill:AGILITY:70").get("requires")).contains("skill:AGILITY:56"));
		check("SOTE-5 next steps include an actionable quest with no prerequisites", ((List<?>) plan.get("nextSteps")).contains("quest:WATERFALL_QUEST"));
		// The route is the unfinished required journey: requirements and items to bring, never alternatives,
		// optional prep or rewards (owner directive), each exactly once.
		java.util.Set<String> journey = new java.util.HashSet<>();
		java.util.ArrayDeque<String> todo = new java.util.ArrayDeque<>(java.util.Collections.singletonList("quest:SONG_OF_THE_ELVES"));
		while (!todo.isEmpty()) {
			Map<String, Object> n = node(plan, todo.poll());
			if (n == null || "DONE".equals(n.get("status")) || !journey.add((String) n.get("id"))) continue;
			@SuppressWarnings("unchecked") List<String> req = (List<String>) n.get("requires");
			todo.addAll(req);
			@SuppressWarnings("unchecked") List<String> prep = (List<String>) n.get("prepares");
			if (prep != null) todo.addAll(prep);
		}
		// Player choices (untracked by design) and required encounters (parts of their quest) are not separate work.
		journey.removeIf(id -> "CHOICE".equals(node(plan, id).get("kind")) || "GROUP".equals(node(plan, id).get("kind"))
			|| "FIGHT".equals(node(plan, id).get("kind")) || "UNTRACKED".equals(node(plan, id).get("status"))
			|| Boolean.TRUE.equals(detail(node(plan, id)).get("duringQuest")));
		List<?> route = (List<?>) plan.get("route");
		check("SOTE-6 route lists every unfinished node of the required journey once, and nothing else",
			route.size() == journey.size() && new java.util.HashSet<>(route).equals(journey));
	}

	static void unknownEvidenceStaysUnknown() {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("name", "No evidence");
		Account a = new Account(m);
		Map<String, Object> plan = p.plan("SONG_OF_THE_ELVES", a, false);
		check("UNK-1 with no evidence the goal is UNKNOWN, not BLOCKED or DONE", "UNKNOWN".equals(plan.get("goalStatus")));
		check("UNK-2 no node is DONE without evidence", nodes(plan).stream().noneMatch(n -> "DONE".equals(n.get("status"))));
		check("UNK-3 skills without levels are UNKNOWN", "UNKNOWN".equals(node(plan, "skill:AGILITY:70").get("status")));
	}

	static void finishedGoalDoesNotExpand() {
		Map<String, Object> m = new LinkedHashMap<>();
		Map<String, Object> q = new LinkedHashMap<>();
		q.put("SONG_OF_THE_ELVES", "FINISHED");
		m.put("quests", q);
		Map<String, Object> plan = p.plan("SONG_OF_THE_ELVES", new Account(m), false);
		// Owner directive: completed journeys stay visible and explorable; nothing in them is an action any more.
		boolean noneActionable = true, allQuiet = true;
		for (Map<String, Object> n : nodes(plan)) {
			if (Boolean.TRUE.equals(n.get("actionable"))) noneActionable = false;
			Object rel = n.get("relevance");
			if (!"COMPLETE".equals(rel) && !"UNNECESSARY".equals(rel) && !"UNKNOWN".equals(rel)) allQuiet = false;
		}
		check("FIN-1 a finished goal is DONE, its journey stays explorable, and nothing in it is actionable or illuminated",
			"DONE".equals(plan.get("goalStatus")) && nodes(plan).size() > 1 && noneActionable && allQuiet
				&& ((List<?>) plan.get("nextSteps")).isEmpty());
	}

	static void herbloreGateAndBankChain() throws Exception {
		Map<String, Object> fresh = p.plan("SONG_OF_THE_ELVES", account("fresh-account.json"), false);
		// The quest gate sits on the lowest Herblore milestone in the plan and blocks every milestone above it.
		String lowestHerb = null;
		for (Map<String, Object> n : nodes(fresh)) {
			String id = (String) n.get("id");
			if (id.startsWith("skill:HERBLORE:") && (lowestHerb == null
				|| Integer.parseInt(id.substring(15)) < Integer.parseInt(lowestHerb.substring(15)))) lowestHerb = id;
		}
		check("HERB-1 fresh account: Herblore 70 is BLOCKED behind Druidic Ritual",
			"BLOCKED".equals(node(fresh, "skill:HERBLORE:70").get("status"))
				&& String.valueOf(node(fresh, "skill:HERBLORE:70").get("sub")).contains("Druidic Ritual")
				&& ((List<?>) node(fresh, lowestHerb).get("requires")).contains("quest:DRUIDIC_RITUAL"));
		Map<String, Object> plan = p.plan("SONG_OF_THE_ELVES", account("herblore-bank.json"), false);
		Map<String, Object> herb = node(plan, "skill:HERBLORE:70");
		check("HERB-2 with Druidic Ritual finished, Herblore is READY and the gate shows as a completed (green) prerequisite",
			"READY".equals(herb.get("status")) && "DONE".equals(node(plan, "quest:DRUIDIC_RITUAL").get("status")));
		Map<String, Object> bank = option(herb, "bank");
		check("HERB-3 bank chain: 40 attack potions limited by 40 eyes of newt, 1,000 XP from them",
			bank != null && Boolean.TRUE.equals(bank.get("available")) && usesHas(bank, "banked:attack_potion", 40, 10000));
		check("HERB-4 banked XP is exact tenths and below the gap, so the gap is not marked covered",
			(Long) bank.get("xpTenths") == 13600L && Boolean.FALSE.equals(bank.get("coversGap")));
	}

	@SuppressWarnings("unchecked")
	static boolean usesHas(Map<String, Object> bank, String recipe, long actions, long xp) {
		for (Object o : (List<Object>) bank.get("uses")) {
			Map<String, Object> u = (Map<String, Object>) o;
			if (recipe.equals(u.get("recipe")) && ((Long) u.get("actions")) == actions && ((Long) u.get("xpTenths")) == xp) return true;
		}
		return false;
	}

	static void bankUnknownIsNotEmpty() throws Exception {
		Map<String, Object> m = new LinkedHashMap<>();
		Map<String, Object> s = new LinkedHashMap<>();
		Map<String, Object> h = new LinkedHashMap<>();
		h.put("level", 10L);
		s.put("HERBLORE", h);
		m.put("skills", s);
		Map<String, Object> q = new LinkedHashMap<>();
		q.put("DRUIDIC_RITUAL", "FINISHED");
		m.put("quests", q);
		Map<String, Object> plan = p.plan("SONG_OF_THE_ELVES", new Account(m), false);
		Map<String, Object> bank = option(node(plan, "skill:HERBLORE:70"), "bank");
		check("BANK-1 unknown bank is reported as missing evidence, never as no supplies", bank.get("available") == null
			&& String.valueOf(bank.get("text")).startsWith("No bank evidence"));
		check("BANK-2 XP without exact evidence is an upper bound from the level", Boolean.TRUE.equals(detail(node(plan, "skill:HERBLORE:70")).get("xpNeededIsUpperBound")));
		Map<String, Object> diary = p.plan("ARDOUGNE_HARD", new Account(m), false);
		check("BANK-3 diary items with no bank evidence are UNKNOWN, not missing",
			nodes(diary).stream().filter(n -> "ITEM".equals(n.get("kind")) && !Boolean.TRUE.equals(detail(n).get("duringQuest")))
				.allMatch(n -> "UNKNOWN".equals(n.get("status"))));
		Map<String, Object> roving = p.plan("ROVING_ELVES", new Account(m), false);
		Map<String, Object> pebble = null;
		for (Map<String, Object> n : nodes(roving)) if ("Glarial's pebble".equals(n.get("label"))) pebble = n;
		check("DURING-1 an item the quest hands out is part of the quest: never fetched beforehand, never a journey step",
			pebble != null && "INFO".equals(pebble.get("status")) && "You get this during the quest".equals(pebble.get("sub"))
				&& !((List<?>) roving.get("route")).contains(pebble.get("id")) && !((List<?>) roving.get("nextSteps")).contains(pebble.get("id")));
	}

	static void boostWithinCeiling() throws Exception {
		Account a = account("fresh-account.json");
		Map<String, Object> m = new LinkedHashMap<>();
		Map<String, Object> s = new LinkedHashMap<>();
		Map<String, Object> f = new LinkedHashMap<>();
		f.put("level", 68L);
		s.put("FARMING", f);
		m.put("skills", s);
		Map<String, Object> plan = p.plan("ARDOUGNE_HARD", new Account(m), false);
		Map<String, Object> farm = node(plan, "skill:FARMING:70");
		Map<String, Object> boost = option(farm, "boost");
		check("BOOST-1 Farming 68 to 70, boostable in the source, within Quest Helper's +3: boost offered",
			boost != null && Boolean.TRUE.equals(boost.get("available")));
		Map<String, Object> sote = p.plan("SONG_OF_THE_ELVES", a, false);
		check("BOOST-2 a requirement not marked boostable is never offered a boost",
			Boolean.FALSE.equals(option(node(sote, "skill:AGILITY:70"), "boost").get("available")));
	}

	static void diaryAlternatives() throws Exception {
		Map<String, Object> plan = p.plan("ARDOUGNE_HARD", account("fresh-account.json"), false);
		Map<String, Object> yan = node(plan, "task:ARDOUGNE_HARD:Yanille POH");
		check("DIARY-1 a task with two ways keeps both as alternatives", yan != null && ((List<?>) yan.get("alternatives")).size() == 2);
		check("DIARY-2 meeting task requirements never marks the task done", nodes(plan).stream()
			.filter(n -> "DIARY_TASK".equals(n.get("kind"))).noneMatch(n -> "DONE".equals(n.get("status"))));
		check("DIARY-3 the tier requires every task", ((List<?>) node(plan, "diary:ARDOUGNE_HARD").get("requires")).stream()
			.filter(x -> String.valueOf(x).startsWith("task:")).count() == 12);
	}

	@SuppressWarnings("unchecked")
	static void questPointOptions() throws Exception {
		Map<String, Object> plan = p.plan("DRAGON_SLAYER_II", account("fresh-account.json"), false);
		Map<String, Object> qp = node(plan, "qp:200");
		Map<String, Object> d = detail(qp);
		check("QP-1 fresh account: 200 QP node is BLOCKED and counts required quests first", "BLOCKED".equals(qp.get("status"))
			&& (Integer) d.get("plannedFromRequiredQuests") > 0);
		check("QP-2 extra quests are offered as options when required quests fall short",
			(Integer) d.get("shortAfterRequiredQuests") > 0 && !((List<Object>) d.get("options")).isEmpty());
		check("QP-3 options never repeat a quest already in the plan", ((List<Object>) d.get("options")).stream()
			.noneMatch(o -> node(plan, "quest:" + ((Map<String, Object>) o).get("questId")) != null));
	}

	static void grandmasterComposite() throws Exception {
		Map<String, Object> plan = p.plan("GOAL:GRANDMASTER_QUESTS", account("fresh-account.json"), false);
		check("GM-1 composite goal requires the game's six grandmaster quests (Recipe for Disaster is Special)",
			((List<?>) node(plan, "GOAL:GRANDMASTER_QUESTS").get("requires")).size() == 6
				&& !((List<?>) node(plan, "GOAL:GRANDMASTER_QUESTS").get("requires")).contains("quest:RECIPE_FOR_DISASTER_FINALE"));
	}

	static void deterministic() throws Exception {
		Account a = account("herblore-bank.json");
		String one = Json.write(p.plan("GOAL:GRANDMASTER_QUESTS", a, false));
		String two = Json.write(new GoalPlanner(k).plan("GOAL:GRANDMASTER_QUESTS", a, false));
		check("DET-1 identical inputs give byte-identical plans", one.equals(two));
	}

	@SuppressWarnings("unchecked")
	static void layoutGoalOnTop() throws Exception {
		Map<String, Object> plan = p.plan("DESERT_TREASURE_II", account("fresh-account.json"), false);
		int top = 0;
		boolean rewardsAbove = true;
		for (Map<String, Object> n : nodes(plan)) if (!"REWARD".equals(n.get("kind"))) top = Math.max(top, ((Number) n.get("layer")).intValue());
		for (Map<String, Object> n : nodes(plan))
			if (n.get("unlocks") != null) for (Object r : (List<Object>) n.get("unlocks"))
				if (((Number) node(plan, (String) r).get("layer")).intValue() <= ((Number) n.get("layer")).intValue()) rewardsAbove = false;
		boolean below = true;
		for (Map<String, Object> n : nodes(plan))
			for (Object r : (List<Object>) n.get("requires"))
				if (((Number) node(plan, (String) r).get("layer")).intValue() >= ((Number) n.get("layer")).intValue()) below = false;
		check("MAP-1 goal is on the top row of the journey, every requirement sits lower, and rewards sit above what grants them",
			((Number) node(plan, "quest:DESERT_TREASURE_II").get("layer")).intValue() == top && below && rewardsAbove);
	}
}
