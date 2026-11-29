package gg.feral.burrow.gearlab;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gg.feral.burrow.gearlab.data.CombatClass;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/**
 * Independent DPS reference. Every expected number below was worked by hand from the published OSRS formulas and the
 * item/monster stats quoted in each comment, NOT by calling the production calculator, so a shared formula error
 * cannot pass here. Level 90 in every skill, no potion, no gated prayer (Eagle Eye / Mystic Might / Incredible
 * Reflexes + Ultimate Strength), one weapon and nothing else worn.
 *
 * <pre>
 * effective level = floor(level x prayer) + stance + 8 (magic accuracy: + 9)
 * max hit         = floor(0.5 + effective x (strength bonus + 64) / 640), then target multipliers, floored
 * attack roll     = effective x (attack bonus + 64), then target multipliers, floored
 * defence roll    = (defence level + 9) x (defence bonus + 64)   (magic defence uses the monster's Magic level)
 * accuracy        = a > d ? 1 - (d + 2) / (2 (a + 1)) : a / (2 (d + 1))
 * </pre>
 * Monster stats (OSRS Wiki): Zulrah Defence 300 / Magic 300, tanzanite +0 ranged, serpentine -45 magic;
 * K'ril Tsutsaroth Defence 270, +80 slash and ranged, demon; General Graardor Defence 250, +90 slash and ranged;
 * Vorkath Defence 214, +26 stab, +108 slash, dragon and undead.
 */
final class IndependentDpsReferenceJUnitTest {
    private static final int SCORCHING_BOW = 29591, DRAGON_ARROW = 11212, ADAMANT_ARROW = 890, RUNE_KNIFE = 868,
        RUNE_CROSSBOW = 9185, BROAD_BOLTS = 11875, TWISTED_BOW = 20997, TRIDENT_OF_THE_SWAMP = 12899, ABYSSAL_WHIP = 4151,
        SLAYER_HELMET_I = 11865, ARCLIGHT = 19675, DRAGON_HUNTER_LANCE = 22978, SALVE_AMULET_EI = 12018;

    private static TptOptimizerBridge.Outcome run(String monster, CombatClass cls, boolean task, Set<String> unlocks, int... items) {
        var r = new TptOptimizerBridge.Request();
        r.monster = monster; r.combatClass = cls;
        r.attack = r.strength = r.defence = r.ranged = r.magic = r.prayer = r.hitpoints = r.slayer = r.mining = 90;
        r.onSlayerTask = task;
        r.prayerUnlocks = unlocks;
        Map<Integer,Long> h = new TreeMap<>();
        for (int id : items) h.put(id, id == DRAGON_ARROW || id == ADAMANT_ARROW || id == RUNE_KNIFE || id == BROAD_BOLTS ? 500L : 1L);
        r.holdings = h;
        return TptOptimizerBridge.optimize(r);
    }
    private static void expect(String label, TptOptimizerBridge.Outcome o, int weapon, int maxHit, double accuracy, int ticks) {
        assertNotNull(o.result, label + ": " + o.failure);
        assertEquals(weapon, o.result.getLoadout().getWeapon().getId(), label + " weapon");
        assertEquals(maxHit, o.result.getDps().getMaxHit(), label + " max hit");
        assertEquals(accuracy, o.result.getDps().getAccuracy(), 5e-4, label + " accuracy");
        assertEquals(ticks, o.result.getDps().getAttackSpeedTicks(), label + " attack interval");
    }
    private static TptOptimizerBridge.Outcome base(String monster, CombatClass cls, int... items) {
        return run(monster, cls, false, new HashSet<>(), items);
    }

    @Test void scorchingBowGetsNoDemonbaneAgainstZulrah() {
        // Scorching bow +124 ranged attack, +40 strength, 5 ticks (rapid 4); dragon arrow +60 strength.
        // effective 103 + 0 + 8 = 111; max floor(0.5 + 111 x 164 / 640) = 28; a = 111 x 188 = 20868; d = 309 x 64 = 19776.
        expect("bow v Zulrah", base("zulrah (tanzanite)", CombatClass.RANGED, SCORCHING_BOW, DRAGON_ARROW), SCORCHING_BOW, 28, 0.5261, 4);
        // Same bow, General Graardor is not a demon either: d = 259 x 154 = 39886.
        expect("bow v Graardor", base("general graardor", CombatClass.RANGED, SCORCHING_BOW, DRAGON_ARROW), SCORCHING_BOW, 28, 0.2616, 4);
        // Adamant arrow +31 strength: max floor(0.5 + 111 x 135 / 640) = 23, same accuracy.
        expect("bow adamant v Zulrah", base("zulrah (tanzanite)", CombatClass.RANGED, SCORCHING_BOW, ADAMANT_ARROW), SCORCHING_BOW, 23, 0.5261, 4);
    }

    @Test void scorchingBowDemonbaneAppliesOnlyToDemons() {
        // 30% accuracy and damage against demons: max floor(28 x 1.3) = 36; a = floor(20868 x 1.3) = 27128; d = 279 x 144 = 40176.
        expect("bow v K'ril", base("k'ril tsutsaroth", CombatClass.RANGED, SCORCHING_BOW, DRAGON_ARROW), SCORCHING_BOW, 36, 0.3376, 4);
    }

