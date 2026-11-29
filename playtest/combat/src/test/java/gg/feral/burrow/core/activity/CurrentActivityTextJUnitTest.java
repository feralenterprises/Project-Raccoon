package gg.feral.burrow.core.activity;

import static gg.feral.burrow.core.activity.ActivitySim.OAK;
import static gg.feral.burrow.core.activity.ActivitySim.REDWOOD;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gg.feral.burrow.core.VerifiedCounters;
import gg.feral.burrow.core.activity.CurrentActivityText.Row;
import gg.feral.burrow.core.activity.CurrentActivityText.View;
import java.util.List;
import org.junit.jupiter.api.Test;

/** CA-BUILD-02: the words and evidence tags the minimal sidebar view shows. Synthetic observations only. */
class CurrentActivityTextJUnitTest {

    @Test
    void nothingTrackedMeansNoBannerAndNoRows() {
        ActivitySim sim = ActivitySim.woodcutting();
        View view = CurrentActivityText.of(sim.snap());
        assertFalse(view.visible());
        assertTrue(view.rows().isEmpty());
        // Signed in with nothing tracked: no rows, but the button stays so the view is always reachable.
        assertEquals(View.IDLE, view);
        assertEquals("CURRENT ACTIVITY \u00b7 none yet", view.banner());
        // Signed out: no button at all.
        assertEquals(View.HIDDEN, CurrentActivityText.of(null));
        assertEquals("", View.HIDDEN.banner());
    }

