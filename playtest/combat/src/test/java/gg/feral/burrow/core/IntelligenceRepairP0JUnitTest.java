package gg.feral.burrow.core;

import gg.feral.burrow.core.BestBankPlanner.GearCell;
import gg.feral.burrow.core.BestBankPlanner.Plan;
import gg.feral.burrow.core.BestBankPlanner.SupplyCell;
import gg.feral.burrow.core.BestBankPlanner.Validity;
import gg.feral.burrow.core.BestBankPlanner.Verdict;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.deathkeep.DeathKeepObservation;
import gg.feral.burrow.gearlab.TptOptimizerBridge;
import gg.feral.burrow.gearlab.data.CombatClass;
import gg.feral.burrow.gearlab.data.Slot;
import gg.feral.burrow.inventory.SupplyCatalog;
import gg.feral.burrow.inventory.SupplySubstitutes;
import java.util.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * FGL-P0-INTELLIGENCE-REPAIR regressions. Synthetic Ironman/main fixtures only (no owner bank data); they reproduce the
 * native Venenatis failure mechanism and prove the shared repairs. Not native RuneLite acceptance.
 *
 * <p>Confirmed root causes:
 * <ol>
 * <li>Wilderness kit protection order was GP value alone. With no price snapshot (every Ironman kit) all items tied and
 *     the first three slots (head, cape, neck) were kept; the weapon was always removed and Feral Gear Lab re-picked a
 *     locked Ancient sceptre (l) as the Melee weapon.</li>
 * <li>Boost substitution ignored the plan's style: a Ranging potion was accepted for a Divine bastion in a Melee plan.</li>
 * <li>Kit explanations and five identical UNKNOWN death-risk scenarios were counted as separate verification issues.</li>
 * </ol>
 */
final class IntelligenceRepairP0JUnitTest {
    static final int ZOMBIE_AXE = 28810, SCEPTRE = 27624, SCEPTRE_L = 27626, RANGING4 = 2444, SUPER_COMBAT4 = 12695,
        DIVINE_BASTION4 = 24635, BASTION4 = 22461, MAGIC4 = 3040, SUPER_STRENGTH4 = 2440, SHARK = 385;

    @AfterEach void off() { WildernessBestInBankPolicy.disable(); }

    static final Map<Integer, String> NAMES = new HashMap<>();
    static int id(String name) {
        for (Slot s : Slot.values()) for (var g : TptOptimizerBridge.gameData().getItems(s))
            if (g.getName().equalsIgnoreCase(name)) { NAMES.put(g.getId(), g.getName()); return g.getId(); }
        throw new AssertionError("catalogue missing " + name);
    }

