package gg.feral.burrow.core.activity;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * CA-BUILD-01 test driver: scripts the plain observations a host would forward. Synthetic only; nothing here is
 * evidence of live RuneLite behaviour.
 */
final class ActivitySim {
    static final int TROUT = 335;
    static final int OAK = WoodcuttingAdapter.OAK_LOGS;
    static final int REDWOOD = WoodcuttingAdapter.REDWOOD_LOGS;

    /** A second gathering activity that exists only so switching can be tested. Not a supported adapter. */
    static GatheringAdapter testFishing() {
        return new GatheringAdapter("fishing-test", "Fishing (test)", TROUT, "Fishing", "Fish",
            Pattern.compile("You catch a [\\w ]+\\."), Map.of(TROUT, "Raw trout"), Set.of(), 1);
    }

    final Object scope = new Object();
    final ActivityEngine engine;
    final Map<Integer, Integer> inventory = new HashMap<>();
    long tick;
    long woodcuttingXp;
    long fishingXp = 1_000;
    private long ids;

    ActivitySim(ActivityEngine engine, long startWoodcuttingXp, boolean xpFeed) {
        this(engine, startWoodcuttingXp, xpFeed, Map.of());
    }

    /** {@code carried} is what the player already holds when TPT first sees the inventory. */
    ActivitySim(ActivityEngine engine, long startWoodcuttingXp, boolean xpFeed, Map<Integer, Integer> carried) {
        this.engine = engine;
        this.woodcuttingXp = startWoodcuttingXp;
        inventory.putAll(carried);
        engine.bind(scope, 0);
        if (xpFeed) engine.observe(scope, new Observation.XpFeed(0, true, ""));
        resync();
    }

    static ActivitySim woodcutting() {
        return new ActivitySim(new ActivityEngine(List.of(WoodcuttingAdapter.create())), 100_000, true);
    }

    /** The host forwards the carried inventory after login and after any pause. */
    void resync() { engine.observe(scope, new Observation.Inventory(tick, inventory)); }

    /** Advance one game tick at a time, as the host does. */
    void to(long target) {
        while (tick < target) {
            tick++;
            engine.observe(scope, new Observation.Tick(tick));
        }
    }

    boolean chat(String text) { return engine.observe(scope, new Observation.Chat(tick, "c" + (++ids), text)); }

    boolean woodcuttingXp(long delta) {
        woodcuttingXp += delta;
        return engine.observe(scope, new Observation.XpGain(tick, "x" + (++ids), "Woodcutting", delta, woodcuttingXp));
    }

    void carry(int item, int change) {
        inventory.merge(item, change, Integer::sum);
        if (inventory.get(item) <= 0) inventory.remove(item);
        engine.observe(scope, new Observation.Inventory(tick, inventory));
    }

    /** One successful cut as the game reports it: chat line, accepted XP, one log in the inventory. */
    void chop(int logItem) {
        chat("You get some logs.");
        woodcuttingXp(25);
        carry(logItem, 1);
    }

    void chopAt(long at, int logItem) { to(at); chop(logItem); }

    /** Cuts at {@code from}, {@code from+every}, ... up to and including {@code until}. Returns the number of cuts. */
    int chopEvery(long from, long until, int every, int logItem) {
        int cuts = 0;
        for (long at = from; at <= until; at += every) { chopAt(at, logItem); cuts++; }
        return cuts;
    }

    void fishAt(long at) {
        to(at);
        chat("You catch a trout.");
        fishingXp += 50;
        engine.observe(scope, new Observation.XpGain(tick, "x" + (++ids), "Fishing", 50, fishingXp));
        carry(TROUT, 1);
    }

    void bankOpen() { engine.observe(scope, new Observation.Bank(tick, true)); }
    void bankClose() { engine.observe(scope, new Observation.Bank(tick, false)); }

    /** Open the bank at {@code at}, deposit everything one tick later, close two ticks after that. */
    void bankTrip(long at) {
        to(at);
        bankOpen();
        to(at + 1);
        inventory.clear();
        engine.observe(scope, new Observation.Inventory(tick, inventory));
        to(at + 2);
        bankClose();
    }

    CurrentActivitySnapshot snap() { return engine.snapshot(scope); }
}
