package com.feralenterprises.raccoon.playtest.r02.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.host.LiveSnapshots;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Cell;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Plan;
import com.feralenterprises.raccoon.playtest.r02.shared.WildernessSafety;
import gg.feral.burrow.core.AccountModePreference.Mode;
import gg.feral.burrow.core.BestBankPlanner;
import gg.feral.burrow.core.BossRegistry;
import gg.feral.burrow.core.CombatStyle;
import gg.feral.burrow.core.HybridRosters;
import gg.feral.burrow.core.TieredOutfitterCatalog;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import gg.feral.burrow.core.WildernessBestInBankPolicy;
import gg.feral.burrow.core.WildernessDeathRisk;
import gg.feral.burrow.core.WildernessProtection;
import gg.feral.burrow.deathkeep.DeathKeepCapture;
import gg.feral.burrow.deathkeep.DeathKeepCaptureStore;
import gg.feral.burrow.deathkeep.DeathKeepObservation;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

/**
 * Combat recovery checkpoint 3: R02's Best in Bank through Burrow's own engine, from Raccoon's live snapshot evidence.
 * An owned kit is planned as owned items; a bank without the kit never shows an owned slot; no bank is Unknown; a
 * Wilderness boss is Off (guide only); a result for one account is never delivered after another account appears.
 */
public class BurrowCombatAdvisorTest {
	static final Instant T = Instant.parse("2026-11-29T18:00:00Z");
	static final String[] SKILLS = {"ATTACK", "DEFENCE", "STRENGTH", "HITPOINTS", "RANGED", "PRAYER", "MAGIC", "COOKING", "WOODCUTTING",
		"FLETCHING", "FISHING", "FIREMAKING", "CRAFTING", "SMITHING", "MINING", "HERBLORE", "AGILITY", "THIEVING", "SLAYER", "FARMING",
		"RUNECRAFT", "HUNTER", "CONSTRUCTION", "SAILING"};

	private static FixtureSnapshot task(String target, int master, String area) {
		return FixtureSnapshot.builder(AccountScope.of("live-a", 1))
			.slayer(new FixtureSnapshot.SlayerAssignment(Evidence.verified(true,T,"test"), Evidence.count(8,T,"test"),
				Evidence.unknown(), Evidence.verified(master,T,"test"), Evidence.verified(target,T,"test"),
				area == null ? Evidence.unknown() : Evidence.verified(area,T,"test"))).build();
	}

	@Test public void repeatSlayerBossesRequireMatchingCurrentAssignments() {
		var a = new BurrowCombatAdvisor((k,v) -> { });
		try {
			var unknown = FixtureSnapshot.builder(AccountScope.of("live-a", 1)).build();
			for (String boss : BossRegistry.SLAYER_BOSSES) {
				assertNotNull(a.slayerGate(unknown, boss));
				assertNotNull(a.slayerGate(task("Cows",5,null), boss));
				assertNull(a.slayerGate(task(boss,5,null), boss));
			}
			assertNull(a.slayerGate(unknown, "Vorkath"));
			assertNull(a.slayerGate(task("Hellhounds",5,null), "Cerberus"));
			assertNotNull(a.slayerGate(task("Hellhounds",7,null), "Cerberus"));
			assertNull(a.slayerGate(task("Cave krakens",8,"Kraken Cove"), "Kraken"));
			assertNotNull(a.slayerGate(task("Cave krakens",8,"Other area"), "Kraken"));
			assertNotNull(a.slayerGate(task("Hydras",8,null), "Alchemical Hydra"));
			assertNull(a.slayerGate(task("Hydras",8,"Karuulm Slayer Dungeon"), "Alchemical Hydra"));
		} finally { a.close(); }
	}

	@Test public void recommendedGearBands() {
		assertEquals(CombatAdvisor.Fit.BELOW,BountyGearFit.band(.65,1.5));
		assertEquals(CombatAdvisor.Fit.LOW_DEFENCE,BountyGearFit.band(1.0,.45));
		assertEquals(CombatAdvisor.Fit.CLOSE,BountyGearFit.band(.94,.88));
		assertEquals(CombatAdvisor.Fit.ABOVE,BountyGearFit.band(1.41,1.12));
	}

