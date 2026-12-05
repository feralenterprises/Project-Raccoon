package pf;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * PF-E03-R1 regressions for the fourteen public PF-L07 directed-probe failures (dev/pathfinder-lab@492340a, gate
 * fa95fac / 966cb75) plus near-cap cases. Requests are engine-authored synthetic equivalents of the public probe shapes;
 * expectations follow the coordinator decision (engineering/queue@9e8edce) and the frozen gate, not candidate output.
 */
public final class Pfe03r1NumericTests {
    private static int passed, failed;

    private Pfe03r1NumericTests() {}

    private static void check(String id, boolean ok, Object detail) {
        if (ok) { passed++; System.out.println("PASS " + id); }
        else { failed++; System.out.println("FAIL " + id + " :: " + detail); }
    }

    static final Set<String> UNCERTAIN = Set.of("UNKNOWN", "INDETERMINATE");
    static final String NORMAL = Pfe03NumericTests.NORMAL, OAK = Pfe03NumericTests.OAK, WILLOW = Pfe03NumericTests.WILLOW,
            MAPLE = Pfe03NumericTests.MAPLE, TINDER = Pfe03NumericTests.TINDER;

    static Map<String, Object> cell(String s, Long v) { return Pfe03NumericTests.cell(s, v); }

    static Map<String, Object> v(long n) { return cell("VERIFIED", n); }

    static Map<String, Object> run(Map<String, Object> r) { return Pfe03NumericTests.run(r); }

    static Map<String, Object> m(Object o) { return Pfe03NumericTests.m(o); }

    static Object get(Map<String, Object> r, String... p) { return Pfe03NumericTests.get(r, p); }

    /** Tinderbox and the given stock in a current complete inventory; empty current complete bank. */
    static Map<String, Object> stock(long normal, long oak, long willow, long maple) {
        Map<String, Long> inv = new TreeMap<>(Map.of(TINDER, 1L));
        if (normal > 0) inv.put(NORMAL, normal);
        if (oak > 0) inv.put(OAK, oak);
        if (willow > 0) inv.put(WILLOW, willow);
        if (maple > 0) inv.put(MAPLE, maple);
        return Pfe03NumericTests.containers(inv, Map.of());
    }

    static Map<String, Object> req(Map<String, Object> goal, Map<String, Object> xp, Map<String, Object> level, Map<String, Object> containers) {
        return Pfe03NumericTests.request(goal, xp, level, containers);
    }

    static Map<String, Object> level(long l) { return Pfe03NumericTests.level(l); }

    static Map<String, Object> xpGoal(long x) { return Pfe03NumericTests.xpGoal(x); }

    static String obs(Map<String, Object> r) { return (String) get(r, "observed", "status"); }

    static boolean malformed(Map<String, Object> r) { return "ERROR".equals(r.get("type")) && "MALFORMED".equals(r.get("code")); }

