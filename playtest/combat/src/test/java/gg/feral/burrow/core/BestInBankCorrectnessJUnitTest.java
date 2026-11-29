package gg.feral.burrow.core;

import gg.feral.burrow.bib.AmmoRules;
import gg.feral.burrow.bib.SlayerTask;
import gg.feral.burrow.core.BestBankPlanner.Plan;
import gg.feral.burrow.core.BestBankPlanner.Verdict;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.gearlab.TptOptimizerBridge;
import gg.feral.burrow.gearlab.calc.FillMode;
import gg.feral.burrow.gearlab.data.CombatClass;
import gg.feral.burrow.gearlab.data.Slot;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * FERAL Mission 03 — account-aware Best in Bank correctness.
 *
 * <p>Synthetic bank fixtures only. These prove ownership counting, ammunition legality, method
 * constraints, boots selection, and optimizer fallbacks. They are not native RuneLite acceptance.
 */
final class BestInBankCorrectnessJUnitTest {
    static final AccountContext MAX = BestBankPlannerJUnitTest.MAX;
    static final int BRIMSTONE = 22951;
    static final int BLOODBARK = 25410;

    static int id(String name, Slot slot) {
        for (var g : TptOptimizerBridge.gameData().getItems(slot))
            if (g.getName().equalsIgnoreCase(name)) return g.getId();
        throw new AssertionError("catalogue missing " + name + " in " + slot);
    }

    static void own(Map<Integer, Integer> bank, String name, Slot slot) {
        bank.put(id(name, slot), 1);
    }

    static void ownL(Map<Integer, Long> holdings, String name, Slot slot, long qty) {
        holdings.put(id(name, slot), qty);
    }

    static Plan krakenMagic(Map<Integer, Integer> bank) {
        return BestBankPlanner.plan("Kraken", "Wiki · Magic", Tier.RECOMMENDED,
            BestBankPlannerJUnitTest.bank(bank), MAX, ItemFacts.catalogDerived());
    }

    static Map<Integer, Integer> richMagicBank() {
        Map<Integer, Integer> bank = new HashMap<>();
        own(bank, "ahrim's hood", Slot.HEAD);
        own(bank, "ahrim's robetop", Slot.BODY);
        own(bank, "ahrim's robeskirt", Slot.LEGS);
        own(bank, "imbued zamorak cape", Slot.CAPE);
        own(bank, "occult necklace", Slot.NECK);
        own(bank, "tormented bracelet", Slot.HANDS);
        own(bank, "seers ring (i)", Slot.RING);
        own(bank, "bloodbark boots", Slot.FEET);
        own(bank, "boots of brimstone", Slot.FEET);
        own(bank, "mage's book", Slot.SHIELD);
        own(bank, "trident of the seas (full)", Slot.WEAPON);
        return bank;
    }

    // ---------- ownership ----------

    @Test void closedBankPlusLiveCarriedDoesNotDoubleCount() {
        int trident = id("trident of the seas (full)", Slot.WEAPON);
        var closed = new BankEvidence(Map.of(trident, 1), Map.of(), Map.of(),
            BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT, 1000L, false, false, 0L, true);
        var live = closed.withLiveCarried(Map.of(), Map.of(trident, 1), 2000L);
        assertEquals(1, live.combined().get(trident).intValue());
        var res = SharedItemOwnership.resolve(live, trident, 1, SharedItemOwnership.Substitution.EXACT_ITEM);
        assertEquals(1, res.ownedExactQuantity());
        assertTrue(res.satisfies());
    }

    @Test void openBankSumsDistinctBankAndCarriedStacks() {
        int knife = id("rune knife", Slot.WEAPON);
        var open = new BankEvidence(Map.of(knife, 100), Map.of(knife, 50), Map.of(),
            BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT, 1L, true, false);
        assertEquals(150, open.combined().get(knife).intValue());
    }

