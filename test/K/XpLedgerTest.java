package com.feralenterprises.raccoon.playtest.r02.panel.xpstash;

import com.feralenterprises.raccoon.playtest.r02.fixture.*;
import com.feralenterprises.raccoon.playtest.r02.panel.bank.LaneInputs;
import java.time.Instant;
import java.util.Map;

public final class XpLedgerTest {
    public static void main(String[] args) throws Exception {
        XpEngine engine = new XpEngine(XpData.load(LaneInputs.bundled()));
        Instant time = Instant.EPOCH;
        FixtureSnapshot.Builder account = FixtureSnapshot.builder(AccountScope.of("live-test", 1))
            .skill("herblore", new SkillObservation(Evidence.verified(75, time, "skill"), Evidence.unknown()));
        Map<Integer, Long> stock = Map.of(91, 10L, 221, 2L);
        FixtureSnapshot bank = account.container(new ContainerObservation(Container.BANK,
            ContainerState.CURRENT, time, "bank", stock)).build();
        XpEngine.Options options = new XpEngine.Options(bank);
        options.skill = "Herblore";
        XpEngine.Result result = engine.calculate(bank, options);
        // Two eyes fund two attack potions at 25 XP each. Eight unfinished potions remain.
        if (!Double.valueOf(50).equals(result.trainable()) || !Double.valueOf(200).equals(result.potential()))
            throw new AssertionError("Expected 50 achievable and 200 additional XP");
        FixtureSnapshot historical = account.container(new ContainerObservation(Container.BANK,
            ContainerState.HISTORICAL, time, "bank", stock)).build();
        if (engine.calculate(historical, options).trainable() != null)
            throw new AssertionError("A historical bank cannot establish trainable XP");
        FixtureSnapshot logs = account.skill("firemaking", new SkillObservation(Evidence.verified(72, time, "skill"), Evidence.unknown()))
            .container(new ContainerObservation(Container.BANK, ContainerState.CURRENT, time, "bank", Map.of(6332, 13737L))).build();
        options.skill = "Firemaking";
        if (!Double.valueOf(13737 * 157.5).equals(engine.calculate(logs, options).trainable()))
            throw new AssertionError("Mahogany logs must fund exactly one fire each");
        System.out.println("XpLedgerTest passed");
    }
}
