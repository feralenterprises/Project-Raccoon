package gg.feral.burrow.core;

import gg.feral.burrow.gearlab.TptOptimizerBridge;
import gg.feral.burrow.gearlab.calc.SetupResult;
import java.util.Locale;

/**
 * TPT-PARITY-W02: the combat figures Best Gear Setup shows under a setup: DPS, thrall DPS, max hit, accuracy,
 * average hit, attack speed, time to kill and kills per hour.
 *
 * <p>TTK and KPH follow the reference panel's own arithmetic, verified against the owner's Graardor screenshots:
 * TTK = boss Hitpoints / DPS (thrall excluded), KPH = 3600 / TTK. No respawn, banking, specials or prayer drain is
 * included, so KPH is a damage-only rate, not a trip rate.
 */
public final class CombatResult {
	private final double dps;
	private final double thrallDps;
	private final int maxHit;
	private final double accuracy;
	private final double averageHit;
	private final double speedSeconds;
	private final int monsterHp;
	private final String attackType;
	public CombatResult(double dps, double thrallDps, int maxHit, double accuracy, double averageHit, double speedSeconds, int monsterHp, String attackType) {
		this.dps = dps;
		this.thrallDps = thrallDps;
		this.maxHit = maxHit;
		this.accuracy = accuracy;
		this.averageHit = averageHit;
		this.speedSeconds = speedSeconds;
		this.monsterHp = monsterHp;
		this.attackType = attackType;
	}
	public double dps() { return dps; }
	public double thrallDps() { return thrallDps; }
	public int maxHit() { return maxHit; }
	public double accuracy() { return accuracy; }
	public double averageHit() { return averageHit; }
	public double speedSeconds() { return speedSeconds; }
	public int monsterHp() { return monsterHp; }
	public String attackType() { return attackType; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof CombatResult)) return false;
		CombatResult o = (CombatResult) other;
		return Double.compare(dps, o.dps) == 0 && Double.compare(thrallDps, o.thrallDps) == 0 && maxHit == o.maxHit && Double.compare(accuracy, o.accuracy) == 0 && Double.compare(averageHit, o.averageHit) == 0 && Double.compare(speedSeconds, o.speedSeconds) == 0 && monsterHp == o.monsterHp && java.util.Objects.equals(attackType, o.attackType);
	}
	@Override public int hashCode() { return java.util.Objects.hash(dps, thrallDps, maxHit, accuracy, averageHit, speedSeconds, monsterHp, attackType); }
	@Override public String toString() { return "CombatResult[" + "dps=" + dps + ", " + "thrallDps=" + thrallDps + ", " + "maxHit=" + maxHit + ", " + "accuracy=" + accuracy + ", " + "averageHit=" + averageHit + ", " + "speedSeconds=" + speedSeconds + ", " + "monsterHp=" + monsterHp + ", " + "attackType=" + attackType + "]"; }

    public static CombatResult of(SetupResult r, String target) { return of(r,target,shownDps(r)); }
    /**
     * OUTFITTER-SWEEP-02 L7 (Lizardman live: 7.42 DPS included Magic shortbow (i) specials that the plan never packs):
     * when the special needs a weapon, off-hand or ammo switch, the shown DPS is the worn setup's ordinary attacks.
     */
    public static gg.feral.burrow.gearlab.calc.DpsResult shownDps(SetupResult r) {
        var sp=r.getSpecial();
        return sp!=null && sp.getOrdinary()!=null && sp.isSwitch(r.getLoadout())?sp.getOrdinary():r.getDps();
    }
    public static CombatResult of(SetupResult r, String target, gg.feral.burrow.gearlab.calc.DpsResult d) {
        double thrall=r.getThrall()==null?0:r.getThrall().getDps();
        return new CombatResult(d.getDps(),thrall,d.getMaxHit(),d.getAccuracy(),d.getAverageHit(),
            d.getAttackSpeedTicks()*0.6,TptOptimizerBridge.monsterHitpoints(target),
            r.getAttackType()==null?"":r.getAttackType().name().toLowerCase(Locale.ROOT));
    }
    /** Seconds to kill from full health; NaN when Hitpoints or DPS is unknown. */
    public double ttkSeconds() { return monsterHp<=0 || dps<=0?Double.NaN:monsterHp/dps; }
    public double killsPerHour() { double t=ttkSeconds(); return Double.isNaN(t)?Double.NaN:3600.0/t; }
    public String line() {
        StringBuilder sb=new StringBuilder(String.format(Locale.ROOT,"Result: %.3f DPS",dps));
        if(thrallDps>0) sb.append(String.format(Locale.ROOT," (incl. thrall +%.3f)",thrallDps));
        // Accuracy is a 0-1 fraction in the engine; printed as a percentage.
        sb.append(String.format(Locale.ROOT," · max hit %d · accuracy %.1f%% · avg hit %.2f · speed %.2fs",
            maxHit,accuracy*100.0,averageHit,speedSeconds));
        if(!Double.isNaN(ttkSeconds()))
            sb.append(String.format(Locale.ROOT," · TTK ~%.1fs · est. KPH %.1f (damage only)",ttkSeconds(),killsPerHour()));
        if(!attackType.isEmpty()) sb.append(" · ").append(attackType);
        return sb.toString();
    }
}
