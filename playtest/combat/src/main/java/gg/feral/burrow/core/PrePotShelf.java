package gg.feral.burrow.core;

import gg.feral.burrow.inventory.SupplyCatalog;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * BIB-003.3: Burrow's standalone Pre-pot shelf (donor {@code gg.feral.burrow.runelite.PrePotBankLayout}, Burrow
 * 67b7d84, used by its bank Pre-pot control as {@code PrePotBankLayout.prepare(evidence.bank())}: "independent of the
 * current Outfitter selection"). An owned preparation shelf for potions, food, boosts, protection, restoration,
 * teleports and special preparation, built only from the items in the bank it is given: never tied to a boss or
 * Pathfinder, never a claim that every item should be used. Nothing here withdraws, drinks, equips or teleports.
 * <p>
 * Port: the donor's explicit RuneLite {@code ItemID} names are resolved by name at class load, so a name the pinned
 * RuneLite does not define is skipped (counted in {@link #unresolvedNames()}) rather than guessed. Teleports are the
 * donor's rule over every {@code ItemID} field name (scrolls, tablets, charged and direct transport jewellery).
 * Each non-empty section starts with one empty heading row, as in the donor; sections keep the donor order.
 */
public final class PrePotShelf {
    private PrePotShelf() {}
    public static final int COLUMNS=8;
    static final int TRAVEL=0, FOOD=1, MELEE=2, RANGED=3, MAGIC=4, PROTECTION=5, RESTORE=6, SPECIAL=7;
    public static final List<String> LABELS=List.of("Teleports", "Food & Overheal",
        "Melee Boosts", "Ranged Boosts", "Magic Boosts", "Protection",
        "Restoration", "Special Preparation");

    /** One shown section: its label and the bank position of its first item. */
    public static final class Section {
        public final int group; public final String label; public final int firstItemPosition, itemId;
        Section(int group,String label,int firstItemPosition,int itemId){this.group=group;this.label=label;this.firstItemPosition=firstItemPosition;this.itemId=itemId;}
    }

    /** A prepared shelf: item IDs in 8-column rows (-1 = empty), its sections, and the rows each section used. */
    public static final class Prepared {
        private final int[] ids; public final List<Section> sections; public final List<Integer> rows;
        Prepared(int[] ids,List<Section> sections,List<Integer> rows){this.ids=ids;this.sections=List.copyOf(sections);this.rows=List.copyOf(rows);}
        public int[] ids(){return ids.clone();}
        public boolean empty(){return sections.isEmpty();}
    }

    // Declared before the static initializer that uses them (class initialization runs in textual order).
    /**
     * Supported item identifiers for boss restocks, independent of the current Outfitter selection: all ordinary
     * teleport scrolls/tablets and charged transport jewellery, plus named boss-access items without "teleport" in the
     * name. Only positive quantities in the given bank can appear. An owned-item shelf, not a route finder or unlock claim.
     */
    private static final Set<String> DIRECT_TRAVEL=Set.of("ICY_BASALT","STONY_BASALT","ECTOPHIAL","DRAKANS_MEDALLION",
        "RING_OF_SHADOWS","XERICS_TALISMAN","PENDANT_OF_ATES",
        "SLAYER_RING_ETERNAL","PHARAOHS_SCEPTRE","ROYAL_SEED_POD","GRAND_SEED_POD",
        "MOKHAIOTL_WAYSTONE","ETERNAL_TELEPORT_CRYSTAL","TELEPORT_CRYSTAL",
        "BASIC_QUETZAL_WHISTLE","ENHANCED_QUETZAL_WHISTLE","PERFECTED_QUETZAL_WHISTLE",
        "RING_OF_ELEMENTS");
    private static final Set<String> NOT_TRAVEL=Set.of("TELEPORT_FOCUS","GREATER_TELEPORT_FOCUS","TELEPORT_TRAP","TELEPORT_CARD",
        "TELEPORT_TO_BOAT","TELEPORT_ANCHORING_SCROLL","TARGET_TELEPORT",
        "TARGET_TELEPORT_SCROLL","SCAPERUNE_TELEPORT","ANCIENT_TELEPORTER",
        "DEADMAN_TELEPORT_TABLET","BLIGHTED_TELEPORT_SPELL_SACK");
    private static final java.util.regex.Pattern CHARGED_TRAVEL=java.util.regex.Pattern.compile("RING_OF_DUELING[1-8]|GAMES_NECKLACE[1-8]|SLAYER_RING_[1-8]|"
        +"BURNING_AMULET[1-5]|RING_OF_WEALTH_[1-5]|RING_OF_WEALTH_I[1-5]|"
        +"COMBAT_BRACELET[1-6]|DIGSITE_PENDANT_[1-5]|NECKLACE_OF_PASSAGE[1-5]|"
        +"SKILLS_NECKLACE[1-6]|AMULET_OF_GLORY[1-6]|AMULET_OF_GLORY_T[1-6]|"
        +"TELEPORT_CRYSTAL_[1-5]|FREMENNIK_SEA_BOOTS_[1-4]|"
        +"PHARAOHS_SCEPTRE_[1-9][0-9]*");

    private static Map<String,Integer> ITEM_IDS;
    private static final List<LinkedHashSet<Integer>> GROUPS;
    private static final List<String> UNRESOLVED=new ArrayList<>();
    static {
        Map<String,Integer> itemIds=itemIds();
        ITEM_IDS=itemIds;
        List<LinkedHashSet<Integer>> groups=new ArrayList<>();
        for(int i=0;i<LABELS.size();i++)groups.add(new LinkedHashSet<>());
        ids(groups,TRAVEL,2552,2554,2556,2558,2560,2562,2564,2566,8013);
        for(int id:bossTravelIds(itemIds))groups.get(TRAVEL).add(id);
        for(var family:SupplyCatalog.families()) {
            int group=group(family);
            if(group>=0)for(var item:family.items())groups.get(group).add(item.id());
        }
        named(groups,MELEE,
            "ATTACK_POTION4","ATTACK_POTION3","ATTACK_POTION2","ATTACK_POTION1","DEFENCE_POTION4","DEFENCE_POTION3",
            "DEFENCE_POTION2","DEFENCE_POTION1","COMBAT_POTION4","COMBAT_POTION3","COMBAT_POTION2","COMBAT_POTION1",
            "DIVINE_SUPER_ATTACK_POTION4","DIVINE_SUPER_ATTACK_POTION3","DIVINE_SUPER_ATTACK_POTION2","DIVINE_SUPER_ATTACK_POTION1","DIVINE_SUPER_STRENGTH_POTION4","DIVINE_SUPER_STRENGTH_POTION3",
            "DIVINE_SUPER_STRENGTH_POTION2","DIVINE_SUPER_STRENGTH_POTION1","DIVINE_SUPER_DEFENCE_POTION4","DIVINE_SUPER_DEFENCE_POTION3","DIVINE_SUPER_DEFENCE_POTION2","DIVINE_SUPER_DEFENCE_POTION1",
            "ZAMORAK_BREW4","ZAMORAK_BREW3","ZAMORAK_BREW2","ZAMORAK_BREW1");
        named(groups,RANGED,
            "ARMADYL_BREW4","ARMADYL_BREW3","ARMADYL_BREW2","ARMADYL_BREW1");
        named(groups,MELEE,
            "RUBY_HARVEST","SAPPHIRE_GLACIALIS","BLACK_WARLOCK","RUBY_HARVEST_MIX_2","RUBY_HARVEST_MIX_1","SAPPHIRE_GLACIALIS_MIX_2",
            "SAPPHIRE_GLACIALIS_MIX_1","BLACK_WARLOCK_MIX_2","BLACK_WARLOCK_MIX_1");
        named(groups,MAGIC,
            "IMBUED_HEART","SATURATED_HEART","BATTLEMAGE_POTION4","BATTLEMAGE_POTION3","BATTLEMAGE_POTION2","BATTLEMAGE_POTION1",
            "DIVINE_BATTLEMAGE_POTION4","DIVINE_BATTLEMAGE_POTION3","DIVINE_BATTLEMAGE_POTION2","DIVINE_BATTLEMAGE_POTION1","ANCIENT_BREW4","ANCIENT_BREW3",
            "ANCIENT_BREW2","ANCIENT_BREW1","FORGOTTEN_BREW4","FORGOTTEN_BREW3","FORGOTTEN_BREW2","FORGOTTEN_BREW1");
        named(groups,RESTORE,
            "RESTORE_POTION4","RESTORE_POTION3","RESTORE_POTION2","RESTORE_POTION1","SANFEW_SERUM4","SANFEW_SERUM3",
            "SANFEW_SERUM2","SANFEW_SERUM1","ENERGY_POTION4","ENERGY_POTION3","ENERGY_POTION2","ENERGY_POTION1",
            "SUPER_ENERGY4","SUPER_ENERGY3","SUPER_ENERGY2","SUPER_ENERGY1","PRAYER_REGENERATION_POTION4","PRAYER_REGENERATION_POTION3",
            "PRAYER_REGENERATION_POTION2","PRAYER_REGENERATION_POTION1","MOONLIGHT_POTION4","MOONLIGHT_POTION3","MOONLIGHT_POTION2","MOONLIGHT_POTION1",
            "MENAPHITE_REMEDY4","MENAPHITE_REMEDY3","MENAPHITE_REMEDY2","MENAPHITE_REMEDY1","EXTREME_ENERGY_POTION4","EXTREME_ENERGY_POTION3",
            "EXTREME_ENERGY_POTION2","EXTREME_ENERGY_POTION1","BLIGHTED_SUPER_RESTORE4","BLIGHTED_SUPER_RESTORE3","BLIGHTED_SUPER_RESTORE2","BLIGHTED_SUPER_RESTORE1");
        named(groups,RESTORE,
            "SURGE_POTION4","SURGE_POTION3","SURGE_POTION2","SURGE_POTION1","MOONLIGHT_MOTH_28893","MOONLIGHT_MOTH_MIX_2",
            "MOONLIGHT_MOTH_MIX_1");
        named(groups,FOOD,
            "BLIGHTED_ANGLERFISH","BLIGHTED_MANTA_RAY","BLIGHTED_KARAMBWAN","GUTHIX_REST4","GUTHIX_REST3","GUTHIX_REST2",
            "GUTHIX_REST1");
        named(groups,SPECIAL,
            "DRAGON_BATTLEAXE","DRAGON_BATTLEAXE_CR","ANCIENT_MACE","EXCALIBUR");
        named(groups,MELEE,
            "ATTACK_MIX2","ATTACK_MIX1","STRENGTH_MIX2","STRENGTH_MIX1","COMBAT_MIX2","COMBAT_MIX1",
            "DEFENCE_MIX2","DEFENCE_MIX1","SUPERATTACK_MIX2","SUPERATTACK_MIX1","SUPER_STR_MIX2","SUPER_STR_MIX1",
            "SUPER_DEF_MIX2","SUPER_DEF_MIX1","ZAMORAK_MIX2","ZAMORAK_MIX1");
        named(groups,RANGED,
            "RANGING_MIX2","RANGING_MIX1");
        named(groups,MAGIC,
            "MAGIC_MIX2","MAGIC_MIX1","ANCIENT_MIX2","ANCIENT_MIX1");
        named(groups,RESTORE,
            "PRAYER_MIX2","PRAYER_MIX1","SUPER_RESTORE_MIX2","SUPER_RESTORE_MIX1","RESTORE_MIX2","RESTORE_MIX1",
            "ENERGY_MIX2","ENERGY_MIX1","SUPER_ENERGY_MIX2","SUPER_ENERGY_MIX1","STAMINA_MIX2","STAMINA_MIX1");
        named(groups,PROTECTION,
            "ANTIPOISON_MIX2","ANTIPOISON_MIX1","ANTIPOISON_SUPERMIX2","ANTIPOISON_SUPERMIX1","ANTIDOTE_MIX2","ANTIDOTE_MIX1",
            "ANTIFIRE_MIX2","ANTIFIRE_MIX1","EXTENDED_ANTIFIRE_MIX2","EXTENDED_ANTIFIRE_MIX1","SUPER_ANTIFIRE_MIX2","SUPER_ANTIFIRE_MIX1",
            "EXTENDED_SUPER_ANTIFIRE_MIX2","EXTENDED_SUPER_ANTIFIRE_MIX1");
        named(groups,RESTORE,
            "EXTENDED_STAMINA_POTION4","EXTENDED_STAMINA_POTION3","EXTENDED_STAMINA_POTION2","EXTENDED_STAMINA_POTION1","SUNLIGHT_MOTH_28890","SUNLIGHT_MOTH_MIX_2",
            "SUNLIGHT_MOTH_MIX_1");
        GROUPS=Collections.unmodifiableList(groups);
    }

    private static int group(SupplyCatalog.Family family) {
        switch(family.role()) {
            case BOOST: return SupplyCatalog.boosts(family).contains('R')?RANGED:SupplyCatalog.boosts(family).contains('M')?MAGIC:MELEE;
            case ANTIPOISON: case ANTIFIRE: return PROTECTION;
            case PRAYER: return RESTORE;
            case FOOD: return family.primary().heal()>=18 || family==SupplyCatalog.ANGLERFISH || family==SupplyCatalog.SARADOMIN_BREW ? FOOD : -1;
            case UTILITY: return family.key().equals("stamina")?RESTORE:-1;
            default: return -1;
        }
    }

    /** The shelf for {@code bank} (item ID to quantity); null when the bank holds nothing for any section. */
    public static int[] shelf(Map<Integer,? extends Number> bank) {
        Prepared p=prepare(bank,null);
        return p.empty()?null:p.ids();
    }

    /** As the donor: {@code previous} keeps each section's rows while one bank opening lasts (no jumping rows). */
    public static Prepared prepare(Map<Integer,? extends Number> bank, Prepared previous) {
        return prepareWithRows(bank, previous == null ? List.of() : previous.rows);
    }

    /** Restores category allocations transported across the host's shelf adapter. */
    public static Prepared prepareWithRows(Map<Integer,? extends Number> bank, List<Integer> previousRows) {
        if (!previousRows.isEmpty() && previousRows.size() != GROUPS.size())
            throw new IllegalArgumentException("Unexpected Pre-Pot category count");
        List<Integer> cells=new ArrayList<>(); Set<Integer> placed=new HashSet<>();
        List<Section> sections=new ArrayList<>(); List<Integer> rows=new ArrayList<>();
        for(int g=0;g<GROUPS.size();g++) {
            List<Integer> owned=new ArrayList<>();
            for(int id:GROUPS.get(g))if(id>0 && bank!=null && quantity(bank,id)>0 && !placed.contains(id))owned.add(id);
            int count=Math.max((owned.size()+COLUMNS-1)/COLUMNS,previousRows.isEmpty()?0:previousRows.get(g));
            rows.add(count);
            if(count==0)continue;
            // A full empty row belongs to the heading; it is never a fake bank item.
            for(int i=0;i<COLUMNS;i++)cells.add(-1);
            int start=cells.size();
            if(!owned.isEmpty())sections.add(new Section(g,LABELS.get(g),start,owned.get(0)));
            for(int id:owned){cells.add(id);placed.add(id);}
            while(cells.size()<start+count*COLUMNS)cells.add(-1);
        }
        int[] ids=new int[Math.max(56,((cells.size()+COLUMNS-1)/COLUMNS)*COLUMNS)];Arrays.fill(ids,-1);
        for(int i=0;i<cells.size();i++)ids[i]=cells.get(i);
        return new Prepared(ids,sections,rows);
    }

    /** Donor item names the pinned RuneLite does not define (skipped). */
    public static List<String> unresolvedNames() { return Collections.unmodifiableList(UNRESOLVED); }

    private static long quantity(Map<Integer,? extends Number> bank,int id){Number n=bank.get(id);return n==null?0:n.longValue();}
    private static void ids(List<LinkedHashSet<Integer>> groups,int group,int... ids){for(int id:ids)groups.get(group).add(id);}
    private static void named(List<LinkedHashSet<Integer>> groups,int group,String... names) {
        for(String name:names){Integer id=ITEM_IDS.get(name);if(id==null)UNRESOLVED.add(name);else groups.get(group).add(id);}
    }

    /** Every int field of RuneLite's {@code net.runelite.api.ItemID}, by name (empty when the class is absent). */
    private static Map<String,Integer> itemIds() {
        Map<String,Integer> out=new TreeMap<>();
        try {
            for(var field:Class.forName("net.runelite.api.ItemID").getFields())
                if(field.getType()==int.class)out.put(field.getName(),field.getInt(null));
        } catch(ReflectiveOperationException absent) { /* no RuneLite item names: explicit sections stay empty */ }
        return out;
    }

    private static List<Integer> bossTravelIds(Map<String,Integer> itemIds) {
        TreeMap<String,Integer> known=new TreeMap<>();
        for(var e:itemIds.entrySet()) {
            String name=e.getKey();
            if(NOT_TRAVEL.contains(name) || name.startsWith("DEADMAN_")
                || name.startsWith("TRAILBLAZER_") || name.startsWith("SHATTERED_")
                || name.startsWith("ECHO_") || name.startsWith("ARMAGEDDON_")
                || name.startsWith("ANNIHILATION_"))continue;
            boolean scrollOrTablet=name.endsWith("_TELEPORT") || name.endsWith("_TELEPORT_SCROLL")
                || name.endsWith("_TELEPORT_TABLET");
            if(!scrollOrTablet && !DIRECT_TRAVEL.contains(name) && !CHARGED_TRAVEL.matcher(name).matches())continue;
            known.put(name,e.getValue());
        }
        return List.copyOf(new LinkedHashSet<>(known.values()));
    }
}
