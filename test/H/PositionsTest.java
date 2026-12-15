package com.feralenterprises.raccoon.production;

import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Cell;
import java.util.Arrays;

public final class PositionsTest {
	public static void main(String[] args) {
		Integer[] worn = new Integer[14], bag = new Integer[28];
		for (int i = 0; i < worn.length; i++) worn[i] = 100 + i;
		Arrays.fill(bag, -1);
		bag[3] = bag[11] = 385;
		bag[27] = 386;
		var setup = SetupPositions.copy(worn, bag, "Zulrah", "Magic", PositionsTest::read);
		int[] expected = {100, 101, 102, 113, 103, 104, 105, 107, 109, 110, 112};
		for (int i = 0; i < expected.length; i++)
			if (setup.gear.get(i).itemId != expected[i]) throw new AssertionError(i);
		for (int i = 0; i < bag.length; i++)
			if (setup.inventory.get(i).itemId != Math.max(bag[i], 0)) throw new AssertionError(i);
		if (setup.inventory.get(27).quantity != 300 || setup.inventory.get(27).bankItemId != 385)
			throw new AssertionError("note");
		Arrays.fill(bag, -1);
		if (SetupPositions.copy(worn, bag, "Zulrah", "Magic", PositionsTest::read) == null
			|| SetupPositions.copy(worn, null, "Zulrah", "Magic", PositionsTest::read) != null
			|| SetupPositions.copy(worn, new Integer[27], "Zulrah", "Magic", PositionsTest::read) != null
			|| SetupPositions.copy(new Integer[0], bag, "Zulrah", "Magic", PositionsTest::read) != null)
			throw new AssertionError("container completeness");
		System.out.println("PASS gear map, bag positions, noted quantities and missing containers");
	}

	private static Cell read(Integer id) {
		return id == -1 ? new Cell(Cell.Kind.EMPTY, 0, 0, 0, "", "") :
			new Cell(Cell.Kind.OWNED, id, id == 386 ? 300 : 1, id, "test", "", Cell.Warning.NONE, id == 386 ? 385 : id);
	}
}
