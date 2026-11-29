package gg.feral.burrow.core;

import gg.feral.burrow.core.BestBankPlanner.Plan;
import gg.feral.burrow.core.BestBankPlanner.Validity;
import gg.feral.burrow.core.BestBankPlanner.Verdict;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.core.WildernessProtection.DeathScenario;
import gg.feral.burrow.core.WildernessProtection.Fate;
import gg.feral.burrow.deathkeep.DeathKeepCategory;
import gg.feral.burrow.deathkeep.DeathKeepObservation;
import java.util.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static gg.feral.burrow.core.IntelligenceRepairP0JUnitTest.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * FGL-P0-FINAL-VERIFY: the kit's combat-value wish is separate from what the game protects. Synthetic fixtures only;
 * capture fixtures are hand-built observations, not native captures. Not native RuneLite acceptance.
 */
final class FinalVerifyP0JUnitTest {
    static final int DEFENDER = 12954, ANTI_VENOM = 12913, LOW = 0, HIGH = 30;

    @AfterEach void off() { WildernessBestInBankPolicy.disable(); }

    static Plan plan(String boss, Map<Integer, Integer> bank, WildernessDeathRisk risk) {
        WildernessBestInBankPolicy.enable(risk);
        return BestBankPlanner.plan(boss, melee(boss), Tier.RECOMMENDED, ev(bank), ironLevels(), ItemFacts.catalogDerived(), NAMES);
    }
    static Map<Integer, Integer> carried(Plan p) { return WildernessDeathRisk.carried(p, new HashMap<>(NAMES), new ArrayList<>()); }
    static String option(Plan p, String prefix) { return p.options().stream().filter(o -> o.startsWith(prefix)).findFirst().orElse(""); }
    static String check(Plan p, String prefix) { return p.checks().stream().filter(o -> o.startsWith(prefix)).findFirst().orElse(""); }

    /** A hand-built native-style capture: {@code protectedIds} kept, unprotected Fire cape breaks and ordinary items are lost. */
    static DeathKeepObservation capture(String id, boolean skulled, boolean protectItem, int level, int ironman,
                                        Map<Integer, Integer> carried, Collection<Integer> protectedIds) {
        Map<Integer, DeathKeepObservation.Outcome> out = new TreeMap<>();
        carried.forEach((item, q) -> { if (!protectedIds.contains(item))
            out.put(item, new DeathKeepObservation.Outcome(item, q, item == WildernessDeathRisk.FIRE_CAPE
                ? DeathKeepCategory.KEPT_DOWNGRADED : DeathKeepCategory.LOST_OR_DROPPED, null)); });
        return new DeathKeepObservation(id, new DeathKeepObservation.Scenario(skulled, protectItem, true, level), ironman,
            List.copyOf(protectedIds), carried, out, 0, 0);
    }
    static WildernessDeathRisk captured(Map<Integer, Integer> carried, Collection<Integer> protectedIds) {
        return WildernessDeathRisk.fromObservations(List.of(capture("low", false, false, LOW, 1, carried, protectedIds),
            capture("high", false, false, HIGH, 1, carried, protectedIds)));
    }

    // ---------- Death protection: wish versus evidence ----------

    @Test void withoutCapturesOrPricesTheWantedItemsAreUnknownNotProtected() {
        Plan p = plan("Venenatis", ownerShapedBank(1), risk());
        assertEquals(ZOMBIE_AXE, p.gear().get(4).shown().id());
        String line = option(p, "Protection if PKed, not skulled, no Protect Item");
        assertTrue(line.contains("unknown: ") && line.contains("zombie axe"), line);
        assertFalse(line.contains("protected (your captures)"), line);
        String c = check(p, "Protection not verified for");
        assertTrue(c.contains("zombie axe (unknown)") && c.contains("dragon defender (unknown)"), c);
        assertEquals(Validity.PROVISIONAL, p.validity());
        assertTrue(option(p, "Wilderness kit: wants protected zombie axe").length() > 0, "wish, worded as a wish");
        assertTrue(p.options().stream().noneMatch(o -> o.startsWith("Kept (") || o.startsWith("Safe:")), "no guaranteed-safe wording");
    }

