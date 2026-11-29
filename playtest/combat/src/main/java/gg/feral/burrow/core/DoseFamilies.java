package gg.feral.burrow.core;

import java.util.List;

/**
 * Build 19: potion dose families for supply allocation.
 *
 * <p>Item IDs are the {@code SupplyCatalog} families indexed by {@link SharedItemOwnership}.
 * This class no longer keeps its own ID table. Best in Bank still consults only the original
 * twelve families, in the original order: the planned id, then lower doses of that same potion.
 * A different potion is never a candidate. Unknown items, and potions outside these twelve,
 * stay themselves so existing withdrawal behavior does not grow a new substitute.
 */
public final class DoseFamilies {
    private DoseFamilies() {}

    /**
     * SupplyCatalog keys whose lower doses Best in Bank already accepts.
     * Prayer, super restore, super combat, divine super combat, ranging, stamina,
     * super attack, super strength, super defence, strength, Saradomin brew,
     * extended super antifire.
     */
    private static final List<String> LEGACY_KEYS = List.of(
        "prayer", "restore", "supercombat", "divinesupercombat", "ranging", "stamina",
        "superattack", "superstrength", "superdefence", "strength", "brew", "extsuperantifire");

    static {
        for (String key : LEGACY_KEYS) {
            if (SharedItemOwnership.potionFamily(key).isEmpty())
                throw new IllegalStateException("Best in Bank dose family missing from SupplyCatalog: " + key);
        }
    }

    /** Highest dose first, starting with the planned ID itself. Unknown item: just itself. */
    public static List<Integer> candidates(int plannedId) {
        return SharedItemOwnership.lowerDoseCandidates(plannedId, LEGACY_KEYS);
    }

    /** Doses left in this vial, or -1 when the id is outside the legacy twelve families. */
    public static int doses(int id) {
        return SharedItemOwnership.legacyDoseCount(id, LEGACY_KEYS);
    }
}
