package gg.feral.burrow.gearlab;

import gg.feral.burrow.gearlab.calc.AttackStyle;
import gg.feral.burrow.gearlab.calc.FillMode;
import gg.feral.burrow.gearlab.calc.SetupResult;
import gg.feral.burrow.gearlab.data.CombatClass;
import gg.feral.burrow.gearlab.data.GearItem;
import gg.feral.burrow.gearlab.data.Slot;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * TPT-BGS-W04: the bridge is one donor DPS search with explicit, matched inputs. These are controlled engine checks on
 * bundled Wiki data, not a native-client or Best Gear Setup UI comparison.
 */
final class TptBridgeW04JUnitTest {
    static int id(String name, Slot slot) {
        for (GearItem g : TptOptimizerBridge.gameData().getItems(slot))
            if (g.getName().equalsIgnoreCase(name)) return g.getId();
        throw new AssertionError("no catalogue item " + name);
    }
    static Map<Integer, Long> kreeRangedBank() {
        Map<Integer, Long> m = new TreeMap<>();
        for (String[] e : new String[][]{{"rune crossbow","WEAPON"},{"black d'hide body","BODY"},{"black d'hide chaps","LEGS"},
                {"black d'hide vambraces","HANDS"},{"coif","HEAD"},{"ava's accumulator","CAPE"},{"amulet of glory","NECK"},
                {"snakeskin boots","FEET"},{"archers ring","RING"},{"rune platebody","BODY"},{"rune full helm","HEAD"},
                {"rune platelegs","LEGS"},{"leather gloves","HANDS"}})
            m.put(id(e[0], Slot.valueOf(e[1])), 1L);
        m.put(id("diamond bolts (e)", Slot.AMMO), 500L);
        m.put(id("adamant bolts", Slot.AMMO), 500L);
        return m;
    }
    static TptOptimizerBridge.Request kree() {
        var r = new TptOptimizerBridge.Request();
        r.monster = "kree'arra (normal)"; r.combatClass = CombatClass.RANGED;
        r.attack = r.strength = r.defence = r.ranged = r.magic = r.prayer = r.hitpoints = r.slayer = 80;
        r.holdings = kreeRangedBank();
        return r;
    }
    static List<Integer> gear(SetupResult s) {
        List<Integer> out = new ArrayList<>();
        for (Slot slot : Slot.values()) { GearItem g = s.getLoadout().get(slot); out.add(g == null ? null : g.getId()); }
        return out;
    }
    @Test void oneSearchDonorDefaultFillAndStatedAssumptions() {
        var a = TptOptimizerBridge.optimize(kree());
        var b = TptOptimizerBridge.optimize(kree());
        assertNotNull(a.result, a.failure);
        assertEquals(gear(a.result), gear(b.result), "deterministic for identical inputs");
        assertEquals(a.result.getDps().getDps(), b.result.getDps().getDps(), 0.0);
        assertTrue(a.assumptions.contains("fill NONE"), a.assumptions);
        assertTrue(a.assumptions.contains("thrall off") && a.assumptions.contains("specials during kill off"), a.assumptions);
        assertEquals(Set.of(AttackStyle.Type.RANGED), a.styles, "Best Gear Setup's Ranged tab");
        System.out.println("W04 KREE RANGED " + gear(a.result) + " dps=" + a.result.getDps().getDps());
    }
    @Test void thrallAddsDpsButDoesNotChangeTheRangedArmour() {
        var off = TptOptimizerBridge.optimize(kree());
        var r = kree(); r.thrall = true; r.markOfDarkness = true;
        var on = TptOptimizerBridge.optimize(r);
        assertNotNull(on.result, on.failure);
        assertEquals(gear(off.result), gear(on.result), "a thrall's damage does not depend on worn ranged gear");
        assertTrue(on.result.getDps().getDps() > off.result.getDps().getDps(), "thrall included in the DPS");
        System.out.println("W04 KREE THRALL off=" + off.result.getDps().getDps() + " on=" + on.result.getDps().getDps());
    }
    @Test void observedPrayerUnlocksAreUsedAndUnknownMeansAssumed() {
        var unknown = TptOptimizerBridge.optimize(kree());
        var r = kree(); r.prayerUnlocks = Set.of();
        var none = TptOptimizerBridge.optimize(r);
        assertNotEquals(unknown.prayers.get(CombatClass.RANGED).getName(), none.prayers.get(CombatClass.RANGED).getName());
        assertTrue(none.assumptions.contains("prayer unlocks []"), none.assumptions);
    }
    @Test void onlyOwnedItemsAreEverChosen() {
        var o = TptOptimizerBridge.optimize(kree());
        Set<Integer> owned = TptOptimizerBridge.expand(kree().holdings.keySet());
        for (Integer i : gear(o.result)) if (i != null) assertTrue(owned.contains(i) || ownedVariant(i, owned), "owned: " + i);
    }
    private static boolean ownedVariant(int id, Set<Integer> owned) {
        GearItem g = TptOptimizerBridge.catalogItem(id);
        return g != null && g.getVariants() != null && g.getVariants().stream().anyMatch(owned::contains);
    }
    @Test void twoHandedWeaponNeverKeepsAnOffhand() {
        var r = new TptOptimizerBridge.Request();
        r.monster = "general graardor"; r.combatClass = CombatClass.MELEE;
        r.attack = r.strength = r.defence = r.ranged = r.magic = r.prayer = r.hitpoints = r.slayer = 99;
        r.holdings = new TreeMap<>(Map.of(id("abyssal whip", Slot.WEAPON), 1L,
            id("dragon defender", Slot.SHIELD), 1L, id("bandos godsword", Slot.WEAPON), 1L, id("dragon warhammer", Slot.WEAPON), 1L));
        var o = TptOptimizerBridge.optimize(r);
        assertNotNull(o.result, o.failure);
        GearItem w = o.result.getLoadout().getWeapon();
        if (w.isTwoHanded()) assertNull(o.result.getLoadout().get(Slot.SHIELD), "2H weapon with an offhand: " + gear(o.result));
        // And with only a 2H weapon owned, the shield slot is empty even though a defender is held.
        r.holdings = new TreeMap<>(Map.of(id("bandos godsword", Slot.WEAPON), 1L, id("dragon defender", Slot.SHIELD), 1L));
        var only = TptOptimizerBridge.optimize(r);
        assertNotNull(only.result, only.failure);
        assertTrue(only.result.getLoadout().getWeapon().isTwoHanded());
        assertNull(only.result.getLoadout().get(Slot.SHIELD));
    }
    @Test void fillModeIsNeverAnOutfitterSecondPass() {
        var r = kree();
        assertEquals(FillMode.NONE, r.fillMode, "donor default");
    }
}
