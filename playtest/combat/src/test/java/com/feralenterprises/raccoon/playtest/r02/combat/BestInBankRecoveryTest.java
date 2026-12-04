package com.feralenterprises.raccoon.playtest.r02.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.host.LiveSnapshots;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Cell;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Plan;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * BIB-001.1 regressions through the real advisor, planner and Feral Gear Lab.
 * <ul>
 * <li>Brutus (an F2P-classified boss): a member on a members world is planned with members equipment in every style;
 * an F2P world or an unobserved world never assumes members gear.</li>
 * <li>Readiness is not equipment quality: a missing encounter item (Dusk's rock hammer, Zulrah's ring of recoil) must not
 * hide the owned best-available equipment.</li>
 * </ul>
 */
public class BestInBankRecoveryTest {
	static final Instant T = Instant.parse("2026-11-30T10:00:00Z");
	static final int WEAPON = 4;
	static final int WHIP = 4151, BLOWPIPE = 12926, TRIDENT = 11907, RUNE_SCIMITAR = 1333;
	static final Set<Integer> MEMBERS_WEAPONS = Set.of(WHIP, BLOWPIPE, TRIDENT);

	/** A members bank with F2P options too: whip / blowpipe / trident and rune / maple / staff of fire. */
	static Map<Integer, Long> bank() {
		long[][] rows = {
			{WHIP, 1}, {RUNE_SCIMITAR, 1}, {12954, 1}, {11832, 1}, {11834, 1}, {6570, 1}, {6585, 1}, {7462, 1}, {11840, 1}, {10828, 1},
			{1163, 1}, {1127, 1}, {1079, 1}, {1201, 1}, {1725, 1},
			{BLOWPIPE, 1}, {11230, 2000}, {12596, 1}, {2503, 1}, {2497, 1}, {2491, 1}, {10499, 1}, {19547, 1}, {853, 1}, {890, 2000}, {1169, 1}, {1135, 1}, {1099, 1}, {1065, 1},
			{TRIDENT, 1}, {4675, 1}, {4712, 1}, {4714, 1}, {4708, 1}, {6889, 1}, {12002, 1}, {2412, 1}, {1387, 1}, {1727, 1}, {1017, 1}, {577, 1}, {1011, 1},
			{554, 20000}, {555, 20000}, {556, 20000}, {557, 20000}, {558, 20000}, {562, 5000}, {560, 5000}, {565, 5000},
			{385, 200}, {3144, 100}, {2434, 100}, {2444, 40}, {12695, 40}, {6685, 40}, {2452, 20}, {995, 10_000_000}};
		Map<Integer, Long> m = new LinkedHashMap<>();
		for (long[] r : rows) m.put((int) r[0], r[1]);
		return m;
	}

	static FixtureSnapshot snapshot(Boolean membersWorld) {
		String key = "live-aaaaaaaaaaaa";
		LiveObservation.Builder b = LiveObservation.builder(key, T).displayName("Feralologist");
		for (String s : BurrowCombatAdvisorTest.SKILLS) b.skill(s, 90, 5_400_000L);
		b.equipment(new LinkedHashMap<>()).inventory(new LinkedHashMap<>()).bank(bank(), T);
		for (Integer id : bank().keySet()) b.item(id, new ObservedItem("item " + id, null, null));
		b.membersWorld(membersWorld);
		return LiveSnapshots.build(b.build(), AccountScope.of(key, 1), 1, 1);
	}

	static Cell weapon(String boss, String style, Boolean membersWorld) throws Exception {
		CombatAdvisor a = new BurrowCombatAdvisor((e, d) -> { });
		try {
			Plan p = BurrowCombatAdvisorTest.plan(a, snapshot(membersWorld), boss, style);
			assertNotNull(p, boss + " " + style + ": a plan is delivered");
			assertEquals(11, p.gear.size());
			return p.gear.get(WEAPON);
		} finally { a.close(); }
	}

