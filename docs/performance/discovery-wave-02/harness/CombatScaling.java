package com.feralenterprises.raccoon.playtest.r02.combat;

import gg.feral.burrow.core.*;
import java.lang.management.ManagementFactory;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public final class CombatScaling {
    private static final com.sun.management.ThreadMXBean THREADS =
        (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
    private static final ItemFacts FACTS = ItemFacts.catalogDerived();

    private static long workerId() {
        return Thread.getAllStackTraces().keySet().stream()
            .filter(thread -> thread.getName().equals("TrashPanda-Bank-Preload")).findFirst().orElseThrow().getId();
    }

    private static BestBankPreloader.Key key(String boss, String style) {
        if (!style.equals("hybrid")) return BestInBankSchedulingTest.key(boss, style);
        String method = TieredOutfitterCatalog.methods(boss).stream().filter(label -> label.startsWith("Hybrid"))
            .findFirst().orElseThrow();
        return new BestBankPreloader.Key(boss, method, TieredOutfitterCatalog.Tier.RECOMMENDED);
    }

    private static BestBankPreloader.Prepared request(BestBankPreloader planner, BestBankPreloader.Key key) throws Exception {
        var outcome = new CompletableFuture<BestBankPreloader.Prepared>();
        planner.request(key, outcome::complete);
        return outcome.get(30, TimeUnit.SECONDS);
    }

    private static void sample(BestBankPreloader planner, String label, BestBankPreloader.Key key, int n) throws Exception {
        long id = workerId();
        long caller = Thread.currentThread().getId();
        long startCpu = THREADS.getThreadCpuTime(id);
        long startBytes = THREADS.getThreadAllocatedBytes(id) + THREADS.getThreadAllocatedBytes(caller);
        long[] times = new long[n];
        int starts = planner.computations();
        long hits = planner.gearCacheHits();
        BestBankPreloader.Prepared outcome = null;
        for (int i = 0; i < n; i++) {
            long start = System.nanoTime();
            var next = request(planner, key);
            times[i] = System.nanoTime() - start;
            if (outcome != null && outcome != next) throw new AssertionError("Prepared cache did not reuse result");
            if (next.generation() != planner.generation() || next.plan() == null) throw new AssertionError("Unusable receipt");
            outcome = next;
        }
        Arrays.sort(times);
        System.out.printf(Locale.ROOT, "%s n=%d median=%.3f p95=%.3f max=%.3f worker_cpu_ms=%.3f caller+worker_KiB=%.1f computations=%d memoHits=%d verdict=%s%n",
            label, n, times[n/2]/1e6, times[(int)Math.ceil(n*.95)-1]/1e6, times[n-1]/1e6,
            (THREADS.getThreadCpuTime(id)-startCpu)/1e6, (THREADS.getThreadAllocatedBytes(id)+THREADS.getThreadAllocatedBytes(caller)-startBytes)/1024.0,
            planner.computations()-starts, planner.gearCacheHits()-hits, outcome.plan().verdict());
    }

    private static void run(String boss, String style, int size, OwnedGearStats.Focus focus, int limit, boolean transitions) throws Exception {
        var bank = BestInBankSchedulingTest.bigBank(size);
        if (bank.size() != size) throw new AssertionError("Fixture cannot supply " + size);
        var context = BestInBankSchedulingTest.members();
        var key = key(boss, style);
        String label = boss + "/" + style + "/" + size + "/" + focus + "/limit=" + limit;
        System.out.println("case " + label + " method=" + key.method());
        try (var planner = new BestBankPreloader(BestBankPreloader.knownProfiles())) {
            planner.pauseForOutfitter(true);
            planner.setFocus(focus);
            planner.setAssumptions(CombatAssumptions.DEFAULT.withSwitchLimit(boss, limit));
            planner.observe(BestInBankSchedulingTest.evidence(bank, 0), context, FACTS, Map.of());
            sample(planner, label + "/cold", key, 1);
            sample(planner, label + "/warm-equivalent", key, 7);
            if (!transitions) return;
            var original = request(planner, key).plan();
            planner.observe(BestInBankSchedulingTest.evidence(bank, 1), context, FACTS, Map.of());
            sample(planner, label + "/coin-only", key, 1);
            var coins = request(planner, key).plan();
            System.out.printf("coin-only output same verdict=%s gear=%s inventory=%s%n",
                original.verdict() == coins.verdict(), original.gear().equals(coins.gear()), original.inventory().equals(coins.inventory()));
            var changed = new LinkedHashMap<>(bank);
            changed.remove(12926);
            changed.remove(4151);
            changed.put(20997, 1);
            planner.observe(BestInBankSchedulingTest.evidence(changed, 2), context, FACTS, Map.of());
            sample(planner, label + "/gear-change", key, 1);
            planner.clear();
            planner.observe(BestInBankSchedulingTest.evidence(bank, 0), context, FACTS, Map.of());
            sample(planner, label + "/after-scope-clear", key, 1);
        }
    }

    private static void supersession() throws Exception {
        var bank = BestInBankSchedulingTest.bigBank(800);
        try (var planner = new BestBankPreloader(BestBankPreloader.knownProfiles())) {
            planner.pauseForOutfitter(true);
            planner.observe(BestInBankSchedulingTest.evidence(bank, 0), BestInBankSchedulingTest.members(), FACTS, Map.of());
            var deliveredOld = new AtomicInteger();
            var first = key("Zulrah", "hybrid");
            planner.request(first, result -> deliveredOld.incrementAndGet());
            long start = System.nanoTime();
            while (planner.computations() == 0 && System.nanoTime() - start < 3_000_000_000L) Thread.sleep(1);
            if (planner.computations() == 0) throw new AssertionError("Older calculation did not begin");
            for (int i = 0; i < 30; i++)
                planner.request(i % 2 == 0 ? key("Grotesque Guardians", "melee") : key("Scurrius", "melee"),
                    result -> deliveredOld.incrementAndGet());
            long selectedAt = System.nanoTime();
            var result = request(planner, key("Vorkath", "ranged"));
            System.out.printf(Locale.ROOT,"supersession submitted=32 computations=%d earlier_callbacks=%d latest_ms=%.3f latest=%s%n",
                planner.computations(), deliveredOld.get(), (System.nanoTime()-selectedAt)/1e6, result.key().boss());
        }
    }

    private static void shelfAndWilderness() {
        for (int size : new int[]{100,400,800,1400}) {
            var bank = BestInBankSchedulingTest.bigBank(size);
            var evidence = BestInBankSchedulingTest.evidence(bank,0);
            var expected = evidence.combined();
            long normalizeAt = System.nanoTime();
            long normalizeBytes = THREADS.getThreadAllocatedBytes(Thread.currentThread().getId());
            for (int i=0;i<400;i++) {
                var combined = evidence.combined();
                if (!combined.equals(expected)) throw new AssertionError("Repeated ownership merge changed");
            }
            System.out.printf(Locale.ROOT,"combined evidence bank=%d n=400 mean_ms=%.4f KiB/op=%.1f%n",size,
                (System.nanoTime()-normalizeAt)/400e6,(THREADS.getThreadAllocatedBytes(Thread.currentThread().getId())-normalizeBytes)/409600.0);
            var old = PrePotShelf.prepare(bank, null);
            long started = System.nanoTime(), bytes = THREADS.getThreadAllocatedBytes(Thread.currentThread().getId());
            for (int i = 0; i < 50; i++) {
                var candidate = PrePotShelf.prepare(bank, old);
                if (!Arrays.equals(candidate.ids(), old.ids())) throw new AssertionError("Shelf changed with equal stock");
            }
            System.out.printf(Locale.ROOT, "pre-pot bank=%d n=50 mean_ms=%.3f KiB/op=%.1f%n",size,
                (System.nanoTime()-started)/50e6,(THREADS.getThreadAllocatedBytes(Thread.currentThread().getId())-bytes)/51200.0);
        }
        for (String boss : List.of("Callisto","Venenatis","Vet'ion")) {
            var context = BestInBankSchedulingTest.members();
            var bank = BestInBankSchedulingTest.evidence(BestInBankSchedulingTest.bigBank(800),0);
            String method = TieredOutfitterCatalog.methods(boss).stream()
                .filter(name -> TieredOutfitterCatalog.find(boss, name, TieredOutfitterCatalog.Tier.RECOMMENDED) != null)
                .findFirst().orElseThrow();
            long started = System.nanoTime();
            for (int i=0;i<100;i++) {
                var result = BestBankPlanner.plan(boss, method, TieredOutfitterCatalog.Tier.RECOMMENDED,bank,context,FACTS);
                if (result.verdict() != BestBankPlanner.Verdict.NOT_AVAILABLE_WILDERNESS) throw new AssertionError(boss + " "+result.verdict());
            }
            System.out.printf(Locale.ROOT,"wilderness %s n=100 mean_ms=%.3f verdict=NOT_AVAILABLE_WILDERNESS%n",boss,(System.nanoTime()-started)/100e6);
        }
    }

    public static void main(String[] args) throws Exception {
        THREADS.setThreadCpuTimeEnabled(true);
        if (args.length > 0) {
            if (args[0].equals("profile")) {
                run("Zulrah","hybrid",1400,OwnedGearStats.Focus.BALANCED,4,false);
                return;
            }
            run("Zulrah","hybrid",1400,OwnedGearStats.Focus.BALANCED,4,false);
            run("Zulrah","hybrid",800,OwnedGearStats.Focus.DPS,4,false);
            run("Zulrah","hybrid",800,OwnedGearStats.Focus.DPS,1,false);
            shelfAndWilderness();
            return;
        }
        for (int size : new int[]{100, 400, 800, 1400}) {
            run("Vorkath", "ranged", size, OwnedGearStats.Focus.DPS, 4, size == 800);
            run("Zulrah", "hybrid", size, OwnedGearStats.Focus.BALANCED, 4, size == 800);
        }
        run("Zulrah", "hybrid", 800, OwnedGearStats.Focus.DPS, 1, false);
        run("Grotesque Guardians", "hybrid", 800, OwnedGearStats.Focus.DPS, 2, false);
        run("Dagannoth Kings", "magic", 400, OwnedGearStats.Focus.BALANCED, 4, false);
        run("Scurrius", "melee", 100, OwnedGearStats.Focus.DPS, 4, false);
        supersession();
    }
}
