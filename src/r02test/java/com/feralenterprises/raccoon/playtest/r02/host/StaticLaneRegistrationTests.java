package com.feralenterprises.raccoon.playtest.r02.host;

import com.feralenterprises.raccoon.playtest.r02.assembly.BundledCatalogs;
import com.feralenterprises.raccoon.playtest.r02.assembly.R02Composition;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureClock;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.shared.Lane;
import com.feralenterprises.raccoon.playtest.r02.shared.R02Assets;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteRegistration;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import javax.swing.SwingUtilities;

public final class StaticLaneRegistrationTests {
    private StaticLaneRegistrationTests() { }
    private static List<List<RouteRegistration>> valid() {
        List<List<RouteRegistration>> lanes = new ArrayList<>();
        for (Lane lane : Lane.values()) {
            List<RouteRegistration> routes = new ArrayList<>();
            for (RouteId route : lane.routes()) routes.add(new RouteRegistration(route, lane.name(), c -> null));
            lanes.add(routes);
        }
        return lanes;
    }
    private static void rejects(Runnable run) {
        try { run.run(); } catch (IllegalStateException expected) { return; }
        throw new AssertionError("invalid route registration accepted");
    }
    public static void main(String[] args) throws Exception {
        if (args.length == 1 && "--bundled".equals(args[0])) {
            bundled();
            return;
        }
        if (StaticLaneRegistration.complete(valid()).size() != RouteId.values().length)
            throw new AssertionError("not all routes registered");
        List<List<RouteRegistration>> missing = valid();
        missing.get(0).remove(0);
        rejects(() -> StaticLaneRegistration.complete(missing));
        List<List<RouteRegistration>> duplicate = valid();
        duplicate.get(0).add(duplicate.get(0).get(0));
        rejects(() -> StaticLaneRegistration.complete(duplicate));
        List<List<RouteRegistration>> foreign = valid();
        foreign.get(0).add(foreign.get(1).get(0));
        rejects(() -> StaticLaneRegistration.complete(foreign));
        List<List<RouteRegistration>> wrongOwner = valid();
        wrongOwner.get(0).set(0, new RouteRegistration(wrongOwner.get(0).get(0).route(), "wrong", c -> null));
        rejects(() -> StaticLaneRegistration.complete(wrongOwner));
        if (!StaticLaneRegistration.load(null, null, null).isEmpty()) throw new AssertionError("no-input preview changed");
        Path bad = Files.createTempFile("raccoon-invalid-lane", ".zip");
        try {
            try { StaticLaneRegistration.load(bad, null, null); }
            catch (IOException expected) { System.out.println("Static lane registration: 7 checks passed"); return; }
            throw new AssertionError("unverified archive accepted");
        } finally { Files.deleteIfExists(bad); }
    }
    private static void bundled() throws Exception {
        if (BundledCatalogs.optional("shared/saved-records.json") != null)
            throw new AssertionError("playtest account records entered the bundled catalog namespace");
        FixtureDispatcher dispatcher = new FixtureDispatcher(new Registry(List.of(), List.of()), new FixtureClock(Instant.EPOCH));
        List<RouteRegistration> registrations = StaticLaneRegistration.bundled(dispatcher);
        SwingUtilities.invokeAndWait(() -> {
            UiContext ui = new UiContext(new DefaultFontSource(), new HostAssets(R02Assets.none(), null));
            R02Composition composition = new R02Composition(ui, dispatcher, R02Assets.none(), registrations, true);
            try {
                if (!composition.unregisteredRoutes().isEmpty()) throw new AssertionError("incomplete bundled routes");
                dispatcher.restrictToLiveAccounts(account -> account.equals("live-bbbbbbbbbbbb"));
                int generation = dispatcher.bind();
                composition.start(FixtureSnapshot.builder(AccountScope.of("live-bbbbbbbbbbbb", 1))
                    .generation(generation).revision(1).build());
                for (RouteRegistration route : registrations) {
                    composition.navigator().navigate(route.route().id());
                    if (!route.route().id().equals(composition.navigator().current()))
                        throw new AssertionError("route failed to mount: " + route.route());
                }
            } finally {
                composition.dispose();
            }
        });
        System.out.println("Bundled catalogs: mounted " + registrations.size() + " routes");
    }

}
