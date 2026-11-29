package gg.feral.burrow.core;

import gg.feral.burrow.core.BestBankPlanner.GearCell;
import gg.feral.burrow.core.BestBankPlanner.GearStatus;
import gg.feral.burrow.core.BestBankPlanner.Plan;
import gg.feral.burrow.core.BestBankPlanner.Verdict;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * #295 (Chaos Elemental, Trouver-locked Void): when the Wilderness kit drops a set the max-damage pick wore in full,
 * the owner sees which piece was not carried and the kit's own reason. Display only; the kit decision is unchanged.
 *
 * Ids are the locked (l) variants listed for the Void entries in the bundled Gear Lab game data.
 */
final class WildernessSetLossReasonJUnitTest {
    private static final Item HELM = new Item(24184, "Void ranger helm (l)", 1);
    private static final Item TOP = new Item(24177, "Void knight top (l)", 1);
    private static final Item ROBE = new Item(24179, "Void knight robe (l)", 1);
    private static final Item GLOVES = new Item(24182, "Void knight gloves (l)", 1);

    private static Plan plan(Item head, Item body, Item legs, Item hands) {
        List<GearCell> gear = new ArrayList<>();
        for (int i = 0; i < 11; i++) gear.add(new GearCell(null, null, GearStatus.EMPTY, ""));
        if (head != null) gear.set(0, new GearCell(head, head, GearStatus.OWNED_VARIANT, ""));
        if (body != null) gear.set(5, new GearCell(body, body, GearStatus.OWNED_VARIANT, ""));
        if (legs != null) gear.set(7, new GearCell(legs, legs, GearStatus.OWNED_VARIANT, ""));
        if (hands != null) gear.set(8, new GearCell(hands, hands, GearStatus.OWNED_VARIANT, ""));
        List<BestBankPlanner.SupplyCell> pack = new ArrayList<>();
        for (int i = 0; i < 28; i++) pack.add(new BestBankPlanner.SupplyCell(null, null, BestBankPlanner.SupplyStatus.EMPTY, ""));
        return new Plan("Chaos Elemental", "Scorching bow", Tier.RECOMMENDED, Tier.RECOMMENDED, Verdict.VERIFY,
            gear, pack, List.of(), List.of(), List.of(), 0, 28, List.of(), "test", null, List.of());
    }

    @Test
    void droppedVoidSetNamesTheMissingPieceAndTheKitReason() {
        var maxDps = plan(HELM, TOP, ROBE, GLOVES);
        var kit = plan(HELM, TOP, ROBE, new Item(7462, "Barrows gloves", 1));
        var notes = BestBankPlanner.wildernessSetLossNotes(maxDps, kit, Map.of(),
            id -> id == GLOVES.id() ? "replacement route unverified" : null);
        assertEquals(1, notes.size(), notes.toString());
        String n = notes.get(0);
        assertTrue(n.contains("full Void set"), n);
        assertTrue(n.contains("Void knight gloves (l): replacement route unverified"), n);
        assertFalse(n.contains("Void knight top"), "pieces still worn are not listed: " + n);
    }

    @Test
    void keptVoidSetOrNeverWornSetSaysNothing() {
        var full = plan(HELM, TOP, ROBE, GLOVES);
        assertTrue(BestBankPlanner.wildernessSetLossNotes(full, full, Map.of(), id -> "x").isEmpty());
        var none = plan(null, null, null, null);
        assertTrue(BestBankPlanner.wildernessSetLossNotes(none, full, Map.of(), id -> "x").isEmpty(),
            "a set the max-damage pick did not wear in full is a damage decision, not a kit loss");
        var three = plan(HELM, TOP, ROBE, null);
        assertTrue(BestBankPlanner.wildernessSetLossNotes(three, none, Map.of(), id -> "x").isEmpty(),
            "3/4 Void is not a set effect");
    }
}
