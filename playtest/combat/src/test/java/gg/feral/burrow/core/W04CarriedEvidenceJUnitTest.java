package gg.feral.burrow.core;

import gg.feral.burrow.bib.SlayerTask;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** TPT-BGS-W04: worn/inventory capture. Unavailable containers are UNKNOWN; worn-only gear is planned. */
class W04CarriedEvidenceJUnitTest {
    static final String BOSS = "Kree'arra";
    static String rangedMethod() {
        return TieredOutfitterCatalog.methods(BOSS).stream()
            .filter(m -> "Ranged".equals(TieredOutfitterCatalog.style(BOSS, m)))
            .filter(m -> TieredOutfitterCatalog.find(BOSS, m, Tier.RECOMMENDED) != null).findFirst().orElseThrow();
    }
    @Test void historicalBankMemoryHasNoCarriedItemsAndSaysSo() {
        var memory = new PathfinderAccountArchive.BankMemory(1000L, Map.of(9185, 1, 9243, 500), true);
        var hist = BankEvidence.fromHistoricalBankMemory(memory, 2000L);
        assertFalse(hist.carriedObserved());
        var method = rangedMethod();
        var profile = TieredOutfitterCatalog.find(BOSS, method, Tier.RECOMMENDED).profile();
        var sel = FeralGearLabBestBank.select(BOSS, method, Tier.RECOMMENDED, profile, hist, BestBankPlannerJUnitTest.MAX,
            Map.of(), OwnedGearStats.Focus.DPS, SlayerTask.UNKNOWN);
        assertTrue(sel.checks().stream().anyMatch(c -> c.startsWith("Worn/inventory: not included")), sel.checks().toString());
        var merged = hist.withLiveCarried(Map.of(), Map.of(9185, 1), 3000L);
        assertTrue(merged.carriedObserved());
        assertTrue(merged.historicalArchive(), "a live carried read never upgrades archive to withdrawable");
        assertFalse(merged.bankStillOpen());
    }
    @Test void wornOnlyItemReachesTheOptimizerAndIsCountedOnce() {
        var method = rangedMethod();
        var profile = TieredOutfitterCatalog.find(BOSS, method, Tier.RECOMMENDED).profile();
        Map<Integer,Integer> bank = new HashMap<>(BestBankPlannerJUnitTest.ownAll(profile));
        int weapon = profile.gear().get(4).id();
        bank.remove(weapon);
        var ev = new BankEvidence(bank, Map.of(), Map.of(weapon, 1), BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT,
            1L, true, false);
        var sel = FeralGearLabBestBank.select(BOSS, method, Tier.RECOMMENDED, profile, ev, BestBankPlannerJUnitTest.MAX,
            Map.of(), OwnedGearStats.Focus.DPS, SlayerTask.UNKNOWN);
        assertTrue(sel.ok(), sel.failure());
        assertEquals(1, sel.trace().trustedHoldings().getOrDefault(weapon, 0), "worn weapon is a trusted holding, once");
        assertFalse(sel.checks().stream().anyMatch(c -> c.startsWith("Worn/inventory")), "carried containers were observed");
    }
    @Test void liveReadWithoutAnEquipmentContainerIsLabelledUnknown() {
        var ev = new BankEvidence(Map.of(9185, 1), Map.of(), Map.of(), BankEvidence.Population.STABLE_READ, 1L, true, false)
            .withCarriedObserved(false);
        assertFalse(ev.carriedObserved());
        assertFalse(ev.closed().carriedObserved(), "closing keeps the label");
        assertFalse(ev.markStale().carriedObserved());
    }
}
