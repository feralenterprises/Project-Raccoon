package gg.feral.burrow.core;

import gg.feral.burrow.core.BestBankPlanner.GearCell;
import gg.feral.burrow.core.BestBankPlanner.GearStatus;
import gg.feral.burrow.gearlab.data.CombatClass;
import gg.feral.burrow.core.BestBankPlanner.SupplyCell;
import gg.feral.burrow.core.BestBankPlanner.SupplyStatus;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import gg.feral.burrow.gearlab.TptOptimizerBridge;
import gg.feral.burrow.inventory.SupplyCatalog;
import gg.feral.burrow.trip.AccessRules;
import gg.feral.burrow.trip.AccessRules.GrappleCrossing;
import java.util.*;

/**
 * TPT-INV2-20261107 (vertical slice): entry mechanics as a short timeline of equipment states.
 *
 * <p>The combat equipment chosen by Best Gear Setup's optimizer is preserved. When the combat weapon is verified
 * non-ranged and its ammo slot is completely empty, the owned Mith grapple may stay in that otherwise-unused slot
 * for the entire trip. Other travel gear is carried, equipped for crossing, then put back:
 * {@code PREPARE -> ACCESS -> FIGHT}. Every stage is checked against the 11
 * equipment slots and the 28 inventory cells, and a missing or unusable mandatory item is a blocker, never a
 * green plan.
 */
public final class TripAccess {
    private TripAccess() {}

    public enum StageName { PREPARE, ACCESS, FIGHT }

