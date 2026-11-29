package gg.feral.burrow.core;

import static org.junit.jupiter.api.Assertions.*;

import gg.feral.burrow.core.AccountContext.Spellbook;
import gg.feral.burrow.core.BestBankPlanner.*;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import java.util.*;
import org.junit.jupiter.api.Test;

/** R02-B supply classes. Synthetic banks only. These do not launch RuneLite. */
class R02BInventoryJUnitTest {
    private static Plan shell(String boss, String method) {
        return new Plan(boss, method, Tier.RECOMMENDED, Tier.RECOMMENDED, Verdict.VERIFY,
            java.util.stream.IntStream.range(0, 11).mapToObj(i -> new GearCell(null, null, GearStatus.EMPTY, "")).collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList)),
            java.util.stream.IntStream.range(0, 28).mapToObj(i -> new SupplyCell(null, null, SupplyStatus.EMPTY, "")).collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList)),
            List.of(), List.of(), List.of(), 0, 28, List.of(), "fixture", null, List.of());
    }

    private static Plan finish(Plan plan, Map<Integer,Integer> bank, AccountContext context) {
        return LoadoutInventory.complete(plan, BankEvidence.fixture(bank), context);
    }

    private static long countId(Plan plan, int id) {
        return plan.inventory().stream().filter(LoadoutInventory::packed).filter(c -> c.shown().id() == id).count();
    }

    private static int runeQty(Plan plan, int id) {
        return plan.inventory().stream().filter(LoadoutInventory::packed).filter(c -> c.shown().id() == id)
            .mapToInt(c -> c.shown().amount()).sum();
    }

    private static Map<Integer,Integer> runes(int chaos, int death, int soul, int blood) {
        Map<Integer,Integer> bank = new HashMap<>();
        bank.put(385, 40);
        bank.put(556, 40);
        if (chaos > 0) bank.put(562, chaos);
        if (death > 0) bank.put(560, death);
        if (soul > 0) bank.put(566, soul);
        if (blood > 0) bank.put(565, blood);
        return bank;
    }

    private static AccountContext caster(int magic, String quest, Spellbook book) {
        Map<String,Integer> levels = magic > 0 ? Map.of("Magic", magic) : Map.of();
        Map<String,String> quests = quest == null ? Map.of() : Map.of("Desert Treasure I", quest);
        return new AccountContext(levels, quests).withSpellbook(book);
    }

    @Test void zeroThroughFourPrayerVialsStayRecommended() {
        for (int vials = 0; vials <= 4; vials++) {
            Map<Integer,Integer> bank = runes(40, 40, 40, 40);
            bank.put(5952, 1);
            if (vials > 0) bank.put(2434, vials);
            Plan plan = finish(shell("Abyssal Sire", BossBatch01References.SIRE_MELEE), bank,
                caster(99, "FINISHED", Spellbook.ANCIENT));
            assertEquals(vials, countId(plan, 2434), "vials " + vials);
            assertTrue(plan.blockers().stream().noneMatch(s -> s.contains("Prayer")), plan.blockers().toString());
            assertTrue(plan.shortages().stream().noneMatch(s -> s.contains("Prayer")), plan.shortages().toString());
            assertNotEquals(Verdict.NOT_READY, plan.verdict(), plan.blockers().toString());
            assertNotEquals(Verdict.READY, plan.verdict(), "phases stay unverified");
        }
    }

    @Test void mixedDosesPackTheOwnedVialNotAFourDosePrayerPotion() {
        Map<Integer,Integer> bank = runes(40, 40, 40, 0);
        bank.put(143, 1);
        bank.put(3024, 1);
        Plan plan = finish(shell("Abyssal Sire", BossBatch01References.SIRE_MELEE), bank, AccountContext.UNKNOWN);
        assertEquals(1, countId(plan, 3024));
        assertEquals(1, countId(plan, 143));
        assertEquals(0, countId(plan, 2434));
        assertTrue(plan.inventory().stream().anyMatch(c -> LoadoutInventory.packed(c) && c.shown().id() == 143
            && c.planned().id() == 143 && c.shown().name().equals("Prayer potion(1)")));
        assertTrue(plan.inventory().stream().anyMatch(c -> LoadoutInventory.packed(c) && c.shown().id() == 3024
            && c.shown().name().equals("Super restore(4)")));
    }

    @Test void superRestoreAloneIsNotRelabelledAsPrayerPotion() {
        Map<Integer,Integer> bank = runes(40, 40, 40, 0);
        bank.put(3026, 2);
        Plan plan = finish(shell("Abyssal Sire", BossBatch01References.SIRE_MELEE), bank, AccountContext.UNKNOWN);
        assertEquals(2, countId(plan, 3026));
        assertEquals(0, countId(plan, 2434));
        assertTrue(plan.inventory().stream().filter(c -> LoadoutInventory.packed(c) && c.shown().id() == 3026)
            .allMatch(c -> c.shown().name().equals("Super restore(3)") && c.planned().name().equals("Super restore(3)")
                && c.status() == SupplyStatus.LOWER_DOSE));
    }

    @Test void owningRunesDoesNotConfirmTheCastWhenSpellbookOrMagicIsUnknown() {
        Map<Integer,Integer> bank = runes(40, 40, 40, 40);
        Plan unknownBook = finish(shell("Abyssal Sire", BossBatch01References.SIRE_MELEE), bank,
            caster(99, "FINISHED", Spellbook.UNKNOWN));
        assertNotEquals(Verdict.NOT_READY, unknownBook.verdict(), unknownBook.blockers().toString());
        assertNotEquals(Verdict.READY, unknownBook.verdict());
        assertTrue(unknownBook.checks().stream().anyMatch(s -> s.contains("Unverified: spellbook is not observed")), unknownBook.checks().toString());
        assertTrue(unknownBook.inventory().stream().anyMatch(c -> LoadoutInventory.packed(c) && c.note() != null
            && c.note().startsWith("Unverified: shadow barrage")));

        Plan unknownMagic = finish(shell("Abyssal Sire", BossBatch01References.SIRE_MELEE), bank,
            caster(0, "FINISHED", Spellbook.ANCIENT));
        assertNotEquals(Verdict.NOT_READY, unknownMagic.verdict(), unknownMagic.blockers().toString());
        assertTrue(unknownMagic.checks().stream().anyMatch(s -> s.contains("Unverified: Magic level is not observed")), unknownMagic.checks().toString());
        assertTrue(unknownMagic.inventory().stream().anyMatch(c -> c.note() != null && c.note().startsWith("Unverified: shadow rush")),
            unknownMagic.inventory().toString());
    }

    @Test void wrongSpellbookAndUnfinishedQuestBlockReady() {
        Map<Integer,Integer> bank = runes(40, 40, 40, 40);
        Plan standard = finish(shell("Abyssal Sire", BossBatch01References.SIRE_MELEE), bank,
            caster(99, "FINISHED", Spellbook.STANDARD));
        assertEquals(Verdict.NOT_READY, standard.verdict(), standard.blockers().toString());
        assertTrue(standard.blockers().stream().anyMatch(s -> s.contains("spellbook is STANDARD") && s.contains("Ancient Magicks")),
            standard.blockers().toString());

        Plan lunar = finish(shell("Abyssal Sire", BossBatch01References.SIRE_MELEE), bank,
            caster(99, "FINISHED", Spellbook.LUNAR));
        assertEquals(Verdict.NOT_READY, lunar.verdict());
        assertTrue(lunar.blockers().stream().anyMatch(s -> s.contains("spellbook is LUNAR")));

        Plan quest = finish(shell("Abyssal Sire", BossBatch01References.SIRE_MELEE), bank,
            caster(99, "NOT_STARTED", Spellbook.ANCIENT));
        assertEquals(Verdict.NOT_READY, quest.verdict(), quest.blockers().toString());
        assertTrue(quest.blockers().stream().anyMatch(s -> s.contains("Desert Treasure I is not complete")), quest.blockers().toString());
    }

    @Test void magicBelow52BlocksAndLevel60DoesNotTreatBarrageRunesAsRush() {
        Map<Integer,Integer> bank = runes(40, 40, 40, 40);
        Plan low = finish(shell("Abyssal Sire", BossBatch01References.SIRE_MELEE), bank,
            caster(50, "FINISHED", Spellbook.ANCIENT));
        assertEquals(Verdict.NOT_READY, low.verdict(), low.blockers().toString());
        assertTrue(low.blockers().stream().anyMatch(s -> s.contains("Magic 50") && s.contains("Shadow rush (52)")), low.blockers().toString());

        Map<Integer,Integer> barrageOnly = runes(0, 40, 40, 40);
        Plan partial = finish(shell("Abyssal Sire", BossBatch01References.SIRE_MELEE), barrageOnly,
            caster(60, "FINISHED", Spellbook.ANCIENT));
        assertEquals(Verdict.NOT_READY, partial.verdict(), partial.blockers().toString());
        assertTrue(partial.blockers().stream().anyMatch(s -> s.contains("Magic 60") && s.contains("shadow rush")), partial.blockers().toString());
        assertTrue(partial.blockers().stream().anyMatch(s -> s.contains("Chaos rune")), partial.blockers().toString());
    }

    @Test void knownLevelSelectsTheStrongestCastableSpell() {
        Map<Integer,Integer> bank = runes(40, 40, 40, 40);
        Plan barrage = finish(shell("Abyssal Sire", BossBatch01References.SIRE_MELEE), bank,
            caster(99, "FINISHED", Spellbook.ANCIENT));
        assertTrue(barrage.inventory().stream().anyMatch(c -> c.note() != null && c.note().startsWith("Mandatory: shadow barrage")
            && c.note().contains("100%")), barrage.inventory().toString());
        assertEquals(Verdict.VERIFY, barrage.verdict(), barrage.checks().toString());
        assertTrue(barrage.checks().stream().anyMatch(s -> s.contains("phases are not modelled")), barrage.checks().toString());

        Plan rush = finish(shell("Abyssal Sire", BossBatch01References.SIRE_MELEE), bank,
            caster(60, "FINISHED", Spellbook.ANCIENT));
        assertTrue(rush.inventory().stream().anyMatch(c -> c.note() != null && c.note().startsWith("Mandatory: shadow rush")
            && c.note().contains("25%")), rush.inventory().toString());
        assertTrue(rush.inventory().stream().noneMatch(c -> c.note() != null && c.note().contains("shadow barrage")));
        assertEquals(4, runeQty(rush, 566), "four rush casts use one soul rune each");
        assertEquals(8, runeQty(rush, 562));
    }

    @Test void airStaffRemovesTheAirRuneRequirement() {
        Map<Integer,Integer> bank = runes(8, 8, 4, 0);
        bank.remove(556);
        Plan bare = finish(shell("Abyssal Sire", BossBatch01References.SIRE_MELEE), bank,
            caster(99, "FINISHED", Spellbook.ANCIENT));
        assertEquals(Verdict.NOT_READY, bare.verdict(), bare.blockers().toString());
        assertTrue(bare.blockers().stream().anyMatch(s -> s.contains("Air rune")), bare.blockers().toString());

        Plan geared = shell("Abyssal Sire", BossBatch01References.SIRE_MELEE);
        List<GearCell> gear = new ArrayList<>(geared.gear());
        Item staff = new Item(1381, "Staff of air", 1);
        gear.set(4, new GearCell(staff, staff, GearStatus.OWNED, ""));
        Plan withStaff = new Plan(geared.boss(), geared.method(), geared.selectedTier(), geared.shownTier(), geared.verdict(),
            gear, geared.inventory(), List.of(), List.of(), List.of(), 0, 28, List.of(), "fixture", null, List.of());
        Plan plan = finish(withStaff, bank, caster(99, "FINISHED", Spellbook.ANCIENT));
        assertTrue(plan.blockers().stream().noneMatch(s -> s.contains("Air rune") || s.contains("Shadow stun: missing")), plan.blockers().toString());
        assertEquals(0, runeQty(plan, 556));
        assertTrue(runeQty(plan, 562) > 0 && runeQty(plan, 560) > 0 && runeQty(plan, 566) > 0);
    }

    @Test void oneCastDoesNotShortTheVerdict() {
        Map<Integer,Integer> bank = runes(2, 2, 1, 0);
        bank.put(2434, 1);
        Plan plan = finish(shell("Abyssal Sire", BossBatch01References.SIRE_MELEE), bank,
            caster(99, "FINISHED", Spellbook.ANCIENT));
        assertEquals(1, runeQty(plan, 566));
        assertTrue(plan.shortages().stream().noneMatch(s -> s.contains("Shadow") || s.contains("Prayer")), plan.shortages().toString());
        assertNotEquals(Verdict.READY_SHORT_SUPPLIES, plan.verdict(), plan.shortages().toString());
        assertNotEquals(Verdict.NOT_READY, plan.verdict(), plan.blockers().toString());
        assertTrue(plan.options().stream().anyMatch(s -> s.contains("1 cast")), plan.options().toString());
    }

    @Test void missingRunesBlockAndOtherBossesDoNotInheritTheSireBudget() {
        Map<Integer,Integer> bank = runes(40, 40, 0, 0);
        bank.put(2434, 4);
        Plan sire = finish(shell("Abyssal Sire", BossBatch01References.SIRE_MELEE), bank,
            caster(99, "FINISHED", Spellbook.ANCIENT));
        assertEquals(Verdict.NOT_READY, sire.verdict(), sire.blockers().toString());
        assertTrue(sire.blockers().stream().anyMatch(s -> s.contains("Soul rune")), sire.blockers().toString());

        Plan hydra = finish(shell("Alchemical Hydra", BossBatch01References.HYDRA_RANGED), bank, AccountContext.UNKNOWN);
        assertEquals(0, countId(hydra, 2434));
        assertEquals(0, runeQty(hydra, 566));
        assertTrue(hydra.options().stream().noneMatch(s -> s.contains("Shadow stun") || s.contains("phases are not modelled")),
            hydra.options().toString());
        assertTrue(hydra.checks().stream().noneMatch(s -> s.contains("Abyssal Sire phases")));
    }

    @Test void hybridMethodDoesNotReceiveShadowRunes() {
        Map<Integer,Integer> bank = runes(40, 40, 40, 40);
        bank.put(2434, 2);
        Plan hybrid = finish(shell("Abyssal Sire", "Hybrid · ranged vents + melee"), bank,
            caster(99, "FINISHED", Spellbook.ANCIENT));
        assertEquals(0, runeQty(hybrid, 566));
        assertEquals(0, runeQty(hybrid, 565));
        assertTrue(hybrid.inventory().stream().noneMatch(c -> c.note() != null && c.note().contains("shadow barrage")));
        assertEquals(2, countId(hybrid, 2434));
        assertTrue(hybrid.checks().stream().anyMatch(s -> s.contains("phases are not modelled")));
    }

    @Test void missingPoisonCureDoesNotBlockAndDoesNotClaimTheFumesArePrevented() {
        Map<Integer,Integer> bank = runes(40, 40, 40, 40);
        bank.put(2434, 4);
        Plan missing = finish(shell("Abyssal Sire", BossBatch01References.SIRE_MELEE), bank,
            caster(99, "FINISHED", Spellbook.ANCIENT));
        assertTrue(missing.blockers().stream().noneMatch(s -> s.contains("Poison")), missing.blockers().toString());
        assertTrue(missing.options().stream().anyMatch(s -> s.contains("poison-status cure") && s.contains("None observed")), missing.options().toString());
        assertTrue(missing.options().stream().anyMatch(s -> s.contains("not stopped by antipoison")), missing.options().toString());

        bank.put(5958, 1);
        Plan owned = finish(shell("Abyssal Sire", BossBatch01References.SIRE_MELEE), bank,
            caster(99, "FINISHED", Spellbook.ANCIENT));
        assertEquals(1, countId(owned, 5958));
        assertEquals(0, countId(owned, 2446));
        assertTrue(owned.inventory().stream().anyMatch(c -> LoadoutInventory.packed(c) && c.shown().id() == 5958
            && c.shown().name().equals("Antidote++(1)") && c.planned().name().equals("Antidote++(1)")));
    }

    @Test void prayerDoesNotConsumeTheMandatorySwitchSlot() {
        Item whip = new Item(4151, "Abyssal whip", 1);
        Item defender = new Item(12954, "Dragon defender", 1);
        Item scythe = new Item(22325, "Scythe of vitur", 1);
        List<GearCell> gear = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            if (i == 4) gear.add(new GearCell(scythe, scythe, GearStatus.OWNED, ""));
            else if (i == 6) gear.add(new GearCell(defender, defender, GearStatus.OWNED, ""));
            else gear.add(new GearCell(null, null, GearStatus.EMPTY, ""));
        }
        Item shark = new Item(385, "Shark", 1);
        List<SupplyCell> inventory = new ArrayList<>();
        for (int i = 0; i < 28; i++) inventory.add(new SupplyCell(shark, shark, SupplyStatus.STOCKED, "fixture"));
        Plan full = new Plan("Abyssal Sire", BossBatch01References.SIRE_MELEE, Tier.RECOMMENDED, Tier.RECOMMENDED, Verdict.VERIFY,
            gear, inventory, List.of(), List.of(), List.of(), 28, 0,
            List.of(new SwitchCheck("weapon", true, true, 1)), "fixture", null, List.of());
        Map<Integer,Integer> bank = runes(40, 40, 40, 40);
        bank.put(2434, 4);
        bank.put(385, 28);
        bank.put(4151, 1);
        bank.put(12954, 1);
        bank.put(22325, 1);
        ItemFacts facts = ItemFacts.of(Map.of(
            4151, new ItemFacts.Fact(ItemFacts.WEAPON, ItemFacts.Hands.ONE, "test"),
            12954, new ItemFacts.Fact(ItemFacts.SHIELD, ItemFacts.Hands.ONE, "test"),
            22325, new ItemFacts.Fact(ItemFacts.WEAPON, ItemFacts.Hands.TWO, "test")));
        Plan plan = LoadoutInventory.complete(full, BankEvidence.fixture(bank),
            caster(99, "FINISHED", Spellbook.ANCIENT), facts);
        assertTrue(plan.freeSlots() >= 1, "free " + plan.freeSlots());
        assertTrue(plan.blockers().stream().noneMatch(s -> s.contains("free inventory slot") || s.contains("Prayer")), plan.blockers().toString());
        assertTrue(countId(plan, 2434) >= 1);
    }

    @Test void fullInventoryKeepsSwitchSpaceWhenPrayerCannotFit() {
        Item tablet = new Item(8013, "Teleport to house (tablet)", 1);
        List<SupplyCell> inventory = new ArrayList<>();
        for (int i = 0; i < 28; i++) inventory.add(new SupplyCell(tablet, tablet, SupplyStatus.STOCKED, "fixture"));
        Plan full = new Plan("Abyssal Sire", BossBatch01References.SIRE_MELEE, Tier.RECOMMENDED, Tier.RECOMMENDED, Verdict.VERIFY,
            shell("Abyssal Sire", BossBatch01References.SIRE_MELEE).gear(), inventory,
            List.of(), List.of(), List.of(), 28, 0, List.of(new SwitchCheck("offhand", true, true, 1)), "fixture", null, List.of());
        Map<Integer,Integer> bank = runes(0, 0, 0, 0);
        bank.put(8013, 28);
        bank.put(2434, 4);
        Plan plan = finish(full, bank, caster(99, "FINISHED", Spellbook.ANCIENT));
        assertEquals(0, countId(plan, 2434));
        assertTrue(plan.options().stream().anyMatch(s -> s.contains("prayer restoration did not fit")), plan.options().toString());
        assertTrue(plan.blockers().stream().anyMatch(s -> s.contains("free inventory slot")), plan.blockers().toString());
        assertTrue(plan.blockers().stream().noneMatch(s -> s.contains("Prayer")), plan.blockers().toString());
    }

    @Test void staleAndMissingSnapshotsDoNotInventSupplies() {
        Plan missing = BestBankPlanner.plan("Abyssal Sire", BossBatch01References.SIRE_MELEE, Tier.RECOMMENDED,
            null, BestBankPlannerJUnitTest.MAX, null);
        assertEquals(Verdict.UNKNOWN, missing.verdict());
        assertTrue(missing.inventory().stream().noneMatch(c -> c.shown() != null && c.shown().id() == 2434));

        Map<Integer,Integer> bank = new HashMap<>();
        bank.put(143, 1);
        bank.put(385, 4);
        Plan stale = BestBankPlanner.plan("Abyssal Sire", BossBatch01References.SIRE_MELEE, Tier.RECOMMENDED,
            BestBankPlannerJUnitTest.bank(bank).markStale(), AccountContext.UNKNOWN, null);
        assertNotEquals(Verdict.READY, stale.verdict(), stale.checks().toString());
        assertNotEquals(Verdict.UNKNOWN, stale.verdict());
        assertTrue(stale.checks().stream().anyMatch(s -> s.contains("reopen bank")), stale.checks().toString());
        assertTrue(stale.inventory().stream().noneMatch(c ->
            (c.shown() != null && c.shown().id() == 2434) || (c.planned() != null && c.planned().id() == 2434)));
        assertTrue(stale.inventory().stream().anyMatch(c -> LoadoutInventory.packed(c) && c.shown().id() == 143
            && c.shown().name().equals("Prayer potion(1)")));
    }

    @Test void successiveMethodPlansDoNotShareTheShadowRequirement() {
        Map<Integer,Integer> bank = runes(40, 40, 40, 40);
        AccountContext ctx = caster(99, "FINISHED", Spellbook.ANCIENT);
        Plan melee = finish(shell("Abyssal Sire", BossBatch01References.SIRE_MELEE), bank, ctx);
        Plan hybrid = finish(shell("Abyssal Sire", "Hybrid · ranged vents + melee"), bank, ctx);
        Plan meleeAgain = finish(shell("Abyssal Sire", BossBatch01References.SIRE_MELEE), bank, ctx);
        assertTrue(melee.inventory().stream().anyMatch(c -> c.note() != null && c.note().contains("shadow barrage")));
        assertTrue(hybrid.inventory().stream().noneMatch(c -> c.note() != null && c.note().contains("shadow")));
        assertTrue(meleeAgain.inventory().stream().anyMatch(c -> c.note() != null && c.note().contains("shadow barrage")));
        assertEquals(melee.inventory().stream().filter(c -> c.note() != null && c.note().contains("shadow barrage")).count(),
            meleeAgain.inventory().stream().filter(c -> c.note() != null && c.note().contains("shadow barrage")).count());
    }

    @Test void unknownQuestStaysUnverifiedRatherThanUnmet() {
        Map<Integer,Integer> bank = runes(40, 40, 40, 40);
        Plan plan = finish(shell("Abyssal Sire", BossBatch01References.SIRE_MELEE), bank,
            caster(99, null, Spellbook.ANCIENT));
        assertNotEquals(Verdict.NOT_READY, plan.verdict(), plan.blockers().toString());
        assertTrue(plan.checks().stream().anyMatch(s -> s.contains("Desert Treasure I is not observed")), plan.checks().toString());
        assertTrue(plan.inventory().stream().anyMatch(c -> c.note() != null && c.note().startsWith("Unverified:")));
    }
}
