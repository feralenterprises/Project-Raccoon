package com.feralenterprises.raccoon.playtest.r02.runelite;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.host.LiveSnapshots;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatEvidence;
import com.feralenterprises.raccoon.playtest.r02.shared.SwapHighlight;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.events.GameStateChanged;
import net.runelite.client.events.ProfileChanged;

public final class SwapOverlayTests {
	private static final int WEAPON = 3, SHIELD = 5, CAPE = 1;
	private static final int WHIP = 4151, DEFENDER = 12954, TWO_HANDER = 11802, SHARED_CAPE = 6570;
	private static final CombatAdvisor.SwapSet MELEE = new CombatAdvisor.SwapSet("Melee", "Melee",
		Map.of(WEAPON, WHIP, SHIELD, DEFENDER, CAPE, SHARED_CAPE));
	private static final CombatAdvisor.SwapSet OTHER = new CombatAdvisor.SwapSet("Melee", "Two-hander",
		Map.of(WEAPON, TWO_HANDER, CAPE, SHARED_CAPE));

	private SwapOverlayTests() { }

	public static void run(BiConsumer<String, Boolean> check) {
		SwapHighlight.Variants exact = CombatAdvisor.NONE::resolveSwapItem;
		Item[] worn = new Item[14];
		worn[WEAPON] = item(WHIP);
		worn[SHIELD] = item(DEFENDER);
		worn[CAPE] = item(SHARED_CAPE);
		Item[] inventory = new Item[28];
		inventory[1] = item(TWO_HANDER);
		inventory[7] = item(385);
		inventory[12] = item(2434);
		inventory[16] = item(SHARED_CAPE);
		check.accept("swap: from one-hander and defender only the two-hander is marked",
			R02SwapOverlay.marks(OTHER, exact, worn, inventory).equals(Map.of(1, TWO_HANDER)));
		check.accept("swap: duplicated shared gear stays clear", R02SwapOverlay.marks(MELEE, exact, worn, inventory).isEmpty());
		worn[WEAPON] = item(TWO_HANDER);
		worn[SHIELD] = null;
		inventory[1] = item(WHIP);
		inventory[2] = item(DEFENDER);
		check.accept("swap: an equipped two-hander has no remaining mark", R02SwapOverlay.marks(OTHER, exact, worn, inventory).isEmpty());
		check.accept("swap: packing the defender marks its original position",
			R02SwapOverlay.marks(MELEE, exact, worn, inventory).equals(Map.of(1, WHIP, 2, DEFENDER)));
		inventory[2] = item(385);
		inventory[21] = item(DEFENDER);
		check.accept("swap: relocated defender follows the new row and the old square clears",
			R02SwapOverlay.marks(MELEE, exact, worn, inventory).equals(Map.of(1, WHIP, 21, DEFENDER)));
		worn[WEAPON] = item(WHIP);
		inventory[1] = item(TWO_HANDER);
		check.accept("swap: partial swap continues to mark only the defender",
			R02SwapOverlay.marks(MELEE, exact, worn, inventory).equals(Map.of(21, DEFENDER)));
		inventory[21] = item(8850);
		check.accept("swap: missing defender never marks a different defender", R02SwapOverlay.marks(MELEE, exact, worn, inventory).isEmpty());
		worn[SHIELD] = item(DEFENDER);
		inventory[21] = item(DEFENDER);
		check.accept("swap: fully equipped set has no marks even with extra copies", R02SwapOverlay.marks(MELEE, exact, worn, inventory).isEmpty());

		SwapHighlight board = new SwapHighlight();
		Object owner = new Object();
		String account = LiveObservation.accountKey(748L);
		AccountScope scope = AccountScope.of(account, 1);
		List<Object> before = authority(scope, Map.of(DEFENDER, 1L), Map.of(WHIP, 1L), Map.of(TWO_HANDER, 1L));
		List<Object> moved = authority(scope, Map.of(DEFENDER, 1L), Map.of(TWO_HANDER, 1L), Map.of(WHIP, 1L));
		long epoch = board.epoch();
		check.accept("swap: accepted live set can arm", board.select(epoch, owner, scope, MELEE, before, exact));
		board.validate(owner, moved);
		check.accept("swap: carried and worn changes retain the selected set", board.selected() != null && board.selected().set.equals(MELEE));
		board.select(epoch, owner, scope, OTHER, moved, exact);
		check.accept("swap: selecting another set replaces the first", board.selected().set.equals(OTHER));
		List<Object> changed = authority(scope, Map.of(), Map.of(TWO_HANDER, 1L), Map.of(WHIP, 1L));
		board.validate(owner, changed);
		check.accept("swap: changed planning authority clears an armed set", board.selected() == null);
		board.select(epoch, owner, scope, MELEE, before, exact);
		var overlay = new R02SwapOverlay(null, null, board);
		overlay.onProfileChanged(new ProfileChanged());
		check.accept("swap: stale pre-profile-change plan cannot rearm",
			board.selected() == null && !board.select(epoch, owner, scope, MELEE, before, exact));
		long afterProfile = board.epoch();
		board.select(afterProfile, owner, scope, MELEE, before, exact);
		GameStateChanged logout = new GameStateChanged();
		logout.setGameState(GameState.LOGIN_SCREEN);
		overlay.onGameStateChanged(logout);
		check.accept("swap: logout clears and fences the prior plan",
			board.selected() == null && !board.select(afterProfile, owner, scope, MELEE, before, exact));
		board.select(board.epoch(), owner, scope, MELEE, before, exact);
		board.clear(owner);
		check.accept("swap: player can clear the highlight", board.selected() == null);
	}

	private static Item item(int id) { return new Item(id, 1); }

	private static List<Object> authority(AccountScope scope, Map<Integer, Long> bank, Map<Integer, Long> worn, Map<Integer, Long> inv) {
		Instant time = Instant.parse("2026-12-07T14:00:00Z");
		var observation = LiveObservation.builder(scope.account(), time).bank(bank, time).equipment(worn).inventory(inv).membersWorld(true).build();
		return CombatEvidence.swapAuthority(CombatEvidence.key(LiveSnapshots.build(observation, scope, 1, 1)));
	}
}
