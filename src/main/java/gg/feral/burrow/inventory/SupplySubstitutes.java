package gg.feral.burrow.inventory;

import gg.feral.burrow.inventory.SupplyCatalog.Family;
import gg.feral.burrow.inventory.SupplyCatalog.Item;
import gg.feral.burrow.inventory.SupplyCatalog.Role;
import java.util.*;

/**
 * TPT-INVENTORY-W07: when a Wiki plan names a supply the bank does not hold, pick an OWNED supply that does the same
 * job, so the inventory shows (and Bank O withdraws) something the player actually has.
 *
 * <p>Rules, all explicit:
 * <ul>
 * <li>Food: any owned non-potion food; the highest fixed heal first. A missing brew may become fish (marked weaker);
 * fish never become brews.</li>
 * <li>Prayer: prayer potion and super restore stand in for each other (a prayer potion does not restore other stats).</li>
 * <li>Poison and dragonfire protection: only the same or a stronger protection.</li>
 * <li>Boosts: a potion that raises every offensive skill the planned one does (a super combat covers a super attack;
 * a ranging potion covers a bastion, marked weaker for its missing Defence).</li>
 * </ul>
 * Movement consumables use restoration and depletion reduction. The final inventory pass budgets the encounter.
 * Teleports, keys, route items and switches are allocated by their existing equipment and access rules.
 */
public final class SupplySubstitutes {
    private SupplySubstitutes() {}

