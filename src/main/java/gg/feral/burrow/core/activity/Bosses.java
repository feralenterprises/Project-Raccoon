package gg.feral.burrow.core.activity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * ACT-BOSS-01: the 60 catalogue encounters as Current Activity boss trips. Pure data; one adapter per encounter.
 *
 * <p>Detection uses the game's own count message ("Your Brutus kill count is: 5.") matched by normalised name, so
 * "The Leviathan" and "Leviathan" are the same encounter. Names are the encounter name, the OSRS Hiscores boss name
 * and, where the game counts separately, each counted creature (the three Dagannoth Kings). Encounters the game
 * does not count (demi-bosses) are detected only from their own NPC loot. Icons and pets match TPT-ICON-001.
 */
public final class Bosses {
    private Bosses() {}

    public static final class Spec {
        public final String key, name, unit;
        /** Normalised names the game uses in its count message (or, for loot-only encounters, its NPC loot source). */
        public final List<String> identities;
        /** The same names in lower case with their spaces, as the count message spells them. */
        public final List<String> gameNames;
        public final int iconItemId, petItemId;
        public final String petName;
        /** No game count message: one NPC loot event from this encounter is one kill. */
        public final boolean lootOnly;

        Spec(String key, String name, String unit, int icon, int pet, String petName, boolean lootOnly, String... names) {
            this.key = key; this.name = name; this.unit = unit; this.iconItemId = icon; this.petItemId = pet;
            this.petName = petName; this.lootOnly = lootOnly;
            List<String> ids = new ArrayList<>(), raw = new ArrayList<>();
            ids.add(identity(name));
            raw.add(name.toLowerCase(Locale.ROOT));
            for (String n : names) {
                if (!ids.contains(identity(n))) ids.add(identity(n));
                if (!raw.contains(n.toLowerCase(Locale.ROOT))) raw.add(n.toLowerCase(Locale.ROOT));
            }
            this.identities = Collections.unmodifiableList(ids);
            this.gameNames = Collections.unmodifiableList(raw);
        }
    }

    private static final Map<String, Spec> ALL = new LinkedHashMap<>();

    private static void kill(String key, String name, int icon, int pet, String petName, String... names) {
        ALL.put(key, new Spec(key, name, "Kills", icon, pet, petName, false, names));
    }

    private static void item(String key, String name, int icon, String... names) {
        ALL.put(key, new Spec(key, name, "Kills", icon, 0, null, false, names));
    }