    @Test void capturesThatProtectTheWantedItemsVerifyThem() {
        Plan first = plan("Venenatis", ownerShapedBank(1), risk());
        Map<Integer, Integer> carried = carried(first);
        Plan p = plan("Venenatis", ownerShapedBank(1), captured(carried, List.of(ZOMBIE_AXE, DEFENDER, id("barrows gloves"))));
        assertEquals(ZOMBIE_AXE, p.gear().get(4).shown().id());
        assertTrue(option(p, "Protection if").contains("protected (your captures): "), option(p, "Protection if"));
        var report = WildernessProtection.assess(WildernessBestInBankPolicy.risk(), DeathScenario.forKeep(3), carried(p), NAMES);
        for (int id : List.of(ZOMBIE_AXE, DEFENDER, id("barrows gloves"))) assertEquals(Fate.PROTECTED_CAPTURED, report.fate(id), NAMES.get(id));
        assertEquals(Fate.CHANGED_FORM_CAPTURED, report.fate(WildernessDeathRisk.FIRE_CAPE));
        assertEquals("", check(p, "Protection not verified"), p.checks().toString());
        assertTrue(option(p, "Wilderness weapon:").contains("protection: protected (your captures)"), option(p, "Wilderness weapon:"));
    }

    @Test void capturesThatProtectOtherItemsMeanTheWantedWeaponIsNotCarried() {
        Plan first = plan("Venenatis", ownerShapedBank(1), risk());
        Map<Integer, Integer> carried = carried(first);
        // The game (per these captures) keeps the defender, the gloves and the Anti-venom: the axe would be lost.
        Plan p = plan("Venenatis", ownerShapedBank(1), captured(carried, List.of(DEFENDER, id("barrows gloves"), ANTI_VENOM)));
        assertNotEquals(ZOMBIE_AXE, p.gear().get(4).shown() == null ? -1 : p.gear().get(4).shown().id(), "never carried into a captured loss");
        assertEquals(SCEPTRE_L, p.gear().get(4).shown().id(), "the locked sceptre is not lost");
        String note = option(p, "Not carried: zombie axe");
        assertTrue(note.contains("would be lost"), p.options().toString());
        String weapon = option(p, "Wilderness weapon:");
        assertTrue(weapon.contains("Ancient sceptre (l)") && weapon.contains("strongest owned set") && weapon.contains("zombie axe"), weapon);
        assertTrue(weapon.contains("not lost: locked (l)"), weapon);
    }

    @Test void aLowerPriorityItemTakingTheSlotIsWithheldFirst() {
        // Ironman with two pairs of dragon boots: the boots are EASY (spare) so the kit does not want them protected,
        // but the game values them above the axe. The alternative kit leaves the boots out instead of risking the axe.
        var bank = ownerShapedBank(1);
        int boots = id("dragon boots");
        bank.put(boots, 2);
        Map<Integer, Long> prices = new HashMap<>();
        for (int id : bank.keySet()) prices.put(id, 1_000L);
        prices.put(ZOMBIE_AXE, 2_000_000L); prices.put(boots, 9_000_000L);
        var r = risk().withKit(WildernessDeathRisk.DEFAULT_BUDGET, 1).withPrices(prices); // skulled + Protect Item: one slot
        Plan p = plan("Venenatis", bank, r);
        assertEquals(ZOMBIE_AXE, p.gear().get(4).shown().id(), p.options().toString());
        assertNotEquals(boots, p.gear().get(9).shown() == null ? -1 : p.gear().get(9).shown().id(), "boots withheld");
        assertTrue(option(p, "Alternative kit: withheld dragon boots").contains("zombie axe"), p.options().toString());
        assertTrue(option(p, "Protection if PKed, skulled, Protect Item").contains("expected protected by GE value (not captured): zombie axe"),
            option(p, "Protection if"));
        assertTrue(check(p, "Protection not verified").contains("zombie axe (expected protected by GE value (not captured))"), p.checks().toString());
        assertEquals(Validity.PROVISIONAL, p.validity(), "a GE-value expectation is not a verified protection");
    }

