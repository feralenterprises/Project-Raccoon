package gg.feral.burrow.inventory;

import gg.feral.burrow.core.BossRegistry;
import gg.feral.burrow.core.BossSupplyBudget;
import static gg.feral.burrow.inventory.SupplyCatalog.*;

import gg.feral.burrow.inventory.EncounterSupplyProfile.Coverage;
import gg.feral.burrow.inventory.SupplyCatalog.Family;
import gg.feral.burrow.inventory.SupplyCatalog.Role;
import gg.feral.burrow.inventory.SupplyNeed.Provenance;
import gg.feral.burrow.inventory.SupplyNeed.Quantity;
import java.util.*;

/**
 * TPT-INVENTORY-W07: a bank-aware inventory for every engine-only style that has no researched trip.
 *
 * <p>Built from what the bank holds: an escape teleport, prayer restoration, a boost for the style, the selected
 * spell's runes, any poison or dragonfire protection the boss's own Wiki plans pack, then the best owned food in the
 * remaining space. Every count is a TPT suggestion ({@link Coverage#SUGGESTIONS_ONLY}); no trip length is claimed.
 */
public final class EngineSupplyProfiles {
    private EngineSupplyProfiles() {}

    /** Food best-first by fixed heal; anglerfish (variable) after the 20+ heals. Brews are not packed by default. */
    static final List<Family> FOOD=List.of(MARLIN,MANTA_RAY,DARK_CRAB,TUNA_POTATO,SEA_TURTLE,SHARK,ANGLERFISH,KARAMBWAN,
        MONKFISH,GIANT_KRILL,SWORDFISH,BASS,LOBSTER);
    static final int PRAYER_DOSES_ITEMS=4;

