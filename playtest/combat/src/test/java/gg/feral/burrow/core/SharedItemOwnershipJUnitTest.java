package gg.feral.burrow.core;

import gg.feral.burrow.core.BestBankPlanner.Plan;
import gg.feral.burrow.core.BestBankPlanner.SupplyStatus;
import gg.feral.burrow.core.BestBankPlanner.Verdict;
import gg.feral.burrow.core.SharedItemOwnership.AmountUnit;
import gg.feral.burrow.core.SharedItemOwnership.Container;
import gg.feral.burrow.core.SharedItemOwnership.DoseFamily;
import gg.feral.burrow.core.SharedItemOwnership.Resolution;
import gg.feral.burrow.core.SharedItemOwnership.Stack;
import gg.feral.burrow.core.SharedItemOwnership.Substitution;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.inventory.SupplyCatalog;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.ItemID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Synthetic ownership fixtures for the shared dose resolver. Item maps are not a player bank.
 * Best in Bank behavior is checked, not replaced.
 */
class SharedItemOwnershipJUnitTest {
    private static final int PRAYER_4 = 2434;
    private static final int PRAYER_3 = 139;
    private static final int PRAYER_2 = 141;
    private static final int PRAYER_1 = 143;
    private static final int RESTORE_4 = 3024;
    private static final int RANGING_4 = 2444;
    private static final int BASTION_4 = 22461;
    private static final int DIVINE_RANGING_4 = 23733;
    private static final int SUPER_ATTACK_4 = 2436;
    private static final int SUPER_COMBAT_4 = 12695;
    private static final int DIVINE_SUPER_COMBAT_4 = 23685;
    private static final int ANTIFIRE_4 = 2452;
    private static final int EXT_SUPER_ANTIFIRE_4 = 22209;
    private static final int BREW_4 = 6685;
    private static final int BREW_1 = 6691;
    private static final int SHARK = 385;

    /** The twelve families Best in Bank already accepted, highest dose first. */
    private static final int[][] LEGACY = {
        {2434, 139, 141, 143},
        {3024, 3026, 3028, 3030},
        {12695, 12697, 12699, 12701},
        {23685, 23688, 23691, 23694},
        {2444, 169, 171, 173},
        {12625, 12627, 12629, 12631},
        {2436, 145, 147, 149},
        {2440, 157, 159, 161},
        {2442, 163, 165, 167},
        {113, 115, 117, 119},
        {6685, 6687, 6689, 6691},
        {22209, 22212, 22215, 22218}
    };

    private static BankEvidence live(Map<Integer, Integer> bank, Map<Integer, Integer> inventory, Map<Integer, Integer> worn) {
        return new BankEvidence(bank, inventory, worn, BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT, 1L, true, false);
    }

    private static BankEvidence liveBank(Map<Integer, Integer> bank) {
        return live(bank, Map.of(), Map.of());
    }

    @Test void everyCatalogPotionAndClueEnergyDoseIsRecognizedOnce() {
        Set<Integer> seen = new HashSet<>();
        int catalogPotions = 0;
        for (SupplyCatalog.Family family : SupplyCatalog.families()) {
            if (!family.potion()) {
                assertTrue(SharedItemOwnership.potionFamily(family.primary().id()).isEmpty(), family.key());
                continue;
            }
            catalogPotions++;
            DoseFamily shared = SharedItemOwnership.potionFamily(family.key()).orElseThrow();
            assertEquals(family.name(), shared.name());
            assertEquals("SupplyCatalog", shared.authority());
            assertEquals(4, shared.idsHighestDoseFirst().size());
            for (int i = 0; i < 4; i++) {
                int id = family.items().get(i).id();
                assertEquals(id, shared.idsHighestDoseFirst().get(i));
                assertEquals(4 - i, SharedItemOwnership.potionDose(id).orElseThrow());
                assertTrue(seen.add(id), "duplicate potion id " + id);
            }
        }
        DoseFamily energy = SharedItemOwnership.potionFamily("energy").orElseThrow();
        assertEquals(List.of(ItemID.ENERGY_POTION4, ItemID.ENERGY_POTION3, ItemID.ENERGY_POTION2, ItemID.ENERGY_POTION1),
            energy.idsHighestDoseFirst());
        assertEquals(Set.of(ItemID.STAMINA_POTION4, ItemID.STAMINA_POTION3, ItemID.STAMINA_POTION2, ItemID.STAMINA_POTION1),
            new HashSet<>(SharedItemOwnership.doseIds("stamina")));
        assertEquals(catalogPotions + 1, SharedItemOwnership.potionFamilies().size());
        assertTrue(SharedItemOwnership.doseIds("not-a-potion").isEmpty());
        assertTrue(SharedItemOwnership.potionDose(SHARK).isEmpty());
    }

