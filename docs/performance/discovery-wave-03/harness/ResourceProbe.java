import com.feralenterprises.raccoon.playtest.r02.assembly.R02Composition;
import com.feralenterprises.raccoon.playtest.r02.fixture.*;
import com.feralenterprises.raccoon.playtest.r02.host.*;
import com.feralenterprises.raccoon.playtest.r02.shared.*;
import com.feralenterprises.raccoon.ui.theme.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.lang.management.ManagementFactory;
import java.lang.ref.WeakReference;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.*;

public final class ResourceProbe {
    static final com.sun.management.ThreadMXBean BEAN =
        (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
    static final Runtime VM = Runtime.getRuntime();

    static void edt(Runnable r) throws Exception { SwingUtilities.invokeAndWait(r); }
    static long cpu() { return BEAN.getCurrentThreadCpuTime(); }
    static long alloc() { return BEAN.getThreadAllocatedBytes(Thread.currentThread().getId()); }

    static long heap() throws Exception {
        for (int i=0; i<3; i++) { System.gc(); Thread.sleep(120); }
        return (VM.totalMemory() - VM.freeMemory())/1024;
    }

    static long gcCount() {
        return ManagementFactory.getGarbageCollectorMXBeans().stream().mapToLong(g -> g.getCollectionCount()).sum();
    }

    static int count(List<WeakReference<JComponent>> pages) {
        int held=0;
        for (var ref:pages) if(ref.get()!=null) held++;
        return held;
    }

    static void layout(java.awt.Container container) {
        container.doLayout();
        for(Component child:container.getComponents()) if(child instanceof java.awt.Container) layout((java.awt.Container) child);
    }

    static UiContext ui() { return new UiContext(new DefaultFontSource(), RefreshProbe.assets()); }

    static void assets(PlaytestSession.Package pkg, Path laneZip) throws Exception {
        var fixture = PlaytestSession.newDispatcher(pkg);
        var routes = LaneDiscovery.load(ResourceProbe.class.getClassLoader(),laneZip,pkg.root,fixture);
        var chronicle = routes.stream().filter(r -> r.route()==RouteId.CHRONICLE).findFirst().orElseThrow();
        for (String mode:List.of("authentic","portrait-ablated","portrait-and-style-ablated","authentic-repeat")) {
            var wrapped=new R02Assets() {
                public BufferedImage art(String id) { return pkg.assets.art(id); }
                public BufferedImage item(int id) { return pkg.assets.item(id); }
                public BufferedImage skillIcon(String skill) { return mode.equals("portrait-and-style-ablated") ? null : pkg.assets.skillIcon(skill); }
                public BufferedImage portrait(String key) { return mode.startsWith("portrait-") ? null : pkg.assets.portrait(key); }
            };
            edt(() -> {
                var f=PlaytestSession.newDispatcher(pkg);
                var view=new R02Composition(ui(),f,wrapped,List.of(chronicle),true);
                try {
                    int g=f.bind();
                    view.start(RefreshProbe.snapshot(RefreshProbe.A,1,g,1,0,1323,1,50));
                    view.navigator().navigate(RouteId.CHRONICLE.id());
                    for(int i=2;i<=5;i++) f.publish(RefreshProbe.snapshot(RefreshProbe.A,1,g,i,0,1323,1,50));
                    var snapshots=RefreshProbe.batch(g,20,12,"same");
                    long[] times=new long[12];
                    long bytes=alloc(), startCpu=cpu(), gc=gcCount();
                    for(int i=0;i<times.length;i++) {
                        long start=System.nanoTime();
                        if(!f.publish(snapshots.get(i))) throw new AssertionError("revision rejected");
                        times[i]=System.nanoTime()-start;
                    }
                    long cpuDelta=cpu()-startCpu, allocated=alloc()-bytes;
                    Arrays.sort(times);
                    System.out.printf(Locale.ROOT,"Chronicle publish %s n=%d median_ms=%.3f p95_ms=%.3f max_ms=%.3f EDTcpu_ms=%.2f KiB/op=%.1f GC_delta=%d%n",
                        mode,times.length,times[6]/1e6,times[11]/1e6,times[11]/1e6,cpuDelta/1e6,allocated/12288.0,gcCount()-gc);
                    if (!mode.equals("authentic-repeat")) return;
                    for(int width:new int[]{225,263,280,350}) for(double scale:new double[]{1,1.5,2}) {
                        var panel=view.shell();
                        panel.setSize(width,720);
                        layout(panel);
                        BufferedImage image=new BufferedImage((int)Math.ceil(width*scale),(int)Math.ceil(720*scale),BufferedImage.TYPE_INT_ARGB);
                        long[] paint=new long[8];
                        for(int j=-2;j<paint.length;j++) {
                            long start=System.nanoTime();
                            Graphics2D g2=image.createGraphics();
                            try { g2.scale(scale,scale); panel.paint(g2); }
                            finally { g2.dispose(); }
                            if(j>=0) paint[j]=System.nanoTime()-start;
                        }
                        Arrays.sort(paint);
                        System.out.printf(Locale.ROOT,"Chronicle paint width=%d scale=%.1f n=8 median_ms=%.3f max_ms=%.3f%n",
                            width,scale,paint[4]/1e6,paint[7]/1e6);
                    }
                } finally { view.dispose(); }
            });
        }
    }

    static void mountLifecycle(PlaytestSession.Package pkg,Path laneZip) throws Exception {
        long loadAt=System.nanoTime();
        var laneFixture=PlaytestSession.newDispatcher(pkg);
        var routes=LaneDiscovery.load(ResourceProbe.class.getClassLoader(),laneZip,pkg.root,laneFixture);
        System.out.printf(Locale.ROOT,"lane load background caller ms=%.2f routes=%d%n",(System.nanoTime()-loadAt)/1e6,routes.size());
        System.out.println("before composition heap_KiB="+heap()+" active_threads="+ManagementFactory.getThreadMXBean().getThreadCount());
        for(int cycle=0;cycle<3;cycle++) {
            FixtureDispatcher f=PlaytestSession.newDispatcher(pkg);
            List<WeakReference<JComponent>> old=new ArrayList<>(), next=new ArrayList<>();
            var refs=new java.util.concurrent.atomic.AtomicReference<>(old);
            List<RouteRegistration> wrapped=new ArrayList<>();
            for(RouteRegistration route:routes) wrapped.add(new RouteRegistration(route.route(),route.owner(), context -> {
                var component=route.factory().create(context);
                refs.get().add(new WeakReference<>(component));
                return component;
            }));
            final R02Composition[] holder={null};
            edt(() -> {
                long start=System.nanoTime();
                var view=new R02Composition(ui(),f,pkg.assets,wrapped,true);
                holder[0]=view;
                int g=f.bind();
                view.start(RefreshProbe.snapshot(RefreshProbe.A,1,g,1,0,1323,1,50));
                System.out.printf(Locale.ROOT,"composition first mounted route_ms=%.3f%n",(System.nanoTime()-start)/1e6);
                for(int n=0;n<3;n++) for(RouteId route:RouteId.values()) view.navigator().navigate(route.id());
                view.navigator().navigate(RouteId.HOME.id());
                long bytes=alloc(), started=System.nanoTime();
                for(var snapshot:RefreshProbe.batch(g,100,8,"xp")) if(!f.publish(snapshot)) throw new AssertionError("publication refused");
                System.out.printf(Locale.ROOT,"8 xp updates ms=%.2f EDT_KiB/op=%.1f listeners=%d%n",
                    (System.nanoTime()-started)/1e6,(alloc()-bytes)/8192.0,f.listenerCount());
            });
            long show=heap();
            long idleStart=System.nanoTime();
            long[] idle={0,0,0,0};
            edt(() -> { idle[0]=cpu(); idle[1]=alloc(); });
            Thread.sleep(1000);
            edt(() -> { idle[2]=cpu(); idle[3]=alloc(); });
            System.out.printf(Locale.ROOT,"idle_wall_ms=%.1f EDTcpu_ms=%.3f EDT_KiB=%.1f%n",
                (System.nanoTime()-idleStart)/1e6,(idle[2]-idle[0])/1e6,(idle[3]-idle[1])/1024.0);
            refs.set(next);
            edt(() -> {
                int g=f.bind();
                f.publish(RefreshProbe.snapshot(RefreshProbe.B,2,g,1,0,1323,1,50));
                if(!RefreshProbe.B.equals(f.current().scope().account())) throw new AssertionError("wrong account");
                holder[0].navigator().navigate(RouteId.BANK.id());
            });
            edt(() -> {});
            long swapped=heap();
            int oldAlive=count(old);
            edt(() -> { holder[0].dispose(); holder[0]=null; });
            edt(() -> {});
            long after=heap();
            System.out.printf("cycle=%d all_routes_heap_KiB=%d after_swap_heap_KiB=%d after_dispose_heap_KiB=%d old_pages_alive=%d/%d new_pages_after_dispose=%d/%d listeners=%d%n",
                cycle,show,swapped,after,oldAlive,old.size(),count(next),next.size(),f.listenerCount());
            if (f.listenerCount()!=0) throw new AssertionError("listeners retained after close");
        }
    }

    public static void main(String[] args) throws Exception {
        long started=System.nanoTime();
        var pkg=PlaytestSession.Package.load(Path.of(args[0]));
        System.out.printf(Locale.ROOT,"verified package load ms=%.2f%n",(System.nanoTime()-started)/1e6);
        if(args[2].equals("assets")) assets(pkg,Path.of(args[1])); else mountLifecycle(pkg,Path.of(args[1]));
    }
}
