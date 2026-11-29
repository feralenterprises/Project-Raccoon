package gg.feral.burrow.core;

import gg.feral.burrow.core.TieredOutfitterCatalog.Authority;
import gg.feral.burrow.core.TieredOutfitterCatalog.Selection;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Profile;
import java.util.Collections;
import java.util.List;

/**
 * Explicit engine-only Graardor pilot. This is equipment search, not a Wiki gear or complete trip preset.
 * Generalizing this to every encounter needs separate target, immunity, protection and route coverage.
 */
public final class GraardorEngineMethods {
    private GraardorEngineMethods() {}
    public static final String MAGIC="Magic · engine-only";
    public static final String RANGED="Ranged · engine-only";
    private static final String BOSS="General Graardor";
    public static boolean isEngineOnly(String boss,String method) {
        return BOSS.equals(boss) && (MAGIC.equals(method) || RANGED.equals(method));
    }
    public static List<String> methods(String boss) {
        return BOSS.equals(boss)?List.of(RANGED,MAGIC):List.of();
    }
    public static Selection find(String boss,String method,Tier tier) {
        if(!isEngineOnly(boss,method) || tier!=Tier.RECOMMENDED)return null;
        String style=MAGIC.equals(method)?"Magic":"Ranged";
        String reference="https://oldschool.runescape.wiki/w/General_Graardor/Strategies";
        var profile=new Profile(boss,method,style,reference,Collections.nCopies(11,null),Collections.nCopies(28,null),
            List.of("Engine-only equipment search; this is not a Wiki equipment recommendation.",
                "No researched trip inventory is attached: verify access, supplies, spell runes, switches and escape before leaving."));
        return new Selection(profile,Authority.TPT_ENGINE_ONLY,reference);
    }
}