    @Test void skulledWithoutProtectItemRisksEverythingExceptLockedItems() {
        var bank = ownerShapedBank(1);
        Map<Integer, Long> prices = new HashMap<>();
        for (int id : bank.keySet()) prices.put(id, 1_000L);
        Plan p = plan("Venenatis", bank, risk().withKit(WildernessDeathRisk.DEFAULT_BUDGET, 0).withPrices(prices));
        assertEquals(SCEPTRE_L, p.gear().get(4).shown().id());
        String line = option(p, "Protection if PKed, skulled, no Protect Item");
        assertTrue(line.contains("not lost: locked (l)") && line.contains("Ancient sceptre (l)"), line);
        assertTrue(line.contains("at risk: not protected") && line.contains("Shark"), "no protected slot when skulled: " + line);
        assertTrue(check(p, "Protection not verified").contains("Ancient sceptre (l) (not lost: locked (l)"), "locked rule is not captured: " + p.checks());
    }

    @Test void protectItemSettingPlansTheFourSlotDeath() {
        Plan p = plan("Venenatis", ownerShapedBank(1), risk().withKit(WildernessDeathRisk.DEFAULT_BUDGET, 4));
        assertTrue(option(p, "Protection if PKed, not skulled, Protect Item").length() > 0, p.options().toString());
        assertEquals(4, DeathScenario.forKeep(4).slots());
        assertEquals(1, DeathScenario.forKeep(1).slots());
        assertEquals(0, DeathScenario.forKeep(0).slots());
        assertEquals(3, DeathScenario.forKeep(2).slots(), "two wanted items still die unskulled with three slots");
    }

    @Test void contradictoryCapturesLeaveProtectionUnknown() {
        Plan first = plan("Venenatis", ownerShapedBank(1), risk());
        Map<Integer, Integer> carried = carried(first);
        List<Integer> a = List.of(ZOMBIE_AXE, DEFENDER, id("barrows gloves")), b = List.of(ANTI_VENOM, SHARK, SUPER_COMBAT4);
        var conflicting = WildernessDeathRisk.fromObservations(List.of(capture("a", false, false, LOW, 1, carried, a),
            capture("b", false, false, LOW, 1, carried, b), capture("c", false, false, HIGH, 1, carried, a)));
        assertFalse(conflicting.table().conflicts().isEmpty(), "fixture must contradict itself");
        Plan p = plan("Venenatis", ownerShapedBank(1), conflicting);
        var report = WildernessProtection.assess(conflicting, DeathScenario.forKeep(3), carried(p), NAMES);
        assertNotEquals(Fate.PROTECTED_CAPTURED, report.fate(ZOMBIE_AXE));
        assertNotEquals(Validity.VERIFIED, p.validity());
    }

    @Test void incompleteCapturesOnOneSideOfLevelTwentyAreNotVerified() {
        Plan first = plan("Venenatis", ownerShapedBank(1), risk());
        Map<Integer, Integer> carried = carried(first);
        var lowOnly = WildernessDeathRisk.fromObservations(List.of(capture("low", false, false, LOW, 1, carried,
            List.of(ZOMBIE_AXE, DEFENDER, id("barrows gloves")))));
        var report = WildernessProtection.assess(lowOnly, DeathScenario.forKeep(3), carried, NAMES);
        // Only one side of level 20 was captured: not enough to call the axe protected.
        assertNotEquals(Fate.PROTECTED_CAPTURED, report.fate(ZOMBIE_AXE));
        assertFalse(report.fate(ZOMBIE_AXE).verified());
        Plan p = plan("Venenatis", ownerShapedBank(1), lowOnly);
        assertTrue(check(p, "Death risk").contains("unknown"), "the uncaptured side stays an open check: " + p.checks());
        assertNotEquals(Validity.VERIFIED, p.validity());
    }

