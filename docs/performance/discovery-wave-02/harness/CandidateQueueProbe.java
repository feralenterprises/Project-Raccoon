package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;

import com.feralenterprises.raccoon.playtest.r02.fixture.*;
import java.lang.reflect.Field;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import javax.swing.SwingUtilities;

public final class CandidateQueueProbe {
    private static final Instant AT = Instant.parse("2026-12-08T00:00:00Z");

    public static void main(String[] args) throws Exception {
        Field field = GoalSession.class.getDeclaredField("PLANNER");
        field.setAccessible(true);
        ExecutorService executor = (ExecutorService) field.get(null);
        Field delegate = executor.getClass().getSuperclass().getDeclaredField("e");
        delegate.setAccessible(true);
        var queue = (ThreadPoolExecutor) delegate.get(executor);
        var held = new CountDownLatch(1);
        var open = new CountDownLatch(1);
        var published = new CountDownLatch(1);
        var callbacks = new AtomicInteger();
        List<String> publishedGoals = new CopyOnWriteArrayList<>();
        executor.execute(() -> {
            held.countDown();
            try { if (!open.await(15, TimeUnit.SECONDS)) throw new AssertionError("Blocker timed out"); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        });
        if (!held.await(4,TimeUnit.SECONDS)) throw new AssertionError("Could not park executor");
        try {
            SwingUtilities.invokeAndWait(() -> {
                var builder = FixtureSnapshot.builder(AccountScope.of("live-111111111111",1));
                var stock = new HashMap<Integer, Long>();
                for (int i=0;i<800;i++) stock.put(40000+i,1L);
                builder.container(new ContainerObservation(com.feralenterprises.raccoon.playtest.r02.fixture.Container.BANK,
                    ContainerState.CURRENT,AT,"audit",stock));
                long now = System.nanoTime();
                var goals = new GoalSession(builder.build(),Clock.fixed(AT,ZoneOffset.UTC)).planInBackground();
                System.out.printf(Locale.ROOT,"candidate constructor on EDT %.3f ms with worker parked, initial_model_present=%s%n",
                    (System.nanoTime()-now)/1e6,goals.model()!=null);
                goals.onChange(() -> {
                    callbacks.incrementAndGet();
                    publishedGoals.add(goals.goal());
                    published.countDown();
                });
                now = System.nanoTime();
                for (int i=0;i<500;i++) goals.setGoal(i%2==0 ? "ARDOUGNE_HARD" : "DRAGON_SLAYER_II");
                System.out.printf(Locale.ROOT,"burst submitted=500 queued=%d completed_before_release=%d EDT_ms=%.3f%n",
                    queue.getQueue().size(),queue.getCompletedTaskCount(),(System.nanoTime()-now)/1e6);
                if(queue.getQueue().size()!=500) throw new AssertionError("Queue count does not match publication burst");
            });
        } finally { open.countDown(); }
        long start = System.nanoTime();
        if (!published.await(20,TimeUnit.SECONDS)) throw new AssertionError("No latest callback");
        executor.submit(() -> {}).get(10,TimeUnit.SECONDS);
        SwingUtilities.invokeAndWait(() -> {});
        if (callbacks.get()!=1 || !publishedGoals.equals(List.of("DRAGON_SLAYER_II"))) throw new AssertionError(publishedGoals);
        System.out.printf(Locale.ROOT,"after release latest_ms=%.3f callbacks=%d pending=%d goal=%s%n",
            (System.nanoTime()-start)/1e6,callbacks.get(),queue.getQueue().size(),publishedGoals);
    }
}
