package gg.feral.burrow.core;

import gg.feral.burrow.inventory.SupplyCatalog;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import net.runelite.api.ItemID;

/**
 * Shared potion-dose and ownership lookup for later Best in Bank, activity, preset, pre-pot, and
 * supply-substitution work.
 *
 * <p>Potion item IDs come from {@link SupplyCatalog} (one family per potion, doses 4 then 3 then 2 then 1).
 * The clue energy potion uses the same RuneLite {@link ItemID} constants as {@code CluePreparation}.
 * This class does not keep a second copy of the catalog IDs. {@link DoseFamilies} is the legacy
 * Best in Bank facade over twelve of those families; it is not a competing registry.
 *
 * <p>A result separates three outcomes:
 * <ul>
 * <li>{@link Verdict#EXACT} — the requested item id was verified in the bank, inventory, or worn gear</li>
 * <li>{@link Verdict#FAMILY_ALTERNATIVE} — a different dose of the <em>same</em> potion was verified</li>
 * <li>{@link Verdict#UNAVAILABLE} or {@link Verdict#UNVERIFIED} — nothing acceptable was verified,
 *     or the snapshot cannot prove ownership or absence</li>
 * </ul>
 * A different potion, food, combat style, or strategy item is never selected. Queries do not withdraw,
 * equip, consume, or change Wilderness rules. {@code bankWithdrawAvailable} only reports that a live
 * open bank already holds enough of the selected id.
 *
 * <p>Stack lists preserve the positive quantities on the evidence. {@code owned*} counts only
 * containers that were actually verified, and a closed bank plus a later live carried read uses
 * the same overlap rule as {@link BankEvidence#combined()}: it does not invent a second copy.
 * Absence is {@link Verdict#UNAVAILABLE} only when the bank and both carried containers were read.
 * Stale, historical, missing, and unread carried containers stay {@link Verdict#UNVERIFIED}.
 */
public final class SharedItemOwnership {
    private SharedItemOwnership() {}

    public enum Verdict { EXACT, FAMILY_ALTERNATIVE, UNAVAILABLE, UNVERIFIED }

    public enum Container { BANK, INVENTORY, WORN }

    /** How another owned stack may satisfy a request. None of these cross potion families. */
    public enum Substitution {
        /** Only the requested item id. Other doses are reported and not selected. */
        EXACT_ITEM,
        /** Any dose of the same potion. The verdict names the difference. */
        SAME_POTION,
        /**
         * Requested dose, then lower doses of that same potion only. A 1-dose request is not
         * filled with a 4-dose bottle. Matches the candidate order {@link DoseFamilies} already
         * gives Best in Bank, without changing that planner.
         */
        LOWER_DOSE_SAME_POTION
    }

    public enum AmountUnit { VIALS, DOSES }

