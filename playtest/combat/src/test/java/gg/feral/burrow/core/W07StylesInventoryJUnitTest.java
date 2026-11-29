package gg.feral.burrow.core;

import static org.junit.jupiter.api.Assertions.*;

import gg.feral.burrow.core.BestBankPlanner.SupplyStatus;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.inventory.SupplySubstitutes;
import java.util.*;
import org.junit.jupiter.api.Test;

/** TPT-STYLES-W07 / TPT-INVENTORY-W07: every boss offers every style the engine allows; inventories use owned supplies. */
final class W07StylesInventoryJUnitTest {
    private static final Map<Integer,Integer> BANK = bank();
    private static Map<Integer,Integer> bank() {
        Map<Integer,Integer> b = new HashMap<>();
        int[][] items = {{12899,1},{4708,1},{4712,1},{4714,1},{12002,1},{2412,1},{11785,1},{9242,500},{2503,1},{2497,1},
            {2491,1},{4151,1},{12954,1},{10551,1},{1079,1},{7462,1},{11840,1},{6585,1},{6570,1},{10828,1},{22109,1},
            {7946,30},{2434,10},{3026,5},{23733,2},{12695,2},{3040,2},{11951,3},{12905,2},{8013,20},
            {560,500},{565,500},{554,2000},{556,2000},{562,500}};
        for (int[] i : items) b.put(i[0], i[1]);
        return Map.copyOf(b);
    }
    private static AccountContext ctx() {
        Map<String,Integer> lv = new HashMap<>();
        for (String s : List.of("Attack","Strength","Defence","Ranged","Magic","Prayer","Hitpoints","Slayer","Mining")) lv.put(s, 85);
        return new AccountContext(lv, Map.of());
    }

    @Test void everyBestInBankBossOffersEveryStyleTheEngineAllows() {
        int offered = 0, refused = 0;
        for (var e : BossRegistry.all()) {
            if (!e.bestBankAllowed()) {
                assertTrue(EngineStyleMethods.methods(e.id()).isEmpty(), "Wilderness stays off: " + e.id());
                continue;
            }
            for (CombatStyle s : CombatStyle.values()) {
                String why = EngineStyleMethods.unavailableReason(e.id(), s);
                var choice = StyleMethodPicker.choose(e.id(), s, null, Tier.RECOMMENDED);
                if (why != null) { refused++; continue; }
                assertNotNull(choice, e.id() + " " + s);
                assertTrue(choice.hasGear(), "gear-backed: " + e.id() + " " + s + " -> " + choice.method());
                assertEquals(s, MethodStyles.of(e.id(), choice.method()).primary(), e.id() + " " + s + " -> " + choice.method());
                offered++;
            }
        }
        assertTrue(offered > 100, "styles offered: " + offered);
        assertTrue(refused > 0, "engine immunities still refuse some styles");
        assertNotNull(EngineStyleMethods.unavailableReason("Kraken", CombatStyle.MELEE), "Kraken is immune to melee");
        assertNotNull(EngineStyleMethods.unavailableReason("Grotesque Guardians", CombatStyle.MAGIC));
        assertNull(StyleMethodPicker.choose("Kraken", CombatStyle.MELEE, null, Tier.RECOMMENDED));
    }

    @Test void reviewedMethodsAreNeverReplacedOrShadowed() {
        // Kree'arra already has Wiki melee, ranged and magic plans: nothing is added.
        assertTrue(EngineStyleMethods.methods("Kree'arra").isEmpty());
        // Graardor and the Kings keep their own pilots.
        assertTrue(EngineStyleMethods.methods("General Graardor").isEmpty());
        assertTrue(EngineStyleMethods.methods("Dagannoth Kings").isEmpty());
        // OUTFITTER-SWEEP-01 (owner sweep 2026-11-17): Vorkath's "Melee · lance / fang" is a research draft only, so the
        // owned melee search is added beside it; the reviewed crossbow plan still covers Ranged.
        assertEquals(List.of(EngineStyleMethods.MELEE, EngineStyleMethods.MAGIC), EngineStyleMethods.methods("Vorkath"));
        assertEquals("Ranged crossbow", StyleMethodPicker.choose("Vorkath", CombatStyle.RANGED, null, Tier.RECOMMENDED).method());
    }

