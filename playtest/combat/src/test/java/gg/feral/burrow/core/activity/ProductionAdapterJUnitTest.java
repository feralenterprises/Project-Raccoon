package gg.feral.burrow.core.activity;

import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class ProductionAdapterJUnitTest {
    private static final int LOG=1511,BOW=50,RAW_BOLTS=9339,ENCHANTED=9242;
    private static final Map<Integer,String> FLETCH_NAMES=Map.of(LOG,"Logs",BOW,"Shortbow (u)");
    private static final Map<Integer,String> BOLT_NAMES=Map.of(RAW_BOLTS,"Ruby bolts",ENCHANTED,"Ruby bolts (e)");
    private final Object account=new Object();

    private ActivityEngine start() {
        ActivityEngine engine=new ActivityEngine(Activities.all(Activities.Animations.NONE));
        assertTrue(engine.bind(account,0));
        assertTrue(engine.observe(account,new Observation.XpFeed(0,true,"")));
        return engine;
    }

    private void inv(ActivityEngine e,long tick,Map<Integer,Integer> inventory,Map<Integer,String> names) {
        assertTrue(e.observe(account,new Observation.Inventory(tick,inventory,names)));
    }
    private void xp(ActivityEngine e,long tick,String skill,long delta) {
        assertTrue(e.observe(account,new Observation.XpGain(tick,"xp-"+skill+"-"+tick,skill,delta,1_000_000+tick*100)));
    }
    private void tick(ActivityEngine e,long tick) {assertTrue(e.observe(account,new Observation.Tick(tick)));}

    @Test void detectsBowFletchingWhenXpArrivesBeforeInventory() {
        ActivityEngine e=start();
        inv(e,1,Map.of(LOG,5),Map.of(LOG,"Logs"));
        xp(e,10,"Fletching",5);
        inv(e,10,Map.of(LOG,4,BOW,1),FLETCH_NAMES);
        xp(e,13,"Fletching",5);
        inv(e,13,Map.of(LOG,3,BOW,2),FLETCH_NAMES);
        tick(e,14);
        var s=e.snapshot(account);
        assertEquals("fletching",s.activityId());
        assertEquals(10,s.skill("Fletching").activityXp().value());
        assertTrue(s.details().stream().anyMatch(x->x.label().equals("Items made")&&x.value().value()==2));
    }

    @Test void gemCuttingTakesOverFromBankPausedThievingInEitherEventOrder() {
        ActivityEngine e = start();
        for (int i = 1; i <= 3; i++) {
            e.observe(account, new Observation.Chat(i, "pick-" + i, "You pick the man's pocket."));
        }
        assertEquals("thieving", e.snapshot(account).activityId());
        e.observe(account, new Observation.Bank(4, true));
        inv(e, 4, Map.of(1623, 4, 1755, 1), Map.of());
        e.observe(account, new Observation.Bank(5, false));
        inv(e, 5, Map.of(1623, 4, 1755, 1), Map.of());
        assertEquals("thieving", e.snapshot(account).activityId());

        xp(e, 7, "Crafting", 50);
        inv(e, 7, Map.of(1623, 3, 1607, 1, 1755, 1), Map.of());
        inv(e, 9, Map.of(1623, 2, 1607, 2, 1755, 1), Map.of());
        xp(e, 9, "Crafting", 50);
        var result = e.snapshot(account);
        assertEquals("crafting", result.activityId());
        assertEquals(100, result.skill("Crafting").activityXp().value());
        assertTrue(result.details().stream().anyMatch(x -> x.label().equals("Gems cut") && x.value().value() == 2));
    }

    @Test void gemCuttingChecksRecipeXpAndRejectsBankTransfers() {
        ActivityEngine e = start();
        inv(e, 1, Map.of(1623, 5), Map.of());
        xp(e, 2, "Crafting", 50); // XP with no conversion
        tick(e, 5);
        inv(e, 6, Map.of(1623, 4, 1605, 1), Map.of()); // Emerald cannot come from uncut sapphire.
        xp(e, 6, "Crafting", 50);
        e.observe(account, new Observation.Bank(7, true));
        inv(e, 7, Map.of(1623, 3, 1607, 1), Map.of());
        e.observe(account, new Observation.Bank(8, false));
        inv(e, 8, Map.of(1623, 3, 1607, 1), Map.of());
        xp(e, 8, "Crafting", 50);
        inv(e, 12, Map.of(1623, 2, 1607, 2), Map.of());
        xp(e, 12, "Crafting", 67); // Wrong XP for cutting sapphire.
        assertTrue(e.snapshot(account).inactive());
    }

    @Test void gemBatchesCountOutputsAndDistinguishCrushedGems() {
        var tracker = ProductionAdapter.gemCutting().newTracker();
        tracker.observe(new Observation.Inventory(1, Map.of(1621, 2, 1625, 1, 34024, 1)), false);
        tracker.observe(new Observation.Inventory(2, Map.of(1605, 2, 1625, 1, 34024, 1)), false);
        var cut = tracker.observe(new Observation.XpGain(2, "emeralds", "Crafting", 135, 1_000_135), false);
        assertEquals(2, cut.resolutions().get(0).quantity());
        assertEquals("Gems cut", ProductionAdapter.gemCutting().itemLabel(cut.resolutions().get(0).itemId()));

        tracker.observe(new Observation.Inventory(5, Map.of(1605, 2, 1633, 1, 34024, 1)), false);
        var crush = tracker.observe(new Observation.XpGain(5, "opal", "Crafting", 4, 1_000_139), false);
        assertEquals(1, crush.resolutions().get(0).quantity());
        assertEquals("Gems crushed", ProductionAdapter.gemCutting().itemLabel(crush.resolutions().get(0).itemId()));
    }

    @Test void zenyteCutUsesTheCurrentFiftyXpRecipe() {
        var tracker = ProductionAdapter.gemCutting().newTracker();
        tracker.observe(new Observation.Inventory(1, Map.of(19496, 1)), false);
        tracker.observe(new Observation.Inventory(2, Map.of(19493, 1)), false);
        assertNull(tracker.observe(new Observation.XpGain(2, "old-rate", "Crafting", 200, 1_000_200), false).matchedXp());
        var current = tracker.observe(new Observation.XpGain(3, "current-rate", "Crafting", 50, 1_000_250), false);
        assertEquals("current-rate", current.matchedXp().eventId());
        assertEquals(1, current.resolutions().get(0).quantity());
    }

    @Test void detectsFletchingWhenInventoryArrivesBeforeXp() {
        ActivityEngine e=start();
        inv(e,1,Map.of(LOG,5),Map.of(LOG,"Logs"));
        inv(e,10,Map.of(LOG,4,BOW,1),FLETCH_NAMES);
        xp(e,10,"Fletching",5);
        inv(e,12,Map.of(LOG,3,BOW,2),FLETCH_NAMES);
        xp(e,12,"Fletching",5);
        tick(e,13);
        assertEquals("fletching",e.snapshot(account).activityId());
        assertEquals(10,e.snapshot(account).skill("Fletching").activityXp().value());
    }

    @Test void verifiesEnchantCrossbowBoltWithMagicXpInBothEventOrders() {
        ActivityEngine e=start();
        inv(e,1,Map.of(RAW_BOLTS,20),Map.of(RAW_BOLTS,"Ruby bolts"));
        xp(e,10,"Magic",59);
        inv(e,10,Map.of(RAW_BOLTS,10,ENCHANTED,10),BOLT_NAMES);
        inv(e,13,Map.of(ENCHANTED,20),Map.of(ENCHANTED,"Ruby bolts (e)"));
        xp(e,13,"Magic",59);
        tick(e,14);
        var s=e.snapshot(account);
        assertEquals("enchant-bolts",s.activityId());
        assertEquals(118,s.skill("Magic").activityXp().value());
        assertTrue(s.details().stream().anyMatch(x->x.label().equals("Bolts enchanted")&&x.value().value()==20));
    }

    @Test void rejectsXpAloneInventoryTransfersUnknownItemsAndWrongBoltBase() {
        ActivityEngine e=start();
        inv(e,1,Map.of(LOG,5),Map.of(LOG,"Logs"));
        xp(e,10,"Fletching",20);
        xp(e,11,"Magic",20);
        // Inventory conversion without trusted names must not claim a recipe.
        inv(e,12,Map.of(LOG,4,BOW,1),Map.of());
        tick(e,15);
        assertTrue(e.snapshot(account).inactive(),"XP and unnamed inventory deltas aren't proof");
        // A bank transfer is not production, even with plausible names.
        e.observe(account,new Observation.Bank(16,true));
        inv(e,16,Map.of(RAW_BOLTS,20),Map.of(RAW_BOLTS,"Ruby bolts"));
        e.observe(account,new Observation.Bank(17,false));
        inv(e,17,Map.of(RAW_BOLTS,10,ENCHANTED,10),BOLT_NAMES);
        xp(e,17,"Magic",59);
        tick(e,20);
        assertTrue(e.snapshot(account).inactive());
    }

    @Test void magicXpOnAlchingOrWrongBoltPairDoesNotBecomeEnchantBolts() {
        ActivityEngine e=start();
        inv(e,1,Map.of(100,3),Map.of(100,"Yew longbow"));
        xp(e,10,"Magic",65);
        inv(e,10,Map.of(100,2,995,500),Map.of(100,"Yew longbow",995,"Coins"));
        xp(e,15,"Magic",65);
        inv(e,15,Map.of(100,1,995,1000),Map.of(100,"Yew longbow",995,"Coins"));
        tick(e,16);
        assertTrue(e.snapshot(account).inactive());
    }

    @Test void delaysAndPartialDragonstoneStacksPairOnlyWithTheirMatchingInput() {
        int raw = 21971, enchanted = 21948;
        Map<Integer,String> names = Map.of(raw, "Dragonstone dragon bolts",
            enchanted, "Dragonstone dragon bolts (e)", 561, "Nature rune");
        ActivityEngine e = start();
        inv(e, 1, Map.of(raw, 13, 561, 50), names);
        xp(e, 10, "Magic", 78);
        assertFalse(e.observe(account,new Observation.XpGain(10,"xp-Magic-10","Magic",78,1_001_000)));
        inv(e, 12, Map.of(raw, 3, enchanted, 10, 561, 50), names);
        inv(e, 15, Map.of(enchanted, 13, 561, 40), names);
        xp(e, 17, "Magic", 78);
        var snapshot = e.snapshot(account);
        assertEquals("enchant-bolts", snapshot.activityId());
        assertEquals(156, snapshot.skill("Magic").activityXp().value());
        assertTrue(snapshot.details().stream().anyMatch(x->x.label().equals("Bolts enchanted") && x.value().value()==13));

        // Alchemy immediately after production has no bolt conversion to corroborate it.
        xp(e, 18, "Magic", 65);
        inv(e, 18, Map.of(enchanted, 13, 561, 39), names);
        tick(e, 21);
        assertEquals(156, e.snapshot(account).skill("Magic").activityXp().value());
    }

    @Test void adjacentHighAlchemyCannotClaimABoltConversion() {
        ActivityEngine e = start();
        inv(e, 1, Map.of(RAW_BOLTS, 20), BOLT_NAMES);
        xp(e, 10, "Magic", 65);
        inv(e, 11, Map.of(RAW_BOLTS, 10, ENCHANTED, 10), BOLT_NAMES);
        xp(e, 12, "Magic", 59);
        xp(e, 14, "Magic", 59);
        inv(e, 16, Map.of(ENCHANTED, 20), BOLT_NAMES);
        assertEquals("enchant-bolts", e.snapshot(account).activityId());
        assertEquals(118, e.snapshot(account).skill("Magic").activityXp().value());
    }

    @Test void unrelatedDecreaseOrDifferentWoodCannotVerifyBowCutting() {
        ActivityEngine e = start();
        Map<Integer,String> names = Map.of(385, "Shark", 1521, "Oak logs", BOW, "Shortbow (u)");
        inv(e, 1, Map.of(385, 2, 1521, 2), names);
        xp(e, 3, "Fletching", 5);
        inv(e, 3, Map.of(385, 1, 1521, 2, BOW, 1), names);
        inv(e, 7, Map.of(385, 1, 1521, 1, BOW, 2), names);
        xp(e, 7, "Fletching", 5);
        assertTrue(e.snapshot(account).inactive());
    }

    @Test void acceptingExactRecipesCountsBatchesOfShaftsStringingAndAmmunition() {
        assertRecipe(Map.of(1511, 1), Map.of(52, 15), Map.of(1511,"Logs",52,"Arrow shaft"), 15);
        assertRecipe(Map.of(50, 1, 1777, 1), Map.of(841, 1),
            Map.of(50,"Shortbow (u)",1777,"Bow string",841,"Shortbow"), 1);
        assertRecipe(Map.of(53, 15, 44, 15), Map.of(892, 15),
            Map.of(53,"Headless arrow",44,"Rune arrowtips",892,"Rune arrow"), 15);
        assertRecipe(Map.of(824, 10, 314, 10), Map.of(811, 10),
            Map.of(824,"Rune dart tip",314,"Feather",811,"Rune dart"), 10);
        assertRecipe(Map.of(9143, 10, 9191, 10), Map.of(9339, 10),
            Map.of(9143,"Adamant bolts",9191,"Ruby bolt tips",9339,"Ruby bolts"), 10);
    }

    private static void assertRecipe(Map<Integer,Integer> before, Map<Integer,Integer> after,
                                     Map<Integer,String> names, long expected) {
        var tracker = ProductionAdapter.fletching().newTracker();
        tracker.observe(new Observation.Inventory(1,before,names),false);
        tracker.observe(new Observation.Inventory(2,after,names),false);
        var result = tracker.observe(new Observation.XpGain(4,"gain","Fletching",10,100),false);
        assertEquals(expected, result.resolutions().get(0).quantity());
        assertEquals("gain", result.matchedXp().eventId());
    }

    @Test void twoActionsPromoteAfterBankingFromTheRequestedCarryBaseline() {
        ActivityEngine e = start();
        inv(e, 1, Map.of(LOG, 1), FLETCH_NAMES);
        assertTrue(e.observe(account, new Observation.Bank(3, true)));
        inv(e, 3, Map.of(LOG, 4), FLETCH_NAMES);
        assertTrue(e.observe(account, new Observation.Bank(4, false)));
        assertTrue(e.needsInventory(account));
        // This is the inventory read CurrentActivityFeed requests after closing a bank.
        inv(e, 4, Map.of(LOG, 4), FLETCH_NAMES);
        tick(e, 4);
        assertTrue(e.snapshot(account).inactive());

        xp(e, 6, "Fletching", 5);
        inv(e, 6, Map.of(LOG, 3, BOW, 1), FLETCH_NAMES);
        xp(e, 8, "Fletching", 5);
        inv(e, 8, Map.of(LOG, 2, BOW, 2), FLETCH_NAMES);
        assertEquals("fletching", e.snapshot(account).activityId());
        assertEquals(10, e.snapshot(account).skill("Fletching").activityXp().value());
    }

    @Test void aHopOrDifferentAccountCannotCompleteAnOldConversion() {
        ActivityEngine e = start();
        inv(e, 1, Map.of(LOG, 2), FLETCH_NAMES);
        xp(e, 2, "Fletching", 5);
        assertTrue(e.pause(account, 2));
        assertTrue(e.resume(account, 3));
        inv(e, 3, Map.of(LOG, 1, BOW, 1), FLETCH_NAMES);
        assertTrue(e.snapshot(account).inactive());
        inv(e, 5, Map.of(BOW, 2), FLETCH_NAMES);
        Object other = new Object();
        assertTrue(e.bind(other, 5));
        assertFalse(e.observe(account, new Observation.XpGain(5,"old","Fletching",5,100)));
        assertTrue(e.observe(other, new Observation.XpGain(5,"new","Fletching",5,100)));
        assertTrue(e.snapshot(other).inactive());
    }
}
