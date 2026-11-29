package gg.feral.burrow.core;

import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * #294: the selected tier, not just the shared method label, must define whether
 * a Guthan set is intended. Recommended is a genuine four-piece healing hybrid;
 * Entry and Optimal intentionally use other equipment.
 */
final class RexGuthanTierSetGateJUnitTest {
    private static final String BOSS = "Dagannoth Kings";
    private static final String METHOD = "Rex safespot with Guthan healing switch";

    @Test
    void nonGuthanRexTiersDoNotGetAnImpossibleFourPieceBlocker() {
        for (Tier tier : new Tier[]{Tier.ENTRY, Tier.OPTIMAL}) {
            var profile = BestBankPlannerJUnitTest.profile(BOSS, METHOD, tier);
            assertNotNull(profile, "reviewed Rex reference must exist for " + tier);
            assertTrue(profile.gear().stream().noneMatch(i -> i != null && i.name().toLowerCase().contains("guthan")),
                "fixture assumption: this tier intentionally plans no Guthan pieces");
            var checks = SlotCriticality.setEffects(METHOD, profile.gear(), new boolean[11]);
            assertTrue(checks.stream().noneMatch(s -> s.set() == SlotCriticality.SetEffect.GUTHAN),
                "an unrelated tier must not report Guthan set incomplete: " + checks);
        }
    }

    @Test
    void aRealGuthanKitStillRequiresAllFourItems() {
        List<Item> gear = new ArrayList<>(Collections.nCopies(11, (Item)null));
        gear.set(0, new Item(4724, "Guthan's helm", 1));
        gear.set(5, new Item(4728, "Guthan's platebody", 1));
        gear.set(7, new Item(4730, "Guthan's chainskirt", 1));
        gear.set(4, new Item(4726, "Guthan's warspear", 1));
        boolean[] owned = new boolean[11];
        for (int i : new int[]{0,5,7}) owned[i] = true;
        var partial = SlotCriticality.setEffects(METHOD, gear, owned);
        var check = partial.stream().filter(s -> s.set() == SlotCriticality.SetEffect.GUTHAN).findFirst().orElseThrow();
        assertEquals(4, check.planned());
        assertEquals(3, check.owned());
        assertTrue(check.methodDepends());
        assertFalse(check.complete(), "an unowned warspear cannot provide healing");

        owned[4] = true;
        var complete = SlotCriticality.setEffects(METHOD, gear, owned);
        assertTrue(complete.stream().anyMatch(s -> s.set() == SlotCriticality.SetEffect.GUTHAN && s.complete()));
    }

    @Test
    void actualEntryTierNeverStatesGuthanIncomplete() {
        var profile = BestBankPlannerJUnitTest.profile(BOSS, METHOD, Tier.ENTRY);
        var owned = BestBankPlannerJUnitTest.ownAll(profile);
        var result = BestBankPlanner.plan(BOSS, METHOD, Tier.ENTRY,
            BestBankPlannerJUnitTest.bank(owned), BestBankPlannerJUnitTest.MAX, ItemFacts.catalogDerived());
        String diagnostic = String.join(" | ", result.blockers()) + " | " + String.join(" | ", result.checks());
        assertFalse(diagnostic.contains("Guthan set incomplete"), diagnostic);
    }
}
