package com.feralenterprises.raccoon.playtest.r02.combat;
import gg.feral.burrow.core.*;
import gg.feral.burrow.core.BestBankPreloader.Key;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
public final class BankPlannerProbe {
    static final ItemFacts FACTS = ItemFacts.catalogDerived();
    static double ms(long start) { return (System.nanoTime() - start) / 1e6; }
    public static void main(String[] args) throws Exception {
        var bank = BestInBankSchedulingTest.bigBank(800);
        var context = BestInBankSchedulingTest.members();
        var profiles = BestBankPreloader.knownProfiles();
        String hybrid = TieredOutfitterCatalog.methods("Zulrah").stream().filter(m -> m.startsWith("Hybrid")).findFirst().orElseThrow();
        var zulrah = new Key("Zulrah", hybrid, Tier.RECOMMENDED);
        var vorkath = BestInBankSchedulingTest.key("Vorkath", "ranged");
        System.out.println("preload profiles=" + profiles.size() + " bank types=" + bank.size());
        try (BestBankPreloader pre = new BestBankPreloader(profiles)) {
            pre.pauseForOutfitter(true);
            pre.observe(BestInBankSchedulingTest.evidence(bank, 0), context, FACTS, Map.of());
            request(pre, "cold Zulrah hybrid", zulrah);
            request(pre, "cached Zulrah hybrid", zulrah);
            request(pre, "uncached Vorkath ranged", vorkath);
            AtomicBoolean on = new AtomicBoolean(true);
            Thread churn = BestInBankSchedulingTest.churn(pre, bank, context, on);
            try {
                Thread.sleep(150);
                AtomicLong ready = new AtomicLong();
                CountDownLatch done = new CountDownLatch(1);
                long start = System.nanoTime();
                pre.request(zulrah, plan -> { ready.set(System.nanoTime()); done.countDown(); });
                Thread.sleep(2000);
                on.set(false);
                churn.join();
                long settled = System.nanoTime();
                if (!done.await(15, TimeUnit.SECONDS)) throw new IllegalStateException("No plan after settling");
                System.out.printf(Locale.ROOT, "Zulrah during 2s of 25ms churn: total=%.1fms, after settle=%.1fms%n",
                    (ready.get() - start) / 1e6, (ready.get() - settled) / 1e6);
            } finally { on.set(false); churn.join(); }
        }
    }
    static void request(BestBankPreloader pre, String label, Key key) throws Exception {
        var result = new CompletableFuture<BestBankPreloader.Prepared>();
        long start = System.nanoTime();
        pre.request(key, result::complete);
        var prepared = result.get(15, TimeUnit.SECONDS);
        System.out.printf(Locale.ROOT, "%s: %.1fms (%s)%n", label, ms(start), prepared.plan().verdict());
    }
}
