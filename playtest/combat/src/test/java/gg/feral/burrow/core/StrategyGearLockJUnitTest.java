package gg.feral.burrow.core;

import gg.feral.burrow.core.BestBankPlanner.GearStatus;
import gg.feral.burrow.core.BestBankPlanner.Plan;
import gg.feral.burrow.core.BestBankPlanner.Verdict;
import gg.feral.burrow.core.StrategyGearLock.Kind;
import gg.feral.burrow.core.StrategyGearLock.Requirement;
import gg.feral.burrow.core.StrategyGearLock.Rule;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.gearlab.calc.SlotLock;
import gg.feral.burrow.gearlab.data.Slot;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Synthetic strategy locks. Item maps are not a player bank. */
class StrategyGearLockJUnitTest {
    private static final String MOLE = "Giant Mole";
    private static final String DHAROK = "Melee · Dharok risk";
    private static final String STANDARD = "Melee and prayer budget";
    private static final int SCYTHE = 22325;
    private static final int FIRE_CAPE = 6570;
    private static final int DEFENDER = 12954;
    private static final int SCIMITAR = 1333;

    private static BankEvidence live(Map<Integer, Integer> bank, Map<Integer, Integer> inventory, Map<Integer, Integer> worn) {
        return new BankEvidence(bank, inventory, worn, BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT, 1L, true, false);
    }

    private static Map<Integer, Integer> set() {
        Map<Integer, Integer> own = new HashMap<>();
        own.put(StrategyGearLock.DHAROK_HELM, 1);
        own.put(StrategyGearLock.DHAROK_AXE, 1);
        own.put(StrategyGearLock.DHAROK_BODY, 1);
        own.put(StrategyGearLock.DHAROK_LEGS, 1);
        own.put(952, 1); // Public Mole entry
        own.put(4550, 1); // Observed lit lantern; no assumed permanent fire
        return own;
    }

    private static Plan plan(String method, BankEvidence evidence) {
        return BestBankPlanner.plan(MOLE, method, Tier.RECOMMENDED, evidence, BestBankPlannerJUnitTest.MAX, ItemFacts.catalogDerived());
    }

    private static int shown(Plan plan, int slot) {
        var cell = plan.gear().get(slot);
        return cell.shown() == null ? -1 : cell.shown().id();
    }

    @Test void rulesCanExpressAWeaponAndShieldWithoutUsingGiantMole() {
        var rule = new Rule("Example", "Shield method", List.of(
            new Requirement(Kind.WEAPON, SlotCriticality.WEAPON, SCIMITAR, "Rune scimitar"),
            new Requirement(Kind.SHIELD, SlotCriticality.SHIELD, 1201, "Rune kiteshield"),
            new Requirement(Kind.AMMO, SlotCriticality.AMMO, 892, "Rune arrow"),
            new Requirement(Kind.UTILITY, 1, 952, "Spade")),
            "Example warning");
        var missing = StrategyGearLock.assess(rule, Map.of(SCIMITAR, 1));
        assertFalse(missing.complete());
        assertTrue(missing.missingText().contains("Rune kiteshield"));
        assertTrue(missing.locks().isEmpty());
        var ready = StrategyGearLock.assess(rule, Map.of(SCIMITAR, 1, 1201, 1, 892, 50, 952, 1));
        assertTrue(ready.complete());
        assertEquals(SlotLock.Kind.ITEM, ready.locks().get(Slot.WEAPON).getKind());
        assertEquals(SCIMITAR, ready.locks().get(Slot.WEAPON).getItemId());
    }

    @Test void zulrahAcceptsSufferingAndStillRequiresOneRing() {
        var rule = StrategyGearLock.match("Zulrah", "Ranged-only").orElseThrow();
        var missing = StrategyGearLock.assess(rule, Map.of(385, 1));
        assertFalse(missing.complete());
        assertTrue(missing.missingText().toLowerCase(java.util.Locale.ROOT).contains("recoil"));
        var recoil = StrategyGearLock.assess(rule, Map.of(StrategyGearLock.RING_OF_RECOIL, 1));
        assertTrue(recoil.complete());
        assertEquals(StrategyGearLock.RING_OF_RECOIL, recoil.locks().get(Slot.RING).getItemId());
        var suffering = StrategyGearLock.assess(rule, Map.of(StrategyGearLock.RING_OF_SUFFERING_RI, 1));
        assertTrue(suffering.complete());
        assertEquals(StrategyGearLock.RING_OF_SUFFERING_RI, suffering.locks().get(Slot.RING).getItemId());
        assertTrue(StrategyGearLock.find("Zulrah", "Ranged-only", Tier.RECOMMENDED) == null,
            "the recoil lock must not replace Zulrah's ranged profile");
    }

    @Test void vetionSalveLockAcceptsTheImbuedAmulet() {
        var rule = StrategyGearLock.match("Vet'ion", "Wiki · Melee").orElseThrow();
        assertFalse(StrategyGearLock.assess(rule, Map.of(6585, 1)).complete());
        var imbued = StrategyGearLock.assess(rule, Map.of(StrategyGearLock.SALVE_EI, 1));
        assertTrue(imbued.complete());
        assertEquals(StrategyGearLock.SALVE_EI, imbued.locks().get(Slot.NECK).getItemId());
    }

    @Test void standardMoleMeleeIsNotSetLocked() {
        assertTrue(StrategyGearLock.match(MOLE, STANDARD).isEmpty());
        assertFalse(StyleMethodPicker.isProvisional(MOLE, DHAROK, Tier.RECOMMENDED));
        assertEquals(STANDARD, StyleMethodPicker.choose(MOLE, CombatStyle.MELEE, "", Tier.RECOMMENDED).method());
        Plan melee = plan(STANDARD, live(Map.of(SCIMITAR, 1, 385, 4), Map.of(), Map.of()));
        assertEquals(SCIMITAR, shown(melee, 4));
        assertTrue(melee.blockers().stream().noneMatch(blocker -> blocker.startsWith("Strategy lock:")));
    }