	@Test
	public void brutusMemberOnMembersWorldIsPlannedWithMembersEquipment() throws Exception {
		assertEquals(WHIP, weaponId("Brutus", "melee", true), "Brutus melee on a members world: the owned whip, not F2P-only gear");
		assertEquals(BLOWPIPE, weaponId("Brutus", "ranged", true), "Brutus ranged on a members world: the owned blowpipe");
		assertEquals(TRIDENT, weaponId("Brutus", "magic", true), "Brutus magic on a members world: the owned trident");
	}

	@Test
	public void brutusOnAFreeWorldNeverUsesMembersEquipment() throws Exception {
		for (String style : new String[] {"melee", "ranged", "magic"}) {
			Cell w = weapon("Brutus", style, false);
			assertTrue(w.kind != Cell.Kind.OWNED || !MEMBERS_WEAPONS.contains(w.itemId), "F2P world, " + style + ": no members weapon (" + w.itemId + ")");
		}
	}

	@Test
	public void brutusWithTheWorldUnobservedDoesNotAssumeMembership() throws Exception {
		for (String style : new String[] {"melee", "ranged", "magic"}) {
			Cell w = weapon("Brutus", style, null);
			assertTrue(w.kind != Cell.Kind.OWNED || !MEMBERS_WEAPONS.contains(w.itemId), "unobserved world, " + style + ": membership is not assumed (" + w.itemId + ")");
		}
	}

	@Test
	public void aMissingEncounterItemDoesNotHideOwnedEquipment() throws Exception {
		assertEquals(WHIP, weaponId("Grotesque Guardians", "melee", true), "no rock hammer is a readiness gap; the owned whip is still the best available weapon");
	}

	/** Solis review of #30: a strategy lock (Zulrah's worn recoil/suffering ring) is an equipment problem, never "best available". */
	@Test
	public void aStrategyLockIsAnEquipmentProblem() throws Exception {
		Plan z = plan("Zulrah", "ranged", true, bank());
		assertEquals(Plan.Status.NOT_READY, z.status, z.headline);
		assertTrue(z.blockers.stream().anyMatch(b -> b.startsWith("Strategy lock")), "the strategy lock is an equipment blocker: " + z.blockers);
		assertTrue(!z.showsEquipment(), "no kit is described as best available");
		assertTrue(!z.headline.contains("best available"), z.headline);
	}

	/** Solis review of #30: every planner blocker category, by its exact planner text. Unlisted text is equipment. */
	@Test
	public void blockerCategoriesAreClassifiedConservatively() {
		String[] equipment = {
			"CORE Weapon: no owned setup computed · Feral Gear Lab found no usable Ranged setup among the trusted owned items",
			"CORE Ammo: Toxic blowpipe needs darts and none are held",
			"Weapon: Attack 75 required (have 60)",
			"Weapon Twisted bow is two-handed and cannot be worn with Twisted buckler",
			"Strategy lock: Ring of recoil was not worn", "Strategy lock: missing Ring of recoil or ring of suffering",
			"Shield required protection Anti-dragon shield is not in the final setup",
			"Barrows gloves requirement unmet", "Method: Magic plan depends on the spell Fire Surge",
			"Method: Salve amulet(ei) does not boost Ranged", "Guthan set incomplete: 3 of 4 pieces",
			"Shadow stun: spellbook is STANDARD. Shadow spells are Ancient Magicks only. Owned runes do not cast them.",
			"Equipment quantity exceeds observed stock: item 892", "Magic: essential Ring of recoil not observed or not usable",
			"Ranged phase: no usable owned Ranged weapon/ammo setup · none",
			"No complete usable hybrid candidate: Magic: essential Ring of recoil not observed or not usable; Dusk finisher: no rock hammer",
			"Elemental magic switch has 0 magic attack", "Something the planner adds later"};
		String[] readiness = {
			"Switch Cowbell amulet (charged) not observed", "Switch Ring of recoil not observed or not usable",
			"Switch space: leave 2 free inventory slot(s) before leaving", "Essential supply: Rope not observed",
			"Essential supply: Blood rune below the planned cast budget",
			"Dusk finisher: no rock hammer or equivalent observed (rock hammer, rock thrownhammer, or granite hammer).",
			"Encounter access: Regicide must reach Port Tyras for Zulrah", "Access: Mith grapple not owned",
			"Mole entry: Spade not packed. Public entry needs a spade", "Venom management: no room for Anti-venom+",
			"Inventory capacity: no slot for Shark", "Selected spell: 40 / 100 minimum casts available",
			"Ranged switch needs 2 free inventory slot(s) for the swap", "Fire Surge: 80 casts covered by packed runes / 250 minimum",
			"Ranged: Ruby dragon bolts (e): 120 packed / 250 minimum ammunition",
			"No complete usable hybrid candidate: Dusk finisher: no rock hammer or equivalent observed; Essential supply: Rope not observed",
			"No complete usable hybrid candidate: Dusk finisher: no rock hammer or equivalent observed (rock hammer, rock thrownhammer, or granite hammer). A rock hammer can be obtained from a Slayer Master for 500 coins; Granite hammer is NOT required",
			"Dragonfire protection: no usable owned Extended super antifire or stronger protection observed",
			"Venom protection: no usable owned Anti-venom or stronger protection observed",
			"Venom protection: no inventory slot; remove optional supplies before leaving"};
		for (String b : equipment) assertTrue(!readiness(b), "equipment problem, never preparation: " + b);
		for (String b : readiness) assertTrue(readiness(b), "trip readiness: " + b);
	}

