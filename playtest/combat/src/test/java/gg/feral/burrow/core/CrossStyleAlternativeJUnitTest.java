package gg.feral.burrow.core;

import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static gg.feral.burrow.core.IntelligenceRepairP0JUnitTest.*;

/**
 * OUTFITTER-SWEEP-02 L8 (live 2026-11-17): Royal Titans / Nightmare / Phosani / Hespori / Doom hybrids blocked by another
 * style's switch item or supply now offer the owned single-style plan as a conditional alternative; blockers are kept.
 */
final class CrossStyleAlternativeJUnitTest {
    @Test void blockedHybridsOfferTheirStandalonePlan() {
        var bank = ownerShapedBank(1);
        bank.put(id("rune crossbow"), 1); bank.put(id("adamant bolts"), 1000);
        List<String> seen = new ArrayList<>();
        for (String boss : List.of("Royal Titans", "The Nightmare", "Phosani's Nightmare", "Hespori", "Doom of Mokhaiotl")) {
            for (String m : TieredOutfitterCatalog.methods(boss)) {
                if (HybridRosters.find(boss, m) == null || !MethodStyles.of(boss, m).hybrid()) continue;
                var p = BestBankPlanner.plan(boss, m, Tier.RECOMMENDED, ev(bank), ironLevels(), ItemFacts.catalogDerived(), NAMES);
                if (p.verdict() != BestBankPlanner.Verdict.NOT_READY) continue;
                seen.add(boss + "/" + m);
                assertFalse(p.blockers().isEmpty(), "the Wiki method's blockers stay visible: " + boss + "/" + m);
                String alt = p.options().stream().filter(o -> o.startsWith("Conditional alternative: ")).findFirst()
                    .orElseThrow(() -> new AssertionError(boss + "/" + m + " blocked " + p.blockers() + " with no alternative"));
                String primary = MethodStyles.of(boss, m).primary().label();
                assertTrue(alt.contains(primary + "-only plan (\"" + EngineStyleMethods.name(MethodStyles.of(boss, m).primary()) + "\") uses "), alt);
                assertTrue(alt.contains(" DPS"), alt);
            }
        }
        assertTrue(seen.size() >= 3, "blocked hybrids exercised: " + seen);
    }
}
