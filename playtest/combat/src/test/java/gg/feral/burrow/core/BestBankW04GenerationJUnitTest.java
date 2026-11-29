package gg.feral.burrow.core;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** TPT-BGS-W04: selection inputs re-plan (plan generation) but never count as an ownership change (evidence generation). */
class BestBankW04GenerationJUnitTest {
    private static BankEvidence live(Map<Integer,Integer> bank) {
        return new BankEvidence(bank, Map.of(), Map.of(), BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT, 1L, true, false);
    }
    @Test void selectionChangesBumpPlanGenerationOnly() {
        try (var pre = new BestBankPreloader(List.of())) {
            pre.observe(live(Map.of(4151, 1)), BestBankPlannerJUnitTest.MAX, ItemFacts.catalogDerived());
            long plan = pre.generation(), ev = pre.evidenceGeneration();
            pre.setAttackType(AttackType.SLASH);
            pre.setAssumptions(CombatAssumptions.DEFAULT.withSettings(true, true, false));
            pre.updateSlayerTask(gg.feral.burrow.bib.SlayerTask.NONE);
            assertTrue(pre.generation() > plan, "plans are fenced");
            assertEquals(ev, pre.evidenceGeneration(), "but no ownership change was claimed");
            pre.observe(live(Map.of(4151, 1, 11802, 1)), BestBankPlannerJUnitTest.MAX, ItemFacts.catalogDerived());
            assertTrue(pre.evidenceGeneration() > ev, "a new bank read is an ownership change");
        }
    }
    @Test void accountClearRevokesEvidence() {
        try (var pre = new BestBankPreloader(List.of())) {
            pre.observe(live(Map.of(4151, 1)), BestBankPlannerJUnitTest.MAX, ItemFacts.catalogDerived());
            long ev = pre.evidenceGeneration();
            pre.clear();
            assertNull(pre.evidence());
            assertTrue(pre.evidenceGeneration() > ev);
        }
    }
    @Test void retiredModesNormaliseToDps() {
        for (String saved : new String[]{null, "DEFENCE", "PRAYER", "MATCH", "NONE", "DAMAGE", "garbage"})
            assertEquals(OwnedGearStats.Focus.DPS, OwnedGearStats.Focus.mode(saved));
        try (var pre = new BestBankPreloader(List.of())) {
            pre.setFocus(OwnedGearStats.Focus.PRAYER);
            assertEquals(OwnedGearStats.Focus.DPS, pre.focus());
        }
    }
    @Test void assumptionsAreImmutableValues() {
        var a = CombatAssumptions.DEFAULT.withObserved(Set.of("rigour"), true, null);
        assertEquals(Set.of("rigour"), a.prayerUnlocks());
        assertNull(CombatAssumptions.DEFAULT.prayerUnlocks(), "unknown stays unknown");
        assertEquals(a, a.withSettings(false, false, false));
    }
}