    @Test void engineOnlyStyleKeepsEncounterProtectionAndBuildsItsInventoryFromTheBank() {
        var sel = TieredOutfitterCatalog.find("Vorkath", EngineStyleMethods.MAGIC, Tier.RECOMMENDED);
        assertNotNull(sel);
        assertEquals("Magic", sel.profile().style());
        assertTrue(sel.profile().gear().stream().anyMatch(i -> i != null && SlotCriticality.protectedItem("Vorkath", 6, i)),
            "dragonfire shield carried from Vorkath's own Wiki plan");
        var plan = BestBankPlanner.plan("Vorkath", EngineStyleMethods.MAGIC, Tier.RECOMMENDED, BankEvidence.fixture(BANK), ctx(),
            ItemFacts.catalogDerived());
        var weapon = plan.gear().get(4).shown();
        assertNotNull(weapon, "Best Gear Setup engine picks a weapon");
        assertTrue(BANK.containsKey(weapon.id()), "the weapon comes from the bank: " + weapon.name());
        var packed = new ArrayList<String>();
        for (var c : plan.inventory()) if (c.status() == SupplyStatus.STOCKED && c.shown() != null) packed.add(c.shown().name());
        assertTrue(packed.contains("Teleport to house (tablet)"));
        assertTrue(packed.contains("Extended antifire(4)"), "antifire because Vorkath's Wiki plans pack one: " + packed);
        assertTrue(packed.contains("Anti-venom(4)"), "venom protection because the Wiki plans pack anti-venom: " + packed);
        assertTrue(packed.contains("Magic potion(4)"));
        assertEquals(4, packed.stream().filter("Prayer potion(4)"::equals).count());
        assertTrue(packed.stream().filter("Monkfish"::equals).count() >= 15, "owned food fills the space: " + packed);
        assertTrue(plan.inventory().stream().noneMatch(c -> c.status() == SupplyStatus.NOT_OBSERVED), "nothing unowned is asked for");
    }

    @Test void wikiPlanUsesOwnedSuppliesInsteadOfShowingThemMissing() {
        String method = StyleMethodPicker.choose("Kree'arra", CombatStyle.RANGED, null, Tier.RECOMMENDED).method();
        var plan = BestBankPlanner.plan("Kree'arra", method, Tier.RECOMMENDED, BankEvidence.fixture(BANK), ctx(),
            ItemFacts.catalogDerived());
        var shown = new ArrayList<String>();
        for (var c : plan.inventory()) if (c.status() == SupplyStatus.STOCKED && c.shown() != null) shown.add(c.planned().name() + "->" + c.shown().name());
        assertTrue(shown.contains("Super restore(4)->Prayer potion(4)"), shown.toString());
        assertTrue(shown.contains("Saradomin brew(4)->Monkfish"), shown.toString());
        assertTrue(shown.contains("Bastion potion(4)->Divine ranging potion(4)"), shown.toString());
        assertTrue(plan.shortages().stream().anyMatch(s -> s.contains("Saradomin brew(4): using owned Monkfish")), "weaker swap is disclosed");
        assertTrue(plan.options().stream().anyMatch(o -> o.startsWith("Inventory: Wiki supplies you don't own replaced by owned ones")));
        // Keys, pouches and route items are never substituted.
        assertTrue(plan.inventory().stream().anyMatch(c -> c.planned() != null && c.planned().name().equals("Ecumenical key")
            && c.status() == SupplyStatus.NOT_OBSERVED));
    }

