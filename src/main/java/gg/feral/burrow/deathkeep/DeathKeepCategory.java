package gg.feral.burrow.deathkeep;

/**
 * TPT-WILD-NATIVE-S1: the outcome categories of the native Items Kept on Death window (interface 4).
 *
 * <p>Source: runelite/cs2-scripts @ d022d6f7, {@code [proc,deathkeep_left_redraw]} (974). Each non-empty slot of
 * inventory DEATHKEEP_ITEMS (584) is paired with the same slot of DIANGO_HOLS_SACK (468). The 468 object is a
 * category code, not a carried item. Its quantity minus one carries the per-unit grave fee or coin value.
 *
 * <p>The marker IDs are the numeric suffixes of the cs2 symbol names (burntfish1_323 = 323, and so on).
 * Any other marker, including an empty 468 slot, falls into the script's {@code default} branch: DELETED.
 */
public enum DeathKeepCategory {
    /** Arguments obj5..obj8 of script 972; never from the containers. */
    PROTECTED(-1, "KEPT", false),
    ALWAYS_KEPT(323, "KEPT", false),
    KEPT_DOWNGRADED(343, "KEPT", true),
    KEPT_ORNAMENT_LOST(7532, "KEPT", true),
    GRAVE(367, "GRAVE", false),
    GRAVE_DOWNGRADED(369, "GRAVE", true),
    COINS(7531, "COINS", false),
    /** Header reads "LOST to the player who kills you" when PvP, otherwise "DROPPED near where you die". */
    LOST_OR_DROPPED(1991, "PKER", false),
    DELETED(-1, "DELETED", false),
    /** Bonds 13190/13192 in the inventory: drawn as kept by the client itself, never from 584/468. */
    CLIENT_BOND_KEPT(-1, "KEPT", false),
    /** Dizana's quiver stored ammo: drawn by the client from varps; PKER when PvP, GRAVE otherwise. */
    CLIENT_QUIVER_AMMO(-1, "PKER_OR_GRAVE", false);

    public static final int BOND = 13190;
    public static final int BOND_UNTRADEABLE = 13192;

    private final int markerId;
    private final String section;
    private final boolean changedForm;

    DeathKeepCategory(int markerId, String section, boolean changedForm) {
        this.markerId = markerId;
        this.section = section;
        this.changedForm = changedForm;
    }

    /** The DIANGO_HOLS_SACK object that selects this category, or -1 when the category never comes from 468. */
    public int markerId() { return markerId; }
    /** Native section name (KEPT / GRAVE / PKER / COINS / DELETED). */
    public String section() { return section; }
    /** True when the native window draws a white outline: the item ends up in a different form. */
    public boolean changedForm() { return changedForm; }
    /** True when marker quantity minus one is a per-unit value (grave fee or coin value). */
    public boolean carriesValue() { return this == GRAVE || this == GRAVE_DOWNGRADED || this == COINS; }

    /** Mirror of the switch_obj in proc 974. A missing marker (-1, 0 or any other ID) is the script's default: DELETED. */
    public static DeathKeepCategory fromMarker(int markerId) {
        switch (markerId) {
            case 323: return ALWAYS_KEPT;
            case 343: return KEPT_DOWNGRADED;
            case 7532: return KEPT_ORNAMENT_LOST;
            case 367: return GRAVE;
            case 369: return GRAVE_DOWNGRADED;
            case 7531: return COINS;
            case 1991: return LOST_OR_DROPPED;
            default: return DELETED;
        }
    }
}
