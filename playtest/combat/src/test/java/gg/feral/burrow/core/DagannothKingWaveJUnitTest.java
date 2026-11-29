package gg.feral.burrow.core;

import static org.junit.jupiter.api.Assertions.*;
import gg.feral.burrow.bib.SlayerTask;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.gearlab.data.CombatClass;
import java.util.*;
import org.junit.jupiter.api.Test;

final class DagannothKingWaveJUnitTest {
    private static final String BOSS="Dagannoth Kings";
    private static final Map<String,String> START=Map.of(
        "dagannoth rex","Rex safespot with Guthan healing switch",
        "dagannoth prime","Prime, ranged","dagannoth supreme","Supreme, melee");

    /** Every King × style method (3 reviewed + 6 engine-only), reachable from the method list. */
    static final List<String> ALL_METHODS=List.of("Rex safespot with Guthan healing switch","Prime, ranged","Supreme, melee",
        DagannothKingEngineMethods.REX_MELEE,DagannothKingEngineMethods.REX_RANGED,DagannothKingEngineMethods.PRIME_MELEE,
        DagannothKingEngineMethods.PRIME_MAGIC,DagannothKingEngineMethods.SUPREME_RANGED,DagannothKingEngineMethods.SUPREME_MAGIC);
    static final Map<CombatStyle,String> NATURAL=Map.of(CombatStyle.MELEE,"dagannoth supreme",
        CombatStyle.RANGED,"dagannoth prime",CombatStyle.MAGIC,"dagannoth rex");

    static Tier firstTier(String method) {
        for(Tier t:List.of(Tier.RECOMMENDED,Tier.ENTRY,Tier.OPTIMAL))
            if(TieredOutfitterCatalog.find(BOSS,method,t)!=null) return t;
        throw new AssertionError("no tier for "+method);
    }
    /** OUTFITTER-SWEEP-02 owner decision: a style change opens that style's King (Melee Supreme, Ranged Prime, Magic Rex). */
    @Test void styleChangeOpensThatStylesKing() {
        for(var entry:START.entrySet())for(var style:CombatStyle.values()) {
            var choice=StyleMethodPicker.choose(BOSS,style,entry.getValue(),Tier.RECOMMENDED);
            assertNotNull(choice,entry+" "+style);
            String current=TieredOutfitterCatalog.find(BOSS,entry.getValue(),Tier.RECOMMENDED)==null?null
                :TieredOutfitterCatalog.find(BOSS,entry.getValue(),Tier.RECOMMENDED).profile().style();
            String expected=style.label().equals(current)?entry.getKey():NATURAL.get(style);
            assertEquals(expected,DagannothKingEngineMethods.target(BOSS,choice.method()),entry+" "+style);
            var profile=TieredOutfitterCatalog.find(BOSS,choice.method(),choice.gearTier()).profile();
            assertEquals(style.label(),profile.style());
        }
        assertEquals("dagannoth supreme",DagannothKingEngineMethods.target(BOSS,StyleMethodPicker.choose(BOSS,CombatStyle.MELEE,null,Tier.RECOMMENDED).method()));
    }
    /** Re-choosing the same style (melee attack-type cycling) keeps an explicitly selected King. */
    @Test void sameStyleKeepsAnExplicitKing() {
        for(String m:ALL_METHODS) {
            var profile=TieredOutfitterCatalog.find(BOSS,m,firstTier(m));
            var style=CombatStyle.valueOf(profile.profile().style().toUpperCase());
            var choice=StyleMethodPicker.choose(BOSS,style,m,firstTier(m));
            assertEquals(DagannothKingEngineMethods.target(BOSS,m),DagannothKingEngineMethods.target(BOSS,choice.method()),m);
        }
        assertNull(DagannothKingEngineMethods.target(BOSS,"Tribrid · Rex Prime Supreme"));
        assertFalse(DagannothKingEngineMethods.isEngineOnly(BOSS,null));
        assertNull(DagannothKingEngineMethods.find("Scurrius",DagannothKingEngineMethods.PRIME_MAGIC,Tier.RECOMMENDED));
    }

    @Test void everyKingStyleAndModeUsesItsOwnTargetAndOwnedGear() {
        Map<Integer,Integer> stock=Map.ofEntries(
            Map.entry(4151,1),Map.entry(9185,1),Map.entry(9243,500),Map.entry(1405,1),
            Map.entry(10828,1),Map.entry(10551,1),Map.entry(6570,1),Map.entry(12954,1),
            Map.entry(805,5),Map.entry(3695,1));
        var ev=BestBankPlannerJUnitTest.bank(stock);
        // Safety assertions unchanged; every King × style method is now reached from the method list (OUTFITTER-SWEEP-02).
        for(String method:ALL_METHODS) {
            Tier tier=firstTier(method);
            var sel=TieredOutfitterCatalog.find(BOSS,method,tier);
            var choice=new StyleMethodPicker.Choice(method,tier,StyleMethodPicker.Coverage.CATALOG_GEAR,false);
            var style=CombatStyle.valueOf(sel.profile().style().toUpperCase());
            var entry=Map.entry(DagannothKingEngineMethods.target(BOSS,method),method);
            var profile=sel.profile();
            for(var focus:List.of(OwnedGearStats.Focus.DPS,OwnedGearStats.Focus.DEFENCE,OwnedGearStats.Focus.PRAYER)) {
                var selection=FeralGearLabBestBank.select(BOSS,choice.method(),choice.gearTier(),profile,ev,
                    BestBankPlannerJUnitTest.MAX,Map.of(),focus,SlayerTask.UNKNOWN);
                String scenario=entry.getKey()+" / "+style+" / "+focus;
                assertTrue(selection.ok(),scenario+" "+selection.failure());
                assertEquals(entry.getKey(),selection.target(),scenario);
                assertEquals(CombatClass.valueOf(style.name()),selection.combatClass(),scenario);
                assertNotNull(selection.at(4),scenario+" missing weapon");
                for(var pick:selection.worn()) if(pick!=null)
                    assertTrue(stock.containsKey(pick.itemId()),scenario+" unowned "+pick.name());
                if(StyleMethodPicker.isEngineOnly(BOSS,choice.method())) {
                    var plan=BestBankPlanner.plan(BOSS,choice.method(),choice.gearTier(),ev,BestBankPlannerJUnitTest.MAX,
                        ItemFacts.catalogDerived(),Map.of(),Map.of(),focus,SlayerTask.UNKNOWN);
                    assertNotEquals(BestBankPlanner.Verdict.READY,plan.verdict(),scenario);
                    assertTrue(plan.checks().stream().anyMatch(s->s.contains("no researched trip inventory")),scenario);
                    assertTrue(plan.inventory().stream().anyMatch(c->c.shown()!=null && c.shown().id()==805),
                        scenario+" should show the owned rune thrownaxe as a route suggestion");
                }
            }
        }
    }
}
