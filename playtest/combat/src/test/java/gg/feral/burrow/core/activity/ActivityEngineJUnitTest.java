package gg.feral.burrow.core.activity;

import static gg.feral.burrow.core.activity.ActivitySim.OAK;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gg.feral.burrow.core.activity.ActivitySession.EndReason;
import gg.feral.burrow.core.activity.ActivitySession.State;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * CA-BUILD-01: engine rules that do not depend on one activity: account scope, the three separate lifecycles
 * (session, trip, assignment) and input validation. Synthetic observations only.
 */
class ActivityEngineJUnitTest {

    @Test
    void nothingIsAcceptedBeforeALoginIsBound() {
        ActivityEngine engine = new ActivityEngine(List.of(WoodcuttingAdapter.create()));
        Object scope = new Object();
        assertFalse(engine.observe(scope, new Observation.Tick(1)));
        assertTrue(engine.snapshot(scope).inactive());
        assertFalse(engine.snapshot(scope).xp().feedAvailable());
        assertTrue(engine.clear(scope).isEmpty());
    }

    @Test
    void anotherAccountSeesNothingAndTheOldScopeIsRetiredForGood() {
        ActivitySim a = ActivitySim.woodcutting();
        a.engine.observe(a.scope, new Observation.AssignmentProgress(5, "slayer", "task-1", "Abyssal demons", 120, 150));
        a.chopAt(10, OAK);
        a.chopAt(14, OAK);
        a.to(20);
        assertEquals(State.ACTIVE, a.snap().state());

        Object b = new Object();
        assertTrue(a.engine.bind(b, 0));

        assertTrue(a.engine.snapshot(a.scope).inactive());
        assertTrue(a.engine.history(a.scope).isEmpty());
        assertFalse(a.engine.observe(a.scope, new Observation.Tick(21)));
        assertFalse(a.engine.bind(a.scope, 0));

        CurrentActivitySnapshot fresh = a.engine.snapshot(b);
        assertTrue(fresh.inactive());
        assertTrue(fresh.assignments().isEmpty());
        assertTrue(a.engine.history(b).isEmpty());
        assertTrue(a.engine.assignments(b).isEmpty());
        assertFalse(fresh.xp().feedAvailable());
    }

