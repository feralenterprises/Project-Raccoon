package pf;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public final class EngineTests {
    static final String DS1 = "quest:dragon-slayer-i";
    static final String BOW = "item:bowfa";
    static final Catalog CATALOG;
    static final Planner PLANNER;

    static {
        try { CATALOG = Main.catalog(); }
        catch (java.io.IOException e) { throw new ExceptionInInitializerError(e); }
        PLANNER = new Planner(CATALOG);
    }

    private static int tests;

    private EngineTests() {}

    static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void check(String id, boolean passed) {
        check(passed, id);
        tests++;
        System.out.println("PASS " + id);
    }

    static Map<String, Object> verified(Object amount) { return Map.of("status","VERIFIED","value",amount); }

    static Map<String, Object> read(String fixture) throws java.io.IOException {
        return LegacySnapshot.convert(Main.read(Path.of("fixtures", fixture + ".json")), CATALOG);
    }

    static Map<String, Object> facts(Map<String, Object> frame) { return Catalog.object(frame.get("facts")); }

    static void fact(Map<String, Object> frame, String id, Object value) { facts(frame).put(id, verified(value)); }

    static void items(Map<String, Object> frame, String container, String coverage, Map<String, Long> items) {
        Catalog.object(frame.get("containers")).put(container, Map.of("coverage", coverage, "items", items));
    }

    static Planner.Result plan(Map<String, Object> frame, String goal) { return PLANNER.plan(new Snapshot(frame), goal); }

    static List<String> ids(Planner.Result plan) {
        List<String> result = new ArrayList<>();
        for (Planner.Step step : plan.steps) result.add(step.action.id);
        return result;
    }

    static Map<String, Object> bow(String mode, boolean prereqs, long seed, long shards) throws Exception {
        Map<String, Object> frame = read("members-main-fresh");
        frame.put("account", "bow-fixture");
        frame.put("accountType", verified(mode));
        frame.put("world", verified("MEMBERS"));
        fact(frame, "quest:song-of-the-elves", prereqs ? 1 : 0);
        Map<String, Long> stock = new TreeMap<>(Map.of("item:995",25L));
        if (seed > 0) stock.put("item:25859",seed);
        if (shards > 0) stock.put("item:23962",shards);
        items(frame,"bank","COMPLETE",stock);
        fact(frame,"xp:crafting",Xp.forLevel(82));
        fact(frame,"xp:smithing",Xp.forLevel(82));
        return frame;
    }

    private static Map<String, Object> gateAction(String id, Map<String, Long> needs, Map<String, Long> spend, Map<String, Long> grants) {
        return Map.of("id",id,"label",id,"access","ANY","mode","ANY","kind","EXACT","effort",1,"source","fixture",
                "needs",needs,"spend",spend,"grants",grants);
    }

    private static Catalog small(List<Map<String, Object>> actions) {
        return new Catalog(Map.of("schema","pathfinder.engine.catalog/1","version","test",
                "goals",Map.of("fixture:goal",List.of("stage:paid")),"actions",actions,"questNames",Map.of(),
                "external",List.of("gp","item:10","item:11","stage:paid")));
    }

    private static boolean rejects(Runnable body) {
        try { body.run(); }
        catch (IllegalArgumentException e) { return true; }
        return false;
    }

    public static void main(String[] args) throws Exception {
        Map<String, Object> guard = read("unknown-membership-preferred");
        Planner.Result safe = plan(guard, DS1);
        MembershipGuard.verify(ids(safe));
        // PF-E02 migration (meaning unchanged): the unrestricted sawmill is now a members-world action; with membership
        // unverified the legal plank route is the free-world sawmill service after buying the ship. Stronger than before:
        // no members-only action anywhere in the route.
        boolean noMembers = safe.steps.stream().noneMatch(s -> s.action.access.equals("MEMBERS"));
        check("MEM-UNKNOWN-PREFERRED green uses legal route", safe.forecastGoal && noMembers
                && ids(safe).contains("opt:plank-sawmill:f2p"));
        guard.put("membership", verified("MEMBERS"));
        check("MEM-PREFERENCE selected after verification", ids(plan(guard, DS1)).contains("opt:plank-members-spawn"));
        guard.put("membership",Map.of("status","STALE","value","MEMBERS"));
        check("MEM-STALE is conditional", !ids(plan(guard,DS1)).contains("opt:plank-members-spawn"));
        guard.put("membership",verified("F2P"));
        guard.put("world",verified("MEMBERS"));
        check("MEM-WORLD contradiction fails closed",plan(guard,DS1).status==Planner.Status.CONFLICT);
        guard.remove("world");
        guard.put("membership",verified("MEMBERS"));
        guard.put("world",verified("F2P"));
        check("MEM-WORLD disallows members action on F2P world",!ids(plan(guard,DS1)).contains("opt:plank-members-spawn"));

        for (String profile : List.of("f2p-main-fresh","f2p-ironman-fresh","members-main-fresh","members-ironman-fresh")) {
            Map<String, Object> frame = read(profile);
            Planner.Result initial = plan(frame, DS1);
            check("DS1-forecast-" + profile, initial.forecastGoal && initial.status==Planner.Status.CHECKPOINT);
            Audit.verify(new Snapshot(frame),initial);
            check("DS1-conservation-" + profile, true);
            Replay.Receipt receipt = Replay.run(CATALOG, frame, DS1, 100);
            check("DS1-modeled-replay-" + profile, receipt.complete);
            System.out.println("REPLAY " + profile + " turns=" + receipt.turns + " gp=" + receipt.gp);
        }

        Map<String,Object> intermediate = read("unknown-membership-preferred");
        fact(intermediate,DS1,0);
        for (String stage : List.of("start","melzar","thalzar","lozar","ship")) fact(intermediate,"stage:ds1:"+stage,1);
        items(intermediate,"bank","COMPLETE",Map.of("item:995",15000L));
        items(intermediate,"equipment","COMPLETE",Map.of("item:1540",1L));
        // PF-E02 migration (meaning unchanged): the observer now also reports the repaired ship as seaworthy (not yet
        // sailed), and the tail of the quest is sail -> open the Crandor wall -> fight. Still no supply re-acquisition
        // and no completed stage repeated.
        fact(intermediate,"stage:ds1:ship-bought",1);
        fact(intermediate,"state:ds1:seaworthy",1);
        Planner.Result continuePlan = plan(intermediate,DS1);
        check("DS1 observed stages do not reconsume supplies",ids(continuePlan).equals(
                List.of("ds1:captain","ds1:sail","ds1:open-wall","ds1:elvarg","ds1:finish")));
        check("DS1 verified gear from equipment", continuePlan.forecastGoal);
        facts(intermediate).keySet().removeIf(key -> key.startsWith("stage:ds1:"));
        fact(intermediate, DS1,1);
        check("DS1 already finished", plan(intermediate,DS1).status==Planner.Status.COMPLETE);
        check("DS1 empty unknown is not eligibility", plan(read("unknown-everything"),DS1).status==Planner.Status.NEEDS_EVIDENCE);

        Map<String,Object> qp = read("unknown-membership-preferred");
        facts(qp).put("qp",Map.of("status","STALE","value",40));
        check("DS1 stale QP cannot enable start",plan(qp,DS1).status==Planner.Status.NEEDS_EVIDENCE);
        fact(qp,"gp",90000);
        check("quantity contradictions fail closed",plan(qp,DS1).status==Planner.Status.CONFLICT);

        Map<String,Object> bow = bow("IRONMAN",true,1,150);
        check("Bowfa self sing preferred with present XP",ids(plan(bow,BOW)).equals(List.of("bowfa:sing-self")));
        fact(bow,"xp:crafting",0);
        fact(bow,"xp:smithing",0);
        check("Bowfa elf route consumes 150 shards",ids(plan(bow,BOW)).equals(List.of("bowfa:sing-elf"))
                && plan(bow,BOW).steps.get(0).spend.get("item:23962")==150);
        bow.put("preferences",Map.of("choices",Map.of("method:bowfa","bowfa:sing-self")));
        check("Bowfa eligible preferences choose slower route",ids(plan(bow,BOW)).contains("bowfa:sing-self"));
        Map<String,Object> noSeed = bow("IRONMAN",true,0,150);
        Planner.Result drop = plan(noSeed,BOW);
        check("Bowfa RNG requires checkpoint",drop.status==Planner.Status.CHECKPOINT
                && ids(drop).get(0).startsWith("attempt:"));
        noSeed.put("membership",Map.of("status","UNKNOWN"));
        check("Bowfa unknown membership does not select members actions", plan(noSeed,BOW).steps.isEmpty());
        Map<String,Object> beginner = bow("IRONMAN",false,0,0);
        Planner.Result beginPlan = plan(beginner,BOW);
        check("Bowfa fresh branch includes prerequisite quest chain",beginPlan.forecastGoal
                && ids(beginPlan).contains("quest:plague-city") && ids(beginPlan).contains("quest:song-of-the-elves"));
        Audit.verify(new Snapshot(beginner),beginPlan);
        items(beginner,"equipment","PARTIAL",Map.of("item:25867",1L));
        check("Bowfa positive partial worn variant establishes ownership", plan(beginner,BOW).status==Planner.Status.COMPLETE);
        items(beginner,"equipment","STALE",Map.of("item:25867",1L));
        check("Bowfa stale equipment does not establish possession or absence", plan(beginner,BOW).status==Planner.Status.NEEDS_EVIDENCE);
        items(beginner,"equipment","COMPLETE",Map.of("item:25870",1L));
        check("Bowfa exact ID excludes corrupted Saeldor",plan(beginner,BOW).status!=Planner.Status.COMPLETE);

        Map<String,Object> main = bow("MAIN",false,0,0);
        fact(main,"gp",32_000_000);
        fact(main,"price:25862",31_000_000);
        items(main,"bank","COMPLETE",Map.of("item:995",32_000_000L));
        check("Bowfa funded main can acquire inactive variant",ids(plan(main,BOW)).equals(List.of("market:inactive-bowfa")));
        facts(main).put("price:25862",Map.of("status","STALE","value",1));
        check("stale quote cannot fund a market action",!ids(plan(main,BOW)).contains("market:inactive-bowfa"));
        main.put("accountType",Map.of("status","UNKNOWN"));
        fact(main,"price:25862",31_000_000);
        check("unknown account kind cannot select market",!ids(plan(main,BOW)).contains("market:inactive-bowfa"));

        Map<String,Object> funded = read("unknown-membership-preferred");
        check("funded DS1 needs no earning",plan(funded,DS1).steps.stream().noneMatch(s -> s.action.kind.equals("EARN")));
        funded.put("epoch",10);
        Snapshot.Session session = new Snapshot.Session("fixture","test-membership");
        check("scoped first frame accepted",session.accept(new Snapshot(funded)));
        check("same revision rejected",!session.accept(new Snapshot(funded)));
        funded.put("revision",2);
        facts(funded).keySet().removeIf(key -> key.startsWith("stage:ds1:"));
        fact(funded,DS1,1);
        check("new evidence accepted and recalculates",session.accept(new Snapshot(funded)) &&
                session.recalculate(PLANNER,DS1).status==Planner.Status.COMPLETE);
        funded.put("revision",100);
        funded.put("epoch",9);
        check("old epoch cannot publish",!session.accept(new Snapshot(funded)));
        funded.put("authority","foreign");
        funded.put("epoch",11);
        check("foreign platform authority cannot publish",!session.accept(new Snapshot(funded)));
        funded.put("authority","fixture");
        funded.put("account","another");
        check("other account cannot publish",!session.accept(new Snapshot(funded)));

        Map<String,Object> funding = read("unknown-membership-preferred");
        funding.put("accountType", verified("MAIN"));
        funding.put("preferences",Map.of("choices",Map.of("choice:lozar-piece","opt:lozar-pay")));
        for (String stage : List.of("start","melzar","thalzar","ship")) fact(funding,"stage:ds1:"+stage,1);
        // PF-E02 migration: the observer also reports the bought, repaired (not yet sailed) ship.
        fact(funding,"stage:ds1:ship-bought",1);
        fact(funding,"state:ds1:seaworthy",1);
        fact(funding,"gp",9600);
        fact(funding,"unlock:stronghold-cash-claimed",1);
        items(funding,"bank","COMPLETE",Map.of("item:995",9600L,"item:1540",1L));
        for (String quest : CATALOG.questNames.values()) {
            if (!quest.equals(DS1)) fact(funding,quest,1);
        }
        Planner.Result earn = plan(funding,DS1);
        check("funding requests only exact upcoming shortfall", earnsOnly(earn,400));
        Audit.verify(new Snapshot(funding),earn);
        fact(funding,"gp",10000);
        items(funding,"bank","COMPLETE",Map.of("item:995",10000L,"item:1540",1L));
        check("funding stops when latest frame is sufficient", !ids(plan(funding,DS1)).contains("earn:varrock-coins"));

        Map<String,Object> failure = bow("IRONMAN",true,0,150);
        Planner.Result beforeAttempt = plan(failure,BOW);
        Audit noDrop = new Audit(new Snapshot(failure));
        noDrop.apply(beforeAttempt.steps.get(0),false);
        check("failed Gauntlet has no seed grant",noDrop.value("item:25859")==0);
        items(failure,"bank","COMPLETE",Map.of("item:995",25L,"item:25859",1L,"item:23962",150L));
        check("observed seed replaces contingent acquisition",ids(plan(failure,BOW)).equals(List.of("bowfa:sing-self")));

        Map<String,Object> incomplete = read("unknown-membership-preferred");
        items(incomplete,"bank","PARTIAL",Map.of("item:995",15000L,"item:1540",1L,"item:1539",89L));
        // ENGINE-003 contract migration (plan/2): route evidence gaps are reported in feasibility; top-level status
        // now reflects readiness, and a verified local start may be offered while the route stays unresolved.
        check("partial container shortfall is an observation gap",
                plan(incomplete,DS1).feasibility.equals("NEEDS_EVIDENCE") && !plan(incomplete,DS1).forecastGoal
                && plan(incomplete,DS1).feasibilityReasons.stream().anyMatch(r -> r.startsWith("observe item:1539")));
        incomplete.put("accountType",Map.of("status","CONFLICT"));
        check("explicit account-type conflict rejected",plan(incomplete,DS1).status == Planner.Status.CONFLICT);

        Map<String,Object> legacyZero = Main.read(Path.of("fixtures","unknown-membership-preferred.json"));
        legacyZero.put("questPoints",Map.of("status","VERIFIED_ZERO","value",0));
        Catalog.object(Catalog.object(legacyZero.get("quests")).get("states")).clear();
        check("legacy verified-zero evidence keeps exact zero",
                new Snapshot(LegacySnapshot.convert(legacyZero,CATALOG)).read("qp").test(1)==Snapshot.Truth.UNMET);
        Map<String,Object> legacyQp = Main.read(Path.of("fixtures","f2p-main-fresh.json"));
        legacyQp.put("questPoints",Map.of("status","UNKNOWN"));
        Snapshot.Quantity floor = new Snapshot(LegacySnapshot.convert(legacyQp,CATALOG)).read("qp");
        check("legacy QP reward evidence yields a lower bound", floor.lower==1 && !floor.exact);

        Map<String,Object> resource = read("unknown-membership-preferred");
        fact(resource,"gp",8);
        items(resource,"bank","COMPLETE",Map.of("item:995",8L));
        fact(resource,"stage:paid",0);
        List<Map<String, Object>> methods = List.of(
                gateAction("a:cheap-kit",Map.of(),Map.of("gp",8L),Map.of("item:10",1L)),
                gateAction("b:work-kit",Map.of(),Map.of(),Map.of("item:10",1L)),
                gateAction("c:pay",Map.of("item:10",1L),Map.of("gp",8L),Map.of("stage:paid",1L)));
        Planner.Result shared = new Planner(small(methods)).plan(new Snapshot(resource),"fixture:goal");
        check("ordered cash and shared prerequisites recover after greedy failure",
                ids(shared).equals(List.of("b:work-kit","c:pay")));
        Audit.verify(new Snapshot(resource),shared);
        check("CP04 target-dependent alternate rejected",
                rejects(() -> small(List.of(methods.get(1),methods.get(2),
                    gateAction("c:cycle",Map.of("item:10",1L),Map.of(),Map.of("item:10",1L))))));
        check("CP04 malformed fact token rejected",
                rejects(() -> small(List.of(gateAction("c:bad",Map.of("bad fact",1L),Map.of(),Map.of("stage:paid",1L))))));
        check("CP04 duplicate actions rejected",rejects(() -> small(List.of(methods.get(2),methods.get(2)))));
        check("CP04 insufficient source can't produce false READY",
                new Planner(small(List.of(methods.get(2)))).plan(new Snapshot(resource),"fixture:goal").steps.isEmpty());
        System.out.println(tests + " engine assertions passed.");
    }
    private static boolean earnsOnly(Planner.Result result, long amount) {
        List<Planner.Step> earn = new ArrayList<>();
        for (Planner.Step step : result.steps)
            if (step.action.kind.equals("EARN")) earn.add(step);
        return result.forecastGoal && earn.size()==1 && earn.get(0).forecast.get("gp")==amount;
    }

}
