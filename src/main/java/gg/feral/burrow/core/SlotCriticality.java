package gg.feral.burrow.core;

import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import java.util.*;

/**
 * CP-1 (BQA-R12-001, TRIP-X02): which planned gear slots are real combat BLOCKERS when not owned, and which are
 * optional UPGRADES whose absence leaves the slot empty but the trip still playable.
 *
 * <p>Blocking: the weapon; projectile ammunition for a weapon that fires it; and mechanic-protection items
 * without which the encounter itself is unsafe (anti-dragon shields, face protection in smoke dungeons,
 * earmuffs, nose pegs, insulated boots, mirror shields...). Everything else (helm, cape, neck, body, legs,
 * gloves, boots, ring, a non-mechanic offhand or a blessing in the ammo slot) is an upgrade: missing it lowers
 * damage or defence but does not make the trip impossible.
 *
 * <p>Set effects (Void, Barrows, Obsidian, Inquisitor, Justiciar, Moons) are judged separately by
 * {@link #setEffects}: an incomplete set loses its effect. It is a VERIFY check, or a blocker when the chosen
 * method is named after the set (e.g. "Dharok's").
 */
public final class SlotCriticality {
    private SlotCriticality() {}
    public static final int AMMO = 3, WEAPON = 4, SHIELD = 6, HEAD = 0;

    private static final List<String> MECHANIC_KEYWORDS = List.of(
        "mirror shield", "v's shield",
        "facemask", "face mask", "gas mask", "nose peg", "earmuffs", "spiny helmet",
        "insulated boots", "witchwood icon");
    /** Full Shayzien (5) protects against Lizardman shaman acid: mandatory there, an ordinary stat piece anywhere
     *  else (OUTFITTER-SWEEP-02 live: Callisto's Wiki feet column listed Shayzien boots (5) and blocked the plan). */
    private static final String SHAYZIEN = "shayzien";
    /** Step 2: dragonfire shields are protection only where dragonfire exists; elsewhere they are stat shields. */
    private static final List<String> DRAGONFIRE_KEYWORDS = List.of("anti-dragon", "dragonfire", "wyvern shield");
    private static final Set<String> DRAGONFIRE_BOSSES = Set.of("vorkath", "king black dragon");
    /** Step 2: never swapped out for stats, but the Wiki only recommends it, so losing it is a warning. */
    private static final String RECOMMENDED_PROTECTION = "tortugan shield";
    private static final List<String> PROJECTILE_KEYWORDS = List.of(
        "arrow", "bolts", "bolt rack", "javelin", "brutal", "ogre arrow");

    /** True when a missing item in this slot makes the whole trip invalid rather than weaker. */
    public static boolean blocking(String boss, int catalogIndex, Item planned) {
        if (planned == null || planned.id() <= 0) return false;
        String n = planned.name() == null ? "" : planned.name().toLowerCase(Locale.ROOT);
        if (catalogIndex == WEAPON) return true;
        if (catalogIndex == AMMO) return PROJECTILE_KEYWORDS.stream().anyMatch(n::contains);
        if (DRAGONFIRE_KEYWORDS.stream().anyMatch(n::contains))
            return boss == null || DRAGONFIRE_BOSSES.contains(boss.toLowerCase(Locale.ROOT));
        if (MECHANIC_KEYWORDS.stream().anyMatch(n::contains)) return true;
        if (n.contains(SHAYZIEN)) return boss != null && boss.toLowerCase(Locale.ROOT).contains("lizardman");
        // Smoke dungeon: some face protection is mandatory; the planned head item is that protection.
        if (catalogIndex == HEAD && boss != null && boss.toLowerCase(Locale.ROOT).contains("smoke devil")) return true;
        return false;
    }

    /**
     * W02: an encounter may demand protection even when a source template uses an optional
     * offhand. Do not mistake a Dragon defender or an unverified potion for witnessed protection.
     * Extra anti-fire/potion-only setups are deliberately not assessed here. Their existence does
     * not authorize this planner to show READY without proof of the full mechanic.
     */
    public static boolean demandsDragonfireWitness(String boss) {
        return boss != null && "vorkath".equalsIgnoreCase(boss.trim());
    }

