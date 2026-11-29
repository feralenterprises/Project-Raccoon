package gg.feral.burrow.core;

import gg.feral.burrow.core.BestBankPlanner.GearCell;
import gg.feral.burrow.core.BestBankPlanner.GearStatus;
import gg.feral.burrow.core.BestBankPlanner.SupplyCell;
import gg.feral.burrow.core.BestBankPlanner.SupplyStatus;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** AFK-P07: Barrows Ghommal hilt advice requires physical ownership; never a fight gate. */
final class BarrowsHiltPackingP07JUnitTest {
    private static List<GearCell> gear() {
        List<GearCell> out=new ArrayList<>();
        for(int i=0;i<11;i++)out.add(new GearCell(null,null,GearStatus.EMPTY,""));
        return out;
    }
    private static List<SupplyCell> inventory() {
        List<SupplyCell> out=new ArrayList<>();
        for(int i=0;i<28;i++)out.add(new SupplyCell(null,null,SupplyStatus.EMPTY,""));
        return out;
    }
    private static List<String> review(String boss,List<GearCell> gear,
            List<SupplyCell> inventory,Map<Integer,Integer> stock) {
        var notes=new ArrayList<String>();
        BarrowsHiltPacking.review(boss,gear,inventory,stock,notes);
        return notes;
    }
    private static long physical(List<SupplyCell> inventory,int id) {
        return inventory.stream().filter(TripAccess::physical)
            .filter(c->c.shown().id()==id).count();
    }

    @Test void hiltThreeInFreshBankIsActuallyPacked() {
        var stock=new HashMap<>(Map.of(BarrowsHiltPacking.HILT_3,1));
        var inv=inventory();
        var notes=review("Barrows",gear(),inv,stock);
        assertEquals(1,physical(inv,BarrowsHiltPacking.HILT_3));
        assertEquals(0,stock.get(BarrowsHiltPacking.HILT_3));
        assertTrue(notes.stream().anyMatch(s->s.contains("EQUIP before the drain")));
        assertEquals(28,inv.size());
    }
    @Test void hiltOneDoesNotStopPrayerDrainAndNeverGetsPacked() {
        var inv=inventory();
        var stock=new HashMap<>(Map.of(25926,1));
        var notes=review("Barrows",gear(),inv,stock);
        assertEquals(0,physical(inv,25926));
        assertEquals(1,stock.get(25926));
        assertTrue(notes.stream().anyMatch(s->s.contains("NOT required")));
        assertFalse(BarrowsHiltPacking.supportsDrainProtection(25926));
    }
    @Test void absentHiltIsOnlyAnOptionalNoteNotAnUnownedPlaceholder() {
        var inv=inventory();
        var notes=review("Barrows",gear(),inv,new HashMap<>());
        assertTrue(notes.stream().anyMatch(s->s.contains("none was observed")));
        assertTrue(inv.stream().allMatch(c->c.status()==SupplyStatus.EMPTY));
    }
    @Test void alreadyWornHiltRequiresNoExtraInventoryCellOrWithdrawal() {
        var worn=gear();var hilt=new Item(25930,"Ghommal's hilt 3",1);
        worn.set(6,new GearCell(hilt,hilt,GearStatus.OWNED,"worn"));
        var inv=inventory();var stock=new HashMap<>(Map.of(25930,0));
        var notes=review("Barrows",worn,inv,stock);
        assertEquals(0,physical(inv,25930));
        assertEquals(0,stock.get(25930));
        assertTrue(notes.stream().anyMatch(s->s.contains("worn Ghommal")));
    }
    @Test void carriedHiltMustNotBePackedOrDebitedTwice() {
        var inv=inventory();Item hilt=new Item(25928,"Ghommal's hilt 2",1);
        inv.set(2,new SupplyCell(hilt,hilt,SupplyStatus.STOCKED,"observed"));
        var stock=new HashMap<>(Map.of(25928,0));
        var notes=review("Barrows",gear(),inv,stock);
        assertEquals(1,physical(inv,25928));
        assertEquals(0,stock.get(25928));
        assertTrue(notes.stream().anyMatch(s->s.contains("Carrying it alone is not sufficient")));
    }
    @Test void wikiPlaceholderIsNotPhysicalStock() {
        var inv=inventory();Item hilt=new Item(25930,"Ghommal's hilt 3",1);
        inv.set(1,new SupplyCell(hilt,hilt,SupplyStatus.NOT_OBSERVED,"reference only"));
        var notes=review("Barrows",gear(),inv,new HashMap<>());
        assertEquals(0,physical(inv,25930));
        assertTrue(notes.stream().anyMatch(s->s.contains("none was observed")));
    }
    @Test void filledInventoryReplacesOneRealFoodAndRefundsItToStock() {
        var inv=inventory();Item food=new Item(385,"Shark",1);
        for(int i=0;i<28;i++)inv.set(i,new SupplyCell(food,food,SupplyStatus.STOCKED,"food"));
        var stock=new HashMap<>(Map.of(25930,1,385,0));
        var notes=review("Barrows",gear(),inv,stock);
        assertEquals(1,physical(inv,25930));
        assertEquals(27,physical(inv,385));
        assertEquals(1,stock.get(385));
        assertEquals(0,stock.get(25930));
        assertTrue(notes.stream().anyMatch(s->s.contains("Recheck trip food")));
    }
    @Test void fullNonFoodInventoryDoesNotBlockOrInventSpace() {
        var inv=inventory();Item switchItem=new Item(4151,"Abyssal whip",1);
        for(int i=0;i<28;i++)inv.set(i,new SupplyCell(switchItem,switchItem,SupplyStatus.SWITCH_OWNED,"synthetic"));
        var stock=new HashMap<>(Map.of(25930,1));
        var notes=review("Barrows",gear(),inv,stock);
        assertEquals(0,physical(inv,25930));
        assertEquals(1,stock.get(25930));
        assertTrue(notes.stream().anyMatch(s->s.contains("no spare inventory cell")));
    }
    @Test void picksHigherValidObservedVersionIncludingCombinedDefenders() {
        var inv=inventory();
        var stock=new HashMap<>(Map.of(25930,1,25934,1,27550,1));
        review("Barrows",gear(),inv,stock);
        assertEquals(1,physical(inv,27550));
        assertEquals(1,stock.get(25930));
        assertEquals(1,stock.get(25934));
        assertEquals(0,stock.get(27550));
        assertTrue(BarrowsHiltPacking.supportsDrainProtection(27552));
    }
    @Test void otherBossCannotInheritBarrowsAdviceOrStockUse() {
        var inv=inventory();var stock=new HashMap<>(Map.of(25930,1));
        assertTrue(review("Kree'arra",gear(),inv,stock).isEmpty());
        assertEquals(1,stock.get(25930));
        assertEquals(0,physical(inv,25930));
    }
}