	/** The advisor's conservative readiness gate, looked up by name so this regression predates the correction. */
	static boolean readiness(String blocker) {
		try {
			java.lang.reflect.Method m = BurrowCombatAdvisor.class.getDeclaredMethod("readinessBlocker", String.class);
			m.setAccessible(true);
			return (Boolean) m.invoke(null, blocker);
		} catch (NoSuchMethodException missing) {
			throw new AssertionError("no conservative readiness gate: any non-CORE blocker is relabelled as preparation (" + blocker + ")");
		} catch (ReflectiveOperationException e) { throw new AssertionError(e); }
	}

	/** Solis review of #30: the Vorkath dragonfire witness keeps the gear visible but is never Recommended. */
	@Test
	public void missingDragonfireWitnessIsNeverRecommended() throws Exception {
		Plan v = plan("Vorkath", "melee", true, bank());
		assertEquals(Plan.Status.NOT_READY, v.status, "no verified dragonfire protection worn: " + v.headline);
		assertTrue(v.readiness.stream().anyMatch(r -> r.contains("dragonfire protection is not verified")), "listed to prepare: " + v.readiness);
		assertTrue(v.blockers.isEmpty() && v.showsEquipment(), "the worn equipment itself is valid and shown");
		assertTrue(v.prePot == null, "no pre-pot for a trip that is not ready");
	}

	/** Solis review of #30: live eligibility never assumes membership, for an F2P-classified or a members-classified boss. */
	@Test
	public void anUnobservedWorldIsInsufficientEvidenceForEveryBoss() throws Exception {
		for (String boss : new String[] {"Brutus", "Vorkath"}) {
			Plan p = plan(boss, "ranged", null, bank());
			assertEquals(Plan.Status.INSUFFICIENT_EVIDENCE, p.status, boss + ": " + p.headline);
			assertTrue(p.headline.contains("world type not yet observed"), p.headline);
			for (Cell c : p.gear) assertTrue(c.kind != Cell.Kind.OWNED, boss + ": no owned kit without the world");
		}
	}

	/** Solis review of #30: actual world hops on one advisor re-plan eligibility (members -> free -> members). */
	@Test
	public void worldHopsReplanMembership() throws Exception {
		CombatAdvisor a = new BurrowCombatAdvisor((e, d) -> { });
		try {
			assertEquals(WHIP, weaponOf(BurrowCombatAdvisorTest.plan(a, snapshot(true), "Brutus", "melee")), "members world");
			int free = weaponOf(BurrowCombatAdvisorTest.plan(a, snapshot(false), "Brutus", "melee"));
			assertTrue(!MEMBERS_WEAPONS.contains(free), "hopped to a free world: no members weapon (" + free + ")");
			assertEquals(WHIP, weaponOf(BurrowCombatAdvisorTest.plan(a, snapshot(true), "Brutus", "melee")), "back on a members world");
		} finally { a.close(); }
	}

