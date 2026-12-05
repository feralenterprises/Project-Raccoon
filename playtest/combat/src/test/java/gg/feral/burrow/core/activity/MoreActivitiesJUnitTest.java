package gg.feral.burrow.core.activity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gg.feral.burrow.core.activity.ActivitySession.State;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Cooking, Agility, Nightmare Zone, Motherlode Mine, Slayer tasks, Mahogany Homes and Tempoross, all in one engine
 * as the plugin runs them. Synthetic observations only; not evidence of live RuneLite behaviour.
 */
class MoreActivitiesJUnitTest {
    private static final int[] NO_REGIONS = {};

    private static final class Sim {
        final Object scope = new Object();
        final ActivityEngine engine = new ActivityEngine(Activities.all(Activities.Animations.NONE));
        final Map<Integer, Integer> inventory = new HashMap<>();
        final Map<String, Long> xp = new HashMap<>();
        long tick;
        int ids;

        Sim() {
            engine.bind(scope, 0);
            engine.observe(scope, new Observation.XpFeed(0, true, ""));
            engine.observe(scope, new Observation.Inventory(0, inventory));
            place(NO_REGIONS, 0);
        }
        void to(long target) { while (tick < target) engine.observe(scope, new Observation.Tick(++tick)); }
        void chat(String text) { engine.observe(scope, new Observation.Chat(tick, "c" + (++ids), text)); }
        void xp(String skill, long delta) {
            long total = xp.merge(skill, delta, Long::sum) + 1_000_000;
            engine.observe(scope, new Observation.XpGain(tick, "x" + (++ids), skill, delta, total));
        }
        void place(int[] regions, int plane) { engine.observe(scope, new Observation.Place(tick, regions, plane)); }
        void tile(int x, int y, int plane) { engine.observe(scope, new Observation.Position(tick, x, y, plane)); }
        void var(boolean varp, int id, int value) { engine.observe(scope, new Observation.Var(tick, varp, id, value)); }
        void carry(int item, int change) {
            inventory.merge(item, change, Integer::sum);
            if (inventory.get(item) <= 0) inventory.remove(item);
            engine.observe(scope, new Observation.Inventory(tick, inventory));
        }
        CurrentActivitySnapshot snap() { return engine.snapshot(scope); }
        long count(String label) {
            for (CurrentActivitySnapshot.Metric m : snap().details())
                if (m.key().startsWith("count:") && m.label().equals(label)) return m.value().value();
            return -1;
        }
        Long reading(String label) {
            CurrentActivitySnapshot.Metric m = snap().detail("reading:" + label);
            return m == null ? null : m.value().value();
        }
    }

    // ---- Cooking ----

    @Test
    void cookingCountsCookedAndBurntFromTheGamesMessages() {
        Sim sim = new Sim();
        for (long at = 10; at <= 30; at += 5) { sim.to(at); sim.chat("You successfully cook a lobster."); sim.xp("Cooking", 120); }
        sim.to(35); sim.chat("You accidentally burn the lobster.");
        sim.to(40);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals("cooking", snap.activityId());
        assertEquals(State.ACTIVE, snap.state());
        assertEquals(5, sim.count("Cooked"));
        assertEquals(1, sim.count("Burnt"));
        assertEquals(600, snap.skill("Cooking").activityXp().value());
        assertNull(snap.detail("gathered"));     // cooking gathers nothing: no "Cooked: 0" total row
        CurrentActivityText.View view = CurrentActivityText.of(snap);
        assertEquals("COOKING · 5 cooked", view.banner());
        assertEquals("5", view.row("Cooked").value());
    }

    // ---- Agility ----

    @Test
    void agilityCountsALapWhenXpLandsOnTheCourseEndTile() {
        Sim sim = new Sim();
        // Canifis rooftop (region 13878), end tile 3510,3485,0.
        for (int lap = 0; lap < 2; lap++) {
            long base = 10 + lap * 60;
            for (int obstacle = 0; obstacle < 4; obstacle++) {
                sim.to(base + obstacle * 8);
                sim.tile(3500 + obstacle, 3490, 2);
                sim.xp("Agility", 10);
            }
            sim.to(base + 40);
            sim.tile(3510, 3485, 0);
            sim.xp("Agility", 175);
        }
        sim.to(140);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals("agility", snap.activityId());
        assertEquals(2, sim.count("Laps"));
        assertEquals(2 * (40 + 175), snap.skill("Agility").activityXp().value());
        assertEquals(Evidence.OBSERVED, snap.skill("Agility").activityXp().evidence());
    }