    /** The owner's shape: an Ironman melee kit with a Zombie axe and a Trouver-locked Ancient sceptre, plus Ranging potions. */
    static Map<Integer, Integer> ownerShapedBank(int zombieAxes) {
        Map<Integer, Integer> bank = new HashMap<>();
        for (String g : List.of("helm of neitiznot", "fire cape", "amulet of glory", "fighter torso", "dragon defender",
            "black d'hide chaps", "barrows gloves", "dragon boots", "berserker ring (i)")) bank.put(id(g), 1);
        id("zombie axe");
        if (zombieAxes > 0) bank.put(ZOMBIE_AXE, zombieAxes);
        bank.put(SCEPTRE_L, 1); NAMES.put(SCEPTRE_L, "Ancient sceptre (l)");
        Object[][] supplies = {{RANGING4, "Ranging potion(4)", 6}, {SUPER_COMBAT4, "Super combat potion(4)", 2}, {SHARK, "Shark", 40},
            {2434, "Prayer potion(4)", 10}, {12913, "Anti-venom+(4)", 2}, {6685, "Saradomin brew(4)", 4}, {3024, "Super restore(4)", 6},
            {560, "Death rune", 2000}, {565, "Blood rune", 1500}, {566, "Soul rune", 800}, {12625, "Stamina potion(4)", 3}, {8013, "Teleport to house", 10}};
        for (Object[] s : supplies) { bank.put((Integer) s[0], (Integer) s[2]); NAMES.put((Integer) s[0], (String) s[1]); }
        return bank;
    }
    static AccountContext ironLevels() {
        Map<String, Integer> lv = new HashMap<>();
        for (String k : List.of("Attack", "Strength", "Defence", "Ranged", "Prayer", "Magic", "Hitpoints", "Slayer", "Agility", "Herblore",
            "Mining", "Crafting", "Fletching", "Smithing", "Thieving", "Runecraft", "Construction", "Hunter", "Fishing", "Cooking",
            "Firemaking", "Woodcutting", "Farming")) lv.put(k, 75);
        lv.put("Attack", 80); lv.put("Strength", 85); lv.put("Magic", 82); lv.put("Ranged", 80); lv.put("Prayer", 70); lv.put("Hitpoints", 82);
        return new AccountContext(lv, Map.of());
    }
    static BankEvidence ev(Map<Integer, Integer> bank) {
        return new BankEvidence(bank, Map.of(), Map.of(), BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT, 1L, true, false);
    }
    /** One synthetic unskulled PvP capture: enough evidence to lift the Wilderness gate, not enough to know every outcome. */
    static WildernessDeathRisk risk() {
        var obs = new DeathKeepObservation("synthetic-p0", new DeathKeepObservation.Scenario(false, false, true, 30), 1,
            List.of(ZOMBIE_AXE), Map.of(ZOMBIE_AXE, 1), Map.of(), 0, 0);
        return WildernessDeathRisk.fromObservations(List.of(obs));
    }
    static Plan venenatis(Map<Integer, Integer> bank, WildernessDeathRisk risk) {
        WildernessBestInBankPolicy.enable(risk);
        return BestBankPlanner.plan("Venenatis", melee("Venenatis"), Tier.RECOMMENDED, ev(bank), ironLevels(), ItemFacts.catalogDerived(), NAMES);
    }
    static String melee(String boss) {
        return TieredOutfitterCatalog.methods(boss).stream().filter(m -> "Melee".equals(TieredOutfitterCatalog.style(boss, m))).findFirst().orElseThrow();
    }
    static boolean packs(Plan p, int itemId) {
        return p.inventory().stream().anyMatch(c -> LoadoutInventory.packed(c) && c.shown().id() == itemId);
    }

    // ---------- 1. Venenatis: Zombie axe versus locked Ancient sceptre (owner failure) ----------

    @Test void repairableFireCapeLeavesTheThirdProtectedSlotAvailable() {
        // Root cause 1, reproduced deterministically on the kit rule itself: no prices, no combat value supplied.
        var bank = ownerShapedBank(1);
        var r = risk().withReplacementEvidence(ironLevels(), bank);
        var raw = rawMaxDps(bank);
        assertEquals(ZOMBIE_AXE, raw.gear().get(4).shown().id(), "the max-DPS Melee set uses the Zombie axe");
        var legacy = r.kitBank(ev(bank), raw, NAMES);
        assertEquals(List.of(id("helm of neitiznot"), id("amulet of glory"), ZOMBIE_AXE), legacy.kept());
        assertEquals(WildernessDeathRisk.Reacquire.EASY, r.judge(WildernessDeathRisk.FIRE_CAPE, 1, NAMES).kind());
        assertEquals(ZOMBIE_AXE, venenatis(bank, risk()).gear().get(4).shown().id(), "the repaired kit keeps the Zombie axe");
    }