	static FixtureSnapshot snapshot(String key, int epoch, Map<Integer, Long> bank, Map<Integer, String> names) {
		LiveObservation.Builder b = LiveObservation.builder(key, T).displayName("Feralologist");
		for (String s : SKILLS) b.skill(s, 92, 6_600_000L);
		b.equipment(new LinkedHashMap<>()).inventory(new LinkedHashMap<>());
		b.membersWorld(true); // a live members session (BIB-001: an unobserved world is insufficient evidence)
		if (bank != null) b.bank(bank, T);
		if (names != null) names.forEach((id, n) -> b.item(id, new ObservedItem(n, null, null)));
		return LiveSnapshots.build(b.build(), AccountScope.of(key, epoch), 1, 1);
	}

	static Plan plan(CombatAdvisor a, FixtureSnapshot s, String boss, String style) throws Exception {
		AtomicReference<Plan> out = new AtomicReference<>();
		CountDownLatch done = new CountDownLatch(1);
		SwingUtilities.invokeAndWait(() -> a.bestInBank(s, boss, style, p -> { out.set(p); done.countDown(); }));
		done.await(60, TimeUnit.SECONDS);
		return out.get();
	}

	static String method(String boss, String style) { return BurrowCombatAdvisor.method(boss, style); }

	@Test
	public void prePotAdapterCarriesAllocationThroughVerifiedEmptyAndDoseChange() {
		CombatAdvisor advisor = new BurrowCombatAdvisor((event, detail) -> { });
		try {
			var first = advisor.prePotShelf(Map.of(385, 8, 2440, 3));
			assertNotNull(first);
			var quantityOnly = advisor.prePotShelf(Map.of(385, 1, 2440, 1, 4151, 1), first);
			assertTrue(first.sameLayout(quantityOnly));
			var empty = advisor.prePotShelf(Map.of(), first);
			assertNotNull(empty);
			assertTrue(empty.headings.isEmpty());
			assertEquals(first.allocatedRows, empty.allocatedRows);
			var refill = advisor.prePotShelf(Map.of(157, 1), empty);
			assertEquals(157, refill.items()[24]);
			assertEquals(first.headings.get(1), refill.headings.get(0));
			assertFalse(refill.sameLayout(first));
			assertNull(advisor.prePotShelf(Map.of()));
			assertNull(advisor.prePotShelf(null, first));
		} finally {
			advisor.close();
		}
	}

	@Test
	public void selectedCombatStylesResolveReviewedEncounterSwitches() {
		assertEquals("Hybrid · magic + ranged", BurrowCombatAdvisor.hybridMethod("Zulrah", List.of("ranged", "magic")));
		assertNull(BurrowCombatAdvisor.hybridMethod("Zulrah", List.of("melee", "magic")));
		assertNull(BurrowCombatAdvisor.hybridMethod("Zulrah", List.of("magic", "ranged", "melee")));
		assertEquals("Tribrid · Rex Prime Supreme", BurrowCombatAdvisor.hybridMethod("Dagannoth Kings", List.of("ranged", "melee", "magic")));
		assertEquals("Ranged + Melee (Scorching bow / Emberlight)",
			BurrowCombatAdvisor.hybridMethod("Tormented Demons", List.of("ranged", "melee")));
	}

