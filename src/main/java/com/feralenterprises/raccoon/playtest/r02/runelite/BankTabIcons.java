package com.feralenterprises.raccoon.playtest.r02.runelite;

import com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation;
import java.util.Map;

/**
 * TPT-ICON-001: the item sprite shown on the one persistent Best in Bank tag tab.
 *
 * <p>Pure decisions only. {@link R02SavedBankTabs} applies them through the native Bank Tags
 * icon (the same {@code banktags.icon_<tag>} value and {@code TagTab.iconItemId} that the native
 * "Change icon" option uses), so no image is drawn or injected.
 *
 * <p>Each encounter uses its pet item where the boss has one, otherwise a recognizable item from
 * that encounter. Item IDs were checked against the OSRS Wiki infobox (2026-12-15) and agree with
 * the bundled boss chronicle wherever the chronicle lists the same item.
 */
public final class BankTabIcons {
	/** The icon {@code R02SavedBankTabs} has always given a new Best in Bank tab (Dragon scimitar). */
	public static final int DEFAULT = 4587;

	private static final Map<String, Integer> ICONS = Map.ofEntries(
		// Pets
		Map.entry("scurrius", 28801),                  // Scurry
		Map.entry("brutus", 33124),                    // Beef
		Map.entry("vorkath", 21992),                   // Vorki
		Map.entry("zulrah", 12921),                    // Pet snakeling
		Map.entry("yama", 30888),                      // Yami
		Map.entry("dagannoth-kings", 12644),           // Pet dagannoth prime
		Map.entry("giant-mole", 12646),                // Baby mole
		Map.entry("sarachnis", 23495),                 // Sraracha
		Map.entry("amoxliatl", 30154),                 // Moxi
		Map.entry("hueycoatl", 30152),                 // Huberte
		Map.entry("phantom-muspah", 27590),            // Muphin
		Map.entry("kalphite-queen", 12647),            // Kalphite princess
		Map.entry("corporeal-beast", 12816),           // Pet dark core
		Map.entry("royal-titans", 30622),              // Bran
		Map.entry("general-graardor", 12650),          // Pet general graardor
		Map.entry("kree-arra", 12649),                 // Pet kree'arra
		Map.entry("commander-zilyana", 12651),         // Pet zilyana
		Map.entry("k-ril-tsutsaroth", 12652),          // Pet k'ril tsutsaroth
		Map.entry("nex", 26348),                       // Nexling
		Map.entry("skotizo", 21273),                   // Skotos
		Map.entry("grotesque-guardians", 21748),       // Noon
		Map.entry("the-nightmare", 24491),             // Little nightmare
		Map.entry("phosani-s-nightmare", 24491),       // Little nightmare
		Map.entry("araxxor", 29836),                   // Nid
		Map.entry("maggot-king", 33642),               // Maggot marquess
		Map.entry("the-leviathan", 28252),             // Lil'viathan
		Map.entry("the-whisperer", 28246),             // Wisp
		Map.entry("vardorvis", 28248),                 // Butch
		Map.entry("duke-sucellus", 28250),             // Baron
		Map.entry("doom-of-mokhaiotl", 31130),         // Dom
		Map.entry("mad-angel", 34042),                 // Aggy
		Map.entry("abyssal-sire", 13262),              // Abyssal orphan
		Map.entry("kraken", 12655),                    // Pet kraken
		Map.entry("cerberus", 13247),                  // Hellpuppy
		Map.entry("thermonuclear-smoke-devil", 12648), // Pet smoke devil
		Map.entry("alchemical-hydra", 22746),          // Ikkle hydra
		Map.entry("shellbane-gryphon", 31285),         // Gull
		Map.entry("king-black-dragon", 12653),         // Prince black dragon
		Map.entry("chaos-fanatic", 11995),             // Pet chaos elemental (also dropped by the Fanatic)
		Map.entry("chaos-elemental", 11995),           // Pet chaos elemental
		Map.entry("scorpia", 13181),                   // Scorpia's offspring
		Map.entry("vet-ion", 13179),                   // Vet'ion jr.
		Map.entry("calvar-ion", 13179),                // Vet'ion jr.
		Map.entry("venenatis", 13177),                 // Venenatis spiderling
		Map.entry("spindel", 13177),                   // Venenatis spiderling
		Map.entry("callisto", 13178),                  // Callisto cub
		Map.entry("artio", 13178),                     // Callisto cub
		// No pet: a recognizable item from the encounter
		Map.entry("obor", 20756),                      // Hill giant club
		Map.entry("bryophyta", 22372),                 // Bryophyta's essence
		Map.entry("hespori", 22994),                   // Bottomless compost bucket
		Map.entry("deranged-archaeologist", 30895),    // Steel ring
		Map.entry("barrows", 4716),                    // Dharok's helm
		Map.entry("tormented-demons", 29580),          // Tormented synapse
		Map.entry("demonic-gorillas", 19529),          // Zenyte shard
		Map.entry("lizardman-shamans", 13576),         // Dragon warhammer
		Map.entry("eclipse-moon", 29000),              // Eclipse atlatl
		Map.entry("blood-moon", 28997),                // Dual macuahuitl
		Map.entry("blue-moon", 28988),                 // Blue moon spear
		Map.entry("the-mimic", 23185),                 // Ring of 3rd age
		Map.entry("crazy-archaeologist", 11990));      // Fedora

	private BankTabIcons() { }

	/** The encounter's icon item, or {@link #DEFAULT} for an unknown or missing key. */
	public static int forEncounter(String encounterKey) {
		Integer id = encounterKey == null ? null : ICONS.get(encounterKey);
		return id == null ? DEFAULT : id;
	}

	/** The encounter key that leads the Outfitter's Best in Bank plan key ({@code encounter|styles|mode|limit}). */
	public static String encounterKey(String selection) {
		if (selection == null) return null;
		int bar = selection.indexOf('|');
		return bar < 0 ? selection : selection.substring(0, bar);
	}

	/** Every encounter with a mapped icon; for audits and tests. */
	public static Map<String, Integer> all() { return ICONS; }

	/**
	 * The icon the Best in Bank tab should show now, or {@code null} to leave it unchanged.
	 *
	 * @param installed  the loadout actually placed in the tab for the bound account (null when none)
	 * @param sameAccount false when a different account is bound than the one the current icon was chosen for
	 */
	public static Integer next(BankPreparation.Publication installed, boolean sameAccount) {
		if (installed == null) return sameAccount ? null : DEFAULT;
		if (installed.source != BankPreparation.Source.BEST_IN_BANK || installed.input == null) return DEFAULT;
		return forEncounter(encounterKey(installed.input.selection));
	}

	/**
	 * Whether TPT still owns the tab's icon. A player who chose another icon with native "Change icon" keeps it.
	 *
	 * @param current  the native {@code banktags.icon_<tag>} value
	 * @param written  the value TPT last wrote, or null for a tab created before TPT-ICON-001
	 */
	public static boolean owns(String current, String written) {
		if (current == null) return false;
		return written == null ? current.equals(Integer.toString(DEFAULT)) : current.equals(written);
	}
}
