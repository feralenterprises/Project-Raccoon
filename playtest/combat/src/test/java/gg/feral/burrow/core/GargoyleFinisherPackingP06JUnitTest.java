package gg.feral.burrow.core;

import gg.feral.burrow.core.BestBankPlanner.GearCell;
import gg.feral.burrow.core.BestBankPlanner.GearStatus;
import gg.feral.burrow.core.BestBankPlanner.SupplyCell;
import gg.feral.burrow.core.BestBankPlanner.SupplyStatus;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** AFK-P06: evidence-based finishing tools; all fixtures are synthetic and no live account is used. */
final class GargoyleFinisherPackingP06JUnitTest {
    private static List<GearCell> gear() {
        List<GearCell> out = new ArrayList<>();
        for(int i=0;i<11;i++)out.add(new GearCell(null,null,GearStatus.EMPTY,""));
        return out;
    }
    private static List<SupplyCell> inventory() {
        List<SupplyCell> out=new ArrayList<>();
        for(int i=0;i<28;i++)out.add(new SupplyCell(null,null,SupplyStatus.EMPTY,""));
        return out;
    }
    private static final class Report {
	private final List<String> blockers;
	private final List<String> checks;
	private final List<String> notes;
	public Report(List<String> blockers, List<String> checks, List<String> notes) {
		this.blockers = blockers;
		this.checks = checks;
		this.notes = notes;
	}
	public List<String> blockers() { return blockers; }
	public List<String> checks() { return checks; }
	public List<String> notes() { return notes; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Report)) return false;
		Report o = (Report) other;
		return java.util.Objects.equals(blockers, o.blockers) && java.util.Objects.equals(checks, o.checks) && java.util.Objects.equals(notes, o.notes);
	}
	@Override public int hashCode() { return java.util.Objects.hash(blockers, checks, notes); }
	@Override public String toString() { return "Report[" + "blockers=" + blockers + ", " + "checks=" + checks + ", " + "notes=" + notes + "]"; }
}
    private static Report review(String boss,List<GearCell> gear,List<SupplyCell> inv,Map<Integer,Integer> stock) {
        List<String> b=new ArrayList<>(),c=new ArrayList<>(),n=new ArrayList<>();
        GargoyleFinisherPacking.review(boss,gear,inv,stock,b,c,n);
        return new Report(b,c,n);
    }
    private static long packed(List<SupplyCell> inv,int id) {
        return inv.stream().filter(TripAccess::physical).filter(c->c.shown().id()==id).count();
    }
    @Test void ownedRockHammerIsPackedWithoutRequiringGraniteDrop() {
        List<SupplyCell> inv=inventory();
        Map<Integer,Integer> stock=new HashMap<>(Map.of(4162,1));
        Report result=review("Grotesque Guardians",gear(),inv,stock);
        assertTrue(result.blockers().isEmpty());
        assertEquals(1,packed(inv,4162));
        assertEquals(0,stock.get(4162));
        assertEquals(0,packed(inv,21742));
        assertTrue(result.notes().stream().anyMatch(s->s.contains("NOT an access requirement")));
    }
    @Test void prePackedRockHammerDoesNotDuplicateOrConsumeTwice() {
        List<SupplyCell> inv=inventory();
        inv.set(5,new SupplyCell(new Item(4162,"Rock hammer",1),new Item(4162,"Rock hammer",1),
            SupplyStatus.STOCKED,"Already carried"));
        Map<Integer,Integer> remaining=new HashMap<>(Map.of(4162,0));
        Report result=review("Grotesque Guardians",gear(),inv,remaining);
        assertTrue(result.blockers().isEmpty());
        assertEquals(1,packed(inv,4162));
        assertEquals(0,remaining.get(4162));
    }
    @Test void wornGraniteHammerCanFinishButWikiPlaceholderCannot() {
        var worn=gear();
        worn.set(4,new GearCell(new Item(21742,"Granite hammer",1),
            new Item(21742,"Granite hammer",1),GearStatus.OWNED,"Worn"));
        Report valid=review("Grotesque Guardians",worn,inventory(),new HashMap<>());
        assertTrue(valid.blockers().isEmpty());

        var wikiOnly=gear();
        wikiOnly.set(4,new GearCell(new Item(21742,"Granite hammer",1),
            new Item(21742,"Granite hammer",1),GearStatus.OPTIONAL_MISSING,"Wiki reference, unowned"));
        Report invalid=review("Grotesque Guardians",wikiOnly,inventory(),new HashMap<>());
        assertEquals(1,invalid.blockers().size());
        assertTrue(invalid.blockers().get(0).contains("rock hammer or equivalent"));
    }
    @Test void thrownhammerAlternativeIsRecognisedButQuantityRemainsCheck() {
        var inv=inventory();
        Map<Integer,Integer> stock=new HashMap<>(Map.of(21754,3));
        Report result=review("Grotesque Guardians",gear(),inv,stock);
        assertTrue(result.blockers().isEmpty());
        assertEquals(1,packed(inv,21754));
        assertEquals(2,stock.get(21754));
        assertTrue(result.checks().stream().anyMatch(s->s.contains("consumed")));
    }
    @Test void fullInventoryReplacesOneObservedFoodWithoutDoubleCounting() {
        var inv=inventory();
        Item food=new Item(385,"Shark",1);
        for(int i=0;i<28;i++)inv.set(i,new SupplyCell(food,food,SupplyStatus.STOCKED,"Food"));
        Map<Integer,Integer> remaining=new HashMap<>(Map.of(4162,1,385,0));
        Report result=review("Grotesque Guardians",gear(),inv,remaining);
        assertTrue(result.blockers().isEmpty());
        assertEquals(1,packed(inv,4162));
        assertEquals(27,packed(inv,385));
        assertEquals(1,remaining.get(385));
        assertEquals(0,remaining.get(4162));
        assertTrue(result.notes().stream().anyMatch(s->s.contains("replaced one planned")));
    }
    @Test void noOwnedFinisherIsARealBlockerWithSlayerMasterRoute() {
        Report result=review("Grotesque Guardians",gear(),inventory(),new HashMap<>());
        assertEquals(1,result.blockers().size());
        assertTrue(result.blockers().get(0).contains("Slayer Master for 500 coins"));
        assertFalse(result.blockers().get(0).contains("Granite hammer required"));
        assertTrue(GargoyleFinisherPacking.finishingTool(4162));
        assertFalse(GargoyleFinisherPacking.finishingTool(4587));
    }
    @Test void recommendedHybridDoesNotLockTheBossDropAsMandatoryWeapon() {
        assertNotNull(HybridRosters.find("Grotesque Guardians",
            "Mid-game melee with Eclipse atlatl ranged switch"));
        assertFalse(HybridBankPlanner.mandatoryWeaponId("Grotesque Guardians",21742));
        assertTrue(HybridBankPlanner.mandatoryWeaponId("Other encounter",21742));
        assertTrue(HybridBankPlanner.mandatoryWeaponId("Grotesque Guardians",863));
    }
    @Test void unrelatedBossDoesNotGainGargoyleAccessGate() {
        var inv=inventory();
        var report=review("Barrows",gear(),inv,new HashMap<>());
        assertTrue(report.blockers().isEmpty());
        assertTrue(report.notes().isEmpty());
        assertEquals(0,packed(inv,4162));
    }
}
