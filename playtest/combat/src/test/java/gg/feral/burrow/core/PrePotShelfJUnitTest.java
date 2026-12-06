package gg.feral.burrow.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * BIB-003.3: Burrow's standalone Pre-pot shelf (donor PrePotBankLayout, Burrow 67b7d84) recovered without any boss,
 * Outfitter selection or Pathfinder input: only the given bank decides what appears, in the donor's section order, each
 * section after one empty heading row, in 8-column rows. Fixture IDs (RuneLite 1.13.8): prayer potion(4) 2434, shark 385,
 * super combat(4) 12695, games necklace(8) 3853, Varrock teleport tablet 8007, abyssal whip 4151 (not a supply).
 */
class PrePotShelfJUnitTest {
	private static final int PRAYER = 2434, SHARK = 385, SUPER_COMBAT = 12695, GAMES = 3853, VARROCK_TAB = 8007, WHIP = 4151;

	@Test void onlyOwnedSuppliesInTheDonorSectionOrder() {
		Map<Integer, Long> bank = Map.of(PRAYER, 5L, SHARK, 20L, SUPER_COMBAT, 3L, GAMES, 1L, VARROCK_TAB, 10L, WHIP, 1L);
		PrePotShelf.Prepared p = PrePotShelf.prepare(bank, null);
		int[] ids = p.ids();
		List<Integer> shown = new ArrayList<>();
		for (int id : ids) if (id > 0) shown.add(id);
		assertTrue(shown.containsAll(List.of(PRAYER, SHARK, SUPER_COMBAT, GAMES, VARROCK_TAB)), "every owned supply: " + shown);
		assertTrue(!shown.contains(WHIP), "equipment is not a pre-pot supply");
		assertEquals(shown.size(), shown.stream().distinct().count(), "each item once");
		List<String> labels = new ArrayList<>();
		for (PrePotShelf.Section s : p.sections) labels.add(s.label);
		assertEquals(List.of("Teleports", "Food & Overheal", "Melee Boosts", "Restoration"), labels, "the donor order, empty sections omitted");
		for (PrePotShelf.Section s : p.sections) {
			assertEquals(0, s.firstItemPosition % PrePotShelf.COLUMNS, s.label + " starts a row");
			for (int c = 1; c <= PrePotShelf.COLUMNS; c++) assertEquals(-1, ids[s.firstItemPosition - c], s.label + ": an empty heading row above");
			assertTrue(ids[s.firstItemPosition] > 0, s.label + ": an item first");
		}
		assertEquals(0, ids.length % PrePotShelf.COLUMNS);
		assertTrue(ids.length >= 56, "at least the bank view's 7 rows");
		assertEquals(PRAYER, ids[p.sections.get(3).firstItemPosition]);
		assertEquals(SHARK, ids[p.sections.get(1).firstItemPosition]);
		assertEquals(SUPER_COMBAT, ids[p.sections.get(2).firstItemPosition]);
	}

	@Test void independentOfAnyBossAndEmptyWithoutSupplies() {
		assertNull(PrePotShelf.shelf(Map.of(WHIP, 1L)), "no supplies, no shelf");
		assertNull(PrePotShelf.shelf(Map.of()));
		assertNull(PrePotShelf.shelf(null));
		assertNull(PrePotShelf.shelf(Map.of(PRAYER, 0L)), "a zero quantity is not owned");
		Map<Integer, Long> bank = Map.of(PRAYER, 5L, SHARK, 20L);
		assertArrayEquals(PrePotShelf.shelf(bank), PrePotShelf.shelf(Map.of(SHARK, 20L, PRAYER, 5L)), "the same bank gives the same shelf");
		assertArrayEquals(PrePotShelf.shelf(bank), PrePotShelf.shelf(Map.of(PRAYER, 1, SHARK, 1)), "quantities do not change the layout");
	}

	@Test void rowsAreKeptWhileOneBankOpeningLasts() {
		Map<Integer, Long> before = Map.of(PRAYER, 5L, SHARK, 20L, SUPER_COMBAT, 3L);
		PrePotShelf.Prepared first = PrePotShelf.prepare(before, null);
		PrePotShelf.Prepared withdrawn = PrePotShelf.prepare(Map.of(PRAYER, 5L, SHARK, 20L), first);
		assertEquals(first.rows, withdrawn.rows, "a withdrawn last item keeps its section's rows (no jumping)");
		assertEquals(first.ids().length, withdrawn.ids().length);
	}

	@Test void transportPreservesRowsThroughAnEmptyBankAndExactDoseRefill() {
		PrePotShelf.Prepared initial = PrePotShelf.prepare(Map.of(SHARK, 8, 2440, 3), null);
		PrePotShelf.Prepared empty = PrePotShelf.prepareWithRows(Map.of(), initial.rows);
		assertTrue(empty.empty());
		assertEquals(initial.rows, empty.rows);
		assertTrue(Arrays.stream(empty.ids()).allMatch(id -> id == -1));

		PrePotShelf.Prepared refill = PrePotShelf.prepareWithRows(Map.of(157, 1, WHIP, 1), empty.rows);
		assertEquals(initial.rows, refill.rows);
		assertEquals(1, refill.sections.size());
		assertEquals(initial.sections.get(1).firstItemPosition, refill.sections.get(0).firstItemPosition);
		assertEquals(157, refill.ids()[refill.sections.get(0).firstItemPosition]);
		assertTrue(Arrays.stream(refill.ids()).noneMatch(id -> id == 2440 || id == WHIP));
		assertTrue(PrePotShelf.prepare(Map.of(157, 1), null).sections.get(0).firstItemPosition
			< refill.sections.get(0).firstItemPosition, "a new opening compacts the reserved rows");
	}

	@Test void donorNamesResolveAtThePinnedRuneLite() {
		List<String> missing = PrePotShelf.unresolvedNames();
		System.out.println("PrePotShelf unresolved donor item names at the pinned RuneLite: " + missing);
		assertTrue(missing.size() <= 10, "nearly every donor item name resolves: " + missing);
		assertTrue(Arrays.stream(PrePotShelf.shelf(Map.of(GAMES, 1L))).anyMatch(id -> id == GAMES), "charged transport jewellery is a teleport");
	}
}
