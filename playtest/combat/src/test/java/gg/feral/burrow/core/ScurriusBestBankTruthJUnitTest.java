package gg.feral.burrow.core;

import gg.feral.burrow.core.BestBankPlanner.GearStatus;
import gg.feral.burrow.core.BestBankPlanner.Plan;
import gg.feral.burrow.core.BestBankPlanner.Verdict;
import gg.feral.burrow.core.SharedItemOwnership.Substitution;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.gearlab.TptOptimizerBridge;
import gg.feral.burrow.gearlab.data.CombatClass;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Synthetic Scurrius ownership cases. Item maps are not a player bank.
 * Control bosses only check that unowned Wiki weapons are not painted as owned.
 */
class ScurriusBestBankTruthJUnitTest {
    private static final int RUNE_SCIMITAR = 1333;
    private static final int BONE_MACE = 28792;
    private static final int BONE_SHORTBOW = 28794;
    private static final int RUNE_ARROW = 892;
    private static final int BONE_STAFF = 28796;
    private static final int CHAOS_RUNE = 562;
    private static final int SCYTHE = 22325;
    private static final int COIF = 1169;
    private static final int WIZARD_HAT = 579;

    private static BankEvidence live(Map<Integer, Integer> bank, Map<Integer, Integer> inventory, Map<Integer, Integer> worn) {
        return new BankEvidence(bank, inventory, worn, BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT, 1L, true, false);
    }

    private static Plan plan(String boss, String method, Tier tier, BankEvidence evidence) {
        return BestBankPlanner.plan(boss, method, tier, evidence, BestBankPlannerJUnitTest.MAX, ItemFacts.catalogDerived());
    }

    private static void ownedGearIsActuallyHeld(Plan plan, BankEvidence evidence) {
        for (var cell : plan.gear()) {
            if (cell.shown() == null || !cell.status().physicallyOwned()) continue;
            assertTrue(evidence.combined().getOrDefault(cell.shown().id(), 0) > 0,
                plan.boss() + " showed unowned " + cell.shown().name() + " as " + cell.status());
        }
    }

    @Test void ratBoneDraftsAreScurriusSpecificAndStayOutOfBestInBank() {
        for (String method : List.of("Ranged · rat-bone option", "Magic · rat-bone option")) {
            assertTrue(StyleMethodPicker.isProvisional("Scurrius", method, Tier.RECOMMENDED));
            var profile = TieredOutfitterCatalog.find("Scurrius", method, Tier.RECOMMENDED).profile();
            assertTrue(profile.gear().stream().noneMatch(item -> item != null && (item.id() == COIF || item.id() == WIZARD_HAT)));
            assertTrue(profile.notes().stream().anyMatch(note -> note.contains("not a Brutus kit")));
            assertTrue(BestBankPreloader.knownProfiles().stream().noneMatch(key ->
                key.boss().equals("Scurrius") && key.method().equals(method)));
        }
        var bow = TieredOutfitterCatalog.find("Scurrius", "Ranged · rat-bone option", Tier.RECOMMENDED).profile();
        assertEquals(BONE_SHORTBOW, bow.gear().get(4).id());
        assertEquals(RUNE_ARROW, bow.gear().get(3).id());
        assertNull(bow.gear().get(6));
        var staff = TieredOutfitterCatalog.find("Scurrius", "Magic · rat-bone option", Tier.RECOMMENDED).profile();
        assertEquals(BONE_STAFF, staff.gear().get(4).id());
        assertNull(staff.gear().get(3));
        assertEquals("Ranged · engine-only", StyleMethodPicker.choose("Scurrius", CombatStyle.RANGED, "", Tier.RECOMMENDED).method());
        assertEquals("Magic · engine-only", StyleMethodPicker.choose("Scurrius", CombatStyle.MAGIC, "", Tier.RECOMMENDED).method());
        assertFalse(StyleMethodPicker.isProvisional("Scurrius", "Ranged · engine-only", Tier.RECOMMENDED));
        assertEquals(EngineStyleMethods.MAGIC, StyleMethodPicker.choose("Giant Mole", CombatStyle.MAGIC, "", Tier.RECOMMENDED).method());
    }

