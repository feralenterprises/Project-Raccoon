package gg.feral.burrow.core.activity;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Current Activity: the supported activities, as data. Every id and message is from RuneLite tag
 * runelite-parent-1.13.5 (commit 338e90a) or a cited Plugin Hub plugin, read 2026-11-15. None is verified in a live
 * client unless the owner's native evidence says so (woodcutting only, 15 Nov 2026).
 *
 * <p>Not supported, by owner decision 15 Nov 2026: Construction furniture building and plain monster killing (no
 * signal tells them apart reliably). Boss trips (ACT-BOSS-01) are supported through each encounter's own count line.
 */
public final class Activities {
    private Activities() {}

    /** Animation sets the host reads from RuneLite's AnimationID; empty sets only lose the keep-alive. */
    public static final class Animations {
	private final Set<Integer> chopping;
	private final Set<Integer> fishing;
	private final Set<Integer> mining;
	public Animations(Set<Integer> chopping, Set<Integer> fishing, Set<Integer> mining) {
		this.chopping = chopping;
		this.fishing = fishing;
		this.mining = mining;
	}
	public Set<Integer> chopping() { return chopping; }
	public Set<Integer> fishing() { return fishing; }
	public Set<Integer> mining() { return mining; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Animations)) return false;
		Animations o = (Animations) other;
		return java.util.Objects.equals(chopping, o.chopping) && java.util.Objects.equals(fishing, o.fishing) && java.util.Objects.equals(mining, o.mining);
	}
	@Override public int hashCode() { return java.util.Objects.hash(chopping, fishing, mining); }
	@Override public String toString() { return "Animations[" + "chopping=" + chopping + ", " + "fishing=" + fishing + ", " + "mining=" + mining + "]"; }

        public static final Animations NONE = new Animations(Set.of(), Set.of(), Set.of());
    }

    public static List<ActivityAdapter> all(Animations a) {
        List<ActivityAdapter> list = new ArrayList<>();
        // Place-bound activities first: when the player is in their place they win shared-skill XP ties.
        list.add(tempoross(a.fishing()));
        list.add(motherlode(a.mining()));
        list.add(nightmareZone());
        list.add(new RaeunAdapter());
        list.add(agility());
        list.add(slayer());
        list.add(mahoganyHomes());
        list.add(wintertodt());
        list.add(guardiansOfTheRift());
        list.add(hallowedSepulchre());
        list.add(pyramidPlunder());
        list.add(barbarianAssault());
        list.add(herbiboar());
        list.add(WoodcuttingAdapter.create(a.chopping()).withRares(WOODCUTTING_RARES, 13322));
        list.add(FishingAdapter.create(a.fishing()).withRares(FISHING_RARES, 13320));
        list.add(MiningAdapter.create(a.mining()).withRares(MINING_RARES, 13321));
        list.add(cooking());
        list.add(thieving());
        list.add(ProductionAdapter.fletching());
        list.add(ProductionAdapter.boltEnchanting());
        list.add(ProductionAdapter.gemCutting());
        // ACT-BOSS-01: boss trips, place-free and started only by the game's own count line or demi-boss loot.
        list.addAll(Bosses.adapters());
        return list;
    }

    // Rare items: names from the OSRS Wiki, ids from RuneLite's gameval ItemID (constant named beside each).
    static final java.util.Map<Integer, String> WOODCUTTING_RARES = ordered(
        13322, "Beaver",                       // SKILLPETWC
        23127, "Clue nest (beginner)", 19712, "Clue nest (easy)", 19714, "Clue nest (medium)",   // WC_CLUE_NEST_*
        19716, "Clue nest (hard)", 19718, "Clue nest (elite)",
        5073, "Bird nest (seeds)", 5074, "Bird nest (ring)",                                      // BIRD_NEST_*
        5070, "Bird nest (red egg)", 5071, "Bird nest (green egg)", 5072, "Bird nest (blue egg)");
    static final java.util.Map<Integer, String> FISHING_RARES = ordered(
        13320, "Heron",                        // SKILLPETFISH
        23129, "Clue bottle (beginner)", 13648, "Clue bottle (easy)", 13649, "Clue bottle (medium)", // FISHING_CLUE_BOTTLE_*
        13650, "Clue bottle (hard)", 13651, "Clue bottle (elite)",
        7989, "Big bass", 7991, "Big swordfish", 7993, "Big shark");                              // POH_TROPHYDROP_*
    static final java.util.Map<Integer, String> MINING_RARES = ordered(
        13321, "Rock golem",                   // SKILLPETMINING
        23442, "Clue geode (beginner)", 20358, "Clue geode (easy)", 20360, "Clue geode (medium)", // MINING_CLUE_GEODE_*
        20362, "Clue geode (hard)", 20364, "Clue geode (elite)",
        1623, "Uncut sapphire", 1621, "Uncut emerald", 1619, "Uncut ruby", 1617, "Uncut diamond"); // UNCUT_*

    static java.util.Map<Integer, String> ordered(Object... idNamePairs) {
        java.util.Map<Integer, String> m = new java.util.LinkedHashMap<>();
        for (int i = 0; i < idNamePairs.length; i += 2) m.put((Integer) idNamePairs[i], (String) idNamePairs[i + 1]);
        return java.util.Collections.unmodifiableMap(m);
    }

    /** CookingPlugin.onChatMessage success and burn prefixes (SPAM). */
    public static RuleAdapter cooking() {
        String success = "(?:You successfully cook|You successfully bake|You successfully fry|You manage to cook|You roast a"
            + "|You spit-roast|You cook|Eventually the Jubbly|You half-cook|The undead meat is now cooked"
            + "|The undead chicken is now cooked|You successfully scramble|You dry a piece of meat).*";
        String burn = "(?:You accidentally burn|Unfortunately the Jubbly|You accidentally spoil).*|You burn the mushroom in the fire\\.";
        return RuleAdapter.builder("cooking", "Cooking").icon(379 /* LOBSTER */).unit("Cooked").skills("Cooking")
            .countMessage("Cooked", true, success)
            .countMessage("Burnt", true, burn)
            .build();
    }

    /**
     * Herbiboar: present while RuneLite HerbiboarPlugin's "started" varbit (VarbitID.HUNTING_TRAILS_USED_FOSSIL) is
     * above 0, not by region, so birdhouses and other Fossil Island Hunter XP are never taken. A harvest is LootTracker's
     * HERBIBOAR_LOOTED_MESSAGE.
     */
    public static RuleAdapter herbiboar() {
        return RuleAdapter.builder("herbiboar", "Herbiboar").icon(21511 /* HUNTGUIDE_HERBIBOAR */).unit("Harvests")
            .skills("Hunter", "Herblore")
            .presentWhileVar(false, 1, Integer.MAX_VALUE, 5767)
            .countMessage("Harvests", true, "You harvest herbs from the herbiboar, whereupon it escapes\\.")
            .pet(21509, "Herbi")                          // HERBIBOARPET
            .build();
    }

    /**
     * Pickpocketing: RuneLite LootTrackerPlugin PICKPOCKET_REGEX, "You pick (the )?(?<target>.+)'s? pocket.*". Only a
     * success message counts a pickpocket. Gem stall steals use the recognised interaction and its XP.
     */
    public static RuleAdapter thieving() {
        return RuleAdapter.builder("thieving", "Thieving").icon(22521 /* PICKPOCKET_COIN_POUCH_CITIZEN */).unit("Pickpockets")
            .skills("Thieving")
            .countMessage("Pickpockets", true, "You pick (the )?.+'s? pocket.*")
            .countGemStall("Gem stall steals")
            .pet(20663, "Rocky")                          // SKILLPETTHIEVING
            .rare(24777, "Blood shard")                   // BLOOD_SHARD (vyres)
            .build();
    }

    public static final int GEM_STALL_XP = 408;
    public static final int THIEVING_CLICK_TICKS = 6;

    /**
     * Agility courses: AgilityPlugin's Courses table (region id and course-end tiles). A lap is Agility XP gained on
     * a course-end tile, RuneLite's own method. Colossal Wyrm courses have no end tile in that table and are left out.
     */
    public static RuleAdapter agility() {
        RuleAdapter.Builder b = RuleAdapter.builder("agility", "Agility").icon(11849 /* GRACE */).unit("Laps").skills("Agility")
            .tileRegions(9781, 6200, 12338, 13105, 13356, 12853, 10559, 10039, 13878, 11050, 5944, 12084, 11837, 14234,
                10806, 13358, 10553, 12895, 10547)
            .countItem(11849, "Marks of grace")
            .pet(20659, "Giant squirrel");     // SKILLPETAGILITY
        int[][] ends = {
            {2484, 3437, 0}, {2487, 3437, 0},                                   // GNOME
            {1554, 3640, 0}, {3103, 3261, 0}, {3299, 3194, 0}, {3364, 2830, 0}, // SHAYZIEN_BASIC, DRAYNOR, AL_KHARID, PYRAMID
            {3236, 3417, 0}, {2652, 4039, 1}, {2543, 3553, 0}, {3510, 3485, 0}, // VARROCK, PENGUIN, BARBARIAN, CANIFIS
            {2770, 2747, 0}, {1522, 3625, 0},                                   // APE_ATOLL, SHAYZIEN_ADVANCED
            {3029, 3332, 0}, {3029, 3333, 0}, {3029, 3334, 0}, {3029, 3335, 0}, // FALADOR
            {2993, 3933, 0}, {2994, 3933, 0}, {2995, 3933, 0},                  // WILDERNESS
            {3528, 9873, 0}, {2704, 3464, 0}, {3363, 2998, 0}, {2653, 3676, 0}, // WEREWOLF, SEERS, POLLNIVNEACH, RELLEKA
            {3240, 6109, 0}, {2668, 3297, 0}};                                  // PRIFDDINAS, ARDOUGNE
        for (int[] t : ends) b.lapTile(t[0], t[1], t[2]);
        return b.build();
    }

    /** NightmareZonePlugin: map region 9033 above plane 0; VarbitID.NZONE_CURRENTPOINTS. */
    public static RuleAdapter nightmareZone() {
        return RuleAdapter.builder("nmz", "Nightmare Zone").icon(11733 /* NZONE1DOSEOVERLOADPOTION */).unit("Points")
            .skills("Attack", "Strength", "Defence", "Ranged", "Magic", "Hitpoints")
            .mapRegions(9033).minPlane(1)
            .readVar(false, 3949, "NMZ points")
            .build();
    }

    /** MotherlodePlugin: MLM_REGIONS; VarbitID.MOTHERLODE_SACK_TRANSMIT; ItemID.PAYDIRT and the ores the sack gives. */
    public static RuleAdapter motherlode(Set<Integer> miningAnimations) {
        return RuleAdapter.builder("motherlode", "Motherlode Mine").icon(12011 /* PAYDIRT */).unit("Pay-dirt").skills("Mining")
            .mapRegions(14679, 14680, 14681, 14935, 14936, 14937, 15191, 15192, 15193)
            .keepAlive(miningAnimations)
            .countItem(12011, "Pay-dirt")
            .countItem(12012, "Golden nuggets")
            .countItem(453, "Coal").countItem(444, "Gold ore").countItem(447, "Mithril ore")
            .countItem(449, "Adamantite ore").countItem(451, "Runite ore")
            .readVar(false, 5558, "Pay-dirt in sack")
            .pet(13321, "Rock golem")         // SKILLPETMINING
            .rare(23442, "Clue geode (beginner)").rare(20358, "Clue geode (easy)").rare(20360, "Clue geode (medium)")
            .rare(20362, "Clue geode (hard)").rare(20364, "Clue geode (elite)")
            .build();
    }

    /**
     * Slayer: the game's task counter (VarPlayerID.SLAYER_COUNT, SLAYER_COUNT_ORIGINAL, as TPT's SlayerTaskReader
     * reads them). Each fall of 1-3 is that many kills; a larger fall is a cancelled or replaced task.
     * Only Slayer XP belongs to the activity; combat XP is shown as other, because no signal ties it to the task.
     */
    public static RuleAdapter slayer() {
        return RuleAdapter.builder("slayer", "Slayer task").icon(4155 /* SLAYER_GEM */).unit("Kills").skills("Slayer")
            .countVarFall(true, 394, "Task kills", 3)
            .readVar(true, 394, "Task left")
            .readVar(true, 4258, "Task size")
            .readVar(false, 4068, "Slayer points")       // VarbitID.SLAYER_POINTS
            .readVar(false, 4069, "Task streak")         // VarbitID.SLAYER_TASKS_COMPLETED
            .acceptsLoot()
            .rare(23083, "Brimstone key")                // KONAR_KEY
            .rare(23490, "Larran's key")                 // SLAYER_WILDERNESS_KEY
            .rare(19677, "Ancient shard")                // CATA_SHARD
            .rare(19679, "Dark totem base").rare(19681, "Dark totem middle").rare(19683, "Dark totem top") // CATA_TOTEM1-3
            .build();
    }

    /**
     * Mahogany Homes (Plugin Hub mahogany-homes 7ec419e): completion and assignment messages; hotspot varbits
     * VarbitID.CON_CONTRACT_HOTSPOT_1..7_DISPLAY hold 1-8 while a contract is in progress (HYPOTHESIS: needs a native
     * check that they are 0 otherwise).
     */
    public static RuleAdapter mahoganyHomes() {
        return RuleAdapter.builder("mahogany-homes", "Mahogany Homes").icon(8778 /* PLANK_OAK */).unit("Contracts")
            .skills("Construction")
            .countMessage("Contracts done", true, "You have completed [\\d,]* contracts with a total of [\\d,]* points?\\.")
            .countMessage("Contracts taken", true, "(\\w*) Contract: Go see [\\w\\s,-]*\\.")
            .readMessage("Contracts (all time)", "You have completed ([\\d,]*) contracts with a total of [\\d,]* points?\\.")
            .presentWhileVar(false, 1, 8, 10554, 10555, 10556, 10557, 10558, 10559, 10560)
            .logCounts("Contracts done")
            .build();
    }

    /**
     * Guardians of the Rift. Region 14484 (RuneLite LootTrackerPlugin GUARDIANS_OF_THE_RIFT_REGION; GOTR Helper
     * MINIGAME_MAIN_REGION, cdee9d0). A finished game is the "Total elemental energy ... Total catalytic energy"
     * reward message (GOTR Helper REWARD_POINT_REGEX). Rares: OSRS Wiki "Rewards Guardian" rare and tertiary tables.
     */
    public static RuleAdapter guardiansOfTheRift() {
        return RuleAdapter.builder("gotr", "Guardians of the Rift").icon(26879 /* GOTR_GUARDIAN_ESSENCE */).unit("Games")
            .skills("Runecraft", "Mining", "Crafting")
            .mapRegions(14484)
            .countMessage("Games completed", true, ".*Total elemental energy:.*Total catalytic energy:.*")
            .readMessage("Elemental energy", ".*Total elemental energy: ?([\\d,]+).*")
            .readMessage("Catalytic energy", ".*Total catalytic energy: ?([\\d,]+).*")
            .logCounts("Games completed")
            .pet(26901, "Abyssal protector")             // ABYSSALPET (tertiary 1/4,000)
            .rare(26813, "Abyssal needle")               // ABYSSAL_NEEDLE
            .rare(26822, "Abyssal lantern")              // ABYSSAL_LANTERN
            .rare(26811, "Abyssal red dye").rare(26807, "Abyssal green dye").rare(26809, "Abyssal blue dye")
            .build();
    }

    /**
     * Hallowed Sepulchre floors (hallowed-sepulchre-tracker 2455328 SEPULCHRE_REGIONS, lobby 9565 left out; it checks
     * client.getMapRegions(), as TPT's Place does). Floor completion message as that plugin pins it:
     * "You have completed Floor 4 of the Hallowed Sepulchre! Total completions: 113." Rares: Wiki collection log names.
     */
    public static RuleAdapter hallowedSepulchre() {
        return RuleAdapter.builder("sepulchre", "Hallowed Sepulchre").icon(24711 /* HALLOWED_MARK */).unit("Floors")
            .skills("Agility", "Thieving")
            .mapRegions(9309, 8797, 9052, 9054, 9053, 9310, 10077, 9311, 9567, 9563, 9823, 10079, 10075, 10335, 10591)
            .countMessage("Floors completed", true, "You have completed Floor \\d of the Hallowed Sepulchre!.*")
            .readMessage("Floors (all time)", "You have completed Floor \\d of the Hallowed Sepulchre! Total completions: ([\\d,]+)\\.?")
            .countItem(24711, "Hallowed marks")
            .logCounts("Floors completed")
            .rare(24735, "Ring of endurance (uncharged)")   // RING_OF_ENDURANCE_UNCHARGED
            .rare(24740, "Strange old lockpick (full)")     // STRANGE_OLD_LOCKPICK_FULL
            .rare(24729, "Dark dye").rare(24733, "Dark acorn")
            .rare(24763, "Mysterious page (1st floor)").rare(24765, "Mysterious page (2nd floor)")
            .rare(24767, "Mysterious page (3rd floor)").rare(24769, "Mysterious page (4th floor)")
            .rare(24771, "Mysterious page (5th floor)")
            .build();
    }

    /**
     * Pyramid Plunder: RuneLite PyramidPlunderPlugin's own test, region 7749 and VarbitID.NTK_PLAYER_TIMER_COUNT above 0;
     * VarbitID.NTK_ROOM_NUMBER. Artefacts (ItemID.NTK_*) count only while in a game. Sceptre message as
     * pyramid-plunder-counter 909f38c pins it ("You have found the Pharaoh's Sceptre.").
     */
    public static RuleAdapter pyramidPlunder() {
        return RuleAdapter.builder("pyramid-plunder", "Pyramid Plunder").icon(9028 /* NTK_SCARAB_GOLD */).unit("Artefacts")
            .skills("Thieving")
            .tileRegions(7749)
            .presentWhileVar(false, 1, Integer.MAX_VALUE, 2375)
            .readVar(false, 2377, "Room")
            .countMessage("Sceptres", true, ".*You have found the Pharaoh's Sceptre\\..*")
            .countItem(9032, "Pottery scarabs").countItem(9036, "Pottery statuettes").countItem(9026, "Ivory combs")
            .countItem(9030, "Stone scarabs").countItem(9042, "Stone seals").countItem(9038, "Stone statuettes")
            .countItem(9028, "Gold scarabs").countItem(9040, "Gold seals").countItem(9034, "Gold statuettes")
            .logCounts("Sceptres")
            .pet(20663, "Rocky")                          // SKILLPETTHIEVING
            .rare(26945, "Pharaoh's sceptre")             // PHARAOHS_SCEPTRE
            .build();
    }

    /**
     * Barbarian Assault: the "---- Wave: N ----" game message each wave starts with (RuneLite BarbarianAssaultPlugin;
     * Barbarians-Assault-Personal-Bests d4181ae reads the number from it). Waves are counted as played, not won.
     */
    public static RuleAdapter barbarianAssault() {
        return RuleAdapter.builder("barbarian-assault", "Barbarian Assault").icon(10551 /* BARBASSAULT_PENANCE_FIGHTER_TORSO */)
            .unit("Waves")
            // No place rule: only XP landing with a wave message counts here, so combat elsewhere is never taken.
            .skills("Attack", "Strength", "Defence", "Ranged", "Magic", "Hitpoints")
            .countMessage("Waves played", true, "---- Wave: \\d+ ----")
            .readMessage("Wave", "---- Wave: (\\d+) ----")
            .pet(12703, "Pet penance queen")              // PENANCEPET
            .build();
    }

    /**
     * Wintertodt: RuneLite WintertodtPlugin region 6462 (the player's tile), its pinned fletch/light/fix messages, and
     * the kill-count message RuneLite's ChatCommandsPluginTest pins. Points live only in widget text that has not been
     * checked in game, so they are not shown.
     */
    public static RuleAdapter wintertodt() {
        return RuleAdapter.builder("wintertodt", "Wintertodt").icon(20695 /* WINT_BRUMA_ROOT */).unit("Rounds")
            .skills("Firemaking", "Woodcutting", "Fletching", "Construction")
            .tileRegions(6462)
            .countMessage("Rounds won", true, "Your subdued Wintertodt count is: [\\d,]+\\.")
            .readMessage("Wintertodt KC", "Your subdued Wintertodt count is: ([\\d,]+)\\.")
            .countMessage("Roots fletched", true, "You carefully fletch the root.*")
            .countMessage("Braziers lit", true, "You light the brazier.*")
            .countMessage("Braziers fixed", true, "You fix the brazier.*")
            .countItem(20695, "Bruma roots")             // WINT_BRUMA_ROOT
            .logCounts("Rounds won")
            .pet(20693, "Phoenix")                       // PHOENIXPET
            .rare(20716, "Tome of fire")                 // TOME_OF_FIRE_UNCHARGED
            .rare(20708, "Pyromancer hood").rare(20704, "Pyromancer garb").rare(20706, "Pyromancer robe") // PYROMANCER_*
            .rare(20710, "Pyromancer boots").rare(20712, "Warm gloves")
            .rare(20720, "Bruma torch")                  // WINT_TORCH
            .rare(6739, "Dragon axe")                    // DRAGON_AXE
            .build();
    }

    /**
     * Tempoross (Research 01): map region 12076; RuneLite-pinned "Subdued in" and kill-count messages;
     * VarbitID.TEMPOROSS_CURRENT_POINTS and TEMPOROSS_REWARDPERMITS (stored permits, not this round's).
     */
    public static RuleAdapter tempoross(Set<Integer> fishingAnimations) {
        return RuleAdapter.builder("tempoross", "Tempoross").icon(25564 /* TEMPOROSS_RAW_HARPOONFISH */).unit("Rounds")
            .skills("Fishing", "Cooking", "Construction")
            .mapRegions(12076)
            .keepAlive(fishingAnimations)
            .countMessage("Rounds won", true, "Subdued in .*")
            .readMessage("Tempoross KC", "Your Tempoross kill count is: ([\\d,]+)\\.")
            .readVar(false, 11897, "Points")
            .readVar(false, 11936, "Permits stored")
            .logCounts("Rounds won")
            .pet(25602, "Tiny tempor")                   // TEMPOROSSPET
            // Reward pool unique table (OSRS Wiki "Reward pool", checked 2026-11-15). The tome drops empty; the
            // Spirit angler outfit is bought with permits, not dropped, so it is not a rare.
            .rare(21028, "Dragon harpoon")               // DRAGON_HARPOON
            .rare(25576, "Tome of water (empty)")        // TOME_OF_WATER_UNCHARGED
            .rare(25559, "Big harpoonfish")              // POH_TROPHYDROP_HARPOONFISH
            .rare(25582, "Fish barrel")                  // FISH_BARREL_CLOSED
            .rare(25580, "Tackle box")                   // TACKLE_BOX
            .rare(25578, "Soaked page")                  // SOAKED_PAGE
            .build();
    }
}
