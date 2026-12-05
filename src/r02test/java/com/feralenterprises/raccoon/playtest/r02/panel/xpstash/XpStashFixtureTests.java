package com.feralenterprises.raccoon.playtest.r02.panel.xpstash;

import com.feralenterprises.raccoon.playtest.r02.assembly.R02Composition;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.SkillObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures;
import com.feralenterprises.raccoon.playtest.r02.shared.Lane;
import com.feralenterprises.raccoon.playtest.r02.shared.R02Assets;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteRegistration;
import com.feralenterprises.raccoon.ui.asset.ArtKey;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.asset.NativeSprite;
import com.feralenterprises.raccoon.ui.component.RDropdown;
import com.feralenterprises.raccoon.ui.component.SegmentedSelector;
import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import com.feralenterprises.raccoon.ui.theme.TextScale;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Component;
import java.awt.image.BufferedImage;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;

/**
 * PAR-11 public regressions (run by {@code check}, no private inputs): the real {@link XpEngine} and the real Spoons'
 * Stored Supplies page over a SYNTHETIC test catalogue. Every item, recipe and XP value below is a labelled test fixture
 * (ids 900001+), chosen so each expected value can be worked by hand; none is a claim about the game or the approved
 * catalogue. The approved-catalogue suites ({@code xpStashAllocationTests} and friends) remain owner-run.
 *
 * <p>Covers: one material ledger (shared primary/secondary, ignored methods), generated secondaries, unused piped
 * outputs and partly used potions returned (conservation), potential vs trainable-now XP, bank/inventory transfer, source
 * status (observed / saved / unavailable) and relevance, account isolation, bank-change invalidation through the page,
 * a seeded conservation sweep, and a layout audit of all three tabs at 225/263/280 px for every text scale, regular and
 * bold. Synthetic rendering is not native acceptance.
 */
public final class XpStashFixtureTests {
	private static int checks, failures;
	private static final Instant T0 = TestFixtures.T0;
	static final int BAR = 900001, GEM = 900002, FLEECE = 900003, YARN = 900004, BLANK = 900005, CLAY = 900007, POT = 900008,
		GLAZE = 900009, DOSE1 = 900011, DOSE2 = 900012, DOSE3 = 900013, DOSE4 = 900014, HERB = 900010, LOG = 900020, SEED = 900021;
	private static final int[] WIDTHS = {225, 263, 280};

	static final String RECIPES = "{\"recipes\":["
		+ r("BAR_RING", "Fixture bar ring", "Crafting", "BAR", 5, 15, "[900001]", "[]", null, null)
		+ "," + r("BAR_NECKLACE", "Fixture bar necklace", "Crafting", "BAR", 30, 30, "[900001]", "[]", null, null)
		+ "," + r("GEM_RING", "Fixture gem ring", "Crafting", "GEM", 20, 40, "[900002]", "[{\"id\":900001,\"qty\":1}]", null, null)
		+ "," + r("SPIN", "Fixture spin", "Crafting", "FLEECE", 10, 2.5, "[900003]", "[]", null, "{\"id\":900004,\"qty\":1}")
		+ "," + r("STRING", "Fixture string", "Crafting", "BLANK", 8, 4, "[900005]", "[{\"id\":900004,\"qty\":1}]", null, null)
		+ "," + r("FIRE_CLAY", "Fixture fire clay", "Crafting", "CLAY", 1, 6, "[900007]", "[]", null, "{\"id\":900008,\"qty\":1}")
		+ "," + r("GLAZE_POT", "Fixture glaze pot", "Crafting", "POT", 1, 10, "[900008]", "[{\"id\":900009,\"qty\":1}]", null, null)
		+ "," + r("MIX", "Fixture mix", "Herblore", "HERB", 3, 10, "[900010]", "[]", "{\"type\":\"dose\",\"ids\":[900011,900012,900013,900014]}", null)
		+ "," + r("BURN", "Fixture burn", "Firemaking", "LOG", 1, 40, "[900020]", "[]", null, null)
		+ "," + r("PLANT", "Fixture plant", "Farming", "SEED", 1, 10, "[900021]", "[]", null, null)
		+ "],\"cacheKeys\":{}}";
	static final String NAMES = "{\"900001\":\"Fixture bar\",\"900002\":\"Fixture gem\",\"900003\":\"Fixture fleece\",\"900004\":\"Fixture yarn\","
		+ "\"900005\":\"Fixture blank\",\"900007\":\"Fixture clay\",\"900008\":\"Fixture pot\",\"900009\":\"Fixture glaze\",\"900010\":\"Fixture herb\","
		+ "\"900011\":\"Fixture tonic(1)\",\"900012\":\"Fixture tonic(2)\",\"900013\":\"Fixture tonic(3)\",\"900014\":\"Fixture tonic(4)\","
		+ "\"900020\":\"Fixture log\",\"900021\":\"Fixture seed\"}";
	static final String MODIFIERS = "{\"BONES\":[],\"ASHES\":[],\"CONSTRUCTION_BONES\":[],\"SALVAGE\":[],\"ZEALOTS_EXCLUDED\":[],"
		+ "\"zealotsSave\":0.0125,\"outfitXp\":[0.004,0.008,0.006,0.002,0.025]}";

