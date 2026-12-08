package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;

import com.feralenterprises.raccoon.playtest.r02.fixture.*;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteContext;
import com.feralenterprises.raccoon.playtest.r02.pathfinder.goals.Knowledge;
import com.feralenterprises.raccoon.ui.asset.*;
import com.feralenterprises.raccoon.ui.theme.*;
import java.awt.image.BufferedImage;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;

public final class PathfinderProbe {
    static final Instant AT = Instant.parse("2026-12-08T00:00:00Z");
    static Consumer<FixtureSnapshot> listener;
    static final Map<Integer,Long> STOCK = new LinkedHashMap<>();
    static final com.sun.management.ThreadMXBean THREADS = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();

    static FixtureSnapshot fixture(Knowledge k, long xp, long revision) {
        FixtureSnapshot.Builder b = FixtureSnapshot.builder(AccountScope.of("live-123456789abc", 1)).revision(revision);
        for (Knowledge.Node n : k.nodes.values()) {
            if ((n.isQuest() || n.isMiniquest()) && !n.name.contains(" - "))
                b.quest(n.name, Evidence.verified(QuestState.NOT_STARTED, AT, "Probe"));
        }
        b.questCoverage(Evidence.verified(Coverage.COMPLETE, AT, "Probe"));
        b.skill("agility", new SkillObservation( Evidence.verified(35, AT, "Probe"), Evidence.verified(xp, AT, "Probe")));
        b.container(new ContainerObservation(Container.BANK, ContainerState.CURRENT, AT, "Probe", STOCK));
        b.container(new ContainerObservation(Container.INVENTORY, ContainerState.CURRENT, AT, "Probe", Map.of()));
        b.container(new ContainerObservation(Container.EQUIPMENT, ContainerState.CURRENT, AT, "Probe", Map.of()));
        return b.build();
    }

    static void measure(String name, Runnable[] actions, int[] renders) {
        int count = renders[0];
        double[] ms = new double[actions.length];
        long id = Thread.currentThread().getId();
        long bytes = THREADS.getThreadAllocatedBytes(id);
        for (int i = 0; i < actions.length; i++) {
            long start = System.nanoTime();
            actions[i].run();
            ms[i] = (System.nanoTime() - start) / 1e6;
        }
        bytes = THREADS.getThreadAllocatedBytes(id) - bytes;
        Arrays.sort(ms);
        System.out.printf(Locale.ROOT, "%s n=%d p50=%.2fms p95=%.2fms max=%.2fms allocated=%.0f KiB/event observed-sidebar-replacements=%d%n",
            name, ms.length, ms[ms.length / 2], ms[(ms.length * 95 - 1) / 100], ms[ms.length - 1], bytes / 1024.0 / ms.length, renders[0] - count);
    }

    @SuppressWarnings("unchecked")
    public static void main(String[] args) throws Exception {
        for (int i = 1; i <= 800; i++) STOCK.put(i, 10L);
        Knowledge k = Knowledge.bundled();
        PathfinderData data = PathfinderData.load(LaneInputs.open(Path.of(args[0])));
        FixtureSnapshot first = fixture(k, 23_000, 1);
        FixtureSnapshot[] same = new FixtureSnapshot[50], next = new FixtureSnapshot[50];
        for (int i = 0; i < 50; i++) {
            same[i] = fixture(k, 23_000, i + 2);
            next[i] = fixture(k, 23_001 + i, i + 52);
        }
        SwingUtilities.invokeAndWait(() -> {
            UiContext ui = new UiContext(new DefaultFontSource(), new AssetProvider() {
                public BufferedImage art(ArtKey key) { return null; }
                public BufferedImage nativeSprite(NativeSprite sprite, Runnable ready) { return null; }
                public BufferedImage item(int id, int quantity, Runnable ready) { return null; }
                public String provenance() { return "Synthetic performance probe"; }
            });
            RouteContext context = (RouteContext) Proxy.newProxyInstance(RouteContext.class.getClassLoader(), new Class<?>[]{RouteContext.class},
                (proxy, method, params) -> {
                    switch (method.getName()) {
                        case "ui": return ui;
                        case "snapshot": return first;
                        case "onSnapshot": listener = (Consumer<FixtureSnapshot>) params[0]; return (Subscription) () -> {};
                        default: throw new UnsupportedOperationException(method.getName());
                    }
                });
            long start = System.nanoTime();
            PathfinderPanel panel = new PathfinderPanel(context, data);
            System.out.printf(Locale.ROOT, "cold panel construction %.2fms%n", (System.nanoTime() - start) / 1e6);
            int[] renders = {0};
            panel.addContainerListener(new java.awt.event.ContainerAdapter() {
                public void componentAdded(java.awt.event.ContainerEvent e) {
                    if (e.getChild() instanceof GoalSidebar) renders[0]++;
                }
            });
            start = System.nanoTime();
            panel.goals().setGoal("SONG_OF_THE_ELVES");
            System.out.printf(Locale.ROOT, "first Song of the Elves selection %.2fms, %d goal nodes%n", (System.nanoTime() - start) / 1e6, panel.goals().model().nodes.size());
            for (int i = 0; i < 12; i++) listener.accept(next[i]);
            listener.accept(first);
            measure("same account evidence", Arrays.stream(same).map(s -> (Runnable) () -> listener.accept(s)).toArray(Runnable[]::new), renders);
            measure("XP-only changes", Arrays.stream(next).map(s -> (Runnable) () -> listener.accept(s)).toArray(Runnable[]::new), renders);
            measure("switch Song of the Elves / Desert Treasure II",
                java.util.stream.IntStream.range(0, 40).mapToObj(i -> (Runnable) () -> panel.goals().setGoal(i % 2 == 0 ? "DESERT_TREASURE_II" : "SONG_OF_THE_ELVES")).toArray(Runnable[]::new), renders);
            panel.dispose();
        });
    }
}
