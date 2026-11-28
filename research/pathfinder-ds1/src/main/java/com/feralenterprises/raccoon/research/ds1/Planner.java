package com.feralenterprises.raccoon.research.ds1;

import com.feralenterprises.raccoon.research.ds1.Catalog.Grant;
import com.feralenterprises.raccoon.research.ds1.Catalog.Lamp;
import com.feralenterprises.raccoon.research.ds1.Catalog.QuestDef;
import com.feralenterprises.raccoon.research.ds1.Step.Confidence;
import com.feralenterprises.raccoon.research.ds1.Step.Kind;
import com.feralenterprises.raccoon.research.ds1.Step.Phase;
import com.feralenterprises.raccoon.research.ds1.Step.Requirement;
import com.feralenterprises.raccoon.research.ds1.Step.Status;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Dragon Slayer I journey planner. Pure function of (catalog, account snapshot): no I/O, no clock, no randomness.
 * It never invents account state: unknown inputs produce OBSERVE / UNKNOWN steps, and recommended levels never block.
 */
public final class Planner {
	private final Catalog c;

	public Planner(Catalog catalog) { this.c = catalog; }

	public Plan plan(Account a) { return new Run(c, a).plan(); }

	static final int COMBAT_RECOMMENDED = 45;
	static final int PRAYER_RECOMMENDED = 37;
	static final int LAW = 563, AIR = 556, STEEL_BAR = 2353, IRON_ORE = 440, COAL = 453;

	private static final Map<String, String> TRAINING = Map.of(
		"Smithing", "Smelt bars at a furnace and smith them on an anvil. Smelting and smithing the six steel bars for the nails also gives Smithing XP.",
		"Mining", "Mine copper or tin, then iron at 15 Mining and coal at 30.",
		"Crafting", "Spin wool on a spinning wheel or make pottery from soft clay.",
		"Magic", "Cast combat spells such as Wind Strike on low-level monsters.",
		"Prayer", "Bury bones.",
		"Thieving", "Pickpocket men and women, then steal from stalls.");

	static final class SkillNeed {
		final String skill; final int level; final boolean boostable; final String why;
		SkillNeed(String skill, int level, boolean boostable, String why) { this.skill = skill; this.level = level; this.boostable = boostable; this.why = why; }
	}

	/** One acquisition option evaluated for this account. */
	static final class Opt {
		final String id, label, method; final int index;
		boolean eligible = true, conditional = false, risky = false, unverifiedInput = false;
		final List<String> blockers = new ArrayList<>(), conditions = new ArrayList<>(), notes = new ArrayList<>();
		final List<SkillNeed> skills = new ArrayList<>();
		final List<String> routeQuests = new ArrayList<>();
		Long cost = 0L;
		boolean market;
		Opt(String id, String label, String method, int index) { this.id = id; this.label = label; this.method = method; this.index = index; }
	}

	private static final class Run {
		final Catalog c; final Account a; final Account.Kind kind; final Boolean members;
		final int goalQp;
		final List<Step> steps = new ArrayList<>();
		final List<String> unknowns = new ArrayList<>();
		final Map<String, Object> summary = new LinkedHashMap<>();
		final List<QuestDef> planned = new ArrayList<>();
		final Set<String> plannedNames = new LinkedHashSet<>();
		final Map<String, Long> projectedXp = new LinkedHashMap<>();
		final Map<String, Opt> chosen = new LinkedHashMap<>();
		final Map<String, List<Opt>> evaluated = new LinkedHashMap<>();
		final Map<String, SkillNeed> routeSkills = new LinkedHashMap<>();
		Integer qpHave; boolean qpStale, qpDerived;
		boolean ds1Started;

		Run(Catalog c, Account a) {
			this.c = c; this.a = a; this.kind = a.kind(); this.members = a.membersKnown();
			this.goalQp = c.goalQuestPoints();
		}

		Plan plan() {
			Evidence<String> ds1 = a.quest(Catalog.GOAL_QUEST);
			if (ds1.hasValue() && "COMPLETE".equals(ds1.value())) return complete(ds1);
			ds1Started = ds1.hasValue() && "IN_PROGRESS".equals(ds1.value());
			if (!a.accountType.hasValue())
				unknowns.add("Account type was not observed. Only options that work for both main and Ironman accounts are used; Grand Exchange options are shown as alternatives.");
			if (members == null)
				unknowns.add("Membership was not observed (or is stale). Free-to-play options are used; members options are shown as alternatives.");
			if (a.accountType.hasValue() && !"MAIN".equals(a.accountType.value()) && !"IRONMAN".equals(a.accountType.value()))
				unknowns.add(a.accountType.value() + " is planned with Ironman restrictions. Group storage and death rules are not modelled.");

			resolveQuestPoints();
			chooseRoutes(false);
			selectQuests();
			project();
			chooseRoutes(true);

			questPointSteps();
			skillSteps();
			Step funding = fundingStep();
			supplySteps(funding);
			preparationSteps();
			dragonSlayerSteps(funding);
			return finish();
		}

		// ---------------------------------------------------------------- completion

		Plan complete(Evidence<String> ds1) {
			Step s = Step.builder("ds1:complete", Phase.DRAGON_SLAYER, Kind.QUEST_STAGE)
				.status(Status.DONE).confidence(ds1.isStale() ? Confidence.STALE : Confidence.VERIFIED)
				.title("Dragon Slayer I is complete")
				.why("Completion was observed in the quest list" + (ds1.isStale() ? " (an older snapshot; completion cannot be undone)." : "."))
				.source(Json.str(c.goal, "source")).build();
			summary.put("unlocked", Json.strings(Json.map(c.goal, "rewards"), "unlocks"));
			summary.put("requiredFor", Json.strings(Json.map(c.goal, "rewards"), "requiredFor"));
			List<Step> one = List.of(s);
			return new Plan(a.label(), c.version, Plan.Status.COMPLETE, "Dragon Slayer I is complete. No further steps for this goal.",
				one, summary, unknowns, limitations());
		}

		// ---------------------------------------------------------------- quest points

		void resolveQuestPoints() {
			Evidence<Integer> qp = a.questPoints;
			if (qp.hasValue()) { qpHave = qp.value(); qpStale = qp.isStale(); return; }
			if (a.questCoverage == Account.Coverage.COMPLETE) {
				int sum = 0;
				for (QuestDef d : c.quests()) if ("COMPLETE".equals(a.questStates.get(d.name))) sum += d.qp;
				if (sum >= goalQp) { qpHave = sum; qpDerived = true; return; }
				unknowns.add("Quest points were not observed. The quest list shows at least " + sum
					+ " from catalogued quests, but members quests outside the catalog could add more.");
				return;
			}
			unknowns.add("Quest points were not observed. Open the quest list so Pathfinder can count them.");
		}

		boolean stageDone(String id) { return id != null && Boolean.TRUE.equals(a.ds1StageDone(id)); }

		boolean qpGateMet() { return ds1Started || (qpHave != null && qpHave >= goalQp); }

		boolean questComplete(String name) {
			Evidence<String> e = a.quest(name);
			return e.hasValue() && "COMPLETE".equals(e.value());
		}

		boolean questDoneOrPlanned(String name) { return questComplete(name) || plannedNames.contains(name); }

		void selectQuests() {
			int projected = qpHave == null ? 0 : qpHave;
			for (Opt o : chosen.values())
				for (String rq : o.routeQuests) {
					QuestDef d = c.quest(rq);
					if (d == null || questComplete(rq) || plannedNames.contains(rq)) continue;
					if (d.members && !Boolean.TRUE.equals(members)) continue;
					planned.add(d); plannedNames.add(rq); projected += d.qp;
				}
			if (qpGateMet()) return;
			List<QuestDef> pool = new ArrayList<>();
			for (QuestDef d : c.quests()) {
				if (questComplete(d.name) || d.tutorial) continue;
				if (d.members && !Boolean.TRUE.equals(members)) continue;
				if (d.partnerRequired && a.avoid.contains("PARTNER_QUESTS")) continue;
				pool.add(d);
			}
			while (projected < goalQp) {
				QuestDef best = null; double bestScore = -1e9;
				for (QuestDef d : pool) {
					if (plannedNames.contains(d.name) || d.requiredQp > projected) continue;
					double s = score(d);
					if (s > bestScore) { bestScore = s; best = d; }
				}
				if (best == null) break;
				planned.add(best);
				plannedNames.add(best.name);
				projected += best.qp;
			}
			summary.put("questPointsAfterPlan", qpHave == null ? null : (long) projected);
		}

