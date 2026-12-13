package com.feralenterprises.raccoon.playtest.r02.host;

import com.feralenterprises.raccoon.playtest.r02.shared.Lane;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteRegistration;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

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
    public static void main(String[] args) throws IOException {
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
}
