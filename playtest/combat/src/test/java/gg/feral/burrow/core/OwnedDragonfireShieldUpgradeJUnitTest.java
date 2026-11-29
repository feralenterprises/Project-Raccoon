package gg.feral.burrow.core;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static gg.feral.burrow.core.IntelligenceRepairP0JUnitTest.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Owner sweep 2026-11-22: with both an Anti-dragon shield and a Dragonfire shield owned, the Wiki plan's anti-dragon
 * shield was locked. Outside the Wilderness the best owned dragonfire protection must be worn; a Wilderness kit
 * keeps its own risk rules (the Dragonfire shield may be held back by the keep-3 / replacement limits).
 */
final class OwnedDragonfireShieldUpgradeJUnitTest {
    @AfterEach void off() { WildernessBestInBankPolicy.disable(); }

    @Test void vorkathWearsTheOwnedDragonfireShieldOverTheAntiDragonShield() {
        var bank = KbdDragonfireJUnitTest.bank("anti-dragon shield");
        bank.put(id("dragonfire shield"), 1);
        int checked = 0;
        for (var k : BestBankPreloader.knownProfiles()) {
            if (!k.boss().equals("Vorkath") || k.tier() != TieredOutfitterCatalog.Tier.RECOMMENDED) continue;
            var p = BestBankPlanner.plan(k.boss(), k.method(), k.tier(), ev(bank),
                KbdDragonfireJUnitTest.ironLevelsWithQuests(), ItemFacts.catalogDerived(), NAMES);
            var shown = p.gear().get(6).shown();
            assertNotNull(shown, k.method());
            assertEquals(id("dragonfire shield"), shown.id(), k.method() + ": " + p.gear().get(6));
            checked++;
        }
        assertTrue(checked > 0, "no Vorkath Recommended profile found");
    }
    @Test void onlyAntiDragonShieldOwnedStillWearsIt() {
        var bank = KbdDragonfireJUnitTest.bank("anti-dragon shield");
        for (var k : BestBankPreloader.knownProfiles()) {
            if (!k.boss().equals("Vorkath") || k.tier() != TieredOutfitterCatalog.Tier.RECOMMENDED) continue;
            var p = BestBankPlanner.plan(k.boss(), k.method(), k.tier(), ev(bank),
                KbdDragonfireJUnitTest.ironLevelsWithQuests(), ItemFacts.catalogDerived(), NAMES);
            assertEquals(id("anti-dragon shield"), p.gear().get(6).shown().id(), k.method());
        }
    }
}
