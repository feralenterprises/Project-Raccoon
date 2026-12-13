package gg.feral.burrow.inventory;

import gg.feral.burrow.inventory.SupplyCatalog.Family;
import gg.feral.burrow.inventory.SupplyCatalog.Role;
import java.util.List;
import java.util.Objects;

/**
 * TPT-INVENTORY-W01: one line of an encounter's inventory requirement.
 *
 * <p>{@code families} is ordered: the first is the planned supply; later families are explicit, reviewed
 * alternatives whose differences are always explained in the plan. {@code quantity} is in items (a potion counts
 * as one item whatever its dose; dose totals are reported separately) or, for stackables, in stack units.
 */
public final class SupplyNeed {
	private final String key;
	private final Role role;
	private final String label;
	private final List<Family> families;
	private final Quantity quantity;
	private final Provenance provenance;
	private final String source;
	private final boolean required;
	private final List<String> alternatives;
	private final String note;
	public String key() { return key; }
	public Role role() { return role; }
	public String label() { return label; }
	public List<Family> families() { return families; }
	public Quantity quantity() { return quantity; }
	public Provenance provenance() { return provenance; }
	public String source() { return source; }
	public boolean required() { return required; }
	public List<String> alternatives() { return alternatives; }
	public String note() { return note; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof SupplyNeed)) return false;
		SupplyNeed o = (SupplyNeed) other;
		return java.util.Objects.equals(key, o.key) && java.util.Objects.equals(role, o.role) && java.util.Objects.equals(label, o.label) && java.util.Objects.equals(families, o.families) && java.util.Objects.equals(quantity, o.quantity) && java.util.Objects.equals(provenance, o.provenance) && java.util.Objects.equals(source, o.source) && required == o.required && java.util.Objects.equals(alternatives, o.alternatives) && java.util.Objects.equals(note, o.note);
	}
	@Override public int hashCode() { return java.util.Objects.hash(key, role, label, families, quantity, provenance, source, required, alternatives, note); }
	@Override public String toString() { return "SupplyNeed[" + "key=" + key + ", " + "role=" + role + ", " + "label=" + label + ", " + "families=" + families + ", " + "quantity=" + quantity + ", " + "provenance=" + provenance + ", " + "source=" + source + ", " + "required=" + required + ", " + "alternatives=" + alternatives + ", " + "note=" + note + "]"; }

    public SupplyNeed(String key, Role role, String label, List<Family> families, Quantity quantity, Provenance provenance, String source, boolean required, List<String> alternatives, String note) {
        Objects.requireNonNull(key); Objects.requireNonNull(role); Objects.requireNonNull(quantity);
        Objects.requireNonNull(provenance);
        families=List.copyOf(families);
        if(families.isEmpty()) throw new IllegalArgumentException("need without supply family: "+key);
        alternatives=alternatives==null?List.of():List.copyOf(alternatives);
        note=note==null?"":note;
        source=source==null?"":source;
		this.key = key;
		this.role = role;
		this.label = label;
		this.families = families;
		this.quantity = quantity;
		this.provenance = provenance;
		this.source = source;
		this.required = required;
		this.alternatives = alternatives;
		this.note = note;
	}
    public Family planned() { return families.get(0); }
    public boolean stackable() { return planned().primary().stackable(); }

    /** Where a quantity came from. Only WIKI_* entries are sourced; everything else is labelled as such. */
    public enum Provenance {
        WIKI_EXACT("Wiki-sourced item and count"),
        WIKI_RANGE("Wiki-sourced range"),
        WIKI_ITEM_ONLY("Wiki names the item; no count given"),
        BORROWED("Count borrowed from another sourced plan for this boss; not researched for this style"),
        TPT_SUGGESTION("TPT suggestion, not a researched requirement"),
        UNKNOWN("Quantity unknown");
        public final String label;
        Provenance(String label) { this.label=label; }
        public boolean sourced() { return this==WIKI_EXACT || this==WIKI_RANGE || this==WIKI_ITEM_ONLY; }
    }

    /**
     * EXACT/RANGE in items; UNKNOWN packs whatever is observed into one cell (stackables) and states that no trip
     * quantity is known; FILL takes remaining free slots, capped by {@code max} (TPT layout suggestion only).
     */
    public static final class Quantity {
	private final Kind kind;
	private final int min;
	private final int max;
	public Kind kind() { return kind; }
	public int min() { return min; }
	public int max() { return max; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Quantity)) return false;
		Quantity o = (Quantity) other;
		return java.util.Objects.equals(kind, o.kind) && min == o.min && max == o.max;
	}
	@Override public int hashCode() { return java.util.Objects.hash(kind, min, max); }
	@Override public String toString() { return "Quantity[" + "kind=" + kind + ", " + "min=" + min + ", " + "max=" + max + "]"; }

        public enum Kind { EXACT, RANGE, UNKNOWN, FILL }
        public Quantity(Kind kind, int min, int max) {
            if(min<0 || max<min) throw new IllegalArgumentException("bad quantity "+min+".."+max);
		this.kind = kind;
		this.min = min;
		this.max = max;
	}
        public static Quantity exact(int n) { return new Quantity(Kind.EXACT,n,n); }
        public static Quantity range(int lo,int hi) { return new Quantity(Kind.RANGE,lo,hi); }
        public static Quantity unknown() { return new Quantity(Kind.UNKNOWN,0,0); }
        public static Quantity fill(int cap) { return new Quantity(Kind.FILL,0,cap); }
        public String text() {
            return gg.feral.burrow.Java11Compat.on(kind, __sel18 -> { switch (__sel18) {
case EXACT: return String.valueOf(min);
case RANGE: return min+"-"+max;
case UNKNOWN: return "unknown";
case FILL: return "fills free space (up to "+max+")";
default: throw new IncompatibleClassChangeError();
} });
        }
    }
}