	@Test
	public void structuredSwapSetsExposeOnlyBuiltStagesAtNativeSlots() {
		var stages = new ArrayList<HybridRosters.Stage>();
		var melee = new ArrayList<Item>(Collections.nCopies(11, null));
		melee.set(4, new Item(4151, "Whip", 1));
		melee.set(6, new Item(12954, "Defender", 1));
		var ranged = new ArrayList<Item>(Collections.nCopies(11, null));
		ranged.set(4, new Item(9185, "Crossbow", 1));
		ranged.set(3, new Item(9242, "Bolts", 32));
		stages.add(new HybridRosters.Stage("Melee", CombatStyle.MELEE, "", melee));
		stages.add(new HybridRosters.Stage("Ranged", CombatStyle.RANGED, "", ranged));
		stages.add(new HybridRosters.Stage("Magic", CombatStyle.MAGIC, "",
			Collections.nCopies(11, null)));
		var gear = Collections.nCopies(11, new BestBankPlanner.GearCell(null, null, BestBankPlanner.GearStatus.EMPTY, ""));
		var inventory = Collections.nCopies(28, new BestBankPlanner.SupplyCell(null, null, BestBankPlanner.SupplyStatus.EMPTY, ""));
		var plan = new BestBankPlanner.Plan("Test", "Hybrid", Tier.RECOMMENDED, Tier.RECOMMENDED,
			BestBankPlanner.Verdict.READY, gear, inventory, List.of(), List.of(), List.of(),
			0, 28, List.of(), "", null, List.of(), List.of(), List.of(), stages);
		var sets = BurrowCombatAdvisor.swapSets(plan);
		assertEquals(2, sets.size());
		assertEquals(Map.of(3, 4151, 5, 12954), sets.get(0).equipment);
		assertEquals(Map.of(3, 9185, 13, 9242), sets.get(1).equipment);
		CombatAdvisor advisor = new BurrowCombatAdvisor((event, detail) -> { });
		try {
			assertEquals(25264, advisor.resolveSwapItem(11773, Set.of(6737, 25264)));
			assertEquals(-1, advisor.resolveSwapItem(11773, Set.of(6737, 23595)));
		} finally {
			advisor.close();
		}
	}

	@Test
	public void scopedDeathRiskUsesDonorRulesAndRejectsUnverifiedInputs() {
		long hash = 731L;
		String key = LiveObservation.accountKey(hash);
		FixtureSnapshot original = snapshot(key, 1, Map.of(), null);
		WildernessSafety.Result encounter = WildernessSafety.boss(original, "Artio", null);
		DeathKeepCapture capture = deathCapture(hash, DeathKeepCapture.State.COMPLETE, 0);
		Evidence<List<DeathKeepCapture>> verified = Evidence.verified(List.of(capture), T, "Native Items Kept on Death");
		var result = assess(original, encounter, hash, verified, Mode.MAIN).orElseThrow();
		assertEquals(75_000L, result.budgetPerItem);
		assertEquals(3, result.assumedKeepSlots);
		assertEquals(T, result.observedAt);
		assertEquals(verified.source(), result.source);
		assertEquals(WildernessProtection.Fate.UNKNOWN, result.protection.fate(9185));
		assertFalse(result.protection.verified(List.of(9185)));
		assertEquals(5, result.scenarios.size());
		assertFalse(result.scenarios.stream().anyMatch(WildernessDeathRisk.Line::known));
		assertTrue(result.scenarios.stream().noneMatch(line -> Long.valueOf(0).equals(line.estimatedLoss())));
		var bothDepths = Evidence.verified(List.of(protectedCapture(hash, 20), protectedCapture(hash, 21)), T, verified.source());
		assertEquals(WildernessProtection.Fate.PROTECTED_CAPTURED, assess(original, encounter, hash, bothDepths, Mode.MAIN)
			.orElseThrow().protection.fate(9185));
		assertTrue(assess(original, encounter, hash, verified, Mode.IRONMAN).isEmpty());
		var ironman = Evidence.verified(List.of(deathCapture(hash, DeathKeepCapture.State.COMPLETE, 1)), T, verified.source());
		assertEquals(Mode.IRONMAN, assess(original, encounter, hash, ironman, Mode.IRONMAN).orElseThrow().mode);
		assertTrue(assess(original, encounter, hash, ironman, Mode.MAIN).isEmpty());
		assertTrue(assess(original, encounter, hash, verified, null).isEmpty());
		assertTrue(assess(original, encounter, hash, Evidence.unavailable(), Mode.MAIN).isEmpty());
		assertTrue(assess(original, encounter, hash, Evidence.stale(verified.value(), T, verified.source()), Mode.MAIN).isEmpty());
		assertTrue(assess(original, encounter, hash + 1, verified, Mode.MAIN).isEmpty());
		FixtureSnapshot relog = snapshot(key, 2, Map.of(), null);
		assertTrue(assess(relog, encounter, hash, verified, Mode.MAIN).isEmpty());
		assertTrue(ScopedWildernessRisk.assess(relog, WildernessSafety.boss(relog, "Artio", null), hash,
			new ScopedWildernessRisk.CapturePublication(original, verified), Mode.MAIN, 75_000, 3, Map.of(), Map.of(), Map.of()).isEmpty());
		assertTrue(assess(original, encounter, hash, Evidence.verified(List.of(capture,
			deathCapture(hash + 1, DeathKeepCapture.State.COMPLETE, 0)), T, verified.source()), Mode.MAIN).isEmpty());
		assertTrue(assess(original, encounter, hash, Evidence.verified(List.of(capture,
			deathCapture(hash, DeathKeepCapture.State.COMPLETE, 1)), T, verified.source()), Mode.MAIN).isEmpty());
		assertTrue(assess(original, encounter, hash, Evidence.verified(List.of(
			deathCapture(hash, DeathKeepCapture.State.PARTIAL, 0)), T, verified.source()), Mode.MAIN).isEmpty());
		assertTrue(assess(original, WildernessSafety.activity(original, WildernessSafety.WILDERNESS_SLAYER),
			hash, verified, Mode.MAIN).isEmpty());
	}

