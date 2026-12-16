package gg.feral.burrow.inventory;

import java.util.*;

/**
 * TPT-INVENTORY-W01: reviewed supply facts used by the bank-aware inventory planner. Pure Java, no RuneLite calls.
 *
 * <p>Every family records the OSRS Wiki page it was checked against (consulted 2026-11-06). Item IDs marked
 * {@code verifiedId=true} were matched against the bundled build201-item-ids.tsv or the Wiki item page; the
 * remaining IDs are carried over from existing project code ({@code DoseFamilies}, {@code RexTripSupplies}).
 *
 * <p>Families are deliberately separate: a shark and a monkfish, or a prayer potion and a super restore, are
 * different supplies. The planner may pack one in place of another only through an explicit {@link SupplyNeed}
 * alternative list, and must then explain the difference using {@link Family#effect()}.
 */
public final class SupplyCatalog {
    private SupplyCatalog() {}
    public static final String CONSULTED="2026-11-06";
    public static final String WIKI="https://oldschool.runescape.wiki/w/";

    public enum Role {
        ACCESS("Access / route"), TELEPORT("Teleport"), SWITCH("Equipment switch"), RUNES("Runes"),
        AMMO("Ammunition"), CHARGES("Weapon charges"), ANTIPOISON("Antipoison / protection"),
        ANTIFIRE("Dragonfire protection"),
        PRAYER("Prayer restoration"), BOOST("Combat boost"), FOOD("Food"), UTILITY("Utility");
        public final String label;
        Role(String label) { this.label=label; }
    }