    @Test
    void aCandidateIsShownAsDetectingNotAsActive() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopAt(10, OAK);
        View view = CurrentActivityText.of(sim.snap());
        assertTrue(view.visible());
        assertEquals("Detecting… (not confirmed)", view.state());
        assertTrue(view.banner().endsWith("detecting"));
    }

    @Test
    void observedValuesCarryNoTagAndEstimatesSayEst() {
        long start = VerifiedCounters.xpForLevel(60);
        ActivitySim sim = new ActivitySim(new ActivityEngine(List.of(WoodcuttingAdapter.create())), start, true);
        sim.chopEvery(10, 110, 4, OAK);
        sim.chopEvery(114, 210, 4, REDWOOD);
        sim.to(212);
        View view = CurrentActivityText.of(sim.snap());
        assertEquals("Woodcutting", view.title());
        assertEquals("Active", view.state());
        assertEquals("WOODCUTTING · 51 logs", view.banner());

        assertEquals(new Row("Active time", "2m 01s", "", 0, false), view.row("Active time"));
        assertEquals(new Row("Logs", "51", "", 0, false), view.row("Logs"));
        assertEquals(new Row("Oak logs", "26", "", OAK, true), view.row("Oak logs"));
        assertEquals(new Row("Redwood logs", "25", "", REDWOOD, true), view.row("Redwood logs"));
        assertEquals(new Row("Logs/hr", "1,517", CurrentActivityText.ESTIMATE, 0, false), view.row("Logs/hr"));
        assertEquals(new Row("Woodcutting XP", "1,275", "", 0, false), view.row("Woodcutting XP"));
        assertEquals(CurrentActivityText.ESTIMATE, view.row("XP/hr").tag());
        assertEquals("37,933", view.row("XP/hr").value());
        assertTrue(view.row("Level").value().startsWith("60 ("));
        assertNotNull(view.row("XP left"), "The engine's observed XP remainder must be visible");
        assertEquals("", view.row("XP left").tag(), "XP remaining is observed, never ETA-derived");
        assertEquals(CurrentActivityText.ESTIMATE, view.row("Next level in").tag());
        assertNull(view.row("Bank trips"));
        assertEquals("Rates: Working time including bank trips (provisional)", view.rateBasis());
    }

    @Test
    void ratesShowADashWhileWarmingUp() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        sim.to(20);
        View view = CurrentActivityText.of(sim.snap());
        assertEquals(new Row("Logs/hr", CurrentActivityText.DASH, "warming up", 0, false), view.row("Logs/hr"));
        assertEquals(CurrentActivityText.DASH, view.row("XP/hr").value());
    }

    @Test
    void partialTotalsShowAPlusAndAtLeast() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        sim.to(18);
        sim.chat("You get some logs.");   // log basket: announced, never seen
        sim.woodcuttingXp(25);
        sim.to(24);
        View view = CurrentActivityText.of(sim.snap());
        assertEquals(new Row("Logs", "2+", CurrentActivityText.AT_LEAST, 0, false), view.row("Logs"));
        assertEquals(new Row("Oak logs", "2+", CurrentActivityText.AT_LEAST, OAK, true), view.row("Oak logs"));
        assertTrue(view.notes().stream().anyMatch(n -> n.contains("never reached the inventory")));
    }

    @Test
    void unmatchedXpIsItsOwnRowAndIsNotCounted() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        sim.to(16);
        sim.woodcuttingXp(5_000);         // XP lamp
        sim.engine.observe(sim.scope, new Observation.XpGain(16, "fm", "Firemaking", 60, 9_000));
        sim.to(22);
        View view = CurrentActivityText.of(sim.snap());
        assertEquals(new Row("Woodcutting XP", "50+", CurrentActivityText.AT_LEAST, 0, false), view.row("Woodcutting XP"));
        assertEquals(new Row("Unmatched Woodcutting XP", "5,000", CurrentActivityText.NOT_COUNTED, 0, false),
            view.row("Unmatched Woodcutting XP"));
        assertEquals(new Row("Other: Firemaking XP", "60", CurrentActivityText.NOT_COUNTED, 0, false),
            view.row("Other: Firemaking XP"));
        assertTrue(view.notes().contains("5,000 Woodcutting XP arrived with no matching activity signal "
            + "(XP lamp or a source TPT cannot see). Not counted."));
    }

    @Test
    void unavailableXpIsADashWithAReasonNeverZero() {
        ActivitySim sim = new ActivitySim(new ActivityEngine(List.of(WoodcuttingAdapter.create())), 100_000, false);
        sim.engine.observe(sim.scope, new Observation.XpFeed(0, false, "XP feed unavailable this login"));
        for (long at = 10; at <= 18; at += 4) { sim.to(at); sim.chat("You get some logs."); sim.carry(OAK, 1); }
        sim.to(24);
        View view = CurrentActivityText.of(sim.snap());
        assertEquals(new Row("Woodcutting XP", CurrentActivityText.DASH, "XP unavailable", 0, false), view.row("Woodcutting XP"));
        assertEquals("3", view.row("Logs").value());
        assertNull(view.row("Level"));
        assertTrue(view.notes().stream().anyMatch(n -> n.contains("XP feed unavailable this login")));
    }

    @Test
    void bankingIdleEndedAndPausedReadPlainly() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        sim.chopAt(18, OAK);
        sim.to(30);
        sim.bankOpen();
        View banking = CurrentActivityText.of(sim.snap());
        assertEquals("Banking · clock paused", banking.state());
        assertEquals("WOODCUTTING · banking", banking.banner());
        sim.to(33);
        sim.bankClose();
        View away = CurrentActivityText.of(sim.snap());
        assertEquals("Bank trip · clock paused", away.state());
        assertEquals("WOODCUTTING · bank trip", away.banner());
        assertTrue(away.notes().stream().anyMatch(n -> n.contains("excluded from the rate time")));
        sim.chopAt(60, OAK);
        sim.to(64);
        View resumed = CurrentActivityText.of(sim.snap());
        assertEquals("Active", resumed.state());
        assertEquals(new Row("Bank trips", "18s", "1 completed", 0, false), resumed.row("Bank trips"));
        assertEquals("4", resumed.row("Logs").value());

        sim.engine.pause(sim.scope, 64);
        assertEquals("Paused (hop, loading or manual)", CurrentActivityText.of(sim.snap()).state());
        sim.engine.resume(sim.scope, 70);
        sim.tick = 70;
        sim.resync();
        sim.to(120);
        assertEquals("Idle · clock paused", CurrentActivityText.of(sim.snap()).state());
        sim.to(700);
        View ended = CurrentActivityText.of(sim.snap());
        assertEquals("Ended · no activity for 5 minutes", ended.state());
        assertEquals("4", ended.row("Logs").value());
        assertNotNull(ended.row("Active time"));
    }

    @Test
    void droppedLogsAreListedAndGatheredIsNotReduced() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        sim.to(20);
        sim.engine.observe(sim.scope, new Observation.ItemAction(20, "Drop", OAK));
        sim.to(21);
        sim.carry(OAK, -1);
        sim.to(26);
        View view = CurrentActivityText.of(sim.snap());
        assertEquals("2", view.row("Logs").value());
        assertEquals(new Row("Logs dropped", "1", "any", 0, false), view.row("Logs dropped"));
    }

    @Test
    void condensedBankNotesExplainObservationSpanRatherThanBankingDuration() {
        List<String> condensed = CurrentActivityText.condenseNotes(List.of(
            "1:05  Banking (open)", "1:07  Back from the bank",
            "12:14  Banking (open)", "12:14  Resumed"));
        assertEquals(List.of("2 bank trips between 1:05 and 12:14"), condensed);
    }

    @Test
    void durationsAndNumbersAreFormattedForANarrowSidebar() {
        assertEquals("59s", CurrentActivityText.duration(59));
        assertEquals("4m 05s", CurrentActivityText.duration(245));
        assertEquals("1h 02m", CurrentActivityText.duration(3_725));
        assertEquals("0s", CurrentActivityText.duration(-5));
        assertEquals("1,234,567", CurrentActivityText.number(1_234_567));
    }
}
