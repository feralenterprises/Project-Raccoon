package gg.feral.burrow.core;

import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * TPT-FINAL-001 regressions found by the randomized edge simulation (TPT-EDGE-SIM) on the recovery candidate.
 * 1. A max-cash bank plus carried coins must not overflow (BankEvidence, SharedItemOwnership, planner).
 * 2. A two-handed Gear Lab weapon never sits beside a Wiki off-hand shown as owned-but-unmet.
 * 3. A held piece of a strategy-locked set that the account cannot wear is never shown as OWNED.
 */
public final class EdgeRecoveryTest {
    private static final long NOW = 1_765_000_000_000L;

    public static void main(String[] args) {
        gg.feral.burrow.gearlab.TptOptimizerBridge.useGson(new com.google.gson.Gson());
        maxCash();
        twoHandedOffHand();
        lockedSetLevels();
        System.out.println("EdgeRecoveryTest passed");
    }

    private static BankEvidence open(Map<Integer, Integer> bank, Map<Integer, Integer> inv, Map<Integer, Integer> worn) {
        return new BankEvidence(bank, inv, worn, BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT, NOW, true, false);
    }

    private static Map<String, Integer> levels(int combat, int defence) {
        Map<String, Integer> lv = new HashMap<>();
        for (String s : List.of("Agility", "Construction", "Cooking", "Crafting", "Farming", "Firemaking", "Fishing",
                "Fletching", "Herblore", "Hunter", "Mining", "Runecraft", "Sailing", "Slayer", "Smithing", "Thieving",
                "Woodcutting")) lv.put(s, 70);
        for (String s : List.of("Attack", "Strength", "Ranged", "Magic", "Prayer")) lv.put(s, combat);
        lv.put("Hitpoints", Math.max(10, combat));
        lv.put("Defence", defence);
        return lv;
    }

    private static void maxCash() {
        int max = Integer.MAX_VALUE;
        if (ItemQuantities.add(max, 1) != max || ItemQuantities.add(2, 3) != 5 || ItemQuantities.merge(null, 7) != 7)
            throw new AssertionError("Item quantities must saturate at Integer.MAX_VALUE");
        var ev = open(Map.of(995, max, 21024, 1), Map.of(995, 250_000), Map.of(995, 1));
        if (ev.combined().get(995) != max)
            throw new AssertionError("Max-cash bank plus carried coins must combine to the int ceiling, not throw");
        ev.ownershipState();
        var r = SharedItemOwnership.resolve(ev, 995, 1, SharedItemOwnership.Substitution.EXACT_ITEM);
        if (r == null) throw new AssertionError("Coins must resolve");
        var ctx = new AccountContext(levels(99, 99), Map.of());
        int planned = 0;
        for (String boss : List.of("Zulrah", "Vorkath", "Scurrius")) {
            for (String method : TieredOutfitterCatalog.methods(boss)) {
                for (Tier t : Tier.values()) {
                    if (TieredOutfitterCatalog.find(boss, method, t) == null) continue;
                    BestBankPlanner.plan(boss, method, t, ev, ctx, ItemFacts.catalogDerived());
                    planned++;
                }
            }
        }
        if (planned == 0) throw new AssertionError("No max-cash plans exercised");
    }

    private static void twoHandedOffHand() {
        // Armadyl godsword (two-handed) and a Dragon defender the account cannot wear (Defence 45 < 60).
        var ev = open(Map.of(11802, 1, 12954, 1, 995, 1_000_000), Map.of(), Map.of());
        var ctx = new AccountContext(levels(80, 45), Map.of());
        int twoHanded = 0;
        for (String method : TieredOutfitterCatalog.methods("Vardorvis")) {
            for (Tier t : Tier.values()) {
                if (TieredOutfitterCatalog.find("Vardorvis", method, t) == null) continue;
                var p = BestBankPlanner.plan("Vardorvis", method, t, ev, ctx, ItemFacts.catalogDerived());
                var weapon = p.gear().get(4).shown();
                var shield = p.gear().get(6);
                if (weapon == null || weapon.id() != 11802) continue;
                twoHanded++;
                if (shield.shown() != null)
                    throw new AssertionError(method + "/" + t + ": two-handed " + weapon.name() + " shown with off-hand "
                        + shield.shown().name() + " " + shield.status());
                for (String b : p.blockers())
                    if (b.contains("two-handed and cannot be worn"))
                        throw new AssertionError(method + "/" + t + ": contradictory two-handed blocker " + b);
            }
        }
        if (twoHanded == 0) throw new AssertionError("Fixture no longer selects the two-handed weapon");
    }

    private static void lockedSetLevels() {
        // Combat-1 account holding Tumeken's shadow and an Ancestral robe bottom (Magic 75 / Defence 65), with no ring.
        var ev = open(Map.of(27275, 1, 21024, 1), Map.of(), Map.of());
        var ctx = new AccountContext(levels(1, 1), Map.of());
        int locked = 0;
        for (String method : TieredOutfitterCatalog.methods("Zulrah")) {
            for (Tier t : Tier.values()) {
                if (TieredOutfitterCatalog.find("Zulrah", method, t) == null) continue;
                var p = BestBankPlanner.plan("Zulrah", method, t, ev, ctx, ItemFacts.catalogDerived());
                for (var c : p.gear()) {
                    if (c.shown() == null) continue;
                    if (c.shown().id() == 21024 && c.status() == BestBankPlanner.GearStatus.LEVEL_UNMET) locked++;
                    if ((c.shown().id() == 21024 || c.shown().id() == 27275) && c.status() == BestBankPlanner.GearStatus.OWNED)
                        throw new AssertionError(method + "/" + t + ": " + c.shown().name()
                            + " shown OWNED on a combat-1 account: " + c.note());
                }
                if (p.verdict() == BestBankPlanner.Verdict.READY) throw new AssertionError("Combat-1 Zulrah plan must not be READY");
            }
        }
        if (locked == 0) throw new AssertionError("Held Ancestral robe bottom must show its unmet level gate");
    }
}
