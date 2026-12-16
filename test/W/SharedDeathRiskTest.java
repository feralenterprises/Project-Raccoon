package gg.feral.burrow.core;

import com.feralenterprises.raccoon.playtest.r02.shared.pvp.PvpMode;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.RiskPreview;
import java.util.Map;
import net.runelite.api.gameval.ItemID;

public final class SharedDeathRiskTest {
    public static void main(String[] args) {
        int top = ItemID.ELITE_VOID_KNIGHT_TOP_TROUVER;
        Map<Integer, String> names = Map.of(top, "Elite void top (l)");
        WildernessDeathRisk model = WildernessDeathRisk.standardRules();
        var scenario = WildernessDeathRisk.Scenario.PKED_SKULLED;
        check(model.assessPvp(scenario, Map.of(top, 1), names, 20).estimatedLoss(), 250_000L);
        check(model.assessPvp(scenario, Map.of(top, 1), names, 21).estimatedLoss(), 500_000L);
        check(model.assessPvp(scenario, Map.of(top, 1), names, null).estimatedLoss(), null);
        check(model.assessPvp(WildernessDeathRisk.Scenario.PKED_SKULLED_PROTECT, Map.of(top, 1), names, 21).estimatedLoss(), null);
        check(model.assessPvp(scenario, Map.of(24416, 1), Map.of(), 21).estimatedLoss(), null);
        int unsupported = ItemID.TZHAAR_CAPE_FIRE_TROUVER;
        check(model.withPrices(Map.of(unsupported, 1L)).assessPvp(scenario, Map.of(unsupported, 1),
            Map.of(unsupported, "Fire cape (l)"), 21).estimatedLoss(), null);
        var view = RiskPreview.assess(Map.of(top, 1L), Map.of(), names, true, false, PvpMode.WILDERNESS, 21, model);
        var current = view.lines.stream().filter(line -> line.current).findFirst().orElseThrow();
        check(current.risk, 500_000L);
        check(current.keptIds.size(), 0);
        System.out.println("SharedDeathRiskTest passed");
    }

    private static void check(Object actual, Object expected) {
        if (!java.util.Objects.equals(actual, expected))
            throw new AssertionError("Expected " + expected + " but saw " + actual);
    }
}
