package gg.feral.burrow.core;

import gg.feral.burrow.core.BestBankPlanner.SupplyCell;
import gg.feral.burrow.core.BestBankPlanner.SupplyStatus;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import gg.feral.burrow.gearlab.TptOptimizerBridge;
import gg.feral.burrow.gearlab.data.CombatClass;
import gg.feral.burrow.inventory.SupplyCatalog;
import gg.feral.burrow.inventory.SupplyCatalog.Family;
import gg.feral.burrow.inventory.SupplyCatalog.Role;
import java.util.List;
import java.util.Map;

/**
 * Shared combo-food reserve for every boss, applied after mandatory supplies and the ordinary food fill.
 *
 * <p>Heuristic, not an encounter simulation. A cooked karambwan can be eaten in the same tick as another food
 * (combo eating; this is not tick eating and no tick-perfect timing is assumed). The reserve is packed only when
 * one listed max hit of the boss needs at least one and a half of the packed primary food to heal back, the account
 * owns both foods, and the trip already carries at least {@link #MIN_FOOD_CELLS} food. The quantity is the owner's
 * starting guideline of {@link #GUIDELINE}, never more than a quarter of the food cells or the observed stock.
 * Unknown boss max hit means no reserve and no claim.
 */
final class ComboFoodReserve {
    private ComboFoodReserve() {}
    static final int GUIDELINE = 4;
    static final int MIN_FOOD_CELLS = 8;
    private static final int VARIABLE_HEAL_CEILING = 22; // anglerfish heals up to 22; its catalogue heal is -1

    /** Largest bundled max hit across the boss's Feral Gear Lab targets, or -1 when none is known. */
    static int bossMaxHit(String boss) {
        int max = -1;
        for (CombatClass cls : CombatClass.values()) max = Math.max(max, TptOptimizerBridge.monsterMaxHit(FeralGearLabBestBank.target(boss, cls)));
        return max;
    }

    static int heal(SupplyCatalog.Item item) { return item.heal() > 0 ? item.heal() : VARIABLE_HEAL_CEILING; }

    /** How many karambwans the trip should carry for this boss, primary food and food-cell count. */
    static int target(int bossMaxHit, int primaryHeal, int foodCells) {
        if (bossMaxHit <= 0 || primaryHeal <= 0 || foodCells < MIN_FOOD_CELLS) return 0;
        if (bossMaxHit * 2 < primaryHeal * 3) return 0;
        return Math.min(GUIDELINE, foodCells / 4);
    }

    /** Swaps trailing primary-food cells for owned karambwans up to the target. Returns the number now carried. */
    static int apply(String boss, List<SupplyCell> cells, Map<Integer,Integer> remaining, List<String> options) {
        if (BossRegistry.freeToPlay(boss)) return 0;
        Item karambwan = new Item(SupplyCatalog.KARAMBWAN.primary().id(), SupplyCatalog.KARAMBWAN.primary().name(), 1);
        int carried = 0, primaryCells = 0, primaryHeal = 0;
        String primaryName = null;
        for (SupplyCell c : cells) {
            if (!LoadoutInventory.packed(c)) continue;
            Family f = SupplyCatalog.family(c.shown().id()).orElse(null);
            if (f == null || f.role() != Role.FOOD || f.potion()) continue;
            if (f == SupplyCatalog.KARAMBWAN) { carried++; continue; }
            int h = SupplyCatalog.item(c.shown().id()).map(ComboFoodReserve::heal).orElse(0);
            primaryCells++;
            if (h > primaryHeal) { primaryHeal = h; primaryName = c.shown().name(); }
        }
        int karambwanHeal = heal(SupplyCatalog.KARAMBWAN.primary());
        int maxHit = bossMaxHit(boss);
        if (primaryHeal <= karambwanHeal) return carried; // karambwans are already the best food; nothing to pair them with
        int target = target(maxHit, primaryHeal, primaryCells + carried);
        int before = carried;
        for (int i = cells.size() - 1; i >= 0 && carried < target && primaryCells > target; i--) {
            SupplyCell c = cells.get(i);
            if (!LoadoutInventory.packed(c) || c.shown().amount() > 1) continue;
            Family f = SupplyCatalog.family(c.shown().id()).orElse(null);
            if (f == null || f.role() != Role.FOOD || f.potion() || f == SupplyCatalog.KARAMBWAN) continue;
            if (remaining.getOrDefault(karambwan.id(), 0) <= 0) break;
            remaining.computeIfPresent(karambwan.id(), (k, v) -> v > 1 ? v - 1 : null);
            remaining.merge(c.shown().id(), 1, Integer::sum);
            cells.set(i, new SupplyCell(c.planned(), karambwan, SupplyStatus.STOCKED,
                "TPT combo food: eat with " + c.shown().name() + " in one tick after a large hit"));
            carried++; primaryCells--;
        }
        if (carried > 0 && target > 0)
            options.add("Combo food: " + carried + " Cooked karambwan with " + primaryName + " (boss max hit " + maxHit
                + " vs " + primaryHeal + " per " + primaryName + "); combo eating, not tick eating; heuristic reserve"
                + (carried > before ? "" : " already in the reference layout"));
        else if (target > 0 && remaining.getOrDefault(karambwan.id(), 0) <= 0)
            options.add("Combo food: none observed; boss max hit " + maxHit + " exceeds one " + primaryName);
        return carried;
    }
}
