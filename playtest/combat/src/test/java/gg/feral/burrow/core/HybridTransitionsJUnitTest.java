package gg.feral.burrow.core;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import gg.feral.burrow.gearlab.TptOptimizerBridge;
class HybridTransitionsJUnitTest {
    private static Item item(int id){var d=TptOptimizerBridge.catalogItem(id);return new Item(id,d.getName(),1);}
    private static List<Item> worn(int weapon,Integer shield){var a=new ArrayList<Item>(Collections.nCopies(11,null));a.set(4,item(weapon));if(shield!=null)a.set(6,item(shield));return a;}
    private static List<HybridRosters.Stage> stages(List<Item> a,List<Item>b){return List.of(new HybridRosters.Stage("Magic",CombatStyle.MAGIC,"",a),new HybridRosters.Stage("Ranged",CombatStyle.RANGED,"",b));}
    @Test void oneHandAndShieldToTwoHandIsOneActionForwardAndTwoBack(){
        var one=worn(27624,3842);var two=worn(29591,null);var stages=stages(one,two);
        var forward=HybridTransitions.between(one,two,stages);var reverse=HybridTransitions.between(two,one,stages);
        assertTrue(forward.verified());assertTrue(reverse.verified());assertEquals(1,forward.actions());assertEquals(2,reverse.actions());
        assertEquals(1,forward.freeSlotsNeeded());assertEquals(0,reverse.freeSlotsNeeded());
    }
    @Test void threeWayVoidSwitchCountsThreeActualActionsEachWay(){
        var magic=worn(27624,3842);var range=worn(9185,3842);
        magic.set(0,item(11663));range.set(0,item(11664));magic.set(1,item(2412));range.set(1,item(10499));
        for(var a:List.of(magic,range)){a.set(5,item(13072));a.set(7,item(13073));a.set(8,item(8842));}
        var stages=stages(magic,range);
        for(var pair:List.of(List.of(magic,range),List.of(range,magic))){var t=HybridTransitions.between(pair.get(0),pair.get(1),stages);assertTrue(t.verified());assertEquals(3,t.actions());assertEquals(0,t.freeSlotsNeeded());}
    }
    @Test void identicalSetNeedsNoActionsOrExtraSpace(){
        var a=worn(9185,3842);var t=HybridTransitions.between(a,a,stages(a,a));assertTrue(t.verified());assertEquals(0,t.actions());assertEquals(0,t.freeSlotsNeeded());
    }
    @Test void takingOffAnItemIsAnActionAndNeedsPhysicalSpace(){
        var a=worn(27624,3842);var b=worn(27624,null);var t=HybridTransitions.between(a,b,stages(a,b));
        assertTrue(t.verified());assertEquals(1,t.actions());assertEquals(1,t.freeSlotsNeeded());assertTrue(t.order().get(0).startsWith("Remove"));
    }
}
