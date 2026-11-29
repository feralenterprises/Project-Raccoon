package com.feralenterprises.raccoon.playtest.r02.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Cell;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Loadout;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Loadouts;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

/**
 * Combat recovery checkpoint 4: custom setups are saved, restored after a restart and deleted per account through
 * Burrow's CustomLoadoutStore; another account never sees them; an unreadable store refuses writes; a setup holds only
 * items (owned or chosen) and empty slots.
 */
public class CustomSetupStoreTest {
	static final String A = "live-aaaaaaaaaaaa", B = "live-bbbbbbbbbbbb";

	static Loadouts call(BiConsumer<FixtureSnapshot, Consumer<Loadouts>> op, FixtureSnapshot s) throws Exception {
		AtomicReference<Loadouts> out = new AtomicReference<>();
		CountDownLatch done = new CountDownLatch(1);
		SwingUtilities.invokeAndWait(() -> op.accept(s, r -> { out.set(r); done.countDown(); }));
		assertTrue(done.await(30, TimeUnit.SECONDS), "the store answers");
		return out.get();
	}

	static FixtureSnapshot snap(String key, int epoch) { return BurrowCombatAdvisorTest.snapshot(key, epoch, null, null); }

	static Loadout setup(String boss, String style, int weapon) {
		List<Cell> gear = new ArrayList<>(), inv = new ArrayList<>();
		for (int i = 0; i < 11; i++) gear.add(i == 4 ? new Cell(Cell.Kind.OWNED, weapon, 1, weapon, "Weapon " + weapon, "") : new Cell(Cell.Kind.EMPTY, 0, 0, 0, "", ""));
		for (int i = 0; i < 28; i++) inv.add(i < 3 ? new Cell(Cell.Kind.OWNED, 385, 1, 385, "Shark", "") : new Cell(Cell.Kind.EMPTY, 0, 0, 0, "", ""));
		return new Loadout("", "", boss, style, gear, inv);
	}

	@Test
	public void savedSetupsSurviveARestartForTheSameAccountOnly() throws Exception {
		Path dir = Files.createTempDirectory("r02-setups");
		BurrowCombatAdvisor a = new BurrowCombatAdvisor((e, d) -> { }, dir);
		assertTrue(a.storesLoadouts());
		Loadouts first = call(a::loadouts, snap(A, 1));
		assertTrue(first.readable && first.all.isEmpty(), "a new account has no setups");
		Loadouts saved = call((s, r) -> a.saveLoadout(s, setup("Vorkath", "ranged", 9185), r), snap(A, 1));
		assertTrue(saved.changed, saved.message);
		assertEquals(1, saved.all.size());
		assertEquals("Vorkath · Ranged 1", saved.all.get(0).name);
		Loadouts second = call((s, r) -> a.saveLoadout(s, setup("Vorkath", "ranged", 11785), r), snap(A, 1));
		assertEquals("Vorkath · Ranged 2", second.all.get(1).name, "names never collide");

		BurrowCombatAdvisor restarted = new BurrowCombatAdvisor((e, d) -> { }, dir);
		Loadouts back = call(restarted::loadouts, snap(A, 3));
		assertEquals(2, back.all.size(), "restored after a restart");
		Loadout v = back.all.get(0);
		assertEquals(9185, v.gear.get(4).itemId);
		assertEquals(Cell.Kind.EMPTY, v.gear.get(0).kind);
		assertEquals(385, v.inventory.get(0).itemId);
		assertEquals("Vorkath", v.encounter);
		assertEquals("ranged", v.style);

		Loadouts other = call(restarted::loadouts, snap(B, 4));
		assertTrue(other.all.isEmpty(), "account B never sees account A's setups");
		assertEquals(B, other.account);

		Loadouts deleted = call((s, r) -> restarted.deleteLoadout(s, v.id, r), snap(A, 3));
		assertEquals(1, deleted.all.size());
		assertNotEquals(v.id, deleted.all.get(0).id);
		try (var files = Files.list(dir)) {
			for (Path f : (Iterable<Path>) files::iterator) {
				String text = new String(Files.readAllBytes(f), StandardCharsets.UTF_8);
				assertFalse(text.contains("Feralologist"), "no display name in the stored file");
				assertFalse(f.getFileName().toString().endsWith(".tmp"), "no partial writes left");
			}
		}
	}

	@Test
	public void anUnreadableStoreRefusesWritesAndKeepsTheFile() throws Exception {
		Path dir = Files.createTempDirectory("r02-setups");
		String key = "custom_loadouts_" + Long.toUnsignedString(BurrowCombatAdvisor.accountNumber(A), 16);
		Files.write(dir.resolve(key + ".txt"), "not a setup file".getBytes(StandardCharsets.UTF_8));
		BurrowCombatAdvisor a = new BurrowCombatAdvisor((e, d) -> { }, dir);
		Loadouts read = call(a::loadouts, snap(A, 1));
		assertFalse(read.readable);
		Loadouts refused = call((s, r) -> a.saveLoadout(s, setup("Vorkath", "ranged", 9185), r), snap(A, 1));
		assertFalse(refused.changed, "an unreadable store is never overwritten");
		assertEquals("not a setup file", new String(Files.readAllBytes(dir.resolve(key + ".txt")), StandardCharsets.UTF_8));
	}

	@Test
	public void anEmptySetupIsNotSavedAndOnlyItemsOrEmptySlotsAreAllowed() throws Exception {
		Path dir = Files.createTempDirectory("r02-setups");
		BurrowCombatAdvisor a = new BurrowCombatAdvisor((e, d) -> { }, dir);
		List<Cell> gear = new ArrayList<>(), inv = new ArrayList<>();
		for (int i = 0; i < 11; i++) gear.add(new Cell(Cell.Kind.EMPTY, 0, 0, 0, "", ""));
		for (int i = 0; i < 28; i++) inv.add(new Cell(Cell.Kind.EMPTY, 0, 0, 0, "", ""));
		Loadouts r = call((s, d) -> a.saveLoadout(s, new Loadout("", "", "Vorkath", "ranged", gear, inv), d), snap(A, 1));
		assertFalse(r.changed);
		gear.set(4, new Cell(Cell.Kind.NOT_OWNED, 0, 0, 11785, "Armadyl crossbow", ""));
		boolean threw = false;
		try { new Loadout("", "", "Vorkath", "ranged", gear, inv); } catch (IllegalArgumentException e) { threw = true; }
		assertTrue(threw, "a not-owned planned item can never be saved as a setup item");
		assertNotNull(new BurrowCombatAdvisor((e, d) -> { }));
		assertFalse(new BurrowCombatAdvisor((e, d) -> { }).storesLoadouts(), "no directory, no store");
	}

	@Test
	public void accountNumbersAreStableAndNeverTheNoAccountValue() {
		assertEquals(BurrowCombatAdvisor.accountNumber(A), BurrowCombatAdvisor.accountNumber(A));
		assertNotEquals(BurrowCombatAdvisor.accountNumber(A), BurrowCombatAdvisor.accountNumber(B));
		assertNotEquals(-1L, BurrowCombatAdvisor.accountNumber("live-ffffffffffffffff"));
		assertNotEquals(-1L, BurrowCombatAdvisor.accountNumber("odd key"));
	}
}
