package gg.feral.burrow.core;

import static org.junit.jupiter.api.Assertions.*;

import gg.feral.burrow.core.BestBankPlanner.*;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import gg.feral.burrow.inventory.SupplyCatalog;
import java.util.*;
import org.junit.jupiter.api.Test;

/** R02-A supply order. Synthetic banks only. These do not launch RuneLite. */
class R02AInventoryJUnitTest {
    private static Plan shell(String boss, String method) {
        return new Plan(boss, method, Tier.RECOMMENDED, Tier.RECOMMENDED, Verdict.VERIFY,
            java.util.stream.IntStream.range(0, 11).mapToObj(i -> new GearCell(null, null, GearStatus.EMPTY, "")).collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList)),
            java.util.stream.IntStream.range(0, 28).mapToObj(i -> new SupplyCell(null, null, SupplyStatus.EMPTY, "")).collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList)),
            List.of(), List.of(), List.of(), 0, 28, List.of(), "fixture", null, List.of());
    }

    private static Plan finish(Plan plan, Map<Integer,Integer> bank) {
        return LoadoutInventory.complete(plan, BankEvidence.fixture(bank));
    }

    private static long countId(Plan plan, int id) {
        return plan.inventory().stream().filter(LoadoutInventory::packed).filter(c -> c.shown().id() == id).count();
    }

    private static int food(Plan plan) {
        return (int) plan.inventory().stream().filter(LoadoutInventory::packed).filter(c ->
            SupplyCatalog.family(c.shown().id()).map(f -> f.role() == SupplyCatalog.Role.FOOD && !f.potion()).orElse(false)).count();
    }

    private static Map<Integer,Integer> supplied(int prayerId, int prayerCount, int foodCount) {
        Map<Integer,Integer> bank = new HashMap<>();
        if (foodCount > 0) bank.put(385, foodCount);
        bank.put(5952, 1);
        bank.put(556, 20);
        bank.put(562, 20);
        bank.put(560, 20);
        bank.put(566, 20);
        if (prayerCount > 0) bank.put(prayerId, prayerCount);
        return bank;
    }

    @Test void sireMeleeReservesPrayerAndShadowStunBeforeFood() {
        Plan plan = finish(shell("Abyssal Sire", BossBatch01References.SIRE_MELEE), supplied(2434, 4, 40));
        assertEquals(28, plan.inventory().size());
        assertEquals(28, plan.usedSlots() + plan.freeSlots());
        assertEquals(4, countId(plan, 2434), plan.inventory().toString());
        assertEquals(1, countId(plan, 5952));
        assertTrue(plan.inventory().stream().anyMatch(c -> LoadoutInventory.packed(c) && c.shown().id() == 566), "soul runes for the shadow stun");
        assertTrue(food(plan) > 0 && food(plan) < 27, "food uses only the slots left after required supplies: " + food(plan));
        assertTrue(plan.blockers().stream().noneMatch(s -> s.startsWith("Prayer restoration") || s.startsWith("Shadow stun")), plan.blockers().toString());
        assertNotEquals(Verdict.NOT_READY, plan.verdict(), plan.blockers().toString());
    }

    @Test void sireMeleeUsesOwnedLowerDoseInsteadOfInventingFourDose() {
        Plan plan = finish(shell("Abyssal Sire", BossBatch01References.SIRE_MELEE), supplied(143, 4, 40));
        assertEquals(4, countId(plan, 143));
        assertEquals(0, countId(plan, 2434));
        assertTrue(plan.inventory().stream().anyMatch(c -> LoadoutInventory.packed(c) && c.shown().id() == 143
            && c.planned() != null && c.planned().id() == 143
            && c.shown().name().contains("(1)")
            && c.status() == SupplyStatus.LOWER_DOSE), "the owned 1-dose vial stays visible");
        assertTrue(plan.inventory().stream().noneMatch(c ->
            (c.shown() != null && "Prayer potion(4)".equals(c.shown().name()))
            || (c.planned() != null && "Prayer potion(4)".equals(c.planned().name()))));
    }

    @Test void fewerThanFourPrayerVialsDoesNotRejectTheTrip() {
        Plan plan = finish(shell("Abyssal Sire", BossBatch01References.SIRE_MELEE), supplied(2434, 0, 40));
        assertNotEquals(Verdict.NOT_READY, plan.verdict(), plan.blockers().toString());
        assertTrue(plan.blockers().stream().noneMatch(s -> s.contains("Prayer")), plan.blockers().toString());
        assertTrue(plan.shortages().stream().noneMatch(s -> s.contains("Prayer")), plan.shortages().toString());
        assertTrue(plan.options().stream().anyMatch(s -> s.contains("Recommended") && s.contains("prayer")), plan.options().toString());
        assertTrue(plan.inventory().stream().noneMatch(c -> c.planned() != null && "Prayer potion(4)".equals(c.planned().name())));
        assertTrue(food(plan) < 28);
    }

    @Test void missingShadowRunesAreNamedAndAreNotReady() {
        Map<Integer,Integer> bank = supplied(2434, 4, 40);
        bank.remove(566);
        Plan plan = finish(shell("Abyssal Sire", BossBatch01References.SIRE_MELEE), bank);
        assertEquals(Verdict.NOT_READY, plan.verdict());
        assertTrue(plan.blockers().stream().anyMatch(s -> s.contains("Shadow stun") && s.contains("Soul rune")), plan.blockers().toString());
    }

    @Test void otherBossesDoNotReceiveSirePrayerOrStunRunes() {
        Plan plan = finish(shell("Scurrius", "Standard melee"), supplied(2434, 4, 40));
        assertEquals(0, countId(plan, 2434));
        assertEquals(0, countId(plan, 566));
        assertEquals(28, food(plan));
    }

    @Test void insufficientOwnedFoodDoesNotInventAny() {
        Plan plan = finish(shell("Abyssal Sire", BossBatch01References.SIRE_MELEE), supplied(2434, 4, 0));
        assertEquals(0, food(plan));
        assertEquals(4, countId(plan, 2434));
        assertEquals(28, plan.inventory().size());
        assertEquals(28, plan.usedSlots() + plan.freeSlots());
    }

    @Test void noBankSnapshotStaysUnknownAndDoesNotInventSupplies() {
        Plan plan = BestBankPlanner.plan("Abyssal Sire", BossBatch01References.SIRE_MELEE, Tier.RECOMMENDED,
            null, BestBankPlannerJUnitTest.MAX, null);
        assertEquals(Verdict.UNKNOWN, plan.verdict());
        assertTrue(plan.inventory().stream().noneMatch(c -> c.shown() != null && c.shown().id() == 2434));
        assertEquals(28, plan.inventory().size());
    }

    @Test void packedSwitchThatCannotFitIsNotReady() {
        Item whip = new Item(4151, "Abyssal whip", 1);
        Item defender = new Item(12954, "Dragon defender", 1);
        Item scythe = new Item(22325, "Scythe of vitur", 1);
        Item shark = new Item(385, "Shark", 1);
        List<GearCell> gear = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            if (i == 4) gear.add(new GearCell(whip, whip, GearStatus.OWNED, ""));
            else if (i == 6) gear.add(new GearCell(defender, defender, GearStatus.OWNED, ""));
            else gear.add(new GearCell(null, null, GearStatus.EMPTY, ""));
        }
        List<SupplyCell> inventory = new ArrayList<>();
        for (int i = 0; i < 28; i++) {
            Item item = i == 0 ? scythe : shark;
            inventory.add(new SupplyCell(item, item, SupplyStatus.STOCKED, "fixture"));
        }
        Plan full = new Plan("Switch Fixture", "Melee", Tier.RECOMMENDED, Tier.RECOMMENDED, Verdict.VERIFY,
            gear, inventory, List.of(), List.of(), List.of(), 28, 0, List.of(), "fixture", null, List.of());
        ItemFacts facts = ItemFacts.of(Map.of(
            4151, new ItemFacts.Fact(ItemFacts.WEAPON, ItemFacts.Hands.ONE, "test"),
            12954, new ItemFacts.Fact(ItemFacts.SHIELD, ItemFacts.Hands.ONE, "test"),
            22325, new ItemFacts.Fact(ItemFacts.WEAPON, ItemFacts.Hands.TWO, "test")));
        Plan plan = LoadoutInventory.complete(full, BankEvidence.fixture(Map.of(385, 28, 4151, 1, 12954, 1, 22325, 1)),
            AccountContext.UNKNOWN, facts);
        assertEquals(28, plan.inventory().size());
        assertEquals(Verdict.NOT_READY, plan.verdict(), plan.blockers().toString());
        assertTrue(plan.blockers().stream().anyMatch(s -> s.contains("free inventory slot")), plan.blockers().toString());
    }

    @Test void hybridSireKeepsOneRealFreeSlot() {
        var roster = HybridRosters.find("Abyssal Sire", "Hybrid · ranged vents + melee");
        Map<Integer,Integer> bank = new HashMap<>();
        for (var stage : roster.stages()) for (var it : stage.gear()) if (it != null) bank.merge(it.id(), it.amount(), Math::max);
        for (var it : roster.supplies()) bank.merge(it.id(), Math.max(1, it.amount()), Integer::sum);
        bank.put(385, 100);
        Plan plan = BestBankPlanner.plan(roster.boss(), roster.method(), Tier.RECOMMENDED,
            BestBankPlannerJUnitTest.bank(bank), BestBankPlannerJUnitTest.MAX, ItemFacts.catalogDerived());
        assertEquals(28, plan.inventory().size());
        assertTrue(plan.freeSlots() >= 1, "free " + plan.freeSlots() + " " + plan.blockers());
        assertEquals(28, plan.usedSlots() + plan.freeSlots());
        assertTrue(plan.inventory().stream().anyMatch(c -> LoadoutInventory.packed(c) && c.shown().id() == 2434));
    }
}