	private static String r(String key, String name, String skill, String input, int level, double xp, String ids, String sec, String special, String output) {
		return "{\"key\":\"" + key + "\",\"name\":\"" + name + "\",\"skill\":\"" + skill + "\",\"input\":\"" + input + "\",\"level\":" + level
			+ ",\"xp\":" + xp + ",\"ids\":" + ids + ",\"secondaries\":" + sec + (special == null ? "" : ",\"special\":" + special)
			+ (output == null ? "" : ",\"output\":" + output) + "}";
	}

	public static void main(String[] args) throws Exception {
		XpData data = XpData.fromJson(RECIPES, NAMES, MODIFIERS);
		XpEngine engine = new XpEngine(data);
		sharedLedger(engine);
		generatedAndPiped(engine);
		doses(engine);
		trainableAndPotential(engine);
		transferAndStatus(engine);
		isolation(engine);
		conservationSweep(engine);
		SwingUtilities.invokeAndWait(() -> page(data));
		System.out.println("XP Stash fixture regressions: " + (checks - failures) + "/" + checks + " checks passed");
		if (failures > 0) System.exit(1);
	}

	// ------------------------------------------------------------------ snapshots

	static Map<Integer, Long> items(int... idQty) {
		Map<Integer, Long> m = new LinkedHashMap<>();
		for (int i = 0; i < idQty.length; i += 2) m.put(idQty[i], (long) idQty[i + 1]);
		return m;
	}

	static FixtureSnapshot account(String id, int gen, long rev, int level, Map<Integer, Long> bank) {
		FixtureSnapshot.Builder b = FixtureSnapshot.builder(AccountScope.of(id, 1)).generation(gen).revision(rev)
			.container(new ContainerObservation(Container.BANK, ContainerState.CURRENT, T0, "fixture bank", bank));
		if (level > 0) for (String s : new String[] {"crafting", "herblore", "firemaking", "farming"})
			b.skill(s, new SkillObservation(Evidence.verified(level, T0, "fixture"), Evidence.verified(XpEngine.threshold(level), T0, "fixture")));
		return b.build();
	}

	static FixtureSnapshot bank(int level, Map<Integer, Long> bank) { return account("A", 1, 1, level, bank); }

	static XpEngine.Options opts(String skill, boolean limit) {
		XpEngine.Options o = new XpEngine.Options();
		o.skill = skill;
		o.limit = limit;
		return o;
	}

	static XpEngine.Entry entry(XpEngine.Result r, String key) {
		return r.entries().stream().filter(e -> e.key().equals(key)).findFirst().orElseThrow();
	}