		double score(QuestDef d) {
			double effort = "Very Short".equals(d.length) ? 1.0 : "Short".equals(d.length) ? 1.5 : "Medium".equals(d.length) ? 2.5 : 2.0;
			double s = d.qp / effort;
			Integer combat = a.combatLevel();
			for (Grant g : d.xp) {
				long gap = gap(g.skill);
				if (gap > 0) s += 3.0 * Math.min(1.0, (double) g.xp / gap);
				if ((combat == null || combat < COMBAT_RECOMMENDED) && List.of("Attack", "Strength", "Defence", "Hitpoints").contains(g.skill))
					s += Math.min(1.5, g.xp / 10000.0);
				Integer pr = a.level("Prayer");
				if ("Prayer".equals(g.skill) && (pr == null || pr < PRAYER_RECOMMENDED)) s += Math.min(1.0, g.xp / 5000.0);
			}
			if (combat == null || combat < COMBAT_RECOMMENDED)
				for (Lamp l : d.lamps) if ("COMBAT".equals(l.scope)) s += Math.min(1.5, 0.3 * l.count * l.xp / 1000.0);
			Evidence<Long> coins = a.coins;
			boolean pressure = kind == Account.Kind.IRONMAN || (coins.count() != null && coins.count() < 12_000);
			if (pressure) s += Math.min(2.0, d.coins / 1500.0);
			if (a.quest(d.name).hasValue() && "IN_PROGRESS".equals(a.quest(d.name).value())) s += 2.0;
			if (d.partnerRequired) s -= 100.0;
			if (combat != null && d.mustDefeatLevel > 0 && d.mustDefeatLevel > combat * 1.5 + 5) s -= d.safespot ? 1.0 : 2.0;
			return s - d.order * 1e-6;
		}

		void project() {
			for (String sk : Account.SKILLS) {
				Evidence<Long> e = a.xp(sk);
				if (!e.hasValue()) continue;
				long v = e.value();
				for (QuestDef d : planned) v += d.xpFor(sk);
				projectedXp.put(sk, v);
			}
		}

		long gap(String skill) {
			SkillNeed n = routeSkills.get(skill);
			if (n == null) return 0;
			Long cur = projectedXp.containsKey(skill) ? projectedXp.get(skill) : a.xp(skill).hasValue() ? a.xp(skill).value() : null;
			if (cur == null) return 0;
			return Math.max(0, Xp.forLevel(n.level) - cur);
		}

		Integer projectedLevel(String skill) {
			Long v = projectedXp.get(skill);
			return v == null ? null : Xp.levelFor(v);
		}

		Integer projectedCombat() {
			Integer at = projectedLevel("Attack"), st = projectedLevel("Strength"), de = projectedLevel("Defence"), hp = projectedLevel("Hitpoints"),
				ra = projectedLevel("Ranged"), pr = projectedLevel("Prayer"), mg = projectedLevel("Magic");
			if (at == null || st == null || de == null || hp == null || ra == null || pr == null || mg == null) return null;
			return Xp.combatLevel(at, st, de, hp, ra, pr, mg);
		}

		// ---------------------------------------------------------------- routes

		Opt evaluate(Map<String, Object> o, int index, long qty, boolean useProjection, String forWhat) {
			Opt e = new Opt(Json.str(o, "id"), Json.str(o, "label"), Json.str(o, "method"), index);
			List<String> acc = Json.strings(o, "accounts");
			e.market = "MARKET".equals(e.method);
			if (kind == Account.Kind.MAIN && !acc.contains("MAIN")) { e.eligible = false; e.blockers.add("Not available to main accounts."); }
			if (kind == Account.Kind.IRONMAN && !acc.contains("IRONMAN")) {
				e.eligible = false;
				e.blockers.add(e.market ? "Ironmen cannot use the Grand Exchange." : "Not available to Ironmen.");
			}
			if (kind == Account.Kind.UNKNOWN && !(acc.contains("MAIN") && acc.contains("IRONMAN"))) {
				e.conditional = true;
				e.conditions.add("only if this is not an Ironman account (account type not observed)");
			}
			if (Json.bool(o, "membersOnly")) {
				if (Boolean.FALSE.equals(members)) { e.eligible = false; e.blockers.add("Members only."); }
				else if (members == null) { e.conditional = true; e.conditions.add("needs membership (not observed)"); }
			}
			if (Json.bool(o, "wilderness") && !a.avoid.contains("ALLOW_WILDERNESS")) {
				e.risky = true;
				e.notes.add("Wilderness: other players can attack you there.");
			}
			for (Map<String, Object> s : Json.maps(o, "skills"))
				e.skills.add(new SkillNeed(Json.str(s, "skill"), (int) Json.num(s, "level", 1), Json.bool(s, "boostable"), forWhat));
			if ("opt:nails-smith".equals(e.id)) {
				Long bars = a.item(STEEL_BAR).count();
				if (bars == null || bars < 6) {
					Long ore = a.item(IRON_ORE).count(), coal = a.item(COAL).count();
					boolean oresOwned = ore != null && coal != null && ore >= 6 && coal >= 12;
					for (Map<String, Object> s : Json.maps(o, "inputSkills")) {
						if (oresOwned && "Mining".equals(Json.str(s, "skill"))) continue;
						e.skills.add(new SkillNeed(Json.str(s, "skill"), (int) Json.num(s, "level", 1), Json.bool(s, "boostable"),
							"the steel bars for the nails" + (Json.str(s, "for") == null ? "" : " (" + Json.str(s, "for") + ")")));
					}
					e.notes.add(Json.str(o, "inputHow"));
				}
			}
			if (e.market) {
				int mid = (int) Json.num(o, "marketItemId", -1);
				Evidence<Long> p = a.price(mid);
				e.cost = p.hasValue() ? p.value() * qty : null;
				if (p.isStale()) e.notes.add("Price is from an older snapshot.");
			} else {
				e.cost = Json.num(o, "coinCost", 0);
				Map<String, Object> extra = Json.map(o, "extraCoinCostUnlessQuest");
				if (!extra.isEmpty() && !(useProjection ? questDoneOrPlanned(Json.str(extra, "quest")) : questComplete(Json.str(extra, "quest"))))
					e.cost += Json.num(extra, "coins", 0);
			}
			return e;
		}

		long skillGapXp(Opt e, boolean useProjection) {
			long total = 0;
			for (SkillNeed n : e.skills) {
				Long cur = useProjection && projectedXp.containsKey(n.skill) ? projectedXp.get(n.skill)
					: a.xp(n.skill).hasValue() ? a.xp(n.skill).value() : null;
				if (cur == null) return -1;
				total += Math.max(0, Xp.forLevel(n.level) - cur);
			}
			return total;
		}

		Opt pick(String key, List<Opt> opts, boolean useProjection) {
			String pref = a.choices.get(key);
			if (pref != null)
				for (Opt e : opts) if (e.id.equals(pref) && (e.eligible)) { e.notes.add("Chosen in your preferences."); return e; }
			Comparator<Opt> rank = Comparator
				.comparingInt((Opt e) -> e.risky ? 1 : 0)
				.thenComparingInt(e -> e.unverifiedInput ? 1 : 0)
				.thenComparingInt(e -> skillGapXp(e, useProjection) < 0 ? 1 : 0)
				.thenComparingInt(e -> skillGapXp(e, useProjection) > 0 ? 1 : 0)
				.thenComparingInt(e -> e.cost == null ? 1 : 0)
				.thenComparingLong(e -> e.cost == null ? 0 : e.cost)
				.thenComparingLong(e -> Math.max(0, skillGapXp(e, useProjection)))
				.thenComparingInt(e -> e.index);
			Opt best = null;
			for (Opt e : opts) if (e.eligible && !e.conditional && (best == null || rank.compare(e, best) < 0)) best = e;
			if (best == null) for (Opt e : opts) if (e.eligible && (best == null || rank.compare(e, best) < 0)) best = e;
			return best;
		}

