package com.feralenterprises.raccoon.playtest.r02.panel.outfit;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Recovered Burrow difficulty tiers. List order preserves the source's presentation within a tier. */
public final class BossingLadder {
	private static final List<List<String>> TIERS = List.of(
		List.of("brutus", "barrows", "obor", "bryophyta", "deranged-archaeologist", "scurrius"),
		List.of("shellbane-gryphon", "amoxliatl", "hueycoatl", "giant-mole", "kraken", "sarachnis",
			"king-black-dragon", "thermonuclear-smoke-devil", "the-mimic", "royal-titans", "mad-angel",
			"chaos-fanatic", "crazy-archaeologist", "blood-moon", "blue-moon", "eclipse-moon"),
		List.of("scorpia", "chaos-elemental", "vet-ion", "calvar-ion", "venenatis", "spindel", "callisto", "artio",
			"dagannoth-kings", "grotesque-guardians", "skotizo", "demonic-gorillas", "tormented-demons",
			"abyssal-sire", "cerberus", "araxxor", "alchemical-hydra", "corporeal-beast", "kalphite-queen",
			"commander-zilyana", "k-ril-tsutsaroth"),
		List.of("zulrah", "vorkath", "phantom-muspah", "duke-sucellus", "maggot-king", "kree-arra",
			"general-graardor", "the-whisperer", "the-leviathan", "vardorvis", "nex", "yama"),
		List.of("the-nightmare", "phosani-s-nightmare", "doom-of-mokhaiotl"));
	private static final List<String> LABELS = List.of("Difficulty unavailable", "Easy", "Medium", "Hard", "Elite", "Master");
	private static final Map<String, Position> RANKS = positions();
	private static final Position UNRANKED = new Position(0, 0);

	private BossingLadder() { }

	public static final class Position {
		public final int tier, sourceOrder;

		Position(int tier, int order) {
			this.tier = tier;
			this.sourceOrder = order;
		}
	}

	public static String label(int tier) { return LABELS.get(tier); }

	public static Position position(String encounter) { return RANKS.getOrDefault(encounter, UNRANKED); }

	private static Map<String, Position> positions() {
		Map<String, Position> positions = new LinkedHashMap<>();
		int order = 0;
		for (int tier = 0; tier < TIERS.size(); tier++) {
			for (String encounter : TIERS.get(tier)) {
				if (positions.put(encounter, new Position(tier + 1, ++order)) != null)
					throw new IllegalStateException("Duplicate boss in the ladder: " + encounter);
			}
		}
		return Map.copyOf(positions);
	}
}
