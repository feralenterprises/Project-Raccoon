package gg.feral.burrow.core;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class BestBankPreloaderJUnitTest {
    @Test void pausesWhileOutfitterVisibleButSelectedProfileIsPreparedImmediately() throws Exception {
        var key=new BestBankPreloader.Key("Scurrius","Standard melee",TieredOutfitterCatalog.Tier.RECOMMENDED);
        try(var loader=new BestBankPreloader(List.of(key))) {
            loader.pauseForOutfitter(true);
            loader.observe(Map.of(11773,1));
            Thread.sleep(400);
            assertEquals(0,loader.preparedCount());
            CountDownLatch done=new CountDownLatch(1);
            AtomicReference<BestBankPreloader.Prepared> found=new AtomicReference<>();
            loader.request(key,p->{found.set(p);done.countDown();});
            assertTrue(done.await(3,TimeUnit.SECONDS));
            assertEquals(key,found.get().key());
            assertEquals(BestBankMatches.Status.EXACT,found.get().matches().get(10).status());
            assertEquals(1,loader.preparedCount());
        }
    }
    @Test void changeOfSnapshotInvalidatesPreviousOwnership() throws Exception {
        var key=new BestBankPreloader.Key("Scurrius","Standard melee",TieredOutfitterCatalog.Tier.RECOMMENDED);
        try(var loader=new BestBankPreloader(List.of(key))) {
            loader.pauseForOutfitter(true);
            long old=loader.observe(Map.of(11773,1));
            CountDownLatch first=new CountDownLatch(1);
            loader.request(key,p->first.countDown());
            assertTrue(first.await(3,TimeUnit.SECONDS));
            long next=loader.observe(Map.of(6737,1));
            assertTrue(next>old);
            assertTrue(loader.cached(key).isEmpty());
            CountDownLatch second=new CountDownLatch(1);
            AtomicReference<BestBankPreloader.Prepared> found=new AtomicReference<>();
            loader.request(key,p->{found.set(p);second.countDown();});
            assertTrue(second.await(3,TimeUnit.SECONDS));
            assertEquals(BestBankMatches.Status.NOT_OBSERVED,found.get().matches().get(10).status());
            loader.clear();
            assertEquals(0,loader.preparedCount());
            assertTrue(loader.cached(key).isEmpty());
        }
    }
    @Test void aHeldWorkerKeepsOnlyTheNewestPlanAndDropsRetiredScopeRequests() throws Exception {
        var worker = new ScheduledThreadPoolExecutor(1);
        var key = new BestBankPreloader.Key("Scurrius", "Standard melee", TieredOutfitterCatalog.Tier.RECOMMENDED);
        var held = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        worker.submit(() -> {
            held.countDown();
            try { assertTrue(release.await(5, TimeUnit.SECONDS)); }
            catch (InterruptedException stopped) { Thread.currentThread().interrupt(); }
        });
        try (var loader = new BestBankPreloader(List.of(key), worker)) {
            assertTrue(held.await(3, TimeUnit.SECONDS));
            loader.pauseForOutfitter(true);
            loader.observe(Map.of(11773, 1));
            var retired = new java.util.concurrent.atomic.AtomicInteger();
            for (int i = 0; i < 500; i++) loader.request(key, ignored -> retired.incrementAndGet());
            assertEquals(2, worker.getQueue().size(), "one plan task plus the periodic preload");
            loader.clear();
            loader.observe(Map.of(6737, 1));
            var latest = new CompletableFuture<BestBankPreloader.Prepared>();
            loader.request(key, latest::complete);
            assertEquals(2, worker.getQueue().size());
            release.countDown();

            var prepared = latest.get(10, TimeUnit.SECONDS);
            assertEquals(0, retired.get());
            assertEquals(1, loader.computations());
            assertEquals(Map.of(6737, 1), prepared.positiveOwned());
            assertEquals(loader.generation(), prepared.generation());
        } finally {
            release.countDown();
        }
    }

    @Test void combinedHoldingsAreImmutableAndScopedToTheObservation() {
        var observed = new BankEvidence(Map.of(995, 12, 561, 7), Map.of(995, 3), Map.of(995, 2),
            BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT, 1L, true, false);
        Map<Integer,Integer> combined = observed.combined();
        assertEquals(Map.of(995, 17, 561, 7), combined);
        assertSame(combined, observed.combined());
        assertThrows(UnsupportedOperationException.class, () -> combined.put(995, 1));
        var carried = observed.closed().withLiveCarried(Map.of(995, 20), Map.of(), 2L);
        assertEquals(Map.of(995, 20, 561, 7), carried.combined(), "overlapping historical quantities use max");
        assertNotSame(combined, carried.combined());
        assertEquals(17, observed.combined().get(995).intValue());
    }

    @Test void movesSlowlyAndDoesNotProcessAllProfilesInOneTick() throws Exception {
        var keys=BestBankPreloader.knownProfiles();
        // Build 20: 66 Build 19 profiles minus KBD's Wilderness profiles (never preloaded) plus new drafts.
        assertTrue(keys.size()>=60,"preloadable profiles "+keys.size());
        assertTrue(keys.stream().noneMatch(k->BossRegistry.wilderness(k.boss())),"no Wilderness profile is ever preloaded");
        try(var loader=new BestBankPreloader(keys)) {
            loader.observe(Map.of(11773,1));
            Thread.sleep(700);
            assertTrue(loader.preparedCount()>0);
            assertTrue(loader.preparedCount()<loader.profileCount());
        }
    }
}