    /** Recognized worn shielding, not merely a bank item, and never an explicit uncharged variant. */
    public static boolean witnessedDragonfireShield(Item item) {
        if (item == null || item.name() == null) return false;
        String n = item.name().toLowerCase(Locale.ROOT);
        if (n.contains("uncharged") || n.contains("broken") || n.contains("inactive")) return false;
        return n.contains("anti-dragon shield") || n.contains("dragonfire shield") || n.contains("dragonfire ward");
    }

    /** Step 2: mechanic protection or recommended protection; owned-stat upgrades must leave this item alone. */
    public static boolean protectedItem(String boss, int catalogIndex, Item item) {
        if (blocking(boss, catalogIndex, item)) return true;
        return item != null && item.name() != null && item.name().toLowerCase(Locale.ROOT).contains(RECOMMENDED_PROTECTION);
    }
    /** Step 2: a shown item only counts toward a planned set piece when it really belongs to that set. */
    /**
     * #294: RuneLite names a fully degraded Barrows piece "Guthan's helm 0". It cannot provide a set effect until
     * repaired, so it never counts toward a set even though its name still contains the set keyword.
     */
    public static boolean brokenSetPiece(Item shown) {
        if (shown == null || shown.name() == null) return false;
        String n = shown.name().toLowerCase(Locale.ROOT).trim();
        return n.endsWith(" 0") || n.contains("(broken)") || n.matches(".*\\bbroken\\b.*");
    }

    /** The planned item whose name matches {@code set}'s required weapon, if this list carries one. */
    static Item setWeapon(SetEffect set, List<Item> items) {
        if (items == null) return null;
        for (Item it : items) if (set.matchingWeapon(it)) return it;
        return null;
    }

    public static boolean sameSet(Item planned, Item shown) {
        if (planned == null || planned.name() == null) return true;
        String want = planned.name().toLowerCase(Locale.ROOT);
        String have = shown == null || shown.name() == null ? "" : shown.name().toLowerCase(Locale.ROOT);
        for (SetEffect se : SetEffect.values()) if (want.contains(se.keyword)) return have.contains(se.keyword);
        return true;
    }

    /**
     * Named sets with a set effect. Some require a matching weapon as well as their armour.
     */
    public enum SetEffect {
        VOID("void", 4), DHAROK("dharok", 3, "dharok's greataxe"), VERAC("verac", 3, "verac's flail"),
        GUTHAN("guthan", 3, "guthan's warspear"), TORAG("torag", 3, "torag's hammers"),
        KARIL("karil", 3, "karil's crossbow"), AHRIM("ahrim", 3, "ahrim's staff"),
        OBSIDIAN("obsidian", 3), INQUISITOR("inquisitor", 3), JUSTICIAR("justiciar", 3),
        BLOOD_MOON("blood moon", 3, "dual macuahuitl"), BLUE_MOON("blue moon", 3, "blue moon spear"),
        ECLIPSE_MOON("eclipse moon", 3, "eclipse atlatl");
        public final String keyword;
        public final int armourPieces;
        private final String weaponName;

        SetEffect(String keyword, int armourPieces) { this(keyword, armourPieces, null); }

        SetEffect(String keyword, int armourPieces, String weaponName) {
            this.keyword = keyword;
            this.armourPieces = armourPieces;
            this.weaponName = weaponName;
        }

        /** True when the set effect also needs its own weapon (Barrows, Moons). */
        public boolean needsWeapon() { return weaponName != null; }

        boolean matchingWeapon(Item item) {
            return weaponName != null && item != null && item.name() != null
                && item.name().toLowerCase(Locale.ROOT).replace('’', '\'').startsWith(weaponName);
        }
    }

    static boolean sameSetWeapon(Item planned, Item shown) {
        for (SetEffect set : SetEffect.values()) if (set.matchingWeapon(planned)) return set.matchingWeapon(shown);
        return true;
    }

