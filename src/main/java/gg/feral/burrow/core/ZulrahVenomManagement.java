package gg.feral.burrow.core;

import java.util.*;
import gg.feral.burrow.core.BestBankPlanner.*;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import gg.feral.burrow.inventory.*;
import gg.feral.burrow.gearlab.TptOptimizerBridge;
import gg.feral.burrow.gearlab.calc.WeaponRules;

/** Alternatives to immunity are active management, never equivalent potion substitutions.
 * Sources: OSRS Wiki Antipoison, Zulrah, Cure Me; reviewed 2026-11-08. */
final class ZulrahVenomManagement {
    private ZulrahVenomManagement() {}
    static final int CURE_BUDGET=4; // explicit preparation suggestion; not predicted exposure or trip length
    static void prepare(Plan plan,AccountContext ctx,BankEvidence evidence,List<SupplyCell> cells,Map<Integer,Integer> remaining,
                        List<String> blockers,List<String> checks,List<String> shortages) {
        var immune=SupplySubstitutes.bestOwned(SupplyCatalog.ANTI_VENOM.primary().id(),remaining);
        if(immune.isPresent()) {
            var it=immune.get().item();
            pack(cells,remaining,new Item(it.id(),it.name(),1),"Venom strategy: anti-venom; verify duration and doses for the trip",blockers);
            return;
        }
        if(packSacs(cells,remaining,blockers,checks,shortages))return;
        // Ordinary antipoisons need two doses per full cure: venom -> poison -> cured.
        // No immunity to a subsequent venom attack is implied, even by superantipoison.
        int availableDoses=remaining.entrySet().stream().mapToInt(e->SupplyCatalog.family(e.getKey())
            .filter(f->f.role()==SupplyCatalog.Role.ANTIPOISON).map(f->SupplyCatalog.item(e.getKey()).orElseThrow().doses()*e.getValue()).orElse(0)).sum();
        int doses=0;
        while(availableDoses>=2 && doses<CURE_BUDGET*2) {
            var pick=SupplySubstitutes.bestOwned(SupplyCatalog.ANTIPOISON.primary().id(),remaining);
            if(pick.isEmpty())break;
            var it=pick.get().item();
            if(!pack(cells,remaining,new Item(it.id(),it.name(),1),
                "Preferred: anti-venom protection. Selected: " + it.name()
                + ". Two ordinary antipoison doses per full cure. Reapply if re-venomed. Antidote++ has only brief venom protection.",
                blockers, doses == 0 ? SupplyWarning.CAUTION : SupplyWarning.NONE))return;
            doses+=it.doses();
        }
        if(doses>=2) {
            checks.add("Venom management: "+doses+" antipoison doses packed ("+(doses/2)+" paired cures). Two doses fully cure venom; ordinary antipoison/superantipoison give no venom immunity (antidote++ has only brief protection). Reapply after re-venoming, monitor damage and leave if supplies run low. Suggested budget: "+CURE_BUDGET+" paired cures, not a kill guarantee.");
            if(doses<CURE_BUDGET*2)shortages.add("Venom management: below suggested "+(CURE_BUDGET*2)+"-dose budget");
            return;
        }
        // A tea dose reduces venom to poison. A separate ordinary antipoison dose completes the cure.
        // Consider this only after the existing self-contained treatments, and reserve both cells together.
        if (availableDoses == 1 && ctx.quest("One Small Favour") == AccountContext.Check.MET) {
            var antipoison = SupplySubstitutes.bestOwned(SupplyCatalog.ANTIPOISON.primary().id(), remaining);
            var tea = SupplyCatalog.GUTHIX_REST.items().stream()
                .filter(item -> remaining.getOrDefault(item.id(), 0) > 0).findFirst();
            if (antipoison.isPresent() && tea.isPresent()) {
                var trialCells = new ArrayList<>(cells);
                var trialStock = new HashMap<>(remaining);
                var trialBlockers = new ArrayList<String>();
                var cup = tea.get();
                var cure = antipoison.get().item();
                if (pack(trialCells, trialStock, new Item(cup.id(), cup.name(), 1),
                        "Preferred: anti-venom protection. Selected: Guthix rest plus one antipoison dose. Tea downgrades venom to poison, heals 5 HP, and restores 5 run energy. Antipoison completes the cure. Re-venoming is still possible.",
                        trialBlockers, SupplyWarning.CAUTION)
                    && pack(trialCells, trialStock, new Item(cure.id(), cure.name(), 1),
                        "Venom management: use after Guthix rest to cure the remaining poison.", trialBlockers)) {
                    Collections.copy(cells, trialCells);
                    remaining.clear();
                    remaining.putAll(trialStock);
                    checks.add("Venom management: one full cure. Use Guthix rest to downgrade venom, then antipoison to cure the remaining poison. Re-venoming is still possible.");
                    shortages.add("Venom management: only one full cure packed. Below the suggested budget of " + CURE_BUDGET + ".");
                    return;
                }
            }
        }
        boolean powered=plan.hybridStages().isEmpty()
            ? plan.gear().get(4).shown()!=null && WeaponRules.isPoweredStaff(TptOptimizerBridge.catalogItem(plan.gear().get(4).shown().id()))
            : plan.hybridStages().stream().filter(s->s.style()==CombatStyle.MAGIC).allMatch(s->s.gear().get(4)!=null &&
                WeaponRules.isPoweredStaff(TptOptimizerBridge.catalogItem(s.gear().get(4).id())));
        boolean access=ctx.level("Magic",71)==AccountContext.Check.MET && ctx.quest("Lunar Diplomacy")==AccountContext.Check.MET;
        // No observed spellbook field exists yet: offer only a clearly conditional VERIFY plan.
        // Never combine Lunar Cure Me with standard/Ancient combat spells.
        var pouch=ctx.runePouch();
        var allocation=SpellRuneAllocation.allocate(Map.of(563,1,564,2,9075,2),CURE_BUDGET*2,remaining,
            pouch.usable(evidence)?pouch.runes():Map.of());
        boolean stock=allocation.casts()==CURE_BUDGET*2;
        if(powered && access && stock) {
            if(!allocation.pouch().isEmpty() && cells.stream().noneMatch(c->LoadoutInventory.packed(c) && c.shown().id()==pouch.itemId()))
                if(!pack(cells,remaining,new Item(pouch.itemId(),RunePouchEvidence.label(pouch.itemId()),1),"Observed carried pouch: includes Cure Me rune budget",blockers))return;
            for(int id:new TreeSet<>(allocation.loose().keySet())) {
                int count=allocation.loose().get(id);int at=-1;
                for(int i=0;i<cells.size();i++)if(LoadoutInventory.packed(cells.get(i)) && cells.get(i).shown().id()==id){at=i;break;}
                if(at>=0) {
                    var old=cells.get(at);Item it=new Item(id,RexSpellCosts.name(id),old.shown().amount()+count);
                    cells.set(at,new SupplyCell(it,it,SupplyStatus.STOCKED,"Includes Cure Me budget"));remaining.put(id,remaining.get(id)-count);
                } else if(!pack(cells,remaining,new Item(id,RexSpellCosts.name(id),count),"Cure Me: budget for 8 casts / 4 paired cures",blockers))return;
            }
            checks.add("Venom strategy: Cure Me with a powered staff. Select the Lunar spellbook before leaving (not observed); 71 Magic and Lunar Diplomacy verified. Two casts fully cure venom; no immunity. Packed 8 casts: 8 law, 16 cosmic, 16 astral runes (loose or observed carried pouch); suggested 4 cures, not a kill guarantee.");
            return;
        }
        blockers.add("Venom management: no complete owned strategy. Bring at least 2 antipoison/superantipoison doses, anti-venom, or a charged serpentine helm worn in every phase. Cure Me requires 71 Magic, Lunar Diplomacy, Lunar spellbook, a compatible powered-staff setup and its rune budget.");
    }
    static boolean packSacs(List<SupplyCell> cells,Map<Integer,Integer> remaining,List<String> blockers,
                            List<String> checks,List<String> shortages) {
        var sac=SupplyCatalog.ARAXYTE_VENOM_SAC.primary();
        if(cells.stream().anyMatch(c->LoadoutInventory.packed(c) && c.shown().id()==sac.id()))return true;
        int count=Math.min(CURE_BUDGET,remaining.getOrDefault(sac.id(),0));
        if(count==0)return false;
        String detail=SupplyCatalog.ARAXYTE_VENOM_SAC.effect();
        if(pack(cells,remaining,new Item(sac.id(),sac.name(),count),"Venom management: "+detail,blockers)) {
            checks.add("Venom management: "+count+" Araxyte venom sac"+(count==1?"":"s")
                +" in one slot. "+detail+" Reapply after re-venoming. Verify the supply budget before leaving.");
            if(count<CURE_BUDGET)shortages.add("Venom management: "+count+" of "+CURE_BUDGET+" suggested sacs");
        }
        return true;
    }