    @Test void runeKnivesAreCalculatedNotAssumed() {
        // Rune knife +25 ranged attack, +24 strength, 3 ticks (rapid 2): max floor(0.5 + 111 x 88 / 640) = 15; a = 111 x 89 = 9879.
        expect("knives v Zulrah", base("zulrah (tanzanite)", CombatClass.RANGED, RUNE_KNIFE), RUNE_KNIFE, 15, 0.2498, 2);
        expect("knives v K'ril", base("k'ril tsutsaroth", CombatClass.RANGED, RUNE_KNIFE), RUNE_KNIFE, 15, 0.1229, 2);
        var bow = base("zulrah (tanzanite)", CombatClass.RANGED, SCORCHING_BOW, DRAGON_ARROW).result.getDps().getDps();
        var knives = base("zulrah (tanzanite)", CombatClass.RANGED, RUNE_KNIFE).result.getDps().getDps();
        // By hand: bow 0.5261 x (14 + 1/29) / 2.4 s = 3.08; knives 0.2498 x (7.5 + 1/16) / 1.2 s = 1.57.
        assertEquals(3.08, bow, 0.01); assertEquals(1.57, knives, 0.01);
        assertTrue(bow > knives, "weapon-only comparison: the bow out-damages knives against Zulrah on calculated DPS");
    }

    @Test void otherRangedWeaponsAndZulrahDamageCap() {
        // Rune crossbow +90, 6 ticks (rapid 5); broad bolts +100: max 28; a = 111 x 154 = 17094 < d: 17094 / (2 x 19777).
        expect("rcb v Zulrah", base("zulrah (tanzanite)", CombatClass.RANGED, RUNE_CROSSBOW, BROAD_BOLTS), RUNE_CROSSBOW, 28, 0.4322, 5);
        // Twisted bow +70 / +20, 6 ticks (rapid 5), target Magic capped at 250: accuracy x1.40, damage x2.15.
        // base max 25 -> 53, capped by Zulrah's 50 damage ceiling; a = floor(111 x 134 x 1.4) = 20823.
        expect("tbow v Zulrah", base("zulrah (tanzanite)", CombatClass.RANGED, TWISTED_BOW, DRAGON_ARROW), TWISTED_BOW, 50, 0.5251, 5);
    }

    @Test void poweredStaffAgainstSerpentineZulrah() {
        // Trident of the swamp: max floor(90 / 3) - 2 = 28; +25 magic attack; effective 103 + 2 + 9 = 114; a = 114 x 89 = 10146;
        // d = 309 x (64 - 45) = 5871.
        expect("trident v Zulrah", base("zulrah (serpentine)", CombatClass.MAGIC, TRIDENT_OF_THE_SWAMP), TRIDENT_OF_THE_SWAMP, 28, 0.7106, 4);
    }

    @Test void ungatedMeleePrayersStack() {
        // Abyssal whip +82 slash, +82 strength, controlled (+1). Incredible Reflexes and Ultimate Strength are both active:
        // strength effective 103 + 1 + 8 = 112 -> max floor(0.5 + 112 x 146 / 640) = 26; a = 112 x 146 = 16352; d = 39886.
        expect("whip v Graardor", base("general graardor", CombatClass.MELEE, ABYSSAL_WHIP), ABYSSAL_WHIP, 26, 0.2050, 4);
        // d = 279 x 144 = 40176.
        expect("whip v K'ril", base("k'ril tsutsaroth", CombatClass.MELEE, ABYSSAL_WHIP), ABYSSAL_WHIP, 26, 0.2035, 4);
    }

    @Test void conditionalMeleeBonusesOnlyOnEligibleTargets() {
        // Slayer helmet (i) on task: x7/6. max floor(26 x 7/6) = 30; a = floor(16352 x 7/6) = 19077.
        expect("slayer helm on task", run("general graardor", CombatClass.MELEE, true, new HashSet<>(), ABYSSAL_WHIP, SLAYER_HELMET_I), ABYSSAL_WHIP, 30, 0.2391, 4);
        // Arclight +38 slash, +8 strength, aggressive (+3 strength), x1.7 against demons:
        // max floor(floor(0.5 + 114 x 72 / 640) x 1.7) = 22; a = floor(111 x 102 x 1.7) = 19247.
        expect("arclight v K'ril", base("k'ril tsutsaroth", CombatClass.MELEE, ARCLIGHT), ARCLIGHT, 22, 0.2395, 4);
        // Dragon hunter lance +85 stab, +70 strength, x1.2 against dragons: max floor(23 x 1.2) = 27;
        // a = floor(112 x 149 x 1.2) = 20025; d = 223 x 90 = 20070.
        expect("lance v Vorkath", base("vorkath (post-quest)", CombatClass.MELEE, DRAGON_HUNTER_LANCE), DRAGON_HUNTER_LANCE, 27, 0.4989, 4);
        // Salve amulet (ei) x1.2 against undead: max floor(26 x 1.2) = 31; a = floor(16352 x 1.2) = 19622; d = 223 x 172 = 38356.
        expect("salve v Vorkath", base("vorkath (post-quest)", CombatClass.MELEE, ABYSSAL_WHIP, SALVE_AMULET_EI), ABYSSAL_WHIP, 31, 0.2558, 4);
        // General Graardor is not undead: the salve changes nothing and the numbers equal the bare whip.
        expect("salve v Graardor", base("general graardor", CombatClass.MELEE, ABYSSAL_WHIP, SALVE_AMULET_EI), ABYSSAL_WHIP, 26, 0.2050, 4);
    }

    @Test void pietyStillBeatsThePairedUngatedPrayers() {
        // Piety (+20% attack, +23% strength): strength floor(110.7) = 110; accurate stance: max floor(0.5 + 118 x 146 / 640) = 27;
        // a = (108 + 3 + 8) x 146 = 17374.
        expect("whip piety", run("general graardor", CombatClass.MELEE, false, new HashSet<>(Set.of("piety", "chivalry")), ABYSSAL_WHIP), ABYSSAL_WHIP, 27, 0.2178, 4);
    }
}
