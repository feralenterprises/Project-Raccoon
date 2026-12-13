package gg.feral.burrow.inventory;

import gg.feral.burrow.core.BossSupplyBudget;
import static gg.feral.burrow.inventory.SupplyCatalog.*;

import gg.feral.burrow.inventory.EncounterSupplyProfile.Coverage;
import gg.feral.burrow.inventory.SupplyCatalog.Family;
import gg.feral.burrow.inventory.SupplyCatalog.Role;
import gg.feral.burrow.inventory.SupplyNeed.Provenance;
import gg.feral.burrow.inventory.SupplyNeed.Quantity;
import java.util.*;

/**
 * TPT-INVENTORY-W01 Wave 1 encounter supply profiles for the ENGINE-ONLY methods (General Graardor Ranged/Magic and
 * the six single-king Dagannoth searches). Catalog methods keep their existing Wiki inventory plans.
 *
 * <p>Sources (consulted {@value SupplyCatalog#CONSULTED}):
 * Dagannoth Kings/Strategies, Waterbirth Island Dungeon, Spinolyp, Rune thrownaxe, General Graardor/Strategies,
 * Kree'arra/Strategies, and the Wiki item pages named in {@link SupplyCatalog}. A count marked BORROWED is copied
 * from this project's sourced catalog plan for the same boss (e.g. the Rex/Prime/Supreme Wiki plans carry 2
 * Antidote++(4), 4 Prayer potion(4) and 5-8 sharks); it is not a researched count for the engine-only style.
 */
public final class Wave1SupplyProfiles {
    private Wave1SupplyProfiles() {}
    public static final String DK_STRATEGY=WIKI+"Dagannoth_Kings/Strategies";
    public static final String WATERBIRTH=WIKI+"Waterbirth_Island_Dungeon";
    public static final String SPINOLYP=WIKI+"Spinolyp";
    public static final String THROWNAXE=WIKI+"Rune_thrownaxe";
    public static final String GRAARDOR=WIKI+"General_Graardor/Strategies";
    public static final String KREEARRA=WIKI+"Kree%27arra/Strategies";
    private static String c(String url) { return url+" (consulted "+CONSULTED+")"; }

    public static final String DK="Dagannoth Kings";
    public static final String GRAARDOR_BOSS="General Graardor";
    // Method names mirror core.DagannothKingEngineMethods / GraardorEngineMethods (kept as literals: no core dependency).
    private static final Map<String,String[]> DK_METHODS=Map.of(
        "Rex · Melee (engine-only)",new String[]{"Rex","Melee"},
        "Rex · Ranged (engine-only)",new String[]{"Rex","Ranged"},
        "Prime · Melee (engine-only)",new String[]{"Prime","Melee"},
        "Prime · Magic (engine-only)",new String[]{"Prime","Magic"},
        "Supreme · Ranged (engine-only)",new String[]{"Supreme","Ranged"},
        "Supreme · Magic (engine-only)",new String[]{"Supreme","Magic"});
    private static final Map<String,String> GRAARDOR_METHODS=Map.of(
        "Ranged · engine-only","Ranged","Magic · engine-only","Magic");

    public static boolean covers(String boss,String method) {
        return DK.equals(boss) && DK_METHODS.containsKey(method) || GRAARDOR_BOSS.equals(boss) && GRAARDOR_METHODS.containsKey(method);
    }
    public static Set<String> methods(String boss) {
        if(DK.equals(boss)) return new TreeSet<>(DK_METHODS.keySet());
        if(GRAARDOR_BOSS.equals(boss)) return new TreeSet<>(GRAARDOR_METHODS.keySet());
        return Set.of();
    }

    /**
     * @param spellRunes per-cast rune costs of the spell the equipment search selected (empty when not magic or
     *                   not mapped); each becomes an UNKNOWN-quantity rune need, because no trip cast count is known.
     * @param spell      spell name for the rune notes, or null
     */
    public static Optional<EncounterSupplyProfile> find(String boss,String method,Map<Integer,Integer> spellRunes,String spell) {
        if(!covers(boss,method)) return Optional.empty();
        Map<Integer,Integer> runes=spellRunes==null?Map.of():new TreeMap<>(spellRunes);
        if(DK.equals(boss)) {
            String[] ts=DK_METHODS.get(method);
            return Optional.of(dagannoth(method,ts[0],ts[1],runes,spell));
        }
        return Optional.of(graardor(method,GRAARDOR_METHODS.get(method),runes,spell));
    }

    private static SupplyNeed need(String key,Role role,String label,List<Family> fams,Quantity q,Provenance p,
                                   String src,boolean required,List<String> alts,String note) {
        return new SupplyNeed(key,role,label,fams,q,p,src,required,alts,note);
    }

