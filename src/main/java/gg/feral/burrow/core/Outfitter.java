package gg.feral.burrow.core;

import java.util.*;

/** Pure, host-independent plan, stock, and 8x7 bank-layout projection. */
public final class Outfitter {
    private Outfitter() { }

    public static final class Scope {
	private final String profile;
	private final long epoch;
	public String profile() { return profile; }
	public long epoch() { return epoch; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Scope)) return false;
		Scope o = (Scope) other;
		return java.util.Objects.equals(profile, o.profile) && epoch == o.epoch;
	}
	@Override public int hashCode() { return java.util.Objects.hash(profile, epoch); }
	@Override public String toString() { return "Scope[" + "profile=" + profile + ", " + "epoch=" + epoch + "]"; }

        public Scope(String profile, long epoch) {
            if (profile == null || profile.isBlank() || epoch < 0) throw new IllegalArgumentException("scope");
		this.profile = profile;
		this.epoch = epoch;
	}
    }
    public static final class Snapshot {
	private final Scope scope;
	private final long revision;
	private final Map<Integer, Integer> items;
	public Scope scope() { return scope; }
	public long revision() { return revision; }
	public Map<Integer, Integer> items() { return items; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Snapshot)) return false;
		Snapshot o = (Snapshot) other;
		return java.util.Objects.equals(scope, o.scope) && revision == o.revision && java.util.Objects.equals(items, o.items);
	}
	@Override public int hashCode() { return java.util.Objects.hash(scope, revision, items); }
	@Override public String toString() { return "Snapshot[" + "scope=" + scope + ", " + "revision=" + revision + ", " + "items=" + items + "]"; }

        public Snapshot(Scope scope, long revision, Map<Integer, Integer> items) {
            Objects.requireNonNull(scope, "scope");
            if (revision < 0) throw new IllegalArgumentException("revision");
            Objects.requireNonNull(items, "items");
            for (var e : items.entrySet()) if(e.getKey() <= 0 || e.getValue() < 0)
                throw new IllegalArgumentException("invalid bank count");
            items = Map.copyOf(items);
		this.scope = scope;
		this.revision = revision;
		this.items = items;
	}
    }
    public static final class Requirement {
	private final int itemId;
	private final String name;
	private final int amount;
	public int itemId() { return itemId; }
	public String name() { return name; }
	public int amount() { return amount; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Requirement)) return false;
		Requirement o = (Requirement) other;
		return itemId == o.itemId && java.util.Objects.equals(name, o.name) && amount == o.amount;
	}
	@Override public int hashCode() { return java.util.Objects.hash(itemId, name, amount); }
	@Override public String toString() { return "Requirement[" + "itemId=" + itemId + ", " + "name=" + name + ", " + "amount=" + amount + "]"; }

        public Requirement(int itemId, String name, int amount) {
            if (itemId <= 0 || amount < 1 || name == null || name.isBlank())
                throw new IllegalArgumentException("requirement");
		this.itemId = itemId;
		this.name = name;
		this.amount = amount;
	}
    }
    public static final class Template {
	private final String boss;
	private final String style;
	private final List<Requirement> gear;
	private final List<Requirement> inventory;
	public String boss() { return boss; }
	public String style() { return style; }
	public List<Requirement> gear() { return gear; }
	public List<Requirement> inventory() { return inventory; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Template)) return false;
		Template o = (Template) other;
		return java.util.Objects.equals(boss, o.boss) && java.util.Objects.equals(style, o.style) && java.util.Objects.equals(gear, o.gear) && java.util.Objects.equals(inventory, o.inventory);
	}
	@Override public int hashCode() { return java.util.Objects.hash(boss, style, gear, inventory); }
	@Override public String toString() { return "Template[" + "boss=" + boss + ", " + "style=" + style + ", " + "gear=" + gear + ", " + "inventory=" + inventory + "]"; }

        public Template(String boss, String style, List<Requirement> gear, List<Requirement> inventory) {
            if (boss == null || boss.isBlank() || style == null || style.isBlank() ||
                gear == null || gear.size() != 11 || inventory == null || inventory.size() > 28)
                throw new IllegalArgumentException("invalid template geometry");
            gear = Collections.unmodifiableList(new ArrayList<>(gear));
            // Wiki inventories can contain deliberately empty cells between items.
            inventory = Collections.unmodifiableList(new ArrayList<>(inventory));
		this.boss = boss;
		this.style = style;
		this.gear = gear;
		this.inventory = inventory;
	}
    }
    public enum Kind { SPACE, GEAR, INVENTORY }
    public enum Stock { UNVERIFIED, OWNED, MISSING, SPACE }
    public static final class Cell {
	private final int position;
	private final Kind kind;
	private final Requirement requirement;
	private final int allocated;
	private final Stock stock;
	public int position() { return position; }
	public Kind kind() { return kind; }
	public Requirement requirement() { return requirement; }
	public int allocated() { return allocated; }
	public Stock stock() { return stock; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Cell)) return false;
		Cell o = (Cell) other;
		return position == o.position && java.util.Objects.equals(kind, o.kind) && java.util.Objects.equals(requirement, o.requirement) && allocated == o.allocated && java.util.Objects.equals(stock, o.stock);
	}
	@Override public int hashCode() { return java.util.Objects.hash(position, kind, requirement, allocated, stock); }
	@Override public String toString() { return "Cell[" + "position=" + position + ", " + "kind=" + kind + ", " + "requirement=" + requirement + ", " + "allocated=" + allocated + ", " + "stock=" + stock + "]"; }

        public Cell(int position, Kind kind, Requirement requirement, int allocated, Stock stock) {
            if (position < 0 || position > 55 || allocated < 0) throw new IllegalArgumentException("cell");
		this.position = position;
		this.kind = kind;
		this.requirement = requirement;
		this.allocated = allocated;
		this.stock = stock;
	}
    }
    public static final class Plan {
	private final long planId;
	private final Scope scope;
	private final Template template;
	private final String mode;
	private final long bankRevision;
	private final List<Cell> cells;
	private final boolean bankVerified;
	public long planId() { return planId; }
	public Scope scope() { return scope; }
	public Template template() { return template; }
	public String mode() { return mode; }
	public long bankRevision() { return bankRevision; }
	public List<Cell> cells() { return cells; }
	public boolean bankVerified() { return bankVerified; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Plan)) return false;
		Plan o = (Plan) other;
		return planId == o.planId && java.util.Objects.equals(scope, o.scope) && java.util.Objects.equals(template, o.template) && java.util.Objects.equals(mode, o.mode) && bankRevision == o.bankRevision && java.util.Objects.equals(cells, o.cells) && bankVerified == o.bankVerified;
	}
	@Override public int hashCode() { return java.util.Objects.hash(planId, scope, template, mode, bankRevision, cells, bankVerified); }
	@Override public String toString() { return "Plan[" + "planId=" + planId + ", " + "scope=" + scope + ", " + "template=" + template + ", " + "mode=" + mode + ", " + "bankRevision=" + bankRevision + ", " + "cells=" + cells + ", " + "bankVerified=" + bankVerified + "]"; }

        public Plan(long planId, Scope scope, Template template, String mode, long bankRevision, List<Cell> cells, boolean bankVerified) {
            if (planId <= 0 || scope == null || template == null || mode == null ||
                cells == null || cells.size() != 56) throw new IllegalArgumentException("plan");
            cells = List.copyOf(cells);
		this.planId = planId;
		this.scope = scope;
		this.template = template;
		this.mode = mode;
		this.bankRevision = bankRevision;
		this.cells = cells;
		this.bankVerified = bankVerified;
	}
        public List<Cell> missing() {
            return cells.stream().filter(c -> c.stock() == Stock.MISSING).collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList));
        }
        public List<Cell> gear() {
            return cells.stream().filter(c -> c.kind() == Kind.GEAR).collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList));
        }
        public List<Cell> inventory() {
            return cells.stream().filter(c -> c.kind() == Kind.INVENTORY).collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList));
        }
    }
    /** Historical L01 positions in an immutable, externally read-only list. */
    public static final List<Integer> GEAR_POSITIONS = List.of(1,8,9,10,16,17,18,25,32,33,34);
    public static int inventoryPosition(int slot) {
        if (slot < 0 || slot >= 28) throw new IllegalArgumentException("slot");
        return 4 + (slot % 4) + 8 * (slot / 4);
    }
    /** One immutable resolved plan is consumed by UI, bank projection, and checklist. */
    public static Plan resolve(long planId, Scope scope, Template template, String mode, Snapshot bank) {
        Objects.requireNonNull(scope, "scope");
        Objects.requireNonNull(template, "template");
        if (bank != null && !scope.equals(bank.scope()))
            throw new IllegalArgumentException("stale or foreign account bank snapshot");
        if (!"Recommended".equals(mode) && !"Best in Bank".equals(mode))
            throw new IllegalArgumentException("unknown mode");
        Map<Integer,Integer> remaining = bank == null ? new HashMap<>() : new HashMap<>(bank.items());
        Cell[] grid = new Cell[56];
        for (int i = 0; i < 56; i++) grid[i] = new Cell(i, Kind.SPACE, null, 0, Stock.SPACE);
        for (int i = 0; i < 11; i++)
            fill(grid, GEAR_POSITIONS.get(i), Kind.GEAR, template.gear().get(i), remaining, bank != null);
        for (int i = 0; i < 28; i++) {
            Requirement r = i < template.inventory().size() ? template.inventory().get(i) : null;
            fill(grid, inventoryPosition(i), Kind.INVENTORY, r, remaining, bank != null);
        }
        return new Plan(planId, scope, template, mode, bank == null ? -1 : bank.revision(),
                        Arrays.asList(grid), bank != null);
    }
    private static void fill(Cell[] grid, int p, Kind kind, Requirement r,
                             Map<Integer,Integer> remaining, boolean observed) {
        if (r == null) {
            // Keep the exact physical role even for unused slots. A missing gear
            // recommendation is UNKNOWN, never an observed empty bank slot.
            grid[p] = new Cell(p, kind, null, 0,
                kind == Kind.GEAR ? Stock.UNVERIFIED : Stock.SPACE);
            return;
        }
        int allocated = observed ? Math.min(r.amount(), remaining.getOrDefault(r.itemId(),0)) : 0;
        if (observed) remaining.put(r.itemId(), remaining.getOrDefault(r.itemId(), 0) - allocated);
        grid[p] = new Cell(p, kind, r, allocated, !observed ? Stock.UNVERIFIED
                               : allocated == r.amount() ? Stock.OWNED : Stock.MISSING);
    }
    /** Demonstration fixtures only. NOT verified wiki advice and NOT a live bank scan. */
    public static Template scurriusSample() {
        return new Template("Scurrius", "Melee reference", Arrays.asList(
            new Requirement(10828,"Helm of neitiznot",1),
            new Requirement(6570,"Fire cape",1),
            new Requirement(1704,"Amulet of glory",1),
            null,
            new Requirement(4151,"Abyssal whip",1),
            new Requirement(10551,"Fighter torso",1),
            new Requirement(12954,"Dragon defender",1),
            new Requirement(1079,"Rune platelegs",1),
            new Requirement(7462,"Barrows gloves",1),
            new Requirement(3105,"Climbing boots",1),
            new Requirement(6737,"Berserker ring",1)
        ), List.of(
            new Requirement(2434,"Prayer potion (4)",1),
            new Requirement(2434,"Prayer potion (4)",1),
            new Requirement(2434,"Prayer potion (4)",1),
            new Requirement(2434,"Prayer potion (4)",1),
            new Requirement(385,"Shark",1),
            new Requirement(385,"Shark",1),
            new Requirement(385,"Shark",1),
            new Requirement(385,"Shark",1)
        ));
    }
    public static Snapshot sampleBank(Scope scope) {
        // 3 potions for 4 distinct slots; the fourth must be flagged missing.
        return new Snapshot(scope, 1, Map.ofEntries(
            Map.entry(10828,1),Map.entry(6570,1),Map.entry(1704,1),Map.entry(4151,1),
            Map.entry(10551,1),Map.entry(12954,1),Map.entry(1079,1),Map.entry(7462,1),
            Map.entry(3105,1),Map.entry(6737,1),Map.entry(2434,3),Map.entry(385,2)));
    }
}