    /** One equipment state: slot -> item id (ItemFacts catalog slot order 0..10) and carried inventory cells. */
    public static final class Stage {
	private final StageName name;
	private final Map<Integer,Integer> worn;
	private final int carriedCells;
	private final String instruction;
	public StageName name() { return name; }
	public Map<Integer,Integer> worn() { return worn; }
	public int carriedCells() { return carriedCells; }
	public String instruction() { return instruction; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Stage)) return false;
		Stage o = (Stage) other;
		return java.util.Objects.equals(name, o.name) && java.util.Objects.equals(worn, o.worn) && carriedCells == o.carriedCells && java.util.Objects.equals(instruction, o.instruction);
	}
	@Override public int hashCode() { return java.util.Objects.hash(name, worn, carriedCells, instruction); }
	@Override public String toString() { return "Stage[" + "name=" + name + ", " + "worn=" + worn + ", " + "carriedCells=" + carriedCells + ", " + "instruction=" + instruction + "]"; }

        public Stage(StageName name, Map<Integer,Integer> worn, int carriedCells, String instruction) { worn = Collections.unmodifiableMap(new TreeMap<>(worn));
		this.name = name;
		this.worn = worn;
		this.carriedCells = carriedCells;
		this.instruction = instruction;
	}
    }

    /** Need -> item -> why/where -> stock -> cell cost -> withdrawal -> source. */
    public static final class Trace {
	private final String need;
	private final String item;
	private final String use;
	private final int stock;
	private final int cells;
	private final int withdraw;
	private final String source;
	public Trace(String need, String item, String use, int stock, int cells, int withdraw, String source) {
		this.need = need;
		this.item = item;
		this.use = use;
		this.stock = stock;
		this.cells = cells;
		this.withdraw = withdraw;
		this.source = source;
	}
	public String need() { return need; }
	public String item() { return item; }
	public String use() { return use; }
	public int stock() { return stock; }
	public int cells() { return cells; }
	public int withdraw() { return withdraw; }
	public String source() { return source; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Trace)) return false;
		Trace o = (Trace) other;
		return java.util.Objects.equals(need, o.need) && java.util.Objects.equals(item, o.item) && java.util.Objects.equals(use, o.use) && stock == o.stock && cells == o.cells && withdraw == o.withdraw && java.util.Objects.equals(source, o.source);
	}
	@Override public int hashCode() { return java.util.Objects.hash(need, item, use, stock, cells, withdraw, source); }
	@Override public String toString() { return "Trace[" + "need=" + need + ", " + "item=" + item + ", " + "use=" + use + ", " + "stock=" + stock + ", " + "cells=" + cells + ", " + "withdraw=" + withdraw + ", " + "source=" + source + "]"; }

        public String line() {
            return "Trip trace: " + need + " -> " + item + " -> " + use + " -> stock " + stock + " -> " + cells
                + " cell" + (cells == 1 ? "" : "s") + " -> withdraw " + withdraw + " -> " + source;
        }
    }

    public static final class Result {
	private final List<Stage> stages;
	private final List<Trace> trace;
	private final List<String> blockers;
	private final List<String> checks;
	private final List<String> notes;
	private final int peakCells;
	public Result(List<Stage> stages, List<Trace> trace, List<String> blockers, List<String> checks, List<String> notes, int peakCells) {
		this.stages = stages;
		this.trace = trace;
		this.blockers = blockers;
		this.checks = checks;
		this.notes = notes;
		this.peakCells = peakCells;
	}
	public List<Stage> stages() { return stages; }
	public List<Trace> trace() { return trace; }
	public List<String> blockers() { return blockers; }
	public List<String> checks() { return checks; }
	public List<String> notes() { return notes; }
	public int peakCells() { return peakCells; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Result)) return false;
		Result o = (Result) other;
		return java.util.Objects.equals(stages, o.stages) && java.util.Objects.equals(trace, o.trace) && java.util.Objects.equals(blockers, o.blockers) && java.util.Objects.equals(checks, o.checks) && java.util.Objects.equals(notes, o.notes) && peakCells == o.peakCells;
	}
	@Override public int hashCode() { return java.util.Objects.hash(stages, trace, blockers, checks, notes, peakCells); }
	@Override public String toString() { return "Result[" + "stages=" + stages + ", " + "trace=" + trace + ", " + "blockers=" + blockers + ", " + "checks=" + checks + ", " + "notes=" + notes + ", " + "peakCells=" + peakCells + "]"; }

        public static final Result NONE = new Result(List.of(), List.of(), List.of(), List.of(), List.of(), 0);
        public boolean applies() { return !stages.isEmpty() || !blockers.isEmpty(); }
    }

    private static final int AMMO = 3, WEAPON = 4, SHIELD = 6;

    /** AFK-P09: only reuse a genuinely empty ammo slot for a known, non-Ranged combat weapon. */
    static boolean canKeepGrappleWorn(GearCell ammo, Integer combatWeapon) {
        if (combatWeapon == null || ammo == null || ammo.planned() != null || ammo.shown() != null
                || ammo.status() != GearStatus.EMPTY) return false;
        var classes = TptOptimizerBridge.weaponClasses(combatWeapon);
        return !classes.isEmpty() && !classes.contains(CombatClass.RANGED);
    }

    /**
     * Apply every verified access rule for {@code boss}. Mutates {@code inv} (adds travel items to free cells, or to
     * the last plain-food cell) and {@code remaining} (allocates each physical unit once).
     */
    static Result apply(String boss, List<GearCell> gear, List<SupplyCell> inv, Map<Integer,Integer> remaining,
                        BankEvidence evidence, AccountContext ctx, Map<Integer,String> names) {
        var rules = AccessRules.forBoss(boss);
        if (rules.isEmpty()) return Result.NONE;
        Result out = Result.NONE;
        for (var rule : rules)
            if (rule instanceof GrappleCrossing) out = grapple((GrappleCrossing) rule, gear, inv, remaining, evidence, ctx, names);
        return out;
    }

    private static Result grapple(GrappleCrossing rule, List<GearCell> gear, List<SupplyCell> inv,
                                  Map<Integer,Integer> remaining, BankEvidence evidence, AccountContext ctx,
                                  Map<Integer,String> names) {
        List<String> blockers = new ArrayList<>(), checks = new ArrayList<>(), notes = new ArrayList<>();
        List<Trace> trace = new ArrayList<>();
        // Observed names first, then the names already shown in this plan.
        Map<Integer,String> known = new HashMap<>(names == null ? Map.of() : names);
        for (var c : gear) if (c.shown() != null && c.shown().name() != null) known.putIfAbsent(c.shown().id(), c.shown().name());
        for (var c : inv) if (c.shown() != null && c.shown().name() != null) known.putIfAbsent(c.shown().id(), c.shown().name());
        names = known;
        String where = rule.place() + " (" + rule.boss() + ")";
        String src = "source " + rule.source() + " (consulted " + rule.consulted() + ")";

        // 1. Skill gate: owning the items is not enough.
        Integer ranged = ctx == null ? null : ctx.levelOf("Ranged");
        if (ranged == null)
            checks.add("Access: Ranged level not observed; " + rule.place() + " needs " + rule.rangedLevel() + " Ranged for the mith grapple");
        else if (ranged < rule.rangedLevel())
            blockers.add("Access: " + rule.place() + " needs " + rule.rangedLevel() + " Ranged for the mith grapple; you have " + ranged);

        Map<Integer,Integer> worn = new TreeMap<>();
        for (int i = 0; i < 11; i++) {
            var c = gear.get(i);
            if (c.shown() != null && c.shown().id() > 0 && c.status().physicallyOwned()) worn.put(i, c.shown().id());
        }
        Integer combatWeapon = worn.get(WEAPON), combatAmmo = worn.get(AMMO);
        Map<Integer,Integer> stock = evidence.combined();

        // 2. Grapple: equipped in the AMMO slot during the crossing.
        int grappleStock = stock.getOrDefault(AccessRules.MITH_GRAPPLE, 0);
        int grappleCell = indexOf(inv, AccessRules.MITH_GRAPPLE);
        boolean grappleWorn = Objects.equals(combatAmmo, AccessRules.MITH_GRAPPLE);
        Item grapple = new Item(AccessRules.MITH_GRAPPLE, name(names, AccessRules.MITH_GRAPPLE, "Mith grapple"), 1);
        String grappleUse = "equip in the ammo slot to cross to " + where + ", then put back";
        // An owned grapple needs no pack cell when the actual combat weapon never uses ammo.
        // Preserve every existing weapon, blessing, ammunition choice and unobserved placeholder.
        int physicalGrappleCell = indexOfPhysical(inv, AccessRules.MITH_GRAPPLE);
        boolean keepWorn = canKeepGrappleWorn(gear.get(AMMO), combatWeapon)
            && (physicalGrappleCell >= 0 || remaining.getOrDefault(AccessRules.MITH_GRAPPLE, 0) > 0);
        if (keepWorn) {
            boolean alreadyCarried = physicalGrappleCell >= 0;
            if (alreadyCarried) {
                inv.set(physicalGrappleCell, new SupplyCell(null, null, SupplyStatus.EMPTY,
                    "Mith grapple moved into the otherwise-empty ammo slot"));
            } else allocate(remaining, AccessRules.MITH_GRAPPLE);
            // Remove a stale Wiki-only travel placeholder, but never remove a different real item.
            if (grappleCell >= 0 && grappleCell != physicalGrappleCell
                    && !physical(inv.get(grappleCell)))
                inv.set(grappleCell, new SupplyCell(null, null, SupplyStatus.EMPTY,
                    "Mith grapple is equipped, not required twice"));
            gear.set(AMMO, new GearCell(null, grapple, GearStatus.OWNED_SUBSTITUTE,
                "Owned Mith grapple remains equipped for the crossing and the fight; no ammo needed"));
            worn.put(AMMO, AccessRules.MITH_GRAPPLE);
            grappleWorn = true;
            trace.add(new Trace("ACCESS grapple", grapple.name(),
                "equipped in free ammo slot for the whole trip; no inventory cell",
                grappleStock, 0, alreadyCarried ? 0 : 1, src));
        } else if (grappleWorn) {
            trace.add(new Trace("ACCESS grapple", grapple.name(), "already worn in the ammo slot", grappleStock, 0, 0, src));
        } else if (grappleCell >= 0 && physical(inv.get(grappleCell))) {
            inv.set(grappleCell, new SupplyCell(inv.get(grappleCell).planned(), inv.get(grappleCell).shown(),
                SupplyStatus.SWITCH_OWNED, "Access: " + grappleUse));
            trace.add(new Trace("ACCESS grapple", grapple.name(), grappleUse, grappleStock, 1, 1, src));
        } else if (remaining.getOrDefault(AccessRules.MITH_GRAPPLE, 0) > 0) {
            int at = grappleCell >= 0 ? grappleCell : place(inv);
            if (at < 0) blockers.add("Access: no inventory cell left for the " + grapple.name());
            else {
                allocate(remaining, AccessRules.MITH_GRAPPLE);
                put(inv, at, new SupplyCell(grapple, grapple, SupplyStatus.SWITCH_OWNED, "Access: " + grappleUse), remaining);
                trace.add(new Trace("ACCESS grapple", grapple.name(), grappleUse, grappleStock, 1, 1, src));
            }
        } else {
            blockers.add("Access: Mith grapple not owned; it must be worn in the ammo slot to cross to " + where);
            int at = grappleCell >= 0 ? grappleCell : place(inv);
            if (at >= 0) put(inv, at, new SupplyCell(grapple, null, SupplyStatus.SWITCH_NOT_OBSERVED, "Access: missing - " + grappleUse), remaining);
            trace.add(new Trace("ACCESS grapple", grapple.name() + " (MISSING)", grappleUse, grappleStock, at >= 0 ? 1 : 0, 0, src));
        }

        // 3. Launcher: the combat weapon when it is a compatible crossbow, else a carried owned crossbow.
        boolean reuse = combatWeapon != null && AccessRules.grappleLauncher(combatWeapon);
        Item launcher = null;
        int launcherCell = -1;
        if (reuse) {
            trace.add(new Trace("ACCESS launcher", name(names, combatWeapon, "combat crossbow"),
                "already worn for combat; reused for the crossing", stock.getOrDefault(combatWeapon, 0), 0, 0, src));
        } else {
            // A crossbow the plan already carries (e.g. a Wiki switch) is reused before another is withdrawn.
            for (int i = 0; i < inv.size(); i++) {
                var c = inv.get(i);
                if (physical(c) && c.shown() != null && AccessRules.grappleLauncher(c.shown().id())
                        && (ranged == null || AccessRules.wieldRanged(c.shown().id()) <= ranged)) {
                    launcher = c.shown(); launcherCell = i;
                    trace.add(new Trace("ACCESS launcher", launcher.name(), "already carried; also used for the crossing",
                        stock.getOrDefault(launcher.id(), 0), 0, 0, src));
                    break;
                }
            }
            if (launcher == null) {
                Integer pick = null;
                List<Integer> ids = new ArrayList<>(remaining.keySet());
                Collections.sort(ids);
                for (int id : ids) {
                    if (remaining.getOrDefault(id, 0) <= 0 || !AccessRules.grappleLauncher(id)) continue;
                    if (ranged != null && AccessRules.wieldRanged(id) > ranged) continue;
                    if (pick == null || better(id, pick)) pick = id;
                }
                Item placeholder = new Item(9185, "Crossbow (any, not a love crossbow or ballista)", 1);
                String use = "equip in the weapon slot with the grapple to cross to " + where + ", then switch back"
                    + (combatWeapon == null ? "" : " to " + name(names, combatWeapon, "the combat weapon"));
                if (pick != null) {
                    launcher = new Item(pick, name(names, pick, catalogName(pick)), 1);
                    launcherCell = place(inv);
                    if (launcherCell < 0) blockers.add("Access: no inventory cell left for the " + launcher.name());
                    else {
                        allocate(remaining, pick);
                        put(inv, launcherCell, new SupplyCell(launcher, launcher, SupplyStatus.SWITCH_OWNED, "Access: " + use), remaining);
                        trace.add(new Trace("ACCESS launcher", launcher.name(), use, stock.getOrDefault(pick, 0), 1, 1, src));
                        if (!AccessRules.standardBoltCrossbow(pick))
                            checks.add("Access: " + launcher.name() + " is the only owned crossbow; the Wiki says any crossbow fires the grapple, but confirm this one in game");
                    }
                } else {
                    blockers.add("Access: no owned crossbow can fire the mith grapple to " + where
                        + " (any crossbow except the love crossbow and ballistae" + (ranged == null ? "" : ", wieldable at " + ranged + " Ranged") + ")");
                    int at = place(inv);
                    if (at >= 0) put(inv, at, new SupplyCell(placeholder, null, SupplyStatus.SWITCH_NOT_OBSERVED, "Access: missing - " + use), remaining);
                    trace.add(new Trace("ACCESS launcher", placeholder.name() + " (MISSING)", use, 0, at >= 0 ? 1 : 0, 0, src));
                }
            }
        }

        // 4. Simulate PREPARE -> ACCESS -> FIGHT against 11 slots and 28 cells.
        int carried = 0;
        for (var c : inv) if (physical(c)) carried++;
        List<Stage> stages = new ArrayList<>();
        stages.add(new Stage(StageName.PREPARE, worn, carried, "Wear the combat setup; carry the travel items"));
        int peak = carried;
        boolean haveGrapple = grappleWorn || indexOfPhysical(inv, AccessRules.MITH_GRAPPLE) >= 0;
        boolean haveLauncher = reuse || launcher != null && launcherCell >= 0;
        if (haveGrapple && haveLauncher) {
            Map<Integer,Integer> access = new TreeMap<>(worn);
            int cells = carried;
            List<String> steps = new ArrayList<>();
            if (!reuse) {
                // Equip the crossbow from its cell: the worn weapon swaps into that cell. A two-handed crossbow
                // also removes the shield, which needs a free cell first.
                if (AccessRules.twoHanded(launcher.id()) && access.containsKey(SHIELD)) {
                    cells += 1; peak = Math.max(peak, cells);
                    steps.add("unequip " + name(names, access.get(SHIELD), "shield"));
                    access.remove(SHIELD);
                }
                if (combatWeapon == null) cells -= 1;
                access.put(WEAPON, launcher.id());
                steps.add("equip " + launcher.name() + (combatWeapon == null ? "" : " (" + name(names, combatWeapon, "weapon") + " to its cell)"));
            }
            if (!grappleWorn) {
                if (combatAmmo == null) cells -= 1;
                access.put(AMMO, AccessRules.MITH_GRAPPLE);
                steps.add("equip " + grapple.name() + (combatAmmo == null ? "" : " (" + name(names, combatAmmo, "ammo") + " to its cell)"));
            }
            peak = Math.max(peak, cells);
            stages.add(new Stage(StageName.ACCESS, access, cells, String.join("; ", steps) + "; cross to " + rule.place()));
            stages.add(new Stage(StageName.FIGHT, worn, carried, grappleWorn
                ? "Re-equip the combat weapon; keep Mith grapple worn in the ammo slot for the fight"
                : "Re-equip the combat setup; travel items back to the inventory"));
            if (peak > InventoryPlanner28.SLOTS)
                blockers.add("Access: the crossing swap needs " + (peak - InventoryPlanner28.SLOTS) + " more free inventory cell(s)");
            notes.add("Trip · Prepare: wear the combat setup; carry " + (reuse ? "" : launcher.name() + " and ")
                + (grappleWorn ? "" : grapple.name()) + " (" + carried + "/28 cells)");
            notes.add("Trip · Access: " + stages.get(1).instruction() + " (peak " + peak + "/28 cells)");
            notes.add("Trip · Fight: re-equip " + (combatWeapon == null ? "the combat setup" : name(names, combatWeapon, "the combat weapon"))
                + (combatAmmo == null || grappleWorn ? "" : " and " + name(names, combatAmmo, "ammo"))
                + (grappleWorn ? "; Mith grapple remains in the ammo slot"
                    + (reuse ? "" : "; " + launcher.name() + " returns to the inventory")
                    : "; " + (reuse ? grapple.name() + " stays" : launcher.name() + " and " + grapple.name() + " stay")
                    + " in the inventory for the trip out"));
        }
        for (var t : trace) notes.add(t.line());
        if (evidence.historicalArchive() || evidence.stale())
            checks.add("Access items are from " + (evidence.stale() ? "a stale" : "a historical") + " bank read; reopen the bank before relying on them");
        return new Result(stages, trace, blockers, checks, notes, peak);
    }

    /** Standard-bolt crossbows first; then one-handed (no shield displaced); then the weakest; then id for determinism. */
    private static boolean better(int a, int b) {
        boolean as = AccessRules.standardBoltCrossbow(a), bs = AccessRules.standardBoltCrossbow(b);
        if (as != bs) return as;
        boolean a2 = AccessRules.twoHanded(a), b2 = AccessRules.twoHanded(b);
        if (a2 != b2) return !a2;
        int ca = AccessRules.launcherCost(a), cb = AccessRules.launcherCost(b);
        if (ca != cb) return ca < cb;
        return a < b;
    }

    /** First empty cell; else the last plain-food cell (food is optional, access is not). -1 when neither. */
    static int place(List<SupplyCell> inv) {
        for (int i = 0; i < inv.size(); i++) if (inv.get(i).status() == SupplyStatus.EMPTY) return i;
        for (int i = inv.size() - 1; i >= 0; i--) {
            var c = inv.get(i);
            if (c.shown() == null || c.status() != SupplyStatus.STOCKED) continue;
            var f = SupplyCatalog.family(c.shown().id());
            if (f.isPresent() && f.get().role() == SupplyCatalog.Role.FOOD && !f.get().potion()) return i;
        }
        return -1;
    }

    /** Put a travel cell; food it displaces goes back to the remaining stock (each unit allocated once). */
    private static void put(List<SupplyCell> inv, int at, SupplyCell cell, Map<Integer,Integer> remaining) {
        var old = inv.get(at);
        if (physical(old)) remaining.merge(old.shown().id(), Math.max(1, old.shown().amount()), Integer::sum);
        inv.set(at, cell);
    }

    static boolean physical(SupplyCell c) {
        if (c == null || c.shown() == null || c.shown().id() <= 0) return false;
        return gg.feral.burrow.Java11Compat.on(c.status(), __sel25 -> { switch (__sel25) {
case STOCKED: case LOWER_DOSE: case SHORT: case QUANTITY_UNSPECIFIED: case SWITCH_OWNED: case SWITCH_REQUIREMENT_UNMET: return true;
default: return false;
} });
    }
    private static int indexOf(List<SupplyCell> inv, int id) {
        for (int i = 0; i < inv.size(); i++) {
            var c = inv.get(i);
            if (c.planned() != null && c.planned().id() == id || c.shown() != null && c.shown().id() == id) return i;
        }
        return -1;
    }
    private static int indexOfPhysical(List<SupplyCell> inv, int id) {
        for (int i = 0; i < inv.size(); i++) if (physical(inv.get(i)) && inv.get(i).shown().id() == id) return i;
        return -1;
    }
    private static void allocate(Map<Integer,Integer> remaining, int id) {
        remaining.computeIfPresent(id, (k, v) -> v - 1);
    }
    private static String name(Map<Integer,String> names, int id, String fallback) {
        String n = names == null ? null : names.get(id);
        return n != null && !n.isBlank() ? n : fallback;
    }
    private static String catalogName(int id) {
        var g = TptOptimizerBridge.catalogEntryFor(id);
        if (g == null || g.getName() == null || g.getName().isEmpty()) return "Crossbow";
        String n = g.getName();
        return Character.toUpperCase(n.charAt(0)) + n.substring(1);
    }

    /** Geometry constant kept local so this class reads on its own. */
    private static final class InventoryPlanner28 { static final int SLOTS = 28; }
}