    @Test void historicalAbsenceIsUnverifiedNotConfirmedMissing() {
        int trident = id("trident of the seas (full)", Slot.WEAPON);
        var hist = BankEvidence.fromHistoricalBankMemory(
            new PathfinderAccountArchive.BankMemory(1000L, Map.of(), true), 2000L);
        var res = SharedItemOwnership.resolve(hist, trident, 1, SharedItemOwnership.Substitution.EXACT_ITEM);
        assertEquals(SharedItemOwnership.Verdict.UNVERIFIED, res.verdict());
    }

    @Test void verifiedEmptyBankIsConfirmedAbsence() {
        int trident = id("trident of the seas (full)", Slot.WEAPON);
        var empty = new BankEvidence(Map.of(), Map.of(), Map.of(),
            BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT, 1L, true, false);
        var res = SharedItemOwnership.resolve(empty, trident, 1, SharedItemOwnership.Substitution.EXACT_ITEM);
        assertEquals(SharedItemOwnership.Verdict.UNAVAILABLE, res.verdict());
    }

    @Test void closedBankSnapshotStillPlans() {
        var bank = richMagicBank();
        var open = BestBankPlannerJUnitTest.bank(bank);
        var closed = open.closed();
        assertFalse(closed.bankStillOpen());
        assertTrue(closed.planningInput());
        var a = krakenMagic(bank);
        var b = BestBankPlanner.plan("Kraken", "Wiki · Magic", Tier.RECOMMENDED, closed, MAX, ItemFacts.catalogDerived());
        assertEquals(a.gear().get(4).shown().id(), b.gear().get(4).shown().id());
        assertEquals(a.gear().get(9).shown().id(), b.gear().get(9).shown().id());
    }

    // ---------- ammunition / thrown weapons ----------

    @Test void runeKnifeDoesNotRequireAmmoSlot() {
        assertEquals(AmmoRules.Status.NOT_REQUIRED, AmmoRules.check("Rune knife", null));
        assertEquals(AmmoRules.Status.NOT_REQUIRED, AmmoRules.check("Rune knife (p++)", null));
        assertEquals(AmmoRules.Status.NOT_REQUIRED, AmmoRules.check("Rune knife", "Rada's blessing 4"));
    }

    @Test void runeKnifeRejectsArrowsInAmmoSlot() {
        assertEquals(AmmoRules.Status.WRONG_TYPE, AmmoRules.check("Rune knife", "Dragon arrow"));
        assertEquals(AmmoRules.Status.WRONG_TYPE, AmmoRules.check("Dragon dart", "Rune arrow"));
        assertEquals(AmmoRules.Status.WRONG_TYPE, AmmoRules.check("Toxic blowpipe", "Dragon arrow"));
    }

    @Test void thrownWeaponTripTakesTheWholeStack() {
        int knives = id("rune knife", Slot.WEAPON);
        Map<Integer, Integer> ranged = new HashMap<>();
        ranged.put(knives, 650);
        own(ranged, "black d'hide body", Slot.BODY);
        own(ranged, "black d'hide chaps", Slot.LEGS);
        own(ranged, "black d'hide vambraces", Slot.HANDS);
        own(ranged, "coif", Slot.HEAD);
        own(ranged, "ava's accumulator", Slot.CAPE);
        own(ranged, "amulet of glory", Slot.NECK);
        own(ranged, "snakeskin boots", Slot.FEET);
        own(ranged, "archers ring", Slot.RING);
        String method = TieredOutfitterCatalog.methods("Kree'arra").stream()
            .filter(m -> m.toLowerCase().contains("rang")).findFirst()
            .orElse(TieredOutfitterCatalog.methods("Kree'arra").get(0));
        var p = BestBankPlanner.plan("Kree'arra", method, Tier.ENTRY,
            BestBankPlannerJUnitTest.bank(ranged), MAX, ItemFacts.catalogDerived());
        var weapon = p.gear().get(4).shown();
        if (weapon != null && FeralGearLabBestBank.thrownWeapon(weapon.name()))
            assertEquals(650, weapon.amount(), weapon.name());
    }

    // ---------- two-handed / shield ----------

