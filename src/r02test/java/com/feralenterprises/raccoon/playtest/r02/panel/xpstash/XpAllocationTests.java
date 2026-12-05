package com.feralenterprises.raccoon.playtest.r02.panel.xpstash;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.SkillObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures;
import com.feralenterprises.raccoon.playtest.r02.panel.bank.LaneInputs;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * PAR-11 allocation regressions against the approved catalogue (Lane Inputs ZIP): one material ledger, so a supply
 * claimed by one training method is never also counted by a competing one; outputs feed later methods only once;
 * stock moved between the bank and the inventory is not counted twice; level gates and source relevance.
 * Synthetic stocks only. Item ids: gold bar 2357, sapphire 1607, wool 1737, ball of wool 1759, gold amulet (u) 1673,
 * logs 1511, Guam seed 5291. Expected values are worked by hand from the catalogue rows each case names.
 */
public final class XpAllocationTests {
	private static int checks, failures;
	private static final Instant T0 = TestFixtures.T0;
	static final int GOLD_BAR = 2357, SAPPHIRE = 1607, WOOL = 1737, BALL_OF_WOOL = 1759, GOLD_AMULET_U = 1673, LOGS = 1511;

	public static void main(String[] args) throws Exception {
		XpEngine engine = new XpEngine(XpData.load(LaneInputs.open(Paths.get(args[0]))));
		sharedPrimaryAndSecondary(engine);
		generatedSecondary(engine);
		bankInventoryTransfer(engine);
		sourceRelevance(engine);
		levels(engine);
		invalidation(engine);
		System.out.println("XP Stash allocation: " + (checks - failures) + "/" + checks + " checks passed");
		if (failures > 0) System.exit(1);
	}

	static FixtureSnapshot bank(int level, Map<Integer, Long> items) {
		FixtureSnapshot.Builder b = FixtureSnapshot.builder(AccountScope.of("A", 1)).generation(1).revision(1)
			.container(new ContainerObservation(Container.BANK, ContainerState.CURRENT, T0, "bank", items));
		if (level > 0) for (String s : new String[] {"crafting", "firemaking", "farming", "fletching"})
			b.skill(s, new SkillObservation(Evidence.verified(level, T0, "x"), Evidence.verified(XpEngine.threshold(level), T0, "x")));
		return b.build();
	}

	static Map<Integer, Long> items(int... idQty) {
		Map<Integer, Long> m = new LinkedHashMap<>();
		for (int i = 0; i < idQty.length; i += 2) m.put(idQty[i], (long) idQty[i + 1]);
		return m;
	}

	static XpEngine.Options opts(String skill, boolean limit) {
		XpEngine.Options o = new XpEngine.Options();
		o.skill = skill;
		o.limit = limit;
		return o;
	}

	static XpEngine.Entry entry(XpEngine.Result r, String key) {
		return r.entries.stream().filter(e -> e.key.equals(key)).findFirst().orElse(null);
	}

	/**
	 * Gold bars are the primary of the gold-jewellery method and a secondary of every gem-jewellery method. The existing
	 * processing order runs a method after any method that feeds it (here the gem-cutting method feeds the sapphire
	 * method), so the gold-jewellery method takes the bars first; the sapphire method then sees none left.
	 */
	static void sharedPrimaryAndSecondary(XpEngine engine) {
		// Crafting rows: SAPPHIRE_RING 40 XP (1 sapphire + 1 gold bar), GOLD_RING 15 XP (1 gold bar).
		XpEngine.Result on = engine.calculate(bank(99, items(SAPPHIRE, 100, GOLD_BAR, 100)), opts("Crafting", true));
		check("limit on: 100 bars make 100 gold rings (1,500); the sapphire method cannot reuse them (was 5,500)",
			Objects.equals(on.total, 1500d) && entry(on, "Crafting|SAPPHIRE").runs == 0 && on.leftover.getOrDefault(GOLD_BAR, 0L) == 0);
		XpEngine.Result off = engine.calculate(bank(99, items(SAPPHIRE, 100, GOLD_BAR, 100)), opts("Crafting", false));
		XpEngine.Entry rings = entry(off, "Crafting|SAPPHIRE");
		check("limit off: the estimate is hypothetical and says so: 100 bars wanted, 0 left after gold rings (was 100)",
			Objects.equals(off.total, 5500d) && rings.needs.get(0).wanted == 100 && Objects.equals(rings.needs.get(0).available, 0L));
		XpEngine.Options gemsFirst = opts("Crafting", true);
		gemsFirst.ignored.add("Crafting|GOLD_BAR");
		XpEngine.Result chosen = engine.calculate(bank(99, items(SAPPHIRE, 100, GOLD_BAR, 60)), gemsFirst);
		check("ignoring gold jewellery gives the bars to sapphire rings: 60 rings (2,400), 40 sapphires left",
			Objects.equals(chosen.total, 2400d) && chosen.leftover.get(SAPPHIRE) == 40 && chosen.leftover.get(GOLD_BAR) == 0);
		check("an ignored method consumes nothing", entry(chosen, "Crafting|GOLD_BAR").runs == 0);
		for (XpEngine.Result r : new XpEngine.Result[] {on, off, chosen})
			check("conservation: no stock goes negative", r.leftover.values().stream().allMatch(v -> v >= 0));
	}