    @Test void everySupportedDoseVariantIsOwnedOnlyAsThatExactId() {
        for (DoseFamily family : SharedItemOwnership.potionFamilies()) {
            for (int i = 0; i < 4; i++) {
                int id = family.idsHighestDoseFirst().get(i);
                int dose = 4 - i;
                Resolution owned = SharedItemOwnership.resolve(liveBank(Map.of(id, 2)), id, 2, Substitution.EXACT_ITEM);
                assertEquals(SharedItemOwnership.Verdict.EXACT, owned.verdict(), family.key() + " " + dose);
                assertTrue(owned.satisfies());
                assertEquals(2, owned.ownedExactQuantity());
                assertEquals(2L * dose, owned.ownedExactDoses());
                assertEquals(id, owned.selected().itemId());
                assertEquals(2, owned.selected().quantity());
                assertEquals(dose, owned.selected().dosesEach());
                assertEquals(Container.BANK, owned.selected().container());
                assertTrue(owned.selected().countsAsOwned());
                assertTrue(owned.bankWithdrawAvailable());
                assertEquals(AmountUnit.VIALS, owned.unit());
                int other = family.idsHighestDoseFirst().get((i + 1) % 4);
                Resolution absent = SharedItemOwnership.resolve(liveBank(Map.of(id, 2)), other, 1, Substitution.EXACT_ITEM);
                assertEquals(SharedItemOwnership.Verdict.UNAVAILABLE, absent.verdict(), family.key());
                assertEquals(0, absent.ownedExactQuantity());
                assertNull(absent.selected());
                assertEquals(1, absent.familyStacks().size());
                assertEquals(id, absent.familyStacks().get(0).itemId());
                assertEquals(2, absent.familyStacks().get(0).quantity());
            }
        }
    }

    @Test void legacyBestInBankCandidatesStayOnTheOriginalTwelveFamilies() {
        assertEquals(12, LEGACY.length);
        for (int[] ids : LEGACY) {
            assertEquals(List.of(ids[0], ids[1], ids[2], ids[3]), DoseFamilies.candidates(ids[0]));
            assertEquals(List.of(ids[1], ids[2], ids[3]), DoseFamilies.candidates(ids[1]));
            assertEquals(List.of(ids[2], ids[3]), DoseFamilies.candidates(ids[2]));
            assertEquals(List.of(ids[3]), DoseFamilies.candidates(ids[3]));
            assertEquals(4, DoseFamilies.doses(ids[0]));
            assertEquals(3, DoseFamilies.doses(ids[1]));
            assertEquals(2, DoseFamilies.doses(ids[2]));
            assertEquals(1, DoseFamilies.doses(ids[3]));
            assertEquals(List.of(ids[0], ids[1], ids[2], ids[3]),
                SharedItemOwnership.potionFamily(ids[0]).orElseThrow().idsHighestDoseFirst());
        }
        assertEquals(List.of(BASTION_4), DoseFamilies.candidates(BASTION_4));
        assertEquals(-1, DoseFamilies.doses(BASTION_4));
        assertEquals(List.of(SHARK), DoseFamilies.candidates(SHARK));
        assertEquals(-1, DoseFamilies.doses(SHARK));
        int energy4 = ItemID.ENERGY_POTION4;
        assertEquals(List.of(energy4), DoseFamilies.candidates(energy4));
        assertEquals(-1, DoseFamilies.doses(energy4));
        assertEquals(4, SharedItemOwnership.potionDose(energy4).orElseThrow());
    }

