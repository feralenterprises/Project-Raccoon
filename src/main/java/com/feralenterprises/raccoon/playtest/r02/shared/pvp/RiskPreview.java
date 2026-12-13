package com.feralenterprises.raccoon.playtest.r02.shared.pvp;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * PVP-001: what the local player is carrying right now and what a PvP death would cost, before crossing the ditch.
 * Own items and own skull / Protect Item only. A GE-price <b>estimate</b> of the standard kept-items rule (3 most
 * valuable, +1 with Protect Item, 0 when skulled) that says so. Unpriced items are counted, never treated as free.
 * Exact outcomes stay with the Wilderness policy (WILD-001), which this does not replace.
 */
public final class RiskPreview {
	private RiskPreview() { }

	public enum Scenario {
		PROTECTED("Not skulled, Protect Item", false, true),
		UNSKULLED("Not skulled, no prayer", false, false),
		SKULLED_PROTECTED("Skulled, Protect Item", true, true),
		SKULLED("Skulled, no prayer", true, false);

		public final String label;
		final boolean skulled, protectItem;
		Scenario(String label, boolean skulled, boolean protectItem) { this.label = label; this.skulled = skulled; this.protectItem = protectItem; }
		public int keptSlots() { return (skulled ? 0 : 3) + (protectItem ? 1 : 0); }
	}

	public static final class Line {
		public final Scenario scenario;
		public final boolean current;
		public final String text;
		/** GE estimate of what is lost; null when it could not be totalled. */
		public final Long risk;
		/** Distinct names of the items kept, most valuable first. */
		public final List<String> kept;
		/** The kept items' ids, in the same order as {@link #kept}, for their in-game icons. */
		public final List<Integer> keptIds;
		/** How many of each kept item are kept, same order as {@link #keptIds} (a stack can fill several slots). */
		public final List<Integer> keptCounts;
		Line(Scenario scenario, boolean current, String text, Long risk, List<String> kept, List<Integer> keptIds, List<Integer> keptCounts) {
			this.scenario = scenario; this.current = current; this.text = text; this.risk = risk; this.kept = List.copyOf(kept);
			this.keptIds = List.copyOf(keptIds);
			this.keptCounts = List.copyOf(keptCounts);
		}
		@Override public boolean equals(Object o) {
			return o instanceof Line && ((Line) o).scenario == scenario && ((Line) o).current == current && ((Line) o).text.equals(text);
		}
		@Override public int hashCode() { return Objects.hash(scenario, current, text); }
	}

	public static final class Result {
		public final boolean available;
		public final String state, carried;
		public final List<Line> lines;
		public final List<String> notes;
		Result(boolean available, String state, String carried, List<Line> lines, List<String> notes) {
			this.available = available;
			this.state = state;
			this.carried = carried;
			this.lines = List.copyOf(lines);
			this.notes = List.copyOf(notes);
		}
		public static Result unavailable(String why) { return new Result(false, "", "", List.of(), List.of(why)); }
		@Override public boolean equals(Object o) {
			if (!(o instanceof Result)) return false;
			Result r = (Result) o;
			return r.available == available && r.state.equals(state) && r.carried.equals(carried) && r.lines.equals(lines) && r.notes.equals(notes);
		}
		@Override public int hashCode() { return Objects.hash(available, state, carried, lines, notes); }
	}

	private static final class Unit {
		final int id;
		final long price;
		Unit(int id, long price) { this.id = id; this.price = price; }
	}

