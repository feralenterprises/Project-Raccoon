package com.feralenterprises.raccoon.playtest.r02.panel.xpstash;

import com.feralenterprises.raccoon.playtest.r02.fixture.*;
import com.feralenterprises.raccoon.playtest.r02.panel.bank.LaneInputs;
import java.lang.management.ManagementFactory;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;

public final class XpStashProbe {
    private static final Instant AT = Instant.parse("2026-12-08T00:00:00Z");
    private static volatile Object sink;

    public static void main(String[] args) throws Exception {
        var data = XpData.load(LaneInputs.open(Path.of(args[0])));
        var engine = new XpEngine(data);
        var bean = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        for (String skill : List.of("Fletching", "Herblore")) for (int size : new int[]{100,400,800,1400}) {
            Map<Integer, Long> bank = new LinkedHashMap<>();
            for (int i=0;i<size;i++) bank.put(i+40000,1L);
            bank.put(1511,75000L);
            bank.put(249,1000L);
            var options = new XpEngine.Options();
            options.skill=skill;
            var snapshot = FixtureSnapshot.builder(AccountScope.of("live-111111111111",1))
                .container(new ContainerObservation(com.feralenterprises.raccoon.playtest.r02.fixture.Container.BANK,
                    ContainerState.CURRENT,AT,"fixture",bank))
                .skill(skill.toLowerCase(Locale.ROOT),new SkillObservation(Evidence.verified(90,AT,"fixture"),Evidence.quantity(5346332L,AT,"fixture")))
                .build();
            var expected = engine.calculate(snapshot,options);
            long id=Thread.currentThread().getId(), bytes=bean.getThreadAllocatedBytes(id), cpu=bean.getCurrentThreadCpuTime();
            long[] times = new long[80];
            for (int i=0;i<times.length;i++) {
                long start=System.nanoTime();
                var result=engine.calculate(snapshot,options);
                sink=result.projectedLevel();
                times[i]=System.nanoTime()-start;
                if(!Objects.equals(result.total,expected.total)) throw new AssertionError("output changed");
            }
            Arrays.sort(times);
            System.out.printf(Locale.ROOT,"xp stash %s bank=%d n=80 median=%.3f p95=%.3f max=%.3f cpu_ms=%.2f KiB/op=%.1f total=%s level=%s%n",
                skill,bank.size(),times[40]/1e6,times[75]/1e6,times[79]/1e6,(bean.getCurrentThreadCpuTime()-cpu)/1e6,
                (bean.getThreadAllocatedBytes(id)-bytes)/81920.0,expected.total,expected.projectedLevel());
        }
    }
}