	/** Solis review of #30: world eligibility isolated in the planner, over every shown item, not only three weapons. */
	@Test
	public void plannerWorldEligibilityCoversTheWholeSetup() {
		Map<String, Integer> lv = new LinkedHashMap<>();
		for (String sk : new String[] {"Attack", "Strength", "Defence", "Ranged", "Magic", "Prayer", "Hitpoints", "Slayer"}) lv.put(sk, 90);
		Map<Integer, Integer> held = new LinkedHashMap<>();
		bank().forEach((id, q) -> held.put(id, (int) Math.min(Integer.MAX_VALUE, q)));
		gg.feral.burrow.core.BankEvidence ev = new gg.feral.burrow.core.BankEvidence(held, Map.of(), Map.of(),
			gg.feral.burrow.core.BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT, 1L, true, false);
		for (String method : gg.feral.burrow.core.TieredOutfitterCatalog.methods("Brutus")) {
			if (gg.feral.burrow.core.TieredOutfitterCatalog.find("Brutus", method, gg.feral.burrow.core.TieredOutfitterCatalog.Tier.RECOMMENDED) == null) continue;
			for (gg.feral.burrow.pathfinder.SuggestionEngine.WorldAccess w : gg.feral.burrow.pathfinder.SuggestionEngine.WorldAccess.values()) {
				gg.feral.burrow.core.AccountContext ctx = new gg.feral.burrow.core.AccountContext(lv, Map.of(), gg.feral.burrow.core.RunePouchEvidence.UNKNOWN,
					gg.feral.burrow.core.AccountContext.Spellbook.UNKNOWN, w);
				var plan = gg.feral.burrow.core.BestBankPlanner.plan("Brutus", method, gg.feral.burrow.core.TieredOutfitterCatalog.Tier.RECOMMENDED,
					ev, ctx, gg.feral.burrow.core.ItemFacts.catalogDerived());
				boolean members = false;
				for (var c : plan.gear()) {
					if (c.shown() == null || c.shown().id() <= 0) continue;
					var item = gg.feral.burrow.gearlab.TptOptimizerBridge.catalogItem(c.shown().id());
					if (item != null && item.isMembers()) {
						members = true;
						assertTrue(w == gg.feral.burrow.pathfinder.SuggestionEngine.WorldAccess.MEMBERS,
							"Brutus " + method + " on a " + w + " world shows members item " + c.shown().name());
					}
				}
				if (w == gg.feral.burrow.pathfinder.SuggestionEngine.WorldAccess.MEMBERS && method.toLowerCase(java.util.Locale.ROOT).contains("ranged"))
					assertTrue(members, "Brutus " + method + " on a members world uses the owned members gear");
			}
		}
	}