    @Test void earlyMeleeAndRatBoneMeleeUseOwnedWeapons() {
        BankEvidence earlyBank = live(Map.of(RUNE_SCIMITAR, 1, 1163, 1, 1127, 1, 1201, 1, 1093, 1, 3105, 1), Map.of(), Map.of());
        Plan early = plan("Scurrius", "Standard melee", Tier.OPTIMAL, earlyBank);
        ownedGearIsActuallyHeld(early, earlyBank);
        assertEquals(RUNE_SCIMITAR, early.gear().get(4).shown().id());
        assertNotEquals(SCYTHE, early.gear().get(4).shown().id());
        assertNotEquals(GearStatus.OWNED, early.gear().get(4).status());

        Plan bone = plan("Scurrius", "Standard melee", Tier.RECOMMENDED, live(Map.of(BONE_MACE, 1, 385, 8), Map.of(), Map.of()));
        assertEquals(BONE_MACE, bone.gear().get(4).shown().id());
        assertTrue(bone.gear().get(4).status().physicallyOwned());
        assertNotEquals(SCYTHE, bone.gear().get(4).shown().id());
    }

    @Test void rangedAndMagicUseOwnedRatBoneGearAndRefuseIncompatibleSetups() {
        Plan ranged = plan("Scurrius", "Ranged · engine-only", Tier.RECOMMENDED,
            live(Map.of(BONE_SHORTBOW, 1, RUNE_ARROW, 200, 385, 4), Map.of(), Map.of()));
        ownedGearIsActuallyHeld(ranged, live(Map.of(BONE_SHORTBOW, 1, RUNE_ARROW, 200), Map.of(), Map.of()));
        assertEquals(BONE_SHORTBOW, ranged.gear().get(4).shown().id());
        assertEquals(RUNE_ARROW, ranged.gear().get(3).shown().id());
        assertNotEquals(Verdict.UNKNOWN, ranged.verdict());

        Plan noArrows = plan("Scurrius", "Ranged · engine-only", Tier.RECOMMENDED, live(Map.of(BONE_SHORTBOW, 1), Map.of(), Map.of()));
        assertNotEquals(Verdict.READY, noArrows.verdict());
        assertTrue(noArrows.blockers().stream().anyMatch(blocker ->
            blocker.contains("no owned setup computed") || blocker.toLowerCase().contains("ammo")));

        Plan magic = plan("Scurrius", "Magic · engine-only", Tier.RECOMMENDED,
            live(Map.of(BONE_STAFF, 1, CHAOS_RUNE, 100, 385, 4), Map.of(), Map.of()));
        ownedGearIsActuallyHeld(magic, live(Map.of(BONE_STAFF, 1, CHAOS_RUNE, 100), Map.of(), Map.of()));
        assertEquals(BONE_STAFF, magic.gear().get(4).shown().id());
        assertTrue(magic.checks().stream().anyMatch(check -> check.toLowerCase().contains("charge")));

        Plan meleeOnly = plan("Scurrius", "Magic · engine-only", Tier.RECOMMENDED, live(Map.of(RUNE_SCIMITAR, 1), Map.of(), Map.of()));
        var weapon = meleeOnly.gear().get(4);
        if (weapon.shown() != null && weapon.status().physicallyOwned()) {
            assertTrue(TptOptimizerBridge.weaponClasses(weapon.shown().id()).contains(CombatClass.MAGIC),
                weapon.shown().name());
        } else {
            assertNotEquals(Verdict.READY, meleeOnly.verdict());
            assertTrue(meleeOnly.blockers().stream().anyMatch(blocker -> blocker.contains("no owned setup computed")));
        }
    }

