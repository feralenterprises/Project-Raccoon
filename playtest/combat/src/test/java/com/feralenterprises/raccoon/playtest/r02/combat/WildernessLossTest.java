package com.feralenterprises.raccoon.playtest.r02.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.host.LiveSnapshots;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Cell;
import com.feralenterprises.raccoon.playtest.r02.shared.WildernessCheck;
import com.feralenterprises.raccoon.playtest.r02.shared.WildernessCheck.Verdict;
import gg.feral.burrow.core.NeverRisk;
import gg.feral.burrow.core.WildernessDeathRisk.Scenario;
import gg.feral.burrow.core.WildernessLoss;
import gg.feral.burrow.core.WildernessLoss.Carried;
import gg.feral.burrow.core.WildernessLoss.Estimate;
import gg.feral.burrow.core.WildernessLoss.Fate;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

/**
 * WILD-001 estimated GP loss (owner decision 2026-11-30: estimated loss, not carried value; unknowns conservative).
 * Expected numbers come from docs/wild-001/risk_fixtures.py, an independent brute force over the keep rule; they are not
 * derived from the Java formula.
 */
public class WildernessLossTest {
	private static final Scenario[] ORDER = Scenario.values();

	private static Carried point(int id, long qty, long price) { return new Carried(id, qty, price, price, Fate.STANDARD, "item " + id); }

	private static void expect(List<Estimate> got, long[] min, long[] max, boolean exact) {
		assertEquals(ORDER.length, got.size());
		for (int i = 0; i < ORDER.length; i++) {
			Estimate e = got.get(i);
			assertEquals(ORDER[i], e.scenario);
			assertTrue(e.known(), e.toString());
			if (exact) {
				assertTrue(e.low == min[i] && e.high == max[i], ORDER[i] + ": expected " + min[i] + ".." + max[i] + " got " + e);
			} else {
				assertTrue(e.low <= min[i] && e.high >= max[i], ORDER[i] + ": must contain " + min[i] + ".." + max[i] + " got " + e);
			}
		}
	}

	@Test
	public void keptSlotsFollowSkullAndProtectItem() {
		// F1: point prices, the stacks never among the most valuable units.
		List<Carried> f1 = List.of(point(1, 1, 5_000_000), point(2, 1, 1_200_000), point(3, 1, 800_000), point(4, 1, 300_000),
			point(5, 1, 90_000), point(6, 500, 120), point(7, 20, 2_000));
		long[] f1loss = {490_000, 490_000, 190_000, 2_490_000, 7_490_000};
		expect(WildernessLoss.estimate(f1), f1loss, f1loss, true);
		// Estimated loss, never carried value: unskulled is far below the 7,490,000 carried.
		assertTrue(WildernessLoss.estimate(f1, Scenario.KILLED_BY_BOSS).high < 7_490_000L);
	}

	@Test
	public void unverifiedStackProtectionIsARangeNotAGuess() {
		// F2: a stack worth more per unit than the single item.
		List<Carried> f2 = List.of(point(1, 1, 100_000), point(2, 10, 200_000));
		expect(WildernessLoss.estimate(f2), new long[] {1_500_000, 1_500_000, 1_300_000, 1_900_000, 2_100_000},
			new long[] {2_000_000, 2_000_000, 2_000_000, 2_000_000, 2_100_000}, true);
	}

	@Test
	public void priceRangesAlwaysContainTheTrueLoss() {
		// F3: uncertain prices; the engine's range must contain every true outcome.
		List<Carried> f3 = List.of(new Carried(1, 1, 900_000L, 1_100_000L, Fate.STANDARD, "A"), point(2, 1, 1_000_000),
			new Carried(3, 1, 50_000L, 60_000L, Fate.STANDARD, "C"), new Carried(4, 1, 400_000L, 500_000L, Fate.STANDARD, "D"));
		expect(WildernessLoss.estimate(f3), new long[] {50_000, 50_000, 0, 1_350_000, 2_350_000},
			new long[] {60_000, 60_000, 0, 1_560_000, 2_660_000}, false);
	}

	@Test
	public void missingPriceOrUnverifiedOutcomeIsUnknownButKeepsAValidFloor() {
		Carried untradeable = new Carried(9, 1, null, null, Fate.UNVERIFIED, "Fire cape");
		Carried priced = new Carried(8, 1, 3_000_000L, 3_000_000L, Fate.UNVERIFIED, "Charged thing");
		Carried unpriced = new Carried(7, 1, null, null, Fate.STANDARD, "Unpriced");
		List<Carried> items = new ArrayList<>(List.of(point(1, 1, 5_000_000), point(2, 1, 1_000_000), untradeable, priced, unpriced));
		for (Estimate e : WildernessLoss.estimate(items)) {
			assertTrue(!e.known(), "never known with an unverified item: " + e);
			assertTrue(e.unknown.contains("Fire cape: death outcome not verified") && e.unknown.contains("Charged thing: death outcome not verified")
				&& e.unknown.contains("Unpriced: no price"), e.unknown.toString());
		}
		// The floor ignores unverified items (an always-kept item must not raise it): skulled loses at least the 6,000,000 verified.
		assertEquals(6_000_000L, WildernessLoss.estimate(items, Scenario.PKED_SKULLED).low);
		assertEquals(0L, WildernessLoss.estimate(items, Scenario.KILLED_BY_BOSS).low);
	}

