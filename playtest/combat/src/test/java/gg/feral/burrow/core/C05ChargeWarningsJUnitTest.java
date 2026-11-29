package gg.feral.burrow.core;

import static org.junit.jupiter.api.Assertions.*;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import java.util.*;
import org.junit.jupiter.api.Test;

final class C05ChargeWarningsJUnitTest {
    @Test void chargeRequirementFollowsActualItemRatherThanReplacedWikiSlot() {
        var reference=new Item(12658,"Iban's staff (u)",1);
        var mystic=new FeralGearLabBestBank.Pick(1405,"Mystic air staff",1,1405,"Mystic air staff",true);
        var iban=new FeralGearLabBestBank.Pick(12658,"Iban's staff (u)",1,12658,"Iban's staff (u)",true);
        assertFalse(BestBankPlanner.chargeCheckForSelectedItem(mystic,reference,Set.of(12658)));
        assertTrue(BestBankPlanner.chargeCheckForSelectedItem(iban,reference,Set.of(12658)));
        assertTrue(BestBankPlanner.chargeCheckForSelectedItem(mystic,null,Set.of(1405)));
    }
    @Test void rexMysticStaffDoesNotInheritTheIbanChargeWarning() {
        String boss="Dagannoth Kings",method="Rex safespot with Guthan healing switch";
        var stock=BestBankPlannerJUnitTest.ownAll(BestBankPlannerJUnitTest.profile(boss,method,Tier.ENTRY));
        stock.remove(12658);stock.put(1405,1);
        var p=BestBankPlanner.plan(boss,method,Tier.ENTRY,BestBankPlannerJUnitTest.bank(stock),
            BestBankPlannerJUnitTest.MAX,ItemFacts.catalogDerived());
        assertNotNull(p.gear().get(4).shown());
        assertEquals(1405,p.gear().get(4).shown().id());
        assertTrue(p.checks().stream().noneMatch(s->s.toLowerCase(Locale.ROOT).contains("mystic air staff charges")),
            p.checks().toString());
        assertTrue(p.checks().stream().anyMatch(s->s.startsWith("Spell:")),p.checks().toString());
    }
}
