package com.feralenterprises.raccoon.playtest.r02.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.host.LiveSnapshots;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Mode;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Plan;
import gg.feral.burrow.core.AccountContext;
import gg.feral.burrow.core.AttackType;
import gg.feral.burrow.core.BankEvidence;
import gg.feral.burrow.core.CombatAssumptions;
import gg.feral.burrow.core.FeralGearLabBestBank;
import gg.feral.burrow.core.OwnedGearStats;
import gg.feral.burrow.core.RunePouchEvidence;
import gg.feral.burrow.core.TieredOutfitterCatalog;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.pathfinder.SuggestionEngine.WorldAccess;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

/**
 * BIB-001 optimization modes through the real advisor, planner and Feral Gear Lab.
 * <ul>
 * <li>Exactly DPS and Balanced; every other saved value is DPS.</li>
 * <li>Balanced keeps the DPS weapon; it trades DPS only with encounter evidence (the Wiki profile's whole-fight
 * protection prayer), and only where the estimated kill time, hitpoints and prayer per kill fall. Without evidence,
 * Balanced never lowers DPS.</li>
 * <li>The mode is kept per account (opaque file name) and read before planning; unreadable is DPS.</li>
 * </ul>
 */
public class BestInBankModesTest {
	static final Instant T = BestInBankRecoveryTest.T;

	/** A strong members bank with prayer and defence alternatives in several slots. */
	static Map<Integer, Integer> bank() {
		int[][] b = {
			{4151, 1}, {12954, 1}, {11804, 1}, {4153, 1}, {13576, 1}, {11832, 1}, {11834, 1}, {6585, 1}, {19553, 1}, {11840, 1},
			{7462, 1}, {6570, 1}, {21295, 1}, {1163, 1}, {1127, 1}, {1079, 1}, {1201, 1}, {11283, 1}, {13239, 1}, {22981, 1},
			{12931, 1}, {11865, 1}, {11785, 1}, {9243, 3000}, {11828, 1}, {11830, 1}, {22109, 1}, {19547, 1}, {11907, 1}, {12002, 1},
			{385, 500}, {3144, 300}, {2434, 200}, {12695, 100}, {2444, 100}, {995, 10_000_000}};
		Map<Integer, Integer> m = new LinkedHashMap<>();
		for (int[] r : b) m.put(r[0], r[1]);
		return m;
	}

	static FeralGearLabBestBank.Selection select(String boss, String method, OwnedGearStats.Focus focus) {
		Map<String, Integer> lv = new LinkedHashMap<>();
		for (String s : List.of("Attack", "Strength", "Defence", "Ranged", "Magic", "Prayer", "Hitpoints", "Slayer")) lv.put(s, 90);
		AccountContext ctx = new AccountContext(lv, Map.of(), RunePouchEvidence.UNKNOWN, AccountContext.Spellbook.UNKNOWN, WorldAccess.MEMBERS);
		BankEvidence ev = new BankEvidence(bank(), Map.of(), Map.of(), BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT, 1L, true, false);
		var profile = TieredOutfitterCatalog.find(boss, method, Tier.RECOMMENDED);
		assertNotNull(profile, boss + " / " + method);
		return FeralGearLabBestBank.select(boss, method, Tier.RECOMMENDED, profile.profile(), ev, ctx, Map.of(), focus,
			gg.feral.burrow.bib.SlayerTask.UNKNOWN, AttackType.ANY_MELEE, CombatAssumptions.DEFAULT);
	}

	static int weapon(FeralGearLabBestBank.Selection s) {
		var w = s.worn().get(BestInBankRecoveryTest.WEAPON);
		return w == null ? -1 : w.itemId();
	}

	@Test
	public void exactlyTwoModesAndEverythingElseIsDps() {
		assertEquals(2, Mode.values().length);
		assertEquals(OwnedGearStats.Focus.BALANCED, OwnedGearStats.Focus.mode("BALANCED"));
		for (String retired : new String[] {"DEFENCE", "PRAYER", "MATCH", "DAMAGE", "NONE", null, "junk"})
			assertEquals(OwnedGearStats.Focus.DPS, OwnedGearStats.Focus.mode(retired), "retired or unknown mode " + retired + " is DPS");
		assertEquals(Mode.DPS, BurrowCombatAdvisor.parseMode(null));
		assertEquals(Mode.DPS, BurrowCombatAdvisor.parseMode("DEFENCE"));
		assertEquals(Mode.BALANCED, BurrowCombatAdvisor.parseMode("BALANCED\n"));
	}

