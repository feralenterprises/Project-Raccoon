package gg.feral.burrow.gearlab;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Set;
import org.junit.jupiter.api.Test;

/** TPT-BGS-W10: a held variant the catalogue folds into an entry owns that entry (Kree'arra live parity). */
final class HeldVariantOwnershipW10JUnitTest {
    @Test void degradedBarrowsAndLockedVoidOwnTheirCatalogueEntries() {
        Set<Integer> owned = TptOptimizerBridge.expand(Set.of(4856, 4868, 4874, 24178, 24180, 24182, 24185));
        assertTrue(owned.containsAll(Set.of(4708, 4712, 4714)), "Ahrim's 100 owns Ahrim's");
        assertTrue(owned.containsAll(Set.of(13072, 13073, 8842, 11665)), "elite void (l) owns elite void");
    }

    @Test void owningTheBaseNeverOwnsAnUpgrade() {
        Set<Integer> owned = TptOptimizerBridge.expand(Set.of(11864)); // slayer helmet
        assertFalse(owned.contains(11865), "slayer helmet does not own slayer helmet (i)");
    }
}