		void chooseRoutes(boolean useProjection) {
			chosen.clear();
			routeSkills.clear();
			evaluated.clear();
			for (Map<String, Object> item : c.items) {
				String key = Json.str(item, "id");
				long qty = Json.num(item, "quantity", 1);
				Long owned = a.item((int) Json.num(item, "itemId", -1)).count();
				long need = owned == null ? qty : Math.max(0, qty - owned);
				List<Opt> opts = new ArrayList<>();
				int i = 0;
				for (Map<String, Object> o : Json.maps(item, "options")) opts.add(evaluate(o, i++, need == 0 ? qty : need, useProjection, "the " + Json.str(item, "name").toLowerCase(Locale.ROOT)));
				evaluated.put(key, opts);
				if (owned != null && owned >= qty) continue;
				if (stageDone(Json.str(item, "usedFor"))) continue;
				Opt p = pick(key, opts, useProjection);
				if (p != null) chosen.put(key, p);
			}
			for (Map<String, Object> ch : c.choices) {
				String key = Json.str(ch, "id");
				List<Opt> opts = new ArrayList<>();
				int i = 0;
				for (Map<String, Object> o : Json.maps(ch, "options")) {
					Opt e = evaluate(o, i++, 1, useProjection, "Telekinetic Grab of Lozar's piece");
					if ("opt:lozar-telegrab".equals(e.id)) telegrabInputs(e, useProjection);
					opts.add(e);
				}
				evaluated.put(key, opts);
				if (stageDone(Json.str(ch, "stage"))) continue;
				Opt p = pickLozar(key, opts, useProjection);
				if (p != null) chosen.put(key, p);
			}
			for (Opt o : chosen.values())
				for (SkillNeed n : o.skills) {
					SkillNeed prev = routeSkills.get(n.skill);
					if (prev == null || prev.level < n.level) routeSkills.put(n.skill, n);
				}
		}

		void telegrabInputs(Opt e, boolean useProjection) {
			Long law = a.item(LAW).count();
			if (law == null || law < 1) {
				if (kind == Account.Kind.MAIN) e.notes.add("Law rune: buy one on the Grand Exchange.");
				else if (Boolean.TRUE.equals(members) && !questComplete("Monk's Friend")) { e.notes.add("Law rune: Monk's Friend gives 8."); e.routeQuests.add("Monk's Friend"); }
				else {
					e.unverifiedInput = true;
					e.notes.add(law == null ? "Law rune: not observed in your bank. For free-to-play Ironmen the Wiki names no specific source beyond monster drops."
						: "Law rune: none in your bank, and the Wiki names no specific free-to-play Ironman source beyond monster drops.");
				}
			}
			Long air = a.item(AIR).count();
			if (air == null || air < 1) {
				if (kind == Account.Kind.MAIN) e.notes.add("Air rune: buy on the Grand Exchange or from a magic shop.");
				else if (!questComplete("Mudfoot's Big Adventure")) { e.notes.add("Air rune: Mudfoot's Big Adventure gives 80 (mage outlaw drop)."); e.routeQuests.add("Mudfoot's Big Adventure"); }
				else e.notes.add("Air rune: not observed in your bank.");
			}
			e.notes.add("Kill Wormbrain with a Ranged or Magic attack first. Mudfoot's Big Adventure gives a shortbow with arrows and a staff with runes.");
		}

		Opt pickLozar(String key, List<Opt> opts, boolean useProjection) {
			Opt pay = null, grab = null;
			for (Opt o : opts) { if ("opt:lozar-pay".equals(o.id)) pay = o; if ("opt:lozar-telegrab".equals(o.id)) grab = o; }
			String pref = a.choices.get(key);
			if (pref != null) for (Opt o : opts) if (o.id.equals(pref) && o.eligible) { o.notes.add("Chosen in your preferences."); return o; }
			if (grab != null && skillGapXp(grab, false) == 0 && !grab.unverifiedInput) return grab;
			Long coins = a.coins.count();
			if (pay != null && coins != null && coins >= baseCosts() + 10_000) return pay;
			if (kind == Account.Kind.MAIN) return pay;
			if (grab != null && !grab.unverifiedInput) return grab;
			return pay;
		}

		long baseCosts() {
			long t = 0;
			for (Map<String, Object> cc : c.coinCosts) t += Json.num(cc, "coins", 0);
			return t;
		}

		// ---------------------------------------------------------------- steps: quest points

