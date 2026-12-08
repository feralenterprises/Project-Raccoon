import com.feralenterprises.raccoon.playtest.r02.fixture.*;
import com.feralenterprises.raccoon.playtest.r02.objective.*;
import java.lang.management.ManagementFactory;
import java.time.*;
import java.util.*;

public final class ObjectiveScaling {
    private static final AccountScope SCOPE = AccountScope.of("live-111111111111", 1);
    private static final Instant AT = Instant.parse("2026-12-08T00:00:00Z");
    private static volatile ObjectiveBook sink;

    private static ObjectiveBook book(int count) {
        var objectives = new ArrayList<Objective>();
        for (int i=0;i<count;i++) {
            objectives.add(new Objective(String.format(Locale.ROOT,"obj-%016x",i), "audit", "Synthetic objective",
                AT, Objective.State.ACTIVE, AT, List.of(Objective.Requirement.skillXp("firemaking","Firemaking",200000)),
                Set.of("firemaking"), Map.of()));
        }
        return new ObjectiveBook(SCOPE.account(),objectives,Map.of());
    }

    private static FixtureSnapshot snapshot(int count, boolean relevant) {
        var records = new ArrayList<ArchiveRecord>();
        for (int i=0;i<count;i++)
            records.add(new ArchiveRecord("audit-"+i,relevant ? "firemaking" : "agility",null,AT.plusSeconds(i+60L),
                Duration.ofSeconds(15),1,"actions",Evidence.quantity(10L,AT,"synthetic"),Map.of()));
        return FixtureSnapshot.builder(SCOPE).archive(Evidence.verified(true,AT,"audit"),records).build();
    }

    private static void sample(int size,int archive,boolean relevant) {
        var snapshot = snapshot(archive,relevant);
        var initial = book(size).observe(snapshot,AT.plusSeconds(5000));
        var bean = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        bean.setThreadCpuTimeEnabled(true);
        long tid=Thread.currentThread().getId(), cpu=bean.getCurrentThreadCpuTime(), allocated=bean.getThreadAllocatedBytes(tid);
        long[] timings=new long[40];
        for(int i=0;i<timings.length;i++) {
            long start=System.nanoTime();
            sink=initial.observe(snapshot,AT.plusSeconds(5000));
            if (sink != initial) throw new AssertionError("Equivalent archive changed the book");
            timings[i]=System.nanoTime()-start;
        }
        cpu=bean.getCurrentThreadCpuTime()-cpu;
        allocated=bean.getThreadAllocatedBytes(tid)-allocated;
        Arrays.sort(timings);
        System.out.printf(Locale.ROOT,"objectives=%d archive=%d relevant=%s n=40 median=%.3f p95=%.3f max=%.3f cpu_ms=%.3f KiB/op=%.1f book_reused=true%n",
            size,archive,relevant,timings[20]/1e6,timings[37]/1e6,timings[39]/1e6,cpu/1e6,allocated/40960.0);
    }

    public static void main(String[] args) {
        for(int objectives : new int[]{1,16,64}) for(int rows : new int[]{0,100,1000}) sample(objectives,rows,false);
        for(int objectives : new int[]{1,16,64}) sample(objectives,100,true);
    }
}
