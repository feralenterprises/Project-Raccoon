package gg.feral.burrow.core;

import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.pathfinder.SuggestionEngine.WorldAccess;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * TPT-BIB-O1: Obor is accessible on free worlds, but a witnessed MEMBERS world
 * must not discard the player's observed members-only food and potions.
 * These tests use the production optimizer and planner with synthetic stock.
 */
final class OborWorldSupplyEligibilityJUnitTest {
    private static final int MONKFISH = 7946, SWORDFISH = 373;

    private static BankEvidence stock() {
        Map<Integer,Integer> owned = new HashMap<>();
        owned.put(4151, 1);   // Abyssal whip (members)
        owned.put(1333, 1);   // Rune scimitar (F2P alternative)
        owned.put(20754, 1);  // Giant key
        owned.put(MONKFISH, 20);
        owned.put(SWORDFISH, 60);
        owned.put(2434, 4);   // Prayer potion(4)
        owned.put(2436, 2);   // Super attack(4)
        owned.put(2440, 2);   // Super strength(4)
        return new BankEvidence(owned, Map.of(), Map.of(),
            BankEvidence.Population.STABLE_READ, 1L, true, false);
    }

    private static BestBankPlanner.Plan plan(WorldAccess world) {
        var ctx = new AccountContext(
            Map.of("Attack", 99, "Strength", 99, "Defence", 99, "Ranged", 99,
                "Magic", 99, "Prayer", 99, "Hitpoints", 99, "Slayer", 99),
            Map.of()).withWorldAccess(world);
        var selected = StyleMethodPicker.choose("Obor", CombatStyle.MELEE, "", Tier.RECOMMENDED);
        assertNotNull(selected, "Obor must have an available Melee method");
        return BestBankPlanner.plan("Obor", selected.method(), selected.gearTier(),
            stock(), ctx, ItemFacts.catalogDerived());
    }

    private static long packed(BestBankPlanner.Plan p, int id) {
        return p.inventory().stream()
            .filter(c -> LoadoutInventory.packed(c) && c.shown().id() == id)
            .mapToLong(c -> c.shown().amount()).sum();
    }

    @Test
    void membersWorldCanFillWithOwnedMonkfish() {
        var p = plan(WorldAccess.MEMBERS);
        assertTrue(packed(p, MONKFISH) > 0,
            "an Obor plan on a witnessed members world should use available 16-HP monkfish ahead of 14-HP swordfish: "
                + p.options() + " / " + p.blockers());
    }

    @Test
    void freeWorldStillExcludesMembersConsumables() {
        var p = plan(WorldAccess.FREE);
        assertEquals(0, packed(p, MONKFISH),
            "a witnessed free world must not pack members-only food");
        assertTrue(packed(p, SWORDFISH) > 0,
            "the available F2P food should remain usable");
        assertEquals(0, packed(p, 2434), "prayer potions cannot be packed on F2P");
    }

    @Test
    void unobservedWorldRemainsConservativeForAnF2pBoss() {
        var p = plan(WorldAccess.UNKNOWN);
        assertEquals(0, packed(p, MONKFISH),
            "unknown world should not silently assume members access for an F2P-capable boss");
    }

    @Test void permanentAccessIsPerBoss() {
        var ctx = new AccountContext(Map.of(), Map.of(), RunePouchEvidence.UNKNOWN, AccountContext.Spellbook.UNKNOWN,
            WorldAccess.MEMBERS, java.util.Set.of("Obor")).withSpellbook(AccountContext.Spellbook.STANDARD);
        var checks = new java.util.ArrayList<String>();
        EncounterAccess.review("Obor", "Melee", ctx, null, new java.util.ArrayList<>(), checks);
        assertFalse(checks.stream().anyMatch(s -> s.contains("giant key")));
        EncounterAccess.review("Bryophyta", "Melee", ctx, null, new java.util.ArrayList<>(), checks);
        assertTrue(checks.stream().anyMatch(s -> s.contains("mossy key")));
    }

    @Test void unlockedMeleeDoesNotRequireChestKeys() {
        for (String boss : java.util.List.of("Obor", "Bryophyta")) {
            var ctx = new AccountContext(Map.of("Attack", 99, "Strength", 99, "Defence", 99, "Prayer", 99),
                Map.of(), RunePouchEvidence.UNKNOWN, AccountContext.Spellbook.UNKNOWN, WorldAccess.MEMBERS, java.util.Set.of(boss));
            var plan = BestBankPlanner.plan(boss, "Melee, standard", Tier.RECOMMENDED, stock(), ctx, ItemFacts.catalogDerived());
            assertEquals(0, packed(plan, boss.equals("Obor") ? 20754 : 22374));
            assertFalse(plan.shortages().stream().anyMatch(line -> line.contains("key")));
            assertTrue(plan.options().stream().anyMatch(line -> line.contains("reward chest")), boss + plan.options());
        }
    }

    @Test void countPhysicalFoodAfterEquivalentReplacements() {
        var shark = new VerifiedOutfitterCatalog.Item(385, "Shark", 1);
        var cells = new java.util.ArrayList<BestBankPlanner.SupplyCell>();
        var shortages = new java.util.ArrayList<String>();
        var substitutes = new HashMap<>(Map.of(391, 4, 379, 8));
        for (int i = 0; i < 6; i++) {
            var pick = gg.feral.burrow.inventory.SupplySubstitutes.bestOwned(385, substitutes);
            if (pick.isPresent()) {
                var food = pick.get().item();
                assertEquals(391, food.id());
                substitutes.merge(food.id(), -1, Integer::sum);
                cells.add(new BestBankPlanner.SupplyCell(shark, new VerifiedOutfitterCatalog.Item(food.id(),food.name(),1),
                    BestBankPlanner.SupplyStatus.STOCKED, "substitute"));
            } else {
                cells.add(new BestBankPlanner.SupplyCell(shark, shark, BestBankPlanner.SupplyStatus.NOT_OBSERVED, "missing"));
                shortages.add("Shark not observed");
            }
        }
        var full = new java.util.ArrayList<String>();
        LoadoutInventory.countMissingFood(cells.subList(0,4), full);
        assertTrue(full.isEmpty());
        LoadoutInventory.countMissingFood(cells, shortages);
        assertEquals(java.util.List.of("Shark: bring 2 more"), shortages);
    }
}