		void questPointSteps() {
			Map<String, Object> qps = new LinkedHashMap<>();
			qps.put("required", (long) goalQp);
			qps.put("observed", qpHave == null ? null : (long) (int) qpHave);
			qps.put("evidence", qpHave == null ? "UNKNOWN" : qpDerived ? "DERIVED_LOWER_BOUND" : qpStale ? "STALE" : "VERIFIED");
			summary.put("questPoints", qps);
			if (ds1Started) {
				steps.add(Step.builder("qp:gate", Phase.QUEST_POINTS, Kind.QUEST).status(Status.DONE)
					.title("32 quest points").why("Dragon Slayer I is already started, so the quest-point gate was passed.")
					.source(Json.str(c.goal, "source")).build());
				return;
			}
			if (qpHave == null) {
				steps.add(Step.builder("observe:quest-points", Phase.QUEST_POINTS, Kind.OBSERVE).status(Status.UNKNOWN)
					.confidence(Confidence.UNKNOWN).title("Check your quest points")
					.why("Dragon Slayer I needs 32 quest points to start. Yours were not observed, so the shortfall is unknown.")
					.how("Open the Quest List tab; the total is shown at the top.")
					.effect("observe", "questPoints").build());
			}
			if (qpGateMet()) {
				steps.add(Step.builder("qp:gate", Phase.QUEST_POINTS, Kind.QUEST).status(Status.DONE)
					.confidence(qpStale ? Confidence.STALE : Confidence.VERIFIED).title("32 quest points")
					.why("You have " + qpHave + " quest points" + (qpDerived ? " (counted from your quest list)" : "") + (qpStale ? " (older snapshot)" : "")
						+ ". Dragon Slayer I needs 32.")
					.source(Json.str(c.goal, "source")).build());
				return;
			}
			int running = qpHave == null ? 0 : qpHave;
			List<String> ids = new ArrayList<>();
			Map<String, Long> xpSoFar = new LinkedHashMap<>();
			for (String sk : Account.SKILLS) if (a.xp(sk).hasValue()) xpSoFar.put(sk, a.xp(sk).value());
			for (QuestDef d : planned) {
				Evidence<String> st = a.quest(d.name);
				Step.Builder b = Step.builder(d.id, Phase.QUEST_POINTS, Kind.QUEST).req(Requirement.ROUTE).title(d.name)
					.source(d.source);
				StringBuilder why = new StringBuilder(d.qp + (d.qp == 1 ? " quest point" : " quest points") + " toward the 32 needed.");
				for (Grant g : d.xp) why.append(" ").append(String.format(Locale.ROOT, "%,d", g.xp)).append(' ').append(g.skill).append(" XP").append(relevance(g.skill)).append('.');
				for (Lamp l : d.lamps) why.append(" ").append(l.count).append(l.count == 1 ? " lamp" : " lamps").append(" of ")
					.append(String.format(Locale.ROOT, "%,d", l.xp)).append(" XP (").append("COMBAT".equals(l.scope) ? "any combat skill, including Prayer" : "any skill").append(").");
				if (d.coins > 0) why.append(" ").append(String.format(Locale.ROOT, "%,d", d.coins)).append(" coins.");
				for (String u : d.unlocks) why.append(" Unlocks: ").append(u).append('.');
				if ("Mudfoot's Big Adventure".equals(d.name)) why.append(" Its Ranged and Magic gear also covers the Wormbrain option.");
				if ("Monk's Friend".equals(d.name)) why.append(" Its 8 law runes cover Telekinetic Grab for Lozar's piece.");
				for (Opt o : chosen.values()) if (o.routeQuests.contains(d.name)) why.append(" Included because your chosen route for Lozar's piece uses its reward.");
				b.why(why.toString());
				for (String n : d.notes) b.how(n);
				b.how("Follow the Wiki quest guide linked in sources.");
				if (d.partnerRequired) b.missing("A second player who joins the opposite gang (not observable by Pathfinder).");
				Integer combat = a.combatLevel();
				if (d.recommendedCombat > 0 && (combat == null || combat < d.recommendedCombat))
					b.how("Recommended combat level " + d.recommendedCombat + (combat == null ? " (yours was not observed)" : " (yours is " + combat + ")") + "; not required.");
				List<String> ironGaps = new ArrayList<>();
				boolean ironUnknown = false;
				if (kind != Account.Kind.MAIN)
					for (Map<String, Object> g : d.ironmanSkills) {
						String sk = Json.str(g, "skill");
						int lvl = (int) Json.num(g, "level", 1);
						Long xpNow = xpSoFar.get(sk);
						if (xpNow == null) { ironUnknown = true; continue; }
						if (xpNow < Xp.forLevel(lvl))
							ironGaps.add(lvl + " " + sk + " for " + Json.str(g, "for") + " (level " + Xp.levelFor(xpNow) + " by this point)");
					}
				if (kind == Account.Kind.UNKNOWN && !ironGaps.isEmpty()) {
					b.how("If this is an Ironman account you also need " + String.join(", ", ironGaps) + "; main accounts can buy the items.");
					ironGaps.clear();
				}
				for (String alt : d.ironmanAlternatives) if (!ironGaps.isEmpty() || ironUnknown) b.how(alt);
				if (st.isUnknown()) {
					b.status(Status.UNKNOWN).confidence(Confidence.UNKNOWN).how("Its completion was not observed. If it is already done, skip it.");
				} else if (!ironGaps.isEmpty()) {
					b.status(Status.BLOCKED);
					for (String gTxt : ironGaps) b.missing(gTxt);
					b.how("As an Ironman you make these items yourself. Train the skill, then come back; other quests on this list can be done meanwhile.");
				} else if (d.requiredQp > (qpHave == null ? 0 : qpHave)) {
					b.status(Status.BLOCKED).missing(d.requiredQp + " quest points to start (reached by the earlier quests in this list).");
					for (String id : ids) b.dependsOn(id);
				} else if (d.partnerRequired) {
					b.status(Status.READY);
				} else {
					b.status(Status.READY);
					if (st.isStale()) b.confidence(Confidence.STALE);
				}
				Map<String, Object> xp = new LinkedHashMap<>();
				for (Grant g : d.xp) xp.put(g.skill, g.xp);
				b.effect("completeQuest", d.name).effect("questPoints", (long) d.qp).effect("xp", xp)
					.effect("coins", d.coins - d.cost).effect("lamps", lampsJson(d));
				if (!d.itemGrants.isEmpty()) b.effect("addItems", new LinkedHashMap<String, Object>(d.itemGrants));
				steps.add(b.build());
				ids.add(d.id);
				running += d.qp;
				for (Grant g : d.xp) if (xpSoFar.containsKey(g.skill)) xpSoFar.put(g.skill, xpSoFar.get(g.skill) + g.xp);
			}
			Step.Builder gate = Step.builder("qp:gate", Phase.QUEST_POINTS, Kind.QUEST).title("Reach 32 quest points")
				.source("https://oldschool.runescape.wiki/w/Quests/List");
			for (String id : ids) gate.dependsOn(id);
			if (qpHave == null) {
				gate.status(Status.UNKNOWN).confidence(Confidence.UNKNOWN)
					.why("Dragon Slayer I needs 32 quest points to enter the Champions' Guild. Your current total is unknown.")
					.how("Check your quest points first; the quests below are options, not an order.");
			} else if (running >= goalQp) {
				gate.status(Status.PLANNED).confidence(Confidence.PROJECTED)
					.why("You have " + qpHave + "; the quests above add " + (running - qpHave) + ", reaching " + running + " of 32.");
			} else {
				gate.status(Status.BLOCKED)
					.why("You have " + qpHave + " quest points and need 32.")
					.missing((goalQp - running) + " more quest points than the available catalogued quests provide"
						+ (Boolean.TRUE.equals(members) ? "" : "; membership opens more quests") + ".");
			}
			for (QuestDef d : c.quests()) {
				if (plannedNames.contains(d.name) || questComplete(d.name) || d.tutorial) continue;
				boolean avail = !d.members || Boolean.TRUE.equals(members);
				String because = d.members && !Boolean.TRUE.equals(members) ? "members quest" : d.partnerRequired ? "needs a second player" : null;
				gate.alt(d.id, d.name + " (" + d.qp + " QP)", avail && !d.partnerRequired, because);
			}
			Evidence<String> ltr = a.quest("Learning the Ropes");
			if (ltr.isUnknown()) unknowns.add("Learning the Ropes (Tutorial Island, 1 QP) completion was not observed; accounts made before 22 October 2025 may not have it.");
			steps.add(gate.build());
		}

		String relevance(String skill) {
			SkillNeed n = routeSkills.get(skill);
			if (n != null) return " (toward " + n.level + " " + skill + " for " + n.why + ")";
			if (List.of("Attack", "Strength", "Defence", "Hitpoints").contains(skill)) return " (toward the recommended combat level)";
			if ("Prayer".equals(skill)) return " (toward 37 Prayer for Protect from Magic)";
			return "";
		}

		List<Object> lampsJson(QuestDef d) {
			List<Object> out = new ArrayList<>();
			for (Lamp l : d.lamps) {
				Map<String, Object> m = new LinkedHashMap<>();
				m.put("xp", l.xp); m.put("count", (long) l.count); m.put("scope", l.scope);
				out.add(m);
			}
			return out;
		}

		// ---------------------------------------------------------------- steps: skills

		void skillSteps() {
			for (SkillNeed n : routeSkills.values()) {
				String id = "skill:" + n.skill.toLowerCase(Locale.ROOT) + ":" + n.level;
				Step.Builder b = Step.builder(id, Phase.SKILLS, Kind.TRAIN).req(Requirement.ROUTE)
					.title(n.level + " " + n.skill + (n.boostable ? " (boostable)" : ""))
					.source("https://oldschool.runescape.wiki/w/" + n.skill);
				String why = "Needed for the route you are on: " + n.why + ". Not a Dragon Slayer I requirement by itself.";
				b.why(why);
				Evidence<Long> cur = a.xp(n.skill);
				long target = Xp.forLevel(n.level);
				if (!cur.hasValue()) {
					b.status(Status.UNKNOWN).confidence(Confidence.UNKNOWN).how("Check your " + n.skill + " level in the Skills tab.")
						.effect("observe", "skill:" + n.skill);
				} else if (cur.value() >= target) {
					b.status(Status.DONE).confidence(cur.isStale() ? Confidence.STALE : Confidence.VERIFIED);
				} else {
					long proj = projectedXp.getOrDefault(n.skill, cur.value());
					List<String> contributors = new ArrayList<>();
					for (QuestDef d : planned) if (d.xpFor(n.skill) > 0) { contributors.add(d.name); b.dependsOn(d.id); }
					if (proj >= target) {
						b.status(Status.PLANNED).confidence(Confidence.PROJECTED)
							.why(why + " Quest XP from " + String.join(", ", contributors) + " takes you there, so no separate training is needed.");
					} else {
						long remaining = target - proj;
						b.status(Status.READY).missing(String.format(Locale.ROOT, "%,d %s XP after the planned quest rewards (level %d now)",
							remaining, n.skill, Xp.levelFor(cur.value())));
						if (!contributors.isEmpty()) b.how("Do " + String.join(", ", contributors) + " first; their XP reduces the training.");
						for (QuestDef d : planned)
							if (kind != Account.Kind.MAIN && d.xpFor(n.skill) > 0)
								for (Map<String, Object> g : d.ironmanSkills)
									if (n.skill.equals(Json.str(g, "skill")) && cur.value() < Xp.forLevel((int) Json.num(g, "level", 1)))
										b.how("Train to " + Json.num(g, "level", 1) + " " + n.skill + " first so you can do " + d.name + " (" + Json.str(g, "for")
											+ "); its " + String.format(Locale.ROOT, "%,d", d.xpFor(n.skill)) + " XP then covers much of the rest.");
						long lampXp = 0;
						for (QuestDef d : planned) for (Lamp l : d.lamps)
							if ("ANY".equals(l.scope) || ("COMBAT".equals(l.scope) && c.combatSkills.contains(n.skill))) lampXp += l.xp * l.count;
						if (lampXp > 0) b.how(String.format(Locale.ROOT, "Optional: lamps from your planned quests can add up to %,d XP here, if you choose to use them on %s.", lampXp, n.skill));
						if (n.boostable) b.how("The level is boostable, so a boost can cover the last level or two.");
						String hint = TRAINING.get(n.skill);
						b.how(hint == null ? "Train " + n.skill + " with any method you prefer." : hint);
						addRouteAlternatives(b, n);
						Map<String, Object> eff = new LinkedHashMap<>();
						eff.put(n.skill, target);
						b.effect("raiseXpTo", eff);
					}
				}
				steps.add(b.build());
			}
		}

