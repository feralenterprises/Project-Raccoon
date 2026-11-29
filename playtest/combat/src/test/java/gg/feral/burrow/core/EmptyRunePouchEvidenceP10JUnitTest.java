package gg.feral.burrow.core;

import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * P10: a physically carried EMPTY rune pouch is never proof of spell runes.
 * All inputs are synthetic; no player/account data is loaded or stored.
 */
final class EmptyRunePouchEvidenceP10JUnitTest {
    private static final int POUCH = 12791, AIR = 556, BLOOD = 565;

    private static BankEvidence carried() {
        return new BankEvidence(Map.of(385, 1), Map.of(POUCH, 1), Map.of(),
            BankEvidence.Population.STABLE_READ, 1000L, true, false);
    }

    @Test void carriedEmptyPouchIsNotUsableRuneEvidence() {
        var empty = new RunePouchEvidence(POUCH, Map.of());
        assertFalse(empty.usable(carried()),
            "An owned and carried empty pouch is NOT a source of runes");
        assertEquals(POUCH, empty.itemId(),
            "The pouch is still physically known; only rune usefulness is false");
        assertTrue(empty.runes().isEmpty());
    }

    @Test void carriedPouchWithObservedRunesRemainsUsable() {
        var observed = new RunePouchEvidence(POUCH, Map.of(AIR, 350, BLOOD, 175));
        assertTrue(observed.usable(carried()));
        assertEquals(350, observed.runes().get(AIR));
    }

    @Test void bankedOrUnwitnessedPouchDoesNotCountAsCarriedRuneSource() {
        var observed = new RunePouchEvidence(POUCH, Map.of(AIR, 200));
        var banked = new BankEvidence(Map.of(POUCH, 1), Map.of(), Map.of(),
            BankEvidence.Population.STABLE_READ, 1000L, true, false);
        assertFalse(observed.usable(banked));
        assertFalse(observed.usable(carried().withCarriedObserved(false)));
        assertFalse(observed.usable(carried().markStale()));
        assertFalse(RunePouchEvidence.UNKNOWN.usable(carried()));
    }

    @Test void noSpellCastsAreInventedFromAnEmptyPouch() {
        var empty = new RunePouchEvidence(POUCH, Map.of());
        var known = new RunePouchEvidence(POUCH, Map.of(AIR, 100));
        Map<Integer,Integer> spell = Map.of(AIR, 1, BLOOD, 1);
        Map<Integer,Integer> loose = Map.of(BLOOD, 150);
        var none = SpellRuneAllocation.allocate(spell, 100, loose,
            empty.usable(carried()) ? empty.runes() : Map.of());
        assertEquals(0, none.casts());
        assertTrue(none.pouch().isEmpty());

        var possible = SpellRuneAllocation.allocate(spell, 100, loose,
            known.usable(carried()) ? known.runes() : Map.of());
        assertEquals(100, possible.casts());
        assertEquals(100, possible.pouch().get(AIR));
    }

    @Test void runePouchRecordRejectsInventedOrInvalidWitnesses() {
        assertThrows(IllegalArgumentException.class,
            () -> new RunePouchEvidence(0, Map.of(AIR, 1)));
        assertThrows(IllegalArgumentException.class,
            () -> new RunePouchEvidence(POUCH, Map.of(AIR, 0)));
    }
}
