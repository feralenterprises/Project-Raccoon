package pf;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * ENGINE-003 observed-ledger regressions. Receipts in the closed-loop checks are built by the test-side Audit
 * interpreter (which does not call Ledger or Planner state code), so Ledger is validated against an independent
 * model of the same catalog transition.
 */
public final class LedgerTests {
    static final Ledger LEDGER = new Ledger(EngineTests.CATALOG);
    private static int passed, failed;

    private LedgerTests() {}

    private static void check(String id, boolean ok, Object detail) {
        if (ok) { passed++; System.out.println("PASS " + id); }
        else { failed++; System.out.println("FAIL " + id + " :: " + detail); }
    }

    static Map<String, Long> m(Object... kv) {
        Map<String, Long> r = new TreeMap<>();
        for (int i = 0; i < kv.length; i += 2) r.put((String) kv[i], ((Number) kv[i + 1]).longValue());
        return r;
    }

    /** An honest observer: before balances come from the frame, after = before - consumed + rewards. */
    static Map<String, Object> receipt(Map<String, Object> frame, String action, String attempt, boolean success,
                                       Map<String, Long> consumed, Map<String, Long> rewards) {
        Snapshot s = new Snapshot(frame);
        Snapshot d = s.withDerived(EngineTests.CATALOG.derivedIncomplete(s));
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("schema", Ledger.RECEIPT);
        r.put("source", "OBSERVED");
        r.put("authority", s.authority);
        r.put("account", s.account);
        r.put("epoch", s.epoch);
        r.put("baseRevision", s.revision);
        r.put("actionId", action);
        r.put("attemptId", attempt);
        r.put("outcome", success ? "SUCCEEDED" : "FAILED");
        if (!success) r.put("failureReason", "observed failure (fixture)");
        Map<String, Object> before = new TreeMap<>(), after = new TreeMap<>();
        Set<String> touched = new java.util.TreeSet<>(consumed.keySet());
        touched.addAll(rewards.keySet());
        for (String k : touched) {
            long b = d.read(k).lower;
            long a = b - consumed.getOrDefault(k, 0L) + rewards.getOrDefault(k, 0L);
            if (k.startsWith("xp:")) a = Math.min(a, 200_000_000L);
            before.put(k, b);
            after.put(k, a);
        }
        r.put("consumed", new TreeMap<>(consumed));
        r.put("rewards", new TreeMap<>(rewards));
        r.put("observedBefore", before);
        r.put("observedAfter", after);
        return r;
    }

    static Ledger.Decision apply(Map<String, Object> frame, Map<String, Object> receipt) {
        return LEDGER.apply(Json.parseObject(Json.write(frame)), Json.parseObject(Json.write(receipt)));
    }

    static Snapshot.Quantity q(Map<String, Object> frame, String key) { return new Snapshot(frame).read(key); }

    static Map<String, Object> started() {
        Map<String, Object> f = Engine003PlannerTests.sim006StartFrame("MEMBERS", 32);
        f.put("world", EngineTests.verified("MEMBERS"));
        return f;
    }

    /** Independent receipt for a planned step from the test-side Audit interpreter. */
    static Map<String, Object> auditReceipt(Map<String, Object> frame, Planner.Step step, String attempt) {
        Snapshot s = new Snapshot(frame);
        Audit oracle = new Audit(s.withDerived(EngineTests.CATALOG.derivedIncomplete(s)));
        oracle.apply(step, true);
        Map<String, Object> r = receipt(frame, step.action.id, attempt, true, step.spend, step.forecast);
        if (step.action.batch) {
            String out = step.action.grants.keySet().iterator().next();
            r.put("units", step.forecast.get(out) / step.action.grants.get(out));
        }
        Map<String, Long> after = new TreeMap<>();
        Catalog.object(r.get("observedAfter")).forEach((k, v) -> after.put(k, (Long) v));
        after.forEach((k, v) -> {
            if (oracle.value(k) != v) throw new AssertionError("independent Audit disagrees on " + k + ": " + oracle.value(k) + " vs " + v);
        });
        return r;
    }

    static final class Loop { boolean complete; int turns, duplicates; String stop; }

