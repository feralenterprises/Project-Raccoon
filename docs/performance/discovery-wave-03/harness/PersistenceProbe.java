import com.feralenterprises.raccoon.playtest.r02.fixture.*;
import com.feralenterprises.raccoon.playtest.r02.host.*;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.SwingUtilities;

public final class PersistenceProbe {
    static final Instant AT=Instant.parse("2026-12-08T00:00:00Z");
    static String key(int n) { return String.format(Locale.ROOT,"live-%012x",n); }
    static LiveObservation reading(String key, Map<Integer,Long> bank, int sequence) {
        return LiveObservation.builder(key,AT.plusSeconds(sequence)).bank(bank,AT)
            .inventory(Map.of(385,sequence%2+1L)).skill("agility",40,40000+sequence).build();
    }

    static void edt(Runnable work) throws Exception { SwingUtilities.invokeAndWait(work); }

    static void restore(Path directory, boolean switchAccount) throws Exception {
        var store=new AccountStore(directory,(a,b)->{});
        CountDownLatch held=new CountDownLatch(1), release=new CountDownLatch(1);
        AtomicInteger publications=new AtomicInteger(), rejected=new AtomicInteger(), epoch=new AtomicInteger();
        AtomicInteger lastForeign=new AtomicInteger();
        var f=new FixtureDispatcher(TestFixtures.registry(),new FixtureClock(AT));
        Map<Integer,Long> bank=Map.of(385,50L);
        f.setOnPublication(s->{
            publications.incrementAndGet();
            if (switchAccount && s.scope().account().equals(key(1)) && epoch.get()>1) lastForeign.incrementAndGet();
        });
        var frame=new LiveFrame(f,epoch::incrementAndGet,(a,b)->{if(b.equals("restore discarded (scope changed)")) rejected.incrementAndGet();},store);
        store.submitIntelligenceWork(dir->{
            held.countDown();
            try { release.await(6,TimeUnit.SECONDS); }
            catch(InterruptedException e){Thread.currentThread().interrupt();}
        });
        if(!held.await(3,TimeUnit.SECONDS)) throw new AssertionError("worker not held");
        try {
            edt(()->{
                for(int i=0;i<60;i++) if(!frame.publish(reading(key(1),bank,i))) throw new AssertionError("publish rejected");
                if(switchAccount) frame.publish(reading(key(2),Map.of(554,90L),0));
            });
            int before=publications.get();
            release.countDown();
            store.flush();
            edt(()->{});
            System.out.printf("restore switch=%s before=%d after=%d extra=%d fenced=%d foreign_after_switch=%d%n",switchAccount,
                before,publications.get(),publications.get()-before,rejected.get(),lastForeign.get());
            if(lastForeign.get()!=0) throw new AssertionError("foreign restored snapshot");
            if(switchAccount && !f.current().scope().account().equals(key(2))) throw new AssertionError("account switch lost");
        } finally {
            release.countDown();
            edt(()->{frame.end();store.close();});
        }
    }

    static long heap() throws Exception {
        var vm=Runtime.getRuntime();
        for (int i=0;i<3;i++){ System.gc(); Thread.sleep(100); }
        return (vm.totalMemory()-vm.freeMemory())/1024;
    }

    static void loadedCache(Path directory) throws Exception {
        var store=new AccountStore(directory,(a,b)->{});
        try {
            Map<Integer,Long> bank=new LinkedHashMap<>();
            for(int i=0;i<1400;i++) bank.put(i+40000,3L);
            long before=heap();
            for(int end:List.of(10,40,100)) {
                int first=end==10?0:end==40?10:40;
                for(int i=first;i<end;i++){
                    var loaded=new CountDownLatch(1);
                    store.request(key(i),loaded::countDown);
                    if(!loaded.await(5,TimeUnit.SECONDS))throw new AssertionError("restore timeout");
                    int account=i;
                    edt(()->store.update(key(account),reading(key(account),bank,0)));
                }
                store.flush();
                edt(()->{});
                long retained=heap();
                int cached=0;
                for(int i=0;i<end;i++) if(store.cached(key(i))!=null)cached++;
                try(var files=Files.list(directory)) {
                    long bytes=0, count=0;
                    for(var it=files.iterator();it.hasNext();){var p=it.next();bytes+=Files.size(p);count++;}
                    System.out.printf("account cache n=%d cached=%d postgc_KiB=%d delta_KiB=%d saved_files=%d saved_bytes=%d writes=%d%n",
                        end,cached,retained,retained-before,count,bytes,store.writes());
                }
            }
        } finally { store.close(); }
    }

    static void diagnostics(Path directory) throws Exception {
        for(boolean file:List.of(false,true)) {
            var log=file?RunRecord.in(directory):RunRecord.memory();
            long before=heap();
            var times=new long[4096];
            edt(()->{
                for(int i=0;i<times.length;i++){
                    long start=System.nanoTime();
                    log.event("synthetic", "phase stable sample fixed");
                    times[i]=System.nanoTime()-start;
                }
            });
            Arrays.sort(times);
            long retained=heap()-before;
            System.out.printf(Locale.ROOT,"diagnostics file=%s n=%d median_us=%.2f p95_us=%.2f max_us=%.2f heap_delta_KiB=%d retained_lines=%d disk_bytes=%d%n",
                file,times.length,times[2048]/1e3,times[3891]/1e3,times[4095]/1e3,retained,log.lines().size(),file?Files.size(directory.resolve("events.log")):0);
        }
    }

    public static void main(String[] args) throws Exception {
        Path parent=Files.createTempDirectory("raccoon-wave3-");
        try {
            restore(Files.createDirectory(parent.resolve("equivalent")),false);
            restore(Files.createDirectory(parent.resolve("switch")),true);
            loadedCache(Files.createDirectory(parent.resolve("loaded")));
            diagnostics(Files.createDirectory(parent.resolve("diagnostics")));
        } finally {
            try(var paths=Files.walk(parent)){
                for(Path p:paths.sorted(Comparator.reverseOrder()).toArray(Path[]::new)) Files.deleteIfExists(p);
            }
        }
    }
}
