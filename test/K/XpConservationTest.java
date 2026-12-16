package com.feralenterprises.raccoon.playtest.r02.panel.xpstash;

import com.feralenterprises.raccoon.playtest.r02.fixture.*;
import java.time.Instant;
import java.util.*;

/** Numerical fixtures recovered from PR 98. */
public final class XpConservationTest {
    private static int checks, failures;
	private static final Instant T0 = Instant.EPOCH;
	static final int BAR = 900001, GEM = 900002, FLEECE = 900003, YARN = 900004, BLANK = 900005, CLAY = 900007, POT = 900008,
		GLAZE = 900009, DOSE1 = 900011, DOSE2 = 900012, DOSE3 = 900013, DOSE4 = 900014, HERB = 900010, LOG = 900020, SEED = 900021;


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

    public static void main(String[] args) {
        XpEngine engine = new XpEngine(XpData.fromJson(RECIPES, NAMES, MODIFIERS));
        sharedLedger(engine);
        generatedAndPiped(engine);
        doses(engine);
        conservationSweep(engine);
        if (failures != 0) throw new AssertionError(failures + " failed");
    }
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
			FixtureSnapshot snapshot = bank(1 + rnd.nextInt(30), stock);
			XpEngine.Result r = engine.calculate(snapshot, o);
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
			XpEngine.Options upper = opts(o.skill, false);
			upper.respect = false;
			upper.cascade = o.cascade;
			upper.sources.putAll(o.sources);
			upper.ignored.addAll(o.ignored);
			double theoretical = engine.calculate(snapshot, upper).total();
			if (r.trainable() > theoretical || Math.abs(r.trainable() + r.potential() - theoretical) > 1e-6)
				why = "verified and additional XP disagree with the unrestricted projection";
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
	private static void check(String name, boolean ok) {
		checks++;
		if (!ok) failures++;
		System.out.println((ok ? "  PASS " : "  FAIL ") + name);
	}
}
