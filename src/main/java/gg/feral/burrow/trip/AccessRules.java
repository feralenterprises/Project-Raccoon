package gg.feral.burrow.trip;

import gg.feral.burrow.gearlab.TptOptimizerBridge;
import gg.feral.burrow.gearlab.data.GearItem;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * TPT-INV2-20261107: typed, sourced entry mechanics. Each rule names its source and the date it was consulted.
 * Only mechanics verified for an encounter are listed; nothing is inferred from item names alone.
 */
public final class AccessRules {
    private AccessRules() {}

    public static final int MITH_GRAPPLE = 9419;

    /** A rule that needs an item worn in one slot together with a compatible weapon, plus a skill level. */
    public interface Rule {
        String boss();
        String source();
        String consulted();
    }

    /**
     * Mith grapple crossing: grapple in the AMMO slot and a compatible crossbow in the WEAPON slot at the same time,
     * with a Ranged level. Mith grapple page: "used together with any crossbow (excluding the love crossbow, light,
     * and heavy ballistae)"; "Armadyl's Eyrie ... requiring only 70 Ranged". Kree'arra/Strategies: "Any crossbow with
     * a mith grapple to get to the lair, if not already using a crossbow."
     */
    public static final class GrappleCrossing implements Rule {
	private final String boss;
	private final String place;
	private final int rangedLevel;
	private final String source;
	private final String consulted;
	public GrappleCrossing(String boss, String place, int rangedLevel, String source, String consulted) {
		this.boss = boss;
		this.place = place;
		this.rangedLevel = rangedLevel;
		this.source = source;
		this.consulted = consulted;
	}
	public String boss() { return boss; }
	public String place() { return place; }
	public int rangedLevel() { return rangedLevel; }
	public String source() { return source; }
	public String consulted() { return consulted; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof GrappleCrossing)) return false;
		GrappleCrossing o = (GrappleCrossing) other;
		return java.util.Objects.equals(boss, o.boss) && java.util.Objects.equals(place, o.place) && rangedLevel == o.rangedLevel && java.util.Objects.equals(source, o.source) && java.util.Objects.equals(consulted, o.consulted);
	}
	@Override public int hashCode() { return java.util.Objects.hash(boss, place, rangedLevel, source, consulted); }
	@Override public String toString() { return "GrappleCrossing[" + "boss=" + boss + ", " + "place=" + place + ", " + "rangedLevel=" + rangedLevel + ", " + "source=" + source + ", " + "consulted=" + consulted + "]"; }
}

    private static final List<Rule> RULES = List.of(
        new GrappleCrossing("Kree'arra", "Armadyl's Eyrie", 70,
            "https://oldschool.runescape.wiki/w/Mith_grapple ; https://oldschool.runescape.wiki/w/Kree%27arra/Strategies",
            "2026-11-07"));

    public static List<Rule> forBoss(String boss) {
        return RULES.stream().filter(r -> r.boss().equals(boss)).collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList));
    }

    /** Crossbows the Mith grapple page excludes by name (love crossbow and every ballista). */
    private static final Set<Integer> EXCLUDED_LAUNCHERS = Set.of(28128 /* love crossbow */);

    /** Why an item cannot launch a mith grapple, or empty when it can. Unknown items are never assumed to work. */
    public static Optional<String> grappleLauncherProblem(int id) {
        GearItem g = TptOptimizerBridge.catalogEntryFor(id);
        if (g == null) return Optional.of("not in the equipment catalogue");
        if (!"crossbow".equals(g.getSubcategory())) return Optional.of("not a crossbow");
        String n = g.getName() == null ? "" : g.getName().toLowerCase(Locale.ROOT);
        if (n.contains("ballista")) return Optional.of("ballistae cannot fire a grapple");
        if (EXCLUDED_LAUNCHERS.contains(g.getId())) return Optional.of("the love crossbow cannot fire a grapple");
        return Optional.empty();
    }

    public static boolean grappleLauncher(int id) { return grappleLauncherProblem(id).isEmpty(); }

    /** Ranged level needed to wield the launcher (catalogue requirement), 1 when unknown. */
    public static int wieldRanged(int id) {
        GearItem g = TptOptimizerBridge.catalogEntryFor(id);
        return g == null ? 1 : Math.max(1, g.getRangedReq());
    }

    public static boolean twoHanded(int id) {
        GearItem g = TptOptimizerBridge.catalogEntryFor(id);
        return g != null && g.isTwoHanded();
    }

    /**
     * A crossbow that fires ordinary bolts (its catalogue ammunition includes bronze bolts). The Wiki says "any
     * crossbow" works; crossbows with special ammunition (hunters', dorgeshuun, Karil's) are allowed by that wording
     * but are less common in strategy guides, so they are only used when no standard crossbow is owned, with a check.
     */
    public static boolean standardBoltCrossbow(int id) {
        GearItem g = TptOptimizerBridge.catalogEntryFor(id);
        return g != null && g.getAmmunition().contains(877);
    }

    /** Opportunity cost for a travel launcher: lower is better (the weakest owned crossbow). */
    public static int launcherCost(int id) {
        GearItem g = TptOptimizerBridge.catalogEntryFor(id);
        return g == null ? Integer.MAX_VALUE : g.getRangedBonus() + g.getRangedStr();
    }
}