    @Test
    void marksOfGraceOnACourseAreCounted() {
        Sim sim = new Sim();
        for (long at = 10; at <= 26; at += 8) { sim.to(at); sim.tile(3505, 3490, 2); sim.xp("Agility", 10); }
        sim.to(30); sim.carry(11849, 1);
        sim.to(34);
        assertEquals(1, sim.count("Marks of grace"));
    }

    @Test
    void agilityXpOffACourseStartsNothing() {
        Sim sim = new Sim();
        for (long at = 10; at <= 40; at += 5) { sim.to(at); sim.tile(3200, 3200, 0); sim.xp("Agility", 30); }
        sim.to(50);
        assertTrue(sim.snap().inactive());
    }

    // ---- Nightmare Zone ----

    @Test
    void nightmareZoneUsesItsPlaceForCombatXpAndShowsPoints() {
        Sim sim = new Sim();
        sim.to(5); sim.place(new int[] {9033}, 3); sim.var(false, 3949, 12_000);
        for (long at = 10; at <= 30; at += 4) { sim.to(at); sim.xp("Strength", 80); sim.xp("Hitpoints", 26); }
        sim.to(35); sim.var(false, 3949, 14_500);
        sim.to(36);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals("nmz", snap.activityId());
        assertEquals(480, snap.skill("Strength").activityXp().value());
        assertEquals(156, snap.skill("Hitpoints").activityXp().value());
        assertEquals(14_500L, sim.reading("NMZ points"));
    }

    @Test
    void theNightmareZoneLobbyIsNotTheDream() {
        Sim sim = new Sim();
        sim.to(5); sim.place(new int[] {9033}, 0);   // plane 0: not inside a dream
        for (long at = 10; at <= 30; at += 4) { sim.to(at); sim.xp("Strength", 80); }
        sim.to(36);
        assertTrue(sim.snap().inactive());
    }

    // ---- Motherlode Mine ----

    @Test
    void motherlodeCountsPayDirtSackAndOresAndKeepsMiningXp() {
        Sim sim = new Sim();
        sim.to(5); sim.place(new int[] {14936, 14937}, 0);
        for (long at = 10; at <= 30; at += 5) { sim.to(at); sim.xp("Mining", 60); sim.carry(12011, 1); }
        sim.to(40); sim.var(false, 5558, 5);
        sim.to(50); sim.carry(453, 3); sim.carry(447, 1);   // emptying the sack: ores, no XP
        sim.to(55);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals("motherlode", snap.activityId());
        assertEquals(5, sim.count("Pay-dirt"));
        assertEquals(3, sim.count("Coal"));
        assertEquals(1, sim.count("Mithril ore"));
        assertEquals(5L, sim.reading("Pay-dirt in sack"));
        assertEquals(300, snap.skill("Mining").activityXp().value());
    }

    @Test
    void miningXpInMotherlodeIsNotOrdinaryMining() {
        Sim sim = new Sim();
        sim.to(5); sim.place(new int[] {14936}, 0);
        for (long at = 10; at <= 30; at += 5) { sim.to(at); sim.xp("Mining", 60); sim.carry(12011, 1); }
        sim.to(35);
        assertEquals("motherlode", sim.snap().activityId());
        assertTrue(sim.engine.history(sim.scope).stream().noneMatch(h -> h.activityId().equals(MiningAdapter.ID)));
    }

    // ---- Slayer ----

