package gg.feral.burrow.core;

import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import java.util.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static gg.feral.burrow.core.IntelligenceRepairP0JUnitTest.*;

/** OUTFITTER-SWEEP-02 L4 (KBD live 2026-11-17): Unholy book worn; "Anti-dragon shield is not in the final setup". */
final class KbdDragonfireJUnitTest {
    static final String KBD = "King Black Dragon", METHOD = "Crossbow, standard route";
    @AfterEach void off() { WildernessBestInBankPolicy.disable(); }

    static Map<Integer, Integer> bank(String shield) {
        var bank = ownerShapedBank(1);
        for (String g : List.of("rune crossbow", "black d'hide body", "coif", "ava's accumulator", "unholy book")) bank.put(id(g), 2);
        bank.put(id("diamond bolts (e)"), 1297);
        if (shield != null) bank.put(id(shield), 1);
        return bank;
    }
    static BestBankPlanner.Plan plan(Map<Integer, Integer> bank) {
        WildernessBestInBankPolicy.enable(risk());
        return BestBankPlanner.plan(KBD, METHOD, Tier.RECOMMENDED, ev(bank), ironLevelsWithQuests(), ItemFacts.catalogDerived(), NAMES);
    }
    static AccountContext ironLevelsWithQuests() {
        var lv = new HashMap<String, Integer>();
        for (String k : List.of("Attack","Strength","Defence","Ranged","Prayer","Magic","Hitpoints")) lv.put(k, 80);
        return new AccountContext(lv, Map.of("Dragon Slayer I", "FINISHED"));
    }

    @Test void aSingleOwnedAntiDragonShieldIsWornInTheWildernessKit() {
        var p = plan(bank("anti-dragon shield"));
        assertEquals(id("anti-dragon shield"), p.gear().get(6).shown().id(), String.valueOf(p.blockers()));
        assertTrue(p.blockers().stream().noneMatch(b -> b.contains("required protection")), String.valueOf(p.blockers()));
    }
    @Test void anOwnedDragonfireWardSatisfiesTheEncounter() {
        var p = plan(bank("dragonfire ward"));
        assertTrue(p.gear().get(6).shown().name().toLowerCase().contains("dragonfire ward"), String.valueOf(p.gear().get(6)));
        assertTrue(p.blockers().stream().noneMatch(b -> b.contains("required protection")), String.valueOf(p.blockers()));
    }
    @Test void noOwnedProtectionSaysSoAndNeverWearsTheBookAsIfSafe() {
        var p = plan(bank(null));
        assertEquals(BestBankPlanner.Verdict.NOT_READY, p.verdict());
        assertTrue(p.checks().stream().anyMatch(c -> c.contains("none is in the searched bank") && c.contains("Duke Horacio")), String.valueOf(p.checks()));
    }
}