	/**
	 * {@code carried}: worn plus inventory (id to quantity). {@code prices}/{@code names}: what the glue read for those
	 * items (missing = unknown). {@code skulled}/{@code protectItem} null = unknown. {@code area} null outside PvP areas.
	 */
	public static Result assess(Map<Integer, Long> carried, Map<Integer, Long> prices, Map<Integer, String> names,
			Boolean skulled, Boolean protectItem, PvpMode area) {
		if (carried == null) return Result.unavailable("Inventory and equipment not read yet.");
		String state = "Now: " + (skulled == null ? "skull unknown" : skulled ? "skulled" : "not skulled")
			+ " · Protect Item " + (protectItem == null ? "unknown" : protectItem ? "on" : "off");
		if (area != null && area.practice())
			return new Result(true, state, "", List.of(), List.of("Nothing is at risk in " + area.label + "."));

		List<Unit> units = new ArrayList<>();
		int unpriced = 0;
		long total = 0;
		boolean overflow = false;
		for (Map.Entry<Integer, Long> e : carried.entrySet()) {
			long qty = e.getValue() == null ? 0 : e.getValue();
			if (e.getKey() == null || e.getKey() <= 0 || qty <= 0) continue;
			Long price = prices == null ? null : prices.get(e.getKey());
			if (price == null || price <= 0) { unpriced++; continue; }
			try { total = Math.addExact(total, Math.multiplyExact(price, qty)); }
			catch (ArithmeticException tooLarge) { overflow = true; }
			// Only the top four units can ever be kept, so four copies of each item are enough for ranking.
			for (long i = 0; i < Math.min(qty, 4); i++) units.add(new Unit(e.getKey(), price));
		}
		if (units.isEmpty() && unpriced == 0) return new Result(true, state, "Carrying nothing of value.", List.of(), List.of());
		units.sort(Comparator.comparingLong((Unit u) -> u.price).reversed().thenComparingInt(u -> u.id));

		List<Line> lines = new ArrayList<>();
		for (Scenario s : Scenario.values()) {
			boolean current = skulled != null && protectItem != null && s.skulled == skulled && s.protectItem == protectItem;
			int slots = Math.min(s.keptSlots(), units.size());
			long keptValue = 0;
			LinkedHashSet<String> keptNames = new LinkedHashSet<>();
			java.util.LinkedHashMap<Integer, Integer> keptIds = new java.util.LinkedHashMap<>();
			for (int i = 0; i < slots; i++) {
				keptValue += units.get(i).price;
				if (keptIds.merge(units.get(i).id, 1, Integer::sum) == 1) keptNames.add(name(names, units.get(i).id));
			}
			lines.add(new Line(s, current, estimate(s, units, total, overflow, names), overflow ? null : Math.max(0, total - keptValue),
				new ArrayList<>(keptNames), new ArrayList<>(keptIds.keySet()), new ArrayList<>(keptIds.values())));
		}
		List<String> notes = new ArrayList<>();
		notes.add("GE estimate. Untradeable and always-kept items aren't modelled; open Items Kept on Death for the exact answer.");
		// A looting bag's contents are lost on a PvP death; Raccoon does not read inside the bag (11941 closed, 22586 open).
		if (carried.containsKey(11941) || carried.containsKey(22586))
			notes.add("A looting bag is lost on a PvP death with its contents, which aren't counted here.");
		if (unpriced > 0) notes.add(unpriced + (unpriced == 1 ? " item has" : " items have") + " no GE price and "
			+ (unpriced == 1 ? "is" : "are") + " not counted.");
		String carriedText = overflow ? "Carrying more than Raccoon can total." : "Carrying ~" + gp(total) + " (GE)";
		return new Result(true, state, carriedText, lines, notes);
	}

	private static String estimate(Scenario s, List<Unit> units, long total, boolean overflow, Map<Integer, String> names) {
		int slots = Math.min(s.keptSlots(), units.size());
		long kept = 0;
		LinkedHashSet<String> keptNames = new LinkedHashSet<>();
		for (int i = 0; i < slots; i++) { kept += units.get(i).price; keptNames.add(name(names, units.get(i).id)); }
		String keep = keptNames.isEmpty() ? "Keep nothing" : "Keep " + String.join(", ", keptNames);
		if (overflow) return keep + " · risk too large to total (estimate)";
		return keep + " · risk ~" + gp(Math.max(0, total - kept)) + " (estimate)";
	}

	private static String name(Map<Integer, String> names, int id) {
		String n = names == null ? null : names.get(id);
		return n == null || n.isEmpty() ? "item " + id : n;
	}

	public static String gp(long value) {
		if (value >= 10_000_000L) return String.format(Locale.ROOT, "%.0fM", value / 1_000_000d);
		if (value >= 1_000_000L) return String.format(Locale.ROOT, "%.1fM", value / 1_000_000d);
		if (value >= 10_000L) return String.format(Locale.ROOT, "%.0fk", value / 1_000d);
		return String.format(Locale.ROOT, "%,d gp", value);
	}
}
