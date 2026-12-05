package com.feralenterprises.raccoon.playtest.r02.panel.activity;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed;
import java.time.Instant;
import com.feralenterprises.raccoon.playtest.r02.shared.SpindelActivity;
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
        spindel(live);
        System.out.println("Current Activity parity: 21/21 checks passed");
    }
    private static void spindel(AccountScope live) {
        SpindelActivity feed = new SpindelActivity();
        feed.receipt(2, "Your Spindel kill count is: 46.");
        check(feed.view(live.account()) == null, "absolute KC alone cannot start activity");
        for (long tick = 3; tick <= 8; tick++) feed.sample(tick, 7);
        ActivityModel m = model(live, feed.view(live.account()));
        check("Spindel".equals(m.title), "exact target starts live boss view");
        check("0:03".equals(m.lines.get(0).value), "only continuous active ticks produce time");
        check(m.lines.get(1).value == null, "lifetime count is suppressed");
        feed.receipt(8, "Your Spindel kill count is: <col=ff0000>47</col>.");
        feed.death(8, 12);
        check(model(live, feed.view(live.account())).lines.get(1).value == null, "unrelated defeat ignored");
        feed.death(8, 7);
        check("1".equals(model(live, feed.view(live.account())).lines.get(1).value), "receipt before defeat");
        feed.sample(9, 8);
        feed.death(9, 8);
        feed.receipt(10, "Your Spindel kill count is: 50.");
        check("2".equals(model(live, feed.view(live.account())).lines.get(1).value), "counter jump confirms just one kill");
        feed.receipt(10, "Your Spindel kill count is: 50.");
        feed.sample(10, -1);
        var idle = model(live, feed.view(live.account()));
        check(idle.state == ActivityModel.State.IDLE && "2".equals(idle.lines.get(1).value), "duplicates ignored and idle retained");
        feed.sample(22, -1);
        check(idle.lines.get(0).value.equals(model(live, feed.view(live.account())).lines.get(0).value), "idle clock does not advance");
        feed.sample(26, -1);
        check(feed.view(live.account()) == null, "inactivity ends session");
        feed.sample(27, 7);
        feed.death(27, 7);
        feed.receipt(27, "Your Venenatis kill count is: 51.");
        check(model(live, feed.view(live.account())).lines.get(1).value == null, "other boss receipts are excluded");
        check(model(AccountScope.of("live-other", 2), feed.view(live.account())).state == ActivityModel.State.UNAVAILABLE, "account fence");
        check(new SpindelActivity().view(live.account()) == null, "new login or hop starts with no activity");
    }

}
