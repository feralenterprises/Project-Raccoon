package gg.feral.burrow.core.activity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gg.feral.burrow.core.activity.ActivitySession.State;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Fishing and mining through the shared gathering adapter, alongside woodcutting in one engine as the plugin runs
 * them. Synthetic observations only; not evidence of live RuneLite behaviour.
 */
class FishingMiningActivityJUnitTest {
    private static final int SHARK = FishingAdapter.RAW_SHARK, LOBSTER = FishingAdapter.RAW_LOBSTER,
        IRON = MiningAdapter.IRON_ORE, COAL = MiningAdapter.COAL, OAK = WoodcuttingAdapter.OAK_LOGS,
        UNCUT_SAPPHIRE = 1623;

    /** Plain driver for all three activities in one engine. */
    private static final class Sim {
        final Object scope = new Object();
        final ActivityEngine engine = new ActivityEngine(
            List.of(WoodcuttingAdapter.create(), FishingAdapter.create(), MiningAdapter.create()));
        final Map<Integer, Integer> inventory = new HashMap<>();
        final Map<String, Long> xp = new HashMap<>(Map.of("Fishing", 500_000L, "Mining", 400_000L, "Woodcutting", 300_000L));
        long tick;
        int ids;

        Sim() {
            engine.bind(scope, 0);
            engine.observe(scope, new Observation.XpFeed(0, true, ""));
            engine.observe(scope, new Observation.Inventory(0, inventory));
        }
        void to(long target) { while (tick < target) engine.observe(scope, new Observation.Tick(++tick)); }
        void chat(String text) { engine.observe(scope, new Observation.Chat(tick, "c" + (++ids), text)); }
        void xp(String skill, long delta) {
            long total = xp.merge(skill, delta, Long::sum);
            engine.observe(scope, new Observation.XpGain(tick, "x" + (++ids), skill, delta, total));
        }
        void carry(int item, int change) {
            inventory.merge(item, change, Integer::sum);
            if (inventory.get(item) <= 0) inventory.remove(item);
            engine.observe(scope, new Observation.Inventory(tick, inventory));
        }
        void fish(long at, int item, String name, long xpEach) {
            to(at); chat("You catch a " + name + "."); xp("Fishing", xpEach); carry(item, 1);
        }
        /** Mining has no gain message: an ore with Mining XP, plus the swing line RuneLite uses. */
        void mine(long at, int ore, long xpEach) {
            to(at - 2); chat("You swing your pick at the rock.");
            to(at); xp("Mining", xpEach); carry(ore, 1);
        }
        void chop(long at) { to(at); chat("You get some logs."); xp("Woodcutting", 37); carry(OAK, 1); }
        void bank(long at) {
            to(at); engine.observe(scope, new Observation.Bank(tick, true));
            to(at + 1); inventory.clear(); engine.observe(scope, new Observation.Inventory(tick, inventory));
            to(at + 2); engine.observe(scope, new Observation.Bank(tick, false));
        }
        CurrentActivitySnapshot snap() { return engine.snapshot(scope); }
    }

    @Test
    void fishingCatchMessagesMatchRuneLitesPatternOnly() {
        GatheringAdapter fishing = FishingAdapter.create();
        assertTrue(fishing.isGainChat("You catch a shark."));
        assertTrue(fishing.isGainChat("You catch some shrimps."));
        assertTrue(fishing.isGainChat("You catch an anglerfish."));
        assertTrue(fishing.isGainChat("Your cormorant returns with its catch."));
        assertTrue(fishing.isGainChat("You catch 3 Karambwanji."));
        assertFalse(fishing.isGainChat("You get some logs."));
        assertFalse(fishing.isGainChat("You swing your pick at the rock."));
        assertEquals("Raw shark", fishing.itemLabel(SHARK));
    }

    @Test
    void miningHasNoGainMessageSoTheSwingLineNeverCounts() {
        GatheringAdapter mining = MiningAdapter.create();
        assertFalse(mining.isGainChat("You swing your pick at the rock."));
        assertFalse(mining.isGainChat("You manage to mine some iron."));
        Sim sim = new Sim();
        for (long at = 10; at <= 60; at += 5) { sim.to(at); sim.chat("You swing your pick at the rock."); }
        sim.to(70);
        assertTrue(sim.snap().inactive());
    }

