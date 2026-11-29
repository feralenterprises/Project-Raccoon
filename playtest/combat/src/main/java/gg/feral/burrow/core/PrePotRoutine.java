package gg.feral.burrow.core;

import gg.feral.burrow.core.PrePotPlanner.Account;
import gg.feral.burrow.core.PrePotPlanner.ActiveBoosts;
import gg.feral.burrow.core.PrePotPlanner.Line;
import gg.feral.burrow.core.PrePotPlanner.Place;
import gg.feral.burrow.core.PrePotPlanner.Plan;
import gg.feral.burrow.core.PrePotPlanner.Status;
import gg.feral.burrow.core.SharedItemOwnership.Resolution;
import gg.feral.burrow.core.SharedItemOwnership.Stack;
import gg.feral.burrow.core.SharedItemOwnership.Substitution;
import gg.feral.burrow.core.SharedItemOwnership.Verdict;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Profile;
import gg.feral.burrow.inventory.SupplyCatalog;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.runelite.api.ItemID;
import gg.feral.burrow.pathfinder.SuggestionEngine.WorldAccess;

/**
 * Read-only Ferox preparation order for the selected boss and method.
 *
 * <p>Ring of dueling → Ferox Enclave → Pool of Refreshment → bank and pre-pot → depart.
 * Ownership goes through {@link SharedItemOwnership}. Nothing here withdraws, banks, teleports,
 * or consumes an item, and opening a plan is not treated as a pool visit.
 *
 * <p>Blighted food and blighted potions are different items from their ordinary counterparts.
 * The OSRS Wiki (Food, Blighted karambwan; changes of 13 November 2024 and 2 April 2025) allows
 * them in the Wilderness, Ferox Enclave, the Mage Arena bank, PvP worlds, Castle Wars, Clan Wars,
 * and Soul Wars. They are not recommended for consumption at an ordinary boss.
 *
 * <p>A ring of dueling crumbles on its last charge (OSRS Wiki, Ring of dueling). A zero-charge
 * item is not a teleport. Item ids are {@link ItemID} fields {@code RING_OF_DUELING8} through
 * {@code RING_OF_DUELING1}, plus {@code RING_OF_DUELING} when that field exists and is a
 * different id.
 */
public final class PrePotRoutine {
    private PrePotRoutine() {}

    public enum Kind { FEROX, RESTORE, DRINK, CARRY, DEPART }

    public enum Stock { AVAILABLE, MISSING, STALE, HISTORICAL, UNKNOWN, NOT_USABLE, INSTRUCTION }

    /** Where a location-restricted consumable may actually be used. */
    public enum Location { FEROX, WILDERNESS, ORDINARY }