	static long left(XpEngine.Result r, int id) { return r.leftover().getOrDefault(id, 0L); }

	// ------------------------------------------------------------------ numerical

	/** Bars are one method's primary and another's secondary: counted once, by the method that takes them first. */
	static void sharedLedger(XpEngine engine) {
		FixtureSnapshot s = bank(99, items(BAR, 100, GEM, 40));
		XpEngine.Result on = engine.calculate(s, opts("Crafting", true));
		check("limit on: 100 bars -> 100 bar rings (1,500); gem rings find 0 bars, not 100 (would be 3,100)",
			Objects.equals(on.total(), 1500d) && entry(on, "Crafting|GEM").runs() == 0 && left(on, BAR) == 0 && left(on, GEM) == 40);
		XpEngine.Result off = engine.calculate(s, opts("Crafting", false));
		XpEngine.Entry gem = entry(off, "Crafting|GEM");
		check("limit off: hypothetical 1,500 + 1,600, and the shortage is shown as 0 of 40 bars left",
			Objects.equals(off.total(), 3100d) && gem.needs().get(0).wanted() == 40 && Objects.equals(gem.needs().get(0).available(), 0L));
		XpEngine.Options ignore = opts("Crafting", true);
		ignore.ignored.add("Crafting|BAR");
		XpEngine.Result freed = engine.calculate(s, ignore);
		check("ignoring the bar method frees its stock: 40 gem rings (1,600), 60 bars left",
			Objects.equals(freed.total(), 1600d) && left(freed, BAR) == 60 && left(freed, GEM) == 0 && entry(freed, "Crafting|BAR").runs() == 0);
		check("an unselected secondary shortage is never negative", on.leftover().values().stream().allMatch(v -> v >= 0));
	}

	/** Generated outputs feed later methods once; outputs a capped method could not use remain in the stock. */
	static void generatedAndPiped(XpEngine engine) {
		FixtureSnapshot wool = bank(99, items(FLEECE, 10, YARN, 5, BLANK, 12));
		XpEngine.Result on = engine.calculate(wool, opts("Crafting", true));
		check("owned yarn 5 + spun 10: 12 blanks strung (25 + 48 = 73), 3 yarn left", Objects.equals(on.total(), 73d)
			&& entry(on, "Crafting|BLANK").runs() == 12 && left(on, YARN) == 3 && left(on, FLEECE) == 0);
		XpEngine.Options noCascade = opts("Crafting", true);
		noCascade.cascade = false;
		XpEngine.Result off = engine.calculate(wool, noCascade);
		check("cascade off: spun yarn is not credited; 5 owned yarn string 5 blanks (25 + 20 = 45)", Objects.equals(off.total(), 45d));
		XpEngine.Result pots = engine.calculate(bank(99, items(CLAY, 10, GLAZE, 4)), opts("Crafting", true));
		XpEngine.Entry glaze = entry(pots, "Crafting|POT");
		check("10 clay fired (60), 10 pots piped, glaze caps 4 (40): total 100", Objects.equals(pots.total(), 100d) && glaze.piped() == 10 && glaze.runs() == 4);
		check("the 6 unglazed pots stay in the stock (conservation; previously vanished)", left(pots, POT) == 6 && left(pots, GLAZE) == 0);
	}

	/** Dose secondaries: a partly used potion comes back as the potion of its remaining doses. */
	static void doses(XpEngine engine) {
		XpEngine.Options o = opts("Herblore", true);
		o.sources.put("potions", false); // only the bank is selected, so the evidence is complete and the limit applies
		XpEngine.Result r = engine.calculate(bank(99, items(HERB, 5, DOSE4, 2)), o);
		check("5 mixes take 5 of 8 doses (50 XP)", Objects.equals(r.total(), 50d) && entry(r, "Herblore|HERB").runs() == 5);
		check("the remaining 3 doses are one 3-dose potion, not lost", left(r, DOSE4) == 0 && left(r, DOSE3) == 1 && left(r, DOSE2) == 0 && left(r, DOSE1) == 0);
		XpEngine.Result short_ = engine.calculate(bank(99, items(HERB, 9, DOSE1, 1, DOSE3, 2)), o);
		check("7 doses cap 9 herbs at 7 mixes (70), no dose left", Objects.equals(short_.total(), 70d) && left(short_, DOSE1) + left(short_, DOSE3) == 0
			&& left(short_, HERB) == 2);
	}

