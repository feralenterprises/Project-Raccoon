package gg.feral.burrow.core;

import gg.feral.burrow.core.TieredOutfitterCatalog.Authority;
import gg.feral.burrow.core.TieredOutfitterCatalog.Selection;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Profile;
import gg.feral.burrow.gearlab.TptOptimizerBridge;
import gg.feral.burrow.gearlab.data.CombatClass;
import java.util.*;

/**
 * TPT-STYLES-W07: every Best in Bank boss gets a Melee, Ranged and Magic option.
 *
 * <p>Where a boss has no standalone, gear-backed method whose PRIMARY style is the requested one, this adds an
 * engine-only method ("Ranged · engine-only" etc). Best Gear Setup's optimizer (Feral Gear Lab) picks its worn gear
 * from the bank, exactly as for the Graardor and Dagannoth Kings pilots; the bank-aware supply planner fills its
 * inventory ({@code inventory.EngineSupplyProfiles}).
 *
 * <p>A style is NOT offered when the engine itself refuses that combat class at the target (Kraken melee, Leviathan
 * melee, Dusk magic), when the bundled monster data has no target, or for Wilderness bosses while the owner's
 * Wilderness lift ({@link WildernessBestInBankPolicy}) is off. Encounter protection named in the boss's own Wiki plans (dragonfire shields, mechanic items)
 * is carried into the engine-only profile so the optimizer is still forced to wear it.
 */
public final class EngineStyleMethods {
    private EngineStyleMethods() {}
    public static final String MELEE="Melee · engine-only";
    public static final String RANGED="Ranged · engine-only";
    public static final String MAGIC="Magic · engine-only";
    private static final Map<String,CombatStyle> STYLE_OF=Map.of(MELEE,CombatStyle.MELEE,RANGED,CombatStyle.RANGED,MAGIC,CombatStyle.MAGIC);
    private static final Map<String,List<String>> CACHE=new HashMap<>();
    private static final ThreadLocal<Set<String>> IN_PROGRESS=ThreadLocal.withInitial(HashSet::new);

    public static String name(CombatStyle style) {
        return gg.feral.burrow.Java11Compat.on(style, __sel46 -> { switch (__sel46) {
case MELEE: return MELEE;
case RANGED: return RANGED;
case MAGIC: return MAGIC;
default: throw new IncompatibleClassChangeError();
} });
    }
    /** Methods added for {@code boss}, in Melee / Ranged / Magic order. Empty when every style is already covered. */
    public static List<String> methods(String boss) {
        if(boss==null) return List.of();
        // TPT-WILD-NATIVE-S4: Wilderness availability follows the owner's lift, so the cache key includes it.
        String key=cacheKey(boss);
        synchronized(CACHE) { var c=CACHE.get(key); if(c!=null) return c; }
        if(!IN_PROGRESS.get().add(boss)) return List.of(); // re-entry while computing: the base catalogue only
        try {
            List<String> out=compute(boss);
            synchronized(CACHE) { CACHE.put(key,out); }
            return out;
        } finally { IN_PROGRESS.get().remove(boss); }
    }
    private static String cacheKey(String boss) {
        return BossRegistry.wilderness(boss)?boss+"\u0000wild="+WildernessBestInBankPolicy.active():boss;
    }
    /** How many generic engine-only methods these bosses gain (each has one RECOMMENDED profile). */
    public static int count(Collection<String> bosses) {
        int n=0; for(String b:bosses) n+=methods(b).size(); return n;
    }
    /** Generic engine-only method for this boss (Graardor's and the Kings' own pilots are not counted here). */
    public static boolean isEngineOnly(String boss,String method) {
        return method!=null && STYLE_OF.containsKey(method) && methods(boss).contains(method);
    }
    /** Why a style has no option at this boss, or null when it has one. */
    public static String unavailableReason(String boss,CombatStyle style) {
        if(!BossRegistry.bestBankAllowed(boss)) return BossRegistry.wilderness(boss)
            ? "Best in Bank is off for Wilderness bosses (turn on \"Best in Bank: Wilderness bosses\")"
            : "Best in Bank is off for this boss";
        CombatClass cls=CombatClass.valueOf(style.name());
        String target=FeralGearLabBestBank.target(boss,cls);
        if(!TptOptimizerBridge.hasMonster(target)) return "Best Gear Setup has no monster data for "+boss;
        if(!TptOptimizerBridge.classAllowed(target,cls)) return boss+" is immune to "+style.label();
        return null;
    }

