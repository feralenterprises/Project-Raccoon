package gg.feral.burrow.core;

import gg.feral.burrow.core.BestBankPlanner.GearCell;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import gg.feral.burrow.inventory.SupplyCatalog;
import java.util.*;

/** Allocate the guide's protection and freeze stacks before optional food or escape gear. */
final class ScorpiaSupplies {
    private ScorpiaSupplies() {}

    static void prepare(List<Item> inventory, List<GearCell> gear, Map<Integer,Integer> stock,
                        AccountContext ctx, List<String> checks) {
        boolean immune = gear.stream().anyMatch(g -> g.status().physicallyOwned() && g.shown()!=null
            && SupplyCatalog.POISON_IMMUNE_WORN.containsKey(g.shown().id()));
        var sac = SupplyCatalog.ARAXYTE_VENOM_SAC.primary();
        for (int i=0; i<inventory.size(); i++) {
            Item ref = inventory.get(i);
            if (ref==null) continue;
            int amount = Math.min(ref.amount(),stock.getOrDefault(ref.id(),0));
            if (ref.id()==sac.id()) {
                // Twelve is a guide quantity, not a minimum. Keep the same physical slot for an alternative.
                var poison = SupplyCatalog.ANTIPOISON.primary();
                if (immune) inventory.set(i,null);
                else if (amount>0 && ctx.membersEquipmentAllowedFor("Scorpia"))
                    inventory.set(i,new Item(sac.id(),sac.name(),amount));
                else inventory.set(i,new Item(poison.id(),poison.name(),1));
            }
            if (ref.id()==BossSupplyBudget.ICE_SACK && amount>0)
                inventory.set(i,new Item(ref.id(),ref.name(),amount));
            // Missing escape tools or an optional heart must not make a fight fail preparation.
            if ((ref.id()==1523 || ref.id()==13111 || ref.id()==27641) && amount<=0) inventory.set(i,null);
            if (ref.id()==2497 || ref.id()==2503) {
                var status=BestBankPlanner.requirement(ref.id(),ref.id(),ctx).status();
                if (status==BestBankPlanner.GearStatus.LEVEL_UNMET || status==BestBankPlanner.GearStatus.QUEST_UNMET
                    || gear.stream().anyMatch(g -> g.status().physicallyOwned() && g.shown()!=null && g.shown().id()==ref.id()))
                    inventory.set(i,null);
            }
        }
        checks.add("Scorpia · Verify freezes for Scorpia and her guardians, missile prayer and your escape route. Lockpick and black d'hide are optional escape gear.");
    }

    /** Apply the existing account risk rule to stacks, not just the value of one unit.
     * Restrict the search copy only. No new item or additional copy is introduced. */
    static BankEvidence limit(BankEvidence input, WildernessDeathRisk risk, Map<Integer,String> names) {
        Map<Integer,Integer> bank=new HashMap<>(input.bank()), bag=new HashMap<>(input.inventory());
        Map<Integer,Integer> worn=new HashMap<>(input.equipment());
        boolean changed=false;
        for (var entry:input.combined().entrySet()) {
            int id=entry.getKey(), owned=entry.getValue();
            if (id!=SupplyCatalog.ARAXYTE_VENOM_SAC.primary().id() && id!=BossSupplyBudget.ICE_SACK
                    && SupplyCatalog.rune(id).isEmpty()) continue;
            int lo=0, hi=owned;
            while (lo<hi) {
                int mid=hi-(hi-lo)/2;
                if (risk.judge(id,mid,names,owned).kind()==WildernessDeathRisk.Reacquire.HARD) hi=mid-1;
                else lo=mid;
            }
            if (lo==owned) continue;
            changed=true;
            for (var container:List.of(bag,worn,bank)) {
                int available=Math.min(lo,container.getOrDefault(id,0));
                if (available==0) container.remove(id);
                else container.put(id,available);
                lo-=available;
            }
        }
        return !changed ? input : new BankEvidence(bank,bag,worn,input.population(),input.observedAtMillis(),
            input.bankStillOpen(),input.stale(),input.carriedAtMillis(),input.carriedObserved());
    }
}
