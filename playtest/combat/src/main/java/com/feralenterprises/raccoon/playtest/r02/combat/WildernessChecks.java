package com.feralenterprises.raccoon.playtest.r02.combat;

import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Cell;
import com.feralenterprises.raccoon.playtest.r02.shared.WildernessCheck;
import gg.feral.burrow.core.NeverRisk;
import gg.feral.burrow.core.WildernessDeathRisk;
import gg.feral.burrow.core.WildernessLoss;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * WILD-001: the Wilderness reading of one setup (equipment and inventory cells, switches included) from the snapshot's
 * own evidence. It reports only; it never changes the setup. Missing critical evidence is unknown, never safe.
 */
final class WildernessChecks {
	private WildernessChecks() {}

	/**
	 * The scenarios a budget is checked against. Which ones count, and whether a planned skull status may drop the
	 * skulled ones, is an open owner decision (docs/WILD-001-WILDERNESS.md, D4); until it is made every scenario counts,
	 * the conservative reading. Protect Item never lowers the verdict: the worst counted scenario decides.
	 */
	static final Set<WildernessDeathRisk.Scenario> COUNTED = EnumSet.allOf(WildernessDeathRisk.Scenario.class);

	static WildernessCheck check(FixtureSnapshot s, List<Cell> gear, List<Cell> inventory, NeverRisk never, Long budget) {
		return check(s, gear, inventory, never, budget, COUNTED);
	}

	static WildernessCheck check(FixtureSnapshot s, List<Cell> gear, List<Cell> inventory, NeverRisk never, Long budget,
			Set<WildernessDeathRisk.Scenario> counted) {
		Map<Integer, Long> carried = carried(gear, inventory);
		Map<Integer, String> names = names(gear, inventory, s);
		List<String> unknowns = new ArrayList<>();
		List<String> conflicts = new ArrayList<>();
		if (never == null) unknowns.add("your Never Risk items could not be read");
		else for (int id : never.conflicts(carried.keySet())) conflicts.add(names.getOrDefault(id, "item " + id));
		List<WildernessLoss.Estimate> estimates = WildernessLoss.estimate(lossItems(s, carried, names));
		List<WildernessCheck.Scenario> scenarios = new ArrayList<>();
		List<String> itemUnknowns = new ArrayList<>();
		for (WildernessLoss.Estimate e : estimates) {
			scenarios.add(new WildernessCheck.Scenario(e.scenario.label + (counted.contains(e.scenario) ? "" : " (not counted)"),
				e.low, e.high, String.join("; ", e.unknown)));
			for (String u : e.unknown) if (!itemUnknowns.contains(u)) itemUnknowns.add(u);
		}
		unknowns.addAll(itemUnknowns);
		WildernessCheck.Verdict verdict = verdict(!conflicts.isEmpty(), never == null, estimates, counted, budget);
		if (verdict == WildernessCheck.Verdict.UNKNOWN && unknowns.isEmpty())
			unknowns.add(counted.isEmpty() ? "no death scenario is counted" : "the estimated loss range straddles your budget");
		return new WildernessCheck(verdict, conflicts, unavailable(s, carried, names), scenarios, budget, unknowns);
	}