    @Test void aLockedItemCapturedAsLostIsNotTreatedAsSafe() {
        Map<Integer, Integer> carried = Map.of(SCEPTRE_L, 1, SHARK, 10);
        var obs = new DeathKeepObservation("lost", new DeathKeepObservation.Scenario(true, false, true, HIGH), 1, List.of(), carried,
            Map.of(SCEPTRE_L, new DeathKeepObservation.Outcome(SCEPTRE_L, 1, DeathKeepCategory.DELETED, null),
                SHARK, new DeathKeepObservation.Outcome(SHARK, 10, DeathKeepCategory.LOST_OR_DROPPED, null)), 0, 0);
        var r = WildernessDeathRisk.fromObservations(List.of(obs));
        var report = WildernessProtection.assess(r, DeathScenario.forKeep(0), carried, NAMES);
        assertNotEquals(Fate.LOCKED_NOT_LOST, report.fate(SCEPTRE_L));
        assertTrue(report.fate(SCEPTRE_L).atRisk() || report.fate(SCEPTRE_L) == Fate.UNKNOWN);
    }

    @Test void ultimateIronmanIsNeverPredicted() {
        Map<Integer, Integer> carried = Map.of(ZOMBIE_AXE, 1, SHARK, 4);
        var uim = WildernessDeathRisk.fromObservations(List.of(capture("u", false, false, LOW, 2, carried, List.of(ZOMBIE_AXE))))
            .withPrices(Map.of(ZOMBIE_AXE, 2_000_000L, SHARK, 900L));
        var report = WildernessProtection.assess(uim, DeathScenario.forKeep(3), carried, NAMES);
        assertEquals(Fate.UNKNOWN, report.fate(ZOMBIE_AXE));
        assertTrue(report.reasons().get(ZOMBIE_AXE).contains("Ultimate Ironman"));
    }

    @Test void valueRuleOnlyWhenUnambiguous() {
        var r = risk();
        Map<Integer, Integer> carried = new TreeMap<>(Map.of(1, 1, 2, 1, 3, 1, 4, 1, 5, 1));
        Map<Integer, String> n = Map.of();
        var priced = r.withPrices(Map.of(1, 500L, 2, 400L, 3, 300L, 4, 200L, 5, 100L));
        var rep = WildernessProtection.assess(priced, DeathScenario.forKeep(3), carried, n);
        assertEquals(List.of(1, 2, 3), rep.with(Fate.EXPECTED_PROTECTED_BY_VALUE));
        assertEquals(List.of(4, 5), rep.with(Fate.AT_RISK_BY_VALUE));
        var tied = r.withPrices(Map.of(1, 500L, 2, 400L, 3, 300L, 4, 300L, 5, 100L));
        var t = WildernessProtection.assess(tied, DeathScenario.forKeep(3), carried, n);
        assertEquals(Fate.UNKNOWN, t.fate(3)); assertEquals(Fate.UNKNOWN, t.fate(4));
        assertEquals(Fate.EXPECTED_PROTECTED_BY_VALUE, t.fate(1));
        var missing = r.withPrices(Map.of(1, 500L, 2, 400L, 3, 300L, 4, 200L));
        assertEquals(Fate.UNKNOWN, WildernessProtection.assess(missing, DeathScenario.forKeep(3), carried, n).fate(1), "an unpriced item could out-value anything");
        Map<Integer, Integer> stack = new TreeMap<>(Map.of(1, 1, 2, 1, 3, 1, 4, 50));
        var st = WildernessProtection.assess(r.withPrices(Map.of(1, 500L, 2, 400L, 3, 300L, 4, 450L)), DeathScenario.forKeep(3), stack, n);
        assertEquals(Fate.UNKNOWN, st.fate(2), "a competing stack makes the order unknown");
    }

