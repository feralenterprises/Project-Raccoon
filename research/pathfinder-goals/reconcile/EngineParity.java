package com.feralenterprises.raccoon.playtest.r02.pathfinder.goals.reconcile;

import com.feralenterprises.raccoon.playtest.r02.pathfinder.goals.Account;
import com.feralenterprises.raccoon.playtest.r02.pathfinder.goals.GoalPlanner;
import com.feralenterprises.raccoon.playtest.r02.pathfinder.goals.Json;
import com.feralenterprises.raccoon.playtest.r02.pathfinder.goals.Knowledge;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reconciliation check: the goal planner with the real engine as its numeric authority. Every request the planner builds
 * must be accepted (no MALFORMED), completion must follow the engine's observation, and a saved bank must only ever be
 * conditional. Usage: java -cp <goals classes>:<engine classes>:<this> ...EngineParity <knowledge facts dir or ->
 */
public final class EngineParity {
	private static int pass, fail;

	public static void main(String[] args) throws Exception {
		Knowledge k = Knowledge.bundled();
		if (args.length > 0 && !args[0].equals("-")) k = k.withFacts(java.nio.file.Paths.get(args[0]));
		EngineNumericAuthority engine = new EngineNumericAuthority(Collections.singleton("firemaking"));
		GoalPlanner p = new GoalPlanner(k, engine);
		// Desert Treasure II needs 75 Firemaking: a real goal through the engine.
		Map<String, Object> current = account(60, 10000, true), stale = account(60, 10000, false), none = account(60, 0, true), done = account(80, 0, true);
		Map<String, Object> staleUnqualified = account(60, 10000, false);
		staleUnqualified.remove("bankOrigin");
		Map<String, Object> pc = p.plan("DESERT_TREASURE_II", new Account(current), false);
		Map<String, Object> ps = p.plan("DESERT_TREASURE_II", new Account(stale), false);
		Map<String, Object> pn = p.plan("DESERT_TREASURE_II", new Account(none), false);
		Map<String, Object> pd = p.plan("DESERT_TREASURE_II", new Account(done), false);
		Map<String, Object> fc = node(pc, "skill:FIREMAKING:75"), fs = node(ps, "skill:FIREMAKING:75"), fn = node(pn, "skill:FIREMAKING:75"), fd = node(pd, "skill:FIREMAKING:75");
		check("PAR-1 the engine accepts the planner's request (no MALFORMED) and answers for the goal level",
			"NOT_COMPLETE".equals(auth(fc).get("observed")) && "pf-e03".equals(auth(fc).get("engine")));
		check("PAR-2 engine knowledge is the qualified Firemaking methods file", "a62d511d8b5d0186e2ba968faf5920799755b2e044adaf45105bc2faf56b58dd".equals(auth(fc).get("methodsSha256")));
		check("PAR-3 current owned maple logs: the engine's confirmed projection reaches 75 and the planner shows it as the authority's",
			Boolean.TRUE.equals(bank(fc).get("coversGap")) && "AUTHORITY".equals(detail(fc).get("numericBasis")));
		check("PAR-4 the same logs in a saved bank are only conditional: never confirmed coverage",
			!Boolean.TRUE.equals(bank(fs).get("coversGap")) && bank(fs).get("conditional") != null
				&& Boolean.TRUE.equals(((Map<?, ?>) bank(fs).get("conditional")).get("reachesTarget")));
		check("PAR-5 no logs: the engine does not reach the level and the planner does not invent stock",
			!Boolean.TRUE.equals(bank(fn).get("coversGap")));
		check("PAR-6 level 80 observed: complete, from the engine's observation", "DONE".equals(fd.get("status")) && "COMPLETE".equals(auth(fd).get("observed")));
		check("PAR-7 the stale-bank milestone is still needed, not completed", !"DONE".equals(fs.get("status")) && !"DONE".equals(fn.get("status")));
		check("PAR-8 a saved bank with a qualified origin is answered on numeric/2 by pf-e05 (timed historical evidence)",
			"pathfinder.numeric/2".equals(auth(fs).get("schema")) && "pf-e05".equals(auth(fs).get("engine")));
		Map<String, Object> fu = node(p.plan("DESERT_TREASURE_II", new Account(staleUnqualified), false), "skill:FIREMAKING:75");
		check("PAR-9 a saved bank without a qualified origin is omitted: numeric/1, no conditional coverage, never MALFORMED",
			"pathfinder.numeric/1".equals(auth(fu).get("schema")) && auth(fu).get("error") == null
				&& !Boolean.TRUE.equals(bank(fu).get("coversGap"))
				&& (bank(fu).get("conditional") == null || !Boolean.TRUE.equals(((Map<?, ?>) bank(fu).get("conditional")).get("reachesTarget"))));
		System.out.println("engine reply sample: " + Json.write(bank(fc).get("confirmed")).substring(0, 200));
		System.out.println(pass + " parity checks passed, " + fail + " failed.");
		if (fail > 0) System.exit(1);
	}

	static Map<String, Object> account(int fmLevel, long mapleLogs, boolean bankCurrent) {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("name", "parity");
		Map<String, Object> skills = new LinkedHashMap<>();
		Map<String, Object> fm = new LinkedHashMap<>();
		fm.put("level", (long) fmLevel);
		skills.put("FIREMAKING", fm);
		m.put("skills", skills);
		Map<String, Object> bank = new LinkedHashMap<>();
		if (mapleLogs > 0) bank.put("1517", mapleLogs);
		m.put("bank", bank);
		m.put("bankComplete", bankCurrent);
		if (!bankCurrent) {
			m.put("bankNote", "saved 3 h ago");
			m.put("bankCapturedAt", "2026-12-06T10:15:00Z");
			m.put("bankOrigin", "ACCEPTED_HOST_CAPTURE");
		}
		Map<String, Object> carried = new LinkedHashMap<>();
		carried.put("590", 1L);
		m.put("carried", carried);
		m.put("carriedComplete", true);
		return m;
	}

	@SuppressWarnings("unchecked")
	static Map<String, Object> node(Map<String, Object> plan, String id) {
		for (Object o : (List<Object>) plan.get("nodes")) if (id.equals(((Map<String, Object>) o).get("id"))) return (Map<String, Object>) o;
		throw new IllegalStateException("no node " + id);
	}

	@SuppressWarnings("unchecked")
	static Map<String, Object> detail(Map<String, Object> n) { return (Map<String, Object>) n.get("detail"); }

	@SuppressWarnings("unchecked")
	static Map<String, Object> auth(Map<String, Object> n) { return (Map<String, Object>) detail(n).get("numericAuthority"); }

	@SuppressWarnings("unchecked")
	static Map<String, Object> bank(Map<String, Object> n) {
		for (Object o : (List<Object>) detail(n).get("options")) if ("bank".equals(((Map<String, Object>) o).get("id"))) return (Map<String, Object>) o;
		return Collections.emptyMap();
	}

	static void check(String name, boolean ok) {
		if (ok) { pass++; System.out.println("PASS " + name); } else { fail++; System.out.println("FAIL " + name); }
	}
}
