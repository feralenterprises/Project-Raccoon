package gg.feral.burrow.core;

import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.gearlab.TptOptimizerBridge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Synthetic current-code reproduction of the owner-reported Mole Magic dead end. */
final class MoleBestBankRecoveryJUnitTest {
    @Test void provisionalEarthExampleDoesNotSuppressTheOwnedMagicSearch() {
        assertTrue(StyleMethodPicker.isProvisional("Giant Mole","Earth magic",Tier.RECOMMENDED));
        assertTrue(EngineStyleMethods.methods("Giant Mole").contains(EngineStyleMethods.MAGIC),
            "A provisional 100-cast Earth Bolt illustration must not block an owned Feral Gear Lab search");
        var choice=StyleMethodPicker.choose("Giant Mole",CombatStyle.MAGIC,"",Tier.RECOMMENDED);
        assertEquals(EngineStyleMethods.MAGIC,choice.method());
        assertEquals(StyleMethodPicker.Coverage.ENGINE_ONLY,choice.coverage());
        assertFalse(StyleMethodPicker.isProvisional("Giant Mole",choice.method(),choice.gearTier()));
    }
    @Test void advancedMoleMagicUsesOwnedBloodbarkAndFeralGearLabRatherThanBlueReferenceRobes() {
        var choice=StyleMethodPicker.choose("Giant Mole",CombatStyle.MAGIC,"",Tier.RECOMMENDED);
        assertEquals(EngineStyleMethods.MAGIC,choice.method());
        Map<Integer,Integer> stock=new HashMap<>(Map.of(1385,1,556,2000,560,500,565,500,952,1,4550,1,385,20,2434,4));
        // Exact IDs independently checked in the bundled Wiki data.
        for(int id:new int[]{25404,25410,25407,25413,25416}) {
            var item=TptOptimizerBridge.catalogItem(id);
            assertNotNull(item);assertTrue(item.getName().toLowerCase(Locale.ROOT).startsWith("bloodbark"));stock.put(id,1);
        }
        var p=BestBankPlanner.plan("Giant Mole",choice.method(),choice.gearTier(),
            BestBankPlannerJUnitTest.bank(stock),BestBankPlannerJUnitTest.MAX,ItemFacts.catalogDerived());
        assertTrue(p.trust().contains("equipment: Feral Gear Lab"));
        assertTrue(p.gear().stream().anyMatch(c->c.shown()!=null && c.status().physicallyOwned()
            && c.shown().name().toLowerCase(Locale.ROOT).startsWith("bloodbark")),p.gear().toString());
        assertTrue(p.gear().stream().filter(c->c.shown()!=null && c.status().physicallyOwned())
            .allMatch(c->stock.getOrDefault(c.shown().id(),0)>0));
        assertFalse(p.gear().stream().anyMatch(c->c.shown()!=null && c.status().physicallyOwned()
            && c.shown().name().toLowerCase(Locale.ROOT).contains("wizard")));
    }
    @Test void clickingMagicLeavesASavedProvisionalDraftForTheOwnedSearch() {
        assertEquals(EngineStyleMethods.MAGIC,
            StyleMethodPicker.choose("Giant Mole",CombatStyle.MAGIC,"Earth magic",Tier.RECOMMENDED).method());
        assertEquals("Melee · Dharok risk",
            StyleMethodPicker.choose("Giant Mole",CombatStyle.MELEE,"Melee · Dharok risk",Tier.RECOMMENDED).method());
    }
    @Test void ownedMoleEntryAndLightToolsArePackedExactlyOnce() {
        var p=BestBankPlanner.plan("Giant Mole",EngineStyleMethods.MAGIC,Tier.RECOMMENDED,
            BestBankPlannerJUnitTest.bank(Map.of(1385,1,556,1000,562,500,952,1,4550,1,385,50,2434,4)),
            BestBankPlannerJUnitTest.MAX,ItemFacts.catalogDerived());
        for(int id:new int[]{952,4550})assertEquals(1,p.inventory().stream()
            .filter(c->LoadoutInventory.packed(c) && c.shown().id()==id).mapToInt(c->c.shown().amount()).sum());
        assertEquals(28,p.inventory().size());
        assertTrue(p.inventory().stream().filter(LoadoutInventory::packed).count()<=28);
    }
    @Test void missingMoleEntryToolBlocksAndUnobservedPermanentLightingStaysUnverified() {
        var p=BestBankPlanner.plan("Giant Mole",EngineStyleMethods.MAGIC,Tier.RECOMMENDED,
            BestBankPlannerJUnitTest.bank(Map.of(1385,1,556,1000,562,500,385,10)),
            BestBankPlannerJUnitTest.MAX,ItemFacts.catalogDerived());
        assertTrue(p.blockers().stream().anyMatch(x->x.contains("Spade")),p.blockers().toString());
        assertTrue(p.checks().stream().anyMatch(x->x.contains("Fire of Eternal Light")),p.checks().toString());
        assertNotEquals(BestBankPlanner.Verdict.READY,p.verdict());
    }
    @Test void shortRuneKnifeStacksNeverPassTheBossAmmunitionFloor() {
        for(int amount:new int[]{249,250,251}) {
            var p=BestBankPlanner.plan("Scurrius",EngineStyleMethods.RANGED,Tier.RECOMMENDED,
                BestBankPlannerJUnitTest.bank(Map.of(868,amount,385,10)),
                BestBankPlannerJUnitTest.MAX,ItemFacts.catalogDerived());
            assertEquals(868,p.gear().get(4).shown().id());
            boolean shortAmmo=p.blockers().stream().anyMatch(x->x.contains("250 minimum ammunition"));
            assertEquals(amount<250,shortAmmo,p.blockers().toString());
            assertEquals(amount,p.gear().get(4).shown().amount());
        }
    }
}
