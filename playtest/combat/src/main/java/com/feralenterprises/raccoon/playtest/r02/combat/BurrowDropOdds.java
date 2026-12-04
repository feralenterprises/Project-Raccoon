package com.feralenterprises.raccoon.playtest.r02.combat;

import com.feralenterprises.raccoon.playtest.r02.shared.DropOdds;
import gg.feral.burrow.core.RareDropMath;
import gg.feral.burrow.core.RareDropTable;
import gg.feral.burrow.core.RareDropTable.Drop;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/** Maps fixed, reviewed drop tables to the same eligible KC in Chronicle and Friends. */
final class BurrowDropOdds {
	private static final Map<String, String> SUPPORTED = Map.of("zulrah", "Zulrah", "vorkath", "Vorkath");

	private BurrowDropOdds() { }

	static Optional<DropOdds.Result> byKills(String encounter, Integer itemId, long kills) {
		String name = SUPPORTED.get(encounter);
		if (name == null || kills < 0) return Optional.empty();
		var table = RareDropTable.encounter(name).orElseThrow();
		List<Drop> selected = table.drops().stream()
			.filter(drop -> drop.condition() == null && (itemId == null || drop.itemId() == itemId))
			.collect(Collectors.toList());
		if (selected.isEmpty()) return Optional.empty();
		double chance = RareDropMath.any(selected, kills);
		String byKc = String.format(Locale.ROOT, "%s by %,d eligible KC", RareDropMath.percent(chance), kills);
		return Optional.of(new DropOdds.Result(byKc, selected.stream().map(Drop::name).collect(Collectors.toList())));
	}
}
