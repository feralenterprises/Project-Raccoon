package gg.feral.burrow.core;

import gg.feral.burrow.core.BestBankPlanner.GearCell;
import gg.feral.burrow.core.BestBankPlanner.GearStatus;
import gg.feral.burrow.core.BestBankPlanner.SupplyCell;
import gg.feral.burrow.core.BestBankPlanner.SupplyStatus;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import gg.feral.burrow.trip.AccessRules;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** P09: synthetic access-stage fixtures; no player's account or live RuneLite claim. */
final class KreeGrappleAmmoSlotP09JUnitTest {
    private static final int WHIP=4151, CROSSBOW=9185, GRAPPLE=AccessRules.MITH_GRAPPLE;
    @Test void hybridTravelDoesNotDemandAnExtraStackOfMithrilBolts() {
        for(String boss:List.of("Kree'arra","Commander Zilyana")) {
            var roster=HybridRosters.find(boss,"Hybrid · ranged + blood healing");
            assertNotNull(roster);
            assertFalse(roster.supplies().stream().anyMatch(i->i.id()==9142));
            assertEquals("Kree'arra".equals(boss),roster.supplies().stream().anyMatch(i->i.id()==GRAPPLE));
            assertEquals(9243,roster.stages().get(0).gear().get(3).id());
        }
    }

