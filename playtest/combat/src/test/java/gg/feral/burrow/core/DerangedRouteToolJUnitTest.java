package gg.feral.burrow.core;

import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * #296: the Rake (5341) in the Deranged archaeologist Magic pack comes from the transcribed Wiki strategy inventory.
 * The Wiki justifies it as a ROUTE tool (rake clears the small tar-swamp vines, axe cuts the thick vine, unless the
 * Magic Mushtree is used). It stays, and the pack says why, instead of looking like a combat supply.
 */
final class DerangedRouteToolJUnitTest {
    private static final String BOSS = "Deranged archaeologist";
    private static final int RAKE = 5341, RUNE_AXE = 1359;

    @Test
    void routeToolsAreLabelledOnlyForThisBoss() {
        assertTrue(BestBankPlanner.routeToolNote(BOSS, RAKE).contains("tar-swamp vines"));
        assertTrue(BestBankPlanner.routeToolNote(BOSS, RUNE_AXE).contains("swamp vine"));
        assertNull(BestBankPlanner.routeToolNote(BOSS, 2434), "a prayer potion is a combat supply");
        assertNull(BestBankPlanner.routeToolNote("Giant Mole", RAKE), "no other boss gains a rake rationale");
    }

    @Test
    void anOwnedRakeIsPackedAsARouteToolWithItsReason() {
        String method = null; TieredOutfitterCatalog.Selection sel = null;
        for (String m : TieredOutfitterCatalog.methods(BOSS)) {
            var s = TieredOutfitterCatalog.find(BOSS, m, Tier.RECOMMENDED);
            if (s != null && s.profile().inventory().stream().anyMatch(i -> i != null && i.id() == RAKE)) { method = m; sel = s; break; }
        }
        assertNotNull(sel, "fixture: a Deranged archaeologist profile carries the Wiki rake: " + TieredOutfitterCatalog.methods(BOSS));
        Map<Integer,Integer> owned = new HashMap<>(BestBankPlannerJUnitTest.ownAll(sel.profile()));
        var p = BestBankPlanner.plan(BOSS, method, Tier.RECOMMENDED, BestBankPlannerJUnitTest.bank(owned),
            BestBankPlannerJUnitTest.MAX, ItemFacts.catalogDerived());
        var rake = p.inventory().stream().filter(c -> c.shown() != null && c.shown().id() == RAKE).findFirst();
        assertTrue(rake.isPresent(), "an owned Wiki route tool is not removed: " + p.inventory());
        assertTrue(rake.get().note().startsWith("Route tool:"), rake.get().note());
    }
}