	/** Banked XP as configured, XP trainable at the verified level now, and potential XP with no level gate. */
	static void trainableAndPotential(XpEngine engine) {
		FixtureSnapshot s = bank(10, items(BAR, 10, GEM, 10));
		XpEngine.Result r = engine.calculate(s, opts("Crafting", false));
		check("level 10: gem ring (20) locked; banked = trainable = 150", Objects.equals(r.total(), 150d) && Objects.equals(r.trainable(), 150d)
			&& entry(r, "Crafting|GEM").method() == null);
		check("potential with no level gate: 150 + 400 = 550 (bars hypothetical, limit off)", Objects.equals(r.potential(), 550d));
		XpEngine.Options boost = opts("Crafting", false);
		boost.boost = 10;
		boost.ignored.add("Crafting|BAR");
		XpEngine.Result b = engine.calculate(s, boost);
		check("a +10 preview boost shows 400 banked but 0 trainable now", Objects.equals(b.total(), 400d) && Objects.equals(b.trainable(), 0d));
		check("the boosted method is typed as not trainable now", Boolean.FALSE.equals(entry(b, "Crafting|GEM").trainableNow()) && entry(b, "Crafting|GEM").level() == 20);
		XpEngine.Options gatesOff = opts("Crafting", false);
		gatesOff.respect = false;
		XpEngine.Result g = engine.calculate(s, gatesOff);
		check("level gates off: banked = potential (550), trainable still 150", Objects.equals(g.total(), 550d) && Objects.equals(g.potential(), 550d)
			&& Objects.equals(g.trainable(), 150d));
		XpEngine.Result unknown = engine.calculate(bank(0, items(BAR, 10, GEM, 10)), opts("Crafting", false));
		check("unknown level: trainable is unavailable (null), potential known, flagged", unknown.trainable() == null
			&& Objects.equals(unknown.potential(), 550d) && unknown.levelUnknown() && entry(unknown, "Crafting|BAR").trainableNow() == null);
		check("tools and quest requirements are typed as not checked", !r.toolsAndQuestsChecked());
		XpEngine.Options chosen = opts("Crafting", false);
		chosen.choices.put("Crafting|BAR", "BAR_NECKLACE");
		check("a chosen method above the level falls back to the eligible one", Objects.equals(engine.calculate(s, chosen).total(), 150d)
			&& "BAR_RING".equals(entry(engine.calculate(s, chosen), "Crafting|BAR").method()));
	}