    @Test
    void aStrangerScopeReadsAndWritesNothingWhileALoginIsActive() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.engine.observe(sim.scope, new Observation.AssignmentProgress(5, "slayer", "task-1", "Abyssal demons", 120, 150));
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        sim.to(20);
        Object stranger = new Object();
        assertTrue(sim.engine.snapshot(stranger).inactive());
        assertTrue(sim.engine.snapshot(stranger).assignments().isEmpty());
        assertTrue(sim.engine.history(stranger).isEmpty());
        assertTrue(sim.engine.assignments(stranger).isEmpty());
        assertFalse(sim.engine.observe(stranger, new Observation.Tick(21)));
        assertFalse(sim.engine.pause(stranger, 21));
        assertFalse(sim.engine.dismiss(stranger, 21));
        assertTrue(sim.engine.clear(stranger).isEmpty());
        // The real login is untouched.
        assertEquals(State.ACTIVE, sim.snap().state());
        assertEquals(2, sim.snap().detail("gathered").value().value());
    }

    @Test
    void anEqualButDifferentScopeObjectIsNotTheSameLogin() {
        ActivityEngine engine = new ActivityEngine(List.of(WoodcuttingAdapter.create()));
        String first = new String("login");
        String lookalike = new String("login");
        assertTrue(engine.bind(first, 0));
        assertFalse(engine.observe(lookalike, new Observation.Tick(1)));
        assertTrue(engine.snapshot(lookalike).inactive());
        assertTrue(engine.observe(first, new Observation.Tick(1)));
    }

    @Test
    void clearHandsBackTheInterruptedSessionAndKeepsNothing() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        sim.to(20);
        List<CurrentActivitySnapshot> finals = sim.engine.clear(sim.scope);
        assertEquals(1, finals.size());
        assertEquals(State.ENDED, finals.get(0).state());
        assertEquals(EndReason.INTERRUPTED, finals.get(0).endReason());
        assertEquals(2, finals.get(0).detail("gathered").value().value());
        assertTrue(sim.snap().inactive());
        assertFalse(sim.engine.bind(sim.scope, 0));
    }

    @Test
    void rebindingTheSameLoginIsANoOp() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        String session = sim.snap().sessionId();
        assertTrue(sim.engine.bind(sim.scope, 99));
        assertEquals(session, sim.snap().sessionId());
    }

    @Test
    void anAssignmentOutlivesSessionsTripsAndPauses() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.engine.observe(sim.scope, new Observation.AssignmentProgress(5, "slayer", "task-1", "Abyssal demons", 120, 150));
        assertEquals(1, sim.snap().assignments().size());

        sim.chopAt(10, OAK);
        sim.chopAt(14, OAK);
        sim.bankTrip(30);
        sim.engine.pause(sim.scope, 40);
        sim.engine.resume(sim.scope, 50);
        sim.tick = 50;
        sim.resync();
        sim.to(700);
        assertEquals(State.ENDED, sim.snap().state());

        Assignment kept = sim.engine.assignments(sim.scope).get(0);
        assertEquals(Assignment.State.OPEN, kept.state());
        assertEquals(120, kept.remaining().value());
        assertEquals(150, kept.original().value());
        assertEquals(5, kept.firstSeenTick());

        sim.engine.observe(sim.scope, new Observation.AssignmentProgress(710, "slayer", "task-1", "Abyssal demons", 0, 150));
        assertEquals(Assignment.State.COMPLETED, sim.engine.assignments(sim.scope).get(0).state());

        sim.engine.observe(sim.scope, new Observation.AssignmentProgress(720, "slayer", "task-2", "Gargoyles", 90, 0));
        Assignment next = sim.engine.assignments(sim.scope).get(0);
        assertEquals("task-2", next.key());
        assertEquals(720, next.firstSeenTick());
        assertEquals(Evidence.UNAVAILABLE, next.original().evidence());
        assertEquals(1, sim.engine.assignments(sim.scope).size());
    }

    @Test
    void anAssignmentDoesNotCreateOrChangeASession() {
        ActivitySim sim = ActivitySim.woodcutting();
        sim.engine.observe(sim.scope, new Observation.AssignmentProgress(5, "slayer", "task-1", "Abyssal demons", 120, 150));
        sim.to(50);
        assertTrue(sim.snap().inactive());
        assertEquals(1, sim.snap().assignments().size());
        assertTrue(sim.engine.history(sim.scope).isEmpty());
    }

    @Test
    void theChatLineThreeTimesConfirmsEvenWithNoOtherWitness() {
        ActivitySim sim = new ActivitySim(new ActivityEngine(List.of(WoodcuttingAdapter.create())), 100_000, false);
        sim.to(10);
        sim.chat("You get some logs.");
        sim.to(14);
        sim.chat("You get some logs.");
        assertEquals(State.PREPARING, sim.snap().state());
        sim.to(18);
        sim.chat("You get some logs.");
        sim.to(24);
        CurrentActivitySnapshot snap = sim.snap();
        assertEquals(State.ACTIVE, snap.state());
        // No log was ever seen in the inventory, so none is counted and the total is a lower bound.
        assertEquals(0, snap.detail("gathered").value().value());
        assertEquals(Evidence.PARTIAL, snap.detail("gathered").value().evidence());
    }

    @Test
    void invalidInputIsRejectedLoudly() {
        assertThrows(IllegalArgumentException.class, () -> new Observation.XpGain(1, "id", "Woodcutting", 0, 10));
        assertThrows(IllegalArgumentException.class, () -> new Observation.XpGain(1, "id", "Woodcutting", -5, 10));
        assertThrows(IllegalArgumentException.class, () ->
            new ActivityEngine(List.of(WoodcuttingAdapter.create(), WoodcuttingAdapter.create())));
        assertThrows(IllegalArgumentException.class, () ->
            new EnginePolicy(100, 2, 50, 10, 1, 15, 60, 3, 300, true, 20));
    }

    @Test
    void unavailableFactsNeverCarryANumber() {
        Fact fact = new Fact(Evidence.UNAVAILABLE, 999, "no source");
        assertEquals(0, fact.value());
        assertFalse(fact.present());
        assertTrue(Fact.partial(3, "at least").present());
    }
}
