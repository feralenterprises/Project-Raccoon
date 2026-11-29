package gg.feral.burrow.core;

import static org.junit.jupiter.api.Assertions.*;
import gg.feral.burrow.deathkeep.*;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Synthetic counterexamples from the merge R01 audit. No game-rule or native-acceptance claims. */
class WildernessRiskAuditRegressionJUnitTest {
    private static final int ITEM = 987654;
    private static DeathKeepObservation observation(int level, DeathKeepCategory category) {
        return new DeathKeepObservation("synthetic-" + level + "-" + category,
            new DeathKeepObservation.Scenario(true, false, true, level), 4, List.of(), Map.of(ITEM, 1),
            Map.of(ITEM, new DeathKeepObservation.Outcome(ITEM, 1, category, null)), 0, 100);
    }
    private static WildernessDeathRisk lost() {
        return WildernessDeathRisk.fromObservations(List.of(observation(0, DeathKeepCategory.LOST_OR_DROPPED)));
    }

    @Test void lowLevelKeptCannotOverrideKnownHighLevelLossEvenForLockedName() {
        var risk = WildernessDeathRisk.fromObservations(List.of(observation(0, DeathKeepCategory.ALWAYS_KEPT),
            observation(21, DeathKeepCategory.LOST_OR_DROPPED))).withPrices(Map.of(ITEM, 2_000_000L));
        assertFalse(risk.capturedKeptInPvp(ITEM));
        assertEquals(WildernessDeathRisk.Reacquire.HARD, risk.judge(ITEM, 1, Map.of()).kind());
        assertEquals(2_000_000L, risk.estimatedLoss(Map.of(ITEM, 1), Map.of(), 0));
    }

    @Test void oneCapturedLevelDoesNotProveUniversalSafety() {
        var risk = WildernessDeathRisk.fromObservations(List.of(observation(0, DeathKeepCategory.ALWAYS_KEPT)))
            .withPrices(Map.of(ITEM, 2_000_000L));
        assertFalse(risk.capturedKeptInPvp(ITEM));
        assertNotEquals(WildernessDeathRisk.Reacquire.SAFE, risk.judge(ITEM, 1, Map.of()).kind());
    }

    @Test void unchangedKeptCapturesInBothScopesPermitZeroLossExemption() {
        var risk = WildernessDeathRisk.fromObservations(List.of(observation(0, DeathKeepCategory.ALWAYS_KEPT),
            observation(21, DeathKeepCategory.ALWAYS_KEPT))).withPrices(Map.of(ITEM, 2_000_000L));
        assertTrue(risk.capturedKeptInPvp(ITEM));
        assertEquals(WildernessDeathRisk.Reacquire.SAFE, risk.judge(ITEM, 1, Map.of()).kind());
        assertEquals(0L, risk.estimatedLoss(Map.of(ITEM, 1), Map.of(), 0));
    }

    @Test void downgradedAndOrnamentLostFormsAreNotSafeOrZeroCost() {
        for (var category : List.of(DeathKeepCategory.KEPT_DOWNGRADED, DeathKeepCategory.KEPT_ORNAMENT_LOST)) {
            var risk = WildernessDeathRisk.fromObservations(List.of(observation(0, category), observation(21, category)))
                .withPrices(Map.of(ITEM, 2_000_000L));
            assertFalse(risk.capturedKeptInPvp(ITEM), category.name());
            assertNotEquals(WildernessDeathRisk.Reacquire.SAFE, risk.judge(ITEM, 1, Map.of()).kind());
            assertNull(risk.estimatedLoss(Map.of(ITEM, 1), Map.of(), 0));
            assertTrue(risk.assess(Map.of(ITEM, 1), Map.of()).stream()
                .anyMatch(l -> l.text().contains("changed-form value loss not captured")));
        }
    }

