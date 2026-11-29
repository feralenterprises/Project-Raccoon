package gg.feral.burrow.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The combo-food reserve is a stated heuristic: these pin its boundaries, not a claim of safe HP. */
final class ComboFoodReserveJUnitTest {
    @Test void reserveNeedsAMaxHitWorthOneAndAHalfPrimaryFoods() {
        assertEquals(4, ComboFoodReserve.target(41, 20, 18), "Zulrah 41 against sharks");
        assertEquals(4, ComboFoodReserve.target(30, 20, 18), "exactly 1.5 sharks");
        assertEquals(0, ComboFoodReserve.target(29, 20, 18));
        assertEquals(0, ComboFoodReserve.target(21, 20, 18), "Giant Mole class hits do not justify it");
    }
    @Test void reserveIsBoundedByFoodSpaceAndUnknownMechanics() {
        assertEquals(0, ComboFoodReserve.target(-1, 20, 18), "unknown boss max hit: no reserve and no claim");
        assertEquals(0, ComboFoodReserve.target(41, 20, 7), "too little food space to split");
        assertEquals(2, ComboFoodReserve.target(41, 20, 8), "never more than a quarter of the food");
        assertEquals(4, ComboFoodReserve.target(80, 22, 24));
    }
    @Test void bossMaxHitComesFromBundledMonsterData() {
        assertEquals(41, ComboFoodReserve.bossMaxHit("Zulrah"));
        assertTrue(ComboFoodReserve.bossMaxHit("Vorkath") >= 32);
    }
}