    @Test
    void slayerKillsComeFromTheGamesTaskCounterAndTheTaskIsAnAssignment() {
        Sim sim = new Sim();
        sim.to(5); sim.var(true, 394, 40); sim.var(true, 4258, 120);
        sim.engine.observe(sim.scope, new Observation.AssignmentProgress(5, "slayer", "task-1", "Slayer task", 40, 120));
        for (int kill = 1; kill <= 4; kill++) {
            sim.to(10L * kill);
            sim.xp("Strength", 100);                 // during the fight: not tied to the task
            sim.to(10L * kill + 3);
            sim.var(true, 394, 40 - kill);
            sim.xp("Slayer", 85);
        }
        sim.to(50);
        // The plugin's feed re-reports the task whenever its counter changes; the engine does not derive it.
        sim.engine.observe(sim.scope, new Observation.AssignmentProgress(50, "slayer", "task-1", "Slayer task", 36, 120));
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals("slayer", snap.activityId());
        assertEquals(4, sim.count("Task kills"));
        assertEquals(340, snap.skill("Slayer").activityXp().value());
        assertEquals(36L, sim.reading("Task left"));
        assertEquals(120L, sim.reading("Task size"));
        assertTrue(snap.xp().otherDuringActivity().containsKey("Strength"));
        assertEquals(36, snap.assignments().get(0).remaining().value());
    }

    @Test
    void aCancelledSlayerTaskIsNotCountedAsKills() {
        Sim sim = new Sim();
        sim.to(5); sim.var(true, 394, 40);
        sim.to(10); sim.var(true, 394, 39); sim.xp("Slayer", 85);
        sim.to(20); sim.var(true, 394, 38); sim.xp("Slayer", 85);
        sim.to(30); sim.var(true, 394, 0);         // cancelled at a master
        sim.to(35);
        assertEquals(2, sim.count("Task kills"));
    }

    // ---- Mahogany Homes ----

    @Test
    void mahoganyHomesCountsContractsAndAttributesConstructionXpWhileOneIsInProgress() {
        Sim sim = new Sim();
        sim.to(5); sim.chat("Expert Contract: Go see Jess in the upstairs of the house next to the Ardougne Market.");
        sim.to(8); sim.var(false, 10554, 2); sim.var(false, 10555, 3);
        for (long at = 20; at <= 40; at += 10) { sim.to(at); sim.xp("Construction", 450); }
        sim.to(45); sim.var(false, 10554, 8); sim.var(false, 10555, 8);
        sim.to(50); sim.chat("You have completed 312 contracts with a total of 1,248 points.");
        sim.to(52);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals("mahogany-homes", snap.activityId());
        assertEquals(1, sim.count("Contracts done"));
        assertEquals(1, sim.count("Contracts taken"));
        assertEquals(312L, sim.reading("Contracts (all time)"));
        assertEquals(1_350, snap.skill("Construction").activityXp().value());
    }

    @Test
    void constructionXpWithNoContractIsNotMahoganyHomes() {
        Sim sim = new Sim();
        for (long at = 10; at <= 40; at += 5) { sim.to(at); sim.xp("Construction", 300); }
        sim.to(45);
        assertTrue(sim.snap().inactive());
    }

    // ---- Tempoross ----

    @Test
    void temporossTracksItsPlacePointsAndTheGamesResultMessages() {
        Sim sim = new Sim();
        sim.to(5); sim.place(new int[] {12076}, 0); sim.var(false, 11936, 40);
        for (long at = 10; at <= 40; at += 5) { sim.to(at); sim.xp("Fishing", 60); }
        sim.to(42); sim.var(false, 11897, 2_400);
        sim.to(44); sim.chat("You cook the harpoonfish."); sim.xp("Cooking", 50);
        sim.to(45); sim.chat("You cook the harpoonfish."); sim.xp("Cooking", 50);
        sim.to(46); sim.chat("You cook the harpoonfish."); sim.xp("Cooking", 50);
        sim.to(50); sim.chat("Subdued in <col=ef1020>6:35</col> (new personal best).");
        sim.chat("Your Tempoross kill count is: <col=ff0000>61</col>.");
        sim.to(52); sim.var(false, 11936, 43);
        sim.to(54);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals("tempoross", snap.activityId());
        assertEquals(1, sim.count("Rounds won"));
        assertEquals(61L, sim.reading("Tempoross KC"));
        assertEquals(2_400L, sim.reading("Points"));
        assertEquals(43L, sim.reading("Permits stored"));
        assertEquals(420, snap.skill("Fishing").activityXp().value());
        assertEquals(150, snap.skill("Cooking").activityXp().value());
        // Cooking messages at Tempoross never turned this into a Cooking session.
        assertTrue(sim.engine.history(sim.scope).isEmpty());
    }

