package gg.feral.burrow.core.activity;

import static gg.feral.burrow.core.activity.ActivitySim.OAK;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gg.feral.burrow.core.ActivityTotals;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Rares, pets, value, timeline and saved totals. Synthetic observations only; not evidence of live behaviour. */
class DesignDataJUnitTest {
    static final int NEST = 5073;

    static ActivitySim withRares() {
        return new ActivitySim(new ActivityEngine(List.of(WoodcuttingAdapter.create().withRares(Activities.WOODCUTTING_RARES, 13322))), 100_000, true);
    }

    static ActivitySim started() {
        ActivitySim sim = withRares();
        sim.chopEvery(10, 30, 4, OAK);
        sim.to(32);
        return sim;
    }

    @Test
    void aNestPickedUpWhileChoppingIsARareWithItsItemId() {
        ActivitySim sim = started();
        sim.carry(NEST, 1);
        CurrentActivitySnapshot.Rare nest = sim.snap().rares().stream().filter(r -> r.itemId() == NEST).findFirst().orElseThrow();
        assertEquals(1, nest.count());
        assertTrue(sim.snap().timeline().stream().anyMatch(e -> e.text().contains("Bird nest")));
        CurrentActivityText.View v = CurrentActivityText.of(sim.snap());
        assertTrue(v.rares().stream().anyMatch(i -> i.itemId() == NEST));
    }

    @Test
    void aNestTakenOutOfTheBankIsNotARare() {
        ActivitySim sim = started();
        sim.bankOpen();
        sim.carry(NEST, 1);
        sim.bankClose();
        assertTrue(sim.snap().rares().stream().allMatch(r -> r.count() == 0));
    }

    @Test
    void thePetMessageIsLogged() {
        ActivitySim sim = started();
        sim.chat("You have a funny feeling like you're being followed.");
        assertTrue(sim.snap().timeline().stream().anyMatch(e -> e.text().contains("Beaver")));
    }

    @Test
    void valueIsAnEstimateAndUnknownPricesSaySo() {
        ActivitySim sim = started();
        assertFalse(sim.snap().estimatedValue().present());
        sim.engine.setPrices(id -> id == OAK ? 100 : -1);
        sim.to(33);
        assertEquals(Evidence.ESTIMATED, sim.snap().estimatedValue().evidence());
        assertEquals(600, sim.snap().estimatedValue().value());
    }

    @Test
    void theTimelineStartsWithStarted() {
        ActivitySim sim = started();
        assertTrue(sim.snap().timeline().get(0).text().startsWith("Started"));
    }

    @Test
    void finishedSessionsAreSavedOncePerAccountAndReloaded(@TempDir Path dir) throws Exception {
        ActivitySim sim = started();
        sim.engine.dismiss(sim.scope, sim.tick);
        CurrentActivitySnapshot ended = sim.engine.history(sim.scope).get(0);
        LocalDate day = LocalDate.of(2026, 11, 15);
        ActivityTotals a = ActivityTotals.open(dir, "account-a");
        assertTrue(a.record(ended, day));
        assertFalse(a.record(ended, day));
        assertEquals(6, a.allTime("woodcutting").get("gathered"));
        assertEquals(1, ActivityTotals.open(dir, "account-a").day("woodcutting", day).get("sessions"));
        assertEquals(0, ActivityTotals.open(dir, "account-b").allTime("woodcutting").get("sessions"));
        try (var files = Files.list(dir)) {
            assertTrue(files.noneMatch(f -> f.getFileName().toString().contains("account-a")));
        }
    }

    @Test
    void aDamagedTotalsFileIsSetAside(@TempDir Path dir) throws Exception {
        ActivityTotals.open(dir, "a");
        ActivitySim sim = started();
        sim.engine.dismiss(sim.scope, sim.tick);
        ActivityTotals t = ActivityTotals.open(dir, "a");
        t.record(sim.engine.history(sim.scope).get(0), LocalDate.of(2026, 11, 15));
        Path f;
        try (var files = Files.list(dir)) { f = files.filter(p -> p.toString().endsWith(".activity-totals.tsv")).findFirst().orElseThrow(); }
        Files.writeString(f, "garbage");
        ActivityTotals reopened = ActivityTotals.open(dir, "a");
        assertEquals(0, reopened.allTime("woodcutting").get("sessions"));
        assertTrue(reopened.note().contains("damaged"));
    }

    @Test
    void totalsRowsShowTodayAndAllTime() {
        ActivitySim sim = started();
        var live = ActivityTotals.of(sim.snap());
        var saved = new ActivityTotals.Totals(Map.of("sessions", 2L, "gathered", 40L, "seconds", 600L), java.util.Set.of("gathered"));
        CurrentActivityText.View v = CurrentActivityText.withTotals(CurrentActivityText.of(sim.snap()), sim.snap(), live, saved.plus(live));
        assertEquals("1 session", v.row("Today").value());
        assertEquals("3 sessions", v.row("All time").value());
        assertTrue(v.rows().stream().anyMatch(r -> r.value().equals("46+")));
    }
}