    @Test void substitutionRulesAreConservative() {
        // Fish never become brews; a brew-only bank leaves a shark unmet.
        assertTrue(SupplySubstitutes.find(385, Map.of(6685, 5), 1).isEmpty());
        // A prayer potion may stand in for a super restore, and the reverse is equivalent.
        assertFalse(SupplySubstitutes.find(3024, Map.of(2434, 5), 1).orElseThrow().equivalent());
        assertTrue(SupplySubstitutes.find(2434, Map.of(3024, 5), 1).orElseThrow().equivalent());
        // Weaker poison or dragonfire protection is never offered.
        assertTrue(SupplySubstitutes.find(12905, Map.of(2446, 5), 1).isEmpty());
        assertTrue(SupplySubstitutes.find(22209, Map.of(2452, 5), 1).isEmpty());
        // A magic potion never replaces a ranging potion; a super combat covers a super strength.
        assertTrue(SupplySubstitutes.find(2444, Map.of(3040, 5), 1).isEmpty());
        assertTrue(SupplySubstitutes.find(2440, Map.of(12695, 1), 1).orElseThrow().equivalent());
        // Higher healing food is preferred.
        assertEquals("Dark crab", SupplySubstitutes.find(385, Map.of(7946, 5, 11936, 5), 1).orElseThrow().item().name());
        // Non-supplies are never substituted.
        assertTrue(SupplySubstitutes.find(8013, Map.of(8013, 0, 11747, 5), 1).isEmpty());
    }

    @Test void bestGearSetupBooleanSpecDefaultsAreNotReportedAsChanged() {
        var rs = new gg.feral.burrow.gearlab.ReferenceSettings(Map.of("specVulnerability", "false", "specTomeOfWater", "false", "mode", "OWNED_ONLY"));
        assertEquals(Map.of("mode", "OWNED_ONLY"), rs.nonDefault());
    }

    // ---- TPT-INVENTORY-W08: the Alchemical Hydra screenshots ----
    private static final Map<Integer,Integer> HYDRA_BANK = hydraBank();
    private static Map<Integer,Integer> hydraBank() {
        Map<Integer,Integer> b = new HashMap<>();
        int[][] items = {{30076,1},{30079,1},{34401,1},{2581,1},{22109,1},{22951,1},{7462,1},{11771,1},{12926,1},{11230,500},
            {4170,1},{4089,1},{4091,1},{4093,1},{4095,1},{4097,1},{12002,1},{21791,1},
            {9242,1428},{391,120},{2434,138},{23733,16},{12791,1},{560,176},{8013,30},{3040,3}};
        for (int[] i : items) b.put(i[0], i[1]);
        return Map.copyOf(b);
    }

    @Test void hydraWikiInventoryNeverCramsAWholeStackOfPotionsIntoOneSlot() {
        var ch = StyleMethodPicker.choose("Alchemical Hydra", CombatStyle.RANGED, null, Tier.RECOMMENDED);
        var plan = BestBankPlanner.plan("Alchemical Hydra", ch.method(), ch.gearTier(), BankEvidence.fixture(HYDRA_BANK), ctx(),
            ItemFacts.catalogDerived());
        for (var c : plan.inventory()) if (c.shown() != null && c.shown().name().contains("potion"))
            assertEquals(1, c.shown().amount(), "one potion per slot: " + c.shown().name());
        long prayer = plan.inventory().stream().filter(c -> c.shown() != null && c.shown().id() == 2434 && c.status() == SupplyStatus.STOCKED).count();
        assertEquals(4, prayer, "Wiki gives no count: 4 prayer potions, one per slot");
        // Owned food and the owned regular rune pouch replace what is not owned; nothing is left red for them.
        assertTrue(plan.inventory().stream().filter(c -> c.status() == SupplyStatus.STOCKED && c.shown() != null && c.shown().id() == 391).count() >= 20);
        assertTrue(plan.inventory().stream().anyMatch(c -> c.status() == SupplyStatus.STOCKED && c.shown() != null && c.shown().id() == 12791));
        assertTrue(plan.inventory().stream().noneMatch(c -> c.status() == SupplyStatus.NOT_OBSERVED));
    }

    @Test void boltsNothingCanFireAreLeftOut() {
        List<VerifiedOutfitterCatalog.Item> inv = new ArrayList<>(Arrays.asList(
            new VerifiedOutfitterCatalog.Item(9242, "Ruby bolts (e)", -1), new VerifiedOutfitterCatalog.Item(385, "Shark", 1)));
        var notes = BestBankPlanner.dropUnusableAmmo(inv, new VerifiedOutfitterCatalog.Item(12926, "Toxic blowpipe", 1));
        assertEquals(385, inv.get(0).id(), "slot given to the plan's food");
        assertTrue(notes.get(0).contains("Ruby bolts (e) left out"));
        List<VerifiedOutfitterCatalog.Item> keep = new ArrayList<>(List.of(new VerifiedOutfitterCatalog.Item(9242, "Ruby bolts (e)", -1)));
        assertTrue(BestBankPlanner.dropUnusableAmmo(keep, new VerifiedOutfitterCatalog.Item(11785, "Armadyl crossbow", 1)).isEmpty());
        assertEquals(9242, keep.get(0).id());
    }

