package gg.feral.burrow.pathfinder;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static gg.feral.burrow.pathfinder.SuggestionEngine.*;
final class ConsolidationPathfinderOracleTest {
    private static Snapshot snapshot(Map<String,Integer> levels,Map<String,Quest> quests,ResourceEvidence resources){
        return new Snapshot(true,levels,quests,BankStatus.VERIFIED_SAME_ACCOUNT,
            resources==null?Set.of():resources.itemQuantities().keySet(),Mode.IRONMAN,Map.of(),Map.of(),resources);
    }
    private static Suggestion rule(Snapshot s,String id){return evaluateAll(s).stream().filter(x->x.id().equals(id)).findFirst().orElseThrow();}
    private static ResourceEvidence stock(boolean complete,Map<Integer,Integer> items){return new ResourceEvidence(true,true,complete,items,0,0,0);}
    @Test void noviceRouteWaypointsRemainNonBlocking(){
        for(String quest:List.of("Cook's Assistant","Sheep Shearer","The Restless Ghost","X Marks the Spot","Witch's Potion")){
            var s=snapshot(Map.of("Cooking",1,"Crafting",1,"Prayer",1,"Magic",1),Map.of(quest,Quest.NOT_STARTED),null);
            var r=evaluateAll(s).stream().filter(x->GuideData.rules().stream().anyMatch(g->g.id().equals(x.id())&&quest.equals(g.completesQuest()))).findFirst().orElseThrow();
            assertEquals(State.MET,r.readiness(),quest);
        }
    }
    @Test void grandTreeCanStartBeforeLaterAgilityAndWithoutTreeGnomeVillage(){
        var r=rule(snapshot(Map.of("Agility",1),Map.of("The Grand Tree",Quest.NOT_STARTED,"Tree Gnome Village",Quest.NOT_STARTED),null),"quest_the_grand_tree");
        assertEquals(State.MET,r.readiness());assertTrue(r.why().contains("later step"));
        assertFalse(GuideData.questPrerequisites().getOrDefault("The Grand Tree",List.of()).contains("Tree Gnome Village"));
    }
    @Test void monkeyMadnessPrerequisitesRetainThreeWayTruth(){
        for(Quest grand:Quest.values())for(Quest village:Quest.values()){
            var r=rule(snapshot(Map.of(),Map.of("Monkey Madness I",Quest.NOT_STARTED,"The Grand Tree",grand,"Tree Gnome Village",village),null),"quest_monkey_madness_i");
            State expected=grand==Quest.NOT_STARTED||grand==Quest.IN_PROGRESS||village==Quest.NOT_STARTED||village==Quest.IN_PROGRESS?State.UNMET:
                grand==Quest.UNKNOWN||village==Quest.UNKNOWN?State.UNKNOWN:State.MET;
            assertEquals(expected,r.readiness(),grand+"/"+village);
        }
    }
    @Test void biohazardAndQuestPointsAreNotInvented(){
        var s=snapshot(Map.of(),Map.of("Biohazard",Quest.NOT_STARTED,"Plague City",Quest.NOT_STARTED,"Dragon Slayer I",Quest.NOT_STARTED),null);
        assertEquals(State.UNMET,rule(s,"quest_biohazard").readiness());
        assertEquals(State.UNKNOWN,rule(s,"quest_dragon_slayer_i").readiness());
    }
    @Test void worldObservationNeverDiscardsRichInputsOrUnlocks(){
        var resources=stock(false,Map.of(1775,27,1785,1));var witnesses=Set.of("fairy_rings_permission");
        var s=snapshot(Map.of("Crafting",60),Map.of(),resources).withWitnessedUnlocks(witnesses)
            .withWorldAccess(WorldAccess.MEMBERS).withMode(Mode.MAIN).withGoals(Map.of("quest_monkey_madness_i",GoalMark.SAVED))
            .withBossReadiness(Map.of("Vorkath","VERIFY")).withResources(resources);
        assertSame(resources,s.resources());assertEquals(witnesses,s.witnessedUnlocks());assertEquals(WorldAccess.MEMBERS,s.worldAccess());
        assertEquals(27,s.resources().quantity(1775));assertNull(s.resources().quantity(995),"partial absent coins are unknown");
    }
    @Test void glassblowingNeedsWorldAndPipeWithoutLosingPartialQuantitySemantics(){
        var p=new Preferences(Focus.ANY,Attention.LOW,15);
        for(boolean complete:List.of(false,true)){
            var s=snapshot(Map.of("Crafting",60),Map.of(),stock(complete,Map.of(1775,27))).withWorldAccess(WorldAccess.MEMBERS);
            var r=suggest(s,p).stream().filter(x->x.id().equals("afk_glassblowing")).findFirst().orElseThrow();
            assertEquals(complete?State.UNMET:State.UNKNOWN,r.readiness());assertFalse(r.readyNow());
        }
        var full=snapshot(Map.of("Crafting",60),Map.of(),stock(true,Map.of(1775,27,1785,1)));
        assertFalse(suggest(full,p).stream().filter(x->x.id().equals("afk_glassblowing")).findFirst().orElseThrow().readyNow());
        var ready=suggest(full.withWorldAccess(WorldAccess.MEMBERS),p).stream().filter(x->x.id().equals("afk_glassblowing")).findFirst().orElseThrow();
        assertTrue(ready.readyNow());
        assertEquals(State.UNMET,rule(full.withWorldAccess(WorldAccess.FREE),"afk_glassblowing").readiness());
    }
    @Test void savedPrerequisiteRouteSurvivesIncompatibleFilters(){
        var s=snapshot(Map.of("Agility",1),Map.of("Monkey Madness I",Quest.NOT_STARTED,"The Grand Tree",Quest.NOT_STARTED,
            "Tree Gnome Village",Quest.NOT_STARTED),null).withGoals(Map.of("quest_monkey_madness_i",GoalMark.SAVED));
        var out=suggest(s,new Preferences(Focus.SUPPLIES,Attention.AFK,15));
        for(String id:List.of("quest_monkey_madness_i","quest_the_grand_tree","quest_tree_gnome_village"))
            assertTrue(out.stream().anyMatch(x->x.id().equals(id)),id);
        int prior=-1;for(var x:out){int band=x.readyNow()?0:x.readiness()==State.MET?1:x.readiness()==State.UNKNOWN?2:3;
            assertTrue(band>=prior,"score and saved goals cannot override eligibility");prior=band;}
    }
    @Test void immediateActionsRespectSkillThresholds(){
        var resources=stock(true,Map.of(303,1,309,1,314,100,1351,1));
        for(int level:new int[]{1,14,15,19,20,29,30,44,45}){
            var s=snapshot(Map.of("Fishing",level,"Woodcutting",level),Map.of(),resources);
            var fish=rule(s,"supplies_fishing").nextStep();var wood=rule(s,"skill_woodcutting_guild").nextStep();
            if(level<20)assertTrue(fish.contains("net")&&!fish.contains("trout"));
            else if(level<30)assertTrue(fish.contains("trout")&&!fish.contains("salmon"));
            if(level<15)assertTrue(wood.contains("normal trees"));
            else if(level<30)assertTrue(wood.contains("oaks")&&!wood.contains("willows"));
            else if(level<45)assertTrue(wood.contains("willows")&&!wood.contains("maples"));
        }
        assertEquals(State.UNKNOWN,rule(snapshot(Map.of(),Map.of(),resources),"gp_chambers_of_xeric").readiness());
    }
}