    @Test
    void aSlayerRareIsCountedOnceFromTheDropNotAgainWhenPickedUp() {
        Sim sim = new Sim();
        sim.to(5); sim.var(true, 394, 40); sim.var(true, 4258, 120);
        sim.engine.observe(sim.scope, new Observation.AssignmentProgress(5, "slayer", "task-1", "Slayer task", 40, 120));
        for (int kill = 1; kill <= 2; kill++) { sim.to(10L * kill + 3); sim.var(true, 394, 40 - kill); sim.xp("Slayer", 85); }
        sim.to(30);
        sim.engine.observe(sim.scope, new Observation.Loot(30, "Hellhound", Map.of(23083, 1), Map.of(23083, "Brimstone key")));
        sim.to(32); sim.carry(23083, 1);
        sim.to(34);
        assertEquals("slayer", sim.snap().activityId());
        assertEquals(1, sim.snap().rares().stream().filter(r -> r.itemId() == 23083).mapToLong(r -> r.count()).sum());
    }

    @Test
    void guardiansOfTheRiftCountsAFinishedGameAndItsEnergy() {
        Sim sim = new Sim();
        sim.to(5); sim.place(new int[] {14484}, 0);
        for (long at = 10; at <= 30; at += 5) { sim.to(at); sim.xp("Mining", 15); }
        sim.to(35); sim.xp("Runecraft", 300);
        sim.to(40); sim.chat("Total elemental energy: <col=ef1020>312</col>. Total catalytic energy: <col=ef1020>287</col>.");
        sim.to(42);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals("gotr", snap.activityId());
        assertEquals(1, sim.count("Games completed"));
        assertEquals(312L, sim.reading("Elemental energy"));
        assertEquals(287L, sim.reading("Catalytic energy"));
        assertEquals(75, snap.skill("Mining").activityXp().value());
        assertTrue(sim.engine.history(sim.scope).isEmpty());   // the mining never became an ordinary Mining session
    }

    @Test
    void hallowedSepulchreCountsFloorsAndMarks() {
        Sim sim = new Sim();
        sim.to(5); sim.place(new int[] {9309}, 0);
        for (long at = 10; at <= 30; at += 5) { sim.to(at); sim.xp("Agility", 120); }
        sim.to(32); sim.carry(24711, 4);
        sim.to(34); sim.chat("You have completed Floor 1 of the Hallowed Sepulchre! Total completions: 113.");
        sim.to(36);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals("sepulchre", snap.activityId());
        assertEquals(1, sim.count("Floors completed"));
        assertEquals(113L, sim.reading("Floors (all time)"));
        assertEquals(4, sim.count("Hallowed marks"));
        assertEquals(600, snap.skill("Agility").activityXp().value());
    }

    @Test
    void pyramidPlunderCountsArtefactsOnlyDuringAGame() {
        Sim sim = new Sim();
        sim.to(3); sim.carry(9028, 1);                      // carried in from outside: not counted
        sim.to(5); sim.tile(1928, 4477, 0); sim.var(false, 2375, 400); sim.var(false, 2377, 3);
        for (long at = 10; at <= 30; at += 5) { sim.to(at); sim.xp("Thieving", 200); sim.carry(9032, 1); }
        sim.to(32);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals("pyramid-plunder", snap.activityId());
        assertEquals(5, sim.count("Pottery scarabs"));
        assertEquals(3L, sim.reading("Room"));
        assertEquals(1_000, snap.skill("Thieving").activityXp().value());
    }

    @Test
    void barbarianAssaultCountsWavesFromTheGamesWaveMessage() {
        Sim sim = new Sim();
        for (int wave = 1; wave <= 3; wave++) { sim.to(20L * wave); sim.chat("---- Wave: " + wave + " ----"); }
        sim.to(70);
        assertEquals("barbarian-assault", sim.snap().activityId());
        assertEquals(3, sim.count("Waves played"));
        assertEquals(3L, sim.reading("Wave"));
    }

