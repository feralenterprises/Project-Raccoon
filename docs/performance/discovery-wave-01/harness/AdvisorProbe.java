package com.feralenterprises.raccoon.playtest.r02.combat;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.*;
import gg.feral.burrow.core.BestBankPreloader;
import java.lang.management.ManagementFactory;
import java.util.*;
import java.util.concurrent.*;
import javax.swing.SwingUtilities;
public final class AdvisorProbe {
    public static void main(String[] args) throws Exception {
        var bean = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        bean.setThreadCpuTimeEnabled(true);
        var bank = BestInBankSchedulingTest.bigBank(800);
        var snap = BestInBankSchedulingTest.live("live-123456789abc", bank, 0);
        var advisor = new BurrowCombatAdvisor((e,d) -> {});
        try {
            long tid = Thread.getAllStackTraces().keySet().stream().filter(t -> t.getName().equals("TrashPanda-Bank-Preload")).findFirst().orElseThrow().getId();
            var field = BurrowCombatAdvisor.class.getDeclaredField("preloader");
            field.setAccessible(true);
            var worker = (BestBankPreloader) field.get(advisor);
            request(advisor, snap, "cold Zulrah hybrid", "Zulrah", List.of("magic", "ranged"));
            request(advisor, snap, "cached Zulrah hybrid", "Zulrah", List.of("magic", "ranged"));
            request(advisor, snap, "uncached Vorkath ranged", "Vorkath", List.of("ranged"));
            PreloadProbe.sample(bean, worker, tid, "active advisor idle after requests", 12000);
        } finally { advisor.close(); }
    }
    private static void request(BurrowCombatAdvisor advisor, FixtureSnapshot snap, String label, String boss, List<String> styles) throws Exception {
        var done = new CompletableFuture<Plan>();
        long start = System.nanoTime();
        SwingUtilities.invokeAndWait(() -> advisor.bestInBank(snap, boss, styles, Mode.DPS, done::complete));
        var plan = done.get(15, TimeUnit.SECONDS);
        System.out.printf(Locale.ROOT, "%s %.1fms (%s)%n", label, (System.nanoTime() - start) / 1e6, plan.status);
    }
}
