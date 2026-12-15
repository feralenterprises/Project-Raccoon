package gg.feral.burrow.gearlab.calc;

import gg.feral.burrow.gearlab.data.CombatClass;
import gg.feral.burrow.gearlab.data.GearItem;
import gg.feral.burrow.gearlab.data.Monster;
import gg.feral.burrow.gearlab.data.Slot;
import java.util.Locale;
import java.util.function.ToDoubleFunction;

/**
 * Relative preferences, not frequencies, damage taken or a prediction of kills per trip.
 * The baseline is shared across the attack tabs and weapons in one owned search.
 */
public final class EncounterObjective {
    public static final String COMPARISON = "Gear comparison · ";
    private final double floor, armourWeight, prayerWeight;
    private final ToDoubleFunction<GearItem> defence;
    private final String reason;
    private final boolean defensive;
    private final boolean freeze;

    private EncounterObjective(boolean defensive, double loss, double armour, double prayer,
                               ToDoubleFunction<GearItem> defence, String reason) {
        this(defensive, loss, armour, prayer, defence, reason, false);
    }

    private EncounterObjective(boolean defensive, double loss, double armour, double prayer,
                               ToDoubleFunction<GearItem> defence, String reason, boolean freeze) {
        this.freeze = freeze;
        this.defensive = defensive;
        this.floor = defensive ? 0.80 : 1 - loss;
        this.armourWeight = defensive ? armour * 3 : armour;
        this.prayerWeight = defensive ? prayer * 1.5 : prayer;
        this.defence = defence;
        this.reason = reason;
    }

    public static EncounterObjective forTarget(Monster target, CombatClass style, FillMode mode,
                                                Loadout baseline, Integer prayer) {
        boolean tank = mode == FillMode.DEFENSIVE;
        String name = target.getLowerName();
        boolean melee = style == CombatClass.MELEE;
        boolean missiles = prayer != null && prayer >= 40;
        boolean magic = prayer != null && prayer >= 37;
        switch (name) {
            case "blood moon":
                return new EncounterObjective(tank, .12, .28, .04, GearItem::getSlashDef,
                    "Slash defence breaks hit chains and limits Blood Moon healing");
            case "blue moon": case "eclipse moon (regular)": case "eclipse moon (clone)":
                return new EncounterObjective(tank, .08, .18, .04, GearItem::getSlashDef,
                    "Slash defence limits chained hits and curse effects");
            case "zulrah (serpentine)": case "zulrah (magma)": case "zulrah (tanzanite)":
                return new EncounterObjective(tank, .06, .10, .10,
                    i -> magic ? .85*i.getRangedDef()+.15*i.getMagicDef() : .5*(i.getRangedDef()+i.getMagicDef()),
                    magic ? "Prioritise ranged defence against Tanzanite while praying Magic" : "Cover ranged and magic phase changes");
            case "vorkath (post-quest)":
                boolean ward = DragonfireProtection.isProtectiveShield(baseline.get(Slot.SHIELD));
                if (!melee && ward && missiles)
                    return new EncounterObjective(tank, .06, .13, .08, GearItem::getMagicDef,
                        "Shield and Protect from Missiles assumed, so favour magic defence");
                return new EncounterObjective(tank, .07, .13, .08,
                    i -> (melee ? .35*i.getSlashDef()+.65*i.getRangedDef() : i.getRangedDef()),
                    melee ? "Cover ranged and close slash hits, check dragonfire separately"
                          : "Cover ranged hits, verify Protect from Magic and dragonfire supplies");
            case "giant mole":
                boolean protectedMole = prayer != null && prayer >= 43;
                return new EncounterObjective(tank, .04, protectedMole ? 0 : .13, protectedMole ? .18 : .03,
                    GearItem::getCrushDef, protectedMole ? "Protect from Melee assumed, conserve prayer while chasing"
                                                        : "Cover crush hits without confirmed melee prayer");
            case "commander zilyana":
                return new EncounterObjective(tank, .08, .14, .15,
                    i -> melee ? .55*i.getCrushDef()+.45*i.getRangedDef()
                        : magic ? i.getRangedDef() : .5*(i.getRangedDef()+i.getMagicDef()),
                    melee ? "Cover close hits and Bree's ranged attacks" : "Kite Zilyana, cover Bree and conserve prayer");
            case "scorpia":
                return new EncounterObjective(tank, .06, .055, .16,
                    i -> missiles ? i.getStabDef() : .5*(i.getStabDef()+i.getRangedDef()),
                    missiles ? "Keep freeze accuracy, pray Missiles against offspring, cover stab"
                             : "Cover stab and offspring ranged hits, verify missile prayer", style == CombatClass.MAGIC);
            default:
                // Only recognised, resistible attacks earn armour credit. Never count typeless specials.
                double[] w = new double[5];
                if (target.getAttackStyles() != null) target.getAttackStyles().forEach((key, a) -> {
                    if (a == null || a.isTypeless() || a.getMaxHit() <= 0) return;
                    double weight = a.getWeighting() > 0 ? a.getWeighting() : 1;
                    switch (BalancedEstimate.kind(key, a.getMaxHit())) {
                        case STAB: w[0] += weight; break;
                        case SLASH: w[1] += weight; break;
                        case CRUSH: w[2] += weight; break;
                        case MELEE: for (int j=0;j<3;j++) w[j] += weight/3; break;
                        case MAGIC: w[3] += weight; break;
                        case RANGED: w[4] += weight; break;
                        default: break;
                    }
                });
                if (EncounterDamage.versionOf(name, "dagannoth rex") || EncounterDamage.versionOf(name, "dagannoth prime")
                    || EncounterDamage.versionOf(name, "dagannoth supreme"))
                    w[4] += java.util.Arrays.stream(w).sum(); // Spinolyps
                double sum = java.util.Arrays.stream(w).sum();
                if (sum == 0) return new EncounterObjective(tank, 0, 0, 0, i -> 0, "No reviewed exposure, retain DPS");
                return new EncounterObjective(tank, .05, .09, .06,
                    i -> (w[0]*i.getStabDef()+w[1]*i.getSlashDef()+w[2]*i.getCrushDef()
                        +w[3]*i.getMagicDef()+w[4]*i.getRangedDef())/sum, "Use known attack styles and prayer economy");
        }
    }

