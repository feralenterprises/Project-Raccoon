package gg.feral.burrow.core;

import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * #294: Rex safespot's RECOMMENDED tier wears Guthan helm/platebody/chainskirt with a Trident and carries the
 * Guthan's warspear as an INVENTORY healing switch. The healing phase exists only with all four usable pieces.
 *
 * <p>Runs the production planner against the reviewed profile with synthetic bank stock. Rex Recommended is a
 * HybridRosters method, so BestBankPlanner.plan routes it to HybridBankPlanner (verified by the first native run). 0/4 .. 4/4 owned cases; an unusable phase must never look usable, and an unowned or
 * pointless warspear must never take an Actual Pack slot.
 */
final class RexGuthanHealingSwitchJUnitTest {
    private static final String BOSS = "Dagannoth Kings";
    private static final String METHOD = "Rex safespot with Guthan healing switch";
    private static final int HELM = 4724, WARSPEAR = 4726, BODY = 4728, SKIRT = 4730;
    private static final int[] SET = {HELM, BODY, SKIRT, WARSPEAR};

    private static BestBankPlanner.Plan plan(Map<Integer,Integer> owned, Map<Integer,String> names) {
        return BestBankPlanner.plan(BOSS, METHOD, Tier.RECOMMENDED, BestBankPlannerJUnitTest.bank(owned),
            BestBankPlannerJUnitTest.MAX, ItemFacts.catalogDerived(), names);
    }

    /** Every reviewed Recommended item, then only {@code keep} of the four Guthan pieces. */
    private static Map<Integer,Integer> ownedWith(int... keep) {
        var profile = BestBankPlannerJUnitTest.profile(BOSS, METHOD, Tier.RECOMMENDED);
        Map<Integer,Integer> m = new HashMap<>(BestBankPlannerJUnitTest.ownAll(profile));
        for (int id : SET) m.remove(id);
        for (int id : keep) m.put(id, 1);
        return m;
    }

    private static boolean packed(BestBankPlanner.Plan p, int id) {
        return p.inventory().stream().anyMatch(c -> c.shown() != null && c.shown().id() == id);
    }

    private static String guthanBlocker(BestBankPlanner.Plan p) {
        return p.blockers().stream().anyMatch(b -> b.startsWith("Guthan set incomplete"))
            ? String.join(" | ", p.blockers()) : null;
    }
    private static boolean namesMissing(String blockers, String piece) {
        return blockers.contains("essential " + piece + " not observed") || blockers.contains("Switch " + piece + " not observed");
    }

    private static boolean wearsGuthanArmour(BestBankPlanner.Plan p) {
        for (int slot : new int[]{0, 5, 7}) {
            var c = p.gear().get(slot);
            if (c.shown() == null || !c.status().physicallyOwned() || c.shown().name() == null
                || !c.shown().name().toLowerCase().contains("guthan")) return false;
        }
        return true;
    }

    @Test
    void recommendedTierIsPlannedByTheHybridPlanner() {
        assertNotNull(HybridRosters.find(BOSS, METHOD, Tier.RECOMMENDED), "fixture: Rex Recommended is a hybrid roster");
        assertFalse(plan(ownedWith(SET), Map.of()).hybridStages().isEmpty(), "the plan carries hybrid phases");
    }

    @Test
    void recommendedProfileReallyCarriesTheWarspearAsAnInventorySwitch() {
        var profile = BestBankPlannerJUnitTest.profile(BOSS, METHOD, Tier.RECOMMENDED);
        assertNotEquals(WARSPEAR, profile.gear().get(SlotCriticality.WEAPON).id(), "fixture: worn weapon is the trident");
        assertTrue(profile.inventory().stream().anyMatch(i -> i != null && i.id() == WARSPEAR),
            "fixture: the warspear is a pack switch, which the old worn-only set check could never count");
    }