    @Test void conflictingKeptAndLostCapturesCannotUseLockedExemption() {
        var risk = WildernessDeathRisk.fromObservations(List.of(observation(0, DeathKeepCategory.ALWAYS_KEPT),
            observation(0, DeathKeepCategory.LOST_OR_DROPPED), observation(21, DeathKeepCategory.ALWAYS_KEPT)));
        assertFalse(risk.capturedKeptInPvp(ITEM));
    }

    @Test void fireCapeRepairCountsAgainstTheMainBudget() {
        var risk = lost().withAccountMode(AccountModePreference.Mode.MAIN).withPrices(Map.of(ITEM, 10L));
        int cape = WildernessDeathRisk.FIRE_CAPE;
        assertEquals(WildernessDeathRisk.Reacquire.HARD, risk.judge(cape, 1, Map.of()).kind());
        assertEquals(150_000L, risk.estimatedLoss(Map.of(cape, 1), Map.of(), 0));
        assertNull(risk.estimatedLoss(Map.of(cape, 1), Map.of(), 3));
    }

    @Test void noProtectionEstimatesCountEveryUnitBeyondTenThousand() {
        var risk = lost().withPrices(Map.of(ITEM, 10L));
        assertEquals(100_010L, risk.estimatedLoss(Map.of(ITEM, 10_001), Map.of(), 0));
        assertEquals(10_000_000L, risk.estimatedLoss(Map.of(ITEM, 1_000_000), Map.of(), 0));
        assertEquals(21_474_836_470L, risk.estimatedLoss(Map.of(ITEM, Integer.MAX_VALUE), Map.of(), 0));
    }

    @Test void protectedStacksStayUnknownAndExplainTheMissingRule() {
        var risk = lost().withPrices(Map.of(ITEM, 10L));
        assertNull(risk.estimatedLoss(Map.of(ITEM, 10_001), Map.of(), 3));
        var line = risk.assess(Map.of(ITEM, 10_001), Map.of()).stream()
            .filter(l -> l.scenario() == WildernessDeathRisk.Scenario.PKED_NO_PRAYER).findFirst().orElseThrow();
        assertNull(line.estimatedLoss());
        assertTrue(line.text().contains("stack protection not captured"), line.text());
    }

    @Test void singletonProtectionStillSubtractsMostValuableCandidates() {
        var risk = lost().withPrices(Map.of(ITEM, 10L, ITEM + 1, 30L, ITEM + 2, 20L));
        var carried = Map.of(ITEM, 1, ITEM + 1, 1, ITEM + 2, 1);
        assertEquals(30L, risk.estimatedLoss(carried, Map.of(), 1));
        assertEquals(0L, risk.estimatedLoss(carried, Map.of(), 4));
    }

    @Test void overflowAndInvalidValuesCannotWrapToCheapOrNegativeLoss() {
        var risk = lost().withPrices(Map.of(ITEM, Long.MAX_VALUE));
        assertNull(risk.estimatedLoss(Map.of(ITEM, 2), Map.of(), 0));
        assertEquals(WildernessDeathRisk.Reacquire.HARD, risk.judge(ITEM, 2, Map.of()).kind());
        assertEquals(WildernessDeathRisk.Reacquire.HARD,
            lost().withPrices(Map.of(ITEM, 1L)).judge(ITEM, Long.MAX_VALUE / 2 + 1, Map.of(), Long.MAX_VALUE).kind());
        assertNull(lost().withPrices(Map.of(ITEM, -1L)).estimatedLoss(Map.of(ITEM, 1), Map.of(), 0));
        var huge = lost().withPrices(Map.of(ITEM, Long.MAX_VALUE - 20));
        var line = huge.assess(Map.of(ITEM, 1), Map.of()).stream()
            .filter(l -> l.scenario() == WildernessDeathRisk.Scenario.PKED_SKULLED).findFirst().orElseThrow();
        assertEquals(Long.MAX_VALUE - 20, line.estimatedLoss());
        assertFalse(line.text().contains("~-"), line.text());
    }
}
