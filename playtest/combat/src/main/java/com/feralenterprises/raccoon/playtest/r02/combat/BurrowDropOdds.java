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

	// Pet-only entries with a one-to-one official KC identity and an unconditional pet roll for each credited kill.
	private static final Map<String, Drop> PET_ONLY = Map.of(
		"giant-mole", pet("Giant Mole", 12646),
		"sarachnis", pet("Sarachnis", 23495),
		"kraken", pet("Kraken", 12655));

	private static Drop pet(String boss, int id) {
		return RareDropTable.encounter(boss).orElseThrow().drops().stream()
			.filter(drop -> drop.itemId() == id && drop.condition() == null && drop.rolls() == 1)
			.findFirst().orElseThrow();
	}

	private BurrowDropOdds() { }

	static Optional<DropOdds.Result> byKills(String encounter, Integer itemId, long kills) {
		if (kills < 0) return Optional.empty();
		String name = SUPPORTED.get(encounter);
		List<Drop> selected;
		if (name == null) {
			Drop pet = PET_ONLY.get(encounter);
			if (pet == null || itemId == null || itemId != pet.itemId()) return Optional.empty();
			selected = List.of(pet);
		} else {
			selected = RareDropTable.encounter(name).orElseThrow().drops().stream()
				.filter(drop -> drop.condition() == null && (itemId == null || drop.itemId() == itemId))
				.collect(Collectors.toList());
		}
		if (selected.isEmpty()) return Optional.empty();
		double chance = RareDropMath.any(selected, kills);
		String byKc = String.format(Locale.ROOT, "%s by %,d eligible KC", RareDropMath.percent(chance), kills);
		String rate = selected.size() == 1 ? selected.get(0).rateText() : "";
		return Optional.of(new DropOdds.Result(byKc, selected.stream().map(Drop::name).collect(Collectors.toList()), rate,
			selected.stream().map(Drop::itemId).collect(Collectors.toList())));
	}
}