    @Test void twoHandedWeaponNeverKeepsAShield() {
        Map<Integer, Long> h = new TreeMap<>();
        ownL(h, "bandos godsword", Slot.WEAPON, 1L);
        ownL(h, "dragon defender", Slot.SHIELD, 1L);
        ownL(h, "fighter torso", Slot.BODY, 1L);
        ownL(h, "obsidian platelegs", Slot.LEGS, 1L);
        ownL(h, "helm of neitiznot", Slot.HEAD, 1L);
        ownL(h, "fire cape", Slot.CAPE, 1L);
        ownL(h, "amulet of fury", Slot.NECK, 1L);
        ownL(h, "barrows gloves", Slot.HANDS, 1L);
        ownL(h, "dragon boots", Slot.FEET, 1L);
        ownL(h, "berserker ring (i)", Slot.RING, 1L);
        var r = new TptOptimizerBridge.Request();
        r.monster = "general graardor";
        r.combatClass = CombatClass.MELEE;
        r.attack = r.strength = r.defence = r.ranged = r.magic = r.prayer = r.hitpoints = r.slayer = 99;
        r.holdings = h;
        r.fillMode = FillMode.NONE;
        var o = TptOptimizerBridge.optimize(r);
        assertNotNull(o.result, o.failure);
        assertTrue(o.result.getLoadout().getWeapon().isTwoHanded());
        assertNull(o.result.getLoadout().get(Slot.SHIELD));
    }

    // ---------- boots: Brimstone vs Bloodbark ----------

    @Test void magicPrefersBloodbarkOverBrimstoneWhenBothOwned() {
        Map<Integer, Long> h = new TreeMap<>();
        for (String[] e : new String[][]{
            {"ahrim's hood", "HEAD"}, {"ahrim's robetop", "BODY"}, {"ahrim's robeskirt", "LEGS"},
            {"imbued zamorak cape", "CAPE"}, {"occult necklace", "NECK"}, {"tormented bracelet", "HANDS"},
            {"seers ring (i)", "RING"}, {"mage's book", "SHIELD"}, {"trident of the seas (full)", "WEAPON"},
            {"bloodbark boots", "FEET"}, {"boots of brimstone", "FEET"}})
            ownL(h, e[0], Slot.valueOf(e[1]), 1L);
        var r = new TptOptimizerBridge.Request();
        r.monster = "kraken (kraken)";
        r.combatClass = CombatClass.MAGIC;
        r.attack = r.strength = r.defence = r.ranged = r.magic = r.prayer = r.hitpoints = r.slayer = 99;
        r.holdings = h;
        r.fillMode = FillMode.NONE;
        var o = TptOptimizerBridge.optimize(r);
        assertNotNull(o.result, o.failure);
        assertEquals(BLOODBARK, o.result.getLoadout().get(Slot.FEET).getId());
    }

    @Test void hydraPrefersBrimstoneOverBloodbarkWhenBothOwned() {
        Map<Integer, Long> h = new TreeMap<>();
        for (String[] e : new String[][]{
            {"twisted bow", "WEAPON"}, {"armadyl helmet", "HEAD"}, {"armadyl chestplate", "BODY"},
            {"armadyl chainskirt", "LEGS"}, {"ava's assembler", "CAPE"}, {"necklace of anguish", "NECK"},
            {"barrows gloves", "HANDS"}, {"archers ring (i)", "RING"}, {"boots of brimstone", "FEET"},
            {"bloodbark boots", "FEET"}, {"pegasian boots", "FEET"}})
            ownL(h, e[0], Slot.valueOf(e[1]), 1L);
        h.put(id("dragon arrow", Slot.AMMO), 5000L);
        var r = new TptOptimizerBridge.Request();
        r.monster = "alchemical hydra (serpentine)";
        r.combatClass = CombatClass.RANGED;
        r.karuulmDungeon = true;
        r.ammoCount = 500;
        r.attack = r.strength = r.defence = r.ranged = r.magic = r.prayer = r.hitpoints = r.slayer = 99;
        r.holdings = h;
        r.fillMode = FillMode.NONE;
        var o = TptOptimizerBridge.optimize(r);
        assertNotNull(o.result, o.failure);
        assertEquals(BRIMSTONE, o.result.getLoadout().get(Slot.FEET).getId());
    }