    public double minimum(double reference) { return reference * floor; }

    // At constant prayer use, drain per damage is proportional to 1 / (DPS * (30 + bonus)).
    // Diminishing returns on equipment bonuses avoid treating every point as a fixed HP saving.
    double score(Loadout loadout, double dps) {
        if (!(dps > 0)) return Double.NEGATIVE_INFINITY;
        double armour = 0;
        int prayer = 0, accuracy = 0;
        for (Slot slot : SLOTS) {
            GearItem item = loadout.get(slot);
            if (item == null) continue;
            armour += defence.applyAsDouble(item);
            prayer += item.getPrayerBonus();
            accuracy += item.getMagicBonus();
        }
        double output = Math.log(dps);
        // Keep recovery valuable when firing ammunition. At Scorpia, a missed freeze
        // matters independently of ordinary DPS, including when using a powered staff.
        boolean recovery = WeaponRules.firesAmmoSlot(loadout.getWeapon())
            && WeaponRules.isAmmoRecoveryCape(loadout.get(Slot.CAPE));
        double control = freeze ? (defensive ? .13 : .08) * Math.log(Math.max(1, accuracy + 64)) : 0;
        return output + control + (recovery ? .08 : 0) + armourWeight * Math.log(128 + Math.max(-100, armour))
            + prayerWeight * (output + Math.log(30 + Math.max(0, prayer)));
    }

    private static final Slot[] SLOTS = Slot.values();

    public double score(SetupResult result) {
        return score(result.getLoadout(), result.wornDps().getDps());
    }

    public String explain(SetupResult baseline, SetupResult selected) {
        double top = baseline.wornDps().getDps(), chosen = selected.wornDps().getDps();
        double armour = 0;
        int prayer = 0;
        for (Slot slot : SLOTS) {
            GearItem before = baseline.getLoadout().get(slot), after = selected.getLoadout().get(slot);
            if (before != null) { armour -= defence.applyAsDouble(before); prayer -= before.getPrayerBonus(); }
            if (after != null) { armour += defence.applyAsDouble(after); prayer += after.getPrayerBonus(); }
        }
        return COMPARISON + String.format(Locale.ROOT, "%s · %s. %.2f vs %.2f DPS (%+.1f%%), %+.1f weighted defence, %+d prayer.",
            defensive ? "Defensive" : "Balanced", reason, chosen, top, 100*(chosen/top-1), armour, prayer);
    }
}
