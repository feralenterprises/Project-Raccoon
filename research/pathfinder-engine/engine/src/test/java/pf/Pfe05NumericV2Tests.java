package pf;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * PF-E05: opt-in pathfinder.numeric/2 + pathfinder.engine.account/3 with one timed historical bank (PF-K09 option B,
 * dev/pathfinder-knowledge@2c4c194; binding decisions engineering/queue@f5dbf93). Vectors V1–V7 follow the PF-K09 table;
 * host trust (account custody, world/mode, clocks, lifecycle) is a native obligation and is not asserted here.
 */
public final class Pfe05NumericV2Tests {
    private static int passed, failed;

    private Pfe05NumericV2Tests() {}

    private static void check(String id, boolean ok, Object detail) {
        if (ok) { passed++; System.out.println("PASS " + id); }
        else { failed++; System.out.println("FAIL " + id + " :: " + detail); }
    }

    static final String NORMAL = Pfe03NumericTests.NORMAL, OAK = Pfe03NumericTests.OAK, TINDER = Pfe03NumericTests.TINDER;
    static final String T = "2026-11-30T21:04:05.123Z";
    static Numeric planner;

    static Map<String, Object> cell(String s, Long v) { return Pfe03NumericTests.cell(s, v); }

    static Map<String, Object> items(Map<String, Long> unnoted, Map<String, Long> noted) {
        Map<String, Object> out = new TreeMap<>();
        unnoted.forEach((k, n) -> out.put(k, new LinkedHashMap<>(Map.of("unnoted", n))));
        noted.forEach((k, n) -> {
            @SuppressWarnings("unchecked") Map<String, Object> q = (Map<String, Object>) out.computeIfAbsent(k, x -> new LinkedHashMap<>());
            q.put("noted", n);
        });
        return out;
    }

    static Map<String, Object> inv(String coverage, Map<String, Long> unnoted, Map<String, Long> noted) {
        Map<String, Object> b = new LinkedHashMap<>();
        b.put("scope", "CURRENT");
        b.put("coverage", coverage);
        b.put("items", items(unnoted, noted));
        return b;
    }