	@Test
	public void balancedTradesOnlyWithEncounterEvidenceAndKeepsTheWeapon() {
		// Sarachnis: the Wiki profile protects from melee for the whole fight (encounter evidence).
		String method = "Low-level melee, crush with Zamorakian hasta";
		var dps = select("Sarachnis", method, OwnedGearStats.Focus.DPS);
		var balanced = select("Sarachnis", method, OwnedGearStats.Focus.BALANCED);
		assertTrue(dps.ok() && balanced.ok(), dps.failure() + " / " + balanced.failure());
		assertEquals(weapon(dps), weapon(balanced), "Balanced keeps the DPS weapon (the method)");
		assertTrue(!dps.worn().equals(balanced.worn()), "Balanced chooses differently where the encounter justifies it");
		assertTrue(balanced.damagePerSecond() <= dps.damagePerSecond() + 1e-9, "never more DPS than DPS mode");
		assertTrue(balanced.notes().contains(FeralGearLabBestBank.BALANCED_NOTE), "labelled as an estimate: " + balanced.notes());
		assertTrue(String.join(" ", balanced.notes()).contains("protection melee"), "the evidence used is stated: " + balanced.notes());
		assertTrue(!dps.notes().contains(FeralGearLabBestBank.BALANCED_NOTE));

		// Dagannoth Rex engine-only: no protection evidence, so Balanced may not lower DPS at all.
		for (String m : TieredOutfitterCatalog.methods("Dagannoth Rex")) {
			if (TieredOutfitterCatalog.find("Dagannoth Rex", m, Tier.RECOMMENDED) == null) continue;
			var d = select("Dagannoth Rex", m, OwnedGearStats.Focus.DPS);
			var b = select("Dagannoth Rex", m, OwnedGearStats.Focus.BALANCED);
			if (!d.ok()) continue;
			assertEquals(d.damagePerSecond(), b.damagePerSecond(), 1e-9, "Rex " + m + ": no evidence, no DPS traded");
			assertEquals(weapon(d), weapon(b));
			assertTrue(String.join(" ", b.notes()).contains("protection prayers are not known"), "Rex " + m + ": " + b.notes());
		}
	}

	@Test
	public void balancedNeverPaysForDefenceAgainstTypelessDamage() {
		// The estimate's own rule: lower DPS with equal defence-relevant damage is always worse.
		gg.feral.burrow.gearlab.data.Monster m = new gg.feral.burrow.gearlab.data.Monster();
		Map<String, gg.feral.burrow.gearlab.data.Monster.MonsterAttack> attacks = new LinkedHashMap<>();
		gg.feral.burrow.gearlab.data.Monster.MonsterAttack typeless = new gg.feral.burrow.gearlab.data.Monster.MonsterAttack();
		typeless.setMaxHit(40);
		typeless.setWeighting(1);
		typeless.setTypeless(true);
		attacks.put("typeless", typeless);
		m.setAttackStyles(attacks);
		var loadout = new gg.feral.burrow.gearlab.calc.Loadout();
		var fast = gg.feral.burrow.gearlab.calc.BalancedEstimate.perKill(m, loadout, null, 5.0, java.util.Set.of());
		var slow = gg.feral.burrow.gearlab.calc.BalancedEstimate.perKill(m, loadout, null, 4.5, java.util.Set.of());
		assertTrue(slow.relativeTo(fast) > fast.relativeTo(fast), "slower kills against typeless damage cost more");
		assertEquals(3.0, fast.relativeTo(fast), 1e-9, "the DPS setup scores 3 (time, hitpoints, prayer)");
	}