    /** Suggested method quantities. A partial observation can prove enough, never a shortage. */
    public static final class Restock {
	private final long target;
	private final long carried;
	private final boolean carriedKnown;
	private final boolean stockComplete;
	private final String unit;
	public Restock(long target, long carried, boolean carriedKnown, boolean stockComplete, String unit) {
		this.target = target;
		this.carried = carried;
		this.carriedKnown = carriedKnown;
		this.stockComplete = stockComplete;
		this.unit = unit;
	}
	public long target() { return target; }
	public long carried() { return carried; }
	public boolean carriedKnown() { return carriedKnown; }
	public boolean stockComplete() { return stockComplete; }
	public String unit() { return unit; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Restock)) return false;
		Restock o = (Restock) other;
		return target == o.target && carried == o.carried && carriedKnown == o.carriedKnown && stockComplete == o.stockComplete && java.util.Objects.equals(unit, o.unit);
	}
	@Override public int hashCode() { return java.util.Objects.hash(target, carried, carriedKnown, stockComplete, unit); }
	@Override public String toString() { return "Restock[" + "target=" + target + ", " + "carried=" + carried + ", " + "carriedKnown=" + carriedKnown + ", " + "stockComplete=" + stockComplete + ", " + "unit=" + unit + "]"; }
}

    public static final class Step {
	private final int order;
	private final Kind kind;
	private final String label;
	private final Stock stock;
	private final int itemId;
	private final int charges;
	private final int containers;
	private final long doses;
	private final int consumeDoses;
	private final boolean retainedForTrip;
	private final boolean routeVerified;
	private final String detail;
	private final Restock restock;
	public int order() { return order; }
	public Kind kind() { return kind; }
	public String label() { return label; }
	public Stock stock() { return stock; }
	public int itemId() { return itemId; }
	public int charges() { return charges; }
	public int containers() { return containers; }
	public long doses() { return doses; }
	public int consumeDoses() { return consumeDoses; }
	public boolean retainedForTrip() { return retainedForTrip; }
	public boolean routeVerified() { return routeVerified; }
	public String detail() { return detail; }
	public Restock restock() { return restock; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Step)) return false;
		Step o = (Step) other;
		return order == o.order && java.util.Objects.equals(kind, o.kind) && java.util.Objects.equals(label, o.label) && java.util.Objects.equals(stock, o.stock) && itemId == o.itemId && charges == o.charges && containers == o.containers && doses == o.doses && consumeDoses == o.consumeDoses && retainedForTrip == o.retainedForTrip && routeVerified == o.routeVerified && java.util.Objects.equals(detail, o.detail) && java.util.Objects.equals(restock, o.restock);
	}
	@Override public int hashCode() { return java.util.Objects.hash(order, kind, label, stock, itemId, charges, containers, doses, consumeDoses, retainedForTrip, routeVerified, detail, restock); }
	@Override public String toString() { return "Step[" + "order=" + order + ", " + "kind=" + kind + ", " + "label=" + label + ", " + "stock=" + stock + ", " + "itemId=" + itemId + ", " + "charges=" + charges + ", " + "containers=" + containers + ", " + "doses=" + doses + ", " + "consumeDoses=" + consumeDoses + ", " + "retainedForTrip=" + retainedForTrip + ", " + "routeVerified=" + routeVerified + ", " + "detail=" + detail + ", " + "restock=" + restock + "]"; }

        public Step(int order, Kind kind, String label, Stock stock, int itemId, int charges, int containers,
                    long doses, int consumeDoses, boolean retainedForTrip, boolean routeVerified, String detail) {
            this(order, kind, label, stock, itemId, charges, containers, doses, consumeDoses, retainedForTrip,
                routeVerified, detail, null);
        }
        public Step(int order, Kind kind, String label, Stock stock, int itemId, int charges, int containers, long doses, int consumeDoses, boolean retainedForTrip, boolean routeVerified, String detail, Restock restock) {
            if (label == null || detail == null) throw new IllegalArgumentException("step");
            if (consumeDoses < 0 || containers < 0 || doses < 0) throw new IllegalArgumentException("counts");
		this.order = order;
		this.kind = kind;
		this.label = label;
		this.stock = stock;
		this.itemId = itemId;
		this.charges = charges;
		this.containers = containers;
		this.doses = doses;
		this.consumeDoses = consumeDoses;
		this.retainedForTrip = retainedForTrip;
		this.routeVerified = routeVerified;
		this.detail = detail;
		this.restock = restock;
	}
    }

    public static final class Routine {
	private final String boss;
	private final String method;
	private final String style;
	private final List<Step> steps;
	private final List<String> warnings;
	public String boss() { return boss; }
	public String method() { return method; }
	public String style() { return style; }
	public List<Step> steps() { return steps; }
	public List<String> warnings() { return warnings; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Routine)) return false;
		Routine o = (Routine) other;
		return java.util.Objects.equals(boss, o.boss) && java.util.Objects.equals(method, o.method) && java.util.Objects.equals(style, o.style) && java.util.Objects.equals(steps, o.steps) && java.util.Objects.equals(warnings, o.warnings);
	}
	@Override public int hashCode() { return java.util.Objects.hash(boss, method, style, steps, warnings); }
	@Override public String toString() { return "Routine[" + "boss=" + boss + ", " + "method=" + method + ", " + "style=" + style + ", " + "steps=" + steps + ", " + "warnings=" + warnings + "]"; }

        public Routine(String boss, String method, String style, List<Step> steps, List<String> warnings) {
            steps = List.copyOf(steps);
            warnings = List.copyOf(warnings);
            if (boss == null || method == null || style == null) throw new IllegalArgumentException("routine");
		this.boss = boss;
		this.method = method;
		this.style = style;
		this.steps = steps;
		this.warnings = warnings;
	}
        public Step step(Kind kind) {
            return steps.stream().filter(step -> step.kind() == kind).findFirst().orElseThrow(
                () -> new IllegalStateException("missing " + kind));
        }
    }

    /** Charged ring ids, index = charges. Index 0 is unused. */
    public static final int[] DUELING = new int[9];
    /** Zero-charge id when the client names one that is not already a charged ring; otherwise -1. */
    public static final int DUELING_UNCHARGED;

    private static final class Blighted {
	private final int id;
	private final String name;
	private final boolean food;
	private final boolean potion;
	public Blighted(int id, String name, boolean food, boolean potion) {
		this.id = id;
		this.name = name;
		this.food = food;
		this.potion = potion;
	}
	public int id() { return id; }
	public String name() { return name; }
	public boolean food() { return food; }
	public boolean potion() { return potion; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Blighted)) return false;
		Blighted o = (Blighted) other;
		return id == o.id && java.util.Objects.equals(name, o.name) && food == o.food && potion == o.potion;
	}
	@Override public int hashCode() { return java.util.Objects.hash(id, name, food, potion); }
	@Override public String toString() { return "Blighted[" + "id=" + id + ", " + "name=" + name + ", " + "food=" + food + ", " + "potion=" + potion + "]"; }
}
    private static final List<Blighted> BLIGHTED = loadBlighted();

    static {
        try {
            for (int charges = 1; charges <= 8; charges++)
                DUELING[charges] = ItemID.class.getField("RING_OF_DUELING" + charges).getInt(null);
        } catch (ReflectiveOperationException ex) {
            throw new ExceptionInInitializerError(ex);
        }
        int bare = -1;
        try {
            bare = ItemID.class.getField("RING_OF_DUELING").getInt(null);
        } catch (NoSuchFieldException absent) {
            bare = -1;
        } catch (IllegalAccessException ex) {
            throw new ExceptionInInitializerError(ex);
        }
        for (int charges = 1; charges <= 8; charges++) if (DUELING[charges] == bare) bare = -1;
        DUELING_UNCHARGED = bare;
    }

    /** A teleport needs at least one charge. Zero is not usable. */
    public static boolean usableCharges(int charges) { return charges >= 1 && charges <= 8; }

    /**
     * Ordinary items have no extra location gate. Blighted consumables are refused outside
     * Ferox and the Wilderness.
     */
    public static boolean consumableAt(int itemId, Location location) {
        if (location == null) throw new IllegalArgumentException("location");
        if (!blighted(itemId)) return true;
        return location == Location.FEROX || location == Location.WILDERNESS;
    }

    public static boolean blighted(int itemId) {
        for (Blighted item : BLIGHTED) if (item.id == itemId) return true;
        return false;
    }

    public static Routine plan(String boss, String method, Tier tier, BankEvidence evidence,
                               ActiveBoosts boosts, Account account) {
        return plan(boss, method, tier, evidence, boosts, account, AccountContext.UNKNOWN, WorldAccess.UNKNOWN);
    }

    public static Routine plan(String boss, String method, Tier tier, BankEvidence evidence, ActiveBoosts boosts,
                               Account account, AccountContext context, WorldAccess world) {
        if (boss == null || boss.isBlank()) throw new IllegalArgumentException("boss");
        if (method == null) method = "";
        if (boosts == null) boosts = ActiveBoosts.unknown();
        if (account == null) account = Account.UNKNOWN;
        Plan potions = PrePotPlanner.plan(boss, method, evidence, ActiveBoosts.unknown(), account);
        List<String> warnings = new ArrayList<>(potions.warnings());
        if (boosts.reliableTimers())
            warnings.add("A timed boost may be active. The Ferox pool returns stats to base, so drink after the pool. Opening this plan does not use the pool.");
        else if (!boosts.boostedSkills().isEmpty())
            warnings.add("A skill is above its base level and the remaining time was not read. The pool still comes before any boost.");
        List<Step> steps = new ArrayList<>();
        if (world != WorldAccess.FREE) steps.add(ferox(evidence));
        steps.add(restore());
        if (world != WorldAccess.FREE) steps.add(new Step(0, Kind.RESTORE, "House pool · optional",
            Stock.INSTRUCTION, 0, -1, 0, 0, 0, false, false,
            (account == Account.MAIN ? "If accessible, an" : "If built in your house, an")
                + " ornate pool also restores special energy."));
        Profile profile = profile(boss, method, tier);
        Map<String, Long> methodDoses = methodDoses(profile);
        for (Line line : potions.lines()) {
            boolean drink = line.place() == Place.DRINK_BEFORE_LEAVING;
            long target = drink ? 0 : methodDoses.getOrDefault(line.familyKey(), 0L);
            if (!drink && line.effect() == PrePotPlanner.Effect.ANTIVENOM && "Zulrah".equals(boss)) {
                long extended = methodDoses.getOrDefault("extantivenom+", 0L);
                if (extended > 0 && (target == 0 || !line.owned())) {
                    Line listed = new Line("Extended anti-venom+", line.place(), Status.UNVERIFIED, line.effect(),
                        "extantivenom+", SupplyCatalog.EXT_ANTI_VENOM_PLUS.primary().id(), 0, -1, line.detail());
                    if (lookup(listed, evidence).satisfies() || !line.owned()) line = listed;
                    target = extended;
                }
            }
            steps.add(potion(line, evidence, drink, target));
        }
        steps.addAll(food(profile, evidence));
        noteBlighted(boss, evidence, steps, warnings);
        steps.addAll(travel(boss, evidence, context, world));
        List<Step> ordered = new ArrayList<>();
        for (int i = 0; i < steps.size(); i++) ordered.add(renumber(steps.get(i), i + 1));
        return new Routine(boss, method, potions.style(), List.copyOf(ordered), List.copyOf(warnings));
    }

    private static Step renumber(Step step, int order) {
        return new Step(order, step.kind(), step.label(), step.stock(), step.itemId(), step.charges(),
            step.containers(), step.doses(), step.consumeDoses(), step.retainedForTrip(), step.routeVerified(),
            step.detail(), step.restock());
    }

    private static Step ferox(BankEvidence evidence) {
        Resolution chosen = null;
        int charges = 0;
        for (int charge = 1; charge <= 8; charge++) {
            Resolution resolution = SharedItemOwnership.resolve(evidence, DUELING[charge], 1, Substitution.EXACT_ITEM);
            if (resolution.satisfies()) { chosen = resolution; charges = charge; break; }
        }
        if (chosen != null) {
            int containers = chosen.ownedExactQuantity();
            return new Step(0, Kind.FEROX, "Ring of dueling", Stock.AVAILABLE, chosen.requestedId(), charges,
                containers, 0, 0, false, false,
                "Rub for Ferox Enclave. " + charges + " charge" + (charges == 1 ? "" : "s")
                    + " on item " + chosen.requestedId() + ". " + containers + " container"
                    + (containers == 1 ? "" : "s") + " observed. " + chosen.note());
        }
        if (DUELING_UNCHARGED > 0) {
            Resolution bare = SharedItemOwnership.resolve(evidence, DUELING_UNCHARGED, 1, Substitution.EXACT_ITEM);
            if (bare.satisfies())
                return new Step(0, Kind.FEROX, "Ring of dueling", Stock.NOT_USABLE, DUELING_UNCHARGED, 0,
                    bare.ownedExactQuantity(), 0, 0, false, false,
                    "Uncharged ring of dueling cannot teleport. It is not a Ferox ring.");
        }
        Stock stock = unverified(evidence, chargedVerdict(evidence));
        String detail = gg.feral.burrow.Java11Compat.on(stock, __sel21 -> { switch (__sel21) {
case STALE: return "Stale bank evidence is not current stock. A ring is not treated as usable until the bank is read again.";
case HISTORICAL: return "Previously observed bank memory is not confirmed current stock. No charged ring is verified right now.";
case MISSING: return "No charged ring of dueling is in the verified bank, inventory, or worn gear. No other Ferox teleport is verified for this account.";
default: return "Ring of dueling charges are unknown. No other Ferox teleport is verified for this account.";
} });
        return new Step(0, Kind.FEROX, "Ring of dueling", stock, 0, 0, 0, 0, 0, false, false, detail);
    }

    private static Verdict chargedVerdict(BankEvidence evidence) {
        Verdict verdict = Verdict.UNAVAILABLE;
        for (int charge = 1; charge <= 8; charge++) {
            Verdict next = SharedItemOwnership.resolve(evidence, DUELING[charge], 1, Substitution.EXACT_ITEM).verdict();
            if (next == Verdict.UNVERIFIED) return Verdict.UNVERIFIED;
            if (next == Verdict.EXACT || next == Verdict.FAMILY_ALTERNATIVE) return next;
            verdict = next;
        }
        return verdict;
    }

    private static Step restore() {
        return new Step(0, Kind.RESTORE, "Ferox restoration pool", Stock.INSTRUCTION, 0, -1, 0, 0, 0, false, false,
            "Pool of Refreshment. Restores Hitpoints, Prayer and run energy, and returns stats to base. Does not restore special attack energy. Use it before any boost. Opening this plan does not use the pool.");
    }

    private static Step potion(Line line, BankEvidence evidence, boolean drink, long target) {
        Resolution resolution = lookup(line, evidence);
        int containers = containers(resolution);
        long doses = Math.max(0L, resolution.ownedFamilyDoses());
        boolean potion = doses > 0 || line.selectedDose() > 0 || line.familyKey() != null;
        Stock stock = stockOf(line.status(), evidence, resolution);
        int consume = 0;
        if (drink && stock == Stock.AVAILABLE) {
            if (potion) consume = doses >= 1 ? 1 : 0;
            else consume = containers >= 1 ? 1 : 0;
        }
        if (potion && consume > doses) consume = doses > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) doses;
        if (!potion && consume > containers) consume = containers;
        int itemId = resolution.selected() != null ? resolution.selected().itemId()
            : line.selectedId() > 0 ? line.selectedId() : line.requestedId();
        int vial = SharedItemOwnership.potionDose(itemId).orElse(-1);
        String action = drink
            ? (potion ? "Drink 1 dose after the pool." : "Use once after the pool. Not a dose vial.")
            : "Keep for the boss. Not drunk during preparation.";
        String counts = potion
            ? containers + " container" + (containers == 1 ? "" : "s") + ", " + doses + " dose" + (doses == 1 ? "" : "s") + "."
            : containers + " observed.";
        return new Step(0, drink ? Kind.DRINK : Kind.CARRY, line.label(), stock, itemId, vial,
            containers, potion ? doses : 0, consume, !drink, false,
            action + " " + counts + " " + places(resolution) + " " + shortNote(resolution.note()),
            drink ? null : restock(target, evidence, resolution, true, "doses"));
    }

    private static String places(Resolution resolution) {
        boolean[] where = located(resolution);
        boolean bank = where[0], inventory = where[1], worn = where[2];
        int places = (bank ? 1 : 0) + (inventory ? 1 : 0) + (worn ? 1 : 0);
        if (places > 1) return "Seen in more than one container without double-counting.";
        if (inventory) return "In inventory.";
        if (worn) return "Worn.";
        if (bank) return "In the bank.";
        return "";
    }

    private static boolean[] located(Resolution resolution) {
        boolean bank = false, inventory = false, worn = false;
        for (Stack stack : resolution.exactStacks()) {
            if (!stack.countsAsOwned()) continue;
            switch (stack.container()) {
case BANK: bank = true; break;
case INVENTORY: inventory = true; break;
case WORN: worn = true; break;
}
        }
        for (Stack stack : resolution.familyStacks()) {
            if (!stack.countsAsOwned()) continue;
            switch (stack.container()) {
case BANK: bank = true; break;
case INVENTORY: inventory = true; break;
case WORN: worn = true; break;
}
        }
        return new boolean[]{bank, inventory, worn};
    }

    private static Resolution lookup(Line line, BankEvidence evidence) {
        if (line.familyKey() != null && line.place() == Place.DRINK_BEFORE_LEAVING)
            return SharedItemOwnership.prepot(evidence, line.requestedId(), 1);
        if (line.familyKey() != null)
            return SharedItemOwnership.resolve(evidence, line.requestedId(), 1, Substitution.SAME_POTION);
        return SharedItemOwnership.resolve(evidence, line.requestedId(), 1, Substitution.EXACT_ITEM);
    }

    private static int containers(Resolution resolution) {
        int count = 0;
        for (Stack stack : resolution.exactStacks()) if (stack.countsAsOwned()) count = Math.addExact(count, stack.quantity());
        for (Stack stack : resolution.familyStacks()) if (stack.countsAsOwned()) count = Math.addExact(count, stack.quantity());
        return count;
    }

    private static Stock stockOf(Status status, BankEvidence evidence, Resolution resolution) {
        if (status == Status.OWNED || resolution.satisfies()) return Stock.AVAILABLE;
        if (status == Status.MISSING || resolution.verdict() == Verdict.UNAVAILABLE) return Stock.MISSING;
        return unverified(evidence, resolution.verdict());
    }

    private static Stock unverified(BankEvidence evidence, Verdict verdict) {
        if (verdict == Verdict.UNAVAILABLE) return Stock.MISSING;
        if (evidence == null || !evidence.planningInput()) return Stock.UNKNOWN;
        if (evidence.stale()) return Stock.STALE;
        if (evidence.historicalArchive()) return Stock.HISTORICAL;
        return Stock.UNKNOWN;
    }

    private static Map<String, Long> methodDoses(Profile profile) {
        Map<String, Long> doses = new LinkedHashMap<>();
        if (profile == null) return doses;
        for (Item item : profile.inventory()) {
            if (item == null || item.id() <= 0 || blighted(item.id())) continue;
            SharedItemOwnership.potionFamily(item.id()).ifPresent(family -> doses.merge(family.key(),
                (long) family.doseOf(item.id()) * Math.max(1, item.amount()), Math::addExact));
        }
        return doses;
    }

    private static List<Step> food(Profile profile, BankEvidence evidence) {
        if (profile == null) return List.of();
        Map<Integer, Integer> listed = new LinkedHashMap<>();
        Map<Integer, SupplyCatalog.Family> families = new LinkedHashMap<>();
        for (Item item : profile.inventory()) {
            if (item == null || item.id() <= 0 || blighted(item.id())) continue;
            var family = SupplyCatalog.family(item.id()).orElse(null);
            if (family == null || family.role() != SupplyCatalog.Role.FOOD) continue;
            int id = family.primary().id();
            int units = family.potion() ? SharedItemOwnership.potionDose(item.id()).orElseThrow() : 1;
            listed.merge(id, units * Math.max(1, item.amount()), Math::addExact);
            families.putIfAbsent(id, family);
        }
        List<Step> steps = new ArrayList<>();
        for (var entry : listed.entrySet()) {
            int id = entry.getKey();
            var family = families.get(id);
            boolean potion = family.potion();
            Resolution stock = SharedItemOwnership.resolve(evidence, id, 1,
                potion ? Substitution.SAME_POTION : Substitution.EXACT_ITEM);
            steps.add(new Step(0, Kind.CARRY, family.name(), stockOf(Status.UNVERIFIED, evidence, stock), id, -1,
                containers(stock), stock.ownedFamilyDoses(), 0, true, false, "Keep for the trip.",
                restock(entry.getValue(), evidence, stock, potion, potion ? "doses" : "items")));
        }
        return steps;
    }

    private static Restock restock(long target, BankEvidence evidence, Resolution stock, boolean potion, String unit) {
        long carried = java.util.stream.Stream.concat(stock.exactStacks().stream(), stock.familyStacks().stream())
            .filter(stack -> stack.countsAsOwned() && stack.container() == SharedItemOwnership.Container.INVENTORY)
            .mapToLong(stack -> potion ? stack.totalDoses() : stack.quantity()).sum();
        boolean carriedKnown = evidence != null && evidence.carriedObserved()
            && (evidence.carriedLive() || (!evidence.stale() && !evidence.historicalArchive() && evidence.planningInput()));
        boolean stockComplete = carriedKnown && !evidence.stale()
            && evidence.population() == BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT
            && (evidence.bankStillOpen() || !evidence.carriedLive());
        return new Restock(target, carried, carriedKnown, stockComplete, unit);
    }

    private static void noteBlighted(String boss, BankEvidence evidence, List<Step> steps, List<String> warnings) {
        boolean wilderness = BossRegistry.wilderness(boss);
        Blighted food = null;
        int foodQty = 0;
        Blighted potion = null;
        int potionQty = 0;
        for (Blighted item : BLIGHTED) {
            Resolution resolution = SharedItemOwnership.resolve(evidence, item.id, 1, Substitution.EXACT_ITEM);
            if (!resolution.satisfies()) continue;
            if (item.food && food == null) {
                food = item;
                foodQty = resolution.ownedExactQuantity();
            } else if (item.potion && potion == null) {
                potion = item;
                potionQty = resolution.ownedExactQuantity();
            }
        }
        if (food != null && wilderness) {
            steps.add(new Step(0, Kind.CARRY, food.name, Stock.AVAILABLE, food.id, -1, foodQty, 0, 0, true, false,
                foodQty + " observed. Kept for the Wilderness. Not a substitute for ordinary food, and not eaten at an ordinary boss."));
        } else if (food != null) {
            warnings.add(food.name + " is location-restricted. It can be used at Ferox or in the Wilderness, not at " + boss + ". It is not trip food for this boss.");
        }
        if (potion != null)
            warnings.add(potion.name + " is a different item from the ordinary potion. " + potionQty
                + " observed. It is not added to that dose count. It can be drunk at Ferox or in the Wilderness, not at an ordinary boss.");
    }

    private static List<Step> travel(String boss, BankEvidence evidence, AccountContext context, WorldAccess world) {
        if (world == WorldAccess.FREE)
            return List.of(route("Members routes", "Switch to a members world for this encounter."));
        if ("Zulrah".equals(boss)) {
            var scroll = SharedItemOwnership.resolve(evidence, ItemID.ZULANDRA_TELEPORT, 1, Substitution.EXACT_ITEM);
            String regicide = questRequirement(context, "Regicide");
            String scrollRoute = regicide.isEmpty() ? "Take 1 to the dock, then board the boat." : regicide.strip();
            if (scroll.satisfies() && scroll.selected().container() == SharedItemOwnership.Container.BANK)
                scrollRoute = "Banked. " + scrollRoute;
            if (world == WorldAccess.UNKNOWN) scrollRoute += " Members route.";
            var direct = new Step(0, Kind.DEPART, "Zul-andra teleport", stockOf(Status.UNVERIFIED, evidence, scroll),
                scroll.requestedId(), -1, scroll.ownedExactQuantity(), 0, 0, true, true, scrollRoute);
            return List.of(direct,
                route("Fairy ring BJS", regicide + fairyRing(context, evidence)
                    + "76 Agility (boostable) for stepping stones. " + agilityEvidence(context) + "Then take the boat."),
                route("Charter to Port Tyras", regicide + "Bring coins. Walk south to Zul-Andra and board the boat."));
        }
        return gg.feral.burrow.Java11Compat.on(boss, __sel22 -> { switch (__sel22) {
case "Vorkath": return List.of(route("Rellekka → Torfinn", questRequirement(context, "Dragon Slayer II")
                + "Take Torfinn’s boat from the docks to Ungael."));
case "Yama": return List.of(route("Fairy ring DJR", questRequirement(context, "A Kingdom Divided")
                + fairyRing(context, evidence) + "Chasm of Fire → Voice of Yama at the bottom."));
case "Vet'ion": return List.of(route("Vet’ion’s Rest", "North of the Bone Yard. Wilderness PvP. Check diary or boss task before leaving."));
case "Venenatis": return List.of(route("Silk Chasm", "East Wilderness, level 35. Check diary or boss task before leaving."));
default: return List.of(new Step(0, Kind.DEPART, "Travel", Stock.UNKNOWN, 0, -1, 0, 0, 0, false, false,
                "No researched route in Pre-Pot for this boss."));
} });
    }

    private static Step route(String title, String detail) {
        return new Step(0, Kind.DEPART, title, Stock.INSTRUCTION, 0, -1, 0, 0, 0, false, true, detail);
    }

    private static String questRequirement(AccountContext context, String quest) {
        return gg.feral.burrow.Java11Compat.on(context.quest(quest), __sel23 -> { switch (__sel23) {
case MET: return "";
case UNMET: return quest + " unfinished. ";
case UNKNOWN: return "Requires " + quest + " (unverified). ";
default: throw new IncompatibleClassChangeError();
} });
    }

    private static String fairyRing(AccountContext context, BankEvidence evidence) {
        // Permission is a Fairytale II quest stage. IN_PROGRESS alone does not establish that stage.
        String permission = gg.feral.burrow.Java11Compat.on(context.questStates().getOrDefault("Fairytale II - Cure a Queen", ""), __sel24 -> { switch (__sel24) {
case "FINISHED": return "";
case "NOT_STARTED": return "Unlock fairy rings in Fairytale II. ";
default: return "Verify fairy ring access. ";
} });
        for (int id : new int[]{ItemID.DRAMEN_STAFF, ItemID.LUNAR_STAFF}) {
            var staff = SharedItemOwnership.resolve(evidence, id, 1, Substitution.EXACT_ITEM);
            if (staff.satisfies()) {
                return permission + (staff.selected().container() == SharedItemOwnership.Container.BANK
                    ? "Staff in bank (unless diary waives it). " : "Staff carried. ");
            }
        }
        return permission + "Dramen/Lunar staff or Lumbridge Elite. ";
    }

    private static String agilityEvidence(AccountContext context) {
        Integer level = context.levelOf("Agility");
        return level == null ? "Agility unverified. " : level < 76 ? "Base " + level + ". " : "";
    }

    private static Profile profile(String boss, String method, Tier tier) {
        if (tier != null) {
            Profile found = profileOf(TieredOutfitterCatalog.find(boss, method, tier), boss);
            if (found != null) return found;
        }
        for (Tier candidate : Tier.values()) {
            Profile found = profileOf(TieredOutfitterCatalog.find(boss, method, candidate), boss);
            if (found != null) return found;
        }
        return null;
    }

    private static Profile profileOf(TieredOutfitterCatalog.Selection selection, String boss) {
        if (selection == null || selection.profile() == null) return null;
        return boss.equals(selection.profile().boss()) ? selection.profile() : null;
    }

    private static String shortNote(String note) {
        if (note == null || note.isBlank()) return "";
        String trimmed = note.replace('\n', ' ').trim();
        return trimmed.length() <= 140 ? trimmed : trimmed.substring(0, 137) + "...";
    }

    private static List<Blighted> loadBlighted() {
        List<Blighted> found = new ArrayList<>();
        try (var in = PrePotRoutine.class.getResourceAsStream("/gg/feral/burrow/core/build201-item-ids.tsv")) {
            if (in == null) throw new ExceptionInInitializerError("build201-item-ids.tsv missing");
            for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                String[] parts = line.split("\t");
                if (parts.length < 2 || !parts[0].startsWith("Blighted ")) continue;
                int id = Integer.parseInt(parts[1].trim());
                addBlighted(found, id, parts[0].trim());
            }
        } catch (IOException ex) {
            throw new ExceptionInInitializerError(ex);
        }
        try {
            for (Field field : ItemID.class.getFields()) {
                if (!field.getName().startsWith("BLIGHTED_")) continue;
                int id = field.getInt(null);
                if (found.stream().anyMatch(item -> item.id == id)) continue;
                String name = field.getName().toLowerCase(Locale.ROOT);
                if (!(name.contains("manta") || name.contains("karambwan") || name.contains("anglerfish")
                    || name.contains("restore") || name.contains("potion") || name.contains("brew")))
                    continue;
                addBlighted(found, id, field.getName().replace('_', ' ').toLowerCase(Locale.ROOT));
            }
        } catch (IllegalAccessException ex) {
            throw new ExceptionInInitializerError(ex);
        }
        return List.copyOf(found);
    }

    private static void addBlighted(List<Blighted> found, int id, String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        boolean food = lower.contains("manta") || lower.contains("karambwan") || lower.contains("anglerfish");
        boolean potion = lower.contains("restore") || lower.contains("potion") || lower.contains("brew");
        found.add(new Blighted(id, name, food, potion));
    }
}
