package gg.feral.burrow.pathfinder;

import java.util.*;

/**
 * Build 19: ironman.guide/quests order (215 entries, checked 2026-11-01), names normalised to RuneLite
 * 1.13.4 {@code Quest#getName()}. Skill levels are as listed by that page next to each entry (the
 * page's own "needed at this point" annotations, not a full recursive Wiki requirement table).
 * QP, kudos and other non-skill notes are kept as UNVERIFIED notes. Entries absent from the RuneLite
 * Quest enum (e.g. Natural History Quiz, Knight Waves) are reported in the coverage gap register.
 */
public final class GuideQuestOrder {
    private GuideQuestOrder() {}
    public static final class Entry {
	private final int order;
	private final String name;
	private final Map<String,Integer> skills;
	private final String note;
	private final boolean miniquest;
	public Entry(int order, String name, Map<String,Integer> skills, String note, boolean miniquest) {
		this.order = order;
		this.name = name;
		this.skills = skills;
		this.note = note;
		this.miniquest = miniquest;
	}
	public int order() { return order; }
	public String name() { return name; }
	public Map<String,Integer> skills() { return skills; }
	public String note() { return note; }
	public boolean miniquest() { return miniquest; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Entry)) return false;
		Entry o = (Entry) other;
		return order == o.order && java.util.Objects.equals(name, o.name) && java.util.Objects.equals(skills, o.skills) && java.util.Objects.equals(note, o.note) && miniquest == o.miniquest;
	}
	@Override public int hashCode() { return java.util.Objects.hash(order, name, skills, note, miniquest); }
	@Override public String toString() { return "Entry[" + "order=" + order + ", " + "name=" + name + ", " + "skills=" + skills + ", " + "note=" + note + ", " + "miniquest=" + miniquest + "]"; }
}
    /** name | skills | note.  "*" before a name marks a miniquest. */
    private static final String DATA = "Learning the Ropes|Hitpoints 10|\n"
        + "Cook's Assistant||\n"
        + "Sheep Shearer|Crafting 3|\n"
        + "Misthalin Mystery||\n"
        + "The Restless Ghost|Prayer 9|\n"
        + "X Marks the Spot|Agility 4|\n"
        + "Witch's Potion|Magic 4|\n"
        + "Imp Catcher||\n"
        + "Romeo & Juliet||\n"
        + "Gertrude's Cat||\n"
        + "Rune Mysteries||\n"
        + "Client of Kourend|Agility 10|\n"
        + "Children of the Sun|Crafting 1,Magic 10|\n"
        + "Pandemonium|Sailing 5|\n"
        + "Doric's Quest||\n"
        + "Goblin Diplomacy||\n"
        + "Ernest the Chicken||\n"
        + "Prince Ali Rescue||\n"
        + "Shield of Arrav||\n"
        + "Pirate's Treasure||\n"
        + "Black Knights' Fortress||12 QP\n"
        + "The Knight's Sword|Mining 10|\n"
        + "Druidic Ritual||\n"
        + "Witch's House||\n"
        + "Daddy's Home||\n"
        + "*Natural History Quiz||not in RuneLite Quest enum\n"
        + "Waterfall Quest||\n"
        + "Tree Gnome Village||\n"
        + "The Grand Tree|Agility 25|\n"
        + "Fight Arena||\n"
        + "Vampyre Slayer||\n"
        + "Death Plateau||\n"
        + "Holy Grail|Attack 20|\n"
        + "Merlin's Crystal||\n"
        + "Plague City||\n"
        + "Biohazard||\n"
        + "Hazeel Cult||\n"
        + "Monk's Friend||\n"
        + "Sheep Herder||\n"
        + "Priest in Peril||\n"
        + "Recruitment Drive||12 QP\n"
        + "The Tourist Trap|Fletching 10,Smithing 20|\n"
        + "Clock Tower||\n"
        + "Murder Mystery||\n"
        + "Dwarf Cannon||\n"
        + "Fishing Contest|Fishing 10|\n"
        + "Jungle Potion||\n"
        + "The Corsair Curse||\n"
        + "Below Ice Mountain||16 QP\n"
        + "The Ides of Milk||\n"
        + "Sleeping Giants|Smithing 15|\n"
        + "Making History||\n"
        + "*Enter the Abyss||requires Rune Mysteries\n"
        + "Demon Slayer||\n"
        + "A Ruff Situation|Crafting 15|\n"
        + "Fairytale I - Growing Pains||\n"
        + "Lost City|Woodcutting 36,Crafting 31|\n"
        + "Fairytale II - Cure a Queen|Thieving 40,Farming 49,Herblore 57|not needed to unlock fairy rings\n"
        + "Nature Spirit|Crafting 18|\n"
        + "Observatory Quest||\n"
        + "The Lost Tribe|Agility 13,Thieving 13,Mining 17|\n"
        + "Death to the Dorgeshuun|Agility 23,Thieving 23|\n"
        + "Another Slice of H.A.M.|Attack 15,Prayer 25|\n"
        + "Ghosts Ahoy|Agility 25,Cooking 20|\n"
        + "Dragon Slayer I||32 QP\n"
        + "Scorpion Catcher|Prayer 31|\n"
        + "Tribal Totem|Thieving 21|\n"
        + "The Dig Site|Agility 10,Herblore 10,Thieving 25|\n"
        + "Shadow of the Storm|Crafting 30|\n"
        + "Horror from the Deep|Agility 35|\n"
        + "Animal Magnetism|Slayer 18,Crafting 19,Ranged 30,Woodcutting 35|\n"
        + "Icthlarin's Little Helper||\n"
        + "The Golem|Crafting 20,Thieving 25|\n"
        + "Elemental Workshop I|Mining 20,Smithing 20,Crafting 20|\n"
        + "Elemental Workshop II|Magic 20,Smithing 30|\n"
        + "A Soul's Bane||\n"
        + "Shilo Village|Crafting 20,Agility 32|\n"
        + "Big Chompy Bird Hunting|Fletching 5,Cooking 30,Ranged 30|\n"
        + "Zogre Flesh Eaters|Smithing 4,Herblore 8,Ranged 30|\n"
        + "Mountain Daughter|Agility 20|\n"
        + "Sea Slug|Firemaking 30|\n"
        + "The Slug Menace|Crafting 30,Runecraft 30,Slayer 30,Thieving 30|\n"
        + "Wanted!||32 QP\n"
        + "Tower of Life|Construction 10|\n"
        + "Creature of Fenkenstrain|Crafting 20,Thieving 25|\n"
        + "Troll Stronghold|Agility 15|\n"
        + "Troll Romance|Agility 28|\n"
        + "Eadgar's Ruse|Herblore 31|\n"
        + "The Feud|Thieving 30|\n"
        + "The Fremennik Trials|Fletching 25,Woodcutting 40,Crafting 40|\n"
        + "The Fremennik Isles|Construction 20|\n"
        + "In Search of the Myreque|Agility 25|\n"
        + "In Aid of the Myreque|Crafting 25,Mining 15,Magic 7|\n"
        + "Shades of Mort'ton|Crafting 15,Firemaking 20,Herblore 5|\n"
        + "What Lies Below|Runecraft 35|\n"
        + "The Giant Dwarf|Crafting 12,Firemaking 16,Magic 33,Thieving 14|\n"
        + "Forgettable Tale...|Cooking 22,Farming 17|\n"
        + "Between a Rock...|Defence 30,Mining 40,Smithing 50|\n"
        + "Contact!||\n"
        + "The Eyes of Glouphrie|Construction 5,Magic 46|\n"
        + "Temple of Ikov|Ranged 40,Thieving 42|\n"
        + "Watchtower|Herblore 14,Magic 14,Thieving 15,Agility 25,Mining 40|\n"
        + "Rag and Bone Man I||\n"
        + "Eagles' Peak|Hunter 27|\n"
        + "Enlightened Journey|Firemaking 20,Farming 30,Crafting 36|20 QP\n"
        + "Tears of Guthix|Firemaking 49,Crafting 20,Mining 20|43 QP\n"
        + "Bone Voyage||100 Kudos\n"
        + "The Queen of Thieves|Thieving 20|\n"
        + "The Depths of Despair|Agility 18|\n"
        + "The Ascent of Arceuus|Hunter 12|\n"
        + "Tale of the Righteous|Strength 16,Mining 10|\n"
        + "The Forsaken Tower||\n"
        + "A Porcine of Interest||\n"
        + "Ratcatchers||\n"
        + "Temple of the Eye|Runecraft 10|\n"
        + "The Ribbiting Tale of a Lily Pad Labour Dispute||\n"
        + "Getting Ahead|Crafting 30,Construction 26|\n"
        + "Cold War|Hunter 10,Agility 30,Crafting 30,Construction 34,Thieving 15|\n"
        + "The Hand in the Sand|Thieving 17,Crafting 49|\n"
        + "Enakhra's Lament|Magic 39,Prayer 43,Firemaking 45,Crafting 50|\n"
        + "One Small Favour|Agility 36,Crafting 25,Herblore 18,Smithing 30|\n"
        + "Cabin Fever|Agility 42,Crafting 45,Smithing 50,Ranged 40|\n"
        + "Rum Deal|Farming 40,Crafting 42,Slayer 42,Prayer 47,Fishing 50|\n"
        + "Tai Bwo Wannai Trio|Agility 15,Cooking 30,Fishing 5|\n"
        + "Family Crest|Crafting 40,Mining 40,Smithing 40,Magic 59|\n"
        + "Recipe for Disaster - Another Cook's Quest|Cooking 10|\n"
        + "Recipe for Disaster - Mountain Dwarf||\n"
        + "Recipe for Disaster - Wartface & Bentnoze||\n"
        + "Recipe for Disaster - Pirate Pete|Cooking 31|\n"
        + "Recipe for Disaster - Lumbridge Guide|Cooking 40|\n"
        + "Recipe for Disaster - Evil Dave||\n"
        + "Recipe for Disaster - Skrach Uglogwee|Cooking 41,Firemaking 20|\n"
        + "Prying Times|Sailing 12,Smithing 30|\n"
        + "Current Affairs|Fishing 10,Sailing 22|\n"
        + "Crab Quest|Sailing 40,Fishing 30|\n"
        + "Desert Treasure I|Magic 50,Firemaking 50,Slayer 10,Thieving 53|\n"
        + "Monkey Madness I||\n"
        + "Underground Pass|Ranged 25|\n"
        + "Regicide|Agility 56|\n"
        + "Roving Elves||\n"
        + "Mourning's End Part I|Ranged 60,Thieving 50|\n"
        + "Mourning's End Part II||\n"
        + "Lunar Diplomacy|Herblore 5,Defence 40,Firemaking 49,Woodcutting 55,Mining 60,Crafting 61,Magic 65|\n"
        + "Dream Mentor||85 combat level\n"
        + "King's Ransom|Magic 45,Defence 65|\n"
        + "*Knight Waves Training Ground||not in RuneLite Quest enum\n"
        + "Darkness of Hallowvale|Construction 5,Mining 20,Thieving 22,Agility 26,Crafting 32,Magic 33,Strength 40|\n"
        + "A Taste of Hope|Crafting 48,Agility 45,Attack 40,Herblore 40,Slayer 38|\n"
        + "Throne of Miscellania||\n"
        + "Royal Trouble|Agility 40,Slayer 40|\n"
        + "Heroes' Quest|Herblore 25,Mining 50,Cooking 53,Fishing 53|55 QP\n"
        + "Legends' Quest|Agility 50,Crafting 50,Herblore 45,Magic 56,Mining 52,Prayer 42,Smithing 50,Strength 50,Thieving 50,Woodcutting 50|107 QP\n"
        + "Recipe for Disaster - Sir Amik Varze||107 QP\n"
        + "Recipe for Disaster - King Awowogei|Agility 48,Cooking 70|\n"
        + "Recipe for Disaster - Culinaromancer||175 QP\n"
        + "Garden of Tranquillity|Farming 25|\n"
        + "A Tail of Two Cats||\n"
        + "Devious Minds|Fletching 50,Runecraft 50,Smithing 65|\n"
        + "My Arm's Big Adventure|Farming 29|\n"
        + "Swan Song|Crafting 40,Firemaking 42,Smithing 45,Cooking 62,Fishing 62,Magic 66|100 QP\n"
        + "The Great Brain Robbery|Crafting 16,Construction 30,Prayer 50|\n"
        + "Olaf's Quest|Firemaking 40,Woodcutting 50|\n"
        + "Grim Tales|Farming 45,Herblore 52,Thieving 58,Agility 59,Woodcutting 71|\n"
        + "The Path of Glouphrie|Agility 45,Ranged 47,Slayer 56,Thieving 56,Strength 60|\n"
        + "Land of the Goblins|Agility 38,Fishing 40,Thieving 45,Herblore 48|\n"
        + "Spirits of the Elid|Magic 33,Ranged 37,Mining 37,Thieving 37|\n"
        + "The Garden of Death|Farming 20|\n"
        + "Twilight's Promise||\n"
        + "At First Light|Hunter 46,Herblore 30,Construction 27|\n"
        + "Death on the Isle|Agility 32,Thieving 34|\n"
        + "The Heart of Darkness|Agility 46,Slayer 48,Thieving 48,Mining 55|\n"
        + "Meat and Greet||\n"
        + "Ethically Acquired Antiquities|Thieving 25|\n"
        + "Shadows of Custodia|Hunter 36,Construction 41,Fishing 45,Slayer 54|\n"
        + "Scrambled!|Smithing 35,Cooking 36,Construction 38|\n"
        + "Troubled Tortugans|Crafting 34,Woodcutting 40,Hunter 45,Sailing 45,Construction 48,Slayer 51|\n"
        + "The Red Reef|Smithing 48,Sailing 52|\n"
        + "Fallen From Grace|Sailing 62,Crafting 60,Mining 53,Runecraft 47|\n"
        + "*Alfred Grimhand's Barcrawl||\n"
        + "Skippy and the Mogres|Cooking 20|\n"
        + "*Barbarian Training||\n"
        + "*Mage Arena I|Magic 60|\n"
        + "Song of the Elves|Agility 70,Construction 70,Farming 70,Herblore 70,Hunter 70,Mining 70,Smithing 70,Woodcutting 70|\n"
        + "Dragon Slayer II|Construction 50,Hitpoints 50,Agility 60,Thieving 60,Crafting 62,Mining 68,Smithing 70,Magic 75|200 QP\n"
        + "Monkey Madness II|Agility 55,Thieving 55,Firemaking 60,Hunter 60,Slayer 69,Crafting 70|\n"
        + "Sins of the Father|Magic 49,Attack 50,Slayer 50,Agility 52,Crafting 56,Fletching 60,Woodcutting 62|\n"
        + "A Night at the Theatre||90+ combat recommended\n"
        + "A Kingdom Divided|Magic 35,Crafting 38,Mining 42,Herblore 50,Thieving 52,Woodcutting 52,Agility 54|\n"
        + "Beneath Cursed Sands|Crafting 55,Firemaking 55,Agility 62|\n"
        + "The Fremennik Exiles|Runecraft 55,Fishing 60,Mining 60,Smithing 60,Slayer 60,Crafting 65|\n"
        + "Making Friends with My Arm|Firemaking 66,Mining 72,Agility 68,Construction 35|\n"
        + "Secrets of the North|Hunter 56,Thieving 64,Agility 69|\n"
        + "Desert Treasure II - The Fallen Empire|Construction 60,Runecraft 60,Herblore 62,Thieving 70,Firemaking 75,Magic 75|\n"
        + "Perilous Moons|Construction 10,Fishing 20,Hunter 20,Runecraft 20,Slayer 48|\n"
        + "Defender of Varrock|Hunter 52,Smithing 55|\n"
        + "The Curse of Arrav|Slayer 37,Strength 58,Agility 61,Ranged 62,Thieving 62,Mining 64|\n"
        + "While Guthix Sleeps|Thieving 72,Magic 67,Agility 66,Farming 65,Herblore 65,Hunter 62,Firemaking 49|180 QP; Warriors' Guild entry\n"
        + "*The Fractured Archive||110+ combat recommended\n"
        + "The Final Dawn|Fletching 52,Runecraft 52,Thieving 66|\n"
        + "The Blood Moon Rises|Magic 57,Crafting 64,Herblore 64,Hunter 65,Mining 66,Fletching 70,Cooking 72,Smithing 72,Slayer 74,Woodcutting 74|\n"
        + "*Mage Arena II|Magic 75|\n"
        + "*His Faithful Servants||high combat recommended\n"
        + "*Into the Tombs||95+ combat recommended\n"
        + "Lair of Tarn Razorlor|Slayer 40|\n"
        + "Haunted Mine|Agility 15,Crafting 35|\n"
        + "Rag and Bone Man II|Slayer 40,Defence 20|\n"
        + "*Curse of the Empty Lord|Thieving 53|31 Prayer if ghost is in Edgeville Monastery\n"
        + "*The Enchanted Key||\n"
        + "*The General's Shadow||\n"
        + "*Bear Your Soul||\n"
        + "*Family Pest||\n"
        + "*Hopespear's Will|Prayer 50|\n"
        + "*Vale Totems|Fletching 20|\n"
        + "*In Search of Knowledge||\n"
        + "*The Frozen Door|Agility 70,Hitpoints 70,Ranged 70,Strength 70|\n";
    private static final List<Entry> ENTRIES = parse();
    public static List<Entry> entries() { return ENTRIES; }
    private static List<Entry> parse() {
        List<Entry> out=new ArrayList<>();
        int order=0;
        for(String raw:DATA.split("\n")) {
            if(raw.isBlank())continue;
            String[] f=raw.split("\\|",-1);
            boolean mini=f[0].startsWith("*");
            String name=mini?f[0].substring(1):f[0];
            Map<String,Integer> skills=new LinkedHashMap<>();
            if(!f[1].isBlank()) for(String pair:f[1].split(",")) {
                String p=pair.trim(); int sp=p.lastIndexOf(' ');
                skills.put(p.substring(0,sp),Integer.parseInt(p.substring(sp+1)));
            }
            out.add(new Entry(++order,name,Collections.unmodifiableMap(skills),f.length>2?f[2]:"",mini));
        }
        return List.copyOf(out);
    }
}