    @Test void mixedDoseBankKeepsEachObservedQuantityAndDoesNotUpgradeAOneDoseRequest() {
        Map<Integer, Integer> bank = new HashMap<>();
        bank.put(PRAYER_4, 2);
        bank.put(PRAYER_1, 5);
        BankEvidence evidence = liveBank(bank);
        Resolution exact = SharedItemOwnership.resolve(evidence, PRAYER_4, 1, Substitution.EXACT_ITEM);
        assertEquals(SharedItemOwnership.Verdict.EXACT, exact.verdict());
        assertEquals(2, exact.ownedExactQuantity());
        assertEquals(8L, exact.ownedExactDoses());
        assertEquals(13L, exact.ownedFamilyDoses());
        assertEquals(PRAYER_1, exact.familyStacks().get(0).itemId());
        assertEquals(5, exact.familyStacks().get(0).quantity());

        Resolution trip = SharedItemOwnership.resolve(evidence, PRAYER_4, 1, Substitution.LOWER_DOSE_SAME_POTION);
        assertEquals(SharedItemOwnership.Verdict.EXACT, trip.verdict());
        assertEquals(PRAYER_4, trip.selected().itemId(), "an owned 4-dose trip potion stays 4-dose");

        Resolution threeVials = SharedItemOwnership.resolve(evidence, PRAYER_4, 3, Substitution.LOWER_DOSE_SAME_POTION);
        assertEquals(SharedItemOwnership.Verdict.FAMILY_ALTERNATIVE, threeVials.verdict());
        assertEquals(PRAYER_1, threeVials.selected().itemId());
        assertEquals(5, threeVials.selected().quantity());
        assertTrue(threeVials.satisfies());

        Resolution exactShort = SharedItemOwnership.resolve(evidence, PRAYER_4, 3, Substitution.EXACT_ITEM);
        assertEquals(SharedItemOwnership.Verdict.EXACT, exactShort.verdict());
        assertFalse(exactShort.satisfies());
        assertNull(exactShort.selected());
        assertEquals(2, exactShort.ownedExactQuantity());

        Resolution oneDose = SharedItemOwnership.resolve(liveBank(Map.of(PRAYER_4, 3)), PRAYER_1, 1,
            Substitution.LOWER_DOSE_SAME_POTION);
        assertEquals(SharedItemOwnership.Verdict.UNAVAILABLE, oneDose.verdict());
        Resolution anyDose = SharedItemOwnership.resolve(liveBank(Map.of(PRAYER_4, 3)), PRAYER_1, 1,
            Substitution.SAME_POTION);
        assertEquals(SharedItemOwnership.Verdict.FAMILY_ALTERNATIVE, anyDose.verdict());
        assertEquals(PRAYER_4, anyDose.selected().itemId());
    }

    @Test void inventoryAndWornEvidenceStaySeparateFromBankWithdrawal() {
        Resolution inventory = SharedItemOwnership.resolve(
            live(Map.of(SHARK, 4), Map.of(PRAYER_2, 1), Map.of()), PRAYER_2, 1, Substitution.EXACT_ITEM);
        assertEquals(SharedItemOwnership.Verdict.EXACT, inventory.verdict());
        assertEquals("Exact item observed in inventory", inventory.note());
        assertEquals(Container.INVENTORY, inventory.selected().container());
        assertEquals(1, inventory.selected().quantity());
        assertEquals(2L, inventory.ownedExactDoses());
        assertFalse(inventory.bankWithdrawAvailable());

        Resolution worn = SharedItemOwnership.resolve(
            live(Map.of(SHARK, 1), Map.of(), Map.of(RANGING_4, 1)), RANGING_4, 1, Substitution.EXACT_ITEM);
        assertEquals(Container.WORN, worn.selected().container());
        assertEquals("Exact item observed in worn gear", worn.note());
        assertFalse(worn.bankWithdrawAvailable());
        assertEquals(1, worn.ownedExactQuantity());

        Resolution split = SharedItemOwnership.resolve(
            live(Map.of(PRAYER_4, 1), Map.of(PRAYER_4, 1), Map.of()), PRAYER_4, 2, Substitution.EXACT_ITEM);
        assertTrue(split.satisfies());
        assertEquals(2, split.ownedExactQuantity());
        assertFalse(split.bankWithdrawAvailable(), "the open bank alone does not hold both vials");
        assertEquals(2, split.exactStacks().size());
        assertEquals(1, split.exactStacks().get(0).quantity());
        assertEquals(1, split.exactStacks().get(1).quantity());
    }