    /**
     * One recognized 4/3/2/1-dose potion. {@code idsHighestDoseFirst} is the catalog order.
     * {@code authority} names where those IDs already lived; it is not a new item source.
     */
    public static final class DoseFamily {
	private final String key;
	private final String name;
	private final List<Integer> idsHighestDoseFirst;
	private final String authority;
	public String key() { return key; }
	public String name() { return name; }
	public List<Integer> idsHighestDoseFirst() { return idsHighestDoseFirst; }
	public String authority() { return authority; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof DoseFamily)) return false;
		DoseFamily o = (DoseFamily) other;
		return java.util.Objects.equals(key, o.key) && java.util.Objects.equals(name, o.name) && java.util.Objects.equals(idsHighestDoseFirst, o.idsHighestDoseFirst) && java.util.Objects.equals(authority, o.authority);
	}
	@Override public int hashCode() { return java.util.Objects.hash(key, name, idsHighestDoseFirst, authority); }
	@Override public String toString() { return "DoseFamily[" + "key=" + key + ", " + "name=" + name + ", " + "idsHighestDoseFirst=" + idsHighestDoseFirst + ", " + "authority=" + authority + "]"; }

        public DoseFamily(String key, String name, List<Integer> idsHighestDoseFirst, String authority) {
            idsHighestDoseFirst = List.copyOf(idsHighestDoseFirst);
            if (key == null || key.isBlank() || name == null || authority == null)
                throw new IllegalArgumentException("dose family needs a key, name, and authority");
            if (idsHighestDoseFirst.size() != 4)
                throw new IllegalArgumentException(key + " must list 4 dose ids, highest first");
		this.key = key;
		this.name = name;
		this.idsHighestDoseFirst = idsHighestDoseFirst;
		this.authority = authority;
	}

        public int doseOf(int itemId) {
            int index = idsHighestDoseFirst.indexOf(itemId);
            return index < 0 ? -1 : 4 - index;
        }
    }

    /** One positive observation. {@code countsAsOwned} is false for stale, historical, or unattested reads. */
    public static final class Stack {
	private final int itemId;
	private final int quantity;
	private final int dosesEach;
	private final Container container;
	private final boolean countsAsOwned;
	public int itemId() { return itemId; }
	public int quantity() { return quantity; }
	public int dosesEach() { return dosesEach; }
	public Container container() { return container; }
	public boolean countsAsOwned() { return countsAsOwned; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Stack)) return false;
		Stack o = (Stack) other;
		return itemId == o.itemId && quantity == o.quantity && dosesEach == o.dosesEach && java.util.Objects.equals(container, o.container) && countsAsOwned == o.countsAsOwned;
	}
	@Override public int hashCode() { return java.util.Objects.hash(itemId, quantity, dosesEach, container, countsAsOwned); }
	@Override public String toString() { return "Stack[" + "itemId=" + itemId + ", " + "quantity=" + quantity + ", " + "dosesEach=" + dosesEach + ", " + "container=" + container + ", " + "countsAsOwned=" + countsAsOwned + "]"; }

        public Stack(int itemId, int quantity, int dosesEach, Container container, boolean countsAsOwned) {
            if (itemId <= 0 || quantity <= 0) throw new IllegalArgumentException("stacks are positive observations only");
            if (dosesEach < 0) throw new IllegalArgumentException("doses cannot be negative");
		this.itemId = itemId;
		this.quantity = quantity;
		this.dosesEach = dosesEach;
		this.container = container;
		this.countsAsOwned = countsAsOwned;
	}

        public long totalDoses() { return dosesEach == 0 ? 0L : Math.multiplyExact((long) dosesEach, quantity); }
    }

    public static final class Resolution {
	private final Verdict verdict;
	private final boolean satisfies;
	private final int requestedId;
	private final int amountRequested;
	private final AmountUnit unit;
	private final Substitution substitution;
	private final String familyKey;
	private final List<Stack> exactStacks;
	private final List<Stack> familyStacks;
	private final Stack selected;
	private final int ownedExactQuantity;
	private final long ownedExactDoses;
	private final long ownedFamilyDoses;
	private final boolean bankWithdrawAvailable;
	private final String note;
	public Verdict verdict() { return verdict; }
	public boolean satisfies() { return satisfies; }
	public int requestedId() { return requestedId; }
	public int amountRequested() { return amountRequested; }
	public AmountUnit unit() { return unit; }
	public Substitution substitution() { return substitution; }
	public String familyKey() { return familyKey; }
	public List<Stack> exactStacks() { return exactStacks; }
	public List<Stack> familyStacks() { return familyStacks; }
	public Stack selected() { return selected; }
	public int ownedExactQuantity() { return ownedExactQuantity; }
	public long ownedExactDoses() { return ownedExactDoses; }
	public long ownedFamilyDoses() { return ownedFamilyDoses; }
	public boolean bankWithdrawAvailable() { return bankWithdrawAvailable; }
	public String note() { return note; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Resolution)) return false;
		Resolution o = (Resolution) other;
		return java.util.Objects.equals(verdict, o.verdict) && satisfies == o.satisfies && requestedId == o.requestedId && amountRequested == o.amountRequested && java.util.Objects.equals(unit, o.unit) && java.util.Objects.equals(substitution, o.substitution) && java.util.Objects.equals(familyKey, o.familyKey) && java.util.Objects.equals(exactStacks, o.exactStacks) && java.util.Objects.equals(familyStacks, o.familyStacks) && java.util.Objects.equals(selected, o.selected) && ownedExactQuantity == o.ownedExactQuantity && ownedExactDoses == o.ownedExactDoses && ownedFamilyDoses == o.ownedFamilyDoses && bankWithdrawAvailable == o.bankWithdrawAvailable && java.util.Objects.equals(note, o.note);
	}
	@Override public int hashCode() { return java.util.Objects.hash(verdict, satisfies, requestedId, amountRequested, unit, substitution, familyKey, exactStacks, familyStacks, selected, ownedExactQuantity, ownedExactDoses, ownedFamilyDoses, bankWithdrawAvailable, note); }
	@Override public String toString() { return "Resolution[" + "verdict=" + verdict + ", " + "satisfies=" + satisfies + ", " + "requestedId=" + requestedId + ", " + "amountRequested=" + amountRequested + ", " + "unit=" + unit + ", " + "substitution=" + substitution + ", " + "familyKey=" + familyKey + ", " + "exactStacks=" + exactStacks + ", " + "familyStacks=" + familyStacks + ", " + "selected=" + selected + ", " + "ownedExactQuantity=" + ownedExactQuantity + ", " + "ownedExactDoses=" + ownedExactDoses + ", " + "ownedFamilyDoses=" + ownedFamilyDoses + ", " + "bankWithdrawAvailable=" + bankWithdrawAvailable + ", " + "note=" + note + "]"; }

        public Resolution(Verdict verdict, boolean satisfies, int requestedId, int amountRequested, AmountUnit unit, Substitution substitution, String familyKey, List<Stack> exactStacks, List<Stack> familyStacks, Stack selected, int ownedExactQuantity, long ownedExactDoses, long ownedFamilyDoses, boolean bankWithdrawAvailable, String note) {
            exactStacks = List.copyOf(exactStacks);
            familyStacks = List.copyOf(familyStacks);
            if (note == null) throw new IllegalArgumentException("note");
		this.verdict = verdict;
		this.satisfies = satisfies;
		this.requestedId = requestedId;
		this.amountRequested = amountRequested;
		this.unit = unit;
		this.substitution = substitution;
		this.familyKey = familyKey;
		this.exactStacks = exactStacks;
		this.familyStacks = familyStacks;
		this.selected = selected;
		this.ownedExactQuantity = ownedExactQuantity;
		this.ownedExactDoses = ownedExactDoses;
		this.ownedFamilyDoses = ownedFamilyDoses;
		this.bankWithdrawAvailable = bankWithdrawAvailable;
		this.note = note;
	}
    }

    private static final Map<String, DoseFamily> BY_KEY;
    private static final Map<Integer, DoseFamily> BY_ID;

    static {
        Map<String, DoseFamily> byKey = new LinkedHashMap<>();
        Map<Integer, DoseFamily> byId = new LinkedHashMap<>();
        for (SupplyCatalog.Family family : SupplyCatalog.families()) {
            if (!family.potion()) continue;
            List<Integer> ids = new ArrayList<>();
            for (SupplyCatalog.Item item : family.items()) {
                int expectedDose = 4 - ids.size();
                if (item.doses() != expectedDose)
                    throw new IllegalStateException(family.key() + " dose " + item.doses() + " out of 4..1 order");
                ids.add(item.id());
            }
            register(byKey, byId, new DoseFamily(family.key(), family.name(), ids, "SupplyCatalog"));
        }
        register(byKey, byId, new DoseFamily("energy", "Energy potion", List.of(
            ItemID.ENERGY_POTION4, ItemID.ENERGY_POTION3, ItemID.ENERGY_POTION2, ItemID.ENERGY_POTION1),
            "RuneLite ItemID.ENERGY_POTION4/3/2/1 used by CluePreparation"));
        BY_KEY = Collections.unmodifiableMap(byKey);
        BY_ID = Collections.unmodifiableMap(byId);
    }

    private static void register(Map<String, DoseFamily> byKey, Map<Integer, DoseFamily> byId, DoseFamily family) {
        if (byKey.putIfAbsent(family.key(), family) != null)
            throw new IllegalStateException("duplicate potion family " + family.key());
        int previousDose = 5;
        for (int id : family.idsHighestDoseFirst()) {
            int dose = family.doseOf(id);
            if (dose <= 0 || dose >= previousDose)
                throw new IllegalStateException(family.key() + " doses must descend from 4 to 1");
            previousDose = dose;
            DoseFamily prior = byId.putIfAbsent(id, family);
            if (prior != null)
                throw new IllegalStateException("item " + id + " is already in potion family " + prior.key());
        }
    }

    public static List<DoseFamily> potionFamilies() { return List.copyOf(BY_KEY.values()); }

    public static Optional<DoseFamily> potionFamily(int itemId) { return Optional.ofNullable(BY_ID.get(itemId)); }

    public static Optional<DoseFamily> potionFamily(String key) { return Optional.ofNullable(BY_KEY.get(key)); }

    /** Dose ids, highest first. Empty when {@code key} is not a recognized potion — never a made-up id. */
    public static List<Integer> doseIds(String key) {
        DoseFamily family = BY_KEY.get(key);
        return family == null ? List.of() : family.idsHighestDoseFirst();
    }

    public static OptionalInt potionDose(int itemId) {
        DoseFamily family = BY_ID.get(itemId);
        if (family == null) return OptionalInt.empty();
        return OptionalInt.of(family.doseOf(itemId));
    }

    /**
     * Resolve {@code vialsRequired} containers of {@code itemId}.
     * Same-potion policies may select another dose; they never select a different item.
     */
    public static Resolution resolve(BankEvidence evidence, int itemId, int vialsRequired, Substitution substitution) {
        if (itemId <= 0) throw new IllegalArgumentException("item id must be positive; placeholders are not owned items");
        if (vialsRequired < 1) throw new IllegalArgumentException("vial quantity must be positive");
        if (substitution == null) throw new IllegalArgumentException("substitution policy required");
        DoseFamily family = BY_ID.get(itemId);
        Substitution effective = family == null ? Substitution.EXACT_ITEM : substitution;
        return decide(evidence, itemId, vialsRequired, AmountUnit.VIALS, effective, family, false,
            family == null && substitution != Substitution.EXACT_ITEM);
    }

    /**
     * One pre-pot query. Prefers the lowest-dose container of the same potion that covers
     * {@code dosesRequired}. A different potion is not used. This does not drink the potion.
     */
    public static Resolution prepot(BankEvidence evidence, int itemId, int dosesRequired) {
        if (itemId <= 0) throw new IllegalArgumentException("item id must be positive; placeholders are not owned items");
        if (dosesRequired < 1) throw new IllegalArgumentException("pre-pot doses must be positive");
        DoseFamily family = BY_ID.get(itemId);
        if (family == null) {
            return new Resolution(Verdict.UNVERIFIED, false, itemId, dosesRequired, AmountUnit.DOSES,
                Substitution.EXACT_ITEM, null, List.of(), List.of(), null, 0, 0L, 0L, false,
                "No dose family for item " + itemId + "; a different item was not substituted");
        }
        return decide(evidence, itemId, dosesRequired, AmountUnit.DOSES, Substitution.SAME_POTION, family, true, false);
    }

    /** Legacy Best in Bank candidate order: the planned id, then lower doses, and only for the given family keys. */
    static List<Integer> lowerDoseCandidates(int plannedId, Collection<String> legacyKeys) {
        DoseFamily family = BY_ID.get(plannedId);
        if (family == null || legacyKeys == null || !legacyKeys.contains(family.key())) return List.of(plannedId);
        List<Integer> ids = family.idsHighestDoseFirst();
        return List.copyOf(ids.subList(ids.indexOf(plannedId), ids.size()));
    }

    /** Legacy {@link DoseFamilies#doses(int)}: 4..1 inside the legacy keys, otherwise -1. */
    static int legacyDoseCount(int itemId, Collection<String> legacyKeys) {
        DoseFamily family = BY_ID.get(itemId);
        if (family == null || legacyKeys == null || !legacyKeys.contains(family.key())) return -1;
        return family.doseOf(itemId);
    }

    private enum Trust { VERIFIED, HISTORICAL, STALE, UNKNOWN }

    private static Resolution decide(BankEvidence evidence, int itemId, int amount, AmountUnit unit,
                                     Substitution substitution, DoseFamily family, boolean prepot,
                                     boolean refusedCrossItem) {
        Trust bankTrust = bankTrust(evidence);
        Trust carriedTrust = carriedTrust(evidence);
        List<Stack> exactStacks = stacks(evidence, itemId, bankTrust, carriedTrust);
        List<Stack> familyStacks = otherDoseStacks(evidence, family, itemId, bankTrust, carriedTrust);
        int ownedExact = ownedQuantity(evidence, itemId, bankTrust, carriedTrust);
        long ownedExactDoses = Math.multiplyExact(dosesLong(itemId), (long) ownedExact);
        long ownedFamily = ownedExactDoses;
        if (family != null) {
            for (int id : family.idsHighestDoseFirst()) {
                if (id == itemId) continue;
                ownedFamily = Math.addExact(ownedFamily, Math.multiplyExact(dosesLong(id),
                    (long) ownedQuantity(evidence, id, bankTrust, carriedTrust)));
            }
        }
        Integer chosen = choose(evidence, itemId, amount, unit, substitution, family, prepot, bankTrust, carriedTrust);
        if (chosen != null) {
            boolean exact = chosen == itemId;
            Stack selected = preferredOwned(stacks(evidence, chosen, bankTrust, carriedTrust));
            if (selected == null) throw new IllegalStateException("verified quantity had no owned stack for " + chosen);
            boolean withdraw = bankCovers(evidence, bankTrust, chosen, amount, unit);
            String note = satisfiedNote(evidence, itemId, chosen, family, prepot, bankTrust, carriedTrust);
            if (refusedCrossItem) note = note + " No dose family for this item; a different item was not substituted.";
            return new Resolution(exact ? Verdict.EXACT : Verdict.FAMILY_ALTERNATIVE, true, itemId, amount, unit,
                substitution, family == null ? null : family.key(), exactStacks, familyStacks, selected,
                ownedExact, ownedExactDoses, ownedFamily, withdraw, note);
        }
        if (!absenceProven(bankTrust, carriedTrust)) {
            String note = unverifiedNote(evidence, bankTrust, carriedTrust);
            if (refusedCrossItem) note = note + " No dose family for this item; a different item was not substituted.";
            return new Resolution(Verdict.UNVERIFIED, false, itemId, amount, unit, substitution,
                family == null ? null : family.key(), exactStacks, familyStacks, null,
                ownedExact, ownedExactDoses, ownedFamily, false, note);
        }
        if (ownedExact > 0) {
            String have = unit == AmountUnit.DOSES
                ? ownedExactDoses + " of " + amount + " doses on the requested item"
                : ownedExact + " of " + amount + " vials";
            String note = "Short: " + have + " observed; a different potion was not substituted";
            return new Resolution(Verdict.EXACT, false, itemId, amount, unit, substitution,
                family == null ? null : family.key(), exactStacks, familyStacks, null,
                ownedExact, ownedExactDoses, ownedFamily, false, note);
        }
        String note = ownedFamily > 0
            ? "Owned doses of this potion do not cover the request as one accepted variant; a different potion was not substituted"
            : "Not observed in the verified bank, inventory, or worn gear";
        if (refusedCrossItem) note = "Not observed. No dose family for this item; a different item was not substituted.";
        return new Resolution(Verdict.UNAVAILABLE, false, itemId, amount, unit, substitution,
            family == null ? null : family.key(), exactStacks, familyStacks, null,
            ownedExact, ownedExactDoses, ownedFamily, false, note);
    }

    private static Integer choose(BankEvidence evidence, int itemId, int amount, AmountUnit unit,
                                  Substitution substitution, DoseFamily family, boolean prepot,
                                  Trust bankTrust, Trust carriedTrust) {
        List<Integer> order = prepot ? prepotOrder(family, itemId) : candidateOrder(itemId, substitution, family);
        for (int id : order) {
            int owned = ownedQuantity(evidence, id, bankTrust, carriedTrust);
            if (owned < 1) continue;
            if (prepot) {
                if (Math.multiplyExact(dosesLong(id), owned) >= amount) return id;
            } else if (unit == AmountUnit.VIALS && owned >= amount) {
                return id;
            }
        }
        return null;
    }

    private static List<Integer> candidateOrder(int itemId, Substitution substitution, DoseFamily family) {
        if (family == null || substitution == Substitution.EXACT_ITEM) return List.of(itemId);
        List<Integer> ids = family.idsHighestDoseFirst();
        int index = ids.indexOf(itemId);
        if (index < 0) return List.of(itemId);
        if (substitution == Substitution.LOWER_DOSE_SAME_POTION)
            return List.copyOf(ids.subList(index, ids.size()));
        int requestedDose = family.doseOf(itemId);
        List<Integer> rest = new ArrayList<>();
        for (int id : ids) if (id != itemId) rest.add(id);
        rest.sort(Comparator.<Integer>comparingInt(id -> Math.abs(family.doseOf(id) - requestedDose))
            .thenComparing(Comparator.comparingInt(family::doseOf).reversed()));
        List<Integer> order = new ArrayList<>();
        order.add(itemId);
        order.addAll(rest);
        return List.copyOf(order);
    }

    /** Lowest dose first, so a one-dose pre-pot uses a 1-dose vial before opening a 4-dose vial. */
    private static List<Integer> prepotOrder(DoseFamily family, int requestedId) {
        List<Integer> ids = new ArrayList<>(family.idsHighestDoseFirst());
        ids.sort(Comparator.comparingInt(family::doseOf).thenComparing(id -> id == requestedId ? 0 : 1));
        return List.copyOf(ids);
    }

    private static Trust bankTrust(BankEvidence evidence) {
        if (evidence == null || !evidence.planningInput()) return Trust.UNKNOWN;
        if (evidence.stale()) return Trust.STALE;
        if (evidence.historicalArchive()) return Trust.HISTORICAL;
        return Trust.VERIFIED;
    }

    private static Trust carriedTrust(BankEvidence evidence) {
        if (evidence == null || !evidence.carriedObserved()) return Trust.UNKNOWN;
        if (evidence.carriedLive()) return Trust.VERIFIED;
        if (!evidence.planningInput()) return Trust.UNKNOWN;
        if (evidence.stale()) return Trust.STALE;
        if (evidence.historicalArchive()) return Trust.UNKNOWN;
        return Trust.VERIFIED;
    }

    private static boolean absenceProven(Trust bankTrust, Trust carriedTrust) {
        return bankTrust == Trust.VERIFIED && carriedTrust == Trust.VERIFIED;
    }

    private static int ownedQuantity(BankEvidence evidence, int itemId, Trust bankTrust, Trust carriedTrust) {
        if (evidence == null) return 0;
        int bank = bankTrust == Trust.VERIFIED ? evidence.bank().getOrDefault(itemId, 0) : 0;
        int carried = 0;
        if (carriedTrust == Trust.VERIFIED) {
            carried = Math.addExact(evidence.inventory().getOrDefault(itemId, 0),
                evidence.equipment().getOrDefault(itemId, 0));
        }
        if (bank > 0 && carried > 0 && !evidence.bankStillOpen()
            && (evidence.historicalArchive() || evidence.carriedLive()))
            return Math.max(bank, carried);
        return Math.addExact(bank, carried);
    }

    private static long dosesLong(int itemId) {
        DoseFamily family = BY_ID.get(itemId);
        return family == null ? 0L : family.doseOf(itemId);
    }

    private static List<Stack> otherDoseStacks(BankEvidence evidence, DoseFamily family, int itemId,
                                               Trust bankTrust, Trust carriedTrust) {
        if (family == null) return List.of();
        List<Stack> stacks = new ArrayList<>();
        for (int id : family.idsHighestDoseFirst()) {
            if (id != itemId) stacks.addAll(stacks(evidence, id, bankTrust, carriedTrust));
        }
        return List.copyOf(stacks);
    }

    private static List<Stack> stacks(BankEvidence evidence, int itemId, Trust bankTrust, Trust carriedTrust) {
        if (evidence == null) return List.of();
        List<Stack> stacks = new ArrayList<>();
        add(stacks, itemId, evidence.bank().getOrDefault(itemId, 0), Container.BANK, bankTrust == Trust.VERIFIED);
        if (evidence.carriedObserved()) {
            add(stacks, itemId, evidence.inventory().getOrDefault(itemId, 0), Container.INVENTORY,
                carriedTrust == Trust.VERIFIED);
            add(stacks, itemId, evidence.equipment().getOrDefault(itemId, 0), Container.WORN,
                carriedTrust == Trust.VERIFIED);
        }
        return List.copyOf(stacks);
    }

    private static void add(List<Stack> stacks, int itemId, int quantity, Container container, boolean countsAsOwned) {
        if (quantity > 0) stacks.add(new Stack(itemId, quantity, (int) dosesLong(itemId), container, countsAsOwned));
    }

    private static Stack preferredOwned(List<Stack> stacks) {
        Stack best = null;
        for (Stack stack : stacks) {
            if (!stack.countsAsOwned()) continue;
            if (best == null || stack.quantity() > best.quantity()
                || (stack.quantity() == best.quantity() && containerRank(stack) > containerRank(best)))
                best = stack;
        }
        return best;
    }

    private static int containerRank(Stack stack) {
        return gg.feral.burrow.Java11Compat.on(stack.container(), __sel32 -> { switch (__sel32) {
case BANK: return 3;
case INVENTORY: return 2;
case WORN: return 1;
default: throw new IncompatibleClassChangeError();
} });
    }

    private static boolean bankCovers(BankEvidence evidence, Trust bankTrust, int itemId, int amount, AmountUnit unit) {
        if (evidence == null || !evidence.bankStillOpen() || bankTrust != Trust.VERIFIED) return false;
        int bankQty = evidence.bank().getOrDefault(itemId, 0);
        if (bankQty < 1) return false;
        if (unit == AmountUnit.DOSES) return Math.multiplyExact(dosesLong(itemId), bankQty) >= amount;
        return bankQty >= amount;
    }

    private static String satisfiedNote(BankEvidence evidence, int requestedId, int chosenId, DoseFamily family,
                                        boolean prepot, Trust bankTrust, Trust carriedTrust) {
        if (prepot && chosenId != requestedId) {
            return "Pre-pot prefers the lowest owned dose of " + family.name() + ": "
                + family.doseOf(chosenId) + "-dose item " + chosenId
                + " instead of " + family.doseOf(requestedId) + "-dose item " + requestedId
                + ". A different potion was not substituted.";
        }
        if (chosenId != requestedId) {
            return "Same potion only: " + family.doseOf(chosenId) + "-dose item " + chosenId
                + " instead of " + family.doseOf(requestedId) + "-dose item " + requestedId
                + ". A different potion was not substituted.";
        }
        boolean bank = bankTrust == Trust.VERIFIED && evidence.bank().getOrDefault(chosenId, 0) > 0;
        boolean inventory = carriedTrust == Trust.VERIFIED && evidence.inventory().getOrDefault(chosenId, 0) > 0;
        boolean worn = carriedTrust == Trust.VERIFIED && evidence.equipment().getOrDefault(chosenId, 0) > 0;
        int places = (bank ? 1 : 0) + (inventory ? 1 : 0) + (worn ? 1 : 0);
        if (places > 1) return "Exact item observed across bank, inventory, or worn gear";
        if (inventory) return "Exact item observed in inventory";
        if (worn) return "Exact item observed in worn gear";
        if (bank) return "Exact item observed in the bank";
        return "Exact item observed";
    }

    private static String unverifiedNote(BankEvidence evidence, Trust bankTrust, Trust carriedTrust) {
        if (evidence == null || !evidence.planningInput())
            return "Bank evidence is missing or not a verified snapshot";
        if (evidence.stale() && carriedTrust != Trust.VERIFIED)
            return "Stale bank evidence cannot prove current ownership";
        if (bankTrust == Trust.HISTORICAL && carriedTrust != Trust.VERIFIED)
            return "Historical bank memory is not current ownership and is not withdrawable";
        if (carriedTrust != Trust.VERIFIED)
            return "Inventory and worn gear were not observed; absence is not proven";
        if (bankTrust != Trust.VERIFIED)
            return "Bank contents are not a current verified read";
        return "Ownership is unverified";
    }
}
