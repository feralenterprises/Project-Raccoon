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
        costs.forEach((id, perCast) -> reserve(inventory,new Item(id,
            id==ICE_SACK ? "Blighted ancient ice sack" : RexSpellCosts.name(id), perCast*MIN_ATTACKS)));
    }

    static void reserve(List<Item> inventory, Item desired) {
        int empty=-1,food=-1;
        for (int i=0;i<inventory.size();i++) {
            Item item=inventory.get(i);
            if (item==null) {
                if (empty<0) empty=i;
            } else if (item.id()==desired.id()) {
                if (item.amount()<desired.amount()) inventory.set(i,desired);
                return;
            } else if (SupplyCatalog.consumable(item.id()).map(f -> f.role()==SupplyCatalog.Role.FOOD && !f.potion()).orElse(false))
                food=i;
        }
        int slot=empty>=0 ? empty : food;
        if (slot>=0) inventory.set(slot,desired);
    }

    static void reviewSpell(String spell, Map<Integer,Integer> costs, List<BestBankPlanner.SupplyCell> inventory,
                            List<String> blockers, List<String> checks) {
        reviewSpell(spell,costs,inventory,blockers,checks,RunePouchEvidence.UNKNOWN);
    }

    static void reviewSpell(String spell, Map<Integer,Integer> costs, List<BestBankPlanner.SupplyCell> inventory,
                            List<String> blockers, List<String> checks, RunePouchEvidence pouch) {
        if (spell == null) return;
        if (costs == null) {
            checks.add("Spell: " + spell + " rune costs are unverified; cannot confirm " + MIN_ATTACKS + " casts");
            return;
        }
        Map<Integer,Integer> packed = new HashMap<>();
        for (var cell : inventory) {
            if (!LoadoutInventory.packed(cell)) continue;
            if (cell.shown().id()==pouch.itemId()) {
                for (int id:pouch.covered(costs)) packed.put(id,pouch.runes().get(id));
            } else if (costs.containsKey(cell.shown().id()))
                packed.merge(cell.shown().id(), cell.shown().amount(), Integer::sum);
        }
        int casts = completeCasts(costs, packed);
        if (casts < MIN_ATTACKS)
            blockers.add(spell + ": " + casts + " casts covered by packed runes / " + MIN_ATTACKS + " minimum");
    }
    static boolean coversSpell(String target, String spell, String weapon, String shield, Map<Integer,Integer> stock) {
        return coversSpell(target,spell,weapon,shield,stock,RunePouchEvidence.UNKNOWN);
    }

    static boolean coversSpell(String target, String spell, String weapon, String shield, Map<Integer,Integer> stock,
                               RunePouchEvidence pouch) {
        if (iceSacks(target, spell, stock)) return true;
        var costs = RexSpellCosts.required(spell, weapon, shield);
        if (costs==null) return false;
        var funded=pouch.covered(costs);
        return costs.entrySet().stream().allMatch(e -> funded.contains(e.getKey())
            || stock.getOrDefault(e.getKey(),0)>=e.getValue()*MIN_ATTACKS);
    }

    private static int completeCasts(Map<Integer,Integer> costs, Map<Integer,Integer> stock) {
        return costs.entrySet().stream().mapToInt(cost -> stock.getOrDefault(cost.getKey(), 0) / cost.getValue())
            .min().orElse(MIN_ATTACKS);
    }
}
