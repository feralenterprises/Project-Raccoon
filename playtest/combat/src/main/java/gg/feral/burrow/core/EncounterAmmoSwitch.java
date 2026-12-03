package gg.feral.burrow.core;

import gg.feral.burrow.core.BestBankPlanner.SupplyCell;
import gg.feral.burrow.core.BestBankPlanner.SupplyStatus;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import gg.feral.burrow.gearlab.TptOptimizerBridge;
import gg.feral.burrow.gearlab.calc.DpsCalculator;
import gg.feral.burrow.gearlab.calc.Loadout;
import gg.feral.burrow.gearlab.data.GearItem;
import gg.feral.burrow.gearlab.data.Slot;
import gg.feral.burrow.inventory.SupplyCatalog;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Reviewed same-weapon transitions. The donor's bolt model supplies the HP crossover. */
final class EncounterAmmoSwitch {
    private static final Set<Integer> RUBY=Set.of(9242,21944);
    private static final Set<Integer> DIAMOND=Set.of(9243,21946);
    private static final Map<String,Rule> RULES=Map.of("Vorkath",new Rule(RUBY,DIAMOND,150));
    private static final int EQUIPMENT_ACTIONS=1;

    private static final class Rule {
        final Set<Integer> opening, finishing;
        final int secondaryBudget;
        Rule(Set<Integer> opening,Set<Integer> finishing,int secondaryBudget) {
            this.opening=opening;
            this.finishing=finishing;
            this.secondaryBudget=secondaryBudget;
        }
    }

    final GearItem starting;
    private final GearItem secondary;
    private final Rule rule;
    private final int switchHp;

    private EncounterAmmoSwitch(GearItem starting,GearItem secondary,Rule rule,int switchHp) {
        this.starting=starting;
        this.secondary=secondary;
        this.rule=rule;
        this.switchHp=switchHp;
    }

    static EncounterAmmoSwitch select(String boss,int limit,TptOptimizerBridge.Request request,
                                      TptOptimizerBridge.Outcome out,Map<Integer,Integer> trusted) {
        Rule rule=RULES.get(boss);
        if(rule==null || (limit>0 && limit<EQUIPMENT_ACTIONS) || request.ammoCount<=0
            || request.locks.containsKey(Slot.AMMO)
            || (request.reference!=null && request.reference.locks().containsKey(Slot.AMMO)))return null;
        Loadout loadout=out.result.getLoadout();
        GearItem weapon=loadout.getWeapon();
        GearItem current=loadout.get(Slot.AMMO);
        if(weapon==null || current==null || !"crossbow".equals(weapon.getSubcategory())
            || !TptOptimizerBridge.firesAmmoSlot(weapon.getId()))return null;
        GearItem first=best(rule.opening,weapon,trusted,request.ammoCount,out.excludedItems());
        GearItem second=best(rule.finishing,weapon,trusted,1,out.excludedItems());
        if(first==null || second==null)return null;

        var context=out.combatContext();
        int full=context.getTargetHitpoints();
        Loadout opening=loadout.copy();
        opening.set(Slot.AMMO,first);
        Loadout finishing=loadout.copy();
        finishing.set(Slot.AMMO,second);
        double firstDps=DpsCalculator.atRemainingHp(opening,context,full).getPrimaryDps();
        if(!(firstDps>DpsCalculator.atRemainingHp(finishing,context,full).getPrimaryDps())
            || firstDps+1e-9<DpsCalculator.atRemainingHp(loadout,context,full).getPrimaryDps())return null;
        // These reviewed encounters have fixed target defence. Only ruby's proc damage varies with HP.
        int low=1, high=full;
        if(DpsCalculator.atRemainingHp(finishing,context,low).getPrimaryDps()
            <=DpsCalculator.atRemainingHp(opening,context,low).getPrimaryDps())return null;
        while(high-low>1) {
            int hp=low+(high-low)/2;
            if(DpsCalculator.atRemainingHp(finishing,context,hp).getPrimaryDps()
                >DpsCalculator.atRemainingHp(opening,context,hp).getPrimaryDps())low=hp;
            else high=hp;
        }
        return new EncounterAmmoSwitch(first,second,rule,low);
    }

    private static GearItem best(Set<Integer> ids,GearItem weapon,Map<Integer,Integer> trusted,int min,Set<Integer> excluded) {
        return ids.stream().filter(id->trusted.getOrDefault(id,0)>=min && !excluded.contains(id))
            .map(TptOptimizerBridge::catalogItem).filter(item->item!=null
                && (weapon.getAmmunition().contains(item.getId()) || weapon.getAmmunition().contains(item.getCombatId())))
            .max(Comparator.comparingInt(GearItem::getRangedStr).thenComparingInt(GearItem::getId)).orElse(null);
    }

    void clearReference(List<Item> inventory) {
        for(int i=0;i<inventory.size();i++) {
            Item item=inventory.get(i);
            if(item!=null && (rule.opening.contains(item.id()) || rule.finishing.contains(item.id())))inventory.set(i,null);
        }
    }

    void pack(List<SupplyCell> inventory,Map<Integer,Integer> remaining,List<String> checks) {
        int stock=remaining.getOrDefault(secondary.getId(),0);
        if(stock<=0)return;
        int index=-1;
        for(int i=0;i<inventory.size();i++)if(inventory.get(i).status()==SupplyStatus.EMPTY){index=i;break;}
        if(index<0)index=LoadoutInventory.unfilledOptional(inventory);
        if(index<0)for(int i=inventory.size()-1;i>=0;i--) {
            SupplyCell cell=inventory.get(i);
            if(!LoadoutInventory.packed(cell) || cell.shown().amount()!=1)continue;
            Item shown=cell.shown();
            if(SupplyCatalog.family(shown.id()).map(f->f.role()==SupplyCatalog.Role.FOOD && !f.potion()).orElse(false)) {
                remaining.merge(shown.id(),1,Integer::sum);
                index=i;
                break;
            }
        }
        if(index<0) {
            checks.add("Ammo switch omitted: no inventory slot for the "+secondary.getName()+" stack.");
            return;
        }
        int count=Math.min(stock,rule.secondaryBudget);
        if(count==stock)remaining.remove(secondary.getId());
        else remaining.put(secondary.getId(),stock-count);
        Item bolts=new Item(secondary.getId(),secondary.getName(),count);
        String condition="Ammunition: start with "+starting.getName()+". Switch to "+secondary.getName()+" at "+switchHp
            +" HP or lower, where expected regular-attack DPS is higher. The estimate uses this setup's accuracy "
            +"and bolt procs. Ruby proc damage falls with target HP, while diamond procs bypass the accuracy roll.";
        if(count<rule.secondaryBudget)condition+=" Only "+count+" of "+rule.secondaryBudget+" suggested finishing bolts are available.";
        inventory.set(index,new SupplyCell(bolts,bolts,SupplyStatus.SWITCH_OWNED,condition));
        checks.add(condition);
    }
}
