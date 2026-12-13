package gg.feral.burrow.core.activity;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Current Activity: mining. Data only; the behaviour is {@link GatheringAdapter}.
 *
 * <p>No gain message is used. RuneLite's only mining message ({@code MiningPlugin.MINING_PATTERN},
 * "You swing your pick at the rock.") marks a swing, not an ore, so treating it as a gain would invent ores. An
 * ore counts only when it appears in the inventory together with accepted Mining XP.
 *
 * <p>Item ids: {@code net.runelite.api.gameval.ItemID} (tag runelite-parent-1.13.5), named beside each entry.
 * Not verified in a live client. Not counted, by design: gems found while mining (no Mining XP of their own),
 * gem rocks, ore sent to a coal bag or gem bag, and Motherlode pay-dirt (a separate activity later).
 */
public final class MiningAdapter {
    private MiningAdapter() {}

    public static final String ID = "mining";
    public static final String SKILL = "Mining";

    public static final int COPPER_ORE = 436, TIN_ORE = 438, IRON_ORE = 440, COAL = 453, AMETHYST = 21347;

    public static final Map<Integer, String> ORES;
    static {
        Map<Integer, String> o = new LinkedHashMap<>();
        o.put(434, "Clay");                    // CLAY
        o.put(436, "Copper ore");              // COPPER_ORE
        o.put(438, "Tin ore");                 // TIN_ORE
        o.put(668, "Blurite ore");             // BLURITE_ORE
        o.put(440, "Iron ore");                // IRON_ORE
        o.put(442, "Silver ore");              // SILVER_ORE
        o.put(453, "Coal");                    // COAL
        o.put(444, "Gold ore");                // GOLD_ORE
        o.put(447, "Mithril ore");             // MITHRIL_ORE
        o.put(13356, "Lovakite ore");          // LOVAKITE_ORE
        o.put(449, "Adamantite ore");          // ADAMANTITE_ORE
        o.put(451, "Runite ore");              // RUNITE_ORE
        o.put(21347, "Amethyst");              // AMETHYST
        o.put(1436, "Rune essence");           // BLANKRUNE
        o.put(7936, "Pure essence");           // BLANKRUNE_HIGH
        o.put(24704, "Daeyalt essence");       // BLANKRUNE_DAEYALT
        o.put(25527, "Stardust");              // STAR_DUST
        o.put(21622, "Volcanic ash");          // FOSSIL_VOLCANIC_ASH
        o.put(6971, "Sandstone (1kg)");        // ENAKH_SANDSTONE_TINY
        o.put(6973, "Sandstone (2kg)");        // ENAKH_SANDSTONE_SMALL
        o.put(6975, "Sandstone (5kg)");        // ENAKH_SANDSTONE_MEDIUM
        o.put(6977, "Sandstone (10kg)");       // ENAKH_SANDSTONE_LARGE
        o.put(6979, "Granite (500g)");         // ENAKH_GRANITE_TINY
        o.put(6981, "Granite (2kg)");          // ENAKH_GRANITE_SMALL
        o.put(6983, "Granite (5kg)");          // ENAKH_GRANITE_MEDIUM
        ORES = Collections.unmodifiableMap(o);
    }

    public static GatheringAdapter create() { return create(Set.of()); }

    /** @param miningAnimations keep an active session awake between ores; never start one or count. */
    public static GatheringAdapter create(Set<Integer> miningAnimations) {
        return new GatheringAdapter(ID, "Mining", IRON_ORE, SKILL, "Ores", null, ORES, miningAnimations,
            EnginePolicy.defaults().pairingWindowTicks());
    }
}