    @Test void runeCrossbowDoesNotPackOverTierVorkathBolts() {
        var dragon = new VerifiedOutfitterCatalog.Item(21946, "Diamond dragon bolts (e)", 300);
        var regular = new VerifiedOutfitterCatalog.Item(9243, "Diamond bolts (e)", 300);
        var pack = new ArrayList<>(List.of(dragon, regular));
        var runeCrossbow = new VerifiedOutfitterCatalog.Item(9185, "Rune crossbow", 1);
        var notes = BestBankPlanner.dropUnusableAmmo(pack, runeCrossbow);
        assertNull(pack.get(0));
        assertEquals(regular, pack.get(1));
        assertEquals(1, notes.size());
    }

    @Test void missingSpellRunesStayVisibleInsteadOfBeingCoveredByFood() {
        var plan = BestBankPlanner.plan("Alchemical Hydra", EngineStyleMethods.MAGIC, Tier.RECOMMENDED, BankEvidence.fixture(HYDRA_BANK), ctx(),
            ItemFacts.catalogDerived());
        String spell = plan.checks().stream().filter(c -> c.startsWith("Spell:")).findFirst().orElse("");
        boolean runesMissing = plan.shortages().stream().anyMatch(s -> s.contains(" rune for "));
        if (runesMissing)
            assertTrue(plan.inventory().stream().anyMatch(c -> c.status() == SupplyStatus.NOT_OBSERVED && c.planned() != null
                && c.planned().name().endsWith(" rune")), "a missing rune keeps a visible cell: " + spell);
    }

    // ---- TPT-AUDIT-W09 ----
    @Test void aThrownWeaponIsTheWholeStackNotOneKnife() {
        Map<Integer,Integer> bank = new HashMap<>(HYDRA_BANK);
        bank.remove(12926); bank.remove(11230); bank.put(868, 650); // rune knives, no blowpipe, no crossbow
        var ch = StyleMethodPicker.choose("Alchemical Hydra", CombatStyle.RANGED, null, Tier.RECOMMENDED);
        var plan = BestBankPlanner.plan("Alchemical Hydra", ch.method(), ch.gearTier(), BankEvidence.fixture(bank), ctx(), ItemFacts.catalogDerived());
        var w = plan.gear().get(4).shown();
        if (w != null && FeralGearLabBestBank.thrownWeapon(w.name())) assertEquals(bank.get(w.id()).intValue(), w.amount(), w.name());
        assertTrue(plan.inventory().stream().noneMatch(c -> c.shown() != null && c.shown().name().contains("bolts")), "no bolts without a crossbow");
    }

    @Test void boltsStayOnlyForAnOwnedCrossbow() {
        List<VerifiedOutfitterCatalog.Item> inv = new ArrayList<>(Arrays.asList(
            new VerifiedOutfitterCatalog.Item(26374, "Zaryte crossbow", 1), new VerifiedOutfitterCatalog.Item(9242, "Ruby bolts (e)", -1),
            new VerifiedOutfitterCatalog.Item(385, "Shark", 1)));
        BestBankPlanner.dropUnusableAmmo(inv, new VerifiedOutfitterCatalog.Item(12926, "Toxic blowpipe", 1), Set.of(9242, 385));
        assertEquals(385, inv.get(1).id(), "the Zaryte crossbow is not owned, so its bolts go");
    }

    @Test void singleItemsWithNoWikiCountAreOneItemAndStacksKeepTheirPlaceInTheTab() {
        List<VerifiedOutfitterCatalog.Item> inv = new ArrayList<>(Arrays.asList(
            new VerifiedOutfitterCatalog.Item(11941, "Looting bag", -1), new VerifiedOutfitterCatalog.Item(560, "Death rune", -1)));
        BestBankPlanner.countUnknownSupplies(inv);
        assertEquals(1, inv.get(0).amount());
        assertEquals(-1, inv.get(1).amount(), "runes keep the whole stack");
    }
}
