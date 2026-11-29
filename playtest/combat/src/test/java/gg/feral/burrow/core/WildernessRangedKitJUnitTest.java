package gg.feral.burrow.core;

import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import java.util.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static gg.feral.burrow.core.IntelligenceRepairP0JUnitTest.*;

/**
 * OUTFITTER-SWEEP-02 L3 (owner live sweep 2026-11-17): engine-only Ranged at Scorpia, Crazy archaeologist, Vet'ion,
 * Calvar'ion and Spindel showed "no weapon · Insufficient Equipment" with a spare Rune crossbow and 1,297 Diamond bolts (e)
 * "withheld". The engine wears the whole stack; carried in the Wilderness, a whole stack never leaves a spare set banked.
 */
final class WildernessRangedKitJUnitTest {
    @AfterEach void off() { WildernessBestInBankPolicy.disable(); }
    static final List<String> BOSSES = List.of("Scorpia", "Crazy archaeologist", "Vet'ion", "Calvar'ion", "Spindel");

    static Map<Integer, Integer> rangedBank(int bolts) {
        var bank = ownerShapedBank(1);
        for (String g : List.of("rune crossbow", "black d'hide body", "coif", "ava's accumulator", "snakeskin boots")) bank.put(id(g), 2);
        if (bolts > 0) bank.put(id("diamond bolts (e)"), bolts);
        return bank;
    }
    static BestBankPlanner.Plan ranged(String boss, Map<Integer, Integer> bank) {
        WildernessBestInBankPolicy.enable(risk());
        assertTrue(EngineStyleMethods.isEngineOnly(boss, EngineStyleMethods.RANGED), boss + " Ranged is engine-only");
        return BestBankPlanner.plan(boss, EngineStyleMethods.RANGED, Tier.RECOMMENDED, ev(bank), ironLevels(), ItemFacts.catalogDerived(), NAMES);
    }

    @Test void engineRangedKitsCarryHalfTheStackAndKeepTheCrossbow() {
        for (String boss : BOSSES) {
            var p = ranged(boss, rangedBank(1297));
            assertEquals(id("rune crossbow"), p.gear().get(4).shown().id(), boss + " " + p.blockers());
            var ammo = p.gear().get(3).shown();
            assertEquals(id("diamond bolts (e)"), ammo.id(), boss);
            assertTrue(ammo.amount() >= BossSupplyBudget.MIN_ATTACKS && ammo.amount() <= 1297 / 2, boss + " carries " + ammo.amount());
            assertTrue(p.options().stream().anyMatch(o -> o.startsWith("Wilderness ammo: carry " + ammo.amount())), boss + " " + p.options());
            assertNotEquals(BestBankPlanner.Verdict.NOT_READY, p.verdict(), boss + " " + p.blockers());
        }
    }

    @Test void belowTheFloorIsAShortageWithItsNumbersNotASilentEmptyKit() {
        var p = ranged("Scorpia", rangedBank(300));
        assertEquals(BestBankPlanner.Verdict.NOT_READY, p.verdict());
        String all = String.join(" | ", p.options());
        assertTrue(all.contains("Ammo shortage: diamond bolts (e) (own 300"), all);
        assertTrue(all.contains("at most 150 can be risked, below the 250-attack floor"), all);
        assertTrue(all.contains("Conditional: carrying 250"), all);
        assertFalse(all.contains("diamond bolts (e) withheld (spare in bank"), "the empty-slot line states the real reason: " + all);
    }
}