    /** {@code equivalent}: as good or better for its job; otherwise the plan says what is weaker. */
    public static final class Choice {
	private final Item item;
	private final Family family;
	private final boolean equivalent;
	private final String note;
	public Choice(Item item, Family family, boolean equivalent, String note) {
		this.item = item;
		this.family = family;
		this.equivalent = equivalent;
		this.note = note;
	}
	public Item item() { return item; }
	public Family family() { return family; }
	public boolean equivalent() { return equivalent; }
	public String note() { return note; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Choice)) return false;
		Choice o = (Choice) other;
		return java.util.Objects.equals(item, o.item) && java.util.Objects.equals(family, o.family) && equivalent == o.equivalent && java.util.Objects.equals(note, o.note);
	}
	@Override public int hashCode() { return java.util.Objects.hash(item, family, equivalent, note); }
	@Override public String toString() { return "Choice[" + "item=" + item + ", " + "family=" + family + ", " + "equivalent=" + equivalent + ", " + "note=" + note + "]"; }
}

    /** Best usable owned supply for the same job, including better doses within the planned family. */
    public static Optional<Choice> bestOwned(int plannedId,Map<Integer,Integer> available) {
        return bestOwned(plannedId,available,false);
    }
    /** {@code freeToPlayOnly} keeps members consumables out of a free-to-play boss inventory. */
    public static Optional<Choice> bestOwned(int plannedId,Map<Integer,Integer> available,boolean freeToPlayOnly) {
        Family pf=SupplyCatalog.family(plannedId).orElse(null);
        if(pf==null)return Optional.empty();
        Item planned=SupplyCatalog.item(plannedId).orElse(pf.primary());
        Choice best=null;double score=Double.NEGATIVE_INFINITY;
        for(Family f:SupplyCatalog.families()) {
            if(f.role()!=pf.role())continue;
            // Do not change the brew/stat-restoration balance of a curated kit.
            if(pf.role()==Role.FOOD && (pf.potion() || f.potion()))continue;
            Boolean same=f==pf?Boolean.TRUE:compatible(pf,planned,f);
            if(!Boolean.TRUE.equals(same))continue;
            for(Item it:f.items())if(available.getOrDefault(it.id(),0)>0 && (!freeToPlayOnly || SupplyCatalog.freeToPlay(it.id()))) {
                double value=rank(f,it)+(it.id()==plannedId?0.001:0);
                if(pf.role()==Role.ANTIPOISON){
                    double minutes=pf.key().contains("venom")?gg.feral.burrow.Java11Compat.onDouble(f.key(), __sel11 -> { switch (__sel11) {
case "extantivenom+": return 6;
case "antivenom+": return 3;
case "antivenom": return 0.6;
default: return 0;
} }):"extantivenom+".equals(f.key())?15:f.potency();
                    value=it.doses()*minutes+(it.id()==plannedId?0.001:0);
                }
                if(pf.role()==Role.ANTIFIRE) {
                    double minutes=gg.feral.burrow.Java11Compat.onDouble(f.key(), __sel12 -> { switch (__sel12) {
case "extsuperantifire": case "antifire": return 6;
case "superantifire": return 3;
case "extantifire": return 12;
default: return 0;
} });
                    value=it.doses()*minutes+(it.id()==plannedId?0.001:0);
                }
                if(pf.role()==Role.PRAYER)value=it.doses()*10+("restore".equals(f.key())?1:0)+(it.id()==plannedId?0.001:0);
                if(value>score){score=value;best=new Choice(it,f,true,note(pf,planned,f,it,true));}
            }
        }
        return Optional.ofNullable(best);
    }

    /** Highest fixed healing per inventory position among the catalog's owned, non-potion foods. */
    public static Optional<Item> bestFood(Map<Integer,Integer> available) {
        return bestFood(available,false);
    }
    public static Optional<Item> bestFood(Map<Integer,Integer> available,boolean freeToPlayOnly) {
        Item best=null;
        for(Family f:SupplyCatalog.families())if(f.role()==Role.FOOD && !f.potion())
            for(Item it:f.items())if(available.getOrDefault(it.id(),0)>0
                && (!freeToPlayOnly || SupplyCatalog.freeToPlay(it.id()))
                && (best==null || it.heal()>best.heal()))best=it;
        return Optional.ofNullable(best);
    }

    private static final List<String> ANTIPOISON_STRENGTH=List.of("extantivenom+","antivenom+","antivenom","antidote++","antidote+","superantipoison","antipoison");
    private static final List<String> ANTIFIRE_STRENGTH=List.of("extsuperantifire","superantifire","extantifire","antifire");

    /**
     * Protection grade. An "extended" potion lasts longer but protects no better than its ordinary form, so a guide
     * that lists the extended potion must not block an account holding the ordinary one of the same grade.
     */
    private static int grade(List<String> strength,String key) {
        int at=strength.indexOf(key);
        if(at<0)return -1;
        return strength.indexOf(gg.feral.burrow.Java11Compat.on(key, __sel13 -> { switch (__sel13) {
case "extsuperantifire": return "superantifire";
case "extantifire": return "antifire";
case "extantivenom+": return "antivenom+";
default: return key;
} }));
    }

    /** Best owned substitute with at least {@code need} items of one ID, or empty. Same-family doses are not offered here. */
    public static Optional<Choice> find(int plannedId, Map<Integer,Integer> available, int need) {
        return find(plannedId,available,need,null);
    }

    /**
     * FGL-P0-INTELLIGENCE-REPAIR: the offensive skills (A, S, R, M) a single-style plan actually attacks with, or null
     * when the plan is multi-style and every boosted skill may matter.
     */
    public static Set<Character> offensiveSkills(String style) {
        if(style==null) return null;
        return gg.feral.burrow.Java11Compat.on(style, __sel14 -> { switch (__sel14) {
case "Melee": return Set.of('A','S');
case "Ranged": return Set.of('R');
case "Magic": return Set.of('M');
default: return null;
} });
    }

    /**
     * Skills of a boost family that help a plan attacking with {@code offensive}: its own offensive skills plus Defence.
     * Null {@code offensive} keeps every boosted skill (multi-style plans).
     */
    public static Set<Character> usefulBoosts(Family f, Set<Character> offensive) {
        Set<Character> b=new HashSet<>(SupplyCatalog.boosts(f));
        if(offensive!=null) b.removeIf(c->c!='D' && !offensive.contains(c));
        return b;
    }

    /**
     * As {@link #find(int, Map, int)}, but for a single-style plan a boost substitute must cover what the planned potion
     * does FOR THAT STYLE. A Ranging potion never stands in for a Divine bastion in a Melee plan: the only part of the
     * bastion a Melee plan uses is its Defence boost, which a Ranging potion does not give.
     */
    public static Optional<Choice> find(int plannedId, Map<Integer,Integer> available, int need, Set<Character> offensive) {
        return find(plannedId,available,need,offensive,false);
    }
    public static Optional<Choice> find(int plannedId, Map<Integer,Integer> available, int need, Set<Character> offensive,
                                        boolean freeToPlayOnly) {
        Family pf=SupplyCatalog.family(plannedId).orElse(null);
        if(pf==null || available==null) return Optional.empty();
        Item planned=SupplyCatalog.item(plannedId).orElse(pf.primary());
        Choice best=null; double bestScore=Double.NEGATIVE_INFINITY;
        for(Family f:SupplyCatalog.families()) {
            if(f==pf || f.role()!=pf.role()) continue;
            Boolean equivalent=pf.role()==Role.BOOST && offensive!=null ? styleCompatible(pf,f,offensive) : compatible(pf,planned,f);
            if(equivalent==null) continue;
            for(Item it:f.items()) {
                if(freeToPlayOnly && !SupplyCatalog.freeToPlay(it.id())) continue;
                if(available.getOrDefault(it.id(),0)<Math.max(1,need)) continue;
                int restoration = SupplyCatalog.energyPerDose(f);
                double score = (equivalent ? 1000 : 0) + (restoration == 0 ? rank(f,it)
                    : it.doses() * (restoration + 10 * SupplyCatalog.drainReductionMinutesPerDose(f)));
                if(score>bestScore) { bestScore=score; best=new Choice(it,f,equivalent,note(pf,planned,f,it,equivalent)); }
            }
        }
        return Optional.ofNullable(best);
    }

    /** Style-aware boost rule: null = not a substitute for this style, TRUE = covers every useful skill, FALSE = weaker. */
    static Boolean styleCompatible(Family pf, Family f, Set<Character> offensive) {
        var want=usefulBoosts(pf,offensive); var have=usefulBoosts(f,offensive);
        if(want.isEmpty() || have.isEmpty()) return null;
        Set<Character> wantOffensive=new HashSet<>(want); wantOffensive.remove('D');
        if(wantOffensive.isEmpty()) return have.contains('D') ? Boolean.TRUE : null;
        if(!have.containsAll(wantOffensive)) return null;
        return have.containsAll(want);
    }

    /** True when a boost family raises nothing a plan attacking with {@code offensive} uses (no own skill, no Defence). */
    public static boolean irrelevantBoost(int itemId, Set<Character> offensive) {
        if(offensive==null) return false;
        var f=SupplyCatalog.family(itemId).orElse(null);
        return f!=null && f.role()==Role.BOOST && !SupplyCatalog.boosts(f).isEmpty() && usefulBoosts(f,offensive).isEmpty();
    }

    /** True when a boost raises an offensive skill of another style (e.g. a bastion's Ranged boost in a Melee plan). */
    public static boolean crossStyleBoost(int itemId, Set<Character> offensive) {
        if(offensive==null) return false;
        var f=SupplyCatalog.family(itemId).orElse(null);
        if(f==null || f.role()!=Role.BOOST) return false;
        for(char c:SupplyCatalog.boosts(f)) if(c!='D' && !offensive.contains(c)) return true;
        return false;
    }

    /**
     * Best owned boost of the plan's own style when the planned boost belongs to another style and nothing of the
     * same job is owned. FALSE equivalence unless it covers every own offensive skill and Defence.
     */
    public static Optional<Choice> bestStyleBoost(int plannedId, Map<Integer,Integer> available, int need, Set<Character> offensive) {
        return bestStyleBoost(plannedId,available,need,offensive,false);
    }
    public static Optional<Choice> bestStyleBoost(int plannedId, Map<Integer,Integer> available, int need, Set<Character> offensive,
                                                 boolean freeToPlayOnly) {
        if(offensive==null || available==null) return Optional.empty();
        Item planned=SupplyCatalog.item(plannedId).orElse(null);
        Choice best=null; double bestScore=Double.NEGATIVE_INFINITY;
        for(Family f:SupplyCatalog.families()) {
            if(f.role()!=Role.BOOST) continue;
            var useful=usefulBoosts(f,offensive);
            Set<Character> own=new HashSet<>(useful); own.remove('D');
            if(own.isEmpty()) continue;
            boolean full=useful.containsAll(offensive) && useful.contains('D');
            for(Item it:f.items()) {
                if(freeToPlayOnly && !SupplyCatalog.freeToPlay(it.id())) continue;
                if(available.getOrDefault(it.id(),0)<Math.max(1,need)) continue;
                double score=own.size()*100+(useful.contains('D')?50:0)+rank(f,it);
                if(score>bestScore) {
                    bestScore=score;
                    best=new Choice(it,f,full,"Owned "+it.name()+" for this plan's own style instead of "
                        +(planned==null?"the planned boost":planned.name())+": "+f.effect());
                }
            }
        }
        return Optional.ofNullable(best);
    }

    /** null = not a substitute; TRUE = as good or better; FALSE = usable but weaker (said in the note). */
    static Boolean compatible(Family pf, Item planned, Family f) {
        switch (pf.role()) {
case FOOD: {
                // Fish never become brews (brews drain Attack, Strength, Magic and Ranged). A missing brew may become
                // owned fish, always marked weaker: one fish is one heal, a brew is four doses.
                if(f.potion()) return null;
                if(pf.potion()) return Boolean.FALSE;
                int want=planned.heal(), have=f.primary().heal();
                if(want<=0 || have<=0) return Boolean.FALSE; // variable healing: cannot prove it is as good
                return have>=want;
            }
case PRAYER: {
                // A super restore does everything a prayer potion does and 1 more point; the reverse loses stat restore.
                return "restore".equals(f.key());
            }
case ANTIPOISON: {
                // A sac covers ordinary poison, never a required anti-venom dose or stronger potion grade.
                if (pf == SupplyCatalog.ANTIPOISON && f == SupplyCatalog.ARAXYTE_VENOM_SAC) return Boolean.TRUE;
                int a=grade(ANTIPOISON_STRENGTH,pf.key()), b=grade(ANTIPOISON_STRENGTH,f.key());
                return a<0 || b<0 || b>a ? null : Boolean.TRUE;
            }
case ANTIFIRE: {
                int a=grade(ANTIFIRE_STRENGTH,pf.key()), b=grade(ANTIFIRE_STRENGTH,f.key());
                return a<0 || b<0 || b>a ? null : Boolean.TRUE;
            }
case BOOST: {
                // Must raise every OFFENSIVE skill the planned potion raises; missing only its Defence boost is weaker.
                var want=SupplyCatalog.boosts(pf); var have=SupplyCatalog.boosts(f);
                if(want.isEmpty()) return null;
                Set<Character> offensive=new HashSet<>(want); offensive.remove('D');
                if(offensive.isEmpty()) return have.contains('D') ? Boolean.TRUE : null;
                if(!have.containsAll(offensive)) return null;
                return have.containsAll(want);
            }
case UTILITY: {
                int needEnergy = SupplyCatalog.energyPerDose(pf);
                if (needEnergy > 0 && pf != SupplyCatalog.GUTHIX_REST && f != SupplyCatalog.GUTHIX_REST) {
                    int suppliedEnergy = SupplyCatalog.energyPerDose(f);
                    if (suppliedEnergy == 0) return null;
                    return suppliedEnergy >= needEnergy && SupplyCatalog.drainReductionMinutesPerDose(f)
                        >= SupplyCatalog.drainReductionMinutesPerDose(pf);
                }
                // Rune pouches: a divine pouch does everything a regular one does; the reverse holds one rune type fewer.
                if("runepouch".equals(pf.key()) && "divinerunepouch".equals(f.key())) return Boolean.TRUE;
                if("divinerunepouch".equals(pf.key()) && "runepouch".equals(f.key())) return Boolean.FALSE;
                return null;
            }
default: { return null; }
}
    }

    private static double rank(Family f, Item it) {
        if(f.role()==Role.FOOD) return it.heal()>0?it.heal():15; // variable heal ranked below fixed 16+
        // Potions: more doses first, then the more potent family, then the fewest extra boosted skills.
        return it.doses()*10+f.potency()-SupplyCatalog.boosts(f).size()*0.1;
    }

    private static String note(Family pf, Item planned, Family f, Item it, boolean equivalent) {
        String base="Owned "+it.name()+" instead of "+planned.name();
        if(pf.role()==Role.FOOD && planned.heal()>0 && it.heal()>0)
            return base+" (heals "+it.heal()+" vs "+planned.heal()+")";
        if(pf.role()==Role.PRAYER && !equivalent) return base+" (does not restore other stats)";
        if(pf.role()==Role.FOOD && pf.potion()) return base+" (weaker: a brew heals over 4 doses"+(it.heal()>0?"; this heals "+it.heal():"")+")";
        if(pf.role()==Role.BOOST && !equivalent) return base+" (weaker: no Defence boost)";
        if (SupplyCatalog.energyPerDose(pf) > 0 && SupplyCatalog.drainReductionMinutesPerDose(pf) > 0
            && SupplyCatalog.drainReductionMinutesPerDose(f) == 0)
            return base + ". " + f.effect() + ". Running still drains energy at the usual rate.";
        if("divinerunepouch".equals(pf.key()) && !equivalent) return base+" (holds three rune types, not four)";
        return base+(equivalent?"":" (weaker)")+": "+f.effect();
    }
}