	/** Withdrawn stock is not counted twice; every source reports observed, saved or unavailable. */
	static void transferAndStatus(XpEngine engine) {
		SkillObservation fm = new SkillObservation(Evidence.verified(99, T0, "fixture"), Evidence.verified(13_034_431L, T0, "fixture"));
		FixtureSnapshot saved = FixtureSnapshot.builder(AccountScope.of("A", 1)).generation(1).revision(1)
			.container(new ContainerObservation(Container.BANK, ContainerState.HISTORICAL, T0, "bank", items(LOG, 100)))
			.container(new ContainerObservation(Container.INVENTORY, ContainerState.CURRENT, T0.plusSeconds(30), "inv", items(LOG, 28)))
			.skill("firemaking", fm).build();
		XpEngine.Options o = opts("Firemaking", false);
		o.sources.put("inventory", true);
		check("saved bank 100 + 28 withdrawn since: 100 logs (4,000), not 128", Objects.equals(engine.calculate(saved, o).total(), 4000d));
		check("saved bank reads 'saved', current inventory 'observed', looting bag 'unavailable'", "saved".equals(XpEngine.sourceStatus(saved, "bank"))
			&& "observed".equals(XpEngine.sourceStatus(saved, "inventory")) && "unavailable".equals(XpEngine.sourceStatus(saved, "bag")));
		FixtureSnapshot oldInv = FixtureSnapshot.builder(AccountScope.of("A", 1)).generation(1).revision(1)
			.container(new ContainerObservation(Container.INVENTORY, ContainerState.HISTORICAL, T0, "inv", items(LOG, 5))).build();
		check("a historical inventory is 'saved', never 'observed' (was observed)", "saved".equals(XpEngine.sourceStatus(oldInv, "inventory")));
		ContainerObservation retained = new ContainerObservation(Container.BANK, ContainerState.INCOMPLETE, T0.plusSeconds(60), "bank", items())
			.withRetained(new ContainerObservation(Container.BANK, ContainerState.HISTORICAL, T0, "bank", items(LOG, 7)));
		FixtureSnapshot partial = FixtureSnapshot.builder(AccountScope.of("A", 1)).generation(1).revision(1).container(retained).skill("firemaking", fm).build();
		XpEngine.Result pr = engine.calculate(partial, opts("Firemaking", false));
		check("incomplete bank keeps its earlier complete capture as 'saved' (280) and warns", Objects.equals(pr.total(), 280d)
			&& "saved".equals(XpEngine.sourceStatus(partial, "bank")) && XpEngine.warning(pr, opts("Firemaking", false)) != null);
		FixtureSnapshot logs = bank(99, items(LOG, 10, SEED, 10));
		check("Firemaking ignores the unobserved seed vault and potion storage (complete)", engine.calculate(logs, opts("Firemaking", true)).complete());
		check("Farming with an unobserved seed vault stays partial", !engine.calculate(logs, opts("Farming", true)).complete());
		check("Herblore with unobserved potion storage stays partial", !engine.calculate(logs, opts("Herblore", true)).complete());
	}

	/** The engine keeps nothing between calls: one account's stock never reaches another's result. */
	static void isolation(XpEngine engine) {
		XpEngine.Options o = opts("Firemaking", false);
		FixtureSnapshot a = account("A", 1, 1, 99, items(LOG, 50)), b = account("B", 1, 1, 40, items(LOG, 2));
		Double ra = engine.calculate(a, o).total(), rb = engine.calculate(b, o).total(), ra2 = engine.calculate(a, o).total();
		check("A 2,000, then B 80, then A 2,000 again with the same options", Objects.equals(ra, 2000d) && Objects.equals(rb, 80d) && Objects.equals(ra2, 2000d));
		XpEngine.Result out = engine.calculate(TestFixtures.signedOut(1, 2), o);
		check("signed out: no total, no trainable, no potential", out.total() == null && out.trainable() == null && out.potential() == null && !out.known());
	}

