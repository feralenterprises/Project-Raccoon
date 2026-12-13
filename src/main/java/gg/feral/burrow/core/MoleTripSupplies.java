package gg.feral.burrow.core;

import gg.feral.burrow.core.BestBankPlanner.*;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import java.util.*;

/**
 * Public Mole entry and cave lighting; no combat gear selection or assumed permanent-fire unlock. Any owned light
 * source satisfies the dark lair (Wiki: Giant Mole/Strategies). A worn light covers it without an inventory slot;
 * otherwise the best owned carried light is packed in place of the kit's lit bullseye lantern. With no owned light the
 * planned slot carries an explicit significant warning instead of a silent blank.
 */
final class MoleTripSupplies {
    private static final int SPADE=952,LIT_BULLSEYE=4550;
    /** Carried light sources, best first (RuneLite gameval item ids). */
    private static final int[] CARRIED_LIGHTS={LIT_BULLSEYE,4702,9065,4539,4531,4534,4524,5013,33,32,594};
    private static final Map<Integer,String> LIGHT_NAMES=Map.ofEntries(
        Map.entry(LIT_BULLSEYE,"Bullseye lantern (lit)"),Map.entry(4702,"Sapphire lantern (lit)"),
        Map.entry(9065,"Emerald lantern (lit)"),Map.entry(4539,"Oil lantern (lit)"),Map.entry(4531,"Candle lantern (lit)"),
        Map.entry(4534,"Candle lantern (black, lit)"),Map.entry(4524,"Oil lamp (lit)"),Map.entry(5013,"Mining helmet (lit)"),
        Map.entry(33,"Lit candle"),Map.entry(32,"Lit black candle"),Map.entry(594,"Lit torch"));
    /** Worn items that light the lair: Kandarin headgear 3 and 4, Firemaking cape (t), lit mining helmet. */
    private static final Set<Integer> WORN_LIGHTS=Set.of(13139,13140,9804,9805,5013);
    private static final String WIKI="https://oldschool.runescape.wiki/w/Giant_Mole/Strategies";

    private MoleTripSupplies() {}

    static void reserve(Plan plan,List<SupplyCell> cells,Map<Integer,Integer> remaining,
                        List<String> blockers,List<String> checks) {
        if(!"Giant Mole".equals(plan.boss()))return;
        if(!pack(SPADE,"Spade",cells,remaining,false))
            blockers.add("Mole entry: Spade not packed. Public entry needs a spade; the paid private entrance is not modeled.");
        for(var g:plan.gear())
            if(g.shown()!=null && g.status().physicallyOwned() && WORN_LIGHTS.contains(g.shown().id())) {
                clearPlannedLight(cells);
                return;
            }
        for(var cell:cells)if(LoadoutInventory.packed(cell) && LIGHT_NAMES.containsKey(cell.shown().id())) {
            clearPlannedLight(cells);
            return;
        }
        for(int id:CARRIED_LIGHTS)if(pack(id,LIGHT_NAMES.get(id),cells,remaining,true))return;
        markMissingLight(cells);
        checks.add("Mole lighting: no owned light source observed. The lair is dark; bring a lit lantern, candle or torch, or wear Kandarin headgear 3, before entering.");
    }

    private static boolean isPlannedLight(SupplyCell c) {
        return !LoadoutInventory.packed(c) && c.planned()!=null && LIGHT_NAMES.containsKey(c.planned().id());
    }

    /** A worn or already packed light covers the lair: the kit's unowned lantern slot becomes free for supplies. */
    private static void clearPlannedLight(List<SupplyCell> cells) {
        for(int i=0;i<cells.size();i++)if(isPlannedLight(cells.get(i)))
            cells.set(i,new SupplyCell(null,null,SupplyStatus.EMPTY,""));
    }

    private static void markMissingLight(List<SupplyCell> cells) {
        for(int i=0;i<cells.size();i++) {
            var c=cells.get(i);
            if(isPlannedLight(c)) {
                cells.set(i,new SupplyCell(c.planned(),c.shown(),c.status(),
                    "Essential: the Mole lair is dark and no owned light source was observed. "+WIKI,SupplyWarning.SIGNIFICANT));
                return;
            }
        }
    }

    private static boolean pack(int id,String name,List<SupplyCell> cells,Map<Integer,Integer> remaining,boolean light) {
        for(var cell:cells)if(LoadoutInventory.packed(cell) && cell.shown().id()==id)return true;
        if(remaining.getOrDefault(id,0)<=0)return false;
        int at=-1;
        for(int i=0;i<cells.size();i++) {
            var c=cells.get(i);
            if(!LoadoutInventory.packed(c) && c.planned()!=null && (c.planned().id()==id || light && isPlannedLight(c))){at=i;break;}
        }
        if(at<0)at=TripAccess.place(cells);
        if(at<0)return false;
        var old=cells.get(at);
        if(LoadoutInventory.packed(old))remaining.merge(old.shown().id(),Math.max(1,old.shown().amount()),Integer::sum);
        remaining.computeIfPresent(id,(k,v)->v>1?v-1:null);
        var item=new Item(id,name,1);
        String note=light && id!=LIT_BULLSEYE
            ? "Mole lighting: owned "+name+" substitutes for the kit's lit bullseye lantern. "+WIKI
            : "Mole access: observed tool reserved before food; "+WIKI;
        cells.set(at,new SupplyCell(light?new Item(LIT_BULLSEYE,LIGHT_NAMES.get(LIT_BULLSEYE),1):item,item,
            SupplyStatus.STOCKED,note));
        return true;
    }
}