    /**
     * @param style       "Melee", "Ranged" or "Magic"
     * @param bossPacks   supply families the boss's own Wiki plans pack (any tier/method); poison and dragonfire
     *                    protection among them become needs here
     * @param spellRunes  per-cast runes of the spell the equipment search chose (magic only)
     */
    public static EncounterSupplyProfile generic(String boss,String method,String style,Set<Family> bossPacks,
                                                 Map<Integer,Integer> spellRunes,String spell,String source,boolean venom) {
        String src=source==null?"":source+" (consulted "+CONSULTED+")";
        List<SupplyNeed> n=new ArrayList<>();
        List<Family> teleport=onWorld(boss,List.of(TELEPORT_HOUSE));
        if(!teleport.isEmpty()) n.add(new SupplyNeed("teleport",Role.TELEPORT,"Escape teleport",teleport,Quantity.exact(1),
            Provenance.TPT_SUGGESTION,"",true,List.of("any one-click teleport you carry (jewellery, a tablet or a spell)"),
            "TPT suggestion"));
        Set<Family> packs=bossPacks==null?Set.of():bossPacks;
        List<Family> poison=new ArrayList<>();
        if(venom || packs.stream().anyMatch(p->p.role()==Role.ANTIPOISON))
            poison.addAll(List.of(EXT_ANTI_VENOM_PLUS,ANTI_VENOM_PLUS,ANTI_VENOM,ANTIDOTE_PP,ANTIDOTE_P,SUPERANTIPOISON,ANTIPOISON,ARAXYTE_VENOM_SAC));
        if(!poison.isEmpty()) {
            // Require standard venom protection only for a reviewed venom hazard, not a guide's potion choice.
            if(venom) poison.retainAll(List.of(EXT_ANTI_VENOM_PLUS,ANTI_VENOM_PLUS,ANTI_VENOM));
            List<Family> poisonOnWorld=onWorld(boss,poison);
            if(!poisonOnWorld.isEmpty()) n.add(new SupplyNeed("antipoison",Role.ANTIPOISON,"Poison protection",poisonOnWorld,Quantity.exact(1),
                Provenance.BORROWED,src,true,List.of(),"the boss's Wiki plans pack poison protection"));
        }
        if(packs.stream().anyMatch(p->p.role()==Role.ANTIFIRE)) {
            List<Family> antifire=onWorld(boss,List.of(EXT_SUPER_ANTIFIRE,SUPER_ANTIFIRE,EXT_ANTIFIRE,ANTIFIRE));
            if(!antifire.isEmpty()) n.add(new SupplyNeed("antifire",Role.ANTIFIRE,"Dragonfire protection",
                antifire,Quantity.exact(1),Provenance.BORROWED,src,true,
                List.of(),"the boss's Wiki plans pack an antifire"));
        }
        List<Family> prayer=onWorld(boss,List.of(PRAYER_POTION,SUPER_RESTORE));
        if(!prayer.isEmpty()) n.add(new SupplyNeed("prayer",Role.PRAYER,"Prayer restoration",prayer,
            Quantity.exact(PRAYER_DOSES_ITEMS),Provenance.TPT_SUGGESTION,"",true,List.of(),"TPT suggestion: 4 potions"));
        List<Family> boost=gg.feral.burrow.Java11Compat.on(style, __sel9 -> { switch (__sel9) {
case "Melee": return List.of(SUPER_COMBAT,DIVINE_SUPER_COMBAT,SUPER_STRENGTH,STRENGTH_POTION);
case "Ranged": return List.of(RANGING,DIVINE_RANGING,BASTION,DIVINE_BASTION);
default: return List.of(MAGIC_POTION,DIVINE_MAGIC);
} });
        List<Family> boostOnWorld=onWorld(boss,boost);
        if(!boostOnWorld.isEmpty()) n.add(new SupplyNeed("boost",Role.BOOST,style+" boost",boostOnWorld,Quantity.exact(1),Provenance.TPT_SUGGESTION,"",false,
            List.of(),"optional"));
        if(spellRunes!=null) for(var e:new TreeMap<>(spellRunes).entrySet()) {
            Family f=SupplyCatalog.rune(e.getKey()).orElse(null);
            if(f==null) continue;
            n.add(new SupplyNeed("rune-"+f.key(),Role.RUNES,f.name()+" for "+(spell==null?"the selected spell":spell),
                List.of(f),Quantity.exact(e.getValue() * BossSupplyBudget.MIN_ATTACKS),Provenance.TPT_SUGGESTION,"",true,List.of(),
                "Boss minimum: "+BossSupplyBudget.MIN_ATTACKS+" casts at "+e.getValue()+" runes per cast"));
        }
        List<Family> food=new ArrayList<>(onWorld(boss,FOOD));
        if(BossRegistry.freeToPlay(boss) && food.stream().noneMatch(f->"trout".equals(f.key()))) food.add(TROUT);
        if(!food.isEmpty()) n.add(new SupplyNeed("food",Role.FOOD,"Food",food,Quantity.fill(INVENTORY_FOOD_CAP),Provenance.TPT_SUGGESTION,"",true,
            List.of(),"best owned food in the space left"));
        List<String> notes=List.of(
            "Engine-only "+style+" plan: Best Gear Setup picks the worn gear; TPT builds this inventory from your bank.",
            "Counts are TPT suggestions, not a researched trip; check access, switches and the fight's mechanics.");
        return new EncounterSupplyProfile(boss,method,boss,style,Coverage.SUGGESTIONS_ONLY,n,notes,
            source==null?List.of():List.of(src));
    }
    static final int INVENTORY_FOOD_CAP=InventoryPlanner.INVENTORY_SLOTS;

    /** Free-to-play bosses keep only reviewed F2P consumables. Members bosses keep the full list. */
    private static List<Family> onWorld(String boss,List<Family> families) {
        if(!BossRegistry.freeToPlay(boss)) return families;
        List<Family> out=new ArrayList<>();
        for(Family f:families) if(SupplyCatalog.freeToPlay(f.primary().id())) out.add(f);
        return out;
    }
}