    private static void runeNeeds(List<SupplyNeed> needs,Map<Integer,Integer> runes,String spell,String src) {
        for(var e:runes.entrySet()) {
            Family f=SupplyCatalog.rune(e.getKey()).orElse(null);
            if(f==null) continue; // unmapped rune: the caller keeps its own "verify runes" check
            needs.add(need("rune-"+f.key(),Role.RUNES,f.name()+" for "+(spell==null?"the selected spell":spell),
                List.of(f),Quantity.exact(e.getValue() * BossSupplyBudget.MIN_ATTACKS),Provenance.TPT_SUGGESTION,src,true,List.of(),
                "Boss minimum: "+BossSupplyBudget.MIN_ATTACKS+" casts at "+e.getValue()+" runes per cast"));
        }
    }

    private static EncounterSupplyProfile dagannoth(String method,String king,String style,Map<Integer,Integer> runes,String spell) {
        List<SupplyNeed> n=new ArrayList<>();
        List<String> doorAlts=List.of("a helper knocks down the door-support for you","85 Agility shortcut skips the doors");
        n.add(need("rune_thrownaxe",Role.ACCESS,"Rune thrownaxe (Waterbirth doors, solo)",List.of(RUNE_THROWNAXE),
            Quantity.exact(1),Provenance.WIKI_ITEM_ONLY,c(WATERBIRTH),true,doorAlts,
            "Chainhit special needs 40 Ranged and special energy; count 1 as in the sourced Kings plans"));
        n.add(need("pet_rock",Role.ACCESS,"Pet rock (Waterbirth door button, solo)",List.of(PET_ROCK),Quantity.exact(1),
            Provenance.WIKI_ITEM_ONLY,c(WATERBIRTH),true,List.of("a helper stands on the second button","85 Agility shortcut skips the doors"),
            "the Scrambled! egg also works as the second button"));
        n.add(need("teleport",Role.TELEPORT,"Escape teleport",List.of(TELEPORT_HOUSE),Quantity.exact(1),Provenance.BORROWED,
            c(DK_STRATEGY),true,List.of(),"other one-click teleports work; this is the sourced Kings plans' item"));
        n.add(need("antipoison",Role.ANTIPOISON,"Poison protection (Spinolyps)",
            List.of(ANTIDOTE_PP,ANTI_VENOM,ANTIDOTE_P,SUPERANTIPOISON,ANTIPOISON),Quantity.exact(2),Provenance.BORROWED,
            c(SPINOLYP),true,List.of(),"Wiki recommends Antidote++; Spinolyp attacks poison (strength 6) and they never become tolerant"));
        n.add(need("prayer",Role.PRAYER,"Prayer restoration",List.of(PRAYER_POTION,SUPER_RESTORE),Quantity.exact(4),
            Provenance.BORROWED,c(DK_STRATEGY),true,List.of(),"Spinolyp Magic hits also drain 1 prayer point"));
        switch (style) {
case "Melee": n.add(need("boost",Role.BOOST,"Melee boost",List.of(SUPER_COMBAT),Quantity.exact(1),
                Provenance.TPT_SUGGESTION,"",false,List.of(),"optional")); break;
case "Ranged": n.add(need("boost",Role.BOOST,"Ranged boost",List.of(RANGING,BASTION),Quantity.exact(1),
                Provenance.BORROWED,c(DK_STRATEGY),false,List.of(),"count from the sourced Prime ranged plan")); break;
default: n.add(need("boost",Role.BOOST,"Magic boost",List.of(MAGIC_POTION),Quantity.exact(1),
                Provenance.TPT_SUGGESTION,"",false,List.of(),"optional")); break;
}
        runeNeeds(n,runes,spell,c(DK_STRATEGY));
        n.add(need("stamina",Role.UTILITY,"Run energy",List.of(STAMINA),Quantity.exact(1),Provenance.BORROWED,c(DK_STRATEGY),
            false,List.of(),"optional"));
        n.add(need("food",Role.FOOD,"Food",List.of(SHARK,MANTA_RAY,ANGLERFISH,KARAMBWAN,MONKFISH,SWORDFISH,LOBSTER),
            Quantity.range(5,8),Provenance.BORROWED,c(DK_STRATEGY),true,List.of(),
            "sourced Kings plans carry 5-8 sharks; Spinolyps are the main drain on supplies"));
        List<String> notes=List.of(
            "Single-king equipment search ("+king+", "+style+"): the other kings, Spinolyps and the tribrid fight are not modelled.",
            "Entering the Kings' room usually means two or more kings attack; a companion helps distract them (Wiki Waterbirth Island Dungeon).",
            "Travel to Waterbirth Island and its quest requirements are not modelled; check them before leaving.",
            "No trip length, kill count per trip or supply budget is claimed.");
        return new EncounterSupplyProfile(DK,method,"Dagannoth "+king,style,Coverage.PARTLY_SOURCED,n,notes,
            List.of(c(DK_STRATEGY),c(WATERBIRTH),c(SPINOLYP),c(THROWNAXE),c(WIKI+"Antidote%2B%2B"),c(WIKI+"Prayer_potion"),
                c(WIKI+"Super_restore"),c(WIKI+"Food")));
    }

