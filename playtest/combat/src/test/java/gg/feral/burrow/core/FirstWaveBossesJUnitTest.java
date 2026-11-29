package gg.feral.burrow.core;

import static org.junit.jupiter.api.Assertions.*;
import gg.feral.burrow.bib.SlayerTask;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.gearlab.data.CombatClass;
import java.util.*;
import org.junit.jupiter.api.Test;

final class FirstWaveBossesJUnitTest {
    @Test void graardorAndKreeRunAllThreeModesForEachStyle() {
        Map<Integer,Integer> stock=Map.ofEntries(Map.entry(4151,1),Map.entry(3204,1),Map.entry(9185,1),
            Map.entry(9243,500),Map.entry(1405,1),Map.entry(10828,1),Map.entry(10551,1),
            Map.entry(6570,1),Map.entry(12954,1),Map.entry(2497,1),Map.entry(2503,1));
        var evidence=BestBankPlannerJUnitTest.bank(stock);
        for(String boss:List.of("General Graardor","Kree'arra"))for(var style:CombatStyle.values()) {
            var choice=StyleMethodPicker.choose(boss,style,null,Tier.RECOMMENDED);
            assertNotNull(choice,boss+" "+style);
            var selection=TieredOutfitterCatalog.find(boss,choice.method(),choice.gearTier());
            assertNotNull(selection,boss+" "+style);
            for(var focus:List.of(OwnedGearStats.Focus.DPS,OwnedGearStats.Focus.DEFENCE,OwnedGearStats.Focus.PRAYER)) {
                var chosen=FeralGearLabBestBank.select(boss,choice.method(),choice.gearTier(),selection.profile(),
                    evidence,BestBankPlannerJUnitTest.MAX,Map.of(),focus,SlayerTask.UNKNOWN);
                String context=boss+" / "+style+" / "+focus;
                assertTrue(chosen.ok(),context+" "+chosen.failure());
                assertEquals(boss.equals("Kree'arra")?"kree'arra (normal)":"general graardor",chosen.target(),context);
                assertEquals(CombatClass.valueOf(style.name()),chosen.combatClass(),context);
                assertNotNull(chosen.at(4),context+" missing weapon");
                for(var pick:chosen.worn()) if(pick!=null)
                    assertTrue(stock.containsKey(pick.itemId()),context+" unowned "+pick.name());
                if(boss.equals("Kree'arra") && style==CombatStyle.MELEE)
                    assertEquals(3204,chosen.at(4).itemId(),context+" must not pick the whip");
            }
        }
    }
}
