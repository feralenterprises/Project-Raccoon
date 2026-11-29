package gg.feral.burrow.core;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import gg.feral.burrow.deathkeep.*;
import gg.feral.burrow.core.BestBankPlanner.*;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import org.junit.jupiter.api.Test;

class WildernessModeJUnitTest {
    static WildernessDeathRisk risk(){
        var o=new DeathKeepObservation("synthetic",new DeathKeepObservation.Scenario(true,false,true,0),4,List.of(),Map.of(987654,1),
            Map.of(987654,new DeathKeepObservation.Outcome(987654,1,DeathKeepCategory.LOST_OR_DROPPED,null)),0,100);
        return WildernessDeathRisk.fromObservations(List.of(o));
    }
    @Test void selectedModeIsSeparateFromAuthenticatedCaptureType(){
        var iron=risk();var main=iron.withAccountMode(AccountModePreference.Mode.MAIN);
        assertEquals(4,main.ironman());assertSame(iron.table(),main.table());assertFalse(iron.samePricing(main));
        assertEquals(AccountModePreference.Mode.IRONMAN,iron.accountMode());
    }
    @Test void cheapRareDropIsRestrictedOnlyForIronman(){
        int id=WildernessDeathRisk.rareDrops().keySet().iterator().next();var iron=risk().withPrices(Map.of(id,1L));
        assertEquals(WildernessDeathRisk.Reacquire.HARD,iron.judge(id,1,Map.of(),1).kind());
        assertEquals(WildernessDeathRisk.Reacquire.EASY,iron.withAccountMode(AccountModePreference.Mode.MAIN).judge(id,1,Map.of(),1).kind());
    }
    @Test void regularGpLimitIsNotBypassedBySpareCopies(){
        var iron=risk().withPrices(Map.of(987654,200_000L));
        assertEquals(WildernessDeathRisk.Reacquire.EASY,iron.judge(987654,1,Map.of(),2).kind());
        assertEquals(WildernessDeathRisk.Reacquire.HARD,iron.withAccountMode(AccountModePreference.Mode.MAIN).judge(987654,1,Map.of(),2).kind());
    }
    @Test void unknownIronmanReplacementNeverBecomesEasyBecauseItIsCheap(){
        var iron=risk().withPrices(Map.of(987654,1L));
        assertEquals(WildernessDeathRisk.Reacquire.HARD,iron.judge(987654,1,Map.of(),1).kind());
        assertTrue(iron.judge(987654,1,Map.of(),1).reason().contains("replacement route unverified"));
        assertEquals(WildernessDeathRisk.Reacquire.HARD,iron.withPrices(Map.of()).judge(987654,1,Map.of(),1).kind());
    }
    @Test void knownReplacementNeedsUnlocksAndMaterialsRatherThanGeValue(){
        var ctx=new AccountContext(Map.of(),Map.of("Recipe for Disaster","FINISHED"));
        var iron=risk().withPrices(Map.of(7462,5_000_000L)).withReplacementEvidence(ctx,Map.of(995,130_000));
        assertEquals(WildernessDeathRisk.Reacquire.EASY,iron.judge(7462,1,Map.of(),1).kind());
        assertEquals(WildernessDeathRisk.Reacquire.HARD,iron.withReplacementEvidence(AccountContext.UNKNOWN,Map.of(995,130_000)).judge(7462,1,Map.of(),1).kind());
        assertEquals(WildernessDeathRisk.Reacquire.HARD,iron.withReplacementEvidence(ctx,Map.of(995,129_999)).judge(7462,1,Map.of(),1).kind());
    }
    @Test void assemblerNeedsAnObservedSpareHeadAndOtherIngredients(){
        var ctx=new AccountContext(Map.of("Ranged",99),Map.of("Animal Magnetism","FINISHED","Dragon Slayer II","FINISHED"));
        var stock=new HashMap<>(Map.of(995,5000,888,75));var iron=risk().withReplacementEvidence(ctx,stock);
        assertEquals(WildernessDeathRisk.Reacquire.HARD,iron.judge(22109,1,Map.of(),1).kind());
        stock.put(21907,1);iron=iron.withReplacementEvidence(ctx,stock);
        assertEquals(WildernessDeathRisk.Reacquire.EASY,iron.judge(22109,1,Map.of(),1).kind());
    }
    @Test void simultaneousReplacementsCannotSpendTheSameCoinsTwice(){
        var ctx=new AccountContext(Map.of(),Map.of("Recipe for Disaster","FINISHED","Dragon Slayer II","FINISHED"));
        var stock=Map.of(995,130_000,7462,1,22114,1);var iron=risk().withReplacementEvidence(ctx,stock);
        List<GearCell> gear=new ArrayList<>();for(int i=0;i<11;i++)gear.add(new GearCell(null,null,GearStatus.EMPTY,""));
        gear.set(8,new GearCell(null,new Item(7462,"Barrows gloves",1),GearStatus.OWNED,""));
        gear.set(1,new GearCell(null,new Item(22114,"Mythical cape",1),GearStatus.OWNED,""));
        var inventory=java.util.stream.IntStream.range(0,28).mapToObj(i->new SupplyCell(null,null,SupplyStatus.EMPTY,"")).collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList));
        var p=new Plan("Artio","synthetic",TieredOutfitterCatalog.Tier.RECOMMENDED,TieredOutfitterCatalog.Tier.RECOMMENDED,Verdict.VERIFY,
            gear,inventory,List.of(),List.of(),List.of(),0,28,List.of(),"synthetic",null,List.of());
        assertEquals(Set.of(7462,22114),new HashSet<>(iron.stillHard(p,List.of(),Map.of(),stock)));
    }
    @Test void regularStackValueStillUsesCarriedQuantity(){
        var main=risk().withAccountMode(AccountModePreference.Mode.MAIN).withPrices(Map.of(11212,2542L));
        assertEquals(WildernessDeathRisk.Reacquire.EASY,main.judge(11212,30,Map.of(),1000).kind());
        assertEquals(WildernessDeathRisk.Reacquire.HARD,main.judge(11212,45,Map.of(),1000).kind());
    }
}