    // ---------- DPS comparisons inside one kit ----------

    @Test void weaponComparisonUsesTheFinalKitNotTheUnrestrictedSet() {
        Plan p = plan("Venenatis", ownerShapedBank(1), risk());
        String w = option(p, "Wilderness weapon:");
        assertTrue(w.startsWith("Wilderness weapon: zombie axe, ") && w.contains(" DPS in this kit"), w);
        assertTrue(w.contains("next feasible in the same kit: Ancient sceptre (l)"), w);
        assertTrue(w.contains("unrestricted full bank: ") && w.contains("(not a Wilderness kit)"), w);
        // The in-kit figure is the plan's own Feral Gear Lab result line.
        String result = option(p, "Selected: zombie axe, ");
        String kitDps = w.substring("Wilderness weapon: zombie axe, ".length(), w.indexOf(" DPS in this kit"));
        assertTrue(result.startsWith("Selected: zombie axe, " + kitDps + " DPS"), result + " vs " + w);
        double inKit = Double.parseDouble(kitDps);
        double full = Double.parseDouble(w.substring(w.indexOf("unrestricted full bank: ") + 24, w.indexOf(" DPS (not a Wilderness kit)")));
        assertTrue(full > inKit, "restricted kit is weaker than the unrestricted set and labelled as such");
    }

    @Test void spindelMeleeWithBothWeaponsPicksTheAxeInKit() {
        Plan p = plan("Spindel", ownerShapedBank(1), risk());
        assertEquals(ZOMBIE_AXE, p.gear().get(4).shown().id());
        assertTrue(option(p, "Wilderness weapon:").contains("next feasible in the same kit: Ancient sceptre (l)"), option(p, "Wilderness weapon:"));
    }

    @Test void callistoKitChoosesProtectedItemsInsideTheKitNotByFullSetRemoval() {
        // Removing the axe from the FULL set costs little (the sceptre substitutes), but inside the restricted kit it is
        // the item that matters most. Greedy in-kit selection must want it protected and wear it.
        Plan p = plan("Callisto", ownerShapedBank(1), risk());
        assertEquals(ZOMBIE_AXE, p.gear().get(4).shown().id(), p.options().toString());
        String kit = option(p, "Wilderness kit: wants protected");
        assertTrue(kit.startsWith("Wilderness kit: wants protected zombie axe (+") && kit.contains("DPS to the kit"), kit);
        String w = option(p, "Wilderness weapon: zombie axe");
        double inKit = Double.parseDouble(w.substring("Wilderness weapon: zombie axe, ".length(), w.indexOf(" DPS in this kit")));
        int at = w.indexOf("next feasible in the same kit: Ancient sceptre (l), ") + "next feasible in the same kit: Ancient sceptre (l), ".length();
        assertTrue(at > 60, w);
        double alt = Double.parseDouble(w.substring(at, w.indexOf(" DPS (", at)));
        assertTrue(inKit > alt, w);
    }

    @Test void noZombieAxeFallsBackToTheLockedSceptreAndSaysSo() {
        Plan p = plan("Venenatis", ownerShapedBank(0), risk());
        assertEquals(SCEPTRE_L, p.gear().get(4).shown().id());
        assertTrue(option(p, "Wilderness weapon: Ancient sceptre (l)").length() > 0, p.options().toString());
    }

    // ---------- Equipment completeness ----------

