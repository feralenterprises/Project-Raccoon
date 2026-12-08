import com.feralenterprises.raccoon.playtest.r02.assembly.R02Composition;
import com.feralenterprises.raccoon.playtest.r02.fixture.*;
import com.feralenterprises.raccoon.playtest.r02.host.*;
import com.feralenterprises.raccoon.playtest.r02.shared.*;
import com.feralenterprises.raccoon.ui.asset.*;
import com.feralenterprises.raccoon.ui.theme.*;
import java.awt.Component;
import java.awt.Container;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.lang.management.ManagementFactory;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.*;

public final class RefreshProbe {
    static String mode = "counts";
    static final Instant AT = Instant.parse("2026-12-08T00:00:00Z");
    static final String A = "live-111111111111", B = "live-222222222222";
    static final com.sun.management.ThreadMXBean BEAN = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();

    static final class Counts extends RepaintManager {
        long dirty, invalid;
        @Override public void addDirtyRegion(JComponent c, int x, int y, int w, int h) {
            dirty++;
            super.addDirtyRegion(c, x, y, w, h);
        }
        @Override public void addInvalidComponent(JComponent c) {
            invalid++;
            super.addInvalidComponent(c);
        }
    }

    static final class Mounted extends ContainerAdapter {
        final JComponent root;
        int adds, removes;
        Mounted(JComponent root) { this.root = root; if (mode.equals("counts")) watch(root, true); }
        void watch(Component child, boolean attach) {
            if (!(child instanceof Container)) return;
            Container c = (Container) child;
            if (attach) c.addContainerListener(this); else c.removeContainerListener(this);
            for (Component sub : c.getComponents()) watch(sub, attach);
        }
        @Override public void componentAdded(ContainerEvent e) { adds++; watch(e.getChild(), true); }
        @Override public void componentRemoved(ContainerEvent e) { removes++; watch(e.getChild(), false); }
    }

    static AssetProvider assets() {
        return new AssetProvider() {
            public BufferedImage art(ArtKey key) { return null; }
            public BufferedImage nativeSprite(NativeSprite s, Runnable ready) { return null; }
            public BufferedImage item(int i, int q, Runnable ready) { return null; }
            public String provenance() { return "Offscreen synthetic performance inputs"; }
        };
    }

    static FixtureSnapshot snapshot(String account, int epoch, int generation, int revision, int xp, int worn, int inventory, int bankQty) {
        var b = FixtureSnapshot.builder(AccountScope.of(account, epoch)).generation(generation).revision(revision);
        for (String s : AccountSkills.ALL) b.skill(s, new SkillObservation(Evidence.verified(35, AT, "Probe"),
            Evidence.verified(s.equals("agility") ? 23000L + xp : 23000L, AT, "Probe")));
        Map<Integer, Long> held = new LinkedHashMap<>();
        for (int n = 0; n < 1400; n++) held.put(40000 + n, 1L);
        held.put(995, (long) bankQty);
        b.container(new ContainerObservation(com.feralenterprises.raccoon.playtest.r02.fixture.Container.BANK, ContainerState.HISTORICAL, AT, "Probe", held));
        b.container(new ContainerObservation(com.feralenterprises.raccoon.playtest.r02.fixture.Container.INVENTORY, ContainerState.CURRENT, AT, "Probe", Map.of(385, (long) inventory)));
        b.container(new ContainerObservation(com.feralenterprises.raccoon.playtest.r02.fixture.Container.EQUIPMENT, ContainerState.CURRENT, AT, "Probe", Map.of(worn, 1L)));
        return b.build();
    }

    static void sample(String scenario, FixtureDispatcher f, Counts repaint, List<FixtureSnapshot> batch) {
        long thread = Thread.currentThread().getId(), allocated = BEAN.getThreadAllocatedBytes(thread), cpu = BEAN.getCurrentThreadCpuTime();
        long dirty = repaint.dirty, invalid = repaint.invalid;
        long[] time = new long[batch.size()];
        for (int i = 0; i < time.length; i++) {
            long start = System.nanoTime();
            if (!f.publish(batch.get(i))) throw new AssertionError("Snapshot was rejected");
            time[i] = System.nanoTime() - start;
        }
        Arrays.sort(time);
        int n = time.length;
        System.out.printf(Locale.ROOT, "%s n=%d median=%.3fms p95=%.3fms max=%.3fms EDTcpu=%.2fms KiB/op=%.1f dirty=%d invalid=%d failures=%d%n",
            scenario, n, time[n / 2] / 1e6, time[(int) Math.ceil(n * 0.95) - 1] / 1e6, time[n - 1] / 1e6,
            (BEAN.getCurrentThreadCpuTime() - cpu) / 1e6, (BEAN.getThreadAllocatedBytes(thread) - allocated) / 1024.0 / n,
            repaint.dirty - dirty, repaint.invalid - invalid, f.listenerFailures());
    }

    static List<FixtureSnapshot> batch(int generation, int start, int count, String kind) {
        List<FixtureSnapshot> result = new ArrayList<>();
        for (int i = 0; i < count; i++)
            result.add(snapshot(A, 1, generation, start + i, kind.equals("xp") ? i + 1 : 0,
                kind.equals("equipment") && i % 2 == 0 ? 4151 : 1323,
                kind.equals("inventory") ? i % 2 + 1 : 1, kind.equals("bank") ? 50 + i : 50));
        return result;
    }

