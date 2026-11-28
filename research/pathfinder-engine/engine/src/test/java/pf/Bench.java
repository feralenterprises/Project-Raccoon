package pf;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class Bench {
    private Bench() {}

    public static void main(String[] args) throws Exception {
        int samples = Integer.parseInt(args[0]);
        int warmup = Integer.parseInt(args[1]);
        System.out.printf("java=%s maxHeap=%d%n", System.getProperty("java.runtime.version"), Runtime.getRuntime().maxMemory());
        Catalog catalog = Main.catalog();
        Planner planner = new Planner(catalog);
        List<Snapshot> cohort = new ArrayList<>();
        List<String> labels = List.of("f2p-main-fresh","f2p-ironman-fresh","members-main-fresh","members-ironman-fresh",
                "unknown-membership-preferred","unknown-everything","bowfa-singer","bowfa-drop","bowfa-fresh");
        for (String id : labels.subList(0,6)) cohort.add(new Snapshot(EngineTests.read(id)));
        Map<String,Object> elf = EngineTests.bow("IRONMAN",true,1,150);
        EngineTests.fact(elf,"xp:crafting",0);
        cohort.add(new Snapshot(elf));
        cohort.add(new Snapshot(EngineTests.bow("IRONMAN",true,0,150)));
        cohort.add(new Snapshot(EngineTests.bow("IRONMAN",false,0,0)));
        for (int i=0; i<warmup; i++) {
            for (int j=0; j<cohort.size(); j++) planner.plan(cohort.get(j),j<6?EngineTests.DS1:EngineTests.BOW);
        }
        System.out.println("fixture,sample,ns,status,expansions,steps");
        for (int i=0; i<samples; i++) {
            for (int j=0; j<cohort.size(); j++) {
                long before = System.nanoTime();
                Planner.Result plan = planner.plan(cohort.get(j),j<6?EngineTests.DS1:EngineTests.BOW);
                long elapsed = System.nanoTime() - before;
                if (plan.expansions > 2400) throw new AssertionError("search cap violated");
                System.out.printf(Locale.ROOT,"%s,%d,%d,%s,%d,%d%n",labels.get(j),i,elapsed,
                        plan.status,plan.expansions,plan.steps.size());
            }
        }
        for (MemoryPoolMXBean memory : ManagementFactory.getMemoryPoolMXBeans()) {
            if (memory.getType()==MemoryType.HEAP)
                System.err.printf("peak heap pool %s bytes=%d%n",memory.getName(),memory.getPeakUsage().getUsed());
        }
        for (var collector : ManagementFactory.getGarbageCollectorMXBeans())
            System.err.printf("gc %s count=%d time_ms=%d%n",collector.getName(),collector.getCollectionCount(),collector.getCollectionTime());
    }
}
