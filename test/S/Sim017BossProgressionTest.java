package gg.feral.burrow.core.activity;

import java.util.List;
import java.util.Map;

/** SIM-017 pilot for the production activity engine's scoped boss and chest receipts. */
public final class Sim017BossProgressionTest {
    private static final class Trip {
        final String account;
        final String boss;
        final String source;
        final String unit;
        final String skill;
        final int startingCount;
        final int item;

        Trip(String account, String boss, String source, String unit, String skill, int startingCount, int item) {
            this.account = account;
            this.boss = boss;
            this.source = source;
            this.unit = unit;
            this.skill = skill;
            this.startingCount = startingCount;
            this.item = item;
        }
    }

    private static final List<Trip> TRIPS = List.of(
        new Trip("early-main-brutus", "brutus", "Brutus", "kill", "Ranged", 7, 995),
        new Trip("new-melee-scurrius", "scurrius", "Scurrius", "kill", "Attack", 1, 995),
        new Trip("group-iron-barrows", "barrows", "Barrows", "chest", "Magic", 90, 560),
        new Trip("midgame-iron-vorkath", "vorkath", "Vorkath", "kill", "Ranged", 35, 1751),
        new Trip("main-zulrah-scale-stock", "zulrah", "Zulrah", "kill", "Magic", 410, 12934),
        new Trip("iron-ash-restock", "cerberus", "Cerberus", "kill", "Strength", 80, 995),
        new Trip("ranged-tank-muspah", "phantom-muspah", "Phantom Muspah", "kill", "Ranged", 60, 995),
        new Trip("wilderness-magic-scorpia", "scorpia", "Scorpia", "kill", "Magic", 20, 995),
        new Trip("first-perilous-blood-moon", "blood-moon", "Blood Moon", "kill", "Attack", 1, 995),
        new Trip("hardcore-rex-safespot", "dagannoth-kings", "Dagannoth Rex", "kill", "Magic", 50, 995),
        new Trip("mole-claw-hunter", "giant-mole", "Giant Mole", "kill", "Strength", 104, 7416),
        new Trip("kraken-slayer-assignment", "kraken", "Kraken", "kill", "Magic", 285, 995)
    );

    public static void main(String[] args) {
        ActivityEngine engine = new ActivityEngine(Activities.all(Activities.Animations.NONE));
        Object previous = null;
        for (Trip trip : TRIPS) {
            Object account = new Object();
            engine.bind(account, 0);
            if (previous != null && !engine.bossKills(previous).isEmpty()) throw new AssertionError("Previous account leaked");
            replay(engine, account, trip);
            engine.clear(account);
            previous = account;
        }
        System.out.println("SIM-017 boss pilot: " + TRIPS.size() + " profiles, " + TRIPS.size() * 30
            + " observations. Combat and chest receipts only.");
    }

    private static void replay(ActivityEngine engine, Object account, Trip trip) {
        int event = 0;
        for (int kill = 1; kill <= 5; kill++) {
            long tick = 30L * kill;
            String receipt = "Your " + trip.source + " " + trip.unit + " count is: " + (trip.startingCount + kill) + ".";
            engine.observe(account, new Observation.XpGain(tick - 1, "xp-" + kill, trip.skill, 40, -1, trip.boss));
            log(trip, ++event, "target-backed XP");
            engine.observe(account, new Observation.Chat(tick, "count-" + kill, receipt));
            log(trip, ++event, "kill or chest receipt");
            engine.observe(account, new Observation.Chat(tick, "duplicate-" + kill, receipt));
            log(trip, ++event, "duplicate receipt");
            engine.observe(account, new Observation.Loot(tick + 1, trip.source, Map.of(trip.item, 2), Map.of()));
            log(trip, ++event, "encounter loot");
            engine.observe(account, new Observation.Loot(tick + 2, "unrelated creature", Map.of(526, 9), Map.of()));
            log(trip, ++event, "unrelated loot");
            engine.observe(account, new Observation.Tick(tick + 3));
            var snapshot = engine.snapshot(account);
            long count = engine.bossKills(account).getOrDefault(trip.boss, 0L);
            if (count != kill || snapshot.lootQuantity(trip.item) != kill * 2L || snapshot.lootQuantity(526) != 0)
                throw new AssertionError(trip.account + " event " + event + ": receipt count or attribution disagrees");
            log(trip, ++event, "verified count=" + count + ", loot=" + snapshot.lootQuantity(trip.item));
        }
    }

    private static void log(Trip trip, int event, String kind) {
        System.out.println("SIM017|" + trip.account + "|" + event + "|PASS|" + kind);
    }
}
