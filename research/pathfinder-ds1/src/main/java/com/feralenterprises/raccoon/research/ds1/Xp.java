package com.feralenterprises.raccoon.research.ds1;

/** The standard OSRS experience table (levels 1-99) and the combat level formula. */
public final class Xp {
	private Xp() {}

	private static final long[] TABLE = new long[100];

	static {
		double points = 0;
		TABLE[1] = 0;
		for (int lvl = 1; lvl < 99; lvl++) {
			points += Math.floor(lvl + 300.0 * Math.pow(2.0, lvl / 7.0));
			TABLE[lvl + 1] = (long) Math.floor(points / 4);
		}
	}

	public static long forLevel(int level) {
		if (level < 1 || level > 99) throw new IllegalArgumentException("level " + level);
		return TABLE[level];
	}

	public static int levelFor(long xp) {
		if (xp < 0) throw new IllegalArgumentException("xp " + xp);
		int lvl = 1;
		while (lvl < 99 && TABLE[lvl + 1] <= xp) lvl++;
		return lvl;
	}

	/** Combat level from the seven combat skill levels (Wiki formula). */
	public static int combatLevel(int att, int str, int def, int hp, int range, int prayer, int magic) {
		double base = 0.25 * (def + hp + Math.floor(prayer / 2.0));
		double melee = 0.325 * (att + str);
		double ranged = 0.325 * Math.floor(range * 1.5);
		double mage = 0.325 * Math.floor(magic * 1.5);
		return (int) Math.floor(base + Math.max(melee, Math.max(ranged, mage)));
	}
}
