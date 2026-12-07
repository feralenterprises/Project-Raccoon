package com.feralenterprises.raccoon.playtest.r02.pathfinder.goals;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Builds strict numeric-authority requests from the planner's account evidence, preserving historical evidence
 * semantics exactly as the engine's contracts define them (ADDENDUM-PF-E03 for numeric/1, ADDENDUM-PF-E05 for numeric/2):
 *
 * <ul>
 * <li>A current, complete bank goes on {@code pathfinder.numeric/1} as CURRENT (unchanged path).</li>
 * <li>A saved bank goes on {@code pathfinder.numeric/2} as a timed capture ({@code TIMED_BANK_CAPTURE}, its original
 * {@code capturedAtUtc}, and its host-qualified {@code origin}) and only when central evidence supplies a qualified
 * origin. The authority then treats it as conditional stock, never confirmed and never completing a goal.</li>
 * <li>Anything unqualified is omitted, never sent: a saved bank without a qualified origin, inventory that is not
 * current, a partly seen bank. No revision or capture field is ever invented ({@code capturedRevision} is never sent).</li>
 * </ul>
 */
public final class NumericRequests {
	public static final String V1 = "pathfinder.numeric/1", V2 = "pathfinder.numeric/2";

	private NumericRequests() { }

	public static Map<String, Object> baseLevel(String requestId, String skill, int level, Account a) {
		boolean timed = a.bank != null && !a.bankComplete && a.bankCapturedAt != null && a.bankOrigin != null
			&& !"partly seen".equals(a.bankNote);
		Map<String, Object> goal = new LinkedHashMap<>();
		goal.put("skill", skill.toLowerCase(Locale.ROOT));
		goal.put("baseLevel", (long) level);
		Map<String, Object> r = new LinkedHashMap<>();
		r.put("schema", timed ? V2 : V1);
		r.put("type", "NUMERIC_PLAN_REQUEST");
		r.put("requestId", requestId);
		r.put("xpPrecision", "UNKNOWN");
		r.put("goal", goal);
		r.put("account", account(skill, a, timed));
		return r;
	}

	static Map<String, Object> account(String skill, Account a, boolean timed) {
		Map<String, Object> acc = new LinkedHashMap<>();
		acc.put("schema", timed ? "pathfinder.engine.account/3" : "pathfinder.engine.account/2");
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
		// Inventory only when current: the planner's carried view has no capture revision or time of its own.
		if (a.carried != null && a.carriedComplete) {
			Map<String, Object> inv = new LinkedHashMap<>();
			inv.put("scope", "CURRENT");
			inv.put("coverage", "COMPLETE");
			inv.put("items", items(a.carried));
			containers.put("inventory", inv);
		}
		if (a.bank != null && a.bankComplete && !timed) {
			Map<String, Object> bank = new LinkedHashMap<>();
			bank.put("scope", "CURRENT");
			bank.put("coverage", "partly seen".equals(a.bankNote) ? "PARTIAL" : "COMPLETE");
			bank.put("items", items(a.bank));
			containers.put("bank", bank);
		} else if (timed) {
			Map<String, Object> prov = new LinkedHashMap<>();
			prov.put("kind", "TIMED_BANK_CAPTURE");
			prov.put("capturedAtUtc", a.bankCapturedAt);
			prov.put("origin", a.bankOrigin);
			Map<String, Object> bank = new LinkedHashMap<>();
			bank.put("scope", "HISTORICAL");
			bank.put("coverage", "COMPLETE");
			bank.put("provenance", prov);
			bank.put("items", items(a.bank));
			containers.put("bank", bank);
		}
		acc.put("containers", containers);
		return acc;
	}

	private static Map<String, Object> items(Map<Integer, Long> items) {
		Map<String, Object> out = new LinkedHashMap<>();
		for (Map.Entry<Integer, Long> e : items.entrySet()) {
			if (e.getValue() <= 0) continue;
			Map<String, Object> q = new LinkedHashMap<>();
			q.put("unnoted", e.getValue());
			out.put("item:" + e.getKey(), q);
		}
		return out;
	}

	private static Map<String, Object> status(String s, Long v) {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("status", s);
		if (v != null) m.put("value", v);
		return m;
	}
}
