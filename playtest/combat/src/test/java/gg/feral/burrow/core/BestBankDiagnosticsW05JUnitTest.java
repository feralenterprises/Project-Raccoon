package gg.feral.burrow.core;

import gg.feral.burrow.bib.SlayerTask;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.gearlab.TptOptimizerBridge;
import gg.feral.burrow.gearlab.data.GearItem;
import gg.feral.burrow.gearlab.data.Slot;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** TPT-BGS-W05: the live diagnostic finds an owned-input divergence and names the first differing slot. */
class BestBankDiagnosticsW05JUnitTest {
    static int id(String name, Slot slot) {
        for (GearItem g : TptOptimizerBridge.gameData().getItems(slot)) if (g.getName().equalsIgnoreCase(name)) return g.getId();
        throw new AssertionError(name);
    }
    @Test void itemOnlyBestGearSetupCountsIsReportedAsTheFirstDivergence() {
        String method = W04CarriedEvidenceJUnitTest.rangedMethod();
        Map<Integer,Integer> bank = new TreeMap<>(Map.of(id("rune crossbow", Slot.WEAPON), 1, id("diamond bolts (e)", Slot.AMMO), 500,
            id("black d'hide body", Slot.BODY), 1, id("black d'hide chaps", Slot.LEGS), 1));
        int arma = id("armadyl chestplate", Slot.BODY);
        var ev = new BankEvidence(bank, Map.of(), Map.of(), BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT, 1L, true, false);
        Map<Integer,Long> refBank = new TreeMap<>(); bank.forEach((k, v) -> refBank.put(k, (long) v));
        var reference = new BestBankDiagnostics.ReferenceOwned("bestgearsetup", refBank, Map.of(), Map.of(arma, 1L), Set.of());
        String text = BestBankDiagnostics.report("Kree'arra", method, Tier.RECOMMENDED, ev, BestBankPlannerJUnitTest.MAX, Map.of(),
            SlayerTask.UNKNOWN, AttackType.ANY_MELEE, CombatAssumptions.DEFAULT, reference,
            new BestBankDiagnostics.LiveCarried(Map.of(), null), i -> i, "test");
        assertTrue(text.contains("owned by Best Gear Setup but NOT by TPT (1): " + arma), text);
        assertTrue(text.contains("[worn]"), text);
        assertTrue(text.contains("FIRST DIVERGENCE: Body: DIFFERS - TPT does not see this item as owned"), text);
        assertTrue(text.contains("client NOW worn: none reported (empty, or not loaded yet)"), text);
    }
    @Test void identicalInputsReportNoDivergence() {
        String method = W04CarriedEvidenceJUnitTest.rangedMethod();
        Map<Integer,Integer> bank = Map.of(id("rune crossbow", Slot.WEAPON), 1, id("diamond bolts (e)", Slot.AMMO), 500);
        var ev = new BankEvidence(bank, Map.of(), Map.of(), BankEvidence.Population.STABLE_READ, 1L, true, false);
        Map<Integer,Long> refBank = new TreeMap<>(); bank.forEach((k, v) -> refBank.put(k, (long) v));
        String text = BestBankDiagnostics.report("Kree'arra", method, Tier.RECOMMENDED, ev, BestBankPlannerJUnitTest.MAX, Map.of(),
            SlayerTask.UNKNOWN, AttackType.ANY_MELEE, CombatAssumptions.DEFAULT,
            new BestBankDiagnostics.ReferenceOwned("bestgearsetup", refBank, Map.of(), Map.of(), Set.of()), null, i -> i, "test");
        assertTrue(text.contains("FIRST DIVERGENCE: none"), text);
        assertTrue(text.contains("owned by Best Gear Setup but NOT by TPT (0): none"), text);
    }
    @Test void bestGearSetupFormatParsesLikeTheReference() {
        assertEquals(Map.of(1, 5L, 2, 1L), BestBankDiagnostics.parseQuantities("1:5, 2,bad:x,3:0"));
        assertEquals(Set.of(4, 7), BestBankDiagnostics.parseIds("4,7,z"));
    }
}