    static Loop closedLoop(Map<String, Object> start, String goal, int cap) {
        Map<String, Object> frame = Json.parseObject(Json.write(start));
        Loop loop = new Loop();
        Set<String> seen = new HashSet<>();
        for (int turn = 0; turn < cap; turn++) {
            Planner.Result plan = EngineTests.plan(frame, goal);
            if (plan.status == Planner.Status.COMPLETE) { loop.complete = true; loop.turns = turn; return loop; }
            if (plan.steps.isEmpty()) { loop.stop = plan.status + " " + plan.reasons; loop.turns = turn; return loop; }
            Planner.Step step = plan.steps.get(0);
            // Repetition = same action with the same observations (D6), not merely a repeated action ID.
            String key = Json.write(Ledger.canonical(frame.get("facts"))) + Json.write(Ledger.canonical(frame.get("containers"))) + step.action.id;
            if (!seen.add(key)) { loop.stop = "repeated without progress " + step.action.id; return loop; }
            Map<String, Object> r = auditReceipt(frame, step, "t" + turn);
            Ledger.Decision d = apply(frame, r);
            if (d.verdict != Ledger.Verdict.ACCEPTED) { loop.stop = d.verdict + " " + d.reason; loop.turns = turn; return loop; }
            Ledger.Decision again = apply(d.frame, r);
            if (again.verdict == Ledger.Verdict.DUPLICATE && Json.write(again.frame).equals(Json.write(d.frame))) loop.duplicates++;
            frame = d.frame;
        }
        loop.stop = "turn cap";
        return loop;
    }