    public static final class SetCheck {
	private final SetEffect set;
	private final int planned;
	private final int owned;
	private final boolean methodDepends;
	public SetCheck(SetEffect set, int planned, int owned, boolean methodDepends) {
		this.set = set;
		this.planned = planned;
		this.owned = owned;
		this.methodDepends = methodDepends;
	}
	public SetEffect set() { return set; }
	public int planned() { return planned; }
	public int owned() { return owned; }
	public boolean methodDepends() { return methodDepends; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof SetCheck)) return false;
		SetCheck o = (SetCheck) other;
		return java.util.Objects.equals(set, o.set) && planned == o.planned && owned == o.owned && methodDepends == o.methodDepends;
	}
	@Override public int hashCode() { return java.util.Objects.hash(set, planned, owned, methodDepends); }
	@Override public String toString() { return "SetCheck[" + "set=" + set + ", " + "planned=" + planned + ", " + "owned=" + owned + ", " + "methodDepends=" + methodDepends + "]"; }

        public boolean complete() { return owned >= planned; }
        /** CP-7: owning none of the set is not an "incomplete set"; the pieces are simply optional slots. */
        public boolean partial() { return owned > 0 && owned < planned; }
        public String text() {
            String label = set.keyword.substring(0, 1).toUpperCase(Locale.ROOT) + set.keyword.substring(1);
            return label + " set incomplete (" + owned + "/" + planned + " pieces in setup): set effect unavailable"
                + (methodDepends ? "; this method depends on it" : "; damage will be lower than the Wiki plan");
        }
    }

    /**
     * Sets the plan wears in full (so their effect is intended), and how many of those pieces the plan owns.
     * {@code ownedPerSlot[i]} is true when slot i resolved to owned gear of the SAME named set.
     */
    public static List<SetCheck> setEffects(String method, List<Item> plannedGear, boolean[] ownedPerSlot) {
        return setEffects(method, plannedGear, ownedPerSlot, List.of(), set -> false);
    }

    /**
     * #294: a set weapon may be carried as an inventory SWITCH instead of being worn (Rex safespot's Recommended
     * tier wears Guthan armour with a trident and carries the warspear). The set still needs that weapon, so it is
     * counted as planned, and as owned only when {@code inventoryWeaponOwned} confirms a physically owned, usable copy.
     */
    public static List<SetCheck> setEffects(String method, List<Item> plannedGear, boolean[] ownedPerSlot,
            List<Item> plannedInventory, java.util.function.Predicate<SetEffect> inventoryWeaponOwned) {
        List<SetCheck> out = new ArrayList<>();
        String m = method == null ? "" : method.toLowerCase(Locale.ROOT);
        for (SetEffect set : SetEffect.values()) {
            int planned = 0, owned = 0;
            for (int i = 0; i < plannedGear.size() && i < 11; i++) {
                if (i == WEAPON || i == AMMO) continue; // set effects here are armour sets
                Item it = plannedGear.get(i);
                if (it == null || it.name() == null) continue;
                if (!it.name().toLowerCase(Locale.ROOT).contains(set.keyword)) continue;
                planned++;
                if (ownedPerSlot != null && i < ownedPerSlot.length && ownedPerSlot[i]) owned++;
            }
            Item weapon = plannedGear.size() > WEAPON ? plannedGear.get(WEAPON) : null;
            boolean weaponPlanned = (set.weaponName != null) && set.matchingWeapon(weapon);
            // Only a method NAMED after the set (e.g. "...Guthan healing switch") makes a carried weapon part of it.
            boolean weaponInInventory = !weaponPlanned && set.weaponName != null && m.contains(set.keyword)
                && plannedInventory != null && plannedInventory.stream().anyMatch(set::matchingWeapon);
            // A tier may use the same named METHOD as another tier but intentionally have
            // no pieces of that set (e.g. Rex safespot's Entry/Optimal tiers vs its
            // Recommended Guthan-healing hybrid). A method name alone is not evidence
            // that the selected tier plans that set. Never block 0/4 in an all-non-set kit.
            if (planned == 0 && !weaponPlanned && !weaponInInventory) continue;
            boolean methodDepends = m.contains(set.keyword);
            if (planned < set.armourPieces && !(methodDepends && (set.weaponName != null))) continue;
            if ((set.weaponName != null) && !weaponPlanned && !weaponInInventory && !methodDepends) continue;
            int required = set.armourPieces + ((set.weaponName != null) ? 1 : 0);
            if (weaponPlanned && ownedPerSlot != null && ownedPerSlot.length > WEAPON && ownedPerSlot[WEAPON]) owned++;
            else if (weaponInInventory && inventoryWeaponOwned != null && inventoryWeaponOwned.test(set)) owned++;
            out.add(new SetCheck(set, required, owned, methodDepends));
        }
        return out;
    }
}
