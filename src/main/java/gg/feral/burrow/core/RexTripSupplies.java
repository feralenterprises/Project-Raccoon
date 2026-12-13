package gg.feral.burrow.core;

import gg.feral.burrow.core.BestBankPlanner.SupplyCell;
import gg.feral.burrow.core.BestBankPlanner.SupplyStatus;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import java.util.List;
import java.util.Map;

/**
 * Conservative additions for an isolated Dagannoth Rex trip, not a general trip optimizer.
 * Route alternatives: OSRS Wiki Dagannoth Kings/Strategies and Waterbirth Island Dungeon,
 * consulted 2026-11-05. Neither route choice nor trip duration is observed by the client.
 */
final class RexTripSupplies {
    private RexTripSupplies() {}
    static final int THROWNAXE=805, PET_ROCK=3695;

    static Item alternative(Item planned, Map<Integer,Integer> available) {
        if(planned==null) return null;
        // These are individual food portions; no stack sizes or healing equivalence are assumed.
        if(planned.id()==385 && planned.amount()==1) {
            for(Item candidate:List.of(new Item(7946,"Monkfish",1),new Item(373,"Swordfish",1),
                    new Item(3144,"Cooked karambwan",1),new Item(379,"Lobster",1)))
                if(available.getOrDefault(candidate.id(),0)>0) return candidate;
        }
        // A super restore restores prayer but is not dose-for-dose equivalent to a prayer potion.
        if(planned.id()==2434 && planned.amount()==1) {
            int[] ids={3024,3026,3028,3030};
            for(int i=0;i<ids.length;i++) if(available.getOrDefault(ids[i],0)>0)
                return new Item(ids[i],"Super restore("+(4-i)+")",1);
        }
        return null;
    }

    static void addRoute(List<SupplyCell> cells, Map<Integer,Integer> remaining, List<String> checks) {
        addRoute(cells,remaining,checks,"Rex");
    }

    static void addRoute(List<SupplyCell> cells, Map<Integer,Integer> remaining, List<String> checks, String route) {
        checks.add(route+" route: verify Waterbirth doors; solo door route uses a pet rock and rune thrownaxe special (40 Ranged), or verify a helper / 85 Agility shortcut");
        addIfOwned(cells,remaining,checks,THROWNAXE,"Rune thrownaxe",true,route);
        addIfOwned(cells,remaining,checks,PET_ROCK,"Pet rock",false,route);
    }

    private static void addIfOwned(List<SupplyCell> cells,Map<Integer,Integer> remaining,List<String> checks,
                                   int id,String name,boolean equippable,String route) {
        // A source cell already accounts for this item, including missing or unspecified states.
        for(SupplyCell cell:cells)
            if(cell.planned()!=null && cell.planned().id()==id) return;
        if(remaining.getOrDefault(id,0)<1) {
            checks.add(route+" route: "+name+" not observed; verify another route or helper");
            return;
        }
        int index=-1;
        for(int i=0;i<cells.size();i++) if(cells.get(i).status()==SupplyStatus.EMPTY) {index=i;break;}
        if(index<0) {
            checks.add(route+" route: "+name+" owned but no inventory slot available; adjust the plan");
            return;
        }
        Item item=new Item(id,name,1);
        cells.set(index,new SupplyCell(item,item,equippable?SupplyStatus.SWITCH_OWNED:SupplyStatus.STOCKED,
            "Owned route suggestion · alternatives exist"));
        remaining.compute(id,(k,v)->v==null || v<=1?null:v-1);
    }
}