	/**
	 * Seeded sweep (2,000 random stocks, levels and options over the fixture catalogue): stock never negative; an item no
	 * method generates never grows; every method's XP equals runs times its XP; trainable never exceeds potential with the
	 * limit on; and, with the limit on and complete evidence, no method uses more secondary than was left for it.
	 */
	static void conservationSweep(XpEngine engine) {
		Random rnd = new Random(11);
		int[] ids = {BAR, GEM, FLEECE, YARN, BLANK, CLAY, POT, GLAZE, HERB, DOSE1, DOSE2, DOSE3, DOSE4, LOG, SEED};
		String[] skills = {"Crafting", "Herblore", "Firemaking", "Farming"};
		java.util.Set<Integer> generated = java.util.Set.of(YARN, POT, DOSE1, DOSE2, DOSE3);
		int bad = 0;
		String first = null;
		for (int n = 0; n < 2000; n++) {
			Map<Integer, Long> stock = new HashMap<>();
			for (int id : ids) if (rnd.nextInt(3) > 0) stock.put(id, 1L + rnd.nextInt(60));
			XpEngine.Options o = opts(skills[rnd.nextInt(skills.length)], rnd.nextBoolean());
			o.cascade = rnd.nextBoolean();
			o.respect = rnd.nextBoolean();
			o.boost = rnd.nextInt(11) - 5;
			o.sources.put("vault", false);
			o.sources.put("potions", false);
			if (rnd.nextInt(4) == 0) o.ignored.add("Crafting|BAR");
			XpEngine.Result r = engine.calculate(bank(1 + rnd.nextInt(30), stock), o);
			String why = null;
			for (Map.Entry<Integer, Long> e : r.leftover().entrySet()) {
				if (e.getValue() < 0) why = "negative " + e.getKey();
				else if (!generated.contains(e.getKey()) && e.getValue() > stock.getOrDefault(e.getKey(), 0L)) why = "grew " + e.getKey();
			}
			double sum = 0;
			for (XpEngine.Entry e : r.entries()) {
				sum += e.xp();
				if (o.limit && r.complete()) for (XpEngine.Need need : e.needs())
					// Every fixture secondary needs one unit (or one dose) per action.
					if (need.available() != null && e.runs() > need.available()) why = "secondary over-used " + e.key();
				if (e.method() != null && !e.ignored() && Math.abs(e.xp() - e.runs() * xpOf(e.method())) > 1e-6) why = "xp != runs x xp " + e.key();
			}
			if (Math.abs(sum - r.total()) > 1e-6) why = "sum";
			if (r.trainable() != null && r.potential() != null && o.limit && r.trainable() > r.potential() + 1e-6) why = "trainable > potential";
			if (why != null) {
				bad++;
				if (first == null) first = "scenario " + n + ": " + why;
			}
		}
		check("2,000-scenario conservation sweep" + (first == null ? "" : " (" + first + ")"), bad == 0);
	}

	private static final Map<String, Double> XP = Map.of("BAR_RING", 15d, "BAR_NECKLACE", 30d, "GEM_RING", 40d, "SPIN", 2.5, "STRING", 4d,
		"FIRE_CLAY", 6d, "GLAZE_POT", 10d, "MIX", 10d, "BURN", 40d, "PLANT", 10d);

	private static double xpOf(String key) { return XP.get(key); }

	// ------------------------------------------------------------------ page

