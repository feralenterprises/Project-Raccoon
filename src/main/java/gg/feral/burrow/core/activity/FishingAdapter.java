package gg.feral.burrow.core.activity;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Current Activity: fishing. Data only; the behaviour is {@link GatheringAdapter}.
 *
 * <p>Sources (RuneLite tag runelite-parent-1.13.5, commit 338e90a, read 2026-11-15):
 * <ul>
 *   <li>Catch message: {@code FishingPlugin.FISHING_CATCH_REGEX} (SPAM). Anchored here to the whole line.</li>
 *   <li>Item ids: {@code net.runelite.api.gameval.ItemID}, named beside each entry. Unnoted raw fish only.</li>
 * </ul>
 * Not verified in a live client. Fish cooked on the spot (infernal harpoon) never reach the inventory raw and are
 * reported as hidden gains; Cooking, Agility, Strength and Hunter XP from fishing methods are listed as other XP.
 */
public final class FishingAdapter {
    private FishingAdapter() {}

    public static final String ID = "fishing";
    public static final String SKILL = "Fishing";
    /** Same alternatives as RuneLite's FISHING_CATCH_REGEX, matched against the whole line. */
    public static final Pattern GAIN_CHAT = Pattern.compile(
        "You catch (?:a|an|some) .+|Your cormorant returns with its catch\\.|You catch .* [Kk]arambwanji.*");

    public static final int RAW_SHRIMPS = 317, RAW_TROUT = 335, RAW_SALMON = 331, RAW_LOBSTER = 377,
        RAW_SWORDFISH = 371, RAW_TUNA = 359, RAW_MONKFISH = 7944, RAW_SHARK = 383, RAW_KARAMBWAN = 3142,
        LEAPING_TROUT = 11328, MINNOW = 21356;

    public static final Map<Integer, String> FISH;
    static {
        Map<Integer, String> f = new LinkedHashMap<>();
        f.put(317, "Raw shrimps");          // RAW_SHRIMP
        f.put(321, "Raw anchovies");        // RAW_ANCHOVIES
        f.put(327, "Raw sardine");          // RAW_SARDINE
        f.put(345, "Raw herring");          // RAW_HERRING
        f.put(353, "Raw mackerel");         // RAW_MACKEREL
        f.put(335, "Raw trout");            // RAW_TROUT
        f.put(341, "Raw cod");              // RAW_COD
        f.put(349, "Raw pike");             // RAW_PIKE
        f.put(331, "Raw salmon");           // RAW_SALMON
        f.put(359, "Raw tuna");             // RAW_TUNA
        f.put(10138, "Raw rainbow fish");   // HUNTING_RAW_FISH_SPECIAL
        f.put(377, "Raw lobster");          // RAW_LOBSTER
        f.put(363, "Raw bass");             // RAW_BASS
        f.put(371, "Raw swordfish");        // RAW_SWORDFISH
        f.put(2148, "Raw lava eel");        // RAW_LAVA_EEL
        f.put(7944, "Raw monkfish");        // RAW_MONKFISH
        f.put(3142, "Raw karambwan");       // TBWT_RAW_KARAMBWAN
        f.put(383, "Raw shark");            // RAW_SHARK
        f.put(395, "Raw sea turtle");       // RAW_SEATURTLE
        f.put(389, "Raw manta ray");        // RAW_MANTARAY
        f.put(13439, "Raw anglerfish");     // RAW_ANGLERFISH
        f.put(11934, "Raw dark crab");      // RAW_DARK_CRAB
        f.put(5001, "Raw cave eel");        // RAW_CAVE_EEL
        f.put(3379, "Slimy eel");           // MORT_SLIMEY_EEL
        f.put(13339, "Sacred eel");         // SNAKEBOSS_EEL
        f.put(11328, "Leaping trout");      // BRUT_SPAWNING_TROUT
        f.put(11330, "Leaping salmon");     // BRUT_SPAWNING_SALMON
        f.put(11332, "Leaping sturgeon");   // BRUT_STURGEON
        f.put(3150, "Raw karambwanji");     // TBWT_RAW_KARAMBWANJI
        f.put(21356, "Minnows");            // MINNOW
        f.put(22826, "Bluegill");           // AERIAL_FISHING_BLUEGILL
        f.put(22829, "Common tench");       // AERIAL_FISHING_COMMON_TENCH
        f.put(22832, "Mottled eel");        // AERIAL_FISHING_MOTTLED_EEL
        f.put(22835, "Greater siren");      // AERIAL_FISHING_GREATER_SIREN
        FISH = Collections.unmodifiableMap(f);
    }

    /** Trophy sources: OSRS Wiki Big fish; tuna shares the swordfish harpoon method. */
    public static boolean relevantRare(int rare, int caught) {
        return gg.feral.burrow.Java11Compat.on(rare, __sel9 -> { switch (__sel9) {
case 7989: return caught == 363 || caught == 353 || caught == 341;
case 7991: return caught == RAW_SWORDFISH || caught == RAW_TUNA;
case 7993: return caught == RAW_SHARK;
default: return true;
} });
    }

    public static GatheringAdapter create() { return create(Set.of()); }

    /** @param fishingAnimations keep an active session awake between catches; never start one or count. */
    public static GatheringAdapter create(Set<Integer> fishingAnimations) {
        return new GatheringAdapter(ID, "Fishing", RAW_SHRIMPS, SKILL, "Fish", GAIN_CHAT, FISH, fishingAnimations,
            EnginePolicy.defaults().pairingWindowTicks());
    }
}