    @Test
    void fourOfFourIsAUsableHealingSwitch() {
        var p = plan(ownedWith(SET), Map.of());
        assertTrue(wearsGuthanArmour(p), "4/4 fixture expects Feral Gear Lab to keep the owned Guthan armour: " + p.gear());
        assertNull(guthanBlocker(p), "a complete owned set must not be blocked: " + p.blockers());
        assertTrue(p.inventory().stream().anyMatch(c -> c.shown() != null && c.shown().id() == WARSPEAR
            && c.status() == BestBankPlanner.SupplyStatus.SWITCH_OWNED), "the owned warspear is packed as the switch");
    }

    @Test
    void threeOfFourArmourWithoutWarspearIsUnavailableAndPacksNothing() {
        var p = plan(ownedWith(HELM, BODY, SKIRT), Map.of());
        String b = guthanBlocker(p);
        assertNotNull(b, "3/4 must not offer healing: " + p.blockers());
        assertTrue(namesMissing(b, "Guthan's warspear"), b);
        // Known wording limit (not changed here): with no warspear the hybrid Melee phase cannot be built, so its
        // phase lines list every Guthan piece, owned or not. The Magic phase does not call owned armour missing.
        assertTrue(p.blockers().stream().noneMatch(x -> x.startsWith("Magic: essential Guthan's")),
            "owned armour is not reported missing for the worn Magic phase: " + b);
        assertFalse(packed(p, WARSPEAR), "an unowned warspear must never appear in the Actual Pack");
    }

    @Test
    void twoOfFourNamesEveryMissingPiece() {
        var p = plan(ownedWith(HELM, WARSPEAR), Map.of());
        String b = guthanBlocker(p);
        assertNotNull(b, p.blockers().toString());
        assertTrue(namesMissing(b, "Guthan's platebody") && namesMissing(b, "Guthan's chainskirt"), b);
        assertFalse(namesMissing(b, "Guthan's helm"), "the owned helm is not missing: " + b);
        assertFalse(packed(p, WARSPEAR), "an owned warspear is dead weight without the armour; keep the slot free");
    }

    @Test
    void oneOfFourOwnedWarspearAloneIsNotPacked() {
        var p = plan(ownedWith(WARSPEAR), Map.of());
        String b = guthanBlocker(p);
        assertNotNull(b, p.blockers().toString());
        assertTrue(namesMissing(b, "Guthan's helm"), b);
        assertFalse(packed(p, WARSPEAR), "an owned warspear alone must not be packed as a working switch");
        // The hybrid pack is normalised afterwards (empty cells become "Reserved free space"), so the explanation
        // lives in the plan: the full-set blocker and the truthful non-Guthan option.
        assertTrue(p.options().stream().anyMatch(o -> o.startsWith("No full Guthan set") && o.contains("not equivalent")),
            "the plan explains why healing is unavailable: " + p.options());
        // Owner sweep 2026-11-22: the phase guide must not say "Equip Guthan's warspear" for an unavailable phase.
        assertTrue(p.options().stream().noneMatch(o -> o.toLowerCase().contains("equip guthan")
                || (o.contains(" -> ") && o.toLowerCase().contains("guthan's warspear"))),
            "no switch guide toward the unavailable Guthan phase: " + p.options());
        assertTrue(p.switches().stream().noneMatch(sw -> sw.toString().toLowerCase().contains("guthan's warspear")),
            String.valueOf(p.switches()));
    }

    @Test
    void zeroOfFourOffersOnlyTruthfulNonGuthanAlternatives() {
        var p = plan(ownedWith(), Map.of());
        String b = guthanBlocker(p);
        assertNotNull(b, p.blockers().toString());
        for (String piece : new String[]{"Guthan's helm", "Guthan's platebody", "Guthan's chainskirt", "Guthan's warspear"})
            assertTrue(namesMissing(b, piece), piece + " missing from: " + b);
        assertFalse(packed(p, WARSPEAR));
        assertTrue(p.options().stream().anyMatch(o -> o.contains("Entry or Optimal") && o.contains("not equivalent")),
            "point to owned non-Guthan searches without claiming equal sustain: " + p.options());
        assertNotEquals(BestBankPlanner.Verdict.READY, p.verdict());
    }

