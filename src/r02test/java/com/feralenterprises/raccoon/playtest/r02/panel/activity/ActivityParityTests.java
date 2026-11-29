package com.feralenterprises.raccoon.playtest.r02.panel.activity;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed;
import java.time.Instant;
import java.util.List;

/** PAR-09.01: public, headless, asset-free regression of the live feed's evidence presentation. */
public final class ActivityParityTests {
    private static FixtureSnapshot snapshot(AccountScope scope) {
        return FixtureSnapshot.builder(scope).generation(1).revision(1).build();
    }

    private static ActivityModel model(AccountScope scope, ActivityFeed.View view) {
        // The live and signed-out branches do not access private visual inputs.
        return ActivityModel.of(snapshot(scope), null, null, Instant.EPOCH, view);
    }

    private static void check(boolean condition, String name) {
        if (!condition) throw new AssertionError(name);
    }

    public static void main(String[] args) {
        AccountScope live = AccountScope.of("live-parity", 1);
        ActivityFeed.View view = new ActivityFeed.View(live.account(), "Woodcutting", "Active", true, List.of(
            new ActivityFeed.Row("Logs/hr", "—", "warming up", 0, false),
            new ActivityFeed.Row("Next level in", "—", "warming up", 0, true),
            new ActivityFeed.Row("XP/hr", "—", "XP unavailable", 0, false),
            new ActivityFeed.Row("Logs", "0", "", 0, false),
            new ActivityFeed.Row("Logs/hr", "120", "est.", 0, false)
        ), List.of(), 0);
        ActivityModel m = model(live, view);
        check("Warming up…".equals(m.lines.get(0).value), "known rate pending");
        check("Calculating…".equals(m.lines.get(1).value), "known ETA pending");
        check(m.lines.get(2).value == null, "missing XP stays unavailable");
        check("0".equals(m.lines.get(3).value), "observed zero stays zero");
        check("120 · est.".equals(m.lines.get(4).value), "estimate label retained");
        check("Waiting for activity".equals(model(live, null).heading), "live account without activity");
        ActivityModel foreign = model(AccountScope.of("live-other", 2), view);
        check("Waiting for activity".equals(foreign.heading) && foreign.lines.stream().allMatch(l -> l.value == null), "foreign feed rejected");
        check("Account unavailable".equals(model(AccountScope.signedOut(3), view).heading), "signed out remains unavailable");
        System.out.println("PAR-09.01: 8/8 checks passed");
    }
}