		void addRouteAlternatives(Step.Builder b, SkillNeed n) {
			for (Map.Entry<String, Opt> e : chosen.entrySet()) {
				boolean uses = false;
				for (SkillNeed s : e.getValue().skills) if (s.skill.equals(n.skill)) uses = true;
				if (!uses) continue;
				for (Opt o : evaluated.get(e.getKey())) {
					if (o == e.getValue()) continue;
					boolean needsSame = false;
					for (SkillNeed s : o.skills) if (s.skill.equals(n.skill)) needsSame = true;
					if (needsSame) continue;
					b.alt(o.id, "Skip the training: " + o.label + costText(o), o.eligible && !o.conditional, reason(o));
				}
			}
		}

		// ---------------------------------------------------------------- steps: funding

		/** Coins + planned quest income cover everything except an optional payment choice (Lozar). */
		boolean suppliesFunded = false;

		Step fundingStep() {
			long required = 0, income = 0, questCost = 0, choiceCost = 0;
			List<String> unpriced = new ArrayList<>();
			Map<String, Object> lines = new LinkedHashMap<>();
			for (Map<String, Object> cc : c.coinCosts) {
				if (stageDone(Json.str(cc, "stage"))) continue;
				long v = Json.num(cc, "coins", 0); required += v; lines.put(Json.str(cc, "label"), v);
			}
			for (Map.Entry<String, Opt> e : chosen.entrySet()) {
				Opt o = e.getValue();
				if (o.cost == null) { unpriced.add(itemName(e.getKey()).toLowerCase(Locale.ROOT)); continue; }
				if (o.cost > 0) {
					required += o.cost; lines.put(itemName(e.getKey()) + ": " + o.label, o.cost);
					if (e.getKey().startsWith("choice:")) choiceCost += o.cost;
				}
			}
			for (QuestDef d : planned) { income += d.coins; questCost += d.cost; }
			required += questCost;
			if (questCost > 0) lines.put("Costs inside the planned quests", questCost);
			Map<String, Object> f = new LinkedHashMap<>();
			Long coins = a.coins.count();
			suppliesFunded = coins != null && coins + income >= required - choiceCost;
			f.put("coinsObserved", coins);
			f.put("coinsEvidence", a.coins.status().name());
			f.put("requiredKnown", required);
			f.put("requiredIsLowerBound", !unpriced.isEmpty());
			f.put("unpricedPurchases", new ArrayList<Object>(unpriced));
			f.put("projectedQuestIncome", income);
			f.put("lines", lines);
			summary.put("funding", f);

			Step.Builder b = Step.builder("funding:coins", Phase.FUNDING, Kind.EARN).title("Coins for the journey")
				.source(Json.str(c.moneyMaking, "source"));
			for (QuestDef d : planned) if (d.coins > 0) b.dependsOn(d.id);
			String need = String.format(Locale.ROOT, "%,d coins", required) + (unpriced.isEmpty() ? "" : " plus the Grand Exchange price of: " + String.join(", ", unpriced));
			if (required == 0 && unpriced.isEmpty()) {
				f.put("status", "NOT_NEEDED");
				return null;
			}
			if (coins == null) {
				f.put("status", "UNKNOWN");
				return add(b.status(Status.UNKNOWN).confidence(Confidence.UNKNOWN)
					.why("This plan needs " + need + ". Your coins were not observed.")
					.how("Open your bank so Pathfinder can see your coins.").effect("observe", "coins").build());
			}
			Confidence conf = a.coins.isStale() ? Confidence.STALE : Confidence.VERIFIED;
			if (coins >= required) {
				f.put("status", unpriced.isEmpty() ? "FUNDED" : "FUNDED_EXCEPT_UNPRICED");
				f.put("shortfall", 0L);
				b.status(Status.DONE).confidence(conf).why("You have " + String.format(Locale.ROOT, "%,d", coins) + " coins and this plan needs " + need
					+ ". No money making is needed; keep progressing.");
				if (!unpriced.isEmpty()) b.how("Check the Grand Exchange price of " + String.join(", ", unpriced) + " before buying.");
				return add(b.build());
			}
			if (coins + income >= required) {
				f.put("status", "FUNDED_BY_PLANNED_QUESTS");
				f.put("shortfall", 0L);
				return add(b.status(Status.PLANNED).confidence(Confidence.PROJECTED)
					.why("You have " + String.format(Locale.ROOT, "%,d", coins) + " coins and this plan needs " + need + ". Coin rewards from the planned quests ("
						+ String.format(Locale.ROOT, "%,d", income) + ") cover the rest, so no separate money making is needed.").build());
			}
			long shortfall = required - coins - income;
			f.put("status", "SHORT");
			f.put("shortfall", shortfall);
			b.status(Status.READY).confidence(conf)
				.why("This plan needs " + need + ". You have " + String.format(Locale.ROOT, "%,d", coins)
					+ (income > 0 ? " and the planned quests add " + String.format(Locale.ROOT, "%,d", income) : "") + ".")
				.missing(String.format(Locale.ROOT, "%,d coins", shortfall))
				.how(String.format(Locale.ROOT, "Earn about %,d coins, then stop. Nothing else in this plan needs more.", shortfall))
				.effect("coinsAtLeast", required - income);
			moneyMethods(b);
			Opt lozar = chosen.get("choice:lozar-piece");
			if (lozar != null && "opt:lozar-pay".equals(lozar.id)) {
				for (Opt o : evaluated.get("choice:lozar-piece"))
					if ("opt:lozar-telegrab".equals(o.id))
						b.alt(o.id, "Or save 10,000 coins: get 33 Magic and Telekinetic Grab Lozar's piece", o.eligible && !o.unverifiedInput,
							o.unverifiedInput ? String.join(" ", o.notes) : null);
			}
			return add(b.build());
		}