	@Test
	public void verdictBoundariesAndPrecedence() {
		List<Estimate> f1 = WildernessLoss.estimate(List.of(point(1, 1, 5_000_000), point(2, 1, 1_200_000), point(3, 1, 800_000),
			point(4, 1, 300_000), point(5, 1, 90_000), point(6, 500, 120), point(7, 20, 2_000)));
		Set<Scenario> all = EnumSet.allOf(Scenario.class), unskulled = EnumSet.of(Scenario.KILLED_BY_BOSS, Scenario.PKED_NO_PRAYER, Scenario.PKED);
		// Every scenario counts by default: the worst (skulled, no prayer) decides.
		assertEquals(Verdict.WITHIN_BUDGET, WildernessChecks.verdict(false, false, f1, all, 7_490_000L), "equal is within");
		assertEquals(Verdict.OVER_BUDGET, WildernessChecks.verdict(false, false, f1, all, 7_489_999L), "one GP over");
		assertEquals(Verdict.NO_BUDGET, WildernessChecks.verdict(false, false, f1, all, null), "no invented default");
		assertEquals(Verdict.NEVER_RISK_CONFLICT, WildernessChecks.verdict(true, false, f1, all, Long.MAX_VALUE), "Never Risk first");
		assertEquals(Verdict.UNKNOWN, WildernessChecks.verdict(false, true, f1, all, Long.MAX_VALUE), "unread list is not safe");
		// If the owner counts only unskulled scenarios, Protect Item still cannot lower the verdict: 490,000 decides, not 190,000.
		assertEquals(Verdict.WITHIN_BUDGET, WildernessChecks.verdict(false, false, f1, unskulled, 490_000L));
		assertEquals(Verdict.OVER_BUDGET, WildernessChecks.verdict(false, false, f1, unskulled, 489_999L));
		// A range straddling the budget is unknown, never within.
		List<Estimate> f2 = WildernessLoss.estimate(List.of(point(1, 1, 100_000), point(2, 10, 200_000)));
		Set<Scenario> boss = EnumSet.of(Scenario.KILLED_BY_BOSS);
		assertEquals(Verdict.UNKNOWN, WildernessChecks.verdict(false, false, f2, boss, 1_800_000L), "1,500,000..2,000,000 straddles");
		assertEquals(Verdict.WITHIN_BUDGET, WildernessChecks.verdict(false, false, f2, boss, 2_000_000L));
		assertEquals(Verdict.OVER_BUDGET, WildernessChecks.verdict(false, false, f2, boss, 1_499_999L));
		// An unknown item cannot make a setup within, but a proven floor over the budget is still over.
		List<Estimate> partial = WildernessLoss.estimate(List.of(point(1, 1, 5_000_000), new Carried(9, 1, null, null, Fate.UNVERIFIED, "x")));
		assertEquals(Verdict.UNKNOWN, WildernessChecks.verdict(false, false, partial, all, Long.MAX_VALUE));
		assertEquals(Verdict.OVER_BUDGET, WildernessChecks.verdict(false, false, partial, all, 4_999_999L));
		assertEquals(Verdict.UNKNOWN, WildernessChecks.verdict(false, false, f1, EnumSet.noneOf(Scenario.class), Long.MAX_VALUE), "nothing counted is not safe");
	}

	private static final int WHIP = 4151, CAPE = 6570, SHARK = 385, CHINS = 11959;

	static FixtureSnapshot snapshot(String key, Map<Integer, ObservedItem> items, Map<Integer, Long> bank) {
		LiveObservation.Builder b = LiveObservation.builder(key, BestInBankModesTest.T).displayName("Feralologist");
		for (String s : BurrowCombatAdvisorTest.SKILLS) b.skill(s, 90, 5_400_000L);
		b.equipment(new LinkedHashMap<>()).inventory(new LinkedHashMap<>()).bank(new LinkedHashMap<>(bank), BestInBankModesTest.T).membersWorld(true);
		items.forEach(b::item);
		return LiveSnapshots.build(b.build(), AccountScope.of(key, 1), 1, 1);
	}

	private static List<Cell> setup(int... idQty) {
		List<Cell> out = new ArrayList<>();
		for (int i = 0; i < idQty.length; i += 2) out.add(new Cell(Cell.Kind.OWNED, idQty[i], idQty[i + 1], idQty[i], "", ""));
		return out;
	}