    /** The max-DPS worn set the Wilderness branch starts from: one Feral Gear Lab selection on the full trusted bank. */
    static Plan rawMaxDps(Map<Integer, Integer> bank) {
        var chosen = TieredOutfitterCatalog.find("Venenatis", melee("Venenatis"), Tier.RECOMMENDED);
        var sel = FeralGearLabBestBank.select("Venenatis", melee("Venenatis"), Tier.RECOMMENDED, chosen.profile(), ev(bank),
            ironLevels(), NAMES, OwnedGearStats.Focus.MATCH, null);
        assertTrue(sel.ok(), sel.failure());
        List<GearCell> gear = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            var pick = sel.at(i);
            gear.add(pick == null ? new GearCell(null, null, BestBankPlanner.GearStatus.EMPTY, "")
                : new GearCell(null, new VerifiedOutfitterCatalog.Item(pick.itemId(), pick.name(), pick.quantity()), BestBankPlanner.GearStatus.OWNED, ""));
        }
        List<SupplyCell> inv = new ArrayList<>();
        for (int i = 0; i < 28; i++) inv.add(new SupplyCell(null, null, BestBankPlanner.SupplyStatus.EMPTY, ""));
        return new Plan("Venenatis", melee("Venenatis"), Tier.RECOMMENDED, Tier.RECOMMENDED, Verdict.VERIFY, gear, inv, List.of(), List.of(),
            List.of(), 0, 28, List.of(), "", null, List.of(), List.of(), List.of());
    }

    @Test void venenatisIronmanKitKeepsTheZombieAxeAndExplainsTheSceptre() {
        Plan p = venenatis(ownerShapedBank(1), risk());
        GearCell weapon = p.gear().get(4);
        assertEquals(ZOMBIE_AXE, weapon.shown().id(), p.options().toString());
        assertTrue(weapon.status().physicallyOwned());
        String why = p.options().stream().filter(o -> o.startsWith("Wilderness weapon:")).findFirst().orElse("");
        assertTrue(why.contains("zombie axe") && why.contains("Ancient sceptre (l)") && why.contains("DPS"), why);
        String kit = p.options().stream().filter(o -> o.startsWith("Wilderness kit: wants protected")).findFirst().orElse("");
        assertTrue(kit.startsWith("Wilderness kit: wants protected zombie axe (+"), kit);
        assertNotEquals(Validity.INVALID, p.validity(), p.blockers().toString());
        assertNotEquals(Validity.VERIFIED, p.validity(), "unknown death outcomes keep the kit provisional");
        assertTrue(p.headline().startsWith("PROVISIONAL"), p.headline());
    }

    @Test void venenatisMeleeKitNeverPacksRangingPotionsAndUsesOwnedMeleeBoosts() {
        Plan p = venenatis(ownerShapedBank(1), risk());
        assertFalse(packs(p, RANGING4), "a Ranging potion is not a Melee boost: " + p.inventory());
        // The Wiki melee table plans a Divine bastion (Ranged + Defence); the owned Super combat covers its Defence and the Melee stats.
        assertTrue(p.inventory().stream().anyMatch(c -> c.planned() != null && c.planned().id() == DIVINE_BASTION4
            && LoadoutInventory.packed(c) && c.shown().id() == SUPER_COMBAT4), p.inventory().toString());
        for (SupplyCell c : p.inventory())
            if (LoadoutInventory.packed(c)) assertFalse(SupplyCatalog.family(c.shown().id()).map(f -> f.role() == SupplyCatalog.Role.RUNES).orElse(false),
                "no spellcasting supplies for a Melee sceptre or axe: " + c.shown());
        assertTrue(p.checks().stream().noneMatch(c -> c.startsWith("Spell:")), p.checks().toString());
    }

    @Test void venenatisIssueCountIsActionableNotInflated() {
        Plan p = venenatis(ownerShapedBank(1), risk());
        assertEquals(1, p.checks().stream().filter(c -> c.startsWith("Death risk")).count(), p.checks().toString());
        assertEquals(new LinkedHashSet<>(p.checks()).size(), p.checks().size(), "no duplicate checks");
        assertTrue(p.checks().stream().noneMatch(c -> c.startsWith("Wilderness kit:") || c.startsWith("Kept (") || c.startsWith("Wilderness account mode")),
            "kit explanations are informational options: " + p.checks());
        assertTrue(p.checks().size() <= 6, p.checks().size() + " checks: " + p.checks());
    }

    // ---------- 2. Risk-aware ranking: account types and keep limits ----------

    @Test void mainModeKeepsTheWeaponEvenWhenArmourIsWorthMoreGp() {
        var bank = ownerShapedBank(1);
        Map<Integer, Long> prices = new HashMap<>();
        for (int id : bank.keySet()) prices.put(id, 5L);
        prices.put(ZOMBIE_AXE, 1_500_000L);
        prices.put(id("helm of neitiznot"), 40_000_000L); prices.put(id("fire cape"), 40_000_000L); prices.put(id("amulet of glory"), 40_000_000L);
        var main = risk().withAccountMode(AccountModePreference.Mode.MAIN).withPrices(prices);
        Plan p = venenatis(bank, main);
        assertEquals(ZOMBIE_AXE, p.gear().get(4).shown().id(), p.options().toString());
    }

    @Test void ironmanSpareMakesTheAxeEasyAndMainGpLimitDoesNot() {
        // Ironman with a spare: replaced from the bank, not restricted, so the kit does not spend a protected slot on it.
        Plan iron = venenatis(ownerShapedBank(2), risk());
        assertEquals(ZOMBIE_AXE, iron.gear().get(4).shown().id());
        String kit = iron.options().stream().filter(o -> o.startsWith("Wilderness kit: wants protected")).findFirst().orElse("");
        assertFalse(kit.contains("zombie axe"), kit);
        // Main with the same spare but a 1.5m axe over the 100k GP limit: spares do not bypass the limit; it is kept by value.
        Map<Integer, Long> prices = new HashMap<>();
        for (int id : ownerShapedBank(2).keySet()) prices.put(id, 5L);
        prices.put(ZOMBIE_AXE, 1_500_000L);
        Plan main = venenatis(ownerShapedBank(2), risk().withAccountMode(AccountModePreference.Mode.MAIN).withPrices(prices));
        assertEquals(ZOMBIE_AXE, main.gear().get(4).shown().id());
        String mainKit = main.options().stream().filter(o -> o.startsWith("Wilderness kit: wants protected")).findFirst().orElse("");
        assertTrue(mainKit.contains("zombie axe"), mainKit);
    }

    @Test void withNoProtectedSlotTheAxeIsNotRiskedAndTheTradeOffIsStated() {
        Plan p = venenatis(ownerShapedBank(1), risk().withKit(WildernessDeathRisk.DEFAULT_BUDGET, 0));
        assertEquals(SCEPTRE_L, p.gear().get(4).shown().id(), "a locked sceptre is the only weapon that cannot be lost");
        String why = p.options().stream().filter(o -> o.startsWith("Wilderness weapon:")).findFirst().orElse("");
        // FGL-P0-FINAL-VERIFY wording: the trade-off names the stronger weapon left out and why, with both DPS figures.
        assertTrue(why.contains("uses zombie axe, not carried:") && why.contains("DPS in this kit") && why.contains("unrestricted"), why);
    }

    @Test void kitOrderIsCombatValueThenGpThenSlot() {
        var bank = ownerShapedBank(1);
        var r = risk().withReplacementEvidence(ironLevels(), bank);
        var raw = rawMaxDps(bank);
        Map<Integer, Double> loss = new HashMap<>();
        loss.put(id("barrows gloves"), 0.40); loss.put(ZOMBIE_AXE, 0.80); loss.put(id("dragon boots"), 0.10);
        var kit = r.kitBank(ev(bank), raw, NAMES, loss);
        assertEquals(List.of(ZOMBIE_AXE, id("barrows gloves"), id("dragon boots")), kit.kept());
        assertEquals(kit.kept(), r.kitBank(ev(bank), raw, NAMES, loss).kept(), "deterministic");
    }

    // ---------- 3. Style-aware supply substitution ----------

    @Test void boostSubstitutesRespectThePlansStyle() {
        Map<Integer, Integer> ranging = Map.of(RANGING4, 5), combat = Map.of(SUPER_COMBAT4, 5), strength = Map.of(SUPER_STRENGTH4, 5);
        Set<Character> melee = SupplySubstitutes.offensiveSkills("Melee"), ranged = SupplySubstitutes.offensiveSkills("Ranged");
        // Legacy (style-blind) behaviour is unchanged for multi-style callers.
        assertTrue(SupplySubstitutes.find(DIVINE_BASTION4, ranging, 1).isPresent());
        assertTrue(SupplySubstitutes.find(DIVINE_BASTION4, ranging, 1, melee).isEmpty(), "Ranging never covers a bastion in Melee");
        assertFalse(SupplySubstitutes.find(DIVINE_BASTION4, ranging, 1, ranged).orElseThrow().equivalent(), "weaker in Ranged: no Defence");
        assertTrue(SupplySubstitutes.find(DIVINE_BASTION4, combat, 1, melee).orElseThrow().equivalent(), "Super combat covers a bastion's Defence in Melee");
        assertTrue(SupplySubstitutes.find(DIVINE_BASTION4, strength, 1, melee).isEmpty(), "no Defence: not the same job");
        var own = SupplySubstitutes.bestStyleBoost(DIVINE_BASTION4, strength, 1, melee).orElseThrow();
        assertEquals(SUPER_STRENGTH4, own.item().id()); assertFalse(own.equivalent());
        assertTrue(SupplySubstitutes.irrelevantBoost(RANGING4, melee));
        assertTrue(SupplySubstitutes.irrelevantBoost(MAGIC4, ranged));
        assertFalse(SupplySubstitutes.irrelevantBoost(BASTION4, melee), "its Defence boost still helps Melee");
        assertFalse(SupplySubstitutes.irrelevantBoost(RANGING4, null), "multi-style plans keep every boost");
    }

    @Test void aPlannedSwitchOfAnotherStyleIsADemonstratedReasonForItsBoost() {
        var td = TieredOutfitterCatalog.find("Tormented Demons", melee("Tormented Demons"), Tier.RECOMMENDED);
        assertTrue(BestBankPlanner.planOffensiveSkills(td.profile()).contains('R'), "Scorching bow switch keeps the Ranging potion");
        var ven = TieredOutfitterCatalog.find("Venenatis", melee("Venenatis"), Tier.RECOMMENDED);
        assertEquals(Set.of('A', 'S'), BestBankPlanner.planOffensiveSkills(ven.profile()));
    }

    // ---------- 4. Independent DPS (hand-worked OSRS formulas, not the production calculator) ----------

    private static TptOptimizerBridge.Outcome run(String monster, CombatClass cls, int weapon) {
        var r = new TptOptimizerBridge.Request();
        r.monster = monster; r.combatClass = cls;
        r.attack = r.strength = r.defence = r.ranged = r.magic = r.prayer = r.hitpoints = r.slayer = r.mining = 90;
        r.prayerUnlocks = new HashSet<>();
        r.holdings = new TreeMap<>(Map.of(weapon, 1L));
        return TptOptimizerBridge.optimize(r);
    }
    private static void expect(String label, TptOptimizerBridge.Outcome o, int maxHit, double accuracy, int ticks, double dps) {
        assertNotNull(o.result, label + ": " + o.failure);
        assertEquals(maxHit, o.result.getDps().getMaxHit(), label + " max hit");
        assertEquals(accuracy, o.result.getDps().getAccuracy(), 5e-4, label + " accuracy");
        assertEquals(ticks, o.result.getDps().getAttackSpeedTicks(), label + " interval");
        assertEquals(dps, o.result.getDps().getDps(), 5e-3, label + " DPS");
        assertNull(o.result.getLoadout().getSpell(), label + ": a Melee attack never inherits a spell");
    }

    /**
     * Level 90, Incredible Reflexes + Ultimate Strength (x1.15), no potion, weapon only.
     * <pre>
     * Zombie axe smash (crush, aggressive): +90 crush, +107 str, 5 ticks.
     *   eff str 103+3+8=114, max floor(0.5+114x171/640)=30; eff att 103+0+8=111, a=111x154=17094
     * Ancient sceptre bash (crush, accurate): +50 crush, +60 str, 4 ticks (pound/aggressive is worse).
     *   eff att 103+3+8=114, a=114x114=12996; eff str 111, max floor(0.5+111x124/640)=22
     * Venenatis: Defence 321, crush +10: d=330x74=24420.  Spindel: Defence 225, crush +10: d=234x74=17316.
     * accuracy a&lt;d: a/(2(d+1)).  DPS = acc x (max/2 + 1/(max+1)) / (ticks x 0.6)
     * Axe v Venenatis 0.3500 x 15.032 / 3.0 = 1.754; Sceptre v Venenatis 0.2661 x 11.043 / 2.4 = 1.224
     * Axe v Spindel 0.4936 x 15.032 / 3.0 = 2.473;   Sceptre v Spindel 0.3752 x 11.043 / 2.4 = 1.727
     * </pre>
     */
    @Test void zombieAxeOutDamagesAncientSceptreInMeleeByHandWorkedFormula() {
        expect("axe v Venenatis", run("venenatis", CombatClass.MELEE, ZOMBIE_AXE), 30, 0.3500, 5, 1.754);
        expect("sceptre v Venenatis", run("venenatis", CombatClass.MELEE, SCEPTRE), 22, 0.2661, 4, 1.224);
        expect("axe v Spindel", run("spindel", CombatClass.MELEE, ZOMBIE_AXE), 30, 0.4936, 5, 2.473);
        expect("sceptre v Spindel", run("spindel", CombatClass.MELEE, SCEPTRE), 22, 0.3752, 4, 1.727);
    }

    @Test void theSameSceptreIsValidInMeleeAndMagicWithItsOwnSpeedAndResources() {
        var melee = run("venenatis", CombatClass.MELEE, SCEPTRE).result;
        var magic = run("venenatis", CombatClass.MAGIC, SCEPTRE).result;
        assertNull(melee.getLoadout().getSpell());
        assertEquals(gg.feral.burrow.gearlab.calc.AttackStyle.Type.CRUSH, melee.getAttackType());
        assertNotNull(magic.getLoadout().getSpell(), "Magic uses a spell and therefore needs runes");
        assertEquals(4, melee.getDps().getAttackSpeedTicks());
        assertEquals(5, magic.getDps().getAttackSpeedTicks(), "autocast interval, not the melee interval");
    }

    // ---------- 5. Wilderness catalogue sweep (gate lifted), invariants ----------

    @Test void everyWildernessBossKitHoldsOwnershipStyleAndValidityInvariants() {
        var bank = ownerShapedBank(1);
        List<String> problems = new ArrayList<>();
        Set<String> planned = new TreeSet<>();
        for (String boss : BurrowModel.availableBosses()) {
            if (!BossRegistry.wilderness(boss)) continue;
            for (String method : TieredOutfitterCatalog.methods(boss)) {
                if (TieredOutfitterCatalog.find(boss, method, Tier.RECOMMENDED) == null) continue;
                planned.add(boss + "/" + TieredOutfitterCatalog.style(boss, method));
                WildernessBestInBankPolicy.enable(risk());
                Plan p = BestBankPlanner.plan(boss, method, Tier.RECOMMENDED, ev(bank), ironLevels(), ItemFacts.catalogDerived(), NAMES);
                for (GearCell c : p.gear())
                    if (c.shown() != null && c.status().physicallyOwned() && !bank.containsKey(c.shown().id()))
                        problems.add(boss + "/" + method + ": worn " + c.shown().name() + " not owned");
                var shown = TieredOutfitterCatalog.find(boss, method, p.shownTier());
                if (shown != null && p.hybridStages().isEmpty()) {
                    var off = BestBankPlanner.planOffensiveSkills(shown.profile());
                    for (SupplyCell c : p.inventory())
                        if (LoadoutInventory.packed(c) && SupplySubstitutes.irrelevantBoost(c.shown().id(), off))
                            problems.add(boss + "/" + method + ": packs " + c.shown().name());
                }
                if ((p.validity() == Validity.INVALID) != (p.verdict() == Verdict.NOT_READY)) problems.add(boss + "/" + method + ": validity " + p.validity());
                if (p.validity() == Validity.VERIFIED) problems.add(boss + "/" + method + ": Wilderness kit with unknown deaths reads VERIFIED");
                if (p.gear().get(4).shown() != null && p.gear().get(4).status().physicallyOwned()
                    && p.options().stream().noneMatch(o -> o.startsWith("Wilderness weapon:")) && p.verdict() != Verdict.NOT_READY)
                    problems.add(boss + "/" + method + ": no weapon decision line");
            }
        }
        assertTrue(problems.isEmpty(), problems.toString());
        assertTrue(planned.containsAll(Set.of("Venenatis/Melee", "Venenatis/Ranged", "Spindel/Melee", "Vet'ion/Melee")), planned.toString());
        assertTrue(planned.size() >= 8, planned.size() + " Wilderness rows: " + planned);
    }
}