		void moneyMethods(Step.Builder b) {
			String rateNote = Json.str(c.moneyMaking, "basisNote");
			List<Map<String, Object>> ok = new ArrayList<>();
			for (Map<String, Object> m : Json.maps(c.moneyMaking, "methods")) {
				List<String> acc = Json.strings(m, "accounts");
				String basis = Json.str(m, "basis");
				if (kind == Account.Kind.IRONMAN && (!acc.contains("IRONMAN") || "GE_SNAPSHOT".equals(basis))) continue;
				if (kind == Account.Kind.UNKNOWN && !(acc.contains("MAIN") && acc.contains("IRONMAN"))) continue;
				if (Json.bool(m, "membersOnly") && !Boolean.TRUE.equals(members)) continue;
				boolean skillsMet = true;
				for (Map<String, Object> s : Json.maps(m, "skills")) {
					Integer lvl = a.level(Json.str(s, "skill"));
					if (lvl == null || lvl < Json.num(s, "level", 1)) skillsMet = false;
				}
				if (!skillsMet) continue;
				ok.add(m);
			}
			ok.sort(Comparator.comparingInt((Map<String, Object> m) -> -secondaryValue(m)).thenComparingLong(m -> -Json.num(m, "coinsPerHour", 0)));
			int shown = 0;
			for (Map<String, Object> m : ok) {
				String text = Json.str(m, "name") + ": Wiki figure " + String.format(Locale.ROOT, "%,d", Json.num(m, "coinsPerHour", 0)) + " coins/hour"
					+ ("DIRECT_COINS".equals(Json.str(m, "basis")) ? " (direct coins)" : " (" + Json.str(c.moneyMaking, "snapshotDate") + " Grand Exchange snapshot)")
					+ (Json.bool(m, "needsCapital") ? "; needs starting capital" : "")
					+ (Json.strings(m, "secondary").isEmpty() ? "" : ". Bonus: " + String.join("; ", Json.strings(m, "secondary")))
					+ ("UNSTATED".equals(Json.str(m, "ironmanEligibility")) && kind != Account.Kind.MAIN ? "; the Wiki does not say whether Ironmen can use it" : "");
				if (shown < 3) b.how(text); else b.alt(Json.str(m, "id"), text, true, null);
				shown++;
			}
			if (kind != Account.Kind.MAIN) b.how(Json.str(c.moneyMaking, "ironmanNote"));
			if (shown == 0) b.how("No catalogued money-making method fits this account's observed levels; quest coin rewards are listed in the quest steps.");
			b.how(rateNote);
		}

		int secondaryValue(Map<String, Object> m) {
			int v = 0;
			for (String s : Json.strings(m, "secondary")) {
				String l = s.toLowerCase(Locale.ROOT);
				for (String sk : routeSkills.keySet()) if (l.contains(sk.toLowerCase(Locale.ROOT)) && gap(sk) > 0) v += 2;
				Integer cb = a.combatLevel();
				if (l.contains("combat") && (cb == null || cb < COMBAT_RECOMMENDED)) v += 1;
			}
			return v;
		}

		// ---------------------------------------------------------------- steps: supplies

		void supplySteps(Step funding) {
			for (Map<String, Object> item : c.items) {
				String key = Json.str(item, "id");
				if ("item:anti-dragon-shield".equals(key)) continue;
				steps.add(itemStep(item, funding, Phase.SUPPLIES));
			}
			for (Map<String, Object> ch : c.choices) steps.add(choiceStep(ch, funding));
		}

		Step itemStep(Map<String, Object> item, Step funding, Phase phase) {
			String key = Json.str(item, "id");
			int itemId = (int) Json.num(item, "itemId", -1);
			long qty = Json.num(item, "quantity", 1);
			String name = Json.str(item, "name");
			Evidence<Long> owned = a.item(itemId);
			Long have = owned.count();
			Step.Builder b = Step.builder(key, phase, Kind.ACQUIRE).title(qty + " x " + name).source(Json.str(item, "source"));
			String use = Json.str(item, "usedFor");
			String why = "Required by Dragon Slayer I (" + stageText(use) + ")." + (Json.str(item, "note") == null ? "" : " " + Json.str(item, "note"));
			b.why(why);
			if (stageDone(use))
				return b.status(Status.DONE).why(why + " Already used: that quest stage is observed as done.").build();
			if (have != null && have >= qty) {
				return b.status(Status.DONE).confidence(owned.isStale() ? Confidence.STALE : Confidence.VERIFIED)
					.why(why + " You already have " + have + (owned.isStale() ? " (older bank snapshot)." : ".")).build();
			}
			Opt pick = chosen.get(key);
			List<Opt> opts = evaluated.get(key);
			if (pick == null) {
				b.status(Status.BLOCKED);
				for (Opt o : opts) b.missing(o.label + ": " + String.join(" ", o.blockers));
				return b.build();
			}
			long need = have == null ? qty : qty - have;
			b.how(pick.label + costText(pick));
			for (String n : pick.notes) b.how(n);
			for (Opt o : opts) {
				if (o == pick) continue;
				b.alt(o.id, o.label + costText(o), o.eligible && !o.conditional, reason(o));
			}
			for (Map<String, Object> x : Json.maps(item, "excludedOptions"))
				b.alt(Json.str(x, "id"), "Not used: " + Json.str(x, "text"), false, Json.str(x, "reason"));
			for (SkillNeed n : pick.skills) b.dependsOn("skill:" + n.skill.toLowerCase(Locale.ROOT) + ":" + routeSkills.get(n.skill).level);
			if (funding != null && (pick.cost == null || pick.cost > 0)) b.dependsOn(funding.id);
			boolean blockedBySkill = false;
			for (SkillNeed n : pick.skills) {
				Step s = find("skill:" + n.skill.toLowerCase(Locale.ROOT) + ":" + routeSkills.get(n.skill).level);
				if (s != null && (s.status == Status.READY || s.status == Status.BLOCKED)) { blockedBySkill = true; b.missing(s.title); }
			}
			boolean fundingOpen = funding != null && (pick.cost == null || pick.cost > 0)
				&& (funding.status == Status.UNKNOWN || (funding.status == Status.READY && !suppliesFunded));
			if (have == null) {
				b.status(Status.UNKNOWN).confidence(Confidence.UNKNOWN)
					.how("Your bank was not observed: check it for " + qty + " " + name + " before getting more.");
			} else if (blockedBySkill) {
				b.status(Status.BLOCKED);
			} else if (pick.conditional) {
				b.status(Status.UNKNOWN).confidence(Confidence.UNKNOWN).how("This works " + String.join(" and ", pick.conditions) + ".");
			} else if (fundingOpen) {
				b.status(Status.BLOCKED).missing("Coins (see the funding step).");
			} else {
				b.status(Status.READY);
				if (have > 0) b.how("You have " + have + "; get " + need + " more.");
			}
			Map<String, Object> add = new LinkedHashMap<>();
			add.put(String.valueOf(itemId), need);
			b.effect("addItems", add).effect("coins", pick.cost == null ? null : -pick.cost);
			return b.build();
		}

		Step choiceStep(Map<String, Object> ch, Step funding) {
			String key = Json.str(ch, "id");
			Opt pick = chosen.get(key);
			Step.Builder b = Step.builder(key, Phase.SUPPLIES, Kind.ACQUIRE).title(Json.str(ch, "label")).source(Json.str(ch, "source"))
				.why("One of the three map pieces. Two ways to get it; pick either.");
			if (stageDone(Json.str(ch, "stage"))) return b.status(Status.DONE).why("Lozar's map piece is observed as collected.").build();
			for (Opt o : evaluated.get(key)) if (o != pick) b.alt(o.id, o.label + costText(o), o.eligible && !o.unverifiedInput, o.unverifiedInput ? String.join(" ", o.notes) : reason(o));
			if (pick == null) return b.status(Status.BLOCKED).missing("No option available for this account.").build();
			b.how(pick.label + costText(pick));
			for (String n : pick.notes) b.how(n);
			b.how("You do this during the quest, after talking to the Guildmaster.");
			for (SkillNeed n : pick.skills) b.dependsOn("skill:" + n.skill.toLowerCase(Locale.ROOT) + ":" + routeSkills.get(n.skill).level);
			if (funding != null && pick.cost != null && pick.cost > 0) b.dependsOn(funding.id);
			// Prepared here, performed during the quest: status mirrors readiness of its inputs.
			boolean ready = true;
			for (SkillNeed n : pick.skills) {
				Step s = find("skill:" + n.skill.toLowerCase(Locale.ROOT) + ":" + routeSkills.get(n.skill).level);
				if (s != null && (s.status == Status.READY || s.status == Status.BLOCKED)) { ready = false; b.missing(s.title); }
			}
			boolean unknownInput = false;
			if (funding != null && pick.cost != null && pick.cost > 0 && funding.status == Status.UNKNOWN) { ready = false; unknownInput = true; }
			else if (funding != null && pick.cost != null && pick.cost > 0 && funding.status != Status.DONE && funding.status != Status.PLANNED) {
				ready = false; b.missing("Coins (see the funding step).");
			}
			for (SkillNeed n : pick.skills) {
				Step sk = find("skill:" + n.skill.toLowerCase(Locale.ROOT) + ":" + routeSkills.get(n.skill).level);
				if (sk != null && sk.status == Status.UNKNOWN) { ready = false; unknownInput = true; }
			}
			if (pick.unverifiedInput) { ready = false; b.missing("A law rune (no verified source for this account)."); }
			b.status(ready ? Status.PLANNED : (b.missing.isEmpty() ? Status.UNKNOWN : Status.BLOCKED))
				.confidence(ready ? Confidence.PROJECTED : unknownInput && b.missing.isEmpty() ? Confidence.UNKNOWN : Confidence.VERIFIED)
				.effect("choice", pick.id).effect("coinsAtStage", pick.cost == null ? null : -pick.cost);
			return b.build();
		}