	@SuppressWarnings("unchecked")
	static void page(XpData data) {
		UiContext ui = new UiContext(new DefaultFontSource(), new AssetProvider() {
			public BufferedImage art(ArtKey key) { return null; }
			public BufferedImage nativeSprite(NativeSprite sprite, Runnable onLoaded) { return null; }
			public BufferedImage item(int itemId, int quantity, Runnable onLoaded) { return null; }
			public String provenance() { return "PAR-11 fixture"; }
		});
		FixtureDispatcher fixtures = new FixtureDispatcher(TestFixtures.registry(), TestFixtures.clock());
		List<RouteRegistration> pages = new ArrayList<>();
		pages.add(XpStashPanels.registration(data));
		pages.add(new RouteRegistration(RouteId.HOME, Lane.ADVENTURE.name(), c -> new JLabel("Home")));
		R02Composition comp = new R02Composition(ui, fixtures, R02Assets.none(), pages);
		int gen = fixtures.bind();
		comp.start(account("A", gen, 1, 10, items(BAR, 10, GEM, 10, LOG, 10)));
		comp.navigator().navigate("xpstash");
		size(comp, 263);
		((RDropdown<String>) named(comp.shell(), "xp-skill")).select("Crafting");
		check("route title and rail unchanged", "Spoons' Stored Supplies".equals(RouteId.XPSTASH.label())
			&& "Spoons' Stored Supplies".equals(RouteId.XPSTASH.railName()));
		size(comp, 263);
		check("projection shows banked 150, trainable now 150, potential 550", "Banked XP: 150".equals(value(comp, "xp-line-banked-xp"))
			&& "Trainable now: 150".equals(value(comp, "xp-trainable")) && "Potential XP: 550".equals(value(comp, "xp-potential")));

		// Invalidation: a bank change on the same account is never answered from the earlier reading.
		fixtures.publish(account("A", gen, 2, 10, items(BAR, 4, GEM, 10, LOG, 10)));
		size(comp, 263);
		check("bank change 10 -> 4 bars: page shows 60, not 150", "Banked XP: 60".equals(value(comp, "xp-line-banked-xp")) && Objects.equals(find(comp.shell()).result().total(), 60d));
		check("same-scope revision keeps the page's options (Crafting)", "Crafting".equals(find(comp.shell()).options().skill));

		// Account isolation: a new scope discards the page and its options; B's stock only.
		find(comp.shell()).options().ignored.add("Crafting|BAR");
		fixtures.publish(account("B", gen, 1, 99, items(LOG, 3)));
		comp.navigator().navigate("xpstash");
		size(comp, 263);
		XpStashPanel b = find(comp.shell());
		check("account B: a fresh page (default skill, nothing ignored) over B's 3 logs only", b != null && b.options().ignored.isEmpty()
			&& !"Crafting".equals(b.options().skill) && b.result().entries().stream().noneMatch(e -> e.stock() == 10));
		b.options().skill = "Firemaking";
		check("account B Firemaking: 120 XP from B's logs, not A's 10", Objects.equals(b.result().total(), 120d));
		fixtures.publish(TestFixtures.signedOut(gen, 2));
		comp.navigator().navigate("xpstash");
		size(comp, 263);
		XpStashPanel out = find(comp.shell());
		check("signed out: banked, trainable and potential XP all unavailable", out != null && "Banked XP: Unavailable".equals(value(comp, "xp-line-banked-xp"))
			&& "Trainable now: Unavailable".equals(value(comp, "xp-trainable")) && "Potential XP: Unavailable".equals(value(comp, "xp-potential")));

		// Rendering audit (synthetic, not native acceptance): every tab, width, text scale, regular and bold.
		fixtures.publish(account("C", gen, 1, 10, items(BAR, 10, GEM, 10, FLEECE, 10, BLANK, 12, CLAY, 10, GLAZE, 4, LOG, 10)));
		comp.navigator().navigate("xpstash");
		size(comp, 225);
		((RDropdown<String>) named(comp.shell(), "xp-skill")).select("Crafting");
		XpStashPanel c = find(comp.shell());
		c.options().secondaries = true;
		c.options().boost = 10;
		fixtures.publish(account("C", gen, 2, 10, items(BAR, 10, GEM, 10, FLEECE, 10, BLANK, 12, CLAY, 10, GLAZE, 4, LOG, 10)));
		int audited = 0, clean = 0;
		List<String> issues = new ArrayList<>();
		String[] tabs = {"Calc", "Items", "Options"};
		for (int t = 0; t < 3; t++) {
			((SegmentedSelector) named(comp.shell(), "xp-tabs")).setSelected(t);
			for (boolean bold : new boolean[] {false, true}) for (TextScale scale : TextScale.values()) for (int w : WIDTHS) {
				ui.setTypography(scale, bold);
				size(comp, w);
				List<String> found = new ArrayList<>();
				audit(find(comp.shell()), found);
				audited++;
				if (found.isEmpty()) clean++;
				else issues.add(tabs[t] + " @" + w + " " + scale + (bold ? " bold" : "") + ": " + found);
			}
		}
		ui.setTypography(TextScale.DEFAULT, false);
		check("layout audit " + clean + "/" + audited + " (3 tabs x 225/263/280 px x " + TextScale.values().length + " scales x regular/bold)"
			+ (issues.isEmpty() ? "" : " " + issues.subList(0, Math.min(3, issues.size()))), issues.isEmpty() && audited == 3 * 3 * 2 * TextScale.values().length);
		((SegmentedSelector) named(comp.shell(), "xp-tabs")).setSelected(1);
		size(comp, 263);
		check("the selected trainable method carries no 'not trainable' note", named(comp.shell(), "xp-entry-Crafting|BAR") != null
			&& named(comp.shell(), "xp-not-trainable-Crafting|BAR") == null);
		// Level 10, +10 boost, limit off: gem rings (20) become selectable but are not trainable now. Trainable now (no
		// boost): bar rings 150 + spin 25 + string 12 x 4 = 48 + fire clay 60 + glaze 10 x 10 = 100 (hypothetical) = 383;
		// banked with the boost adds 10 gem rings (400) = 783.
		check("the +10 boost: gem method typed not trainable now; trainable now 383, banked with boost 783",
			Boolean.FALSE.equals(entry(c.result(), "Crafting|GEM").trainableNow()) && Objects.equals(c.result().trainable(), 383d)
			&& Objects.equals(c.result().total(), 783d));
		((javax.swing.AbstractButton) named(comp.shell(), "xp-tile-Crafting|GEM")).doClick();
		size(comp, 263);
		JComponent note = named(comp.shell(), "xp-not-trainable-Crafting|GEM");
		check("selecting the gem tile shows 'Needs level 20 to train now'", note != null
			&& note.getAccessibleContext().getAccessibleName() != null && note.getAccessibleContext().getAccessibleName().contains("Needs level 20 to train now"));
		((SegmentedSelector) named(comp.shell(), "xp-tabs")).setSelected(2);
		size(comp, 263);
		check("options tab shows source status and the prerequisite note", named(comp.shell(), "xp-prerequisite-note") != null
			&& named(comp.shell(), "xp-check-source:potions") != null);
	}

