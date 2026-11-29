package gg.feral.burrow.core.activity;

import static gg.feral.burrow.core.activity.ActivitySim.OAK;
import static gg.feral.burrow.core.activity.ActivitySim.REDWOOD;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gg.feral.burrow.core.activity.CurrentActivityText.Row;
import org.junit.jupiter.api.Test;

/** Player-set goals: a target for one count, progress and an estimated time left. Synthetic observations only. */
class ActivityGoalJUnitTest {

    @Test
    void aGoalShowsProgressAndAnEstimatedTimeLeft() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopEvery(10, 30, 4, OAK);                    // 6 logs
        assertTrue(sim.engine.setGoal(sim.scope, "gathered:" + OAK, 100));
        int cuts = 6 + sim.chopEvery(34, 210, 4, OAK);    // 51 logs over 202 ticks = 121 s
        sim.to(212);
        CurrentActivitySnapshot.Goal goal = sim.snap().goal();
        assertEquals("Oak logs", goal.label());
        assertEquals(100, goal.target());
        assertEquals(cuts, goal.current().value());
        assertEquals(Evidence.OBSERVED, goal.current().evidence());
        assertEquals(Evidence.ESTIMATED, goal.secondsLeft().evidence());
        assertEquals(((100L - 51) * 121 + 50) / 51, goal.secondsLeft().value());

        CurrentActivityText.View view = CurrentActivityText.of(sim.snap());
        assertEquals(new Row("Goal", "100 oak logs", "", 0, false), view.row("Goal"));
        assertEquals(new Row("Progress", "51 / 100 (51%)", "", 0, true), view.row("Progress"));
        assertEquals(CurrentActivityText.ESTIMATE, view.row("Time left").tag());
        assertTrue(view.hasGoal());
    }

    @Test
    void timeLeftWaitsForARateAndSaysWhenTheGoalIsReached() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        sim.to(16);
        sim.engine.setGoal(sim.scope, "gathered", 3);
        assertEquals(Evidence.UNAVAILABLE, sim.snap().goal().secondsLeft().evidence());
        assertEquals("warming up", CurrentActivityText.of(sim.snap()).row("Time left").tag());
        sim.chopAt(18, OAK);
        sim.to(22);
        assertTrue(sim.snap().goal().reached());
        assertEquals("Goal reached", CurrentActivityText.of(sim.snap()).row("Time left").value());
        assertEquals("3 / 3 (100%)", CurrentActivityText.of(sim.snap()).row("Progress").value());
    }

    @Test
    void aGoalOnACountNotSeenYetStartsAtZero() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        sim.to(16);
        assertTrue(sim.engine.setGoal(sim.scope, "gathered:" + REDWOOD, 50));
        assertEquals(0, sim.snap().goal().current().value());
        assertEquals("Redwood logs", sim.snap().goal().label());
    }

    @Test
    void aPartialCountMakesProgressAtLeast() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        sim.to(18);
        sim.chat("You get some logs.");                   // log basket
        sim.woodcuttingXp(25);
        sim.to(24);
        sim.engine.setGoal(sim.scope, "gathered", 10);
        Row progress = CurrentActivityText.of(sim.snap()).row("Progress");
        assertEquals("2+ / 10 (20%)", progress.value());
        assertEquals(CurrentActivityText.AT_LEAST, progress.tag());
    }

    @Test
    void goalsAreRefusedWhenTheyCannotMeanAnything() {
        ActivitySim sim = ActivitySim.woodcutting();
        assertFalse(sim.engine.setGoal(sim.scope, "gathered", 10));          // nothing tracked
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        sim.to(16);
        assertFalse(sim.engine.setGoal(sim.scope, "gathered", 0));
        assertFalse(sim.engine.setGoal(sim.scope, "gathered:995", 10));      // coins: not a woodcutting count
        assertFalse(sim.engine.setGoal(sim.scope, "count:-1", 10));          // woodcutting has no counters
        assertFalse(sim.engine.setGoal(new Object(), "gathered", 10));       // another login
        assertNull(sim.snap().goal());
    }

    @Test
    void clearingRemovesTheGoalAndEndingTheSessionKeepsItInTheSummaryOnly() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        sim.to(16);
        sim.engine.setGoal(sim.scope, "gathered", 10);
        assertTrue(sim.engine.clearGoal(sim.scope));
        assertNull(sim.snap().goal());
        sim.engine.setGoal(sim.scope, "gathered", 10);
        sim.to(600);                                       // expired
        assertEquals(10, sim.snap().goal().target());       // visible in the ended summary
        assertTrue(CurrentActivityText.of(sim.snap()).goalChoices().isEmpty());
        assertFalse(sim.engine.setGoal(sim.scope, "gathered", 20));
    }

    @Test
    void countersCanBeGoalsToo() {
        ActivityEngine engine = new ActivityEngine(Activities.all(Activities.Animations.NONE));
        Object scope = new Object();
        engine.bind(scope, 0);
        engine.observe(scope, new Observation.XpFeed(0, true, ""));
        for (long t = 10; t <= 20; t += 5) {
            engine.observe(scope, new Observation.Tick(t));
            engine.observe(scope, new Observation.Chat(t, "c" + t, "You successfully cook a shark."));
            engine.observe(scope, new Observation.XpGain(t, "x" + t, "Cooking", 210, 2_000_000));
        }
        CurrentActivityText.View view = CurrentActivityText.of(engine.snapshot(scope));
        CurrentActivityText.GoalChoice cooked = view.goalChoices().stream()
            .filter(c -> c.label().equals("Cooked")).findFirst().orElseThrow();
        assertTrue(engine.setGoal(scope, cooked.key(), 28));
        assertEquals("3 / 28 (10%)", CurrentActivityText.of(engine.snapshot(scope)).row("Progress").value());
    }
}
