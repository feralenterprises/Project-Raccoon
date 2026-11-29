package gg.feral.burrow.core;

import gg.feral.burrow.core.TieredOutfitterCatalog.Authority;
import gg.feral.burrow.core.TieredOutfitterCatalog.Selection;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Profile;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Explicit single-king equipment searches; these are not researched trip presets. */
public final class DagannothKingEngineMethods {
    private DagannothKingEngineMethods() {}
    public static final String BOSS="Dagannoth Kings";
    private static final String SOURCE="https://oldschool.runescape.wiki/w/Dagannoth_Kings/Strategies";
    public static final String REX_MELEE="Rex · Melee (engine-only)";
    public static final String REX_RANGED="Rex · Ranged (engine-only)";
    public static final String PRIME_MELEE="Prime · Melee (engine-only)";
    public static final String PRIME_MAGIC="Prime · Magic (engine-only)";
    public static final String SUPREME_RANGED="Supreme · Ranged (engine-only)";
    public static final String SUPREME_MAGIC="Supreme · Magic (engine-only)";
    private static final List<String> METHODS=List.of(REX_MELEE,REX_RANGED,PRIME_MELEE,PRIME_MAGIC,
        SUPREME_RANGED,SUPREME_MAGIC);
    private static final Map<String,String> TARGETS=Map.of(
        REX_MELEE,"dagannoth rex",REX_RANGED,"dagannoth rex",
        PRIME_MELEE,"dagannoth prime",PRIME_MAGIC,"dagannoth prime",
        SUPREME_RANGED,"dagannoth supreme",SUPREME_MAGIC,"dagannoth supreme",
        "Rex safespot with Guthan healing switch","dagannoth rex",
        "Prime, ranged","dagannoth prime","Supreme, melee","dagannoth supreme");
    private static final Map<String,String> STYLES=Map.of(
        REX_MELEE,"Melee",REX_RANGED,"Ranged",PRIME_MELEE,"Melee",PRIME_MAGIC,"Magic",
        SUPREME_RANGED,"Ranged",SUPREME_MAGIC,"Magic");
    public static List<String> methods(String boss) {return BOSS.equals(boss)?METHODS:List.of();}
    /**
     * OUTFITTER-SWEEP-02 (owner decision 2026-11-17): a style button opens the King that style is meant for —
     * Melee → Supreme, Ranged → Prime, Magic → Rex. An explicitly chosen King is kept only while the style is unchanged
     * (re-clicking Melee to cycle the attack type).
     */
    public static String naturalTarget(gg.feral.burrow.core.CombatStyle style) {
        if(style==null)return null;
        return gg.feral.burrow.Java11Compat.on(style, __sel41 -> { switch (__sel41) {
case MELEE: return "dagannoth supreme";
case RANGED: return "dagannoth prime";
case MAGIC: return "dagannoth rex";
default: throw new IncompatibleClassChangeError();
} });
    }
    public static boolean isEngineOnly(String boss,String method) {
        return BOSS.equals(boss) && method!=null && STYLES.containsKey(method);
    }
    /** Null for the tribrid method: a single primary target would misrepresent that plan. */
    public static String target(String boss,String method) {
        return BOSS.equals(boss) && method!=null?TARGETS.get(method):null;
    }
    public static String shortTarget(String boss,String method) {
        String target=target(boss,method);
        return target==null?null:target.substring("dagannoth ".length());
    }
    public static Selection find(String boss,String method,Tier tier) {
        if(!isEngineOnly(boss,method) || tier!=Tier.RECOMMENDED)return null;
        var profile=new Profile(boss,method,STYLES.get(method),SOURCE,
            Collections.nCopies(11,null),Collections.nCopies(28,null),
            List.of("Engine-only equipment search for "+target(boss,method)+"; this is not a Wiki equipment recommendation.",
                "No researched trip inventory is attached. Check the Waterbirth route, antipoison, supplies, runes, switches, other kings and escape."));
        return new Selection(profile,Authority.TPT_ENGINE_ONLY,SOURCE);
    }
}