	private static String value(R02Composition comp, String name) {
		JComponent c = named(comp.shell(), name);
		return c == null ? null : c.getAccessibleContext().getAccessibleName();
	}

	private static void size(R02Composition comp, int width) {
		comp.shell().setSize(width + 43, 2600);
		layoutAll(comp.shell());
		layoutAll(comp.shell());
	}

	private static void layoutAll(java.awt.Container parent) {
		parent.doLayout();
		for (Component child : parent.getComponents()) if (child instanceof java.awt.Container) layoutAll((java.awt.Container) child);
	}

	private static XpStashPanel find(Component c) {
		if (c instanceof XpStashPanel) return (XpStashPanel) c;
		if (c instanceof java.awt.Container) for (Component k : ((java.awt.Container) c).getComponents()) {
			XpStashPanel p = find(k);
			if (p != null) return p;
		}
		return null;
	}

	private static JComponent named(Component c, String name) {
		if (c == null || !c.isVisible()) return null;
		if (name.equals(c.getName()) && c instanceof JComponent) return (JComponent) c;
		if (c instanceof java.awt.Container) for (Component k : ((java.awt.Container) c).getComponents()) {
			JComponent j = named(k, name);
			if (j != null) return j;
		}
		return null;
	}

	private static void audit(java.awt.Container c, List<String> issues) {
		if (c == null) {
			issues.add("page missing");
			return;
		}
		for (Component child : c.getComponents()) {
			if (!child.isVisible()) continue;
			if (child.getX() < 0 || child.getX() + child.getWidth() > c.getWidth() + 1) issues.add(child.getName() + " overflows " + c.getName());
			if (child instanceof HeightForWidth && child.getWidth() > 0) {
				HeightForWidth h = (HeightForWidth) child;
				if (child.getHeight() + 1 < h.heightForWidth(child.getWidth())) issues.add(child.getName() + " clipped vertically");
				if (h.minimumContentWidth() > child.getWidth() + 1) issues.add(child.getName() + " narrower than its content");
			}
			if (child instanceof java.awt.Container) audit((java.awt.Container) child, issues);
		}
	}

	private static void check(String name, boolean ok) {
		checks++;
		if (!ok) failures++;
		System.out.println((ok ? "  PASS " : "  FAIL ") + name);
	}
}
