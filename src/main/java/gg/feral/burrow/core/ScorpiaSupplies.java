package gg.feral.burrow.core;

import gg.feral.burrow.core.BestBankPlanner.GearCell;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import gg.feral.burrow.inventory.SupplyCatalog;
import gg.feral.burrow.gearlab.TptOptimizerBridge;
import gg.feral.burrow.gearlab.data.GearItem;
import gg.feral.burrow.gearlab.data.Slot;
import gg.feral.burrow.core.BestBankPlanner.SupplyCell;
import gg.feral.burrow.core.BestBankPlanner.SupplyStatus;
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
            // Release both guide slots before allocating freezes, protection and route supplies.
            if (ESCAPE_ARMOUR.containsKey(ref.id())) inventory.set(i,null);
        }
        checks.add("Scorpia · Verify freezes for Scorpia and her guardians, missile prayer and your escape route. The lockpick is optional.");
    }

    private static final Map<Integer,String> ESCAPE_ARMOUR = Map.of(2503,"Black d'hide body",2497,"Black d'hide chaps");
    // One slot per piece. This is a conservative equipment filter, not a survival or freeze probability.
    private static final int MIN_MAGIC_GAIN = 8;

    private static int escapeGain(GearItem candidate, GearItem worn) {
        if (candidate==null || worn==null || candidate.getSlot()!=worn.getSlot()) return 0;
        int gain = candidate.getMagicDef()-worn.getMagicDef();
        if (gain<MIN_MAGIC_GAIN || candidate.getPrayerBonus()<worn.getPrayerBonus()) return 0;
        // Do not accept a net physical downgrade, or hide a severe loss in one style behind another.
        int physical = 0;
        for (int delta : new int[]{candidate.getStabDef()-worn.getStabDef(), candidate.getSlashDef()-worn.getSlashDef(),
                candidate.getCrushDef()-worn.getCrushDef(), candidate.getRangedDef()-worn.getRangedDef()}) {
            if (delta < -2*gain) return 0;
            physical += delta;
        }
        return physical>=0 ? gain : 0;
    }

    /** Only spend remaining space on verified, replaceable upgrades. Never use a protected slot for them. */
    static List<SupplyCell> switches(List<GearCell> gear, BankEvidence evidence, AccountContext ctx,
                                     Map<Integer,Integer> remaining, int space) {
        WildernessDeathRisk risk = WildernessBestInBankPolicy.escapeRisk();
        if (risk==null || space<=0 || !ctx.membersEquipmentAllowedFor("Scorpia")) return List.of();
        Map<Integer,Integer> gains = new TreeMap<>();
        for (int id : ESCAPE_ARMOUR.keySet()) {
            if (remaining.getOrDefault(id,0)<=0 || !BestBankPlanner.verifiedOptionalStock(evidence,id,1)
                    || risk.restricted(id,ESCAPE_ARMOUR,evidence.combined().getOrDefault(id,0))
                    || BestBankPlanner.requirement(id,id,ctx).status()!=null) continue;
            GearItem candidate = TptOptimizerBridge.catalogEntryFor(id);
            if (candidate==null || ctx.level("Ranged",candidate.getRangedReq())!=AccountContext.Check.MET
                    || (candidate.getDefenceReq()>0 && ctx.level("Defence",candidate.getDefenceReq())!=AccountContext.Check.MET)) continue;
            int slot = candidate.getSlot()==Slot.BODY ? 5 : 7;
            GearCell cell = gear.get(slot);
            if (cell.shown()==null) continue;
            switch (cell.status()) {
                case OWNED: case OWNED_VARIANT: case OWNED_SUBSTITUTE: case LOW_STOCK: break;
                default: continue; // A placeholder or an unusable item is not a verified baseline.
            }
            int gain = escapeGain(candidate,TptOptimizerBridge.catalogEntryFor(cell.shown().id()));
            if (gain>0) gains.put(id,gain);
        }
        List<SupplyCell> result = new ArrayList<>();
        gains.entrySet().stream().sorted(Map.Entry.<Integer,Integer>comparingByValue().reversed()).limit(space).forEach(entry -> {
            Item item = new Item(entry.getKey(),ESCAPE_ARMOUR.get(entry.getKey()),1);
            result.add(new SupplyCell(item,item,SupplyStatus.SWITCH_OWNED,
                "Optional escape switch · +"+entry.getValue()+" Magic defence for one inventory slot"));
        });
        return result;
    }

    static Optional<SupplyCatalog.Item> food(Map<Integer,Integer> remaining) {
        for (var f : List.of(SupplyCatalog.BLIGHTED_MANTA,SupplyCatalog.BLIGHTED_KARAMBWAN,SupplyCatalog.BLIGHTED_ANGLERFISH))
            if (remaining.getOrDefault(f.primary().id(),0)>0) return Optional.of(f.primary());
        return Optional.empty();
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
