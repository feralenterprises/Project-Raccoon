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
 * Owner native sweep 2026-11-22 (Venenatis): "Neck: you own Amulet of glory(6) (id 11978); this variant is not reviewed
 * yet, so it is not counted" while the same kit listed glory(6) as carried. 11978 is a listed variant of the Gear Lab
 * glory entry (1704), so the optimizer DOES count it. The diagnosis must not claim otherwise; real gaps stay reported.
 */
final class BestBankDiagnosisCountedVariantJUnitTest {
    private static final Item PLANNED_GLORY = new Item(1704, "Amulet of glory", 1);
    private static final Item FURY = new Item(6585, "Amulet of fury", 1);

    private static Plan neck(GearStatus status, Item shown) {
        List<GearCell> gear = new ArrayList<>();
        for (int i = 0; i < 11; i++) gear.add(new GearCell(null, null, GearStatus.EMPTY, ""));
        gear.set(2, new GearCell(PLANNED_GLORY, shown, status, ""));
        List<BestBankPlanner.SupplyCell> pack = new ArrayList<>();
        for (int i = 0; i < 28; i++) pack.add(new BestBankPlanner.SupplyCell(null, null, BestBankPlanner.SupplyStatus.EMPTY, ""));
        return new Plan("Venenatis", "Melee · engine-only", Tier.RECOMMENDED, Tier.RECOMMENDED, Verdict.VERIFY,
            gear, pack, List.of(), List.of(), List.of(), 0, 28, List.of(), "test", null, List.of());
    }

    private static String neckText(Plan p, Map<Integer, Integer> owned, Map<Integer, String> names) {
        StringBuilder b = new StringBuilder();
        for (var f : BestBankDiagnosis.diagnose(p, owned, names)) if (f.slot() == 2) b.append(f.text()).append('\n');
        return b.toString();
    }

    @Test
    void anOwnedGloryVariantThatGearLabFoldsIsNeverCalledNotCounted() {
        assertTrue(BestBankDiagnosis.countedByGearLab(11978, PLANNED_GLORY), "fixture: 11978 is a variant of the glory entry");
        var owned = Map.of(11978, 1, 6585, 1);
        var names = Map.of(11978, "Amulet of glory(6)", 6585, "Amulet of fury");
        String chosenFury = neckText(neck(GearStatus.OWNED_SUBSTITUTE, FURY), owned, names);
        assertFalse(chosenFury.contains("not counted"), "fury was chosen over a counted glory: " + chosenFury);
        String empty = neckText(neck(GearStatus.OPTIONAL_MISSING, null), owned, names);
        assertFalse(empty.contains("not counted"), empty);
        assertTrue(empty.contains("Feral Gear Lab counts it"), empty);
    }

    @Test
    void aSameNameCopyGearLabDoesNotFoldIsStillReported() {
        assertFalse(BestBankDiagnosis.countedByGearLab(20586, PLANNED_GLORY), "fixture: 20586 is not a glory catalogue variant");
        var owned = Map.of(20586, 1);
        var names = Map.of(20586, "Amulet of glory");
        String text = neckText(neck(GearStatus.OPTIONAL_MISSING, null), owned, names);
        assertTrue(text.contains("20586"), "an unfolded copy is still surfaced: " + text);
    }
}
