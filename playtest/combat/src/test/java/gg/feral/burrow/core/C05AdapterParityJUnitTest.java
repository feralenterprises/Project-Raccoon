package gg.feral.burrow.core;

import static org.junit.jupiter.api.Assertions.*;
import gg.feral.burrow.bib.SlayerTask;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.gearlab.TptOptimizerBridge;
import gg.feral.burrow.gearlab.calc.FillMode;
import gg.feral.burrow.gearlab.data.Slot;
import java.util.*;
import org.junit.jupiter.api.Test;

/** Controlled bridge/output parity only; this is not an independent DPS or native-client oracle. */
final class C05AdapterParityJUnitTest {
    @Test void everySavedFocusUsesZeroLossArmourFill() {
        String boss="Scurrius",method="Standard melee";
        var profile=BestBankPlannerJUnitTest.profile(boss,method,Tier.RECOMMENDED);
        var evidence=BestBankPlannerJUnitTest.bank(BestBankPlannerJUnitTest.ownAll(profile));
        for(var focus:List.of(OwnedGearStats.Focus.NONE,OwnedGearStats.Focus.DEFENCE,OwnedGearStats.Focus.PRAYER,
                              OwnedGearStats.Focus.MATCH,OwnedGearStats.Focus.DAMAGE)) {
            var s=FeralGearLabBestBank.select(boss,method,Tier.RECOMMENDED,profile,evidence,
                BestBankPlannerJUnitTest.MAX,Map.of(),focus,SlayerTask.UNKNOWN);
            assertTrue(s.ok(),s.failure());
            assertEquals(FillMode.DEFENCE_EMPTY_ARMOUR.name(),s.trace().fillMode());
        }
    }
    @Test void kreeEquipmentMatchesDirectEngineForSameInputs() {
        for(String style:List.of("Melee","Ranged","Magic")) {
            String boss="Kree'arra";
            String method=TieredOutfitterCatalog.methods(boss).stream()
                .filter(m -> style.equals(TieredOutfitterCatalog.style(boss,m)))
                .filter(m -> TieredOutfitterCatalog.find(boss,m,Tier.RECOMMENDED)!=null).findFirst().orElseThrow();
            var profile=TieredOutfitterCatalog.find(boss,method,Tier.RECOMMENDED).profile();
            var stock=BestBankPlannerJUnitTest.ownAll(profile);
            var evidence=BestBankPlannerJUnitTest.bank(stock);
            var selected=FeralGearLabBestBank.select(boss,method,Tier.RECOMMENDED,profile,evidence,
                BestBankPlannerJUnitTest.MAX,Map.of(),OwnedGearStats.Focus.DPS,SlayerTask.UNKNOWN);
            assertTrue(selected.ok(),style+" "+selected.failure());
            assertTrue(selected.trace().locks().isEmpty(),selected.trace().locks().toString());
            var req=new TptOptimizerBridge.Request();
            req.monster=selected.target(); req.combatClass=selected.combatClass();
            req.attack=99;req.strength=99;req.defence=99;req.ranged=99;req.magic=99;
            req.prayer=99;req.hitpoints=99;req.slayer=99;req.mining=99;
            req.fillMode=FillMode.DEFENCE_EMPTY_ARMOUR;req.onSlayerTask=false;
            Map<Integer,Long> trusted=new TreeMap<>();
            selected.trace().trustedHoldings().forEach((id,n)->trusted.put(id,n.longValue()));
            req.holdings=trusted;
            var ammo=profile.gear().get(3);
            req.ammoCount=ammo!=null && ammo.amount()>1?ammo.amount():0;
            var direct=TptOptimizerBridge.optimize(req);
            // C05 intentionally retries without an unattainable Wiki ammo budget.
            if(direct.result==null && req.ammoCount>0 && style.equals("Ranged")) {
                req.ammoCount=0; direct=TptOptimizerBridge.optimize(req);
            }
            assertNotNull(direct.result,style+" "+direct.failure);
            req.fillMode=FillMode.NONE;
            var dpsOnly=TptOptimizerBridge.optimize(req);
            assertNotNull(dpsOnly.result,style+" "+dpsOnly.failure);
            assertEquals(dpsOnly.result.getDps().getDps(), direct.result.getDps().getDps(), 1e-9, style);
            var plan=BestBankPlanner.plan(boss,method,Tier.RECOMMENDED,evidence,BestBankPlannerJUnitTest.MAX,
                ItemFacts.catalogDerived(),Map.of(),Map.of(),OwnedGearStats.Focus.DPS,SlayerTask.UNKNOWN);
            for(int i=0;i<11;i++) {
                var expected=direct.result.getLoadout().get(Slot.values()[i]);
                var pick=selected.at(i);
                assertEquals(expected==null?null:expected.getId(),pick==null?null:pick.catalogueId(),
                    style+" slot "+i+" engine to adapter");
                if(pick!=null) {
                    assertNotNull(plan.gear().get(i).shown(),style+" slot "+i+" adapter to plan");
                    assertEquals(pick.itemId(),plan.gear().get(i).shown().id(),style+" slot "+i+" adapter to plan");
                }
            }
            System.out.println("KREE CONTROLLED "+style+" "+selected.summary());
        }
    }
}