	/**
	 * Native "prolonged Preparing" (2026-11-30): with a real-size bank a plan takes seconds, and each bank or inventory
	 * change during it retired the result silently, so nothing ever arrived. While evidence churns the work must be
	 * redone against the latest evidence, and a result must arrive once the churn settles.
	 */
	@Test
	public void evidenceChurnStillDeliversAPlan() throws Exception {
		var key = new gg.feral.burrow.core.BestBankPreloader.Key("Vorkath", BurrowCombatAdvisor.method("Vorkath", "ranged"),
			gg.feral.burrow.core.TieredOutfitterCatalog.Tier.RECOMMENDED);
		Map<String, Integer> lv = new LinkedHashMap<>();
		for (String sk : new String[] {"Attack", "Strength", "Defence", "Ranged", "Magic", "Prayer", "Hitpoints"}) lv.put(sk, 90);
		gg.feral.burrow.core.AccountContext ctx = new gg.feral.burrow.core.AccountContext(lv, Map.of(), gg.feral.burrow.core.RunePouchEvidence.UNKNOWN,
			gg.feral.burrow.core.AccountContext.Spellbook.UNKNOWN, gg.feral.burrow.pathfinder.SuggestionEngine.WorldAccess.MEMBERS);
		try (var pre = new gg.feral.burrow.core.BestBankPreloader(gg.feral.burrow.core.BestBankPreloader.knownProfiles())) {
			pre.pauseForOutfitter(true);
			pre.observe(evidence(0), ctx, gg.feral.burrow.core.ItemFacts.catalogDerived(), Map.of());
			java.util.concurrent.CountDownLatch got = new java.util.concurrent.CountDownLatch(1);
			java.util.concurrent.atomic.AtomicBoolean churn = new java.util.concurrent.atomic.AtomicBoolean(true);
			Thread hammer = new Thread(() -> {
				int n = 1;
				long until = System.nanoTime() + java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(400);
				while (System.nanoTime() < until) { pre.observe(evidence(n++), ctx, gg.feral.burrow.core.ItemFacts.catalogDerived(), Map.of()); Thread.onSpinWait(); }
				churn.set(false);
			});
			hammer.start();
			pre.request(key, r -> got.countDown());
			hammer.join();
			assertTrue(got.await(30, java.util.concurrent.TimeUnit.SECONDS), "a plan arrives once the evidence settles (churn ended: " + !churn.get() + ")");
		}
	}

	/** Each call: the members bank with a different coin count (a bank change, as at the bank booth). */
	static gg.feral.burrow.core.BankEvidence evidence(int n) {
		Map<Integer, Integer> held = new LinkedHashMap<>();
		bank().forEach((id, q) -> held.put(id, (int) Math.min(Integer.MAX_VALUE, q)));
		held.put(995, 1_000_000 + n);
		return new gg.feral.burrow.core.BankEvidence(held, Map.of(), Map.of(),
			gg.feral.burrow.core.BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT, 1L + n, true, false);
	}

	/** A style the engine refuses at the target is offered and reported as Mechanically not viable, with the reason. */
	@Test
	public void aStyleTheEngineRefusesIsMechanicallyNotViable() throws Exception {
		CombatAdvisor a = new BurrowCombatAdvisor((e, d) -> { });
		try {
			for (String[] c : new String[][] {{"Kraken", "melee"}, {"The Leviathan", "melee"}, {"Grotesque Guardians", "magic"}}) {
				assertTrue(a.supports(c[0], c[1]), c[0] + " " + c[1] + ": offered so the reason is visible, not a disabled button");
				Plan p = BurrowCombatAdvisorTest.plan(a, snapshot(true), c[0], c[1]);
				assertNotNull(p, c[0] + " " + c[1]);
				assertEquals(Plan.Status.NOT_VIABLE, p.status, c[0] + " " + c[1] + ": " + p.headline);
				assertTrue(p.headline.contains("immune to"), "the engine's own reason: " + p.headline);
				assertTrue(!p.showsEquipment());
				for (Cell cell : p.gear) assertTrue(cell.kind != Cell.Kind.OWNED);
			}
		} finally { a.close(); }
	}

	static int weaponOf(Plan p) {
		assertNotNull(p);
		Cell w = p.gear.get(WEAPON);
		return w.kind == Cell.Kind.OWNED ? w.itemId : -w.kind.ordinal() - 1;
	}

	static Plan plan(String boss, String style, Boolean members, Map<Integer, Long> bank) throws Exception {
		CombatAdvisor a = new BurrowCombatAdvisor((e, d) -> { });
		try {
			String key = "live-aaaaaaaaaaaa";
			LiveObservation.Builder b = LiveObservation.builder(key, T).displayName("Feralologist");
			for (String sk : BurrowCombatAdvisorTest.SKILLS) b.skill(sk, 90, 5_400_000L);
			b.equipment(new LinkedHashMap<>()).inventory(new LinkedHashMap<>()).membersWorld(members);
			if (bank != null) b.bank(bank, T);
			return BurrowCombatAdvisorTest.plan(a, LiveSnapshots.build(b.build(), AccountScope.of(key, 1), 1, 1), boss, style);
		} finally { a.close(); }
	}