	@Test
	public void modesArePerAccountAndReadBeforePlanning() throws Exception {
		Path dir = Files.createTempDirectory("bib-modes");
		FixtureSnapshot a = live("live-aaaaaaaaaaaa"), b = live("live-bbbbbbbbbbbb");
		BurrowCombatAdvisor first = new BurrowCombatAdvisor((e, d) -> { }, dir);
		try {
			SwingUtilities.invokeAndWait(() -> assertNull(first.mode(a.scope().account()), "unknown until read"));
			await(done -> first.loadMode(a, done));
			SwingUtilities.invokeAndWait(() -> assertEquals(Mode.DPS, first.mode(a.scope().account()), "nothing saved: DPS"));
			await(done -> first.setMode(a, Mode.BALANCED, done));
		} finally { first.close(); }
		try (var files = Files.list(dir)) {
			for (Path f : (Iterable<Path>) files::iterator)
				assertTrue(f.getFileName().toString().matches("best_in_bank_mode_[0-9a-f]{1,16}\\.txt"),
					"the saved-setups naming scheme (opaque account number, never the display name or key): " + f.getFileName());
		}
		BurrowCombatAdvisor second = new BurrowCombatAdvisor((e, d) -> { }, dir);
		try {
			await(done -> second.loadMode(a, done));
			await(done -> second.loadMode(b, done));
			SwingUtilities.invokeAndWait(() -> {
				assertEquals(Mode.BALANCED, second.mode(a.scope().account()), "kept for the account");
				assertEquals(Mode.DPS, second.mode(b.scope().account()), "never another account's");
			});
		} finally { second.close(); }
		// An unreadable value is DPS, never a guess.
		try (var files = Files.list(dir)) {
			for (Path f : (Iterable<Path>) files::iterator) if (f.getFileName().toString().startsWith("best_in_bank_mode_")) Files.writeString(f, "\u0000garbage");
		}
		BurrowCombatAdvisor third = new BurrowCombatAdvisor((e, d) -> { }, dir);
		try {
			await(done -> third.loadMode(a, done));
			SwingUtilities.invokeAndWait(() -> assertEquals(Mode.DPS, third.mode(a.scope().account())));
		} finally { third.close(); }
	}

	@Test
	public void balancedPlansAreLabelledAndDpsPlansAreNot() throws Exception {
		CombatAdvisor adv = new BurrowCombatAdvisor((e, d) -> { });
		try {
			Plan dps = plan(adv, "Sarachnis", "melee", Mode.DPS);
			Plan balanced = plan(adv, "Sarachnis", "melee", Mode.BALANCED);
			assertTrue(!dps.trust.contains("Balanced") && !dps.checks.contains(FeralGearLabBestBank.BALANCED_NOTE), dps.trust);
			assertTrue(balanced.trust.contains("Balanced") && balanced.checks.contains(FeralGearLabBestBank.BALANCED_NOTE), balanced.trust);
			assertEquals(dps.gear.get(BestInBankRecoveryTest.WEAPON).itemId, balanced.gear.get(BestInBankRecoveryTest.WEAPON).itemId);
			Plan back = plan(adv, "Sarachnis", "melee", Mode.DPS);
			assertTrue(!back.trust.contains("Balanced"), "switching back re-plans as DPS: " + back.trust);
		} finally { adv.close(); }
	}

	static Plan plan(CombatAdvisor adv, String boss, String style, Mode mode) throws Exception {
		AtomicReference<Plan> out = new AtomicReference<>();
		CountDownLatch latch = new CountDownLatch(1);
		FixtureSnapshot s = live("live-aaaaaaaaaaaa");
		SwingUtilities.invokeAndWait(() -> adv.bestInBank(s, boss, style, mode, p -> { out.set(p); latch.countDown(); }));
		assertTrue(latch.await(60, TimeUnit.SECONDS), boss + " " + style + " " + mode + ": a plan arrives");
		return out.get();
	}

	static FixtureSnapshot live(String key) {
		LiveObservation.Builder b = LiveObservation.builder(key, T).displayName("Feralologist");
		for (String s : BurrowCombatAdvisorTest.SKILLS) b.skill(s, 90, 5_400_000L);
		Map<Integer, Long> bank = new LinkedHashMap<>();
		bank().forEach((id, q) -> bank.put(id, (long) q));
		b.equipment(new LinkedHashMap<>()).inventory(new LinkedHashMap<>()).bank(bank, T).membersWorld(true);
		for (Integer id : bank.keySet()) b.item(id, new ObservedItem("item " + id, null, null));
		return LiveSnapshots.build(b.build(), AccountScope.of(key, 1), 1, 1);
	}

	static void await(java.util.function.Consumer<Runnable> call) throws Exception {
		CountDownLatch latch = new CountDownLatch(1);
		SwingUtilities.invokeAndWait(() -> call.accept(latch::countDown));
		assertTrue(latch.await(30, TimeUnit.SECONDS), "storage answered");
	}
}
