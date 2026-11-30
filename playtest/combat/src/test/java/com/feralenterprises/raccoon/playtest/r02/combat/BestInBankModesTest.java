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
	public void balancedTradesOnlyWithWholeFightEvidenceAndKeepsTheWeapon() {
		// Amoxliatl: the Wiki profile protects from Magic for the whole fight (exact, exclusive evidence).
		String method = "Melee, full Inquisitor with mace";
		var dps = select("Amoxliatl", method, OwnedGearStats.Focus.DPS);
		var balanced = select("Amoxliatl", method, OwnedGearStats.Focus.BALANCED);
		assertTrue(dps.ok() && balanced.ok(), dps.failure() + " / " + balanced.failure());
		assertEquals(weapon(dps), weapon(balanced), "Balanced keeps the DPS weapon (the method)");
		assertTrue(!dps.worn().equals(balanced.worn()), "Balanced chooses differently where the evidence justifies it");
		assertTrue(balanced.damagePerSecond() <= dps.damagePerSecond() + 1e-9, "never more DPS than DPS mode");
		assertTrue(balanced.notes().contains(FeralGearLabBestBank.BALANCED_NOTE), "labelled as an estimate: " + balanced.notes());
		assertTrue(String.join(" ", balanced.notes()).contains("whole-fight protection magic"), "the evidence used is stated: " + balanced.notes());
		assertTrue(!dps.notes().contains(FeralGearLabBestBank.BALANCED_NOTE));

		// Conditional or switched protection (Sarachnis, Vorkath, Scurrius) and engine-only methods (no profile) are not
		// evidence: Balanced may not lower DPS at all.
		String[][] noEvidence = {{"Sarachnis", "Low-level melee, crush with Zamorakian hasta"}, {"Vorkath", "Ranged crossbow"},
			{"Scurrius", "Standard melee"}};
		for (String[] c : noEvidence) {
			var d = select(c[0], c[1], OwnedGearStats.Focus.DPS);
			var b = select(c[0], c[1], OwnedGearStats.Focus.BALANCED);
			if (!d.ok()) continue;
			assertEquals(d.damagePerSecond(), b.damagePerSecond(), 1e-9, c[0] + ": no whole-fight evidence, no DPS traded");
			assertEquals(weapon(d), weapon(b));
		}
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
	public void protectionEvidenceIsWholeFightAndExclusive() {
		java.util.function.Function<List<String>, java.util.Set<String>> f = gg.feral.burrow.gearlab.calc.BalancedEstimate::plannedProtection;
		assertEquals(java.util.Set.of("melee"), f.apply(List.of("Protect from Melee", "Piety")));
		assertEquals(java.util.Set.of("magic"), f.apply(List.of("Protect from Magic")));
		assertEquals(java.util.Set.of("ranged"), f.apply(List.of("Protect from Missiles", "Eagle Eye")));
		for (List<String> unknown : List.<List<String>>of(
				List.of("Protect from Melee; react to ranged/magic projectiles"),
				List.of("Protect from Melee when standing in melee range with shield and antifire"),
				List.of("Protect from Missiles except react to charged magic attack"),
				List.of("Protect from Missiles with shield + extended super antifire"),
				List.of("Protect from Melee", "Protect from Magic"),
				List.of("Protect from Melee", "Switch protection by phase"),
				List.of("Switch protection by phase; protection is partial"),
				List.of("React to incoming attack colours"),
				List.of("Piety"), List.of()))
			assertNull(f.apply(unknown), "not whole-fight exclusive evidence: " + unknown);
		assertNull(f.apply(null));
	}

	static gg.feral.burrow.gearlab.data.Monster monster(Object... styleMaxHitTypeless) {
		gg.feral.burrow.gearlab.data.Monster m = new gg.feral.burrow.gearlab.data.Monster();
		Map<String, gg.feral.burrow.gearlab.data.Monster.MonsterAttack> attacks = new LinkedHashMap<>();
		for (int i = 0; i + 2 < styleMaxHitTypeless.length + 1; i += 3) {
			gg.feral.burrow.gearlab.data.Monster.MonsterAttack a = new gg.feral.burrow.gearlab.data.Monster.MonsterAttack();
			a.setMaxHit((Integer) styleMaxHitTypeless[i + 1]);
			a.setWeighting(1);
			a.setTypeless((Boolean) styleMaxHitTypeless[i + 2]);
			attacks.put((String) styleMaxHitTypeless[i], a);
		}
		m.setAttackStyles(attacks);
		m.setAttackLevel(100);
		m.setRangedLevel(100);
		m.setMagicLevel(100);
		return m;
	}

	@Test
	public void missingOrUnrecognisedAttackDataGivesNoEstimate() {
		var empty = new gg.feral.burrow.gearlab.calc.Loadout();
		assertNull(gg.feral.burrow.gearlab.calc.BalancedEstimate.perKill(new gg.feral.burrow.gearlab.data.Monster(), empty, null, 4, java.util.Set.of()),
			"no attack data is never zero damage");
		for (String unknown : new String[] {"magical melee", "various", "all", "poison", "bleed"})
			assertNull(gg.feral.burrow.gearlab.calc.BalancedEstimate.perKill(monster(unknown, 20, false), empty, null, 4, java.util.Set.of()),
				"unrecognised attack '" + unknown + "' is not estimated");
		assertNull(gg.feral.burrow.gearlab.calc.BalancedEstimate.perKill(monster("none", 22, false), empty, null, 4, java.util.Set.of()),
			"an attack of unknown style that hits is not estimated");
	}

	/** The hit chance, worked by hand from the OSRS accuracy formula (not through the optimizer's own code). */
	@Test
	public void formulaMatchesAnIndependentHandCalculation() {
		var empty = new gg.feral.burrow.gearlab.calc.Loadout(); // all defence bonuses 0; levels unknown = 99
		var cost = gg.feral.burrow.gearlab.calc.BalancedEstimate.perKill(monster("ranged", 30, false), empty, null, 2.0, java.util.Set.of());
		// Attack roll (100 + 9) * 64 = 6976; defence roll (99 + 9) * (0 + 64) = 6912; 6976 > 6912 so
		// chance = 1 - (6912 + 2) / (2 * (6976 + 1)) = 1 - 6914 / 13954.
		double chance = 1 - 6914.0 / 13954.0, seconds = 1 / 2.0;
		assertEquals(2, cost.cases(), "one ranged attack: the formula case and the certain-hit case");
		assertEquals(seconds * chance * 15.0, cost.hitpoints(0), 1e-12);
		assertEquals(seconds * 15.0, cost.hitpoints(1), 1e-12);
		assertEquals(seconds / (1 + 0 / 30.0), cost.prayer, 1e-12);
		// Magic: defence level part = floor(0.7 * 99 + 0.3 * 99) + 9 = 108; roll 108 * 64 = 6912; attack (100 + 9) * (0 + 64).
		var magic = gg.feral.burrow.gearlab.calc.BalancedEstimate.perKill(monster("magic", 30, false), empty, null, 2.0, java.util.Set.of());
		assertEquals(seconds * chance * 15.0, magic.hitpoints(0), 1e-12);
	}

	@Test
	public void protectionTypelessAndPenetratingAttacks() {
		var empty = new gg.feral.burrow.gearlab.calc.Loadout();
		var c = gg.feral.burrow.gearlab.calc.BalancedEstimate.perKill(
			monster("ranged", 30, false, "typeless", 40, true, "magic (100% prayer penetration)", 30, false), empty, null, 2.0,
			java.util.Set.of("ranged", "magic"));
		// Sorted: "magic (100% …)" [formula, certain], "ranged" [protected], "typeless" [always lands].
		assertEquals(4, c.cases());
		assertTrue(c.hitpoints(0) > 0 && c.hitpoints(1) == 0.5 * 15, "penetrating magic is never zeroed by the prayer");
		assertEquals(0.0, c.hitpoints(2), 0, "the protected ranged attack");
		assertEquals(0.5 * 20, c.hitpoints(3), 1e-12, "typeless always lands");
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
