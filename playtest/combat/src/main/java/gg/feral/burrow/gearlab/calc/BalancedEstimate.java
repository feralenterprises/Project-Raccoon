package gg.feral.burrow.gearlab.calc;

import gg.feral.burrow.gearlab.data.GearItem;
import gg.feral.burrow.gearlab.data.Monster;
import gg.feral.burrow.gearlab.data.Slot;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * BIB-001 Balanced: what one kill costs in hitpoints and prayer, relative between candidate loadouts of one search.
 * <p>
 * Hitpoints: the monster's own attack styles, max hits and weightings, each hit chance from the standard accuracy
 * formula against the loadout's defence, times the kill time (1 / DPS; the monster's hitpoints and attack speed are the
 * same for every candidate, so they cancel). Typeless attacks always land, so damage lost is never "free". Styles the
 * encounter's planned protection prayer blocks count as 0 unless the attack ignores prayer. Offensive bonuses the
 * monster data lacks count as 0.
 * <p>
 * Prayer: kill time divided by the prayer-bonus drain resistance (1 + bonus / 30).
 * <p>
 * Balance: kill time, hitpoints and prayer weigh equally, each relative to the DPS setup's own value
 * ({@link Cost#relativeTo}); a cost the DPS setup does not have (for example hitpoints when every attack is prayed
 * against) adds nothing. Lower is better. No DPS margin is involved.
 * <p>
 * An estimate for comparing equipment: never a survival, damage-taken or supply-count prediction.
 */
public final class BalancedEstimate
{
	enum Kind { STAB, SLASH, CRUSH, MELEE, RANGED, MAGIC, TYPELESS, NONE }

	/** Protection prayer styles: "melee", "ranged", "magic". */
	public static final Set<String> PROTECTABLE = Set.of("melee", "ranged", "magic");

	public static final class Cost
	{
		public final double seconds, hitpoints, prayer;

		Cost(double seconds, double hitpoints, double prayer)
		{
			this.seconds = seconds;
			this.hitpoints = hitpoints;
			this.prayer = prayer;
		}

		/** Time, hitpoints and prayer of a kill, each as a share of {@code dps}'s (the DPS setup); 3.0 = the DPS setup. */
		/** Red baseline accessors for the review tests (one case, no robustness). */
		public int cases() { return 1; }
		public double hitpoints(int i) { return hitpoints; }

		public double relativeTo(Cost dps)
		{
			if (!(seconds < Double.POSITIVE_INFINITY)) return Double.POSITIVE_INFINITY;
			return part(seconds, dps.seconds) + part(hitpoints, dps.hitpoints) + part(prayer, dps.prayer);
		}

		private static double part(double value, double baseline)
		{
			return baseline > 0 && baseline < Double.POSITIVE_INFINITY ? value / baseline : 0;
		}

		@Override
		public String toString()
		{
			return String.format(Locale.ROOT, "kill time %.4f, hp %.4f, prayer %.4f (relative per kill)", seconds, hitpoints, prayer);
		}
	}

	private BalancedEstimate()
	{
	}

	static Kind kind(String style)
	{
		String s = style == null ? "" : style.toLowerCase(Locale.ROOT);
		if (s.equals("none") || s.equals("n/a")) return Kind.NONE;
		if (s.contains("typeless") || s.contains("dragonfire") || s.contains("breath") || s.contains("poison")
			|| s.contains("bleed") || s.contains("various") || s.equals("all")) return Kind.TYPELESS;
		if (s.contains("magic")) return Kind.MAGIC;
		if (s.contains("ranged")) return Kind.RANGED;
		if (s.contains("stab")) return Kind.STAB;
		if (s.contains("slash")) return Kind.SLASH;
		if (s.contains("crush")) return Kind.CRUSH;
		if (s.contains("melee")) return Kind.MELEE;
		return Kind.TYPELESS;
	}

	static String protection(Kind k)
	{
		switch (k)
		{
			case STAB: case SLASH: case CRUSH: case MELEE: return "melee";
			case RANGED: return "ranged";
			case MAGIC: return "magic";
			default: return null;
		}
	}

	/** The relative cost of one kill with {@code loadout} at {@code dps} against {@code monster}. */
	public static Cost perKill(Monster monster, Loadout loadout, PlayerLevels levels, double dps, Set<String> protectedStyles)
	{
		if (dps <= 0) return new Cost(Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY);
		double seconds = 1 / dps;
		double stab = 0, slash = 0, crush = 0, magic = 0, ranged = 0, prayerBonus = 0;
		for (Slot slot : Slot.values())
		{
			GearItem item = loadout.get(slot);
			if (item == null) continue;
			stab += item.getStabDef();
			slash += item.getSlashDef();
			crush += item.getCrushDef();
			magic += item.getMagicDef();
			ranged += item.getRangedDef();
			prayerBonus += item.getPrayerBonus();
		}
		int def = levels == null ? 99 : levels.getDefence(), mag = levels == null ? 99 : levels.getMagic();
		double hit = 0, weights = 0;
		Map<String, Monster.MonsterAttack> attacks = monster == null ? null : monster.getAttackStyles();
		if (attacks != null)
		{
			for (Map.Entry<String, Monster.MonsterAttack> e : attacks.entrySet())
			{
				Monster.MonsterAttack a = e.getValue();
				Kind k = kind(e.getKey());
				if (a == null || k == Kind.NONE || a.getMaxHit() <= 0) continue;
				double w = a.getWeighting() > 0 ? a.getWeighting() : 1;
				weights += w;
				String lower = e.getKey().toLowerCase(Locale.ROOT);
				boolean ignoresPrayer = lower.contains("prayer penetration");
				String p = protection(k);
				if (p != null && !ignoresPrayer && protectedStyles != null && protectedStyles.contains(p)) continue;
				double chance;
				if (a.isTypeless() || k == Kind.TYPELESS) chance = 1;
				else
				{
					long attackRoll, defenceRoll;
					switch (k)
					{
						case MAGIC:
							attackRoll = (long) (monster.getMagicLevel() + 9) * (monster.getMagicAttackBonus() + 64);
							defenceRoll = (long) ((int) (0.7 * mag + 0.3 * def) + 9) * (long) (magic + 64);
							break;
						case RANGED:
							attackRoll = (long) (monster.getRangedLevel() + 9) * 64;
							defenceRoll = (long) (def + 9) * (long) (ranged + 64);
							break;
						default:
							attackRoll = (long) (monster.getAttackLevel() + 9) * 64;
							double bonus = k == Kind.STAB ? stab : k == Kind.SLASH ? slash : k == Kind.CRUSH ? crush : Math.min(stab, Math.min(slash, crush));
							defenceRoll = (long) (def + 9) * (long) (bonus + 64);
					}
					chance = HitChance.single(Math.max(0, attackRoll), Math.max(0, defenceRoll));
				}
				hit += w * chance * a.getMaxHit() / 2.0;
			}
		}
		double perAttack = weights > 0 ? hit / weights : 0;
		return new Cost(seconds, perAttack * seconds, seconds / (1 + Math.max(0, prayerBonus) / 30.0));
	}

	/**
	 * The protection prayers a Wiki profile plans for the whole fight ("Protect from Melee/Missiles/Magic" at the start of
	 * an entry). Conditional or phase-switched protection ("Switch protection by phase", "React to…") is not evidence.
	 */
	public static Set<String> plannedProtection(java.util.List<String> prayers)
	{
		java.util.Set<String> out = new java.util.TreeSet<>();
		if (prayers == null) return out;
		for (String p : prayers)
		{
			String s = p == null ? "" : p.trim().toLowerCase(Locale.ROOT);
			if (s.startsWith("protect from melee")) out.add("melee");
			else if (s.startsWith("protect from missiles")) out.add("ranged");
			else if (s.startsWith("protect from magic")) out.add("magic");
		}
		return out;
	}
}
