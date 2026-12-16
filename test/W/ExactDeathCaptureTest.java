package gg.feral.burrow.core;

import com.feralenterprises.raccoon.playtest.r02.shared.pvp.PvpMode;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.RiskPreview;
import gg.feral.burrow.deathkeep.DeathKeepCategory;
import gg.feral.burrow.deathkeep.DeathKeepModel;
import gg.feral.burrow.deathkeep.DeathKeepObservation;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** A native capture of exactly this kit and scenario is its own answer. All items and values are synthetic. */
public final class ExactDeathCaptureTest {
    private static final int RING = 900001, LOCKED = 900002, BOOTS = 900003, CHARM = 900004;
    private static final Map<Integer, Integer> KIT = Map.of(RING, 1, LOCKED, 1, BOOTS, 1, CHARM, 1);

    public static void main(String[] args) {
        // An item kept by rule leaves both the protection ranking and the guide-risk equation undetermined.
        var skulled = capture("a", true, KIT, List.of(), Map.of(RING, DeathKeepCategory.LOST_OR_DROPPED,
            LOCKED, DeathKeepCategory.KEPT_DOWNGRADED, BOOTS, DeathKeepCategory.LOST_OR_DROPPED, CHARM, DeathKeepCategory.GRAVE), 700);
        var unskulled = capture("b", false, KIT, List.of(RING, BOOTS, CHARM), Map.of(LOCKED, DeathKeepCategory.KEPT_DOWNGRADED), 0);
        var model = WildernessDeathRisk.fromObservations(List.of(skulled, unskulled));
        for (var native_ : List.of(skulled, unskulled)) {
            var p = DeathKeepModel.predict(model.table(), native_.scenario(), 1, KIT);
            check(DeathKeepModel.mismatches(p, native_, true), List.of());
        }

        var view = RiskPreview.assess(asLong(KIT), Map.of(), Map.of(), true, false, PvpMode.WILDERNESS, 5, model);
        var current = view.lines.stream().filter(line -> line.current).findFirst().orElseThrow();
        check(current.risk, null); // Native guide risk alone omits an unverified repair fee.
        check(current.keptIds, List.of(LOCKED));
        check(current.text.contains("repair fee unverified"), true);

        // The headline includes reviewed repairs from exact captured fates, without double-counting native guide risk.
        int eliteTop = net.runelite.api.gameval.ItemID.ELITE_VOID_KNIGHT_TOP_TROUVER;
        Map<Integer, Integer> reviewedKit = Map.of(eliteTop, 1, RING, 1);
        var reviewedCapture = capture("reviewed", true, reviewedKit, List.of(),
            Map.of(eliteTop, DeathKeepCategory.KEPT_DOWNGRADED, RING, DeathKeepCategory.LOST_OR_DROPPED), 700);
        var reviewed = WildernessDeathRisk.fromObservations(List.of(reviewedCapture));
        var reviewedView = RiskPreview.assess(asLong(reviewedKit), Map.of(RING, 700L), Map.of(), true, false,
            PvpMode.WILDERNESS, 5, reviewed);
        var reviewedLine = reviewedView.lines.stream().filter(line -> line.current).findFirst().orElseThrow();
        check(reviewedLine.risk, 250_700L);
        check(reviewedLine.text.contains("250k gp repair"), true);
        // No price observation for the lost item: don't present a lower bound as the total.
        var noPrice = RiskPreview.assess(asLong(reviewedKit), Map.of(), Map.of(), true, false,
            PvpMode.WILDERNESS, 5, reviewed);
        check(noPrice.lines.stream().filter(line -> line.current).findFirst().orElseThrow().risk, null);

        // Not evidence for another depth, another kit, an unknown account type or an uncaptured toggle.
        partial(model, new DeathKeepObservation.Scenario(true, false, true, 21), 1, KIT);
        partial(model, new DeathKeepObservation.Scenario(true, true, true, 5), 1, KIT);
        partial(model, skulled.scenario(), null, KIT);
        Map<Integer, Integer> other = new TreeMap<>(KIT);
        other.put(900005, 1);
        partial(model, skulled.scenario(), 1, other);

        // Captures that disagree, and protected stacks, never become an answer.
        var disagrees = capture("c", true, KIT, List.of(), Map.of(RING, DeathKeepCategory.LOST_OR_DROPPED,
            LOCKED, DeathKeepCategory.KEPT_DOWNGRADED, BOOTS, DeathKeepCategory.LOST_OR_DROPPED, CHARM, DeathKeepCategory.GRAVE), 701);
        partial(WildernessDeathRisk.fromObservations(List.of(skulled, disagrees)), skulled.scenario(), 1, KIT);
        partial(WildernessDeathRisk.fromObservations(List.of(skulled, disagrees, skulled)), skulled.scenario(), 1, KIT);
        Map<Integer, Integer> stack = Map.of(RING, 5, LOCKED, 1);
        var stacked = capture("d", false, stack, List.of(RING), Map.of(LOCKED, DeathKeepCategory.KEPT_DOWNGRADED), 0);
        partial(WildernessDeathRisk.fromObservations(List.of(stacked)), stacked.scenario(), 1, stack);
        System.out.println("ExactDeathCaptureTest passed");
    }

    private static DeathKeepObservation capture(String id, boolean skulled, Map<Integer, Integer> kit, List<Integer> kept,
            Map<Integer, DeathKeepCategory> fates, long risk) {
        Map<Integer, DeathKeepObservation.Outcome> outcomes = new TreeMap<>();
        fates.forEach((item, fate) -> outcomes.put(item, new DeathKeepObservation.Outcome(item, kit.get(item), fate,
            fate == DeathKeepCategory.GRAVE ? 0L : null)));
        return new DeathKeepObservation(id, new DeathKeepObservation.Scenario(skulled, false, true, 0), 1, kept, kit, outcomes, 0, risk);
    }

    private static void partial(WildernessDeathRisk model, DeathKeepObservation.Scenario scenario, Integer ironman, Map<Integer, Integer> kit) {
        check(DeathKeepModel.predict(model.table(), scenario, ironman, kit).status(), DeathKeepModel.Status.PARTIAL);
    }

    private static Map<Integer, Long> asLong(Map<Integer, Integer> kit) {
        Map<Integer, Long> out = new TreeMap<>();
        kit.forEach((item, count) -> out.put(item, (long) count));
        return out;
    }

    private static void check(Object actual, Object expected) {
        if (!java.util.Objects.equals(actual, expected)) throw new AssertionError("Expected " + expected + " but saw " + actual);
    }
}