    @Test
    void fishingIsDetectedCountedByTypeAndSurvivesABankTrip() {
        Sim sim = new Sim();
        sim.fish(10, SHARK, "shark", 110);
        assertEquals(State.PREPARING, sim.snap().state());
        sim.fish(20, SHARK, "shark", 110);
        sim.fish(30, LOBSTER, "lobster", 90);
        sim.to(35);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals(FishingAdapter.ID, snap.activityId());
        assertEquals(State.ACTIVE, snap.state());
        assertEquals(3, snap.detail("gathered").value().value());
        assertEquals(Evidence.OBSERVED, snap.detail("gathered").value().evidence());
        assertEquals(2, snap.detail("gathered:" + SHARK).value().value());
        assertEquals(1, snap.detail("gathered:" + LOBSTER).value().value());
        assertEquals(310, snap.skill("Fishing").activityXp().value());

        String session = snap.sessionId();
        sim.bank(40);
        assertEquals(State.SUSPENDED, sim.snap().state());
        sim.fish(70, SHARK, "shark", 110);
        sim.to(75);
        CurrentActivitySnapshot after = sim.snap();
        assertEquals(session, after.sessionId());
        assertEquals(4, after.detail("gathered").value().value());
        assertEquals(420, after.skill("Fishing").activityXp().value());
        assertEquals(2, after.tripCount());

        var display = CurrentActivityText.of(after);
        assertEquals(CurrentActivityText.duration(after.activeSeconds()), display.row("Active time").value());
        var latest = after.timeline().get(after.timeline().size() - 1);
        assertTrue(latest.secondsIn() > after.activeSeconds(), "The timeline includes the banking gap");
        assertEquals(CurrentActivityText.clock(latest.secondsIn()) + "  " + latest.text(),
            display.timeline().get(display.timeline().size() - 1));
    }

    @Test
    void aFishCookedOnTheSpotIsAHiddenGainAndCookingXpIsOther() {
        Sim sim = new Sim();
        sim.fish(10, SHARK, "shark", 110);
        sim.fish(20, SHARK, "shark", 110);
        sim.to(30);                                 // infernal harpoon: message and XP, no raw fish
        sim.chat("You catch a shark.");
        sim.xp("Fishing", 110);
        sim.xp("Cooking", 70);
        sim.to(36);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals(Evidence.PARTIAL, snap.detail("gathered").value().evidence());
        assertEquals(2, snap.detail("gathered").value().value());
        assertEquals(330, snap.skill("Fishing").activityXp().value());
        assertEquals(70, snap.xp().otherDuringActivity().get("Cooking").longValue());
    }

    @Test
    void twoFishFromOneCatchMessageAreBothCounted() {
        Sim sim = new Sim();
        sim.fish(10, SHARK, "shark", 110);
        sim.to(20);
        sim.chat("You catch some minnows.");
        sim.xp("Fishing", 26);
        sim.carry(FishingAdapter.MINNOW, 5);
        sim.to(26);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals(State.ACTIVE, snap.state());
        assertEquals(6, snap.detail("gathered").value().value());
        assertEquals(Evidence.OBSERVED, snap.detail("gathered").value().evidence());
    }

    @Test
    void miningCountsOresWithXpAndSurvivesABankTrip() {
        Sim sim = new Sim();
        sim.mine(10, IRON, 35);
        // No gain message: the ore is confirmed only once its pairing window has closed.
        assertTrue(sim.snap().inactive());
        sim.to(12);
        assertEquals(State.PREPARING, sim.snap().state());
        sim.mine(15, IRON, 35);
        sim.mine(20, COAL, 50);
        sim.to(25);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals(MiningAdapter.ID, snap.activityId());
        assertEquals(State.ACTIVE, snap.state());
        assertEquals(3, snap.detail("gathered").value().value());
        assertEquals(Evidence.OBSERVED, snap.detail("gathered").value().evidence());
        assertEquals(2, snap.detail("gathered:" + IRON).value().value());
        assertEquals(120, snap.skill("Mining").activityXp().value());

        String session = snap.sessionId();
        sim.bank(30);
        sim.mine(60, IRON, 35);
        sim.to(65);
        CurrentActivitySnapshot after = sim.snap();
        assertEquals(session, after.sessionId());
        assertEquals(4, after.detail("gathered").value().value());
        assertEquals(155, after.skill("Mining").activityXp().value());
    }

