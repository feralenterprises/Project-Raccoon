package gg.feral.burrow.core;

import static org.junit.jupiter.api.Assertions.*;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import java.util.*;
import org.junit.jupiter.api.Test;

final class GraardorEngineMethodsJUnitTest {
    @Test void missingGraardorStylesCanRequestEngineOnlyWithoutInventingATrip() {
        for(var pair:Map.of("Magic",GraardorEngineMethods.MAGIC,"Ranged",GraardorEngineMethods.RANGED).entrySet()) {
            var choice=StyleMethodPicker.choose("General Graardor",CombatStyle.parse(pair.getKey()).orElseThrow(),null,Tier.RECOMMENDED);
            assertNotNull(choice);
            assertEquals(pair.getValue(),choice.method());
            assertEquals(StyleMethodPicker.Coverage.ENGINE_ONLY,choice.coverage());
            var profile=TieredOutfitterCatalog.find("General Graardor",pair.getValue(),Tier.RECOMMENDED).profile();
            assertTrue(profile.gear().stream().allMatch(Objects::isNull));
            assertTrue(profile.inventory().stream().allMatch(Objects::isNull));
        }
        assertFalse(GraardorEngineMethods.isEngineOnly("Vorkath",GraardorEngineMethods.MAGIC));
        assertNull(TieredOutfitterCatalog.find("General Graardor",GraardorEngineMethods.MAGIC,Tier.OPTIMAL));
    }
    @Test void graardorEngineSearchRemainsOwnedAndNeverClaimsATripIsReady() {
        Map<Integer,Integer> stock=Map.of(27624,1,9185,1,9243,300,2503,1,2497,1,6570,1,10828,1);
        var ev=BestBankPlannerJUnitTest.bank(stock);
        for(var method:GraardorEngineMethods.methods("General Graardor"))
            for(var focus:List.of(OwnedGearStats.Focus.DPS,OwnedGearStats.Focus.DEFENCE,OwnedGearStats.Focus.PRAYER)) {
                var p=BestBankPlanner.plan("General Graardor",method,Tier.RECOMMENDED,ev,BestBankPlannerJUnitTest.MAX,
                    ItemFacts.catalogDerived(),Map.of(),Map.of(),focus);
                assertNotNull(p.gear().get(4).shown(),method+" "+focus+" "+p.blockers());
                assertTrue(stock.containsKey(p.gear().get(4).shown().id()));
                assertNotEquals(BestBankPlanner.Verdict.READY,p.verdict());
                assertTrue(p.checks().stream().anyMatch(s->s.contains("no researched trip inventory")),p.checks().toString());
            }
    }
}