    private static Item item(int id,String name) {return new Item(id,name,1);}
    private static List<GearCell> gear(int weapon) {
        List<GearCell> g=new ArrayList<>();
        for(int i=0;i<11;i++)g.add(new GearCell(null,null,GearStatus.EMPTY,""));
        g.set(4,new GearCell(item(weapon,"Combat weapon"),item(weapon,"Combat weapon"),
            GearStatus.OWNED,"observed"));
        return g;
    }
    private static List<SupplyCell> inventory() {
        List<SupplyCell> inv=new ArrayList<>();
        for(int i=0;i<28;i++)inv.add(new SupplyCell(null,null,SupplyStatus.EMPTY,""));
        return inv;
    }
    private static SupplyCell stocked(int id,String name) {
        Item item=item(id,name);
        return new SupplyCell(item,item,SupplyStatus.STOCKED,"observed");
    }
    private static BankEvidence evidence(int weapon,boolean grapple,boolean crossbow) {
        Map<Integer,Integer> stock=new HashMap<>();
        stock.put(weapon,1);
        if(grapple)stock.put(GRAPPLE,1);
        if(crossbow)stock.put(CROSSBOW,1);
        return BankEvidence.fixture(stock);
    }
    private static AccountContext account() {
        return new AccountContext(Map.of("Ranged",99),Map.of());
    }
    private static TripAccess.Result apply(List<GearCell> gear,List<SupplyCell> inv,
                                           Map<Integer,Integer> left,BankEvidence e) {
        return TripAccess.apply("Kree'arra",gear,inv,left,e,account(),
            Map.of(GRAPPLE,"Mith grapple",CROSSBOW,"Rune crossbow",WHIP,"Abyssal whip"));
    }
    private static long carried(List<SupplyCell> inv,int itemId) {
        return inv.stream().filter(TripAccess::physical).filter(c->c.shown().id()==itemId).count();
    }
    @Test void meleeSetupUsesEmptyAmmoAndSavesOneInventorySlot() {
        var g=gear(WHIP);var inv=inventory();var remaining=new HashMap<>(Map.of(GRAPPLE,1,CROSSBOW,1));
        assertTrue(TripAccess.canKeepGrappleWorn(g.get(3),WHIP));
        var result=apply(g,inv,remaining,evidence(WHIP,true,true));
        assertTrue(result.blockers().isEmpty(),result.blockers().toString());
        assertEquals(GRAPPLE,g.get(3).shown().id());
        assertEquals(GearStatus.OWNED_SUBSTITUTE,g.get(3).status());
        assertEquals(0,carried(inv,GRAPPLE),"Grapple is worn; never count a duplicate inventory cell");
        assertEquals(1,carried(inv,CROSSBOW),"Crossbow is still carried for the entry crossing");
        assertEquals(0,remaining.get(GRAPPLE));
        assertEquals(0,remaining.get(CROSSBOW));
        assertEquals(3,result.stages().size());
        assertEquals(GRAPPLE,result.stages().get(0).worn().get(3));
        assertEquals(GRAPPLE,result.stages().get(1).worn().get(3));
        assertEquals(GRAPPLE,result.stages().get(2).worn().get(3));
        assertEquals(1,result.stages().get(2).carriedCells());
        assertTrue(result.stages().get(2).instruction().contains("keep Mith grapple worn"));
        assertTrue(result.notes().stream().anyMatch(n->n.contains("remains in the ammo slot")));
        assertTrue(result.peakCells()<=28);
    }
    @Test void alreadyCarriedGrappleMovesToAmmoWithoutAdditionalWithdrawal() {
        var g=gear(WHIP);var inv=inventory();
        inv.set(7,stocked(GRAPPLE,"Mith grapple"));
        var left=new HashMap<>(Map.of(GRAPPLE,0,CROSSBOW,1));
        var result=apply(g,inv,left,evidence(WHIP,true,true));
        assertTrue(result.blockers().isEmpty(),result.blockers().toString());
        assertEquals(GRAPPLE,g.get(3).shown().id());
        assertEquals(0,carried(inv,GRAPPLE));
        assertEquals(SupplyStatus.EMPTY,inv.get(7).status());
        assertEquals(0,left.get(GRAPPLE));
        assertTrue(result.trace().stream().anyMatch(t->t.need().equals("ACCESS grapple")
            && t.withdraw()==0 && t.cells()==0));
    }
    @Test void rangedCrossbowSetupStillCarriesGrappleRatherThanReplaceAmmo() {
        var g=gear(CROSSBOW);var inv=inventory();var left=new HashMap<>(Map.of(GRAPPLE,1));
        assertFalse(TripAccess.canKeepGrappleWorn(g.get(3),CROSSBOW));
        var result=apply(g,inv,left,evidence(CROSSBOW,true,true));
        assertTrue(result.blockers().isEmpty(),result.blockers().toString());
        assertNull(g.get(3).shown());
        assertEquals(1,carried(inv,GRAPPLE));
        assertFalse(result.stages().get(2).worn().containsKey(3));
    }
    @Test void observedBlessingOrAmmoNeverGetsDisplaced() {
        var g=gear(WHIP);var inv=inventory();var left=new HashMap<>(Map.of(GRAPPLE,1,CROSSBOW,1));
        var blessing=item(22947,"Rada's blessing 4");
        g.set(3,new GearCell(blessing,blessing,GearStatus.OWNED,"worn"));
        assertFalse(TripAccess.canKeepGrappleWorn(g.get(3),WHIP));
        var result=apply(g,inv,left,evidence(WHIP,true,true));
        assertTrue(result.blockers().isEmpty(),result.blockers().toString());
        assertEquals(22947,g.get(3).shown().id());
        assertEquals(1,carried(inv,GRAPPLE));
        assertEquals(22947,result.stages().get(2).worn().get(3));
    }
    @Test void nonEmptyWikiAmmoReferenceDoesNotGetOverwritten() {
        var g=gear(WHIP);var inv=inventory();var left=new HashMap<>(Map.of(GRAPPLE,1,CROSSBOW,1));
        g.set(3,new GearCell(item(22947,"Rada's blessing 4"),null,
            GearStatus.OPTIONAL_MISSING,"Wiki-only reference"));
        assertFalse(TripAccess.canKeepGrappleWorn(g.get(3),WHIP));
        apply(g,inv,left,evidence(WHIP,true,true));
        assertNull(g.get(3).shown());
        assertEquals(22947,g.get(3).planned().id());
        assertEquals(1,carried(inv,GRAPPLE));
    }
    @Test void unknownWeaponAndMissingGrappleRemainConservative() {
        var unknown=gear(999999);var inv=inventory();
        assertFalse(TripAccess.canKeepGrappleWorn(unknown.get(3),999999));
        var packed=apply(unknown,inv,new HashMap<>(Map.of(GRAPPLE,1,CROSSBOW,1)),
            evidence(999999,true,true));
        assertEquals(1,carried(inv,GRAPPLE));
        assertNull(unknown.get(3).shown());
        assertTrue(packed.blockers().isEmpty(),packed.blockers().toString());

        var known=gear(WHIP);var empty=inventory();
        var missing=apply(known,empty,new HashMap<>(Map.of(CROSSBOW,1)),
            evidence(WHIP,false,true));
        assertNull(known.get(3).shown());
        assertTrue(missing.blockers().stream().anyMatch(x->x.contains("Mith grapple not owned")));
        assertEquals(0,carried(empty,GRAPPLE));
    }
    @Test void unrelatedEncounterIsUntouched() {
        var g=gear(WHIP);var inv=inventory();var left=new HashMap<>(Map.of(GRAPPLE,1,CROSSBOW,1));
        var result=TripAccess.apply("Giant Mole",g,inv,left,evidence(WHIP,true,true),
            account(),Map.of());
        assertFalse(result.applies());
        assertNull(g.get(3).shown());
        assertEquals(1,left.get(GRAPPLE));
        assertEquals(0,carried(inv,GRAPPLE));
    }
}