    /*
     * Variant cases. Ids from the bundled Gear Lab wiki-gamedata: Guthan's warspear lists wearable variants
     * 4910-4913 (degraded 100..25); the broken "0" copy (4914) is not a wearable catalogue variant. Production
     * classification is by the NAME RuneLite reports for each observed id (NamedVariantRules).
     */
    private static final int SYNTH_WARSPEAR_75 = 4911, SYNTH_WARSPEAR_0 = 4914;

    @Test
    void degradedButWearableWarspearCountsTowardTheSet() {
        Map<Integer,Integer> owned = ownedWith(HELM, BODY, SKIRT);
        owned.put(SYNTH_WARSPEAR_75, 1);
        var p = plan(owned, Map.of(SYNTH_WARSPEAR_75, "Guthan's warspear 75"));
        assertTrue(wearsGuthanArmour(p), p.gear().toString());
        assertNull(guthanBlocker(p), "a reviewed degraded warspear is usable: " + p.blockers());
        assertTrue(packed(p, SYNTH_WARSPEAR_75), "the owned degraded copy is the packed switch");
    }

    @Test
    void brokenWarspearNeverCountsTowardTheSet() {
        Map<Integer,Integer> owned = ownedWith(HELM, BODY, SKIRT);
        owned.put(SYNTH_WARSPEAR_0, 1);
        var p = plan(owned, Map.of(SYNTH_WARSPEAR_0, "Guthan's warspear 0"));
        String b = guthanBlocker(p);
        assertNotNull(b, "a broken warspear cannot heal: " + p.blockers());
        assertTrue(namesMissing(b, "Guthan's warspear"), b);
        assertFalse(packed(p, SYNTH_WARSPEAR_0));
    }

    @Test
    void brokenArmourPieceNameIsNotASetPiece() {
        assertTrue(SlotCriticality.brokenSetPiece(new Item(1, "Guthan's helm 0", 1)));
        assertFalse(SlotCriticality.brokenSetPiece(new Item(1, "Guthan's helm 25", 1)));
        assertFalse(SlotCriticality.brokenSetPiece(new Item(HELM, "Guthan's helm", 1)));
    }

    @Test
    void healingSwitchNeedsAFreeSlotForTheDisplacedShield() {
        // Worn trident + crystal shield, warspear (two-handed) in the pack. Swapping needs one empty cell for the shield.
        var facts = ItemFacts.catalogDerived();
        assertEquals(ItemFacts.Hands.TWO, facts.find(WARSPEAR).orElseThrow().hands(), "fixture: warspear is two-handed");
        List<BestBankPlanner.GearCell> gear = new ArrayList<>();
        for (int i = 0; i < 11; i++) gear.add(new BestBankPlanner.GearCell(null, null, BestBankPlanner.GearStatus.EMPTY, ""));
        gear.set(SlotCriticality.WEAPON, new BestBankPlanner.GearCell(new Item(12899, "Trident of the Swamp", 1),
            new Item(12899, "Trident of the Swamp", 1), BestBankPlanner.GearStatus.OWNED, ""));
        gear.set(SlotCriticality.SHIELD, new BestBankPlanner.GearCell(new Item(23991, "Crystal shield", 1),
            new Item(23991, "Crystal shield", 1), BestBankPlanner.GearStatus.OWNED, ""));
        List<Item> pack = List.of(new Item(WARSPEAR, "Guthan's warspear", 1));
        var full = BestBankPlanner.simulateSwitches(gear, pack, 0, facts);
        assertTrue(full.stream().anyMatch(s -> s.verified() && !s.fits()), "a full pack cannot take the shield: " + full);
        var room = BestBankPlanner.simulateSwitches(gear, pack, 1, facts);
        assertTrue(room.stream().allMatch(s -> s.verified() && s.fits()), "one free cell is enough: " + room);
    }
}