    static {
        kill("scurrius", "Scurrius", 28801, 28801, "Scurry");
        kill("brutus", "Brutus", 33124, 33124, "Beef");
        kill("vorkath", "Vorkath", 21992, 21992, "Vorki");
        kill("zulrah", "Zulrah", 12921, 12921, "Pet snakeling");
        kill("yama", "Yama", 30888, 30888, "Yami");
        kill("dagannoth-kings", "Dagannoth Kings", 12644, 0, null, "Dagannoth Rex", "Dagannoth Prime", "Dagannoth Supreme");
        kill("giant-mole", "Giant Mole", 12646, 12646, "Baby mole");
        kill("sarachnis", "Sarachnis", 23495, 23495, "Sraracha");
        item("obor", "Obor", 20756);
        item("bryophyta", "Bryophyta", 22372);
        item("hespori", "Hespori", 22994);
        item("deranged-archaeologist", "Deranged archaeologist", 30895);
        kill("amoxliatl", "Amoxliatl", 30154, 30154, "Moxi");
        kill("hueycoatl", "Hueycoatl", 30152, 30152, "Huberte", "The Hueycoatl");
        kill("phantom-muspah", "Phantom Muspah", 27590, 27590, "Muphin");
        kill("kalphite-queen", "Kalphite Queen", 12647, 12647, "Kalphite princess");
        kill("corporeal-beast", "Corporeal Beast", 12816, 12816, "Pet dark core");
        kill("royal-titans", "Royal Titans", 30622, 30622, "Bran", "The Royal Titans");
        kill("general-graardor", "General Graardor", 12650, 12650, "Pet general graardor");
        kill("kree-arra", "Kree'arra", 12649, 12649, "Pet kree'arra");
        kill("commander-zilyana", "Commander Zilyana", 12651, 12651, "Pet zilyana");
        kill("k-ril-tsutsaroth", "K'ril Tsutsaroth", 12652, 12652, "Pet k'ril tsutsaroth");
        kill("nex", "Nex", 26348, 26348, "Nexling");
        kill("skotizo", "Skotizo", 21273, 21273, "Skotos");
        ALL.put("barrows", new Spec("barrows", "Barrows", "Chests", 4716, 0, null, false, "Barrows Chests"));
        kill("grotesque-guardians", "Grotesque Guardians", 21748, 21748, "Noon");
        kill("the-nightmare", "The Nightmare", 24491, 24491, "Little nightmare");
        kill("phosani-s-nightmare", "Phosani's Nightmare", 24491, 24491, "Little nightmare");
        kill("araxxor", "Araxxor", 29836, 29836, "Nid");
        kill("maggot-king", "Maggot King", 33642, 33642, "Maggot marquess");
        kill("the-leviathan", "The Leviathan", 28252, 28252, "Lil'viathan");
        kill("the-whisperer", "The Whisperer", 28246, 28246, "Wisp");
        kill("vardorvis", "Vardorvis", 28248, 28248, "Butch");
        kill("duke-sucellus", "Duke Sucellus", 28250, 28250, "Baron");
        kill("doom-of-mokhaiotl", "Doom of Mokhaiotl", 31130, 31130, "Dom");
        kill("mad-angel", "Mad Angel", 34042, 34042, "Aggy");
        kill("abyssal-sire", "Abyssal Sire", 13262, 13262, "Abyssal orphan");
        kill("kraken", "Kraken", 12655, 12655, "Pet kraken");
        kill("cerberus", "Cerberus", 13247, 13247, "Hellpuppy");
        kill("thermonuclear-smoke-devil", "Thermonuclear smoke devil", 12648, 12648, "Pet smoke devil");
        kill("alchemical-hydra", "Alchemical Hydra", 22746, 22746, "Ikkle hydra");
        kill("shellbane-gryphon", "Shellbane gryphon", 31285, 31285, "Gull");
        ALL.put("tormented-demons", new Spec("tormented-demons", "Tormented Demons", "Kills", 29580, 0, null, true, "Tormented Demon"));
        ALL.put("demonic-gorillas", new Spec("demonic-gorillas", "Demonic Gorillas", "Kills", 19529, 0, null, true, "Demonic gorilla"));
        ALL.put("lizardman-shamans", new Spec("lizardman-shamans", "Lizardman Shamans", "Kills", 13576, 0, null, true, "Lizardman shaman"));
        item("eclipse-moon", "Eclipse Moon", 29000);
        item("blood-moon", "Blood Moon", 28997);
        item("blue-moon", "Blue Moon", 28988);
        item("the-mimic", "The Mimic", 23185);
        kill("king-black-dragon", "King Black Dragon", 12653, 12653, "Prince black dragon");
        // The Fanatic and the Elemental share the pet but not their count message.
        kill("chaos-fanatic", "Chaos Fanatic", 11995, 11995, "Pet chaos elemental");
        item("crazy-archaeologist", "Crazy archaeologist", 11990);
        kill("scorpia", "Scorpia", 13181, 13181, "Scorpia's offspring");
        kill("chaos-elemental", "Chaos Elemental", 11995, 11995, "Pet chaos elemental");
        kill("vet-ion", "Vet'ion", 13179, 13179, "Vet'ion jr.");
        kill("calvar-ion", "Calvar'ion", 13179, 13179, "Vet'ion jr.");
        kill("venenatis", "Venenatis", 13177, 13177, "Venenatis spiderling");
        kill("spindel", "Spindel", 13177, 13177, "Venenatis spiderling");
        kill("callisto", "Callisto", 13178, 13178, "Callisto cub");
        kill("artio", "Artio", 13178, 13178, "Callisto cub");
    }

    public static Map<String, Spec> all() { return Collections.unmodifiableMap(ALL); }

    /** The encounter whose game name this is, or null. Leading "The" and punctuation are ignored. */
    public static Spec byGameName(String name) {
        String id = identity(name);
        if (id.isEmpty()) return null;
        for (Spec s : ALL.values()) if (s.identities.contains(id)) return s;
        return null;
    }

    /** The encounter a game count line reports a kill of ("Your Brutus kill count is: 5."), or null. */
    public static Spec killed(String message) {
        if (message == null) return null;
        java.util.regex.Matcher m = BossAdapter.COUNT.matcher(message.replaceAll("<[^>]*>", "").trim());
        if (!m.matches()) return null;
        Spec spec = byGameName(m.group(1));
        return spec == null || spec.lootOnly ? null : spec;
    }

    public static String identity(String name) {
        if (name == null) return "";
        String value = name.strip().toLowerCase(Locale.ROOT).replaceFirst("^the ", "");
        return value.replaceAll("[^a-z0-9]", "");
    }

    /** One Current Activity adapter per encounter, in catalogue order. */
    public static List<ActivityAdapter> adapters() {
        List<ActivityAdapter> out = new ArrayList<>();
        for (Spec s : ALL.values()) out.add(new BossAdapter(s));
        return out;
    }
}