    /** A valid request with a historical bank capture (revision 3 of 7) to mutate. */
    static Map<String, Object> base() {
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("inventory", Pfe03NumericTests.box("CURRENT", "COMPLETE", new TreeMap<>(Map.of(TINDER, 1L, NORMAL, 1L)), Map.of()));
        c.put("bank", Pfe03NumericTests.box("HISTORICAL", "COMPLETE", Map.of(NORMAL, 2L), Map.of()));
        return req(xpGoal(80), v(0), v(1), c);
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> at(Map<String, Object> r, String... path) {
        Object cur = r;
        for (String p : path) cur = ((Map<String, Object>) cur).get(p);
        return (Map<String, Object>) cur;
    }

    public static void main(String[] args) throws Exception {
        byte[] methods = Files.readAllBytes(Path.of("data", "numeric", "firemaking-owned-stock.json"));
        Pfe03NumericTests.planner = new Numeric(Json.parseObject(new String(methods, java.nio.charset.StandardCharsets.UTF_8)), Main.digest(methods));

        // ---- 1. completion only from the verified fact of the goal's own kind
        Map<String, Object> a = run(req(level(15), v(2411), null, stock(0, 0, 0, 0)));
        check("PFE03R1-C01 level goal, XP 2411 verified, level unobserved: not COMPLETE; reachable with zero burns",
                UNCERTAIN.contains(obs(a)) && "CONFIRMED_REACHABLE".equals(a.get("reachability"))
                        && ((Number) get(a, "projection", "confirmed", "burns")).longValue() == 0
                        && ((Number) get(a, "projection", "confirmed", "maximumReachableXpTenths")).longValue() == 24110, obs(a) + " " + a.get("reachability"));
        Map<String, Object> b = run(req(level(99), v(XpTable.CAP_XP), null, stock(0, 0, 0, 0)));
        check("PFE03R1-C02 level 99 goal, XP at the cap verified, level unobserved: not COMPLETE (no base-level COMPLETE without verified level)",
                UNCERTAIN.contains(obs(b)) && "CONFIRMED_REACHABLE".equals(b.get("reachability")), obs(b) + " " + b.get("reachability"));
        Map<String, Object> c = run(req(xpGoal(2411), null, v(15), stock(0, 0, 0, 0)));
        check("PFE03R1-C03 XP goal, base level 15 verified, XP unobserved: not COMPLETE; reachable with zero burns",
                UNCERTAIN.contains(obs(c)) && "CONFIRMED_REACHABLE".equals(c.get("reachability")), obs(c) + " " + c.get("reachability"));
        Map<String, Object> d = run(req(xpGoal(40), cell("PARTIAL", 40L), null, stock(0, 0, 0, 0)));
        check("PFE03R1-C04 XP goal met only by a PARTIAL lower bound: not COMPLETE; reachable", UNCERTAIN.contains(obs(d))
                && "CONFIRMED_REACHABLE".equals(d.get("reachability")), obs(d) + " " + d.get("reachability"));
        // retained behaviour
        Map<String, Object> below = run(req(level(15), null, v(14), stock(0, 0, 0, 0)));
        Map<String, Object> done = run(req(level(15), null, v(15), Pfe03NumericTests.containers(Map.of(), Map.of())));
        Map<String, Object> xpDone = run(req(xpGoal(2411), v(2411), null, stock(0, 0, 0, 0)));
        Map<String, Object> xpBelow = run(req(xpGoal(2411), v(2410), null, stock(0, 0, 0, 0)));
        Map<String, Object> range = run(req(level(30), v(13362), v(29), stock(1, 0, 0, 0)));
        Map<String, Object> contra = run(req(level(15), v(0), v(15), stock(0, 0, 0, 0)));
        check("PFE03R1-C05 retained: verified level below is NOT_COMPLETE; verified level met is COMPLETE even without the tool; verified XP met/below; contradiction is CONFLICT",
                "NOT_COMPLETE".equals(obs(below)) && "KNOWN_SHORTAGE".equals(below.get("reachability"))
                        && "COMPLETE".equals(obs(done)) && "OBSERVED_COMPLETE".equals(done.get("reachability"))
                        && "COMPLETE".equals(obs(xpDone)) && "NOT_COMPLETE".equals(obs(xpBelow))
                        && "NOT_COMPLETE".equals(obs(range)) && "CONFIRMED_REACHABLE".equals(range.get("reachability"))
                        && "CONFLICT".equals(contra.get("reachability")),
                obs(below) + " " + obs(done) + " " + obs(xpDone) + " " + obs(xpBelow) + " " + obs(range) + " " + contra.get("reachability"));
        Map<String, Object> stale = run(req(xpGoal(40), cell("STALE", 80L), null, stock(1, 0, 0, 0)));
        check("PFE03R1-C06 retained: stale XP is no starting point", UNCERTAIN.contains(obs(stale))
                && "UNKNOWN_PROGRESS".equals(stale.get("reachability")) && !m(stale.get("projection")).containsKey("baselineXp"), stale.get("reachability"));

        // ---- 2. strict admission
        Object[][] bad = {
            {"xp-extra-field", new String[] {"account", "skills", "firemaking", "xpObserved"}, "extra", 1L},
            {"level-extra-field", new String[] {"account", "skills", "firemaking", "level"}, "extra", Boolean.TRUE},
            {"unknown-container", new String[] {"account", "containers"}, "unadmitted", null},
            {"history-negative-revision", new String[] {"account", "containers", "bank"}, "capturedRevision", -1L},
            {"history-future-revision", new String[] {"account", "containers", "bank"}, "capturedRevision", 8L},
            {"history-string-revision", new String[] {"account", "containers", "bank"}, "capturedRevision", "3"},
            {"history-fractional-revision", new String[] {"account", "containers", "bank"}, "capturedRevision", 1.5},
            {"current-capture-metadata", new String[] {"account", "containers", "inventory"}, "capturedRevision", 3L},
        };
        for (Object[] row : bad) {
            Map<String, Object> r = Json.parseObject(Json.write(base()));
            Object value = row[3] == null ? Pfe03NumericTests.box("CURRENT", "COMPLETE", Map.of(NORMAL, 5L), Map.of()) : row[3];
            at(r, (String[]) row[1]).put((String) row[2], value);
            Map<String, Object> out = run(r);
            check("PFE03R1-S " + row[0] + " is MALFORMED (no projection, no completion)", malformed(out), out.get("type") + " " + out.get("code"));
        }
        Map<String, Object> boostExtra = Json.parseObject(Json.write(base()));
        at(boostExtra, "account", "skills", "firemaking").put("boostedLevel", Map.of("status", "VERIFIED", "value", 99, "extra", 1));
        check("PFE03R1-S boost-extra-field is MALFORMED", malformed(run(boostExtra)), run(boostExtra).get("code"));
        Map<String, Object> boostBad = Json.parseObject(Json.write(base()));
        at(boostBad, "account", "skills", "firemaking").put("boostedLevel", Map.of("status", "SOMETIMES", "value", 99));
        check("PFE03R1-S boostedLevel with an unsupported status is MALFORMED", malformed(run(boostBad)), run(boostBad).get("code"));
        // retained: valid shapes
        Map<String, Object> boost = req(xpGoal(2500), v(2400), v(14), stock(0, 1, 0, 0));
        at(boost, "account", "skills", "firemaking").put("boostedLevel", v(99));
        Map<String, Object> boosted = run(boost);
        Map<String, Object> zero = Json.parseObject(Json.write(base()));
        at(zero, "account", "containers", "bank").put("capturedRevision", 0L);
        Map<String, Object> equal = Json.parseObject(Json.write(base()));
        at(equal, "account", "containers", "bank").put("capturedRevision", 7L);
        Map<String, Object> overlap = run(base());
        check("PFE03R1-S retained: a valid boostedLevel is accepted and never unlocks oak; capture revisions 0 and = account revision accepted; overlap max-not-sum kept",
                "KNOWN_SHORTAGE".equals(boosted.get("reachability")) && "NUMERIC_PLAN_RESPONSE".equals(run(zero).get("type"))
                        && "NUMERIC_PLAN_RESPONSE".equals(run(equal).get("type"))
                        && ((List<?>) get(overlap, "projection", "conditional", "overlapNotSummed")).contains(NORMAL)
                        && ((Number) get(overlap, "projection", "conditional", "maximumReachableXpTenths")).longValue() == 800,
                boosted.get("reachability") + " " + get(overlap, "projection", "conditional"));
        Map<String, Object> worn = Json.parseObject(Json.write(base()));
        at(worn, "account", "containers").put("worn", Pfe03NumericTests.box("CURRENT", "COMPLETE", Map.of(), Map.of()));
        check("PFE03R1-S only inventory and bank are admitted (other names, even plausible ones, are MALFORMED)", malformed(run(worn)), "");

        // ---- 3. cap surplus is unused, not level-locked
        Map<String, Object> surplus = run(req(xpGoal(XpTable.CAP_XP), v(XpTable.CAP_XP), null, stock(1, 1, 1, 1)));
        check("PFE03R1-K01 at the cap: all four logs are unused surplus, none unusable",
                m(get(surplus, "projection", "confirmed", "unusableStock")).isEmpty()
                        && m(get(surplus, "projection", "confirmed", "unusedStock")).equals(Map.of(NORMAL, 1L, OAK, 1L, WILLOW, 1L, MAPLE, 1L)),
                get(surplus, "projection", "confirmed"));
        long near = XpTable.CAP_XP - 100;
        Map<String, Object> nearCap = run(req(xpGoal(XpTable.CAP_XP), v(near), null, stock(5, 0, 0, 3)));
        check("PFE03R1-K02 near the cap: one maple reaches the cap; remaining maple and normal are unused, not unusable; conservation holds",
                ((Number) get(nearCap, "projection", "confirmed", "burns")).longValue() == 1
                        && m(get(nearCap, "projection", "confirmed", "unusableStock")).isEmpty()
                        && m(get(nearCap, "projection", "confirmed", "unusedStock")).equals(Map.of(NORMAL, 5L, MAPLE, 2L))
                        && ((Number) get(nearCap, "projection", "confirmed", "maximumReachableXpTenths")).longValue() == Numeric.CAP_TENTHS,
                get(nearCap, "projection", "confirmed"));
        Map<String, Object> locked = run(req(xpGoal(40), v(0), null, stock(0, 0, 0, 7)));
        check("PFE03R1-K03 genuinely locked maple below level 45 stays unusable", m(get(locked, "projection", "confirmed", "unusableStock")).equals(Map.of(MAPLE, 7L))
                && m(get(locked, "projection", "confirmed", "unusedStock")).isEmpty(), get(locked, "projection", "confirmed"));
        Map<String, Object> mixedLock = run(req(xpGoal(XpTable.CAP_XP), v(XpTable.threshold(44)), null, stock(0, 0, 4, 2)));
        Map<String, Object> mixedReach = run(req(xpGoal(XpTable.CAP_XP), v(XpTable.threshold(45) - 200), null, stock(0, 0, 4, 2)));
        check("PFE03R1-K04 locked vs reached kept distinct: willow short of 45 leaves maple unusable; willow crossing 45 uses maple too",
                m(get(mixedLock, "projection", "confirmed", "unusableStock")).equals(Map.of(MAPLE, 2L))
                        && m(get(mixedLock, "projection", "confirmed", "unusedStock")).isEmpty()
                        && m(get(mixedReach, "projection", "confirmed", "unusableStock")).isEmpty()
                        && m(get(mixedReach, "projection", "confirmed", "unusedStock")).isEmpty()
                        && ((Number) get(mixedReach, "projection", "confirmed", "burns")).longValue() == 6,
                get(mixedLock, "projection", "confirmed") + " / " + get(mixedReach, "projection", "confirmed"));
        Map<String, Object> histCap = Json.parseObject(Json.write(base()));
        at(histCap, "account", "skills", "firemaking").put("xpObserved", v(XpTable.CAP_XP));
        at(histCap, "account", "skills", "firemaking").put("level", v(99));
        histCap.put("goal", xpGoal(XpTable.CAP_XP));
        Map<String, Object> hc = run(histCap);
        check("PFE03R1-K05 conditional tier at the cap: historical surplus is unused, not unusable",
                m(get(hc, "projection", "conditional", "unusableStock")).isEmpty()
                        && ((Number) m(get(hc, "projection", "conditional", "unusedStock")).get(NORMAL)).longValue() == 2,
                get(hc, "projection", "conditional"));

        System.out.println(passed + " PF-E03-R1 numeric checks passed, " + failed + " failed.");
        if (failed > 0) System.exit(1);
    }
}