	@Test
	public void readsTheSnapshotsOwnEvidenceAndChangesWhenItChanges() throws Exception {
		Path dir = Files.createTempDirectory("wild-loss");
		String a = "live-aaaaaaaaaaaa", b = "live-bbbbbbbbbbbb";
		Map<Integer, ObservedItem> priced = Map.of(WHIP, new ObservedItem("Abyssal whip", "Gear", 1_400_000L, true),
			SHARK, new ObservedItem("Shark", "Supplies", 900L, true), CHINS, new ObservedItem("Black chinchompa", "Gear", 2_000L, true));
		Map<Integer, Long> bank = Map.of(WHIP, 1L, SHARK, 20L);
		FixtureSnapshot sa = snapshot(a, priced, bank), sb = snapshot(b, priced, bank);
		List<Cell> gear = setup(WHIP, 1), inv = setup(SHARK, 20, CHINS, 300);
		BurrowCombatAdvisor advisor = new BurrowCombatAdvisor((e, d) -> { }, dir);
		try {
			BestInBankModesTest.await(done -> advisor.loadWilderness(sa, done));
			BestInBankModesTest.await(done -> advisor.loadWilderness(sb, done));
			BestInBankModesTest.await(done -> advisor.setRiskBudget(sa, 2_018_000L, done));
			SwingUtilities.invokeAndWait(() -> {
				// Carried: 1,400,000 + 18,000 + 600,000 = 2,018,000; unskulled keeps the whip and two units (2,000 chins).
				WildernessCheck c = advisor.wildernessCheck(sa, gear, inv);
				assertEquals(Verdict.WITHIN_BUDGET, c.verdict, c.unknowns + " " + scenarios(c));
				assertEquals(Long.valueOf(2_018_000L), c.budget);
				WildernessCheck.Scenario boss = c.scenarios.get(0);
				assertTrue(boss.known() && boss.low == 614_000L && boss.high == 618_000L, "boss death " + boss.low + ".." + boss.high);
				assertEquals(List.of("Black chinchompa (have 0 of 300)").size(), c.unavailable.size(), "stale item reported: " + c.unavailable);
				assertTrue(c.unavailable.get(0).startsWith("Black chinchompa"), c.unavailable.toString());
				// Account isolation: the other account has no budget.
				assertEquals(Verdict.NO_BUDGET, advisor.wildernessCheck(sb, gear, inv).verdict);
				// Equipment transition: one more whip in the inventory (a switch) is over the same budget.
				assertEquals(Verdict.OVER_BUDGET, advisor.wildernessCheck(sa, gear, setup(SHARK, 20, CHINS, 300, WHIP, 1)).verdict);
			});
			// Evidence invalidation: an unpriced or untradeable item makes the same setup unknown; the price arriving restores it.
			Map<Integer, ObservedItem> unpriced = new LinkedHashMap<>(priced);
			unpriced.put(WHIP, new ObservedItem("Abyssal whip", "Gear", null, true));
			unpriced.put(CAPE, new ObservedItem("Fire cape", "Gear", null, false));
			FixtureSnapshot before = snapshot(a, unpriced, bank);
			SwingUtilities.invokeAndWait(() -> {
				WildernessCheck c = advisor.wildernessCheck(before, gear, inv);
				assertEquals(Verdict.UNKNOWN, c.verdict);
				assertTrue(c.unknowns.contains("Abyssal whip: no price"), c.unknowns.toString());
				WildernessCheck cape = advisor.wildernessCheck(sa, setup(WHIP, 1, CAPE, 1), inv);
				assertEquals(Verdict.UNKNOWN, cape.verdict, "a tradeable flag not read is not safe");
				WildernessCheck untradeable = advisor.wildernessCheck(before, setup(CAPE, 1), setup(SHARK, 20));
				assertTrue(untradeable.unknowns.contains("Fire cape: death outcome not verified"), untradeable.unknowns.toString());
				assertEquals(Verdict.WITHIN_BUDGET, advisor.wildernessCheck(sa, gear, inv).verdict, "the price is back");
			});
		} finally { advisor.close(); }
	}

	@Test
	public void neverRiskStillWinsOverAnyBudget() throws Exception {
		Path dir = Files.createTempDirectory("wild-loss-never");
		Map<Integer, ObservedItem> priced = Map.of(WHIP, new ObservedItem("Abyssal whip", "Gear", 1_400_000L, true));
		FixtureSnapshot s = snapshot("live-aaaaaaaaaaaa", priced, Map.of(WHIP, 1L));
		BurrowCombatAdvisor advisor = new BurrowCombatAdvisor((e, d) -> { }, dir);
		try {
			BestInBankModesTest.await(done -> advisor.loadWilderness(s, done));
			BestInBankModesTest.await(done -> advisor.setNeverRisk(s, Set.of(WHIP), done));
			BestInBankModesTest.await(done -> advisor.setRiskBudget(s, Long.MAX_VALUE, done));
			SwingUtilities.invokeAndWait(() -> assertEquals(Verdict.NEVER_RISK_CONFLICT, advisor.wildernessCheck(s, setup(WHIP, 1), List.of()).verdict,
				"a budget, Protect Item or any protection cannot bypass Never Risk"));
		} finally { advisor.close(); }
		assertTrue(NeverRisk.of(List.of(WHIP)).covers(WHIP));
	}

	private static String scenarios(WildernessCheck c) {
		StringBuilder b = new StringBuilder();
		for (WildernessCheck.Scenario s : c.scenarios) b.append(s.label).append('=').append(s.low).append("..").append(s.high).append(' ');
		return b.toString();
	}
}
