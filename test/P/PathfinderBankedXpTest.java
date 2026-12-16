package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.host.LiveSnapshots;
import com.feralenterprises.raccoon.playtest.r02.pathfinder.goals.GoalPlanner;
import com.feralenterprises.raccoon.playtest.r02.pathfinder.goals.Knowledge;
import com.feralenterprises.raccoon.playtest.r02.pathfinder.goals.SnapshotAccount;
import java.time.Instant;
import java.util.Map;

public final class PathfinderBankedXpTest {
    public static void main(String[] args) throws Exception {
        var knowledge = Knowledge.bundled();
        var scope = AccountScope.of("live-sim-firemaking", 1);
        var time = Instant.EPOCH;
        var reading = LiveObservation.builder(scope.account(), time).skill("firemaking", 72, 899_257)
            .bank(Map.of(6332, 13737L), time).banking(true).bankCurrent(true).build();
        var snapshot = LiveSnapshots.build(reading, scope, 1, 1);
        var account = GoalSession.withTrainingStock(snapshot, SnapshotAccount.evidence(snapshot, knowledge, time));
        String plan = new GoalPlanner(knowledge).plan("skill:FIREMAKING:75", account, false).toString();
        if (!plan.contains("Verified Firemaking supplies") || !plan.contains("enough to train to 75")
            || !plan.contains("kind=SKILL, label=75 Firemaking, status=READY"))
            throw new AssertionError("The route must report enough verified Firemaking supplies without marking the skill complete");
        System.out.println("PathfinderBankedXpTest passed");
    }
}
