package gg.feral.burrow.gearlab;

import gg.feral.burrow.gearlab.data.CombatClass;
import gg.feral.burrow.gearlab.data.Slot;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * TPT-BGS-W06: with Best Gear Setup installed, Outfitter searches with the player's own saved Best Gear Setup
 * settings, applied the way BestGearSetupPlugin.buildSettings / runSearch apply them. Engine checks on bundled data.
 */
final class ReferenceSettingsW06JUnitTest {
    static TptOptimizerBridge.Request kree(Map<String, String> saved) {
        var r = TptBridgeW04JUnitTest.kree();
        r.reference = new ReferenceSettings(saved);
        return r;
    }
    static List<Integer> gear(TptOptimizerBridge.Outcome o) { return TptBridgeW04JUnitTest.gear(o.result); }

    @Test void untouchedBestGearSetupMeansItsDefaultsThrallAndSpecialsOn() {
        var bgs = TptOptimizerBridge.optimize(kree(Map.of()));
        var w04 = TptBridgeW04JUnitTest.kree(); w04.thrall = w04.markOfDarkness = w04.killSpecials = true;
        var manual = TptOptimizerBridge.optimize(w04);
        assertNotNull(bgs.result, bgs.failure);
        assertEquals(gear(manual), gear(bgs));
        assertEquals(manual.result.getDps().getDps(), bgs.result.getDps().getDps(), 1e-9);
        assertNotNull(bgs.result.getThrall(), "Best Gear Setup default: thrall on");
        assertTrue(bgs.assumptions.contains("Best Gear Setup settings: yours (all default)"), bgs.assumptions);
    }
    @Test void savedPotionChoiceChangesTheBoostLikeBestGearSetup() {
        var none = TptOptimizerBridge.optimize(kree(Map.of("rangedPotionChoice", "NONE")));
        var best = TptOptimizerBridge.optimize(kree(Map.of()));
        assertEquals(80, none.boostedLevels.get("ranged"), "no potion: real level");
        assertTrue(best.result.getDps().getDps() >= none.result.getDps().getDps());
        assertTrue(none.assumptions.contains("rangedPotionChoice=NONE"), none.assumptions);
    }
    @Test void itemsExcludedInBestGearSetupAreNeverChosen() {
        var free = TptOptimizerBridge.optimize(kree(Map.of()));
        int body = free.result.getLoadout().get(Slot.BODY).getId();
        var excluded = TptOptimizerBridge.optimize(kree(Map.of("excluded", String.valueOf(body))));
        assertNotNull(excluded.result, excluded.failure);
        assertNotEquals(body, excluded.result.getLoadout().get(Slot.BODY) == null ? -1 : excluded.result.getLoadout().get(Slot.BODY).getId());
    }
    @Test void prayersOffAndStylesOffAreRespected() {
        var noPray = TptOptimizerBridge.optimize(kree(Map.of("usePrayers", "false")));
        assertTrue(noPray.prayers.isEmpty());
        var off = TptOptimizerBridge.optimize(kree(Map.of("styleRanged", "false")));
        assertNull(off.result);
        assertTrue(off.failure.contains("does not apply"), off.failure);
    }
    @Test void fightSettingsPreFightSpecsRaiseDps() {
        var plain = TptOptimizerBridge.optimize(kree(Map.of()));
        var bgs = TptOptimizerBridge.optimize(kree(Map.of("specBgsDamage", "60")));
        assertTrue(bgs.result.getDps().getDps() > plain.result.getDps().getDps(), "defence reduced before the fight");
    }
    @Test void outfitterMandatoryLockWinsItsSlotOverABestGearSetupLock() {
        var merged = TptOptimizerBridge.mergedLocks(
            Map.of(Slot.FEET, gg.feral.burrow.gearlab.calc.SlotLock.item(1)), Map.of(Slot.FEET, gg.feral.burrow.gearlab.calc.SlotLock.item(2)));
        assertEquals(gg.feral.burrow.gearlab.calc.SlotLock.item(2).toString(), merged.get(Slot.FEET).toString());
    }
    @Test void replayCarriesTheSavedSettingsWithoutEscaping() {
        var o = TptOptimizerBridge.optimize(kree(Map.of("thrall", "false")));
        assertTrue(o.replay.contains("\"monster\":\"kree'arra (normal)\""), o.replay);
        assertTrue(o.replay.contains("\"bestGearSetupSettings\":{\"thrall\":\"false\"}"), o.replay);
        assertEquals(CombatClass.RANGED.name(), "RANGED");
    }
}