    private static boolean pack(List<SupplyCell> cells,Map<Integer,Integer> remaining,Item it,String note,List<String> blockers) {
        return pack(cells, remaining, it, note, blockers, SupplyWarning.NONE);
    }

    private static boolean pack(List<SupplyCell> cells,Map<Integer,Integer> remaining,Item it,String note,List<String> blockers,
                                SupplyWarning warning) {
        int at=-1;
        for(int i=0;i<cells.size();i++)if(cells.get(i).status()==SupplyStatus.EMPTY){at=i;break;}
        if(at<0)for(int i=cells.size()-1;i>=0;i--) {
            var c=cells.get(i);var f=c.shown()==null?null:SupplyCatalog.family(c.shown().id()).orElse(null);
            if(LoadoutInventory.packed(c) && f!=null && f.role()==SupplyCatalog.Role.FOOD && !f.potion()) {
                at=i;remaining.merge(c.shown().id(),c.shown().amount(),Integer::sum);break;
            }
        }
        if(at<0){blockers.add("Venom management: no room for "+it.name()+"; reduce optional supplies or switches");return false;}
        cells.set(at,new SupplyCell(it,it,SupplyStatus.STOCKED,note,warning));
        remaining.computeIfPresent(it.id(),(id,n)->n>it.amount()?n-it.amount():null);
        return true;
    }
}