    public static void main(String[] args) throws Exception {
        // L01 exact success: stage award, revision fence, receipt log.
        Map<String, Object> f = started();
        Ledger.Decision ok = apply(f, receipt(f, "ds1:start", "a1", true, m(), m("stage:ds1:start", 1)));
        check("E3-L01 verified start receipt accepted", ok.verdict == Ledger.Verdict.ACCEPTED
                && q(ok.frame, "stage:ds1:start").exact && q(ok.frame, "stage:ds1:start").lower == 1
                && ((Number) ok.frame.get("revision")).longValue() == 2, ok.reason);
        // L02 duplicate receipt: no second award; conflicting reuse refused.
        Ledger.Decision dup = apply(ok.frame, receipt(f, "ds1:start", "a1", true, m(), m("stage:ds1:start", 1)));
        check("E3-L02 identical duplicate is DUPLICATE with unchanged frame", dup.verdict == Ledger.Verdict.DUPLICATE
                && Json.write(dup.frame).equals(Json.write(ok.frame)), dup.reason);
        Map<String, Object> altered = receipt(f, "ds1:start", "a1", false, m(), m());
        check("E3-L02b reused attempt ID with different content is REJECTED", apply(ok.frame, altered).verdict == Ledger.Verdict.REJECTED, "");
        // L03 one-time milestone cannot be awarded twice under a new attempt ID.
        Ledger.Decision twice = apply(ok.frame, receipt(ok.frame, "ds1:start", "a2", true, m(), m("stage:ds1:start", 1)));
        check("E3-L03 completed milestone cannot be re-awarded", twice.verdict == Ledger.Verdict.REJECTED, twice.reason);
        // E3-L03b (mutation M14): an attempt at an already-complete one-time milestone is invalid even without a reward.
        Ledger.Decision retry = apply(ok.frame, receipt(ok.frame, "ds1:start", "a3", false, m(), m()));
        check("E3-L03b failed attempt at a completed milestone rejected", retry.verdict == Ledger.Verdict.REJECTED
                && retry.reason.contains("already complete"), retry.reason);
        // L04 overdraw protection (items and GP).
        Map<String, Object> ship = EngineTests.read("unknown-membership-preferred");
        // PF-E02 migration (meaning unchanged): ds1:ship is now the hull repair (the 2,000 GP purchase is ds1:buy-ship),
        // so the frame has the ship bought and the repair consumes planks and nails only.
        for (String s : List.of("start", "melzar", "lozar", "ship-bought")) EngineTests.fact(ship, "stage:ds1:" + s, 1);
        EngineTests.fact(ship, "state:ds1:hull-patches", 0);  // PF-E02-R1 migration: observed, no patch applied yet
        EngineTests.items(ship, "bank", "COMPLETE", m("item:995", 15000, "item:960", 3, "item:1539", 10, "item:2347", 1));
        Map<String, Object> over = receipt(ship, "ds1:ship", "s1", true, m("item:960", 3, "item:1539", 90), m("stage:ds1:ship", 1, "state:ds1:hull-patches", 3));
        Ledger.Decision od = apply(ship, over);
        check("E3-L04 item overdraw rejected (90 nails, 10 held)", od.verdict == Ledger.Verdict.REJECTED && od.reason.contains("overdraw item:1539"), od.reason);
        Map<String, Object> poor = EngineTests.read("unknown-membership-preferred");
        EngineTests.fact(poor, "stage:ds1:start", 1);
        EngineTests.fact(poor, "gp", 500);
        EngineTests.items(poor, "bank", "COMPLETE", m("item:995", 500));
        Ledger.Decision gpo = apply(poor, receipt(poor, "opt:lozar-pay", "p1", true, m("gp", 10000), m("stage:ds1:lozar", 1)));
        check("E3-L04b GP overdraw rejected (10,000 of 500)", gpo.verdict == Ledger.Verdict.REJECTED && gpo.reason.contains("overdraw gp"), gpo.reason);
        // L05 reward identity is exact for fixed actions.
        Ledger.Decision greedy = apply(f, receipt(f, "ds1:start", "g1", true, m(), m("stage:ds1:start", 1, "qp", 5)));
        check("E3-L05 extra reward on fixed action rejected", greedy.verdict == Ledger.Verdict.REJECTED, greedy.reason);
        // L06 failed action: no reward, reason required, consumption (depletion) applied, replan re-sources.
        Ledger.Decision failReward = apply(f, receipt(f, "ds1:start", "f1", false, m(), m("stage:ds1:start", 1)));
        check("E3-L06 failed action cannot award", failReward.verdict == Ledger.Verdict.REJECTED, failReward.reason);
        Map<String, Object> noReason = receipt(f, "ds1:start", "f2", false, m(), m());
        noReason.remove("failureReason");
        check("E3-L06b failed receipt without reason rejected", apply(f, noReason).verdict == Ledger.Verdict.REJECTED, "");
        Map<String, Object> depl = EngineTests.read("unknown-membership-preferred");
        for (String s : List.of("start", "melzar", "lozar", "ship-bought")) EngineTests.fact(depl, "stage:ds1:" + s, 1);  // PF-E02 migration
        EngineTests.fact(depl, "state:ds1:hull-patches", 0);  // PF-E02-R1 migration: observed, no patch applied yet
        EngineTests.items(depl, "bank", "COMPLETE", m("item:995", 15000, "item:960", 3, "item:1539", 90, "item:2347", 1,
                "item:1791", 1, "item:1907", 1, "item:301", 1, "item:950", 1, "item:1540", 1));
        Planner.Result beforeFail = EngineTests.plan(depl, EngineTests.DS1);
        Ledger.Decision broke = apply(depl, receipt(depl, "ds1:ship", "r1", false, m("item:1539", 30), m()));
        Planner.Result afterFail = broke.frame == null ? null : EngineTests.plan(broke.frame, EngineTests.DS1);
        List<String> afterIds = afterFail == null ? List.of() : EngineTests.ids(afterFail);
        int shipAt = afterIds.indexOf("ds1:ship");
        boolean resourced = shipAt < 0 || afterIds.subList(0, shipAt).stream().anyMatch(id -> id.startsWith("opt:nails"));
        check("E3-L06c failed repair depletes 30 nails; no stage; replan re-sources nails before the ship",
                broke.verdict == Ledger.Verdict.ACCEPTED && q(broke.frame, "item:1539").lower == 60
                        && q(broke.frame, "stage:ds1:ship").lower == 0 && EngineTests.ids(beforeFail).contains("ds1:ship")
                        && resourced && !afterIds.equals(EngineTests.ids(beforeFail)),
                List.of(broke.reason, EngineTests.ids(beforeFail), afterIds, afterFail == null ? "" : afterFail.reasons));
        if (afterFail != null && !afterFail.steps.isEmpty() && afterFail.basis == Planner.Basis.ROUTE)
            Audit.verify(new Snapshot(broke.frame).withDerived(EngineTests.CATALOG.derivedIncomplete(new Snapshot(broke.frame))), afterFail);
        Ledger.Decision overFail = apply(depl, receipt(depl, "ds1:ship", "r2", false, m("item:1539", 91), m()));
        check("E3-L06d failure cannot consume more than the action uses", overFail.verdict == Ledger.Verdict.REJECTED, overFail.reason);
        // L07 changed account evidence: before balance disagrees with the frame. PF-E02 migration (meaning unchanged): the
        // GP-spending ship action is now ds1:buy-ship, observed on a frame where the ship is not yet bought.
        EngineTests.fact(depl, "stage:ds1:ship-bought", 0);
        Map<String, Object> drift = receipt(depl, "ds1:buy-ship", "c1", true, m("gp", 2000), m("stage:ds1:ship-bought", 1));
        Catalog.object(drift.get("observedBefore")).put("gp", 9000L);
        Catalog.object(drift.get("observedAfter")).put("gp", 7000L);
        Ledger.Decision changed = apply(depl, drift);
        check("E3-L07 changed GP evidence returns EVIDENCE_CHANGED and no frame", changed.verdict == Ledger.Verdict.EVIDENCE_CHANGED && changed.frame == null, changed.reason);
        // L07b recovery: a new observed frame (higher revision) with the real balance is planned and accepted.
        Map<String, Object> reobserved = Json.parseObject(Json.write(depl));
        reobserved.put("revision", 2);
        EngineTests.fact(reobserved, "gp", 9000);
        EngineTests.items(reobserved, "bank", "COMPLETE", m("item:995", 9000, "item:960", 3, "item:1539", 90, "item:2347", 1,
                "item:1791", 1, "item:1907", 1, "item:301", 1, "item:950", 1, "item:1540", 1));
        Ledger.Decision resumed = apply(reobserved, receipt(reobserved, "ds1:buy-ship", "c2", true, m("gp", 2000), m("stage:ds1:ship-bought", 1)));
        check("E3-L07b recovery after re-observation is accepted with exact balances", resumed.verdict == Ledger.Verdict.ACCEPTED
                && q(resumed.frame, "gp").lower == 7000 && q(resumed.frame, "item:995").lower == 7000
                && q(resumed.frame, "stage:ds1:ship-bought").lower == 1 && q(resumed.frame, "item:1539").lower == 90, resumed.reason);
        // L08 fences: stale revision, foreign authority, epoch.
        Map<String, Object> stale = receipt(f, "ds1:start", "x1", true, m(), m("stage:ds1:start", 1));
        Map<String, Object> newer = Json.parseObject(Json.write(f));
        newer.put("revision", 5);
        check("E3-L08 stale base revision is EVIDENCE_CHANGED", apply(newer, stale).verdict == Ledger.Verdict.EVIDENCE_CHANGED, "");
        Map<String, Object> foreign = receipt(f, "ds1:start", "x2", true, m(), m("stage:ds1:start", 1));
        foreign.put("authority", "someone-else");
        check("E3-L08b foreign authority rejected", apply(f, foreign).verdict == Ledger.Verdict.REJECTED, "");
        Map<String, Object> epoch = receipt(f, "ds1:start", "x3", true, m(), m("stage:ds1:start", 1));
        epoch.put("epoch", 7L);
        check("E3-L08c epoch mismatch rejected", apply(f, epoch).verdict == Ledger.Verdict.REJECTED, "");
        // L09 unknown immediate requirement.
        Map<String, Object> noQp = started();
        EngineTests.facts(noQp).put("qp", Map.of("status", "UNKNOWN"));
        Ledger.Decision unk = apply(noQp, receipt(noQp, "ds1:start", "u1", true, m(), m("stage:ds1:start", 1)));
        check("E3-L09 unknown immediate requirement returns NEEDS_EVIDENCE", unk.verdict == Ledger.Verdict.NEEDS_EVIDENCE, unk.reason);
        Ledger.Decision unmet = apply(Engine003PlannerTests.sim006StartFrame("MEMBERS", 31),
                receipt(Engine003PlannerTests.sim006StartFrame("MEMBERS", 31), "ds1:start", "u2", true, m(), m("stage:ds1:start", 1)));
        check("E3-L09b unmet immediate requirement rejected", unmet.verdict == Ledger.Verdict.REJECTED, unmet.reason);
        // L10 forecasts cannot enter the observed ledger.
        Map<String, Object> forecast = receipt(f, "ds1:start", "z1", true, m(), m("stage:ds1:start", 1));
        forecast.put("source", "FORECAST");
        check("E3-L10 FORECAST source rejected", apply(f, forecast).verdict == Ledger.Verdict.REJECTED, "");
        Map<String, Object> smuggled = receipt(f, "ds1:start", "z2", true, m(), m("stage:ds1:start", 1));
        smuggled.put("forecastOnly", Map.of("qp", 2));
        check("E3-L10b plan fields in a receipt rejected", apply(f, smuggled).verdict == Ledger.Verdict.REJECTED, "");
        Map<String, Object> planAsReceipt = EngineTests.plan(f, EngineTests.DS1).json();
        check("E3-L10c a plan response is not a receipt", LEDGER.apply(f, planAsReceipt).verdict == Ledger.Verdict.REJECTED, "");
        Map<String, Object> planned = Json.parseObject(Json.write(f));
        EngineTests.plan(planned, EngineTests.DS1);
        check("E3-L10d planning leaves the observed frame byte-identical", Json.write(planned).equals(Json.write(f)), "");
        // L11 exact XP: exact stays exact; unknown becomes a lower bound (never silently dropped, never fabricated exact).
        Map<String, Object> fin = started();
        for (String s : List.of("start", "melzar", "thalzar", "lozar", "ship", "captain", "elvarg")) EngineTests.fact(fin, "stage:ds1:" + s, 1);
        EngineTests.fact(fin, "xp:strength", 1000);
        Map<String, Long> grants = new TreeMap<>(EngineTests.CATALOG.actions.get("ds1:finish").grants);
        Ledger.Decision done = apply(fin, receipt(fin, "ds1:finish", "fin", true, m(), grants));
        check("E3-L11 exact XP stays exact (1,000 + 18,650)", done.verdict == Ledger.Verdict.ACCEPTED
                && q(done.frame, "xp:strength").exact && q(done.frame, "xp:strength").lower == 19650, done.reason);
        check("E3-L11b unobserved Defence XP becomes a lower bound of 18,650", done.frame != null
                && !q(done.frame, "xp:defence").exact && q(done.frame, "xp:defence").lower == 18650, done.frame == null ? done.reason : q(done.frame, "xp:defence").lower);
        check("E3-L11c exact QP 32 + 2 = 34 and goal complete", done.frame != null && q(done.frame, "qp").lower == 34
                && EngineTests.plan(done.frame, EngineTests.DS1).status == Planner.Status.COMPLETE, "");
        // L12 variable proceeds: bounded by the catalog grant and keyed by its identity.
        Map<String, Object> train = started();
        EngineTests.fact(train, "xp:smithing", 0);
        check("E3-L12 observed training XP accepted", apply(train, receipt(train, "train:smithing", "tr1", true, m(), m("xp:smithing", 4470))).verdict == Ledger.Verdict.ACCEPTED, "");
        check("E3-L12b training cannot award another skill", apply(train, receipt(train, "train:smithing", "tr2", true, m(), m("xp:mining", 10))).verdict == Ledger.Verdict.REJECTED, "");
        // L13 Bowfa on the same contract: contingent attempt success/failure/over-award.
        Map<String, Object> gauntlet = EngineTests.bow("IRONMAN", true, 0, 150);
        EngineTests.items(gauntlet, "inventory", "COMPLETE", m("item:385", 12));
        Ledger.Decision seed = apply(gauntlet, receipt(gauntlet, "attempt:corrupted-gauntlet", "cg1", true, m("item:385", 7), m("item:25859", 1)));
        check("E3-L13 Bowfa Gauntlet success awards one seed and debits food", seed.verdict == Ledger.Verdict.ACCEPTED
                && q(seed.frame, "item:25859").lower == 1 && q(seed.frame, "item:385").lower == 5, seed.reason);
        Ledger.Decision dry = apply(gauntlet, receipt(gauntlet, "attempt:corrupted-gauntlet", "cg2", true, m("item:385", 8), m()));
        check("E3-L13b completed attempt with no drop is accepted without a seed", dry.verdict == Ledger.Verdict.ACCEPTED
                && q(dry.frame, "item:25859").lower == 0, dry.reason);
        Ledger.Decision died = apply(gauntlet, receipt(gauntlet, "attempt:corrupted-gauntlet", "cg3", false, m("item:385", 12), m()));
        check("E3-L13c failed attempt depletes all food, no seed", died.verdict == Ledger.Verdict.ACCEPTED
                && q(died.frame, "item:385").lower == 0 && q(died.frame, "item:25859").lower == 0, died.reason);
        check("E3-L13d over-award (2 seeds) rejected", apply(gauntlet, receipt(gauntlet, "attempt:corrupted-gauntlet", "cg4", true, m(), m("item:25859", 2))).verdict == Ledger.Verdict.REJECTED, "");
        check("E3-L13e food overdraw rejected (13 of 12)", apply(gauntlet, receipt(gauntlet, "attempt:corrupted-gauntlet", "cg5", false, m("item:385", 13), m())).verdict == Ledger.Verdict.REJECTED, "");
        // L14 stage order: captain cannot be observed complete while a prerequisite stage is exactly incomplete.
        Map<String, Object> order = started();
        for (String s : List.of("start", "melzar", "thalzar", "lozar")) EngineTests.fact(order, "stage:ds1:" + s, 1);
        Ledger.Decision skip = apply(order, receipt(order, "ds1:captain", "cap1", true, m(), m("stage:ds1:captain", 1)));
        check("E3-L14 captain receipt with ship stage incomplete rejected", skip.verdict == Ledger.Verdict.REJECTED && skip.reason.contains("stage:ds1:ship"), skip.reason);
        // L15 members action on a verified F2P world.
        Map<String, Object> f2pWorld = EngineTests.bow("IRONMAN", true, 0, 150);
        f2pWorld.put("world", EngineTests.verified("F2P"));
        check("E3-L15 members action on F2P world rejected", apply(f2pWorld, receipt(f2pWorld, "attempt:corrupted-gauntlet", "w1", false, m(), m())).verdict == Ledger.Verdict.REJECTED, "");
        // L16 receipt arithmetic must close.
        Map<String, Object> bad = receipt(f, "ds1:start", "ar1", true, m(), m("stage:ds1:start", 1));
        Catalog.object(bad.get("observedAfter")).put("stage:ds1:start", 0L);
        check("E3-L16 inconsistent before/after arithmetic rejected", apply(f, bad).verdict == Ledger.Verdict.REJECTED, "");
        // L17 independent closed-loop validation (Audit-built receipts) for DS1 and Bowfa, with duplicate replays.
        for (String profile : List.of("f2p-main-fresh", "f2p-ironman-fresh", "members-main-fresh", "members-ironman-fresh")) {
            Loop loop = closedLoop(EngineTests.read(profile), EngineTests.DS1, 120);
            check("E3-L17 DS1 observed-ledger loop completes " + profile + " (turns=" + loop.turns + ", duplicates refused=" + loop.duplicates + ")",
                    loop.complete && loop.duplicates == loop.turns, loop.stop);
        }
        Loop bowLoop = closedLoop(EngineTests.bow("IRONMAN", true, 1, 150), EngineTests.BOW, 40);
        check("E3-L17 Bowfa observed-ledger loop completes (turns=" + bowLoop.turns + ")", bowLoop.complete && bowLoop.duplicates == bowLoop.turns, bowLoop.stop);
        Loop bowFresh = closedLoop(EngineTests.bow("IRONMAN", false, 0, 0), EngineTests.BOW, 200);
        check("E3-L17 Bowfa fresh loop completes under controlled attempt success (turns=" + bowFresh.turns + ")",
                bowFresh.complete && bowFresh.duplicates == bowFresh.turns, bowFresh.stop);
        System.out.println(passed + " ENGINE-003 ledger checks passed, " + failed + " failed.");
        if (failed > 0) System.exit(1);
    }
}
