package gg.feral.burrow.gearlab.calc;

import gg.feral.burrow.gearlab.data.GearItem;
import gg.feral.burrow.gearlab.data.Monster;
import gg.feral.burrow.gearlab.data.Slot;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * BIB-001 Balanced: a proxy for what one kill costs in kill time, hitpoints and prayer, relative between candidate
 * loadouts of one search. It is an equipment comparison, never a survival, trip-length or supply prediction: healing
 * effects, ammunition, runes, food, potions and phase-specific protection are not counted.
 * <p>
 * Hitpoints: for each of the monster's own attacks (maximum hit from the data), the chance it lands against the
 * loadout's defence, times the kill time (1 / DPS; the monster's hitpoints and attack speed cancel). Typeless attacks
 * always land. Attacks blocked by the encounter's whole-fight protection prayer count as 0 unless they ignore prayer.
 * <p>
 * Solis review of #33, robustness: the data gives neither the monster's melee/ranged accuracy bonuses nor how often it
 * uses each attack. So every attack is a separate case (any mix of attacks lies between them), each at two accuracy
 * bounds: the standard formula with no accuracy bonus, and certain to hit. A candidate is better only when it is better
 * in every case ({@link #better}). Unknown or unrecognised attack data gives no estimate (null): the caller keeps DPS.
 * <p>
 * Prayer: kill time divided by the prayer-bonus drain resistance (1 + bonus / 30).
 * Balance: kill time, hitpoints and prayer weigh equally, each relative to the DPS setup's own value; a cost the DPS
 * setup does not have adds nothing. This equal weighting is a proposed proxy, not a practical efficiency model.
 */
public final class BalancedEstimate
{
	enum Kind { STAB, SLASH, CRUSH, MELEE, RANGED, MAGIC, TYPELESS, NONE, UNKNOWN }

	public static final class Cost
	{
		public final double seconds, prayer;
		/** Hitpoints per kill in each case (attack x accuracy bound), in a fixed order for one monster. */
		final double[] hitpoints;

		Cost(double seconds, double prayer, double[] hitpoints)
		{
			this.seconds = seconds;
			this.prayer = prayer;
			this.hitpoints = hitpoints;
		}

		/** Per case: time, hitpoints and prayer of a kill as shares of {@code dps}'s (the DPS setup); 3.0 = the DPS setup. */
		public double[] relativeTo(Cost dps)
		{
			double[] out = new double[hitpoints.length];
			for (int i = 0; i < out.length; i++)
				out[i] = !(seconds < Double.POSITIVE_INFINITY) ? Double.POSITIVE_INFINITY
					: part(seconds, dps.seconds) + part(hitpoints[i], dps.hitpoints[i]) + part(prayer, dps.prayer);
			return out;
		}

		public double hitpoints(int i) { return hitpoints[i]; }
		public int cases() { return hitpoints.length; }

		private static double part(double value, double baseline)
		{
			return baseline > 0 && baseline < Double.POSITIVE_INFINITY ? value / baseline : 0;
		}

		@Override
		public String toString()
		{
			return String.format(Locale.ROOT, "kill time %.4f, prayer %.4f, hitpoints %s (relative per kill)", seconds, prayer,
				java.util.Arrays.toString(hitpoints));
		}
	}

	/** True when {@code a} is lower than {@code b} in every case. */
	public static boolean better(double[] a, double[] b)
	{
		if (a == null || b == null || a.length != b.length || a.length == 0) return false;
		for (int i = 0; i < a.length; i++) if (!(a[i] < b[i] - 1e-9)) return false;
		return true;
	}

	private BalancedEstimate()
	{
	}

	static Kind kind(String style, int maxHit)
	{
		String s = style == null ? "" : style.toLowerCase(Locale.ROOT).trim();
		if ((s.equals("none") || s.equals("n/a")) && maxHit <= 0) return Kind.NONE;
		if (s.contains("typeless") || s.contains("dragonfire") || s.contains("breath")) return Kind.TYPELESS;
		if (s.equals("magic") || s.equals("magic (special)") || s.startsWith("magic (100% prayer penetration)")) return Kind.MAGIC;
		if (s.equals("ranged") || s.startsWith("ranged (100% prayer penetration)")) return Kind.RANGED;
		if (s.equals("stab") || s.startsWith("stab (100% prayer penetration)")) return Kind.STAB;
		if (s.equals("slash") || s.startsWith("slash (100% prayer penetration)")) return Kind.SLASH;
		if (s.equals("crush") || s.startsWith("crush (100% prayer penetration)")) return Kind.CRUSH;
		if (s.equals("melee")) return Kind.MELEE;
		return Kind.UNKNOWN; // mixed ("magical melee"), poison, bleed, "various", "all", "none" with a hit, …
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

	/** Standard accuracy (OSRS Wiki, "Damage per second"): one attack roll against one defence roll. */
	static double hitChance(long attackRoll, long defenceRoll)
	{
		return HitChance.single(Math.max(0, attackRoll), Math.max(0, defenceRoll));
	}

	/**
	 * The relative cost of one kill with {@code loadout} at {@code dps} against {@code monster}, or null when the monster's
	 * attacks are not known well enough to estimate (no attack data, or an attack this estimate does not recognise).
	 */
	public static Cost perKill(Monster monster, Loadout loadout, PlayerLevels levels, double dps, Set<String> protectedStyles)
	{
		Map<String, Monster.MonsterAttack> attacks = monster == null ? null : monster.getAttackStyles();
		if (attacks == null || attacks.isEmpty()) return null;
		double seconds = dps > 0 ? 1 / dps : Double.POSITIVE_INFINITY;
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
		java.util.List<Double> cases = new java.util.ArrayList<>();
		for (Map.Entry<String, Monster.MonsterAttack> e : new java.util.TreeMap<>(attacks).entrySet())
		{
			Monster.MonsterAttack a = e.getValue();
			if (a == null) return null;
			Kind k = kind(e.getKey(), a.getMaxHit());
			if (k == Kind.NONE) continue;
			if (k == Kind.UNKNOWN || a.getMaxHit() < 0) return null;
			double half = a.getMaxHit() / 2.0;
			boolean ignoresPrayer = e.getKey().toLowerCase(Locale.ROOT).contains("prayer penetration");
			String p = protection(k);
			if (p != null && !ignoresPrayer && protectedStyles != null && protectedStyles.contains(p)) { cases.add(0.0); continue; }
			if (a.isTypeless() || k == Kind.TYPELESS) { cases.add(seconds * half); continue; }
			long attackRoll, defenceRoll;
			switch (k)
			{
				case MAGIC:
					attackRoll = (long) (monster.getMagicLevel() + 9) * (monster.getMagicAttackBonus() + 64);
					defenceRoll = (long) ((7 * mag + 3 * def) / 10 + 9) * (long) (magic + 64); // floor(0.7 Magic + 0.3 Defence), exact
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
			cases.add(seconds * hitChance(attackRoll, defenceRoll) * half); // the formula with no accuracy bonus
			cases.add(seconds * half);                                       // certain to hit
		}
		if (cases.isEmpty()) return null;
		double[] hp = new double[cases.size()];
		for (int i = 0; i < hp.length; i++) hp[i] = cases.get(i);
		return new Cost(seconds, seconds / (1 + Math.max(0, prayerBonus) / 30.0), hp);
	}

	/**
	 * Solis review of #33: the protection prayer a Wiki profile plans for the WHOLE fight, or null when that is not
	 * established. Only one entry that is exactly "Protect from Melee", "Protect from Missiles" or "Protect from Magic"
	 * counts; a qualifier ("when…", "except…", "with…"), a second protection entry, or any switching or reacting entry
	 * makes it unknown.
	 */
	public static Set<String> plannedProtection(java.util.List<String> prayers)
	{
		if (prayers == null) return null;
		String found = null;
		for (String p : prayers)
		{
			String s = p == null ? "" : p.trim().toLowerCase(Locale.ROOT);
			boolean mentions = s.contains("protect") || s.contains("switch") || s.contains("react");
			if (!mentions) continue;
			String style = s.equals("protect from melee") ? "melee" : s.equals("protect from missiles") ? "ranged"
				: s.equals("protect from magic") ? "magic" : null;
			if (style == null || found != null) return null;
			found = style;
		}
		return found == null ? null : Set.of(found);
	}
}
