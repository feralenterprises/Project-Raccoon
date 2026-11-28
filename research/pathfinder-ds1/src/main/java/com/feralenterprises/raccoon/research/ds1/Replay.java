package com.feralenterprises.raccoon.research.ds1;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Deterministic journey replay: plan, apply the next step's modelled effects, re-plan, until Dragon Slayer I is
 * complete or the journey stalls. Effects are modelled outcomes for testing and simulation, not game guarantees.
 * An OBSERVE step is satisfied only from the supplied hidden truth; without it the replay stops (unknown stays unknown).
 * Money making jumps coins to the target and records it; this harness has no GP rate model on purpose.
 */
public final class Replay {
	public static final class Result {
		public final boolean completed;
		public final String stopReason;
		public final List<String> appliedStepIds;
		public final List<Plan.Status> statuses;
		public final int earnSteps;
		public final Map<String, Object> finalState;

		Result(boolean completed, String stopReason, List<String> ids, List<Plan.Status> statuses, int earnSteps, Map<String, Object> state) {
			this.completed = completed; this.stopReason = stopReason; this.appliedStepIds = List.copyOf(ids);
			this.statuses = List.copyOf(statuses); this.earnSteps = earnSteps; this.finalState = state;
		}
	}

	private final Planner planner;
	private final int maxTurns;

	public Replay(Planner planner, int maxTurns) { this.planner = planner; this.maxTurns = maxTurns; }

	public Result run(Account start, Map<String, Object> hiddenTruth) {
		Map<String, Object> state = start.copyJson();
		List<String> applied = new ArrayList<>();
		List<Plan.Status> statuses = new ArrayList<>();
		Set<String> seen = new LinkedHashSet<>();
		int earn = 0;
		for (int turn = 0; turn < maxTurns; turn++) {
			Plan p = planner.plan(Account.fromJson(state));
			statuses.add(p.status);
			if (p.status == Plan.Status.COMPLETE) return new Result(true, "complete", applied, statuses, earn, state);
			Step s = p.next();
			if (s == null) return new Result(false, "no actionable step", applied, statuses, earn, state);
			String key = s.id + "|" + s.status;
			if (!seen.add(key)) return new Result(false, "repeated recommendation " + s.id, applied, statuses, earn, state);
			if (s.kind == Step.Kind.EARN) earn++;
			if (!apply(state, s, hiddenTruth)) return new Result(false, "cannot resolve " + s.id + " without observation", applied, statuses, earn, state);
			applied.add(s.id);
		}
		return new Result(false, "turn limit", applied, statuses, earn, state);
	}

