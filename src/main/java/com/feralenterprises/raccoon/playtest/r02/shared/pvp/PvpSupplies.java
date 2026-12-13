package com.feralenterprises.raccoon.playtest.r02.shared.pvp;

import java.util.HashMap;
import java.util.Map;

/**
 * PVP-001: food items, Saradomin brew doses and other potion doses in a carried inventory. Item ids are copied from
 * the reviewed Burrow supply catalogue (playtest/combat {@code SupplyCatalog}, Wiki-checked 2026-11-06), which the
 * RuneLite-free R02 module cannot import. Items not listed are not supplies here (unknown is never counted as food).
 */
public final class PvpSupplies {
	private PvpSupplies() { }

	public static final class Counts {
		public final int food, brewDoses, otherDoses;
		Counts(int food, int brewDoses, int otherDoses) { this.food = food; this.brewDoses = brewDoses; this.otherDoses = otherDoses; }
	}

	private static final Map<Integer, Integer> FOOD = new HashMap<>();
	private static final Map<Integer, Integer> BREW = new HashMap<>();
	private static final Map<Integer, Integer> OTHER = new HashMap<>();

	static {
		for (int id : new int[] {385, 391, 13441, 3144, 7946, 373, 379, 11936, 7060, 397, 365, 32352, 32312, 29143, 7218, 333,
			24589, 24592, 24595}) FOOD.put(id, 1);
		doses(BREW, 6685, 6687, 6689, 6691);
		int[][] potions = {
			{2434, 139, 141, 143}, {3024, 3026, 3028, 3030}, {24598, 24601, 24603, 24605}, {5952, 5954, 5956, 5958},
			{12905, 12907, 12909, 12911}, {5943, 5945, 5947, 5949}, {2448, 181, 183, 185}, {2446, 175, 177, 179},
			{29824, 29827, 29830, 29833}, {12913, 12915, 12917, 12919}, {22209, 22212, 22215, 22218}, {21978, 21981, 21984, 21987},
			{11951, 11953, 11955, 11957}, {2452, 2454, 2456, 2458}, {12695, 12697, 12699, 12701}, {2444, 169, 171, 173},
			{22461, 22464, 22467, 22470}, {3040, 3042, 3044, 3046}, {23685, 23688, 23691, 23694}, {113, 115, 117, 119},
			{2436, 145, 147, 149}, {2440, 157, 159, 161}, {2442, 163, 165, 167}, {23733, 23736, 23739, 23742},
			{24635, 24638, 24641, 24644}, {23745, 23748, 23751, 23754}, {12625, 12627, 12629, 12631}, {29631, 29634, 29637, 29640}};
		for (int[] p : potions) doses(OTHER, p);
	}

	/** Ids best-first: 4-dose, 3-dose, 2-dose, 1-dose. */
	private static void doses(Map<Integer, Integer> into, int... ids) {
		for (int i = 0; i < ids.length; i++) into.put(ids[i], ids.length - i);
	}

	public static Counts count(Map<Integer, ? extends Number> inventory) {
		int food = 0, brew = 0, other = 0;
		for (Map.Entry<Integer, ? extends Number> e : inventory.entrySet()) {
			long qty = e.getValue() == null ? 0 : e.getValue().longValue();
			if (e.getKey() == null || qty <= 0) continue;
			int q = (int) Math.min(Integer.MAX_VALUE / 8, qty);
			Integer f = FOOD.get(e.getKey()), b = BREW.get(e.getKey()), o = OTHER.get(e.getKey());
			if (f != null) food += q;
			else if (b != null) brew += b * q;
			else if (o != null) other += o * q;
		}
		return new Counts(food, brew, other);
	}
}