    @Test
    void herbiboarCountsHarvestsWhileTracking() {
        Sim sim = new Sim();
        sim.to(5); sim.var(false, 5767, 1);
        for (long at = 10; at <= 30; at += 5) { sim.to(at); sim.xp("Hunter", 50); }
        sim.to(32); sim.chat("You harvest herbs from the herbiboar, whereupon it escapes."); sim.xp("Herblore", 30); sim.xp("Hunter", 1950);
        sim.to(33); sim.var(false, 5767, 0);
        sim.to(35);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals("herbiboar", snap.activityId());
        assertEquals(1, sim.count("Harvests"));
        assertEquals(2_200, snap.skill("Hunter").activityXp().value());
    }

    @Test
    void hunterXpWithoutATrailIsNotHerbiboar() {
        Sim sim = new Sim();
        for (long at = 10; at <= 30; at += 5) { sim.to(at); sim.xp("Hunter", 280); }
        sim.to(32);
        assertFalse("herbiboar".equals(sim.snap().activityId()));
    }

    @Test
    void pickpocketsAreCountedFromTheSuccessMessageWithTheirXp() {
        Sim sim = new Sim();
        for (long at = 10; at <= 30; at += 5) { sim.to(at); sim.chat("You pick the Master Farmer's pocket."); sim.xp("Thieving", 43); }
        sim.to(32);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals("thieving", snap.activityId());
        assertEquals(5, sim.count("Pickpockets"));
        assertEquals(215, snap.skill("Thieving").activityXp().value());
    }

    @Test
    void thievingInsidePyramidPlunderStaysPyramidPlunder() {
        Sim sim = new Sim();
        sim.to(5); sim.tile(1928, 4477, 0); sim.var(false, 2375, 400);
        for (long at = 10; at <= 30; at += 5) { sim.to(at); sim.xp("Thieving", 200); }
        sim.to(32);
        assertEquals("pyramid-plunder", sim.snap().activityId());
    }

    @Test
    void wintertodtCountsRootsAndRoundsAtItsArenaOnly() {
        Sim sim = new Sim();
        sim.to(5); sim.tile(1630, 3990, 0);
        for (long at = 10; at <= 30; at += 5) { sim.to(at); sim.chat("You get a bruma root."); sim.xp("Woodcutting", 30); sim.carry(20695, 1); }
        sim.to(32); sim.chat("You carefully fletch the root into a bruma kindling."); sim.xp("Fletching", 20);
        sim.to(34); sim.chat("You light the brazier."); sim.xp("Firemaking", 80);
        sim.to(40); sim.chat("Your subdued Wintertodt count is: 512.");
        sim.to(42);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals("wintertodt", snap.activityId());
        assertEquals(1, sim.count("Rounds won"));
        assertEquals(512L, sim.reading("Wintertodt KC"));
        assertEquals(150, snap.skill("Woodcutting").activityXp().value());
        assertTrue(snap.timeline().stream().anyMatch(e -> e.text().contains("Rounds won")));
    }

    @Test
    void leavingTemporossStopsItsPlaceRule() {
        Sim sim = new Sim();
        sim.to(5); sim.place(new int[] {12076}, 0);
        for (long at = 10; at <= 20; at += 5) { sim.to(at); sim.xp("Fishing", 60); }
        sim.to(25); sim.place(new int[] {12588}, 0);
        sim.to(30); sim.xp("Fishing", 60);
        sim.to(35);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals(180, snap.skill("Fishing").activityXp().value());
        assertEquals(60, snap.xp().unattributed().get("Fishing").longValue());
    }

    // ---- shared ----

    @Test
    void ruleAdaptersPollOnlyTheVarsTheyRead() {
        assertTrue(Activities.slayer().vars().stream().anyMatch(v -> v[0] == 1 && v[1] == 394));
        assertTrue(Activities.cooking().vars().isEmpty());
        assertFalse(Activities.motherlode(java.util.Set.of()).vars().isEmpty());
    }

    @Test
    void everyActivityHasAUniqueId() {
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (ActivityAdapter a : Activities.all(Activities.Animations.NONE)) assertTrue(ids.add(a.id()), a.id());
        assertEquals(21, ids.size());
        assertTrue(ids.contains("crafting"));
    }
}
