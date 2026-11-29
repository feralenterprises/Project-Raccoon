package gg.feral.burrow.core.activity;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Detects skilling production from two independent observations:
 * accepted skill XP plus a matching carried-inventory material conversion.
 *
 * <p>A naked XP drop, an item transfer, and an unverified item name each prove
 * nothing about the recipe. No item ids or rates are invented.
 */
public final class ProductionAdapter implements ActivityAdapter {
    private enum Recipe { FLETCHING, ENCHANT_BOLTS, CUT_GEMS }
    private final Recipe recipe;
    private final String id, title, skill, counter;
    private final int icon;

    private ProductionAdapter(Recipe recipe,String id,String title,String skill,String counter,int icon) {
        this.recipe=recipe;
        this.id=id;
        this.title=title;
        this.skill=skill;
        this.counter=counter;
        this.icon=icon;
    }

    public static ProductionAdapter fletching() {
        return new ProductionAdapter(Recipe.FLETCHING,"fletching","Fletching",
            "Fletching","Items made",946 /* KNIFE */);
    }

    public static ProductionAdapter boltEnchanting() {
        return new ProductionAdapter(Recipe.ENCHANT_BOLTS,"enchant-bolts",
            "Enchanting bolts","Magic","Bolts enchanted",9240 /* SAPPHIRE_BOLTS_ENCHANTED */);
    }

    public static ProductionAdapter gemCutting() {
        return new ProductionAdapter(Recipe.CUT_GEMS, "crafting", "Crafting",
            "Crafting", "Gems cut", 1755 /* CHISEL */);
    }

    @Override public String id() {return id;}
    @Override public String displayName() {return title;}
    @Override public int iconItemId() {return icon;}
    @Override public Set<String> attributableSkills() {return Set.of(skill);}
    @Override public boolean gathers() {return false;}
    @Override public String unitLabel() {return counter;}
    @Override public String itemLabel(int key) {
        if (key == -1) return counter;
        return key == -2 && recipe == Recipe.CUT_GEMS ? "Gems crushed" : null;
    }
    @Override public Tracker newTracker() {return new ProductionTracker();}

