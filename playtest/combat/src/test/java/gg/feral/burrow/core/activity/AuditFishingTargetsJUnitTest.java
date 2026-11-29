package gg.feral.burrow.core.activity;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class AuditFishingTargetsJUnitTest {
 ActivityEngine e=new ActivityEngine(Activities.all(Activities.Animations.NONE));Object scope=new Object();
 Map<Integer,Integer> inv=new HashMap<>();long xp=500000;long tick;
 void start(){e.bind(scope,0);e.observe(scope,new Observation.XpFeed(0,true,""));e.observe(scope,new Observation.Inventory(0,inv));}
 void fish(int id,String name){long t=tick+=10;e.observe(scope,new Observation.Tick(t));e.observe(scope,new Observation.Chat(t,"c"+t,"You catch a "+name+"."));e.observe(scope,new Observation.XpGain(t,"x"+t,"Fishing",100,xp+=100));inv.merge(id,1,Integer::sum);e.observe(scope,new Observation.Inventory(t,inv));e.observe(scope,new Observation.Tick(t+2));}
 Set<Integer> trophies(){var ids=new HashSet<Integer>();for(var r:e.snapshot(scope).rares())if(Set.of(7989,7991,7993).contains(r.itemId()))ids.add(r.itemId());return ids;}
 @Test void swordfishTunaDoesNotOfferBassOrSharkGoals(){start();fish(371,"swordfish");fish(359,"tuna");assertEquals(Set.of(7991),trophies());assertFalse(e.setGoal(scope,"rare:7993",1));assertTrue(e.setGoal(scope,"rare:7991",1));}
 @Test void methodChangeReplacesTrophiesAndClearsAnImpossibleGoal(){start();fish(371,"swordfish");fish(359,"tuna");assertTrue(e.setGoal(scope,"rare:7991",1));fish(383,"shark");assertEquals(Set.of(7993),trophies());assertNull(e.snapshot(scope).goal());assertTrue(e.setGoal(scope,"rare:7993",1));}
 @Test void bigNetCatchesAndOrdinaryFishHaveBoundedTargets(){start();fish(363,"bass");fish(341,"cod");assertEquals(Set.of(7989),trophies());fish(335,"trout");assertTrue(trophies().isEmpty());}
}
