package com.feralenterprises.raccoon.playtest.r02.pathfinder.goals;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Builds strict {@code pathfinder.numeric/1} requests from the planner's account evidence, following the engine's
 * planning-subset rules (contract/numeric/ADDENDUM-PF-E03.md): only known cells are sent as VERIFIED, everything else is
 * UNKNOWN; only {@code inventory} and {@code bank} containers; a bank that is not current is HISTORICAL, which the
 * authority treats as conditional stock, never as confirmed.
 */
public final class NumericRequests {
	private NumericRequests() { }

	public static Map<String, Object> baseLevel(String requestId, String skill, int level, Account a) {
		Map<String, Object> goal = new LinkedHashMap<>();
		goal.put("skill", skill.toLowerCase(Locale.ROOT));
		goal.put("baseLevel", (long) level);
		Map<String, Object> r = new LinkedHashMap<>();
		r.put("schema", "pathfinder.numeric/1");
		r.put("type", "NUMERIC_PLAN_REQUEST");
		r.put("requestId", requestId);
		r.put("xpPrecision", "UNKNOWN");
		r.put("goal", goal);
		r.put("account", account(skill, a));
		return r;
	}

	static Map<String, Object> account(String skill, Account a) {
		Map<String, Object> acc = new LinkedHashMap<>();
		acc.put("schema", "pathfinder.engine.account/2");
		acc.put("authority", "pathfinder-goals");
		acc.put("account", a.name);
		acc.put("epoch", 1L);
		acc.put("revision", 1L);
		Map<String, Object> cells = new LinkedHashMap<>();
		Long xp = a.xp.get(skill);
		Integer level = a.levels.get(skill);
		cells.put("xpObserved", xp == null ? status("UNKNOWN", null) : status("VERIFIED", xp));
		cells.put("level", level == null ? status("UNKNOWN", null) : status(a.levelsStale.contains(skill) ? "STALE" : "VERIFIED", (long) level));
		Map<String, Object> skills = new LinkedHashMap<>();
		skills.put(skill.toLowerCase(Locale.ROOT), cells);
		acc.put("skills", skills);
		Map<String, Object> containers = new LinkedHashMap<>();
		if (a.carried != null) containers.put("inventory", container(a.carried, a.carriedComplete, a.carriedComplete));
		if (a.bank != null) {
			boolean partial = "partly seen".equals(a.bankNote);
			containers.put("bank", container(a.bank, a.bankComplete, !partial));
		}
		acc.put("containers", containers);
		return acc;
	}

	private static Map<String, Object> container(Map<Integer, Long> items, boolean current, boolean complete) {
		Map<String, Object> c = new LinkedHashMap<>();
		c.put("scope", current ? "CURRENT" : "HISTORICAL");
		if (!current) c.put("capturedRevision", 0L);
		c.put("coverage", complete ? "COMPLETE" : "PARTIAL");
		Map<String, Object> out = new LinkedHashMap<>();
		for (Map.Entry<Integer, Long> e : items.entrySet()) {
			if (e.getValue() <= 0) continue;
			Map<String, Object> q = new LinkedHashMap<>();
			q.put("unnoted", e.getValue());
			out.put("item:" + e.getKey(), q);
		}
		c.put("items", out);
		return c;
	}

	private static Map<String, Object> status(String s, Long v) {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("status", s);
		if (v != null) m.put("value", v);
		return m;
	}
}