    static Map<String, Object> bank(String coverage, Map<String, Long> unnoted, Map<String, Long> noted, String at, String origin) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("kind", "TIMED_BANK_CAPTURE");
        p.put("capturedAtUtc", at);
        p.put("origin", origin);
        Map<String, Object> b = new LinkedHashMap<>();
        b.put("scope", "HISTORICAL");
        b.put("coverage", coverage);
        b.put("provenance", p);
        b.put("items", items(unnoted, noted));
        return b;
    }

    static Map<String, Object> bank(Map<String, Long> unnoted) { return bank("COMPLETE", unnoted, Map.of(), T, "ACCEPTED_HOST_CAPTURE"); }

    static Map<String, Object> req(Map<String, Object> goal, Map<String, Object> skill, Map<String, Object> inventory, Map<String, Object> bank) {
        Map<String, Object> containers = new LinkedHashMap<>();
        if (inventory != null) containers.put("inventory", inventory);
        if (bank != null) containers.put("bank", bank);
        Map<String, Object> account = new LinkedHashMap<>();
        account.put("schema", "pathfinder.engine.account/3");
        account.put("authority", "synthetic");
        account.put("account", "pf-e05");
        account.put("epoch", 1L);
        account.put("revision", 7L);
        account.put("skills", new LinkedHashMap<>(Map.of("firemaking", skill)));
        account.put("containers", containers);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("schema", "pathfinder.numeric/2");
        r.put("type", "NUMERIC_PLAN_REQUEST");
        r.put("requestId", "pf-e05");
        r.put("xpPrecision", "UNKNOWN");
        r.put("goal", goal);
        r.put("account", account);
        return r;
    }

    static Map<String, Object> xp0() { return new LinkedHashMap<>(Map.of("xpObserved", cell("VERIFIED", 0L))); }

    static Map<String, Object> xpGoal(long x) { return Pfe03NumericTests.xpGoal(x); }

    static Map<String, Object> run(Map<String, Object> r) {
        // Round-trip through JSON text so the planner sees wire types (Long, LinkedHashMap) exactly as in production.
        return planner.handle(Json.parseObject(Json.write(r)));
    }

    static Object get(Map<String, Object> r, String... p) { return Pfe03NumericTests.get(r, p); }

    static Object tool(Map<String, Object> r) {
        Object p = r.get("prerequisites");
        return p instanceof List && !((List<?>) p).isEmpty() ? m(((List<?>) p).get(0)).get("status") : null;
    }

    static Map<String, Object> m(Object o) { return o instanceof Map ? Pfe03NumericTests.m(o) : Map.of("absent", true); }

    static long n(Map<String, Object> r, String... p) { Object v = get(r, p); return v instanceof Number ? ((Number) v).longValue() : -1; }

    static boolean malformed(Map<String, Object> r) {
        return "ERROR".equals(r.get("type")) && "MALFORMED".equals(r.get("code")) && "pathfinder.numeric/2".equals(r.get("schema"));
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> at(Map<String, Object> r, String... path) {
        Object cur = r;
        for (String p : path) cur = ((Map<String, Object>) cur).get(p);
        return (Map<String, Object>) cur;
    }

    static Map<String, Object> copy(Map<String, Object> r) { return Json.parseObject(Json.write(r)); }

    public static void main(String[] args) throws Exception {
        byte[] methods = Files.readAllBytes(Path.of("data", "numeric", "firemaking-owned-stock.json"));
        planner = new Numeric(Json.parseObject(new String(methods, java.nio.charset.StandardCharsets.UTF_8)), Main.digest(methods));
        Map<String, Long> tinder = Map.of(TINDER, 1L);

        // V1: 80 unnoted logs only in a timed bank; no current logs.
        Map<String, Object> v1 = run(req(xpGoal(3200), xp0(), inv("COMPLETE", tinder, Map.of()), bank(Map.of(NORMAL, 80L))));
        check("PFE05-V1 bank-only 80 logs: conditional up to 80, confirmed zero, CONDITIONAL_REACHABLE with a current tool",
                "pathfinder.numeric/2".equals(v1.get("schema")) && "CONDITIONAL_REACHABLE".equals(v1.get("reachability"))
                        && n(v1, "projection", "confirmed", "maximumReachableXpTenths") == 0
                        && n(v1, "projection", "conditional", "maximumReachableXpTenths") == 32000
                        && m(get(v1, "projection", "conditional", "historicalUnitsRelied")).equals(Map.of(NORMAL, 80L)), v1);
        Map<String, Object> v1b = run(req(xpGoal(3200), xp0(), inv("COMPLETE", Map.of(), Map.of()), bank(Map.of(NORMAL, 80L))));
        check("PFE05-V1b no current tool proof: tool UNKNOWN limits the result to UNKNOWN_COVERAGE",
                "UNKNOWN".equals(tool(v1b)) && "UNKNOWN_COVERAGE".equals(v1b.get("reachability")), v1b.get("reachability"));
        Map<String, Object> v1c = req(xpGoal(3200), xp0(), inv("COMPLETE", tinder, Map.of()), bank(Map.of(NORMAL, 80L)));
        v1c.put("schema", "pathfinder.numeric/1");
        at(v1c, "account").put("schema", "pathfinder.engine.account/2");
        Map<String, Object> v1cOut = run(v1c);
        check("PFE05-V1c numeric/1 still refuses a timed bank without a genuine capture revision (MALFORMED, numeric/1 schema)",
                "MALFORMED".equals(v1cOut.get("code")) && "pathfinder.numeric/1".equals(v1cOut.get("schema")), v1cOut);

        // V2: withdrawal leaves 30 current; older bank shows 80 of the same unnoted item.
        Map<String, Object> v2 = run(req(xpGoal(3200), xp0(), inv("COMPLETE", Map.of(TINDER, 1L, NORMAL, 30L), Map.of()), bank(Map.of(NORMAL, 80L))));
        check("PFE05-V2 current 30 + bank 80 same item: confirmed 30, conditional max 80 (not 110), 50 historical relied",
                n(v2, "projection", "confirmed", "maximumReachableXpTenths") == 12000
                        && n(v2, "projection", "conditional", "maximumReachableXpTenths") == 32000
                        && m(get(v2, "projection", "conditional", "historicalUnitsRelied")).equals(Map.of(NORMAL, 50L))
                        && List.of(NORMAL).equals(get(v2, "projection", "conditional", "overlapNotSummed")), get(v2, "projection"));

        // V3: mixed forms with unresolved lineage.
        Map<String, Object> v3 = run(req(xpGoal(3200), xp0(), inv("COMPLETE", Map.of(TINDER, 1L, NORMAL, 30L), Map.of(NORMAL, 20L)),
                bank("COMPLETE", Map.of(NORMAL, 80L), Map.of(NORMAL, 10L), T, "ACCEPTED_HOST_CAPTURE")));
        check("PFE05-V3 mixed forms: current 30 usable and 20 noted kept; historical group excluded; no historical notes added",
                n(v3, "projection", "conditional", "maximumReachableXpTenths") == 12000
                        && m(get(v3, "stock", "notedOwned")).equals(Map.of(NORMAL, 20L))
                        && m(get(v3, "stock", "historicalNoted")).isEmpty()
                        && m(get(v3, "stock", "usableHistorical")).isEmpty()
                        && List.of(Map.of("item", NORMAL, "reason", "MIXED_FORM_OVERLAP")).equals(get(v3, "stock", "historicalExcluded")),
                get(v3, "stock"));
        Map<String, Object> v3h = run(req(xpGoal(3200), xp0(), inv("COMPLETE", Map.of(TINDER, 1L, NORMAL, 30L), Map.of()),
                bank("COMPLETE", Map.of(NORMAL, 80L), Map.of(NORMAL, 5L), T, "ACCEPTED_HOST_CAPTURE")));
        Map<String, Object> v3c = run(req(xpGoal(3200), xp0(), inv("COMPLETE", Map.of(TINDER, 1L, NORMAL, 30L), Map.of(NORMAL, 5L)), bank(Map.of(NORMAL, 80L))));
        Map<String, Object> v3o = run(req(xpGoal(3200), xp0(), inv("COMPLETE", Map.of(TINDER, 1L, NORMAL, 30L), Map.of()),
                bank("COMPLETE", Map.of(OAK, 4L), Map.of(OAK, 6L), T, "ACCEPTED_HOST_CAPTURE")));
        check("PFE05-V3b noted units on either side suppress the overlapping historical group; a non-overlapping item keeps its historical notes separately",
                n(v3h, "projection", "conditional", "maximumReachableXpTenths") == 12000 && n(v3c, "projection", "conditional", "maximumReachableXpTenths") == 12000
                        && m(get(v3c, "stock", "notedOwned")).equals(Map.of(NORMAL, 5L))
                        && m(get(v3o, "stock", "historicalNoted")).equals(Map.of(OAK, 6L)) && m(get(v3o, "stock", "notedOwned")).isEmpty()
                        && m(get(v3o, "stock", "usableHistorical")).equals(Map.of(OAK, 4L)),
                get(v3h, "stock") + " / " + get(v3o, "stock"));

        // V4: one selected bank view; partial uses its verified positives only.
        Map<String, Object> v4p = run(req(xpGoal(3200), xp0(), inv("COMPLETE", tinder, Map.of()),
                bank("PARTIAL", Map.of(NORMAL, 20L), Map.of(), T, "ACCEPTED_HOST_CAPTURE")));
        boolean dupRejected;
        try {
            Json.parseObject("{\"bank\":{},\"bank\":{}}");
            dupRejected = false;
        } catch (IllegalArgumentException e) { dupRejected = true; }
        check("PFE05-V4 partial bank 20: HISTORICAL_PARTIAL coverage, conditional 20, never totals with another view (one bank key only)",
                "HISTORICAL_PARTIAL".equals(get(v4p, "stock", "coverage", "bank")) && n(v4p, "projection", "conditional", "maximumReachableXpTenths") == 8000
                        && "UNKNOWN_COVERAGE".equals(v4p.get("reachability")) && dupRejected, get(v4p, "stock"));

        // V5: rebind / hop: new fence, same capture -> same estimate with the original time; no new witness.
        Map<String, Object> hop = req(xpGoal(3200), xp0(), inv("COMPLETE", tinder, Map.of()), bank(Map.of(NORMAL, 80L)));
        at(hop, "account").put("epoch", 2L);
        at(hop, "account").put("revision", 1L);
        Map<String, Object> v5 = run(hop);
        check("PFE05-V5 hop/rebind: fence echoes the new epoch/revision; estimate and original capture time unchanged (no revision-derived freshness)",
                n(v5, "fence", "epoch") == 2 && n(v5, "fence", "revision") == 1 && get(v5, "projection").equals(get(v1, "projection"))
                        && T.equals(get(v5, "stock", "historicalSource", "capturedAtUtc")), get(v5, "fence"));

        // V6: same-account restore origin; original time preserved byte-for-byte.
        String restoredAt = "2026-11-02T08:00:00Z";
        Map<String, Object> v6 = run(req(xpGoal(3200), xp0(), inv("COMPLETE", tinder, Map.of()),
                bank("COMPLETE", Map.of(NORMAL, 80L), Map.of(), restoredAt, "SAME_ACCOUNT_STORE_RESTORE")));
        check("PFE05-V6 restore origin admitted as a conditional estimate only, with original time and origin reported",
                Map.of("container", "bank", "kind", "TIMED_BANK_CAPTURE", "capturedAtUtc", restoredAt, "origin", "SAME_ACCOUNT_STORE_RESTORE", "coverage", "COMPLETE")
                        .equals(get(v6, "stock", "historicalSource"))
                        && "CONDITIONAL_REACHABLE".equals(v6.get("reachability")) && n(v6, "projection", "confirmed", "maximumReachableXpTenths") == 0, get(v6, "stock"));

        // V7: omitted bank (host disqualified it) keeps unknown coverage; malformed wire time is rejected.
        Map<String, Object> v7 = run(req(xpGoal(3200), xp0(), inv("COMPLETE", Map.of(TINDER, 1L, NORMAL, 2L), Map.of()), null));
        check("PFE05-V7 omitted bank: UNKNOWN_COVERAGE (never KNOWN_SHORTAGE from inventory alone), bank listed to observe",
                "UNKNOWN_COVERAGE".equals(v7.get("reachability")) && "UNKNOWN".equals(get(v7, "stock", "coverage", "bank"))
                        && v7.get("observe") instanceof List && ((List<?>) v7.get("observe")).contains("container:bank") && !m(v7.get("stock")).containsKey("historicalSource"), v7.get("reachability"));
        Map<String, Object> v7b = run(req(xpGoal(3200), xp0(), inv("COMPLETE", Map.of(TINDER, 1L, NORMAL, 2L), Map.of()), bank(Map.of())));
        check("PFE05-V7b complete historical bank with no logs still never proves current absence: UNKNOWN_COVERAGE",
                "UNKNOWN_COVERAGE".equals(v7b.get("reachability")), v7b.get("reachability"));

        // Strict admission for the timed variant.
        Object[][] badTimes = {{"no zone", "2026-11-30T21:04:05"}, {"nonzero offset (PF-E05-R1 migration: +00:00 is now admitted)", "2026-11-30T21:04:05+01:00"}, {"month 13", "2026-13-01T00:00:00Z"},
            {"Feb 30", "2026-02-30T00:00:00Z"}, {"space", "2026-11-30 21:04:05Z"}, {"blank", ""}, {"number", 1764536645L},
            {"10 fraction digits", "2026-11-30T21:04:05.1234567891Z"}, {"signed year", "+2026-11-30T21:04:05Z"}, {"no seconds", "2026-11-30T21:04Z"},
            {"hour 24", "2026-11-30T24:00:00Z"}, {"lowercase z", "2026-11-30T21:04:05z"}};
        Map<String, Object> good = req(xpGoal(3200), xp0(), inv("COMPLETE", tinder, Map.of()), bank(Map.of(NORMAL, 80L)));
        for (Object[] bt : badTimes) {
            Map<String, Object> r = copy(good);
            at(r, "account", "containers", "bank", "provenance").put("capturedAtUtc", bt[1]);
            Map<String, Object> out = run(r);
            check("PFE05-T capturedAtUtc " + bt[0] + " is MALFORMED", malformed(out), out.get("code") + " " + out.get("schema"));
        }
        Object[][] bad = {
            {"origin LIVE", new String[] {"account", "containers", "bank", "provenance"}, "origin", "LIVE"},
            {"kind BANK", new String[] {"account", "containers", "bank", "provenance"}, "kind", "BANK"},
            {"provenance extra field", new String[] {"account", "containers", "bank", "provenance"}, "sourceToken", "x"},
            {"bank extra field", new String[] {"account", "containers", "bank"}, "world", 301L},
            {"capturedRevision on timed bank", new String[] {"account", "containers", "bank"}, "capturedRevision", 3L},
            {"current bank", new String[] {"account", "containers", "bank"}, "scope", "CURRENT"},
            {"historical inventory", new String[] {"account", "containers", "inventory"}, "scope", "HISTORICAL"},
            {"inventory provenance", new String[] {"account", "containers", "inventory"}, "provenance", Map.of("kind", "TIMED_BANK_CAPTURE")},
            {"bank coverage UNKNOWN", new String[] {"account", "containers", "bank"}, "coverage", "UNKNOWN"},
            {"unknown container", new String[] {"account", "containers"}, "worn", Map.of("scope", "CURRENT", "coverage", "COMPLETE", "items", Map.of())},
            {"cell extra field", new String[] {"account", "skills", "firemaking", "xpObserved"}, "extra", 1L},
            {"item extra field", new String[] {"account", "containers", "bank", "items", NORMAL}, "extra", 1L},
        };
        for (Object[] row : bad) {
            Map<String, Object> r = copy(good);
            at(r, (String[]) row[1]).put((String) row[2], row[3]);
            Map<String, Object> out = run(r);
            check("PFE05-S " + row[0] + " is MALFORMED (numeric/2 schema, no projection)", malformed(out), out.get("code") + " " + out.get("message"));
        }
        Map<String, Object> noProv = copy(good);
        at(noProv, "account", "containers", "bank").remove("provenance");
        Map<String, Object> noOrigin = copy(good);
        at(noOrigin, "account", "containers", "bank", "provenance").remove("origin");
        check("PFE05-S missing provenance or origin is MALFORMED", malformed(run(noProv)) && malformed(run(noOrigin)), run(noProv).get("message"));
        Map<String, Object> mix1 = copy(good);
        at(mix1, "account").put("schema", "pathfinder.engine.account/2");
        Map<String, Object> mix2 = copy(good);
        mix2.put("schema", "pathfinder.numeric/1");
        Map<String, Object> m1 = run(mix1), m2 = run(mix2);
        check("PFE05-S version pairing: numeric/2 needs account/3 (SCHEMA, numeric/2); numeric/1 with account/3 is SCHEMA under numeric/1",
                "SCHEMA".equals(m1.get("code")) && "pathfinder.numeric/2".equals(m1.get("schema"))
                        && "SCHEMA".equals(m2.get("code")) && "pathfinder.numeric/1".equals(m2.get("schema")), m1 + " / " + m2);

        // Tool and completion semantics on the v2 path.
        Map<String, Object> ht = run(req(xpGoal(80), xp0(), inv("COMPLETE", Map.of(NORMAL, 2L), Map.of()), bank(Map.of(TINDER, 1L))));
        Map<String, Object> hnt = run(req(xpGoal(80), xp0(), inv("COMPLETE", Map.of(NORMAL, 2L), Map.of()),
                bank("COMPLETE", Map.of(), Map.of(TINDER, 1L), T, "ACCEPTED_HOST_CAPTURE")));
        check("PFE05-K01 historical tinderbox is HISTORICAL_ONLY (CONDITIONAL_REACHABLE, never CONFIRMED); a historical noted tinderbox proves nothing",
                "HISTORICAL_ONLY".equals(tool(ht)) && "CONDITIONAL_REACHABLE".equals(ht.get("reachability"))
                        && "UNKNOWN".equals(tool(hnt)), ht.get("reachability") + " " + hnt.get("reachability"));
        Map<String, Object> lvl = new LinkedHashMap<>(Map.of("xpObserved", cell("VERIFIED", 2411L)));
        Map<String, Object> cross = run(req(Pfe03NumericTests.level(15), lvl, inv("COMPLETE", tinder, Map.of()), bank(Map.of(NORMAL, 1L))));
        Map<String, Object> same = run(req(Pfe03NumericTests.level(15), new LinkedHashMap<>(Map.of("level", cell("VERIFIED", 15L))), inv("COMPLETE", Map.of(), Map.of()), null));
        Map<String, Object> conflict = run(req(Pfe03NumericTests.level(15),
                new LinkedHashMap<>(Map.of("xpObserved", cell("VERIFIED", 0L), "level", cell("VERIFIED", 15L))), inv("COMPLETE", tinder, Map.of()), bank(Map.of(NORMAL, 1L))));
        check("PFE05-K02 same-kind completion and conflict unchanged on numeric/2",
                "INDETERMINATE".equals(get(cross, "observed", "status")) && "CONFIRMED_REACHABLE".equals(cross.get("reachability"))
                        && "COMPLETE".equals(get(same, "observed", "status")) && "OBSERVED_COMPLETE".equals(same.get("reachability"))
                        && "CONFLICT".equals(conflict.get("reachability")) && !m(conflict.get("projection")).containsKey("conditional"),
                cross.get("reachability") + " " + same.get("reachability") + " " + conflict.get("reachability"));
        Map<String, Object> cap = run(req(xpGoal(XpTable.CAP_XP), new LinkedHashMap<>(Map.of("xpObserved", cell("VERIFIED", XpTable.CAP_XP))),
                inv("COMPLETE", tinder, Map.of()), bank(Map.of(NORMAL, 3L))));
        check("PFE05-K03 cap: historical surplus is unused, not unusable, in the conditional tier",
                m(get(cap, "projection", "conditional", "unusableStock")).isEmpty()
                        && m(get(cap, "projection", "conditional", "unusedStock")).equals(Map.of(NORMAL, 3L)), get(cap, "projection", "conditional"));
        Map<String, Object> label = run(good);
        check("PFE05-K04 the conditional tier is labelled an estimate, never a guaranteed lower bound or current stock; engine pf-e05",
                "CONDITIONAL_ESTIMATE".equals(get(label, "projection", "conditional", "basis"))
                        && "pf-e05".equals(get(label, "knowledge", "engine")) && String.valueOf(get(label, "projection", "note")).contains("not a guaranteed lower bound"),
                get(label, "projection", "note"));
        check("PFE05-K05 deterministic output", Json.write(run(good)).equals(Json.write(run(good))), "");

        System.out.println(passed + " PF-E05 numeric/2 checks passed, " + failed + " failed.");
        if (failed > 0) System.exit(1);
    }
}
