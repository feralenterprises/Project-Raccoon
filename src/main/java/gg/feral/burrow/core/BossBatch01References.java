package gg.feral.burrow.core;

import gg.feral.burrow.core.TieredOutfitterCatalog.Authority;
import gg.feral.burrow.core.TieredOutfitterCatalog.Selection;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Profile;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Wiki reference methods for bosses whose Best in Bank path stays off.
 * Artio is Wilderness. These profiles are examples, not owned gear and not a DPS result.
 */
public final class BossBatch01References {
    public static final String ARTIO_RANGED = "Ranged · freeze safespot";
    public static final String ARTIO_MELEE = "Melee · high risk";
    private static final String WIKI = "https://oldschool.runescape.wiki/w/Artio";

    private BossBatch01References() {}

    public static final String SIRE_MELEE = "Melee · shadow stun";
    public static final String HYDRA_RANGED = "Ranged · dragonbane";
    public static final String ARAXXOR_MELEE = "Melee · fang or halberd";

    public static List<String> methods(String boss) {
        return gg.feral.burrow.Java11Compat.on(boss == null ? "" : boss, __sel20 -> { switch (__sel20) {
case "Artio": return List.of(ARTIO_RANGED, ARTIO_MELEE);
case "Abyssal Sire": return List.of(SIRE_MELEE);
case "Alchemical Hydra": return List.of(HYDRA_RANGED);
case "Araxxor": return List.of(ARAXXOR_MELEE);
default: return List.of();
} });
    }

    /** Recommended-tier profiles this class adds. Used by the tooltip census. */
    public static int recommendedProfileCount() {
        int count = 0;
        for (String boss : List.of("Artio", "Abyssal Sire", "Alchemical Hydra", "Araxxor")) {
            for (String method : methods(boss)) if (find(boss, method, Tier.RECOMMENDED) != null) count++;
        }
        return count;
    }

    public static Selection find(String boss, String method, Tier tier) {
        if (tier != Tier.RECOMMENDED) return null;
        if ("Artio".equals(boss) && ARTIO_RANGED.equals(method)) return artio(method, "Ranged", 27655, "Webweaver bow",
            "Ranged is the usual Artio method. Freeze her with Entangle or Ice Barrage. "
                + "The first freeze is guaranteed when she is unfrozen and your Magic accuracy is above 0. "
                + "Protect from Melee only partly blocks her crush. Best in Bank stays off.");
        if ("Artio".equals(boss) && ARTIO_MELEE.equals(method)) return artio(method, "Melee", 1333, "Rune scimitar",
            "Melee can damage Artio, and her crush still has a minimum hit. "
                + "This is a high-risk reference, not an owned recommendation. Best in Bank stays off.");
        if ("Abyssal Sire".equals(boss) && SIRE_MELEE.equals(method)) return wiki("Abyssal Sire", method, "Melee",
            19675, "Arclight", "https://oldschool.runescape.wiki/w/Abyssal_Sire/Strategies",
            "Wake the Sire with a Shadow spell, then break the vents. Melee finishes the fight. "
                + "Arclight is the Wiki example, not a required item. Ranged can shoot vents and stays an engine search. "
                + "Best in Bank wears a melee weapon you own.");
        if ("Alchemical Hydra".equals(boss) && HYDRA_RANGED.equals(method)) return wiki("Alchemical Hydra", method, "Ranged",
            21012, "Dragon hunter crossbow", "https://oldschool.runescape.wiki/w/Alchemical_Hydra/Strategies",
            "Ranged dragonbane is a standard Hydra method. Lure each phase over its chemical vent. "
                + "Boots of stone, brimstone, or granite are needed unless the elite Kourend & Kebos diary is done. "
                + "The diary is not observed. The crossbow is an example. Best in Bank wears a ranged weapon you own.");
        if ("Araxxor".equals(boss) && ARAXXOR_MELEE.equals(method)) return wiki("Araxxor", method, "Melee",
            26219, "Osmumten's fang", "https://oldschool.runescape.wiki/w/Araxxor/Strategies",
            "Melee with a fang, halberd, or scythe is a standard method. Destroy acidic eggs or the enrage is harder. "
                + "The fang is a Wiki example, not a requirement. Ranged stays an engine search. "
                + "Best in Bank wears a melee weapon you own.");
        return null;
    }

    private static Selection artio(String method, String style, int weaponId, String weapon, String note) {
        List<Item> gear = new ArrayList<>(Collections.nCopies(11, null));
        gear.set(SlotCriticality.WEAPON, new Item(weaponId, weapon, 1));
        List<Item> inventory = new ArrayList<>();
        inventory.add(new Item(385, "Shark", 1));
        for (int i = 1; i < 28; i++) inventory.add(null);
        Profile profile = new Profile("Artio", method, style, WIKI, gear, inventory, List.of(
            note,
            "Hard Wilderness diary, or a Callisto boss task, is required to enter. A bear task does not count.",
            "Magic is not a primary damage style. It is the freeze tool inside the ranged method.",
            "Kills count toward Callisto's two Combat Achievements. Artio has no separate task list."));
        return new Selection(profile, Authority.TPT_CURATED_WIKI_STRATEGY, WIKI);
    }

    private static Selection wiki(String boss, String method, String style, int weaponId, String weapon, String source, String note) {
        List<Item> gear = new ArrayList<>(Collections.nCopies(11, null));
        gear.set(SlotCriticality.WEAPON, new Item(weaponId, weapon, 1));
        List<Item> inventory = new ArrayList<>();
        inventory.add(new Item(385, "Shark", 4));
        for (int i = 1; i < 28; i++) inventory.add(null);
        Profile profile = new Profile(boss, method, style, source, gear, inventory, List.of(
            note,
            "Defense and Prayer optimization are not implemented. DPS is the owned-gear search.",
            "A missing bank read stays unknown. An unowned Wiki weapon is not shown as owned."));
        return new Selection(profile, Authority.TPT_CURATED_WIKI_STRATEGY, source);
    }
}