	private static java.util.Optional<ScopedWildernessRisk.Assessment> assess(FixtureSnapshot snapshot,
			WildernessSafety.Result encounter, long hash, Evidence<List<DeathKeepCapture>> captures, Mode mode) {
		return ScopedWildernessRisk.assess(snapshot, encounter, hash,
			new ScopedWildernessRisk.CapturePublication(snapshot, captures), mode, 75_000, 3,
			Map.of(), Map.of(9185, 1), Map.of());
	}

	private static DeathKeepCapture deathCapture(long hash, DeathKeepCapture.State state, int ironman) {
		var context = new DeathKeepCapture.Context(DeathKeepCaptureStore.accountKey(hash), ironman,
			null, List.of(), null, "test", List.of(972), T.toEpochMilli(), 10);
		var toggles = new DeathKeepCapture.Toggles(DeathKeepCapture.ToggleSource.SCRIPT_972_ARGS,
			0, false, 0, true, "", 0, List.of());
		var fee = new DeathKeepCapture.FeeHeader(DeathKeepCapture.FeeHeader.Mode.LOST, null);
		return new DeathKeepCapture(DeathKeepCapture.SCHEMA_VERSION, state, List.of(), 1, context, toggles, true, true,
			List.of(), List.of(), Map.of(), fee, null, "", 0L, List.of(), List.of(), 0);
	}

	private static DeathKeepCapture protectedCapture(long hash, int depth) {
		DeathKeepCapture base = deathCapture(hash, DeathKeepCapture.State.COMPLETE, 0);
		var toggles = new DeathKeepCapture.Toggles(DeathKeepCapture.ToggleSource.SCRIPT_972_ARGS,
			0, false, depth, true, "", 1, List.of(9185));
		return new DeathKeepCapture(DeathKeepCapture.SCHEMA_VERSION, base.state(), List.of(), 1, base.context(), toggles,
			true, true, List.of(), List.of(), Map.of(), base.feeHeader(), null, "", 0L, List.of(),
			List.of(new DeathKeepCapture.Slot(3, 9185, 1)), 0);
	}

