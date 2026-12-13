package gg.feral.burrow.core;

import gg.feral.burrow.core.TieredOutfitterCatalog.Authority;
import gg.feral.burrow.core.TieredOutfitterCatalog.Selection;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Profile;
import java.util.Arrays;
import java.util.List;

/**
 * Gear for a researched method that the Wiki transcription holds back because the boss already
 * has a protected catalog profile. Zulrah's ranged-only method is one of those.
 */
public final class ReverseBatchLoadouts {
    private ReverseBatchLoadouts() {}
    public static final String ZULRAH_RANGED = "Ranged-only";
    private static final String ZULRAH_URL = "https://oldschool.runescape.wiki/w/Zulrah/Strategies";

    /** Recommended profiles this class adds. One Zulrah ranged-only profile. */
    public static int size() { return 1; }

    public static Selection find(String boss, String method, Tier tier) {
        if (tier != Tier.RECOMMENDED || !"Zulrah".equals(boss) || !ZULRAH_RANGED.equals(method)) return null;
        Item[] gear = new Item[11];
        gear[0] = item(12496, "Ancient coif");
        gear[1] = item(22109, "Ava's assembler");
        gear[2] = item(19547, "Necklace of anguish");
        gear[4] = item(12926, "Toxic blowpipe");
        gear[5] = item(12492, "Ancient d'hide body");
        gear[7] = item(12494, "Ancient d'hide chaps");
        gear[8] = item(7462, "Barrows gloves");
        gear[9] = item(19921, "Ancient d'hide boots");
        gear[10] = item(2550, "Ring of recoil");
        Item[] inventory = new Item[28];
        inventory[0] = item(12913, "Anti-venom+(4)");
        inventory[1] = item(2444, "Ranging potion(4)");
        inventory[2] = item(2434, "Prayer potion(4)");
        inventory[3] = item(2434, "Prayer potion(4)");
        inventory[4] = item(2550, "Ring of recoil");
        for (int i = 5; i < 17; i++) inventory[i] = item(385, "Shark");
        List<String> notes = List.of(
            "Ranged-only Zulrah, from the OSRS Wiki strategies page. The toxic blowpipe is one viable ranged weapon, not the only one.",
            "The blowpipe is two-handed. Darts and scales are its ammunition; the ammo slot stays empty.",
            "A ring of recoil is worn and a spare is carried. A ring of suffering replaces both when it is owned.",
            "Venom protection is separate from the recoil. Anti-venom+ is the carried potion; antipoison is not a substitute.",
            "Blue Zulrah has high ranged defence. This profile does not claim a kill speed.");
        Profile profile = new Profile(boss, method, "Ranged", ZULRAH_URL, Arrays.asList(gear), Arrays.asList(inventory), notes);
        return new Selection(profile, Authority.TPT_CURATED_WIKI_STRATEGY, ZULRAH_URL);
    }

    private static Item item(int id, String name) { return new Item(id, name, 1); }
}
