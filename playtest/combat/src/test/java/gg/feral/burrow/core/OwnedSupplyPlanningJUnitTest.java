package gg.feral.burrow.core;

import gg.feral.burrow.core.BestBankPlanner.Plan;
import gg.feral.burrow.core.BestBankPlanner.SupplyCell;
import gg.feral.burrow.core.BestBankPlanner.SupplyWarning;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.inventory.SupplyCatalog;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import static gg.feral.burrow.core.IntelligenceRepairP0JUnitTest.*;
import static org.junit.jupiter.api.Assertions.*;

final class OwnedSupplyPlanningJUnitTest {
    private static final String MOLE = "Giant Mole", ZILYANA = "Commander Zilyana";
    private static final int ENERGY = 3008, STAMINA = 12625, TEA = 4417;

    static Map<Integer, Integer> kitingBank() {
        Map<Integer, Integer> bank = ownerShapedBank(1);
        for (String name : List.of("dragon crossbow", "black d'hide body", "black d'hide chaps",
            "saradomin coif", "zamorak d'hide boots", "toxic blowpipe", "ava's assembler")) {
            bank.put(id(name), 1);
        }
        bank.put(9242, 500);
        bank.put(9243, 500);
        bank.put(12934, 2000);
        bank.put(11230, 500);
        bank.put(952, 1);
        bank.put(4550, 1);
        bank.put(8009, 3);
        bank.remove(STAMINA);
        return bank;
    }

    static Plan plan(String boss, String style, BankEvidence stock) {
        String method = TieredOutfitterCatalog.methods(boss).stream()
            .filter(m -> style.equals(TieredOutfitterCatalog.style(boss, m))).findFirst().orElseThrow();
        var account = new AccountContext(ironLevels().realLevels(),
            Map.of("One Small Favour", "FINISHED", "Death Plateau", "FINISHED"));
        return BestBankPlanner.plan(boss, method, Tier.RECOMMENDED, stock, account, ItemFacts.catalogDerived(), NAMES);
    }

    @Test void moleUsesOwnedEnergyWithoutAWarningAndKeepsAccessItems() {
        var bank = kitingBank();
        bank.put(ENERGY, 1);
        Plan energy = plan(MOLE, "Melee", ev(bank));
        assertTrue(packs(energy, 952));
        assertTrue(packs(energy, 4550));
        assertEquals(1L, count(energy, ENERGY));
        assertEquals(List.of(), warnings(energy));
        bank.put(STAMINA, 1);
        Plan stamina = plan(MOLE, "Melee", ev(bank));
        assertEquals(1L, count(stamina, STAMINA));
        assertEquals(0L, count(stamina, ENERGY));
    }

    @Test void zilyanaDistinguishesLimitedAndUsableEnergyBudgets() {
        var bank = kitingBank();
        bank.put(ENERGY, 4);
        Plan caution = plan(ZILYANA, "Ranged", ev(bank));
        assertTrue(count(caution, ENERGY) >= 2, caution.inventory().toString());
        assertEquals(List.of(SupplyWarning.CAUTION), warnings(caution));
        assertTrue(caution.inventory().stream().anyMatch(c -> c.note().contains("no depletion reduction")));
        bank.put(ENERGY, 1);
        Plan significant = plan(ZILYANA, "Ranged", ev(bank));
        assertEquals(1L, count(significant, ENERGY));
        assertEquals(List.of(SupplyWarning.SIGNIFICANT), warnings(significant));
        assertTrue(significant.blockers().stream().anyMatch(b -> b.startsWith("Run energy:")));
        bank.remove(ENERGY);
        assertTrue(plan(ZILYANA, "Ranged", ev(bank)).blockers().stream().anyMatch(b -> b.startsWith("Run energy:")));
    }

    @Test void guthixRestUsesOnePhysicalCupAndKeepsItsDistinctEffects() {
        var bank = kitingBank();
        bank.put(TEA, 1);
        Plan result = plan(MOLE, "Melee", ev(bank));
        assertEquals(1L, count(result, TEA));
        assertEquals(4, SupplyCatalog.item(TEA).orElseThrow().doses());
        assertEquals(5, SupplyCatalog.energyPerDose(SupplyCatalog.GUTHIX_REST));
        assertEquals(0, SupplyCatalog.drainReductionMinutesPerDose(SupplyCatalog.GUTHIX_REST));
        assertTrue(result.inventory().stream().filter(c -> c.shown() != null && c.shown().id() == TEA)
            .anyMatch(c -> c.note().contains("heals 5 HP") && c.note().contains("downgrades venom to poison")));
    }

    @Test void oneTeaDoseAndOneAntipoisonDoseCompleteOneCure() {
        var bank = kitingBank();
        bank.put(TEA, 1);
        int oneAntipoison = SupplyCatalog.ANTIPOISON.items().get(3).id();
        var stock = new HashMap<>(Map.of(TEA, 1, oneAntipoison, 1));
        var cells = new ArrayList<>(java.util.Collections.nCopies(28,
            new SupplyCell(null, null, BestBankPlanner.SupplyStatus.EMPTY, "")));
        var blockers = new ArrayList<String>();
        var checks = new ArrayList<String>();
        var shortages = new ArrayList<String>();
        var account = new AccountContext(ironLevels().realLevels(), Map.of("One Small Favour", "FINISHED"));
        ZulrahVenomManagement.prepare(plan(MOLE, "Melee", ev(bank)), account, ev(bank), cells, stock,
            blockers, checks, shortages);
        assertTrue(blockers.isEmpty());
        assertTrue(stock.isEmpty());
        assertEquals(2L, cells.stream().filter(LoadoutInventory::packed).count());
        assertTrue(checks.stream().anyMatch(check -> check.contains("one full cure") && check.contains("Re-venoming")));
        assertEquals(1L, cells.stream().filter(cell -> cell.warning() == SupplyWarning.CAUTION).count());
    }

    private static long count(Plan plan, int itemId) {
        return plan.inventory().stream().filter(LoadoutInventory::packed).filter(c -> c.shown().id() == itemId).count();
    }

    private static List<SupplyWarning> warnings(Plan plan) {
        return plan.inventory().stream().map(SupplyCell::warning).filter(w -> w != SupplyWarning.NONE).collect(Collectors.toList());
    }
}
