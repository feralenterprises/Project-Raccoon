package com.feralenterprises.raccoon.playtest.r02.runelite;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.panel.outfit.CombatCatalog;
import com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Cell;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** TPT-ICON-001: encounter-specific item sprite on the one persistent Best in Bank tab. */
public final class BankTabIconTest {
	/** Mapped IDs the bundled chronicle does not list for that encounter; each checked on the OSRS Wiki infobox. */
	private static final Map<String, Integer> WIKI_ONLY = Map.of(
		"phantom-muspah", 27590,   // Muphin
		"nex", 26348,              // Nexling
		"the-nightmare", 24491,    // Little nightmare
		"duke-sucellus", 28250,    // Baron
		"doom-of-mokhaiotl", 31130, // Dom
		"abyssal-sire", 13262,     // Abyssal orphan
		"alchemical-hydra", 22746, // Ikkle hydra
		"blue-moon", 28988,        // Blue moon spear
		"the-mimic", 23185);       // Ring of 3rd age

	private static void require(boolean ok, String message) {
		if (!ok) throw new AssertionError(message);
	}

	public static void main(String[] args) throws Exception {
		coverage();
		keys();
		decisions();
		ownership();
		System.out.println("BankTabIconTest passed");
	}

	/** Every catalogued encounter has its own icon and every mapped ID is corroborated. */
	private static void coverage() throws Exception {
		CombatCatalog catalog = CombatCatalog.bundled();
		Set<String> keys = new HashSet<>();
		for (CombatCatalog.Encounter e : catalog.encounters()) {
			keys.add(e.key);
			Integer icon = BankTabIcons.all().get(e.key);
			require(icon != null && icon != BankTabIcons.DEFAULT, "no encounter icon for " + e.key);
			boolean listed = e.rewards.stream().anyMatch(r -> icon.equals(r.id));
			require(listed || icon.equals(WIKI_ONLY.get(e.key)), "icon " + icon + " not corroborated for " + e.key);
		}
		require(keys.containsAll(BankTabIcons.all().keySet()), "icon for an encounter outside the catalogue");
		require(BankTabIcons.all().size() == keys.size(), "one icon per encounter");
		require(BankTabIcons.forEncounter("zulrah") == 12921, "Zulrah uses Pet snakeling");
		require(BankTabIcons.forEncounter("vorkath") == 21992, "Vorkath uses Vorki");
		require(BankTabIcons.forEncounter("barrows") == 4716, "Barrows has no pet: Dharok's helm");
		require(BankTabIcons.forEncounter("not-a-boss") == BankTabIcons.DEFAULT, "unknown encounter keeps the default");
		require(BankTabIcons.forEncounter(null) == BankTabIcons.DEFAULT, "missing encounter keeps the default");
	}

	private static void keys() {
		require("zulrah".equals(BankTabIcons.encounterKey("zulrah|ranged+magic|dps|0")), "plan key prefix");
		require("zulrah".equals(BankTabIcons.encounterKey("zulrah")), "bare key");
		require(BankTabIcons.encounterKey(null) == null, "null key");
	}

	/** The icon follows the loadout actually installed, never the selection alone. */
	private static void decisions() {
		AccountScope a = AccountScope.of("live-aaaaaaaaaaaa", 1);
		BankPreparation.Live board = new BankPreparation.Live();

		require(BankTabIcons.next(null, true) == null, "no installed loadout keeps the current icon (no flicker on reopen)");
		require(BankTabIcons.next(null, false) == BankTabIcons.DEFAULT, "another account does not inherit the icon");

		board.bestInBank(BankPreparation.State.READY, input(a, "zulrah|ranged+magic|dps|0"), prep(a));
		require(BankTabIcons.next(board.publication(a.account()), true) == 12921, "Zulrah loadout installed");

		board.bestInBank(BankPreparation.State.READY, input(a, "vorkath|ranged|dps|0"), prep(a));
		require(BankTabIcons.next(board.publication(a.account()), true) == 21992, "different encounter replaces the icon");

		board.bestInBank(BankPreparation.State.PENDING, input(a, "barrows|melee|dps|0"), null);
		BankPreparation.Publication pending = board.publication(a.account());
		require(pending.state == BankPreparation.State.PENDING, "pending publication");
		// R02SavedBankTabs only passes a publication it has installed; a pending one is never installed.

		board.bestInBank(BankPreparation.State.READY, input(a, "unknown-boss|melee|dps|0"), prep(a));
		require(BankTabIcons.next(board.publication(a.account()), true) == BankTabIcons.DEFAULT, "unmapped encounter");

		board.savedSetup(prep(a));
		require(BankTabIcons.next(board.publication(a.account()), true) == BankTabIcons.DEFAULT, "saved setup is not an encounter");
	}

	/** A player's own native "Change icon" choice is never overwritten. */
	private static void ownership() {
		require(BankTabIcons.owns("4587", null), "tab created before TPT-ICON-001 still has the TPT default");
		require(!BankTabIcons.owns("995", null), "player chose an icon on a pre-existing tab");
		require(BankTabIcons.owns("12921", "12921"), "TPT wrote the current icon");
		require(!BankTabIcons.owns("995", "12921"), "player changed the icon after TPT wrote it");
		require(!BankTabIcons.owns(null, "12921"), "icon removed");
	}

	private static BankPreparation.PlanInput input(AccountScope scope, String selection) {
		return new BankPreparation.PlanInput(scope, 1, selection.hashCode(), selection, List.of(), Instant.EPOCH, true,
			BankTabIcons.encounterKey(selection));
	}

	private static BankPreparation prep(AccountScope scope) {
		Cell empty = new Cell(Cell.Kind.EMPTY, 0, 0, 0, "", "");
		List<Cell> gear = new ArrayList<>(Collections.nCopies(11, empty));
		List<Cell> bag = new ArrayList<>(Collections.nCopies(28, empty));
		gear.set(3, new Cell(Cell.Kind.OWNED, 4587, 1, 4587, "Dragon scimitar", ""));
		return BankPreparation.of(scope.account(), scope.epoch(), true, "Test · Best in Bank", gear, bag, null);
	}
}