		String itemName(String key) {
			for (Map<String, Object> i : c.items) if (key.equals(Json.str(i, "id"))) return Json.str(i, "name");
			for (Map<String, Object> i : c.choices) if (key.equals(Json.str(i, "id"))) return Json.str(i, "label");
			return key;
		}

		String stageText(String stageId) {
			for (Map<String, Object> s : Json.maps(c.goal, "stages")) if (Json.str(s, "id").equals(stageId)) return Json.str(s, "title");
			return stageId;
		}

		static String costText(Opt o) {
			if (o.cost == null) return " (price not observed)";
			if (o.cost == 0) return "";
			return String.format(Locale.ROOT, o.cost == 1 ? " (%,d coin)" : " (%,d coins)", o.cost);
		}

		static String reason(Opt o) {
			if (!o.blockers.isEmpty()) return String.join(" ", o.blockers);
			if (!o.conditions.isEmpty()) return String.join("; ", o.conditions);
			if (o.risky) return String.join(" ", o.notes);
			return null;
		}

		// ---------------------------------------------------------------- steps: preparation (recommendations only)

		void preparationSteps() {
			Integer cb = a.combatLevel(), pcb = projectedCombat();
			Step.Builder b = Step.builder("prep:combat-45", Phase.PREPARATION, Kind.PREPARE).req(Requirement.RECOMMENDED)
				.title("Combat level 45 (recommended)").source(Json.str(c.goal, "source"))
				.why("The Wiki recommends combat level 45 for Elvarg (level 83) and Melzar's Maze (lesser demon, level 82). It is not required to start or finish.");
			if (cb == null) b.status(Status.UNKNOWN).confidence(Confidence.UNKNOWN).how("Combat skills were not all observed.");
			else if (cb >= COMBAT_RECOMMENDED) b.status(Status.DONE);
			else if (pcb != null && pcb >= COMBAT_RECOMMENDED) b.status(Status.PLANNED).confidence(Confidence.PROJECTED)
				.why("Combat " + cb + " now; the planned quest XP projects " + pcb + ". Recommended 45, not required.");
			else {
				b.status(Status.READY).why("Combat " + cb + " now" + (pcb != null && pcb > cb ? ", " + pcb + " after the planned quests" : "")
					+ ". The Wiki recommends 45; you may go in lower with more food or train first.")
					.how("Train Attack, Strength, Defence and Hitpoints, or Ranged or Magic, on monsters you can fight safely.");
				long lampXp = 0;
				for (QuestDef d : planned) for (Lamp l : d.lamps) if ("COMBAT".equals(l.scope)) lampXp += l.xp * l.count;
				if (lampXp > 0) b.how(String.format(Locale.ROOT, "Combat lamps from your planned quests add up to %,d XP you can place.", lampXp));
				if (Boolean.TRUE.equals(members)) for (String q : List.of("Waterfall Quest", "Fight Arena", "Tree Gnome Village")) {
					QuestDef d = c.quest(q);
					if (d != null && !questComplete(q) && !plannedNames.contains(q))
						b.alt(d.id, q + " also gives " + String.format(Locale.ROOT, "%,d", d.xpFor("Attack")) + " Attack XP", true, null);
				}
			}
			steps.add(b.build());

			Integer pr = a.level("Prayer"), ppr = projectedLevel("Prayer");
			Step.Builder p = Step.builder("prep:prayer-37", Phase.PREPARATION, Kind.PREPARE).req(Requirement.RECOMMENDED)
				.title("37 Prayer for Protect from Magic (recommended)").source(Json.str(c.goal, "source"))
				.why("Protect from Magic blocks Elvarg's magic attacks; with the shield it cuts dragonfire to 7 max. Prayer 37 is not boostable and not required.");
			if (pr == null) p.status(Status.UNKNOWN).confidence(Confidence.UNKNOWN).how("Prayer was not observed.");
			else if (pr >= PRAYER_RECOMMENDED) p.status(Status.DONE);
			else if (ppr != null && ppr >= PRAYER_RECOMMENDED) p.status(Status.PLANNED).confidence(Confidence.PROJECTED);
			else p.status(Status.READY).how("Bury bones, or put combat lamps into Prayer (they allow it).").how("Without it, eat more: the anti-dragon shield alone caps dragonfire at 10.");
			steps.add(p.build());

			steps.add(Step.builder("prep:equipment", Phase.PREPARATION, Kind.PREPARE).req(Requirement.RECOMMENDED).status(Status.READY)
				.title("Weapon, armour and food for Elvarg")
				.why("Only the anti-dragon shield is required. The rest is your choice.")
				.how("Outfitter owns equipment choices: plan the encounter 'Elvarg' there with the anti-dragon shield locked in the shield slot.")
				.how("Rune platebody, green d'hide body and dragon platebody are rewards of this quest, so you cannot wear them for the fight.")
				.how("Bring food. Pathfinder does not estimate how much.")
				.source(Json.str(c.goal, "source")).build());

			if (!Boolean.FALSE.equals(members))
				steps.add(Step.builder("prep:antifire", Phase.PREPARATION, Kind.PREPARE).req(Requirement.OPTIONAL)
					.status(Boolean.TRUE.equals(members) ? Status.READY : Status.UNKNOWN)
					.confidence(Boolean.TRUE.equals(members) ? Confidence.VERIFIED : Confidence.UNKNOWN)
					.title("Antifire potion (members, optional)")
					.why("With the anti-dragon shield it lowers dragonfire from 10 to 7 max.")
					.how(Boolean.TRUE.equals(members) ? "Make or buy an antifire potion if you want the extra protection." : "Only if this account is a member.")
					.source(Json.str(c.goal, "source")).build());
		}

		// ---------------------------------------------------------------- steps: the quest itself

