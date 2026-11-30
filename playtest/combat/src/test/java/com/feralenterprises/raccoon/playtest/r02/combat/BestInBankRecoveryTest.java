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
		assertEquals(BLOWPIPE, weaponId("Zulrah", "ranged", true), "no ring of recoil is a readiness gap; the owned blowpipe is still the best available weapon");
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