    @Test void closedBankPlusLiveCarriedReadDoesNotInventASecondCopy() {
        BankEvidence closed = new BankEvidence(Map.of(PRAYER_4, 2), Map.of(PRAYER_4, 2), Map.of(),
            BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT, 1L, false, false);
        Resolution atClose = SharedItemOwnership.resolve(closed, PRAYER_4, 1, Substitution.EXACT_ITEM);
        assertEquals(4, atClose.ownedExactQuantity(), "bank and inventory were read together");
        assertFalse(atClose.bankWithdrawAvailable());

        BankEvidence reread = closed.withLiveCarried(Map.of(PRAYER_4, 2), Map.of(), 5L);
        Resolution live = SharedItemOwnership.resolve(reread, PRAYER_4, 1, Substitution.EXACT_ITEM);
        assertEquals(2, reread.combined().get(PRAYER_4));
        assertEquals(2, live.ownedExactQuantity());
        assertEquals(2, live.exactStacks().get(0).quantity());
        assertEquals(2, live.exactStacks().get(1).quantity());
        assertFalse(live.bankWithdrawAvailable());
    }

    @Test void missingStaleAndHistoricalEvidenceDoNotBecomeOwnership() {
        Resolution missing = SharedItemOwnership.resolve(null, PRAYER_4, 1, Substitution.EXACT_ITEM);
        assertEquals(SharedItemOwnership.Verdict.UNVERIFIED, missing.verdict());
        assertTrue(missing.exactStacks().isEmpty());
        assertEquals(0, missing.ownedExactQuantity());
        assertEquals(0L, missing.ownedFamilyDoses());
        assertFalse(missing.bankWithdrawAvailable());

        BankEvidence single = new BankEvidence(Map.of(), Map.of(PRAYER_4, 3), Map.of(),
            BankEvidence.Population.SINGLE_READ, 1L, true, false);
        Resolution unattested = SharedItemOwnership.resolve(single, PRAYER_4, 1, Substitution.EXACT_ITEM);
        assertEquals(SharedItemOwnership.Verdict.UNVERIFIED, unattested.verdict());
        assertEquals(0, unattested.ownedExactQuantity());
        assertEquals(3, unattested.exactStacks().get(0).quantity());
        assertFalse(unattested.exactStacks().get(0).countsAsOwned());

        BankEvidence hiddenCarried = new BankEvidence(Map.of(SHARK, 1), Map.of(PRAYER_4, 4), Map.of(),
            BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT, 1L, true, false).withCarriedObserved(false);
        Resolution unread = SharedItemOwnership.resolve(hiddenCarried, PRAYER_4, 1, Substitution.SAME_POTION);
        assertEquals(SharedItemOwnership.Verdict.UNVERIFIED, unread.verdict());
        assertEquals(0, unread.ownedExactQuantity());
        assertTrue(unread.exactStacks().isEmpty(), "an unread inventory is not an observation");

        BankEvidence stale = liveBank(Map.of(PRAYER_4, 4, PRAYER_3, 1)).markStale();
        Resolution staleOwned = SharedItemOwnership.resolve(stale, PRAYER_4, 1, Substitution.LOWER_DOSE_SAME_POTION);
        assertEquals(SharedItemOwnership.Verdict.UNVERIFIED, staleOwned.verdict());
        assertNull(staleOwned.selected());
        assertEquals(0, staleOwned.ownedExactQuantity());
        assertEquals(0L, staleOwned.ownedFamilyDoses());
        assertEquals(4, staleOwned.exactStacks().get(0).quantity());
        assertFalse(staleOwned.exactStacks().get(0).countsAsOwned());
        assertFalse(staleOwned.bankWithdrawAvailable());

        BankEvidence historical = new BankEvidence(Map.of(PRAYER_4, 3), Map.of(), Map.of(),
            BankEvidence.Population.HISTORICAL_ARCHIVE, 1_000L, false, false, 0L, false);
        Resolution archive = SharedItemOwnership.resolve(historical, PRAYER_4, 1, Substitution.EXACT_ITEM);
        assertEquals(SharedItemOwnership.Verdict.UNVERIFIED, archive.verdict());
        assertEquals(3, archive.exactStacks().get(0).quantity());
        assertFalse(archive.exactStacks().get(0).countsAsOwned());
        assertEquals(0, archive.ownedExactQuantity());
        assertFalse(archive.bankWithdrawAvailable());
        assertTrue(archive.note().contains("Historical"));
    }

    @Test void depletedSuppliesAreUnavailableOnlyWhenEveryContainerWasRead() {
        BankEvidence empty = new BankEvidence(Map.of(), Map.of(), Map.of(),
            BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT, 1L, true, false);
        Resolution depleted = SharedItemOwnership.resolve(empty, PRAYER_4, 1, Substitution.SAME_POTION);
        assertEquals(SharedItemOwnership.Verdict.UNAVAILABLE, depleted.verdict());
        assertEquals(0, depleted.ownedExactQuantity());
        assertEquals(0L, depleted.ownedFamilyDoses());
        assertTrue(depleted.exactStacks().isEmpty());
        assertTrue(depleted.familyStacks().isEmpty());
        assertFalse(depleted.satisfies());
        assertFalse(depleted.bankWithdrawAvailable());
    }