	@Test
	public void vorkathSidebarAndBankShareTheOwnedSupplyAndAmmoCells() throws Exception {
		Map<Integer, Long> stock = new LinkedHashMap<>(Map.of(
			9185, 1L, 1540, 1L, 9242, 1428L, 9243, 1291L, 29784, 134L,
			2456, 1L, 385, 31L, 3144, 279L, 3026, 4L, 169, 3L));
		stock.put(558, 250L);  // Crumble Undead
		stock.put(562, 250L);
		stock.put(557, 250L);
		var plan = plan("Vorkath", "ranged", true, stock);
		var bank = com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation.of("test", 1, true,
			"Vorkath", plan.gear, plan.inventory, plan.prePot);
		assertNotNull(bank, plan.headline);
		assertEquals(9242, plan.gear.get(3).itemId, plan.headline);
		for (int id : new int[]{9243, 29784, 2456}) {
			int position = -1;
			for (int i = 0; i < plan.inventory.size(); i++)
				if (plan.inventory.get(i).kind == Cell.Kind.OWNED && plan.inventory.get(i).itemId == id) {
					assertEquals(-1, position, "one physical inventory cell for " + id);
					position = i;
				}
			assertTrue(position >= 0, id + " missing from sidebar: " + plan.headline + " " + plan.readiness);
			assertEquals(id, bank.outfit()[com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation.inventoryPosition(position)]);
		}
	}

	@Test
	public void statusesSeparateEquipmentQualityFromReadiness() throws Exception {
		Plan brutus = plan("Brutus", "melee", true, bank());
		assertEquals(Plan.Status.NOT_READY, brutus.status, "Brutus melee: a missing switch item is readiness: " + brutus.headline);
		assertTrue(brutus.blockers.isEmpty(), "no equipment problem: " + brutus.blockers);
		assertTrue(brutus.readiness.stream().anyMatch(r -> r.contains("Cowbell")), "the missing item is listed to prepare: " + brutus.readiness);
		assertTrue(brutus.showsEquipment(), "the owned best-available equipment is shown");
		assertTrue(brutus.headline.startsWith("Not ready · best available owned equipment"), brutus.headline);
		assertTrue(brutus.prePot == null, "no pre-pot routine is offered for a trip that is not ready");

		Plan rex = plan("Dagannoth Rex", "melee", true, bank());
		assertEquals(Plan.Status.VIABLE_ALTERNATIVE, rex.status, "a method the Wiki does not recommend is a viable alternative, not hidden: " + rex.headline);
		assertTrue(rex.showsEquipment());

		Plan noBank = plan("Vorkath", "ranged", true, null);
		assertEquals(Plan.Status.INSUFFICIENT_EVIDENCE, noBank.status, "no bank observed: insufficient evidence, never a fabricated kit");
		assertTrue(!noBank.showsEquipment());

		Map<Integer, Long> coins = new LinkedHashMap<>();
		coins.put(995, 10_000_000L);
		Plan nothing = plan("Vorkath", "ranged", true, coins);
		assertEquals(Plan.Status.NOT_READY, nothing.status);
		assertTrue(!nothing.blockers.isEmpty() && !nothing.showsEquipment(), "no usable owned equipment is an equipment problem: " + nothing.blockers);
		for (Cell c : nothing.gear) assertTrue(c.kind != Cell.Kind.OWNED, "never an unowned item as owned");
	}

	static int weaponId(String boss, String style, Boolean members) throws Exception {
		Cell w = weapon(boss, style, members);
		return w.kind == Cell.Kind.OWNED ? w.itemId : -w.kind.ordinal() - 1;
	}
}
