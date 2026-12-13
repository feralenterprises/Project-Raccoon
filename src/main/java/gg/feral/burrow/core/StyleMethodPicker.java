package gg.feral.burrow.core;

import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import java.util.*;

/** W07: select a boss-specific, gear-backed combat method before strategy-only research.
 * Research gear is intentionally still provisional, never an approved bank recommendation.
 * An alternate style is NOT manufactured from a different boss's equipment. */
public final class StyleMethodPicker {
    private StyleMethodPicker() {}
    public enum Coverage { CATALOG_GEAR, ENGINE_ONLY, RESEARCH_GEAR, STRATEGY_ONLY }
    public static final class Choice {
	private final String method;
	private final Tier gearTier;
	private final Coverage coverage;
	private final boolean hybrid;
	public Choice(String method, Tier gearTier, Coverage coverage, boolean hybrid) {
		this.method = method;
		this.gearTier = gearTier;
		this.coverage = coverage;
		this.hybrid = hybrid;
	}
	public String method() { return method; }
	public Tier gearTier() { return gearTier; }
	public Coverage coverage() { return coverage; }
	public boolean hybrid() { return hybrid; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Choice)) return false;
		Choice o = (Choice) other;
		return java.util.Objects.equals(method, o.method) && java.util.Objects.equals(gearTier, o.gearTier) && java.util.Objects.equals(coverage, o.coverage) && hybrid == o.hybrid;
	}
	@Override public int hashCode() { return java.util.Objects.hash(method, gearTier, coverage, hybrid); }
	@Override public String toString() { return "Choice[" + "method=" + method + ", " + "gearTier=" + gearTier + ", " + "coverage=" + coverage + ", " + "hybrid=" + hybrid + "]"; }

        public boolean hasGear(){return gearTier!=null;}
        public String displayStatus() {return gg.feral.burrow.Java11Compat.on(coverage, __sel40 -> { switch (__sel40) {
case CATALOG_GEAR: return "Catalog gear plan";
case ENGINE_ONLY: return "Engine-only gear · trip supplies unverified";
case RESEARCH_GEAR: return "Research gear example · CHECK (not bank-approved)";
case STRATEGY_ONLY: return "Strategy research only · no approved gear plan";
default: throw new IncompatibleClassChangeError();
} });}
    }
    /** Existing source gear, existing provisional gear examples and explicitly researched strategy notes. */
    public static boolean isProvisional(String boss,String method,Tier tier) {
        return ResearchCombatLoadouts.find(boss,method,tier)!=null ||
            ResearchOutfitterAdditions.find(boss,method,tier)!=null;
    }
    public static boolean isEngineOnly(String boss,String method) {
        return GraardorEngineMethods.isEngineOnly(boss,method) || DagannothKingEngineMethods.isEngineOnly(boss,method)
            || EngineStyleMethods.isEngineOnly(boss,method);
    }
    public static Choice choose(String boss,CombatStyle style,String current,Tier preferred) {
        Objects.requireNonNull(boss);Objects.requireNonNull(style);Objects.requireNonNull(preferred);
        var candidates=new ArrayList<Choice>();
        for(String method:TieredOutfitterCatalog.methods(boss)) {
            var styles=MethodStyles.of(boss,method);
            if (!styles.uses(style)) continue;
            Tier gearTier=null;
            // Keep the current equipment tier where available. Never invent a missing tier.
            for(Tier t:new Tier[]{preferred,Tier.RECOMMENDED,Tier.ENTRY,Tier.OPTIMAL}) {
                if(TieredOutfitterCatalog.find(boss,method,t)!=null) {gearTier=t;break;}
            }
            Coverage coverage=gearTier==null?Coverage.STRATEGY_ONLY:isEngineOnly(boss,method)?Coverage.ENGINE_ONLY:
                isProvisional(boss,method,gearTier)?Coverage.RESEARCH_GEAR:Coverage.CATALOG_GEAR;
            candidates.add(new Choice(method,gearTier,coverage,styles.primary()!=style));
        }
        if(candidates.isEmpty())return null;
        // An explicit alternative (Dharok, phase method etc) survives a click on its own primary style.
        for(var c:candidates)if(c.method().equals(current) && !c.hybrid()) {
            // A style click should not stay trapped in a saved provisional illustration when
            // that same style now has an owned engine search. Explicit real methods still survive.
            boolean ownedSearch=c.coverage()==Coverage.RESEARCH_GEAR && candidates.stream()
                .anyMatch(other->!other.hybrid() && other.coverage()==Coverage.ENGINE_ONLY);
            if(!ownedSearch)return c;
        }
        // Prefer a genuine standalone gear plan over a hybrid and strategy-only entry.
        candidates.sort(Comparator.comparingInt((Choice c)->MethodStyles.of(boss,c.method()).hybrid()?1:0)
            .thenComparingInt(c->c.hybrid()?1:0)
            .thenComparingInt(c->c.coverage().ordinal())
            .thenComparingInt(c->c.gearTier()==preferred?0:1));
        // At the Kings (OUTFITTER-SWEEP-02 owner decision): a style change opens that style's King (Melee → Supreme,
        // Ranged → Prime, Magic → Rex). Re-choosing the same style (cycling the melee attack type) keeps an explicitly
        // selected King. A tribrid method has no single target and uses the normal ordering.
        String target=DagannothKingEngineMethods.target(boss,current);
        if(DagannothKingEngineMethods.BOSS.equals(boss)
                && (current==null || MethodStyles.of(boss,current).primary()!=style))
            target=DagannothKingEngineMethods.naturalTarget(style);
        if(target!=null) for(var c:candidates)
            if(!c.hybrid() && target.equals(DagannothKingEngineMethods.target(boss,c.method())))return c;
        return candidates.get(0);
    }
}
