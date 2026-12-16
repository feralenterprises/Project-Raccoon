package gg.feral.burrow.core;

import java.util.*;

/**
 * Build 19: one coherent BANK + INVENTORY + EQUIPMENT observation taken on the RuneLite client
 * thread in a single tick. Holds item IDs and quantities only; no account identity or names.
 *
 * <p>Positive observations only: an item absent from this evidence is "not observed", never
 * "confirmed missing". {@link Population} records how strongly the bank container's population was
 * witnessed; {@code stale} is set when inventory/worn gear changed after the bank closed.
 */
public final class BankEvidence {
	private final Map<Integer,Integer> bank;
	private final Map<Integer,Integer> inventory;
	private final Map<Integer,Integer> equipment;
	private final Population population;
	private final long observedAtMillis;
	private final boolean bankStillOpen;
	private final boolean stale;
	private final /** CP-1: when inventory+worn were last re-read live after bank close (0 = with the bank). */ long carriedAtMillis;
	private final /** TPT-BGS-W04: both carried containers were actually read. False = UNKNOWN, never "empty". */ boolean carriedObserved;
	public Map<Integer,Integer> bank() { return bank; }
	public Map<Integer,Integer> inventory() { return inventory; }
	public Map<Integer,Integer> equipment() { return equipment; }
	public Population population() { return population; }
	public long observedAtMillis() { return observedAtMillis; }
	public boolean bankStillOpen() { return bankStillOpen; }
	public boolean stale() { return stale; }
	public /** CP-1: when inventory+worn were last re-read live after bank close (0 = with the bank). */ long carriedAtMillis() { return carriedAtMillis; }
	public /** TPT-BGS-W04: both carried containers were actually read. False = UNKNOWN, never "empty". */ boolean carriedObserved() { return carriedObserved; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof BankEvidence)) return false;
		BankEvidence o = (BankEvidence) other;
		return java.util.Objects.equals(bank, o.bank) && java.util.Objects.equals(inventory, o.inventory) && java.util.Objects.equals(equipment, o.equipment) && java.util.Objects.equals(population, o.population) && observedAtMillis == o.observedAtMillis && bankStillOpen == o.bankStillOpen && stale == o.stale && java.util.Objects.equals(carriedAtMillis, o.carriedAtMillis) && java.util.Objects.equals(carriedObserved, o.carriedObserved);
	}
	@Override public int hashCode() { return java.util.Objects.hash(bank, inventory, equipment, population, observedAtMillis, bankStillOpen, stale, carriedAtMillis, carriedObserved); }
	@Override public String toString() { return "BankEvidence[" + "bank=" + bank + ", " + "inventory=" + inventory + ", " + "equipment=" + equipment + ", " + "population=" + population + ", " + "observedAtMillis=" + observedAtMillis + ", " + "bankStillOpen=" + bankStillOpen + ", " + "stale=" + stale + ", " + "carriedAtMillis=" + carriedAtMillis + ", " + "carriedObserved=" + carriedObserved + "]"; }

    /** CP-1 shape: carried containers observed with the bank. */
    public BankEvidence(Map<Integer,Integer> bank, Map<Integer,Integer> inventory,
                        Map<Integer,Integer> equipment, Population population,
                        long observedAtMillis, boolean bankStillOpen, boolean stale, long carriedAtMillis) {
        this(bank,inventory,equipment,population,observedAtMillis,bankStillOpen,stale,carriedAtMillis,true);
    }
    /** Pre-CP-1 shape: inventory and worn gear were read together with the bank. */
    public BankEvidence(Map<Integer,Integer> bank, Map<Integer,Integer> inventory,
                        Map<Integer,Integer> equipment, Population population,
                        long observedAtMillis, boolean bankStillOpen, boolean stale) {
        this(bank,inventory,equipment,population,observedAtMillis,bankStillOpen,stale,0L);
    }
    public enum Population {
        /** Two identical consecutive tick reads AND container length >= RuneLite tab-count varbits. */
        STABLE_TAB_COUNTS_CONSISTENT,
        /** Two identical consecutive tick reads; tab-count witness unavailable. */
        STABLE_READ,
        /** A single read (offline fixtures). */
        SINGLE_READ,
        /**
         * Durable historical Bank Memory from ConfigManager (last accepted full scan).
         * Usable for read-only Best in Bank loadout planning when the bank is closed.
         * NEVER authorizes withdrawable stock, O tags, or freeze-gate withdrawals.
         */
        HISTORICAL_ARCHIVE
    }
    public BankEvidence(Map<Integer,Integer> bank, Map<Integer,Integer> inventory, Map<Integer,Integer> equipment, Population population, long observedAtMillis, boolean bankStillOpen, boolean stale, /** CP-1: when inventory+worn were last re-read live after bank close (0 = with the bank). */ long carriedAtMillis, /** TPT-BGS-W04: both carried containers were actually read. False = UNKNOWN, never "empty". */ boolean carriedObserved) {
        bank=Map.copyOf(bank); inventory=Map.copyOf(inventory); equipment=Map.copyOf(equipment);
        Objects.requireNonNull(population);
        for(var m:List.of(bank,inventory,equipment))
            for(var e:m.entrySet()) if(e.getKey()<=0 || e.getValue()<=0)
                throw new IllegalArgumentException("positive item observations only");
		this.bank = bank;
		this.inventory = inventory;
		this.equipment = equipment;
		this.population = population;
		this.observedAtMillis = observedAtMillis;
		this.bankStillOpen = bankStillOpen;
		this.stale = stale;
		this.carriedAtMillis = carriedAtMillis;
		this.carriedObserved = carriedObserved;
	}
    public static BankEvidence fixture(Map<Integer,Integer> combined) {
        return new BankEvidence(combined,Map.of(),Map.of(),Population.SINGLE_READ,0L,true,false);
    }
    /**
     * Hydrate closed-bank planning evidence from durable Bank Memory.
     * Always {@code bankStillOpen=false}. Marks {@code stale} when the 7-day reminder is due.
     * Never proves currently withdrawable stock.
     */
    public static BankEvidence fromHistoricalBankMemory(PathfinderAccountArchive.BankMemory memory, long nowMillis) {
        Objects.requireNonNull(memory, "memory");
        if (nowMillis <= 0 || memory.observedAtMillis() <= 0)
            throw new IllegalArgumentException("historical bank memory requires positive timestamps");
        boolean aged = memory.reminderDue(nowMillis);
        return new BankEvidence(
            memory.bankItems(), Map.of(), Map.of(),
            Population.HISTORICAL_ARCHIVE,
            memory.observedAtMillis(),
            false,
            aged,
            0L,
            false); // TPT-BGS-W04: Bank Memory holds no worn/inventory items; they are unknown until read live.
    }
    public enum OwnershipState { UNKNOWN, EMPTY, STALE, VERIFIED }
    /** Ownership evidence is separate from authorization to withdraw now. */
    public OwnershipState ownershipState() {
        if(!planningInput())return OwnershipState.UNKNOWN;
        if(stale)return OwnershipState.STALE;
        if(bank.isEmpty() && population==Population.STABLE_TAB_COUNTS_CONSISTENT)return OwnershipState.EMPTY;
        if(combined().isEmpty() && population!=Population.STABLE_TAB_COUNTS_CONSISTENT)return OwnershipState.UNKNOWN;
        return OwnershipState.VERIFIED;
    }
    public boolean historicalArchive() { return population == Population.HISTORICAL_ARCHIVE; }
    // The scopes that materialize holdings share this immutable result. A new observation has a new cache.
    private volatile Map<Integer,Integer> combined;

    public Map<Integer,Integer> combined() {
        Map<Integer,Integer> holdings = combined;
        return holdings != null ? holdings : combineOnce();
    }

    private synchronized Map<Integer,Integer> combineOnce() {
        if (combined != null) return combined;
        Map<Integer,Integer> r=new HashMap<>(bank);
        Map<Integer,Integer> carried=new HashMap<>(inventory);
        equipment.forEach((k,v)->carried.merge(k,v,ItemQuantities::merge));
        if(!bankStillOpen && (historicalArchive() || carriedLive()))
            carried.forEach((k,v)->r.merge(k,v,Math::max)); // epochs may overlap: never prove two copies by summing
        else carried.forEach((k,v)->r.merge(k,v,ItemQuantities::merge));
        combined = Map.copyOf(r);
        return combined;
    }
    /** BQA-901 BF-04: usable as planning input. A stable live read (even of an empty bank) is; an
     *  unattested single-read fixture with no bank entries is not. Historical archive bank maps plan. */
    public boolean planningInput() {
        if (population == Population.HISTORICAL_ARCHIVE) return true;
        return !(bank.isEmpty() && population == Population.SINGLE_READ);
    }
    public boolean isEmpty() { return bank.isEmpty() && inventory.isEmpty() && equipment.isEmpty(); }
    /** WILD-001: the same evidence without the items {@code excluded} names, in the bank, inventory and worn items. */
    public BankEvidence excluding(java.util.function.IntPredicate excluded) {
        return new BankEvidence(without(bank,excluded),without(inventory,excluded),without(equipment,excluded),population,observedAtMillis,bankStillOpen,stale,carriedAtMillis,carriedObserved);
    }
    private static Map<Integer,Integer> without(Map<Integer,Integer> items,java.util.function.IntPredicate excluded) {
        Map<Integer,Integer> out=new java.util.HashMap<>();
        for(var e:items.entrySet())if(!excluded.test(e.getKey()))out.put(e.getKey(),e.getValue());
        return out;
    }
    public BankEvidence closed() { return new BankEvidence(bank,inventory,equipment,population,observedAtMillis,false,stale,carriedAtMillis,carriedObserved); }
    public BankEvidence markStale() { return new BankEvidence(bank,inventory,equipment,population,observedAtMillis,bankStillOpen,true,carriedAtMillis,carriedObserved); }
    /** TPT-BGS-W04: the same observation, labelled with whether the client actually reported both carried containers. */
    public BankEvidence withCarriedObserved(boolean observed) {
        return new BankEvidence(bank,inventory,equipment,population,observedAtMillis,bankStillOpen,stale,carriedAtMillis,observed);
    }
    /**
     * CP-1 (BQA-R12-002, BANK-X01): the bank is closed, so its contents cannot have changed; inventory and worn gear
     * are replaced by a complete LIVE client read. Items moved between pack and worn are therefore never counted
     * twice, and equipping/unequipping is reflected without pretending the bank itself is current.
     */
    public BankEvidence withLiveCarried(Map<Integer,Integer> liveInventory, Map<Integer,Integer> liveEquipment, long now) {
        if (bankStillOpen) throw new IllegalStateException("bank open: take a full snapshot instead");
        // A current carried read does not make a 7+ day archived bank fresh.
        return new BankEvidence(bank, liveInventory, liveEquipment, population, observedAtMillis,
            false, historicalArchive() && stale, Math.max(1L, now), true);
    }
    /**
     * TPT-CARRIED-UNKNOWN-01 (owner native QA 2026-11-18): an unreported carried container is UNKNOWN, so the trust line
     * must not print it as "0 inv, 0 worn" next to a plan that says worn/inventory were not reported.
     */
    private String carriedPart() {
        return carriedObserved ? inventory.size()+" inv, "+equipment.size()+" worn · " : "inv/worn not reported · ";
    }
    public boolean carriedLive() { return carriedAtMillis > 0L && !bankStillOpen; }
    public String trustLine() {
        if (historicalArchive()) {
            String age = stale ? "STALE (7+ days) · " : "UNDER 7 DAYS · ";
            String bankPart = bank.isEmpty() ? "bank empty (as observed), " : bank.size() + " bank types, ";
            return "HISTORICAL BANK MEMORY · " + age + bankPart
                + "as-of " + BankEvidenceDisplay.scanTime(observedAtMillis)
                + " · read-only planning only · NOT CURRENTLY WITHDRAWABLE";
        }
        String p=gg.feral.burrow.Java11Compat.on(population, __sel38 -> { switch (__sel38) {
case STABLE_TAB_COUNTS_CONSISTENT: return "stable read, tab counts consistent";
case STABLE_READ: return "stable read";
case SINGLE_READ: return "single read";
case HISTORICAL_ARCHIVE: return "historical archive";
default: throw new IncompatibleClassChangeError();
} });
        // BQA-901 BF-04: a source-qualified empty bank is stated as such, never as "unknown".
        String bankPart=bank.isEmpty()&&population==Population.STABLE_TAB_COUNTS_CONSISTENT?"bank empty (confirmed), ":bank.size()+" bank types, ";
        // Age is a separate property: even stale evidence retains its actual
        // provenance, so the Outfitter's collapsed warning never disappears.
        String provenance=bankStillOpen?"LIVE · ":carriedLive()?"BANK AS OF CLOSE · PACK+WORN LIVE · ":"AS OF BANK CLOSE · ";
        return (stale?"STALE · ":"")+provenance+bankPart
            +carriedPart()+p+
            (bankStillOpen?"":" · as-of "+BankEvidenceDisplay.scanTime(observedAtMillis)+
                " · NOT CURRENTLY WITHDRAWABLE");
    }
}