	@Test
	public void sharedWildernessRulesMatchEveryDonorBossAndAlias() {
		FixtureSnapshot snapshot = snapshot("live-aaaaaaaaaaaa", 1, null, null);
		for (BossRegistry.Entry entry : BossRegistry.all()) {
			List<String> keys = new ArrayList<>(entry.aliases());
			keys.add(entry.id());
			keys.add(entry.manifestName());
			for (String key : keys) {
				WildernessSafety.Exposure expected = entry.risk() == BossRegistry.Risk.WILDERNESS
					? WildernessSafety.Exposure.WILDERNESS_FIGHT
					: entry.risk() == BossRegistry.Risk.WILDERNESS_ACCESS
						? WildernessSafety.Exposure.WILDERNESS_APPROACH : WildernessSafety.Exposure.STANDARD;
				assertEquals(expected, WildernessSafety.boss(snapshot, key, "Regular").exposure, key);
				if (entry.wilderness()) assertEquals(expected, WildernessSafety.boss(snapshot, key, null).exposure, key);
			}
		}
	}

	@Test
	public void legacyGlobalSwitchCannotLiftRaccoonGate() throws Exception {
		DeathKeepCapture capture = deathCapture(731L, DeathKeepCapture.State.COMPLETE, 0);
		WildernessBestInBankPolicy.enable(WildernessDeathRisk.fromObservations(List.of(DeathKeepObservation.of("test", capture))));
		CombatAdvisor advisor = new BurrowCombatAdvisor((event, detail) -> { });
		try {
			FixtureSnapshot otherAccount = snapshot("live-bbbbbbbbbbbb", 2, null, null);
			String style = List.of("melee", "ranged", "magic").stream().filter(s -> method("Artio", s) != null)
				.findFirst().orElseThrow();
			Plan plan = plan(advisor, otherAccount, "Artio", style);
			assertNotNull(plan);
			assertEquals(Plan.Validity.OFF, plan.validity);
			assertFalse(plan.recommendable());
			assertNull(plan.prePot);
		} finally {
			WildernessBestInBankPolicy.disable();
			SwingUtilities.invokeAndWait(advisor::close);
		}
	}

	@Test
	public void ownedKitIsPlannedAsOwnedItemsByBurrowsEngine() throws Exception {
		String m = method("Vorkath", "ranged");
		assertNotNull(m, "Vorkath has a ranged Best in Bank profile");
		var profile = TieredOutfitterCatalog.find("Vorkath", m, Tier.RECOMMENDED).profile();
		Map<Integer, Long> bank = new LinkedHashMap<>();
		Map<Integer, String> names = new LinkedHashMap<>();
		for (Item i : profile.gear()) if (i != null && i.id() > 0) { bank.merge(i.id(), (long) Math.max(1, i.amount()), Long::sum); names.put(i.id(), i.name()); }
		for (Item i : profile.inventory()) if (i != null && i.id() > 0) { bank.merge(i.id(), (long) Math.max(1, i.amount()) * 4, Long::sum); names.put(i.id(), i.name()); }
		bank.put(995, 10_000_000L);
		CombatAdvisor a = new BurrowCombatAdvisor((e, d) -> { });
		Plan p = plan(a, snapshot("live-aaaaaaaaaaaa", 1, bank, names), "Vorkath", "ranged");
		assertNotNull(p, "a plan is delivered");
		assertEquals(11, p.gear.size());
		long owned = p.gear.stream().filter(c -> c.kind == Cell.Kind.OWNED).count();
		assertTrue(owned >= 5, "owning the kit yields owned slots (" + owned + "): " + p.headline);
		for (Cell c : p.gear) if (c.kind == Cell.Kind.OWNED) assertTrue(bank.containsKey(c.itemId), "an owned cell is an item in the bank: " + c.itemId + " " + c.name);
		assertTrue(p.trust != null && !p.trust.isEmpty(), "the plan states its evidence");
		assertNotNull(p.prePot, "a recommendable plan carries Burrow's pre-pot routine");
		assertFalse(p.prePot.steps.isEmpty(), "the routine has steps");
		for (CombatAdvisor.PrePot.Step st : p.prePot.steps) {
			assertFalse(st.label.isEmpty(), "every step is labelled");
			if ("Owned".equals(st.stock)) assertTrue(st.itemId <= 0 || bank.containsKey(st.itemId) || names.containsKey(st.itemId),
				"an owned step is an observed item: " + st.itemId + " " + st.label);
		}
	}