    @Test void exactItemAndFamilyPoliciesNeverCrossPotionsOrMechanics() {
        Map<Integer, Integer> bank = new HashMap<>();
        bank.put(RESTORE_4, 5);
        bank.put(BASTION_4, 2);
        bank.put(DIVINE_RANGING_4, 2);
        bank.put(SUPER_COMBAT_4, 2);
        bank.put(EXT_SUPER_ANTIFIRE_4, 2);
        bank.put(BREW_4, 2);
        bank.put(SHARK, 10);
        BankEvidence evidence = liveBank(bank);
        assertUnavailable(SharedItemOwnership.resolve(evidence, PRAYER_4, 1, Substitution.SAME_POTION));
        assertUnavailable(SharedItemOwnership.resolve(evidence, RANGING_4, 1, Substitution.SAME_POTION));
        assertUnavailable(SharedItemOwnership.resolve(evidence, SUPER_ATTACK_4, 1, Substitution.LOWER_DOSE_SAME_POTION));
        assertUnavailable(SharedItemOwnership.resolve(evidence, DIVINE_SUPER_COMBAT_4, 1, Substitution.SAME_POTION));
        assertUnavailable(SharedItemOwnership.resolve(evidence, ANTIFIRE_4, 1, Substitution.SAME_POTION));
        Resolution shark = SharedItemOwnership.resolve(liveBank(Map.of(BREW_4, 2)), SHARK, 1, Substitution.SAME_POTION);
        assertEquals(SharedItemOwnership.Verdict.UNAVAILABLE, shark.verdict());
        assertNull(shark.familyKey());
        assertTrue(shark.note().contains("different item"));

        Resolution brewDose = SharedItemOwnership.resolve(liveBank(Map.of(SHARK, 20, BREW_1, 3)), BREW_4, 1,
            Substitution.LOWER_DOSE_SAME_POTION);
        assertEquals(SharedItemOwnership.Verdict.FAMILY_ALTERNATIVE, brewDose.verdict());
        assertEquals(BREW_1, brewDose.selected().itemId());
        Resolution brewExact = SharedItemOwnership.resolve(liveBank(Map.of(SHARK, 20, BREW_1, 3)), BREW_4, 1,
            Substitution.EXACT_ITEM);
        assertEquals(SharedItemOwnership.Verdict.UNAVAILABLE, brewExact.verdict());
        assertEquals(BREW_1, brewExact.familyStacks().get(0).itemId());
        assertTrue(brewExact.familyStacks().stream().noneMatch(stack -> stack.itemId() == SHARK));
    }

    @Test void prepotPrefersTheLowestDoseOfTheSamePotionOnly() {
        Resolution low = SharedItemOwnership.prepot(liveBank(Map.of(PRAYER_4, 2, PRAYER_1, 4, RESTORE_4, 9)), PRAYER_4, 1);
        assertEquals(SharedItemOwnership.Verdict.FAMILY_ALTERNATIVE, low.verdict());
        assertEquals(AmountUnit.DOSES, low.unit());
        assertEquals(PRAYER_1, low.selected().itemId());
        assertEquals(1, low.selected().dosesEach());
        assertTrue(low.note().contains("lowest"));
        assertTrue(low.familyStacks().stream().noneMatch(stack -> stack.itemId() == RESTORE_4));

        Resolution onlyFour = SharedItemOwnership.prepot(liveBank(Map.of(PRAYER_4, 1)), PRAYER_4, 1);
        assertEquals(SharedItemOwnership.Verdict.EXACT, onlyFour.verdict());
        assertEquals(PRAYER_4, onlyFour.selected().itemId());

        Resolution otherPotion = SharedItemOwnership.prepot(liveBank(Map.of(RESTORE_4, 4)), PRAYER_4, 1);
        assertEquals(SharedItemOwnership.Verdict.UNAVAILABLE, otherPotion.verdict());
        assertNull(otherPotion.selected());

        Resolution notEnough = SharedItemOwnership.prepot(liveBank(Map.of(PRAYER_1, 3, PRAYER_4, 1)), PRAYER_4, 5);
        assertFalse(notEnough.satisfies());
        assertNull(notEnough.selected());

        Resolution fiveSingles = SharedItemOwnership.prepot(liveBank(Map.of(PRAYER_1, 5, PRAYER_4, 1)), PRAYER_4, 5);
        assertEquals(PRAYER_1, fiveSingles.selected().itemId());
        assertTrue(fiveSingles.satisfies());
    }

