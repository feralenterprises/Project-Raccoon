package gg.feral.burrow.core.activity;

import static gg.feral.burrow.core.activity.ActivitySim.OAK;
import static gg.feral.burrow.core.activity.ActivitySim.REDWOOD;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gg.feral.burrow.core.VerifiedCounters;
import gg.feral.burrow.core.activity.ActivitySession.Detection;
import gg.feral.burrow.core.activity.ActivitySession.EndReason;
import gg.feral.burrow.core.activity.ActivitySession.State;
import gg.feral.burrow.core.activity.ActivitySession.SuspendReason;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * CA-BUILD-01: the woodcutting prototype end to end through {@link ActivityEngine}. Synthetic observation
 * sequences; they prove the engine's rules, not live RuneLite behaviour.
 */
class WoodcuttingActivityJUnitTest {

    @Test
    void chatPatternMatchesRuneLitesWoodcutLineOnly() {
        GatheringAdapter adapter = WoodcuttingAdapter.create();
        assertTrue(adapter.isGainChat("You get some logs."));
        assertTrue(adapter.isGainChat("You get some redwood logs."));
        assertTrue(adapter.isGainChat("<col=ff0000>You get some oak logs.</col>"));
        assertTrue(adapter.isGainChat("You get an arctic log."));
        assertFalse(adapter.isGainChat("You catch a trout."));
        assertFalse(adapter.isGainChat("You swing your axe at the tree."));
        assertFalse(adapter.isGainChat(null));
        assertEquals("Redwood logs", adapter.itemLabel(REDWOOD));
        assertNull(adapter.itemLabel(995));
    }

    @Test
    void firstLogIsOnlyACandidateSecondLogConfirms() {
        ActivitySim sim = ActivitySim.woodcutting();
        assertTrue(sim.snap().inactive());

        sim.chopAt(10, OAK);
        assertEquals(State.PREPARING, sim.snap().state());
        assertEquals(Detection.CANDIDATE, sim.snap().detection());

        sim.chopAt(14, OAK);
        CurrentActivitySnapshot active = sim.snap();
        assertEquals(State.ACTIVE, active.state());
        assertEquals(Detection.CONFIRMED, active.detection());
        assertEquals(WoodcuttingAdapter.ID, active.activityId());

        sim.to(20);
        CurrentActivitySnapshot counted = sim.snap();
        assertEquals(active.sessionId(), counted.sessionId());
        assertEquals(Evidence.OBSERVED, counted.detail("gathered").value().evidence());
        assertEquals(2, counted.detail("gathered").value().value());
        assertEquals(2, counted.detail("gathered:" + OAK).value().value());
        assertEquals(50, counted.skill("Woodcutting").activityXp().value());
        assertEquals(Evidence.OBSERVED, counted.skill("Woodcutting").activityXp().evidence());
    }

    @Test
    void oneStrayLogIsDroppedAndNeverCounted() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopAt(10, OAK);
        sim.to(111);
        assertTrue(sim.snap().inactive());
        assertTrue(sim.engine.history(sim.scope).isEmpty());