	@SuppressWarnings("unchecked")
	static boolean apply(Map<String, Object> st, Step s, Map<String, Object> truth) {
		Map<String, Object> e = s.effects;
		if (e.containsKey("observe")) {
			if (truth == null) return false;
			String what = String.valueOf(e.get("observe"));
			if (what.equals("questPoints")) st.put("questPoints", truth.get("questPoints"));
			else if (what.equals("coins")) st.put("coins", truth.get("coins"));
			else if (what.startsWith("skill:")) {
				String sk = what.substring(6);
				Long v = Json.num(Json.map(Json.map(truth, "skills"), "xp"), sk);
				if (v == null) return false;
				skills(st).put(sk, v);
			} else return false;
			return true;
		}
		if (s.kind == Step.Kind.QUEST_STAGE && !e.containsKey("ds1Stage") && !e.containsKey("setQuest")) return false;
		if (e.containsKey("setQuest"))
			for (Map.Entry<String, Object> q : ((Map<String, Object>) e.get("setQuest")).entrySet()) quests(st).put(q.getKey(), q.getValue());
		if (e.containsKey("completeQuest")) {
			quests(st).put(String.valueOf(e.get("completeQuest")), "COMPLETE");
			Map<String, Object> qp = Json.map(st, "questPoints");
			if ("VERIFIED".equals(Json.str(qp, "status")) || "VERIFIED_ZERO".equals(Json.str(qp, "status"))) {
				long v = Json.num(qp, "value", 0) + Json.num(e, "questPoints", 0);
				Map<String, Object> n = new LinkedHashMap<>(qp);
				n.put("status", "VERIFIED"); n.put("value", v);
				st.put("questPoints", n);
			}
		}
		if (e.get("xp") instanceof Map)
			for (Map.Entry<String, Object> x : ((Map<String, Object>) e.get("xp")).entrySet()) {
				Map<String, Object> xp = skills(st);
				if (xp.containsKey(x.getKey())) xp.put(x.getKey(), Json.num(xp, x.getKey(), 0) + ((Number) x.getValue()).longValue());
			}
		if (e.get("raiseXpTo") instanceof Map)
			for (Map.Entry<String, Object> x : ((Map<String, Object>) e.get("raiseXpTo")).entrySet()) {
				Map<String, Object> xp = skills(st);
				xp.put(x.getKey(), Math.max(Json.num(xp, x.getKey(), 0), ((Number) x.getValue()).longValue()));
			}
		if (e.get("coins") instanceof Number) addCoins(st, ((Number) e.get("coins")).longValue());
		if (e.get("coinsAtStage") instanceof Number) addCoins(st, ((Number) e.get("coinsAtStage")).longValue());
		if (e.get("coinsAtLeast") instanceof Number) {
			long target = ((Number) e.get("coinsAtLeast")).longValue();
			Map<String, Object> c = Json.map(st, "coins");
			if (Json.num(c, "value", 0) < target) setCoins(st, target);
		}
		if (e.get("addItems") instanceof Map)
			for (Map.Entry<String, Object> x : ((Map<String, Object>) e.get("addItems")).entrySet())
				items(st).put(x.getKey(), Json.num(items(st), x.getKey(), 0) + ((Number) x.getValue()).longValue());
		if (e.get("removeItems") instanceof Map)
			for (Map.Entry<String, Object> x : ((Map<String, Object>) e.get("removeItems")).entrySet())
				items(st).put(x.getKey(), Math.max(0, Json.num(items(st), x.getKey(), 0) - ((Number) x.getValue()).longValue()));
		if (e.containsKey("ds1Stage")) {
			Map<String, Object> qs = Json.map(st, "questStages");
			Map<String, Object> d = new LinkedHashMap<>(Json.map(qs, Catalog.GOAL_QUEST));
			List<Object> done = new ArrayList<>(Json.strings(d, "value"));
			if (!done.contains(e.get("ds1Stage"))) done.add(e.get("ds1Stage"));
			d.put("status", "VERIFIED"); d.put("value", done);
			qs = new LinkedHashMap<>(qs); qs.put(Catalog.GOAL_QUEST, d);
			st.put("questStages", qs);
		}
		if (e.containsKey("choice")) {
			Map<String, Object> pref = new LinkedHashMap<>(Json.map(st, "preferences"));
			Map<String, Object> ch = new LinkedHashMap<>(Json.map(pref, "choices"));
			ch.put(s.id, e.get("choice"));
			pref.put("choices", ch);
			st.put("preferences", pref);
		}
		return true;
	}

	private static void addCoins(Map<String, Object> st, long delta) {
		Map<String, Object> c = Json.map(st, "coins");
		if (!"VERIFIED".equals(Json.str(c, "status")) && !"VERIFIED_ZERO".equals(Json.str(c, "status"))) return;
		setCoins(st, Math.max(0, Json.num(c, "value", 0) + delta));
	}

	private static void setCoins(Map<String, Object> st, long v) {
		Map<String, Object> n = new LinkedHashMap<>(Json.map(st, "coins"));
		n.put("status", v == 0 ? "VERIFIED_ZERO" : "VERIFIED");
		n.put("value", v);
		st.put("coins", n);
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> sub(Map<String, Object> st, String a, String b) {
		Map<String, Object> outer = (Map<String, Object>) st.computeIfAbsent(a, k -> new LinkedHashMap<String, Object>());
		return (Map<String, Object>) outer.computeIfAbsent(b, k -> new LinkedHashMap<String, Object>());
	}

	private static Map<String, Object> quests(Map<String, Object> st) { return sub(st, "quests", "states"); }
	private static Map<String, Object> skills(Map<String, Object> st) { return sub(st, "skills", "xp"); }
	private static Map<String, Object> items(Map<String, Object> st) { return sub(st, "bank", "items"); }
}