	@Test
	public void aBankWithoutTheKitNeverShowsAnOwnedSlot() throws Exception {
		Map<Integer, Long> bank = new LinkedHashMap<>();
		bank.put(995, 10_000_000L);
		CombatAdvisor a = new BurrowCombatAdvisor((e, d) -> { });
		Plan p = plan(a, snapshot("live-aaaaaaaaaaaa", 1, bank, null), "Vorkath", "ranged");
		assertNotNull(p);
		for (Cell c : p.gear) assertFalse(c.kind == Cell.Kind.OWNED, "never unowned equipment as Best in Bank: " + c.itemId + " " + c.name);
		assertFalse(p.validity == Plan.Validity.VERIFIED, "not a verified kit: " + p.headline);
	}

	@Test
	public void noBankObservationIsUnknownNotAKit() throws Exception {
		CombatAdvisor a = new BurrowCombatAdvisor((e, d) -> { });
		Plan p = plan(a, snapshot("live-aaaaaaaaaaaa", 1, null, null), "Vorkath", "ranged");
		assertNotNull(p);
		assertEquals(Plan.Validity.UNKNOWN, p.validity);
		assertFalse(p.recommendable());
		assertNull(p.prePot, "no evidence, no routine");
		for (Cell c : p.gear) assertFalse(c.kind == Cell.Kind.OWNED);
	}

	@Test
	public void wildernessBossIsOffGuideOnly() throws Exception {
		CombatAdvisor a = new BurrowCombatAdvisor((e, d) -> { });
		String m = null;
		for (String style : new String[] {"melee", "ranged", "magic"}) if (m == null && method("Artio", style) != null) {
			Map<Integer, Long> bank = new LinkedHashMap<>();
			bank.put(995, 1L);
			Plan p = plan(a, snapshot("live-aaaaaaaaaaaa", 1, bank, null), "Artio", style);
			assertNotNull(p);
			assertEquals(Plan.Validity.OFF, p.validity, "Wilderness: Best in Bank off");
			assertNull(p.prePot, "Wilderness: no routine (guide only)");
			for (Cell c : p.gear) assertFalse(c.kind == Cell.Kind.OWNED);
			m = style;
		}
		assertNotNull(m, "Artio has a profile to check");
	}

	@Test
	public void aResultForOneAccountIsNeverDeliveredAfterAnotherAppears() throws Exception {
		CombatAdvisor a = new BurrowCombatAdvisor((e, d) -> { });
		Map<Integer, Long> bank = new LinkedHashMap<>();
		bank.put(995, 5L);
		List<Plan> delivered = new ArrayList<>();
		SwingUtilities.invokeAndWait(() -> {
			a.bestInBank(snapshot("live-aaaaaaaaaaaa", 1, bank, null), "Vorkath", "ranged", delivered::add);
			Map<Integer, Long> other = new LinkedHashMap<>();
			other.put(995, 7L);
			// Another account's evidence arrives before A's plan can be delivered.
			a.bestInBank(snapshot("live-bbbbbbbbbbbb", 2, other, null), "Vorkath", "magic", p -> { });
		});
		Thread.sleep(3000);
		SwingUtilities.invokeAndWait(() -> { });
		assertTrue(delivered.isEmpty(), "account A's plan was fenced out after account B appeared");
	}

	@Test
	public void unsupportedEncounterIsNotPlanned() {
		CombatAdvisor a = new BurrowCombatAdvisor((e, d) -> { });
		assertFalse(a.supports("Not a boss", "melee"));
		assertNull(method(null, "melee"));
	}
}
