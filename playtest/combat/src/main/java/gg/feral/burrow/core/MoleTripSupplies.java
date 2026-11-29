package gg.feral.burrow.core;

import gg.feral.burrow.core.BestBankPlanner.*;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import java.util.*;

/** Public Mole entry and cave lighting; no combat gear selection or assumed permanent-fire unlock. */
final class MoleTripSupplies {
    private static final int SPADE=952,LIT_BULLSEYE=4550;
    private MoleTripSupplies() {}
    static void reserve(Plan plan,List<SupplyCell> cells,Map<Integer,Integer> remaining,
                        List<String> blockers,List<String> checks) {
        if(!"Giant Mole".equals(plan.boss()))return;
        if(!pack(SPADE,"Spade",cells,remaining))
            blockers.add("Mole entry: Spade not packed. Public entry needs a spade; the paid private entrance is not modeled.");
        // These plans do not observe whether the permanent fire has actually been built.
        // Quest completion alone is not proof of that world interaction.
        if(!pack(LIT_BULLSEYE,"Bullseye lantern (lit)",cells,remaining))
            checks.add("Mole lighting: no lit bullseye lantern packed. Verify an active Fire of Eternal Light or another usable light source before entering; permanent lighting is not observed.");
    }
    private static boolean pack(int id,String name,List<SupplyCell> cells,Map<Integer,Integer> remaining) {
        for(var cell:cells)if(LoadoutInventory.packed(cell) && cell.shown().id()==id)return true;
        if(remaining.getOrDefault(id,0)<=0)return false;
        int at=-1;
        for(int i=0;i<cells.size();i++) {
            var c=cells.get(i);
            if(!LoadoutInventory.packed(c) && c.planned()!=null && c.planned().id()==id){at=i;break;}
        }
        if(at<0)at=TripAccess.place(cells);
        if(at<0)return false;
        var old=cells.get(at);
        if(LoadoutInventory.packed(old))remaining.merge(old.shown().id(),Math.max(1,old.shown().amount()),Integer::sum);
        remaining.computeIfPresent(id,(k,v)->v>1?v-1:null);
        var item=new Item(id,name,1);
        cells.set(at,new SupplyCell(item,item,SupplyStatus.STOCKED,
            "Mole access: observed tool reserved before food; https://oldschool.runescape.wiki/w/Giant_Mole/Strategies"));
        return true;
    }
}
