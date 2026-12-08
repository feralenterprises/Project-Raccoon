import com.feralenterprises.raccoon.playtest.r02.fixture.*;
import com.feralenterprises.raccoon.playtest.r02.host.*;
import java.lang.management.ManagementFactory;
import java.time.Instant;
import java.util.*;
public final class SnapshotBench {
  static final Instant AT = Instant.parse("2026-12-08T00:00:00Z");
  static final AccountScope SCOPE = AccountScope.of("live-123456789abc", 1);
  static volatile FixtureSnapshot published;
  static void run(int count) {
    var bank = new LinkedHashMap<Integer,Long>();
    var names = new LinkedHashMap<Integer,ObservedItem>();
    for (int n=1; n<=count; n++) { bank.put(n, 5L); names.put(n, new ObservedItem("Synthetic item " + n, null, 120L, false)); }
    var bean = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
    for (int round=0; round<2; round++) {
      long id = Thread.currentThread().getId(), bytes = bean.getThreadAllocatedBytes(id), start = System.nanoTime();
      double[] times = new double[1000];
      for (int i=0;i<times.length;i++) {
        long begun=System.nanoTime();
        var b = LiveObservation.builder(SCOPE.account(), AT).inventory(Map.of(1, 1L)).equipment(Map.of()).skill("agility", 35, 23_000 + i);
        if (count > 0) { b.bank(bank, AT); names.forEach(b::item); }
        published = LiveSnapshots.build(b.build(), SCOPE, 1, 1 + i);
        times[i]=(System.nanoTime()-begun)/1e6;
      }
      long alloc = bean.getThreadAllocatedBytes(id)-bytes;
      double wall=(System.nanoTime()-start)/1e6;
      Arrays.sort(times);
      if (round==1) System.out.printf(Locale.ROOT, "%d bank items n=%d: p50 %.3f ms p95 %.3f ms max %.2f ms, %.1f KiB/event, %.0f ms aggregate%n",
        count, times.length, times[500], times[949], times[999], alloc/1024.0/times.length, wall);
    }
  }
  public static void main(String[] args) { run(0); run(1400); }
}
