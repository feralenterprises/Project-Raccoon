package pf;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

/**
 * PF-E03: isolated numeric planner (planning only). Synthetic, project-owned inputs; Firemaking methods from the cleared
 * PF-K03 record (data/numeric). Covers observed completion vs projection, cap and thresholds, mixed-stock gates,
 * missing/stale/contradictory evidence, noted stock, historical overlap without double counting, the reusable tool,
 * no slot/scene dependency, the fewest-burns procedure against exhaustive search, and isolation from interface/1.
 */
public final class Pfe03NumericTests {
    private static int passed, failed;

    private Pfe03NumericTests() {}

    private static void check(String id, boolean ok, Object detail) {
        if (ok) { passed++; System.out.println("PASS " + id); }
        else { failed++; System.out.println("FAIL " + id + " :: " + detail); }
    }

    static final String NORMAL = "item:1511", OAK = "item:1521", WILLOW = "item:1519", MAPLE = "item:1517", TINDER = "item:590";
    static Numeric planner;

    // ---------------------------------------------------------------- request builders

    static Map<String, Object> cell(String status, Long value) {
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("status", status);
        if (value != null) c.put("value", value);
        return c;
    }

    static Map<String, Object> items(Map<String, Long> unnoted, Map<String, Long> noted) {
        Map<String, Object> out = new TreeMap<>();
        unnoted.forEach((k, v) -> out.put(k, new TreeMap<>(Map.of("unnoted", v))));
        noted.forEach((k, v) -> {
            @SuppressWarnings("unchecked") Map<String, Object> row = (Map<String, Object>) out.computeIfAbsent(k, x -> new TreeMap<String, Object>());
            row.put("noted", v);
        });
        return out;
    }

    static Map<String, Object> box(String scope, String coverage, Map<String, Long> unnoted, Map<String, Long> noted) {
        Map<String, Object> b = new LinkedHashMap<>();
        b.put("scope", scope);
        b.put("coverage", coverage);
        if (scope.equals("HISTORICAL")) b.put("capturedRevision", 3);
        b.put("items", items(unnoted, noted));
        return b;
    }

    /** xp / level null = unobserved. Inventory and bank current and complete unless overridden. */
    static Map<String, Object> request(Map<String, Object> goal, Map<String, Object> xp, Map<String, Object> level,
                                       Map<String, Object> containers) {
        Map<String, Object> skill = new LinkedHashMap<>();
        if (xp != null) skill.put("xpObserved", xp);
        if (level != null) skill.put("level", level);
        Map<String, Object> account = new LinkedHashMap<>();
        account.put("schema", Numeric.ACCOUNT);
        account.put("authority", "fixture");
        account.put("account", "synthetic-1");
        account.put("epoch", 1);
        account.put("revision", 7);
        account.put("skills", Map.of("firemaking", skill));
        account.put("containers", containers);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("schema", Numeric.SCHEMA);
        m.put("type", "NUMERIC_PLAN_REQUEST");
        m.put("requestId", "t");
        m.put("goal", goal);
        m.put("account", account);
        return m;
    }

    static Map<String, Object> containers(Map<String, Long> inventory, Map<String, Long> bank) {
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("inventory", box("CURRENT", "COMPLETE", inventory, Map.of()));
        c.put("bank", box("CURRENT", "COMPLETE", bank, Map.of()));
        return c;
    }

    static Map<String, Object> level(long l) { return Map.of("skill", "firemaking", "baseLevel", l); }

    static Map<String, Object> xpGoal(long x) { return Map.of("skill", "firemaking", "xpClientAtLeast", x); }

    /** Consistent verified XP and level for a whole-XP total. */
    static Map<String, Object> at(Map<String, Object> goal, long xp, Map<String, Object> containers) {
        return request(goal, cell("VERIFIED", xp), cell("VERIFIED", (long) XpTable.levelFor(xp)), containers);
    }

