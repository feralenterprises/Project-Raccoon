package com.feralenterprises.raccoon.playtest.r02.shared.pvp;

import java.util.ArrayList;
import gg.feral.burrow.core.WildernessDeathRisk;
import java.util.TreeMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** View data for the shared Wilderness death-risk engine. */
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
		WildernessDeathRisk.Scenario modelScenario() {
			if (skulled) return protectItem ? WildernessDeathRisk.Scenario.PKED_SKULLED_PROTECT : WildernessDeathRisk.Scenario.PKED_SKULLED;
			return protectItem ? WildernessDeathRisk.Scenario.PKED : WildernessDeathRisk.Scenario.PKED_NO_PRAYER;
		}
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
			return o instanceof Line && ((Line) o).scenario == scenario && ((Line) o).current == current && ((Line) o).text.equals(text)
				&& Objects.equals(((Line) o).risk, risk) && ((Line) o).keptIds.equals(keptIds)
				&& ((Line) o).keptCounts.equals(keptCounts) && ((Line) o).kept.equals(kept);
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

	public static Result assess(Map<Integer, Long> carried, Map<Integer, Long> prices, Map<Integer, String> names,
			Boolean skulled, Boolean protectItem, PvpMode area, Integer depth, WildernessDeathRisk deathRisk) {
		if (carried == null) return Result.unavailable("Inventory and equipment not read yet.");
		String state = "Now: " + (skulled == null ? "skull unknown" : skulled ? "skulled" : "not skulled")
			+ " · Protect Item " + (protectItem == null ? "unknown" : protectItem ? "on" : "off");
		if (area != null && area.practice())
			return new Result(true, state, "", List.of(), List.of("Nothing is at risk in " + area.label + "."));

		Map<Integer, Integer> kit = new TreeMap<>();
		try {
			for (var item : carried.entrySet()) {
				if (item.getKey() > 0 && item.getValue() > 0) kit.put(item.getKey(), Math.toIntExact(item.getValue()));
			}
		} catch (ArithmeticException overflow) {
			return Result.unavailable("Carried quantities exceed the supported range.");
		}
		if (kit.isEmpty()) return new Result(true, state, "Inventory and equipment are empty.", List.of(), List.of());
		Map<Integer, String> itemNames = names == null ? Map.of() : names;
		WildernessDeathRisk model = (deathRisk == null ? WildernessDeathRisk.standardRules() : deathRisk).withPrices(prices);
		List<Line> lines = new ArrayList<>();
		List<String> notes = new ArrayList<>();
		for (Scenario scenario : Scenario.values()) {
			boolean current = skulled != null && protectItem != null
				&& scenario.skulled == skulled && scenario.protectItem == protectItem;
			WildernessDeathRisk.Line result = model.assessPvp(scenario.modelScenario(), kit, itemNames, depth);
			List<Integer> keptIds = new ArrayList<>();
			if (result.known()) {
				keptIds.addAll(result.prediction().protectedIds());
				result.prediction().outcomes().forEach((id, outcome) -> {
					if ("KEPT".equals(outcome.section()) && !keptIds.contains(id)) keptIds.add(id);
				});
			}
			keptIds.sort(Integer::compareTo);
			Long risk = result.known() ? result.prediction().guideRisk() : result.estimatedLoss();
			lines.add(new Line(scenario, current, result.text(), risk,
				keptIds.stream().map(id -> name(itemNames, id)).collect(java.util.stream.Collectors.toList()), keptIds,
				keptIds.stream().map(kit::get).collect(java.util.stream.Collectors.toList())));
			if (current || risk == null) notes.add(scenario.label + " · " + result.text());
		}
		if (kit.containsKey(11941) || kit.containsKey(22586)) notes.add("Looting bag contents are unobserved.");
		if (kit.keySet().stream().anyMatch(gg.feral.burrow.core.RunePouchEvidence::isPouch))
			notes.add("Rune pouch contents are at risk separately.");
		return new Result(true, state, "", lines, notes);
	}

	private static String name(Map<Integer, String> names, int id) {
		String n = names == null ? null : names.get(id);
		return n == null || n.isEmpty() ? "item " + id : n;
	}

}