    @Test void hydraWithoutHeatBootsNeverClaimsReady() {
        Map<Integer, Integer> bank = new HashMap<>();
        own(bank, "twisted bow", Slot.WEAPON);
        bank.put(id("dragon arrow", Slot.AMMO), 5000);
        own(bank, "armadyl helmet", Slot.HEAD);
        own(bank, "armadyl chestplate", Slot.BODY);
        own(bank, "armadyl chainskirt", Slot.LEGS);
        own(bank, "ava's assembler", Slot.CAPE);
        own(bank, "necklace of anguish", Slot.NECK);
        own(bank, "barrows gloves", Slot.HANDS);
        own(bank, "archers ring (i)", Slot.RING);
        own(bank, "bloodbark boots", Slot.FEET);
        own(bank, "pegasian boots", Slot.FEET);
        String method = TieredOutfitterCatalog.methods("Alchemical Hydra").stream()
            .filter(m -> m.toLowerCase().contains("rang") || m.toLowerCase().contains("dragonbane"))
            .findFirst().orElse(TieredOutfitterCatalog.methods("Alchemical Hydra").get(0));
        var p = BestBankPlanner.plan("Alchemical Hydra", method, Tier.RECOMMENDED,
            BestBankPlannerJUnitTest.bank(bank), MAX, ItemFacts.catalogDerived(), Map.of(), Map.of(),
            OwnedGearStats.Focus.MATCH, SlayerTask.UNKNOWN);
        assertNotEquals(Verdict.READY, p.verdict());
        assertTrue(p.checks().stream().anyMatch(c -> c.toLowerCase().contains("karuulm") || c.toLowerCase().contains("brimstone")),
            String.valueOf(p.checks()));
        var boots = p.gear().get(9).shown();
        if (boots != null)
            assertFalse(boots.name().toLowerCase().contains("bloodbark"),
                "Bloodbark is not heat-safe and must not be the silent Karuulm BiB boot: " + boots.name());
    }

    // ---------- account context / powered-staff fallback ----------

    @Test void ownedTridentBeatsSurgeStaffWhenRunesAreMissing() {
        Map<Integer, Integer> bank = richMagicBank();
        own(bank, "staff of balance", Slot.WEAPON);
        own(bank, "staff of air", Slot.WEAPON);
        own(bank, "mystic boots", Slot.FEET);
        var p = krakenMagic(bank);
        assertEquals(id("trident of the seas (full)", Slot.WEAPON), p.gear().get(4).shown().id(),
            "weapon=" + p.gear().get(4) + " blockers=" + p.blockers());
        assertEquals(BLOODBARK, p.gear().get(9).shown().id());
        assertTrue(p.blockers().stream().noneMatch(b -> b.contains("casts covered by packed runes")),
            String.valueOf(p.blockers()));
    }

    @Test void weakOnlyBankStillGetsAPlanNotAnImpossibleFlag() {
        Map<Integer, Integer> bank = new HashMap<>();
        own(bank, "staff of air", Slot.WEAPON);
        own(bank, "blue wizard hat", Slot.HEAD);
        own(bank, "blue wizard robe", Slot.BODY);
        own(bank, "mystic robe bottom", Slot.LEGS);
        own(bank, "mystic boots", Slot.FEET);
        var p = krakenMagic(bank);
        assertNotEquals(Verdict.READY, p.verdict());
        assertFalse(p.blockers().stream().anyMatch(b -> b.toLowerCase().contains("impossible")),
            String.valueOf(p.blockers()));
    }

    // ---------- five-boss cohort regression surface ----------

    @Test void reverseFiveBossCohortStillPresent() {
        List<String> roster = BossRegistry.selectableIds().stream()
            .sorted(String.CASE_INSENSITIVE_ORDER).collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList));
        assertEquals(List.of("Venenatis", "Vet'ion", "Vorkath", "Yama", "Zulrah"),
            roster.subList(roster.size() - 5, roster.size()));
        for (String boss : Set.of("Zulrah", "Yama", "Vorkath", "Vet'ion", "Venenatis"))
            assertFalse(TieredOutfitterCatalog.methods(boss).isEmpty(), boss);
    }
}
