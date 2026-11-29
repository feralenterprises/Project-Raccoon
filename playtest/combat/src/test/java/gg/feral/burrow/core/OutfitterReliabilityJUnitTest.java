package gg.feral.burrow.core;

import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Synthetic holdings, not an actual player's bank or native acceptance. */
final class OutfitterReliabilityJUnitTest {
    private static BestBankPlanner.Plan plan(String boss, String method, Map<Integer,Integer> stock) {
        return BestBankPlanner.plan(boss,method,Tier.RECOMMENDED,BestBankPlannerJUnitTest.bank(stock),
            BestBankPlannerJUnitTest.MAX,ItemFacts.catalogDerived());
    }
    @Test void spellFallbackUsesEachOwnedStaffsRuneSavings() {
        var stock = new HashMap<Integer,Integer>(Map.of(21006,1,1385,1,556,500,562,250,952,1,4550,1,385,20));
        var p = plan("Giant Mole",EngineStyleMethods.MAGIC,stock);
        // Kodai/wind bolt loses to the owned earth staff/earth bolt at Mole's earth weakness.
        assertEquals(1385,p.gear().get(4).shown().id(),p.options().toString());
        assertTrue(p.checks().stream().anyMatch(s->s.contains("autocasting earth bolt")),p.checks().toString());
        assertTrue(p.blockers().isEmpty(),p.blockers().toString());
        assertTrue(p.trust().contains("equipment: Feral Gear Lab"));
        for(var c:p.gear())if(c.shown()!=null && c.status().physicallyOwned())assertTrue(stock.containsKey(c.shown().id()));
    }
    @Test void affordableAlternativeCannotCreateMissingRunesOrIgnore250Floor() {
        for(int casts:new int[]{249,250}) {
            var p=plan("Giant Mole",EngineStyleMethods.MAGIC,Map.of(1385,1,556,casts*2,562,casts,952,1,4550,1,385,10));
            boolean blocked=p.blockers().stream().anyMatch(s->s.contains("250 minimum"));
            assertEquals(casts<250,blocked,p.blockers().toString());
            assertTrue(p.inventory().stream().filter(LoadoutInventory::packed)
                .filter(c->c.shown().id()==562).mapToInt(c->c.shown().amount()).sum()<=casts);
        }
    }
    @Test void viableBowIsUsedWhenOwnedKnivesAreBelowFloor() {
        var p=plan("Scurrius",EngineStyleMethods.RANGED,Map.of(868,249,861,1,892,250,385,20));
        assertEquals(861,p.gear().get(4).shown().id());
        assertEquals(250,p.gear().get(3).shown().amount());
        assertFalse(p.blockers().stream().anyMatch(s->s.contains("250 minimum")));
    }
    @Test void basicStrikeMoleSetupIsNotPromotedAsPracticalBossGear() {
        var p=plan("Giant Mole",EngineStyleMethods.MAGIC,Map.of(1385,1,556,500,558,250,952,1,4550,1,385,10,4151,1));
        assertEquals(BestBankPlanner.Verdict.NOT_READY,p.verdict());
        assertTrue(p.headline().startsWith("NOT RECOMMENDED"));
        assertTrue(p.blockers().stream().anyMatch(s->s.contains("basic rebuild option")));
        assertTrue(p.gear().stream().filter(c->c.shown()!=null && c.status().physicallyOwned())
            .noneMatch(c->c.shown().id()==4151)); // no cross-style weapon substitution
    }
    @Test void twoHandedWeaponNeverPublishesAnOwnedShield() {
        var p=plan("Scurrius",EngineStyleMethods.RANGED,Map.of(861,1,892,250,1201,1,385,10));
        assertEquals(861,p.gear().get(4).shown().id());
        assertTrue(p.gear().get(6).shown()==null || !p.gear().get(6).status().physicallyOwned());
    }
    @Test void partialObservationDoesNotInventUnobservedEquipmentOrCarriedStock() {
        var evidence=new BankEvidence(Map.of(1333,1,385,4),Map.of(),Map.of(),
            BankEvidence.Population.STABLE_READ,1L,true,false).withCarriedObserved(false);
        var p=BestBankPlanner.plan("Scurrius","Standard melee",Tier.RECOMMENDED,evidence,
            BestBankPlannerJUnitTest.MAX,ItemFacts.catalogDerived());
        assertTrue(p.checks().stream().anyMatch(s->s.contains("Worn/inventory: not included")),p.checks().toString());
        assertFalse(p.playable());
        for(var c:p.gear())if(c.shown()!=null && c.status().physicallyOwned())
            assertTrue(evidence.bank().containsKey(c.shown().id()),c.toString());
    }
    @Test void missingDragonfireProtectionCannotBecomeReady() {
        var method=TieredOutfitterCatalog.methods("Vorkath").stream()
            .filter(m->TieredOutfitterCatalog.find("Vorkath",m,Tier.RECOMMENDED)!=null)
            .filter(m->MethodStyles.of("Vorkath",m).primary()==CombatStyle.MELEE).findFirst().orElseThrow();
        var p=plan("Vorkath",method,Map.of(22978,1,385,20));
        assertFalse(p.playable(),p.headline());
        assertTrue(!p.blockers().isEmpty() || !p.checks().isEmpty());
    }
}