    @Test void queriesDoNotMutateEvidenceOrAuthorizeWildernessWithdrawal() {
        Map<Integer, Integer> bank = new HashMap<>();
        bank.put(PRAYER_4, 2);
        BankEvidence evidence = liveBank(bank);
        SharedItemOwnership.resolve(evidence, PRAYER_4, 1, Substitution.SAME_POTION);
        SharedItemOwnership.prepot(evidence, PRAYER_4, 1);
        assertEquals(Map.of(PRAYER_4, 2), evidence.bank());
        assertThrows(UnsupportedOperationException.class, () -> evidence.bank().put(PRAYER_1, 1));
        assertThrows(IllegalArgumentException.class,
            () -> SharedItemOwnership.resolve(evidence, 0, 1, Substitution.EXACT_ITEM));
        assertThrows(IllegalArgumentException.class,
            () -> SharedItemOwnership.resolve(evidence, PRAYER_4, 0, Substitution.EXACT_ITEM));
        assertThrows(IllegalArgumentException.class, () -> SharedItemOwnership.prepot(evidence, PRAYER_4, 0));

        WildernessDeathRisk prior = WildernessBestInBankPolicy.risk();
        try {
            WildernessBestInBankPolicy.disable();
            assertFalse(BossRegistry.bestBankAllowed("Callisto"));
            Plan plan = BestBankPlanner.plan("Callisto", "Wiki · Ranged", Tier.ENTRY,
                BestBankPlannerJUnitTest.bank(Map.of(PRAYER_4, 4)), BestBankPlannerJUnitTest.MAX, ItemFacts.catalogDerived());
            assertEquals(Verdict.NOT_AVAILABLE_WILDERNESS, plan.verdict());
        } finally {
            if (prior != null) WildernessBestInBankPolicy.enable(prior);
            else WildernessBestInBankPolicy.disable();
        }
    }

    @Test void existingBestInBankStillUsesLowerDoseOfTheSamePotion() {
        var wiki = BestBankPlannerJUnitTest.profile("Giant Mole", "Melee and prayer budget", Tier.RECOMMENDED);
        long prayerSlots = wiki.inventory().stream().filter(item -> item != null && item.id() == PRAYER_4).count();
        assertTrue(prayerSlots >= 4);
        Map<Integer, Integer> own = BestBankPlannerJUnitTest.ownAll(wiki);
        own.put(PRAYER_4, 2);
        own.put(PRAYER_3, 50);
        Plan plan = BestBankPlannerJUnitTest.plan("Giant Mole", "Melee and prayer budget", Tier.RECOMMENDED, own,
            BestBankPlannerJUnitTest.MAX);
        long stocked = plan.inventory().stream()
            .filter(cell -> cell.planned() != null && cell.planned().id() == PRAYER_4 && cell.status() == SupplyStatus.STOCKED)
            .count();
        long lower = plan.inventory().stream()
            .filter(cell -> cell.planned() != null && cell.planned().id() == PRAYER_4 && cell.status() == SupplyStatus.LOWER_DOSE)
            .count();
        assertEquals(2, stocked);
        assertEquals(prayerSlots - 2, lower);
        assertTrue(plan.inventory().stream().filter(cell -> cell.status() == SupplyStatus.LOWER_DOSE)
            .allMatch(cell -> cell.shown().id() == PRAYER_3));
        assertTrue(plan.inventory().stream().filter(cell -> cell.planned() != null && cell.planned().id() == PRAYER_4)
            .noneMatch(cell -> cell.shown() != null && cell.shown().id() == RESTORE_4));
    }

    private static void assertUnavailable(Resolution resolution) {
        assertEquals(SharedItemOwnership.Verdict.UNAVAILABLE, resolution.verdict(), resolution.note());
        assertFalse(resolution.satisfies());
        assertNull(resolution.selected());
        assertFalse(resolution.bankWithdrawAvailable());
        assertTrue(resolution.familyStacks().stream().map(Stack::itemId).noneMatch(id ->
            resolution.familyKey() != null
                && SharedItemOwnership.potionFamily(id).map(family -> !family.key().equals(resolution.familyKey())).orElse(false)));
    }
}
