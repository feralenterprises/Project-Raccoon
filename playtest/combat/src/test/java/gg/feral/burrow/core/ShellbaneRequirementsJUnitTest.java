package gg.feral.burrow.core;

import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static gg.feral.burrow.core.IntelligenceRepairP0JUnitTest.*;

/** OUTFITTER-SWEEP-02 L5 (live 2026-11-17): Shellbane's 40 kg rule and Tortugan shield were never mentioned. */
final class ShellbaneRequirementsJUnitTest {
    static final String BOSS = "Shellbane gryphon";
    static BestBankPlanner.Plan melee(Map<Integer, Integer> bank) {
        String m = TieredOutfitterCatalog.methods(BOSS).stream()
            .filter(x -> MethodStyles.of(BOSS, x).primary() == CombatStyle.MELEE).findFirst().orElseThrow();
        return BestBankPlanner.plan(BOSS, m, Tier.RECOMMENDED, ev(bank), ironLevels(), ItemFacts.catalogDerived(), NAMES);
    }
    @Test void weightAndTortuganAreChecks() {
        var bank = ownerShapedBank(1); bank.put(id("abyssal whip"), 1);
        var p = melee(bank);
        assertTrue(p.checks().stream().anyMatch(c -> c.startsWith("Weight: verify 40 kg or more of worn equipment")), String.valueOf(p.checks()));
        assertTrue(p.checks().stream().anyMatch(c -> c.contains("Tortugan shield")), String.valueOf(p.checks()));
    }
    @Test void anOwnedTortuganShieldIsWorn() {
        var bank = ownerShapedBank(1); bank.put(id("abyssal whip"), 1); bank.put(id("tortugan shield"), 1);
        var p = melee(bank);
        var cape = p.gear().get(1).shown();
        assertNotNull(cape, String.valueOf(p.gear()));
        assertTrue(cape.name().toLowerCase(Locale.ROOT).contains("tortugan shield"), cape.name());
        assertTrue(p.checks().stream().noneMatch(c -> c.contains("not in this setup")), String.valueOf(p.checks()));
    }
}