        sim.chopAt(300, OAK);
        sim.chopAt(304, OAK);
        sim.to(310);
        assertEquals(State.ACTIVE, sim.snap().state());
        assertEquals(2, sim.snap().detail("gathered").value().value());
    }

    @Test
    void logsAreCountedByType() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopEvery(10, 30, 4, OAK);
        sim.chopEvery(34, 50, 4, REDWOOD);
        sim.to(60);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals(6, snap.detail("gathered:" + OAK).value().value());
        assertEquals(5, snap.detail("gathered:" + REDWOOD).value().value());
        assertEquals(11, snap.detail("gathered").value().value());
        assertEquals("Redwood logs", snap.detail("gathered:" + REDWOOD).label());
        assertEquals(REDWOOD, snap.detail("gathered:" + REDWOOD).itemId());
    }

    @Test
    void idleSuspendsThenExpiresAndTheSummaryStays() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        sim.to(63);
        assertEquals(State.ACTIVE, sim.snap().state());
        sim.to(64);
        assertEquals(State.SUSPENDED, sim.snap().state());
        assertEquals(SuspendReason.IDLE, sim.snap().suspendReason());
        // The clock stopped at the last real signal (tick 14), not when idleness was noticed: 4 ticks = 2 s.
        assertEquals(2, sim.snap().activeSeconds());

        sim.to(513);
        assertEquals(State.SUSPENDED, sim.snap().state());
        sim.to(514);
        CurrentActivitySnapshot ended = sim.snap();
        assertEquals(State.ENDED, ended.state());
        assertEquals(EndReason.EXPIRED, ended.endReason());
        assertEquals(2, ended.detail("gathered").value().value());
        assertEquals(1, sim.engine.history(sim.scope).size());

        assertTrue(sim.engine.clearSummary(sim.scope));
        assertTrue(sim.snap().inactive());
    }

    @Test
    void movingAwayLabelsTheGapAsTravel() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.engine.observe(sim.scope, new Observation.Position(0, 3200, 3200, 0));
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        sim.to(20);
        sim.engine.observe(sim.scope, new Observation.Position(20, 3260, 3200, 0));
        sim.to(64);
        assertEquals(State.SUSPENDED, sim.snap().state());
        assertEquals(SuspendReason.TRAVEL, sim.snap().suspendReason());
    }

    @Test
    void bankingSuspendsWithoutResettingTotalsAndStartsANewTrip() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        sim.chopAt(18, OAK);
        String session = sim.snap().sessionId();

        sim.bankTrip(30);
        CurrentActivitySnapshot banked = sim.snap();
        assertEquals(State.SUSPENDED, banked.state());
        assertEquals(SuspendReason.BANKING, banked.suspendReason());
        assertEquals(3, banked.detail("gathered").value().value());
        assertEquals(Evidence.OBSERVED, banked.detail("gathered").value().evidence());
        assertFalse(banked.currentTrip().open());
        assertEquals(Trip.CloseReason.BANKED, banked.currentTrip().closeReason());
        assertEquals(3, banked.currentTrip().gathered().get(OAK).longValue());

        sim.to(59);
        assertEquals(State.SUSPENDED, sim.snap().state());
        sim.chopAt(60, OAK);
        sim.to(64);
        CurrentActivitySnapshot resumed = sim.snap();
        assertEquals(State.ACTIVE, resumed.state());
        assertEquals(session, resumed.sessionId());
        assertEquals(4, resumed.detail("gathered").value().value());
        assertEquals(100, resumed.skill("Woodcutting").activityXp().value());
        assertEquals(2, resumed.tripCount());
        assertTrue(resumed.currentTrip().open());
        assertEquals(1, resumed.currentTrip().gathered().get(OAK).longValue());
        // Bank trip: opened at tick 30, activity resumed at tick 60 = 30 ticks = 18 s.
        assertEquals(18, resumed.bankingSeconds());
        // Depositing is a transfer: nothing dropped, nothing unexplained.
        assertNull(resumed.detail("dropped"));
        assertTrue(resumed.notices().stream().noneMatch(n -> n.contains("left the inventory")));
    }

    @Test
    void bankStaysOpenForeverWithoutExpiringButExpiresAfterItCloses() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        sim.to(30);
        sim.bankOpen();
        sim.to(2000);
        assertEquals(State.SUSPENDED, sim.snap().state());
        sim.bankClose();
        sim.to(2499);
        assertEquals(State.SUSPENDED, sim.snap().state());
        sim.to(2500);
        assertEquals(EndReason.EXPIRED, sim.snap().endReason());
    }

    @Test
    void loginPauseStopsTheClockRejectsObservationsAndResumesTheSameSession() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        sim.to(20);
        String session = sim.snap().sessionId();

        assertTrue(sim.engine.pause(sim.scope, 20));
        assertEquals(State.PAUSED, sim.snap().state());
        assertFalse(sim.engine.observe(sim.scope, new Observation.Tick(21)));
        assertFalse(sim.engine.pause(sim.scope, 21));

        assertTrue(sim.engine.resume(sim.scope, 220));
        sim.tick = 220;
        sim.resync();
        assertEquals(State.ACTIVE, sim.snap().state());
        assertEquals(session, sim.snap().sessionId());

        sim.chopAt(224, OAK);
        sim.to(230);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals(3, snap.detail("gathered").value().value());
        assertEquals(Evidence.OBSERVED, snap.detail("gathered").value().evidence());
        // Working time: ticks 10-20 and 220-230 = 20 ticks = 12 s. The 200 paused ticks count for nothing.
        assertEquals(12, snap.activeSeconds());
    }

    @Test
    void aLongPauseDoesNotUseUpTheGracePeriod() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        sim.to(20);
        sim.engine.pause(sim.scope, 20);
        sim.engine.resume(sim.scope, 5000);
        sim.tick = 5000;
        sim.resync();
        sim.to(5010);
        assertEquals(State.ACTIVE, sim.snap().state());
    }

    @Test
    void manualPauseCountsNothingAndKeepsXpApart() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        sim.to(20);
        assertTrue(sim.engine.manualPause(sim.scope, 20));
        assertEquals(State.PAUSED, sim.snap().state());
        sim.chopAt(24, OAK);
        sim.to(40);
        assertTrue(sim.engine.manualResume(sim.scope, 40));
        sim.resync();
        sim.chopAt(44, OAK);
        sim.to(50);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals(State.ACTIVE, snap.state());
        assertEquals(3, snap.detail("gathered").value().value());
        assertEquals(75, snap.skill("Woodcutting").activityXp().value());
        assertEquals(25, snap.xp().unattributed().get("Woodcutting").longValue());
        assertTrue(snap.xp().otherDuringActivity().isEmpty());
    }

    @Test
    void switchingAwayAndBackResumesTheSameSession() {
        ActivitySim sim = new ActivitySim(
            new ActivityEngine(List.of(WoodcuttingAdapter.create(), ActivitySim.testFishing())), 100_000, true);
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        String woodcutting = sim.snap().sessionId();

        sim.fishAt(30);
        assertEquals(WoodcuttingAdapter.ID, sim.snap().activityId());
        sim.fishAt(34);
        assertEquals("fishing-test", sim.snap().activityId());
        assertEquals(State.ACTIVE, sim.snap().state());

        sim.chopAt(50, OAK);
        assertEquals("fishing-test", sim.snap().activityId());
        sim.chopAt(54, OAK);
        sim.to(60);
        CurrentActivitySnapshot back = sim.snap();
        assertEquals(WoodcuttingAdapter.ID, back.activityId());
        assertEquals(woodcutting, back.sessionId());
        assertEquals(State.ACTIVE, back.state());
        assertEquals(4, back.detail("gathered").value().value());
        assertEquals(100, back.skill("Woodcutting").activityXp().value());
        assertEquals(2, back.tripCount());
        // Fishing XP never leaks into the woodcutting session.
        assertNull(back.skill("Fishing"));
        assertTrue(back.xp().otherDuringActivity().isEmpty());
    }

    @Test
    void comingBackAfterTheGracePeriodStartsANewSession() {
        ActivitySim sim = new ActivitySim(
            new ActivityEngine(List.of(WoodcuttingAdapter.create(), ActivitySim.testFishing())), 100_000, true);
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        String first = sim.snap().sessionId();
        for (long at = 30; at <= 600; at += 4) sim.fishAt(at);
        sim.chopAt(610, OAK);
        sim.chopAt(614, OAK);
        sim.to(620);
        CurrentActivitySnapshot fresh = sim.snap();
        assertEquals(WoodcuttingAdapter.ID, fresh.activityId());
        assertFalse(first.equals(fresh.sessionId()));
        assertEquals(2, fresh.detail("gathered").value().value());
        assertTrue(sim.engine.history(sim.scope).stream()
            .anyMatch(h -> h.sessionId().equals(first) && h.endReason() == EndReason.EXPIRED));
    }

    @Test
    void duplicateXpChatAndInventoryEventsAreCountedOnce() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopAt(10, OAK);
        sim.to(14);
        assertTrue(sim.engine.observe(sim.scope, new Observation.Chat(14, "dup-chat", "You get some logs.")));
        assertFalse(sim.engine.observe(sim.scope, new Observation.Chat(14, "dup-chat", "You get some logs.")));
        assertTrue(sim.engine.observe(sim.scope, new Observation.XpGain(14, "dup-xp", "Woodcutting", 25, 100_050)));
        assertFalse(sim.engine.observe(sim.scope, new Observation.XpGain(14, "dup-xp", "Woodcutting", 25, 100_050)));
        sim.carry(OAK, 1);
        sim.resync();
        sim.resync();
        sim.to(20);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals(2, snap.detail("gathered").value().value());
        assertEquals(Evidence.OBSERVED, snap.detail("gathered").value().evidence());
        assertEquals(50, snap.skill("Woodcutting").activityXp().value());
        assertEquals(2, snap.skill("Woodcutting").drops().value());
    }

    @Test
    void signalsMayArriveInAnyOrderWithinATick() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.to(10);                       // inventory, then XP, then chat
        sim.carry(OAK, 1);
        sim.woodcuttingXp(25);
        sim.chat("You get some logs.");
        sim.to(14);                       // XP, then chat, then inventory
        sim.woodcuttingXp(25);
        sim.chat("You get some logs.");
        sim.carry(OAK, 1);
        sim.to(18);                       // XP one tick before the rest
        sim.woodcuttingXp(25);
        sim.to(19);
        sim.chat("You get some logs.");
        sim.carry(OAK, 1);
        sim.to(25);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals(State.ACTIVE, snap.state());
        assertEquals(3, snap.detail("gathered").value().value());
        assertEquals(Evidence.OBSERVED, snap.detail("gathered").value().evidence());
        assertEquals(75, snap.skill("Woodcutting").activityXp().value());
    }

    @Test
    void anOlderTickIsRefused() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.to(20);
        assertFalse(sim.engine.observe(sim.scope, new Observation.Tick(5)));
        assertFalse(sim.engine.observe(sim.scope, new Observation.Chat(19, "late", "You get some logs.")));
        assertTrue(sim.snap().inactive());
    }

    @Test
    void aCutWithNoVisibleLogMakesTheTotalALowerBound() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        sim.to(18);                       // log basket / full inventory: chat and XP, no item
        sim.chat("You get some logs.");
        sim.woodcuttingXp(25);
        sim.to(24);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals(Evidence.PARTIAL, snap.detail("gathered").value().evidence());
        assertEquals(2, snap.detail("gathered").value().value());
        assertEquals(75, snap.skill("Woodcutting").activityXp().value());
        assertTrue(snap.notices().stream().anyMatch(n -> n.contains("never reached the inventory")));
    }

    @Test
    void aLogWithNoSecondWitnessIsNotCounted() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        sim.to(20);
        sim.carry(OAK, 1);                // picked up from the ground: no chat line, no XP
        sim.to(26);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals(2, snap.detail("gathered").value().value());
        assertEquals(Evidence.PARTIAL, snap.detail("gathered").value().evidence());
        assertTrue(snap.notices().stream().anyMatch(n -> n.contains("were not counted")));
    }

    @Test
    void filteredChatStillCountsWhenXpWitnessesTheLog() {
        ActivitySim sim = ActivitySim.woodcutting();
        for (long at = 10; at <= 18; at += 4) {
            sim.to(at);
            sim.woodcuttingXp(25);
            sim.carry(OAK, 1);
        }
        sim.to(24);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals(State.ACTIVE, snap.state());
        assertEquals(3, snap.detail("gathered").value().value());
        assertEquals(Evidence.OBSERVED, snap.detail("gathered").value().evidence());
    }

    @Test
    void xpAloneOrAnimationAloneNeverStartsAnActivity() {
        ActivitySim sim = new ActivitySim(
            new ActivityEngine(List.of(WoodcuttingAdapter.create(Set.of(879)))), 100_000, true);
        for (long at = 10; at <= 40; at += 2) {
            sim.to(at);
            sim.woodcuttingXp(500);
            sim.engine.observe(sim.scope, new Observation.Animation(at, 879));
        }
        sim.to(50);
        assertTrue(sim.snap().inactive());
        assertTrue(sim.engine.history(sim.scope).isEmpty());
    }

    @Test
    void choppingAnimationKeepsASlowTreeFromReadingAsIdle() {
        ActivitySim sim = new ActivitySim(
            new ActivityEngine(List.of(WoodcuttingAdapter.create(Set.of(879)))), 100_000, true);
        sim.chopAt(10, REDWOOD);
        sim.chopAt(14, REDWOOD);
        for (long at = 15; at <= 100; at++) {
            sim.to(at);
            sim.engine.observe(sim.scope, new Observation.Animation(at, 879));
        }
        assertEquals(State.ACTIVE, sim.snap().state());
        sim.to(149);
        assertEquals(State.ACTIVE, sim.snap().state());
        sim.to(150);
        assertEquals(State.SUSPENDED, sim.snap().state());
    }

    @Test
    void midSessionLoginShowsXpUnavailableAndIgnoresLogsAlreadyCarried() {
        // Already holding five logs when TPT first sees the inventory.
        ActivitySim sim = new ActivitySim(new ActivityEngine(List.of(WoodcuttingAdapter.create())), 100_000, false,
            java.util.Map.of(OAK, 5));
        for (long at = 10; at <= 18; at += 4) {
            sim.to(at);
            sim.chat("You get some logs.");
            sim.carry(OAK, 1);            // the host emits no XP while its verified feed is unavailable
        }
        sim.to(24);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals(State.ACTIVE, snap.state());
        assertEquals(3, snap.detail("gathered").value().value());
        assertEquals(Evidence.OBSERVED, snap.detail("gathered").value().evidence());
        assertFalse(snap.xp().feedAvailable());
        CurrentActivitySnapshot.SkillXp xp = snap.skill("Woodcutting");
        assertEquals(Evidence.UNAVAILABLE, xp.activityXp().evidence());
        assertEquals(Evidence.UNAVAILABLE, xp.xpPerHour().evidence());
        assertEquals(Evidence.UNAVAILABLE, xp.currentLevel().evidence());
        assertEquals(Evidence.UNAVAILABLE, xp.secondsToNextLevel().evidence());
        assertTrue(snap.notices().stream().anyMatch(n -> n.startsWith("XP:")));

        sim.engine.observe(sim.scope, new Observation.XpFeed(sim.tick, true, ""));
        sim.chopAt(28, OAK);
        sim.to(34);
        CurrentActivitySnapshot later = sim.snap();
        assertEquals(Evidence.PARTIAL, later.skill("Woodcutting").activityXp().evidence());
        assertEquals(25, later.skill("Woodcutting").activityXp().value());
        assertEquals(4, later.detail("gathered").value().value());
    }

    @Test
    void unknownInventoryChangesAreNeverTurnedIntoProgress() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        sim.to(20);
        sim.carry(5075, 1);               // an unrelated item appears
        sim.to(24);
        sim.carry(OAK, -1);               // a log vanishes with no bank and no drop (burned, fletched, used)
        sim.to(30);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals(2, snap.detail("gathered").value().value());
        assertEquals(Evidence.OBSERVED, snap.detail("gathered").value().evidence());
        assertNull(snap.detail("gathered:5075"));
        assertNull(snap.detail("dropped"));
        assertTrue(snap.notices().stream().anyMatch(n -> n.contains("left the inventory")));
    }

    @Test
    void droppingLogsIsRecordedAsDroppedAndGatheredIsNotReduced() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        sim.to(20);
        sim.engine.observe(sim.scope, new Observation.ItemAction(20, "Drop", OAK));
        sim.to(21);
        sim.carry(OAK, -1);
        sim.to(26);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals(2, snap.detail("gathered").value().value());
        assertEquals(1, snap.detail("dropped").value().value());
        assertTrue(snap.notices().stream().noneMatch(n -> n.contains("left the inventory")));
    }

    @Test
    void anXpLampAtTheBankIsUnattributedNotActivityXp() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        sim.chopAt(18, OAK);
        sim.to(30);
        sim.bankOpen();
        sim.to(31);
        sim.woodcuttingXp(5_000);
        sim.to(35);
        sim.bankClose();
        sim.chopAt(60, OAK);
        sim.to(66);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals(100, snap.skill("Woodcutting").activityXp().value());
        assertEquals(Evidence.PARTIAL, snap.skill("Woodcutting").activityXp().evidence());
        assertEquals(5_000, snap.xp().unattributed().get("Woodcutting").longValue());
        assertTrue(snap.notices().stream().anyMatch(n -> n.contains("no matching activity signal")));
    }

    @Test
    void anXpLampWhileActivelyCuttingIsNotCounted() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        sim.to(16);                       // two ticks after a cut, two before the next: no signal next to it
        sim.woodcuttingXp(5_000);
        sim.chopAt(18, OAK);
        sim.to(24);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals(State.ACTIVE, snap.state());
        assertEquals(75, snap.skill("Woodcutting").activityXp().value());
        assertEquals(Evidence.PARTIAL, snap.skill("Woodcutting").activityXp().evidence());
        assertEquals(3, snap.skill("Woodcutting").drops().value());
        assertEquals(5_000, snap.xp().unattributed().get("Woodcutting").longValue());
        assertEquals(3, snap.detail("gathered").value().value());
        assertEquals(Evidence.OBSERVED, snap.detail("gathered").value().evidence());
    }

    @Test
    void xpWithNoChatAndNoLogIsUnattributed() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        for (long at = 18; at <= 30; at += 4) {   // e.g. a log burned on the spot: XP only
            sim.to(at);
            sim.woodcuttingXp(25);
        }
        sim.to(36);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals(50, snap.skill("Woodcutting").activityXp().value());
        assertEquals(100, snap.xp().unattributed().get("Woodcutting").longValue());
        assertEquals(2, snap.detail("gathered").value().value());
    }

    @Test
    void xpInAnotherSkillIsOtherXp() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        sim.to(16);
        sim.engine.observe(sim.scope, new Observation.XpGain(16, "fm-1", "Firemaking", 60, 9_000));
        sim.to(20);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals(60, snap.xp().otherDuringActivity().get("Firemaking").longValue());
        assertTrue(snap.xp().unattributed().isEmpty());
        assertEquals(Evidence.OBSERVED, snap.skill("Woodcutting").activityXp().evidence());
    }

    @Test
    void aPickupWhileSuspendedDoesNotResumeTheSession() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        sim.to(70);
        assertEquals(State.SUSPENDED, sim.snap().state());
        sim.carry(OAK, 1);                // logs taken from the ground: no chat line, no XP
        sim.to(80);
        assertEquals(State.SUSPENDED, sim.snap().state());
        assertEquals(2, sim.snap().detail("gathered").value().value());
    }

    @Test
    void pickupsAloneNeverStartAnActivity() {
        ActivitySim sim = ActivitySim.woodcutting();
        for (long at = 10; at <= 30; at += 4) { sim.to(at); sim.carry(OAK, 1); }
        sim.to(40);
        assertTrue(sim.snap().inactive());
    }

    @Test
    void theEngineAsksForTheInventoryAfterLoginAndAfterEveryPause() {
        ActivityEngine engine = new ActivityEngine(List.of(WoodcuttingAdapter.create()));
        Object scope = new Object();
        assertFalse(engine.needsInventory(scope));
        engine.bind(scope, 0);
        assertTrue(engine.needsInventory(scope));
        assertFalse(engine.needsInventory(new Object()));
        engine.observe(scope, new Observation.Inventory(1, java.util.Map.of()));
        assertFalse(engine.needsInventory(scope));
        engine.pause(scope, 5);
        engine.resume(scope, 9);
        assertTrue(engine.needsInventory(scope));
        engine.observe(scope, new Observation.Inventory(9, java.util.Map.of(OAK, 3)));
        assertFalse(engine.needsInventory(scope));
        engine.manualPause(scope, 12);
        engine.observe(scope, new Observation.Inventory(13, java.util.Map.of(OAK, 4)));
        engine.manualResume(scope, 15);
        assertTrue(engine.needsInventory(scope));
    }

    @Test
    void ratesWaitForEnoughEvidenceThenUseExactArithmetic() {
        long start = VerifiedCounters.xpForLevel(60);
        ActivitySim sim = new ActivitySim(new ActivityEngine(List.of(WoodcuttingAdapter.create())), start, true);
        sim.chopEvery(10, 30, 4, OAK);
        sim.to(32);
        CurrentActivitySnapshot early = sim.snap();
        assertEquals(Evidence.UNAVAILABLE, early.skill("Woodcutting").xpPerHour().evidence());
        assertEquals(Evidence.UNAVAILABLE, early.detail("gathered").perHour().evidence());
        assertEquals(Evidence.UNAVAILABLE, early.skill("Woodcutting").secondsToNextLevel().evidence());
        assertEquals(60, early.skill("Woodcutting").currentLevel().value());

        int cuts = 6 + sim.chopEvery(34, 210, 4, OAK);
        sim.to(212);
        assertEquals(51, cuts);
        CurrentActivitySnapshot snap = sim.snap();
        // Working time: ticks 10-212 = 202 ticks = 121 s (0.6 s per tick, rounded down).
        assertEquals(121, snap.activeSeconds());
        assertEquals(121, snap.rateSeconds());
        CurrentActivitySnapshot.SkillXp xp = snap.skill("Woodcutting");
        assertEquals(1_275, xp.activityXp().value());
        assertEquals(Evidence.ESTIMATED, xp.xpPerHour().evidence());
        assertEquals(1_275L * 3600 / 121, xp.xpPerHour().value());
        assertEquals(51, snap.detail("gathered").value().value());
        assertEquals(Evidence.ESTIMATED, snap.detail("gathered").perHour().evidence());
        assertEquals(51L * 3600 / 121, snap.detail("gathered").perHour().value());

        long remaining = VerifiedCounters.xpForLevel(61) - (start + 1_275);
        assertEquals(60, xp.currentLevel().value());
        assertEquals(Evidence.OBSERVED, xp.xpToNextLevel().evidence());
        assertEquals(remaining, xp.xpToNextLevel().value());
        assertEquals(Evidence.ESTIMATED, xp.secondsToNextLevel().evidence());
        assertEquals((remaining * 121 + 1_274) / 1_275, xp.secondsToNextLevel().value());
        assertTrue(snap.notices().stream().anyMatch(n -> n.contains("early")));
    }

    @Test
    void unavailableXpFeedDoesNotHideAnObservedItemRate() {
        ActivitySim sim = new ActivitySim(new ActivityEngine(List.of(WoodcuttingAdapter.create())), 100_000, false);
        sim.engine.observe(sim.scope, new Observation.XpFeed(0, false, "XP feed offline"));
        for (long at : new long[] {10, 14, 18, 55, 90}) {
            sim.to(at);
            sim.chat("You get some logs.");
            sim.carry(OAK, 1);
        }
        sim.to(110);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals(60, snap.rateSeconds());
        assertEquals(Evidence.ESTIMATED, snap.detail("gathered").perHour().evidence());
        CurrentActivitySnapshot.SkillXp xp = snap.skill("Woodcutting");
        assertEquals(Evidence.UNAVAILABLE, xp.activityXp().evidence());
        assertEquals(Evidence.UNAVAILABLE, xp.xpPerHour().evidence());
        assertEquals("XP feed offline", xp.xpPerHour().note());
        assertEquals("XP feed offline", xp.secondsToNextLevel().note());
        assertEquals("XP unavailable", CurrentActivityText.of(snap).row("XP/hr").tag());
    }

    @Test
    void coverageOrMatchingGapsWithholdRateAndEtaButKeepAttributedXp() {
        for (boolean feedGap : new boolean[] {true, false}) {
            ActivitySim sim = new ActivitySim(new ActivityEngine(List.of(WoodcuttingAdapter.create(Set.of(879)))),
                VerifiedCounters.xpForLevel(61) - 200, true);
            sim.chopAt(10, OAK);
            sim.chopAt(14, OAK);
            sim.chopAt(18, OAK);
            sim.to(25);
            if (feedGap) {
                sim.engine.observe(sim.scope, new Observation.XpFeed(sim.tick, false, "XP feed offline"));
                sim.chat("You get some logs.");
                sim.carry(OAK, 1);
                sim.to(30);
                sim.engine.observe(sim.scope, new Observation.XpFeed(sim.tick, true, ""));
            } else sim.woodcuttingXp(40);
            for (long at = 31; at <= 110; at++) {
                sim.to(at);
                sim.engine.observe(sim.scope, new Observation.Animation(at, 879));
            }
            CurrentActivitySnapshot snap = sim.snap();
            assertEquals(60, snap.rateSeconds());
            CurrentActivitySnapshot.SkillXp xp = snap.skill("Woodcutting");
            assertEquals(Evidence.PARTIAL, xp.activityXp().evidence());
            assertEquals(75, xp.activityXp().value());
            assertEquals(Evidence.UNAVAILABLE, xp.xpPerHour().evidence());
            assertEquals(Evidence.UNAVAILABLE, xp.secondsToNextLevel().evidence());
            assertEquals(xp.activityXp().note(), xp.xpPerHour().note());
            assertEquals(xp.activityXp().note(), xp.secondsToNextLevel().note());
            assertEquals(Evidence.ESTIMATED, snap.detail("gathered").perHour().evidence());
            CurrentActivityText.View view = CurrentActivityText.of(snap);
            assertEquals("75+", view.row("Woodcutting XP").value());
            assertEquals(CurrentActivityText.DASH, view.row("XP/hr").value());
            assertEquals("XP unavailable", view.row("XP/hr").tag());
            assertEquals("XP unavailable", view.row("Next level in").tag());
        }
    }

    @Test
    void completeEvidenceAtSixtySecondsUsesTheObservedRateAndRemainder() {
        ActivitySim sim = new ActivitySim(new ActivityEngine(List.of(WoodcuttingAdapter.create(Set.of(879)))),
            VerifiedCounters.xpForLevel(61) - 200, true);
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        sim.chopAt(18, OAK);
        for (long at = 19; at <= 110; at++) {
            sim.to(at);
            sim.engine.observe(sim.scope, new Observation.Animation(at, 879));
            if (at == 109) {
                assertEquals(59, sim.snap().rateSeconds());
                assertEquals("warming up", CurrentActivityText.of(sim.snap()).row("XP/hr").tag());
            }
        }
        CurrentActivitySnapshot.SkillXp xp = sim.snap().skill("Woodcutting");
        assertEquals(60, sim.snap().rateSeconds());
        assertEquals(4_500, xp.xpPerHour().value());
        assertEquals(125, xp.xpToNextLevel().value());
        assertEquals(100, xp.secondsToNextLevel().value());
    }

    @Test
    void idleTimeIsRemovedFromTheRate() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopEvery(10, 210, 4, OAK);
        sim.to(400);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals(State.SUSPENDED, snap.state());
        // Last signal at tick 210: 200 working ticks = 120 s, however long the player then stood still.
        assertEquals(120, snap.activeSeconds());
        assertEquals(1_275L * 3600 / 120, snap.skill("Woodcutting").xpPerHour().value());
    }

    @Test
    void bankTimeIsInOrOutOfTheRateByPolicyAndBothAreReported() {
        for (boolean include : new boolean[] {true, false}) {
            ActivitySim sim = new ActivitySim(new ActivityEngine(List.of(WoodcuttingAdapter.create()),
                EnginePolicy.defaults().withBankingInRates(include)), 100_000, true);
            sim.chopEvery(10, 110, 4, OAK);
            sim.bankTrip(112);
            sim.chopEvery(162, 262, 4, OAK);
            sim.to(264);
            CurrentActivitySnapshot snap = sim.snap();
            assertEquals(52, snap.detail("gathered").value().value());
            // Working: ticks 10-112 and 162-264 = 204 ticks = 122 s. Bank trip: 112-162 = 50 ticks = 30 s.
            assertEquals(122, snap.activeSeconds());
            assertEquals(30, snap.bankingSeconds());
            long rateSeconds = include ? 152 : 122;
            assertEquals(rateSeconds, snap.rateSeconds());
            assertEquals(52L * 3600 / rateSeconds, snap.detail("gathered").perHour().value());
        }
    }

    @Test
    void timeToNextLevelIsNotApplicableAtLevel99() {
        long max = VerifiedCounters.xpForLevel(99) + 1_000;
        ActivitySim sim = new ActivitySim(new ActivityEngine(List.of(WoodcuttingAdapter.create())), max, true);
        sim.chopEvery(10, 210, 4, OAK);
        sim.to(212);
        CurrentActivitySnapshot.SkillXp xp = sim.snap().skill("Woodcutting");
        assertEquals(99, xp.currentLevel().value());
        assertEquals(Evidence.NOT_APPLICABLE, xp.secondsToNextLevel().evidence());
        assertEquals(Evidence.NOT_APPLICABLE, xp.xpToNextLevel().evidence());
        assertNotNull(xp.xpPerHour());
    }

    @Test
    void dismissEndsTheSessionAndIgnoresTheActivityUntilItGoesQuiet() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        sim.to(20);
        String first = sim.snap().sessionId();
        assertTrue(sim.engine.dismiss(sim.scope, 20));
        assertTrue(sim.snap().inactive());
        assertEquals(EndReason.DISMISSED, sim.engine.history(sim.scope).get(0).endReason());

        sim.chopEvery(24, 40, 4, OAK);
        sim.to(50);
        assertTrue(sim.snap().inactive());

        sim.chopAt(600, OAK);
        sim.chopAt(604, OAK);
        sim.to(610);
        assertEquals(State.ACTIVE, sim.snap().state());
        assertFalse(first.equals(sim.snap().sessionId()));
    }
}
