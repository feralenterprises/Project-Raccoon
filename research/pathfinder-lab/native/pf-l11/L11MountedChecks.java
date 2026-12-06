package com.feralenterprises.raccoon.pathfinder.nativebridge;

import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.host.ClientPhase;
import com.feralenterprises.raccoon.playtest.r02.host.HostLifecycle;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.host.PlannerQualification;
import com.feralenterprises.raccoon.playtest.r02.host.PlannerQualification.Envelope;
import com.feralenterprises.raccoon.playtest.r02.host.ProfileGuard;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

public final class L11MountedChecks {
    private static final String ACCOUNT = LiveObservation.accountKey(42);
    private static final String OTHER = LiveObservation.accountKey(81);
    private static int checks;

    public static void main(String[] args) {
        try {
            run(Path.of(args[0]));
            System.out.println("PF-L11 actual mounted host: " + checks + " assertions");
            System.exit(0);
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.exit(1);
        }
    }

    private static void run(Path pkg) throws Exception {
        Path home = Files.createTempDirectory("pf-l11-mounted-synthetic-home-");
        Properties props = new Properties();
        props.setProperty("user.home", home.toString());
        props.setProperty(ProfileGuard.PROFILE_PROPERTY, home.toString());
        props.setProperty(HostLifecycle.PACKAGE, pkg.toAbsolutePath().toString());
        props.setProperty(HostLifecycle.MODE, HostLifecycle.MODE_PLAY);
        props.setProperty(HostLifecycle.RUN, "pf-l11-mounted");
        JPanel shell = new JPanel();
        HostLifecycle host = new HostLifecycle(props, new DefaultFontSource(), null,
            L11MountedChecks.class.getClassLoader(), shell, new JPanel());
        List<Envelope> delivered = new ArrayList<>();
        try {
            edt(() -> { host.start(home.resolve(".runelite"), () -> ClientPhase.SUSPENDED); return null; });
            long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
            while (!edt(() -> host.session() != null) && System.nanoTime() < deadline) Thread.sleep(25);
            check(edt(() -> host.session() != null && shell.getComponent(0) == host.session().shell()),
                "real HostLifecycle.mount attached the PLAY shell");

            // A policy without a sink exercises the disabled branch. Observe the successful display publication separately.
            PlannerQualification.Policy policy = new PlannerQualification.Policy(Duration.ofSeconds(6), Duration.ofMinutes(2));
            edt(() -> { host.setPlannerQualification(policy, null); return null; });
            host.gameState("LOGGED_IN");
            edt(() -> null);
            LiveObservation disabled = reading(ACCOUNT);
            host.live(disabled);
            FixtureSnapshot first = edt(() -> host.session().fixtures().current());
            check(first.scope().live() && first.scope().account().equals(ACCOUNT) && delivered.isEmpty(),
                "disabled mount still publishes live display");
            boolean refused = edt(() -> {
                try { host.session().setLiveAcceptance((s, o, saved) -> { }); }
                catch (IllegalStateException expected) { return true; }
                return false;
            });
            check(refused, "late mount hook setter refused after first live frame");

            // A real mount with a qualified sink: first eligible callback does not require a new frame.
            edt(() -> { host.setPlannerQualification(policy, delivered::add); return null; });
            LiveObservation continuing = reading(ACCOUNT);
            host.live(continuing);
            check(edt(() -> hasExact(host, delivered, continuing)),
                "mounted hook delivers the exact accepted continuing snapshot and origin");
            int scopeGeneration = edt(() -> host.session().fixtures().generation());
            for (String state : List.of("HOPPING", "LOADING")) {
                host.gameState(state);
                host.gameState("LOGGED_IN");
                LiveObservation resumed = reading(ACCOUNT);
                host.live(resumed);
                check(edt(() -> hasExact(host, delivered, resumed) && host.session().fixtures().generation() == scopeGeneration),
                    state + " preserves actual mounted display generation across fresh delivery");
            }
            LiveObservation replacement = reading(OTHER);
            host.live(replacement);
            check(edt(() -> hasExact(host, delivered, replacement) && delivered.get(delivered.size() - 1).snapshot.scope().account().equals(OTHER)),
                "mounted hook delivers exact new-scope publication");
            int count = edt(delivered::size);
            edt(() -> { host.setPlannerQualification(null, delivered::add); return null; });
            host.live(reading(OTHER));
            check(edt(() -> delivered.size() == count), "mounted configured sink receives zero deliveries without a policy");
            edt(() -> { host.stop(); return null; });
            host.live(reading(ACCOUNT));
            check(edt(() -> delivered.size() == count && host.session() == null), "stop unmounts and later deliveries are refused");
        } finally {
            edt(() -> { if (host.running()) host.stop(); return null; });
        }
    }

    private static LiveObservation reading(String key) {
        return LiveObservation.builder(key, Instant.now()).skill("firemaking", 50, 101333)
            .membersWorld(true).inventory(Map.of(1511, 3L)).build();
    }

    private static boolean hasExact(HostLifecycle host, List<Envelope> delivered, LiveObservation expected) {
        if (delivered.stream().filter(e -> e.origin == expected && e.snapshot == host.session().fixtures().current()).count() != 1)
            return false;
        return delivered.stream().filter(e -> e.origin == expected)
            .allMatch(e -> !e.qualified() && e.refusals.contains("no-mode-witness"));
    }

    private static <T> T edt(Callable<T> f) throws Exception {
        FutureTask<T> task = new FutureTask<>(f);
        SwingUtilities.invokeAndWait(task);
        return task.get();
    }

    private static void check(boolean result, String name) {
        if (!result) throw new AssertionError(name);
        checks++;
        System.out.println("PASS " + name);
    }
}
