package com.feralenterprises.raccoon.playtest.r02.combat;

import com.feralenterprises.raccoon.playtest.r02.shared.DropOdds;
import gg.feral.burrow.core.RareDropMath;
import gg.feral.burrow.core.RareDropTable;
import gg.feral.burrow.core.RareDropTable.Drop;
import java.util.ArrayList;
import java.util.Set;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/** Maps fixed, reviewed drop tables to the same eligible KC in Chronicle and Friends. */
final class BurrowDropOdds {
	private static final Map<String, String> SUPPORTED = Map.ofEntries(
        Map.entry("zulrah", "Zulrah"),
        Map.entry("vorkath", "Vorkath"),
        Map.entry("brutus", "Brutus"),
        Map.entry("grotesque-guardians", "Grotesque Guardians"),
        Map.entry("phosani-s-nightmare", "Phosani's Nightmare"),
        Map.entry("crazy-archaeologist", "Crazy archaeologist"),
        Map.entry("chaos-fanatic", "Chaos Fanatic"),
        Map.entry("chaos-elemental", "Chaos Elemental"),
        Map.entry("scorpia", "Scorpia"),
        Map.entry("king-black-dragon", "King Black Dragon"),
        Map.entry("skotizo", "Skotizo"),
        Map.entry("amoxliatl", "Amoxliatl"),
        Map.entry("hespori", "Hespori"),
        Map.entry("deranged-archaeologist", "Deranged archaeologist"),
        Map.entry("phantom-muspah", "Phantom Muspah"),
        Map.entry("cerberus", "Cerberus"),
        Map.entry("alchemical-hydra", "Alchemical Hydra"),
        Map.entry("thermonuclear-smoke-devil", "Thermonuclear smoke devil"));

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
		List<String> names = selected.stream().map(Drop::name).collect(Collectors.toList());
		if (itemId != null) {
            Drop drop = selected.get(0);
            String expected = String.format(Locale.ROOT, "%,.3f", kills * drop.rolls() * drop.perRoll());
            return Optional.of(new DropOdds.Result(byKc, names, rate, List.of(), null, expected,
                RareDropMath.percent(RareDropMath.any(selected, 1)), chance));
        }
		List<String> keys = selected.stream().map(Drop::key).collect(Collectors.toList());
		return Optional.of(new DropOdds.Result(byKc, names, rate, keys,
			(targets, all) -> describe(selected, targets, all, kills)));
	}

	/** Cumulative model probabilities only. No encounter-order inference from stacks or imported counts. */
	private static List<String> describe(List<Drop> table, Set<String> targets, boolean all, long kills) {
		List<Drop> drops = table.stream().filter(d -> targets.contains(d.key())).collect(Collectors.toList());
		if (drops.isEmpty() || drops.size() != targets.size() || drops.size() > RareDropMath.MAX_SELECTED)
			throw new IllegalArgumentException("Invalid targets for this encounter");
		RareDropMath.Mode mode = all ? RareDropMath.Mode.ALL : RareDropMath.Mode.ANY;
		List<String> lines = new ArrayList<>();
		lines.add(mode + " by " + String.format(Locale.ROOT, "%,d", kills) + " eligible KC · "
			+ RareDropMath.percent(RareDropMath.chance(mode, drops, kills)));
		lines.add("None by this KC · " + RareDropMath.percent(RareDropMath.none(drops, kills)));
		double expected = kills * drops.stream().mapToDouble(d -> d.rolls() * d.perRoll()).sum();
		lines.add(String.format(Locale.ROOT, "Expected items · %,.4f", expected));
		lines.add("Any on next kill · " + String.format(Locale.ROOT, "%.4f%%", 100 * RareDropMath.any(drops, 1)));
		lines.add(mode + " milestones · total eligible KC");
		for (double target : RareDropMath.MILESTONES) {
			if (Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException();
			lines.add(String.format(Locale.ROOT, "%.0f%% · %,d", target * 100, RareDropMath.killsFor(mode, drops, target)));
		}
		return List.copyOf(lines);
	}
}