	/** Spun wool feeds amulet stringing as a secondary: generated once, consumed once. */
	static void generatedSecondary(XpEngine engine) {
		// BALL_OF_WOOL 2.5 XP (wool -> ball of wool); GOLD_AMULET 4 XP (gold amulet (u) + ball of wool).
		FixtureSnapshot s = bank(99, items(WOOL, 10, GOLD_AMULET_U, 10));
		XpEngine.Result on = engine.calculate(s, opts("Crafting", true));
		check("cascade + limit: 10 balls of wool spun then used to string 10 amulets (25 + 40 = 65)", Objects.equals(on.total, 65d)
			&& entry(on, "Crafting|GOLD_AMULET_U").runs == 10);
		XpEngine.Options off = opts("Crafting", true);
		off.cascade = false;
		check("cascade off: generated wool is not available, amulets limited to 0 (25)", Objects.equals(engine.calculate(s, off).total, 25d));
		FixtureSnapshot both = bank(99, items(WOOL, 10, BALL_OF_WOOL, 5, GOLD_AMULET_U, 12));
		check("owned balls first, then generated: 12 amulets strung (25 + 48 = 73)", Objects.equals(engine.calculate(both, opts("Crafting", true)).total, 73d));
	}

	/** A withdrawal after the last bank capture must not prove a second copy. */
	static void bankInventoryTransfer(XpEngine engine) {
		FixtureSnapshot s = FixtureSnapshot.builder(AccountScope.of("A", 1)).generation(1).revision(1)
			.container(new ContainerObservation(Container.BANK, ContainerState.HISTORICAL, T0, "bank", items(LOGS, 100)))
			.container(new ContainerObservation(Container.INVENTORY, ContainerState.CURRENT, T0.plusSeconds(30), "inv", items(LOGS, 28)))
			.skill("firemaking", new SkillObservation(Evidence.verified(99, T0, "x"), Evidence.verified(13_034_431L, T0, "x"))).build();
		XpEngine.Options o = opts("Firemaking", false);
		o.sources.put("inventory", true);
		check("saved bank 100 logs + 28 withdrawn: 100 logs (4,000), not 128", Objects.equals(engine.calculate(s, o).total, 4000d));
		FixtureSnapshot open = FixtureSnapshot.builder(AccountScope.of("A", 1)).generation(1).revision(1)
			.container(new ContainerObservation(Container.BANK, ContainerState.CURRENT, T0, "bank", items(LOGS, 72)))
			.container(new ContainerObservation(Container.INVENTORY, ContainerState.CURRENT, T0, "inv", items(LOGS, 28)))
			.skill("firemaking", new SkillObservation(Evidence.verified(99, T0, "x"), Evidence.verified(13_034_431L, T0, "x"))).build();
		check("bank open (same moment): 72 + 28 = 100 logs (4,000)", Objects.equals(engine.calculate(open, o).total, 4000d));
	}

	/** The seed vault only holds Farming items; an unobserved vault cannot make other skills partial. */
	static void sourceRelevance(XpEngine engine) {
		FixtureSnapshot s = bank(99, items(LOGS, 10));
		XpEngine.Options fm = opts("Firemaking", true);
		XpEngine.Result r = engine.calculate(s, fm);
		check("Firemaking with the default sources is complete (vault irrelevant)", r.complete && XpEngine.warning(r, fm) == null);
		XpEngine.Options farm = opts("Farming", true);
		check("Farming with an unobserved seed vault stays partial", !engine.calculate(s, farm).complete
			&& "Estimate covers observed sources only.".equals(XpEngine.warning(engine.calculate(s, farm), farm)));
		XpEngine.Options potions = opts("Herblore", true);
		check("Herblore includes potion storage by default (donor default) and, unobserved, stays partial",
			Boolean.TRUE.equals(potions.sources.get("potions")) && !engine.calculate(s, potions).complete);
		check("potion storage status is reported", "unavailable".equals(XpEngine.sourceStatus(s, "potions")));
	}

	static void levels(XpEngine engine) {
		XpEngine.Result low = engine.calculate(bank(10, items(SAPPHIRE, 10, GOLD_BAR, 10)), opts("Crafting", false));
		check("level 10 crafting: sapphire jewellery locked, gold ring (lvl 5) only = 150", Objects.equals(low.total, 150d)
			&& entry(low, "Crafting|SAPPHIRE").chosen == null);
		XpEngine.Options boost = opts("Crafting", true);
		boost.boost = 10;
		boost.ignored.add("Crafting|GOLD_BAR");
		check("an explicit +10 boost unlocks the sapphire ring (lvl 20) = 400", Objects.equals(engine.calculate(bank(10, items(SAPPHIRE, 10, GOLD_BAR, 10)), boost).total, 400d));
		XpEngine.Result unknown = engine.calculate(bank(0, items(SAPPHIRE, 10, GOLD_BAR, 10)), opts("Crafting", false));
		check("unknown level: flagged, so the page says level gates could not be applied", unknown.levelUnknown && unknown.currentLevel == null);
		check("a verified level is not flagged", !low.levelUnknown);
	}

	/** Every reading is recalculated: a bank change is never answered from an earlier result. */
	static void invalidation(XpEngine engine) {
		XpEngine.Options o = opts("Firemaking", false);
		Double before = engine.calculate(bank(99, items(LOGS, 10)), o).total;
		Double after = engine.calculate(bank(99, items(LOGS, 3)), o).total;
		check("10 logs then 3 logs: 400 then 120", Objects.equals(before, 400d) && Objects.equals(after, 120d));
	}

	private static void check(String name, boolean ok) {
		checks++;
		if (!ok) failures++;
		System.out.println((ok ? "  PASS " : "  FAIL ") + name);
	}
}