	/**
	 * Most severe first: a Never Risk item; a counted scenario whose lowest loss is over the budget; anything unknown
	 * (unread Never Risk list, an unknown highest loss, or a range straddling the budget); no budget; within budget only
	 * when every counted scenario's highest loss is at most the budget. Equal to the budget is within.
	 */
	static WildernessCheck.Verdict verdict(boolean conflict, boolean neverUnknown, List<WildernessLoss.Estimate> estimates,
			Set<WildernessDeathRisk.Scenario> counted, Long budget) {
		if (conflict) return WildernessCheck.Verdict.NEVER_RISK_CONFLICT;
		if (estimates != null) return WildernessCheck.Verdict.UNKNOWN; // WILD-001.2 red scaffold
		boolean anyUnknown = neverUnknown || counted.isEmpty(), allWithin = true;
		for (WildernessLoss.Estimate e : estimates) {
			if (!counted.contains(e.scenario)) continue;
			if (budget != null && e.low > budget) return WildernessCheck.Verdict.OVER_BUDGET;
			if (!e.known()) anyUnknown = true;
			else if (budget != null && e.high > budget) allWithin = false;
		}
		if (anyUnknown) return WildernessCheck.Verdict.UNKNOWN;
		if (budget == null) return WildernessCheck.Verdict.NO_BUDGET;
		return allWithin ? WildernessCheck.Verdict.WITHIN_BUDGET : WildernessCheck.Verdict.UNKNOWN;
	}

	/** The loss engine's view of the carried items: the snapshot's own price and tradeable flag, nothing assumed. */
	static List<WildernessLoss.Carried> lossItems(FixtureSnapshot s, Map<Integer, Long> carried, Map<Integer, String> names) {
		List<WildernessLoss.Carried> out = new ArrayList<>();
		carried.forEach((id, qty) -> {
			ObservedItem o = s.observedItem(id);
			Long price = o == null ? null : o.unitPrice();
			// Price uncertainty margin is an open owner decision (D5): the guide price is used as a point price.
			WildernessLoss.Fate fate = o != null && Boolean.TRUE.equals(o.tradeable()) ? WildernessLoss.Fate.STANDARD : WildernessLoss.Fate.UNVERIFIED;
			out.add(new WildernessLoss.Carried(id, qty, price, price, fate, names.get(id)));
		});
		return out;
	}

	/**
	 * Setup items the account does not have now (stale or unavailable), from the bank, inventory and worn items; empty
	 * when that evidence is not read (nothing is reported as missing on a guess).
	 */
	static List<String> unavailable(FixtureSnapshot s, Map<Integer, Long> carried, Map<Integer, String> names) {
		ContainerObservation bank = s.container(Container.BANK), inv = s.container(Container.INVENTORY), worn = s.container(Container.EQUIPMENT);
		if (bank.state() != ContainerState.CURRENT && bank.state() != ContainerState.HISTORICAL) return List.of();
		if (inv.state() != ContainerState.CURRENT || worn.state() != ContainerState.CURRENT) return List.of();
		List<String> out = new ArrayList<>();
		carried.forEach((id, need) -> {
			long have = bank.items().getOrDefault(id, 0L) + inv.items().getOrDefault(id, 0L) + worn.items().getOrDefault(id, 0L);
			String name = names.getOrDefault(id, "item " + id);
			if (have <= 0) out.add(name);
			else if (have < need) out.add(name + " (have " + have + " of " + need + ")");
		});
		return out;
	}

	/** Every item the setup takes into the Wilderness (worn and carried, switches included), with quantities. */
	static Map<Integer, Long> carried(List<Cell> gear, List<Cell> inventory) {
		Map<Integer, Long> out = new LinkedHashMap<>();
		for (List<Cell> cells : List.of(gear, inventory))
			for (Cell c : cells) if (c.kind == Cell.Kind.OWNED && c.itemId > 0) out.merge(c.itemId, (long) Math.max(1, c.quantity), Long::sum);
		return out;
	}

	private static Map<Integer, String> names(List<Cell> gear, List<Cell> inventory, FixtureSnapshot s) {
		Map<Integer, String> out = new LinkedHashMap<>();
		for (List<Cell> cells : List.of(gear, inventory))
			for (Cell c : cells) if (c.itemId > 0 && c.name != null && !c.name.isEmpty()) out.putIfAbsent(c.itemId, c.name);
		for (int id : carried(gear, inventory).keySet())
			if (!out.containsKey(id)) { ObservedItem o = s.observedItem(id); if (o != null && o.name() != null) out.put(id, o.name()); }
		return out;
	}
}