    static void inspectMount(FixtureDispatcher f, PlaytestSession.Package pkg, List<RouteRegistration> production) {
        Counts repaint = new Counts();
        RepaintManager prior = RepaintManager.currentManager((JComponent) null);
        RepaintManager.setCurrentManager(repaint);
        try {
            Map<RouteId, Mounted> mounted = new EnumMap<>(RouteId.class);
            AtomicInteger constructions = new AtomicInteger();
            List<RouteRegistration> wrappers = new ArrayList<>();
            for (RouteRegistration r : production)
                wrappers.add(new RouteRegistration(r.route(), r.owner(), c -> {
                    long start = System.nanoTime();
                    JComponent view = r.factory().create(c);
                    System.out.printf(Locale.ROOT, "mount %s %.2fms%n", r.route(), (System.nanoTime() - start) / 1e6);
                    constructions.incrementAndGet();
                    mounted.put(r.route(), new Mounted(view));
                    return view;
                }));
            UiContext ui = new UiContext(new DefaultFontSource(), assets());
            R02Composition c = new R02Composition(ui, f, pkg.assets, wrappers, true);
            try {
                int generation = f.bind();
                c.start(snapshot(A, 1, generation, 1, 0, 1323, 1, 50));
                sample("home-only equivalent", f, repaint, batch(generation, 2, 30, "same"));
                for (RouteId r : RouteId.values()) if (!skip(r)) c.navigator().navigate(r.id());
                c.navigator().navigate(RouteId.HOME.id());
                int startListeners = f.listenerCount(), startUi = ui.listenerCount(), startMounts = constructions.get();
                for (int i = 0; i < 20; i++) for (RouteId r : RouteId.values()) if (!skip(r)) c.navigator().navigate(r.id());
                c.navigator().navigate(RouteId.HOME.id());
                System.out.printf("navigation rounds=20 mounts=%d->%d snapshot/appearance=%d->%d typography=%d->%d registered=%s%n",
                    startMounts, constructions.get(), startListeners, f.listenerCount(), startUi, ui.listenerCount(), mounted.keySet());
                for (String kind : mode.equals("counts") ? List.of("same", "xp", "equipment", "inventory", "bank") : List.of("same", "xp")) {
                    var readings = batch(generation, 100 + 100 * List.of("same", "xp", "equipment", "inventory", "bank").indexOf(kind), 30, kind);
                    mounted.values().forEach(m -> { m.adds = 0; m.removes = 0; });
                    sample("all probed; Home selected; " + kind, f, repaint, readings);
                    mounted.forEach((route, m) -> System.out.printf("  %s shown=%s attached=%s adds=%d removes=%d%n",
                        route, m.root.isShowing(), m.root.getParent() != null, m.adds, m.removes));
                }
                c.navigator().navigate(RouteId.BANK.id());
                c.accountUnavailable(com.feralenterprises.raccoon.ui.component.StateNotice.Presence.RECONNECTING, 2);
                System.out.printf("reconnect neutral route=%s listeners=%d%n", c.navigator().current(), f.listenerCount());
                f.publish(snapshot(A, 3, f.generation(), 1, 0, 1323, 1, 50));
                System.out.printf("same-account reconnect route=%s listeners=%d%n", c.navigator().current(), f.listenerCount());
                f.publish(snapshot(B, 4, f.bind(), 1, 0, 1323, 1, 50));
                System.out.printf("account switch route=%s listeners=%d%n", c.navigator().current(), f.listenerCount());
            } finally { c.dispose(); }
            System.out.printf("after disposal fixtureListeners=%d uiListeners=%d%n", f.listenerCount(), ui.listenerCount());
        } finally { RepaintManager.setCurrentManager(prior); }
    }

    static void inspectStore(Path directory) throws Exception {
        var store = new AccountStore(directory, (k, d) -> {});
        CountDownLatch diskEntered = new CountDownLatch(1), release = new CountDownLatch(1), loaded = new CountDownLatch(1);
        try {
            store.request(A, loaded::countDown);
            if (!loaded.await(5, TimeUnit.SECONDS)) throw new AssertionError("Synthetic cache failed to load");
            if (!store.submitIntelligenceWork(dir -> {
                diskEntered.countDown();
                try { release.await(10, TimeUnit.SECONDS); } catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
            }) || !diskEntered.await(5, TimeUnit.SECONDS)) throw new AssertionError("Worker did not park");
            SwingUtilities.invokeAndWait(() -> {
                Map<Integer, Long> items = new LinkedHashMap<>();
                for (int n = 0; n < 1400; n++) items.put(40000 + n, 1L);
                for (int i = 0; i < 80; i++)
                    store.update(A, LiveObservation.builder(A, AT.plusSeconds(i)).bank(items, AT).inventory(Map.of(385, i % 2 + 1L)).build());
                System.out.printf("held store worker: 80 changed readings, disk writes before release=%d%n", store.writes());
            });
            release.countDown();
            store.flush();
            System.out.printf("after release: disk writes=%d%n", store.writes());
        } finally { release.countDown(); store.close(); }
    }

    static boolean skip(RouteId route) { return mode.equals("without-chronicle") && route == RouteId.CHRONICLE; }

    public static void main(String... args) throws Exception {
        if (args.length > 2) mode = args[2];
        System.out.println("mode=" + mode);
        long start = System.nanoTime();
        var pkg = PlaytestSession.Package.load(Path.of(args[0]));
        var dispatcher = PlaytestSession.newDispatcher(pkg);
        var lanes = LaneDiscovery.load(RefreshProbe.class.getClassLoader(), Path.of(args[1]), pkg.root, dispatcher);
        System.out.printf(Locale.ROOT, "verified package and lane load %.2fms routes=%d%n", (System.nanoTime() - start) / 1e6, lanes.size());
        SwingUtilities.invokeAndWait(() -> inspectMount(dispatcher, pkg, lanes));
        inspectStore(Files.createTempDirectory("raccoon-perf-probe-"));
    }
}