    private static final int PAIR_TICKS = 2;
    private static final Pattern BOW = Pattern.compile("(?:oak |willow |maple |yew |magic |redwood |teak |mahogany |arctic pine |achey )?(?:shortbow|longbow)");
    private static final Map<String, String> STOCK_LOGS = Map.of(
        "wooden stock", "logs", "oak stock", "oak logs", "willow stock", "willow logs",
        "teak stock", "teak logs", "maple stock", "maple logs", "mahogany stock", "mahogany logs",
        "yew stock", "yew logs", "magic stock", "magic logs");
    private static final Map<String, Integer> SHAFT_YIELD = Map.of(
        "logs", 15, "oak logs", 30, "willow logs", 45, "maple logs", 60,
        "yew logs", 75, "magic logs", 90, "redwood logs", 105);
    private static final class GemBolt {
	private final String metal;
	private final int spellXp;
	public GemBolt(String metal, int spellXp) {
		this.metal = metal;
		this.spellXp = spellXp;
	}
	public String metal() { return metal; }
	public int spellXp() { return spellXp; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof GemBolt)) return false;
		GemBolt o = (GemBolt) other;
		return java.util.Objects.equals(metal, o.metal) && spellXp == o.spellXp;
	}
	@Override public int hashCode() { return java.util.Objects.hash(metal, spellXp); }
	@Override public String toString() { return "GemBolt[" + "metal=" + metal + ", " + "spellXp=" + spellXp + "]"; }
}
    private static final Map<String, GemBolt> GEMS = Map.of(
        "opal", new GemBolt("bronze", 9), "jade", new GemBolt("blurite", 19),
        "pearl", new GemBolt("iron", 29), "topaz", new GemBolt("steel", 33),
        "sapphire", new GemBolt("mithril", 17), "emerald", new GemBolt("mithril", 37),
        "ruby", new GemBolt("adamant", 59), "diamond", new GemBolt("adamant", 67),
        "dragonstone", new GemBolt("runite", 78), "onyx", new GemBolt("runite", 97));
    private static final String ENCHANTED = " (e)";
    private static final int CRUSHED_GEM = 1633;

    // RuneLite gameval item IDs. OSRS Wiki Crafting / Gems only, with current Zenyte XP from Uncut zenyte.
    private static final class GemCut {
	private final int uncutId;
	private final int cutId;
	private final int xpTenths;
	private final int crushedXpTenths;
	public GemCut(int uncutId, int cutId, int xpTenths, int crushedXpTenths) {
		this.uncutId = uncutId;
		this.cutId = cutId;
		this.xpTenths = xpTenths;
		this.crushedXpTenths = crushedXpTenths;
	}
	public int uncutId() { return uncutId; }
	public int cutId() { return cutId; }
	public int xpTenths() { return xpTenths; }
	public int crushedXpTenths() { return crushedXpTenths; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof GemCut)) return false;
		GemCut o = (GemCut) other;
		return uncutId == o.uncutId && cutId == o.cutId && xpTenths == o.xpTenths && crushedXpTenths == o.crushedXpTenths;
	}
	@Override public int hashCode() { return java.util.Objects.hash(uncutId, cutId, xpTenths, crushedXpTenths); }
	@Override public String toString() { return "GemCut[" + "uncutId=" + uncutId + ", " + "cutId=" + cutId + ", " + "xpTenths=" + xpTenths + ", " + "crushedXpTenths=" + crushedXpTenths + "]"; }
}
    private static final List<GemCut> GEM_CUTS = List.of(
        new GemCut(1625, 1609, 150, 38), new GemCut(1627, 1611, 200, 50),
        new GemCut(1629, 1613, 250, 63), new GemCut(1623, 1607, 500, 0),
        new GemCut(1621, 1605, 675, 0), new GemCut(1619, 1603, 850, 0),
        new GemCut(1617, 1601, 1075, 0), new GemCut(1631, 1615, 1375, 0),
        new GemCut(6571, 6573, 1675, 0), new GemCut(19496, 19493, 500, 0));

    private static final class Conversion {
	private final long tick;
	private final long quantity;
	private final int spellXp;
	private final long gemXpTenths;
	private final long crushed;
	public Conversion(long tick, long quantity, int spellXp, long gemXpTenths, long crushed) {
		this.tick = tick;
		this.quantity = quantity;
		this.spellXp = spellXp;
		this.gemXpTenths = gemXpTenths;
		this.crushed = crushed;
	}
	public long tick() { return tick; }
	public long quantity() { return quantity; }
	public int spellXp() { return spellXp; }
	public long gemXpTenths() { return gemXpTenths; }
	public long crushed() { return crushed; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Conversion)) return false;
		Conversion o = (Conversion) other;
		return tick == o.tick && quantity == o.quantity && spellXp == o.spellXp && gemXpTenths == o.gemXpTenths && crushed == o.crushed;
	}
	@Override public int hashCode() { return java.util.Objects.hash(tick, quantity, spellXp, gemXpTenths, crushed); }
	@Override public String toString() { return "Conversion[" + "tick=" + tick + ", " + "quantity=" + quantity + ", " + "spellXp=" + spellXp + ", " + "gemXpTenths=" + gemXpTenths + ", " + "crushed=" + crushed + "]"; }

        private Conversion(long tick, long quantity, int spellXp) { this(tick, quantity, spellXp, 0, 0); }

        boolean matches(Observation.XpGain gain) {
            // RuneLite reports whole XP. Fractional recipes can produce either adjacent integer delta.
            if (gemXpTenths != 0) return gain.delta() >= gemXpTenths / 10 && gain.delta() <= (gemXpTenths + 9) / 10;
            return spellXp == 0 || (gain.delta() % spellXp == 0 && gain.delta() <= spellXp * ((quantity + 9) / 10));
        }

        List<Resolution> counts(long resolvedTick) {
            if (crushed == 0) return List.of(new Resolution(ResolutionType.COUNT, -1, quantity, resolvedTick));
            var failed = new Resolution(ResolutionType.COUNT, -2, crushed, resolvedTick);
            return quantity == 0 ? List.of(failed)
                : List.of(new Resolution(ResolutionType.COUNT, -1, quantity, resolvedTick), failed);
        }
    }

    private final class ProductionTracker implements Tracker {
        private Map<Integer, Integer> previous;
        private Map<Integer, String> previousNames = Map.of();
        private final ArrayDeque<Conversion> conversions = new ArrayDeque<>();
        private final ArrayDeque<Observation.XpGain> gains = new ArrayDeque<>();

        @Override public Result observe(Observation event, boolean transfer) {
            long tick = event.tick();
            while (!conversions.isEmpty() && tick - conversions.peekFirst().tick() > PAIR_TICKS)
                conversions.removeFirst();
            while (!gains.isEmpty() && tick - gains.peekFirst().tick() > PAIR_TICKS)
                gains.removeFirst();

            if (transfer && event instanceof Observation.Bank && ((Observation.Bank) event).open()) rebaseline();
            if (event instanceof Observation.Inventory) {
                if (!transfer && previous != null) {
                    Conversion conversion = converted(tick, previous, previousNames, ((Observation.Inventory) event).counts(), ((Observation.Inventory) event).names());
                    if (conversion != null) conversions.addLast(conversion);
                }
                previous = ((Observation.Inventory) event).counts();
                previousNames = ((Observation.Inventory) event).names();
            }
            if (!transfer && event instanceof Observation.XpGain && skill.equals(((Observation.XpGain) event).skill()))
                gains.addLast(((Observation.XpGain) event));

            if (gains.isEmpty()) return Result.NONE;
            for (var pending = conversions.iterator(); pending.hasNext();) {
                Conversion conversion = pending.next();
                for (var xp = gains.iterator(); xp.hasNext();) {
                    Observation.XpGain gain = xp.next();
                    if (!conversion.matches(gain)) continue;
                    pending.remove();
                    xp.remove();
                    return new Result(Set.of(SignalKind.ITEM, SignalKind.XP), conversion.counts(tick), gain);
                }
            }
            return Result.NONE;
        }

        @Override public List<Resolution> flush() {
            conversions.clear();
            gains.clear();
            return List.of();
        }

        @Override public void rebaseline() {
            previous = null;
            previousNames = Map.of();
            flush();
        }
    }

    private Conversion converted(long tick, Map<Integer, Integer> before, Map<Integer, String> beforeNames,
                           Map<Integer, Integer> after, Map<Integer, String> afterNames) {
        if (recipe == Recipe.CUT_GEMS) return cutGems(tick, before, after);
        // One input stack can only supply as much evidence as actually disappeared.
        Map<String, Long> consumed = new HashMap<>();
        for (var item : before.entrySet()) {
            int change = item.getValue() - after.getOrDefault(item.getKey(), 0);
            String name = normalize(beforeNames.get(item.getKey()));
            if (change > 0 && !name.isEmpty()) consumed.merge(name, (long) change, Long::sum);
        }
        if (consumed.isEmpty()) return null;

        long produced = 0;
        int spellXp = 0;
        for (var item : after.entrySet()) {
            int change = item.getValue() - before.getOrDefault(item.getKey(), 0);
            if (change <= 0) continue;
            String output = normalize(afterNames.get(item.getKey()));
            if (recipe == Recipe.ENCHANT_BOLTS && output.endsWith(" bolts" + ENCHANTED)) {
                String input = output.substring(0, output.length() - ENCHANTED.length());
                int firstSpace = input.indexOf(' ');
                GemBolt gem = GEMS.get(input.substring(0, firstSpace));
                if (gem == null || !(input.endsWith(" dragon bolts") || input.equals(input.substring(0, firstSpace) + " bolts")))
                    continue;
                long matched = Math.min(change, consumed.getOrDefault(input, 0L));
                if (matched == 0) continue;
                if (spellXp != 0 && spellXp != gem.spellXp()) return null;
                spellXp = gem.spellXp();
                consumed.computeIfPresent(input, (name, quantity) -> quantity - matched);
                produced += matched;
            } else if (recipe == Recipe.FLETCHING) {
                produced += fletched(output, change, consumed);
            }
        }
        return produced == 0 ? null : new Conversion(tick, produced, spellXp);
    }

    private static Conversion cutGems(long tick, Map<Integer, Integer> before, Map<Integer, Integer> after) {
        long successes = 0;
        long xpTenths = 0;
        long crushed = increase(before, after, CRUSHED_GEM);
        long possibleCrushed = 0;
        int crushedXp = 0;
        for (GemCut gem : GEM_CUTS) {
            long used = increase(after, before, gem.uncutId());
            long cut = increase(before, after, gem.cutId());
            if (cut > used) return null;
            successes += cut;
            xpTenths += cut * gem.xpTenths();
            long remainder = used - cut;
            if (crushed > 0 && remainder > 0 && gem.crushedXpTenths() != 0) {
                if (crushedXp != 0) return null; // The crushed item ID cannot distinguish two source gems.
                crushedXp = gem.crushedXpTenths();
                possibleCrushed = remainder;
            }
        }
        if (crushed > possibleCrushed || successes + crushed == 0) return null;
        return new Conversion(tick, successes, 0, xpTenths + crushed * crushedXp, crushed);
    }

    private static long increase(Map<Integer, Integer> before, Map<Integer, Integer> after, int item) {
        return Math.max(0L, (long) after.getOrDefault(item, 0) - before.getOrDefault(item, 0));
    }

    private static long fletched(String output, int amount, Map<String, Long> inputs) {
        if (output.endsWith(" (u)")) {
            String bow = output.substring(0, output.length() - 4);
            if (BOW.matcher(bow).matches()) {
                int space = bow.indexOf(' ');
                return cap(amount, inputs, space < 0 ? "logs" : bow.substring(0, space) + " logs");
            }
            if (bow.endsWith(" crossbow")) {
                String metal = bow.substring(0, bow.length() - " crossbow".length());
                String stock = gg.feral.burrow.Java11Compat.on(metal, __sel1 -> { switch (__sel1) {
case "bronze": return "wooden";
case "blurite": return "oak";
case "iron": return "willow";
case "steel": return "teak";
case "mithril": return "maple";
case "adamant": return "mahogany";
case "rune": return "yew";
case "dragon": return "magic";
default: return "";
} });
                if (!stock.isEmpty()) return cap(amount, inputs, stock + " stock", metal + " limbs");
            }
        }
        if (BOW.matcher(output).matches())
            return cap(amount, inputs, output + " (u)", "bow string");
        if (output.endsWith(" crossbow"))
            return cap(amount, inputs, output + " (u)", "crossbow string");
        if (STOCK_LOGS.containsKey(output)) return cap(amount, inputs, STOCK_LOGS.get(output));
        if (output.equals("arrow shaft")) {
            long available = 0;
            for (var log : SHAFT_YIELD.entrySet())
                available += inputs.getOrDefault(log.getKey(), 0L) * log.getValue();
            return Math.min(amount, available);
        }
        if (output.equals("headless arrow"))
            return cap(amount, inputs, "arrow shaft", "feather");
        int split = output.lastIndexOf(' ');
        if (split < 0) return 0;
        String material = output.substring(0, split);
        return gg.feral.burrow.Java11Compat.on(output.substring(split + 1), __sel2 -> { switch (__sel2) {
case "arrow": return cap(amount, inputs, "headless arrow", material + " arrowtips");
case "dart": return cap(amount, inputs, material + " dart tip", "feather");
case "javelin": return cap(amount, inputs, "javelin shaft", material + " javelin heads");
case "bolts": return fletchedBolts(material, amount, inputs);
default: return 0L;
} });
    }

    private static long fletchedBolts(String material, int amount, Map<String, Long> inputs) {
        String gem = material.endsWith(" dragon") ? material.substring(0, material.length() - 7) : material;
        GemBolt recipe = GEMS.get(gem);
        if (recipe != null) {
            String base = material.equals(gem) ? recipe.metal() : "dragon";
            return cap(amount, inputs, base + " bolts", gem + " bolt tips");
        }
        return cap(amount, inputs, material + " bolts (unf)", "feather");
    }

    private static long cap(long amount, Map<String, Long> inputs, String... required) {
        long matched = amount;
        for (String input : required) matched = Math.min(matched, inputs.getOrDefault(input, 0L));
        for (String input : required) {
            long used = matched;
            inputs.computeIfPresent(input, (name, quantity) -> quantity - used);
        }
        return matched;
    }

    private static String normalize(String input) {
        return input == null ? "" : input.strip().toLowerCase(Locale.ROOT);
    }
}