    @Test void completeDharokSetStaysLockedAndFlexibleSlotsStayOwned() {
        Map<Integer, Integer> own = set();
        own.put(SCYTHE, 1);
        own.put(FIRE_CAPE, 1);
        own.put(DEFENDER, 1);
        Plan result = plan(DHAROK, live(own, Map.of(), Map.of()));
        assertEquals(StrategyGearLock.DHAROK_AXE, shown(result, 4), result.blockers().toString());
        assertNotEquals(SCYTHE, shown(result, 4));
        assertEquals(StrategyGearLock.DHAROK_HELM, shown(result, 0));
        assertEquals(StrategyGearLock.DHAROK_BODY, shown(result, 5));
        assertEquals(StrategyGearLock.DHAROK_LEGS, shown(result, 7));
        assertNotEquals(DEFENDER, shown(result, 6));
        assertTrue(result.gear().get(4).status().physicallyOwned());
        assertTrue(result.checks().stream().anyMatch(check -> check.contains("does not change your Hitpoints")));
        assertNotEquals(Verdict.NOT_READY, result.verdict(), result.blockers().toString());
        assertEquals(FIRE_CAPE, shown(result, 1), "owned fire cape is a flexible slot and must not be dropped for the locked set");
    }

    @Test void incompleteOrAbsentDharokSetIsNotAValidMethod() {
        Map<Integer, Integer> three = set();
        three.remove(StrategyGearLock.DHAROK_AXE);
        three.put(SCYTHE, 1);
        Plan partial = plan(DHAROK, live(three, Map.of(), Map.of()));
        assertEquals(Verdict.NOT_READY, partial.verdict());
        assertTrue(partial.blockers().stream().anyMatch(blocker -> blocker.contains("Dharok's greataxe")));
        assertNotEquals(SCYTHE, shown(partial, 4));
        assertEquals(GearStatus.NOT_OBSERVED, partial.gear().get(4).status());
        assertEquals(GearStatus.OWNED, partial.gear().get(0).status());

        Plan none = plan(DHAROK, live(Map.of(SCYTHE, 1, FIRE_CAPE, 1), Map.of(), Map.of()));
        assertEquals(Verdict.NOT_READY, none.verdict());
        String missing = String.join(" ", none.blockers());
        assertTrue(missing.contains("Dharok's helm") && missing.contains("Dharok's greataxe")
            && missing.contains("Dharok's platebody") && missing.contains("Dharok's platelegs"));
        assertTrue(none.gear().stream().noneMatch(cell -> cell.shown() != null && cell.shown().id() == SCYTHE));
        assertTrue(none.checks().stream().anyMatch(check -> check.contains("does not change your Hitpoints")));
    }

    @Test void carriedPiecesCountAndMissingEvidenceDoesNotLockTheSet() {
        BankEvidence split = live(
            Map.of(StrategyGearLock.DHAROK_HELM, 1, StrategyGearLock.DHAROK_BODY, 1, 952, 1, 4550, 1),
            Map.of(StrategyGearLock.DHAROK_LEGS, 1),
            Map.of(StrategyGearLock.DHAROK_AXE, 1));
        Plan carried = plan(DHAROK, split);
        assertEquals(StrategyGearLock.DHAROK_AXE, shown(carried, 4), carried.blockers().toString());
        assertNotEquals(Verdict.NOT_READY, carried.verdict(), carried.blockers().toString());

        assertEquals(Verdict.UNKNOWN, plan(DHAROK, null).verdict());
        BankEvidence stale = live(set(), Map.of(), Map.of()).markStale();
        Plan stalePlan = plan(DHAROK, stale);
        assertNotEquals(Verdict.READY, stalePlan.verdict());
        assertTrue(stalePlan.trust().startsWith("STALE"));
    }

    @Test void existingGuthanHybridLockStillRequiresTheSet() {
        Plan missing = BestBankPlanner.plan("Dagannoth Kings", "Rex safespot with Guthan healing switch", Tier.RECOMMENDED,
            live(Map.of(1333, 1), Map.of(), Map.of()), BestBankPlannerJUnitTest.MAX, ItemFacts.catalogDerived());
        assertTrue(missing.blockers().stream().anyMatch(blocker -> blocker.toLowerCase().contains("guthan")),
            missing.blockers().toString());
    }

    @Test void controlBossesDoNotGainTheDharokLock() {
        for (String boss : List.of("Scurrius", "Vorkath", "Zulrah", "Kree'arra", "General Graardor")) {
            var first = StrategyGearLock.match(boss, TieredOutfitterCatalog.methods(boss).get(0));
            assertTrue(first.map(rule -> rule.required().stream().noneMatch(req -> req.name().contains("Dharok"))).orElse(true), boss);
            String method = TieredOutfitterCatalog.methods(boss).stream()
                .filter(name -> !StyleMethodPicker.isProvisional(boss, name, Tier.RECOMMENDED))
                .filter(name -> TieredOutfitterCatalog.find(boss, name, Tier.RECOMMENDED) != null)
                .findFirst().orElseThrow();
            Plan result = BestBankPlanner.plan(boss, method, Tier.RECOMMENDED,
                live(Map.of(SCIMITAR, 1, 385, 2), Map.of(), Map.of()), BestBankPlannerJUnitTest.MAX, ItemFacts.catalogDerived());
            assertTrue(result.blockers().stream().noneMatch(blocker -> blocker.contains("Dharok")), boss + " " + result.blockers());
        }
    }
}
