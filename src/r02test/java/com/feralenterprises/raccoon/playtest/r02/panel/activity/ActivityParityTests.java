package com.feralenterprises.raccoon.playtest.r02.panel.activity;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed;
import com.feralenterprises.raccoon.playtest.r02.shared.SceneArt;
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

    private static ActivityFeed.View level(String account, String activity, boolean active, String value, String tag) {
        return new ActivityFeed.View(account, activity, active ? "Active" : "Paused", active,
            List.of(new ActivityFeed.Row("Level", value, tag, 0, false)), List.of(), 0, activity, null);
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
        check(SceneArt.activity("prison_of_raeun", "Active", SceneArt.HEARTH) == SceneArt.RAEUN, "exact Ræun scene");
        check(SceneArt.activity("agility", "Active", SceneArt.HEARTH) == SceneArt.ROOF, "distinct Agility scene");
        check(SceneArt.activity("mystery-agility", "Active", SceneArt.HEARTH) == SceneArt.HEARTH, "unknown ID has no themed inference");
        check(SceneArt.activity("fishing", "Banking · clock paused", SceneArt.HEARTH) == SceneArt.BANK, "observed Banking takes precedence");
        ActivityFeed.View before = level(live.account(), "fishing", true, "78 (90%)", "");
        ActivityFeed.View after = level(live.account(), "fishing", true, "79 (0%)", "");
        check(ActivityPanel.observedProgress(before, after), "same-activity confirmed level change");
        check(!ActivityPanel.observedProgress(before, before), "stable publication does not celebrate");
        check(!ActivityPanel.observedProgress(before, level("other", "fishing", true, "79", "")), "foreign progress rejected");
        check(!ActivityPanel.observedProgress(before, level(live.account(), "woodcutting", true, "79", "")), "other activity level rejected");
        check(!ActivityPanel.observedProgress(before, level(live.account(), "fishing", false, "79", "")), "paused view does not celebrate");
        check(!ActivityPanel.observedProgress(before, level(live.account(), "fishing", true, "79", "estimated")), "estimated level rejected");
        System.out.println("PAR-09.01 and activity scenery: 18/18 checks passed");
    }
}
