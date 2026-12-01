package gg.feral.burrow.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import gg.feral.burrow.gearlab.TptOptimizerBridge;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * BIB-003.4: independent, hand-counted switch fixtures for the counting rule the switch limit uses (donor
 * HybridTransitions, via HybridRosters.worstActions). Each expected number is counted by hand from OSRS equipment rules
 * stated beside it, not computed by the planner. Slots: 0 head, 3 ammo, 4 weapon, 6 shield. Items (RuneLite IDs):
 * Neitiznot helm 10828, Void ranger helm 11664, abyssal whip 4151 (one-handed), dragon defender 12954 (shield slot),
 * twisted bow 20997 (two-handed), dragon arrow 11212 (ammo).
 * Characterization of existing donor behaviour: no production change. The open counting questions are listed in the
 * BIB-003 decision package (docs/BIB-003-OUTFITTER.md).
 */
class SwitchCountingFixturesJUnitTest {
	private static final int NEIT = 10828, VOID_HELM = 11664, WHIP = 4151, DEFENDER = 12954, TBOW = 20997, ARROW = 11212;

	@Test void catalogueKnowsTheFixtureItems() {
		for (int id : new int[] {NEIT, VOID_HELM, WHIP, DEFENDER, TBOW, ARROW}) assertNotNull(TptOptimizerBridge.catalogEntryFor(id), "catalogue item " + id);
		assertEquals(true, TptOptimizerBridge.catalogEntryFor(TBOW).isTwoHanded(), "twisted bow is two-handed");
		assertEquals(false, TptOptimizerBridge.catalogEntryFor(WHIP).isTwoHanded(), "whip is one-handed");
	}

	@Test void handCountedTransitions() {
		var melee = stage("Melee", CombatStyle.MELEE, NEIT, -1, WHIP, DEFENDER);
		var ranged = stage("Ranged", CombatStyle.RANGED, NEIT, ARROW, TBOW, -1);
		// Melee -> Ranged: equip arrows (1) + equip bow (1; the two-handed bow removes the defender itself, not an action) = 2.
		// Ranged -> Melee: remove arrows (1) + equip whip (1) + equip defender (1) = 3. Worst direction = 3.
		assertEquals(3, HybridRosters.worstActions(List.of(melee, ranged)));
		var rangedVoidHelm = stage("Ranged", CombatStyle.RANGED, VOID_HELM, ARROW, TBOW, -1);
		// The helmet changes too: one more action each way. Worst = 4.
		assertEquals(4, HybridRosters.worstActions(List.of(melee, rangedVoidHelm)));
		var rangedKeepsArrows = stage("Ranged", CombatStyle.RANGED, NEIT, ARROW, TBOW, -1);
		var meleeKeepsArrows = stage("Melee", CombatStyle.MELEE, NEIT, ARROW, WHIP, DEFENDER);
		// Arrows stay worn in both styles: Melee -> Ranged = bow (1); Ranged -> Melee = whip (1) + defender (1). Worst = 2.
		assertEquals(2, HybridRosters.worstActions(List.of(meleeKeepsArrows, rangedKeepsArrows)));
		// One style: no style change.
		assertEquals(0, HybridRosters.worstActions(List.of(melee)));
	}

	private static HybridRosters.Stage stage(String label, CombatStyle style, int head, int ammo, int weapon, int shield) {
		List<VerifiedOutfitterCatalog.Item> gear = new ArrayList<>(Collections.nCopies(11, null));
		put(gear, 0, head); put(gear, 3, ammo); put(gear, 4, weapon); put(gear, 6, shield);
		return new HybridRosters.Stage(label, style, "", gear);
	}

	private static void put(List<VerifiedOutfitterCatalog.Item> gear, int slot, int id) {
		if (id > 0) gear.set(slot, new VerifiedOutfitterCatalog.Item(id, "item " + id, slot == 3 ? 100 : 1));
	}
}
