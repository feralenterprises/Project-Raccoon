package gg.feral.burrow.pathfinder;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static gg.feral.burrow.pathfinder.SuggestionEngine.*;

class C03RoadmapReadinessJUnitTest {
    private Snapshot account(WorldAccess world) {
        var stock=new ResourceEvidence(true,true,true,Map.of(317,1,1391,1,571,1,1775,1,1785,1),0,0,0);
        return new Snapshot(true,Map.of("Cooking",99,"Thieving",99,"Crafting",99,"Fletching",1),Map.of(),
            BankStatus.VERIFIED_SAME_ACCOUNT,stock.itemQuantities().keySet(),Mode.MAIN,Map.of(),Map.of(),stock,Set.of(),world);
    }
    private Suggestion find(Snapshot a,int minutes,String id) {
        return suggest(a,new Preferences(Focus.ANY,Attention.ACTIVE,minutes)).stream().filter(x->x.id().equals(id)).findFirst().orElseThrow();
    }
    @Test void unknownCookingSetupIsConditionalAtEverySessionLength() {
        for(int minutes:MINUTE_CHOICES) {
            var got=find(account(WorldAccess.MEMBERS),minutes,"afk_cooking");
            assertEquals(State.MET,got.readiness(),"observed ingredients remain eligible");
            assertFalse(got.readyNow(),"unknown cooking location at "+minutes);
            assertEquals(PathfinderTiming.Start.UNKNOWN_FOR_WINDOW,got.start());
        }
    }
    @Test void silkWorldTruthDoesNotDependOnSessionLengthOrAccountMode() {
        for(Mode mode:Mode.values())for(WorldAccess world:WorldAccess.values())for(int minutes:MINUTE_CHOICES) {
            var got=find(account(world).withMode(mode),minutes,"gp_silk");
            assertEquals(world==WorldAccess.FREE?State.UNMET:world==WorldAccess.UNKNOWN?State.UNKNOWN:State.MET,got.readiness());
            assertFalse(got.readyNow(),"membership does not witness travel");
            if(world!=WorldAccess.MEMBERS)assertTrue(got.requirement().contains("Members world"));
        }
    }
    @Test void genuinelyBankstandingMethodsRemainStartableAtEveryLength() {
        for(int minutes:MINUTE_CHOICES)for(String id:List.of("afk_battlestaves","afk_glassblowing")) {
            var got=find(account(WorldAccess.MEMBERS),minutes,id);
            assertTrue(got.readyNow(),id+" at "+minutes);
            assertEquals(PathfinderTiming.Start.STARTABLE_AT_BANK,got.start());
        }
    }
    @Test void freeWorldCookingEligibilitySurvivesTheSilkFix() {
        var got=find(account(WorldAccess.FREE),60,"afk_cooking");
        assertEquals(State.MET,got.readiness());assertFalse(got.readyNow(),"setup still unobserved");
    }
}