    private static EncounterSupplyProfile graardor(String method,String style,Map<Integer,Integer> runes,String spell) {
        List<SupplyNeed> n=new ArrayList<>();
        n.add(need("hammer",Role.ACCESS,"Hammer (Bandos Stronghold door)",List.of(HAMMER),Quantity.exact(1),Provenance.WIKI_ITEM_ONLY,
            c(GRAARDOR),true,List.of("a Dragon warhammer or Elder maul can bang the door instead"),"70 Strength (unboostable) is also required"));
        n.add(need("rope",Role.ACCESS,"Rope (first God Wars entry only)",List.of(ROPE),Quantity.exact(1),Provenance.WIKI_ITEM_ONLY,
            c(GRAARDOR),false,List.of("not needed once your rope is tied at the entrance"),"whether your rope is already tied cannot be observed"));
        n.add(need("ecumenical",Role.ACCESS,"Ecumenical key (skip kill count)",List.of(ECUMENICAL_KEY),Quantity.exact(1),
            Provenance.TPT_SUGGESTION,c(KREEARRA),false,List.of("earn the God Wars kill count instead"),"optional"));
        n.add(need("teleport",Role.TELEPORT,"Escape teleport",List.of(TELEPORT_HOUSE),Quantity.exact(1),Provenance.WIKI_EXACT,
            c(GRAARDOR),true,List.of(),"a one-click teleport also works"));
        n.add(need("travel",Role.TELEPORT,"Travel to Trollheim",List.of(TROLLHEIM_TELE),Quantity.exact(1),Provenance.TPT_SUGGESTION,
            c(KREEARRA),false,List.of("Ghommal's hilt teleports to Trollheim"),"travel only"));
        n.add(need("prayer",Role.PRAYER,"Prayer restoration",List.of(SUPER_RESTORE,PRAYER_POTION),Quantity.range(5,6),
            Provenance.BORROWED,c(GRAARDOR),true,List.of(),"Wiki recommends 5-6 super restores for its listed setups"));
        if("Ranged".equals(style))
            n.add(need("boost",Role.BOOST,"Ranged boost",List.of(RANGING,BASTION),Quantity.exact(1),Provenance.TPT_SUGGESTION,"",false,
                List.of(),"the Wiki ranged inventory was not readable; optional"));
        else
            n.add(need("boost",Role.BOOST,"Magic boost",List.of(MAGIC_POTION),Quantity.exact(1),Provenance.TPT_SUGGESTION,"",false,
                List.of(),"optional"));
        runeNeeds(n,runes,spell,c(GRAARDOR));
        n.add(need("brews",Role.FOOD,"Saradomin brews",List.of(SARADOMIN_BREW),Quantity.range(8,10),Provenance.BORROWED,c(GRAARDOR),
            true,List.of(),"Wiki recommends 8-10 brews for its listed setups; brews lower Attack, Strength, Magic and Ranged"));
        n.add(need("food",Role.FOOD,"High-healing food",List.of(ANGLERFISH,MANTA_RAY,SHARK,KARAMBWAN,MONKFISH),Quantity.exact(6),
            Provenance.BORROWED,c(GRAARDOR),true,List.of(),"Wiki names anglerfish or manta rays; its listed inventory holds 6 anglerfish"));
        List<String> notes=new ArrayList<>(List.of(
            "Engine-only "+style+" equipment search: the Wiki "+style.toLowerCase(Locale.ROOT)+" inventory for Graardor was not available, so counts are borrowed or TPT suggestions.",
            "Requirements (Wiki): 70 Strength (unboostable), 43 Prayer, Death Plateau and Troll Stronghold up to Dad, or Ghommal's hilt.",
            "The God Wars kill count is not observed; bring an ecumenical key or earn the kill count.",
            "No trip length, kill count per trip or supply budget is claimed."));
        if("Ranged".equals(style)) notes.add("Ammunition for the worn weapon comes from the equipment search; its trip stack size is not researched.");
        return new EncounterSupplyProfile(GRAARDOR_BOSS,method,"General Graardor",style,Coverage.PARTLY_SOURCED,n,notes,
            List.of(c(GRAARDOR),c(KREEARRA),c(WIKI+"Super_restore"),c(WIKI+"Saradomin_brew"),c(WIKI+"Food")));
    }
}