    static Map<String, Object> run(Map<String, Object> request) { return planner.handle(Json.parseObject(Json.write(request))); }

    @SuppressWarnings("unchecked")
    static Map<String, Object> m(Object o) { return (Map<String, Object>) o; }

    static Object get(Map<String, Object> r, String... path) {
        Object cur = r;
        for (String p : path) cur = cur == null ? null : m(cur).get(p);
        return cur;
    }

    static long num(Object o) { return ((Number) o).longValue(); }

    // ---------------------------------------------------------------- exhaustive reference

    /** Minimal burns from base to target over every legal burn order (depth-first; small stocks only). */
    static long bruteMin(long cur, long target, long[] left, long[] gate, long[] xp, int depth, long best) {
        if (cur >= target) return depth;
        if (depth + 1 >= best) return best;
        for (int i = 0; i < left.length; i++) {
            if (left[i] == 0 || gate[i] > cur) continue;
            left[i]--;
            best = Math.min(best, bruteMin(Math.min(cur + xp[i], Numeric.CAP_TENTHS), target, left, gate, xp, depth + 1, best));
            left[i]++;
        }
        return best;
    }

    public static void main(String[] args) throws Exception {
        byte[] methods = Files.readAllBytes(Path.of("data", "numeric", "firemaking-owned-stock.json"));
        planner = new Numeric(Json.parseObject(new String(methods, java.nio.charset.StandardCharsets.UTF_8)), Main.digest(methods));
        Map<String, Long> kit = Map.of(TINDER, 1L);

        // N01 XP table against reference values (whole client XP) and level boundaries.
        long[][] ref = {{1, 0}, {2, 83}, {10, 1154}, {15, 2411}, {30, 13363}, {45, 61512}, {50, 101333}, {70, 737627}, {92, 6517253}, {99, 13034431}};
        boolean table = true;
        for (long[] r : ref) table &= XpTable.threshold((int) r[0]) == r[1];
        table &= XpTable.levelFor(2410) == 14 && XpTable.levelFor(2411) == 15 && XpTable.levelFor(13034430) == 98
                && XpTable.levelFor(13034431) == 99 && XpTable.levelFor(XpTable.CAP_XP) == 99;
        check("PFE03-N01 XP table matches reference thresholds; level boundaries exact; cap is level 99", table, "");

        // N02 threshold: one XP short is not complete; exactly at threshold is complete (observed).
        Map<String, Object> shortBy1 = run(at(level(15), 2410, containers(kit, Map.of())));
        Map<String, Object> exact = run(at(level(15), 2411, containers(kit, Map.of())));
        check("PFE03-N02 one XP short: NOT_COMPLETE with exactly 1 remaining; at threshold: COMPLETE",
                "NOT_COMPLETE".equals(get(shortBy1, "observed", "status")) && num(get(shortBy1, "remaining", "atLeast")) == 1
                        && num(get(shortBy1, "remaining", "atMost")) == 1 && "COMPLETE".equals(get(exact, "observed", "status"))
                        && "OBSERVED_COMPLETE".equals(exact.get("reachability")), get(shortBy1, "remaining"));

        // N03 cap: target at the cap with observed cap complete; above the cap refused; level 100 refused; no overflow.
        Map<String, Object> capped = run(at(xpGoal(XpTable.CAP_XP), XpTable.CAP_XP, containers(kit, Map.of(MAPLE, 1000L))));
        Map<String, Object> above = run(at(xpGoal(XpTable.CAP_XP + 1), 0, containers(kit, Map.of())));
        Map<String, Object> virtual = run(at(level(100), 0, containers(kit, Map.of())));
        Map<String, Object> nearCap = run(at(xpGoal(XpTable.CAP_XP), XpTable.CAP_XP - 10, containers(kit, Map.of(MAPLE, 1000L))));
        check("PFE03-N03 cap: observed cap completes; target above cap and level 100 are LIMIT; projection saturates at the cap",
                "OBSERVED_COMPLETE".equals(capped.get("reachability")) && "LIMIT".equals(above.get("code")) && "LIMIT".equals(virtual.get("code"))
                        && num(get(nearCap, "projection", "confirmed", "projectedXpTenths")) == Numeric.CAP_TENTHS
                        && num(get(nearCap, "projection", "confirmed", "burns")) == 1
                        && num(get(nearCap, "projection", "confirmed", "maximumReachableXpTenths")) == Numeric.CAP_TENTHS,
                capped.get("reachability") + " " + above.get("code") + " " + get(nearCap, "projection", "confirmed"));
        Map<String, Object> overCap = run(request(level(99), cell("VERIFIED", XpTable.CAP_XP + 1), null, containers(kit, Map.of())));
        check("PFE03-N03b observed XP above the cap is CONFLICT, not completion", "CONFLICT".equals(overCap.get("reachability")), overCap.get("reachability"));

        // N04 forecast never completes; projection reaches the target.
        Map<String, Object> fc = run(at(level(15), 0, containers(new TreeMap<>(Map.of(TINDER, 1L, NORMAL, 100L)), Map.of())));
        check("PFE03-N04 projected reach is CONFIRMED_REACHABLE with observed NOT_COMPLETE; never COMPLETE from a forecast",
                "CONFIRMED_REACHABLE".equals(fc.get("reachability")) && "NOT_COMPLETE".equals(get(fc, "observed", "status"))
                        && Boolean.TRUE.equals(get(fc, "projection", "confirmed", "reachesTarget"))
                        && num(get(fc, "projection", "confirmed", "burns")) == 61, get(fc, "projection", "confirmed", "groups"));

        // N05 mixed stock with level gates: normal until oak unlocks (level 15), then oak; order and quantities.
        Map<String, Object> mixed = run(at(level(30), 0, containers(kit, Map.of(NORMAL, 100L, OAK, 300L))));
        List<?> groups = (List<?>) get(mixed, "projection", "confirmed", "groups");
        boolean gated = groups.size() == 2 && "fm:burn:normal".equals(m(groups.get(0)).get("method")) && num(m(groups.get(0)).get("quantity")) == 61
                && "fm:burn:oak".equals(m(groups.get(1)).get("method")) && num(m(groups.get(1)).get("fromLevel")) == 15
                && num(m(groups.get(1)).get("quantity")) == (13363L * 10 - 61 * 400 + 599) / 600;
        check("PFE03-N05 mixed stock: 61 normal to level 15, then oak to level 30 (grouped quantities, gate-respecting)", gated, groups);
        Map<String, Object> gatedOut = run(at(level(50), 0, containers(kit, Map.of(NORMAL, 10L, MAPLE, 500L))));
        check("PFE03-N06 maple never usable when the other stock cannot reach level 45: unusable stock reported, KNOWN_SHORTAGE",
                "KNOWN_SHORTAGE".equals(gatedOut.get("reachability")) && num(m(get(gatedOut, "projection", "confirmed", "unusableStock")).get(MAPLE)) == 500
                        && num(get(gatedOut, "projection", "confirmed", "maximumReachableXpTenths")) == 4000,
                get(gatedOut, "projection", "confirmed"));

        // N07 alternatives are per-type and each alone sufficient (and minimal).
        Map<String, Object> shortage = run(at(level(15), 0, containers(kit, Map.of(NORMAL, 20L))));
        boolean altOk = "KNOWN_SHORTAGE".equals(shortage.get("reachability"));
        for (Object o : (List<?>) shortage.get("alternatives")) {
            Map<String, Object> a = m(o);
            if (Boolean.TRUE.equals(a.get("sufficientAlone"))) {
                long q = num(a.get("additionalQuantity"));
                Map<String, Long> more = new TreeMap<>(Map.of(NORMAL, 20L));
                more.merge((String) a.get("item"), q, Long::sum);
                Map<String, Long> less = new TreeMap<>(Map.of(NORMAL, 20L));
                less.merge((String) a.get("item"), q - 1, Long::sum);
                altOk &= "CONFIRMED_REACHABLE".equals(run(at(level(15), 0, containers(kit, more))).get("reachability"))
                        && !"CONFIRMED_REACHABLE".equals(run(at(level(15), 0, containers(kit, less))).get("reachability"));
            }
        }
        boolean normalAlt = false, oakBlocked = false;
        for (Object o : (List<?>) shortage.get("alternatives")) {
            Map<String, Object> a = m(o);
            if (NORMAL.equals(a.get("item"))) normalAlt = num(a.get("additionalQuantity")) == 41;
            if (OAK.equals(a.get("item"))) oakBlocked = Boolean.FALSE.equals(a.get("sufficientAlone"));
        }
        check("PFE03-N07 shortage alternatives are per type, each alone sufficient and minimal (41 more normal; oak alone blocked by its gate)",
                altOk && normalAlt && oakBlocked, shortage.get("alternatives"));

        // N08 evidence states.
        Map<String, Object> unknown = run(request(level(15), null, null, containers(kit, Map.of(NORMAL, 100L))));
        Map<String, Object> stale = run(request(level(15), cell("STALE", 2500L), cell("STALE", 15L), containers(kit, Map.of(NORMAL, 100L))));
        check("PFE03-N08 no XP/level evidence or only stale evidence: UNKNOWN_PROGRESS, no projection, observation requested",
                "UNKNOWN_PROGRESS".equals(unknown.get("reachability")) && "UNKNOWN_PROGRESS".equals(stale.get("reachability"))
                        && !m(stale.get("projection")).containsKey("confirmed") && ((List<?>) stale.get("observe")).size() >= 2,
                stale.get("reachability") + " " + stale.get("observe"));
        Map<String, Object> contra = run(request(level(15), cell("VERIFIED", 2400L), cell("VERIFIED", 20L), containers(kit, Map.of())));
        check("PFE03-N09 contradictory XP and level: CONFLICT, no completion even though the level exceeds the target",
                "CONFLICT".equals(contra.get("reachability")) && "CONFLICT".equals(get(contra, "observed", "status"))
                        && ((Map<?, ?>) contra.get("remaining")).isEmpty(), contra.get("observed"));
        Map<String, Object> levelOnly = run(request(level(15), null, cell("VERIFIED", 15L), containers(kit, Map.of())));
        Map<String, Object> levelLow = run(request(level(15), null, cell("VERIFIED", 14L), containers(kit, Map.of(NORMAL, 100L))));
        check("PFE03-N10 observed base level completes without XP; a lower level gives a lower-bound baseline with both remaining bounds",
                "OBSERVED_COMPLETE".equals(levelOnly.get("reachability")) && "NOT_COMPLETE".equals(get(levelLow, "observed", "status"))
                        && "LEVEL_LOWER_BOUND".equals(get(levelLow, "projection", "baselineBasis"))
                        && num(get(levelLow, "remaining", "atLeast")) == 1 && num(get(levelLow, "remaining", "atMost")) == 2411 - 2107,
                get(levelLow, "remaining"));
        Map<String, Object> straddle = run(request(xpGoal(2200), null, cell("VERIFIED", 14L), containers(kit, Map.of(NORMAL, 100L))));
        Map<String, Object> partial = run(request(xpGoal(5000), cell("PARTIAL", 3000L), null, containers(kit, Map.of(NORMAL, 100L))));
        check("PFE03-N11 target inside the observed range is INDETERMINATE (not complete); PARTIAL XP gives atMost only",
                "INDETERMINATE".equals(get(straddle, "observed", "status")) && !"OBSERVED_COMPLETE".equals(straddle.get("reachability"))
                        && !m(partial.get("remaining")).containsKey("atLeast") && num(get(partial, "remaining", "atMost")) == 2000,
                get(straddle, "observed", "status") + " " + partial.get("remaining"));

        // N12 noted stock is owned but not usable, and not hidden.
        Map<String, Object> notedC = new LinkedHashMap<>();
        notedC.put("inventory", box("CURRENT", "COMPLETE", kit, Map.of()));
        notedC.put("bank", box("CURRENT", "COMPLETE", Map.of(), Map.of(NORMAL, 500L)));
        Map<String, Object> noted = run(at(level(15), 0, notedC));
        check("PFE03-N12 noted logs reported as owned (notedOwned) but not counted: KNOWN_SHORTAGE",
                "KNOWN_SHORTAGE".equals(noted.get("reachability")) && num(m(get(noted, "stock", "notedOwned")).get(NORMAL)) == 500
                        && num(get(noted, "projection", "confirmed", "burns")) == 0, noted.get("stock"));

        // N13 historical bank: conditional estimate; overlap counted once (max), never summed.
        Map<String, Object> hist = new LinkedHashMap<>();
        hist.put("inventory", box("CURRENT", "COMPLETE", new TreeMap<>(Map.of(TINDER, 1L, NORMAL, 40L)), Map.of()));
        hist.put("bank", box("HISTORICAL", "COMPLETE", Map.of(NORMAL, 50L), Map.of()));
        Map<String, Object> h = run(at(level(15), 0, hist));
        check("PFE03-N13 current 40 + historical 50 of the same log: conditional counts 50 (no double count), labelled; not confirmed",
                num(get(h, "projection", "confirmed", "burns")) == 40 && num(get(h, "projection", "conditional", "burns")) == 50
                        && ((List<?>) get(h, "projection", "conditional", "overlapNotSummed")).contains(NORMAL)
                        && "UNKNOWN_COVERAGE".equals(h.get("reachability")), get(h, "projection", "conditional"));
        Map<String, Object> hist2 = new LinkedHashMap<>();
        hist2.put("inventory", box("CURRENT", "COMPLETE", new TreeMap<>(Map.of(TINDER, 1L, NORMAL, 20L)), Map.of()));
        hist2.put("bank", box("HISTORICAL", "COMPLETE", Map.of(OAK, 200L, NORMAL, 70L), Map.of()));
        Map<String, Object> h2 = run(at(level(15), 0, hist2));
        check("PFE03-N14 target reachable only with historical bank: CONDITIONAL_REACHABLE with the units relied on",
                "CONDITIONAL_REACHABLE".equals(h2.get("reachability")) && num(m(get(h2, "projection", "conditional", "historicalUnitsRelied")).get(NORMAL)) == 50,
                h2.get("reachability") + " " + get(h2, "projection", "conditional", "historicalUnitsRelied"));

        // N15 unknown coverage vs known shortage.
        Map<String, Object> noBank = new LinkedHashMap<>();
        noBank.put("inventory", box("CURRENT", "COMPLETE", new TreeMap<>(Map.of(TINDER, 1L, NORMAL, 5L)), Map.of()));
        Map<String, Object> nb = run(at(level(15), 0, noBank));
        check("PFE03-N15 bank unobserved and stock short: UNKNOWN_COVERAGE (not a shortage) with partial-progress detail",
                "UNKNOWN_COVERAGE".equals(nb.get("reachability")) && num(get(nb, "projection", "confirmed", "burns")) == 5
                        && ((List<?>) nb.get("observe")).contains("container:bank"), nb.get("reachability"));

        // N16 tool prerequisite.
        Map<String, Object> noTool = run(at(level(15), 0, containers(Map.of(NORMAL, 100L), Map.of())));
        Map<String, Object> histTool = new LinkedHashMap<>();
        histTool.put("inventory", box("CURRENT", "COMPLETE", Map.of(NORMAL, 100L), Map.of()));
        histTool.put("bank", box("HISTORICAL", "COMPLETE", Map.of(TINDER, 1L), Map.of()));
        Map<String, Object> ht = run(at(level(15), 0, histTool));
        check("PFE03-N16 tinderbox missing: PREREQUISITE_MISSING with materials projection kept; only historical: CONDITIONAL",
                "PREREQUISITE_MISSING".equals(noTool.get("reachability")) && Boolean.TRUE.equals(get(noTool, "projection", "confirmed", "reachesTarget"))
                        && "MISSING".equals(m(((List<?>) noTool.get("prerequisites")).get(0)).get("status"))
                        && "CONDITIONAL_REACHABLE".equals(ht.get("reachability")), noTool.get("reachability") + " " + ht.get("reachability"));

        // N17 no slot/scene/withdrawal dependency: 5,000 banked logs (beyond any inventory capacity) project fine;
        // action-level fields are refused rather than silently required.
        Map<String, Object> big = run(at(level(45), 0, containers(kit, Map.of(NORMAL, 5000L))));
        Map<String, Object> scene = at(level(15), 0, containers(kit, Map.of(NORMAL, 100L)));
        m(scene.get("account")).put("scene", Map.of("status", "PLAYER_CONFIRMED"));
        check("PFE03-N17 projection needs no slots, scene or withdrawal steps; action-level account fields are refused (deferred part C)",
                "CONFIRMED_REACHABLE".equals(big.get("reachability")) && "MALFORMED".equals(run(scene).get("code")), big.get("reachability"));

        // N18 strict versioning and isolation.
        Map<String, Object> v1 = new LinkedHashMap<>(at(level(15), 0, containers(kit, Map.of())));
        v1.put("schema", "pathfinder.interface/1");
        Map<String, Object> tenths = at(Map.of("skill", "firemaking", "xpTenthsAtLeast", 24110), 0, containers(kit, Map.of()));
        Map<String, Object> other = at(Map.of("skill", "woodcutting", "baseLevel", 15), 0, containers(kit, Map.of()));
        Map<String, Object> synth = at(level(15), 0, containers(kit, Map.of()));
        synth.put("xpPrecision", "SYNTHETIC_FLOOR");
        Map<String, Object> acct1 = at(level(15), 0, containers(kit, Map.of()));
        m(acct1.get("account")).put("schema", "pathfinder.engine.account/1");
        check("PFE03-N18 strict versions: wrong schema, account/1, exact-tenths goal, other skill and non-UNKNOWN precision are refused",
                "SCHEMA".equals(run(v1).get("code")) && "SCHEMA".equals(run(acct1).get("code")) && "UNSUPPORTED_MODE".equals(run(tenths).get("code"))
                        && "UNKNOWN_SKILL".equals(run(other).get("code")) && "UNSUPPORTED_MODE".equals(run(synth).get("code")), "");
        Interface api = new Interface(EngineTests.CATALOG, Main.model(EngineTests.CATALOG, Main.catalogBytes()),
                Main.digest(Main.catalogBytes()), Main.digest(Main.modelBytes()));
        Map<String, Object> numericToV1 = new LinkedHashMap<>(at(level(15), 0, containers(kit, Map.of())));
        check("PFE03-N19 interface/1 is unchanged: it still refuses numeric messages with SCHEMA",
                "SCHEMA".equals(api.handle(numericToV1).get("code")), api.handle(numericToV1).get("code"));

        // N20 determinism.
        Map<String, Object> req = at(level(30), 100, containers(kit, Map.of(NORMAL, 70L, OAK, 90L, WILLOW, 10L)));
        check("PFE03-N20 identical requests give byte-identical responses", Json.write(run(req)).equals(Json.write(run(req))), "");

        // N21 fewest burns vs exhaustive search (all legal burn orders) on small stocks: real methods and synthetic monotone sets.
        Random rnd = new Random(20261205L);
        int cases = 0, mismatches = 0, reachable = 0, multiType = 0;
        List<String> bad = new ArrayList<>();
        for (int trial = 0; trial < 600; trial++) {
            long[] gate, xp;
            if (trial % 2 == 0) {
                gate = new long[] {0, 24110, 133630, 615120};
                xp = new long[] {400, 600, 900, 1350};
            } else {
                long g1 = 50 + rnd.nextInt(200), g2 = g1 + rnd.nextInt(300), x0 = 30 + rnd.nextInt(40);
                long x1 = x0 + rnd.nextInt(60), x2 = x1 + rnd.nextInt(80);
                gate = new long[] {0, g1, g2};
                xp = new long[] {x0, x1, x2};
            }
            long[] left = new long[gate.length];
            for (int i = 0; i < left.length; i++) left[i] = rnd.nextInt(4);
            long base = trial % 2 == 0 ? (long) rnd.nextInt(30000) * 10 : rnd.nextInt(100);
            Numeric synthetic = synthetic(gate, xp);  // aligns gate[] to real level thresholds first
            Map<String, Long> all = new TreeMap<>();
            for (int i = 0; i < left.length; i++) all.put("item:" + (9000 + i), left[i]);
            long gain = synthetic.project(base, Numeric.CAP_TENTHS, all).endTenths - base;
            // Three in four targets lie within what the stock can reach, so most cases exercise a real minimum.
            long target = base + 1 + (trial % 4 != 3 && gain > 0 ? (long) rnd.nextInt((int) gain) : rnd.nextInt(trial % 2 == 0 ? 8000 : 400));
            long brute = bruteMin(base, target, left.clone(), gate, xp, 0, Long.MAX_VALUE);
            Map<String, Long> stock = new TreeMap<>();
            for (int i = 0; i < left.length; i++) stock.put("item:" + (9000 + i), left[i]);
            Numeric.Projection p = synthetic.project(base, target, stock);
            long greedy = p.reaches ? p.burns : Long.MAX_VALUE;
            cases++;
            if (brute != Long.MAX_VALUE) reachable++;
            if (p.groups.size() > 1) multiType++;
            if (greedy != brute) { mismatches++; if (bad.size() < 3) bad.add(trial + ": brute " + brute + " greedy " + greedy); }
        }
        check("PFE03-N21 fewest-burns procedure equals exhaustive minimum on " + cases + " small-stock cases (" + reachable
                + " reachable, " + multiType + " using more than one type; real and synthetic monotone methods)", mismatches == 0 && reachable >= cases / 2, bad);
        boolean rejected = false;
        try { synthetic(new long[] {0, 100}, new long[] {500, 400}); } catch (IllegalArgumentException e) { rejected = true; }
        check("PFE03-N22 a method set whose reward decreases as the gate rises is rejected at load (procedure precondition)", rejected, "");

        System.out.println(passed + " PF-E03 numeric checks passed, " + failed + " failed.");
        if (failed > 0) System.exit(1);
    }

    /** Synthetic method set: gates in tenths are mapped to the smallest level whose threshold reaches them. */
    static Numeric synthetic(long[] gateTenths, long[] xp) {
        List<Object> rows = new ArrayList<>();
        for (int i = 0; i < xp.length; i++) {
            int level = 1;
            while (XpTable.threshold(level) * 10 < gateTenths[i]) level++;
            gateTenths[i] = XpTable.threshold(level) * 10;  // align the reference to the real gate used
            rows.add(Map.of("id", "syn:" + i, "consumes", "item:" + (9000 + i), "requiredLevel", level, "xpTenths", xp[i]));
        }
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("schema", Numeric.METHODS);
        doc.put("version", "synthetic");
        doc.put("skill", "synthetic");
        doc.put("rewardUnit", "xp-tenths");
        doc.put("tool", Map.of("item", "item:8999"));
        doc.put("methods", rows);
        return new Numeric(Json.parseObject(Json.write(doc)), "synthetic");
    }
}
