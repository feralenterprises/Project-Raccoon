package com.feralenterprises.raccoon.playtest.r02.combat;
import gg.feral.burrow.core.*;
import java.lang.management.ManagementFactory;
import java.util.Locale;
import java.util.Map;
public final class PreloadProbe {
    public static void main(String[] args) throws Exception {
        var bean = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        bean.setThreadCpuTimeEnabled(true);
        var bank = BestInBankSchedulingTest.bigBank(800);
        var context = BestInBankSchedulingTest.members();
        try (BestBankPreloader pre = new BestBankPreloader(BestBankPreloader.knownProfiles())) {
            long tid = Thread.getAllStackTraces().keySet().stream().filter(t -> t.getName().equals("TrashPanda-Bank-Preload")).findFirst().orElseThrow().getId();
            sample(bean, pre, tid, "idle without bank evidence", 3000);
            pre.observe(BestInBankSchedulingTest.evidence(bank, 0), context, ItemFacts.catalogDerived(), Map.of());
            sample(bean, pre, tid, "unchanged bank, Outfitter hidden", 12_000);
        }
    }
    static void sample(com.sun.management.ThreadMXBean bean, BestBankPreloader pre, long tid, String label, long window) throws Exception {
        long cpu = bean.getThreadCpuTime(tid), allocated = bean.getThreadAllocatedBytes(tid), start = System.nanoTime();
        int count = pre.preparedCount();
        Thread.sleep(window);
        double seconds = (System.nanoTime() - start) / 1e9;
        System.out.printf(Locale.ROOT, "%s over %.1fs: new plans=%d cpu=%.3fs allocated=%.2f MiB%n",
            label, seconds, pre.preparedCount() - count, (bean.getThreadCpuTime(tid) - cpu) / 1e9,
            (bean.getThreadAllocatedBytes(tid) - allocated) / 1048576.0);
    }
}