    @Test void everyEmptySlotIsExplainedAndNothingUnownedIsShownOwned() {
        var bank = ownerShapedBank(1);
        Plan p = plan("Venenatis", bank, risk());
        String empty = option(p, "Empty slots in this kit");
        for (String slot : List.of("Head: helm of neitiznot withheld", "Body: fighter torso withheld"))
            assertTrue(empty.contains(slot), empty);
        assertTrue(empty.contains("replacement route unverified"), "reacquisition reason, not a protection claim: " + empty);
        assertTrue(empty.contains("no compatible addition at the chosen DPS"), empty);
        for (var c : p.gear())
            if (c.shown() != null && c.status().physicallyOwned()) assertTrue(bank.containsKey(c.shown().id()), c.shown().name());
    }

    // ---------- Validity outcomes stay tied to the verdict ----------

    @Test void validityOutcomesKeepTheirMeanings() {
        // OFF: Wilderness Best in Bank not lifted.
        WildernessBestInBankPolicy.disable();
        Plan off = BestBankPlanner.plan("Venenatis", melee("Venenatis"), Tier.RECOMMENDED, ev(ownerShapedBank(1)), ironLevels(), ItemFacts.catalogDerived(), NAMES);
        assertEquals(Verdict.NOT_AVAILABLE_WILDERNESS, off.verdict()); assertEquals(Validity.OFF, off.validity());
        // UNKNOWN: no bank evidence.
        Plan unknown = BestBankPlanner.plan("Giant Mole", TieredOutfitterCatalog.methods("Giant Mole").get(0), Tier.RECOMMENDED, null, ironLevels(), ItemFacts.catalogDerived(), NAMES);
        assertEquals(Verdict.UNKNOWN, unknown.verdict()); assertEquals(Validity.UNKNOWN, unknown.validity());
        // INVALID: an empty bank cannot satisfy a Melee plan.
        Plan invalid = BestBankPlanner.plan("Giant Mole", melee("Giant Mole"), Tier.RECOMMENDED, ev(Map.of(SHARK, 1)), ironLevels(), ItemFacts.catalogDerived(), NAMES);
        assertEquals(Verdict.NOT_READY, invalid.verdict()); assertEquals(Validity.INVALID, invalid.validity());
        assertFalse(invalid.blockers().isEmpty());
        // PROVISIONAL: the Wilderness kit with unknown deaths.
        assertEquals(Validity.PROVISIONAL, plan("Venenatis", ownerShapedBank(1), risk()).validity());
        // VERIFIED is only ever READY with no checks or blockers (simulation invariant VERIFIED_WITH_ISSUES).
        for (Verdict v : Verdict.values()) {
            var p = new Plan("x", "y", Tier.RECOMMENDED, Tier.RECOMMENDED, v, rawMaxDps(ownerShapedBank(1)).gear(),
                rawMaxDps(ownerShapedBank(1)).inventory(), List.of(), List.of(), List.of(), 0, 28, List.of(), "", null, List.of(), List.of(), List.of());
            assertEquals(v == Verdict.READY, p.validity() == Validity.VERIFIED, v.toString());
            assertEquals(v == Verdict.NOT_READY, p.validity() == Validity.INVALID, v.toString());
        }
    }

    // ---------- Performance: no identical optimizer run twice in one plan ----------

    @Test void oneMemoNeverRunsTheSameStockTwice() {
        var bank = ownerShapedBank(1);
        WildernessBestInBankPolicy.enable(risk());
        var memo = new WildernessCombatValue.Memo("Venenatis", melee("Venenatis"), Tier.RECOMMENDED, ironLevels(), NAMES,
            OwnedGearStats.Focus.MATCH, null, AttackType.ANY_MELEE, CombatAssumptions.DEFAULT);
        var first = memo.select(ev(bank));
        int after = memo.runs;
        assertSame(first, memo.select(ev(bank)), "equal stock, same selection object");
        assertEquals(after, memo.runs);
        memo.select(WildernessCombatValue.without(ev(bank), List.of(ZOMBIE_AXE)));
        assertEquals(after + 1, memo.runs);
    }
}
