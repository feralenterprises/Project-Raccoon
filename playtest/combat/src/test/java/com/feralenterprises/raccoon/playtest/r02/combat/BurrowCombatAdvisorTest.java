package com.feralenterprises.raccoon.playtest.r02.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.host.LiveSnapshots;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Cell;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Plan;
import gg.feral.burrow.core.TieredOutfitterCatalog;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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

	static FixtureSnapshot snapshot(String key, int epoch, Map<Integer, Long> bank, Map<Integer, String> names) {
		LiveObservation.Builder b = LiveObservation.builder(key, T).displayName("Feralologist");
		for (String s : SKILLS) b.skill(s, 92, 6_600_000L);
		b.equipment(new LinkedHashMap<>()).inventory(new LinkedHashMap<>());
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