    @Test
    void gemsFoundWhileMiningAreNotCountedAndDoNotChangeTheEvidence() {
        Sim sim = new Sim();
        sim.mine(10, IRON, 35);
        sim.mine(15, IRON, 35);
        sim.to(18);
        sim.carry(UNCUT_SAPPHIRE, 1);               // "You just found a Sapphire!": no Mining XP
        sim.to(25);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals(2, snap.detail("gathered").value().value());
        assertEquals(Evidence.OBSERVED, snap.detail("gathered").value().evidence());
        assertNull(snap.detail("gathered:" + UNCUT_SAPPHIRE));
    }

    @Test
    void anOrePickedUpWithoutXpIsNotCounted() {
        Sim sim = new Sim();
        sim.mine(10, IRON, 35);
        sim.mine(15, IRON, 35);
        sim.to(20);
        sim.carry(IRON, 1);
        sim.to(26);
        assertEquals(2, sim.snap().detail("gathered").value().value());
        assertEquals(Evidence.PARTIAL, sim.snap().detail("gathered").value().evidence());
    }

    @Test
    void switchingBetweenAllThreeKeepsEachSessionsOwnTotals() {
        Sim sim = new Sim();
        sim.chop(10); sim.chop(14);
        String woodcutting = sim.snap().sessionId();
        sim.fish(30, SHARK, "shark", 110); sim.fish(34, SHARK, "shark", 110);
        sim.to(36);
        assertEquals(FishingAdapter.ID, sim.snap().activityId());
        assertNull(sim.snap().skill("Woodcutting"));
        sim.chop(50); sim.chop(54);
        sim.to(56);
        CurrentActivitySnapshot back = sim.snap();
        assertEquals(woodcutting, back.sessionId());
        assertEquals(4, back.detail("gathered").value().value());
        assertEquals(148, back.skill("Woodcutting").activityXp().value());
        assertNull(back.skill("Fishing"));

        sim.mine(70, IRON, 35); sim.mine(75, IRON, 35);
        sim.to(78);
        CurrentActivitySnapshot mining = sim.snap();
        assertEquals(MiningAdapter.ID, mining.activityId());
        assertEquals(2, mining.detail("gathered").value().value());
        assertEquals(70, mining.skill("Mining").activityXp().value());
        assertNull(mining.skill("Woodcutting"));
        // Woodcutting was parked again, which ended the fishing session that had been waiting.
        assertTrue(sim.engine.history(sim.scope).stream().anyMatch(h -> h.activityId().equals(FishingAdapter.ID)));
    }

    @Test
    void awayWordingFitsEachActivity() {
        assertEquals("Away from trees", CurrentActivityText.away(WoodcuttingAdapter.ID));
        assertEquals("Away from the spot", CurrentActivityText.away(FishingAdapter.ID));
        assertEquals("Away from the rocks", CurrentActivityText.away(MiningAdapter.ID));
        Sim sim = new Sim();
        sim.mine(10, IRON, 35); sim.mine(15, IRON, 35);
        sim.bank(30);
        CurrentActivityText.View view = CurrentActivityText.of(sim.snap());
        assertEquals("Bank trip · clock paused", view.state());
        assertEquals("MINING · bank trip", view.banner());
    }

    @Test
    void everyListedItemIdIsUnique() {
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        for (int id : WoodcuttingAdapter.LOGS.keySet()) assertTrue(seen.add(id));
        for (int id : FishingAdapter.FISH.keySet()) assertTrue(seen.add(id));
        for (int id : MiningAdapter.ORES.keySet()) assertTrue(seen.add(id));
    }
}