    private static List<String> compute(String boss) {
        if(!BossRegistry.bestBankAllowed(boss)) return List.of();
        List<String> base=TieredOutfitterCatalog.baseMethods(boss);
        List<String> out=new ArrayList<>();
        for(CombatStyle s:CombatStyle.values()) {
            if(covered(boss,base,s)) continue;
            if(base.contains(name(s))) continue; // never shadow an existing method of the same name
            if(unavailableReason(boss,s)!=null) continue;
            out.add(name(s));
        }
        return List.copyOf(out);
    }
    /**
     * A standalone, gear-backed method whose primary style is {@code s}. Hybrids and strategy-only notes don't count.
     * Scurrius and Giant Mole drafts are provisional illustrations, not Best in Bank methods, so they do not
     * block owned searches. Keep this check bounded: other catalogue initialization can re-enter this class.
     */
    private static boolean covered(String boss,List<String> base,CombatStyle s) {
        for(String m:base) {
            var styles=MethodStyles.of(boss,m);
            if(styles.primary()!=s) continue;
            // OUTFITTER-SWEEP-01: a multi-style method (e.g. Doom "Wiki · Ranged" with a Purging staff switch, Hespori
            // melee + flower knives, Nightmare crush + totem magic) needs another style's switch item, so it is not a
            // standalone plan for this style. The owned single-style search is added beside it; the hybrid stays selectable.
            if(styles.hybrid()) continue;
            if(provisionalDraft(boss,m)) continue;
            for(Tier t:new Tier[]{Tier.RECOMMENDED,Tier.ENTRY,Tier.OPTIMAL})
                if(TieredOutfitterCatalog.findBase(boss,m,t)!=null) return true;
        }
        return false;
    }
    /**
     * OUTFITTER-SWEEP-01 (owner native sweep 2026-11-17: Brutus/Obor/Bryophyta Ranged+Magic, Vorkath Melee and
     * Giant Mole Ranged showed only a "DRAFT … may be unowned" illustration): a method whose every catalogued tier is a
     * research illustration ({@link StyleMethodPicker#isProvisional}) is never a bank-approved plan, so it must not hide
     * the owned Feral Gear Lab search for that style. Generalises the former Scurrius / Giant Mole Earth-magic exception.
     * A method with at least one reviewed (non-provisional) tier still covers its style.
     */
    static boolean provisionalDraft(String boss,String method) {
        boolean any=false;
        for(Tier t:Tier.values()) {
            if(TieredOutfitterCatalog.findBase(boss,method,t)==null) continue;
            any=true;
            if(!TieredOutfitterCatalog.researchIllustration(boss,method,t)) return false;
        }
        return any;
    }

    public static Selection find(String boss,String method,Tier tier) {
        if(tier!=Tier.RECOMMENDED || !STYLE_OF.containsKey(method) || !isEngineOnly(boss,method)) return null;
        CombatStyle style=STYLE_OF.get(method);
        String reference=BossRegistry.find(boss).map(BossRegistry.Entry::strategyUrl).filter(u->u!=null && !u.isBlank())
            .orElse("https://oldschool.runescape.wiki/w/"+boss.replace(' ','_')+"/Strategies");
        List<Item> gear=new ArrayList<>(Collections.nCopies(11,(Item)null));
        List<String> borrowed=new ArrayList<>();
        // Encounter protection from the boss's own reviewed plans (never weapon or ammo: those are the engine's).
        for(String m:TieredOutfitterCatalog.baseMethods(boss)) {
            var sel=TieredOutfitterCatalog.findBase(boss,m,Tier.RECOMMENDED);
            if(sel==null) for(Tier t:new Tier[]{Tier.ENTRY,Tier.OPTIMAL}) if(sel==null) sel=TieredOutfitterCatalog.findBase(boss,m,t);
            if(sel==null) continue;
            for(int i=0;i<11;i++) {
                if(i==SlotCriticality.WEAPON || i==SlotCriticality.AMMO || gear.get(i)!=null) continue;
                Item it=sel.profile().gear().get(i);
                if(it!=null && it.id()>0 && SlotCriticality.protectedItem(boss,i,it)) {
                    gear.set(i,it); borrowed.add(it.name()+" (from \""+m+"\")");
                }
            }
        }
        if("Scurrius".equals(boss) && style==CombatStyle.RANGED) {
            gear.set(SlotCriticality.AMMO, new Item(892,"Rune arrow",150));
            gear.set(SlotCriticality.WEAPON, new Item(28794,"Bone shortbow",1));
        } else if("Scurrius".equals(boss) && style==CombatStyle.MAGIC) {
            gear.set(SlotCriticality.WEAPON, new Item(28796,"Bone staff",1));
        }
        List<String> notes=new ArrayList<>();
        notes.add("Engine-only "+style.label()+" equipment search: Best Gear Setup's optimizer picks the worn gear from your bank; this is not a Wiki equipment recommendation.");
        if("Scurrius".equals(boss) && style==CombatStyle.RANGED)
            notes.add("Reference only: bone shortbow with rune arrows. Best in Bank wears a ranged weapon you actually own.");
        if("Scurrius".equals(boss) && style==CombatStyle.MAGIC)
            notes.add("Reference only: bone staff, which must already be charged. Best in Bank wears a magic weapon you actually own.");
        if(!borrowed.isEmpty()) notes.add("Encounter protection kept from the Wiki plans: "+String.join(", ",borrowed)+".");
        notes.add("Inventory is built from your bank by TPT (food, prayer, boosts, runes, escape); counts are TPT suggestions, not researched trip counts.");
        var profile=new Profile(boss,method,style.label(),reference,gear,Collections.nCopies(28,null),notes);
        return new Selection(profile,Authority.TPT_ENGINE_ONLY,reference);
    }
}
