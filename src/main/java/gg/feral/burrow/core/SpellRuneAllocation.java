package gg.feral.burrow.core;

import java.util.*;

/** Physical loose/pouch allocation for the selected Zulrah spell; combination units are spent once.
 * Elemental pairs: OSRS Wiki Combination rune, reviewed 2026-11-08. No charges are inferred. */
final class SpellRuneAllocation {
    private SpellRuneAllocation() {}
    static final Map<Integer,Set<Integer>> COMBINATIONS=Map.of(
        4695,Set.of(556,555),4696,Set.of(556,557),4698,Set.of(555,557),
        4694,Set.of(554,555),4697,Set.of(556,554),4699,Set.of(557,554));
    private static final Set<Integer> ELEMENTS=Set.of(554,555,556,557);
    static final class Allocation {
	private final int casts;
	private final Map<Integer,Integer> loose;
	private final Map<Integer,Integer> pouch;
	public Allocation(int casts, Map<Integer,Integer> loose, Map<Integer,Integer> pouch) {
		this.casts = casts;
		this.loose = loose;
		this.pouch = pouch;
	}
	public int casts() { return casts; }
	public Map<Integer,Integer> loose() { return loose; }
	public Map<Integer,Integer> pouch() { return pouch; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Allocation)) return false;
		Allocation o = (Allocation) other;
		return casts == o.casts && java.util.Objects.equals(loose, o.loose) && java.util.Objects.equals(pouch, o.pouch);
	}
	@Override public int hashCode() { return java.util.Objects.hash(casts, loose, pouch); }
	@Override public String toString() { return "Allocation[" + "casts=" + casts + ", " + "loose=" + loose + ", " + "pouch=" + pouch + "]"; }
}
    static Allocation allocate(Map<Integer,Integer> perCast,int wanted,Map<Integer,Integer> loose,Map<Integer,Integer> pouch) {
        if(perCast==null)return new Allocation(0,Map.of(),Map.of());
        for(int casts=wanted;casts>0;casts--) {
            Map<Integer,Integer> need=new TreeMap<>();final int n=casts;
            perCast.forEach((id,count)->need.put(id,Math.multiplyExact(count,n)));
            Map<Integer,Integer> l=new HashMap<>(loose),p=new HashMap<>(pouch),usedL=new TreeMap<>(),usedP=new TreeMap<>();
            // Non-elemental requirements cannot be substituted by a combination rune.
            for(int id:new ArrayList<>(need.keySet()))if(!ELEMENTS.contains(id))spend(id,need.get(id),Set.of(id),need,l,p,usedL,usedP);
            Set<Integer> elements=new HashSet<>(need.keySet());elements.retainAll(ELEMENTS);
            // All mapped combat spells need at most two elemental types. A pair covering both
            // has no competing use: spending one decreases both requirements by one.
            for(int id:new TreeSet<>(COMBINATIONS.keySet()))if(elements.containsAll(COMBINATIONS.get(id)))
                spend(id,COMBINATIONS.get(id).stream().mapToInt(e->need.getOrDefault(e,0)).max().orElse(0),COMBINATIONS.get(id),need,l,p,usedL,usedP);
            for(int element:new TreeSet<>(elements)) {
                spend(element,need.getOrDefault(element,0),Set.of(element),need,l,p,usedL,usedP);
                for(int id:new TreeSet<>(COMBINATIONS.keySet()))if(COMBINATIONS.get(id).contains(element))
                    spend(id,need.getOrDefault(element,0),COMBINATIONS.get(id),need,l,p,usedL,usedP);
            }
            if(need.values().stream().allMatch(x->x<=0)) {
                // If loose runes alone fund the same casts in as few slots, spare the pouch.
                if (!usedP.isEmpty()) {
                    var without=allocate(perCast,casts,loose,Map.of());
                    if (without.casts()==casts && without.loose().size()<=usedL.size()+1) return without;
                }
                return new Allocation(casts,Map.copyOf(usedL),Map.copyOf(usedP));
            }
        }
        return new Allocation(0,Map.of(),Map.of());
    }
    private static void spend(int id,int requested,Set<Integer> covers,Map<Integer,Integer> need,
                              Map<Integer,Integer> loose,Map<Integer,Integer> pouch,Map<Integer,Integer> usedL,Map<Integer,Integer> usedP) {
        if(requested<=0)return;
        int fromP=Math.min(requested,pouch.getOrDefault(id,0));
        int fromL=Math.min(requested-fromP,loose.getOrDefault(id,0));
        if(fromP>0){pouch.put(id,pouch.get(id)-fromP);usedP.merge(id,fromP,Integer::sum);}
        if(fromL>0){loose.put(id,loose.get(id)-fromL);usedL.merge(id,fromL,Integer::sum);}
        for(int element:covers)need.computeIfPresent(element,(k,v)->Math.max(0,v-fromP-fromL));
    }
}
