package gg.feral.burrow.core;

import java.util.*;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import gg.feral.burrow.gearlab.TptOptimizerBridge;

/** Physical directional equipment actions, including automatic two-handed displacement.
 * Enumerates changed-slot orders (at most 2^11 states), minimizing peak carried gear cells.
 * Ammo is one carried stack; quantities are checked separately by the allocation ledger. */
final class HybridTransitions {
    private HybridTransitions() {}
    static final class Result {
	private final boolean verified;
	private final int actions;
	private final int freeSlotsNeeded;
	private final List<String> order;
	public Result(boolean verified, int actions, int freeSlotsNeeded, List<String> order) {
		this.verified = verified;
		this.actions = actions;
		this.freeSlotsNeeded = freeSlotsNeeded;
		this.order = order;
	}
	public boolean verified() { return verified; }
	public int actions() { return actions; }
	public int freeSlotsNeeded() { return freeSlotsNeeded; }
	public List<String> order() { return order; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Result)) return false;
		Result o = (Result) other;
		return verified == o.verified && actions == o.actions && freeSlotsNeeded == o.freeSlotsNeeded && java.util.Objects.equals(order, o.order);
	}
	@Override public int hashCode() { return java.util.Objects.hash(verified, actions, freeSlotsNeeded, order); }
	@Override public String toString() { return "Result[" + "verified=" + verified + ", " + "actions=" + actions + ", " + "freeSlotsNeeded=" + freeSlotsNeeded + ", " + "order=" + order + "]"; }
}
    private static final class State {
	private final List<Item> worn;
	private final int peak;
	private final List<String> order;
	public State(List<Item> worn, int peak, List<String> order) {
		this.worn = worn;
		this.peak = peak;
		this.order = order;
	}
	public List<Item> worn() { return worn; }
	public int peak() { return peak; }
	public List<String> order() { return order; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof State)) return false;
		State o = (State) other;
		return java.util.Objects.equals(worn, o.worn) && peak == o.peak && java.util.Objects.equals(order, o.order);
	}
	@Override public int hashCode() { return java.util.Objects.hash(worn, peak, order); }
	@Override public String toString() { return "State[" + "worn=" + worn + ", " + "peak=" + peak + ", " + "order=" + order + "]"; }
}
    static Result between(List<Item> from,List<Item> to,List<HybridRosters.Stage> stages) {
        Map<Integer,Item> union=new HashMap<>();
        for(var stage:stages)for(Item i:stage.gear())if(i!=null)union.put(i.id(),i);
        int initial=carried(union,from);List<Integer> slots=new ArrayList<>();
        for(int k=0;k<11;k++)if(!same(from.get(k),to.get(k))) {
            if(k==6 && to.get(k)==null && twoHanded(to.get(4)))continue; // weapon action removes shield
            slots.add(k);
        }
        Map<Integer,State> states=new HashMap<>();states.put(0,new State(new ArrayList<>(from),initial,List.of()));
        int end=(1<<slots.size())-1;
        for(int mask=0;mask<=end;mask++) {
            State state=states.get(mask);if(state==null)continue;
            for(int n=0;n<slots.size();n++)if((mask&(1<<n))==0) {
                int slot=slots.get(n);Item target=to.get(slot);var worn=new ArrayList<>(state.worn());
                List<String> order=new ArrayList<>(state.order());
                if(!same(worn.get(slot),target)) {
                    if(target!=null && worn.stream().anyMatch(i->same(i,target)))continue;
                    if(target!=null && (!union.containsKey(target.id()) || TptOptimizerBridge.catalogEntryFor(target.id())==null))continue;
                    worn.set(slot,target);
                    if(slot==4 && twoHanded(target))worn.set(6,null);
                    if(slot==6 && target!=null && twoHanded(worn.get(4)))worn.set(4,null);
                    order.add(target==null?"Remove "+state.worn().get(slot).name():"Equip "+target.name());
                }
                int next=mask|(1<<n),peak=Math.max(state.peak(),carried(union,worn));var old=states.get(next);
                if(old==null || peak<old.peak() || peak==old.peak() && order.size()<old.order().size())
                    states.put(next,new State(worn,peak,List.copyOf(order)));
            }
        }
        State result=states.get(end);
        if(result==null || !equal(result.worn(),to))return new Result(false,0,0,List.of("Unverified equipment transition"));
        return new Result(true,result.order().size(),Math.max(0,result.peak()-initial),result.order());
    }
    private static int carried(Map<Integer,Item> union,List<Item> worn){
        Set<Integer> held=new HashSet<>();for(Item i:worn)if(i!=null)held.add(i.id());
        return (int)union.keySet().stream().filter(id->!held.contains(id)).count();
    }
    private static boolean twoHanded(Item item){var d=item==null?null:TptOptimizerBridge.catalogEntryFor(item.id());return d!=null && d.isTwoHanded();}
    private static boolean same(Item a,Item b){return a==null?b==null:b!=null && a.id()==b.id();}
    private static boolean equal(List<Item> a,List<Item> b){for(int k=0;k<11;k++)if(!same(a.get(k),b.get(k)))return false;return true;}
}
