package com.feralenterprises.raccoon.playtest.r02.panel.xpstash;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.panel.bank.LaneInputs;
import com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Cell;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public final class BankRecoveryTest {
	private static void require(boolean ok, String message) {
		if (!ok) throw new AssertionError(message);
	}

	private static void label(String id, String name) {
		RouteId route = RouteId.of(id);
		require(route.inRail() && name.equals(route.railName()) && name.equals(route.label())
			&& name.equals(route.destination().label()) && route.destination().id().equals(id), id);
	}

	public static void main(String[] args) throws Exception {
		label("bounties", "Bounties");
		label("xpstash", "Banked XP");
		label("friends", "Feral Friends");
		Cell empty = new Cell(Cell.Kind.EMPTY, 0, 0, 0, "", "");
		List<Cell> gear = new ArrayList<>(Collections.nCopies(11, empty));
		List<Cell> bag = new ArrayList<>(Collections.nCopies(28, empty));
		gear.set(3, new Cell(Cell.Kind.OWNED, 892, 200, 892, "Ammo", ""));
		bag.set(1, new Cell(Cell.Kind.OWNED, 385, 1, 385, "Shark", ""));
		bag.set(27, new Cell(Cell.Kind.OWNED, 386, 300, 386, "Shark", "", Cell.Warning.NONE, 385));
		BankPreparation prep = BankPreparation.of("live-a", 1, null, "Test", gear, bag, null);
		int[] layout = prep.outfit();
		require(layout[10] == 892 && layout[5] == 385 && layout[54] == -1 && layout[55] == 385, "bank cells");
		require(bag.get(27).itemId == 386 && bag.get(27).quantity == 300, "saved stack unchanged");
		BankPreparation.Live board = new BankPreparation.Live();
		board.savedSetup(prep);
		require(board.current("live-b") == null && board.current("live-a") != null, "account binding");
		board.retract();
		require(board.current("live-a") == null, "retired layout");

		XpEngine engine = new XpEngine(XpData.load(LaneInputs.bundled()));
		FixtureSnapshot.Builder account = FixtureSnapshot.builder(AccountScope.of("live-a", 1))
			.container(new ContainerObservation(Container.BANK, ContainerState.CURRENT, Instant.EPOCH, "Bank", Map.of(91, 10L, 221, 2L)));
		FixtureSnapshot bank = account.build();
		XpEngine.Options options = new XpEngine.Options(bank);
		options.skill = "Herblore";
		options.limit = true;
		XpEngine.Result result = engine.calculate(bank, options);
		require(result.complete && result.total == 50.0, "only two attack potions possible");
		require(!options.sources.get("vault") && !options.sources.get("bag"), "unsupported sources off");
		FixtureSnapshot supplemented = account.container(new ContainerObservation(Container.SEED_VAULT,
			ContainerState.CURRENT, Instant.EPOCH, "Vault", Map.of(5291, 1L))).build();
		require(new XpEngine.Options(supplemented).sources.get("vault"), "witnessed vault retained");
		options.sources.put("vault", true);
		require(!engine.calculate(bank, options).complete, "lost source stays unknown");
		require(!engine.calculate(FixtureSnapshot.builder(AccountScope.of("live-b", 2)).build(), options).known, "no inherited XP");
		System.out.println("BankRecoveryTest passed");
	}
}
