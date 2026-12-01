package gg.feral.burrow.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * WILD-001: estimated GP lost on a Wilderness death (owner decision 2026-11-30: the budget is estimated loss, never total
 * carried value; unknowns are conservative). Pure and thread-safe.
 *
 * <p>Death mechanics used, and only these: the shared {@link WildernessDeathRisk.Scenario} set, where an unskulled
 * player keeps 3 items, a skulled player 0, and Protect Item keeps 1 more ({@code Scenario.slots()}), chosen from the
 * most valuable. Everything else is uncertain and is bounded, never assumed:
 * <ul>
 * <li>Whether a unit of a stack can fill a kept slot is not verified, so the highest loss lets only single units be
 * kept and the lowest loss lets any unit be kept.</li>
 * <li>A price is a range {@code [low, high]}; the kept items are the most valuable by the game's own valuation, which
 * the range brackets.</li>
 * <li>An item whose death outcome is not verified (untradeable, degrading, transforming, or tradeable flag unread) or
 * whose price is missing makes the highest loss unknown. The lowest loss leaves it out and stays valid: it can only
 * add loss of its own or take a kept slot from a verified item.</li>
 * </ul>
 * So for kept count {@code k}: {@code high = Σ qty·high − top_k(low over single units)} and
 * {@code low = max(0, Σ qty·low − top_k(high over all units))}, over the verified, priced items only for {@code low}.
 */
public final class WildernessLoss {
	private WildernessLoss() {}

	/** What a death does to an item, as far as the evidence verifies. */
	public enum Fate {
		/** Tradeable with no known transformation: kept if among the most valuable, otherwise lost. */
		STANDARD,
		/** Untradeable, transforming, or not read: its outcome on death is not verified. */
		UNVERIFIED
	}

	/** One carried item (worn or in the inventory, switches included). */
	public static final class Carried {
		public final int id;
		public final long quantity;
		/** Per-unit price range, or null when the price is missing. */
		public final Long low, high;
		public final Fate fate;
		public final String name;

		public Carried(int id, long quantity, Long low, Long high, Fate fate, String name) {
			if (quantity <= 0) throw new IllegalArgumentException("quantity " + quantity);
			if ((low == null) != (high == null)) throw new IllegalArgumentException("a price range is complete or missing");
			if (low != null && (low < 0 || high < low)) throw new IllegalArgumentException("price range " + low + ".." + high);
			this.id = id; this.quantity = quantity; this.low = low; this.high = high;
			this.fate = java.util.Objects.requireNonNull(fate);
			this.name = name == null || name.isEmpty() ? "item " + id : name;
		}

		boolean priced() { return low != null; }
		boolean certain() { return priced() && fate == Fate.STANDARD; }
	}

	/** One scenario's estimate: {@code low} is always a valid lower bound; {@code high} is null when unknown. */
	public static final class Estimate {
		public final WildernessDeathRisk.Scenario scenario;
		public final int kept;
		public final long low;
		public final Long high;
		/** Why the highest loss is unknown (item names and reasons); empty when known. */
		public final List<String> unknown;

		Estimate(WildernessDeathRisk.Scenario scenario, int kept, long low, Long high, List<String> unknown) {
			this.scenario = scenario; this.kept = kept; this.low = low; this.high = high;
			this.unknown = Collections.unmodifiableList(new ArrayList<>(unknown));
		}

		public boolean known() { return high != null; }
		@Override public String toString() { return scenario + "[k=" + kept + " " + low + ".." + high + " " + unknown + "]"; }
	}

	/** Every scenario, in the shared order. */
	public static List<Estimate> estimate(List<Carried> carried) {
		List<Estimate> out = new ArrayList<>();
		for (WildernessDeathRisk.Scenario sc : WildernessDeathRisk.Scenario.values()) out.add(estimate(carried, sc));
		return out;
	}

	public static Estimate estimate(List<Carried> carried, WildernessDeathRisk.Scenario scenario) {
		return estimate(carried, scenario, scenario.slots());
	}

	static Estimate estimate(List<Carried> carried, WildernessDeathRisk.Scenario scenario, int k) {
		if (carried != null) return new Estimate(scenario, k, 0L, null, List.of("estimated GP loss is not calculated yet")); // WILD-001.2 red scaffold
		List<String> unknown = new ArrayList<>();
		long totalLow = 0, totalHigh = 0;
		List<Long> singleLows = new ArrayList<>(), unitHighs = new ArrayList<>();
		for (Carried c : carried) {
			if (c.fate != Fate.STANDARD) unknown.add(c.name + ": death outcome not verified");
			else if (!c.priced()) unknown.add(c.name + ": no price");
			if (!c.certain()) continue; // an unverified item may be kept or converted: it never raises the lower bound
			totalLow = Math.addExact(totalLow, Math.multiplyExact(c.quantity, c.low));
			totalHigh = Math.addExact(totalHigh, Math.multiplyExact(c.quantity, c.high));
			// At most k units of one entry can ever be kept, so k copies are enough for the top-k.
			for (long i = 0; i < Math.min(c.quantity, k); i++) unitHighs.add(c.high);
			if (c.quantity == 1) singleLows.add(c.low);
		}
		long low = Math.max(0, totalLow - top(unitHighs, k));
		Long high = unknown.isEmpty() ? totalHigh - top(singleLows, k) : null;
		return new Estimate(scenario, k, low, high, unknown);
	}

	private static long top(List<Long> values, int k) {
		List<Long> sorted = new ArrayList<>(values);
		sorted.sort(Collections.reverseOrder());
		long sum = 0;
		for (int i = 0; i < Math.min(k, sorted.size()); i++) sum += sorted.get(i);
		return sum;
	}
}