		void dragonSlayerSteps(Step funding) {
			Map<String, Map<String, Object>> stage = new LinkedHashMap<>();
			for (Map<String, Object> s : Json.maps(c.goal, "stages")) stage.put(Json.str(s, "id"), s);
			String src = Json.str(c.goal, "source");

			Step.Builder start = Step.builder("ds1:start", Phase.DRAGON_SLAYER, Kind.QUEST_STAGE).title("Start Dragon Slayer I")
				.why(Json.str(stage.get("ds1:start"), "text")).source(src).dependsOn("qp:gate")
				.effect("setQuest", Map.of(Catalog.GOAL_QUEST, "IN_PROGRESS")).effect("ds1Stage", "ds1:start");
			if (ds1Started || stageDone("ds1:start")) start.status(Status.DONE);
			else if (qpGateMet()) start.status(Status.READY).how("Enter the Champions' Guild in Varrock and talk to the Guildmaster.");
			else if (qpHave == null) start.status(Status.UNKNOWN).confidence(Confidence.UNKNOWN).how("Check your quest points first.");
			else start.status(Status.BLOCKED).missing("32 quest points (you have " + qpHave + ").");
			Step s0 = add(start.build());

			Map<String, Object> shieldItem = null;
			for (Map<String, Object> i : c.items) if ("item:anti-dragon-shield".equals(Json.str(i, "id"))) shieldItem = i;
			Step shield = itemStep(shieldItem, funding, Phase.DRAGON_SLAYER);
			Opt sp = chosen.get("item:anti-dragon-shield");
			if (shield.status == Status.READY && sp != null && "opt:shield-duke".equals(sp.id) && s0.status != Status.DONE) {
				Step.Builder sb = rebuild(shield).status(s0.status == Status.UNKNOWN ? Status.UNKNOWN : Status.BLOCKED).dependsOn("ds1:start");
				if (s0.status != Status.UNKNOWN) sb.missing("Start Dragon Slayer I first.");
				shield = sb.build();
			}
			steps.add(shield);

			stageStep(stage, "ds1:melzar", "Melzar's map piece", List.of("ds1:start"));
			stageStep(stage, "ds1:thalzar", "Thalzar's map piece", List.of("ds1:start", "item:unfired-bowl", "item:wizards-mind-bomb", "item:lobster-pot", "item:silk"));
			stageStep(stage, "ds1:lozar", "Lozar's map piece", List.of("ds1:start", "choice:lozar-piece"));
			List<String> shipDeps = new ArrayList<>(List.of("ds1:start", "item:plank", "item:steel-nails", "item:hammer"));
			if (funding != null) shipDeps.add(funding.id);
			stageStep(stage, "ds1:ship", "Buy and repair the Lady Lumbridge", shipDeps);
			stageStep(stage, "ds1:captain", "Hire Ned as captain", List.of("ds1:melzar", "ds1:thalzar", "ds1:lozar", "ds1:ship"));
			stageStep(stage, "ds1:elvarg", "Defeat Elvarg", List.of("ds1:captain", "item:anti-dragon-shield"));
			stageStep(stage, "ds1:finish", "Finish Dragon Slayer I", List.of("ds1:elvarg"));
		}

		void stageStep(Map<String, Map<String, Object>> stage, String id, String title, List<String> deps) {
			Step.Builder b = Step.builder(id, Phase.DRAGON_SLAYER, Kind.QUEST_STAGE).title(title)
				.why(Json.str(stage.get(id), "text")).source(Json.str(c.goal, "source")).effect("ds1Stage", id);
			for (String d : deps) b.dependsOn(d);
			boolean unknown = false;
			for (String d : deps) {
				if (stageDone(id)) break;
				Step s = find(d);
				if (s == null) continue;
				if (s.status == Status.READY || s.status == Status.BLOCKED) b.missing(s.title);
				if (s.status == Status.UNKNOWN) unknown = true;
			}
			if ("ds1:ship".equals(id)) b.effect("coins", -2000L).effect("removeItems", Map.of("960", 3L, "1539", 90L));
			Opt lz = chosen.get("choice:lozar-piece");
			if ("ds1:lozar".equals(id) && lz != null && lz.cost != null && lz.cost > 0) b.effect("coins", -lz.cost);
			if ("ds1:thalzar".equals(id)) b.effect("removeItems", Map.of("1791", 1L, "1907", 1L, "301", 1L, "950", 1L));
			if ("ds1:finish".equals(id)) {
				Map<String, Object> xp = new LinkedHashMap<>();
				for (Map<String, Object> g : Json.maps(Json.map(c.goal, "rewards"), "xp")) xp.put(Json.str(g, "skill"), Json.num(g, "xp"));
				b.effect("completeQuest", Catalog.GOAL_QUEST).effect("questPoints", Json.num(Json.map(c.goal, "rewards"), "questPoints")).effect("xp", xp);
			}
			if (stageDone(id)) b.status(Status.DONE);
			else if (!b.missing.isEmpty()) b.status(Status.BLOCKED);
			else if (unknown) b.status(Status.UNKNOWN).confidence(Confidence.UNKNOWN).how("Waiting on unobserved account facts above.");
			else if (ds1Started && a.ds1StageDone(id) == null) b.status(Status.UNKNOWN).confidence(Confidence.UNKNOWN)
				.how("Quest stages inside Dragon Slayer I are not observed. Skip this if it is already done.");
			else b.status(Status.READY);
			steps.add(b.build());
		}

		Step.Builder rebuild(Step s) {
			Step.Builder b = Step.builder(s.id, s.phase, s.kind).req(s.requirement).confidence(s.confidence).title(s.title).why(s.why);
			for (String x : s.how) b.how(x);
			for (String x : s.missing) b.missing(x);
			for (Step.Alternative x : s.alternatives) b.alt(x.id, x.label, x.available, x.because);
			for (String x : s.dependsOn) b.dependsOn(x);
			for (String x : s.sources) b.source(x);
			b.effects = s.effects;
			return b;
		}

		Step add(Step s) { steps.add(s); return s; }

		Step find(String id) {
			for (Step s : steps) if (s.id.equals(id)) return s;
			return null;
		}

		// ---------------------------------------------------------------- result

		Plan finish() {
			Map<String, Object> routes = new LinkedHashMap<>();
			for (Map.Entry<String, Opt> e : chosen.entrySet()) routes.put(e.getKey(), e.getValue().id);
			summary.put("routeChoices", routes);
			List<Object> pq = new ArrayList<>();
			for (QuestDef d : planned) pq.add(d.name);
			summary.put("plannedQuests", pq);
			Map<String, Object> cb = new LinkedHashMap<>();
			cb.put("current", a.combatLevel() == null ? null : (long) (int) a.combatLevel());
			cb.put("projectedAfterPlannedQuests", projectedCombat() == null ? null : (long) (int) projectedCombat());
			cb.put("recommended", (long) COMBAT_RECOMMENDED);
			summary.put("combatLevel", cb);
			Map<String, Object> acct = new LinkedHashMap<>();
			acct.put("type", a.accountType.hasValue() ? a.accountType.value() : "UNKNOWN");
			acct.put("plannedAs", kind.name());
			acct.put("members", members == null ? "UNKNOWN" : members.toString());
			summary.put("account", acct);

			Plan.Status st;
			String headline;
			if (ds1Started) { st = Plan.Status.IN_PROGRESS; headline = "Dragon Slayer I is in progress."; }
			else if (qpHave == null) { st = Plan.Status.NEEDS_OBSERVATION; headline = "Quest points are unknown; check them so Pathfinder can plan the route to 32."; }
			else if (qpGateMet()) { st = Plan.Status.READY_TO_START; headline = "You can start Dragon Slayer I now."; }
			else {
				st = Plan.Status.PREPARING;
				headline = (goalQp - qpHave) + " more quest points needed; " + planned.size() + " quests planned.";
			}
			for (Step s : steps) if (s.confidence == Confidence.STALE) {
				unknowns.add("Some values come from an older snapshot; refresh them before relying on this plan.");
				break;
			}
			return new Plan(a.label(), c.version, st, headline, steps, summary, unknowns, limitations());
		}

		List<String> limitations() {
			return List.of(
				"Members quests are a curated subset of 8; others are not evaluated and are not claimed unavailable.",
				"Grand Exchange prices are not fetched; market purchases count as unpriced unless a price is supplied.",
				"Money-making figures are Wiki snapshots (" + Json.str(c.moneyMaking, "snapshotDate") + ") computed from cached GE prices, not modelled earnings.",
				"Progress inside Dragon Slayer I (map pieces, ship) is not observable from the quest list.",
				"Equipment is delegated to Outfitter; Pathfinder only enforces the anti-dragon shield and the quest's own unlock rules.",
				"Combat difficulty is advisory; recommended levels never block a step.",
				"Free-to-play Ironman law rune sources are not verified beyond 'monster drops'.");
		}
	}
}
