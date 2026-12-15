package gg.feral.burrow.core;

import gg.feral.burrow.gearlab.TptOptimizerBridge;
import gg.feral.burrow.gearlab.calc.WeaponRules;
import gg.feral.burrow.gearlab.data.CombatClass;
import gg.feral.burrow.inventory.SupplyCatalog;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Owner-set minimum for a boss recommendation, independent of damage and trip-length estimates. */
public final class BossSupplyBudget {
    public static final int MIN_ATTACKS = 250;

    private BossSupplyBudget() {}

    static final int ICE_SACK = 24607;

    /** Scorpia's Wilderness profile carries one sack per Ancient ice cast. Never credit these outside that plan. */
    static boolean iceSacks(String target, String spell, Map<Integer,Integer> stock) {
        return "Scorpia".equalsIgnoreCase(target) && spell != null
            && java.util.Set.of("ice rush","ice burst","ice blitz","ice barrage").contains(spell.toLowerCase(java.util.Locale.ROOT))
            && stock.getOrDefault(ICE_SACK,0) >= MIN_ATTACKS;
    }


    static void reviewAmmo(FeralGearLabBestBank.Selection selection, String phase, List<String> blockers) {
        if (!selection.ok() || selection.combatClass() != CombatClass.RANGED) return;
        for (int slot : new int[]{3, 4}) {
            var pick = selection.at(slot);
            if (pick != null && pick.quantity() < MIN_ATTACKS
                && WeaponRules.consumedPerAttack(TptOptimizerBridge.catalogEntryFor(pick.catalogueId()))) {
                blockers.add(phase + pick.name() + ": " + pick.quantity() + " packed / " + MIN_ATTACKS + " minimum ammunition");
            }
        }
    }

    static void reserveSpellRunes(List<Item> inventory, Map<Integer,Integer> costs) {
        costs.forEach((id, perCast) -> {
            int index = -1;
            for (int slot = 0; slot < inventory.size(); slot++) {
                Item item = inventory.get(slot);
                if (item != null && item.id() == id) {
                    index = slot;
                    break;
                }
            }
            if (index < 0) index = inventory.indexOf(null);
            if (index < 0) {
                for (int slot = inventory.size() - 1; slot >= 0; slot--) {
                    Item item = inventory.get(slot);
                    if (SupplyCatalog.consumable(item.id()).map(f -> f.role() == SupplyCatalog.Role.FOOD && !f.potion()).orElse(false)) {
                        index = slot;
                        break;
                    }
                }
            }
            if (index < 0) return;
            Item previous = inventory.get(index);
            int desired = perCast * MIN_ATTACKS;
            if (previous != null && previous.id() == id) desired = Math.max(desired, previous.amount());
            inventory.set(index, new Item(id, id == ICE_SACK ? "Blighted ancient ice sack" : RexSpellCosts.name(id), desired));
        });
    }

    static void reviewSpell(String spell, Map<Integer,Integer> costs, List<BestBankPlanner.SupplyCell> inventory,
                            List<String> blockers, List<String> checks) {
        if (spell == null) return;
        if (costs == null) {
            checks.add("Spell: " + spell + " rune costs are unverified; cannot confirm " + MIN_ATTACKS + " casts");
            return;
        }
        Map<Integer,Integer> packed = new HashMap<>();
        for (var cell : inventory) {
            if (LoadoutInventory.packed(cell) && costs.containsKey(cell.shown().id()))
                packed.merge(cell.shown().id(), cell.shown().amount(), Integer::sum);
        }
        int casts = completeCasts(costs, packed);
        if (casts < MIN_ATTACKS)
            blockers.add(spell + ": " + casts + " casts covered by packed runes / " + MIN_ATTACKS + " minimum");
    }
    static boolean coversSpell(String target, String spell, String weapon, String shield, Map<Integer,Integer> stock) {
        if (iceSacks(target, spell, stock)) return true;
        var costs = RexSpellCosts.required(spell, weapon, shield);
        return costs != null && completeCasts(costs, stock) >= MIN_ATTACKS;
    }

    private static int completeCasts(Map<Integer,Integer> costs, Map<Integer,Integer> stock) {
        return costs.entrySet().stream().mapToInt(cost -> stock.getOrDefault(cost.getKey(), 0) / cost.getValue())
            .min().orElse(MIN_ATTACKS);
    }
}
