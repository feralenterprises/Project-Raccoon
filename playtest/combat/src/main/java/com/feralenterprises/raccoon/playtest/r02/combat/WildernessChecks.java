package com.feralenterprises.raccoon.playtest.r02.combat;

import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Cell;
import com.feralenterprises.raccoon.playtest.r02.shared.WildernessCheck;
import gg.feral.burrow.core.NeverRisk;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * WILD-001: the Wilderness reading of one setup (equipment and inventory cells, switches included) from the snapshot's
 * own evidence. It reports only; it never changes the setup. Missing critical evidence is unknown, never safe.
 */
final class WildernessChecks {
	private WildernessChecks() {}

	static WildernessCheck check(FixtureSnapshot s, List<Cell> gear, List<Cell> inventory, NeverRisk never, Long budget) {
		Map<Integer, Long> carried = carried(gear, inventory);
		Map<Integer, String> names = names(gear, inventory, s);
		List<String> unknowns = new ArrayList<>();
		List<String> conflicts = new ArrayList<>();
		if (never == null) unknowns.add("your Never Risk items could not be read");
		else for (int id : never.conflicts(carried.keySet())) conflicts.add(names.getOrDefault(id, "item " + id));
		unknowns.add("estimated GP loss is not calculated yet");
		WildernessCheck.Verdict verdict = !conflicts.isEmpty() ? WildernessCheck.Verdict.NEVER_RISK_CONFLICT : WildernessCheck.Verdict.UNKNOWN;
		return new WildernessCheck(verdict, conflicts, List.of(), List.of(), budget, unknowns);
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
		return out;
	}
}