    /** One physical item. {@code doses} is 0 for non-potions. {@code heal} is a fixed per-item heal or -1 when variable. */
    public static final class Item {
	private final int id;
	private final String name;
	private final boolean stackable;
	private final int doses;
	private final int heal;
	private final boolean verifiedId;
	public Item(int id, String name, boolean stackable, int doses, int heal, boolean verifiedId) {
		this.id = id;
		this.name = name;
		this.stackable = stackable;
		this.doses = doses;
		this.heal = heal;
		this.verifiedId = verifiedId;
	}
	public int id() { return id; }
	public String name() { return name; }
	public boolean stackable() { return stackable; }
	public int doses() { return doses; }
	public int heal() { return heal; }
	public boolean verifiedId() { return verifiedId; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Item)) return false;
		Item o = (Item) other;
		return id == o.id && java.util.Objects.equals(name, o.name) && stackable == o.stackable && doses == o.doses && heal == o.heal && verifiedId == o.verifiedId;
	}
	@Override public int hashCode() { return java.util.Objects.hash(id, name, stackable, doses, heal, verifiedId); }
	@Override public String toString() { return "Item[" + "id=" + id + ", " + "name=" + name + ", " + "stackable=" + stackable + ", " + "doses=" + doses + ", " + "heal=" + heal + ", " + "verifiedId=" + verifiedId + "]"; }
}

    /**
     * A family of interchangeable IDs of the SAME supply (only potion doses of one potion share a family).
     * Items are ordered best-first (4-dose first).
     */
    /**
     * {@code potency} weighs one dose against other families of the same role when the planner ranks potions
     * (W02): poison-protection minutes per dose for antipoisons, 1.0 otherwise. It never makes two supplies equivalent;
     * the plan still names the difference.
     */
    public static final class Family {
	private final String key;
	private final String name;
	private final Role role;
	private final List<Item> items;
	private final String effect;
	private final String source;
	private final double potency;
	public String key() { return key; }
	public String name() { return name; }
	public Role role() { return role; }
	public List<Item> items() { return items; }
	public String effect() { return effect; }
	public String source() { return source; }
	public double potency() { return potency; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Family)) return false;
		Family o = (Family) other;
		return java.util.Objects.equals(key, o.key) && java.util.Objects.equals(name, o.name) && java.util.Objects.equals(role, o.role) && java.util.Objects.equals(items, o.items) && java.util.Objects.equals(effect, o.effect) && java.util.Objects.equals(source, o.source) && Double.compare(potency, o.potency) == 0;
	}
	@Override public int hashCode() { return java.util.Objects.hash(key, name, role, items, effect, source, potency); }
	@Override public String toString() { return "Family[" + "key=" + key + ", " + "name=" + name + ", " + "role=" + role + ", " + "items=" + items + ", " + "effect=" + effect + ", " + "source=" + source + ", " + "potency=" + potency + "]"; }

        public Family(String key, String name, Role role, List<Item> items, String effect, String source, double potency) { items=List.copyOf(items);
		this.key = key;
		this.name = name;
		this.role = role;
		this.items = items;
		this.effect = effect;
		this.source = source;
		this.potency = potency;
	}
        public Family(String key, String name, Role role, List<Item> items, String effect, String source) {
            this(key,name,role,items,effect,source,1.0);
        }
        public boolean potion() { return items.get(0).doses()>0; }
        public Item primary() { return items.get(0); }
        public boolean contains(int id) { return items.stream().anyMatch(i->i.id()==id); }
    }

    private static final Map<String,Family> FAMILIES=new LinkedHashMap<>();
    private static final Map<Integer,Family> BY_ID=new HashMap<>();

    private static Family add(Family f) {
        if(FAMILIES.put(f.key(),f)!=null) throw new IllegalStateException("duplicate family "+f.key());
        for(Item i:f.items()) if(BY_ID.put(i.id(),f)!=null) throw new IllegalStateException("duplicate id "+i.id());
        return f;
    }
    private static Family food(String key,int id,String name,int heal,boolean verified,String extra) {
        return add(new Family(key,name,Role.FOOD,List.of(new Item(id,name,false,0,heal,verified)),
            (heal>0?"Heals "+heal+" Hitpoints per item":"Variable healing")+(extra==null?"":"; "+extra),WIKI+"Food"));
    }
    private static Family potion(String key,String name,Role role,int[] ids,boolean verified,String effect,String page) {
        return potion(key,name,role,ids,verified,effect,page,1.0);
    }
    private static Family potion(String key,String name,Role role,int[] ids,boolean verified,String effect,String page,double potency) {
        List<Item> items=new ArrayList<>();
        for(int i=0;i<ids.length;i++) items.add(new Item(ids[i],name+"("+(4-i)+")",false,4-i,-1,verified));
        return add(new Family(key,name,role,items,effect,WIKI+page,potency));
    }
    private static Family single(String key,int id,String name,Role role,boolean stackable,boolean verified,String effect,String page) {
        return add(new Family(key,name,role,List.of(new Item(id,name,stackable,0,-1,verified)),effect,WIKI+page));
    }

    // Food (Wiki Food page, Popular foods table).
    public static final Family SHARK=food("shark",385,"Shark",20,true,null);
    public static final Family MANTA_RAY=food("manta",391,"Manta ray",22,true,null);
    public static final Family ANGLERFISH=food("anglerfish",13441,"Anglerfish",-1,true,"heals 3-22 depending on Hitpoints level and can overheal");
    public static final Family KARAMBWAN=food("karambwan",3144,"Cooked karambwan",18,true,"can be combo-eaten");
    public static final Family MONKFISH=food("monkfish",7946,"Monkfish",16,false,null);
    public static final Family SWORDFISH=food("swordfish",373,"Swordfish",14,false,null);
    public static final Family LOBSTER=food("lobster",379,"Lobster",12,true,null);
    // TPT-INVENTORY-W07: more owned food so a missing Wiki fish can be replaced by what the bank holds.
    public static final Family DARK_CRAB=food("darkcrab",11936,"Dark crab",22,true,null);
    public static final Family TUNA_POTATO=food("tunapotato",7060,"Tuna potato",22,false,null);
    public static final Family SEA_TURTLE=food("seaturtle",397,"Sea turtle",21,false,null);
    public static final Family BASS=food("bass",365,"Bass",13,false,null);
    // TPT-INVENTORY-W08: foods the Wiki plans name (IDs taken from those plans; heals from the Wiki item pages).
    public static final Family MARLIN=food("marlin",32352,"Marlin",24,true,null);
    public static final Family GIANT_KRILL=food("giantkrill",32312,"Giant krill",17,true,null);
    public static final Family MOONLIGHT_ANTELOPE=food("moonlightantelope",29143,"Cooked moonlight antelope",26,true,
        "14 immediately and 12 after 7 ticks");
    public static final Family SUMMER_PIE=food("summerpie",7218,"Summer pie",22,true,"two bites of 11; boosts Agility");
    public static final Family TROUT=food("trout",333,"Trout",7,true,null);
    /**
     * Consumables a free-to-play boss may pack. Strength potion and antipoison are marked F2P in the FINAL-06
     * use notes. Trout, swordfish and lobster are the F2P foods in this catalogue. Everything else in the food,
     * prayer, antifire, antipoison and boost roles is members-only.
     */
    private static final Set<String> FREE_TO_PLAY_KEYS=Set.of("trout","swordfish","lobster","strength","antipoison","energy");
    public static boolean freeToPlay(int id) {
        return family(id).map(f->FREE_TO_PLAY_KEYS.contains(f.key())).orElse(false);
    }
    /** A catalogue consumable that cannot be used on a free-to-play world. Runes and route items are not this. */
    public static boolean membersConsumable(int id) {
        Family f=family(id).orElse(null);
        if(f==null) return false;
        Role role=f.role();
        if(role!=Role.FOOD && role!=Role.PRAYER && role!=Role.ANTIFIRE && role!=Role.ANTIPOISON && role!=Role.BOOST && energyPerDose(f)==0)
            return false;
        return !freeToPlay(id);
    }
    public static final Family SARADOMIN_BREW=potion("brew","Saradomin brew",Role.FOOD,new int[]{6685,6687,6689,6691},true,
        "Heals floor(HP x 15/100)+2 per dose; lowers Attack, Strength, Magic and Ranged; raises Defence","Saradomin_brew");

    // Prayer restoration.
    public static final Family PRAYER_POTION=potion("prayer","Prayer potion",Role.PRAYER,new int[]{2434,139,141,143},true,
        "Restores 7 + 25% of Prayer level per dose","Prayer_potion");
    public static final Family SUPER_RESTORE=potion("restore","Super restore",Role.PRAYER,new int[]{3024,3026,3028,3030},true,
        "Restores 8 + 25% of Prayer level per dose (1 more than a prayer potion) and other lowered stats except Hitpoints","Super_restore");

    // Poison protection (durations from each Wiki page).
    public static final Family ANTIDOTE_PP=potion("antidote++","Antidote++",Role.ANTIPOISON,new int[]{5952,5954,5956,5958},true,
        "Poison immunity 12 minutes; venom immunity 18-36 seconds","Antidote%2B%2B",12.0);
    public static final Family ANTI_VENOM=potion("antivenom","Anti-venom",Role.ANTIPOISON,new int[]{12905,12907,12909,12911},true,
        "Poison immunity 12 minutes; venom immunity 36-54 seconds","Anti-venom",12.0);
    public static final Family ANTIDOTE_P=potion("antidote+","Antidote+",Role.ANTIPOISON,new int[]{5943,5945,5947,5949},true,
        "Poison immunity 9 minutes","Antidote%2B",9.0);
    public static final Family SUPERANTIPOISON=potion("superantipoison","Superantipoison",Role.ANTIPOISON,new int[]{2448,181,183,185},true,
        "Poison immunity 6 minutes","Superantipoison",6.0);
    public static final Family ANTIPOISON=potion("antipoison","Antipoison",Role.ANTIPOISON,new int[]{2446,175,177,179},true,
        "Poison immunity 90 seconds","Antipoison",1.5);

    public static final Family EXT_ANTI_VENOM_PLUS=potion("extantivenom+","Extended anti-venom+",Role.ANTIPOISON,new int[]{29824,29827,29830,29833},true,
        "Poison immunity 15 minutes; venom immunity 6 minutes","Extended_anti-venom%2B",15.5);
    public static final Family ANTI_VENOM_PLUS=potion("antivenom+","Anti-venom+",Role.ANTIPOISON,new int[]{12913,12915,12917,12919},false,
        "Poison immunity 15 minutes; venom immunity 3 minutes","Anti-venom%2B",15.0);

    public static final Family ARAXYTE_VENOM_SAC=single("araxytevenomsac",29784,"Araxyte venom sac",
        Role.ANTIPOISON,true,true,"Each sac cures venom and poison, grants 0–18 seconds of venom immunity "
        +"and 11.7 minutes of poison immunity, and deals 4 damage that can kill you. Eating delays attacks.",
        "Araxyte_venom_sac");

    // Dragonfire protection (TPT-INVENTORY-W07). IDs carried from the Wiki plans where seen, the rest by dose order.
    public static final Family EXT_SUPER_ANTIFIRE=potion("extsuperantifire","Extended super antifire",Role.ANTIFIRE,new int[]{22209,22212,22215,22218},false,
        "Full dragonfire immunity for 6 minutes","Extended_super_antifire",4.0);
    public static final Family SUPER_ANTIFIRE=potion("superantifire","Super antifire potion",Role.ANTIFIRE,new int[]{21978,21981,21984,21987},false,
        "Full dragonfire immunity for 3 minutes","Super_antifire_potion",3.0);
    public static final Family EXT_ANTIFIRE=potion("extantifire","Extended antifire",Role.ANTIFIRE,new int[]{11951,11953,11955,11957},false,
        "Partial dragonfire protection for 12 minutes","Extended_antifire",2.0);
    public static final Family ANTIFIRE=potion("antifire","Antifire potion",Role.ANTIFIRE,new int[]{2452,2454,2456,2458},false,
        "Partial dragonfire protection for 6 minutes","Antifire_potion",1.0);

    // Boosts.
    public static final Family SUPER_COMBAT=potion("supercombat","Super combat potion",Role.BOOST,new int[]{12695,12697,12699,12701},false,
        "Boosts Attack, Strength and Defence","Super_combat_potion");
    public static final Family RANGING=potion("ranging","Ranging potion",Role.BOOST,new int[]{2444,169,171,173},false,
        "Boosts Ranged","Ranging_potion");
    public static final Family BASTION=potion("bastion","Bastion potion",Role.BOOST,new int[]{22461,22464,22467,22470},true,
        "Boosts Ranged by 4 + 10% and Defence by 5 + 15%","Bastion_potion");
    public static final Family MAGIC_POTION=potion("magic","Magic potion",Role.BOOST,new int[]{3040,3042,3044,3046},true,
        "Boosts Magic by 4","Magic_potion");
    // TPT-INVENTORY-W07: divine and single-skill boosts seen in the Wiki plans.
    public static final Family DIVINE_SUPER_COMBAT=potion("divinesupercombat","Divine super combat potion",Role.BOOST,new int[]{23685,23688,23691,23694},false,
        "Boosts Attack, Strength and Defence with no drop for 5 minutes; costs 10 Hitpoints","Divine_super_combat_potion");
    public static final Family STRENGTH_POTION=potion("strength","Strength potion",Role.BOOST,new int[]{113,115,117,119},false,
        "Boosts Strength","Strength_potion");
    public static final Family SUPER_ATTACK=potion("superattack","Super attack",Role.BOOST,new int[]{2436,145,147,149},false,
        "Boosts Attack","Super_attack");
    public static final Family SUPER_STRENGTH=potion("superstrength","Super strength",Role.BOOST,new int[]{2440,157,159,161},false,
        "Boosts Strength","Super_strength");
    public static final Family SUPER_DEFENCE=potion("superdefence","Super defence",Role.BOOST,new int[]{2442,163,165,167},false,
        "Boosts Defence","Super_defence");
    public static final Family DIVINE_RANGING=potion("divineranging","Divine ranging potion",Role.BOOST,new int[]{23733,23736,23739,23742},false,
        "Boosts Ranged with no drop for 5 minutes; costs 10 Hitpoints","Divine_ranging_potion");
    public static final Family DIVINE_BASTION=potion("divinebastion","Divine bastion potion",Role.BOOST,new int[]{24635,24638,24641,24644},false,
        "Boosts Ranged and Defence with no drop for 5 minutes; costs 10 Hitpoints","Divine_bastion_potion");
    public static final Family DIVINE_MAGIC=potion("divinemagic","Divine magic potion",Role.BOOST,new int[]{23745,23748,23751,23754},false,
        "Boosts Magic with no drop for 5 minutes; costs 10 Hitpoints","Divine_magic_potion");
    public static final Family STAMINA=potion("stamina","Stamina potion",Role.UTILITY,new int[]{12625,12627,12629,12631},true,
        "Restores 20 run energy and reduces depletion by 70% for two minutes per dose","Stamina_potion");
    public static final Family EXTENDED_STAMINA=potion("extendedstamina","Extended stamina potion",Role.UTILITY,
        new int[]{31638,31641,31644,31647},true,
        "Restores 40 run energy and reduces depletion by 70% for four minutes per dose","Extended_stamina_potion");
    public static final Family ENERGY=potion("energy","Energy potion",Role.UTILITY,new int[]{3008,3010,3012,3014},true,
        "Restores 15 run energy per dose","Energy_potion");
    public static final Family SUPER_ENERGY=potion("superenergy","Super energy",Role.UTILITY,new int[]{3016,3018,3020,3022},true,
        "Restores 20 run energy per dose","Super_energy");
    public static final Family GUTHIX_REST=potion("guthixrest","Guthix rest",Role.UTILITY,new int[]{4417,4419,4421,4423},true,
        "Each dose heals 5 HP without attack delay (can be combined with food), restores 5 run energy, and downgrades venom to poison or reduces poison damage by 1","Guthix_rest");

    public static int energyPerDose(Family family) {
        if (family == EXTENDED_STAMINA) return 40;
        if (family == STAMINA || family == SUPER_ENERGY) return 20;
        if (family == ENERGY) return 15;
        return family == GUTHIX_REST ? 5 : 0;
    }

    public static int drainReductionMinutesPerDose(Family family) {
        if (family == EXTENDED_STAMINA) return 4;
        return family == STAMINA ? 2 : 0;
    }

    // Rune pouches (W08): the divine pouch holds four rune types, the regular one three.
    public static final Family RUNE_POUCH=single("runepouch",12791,"Rune pouch",Role.UTILITY,false,true,
        "Holds three rune types","Rune_pouch");
    public static final Family DIVINE_RUNE_POUCH=single("divinerunepouch",27281,"Divine rune pouch",Role.UTILITY,false,true,
        "Holds four rune types","Divine_rune_pouch");

    // Teleports, access and route items.
    public static final Family TELEPORT_HOUSE=single("house_tab",8013,"Teleport to house (tablet)",Role.TELEPORT,true,true,
        "One-click escape to your house","Teleport_to_house_(tablet)");
    public static final Family TROLLHEIM_TELE=single("trollheim_tab",11747,"Trollheim teleport",Role.TELEPORT,true,true,
        "Travel to Trollheim for the God Wars Dungeon","Trollheim_teleport_(tablet)");
    public static final Family ROPE=single("rope",954,"Rope",Role.ACCESS,false,false,
        "Needed once to enter the God Wars Dungeon the first time","Rope");
    public static final Family HAMMER=single("hammer",2347,"Hammer",Role.ACCESS,false,false,
        "Bangs the Bandos Stronghold door unless a Dragon warhammer or Elder maul is used","Hammer");
    public static final Family MITH_GRAPPLE=single("grapple",9419,"Mith grapple",Role.ACCESS,false,true,
        "With any crossbow, crosses to Kree'arra's lair","Mith_grapple");
    public static final Family ECUMENICAL_KEY=single("ecumenical",11942,"Ecumenical key",Role.ACCESS,false,true,
        "Enters a God Wars boss room without the kill count","Ecumenical_key");
    public static final Family PET_ROCK=single("pet_rock",3695,"Pet rock",Role.ACCESS,false,false,
        "Stands on the second Waterbirth door button when solo","Waterbirth_Island_Dungeon");
    public static final Family RUNE_THROWNAXE=single("rune_thrownaxe",805,"Rune thrownaxe",Role.ACCESS,true,true,
        "Chainhit special (40 Ranged) knocks down the Waterbirth door-supports when solo","Rune_thrownaxe");

    // Runes (stackable; quantities per trip are never assumed here).
    public static final Family FIRE_RUNE=single("fire",554,"Fire rune",Role.RUNES,true,false,"Rune","Fire_rune");
    public static final Family WATER_RUNE=single("water",555,"Water rune",Role.RUNES,true,false,"Rune","Water_rune");
    public static final Family AIR_RUNE=single("air",556,"Air rune",Role.RUNES,true,false,"Rune","Air_rune");
    public static final Family EARTH_RUNE=single("earth",557,"Earth rune",Role.RUNES,true,false,"Rune","Earth_rune");
    public static final Family CHAOS_RUNE=single("chaos",562,"Chaos rune",Role.RUNES,true,false,"Rune","Chaos_rune");
    public static final Family DEATH_RUNE=single("death",560,"Death rune",Role.RUNES,true,false,"Rune","Death_rune");
    public static final Family BLOOD_RUNE=single("blood",565,"Blood rune",Role.RUNES,true,false,"Rune","Blood_rune");
    public static final Family SOUL_RUNE=single("soul",566,"Soul rune",Role.RUNES,true,false,"Rune","Soul_rune");
    public static final Family MIND_RUNE=single("mind",558,"Mind rune",Role.RUNES,true,true,"Rune","Mind_rune");
    public static final Family BODY_RUNE=single("body",559,"Body rune",Role.RUNES,true,false,"Rune","Body_rune");
    public static final Family COSMIC_RUNE=single("cosmic",564,"Cosmic rune",Role.RUNES,true,false,"Rune","Cosmic_rune");
    public static final Family NATURE_RUNE=single("nature",561,"Nature rune",Role.RUNES,true,true,"Rune","Nature_rune");
    public static final Family LAW_RUNE=single("law",563,"Law rune",Role.RUNES,true,true,"Rune","Law_rune");
    public static final Family ASTRAL_RUNE=single("astral",9075,"Astral rune",Role.RUNES,true,false,"Rune","Astral_rune");
    public static final Family WRATH_RUNE=single("wrath",21880,"Wrath rune",Role.RUNES,true,false,"Rune","Wrath_rune");

    // Mission 04: stackable ammunition observed during boss combat. Exact item IDs only; unknown ammo stays untracked.
    public static final Family BRONZE_ARROW=single("bronarrow",882,"Bronze arrow",Role.AMMO,true,true,"Ammunition","Bronze_arrow");
    public static final Family IRON_ARROW=single("ironarrow",884,"Iron arrow",Role.AMMO,true,true,"Ammunition","Iron_arrow");
    public static final Family STEEL_ARROW=single("steelarrow",886,"Steel arrow",Role.AMMO,true,true,"Ammunition","Steel_arrow");
    public static final Family MITHRIL_ARROW=single("mitharrow",888,"Mithril arrow",Role.AMMO,true,true,"Ammunition","Mithril_arrow");
    public static final Family ADAMANT_ARROW=single("addyarrow",890,"Adamant arrow",Role.AMMO,true,true,"Ammunition","Adamant_arrow");
    public static final Family RUNE_ARROW=single("runearrow",892,"Rune arrow",Role.AMMO,true,true,"Ammunition","Rune_arrow");
    public static final Family AMETHYST_ARROW=single("amethystarrow",21326,"Amethyst arrow",Role.AMMO,true,true,"Ammunition","Amethyst_arrow");
    public static final Family DRAGON_ARROW=single("dragonarrow",11212,"Dragon arrow",Role.AMMO,true,true,"Ammunition","Dragon_arrow");
    public static final Family BRONZE_DART=single("bronzedart",806,"Bronze dart",Role.AMMO,true,true,"Ammunition","Bronze_dart");
    public static final Family IRON_DART=single("irondart",807,"Iron dart",Role.AMMO,true,true,"Ammunition","Iron_dart");
    public static final Family STEEL_DART=single("steeldart",808,"Steel dart",Role.AMMO,true,true,"Ammunition","Steel_dart");
    public static final Family MITHRIL_DART=single("mithdart",809,"Mithril dart",Role.AMMO,true,true,"Ammunition","Mithril_dart");
    public static final Family ADAMANT_DART=single("addydart",810,"Adamant dart",Role.AMMO,true,true,"Ammunition","Adamant_dart");
    public static final Family RUNE_DART=single("runedart",811,"Rune dart",Role.AMMO,true,true,"Ammunition","Rune_dart");
    public static final Family AMETHYST_DART=single("amethystdart",25849,"Amethyst dart",Role.AMMO,true,true,"Ammunition","Amethyst_dart");
    public static final Family DRAGON_DART=single("dragondart",11230,"Dragon dart",Role.AMMO,true,true,"Ammunition","Dragon_dart");
    public static final Family BRONZE_BOLT=single("bronbolt",877,"Bronze bolts",Role.AMMO,true,true,"Ammunition","Bronze_bolts");
    public static final Family IRON_BOLT=single("ironbolt",9140,"Iron bolts",Role.AMMO,true,true,"Ammunition","Iron_bolts");
    public static final Family STEEL_BOLT=single("steelbolt",9141,"Steel bolts",Role.AMMO,true,true,"Ammunition","Steel_bolts");
    public static final Family MITHRIL_BOLT=single("mithbolt",9142,"Mithril bolts",Role.AMMO,true,true,"Ammunition","Mithril_bolts");
    public static final Family ADAMANT_BOLT=single("addybolt",9143,"Adamant bolts",Role.AMMO,true,true,"Ammunition","Adamant_bolts");
    public static final Family RUNITE_BOLT=single("runebolt",9144,"Runite bolts",Role.AMMO,true,true,"Ammunition","Runite_bolts");
    public static final Family DRAGON_BOLT=single("dragonbolt",21905,"Dragon bolts",Role.AMMO,true,true,"Ammunition","Dragon_bolts");
    public static final Family DIAMOND_BOLT_E=single("diamondbolte",9243,"Diamond bolts (e)",Role.AMMO,true,true,"Ammunition","Diamond_bolts_(e)");
    public static final Family RUBY_BOLT_E=single("rubybolte",9242,"Ruby bolts (e)",Role.AMMO,true,true,"Ammunition","Ruby_bolts_(e)");
    public static final Family BROAD_BOLT=single("broadbolt",11875,"Broad bolts",Role.AMMO,true,true,"Ammunition","Broad_bolts");
    public static final Family BOLT_RACK=single("boltrack",4740,"Bolt rack",Role.AMMO,true,true,"Ammunition","Bolt_rack");

    /** IDs whose presence in the WORN setup satisfies a poison-protection need (Wiki DK strategy footnote). */
    // Only the verified base ID is listed; recoloured/charged variants are not assumed (open item for later waves).
    public static final Map<Integer,String> POISON_IMMUNE_WORN=Map.of(12931,"Serpentine helm");
    /** Weapons that can bang the Bandos Stronghold door instead of a hammer (Wiki Graardor strategy page). */
    public static final Map<Integer,String> DOOR_HAMMERS=Map.of(13576,"Dragon warhammer",21003,"Elder maul");

    /** Skills a boost family raises (A Attack, S Strength, D Defence, R Ranged, M Magic); empty for non-boosts. */
    public static Set<Character> boosts(Family f) {
        if(f==null || f.role()!=Role.BOOST) return Set.of();
        return gg.feral.burrow.Java11Compat.on(f.key(), __sel10 -> { switch (__sel10) {
case "supercombat": case "divinesupercombat": return Set.of('A','S','D');
case "strength": return Set.of('S');
case "superattack": return Set.of('A');
case "superstrength": return Set.of('S');
case "superdefence": return Set.of('D');
case "ranging": case "divineranging": return Set.of('R');
case "bastion": case "divinebastion": return Set.of('R','D');
case "magic": case "divinemagic": return Set.of('M');
default: return Set.of();
} });
    }

    public static Optional<Item> consumableReference(String name) {
        if(name==null)return Optional.empty();
        for(Family family:FAMILIES.values()) {
            if(!Set.of(Role.FOOD,Role.PRAYER,Role.BOOST,Role.ANTIFIRE,Role.ANTIPOISON).contains(family.role())
                && energyPerDose(family)==0)continue;
            if(family.name().equalsIgnoreCase(name))return Optional.of(family.primary());
            for(Item item:family.items())if(item.name().equalsIgnoreCase(name))return Optional.of(item);
        }
        return Optional.empty();
    }

    public static Optional<Family> family(int itemId) { return Optional.ofNullable(BY_ID.get(itemId)); }

    // BOSS-SUPPLY-TRACKING-01: Wilderness-only "blighted" supplies (usable only in the Wilderness, Wiki item pages,
    // IDs from RuneLite gameval). They are CONSUMPTION-ONLY: deliberately not registered in FAMILIES/BY_ID, so
    // Outfitter, Pre-Pot and inventory planning can never substitute them into a normal trip. Trackers, trip pricing
    // and debriefs read them through consumable(id).
    private static final Map<Integer,Family> WILDERNESS_ONLY=new HashMap<>();
    private static Family wilderness(Family f) {
        for(Item i:f.items()) if(BY_ID.containsKey(i.id()) || WILDERNESS_ONLY.put(i.id(),f)!=null) throw new IllegalStateException("duplicate id "+i.id());
        return f;
    }
    private static Family blightedPotion(String key,String name,Role role,int[] ids,String effect,String page) {
        List<Item> items=new ArrayList<>();
        for(int i=0;i<ids.length;i++) items.add(new Item(ids[i],name+"("+(4-i)+")",false,4-i,-1,true));
        return wilderness(new Family(key,name,role,items,effect+"; Wilderness only",WIKI+page));
    }
    private static Family blightedFood(String key,int id,String name,int heal,String extra) {
        return wilderness(new Family(key,name,Role.FOOD,List.of(new Item(id,name,false,0,heal,true)),
            (heal>0?"Heals "+heal+" Hitpoints per item":"Variable healing")+(extra==null?"":"; "+extra)+"; Wilderness only",WIKI+"Food"));
    }
    public static final Family BLIGHTED_SUPER_RESTORE=blightedPotion("blightedrestore","Blighted super restore",Role.PRAYER,
        new int[]{24598,24601,24603,24605},"Super restore effect","Blighted_super_restore");
    public static final Family BLIGHTED_OVERLOAD=blightedPotion("blightedoverload","Blighted overload",Role.BOOST,
        new int[]{29631,29634,29637,29640},"Overload effect","Blighted_overload");
    public static final Family BLIGHTED_MANTA=blightedFood("blightedmanta",24589,"Blighted manta ray",22,null);
    public static final Family BLIGHTED_ANGLERFISH=blightedFood("blightedanglerfish",24592,"Blighted anglerfish",-1,"heals 3-22 depending on Hitpoints level and can overheal");
    public static final Family BLIGHTED_KARAMBWAN=blightedFood("blightedkarambwan",24595,"Blighted karambwan",18,"can be combo-eaten");

    /** Every family a consumption tracker may record: the planning catalog plus consumption-only Wilderness supplies. */
    public static Optional<Family> consumable(int itemId) {
        Family f=BY_ID.get(itemId);
        return Optional.ofNullable(f!=null?f:WILDERNESS_ONLY.get(itemId));
    }
    /** True for consumption-only supplies that planning must never offer. */
    public static boolean wildernessOnly(int itemId) { return WILDERNESS_ONLY.containsKey(itemId); }
    public static Optional<Family> family(String key) { return Optional.ofNullable(FAMILIES.get(key)); }
    public static Collection<Family> families() { return Collections.unmodifiableCollection(FAMILIES.values()); }
    public static Optional<Item> item(int id) {
        Family f=BY_ID.get(id);
        return f==null?Optional.empty():f.items().stream().filter(i->i.id()==id).findFirst();
    }
    public static boolean canExclude(Family family) {
        switch (family.role()) {
            case FOOD: case BOOST: case PRAYER: case ANTIFIRE: case ANTIPOISON: return true;
            default: return false;
        }
    }

    /** The rune family for an item id, used by spell-cost needs. */
    public static Optional<Family> rune(int id) {
        return family(id).filter(f->f.role()==Role.RUNES);
    }
    /** Stackable ammunition family when the id is catalogued. Unknown ammo stays empty. */
    public static Optional<Family> ammo(int id) {
        return family(id).filter(f->f.role()==Role.AMMO);
    }
}