    @Test void carriedWeaponsCountAndMissingEvidenceDoesNotInventGear() {
        BankEvidence packed = live(Map.of(385, 4), Map.of(RUNE_SCIMITAR, 1), Map.of());
        Plan inventory = plan("Scurrius", "Standard melee", Tier.RECOMMENDED, packed);
        assertEquals(RUNE_SCIMITAR, inventory.gear().get(4).shown().id());
        ownedGearIsActuallyHeld(inventory, packed);

        BankEvidence worn = live(Map.of(385, 4), Map.of(), Map.of(RUNE_SCIMITAR, 1));
        Plan equipped = plan("Scurrius", "Standard melee", Tier.RECOMMENDED, worn);
        assertEquals(RUNE_SCIMITAR, equipped.gear().get(4).shown().id());
        ownedGearIsActuallyHeld(equipped, worn);

        BankEvidence empty = live(Map.of(), Map.of(), Map.of());
        Plan depleted = plan("Scurrius", "Standard melee", Tier.RECOMMENDED, empty);
        assertEquals(Verdict.NOT_READY, depleted.verdict());
        assertTrue(depleted.blockers().stream().anyMatch(blocker -> blocker.contains("no owned setup computed")));
        assertTrue(depleted.gear().stream().noneMatch(cell -> cell.shown() != null && cell.status().physicallyOwned()));
        assertEquals(SharedItemOwnership.Verdict.UNAVAILABLE,
            SharedItemOwnership.resolve(empty, RUNE_SCIMITAR, 1, Substitution.EXACT_ITEM).verdict());

        assertEquals(Verdict.UNKNOWN, plan("Scurrius", "Standard melee", Tier.RECOMMENDED, null).verdict());
        assertTrue(plan("Scurrius", "Standard melee", Tier.RECOMMENDED, null).headline().startsWith("Bank Unknown"));
        assertEquals(SharedItemOwnership.Verdict.UNVERIFIED,
            SharedItemOwnership.resolve(null, RUNE_SCIMITAR, 1, Substitution.EXACT_ITEM).verdict());

        BankEvidence stale = live(Map.of(RUNE_SCIMITAR, 1, 1127, 1), Map.of(), Map.of()).markStale();
        Plan stalePlan = plan("Scurrius", "Standard melee", Tier.RECOMMENDED, stale);
        assertNotEquals(Verdict.READY, stalePlan.verdict());
        assertTrue(stalePlan.trust().startsWith("STALE"));
        assertEquals(SharedItemOwnership.Verdict.UNVERIFIED,
            SharedItemOwnership.resolve(stale, RUNE_SCIMITAR, 1, Substitution.EXACT_ITEM).verdict());
    }

    @Test void controlBossesDoNotTreatUnownedWikiWeaponsAsOwned() {
        assertEquals(Verdict.NOT_AVAILABLE_WILDERNESS,
            plan("Callisto", "Wiki · Ranged", Tier.ENTRY, live(Map.of(RUNE_SCIMITAR, 1), Map.of(), Map.of())).verdict());
        assertTrue(StyleMethodPicker.isProvisional("Giant Mole", "Earth magic", Tier.RECOMMENDED));
        for (String boss : List.of("Vorkath", "Zulrah", "Giant Mole", "General Graardor", "Kree'arra")) {
            String method = TieredOutfitterCatalog.methods(boss).stream()
                .filter(name -> !StyleMethodPicker.isProvisional(boss, name, Tier.RECOMMENDED))
                .filter(name -> TieredOutfitterCatalog.find(boss, name, Tier.RECOMMENDED) != null)
                .findFirst().orElseThrow();
            var profile = TieredOutfitterCatalog.find(boss, method, Tier.RECOMMENDED).profile();
            int wikiWeapon = profile.gear().get(4) == null ? -1 : profile.gear().get(4).id();
            Map<Integer, Integer> own = new HashMap<>();
            own.put(RUNE_SCIMITAR, 1);
            own.put(385, 4);
            BankEvidence evidence = live(own, Map.of(), Map.of());
            Plan result = plan(boss, method, Tier.RECOMMENDED, evidence);
            ownedGearIsActuallyHeld(result, evidence);
            var weapon = result.gear().get(4);
            if (wikiWeapon > 0 && wikiWeapon != RUNE_SCIMITAR && weapon.shown() != null && weapon.shown().id() == wikiWeapon)
                assertFalse(weapon.status().physicallyOwned(), boss + " " + method + " painted an unowned Wiki weapon as owned");
        }
    }

}
