package com.feralenterprises.raccoon.playtest.r02.panel.xpstash;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.AccountType;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.host.LiveSnapshots;
import com.feralenterprises.raccoon.playtest.r02.panel.bank.LaneInputs;
import com.feralenterprises.raccoon.playtest.r02.pathfinder.goals.Knowledge;
import com.feralenterprises.raccoon.playtest.r02.pathfinder.goals.SnapshotAccount;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** SIM-017 production adapter pilot covering observations, account scope, storage custody and planner inputs. */
public final class Sim017ProgressionTest {
    private static final Instant START = Instant.parse("2026-01-01T00:00:00Z");

    private static final class Journey {
        final String name;
        final AccountType type;
        final boolean members;
        final int level;
        final int log;
        final int batch;
        final double perLog;

        Journey(String name, AccountType type, boolean members, int level, int log, int batch, double perLog) {
            this.name = name;
            this.type = type;
            this.members = members;
            this.level = level;
            this.log = log;
            this.batch = batch;
            this.perLog = perLog;
        }
    }

    // Per-log XP is an independent arithmetic expectation for these selected burn recipes.
    private static final List<Journey> PILOT = List.of(
        new Journey("f2p-first-oaks", AccountType.REGULAR, false, 15, 1521, 28, 60),
        new Journey("f2p-willow-skiller", AccountType.REGULAR, false, 30, 1519, 26, 90),
        new Journey("iron-maple-miscellania", AccountType.IRONMAN, true, 45, 1517, 97, 135),
        new Journey("hardcore-teak-reserve", AccountType.HARDCORE, true, 35, 6333, 27, 105),
        new Journey("group-mahogany-project", AccountType.GROUP, true, 72, 6332, 59, 157.5),
        new Journey("hardcore-group-yews", AccountType.HARDCORE_GROUP, true, 60, 1515, 34, 202.5),
        new Journey("unranked-group-magic", AccountType.UNRANKED_GROUP, true, 75, 1513, 18, 303.8),
        new Journey("ultimate-redwood-carried", AccountType.ULTIMATE, true, 90, 19669, 14, 350)
    );

    public static void main(String[] args) throws Exception {
        XpEngine engine = new XpEngine(XpData.load(LaneInputs.bundled()));
        Knowledge knowledge = Knowledge.bundled();
        for (Journey journey : PILOT) replay(journey, engine, knowledge);
        System.out.println("SIM-017 adapter pilot: " + PILOT.size() + " profiles, " + PILOT.size() * 30
            + " observation transitions. Full-panel journey qualification pending.");
    }

    private static void replay(Journey journey, XpEngine engine, Knowledge knowledge) {
        String key = AccountScope.LIVE_PREFIX + "sim-" + journey.name;
        boolean bankUser = journey.type != AccountType.ULTIMATE;
        for (int event = 1; event <= 30; event++) {
            int phase = (event - 1) % 6;
            int cycle = (event - 1) / 6;
            Instant now = START.plusSeconds(event * 60L);
            boolean open = bankUser && (phase == 1 || phase == 3);
            long stock = (long) (cycle + 1) * journey.batch;
            boolean hasBankCapture = bankUser && phase >= 1 && phase < 5;
            long carriedLogs = bankUser ? 0 : phase == 5 ? 0 : Math.max(0, journey.batch - phase * 2);
            AccountScope scope = AccountScope.of(key, cycle + 1);
            var observation = LiveObservation.builder(key, now)
                .membersWorld(journey.members)
                .skill("firemaking", journey.level, XpEngine.threshold(journey.level) + cycle)
                .equipment(Map.of()).inventory(carriedLogs == 0 ? Map.of() : Map.of(journey.log, carriedLogs))
                .bankCurrent(open).banking(open);
            if (hasBankCapture) {
                long remaining = phase >= 3 ? stock - journey.batch : stock;
                observation.bank(remaining == 0 ? Map.of() : Map.of(journey.log, remaining), now.minusSeconds(open ? 0 : 60));
            }
            FixtureSnapshot snapshot = phase == 5 ? FixtureSnapshot.builder(AccountScope.signedOut(cycle + 1)).build()
                : LiveSnapshots.build(observation.build(), null, scope, cycle + 1, event, (builder, generation) -> {
                    builder.accountType(Evidence.verified(journey.type, now, "synthetic account mode"));
                    return true;
                });
            var options = new XpEngine.Options(snapshot);
            options.skill = "Firemaking";
            options.sources.put("bank", bankUser);
            options.sources.put("inventory", !bankUser);
            options.sources.put("vault", false);
            Double trainable = engine.calculate(snapshot, options).trainable();
            Double expected = phase == 5 || bankUser && !open ? null
                : (bankUser ? phase == 1 ? stock : stock - journey.batch : carriedLogs) * journey.perLog;
            if (!Objects.equals(expected, trainable))
                throw new AssertionError(journey.name + " event " + event + ": expected " + expected + " XP, saw " + trainable);
            Map<String, Object> planner = SnapshotAccount.evidence(snapshot, knowledge, now);
            if (planner.containsKey("bank") != hasBankCapture)
                throw new AssertionError(journey.name + " event " + event + ": account leaked or lost bank custody");
            if (phase != 5 && !journey.type.name().equals(planner.get("accountType")) || phase == 5 && planner.containsKey("accountType"))
                throw new AssertionError(journey.name + " event " + event + ": incorrect planner account mode");
            System.out.println("SIM017|" + journey.name + "|" + event + "|PASS|trainable=" + trainable
                + "|bank=" + XpEngine.sourceStatus(snapshot, "bank"));
        }
    }
}
