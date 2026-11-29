package gg.feral.burrow.inventory;

import gg.feral.burrow.inventory.SupplyCatalog.Family;
import gg.feral.burrow.inventory.SupplyCatalog.Item;
import gg.feral.burrow.inventory.SupplyCatalog.Role;
import gg.feral.burrow.inventory.SupplyNeed.Quantity;
import java.util.*;

/**
 * TPT-INVENTORY-W01: reusable, bank-aware boss inventory planner. Pure Java, deterministic and stateless.
 *
 * <p>Rules:
 * <ul>
 *   <li>Every observed unit is allocated at most once: one shared remaining-stock map is consumed by all needs, and
 *       the caller passes stock that already excludes worn equipment.</li>
 *   <li>The inventory never exceeds {@code slotLimit} (28 for a player inventory). Non-stackables take one slot each;
 *       a stackable takes one slot per distinct item ID.</li>
 *   <li>Potions are packed highest dose first; the plan reports planned versus packed DOSES, never only potions.</li>
 *   <li>A different supply (another food, super restore for a prayer potion, a weaker antipoison) is only used when
 *       the need lists it, and the line then states what differs.</li>
 *   <li>Observed, missing, unknown-quantity, historical and unverified-charge states stay distinct in
 *       {@link Status} and in the line text. Nothing here declares a trip ready or estimates trip length.</li>
 * </ul>
 */
public final class InventoryPlanner {
    private InventoryPlanner() {}
    public static final int INVENTORY_SLOTS=28;

    /** Where the stock came from. Historical evidence may plan but never authorises a withdrawal. */
    public enum Evidence {
        LIVE("live bank"), LIVE_STALE("bank read, inventory or gear changed since"),
        HISTORICAL("historical bank memory, not currently verified"),
        HISTORICAL_STALE("historical bank memory, 7+ days old"), NONE("no bank snapshot");
        public final String label;
        Evidence(String label) { this.label=label; }
        public boolean historical() { return this==HISTORICAL || this==HISTORICAL_STALE; }
        public boolean current() { return this==LIVE; }
    }

    /**
     * @param available observed units still unallocated (bank + inventory + worn, minus the worn setup)
     * @param worn      item IDs in the selected worn setup (used only to recognise worn protection)
     */
    public static final class Stock {
	private final Map<Integer,Integer> available;
	private final Set<Integer> worn;
	private final Evidence evidence;
	private final long observedAtMillis;
	public Map<Integer,Integer> available() { return available; }
	public Set<Integer> worn() { return worn; }
	public Evidence evidence() { return evidence; }
	public long observedAtMillis() { return observedAtMillis; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Stock)) return false;
		Stock o = (Stock) other;
		return java.util.Objects.equals(available, o.available) && java.util.Objects.equals(worn, o.worn) && java.util.Objects.equals(evidence, o.evidence) && observedAtMillis == o.observedAtMillis;
	}
	@Override public int hashCode() { return java.util.Objects.hash(available, worn, evidence, observedAtMillis); }
	@Override public String toString() { return "Stock[" + "available=" + available + ", " + "worn=" + worn + ", " + "evidence=" + evidence + ", " + "observedAtMillis=" + observedAtMillis + "]"; }

        public Stock(Map<Integer,Integer> available, Set<Integer> worn, Evidence evidence, long observedAtMillis) {
            available=Map.copyOf(available); worn=Set.copyOf(worn); Objects.requireNonNull(evidence);
            for(var e:available.entrySet()) if(e.getKey()<=0 || e.getValue()<0)
                throw new IllegalArgumentException("invalid stock entry "+e);
		this.available = available;
		this.worn = worn;
		this.evidence = evidence;
		this.observedAtMillis = observedAtMillis;
	}
        public int have(int id) { return available.getOrDefault(id,0); }
    }

    public enum Status {
        OBSERVED("Observed"), LOWER_DOSE("Observed, lower doses"), SUBSTITUTE("Different supply"),
        PARTIAL("Partly observed"), MISSING("Not observed"), QUANTITY_UNKNOWN("Observed, trip quantity unknown"),
        NO_SPACE("No inventory space"), ROUTE_ALTERNATIVE("Not observed, alternative route"),
        SATISFIED_BY_WORN("Covered by worn item"), NOT_APPLICABLE("Not needed");
        public final String label;
        Status(String label) { this.label=label; }
        public boolean packedSomething() { return this==OBSERVED || this==LOWER_DOSE || this==SUBSTITUTE || this==PARTIAL || this==QUANTITY_UNKNOWN; }
    }

    public static final class Pack {
	private final int itemId;
	private final String name;
	private final int quantity;
	private final int slots;
	private final String family;
	private final int dosesEach;
	private final int healEach;
	private final boolean stackable;
	public Pack(int itemId, String name, int quantity, int slots, String family, int dosesEach, int healEach, boolean stackable) {
		this.itemId = itemId;
		this.name = name;
		this.quantity = quantity;
		this.slots = slots;
		this.family = family;
		this.dosesEach = dosesEach;
		this.healEach = healEach;
		this.stackable = stackable;
	}
	public int itemId() { return itemId; }
	public String name() { return name; }
	public int quantity() { return quantity; }
	public int slots() { return slots; }
	public String family() { return family; }
	public int dosesEach() { return dosesEach; }
	public int healEach() { return healEach; }
	public boolean stackable() { return stackable; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Pack)) return false;
		Pack o = (Pack) other;
		return itemId == o.itemId && java.util.Objects.equals(name, o.name) && quantity == o.quantity && slots == o.slots && java.util.Objects.equals(family, o.family) && dosesEach == o.dosesEach && healEach == o.healEach && stackable == o.stackable;
	}
	@Override public int hashCode() { return java.util.Objects.hash(itemId, name, quantity, slots, family, dosesEach, healEach, stackable); }
	@Override public String toString() { return "Pack[" + "itemId=" + itemId + ", " + "name=" + name + ", " + "quantity=" + quantity + ", " + "slots=" + slots + ", " + "family=" + family + ", " + "dosesEach=" + dosesEach + ", " + "healEach=" + healEach + ", " + "stackable=" + stackable + "]"; }
}

    public static final class Line {
	private final int index;
	private final SupplyNeed need;
	private final Status status;
	private final int desired;
	private final int packedUnits;
	private final List<Pack> packs;
	private final int plannedDoses;
	private final int packedDoses;
	private final int plannedHeal;
	private final int packedHeal;
	private final int observedUnits;
	private final boolean limitedBySpace;
	private final String detail;
	public int index() { return index; }
	public SupplyNeed need() { return need; }
	public Status status() { return status; }
	public int desired() { return desired; }
	public int packedUnits() { return packedUnits; }
	public List<Pack> packs() { return packs; }
	public int plannedDoses() { return plannedDoses; }
	public int packedDoses() { return packedDoses; }
	public int plannedHeal() { return plannedHeal; }
	public int packedHeal() { return packedHeal; }
	public int observedUnits() { return observedUnits; }
	public boolean limitedBySpace() { return limitedBySpace; }
	public String detail() { return detail; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Line)) return false;
		Line o = (Line) other;
		return index == o.index && java.util.Objects.equals(need, o.need) && java.util.Objects.equals(status, o.status) && desired == o.desired && packedUnits == o.packedUnits && java.util.Objects.equals(packs, o.packs) && plannedDoses == o.plannedDoses && packedDoses == o.packedDoses && plannedHeal == o.plannedHeal && packedHeal == o.packedHeal && observedUnits == o.observedUnits && limitedBySpace == o.limitedBySpace && java.util.Objects.equals(detail, o.detail);
	}
	@Override public int hashCode() { return java.util.Objects.hash(index, need, status, desired, packedUnits, packs, plannedDoses, packedDoses, plannedHeal, packedHeal, observedUnits, limitedBySpace, detail); }
	@Override public String toString() { return "Line[" + "index=" + index + ", " + "need=" + need + ", " + "status=" + status + ", " + "desired=" + desired + ", " + "packedUnits=" + packedUnits + ", " + "packs=" + packs + ", " + "plannedDoses=" + plannedDoses + ", " + "packedDoses=" + packedDoses + ", " + "plannedHeal=" + plannedHeal + ", " + "packedHeal=" + packedHeal + ", " + "observedUnits=" + observedUnits + ", " + "limitedBySpace=" + limitedBySpace + ", " + "detail=" + detail + "]"; }

        public Line(int index, SupplyNeed need, Status status, int desired, int packedUnits, List<Pack> packs, int plannedDoses, int packedDoses, int plannedHeal, int packedHeal, int observedUnits, boolean limitedBySpace, String detail) { packs=List.copyOf(packs);
		this.index = index;
		this.need = need;
		this.status = status;
		this.desired = desired;
		this.packedUnits = packedUnits;
		this.packs = packs;
		this.plannedDoses = plannedDoses;
		this.packedDoses = packedDoses;
		this.plannedHeal = plannedHeal;
		this.packedHeal = packedHeal;
		this.observedUnits = observedUnits;
		this.limitedBySpace = limitedBySpace;
		this.detail = detail;
	}
        public int slots() { return packs.stream().mapToInt(Pack::slots).sum(); }
    }

    /** One inventory position. {@code placeholder} marks an unobserved planned item (no stock, no slot used). */
    public static final class Cell {
	private final int itemId;
	private final String name;
	private final int quantity;
	private final int line;
	private final boolean placeholder;
	public Cell(int itemId, String name, int quantity, int line, boolean placeholder) {
		this.itemId = itemId;
		this.name = name;
		this.quantity = quantity;
		this.line = line;
		this.placeholder = placeholder;
	}
	public int itemId() { return itemId; }
	public String name() { return name; }
	public int quantity() { return quantity; }
	public int line() { return line; }
	public boolean placeholder() { return placeholder; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Cell)) return false;
		Cell o = (Cell) other;
		return itemId == o.itemId && java.util.Objects.equals(name, o.name) && quantity == o.quantity && line == o.line && placeholder == o.placeholder;
	}
	@Override public int hashCode() { return java.util.Objects.hash(itemId, name, quantity, line, placeholder); }
	@Override public String toString() { return "Cell[" + "itemId=" + itemId + ", " + "name=" + name + ", " + "quantity=" + quantity + ", " + "line=" + line + ", " + "placeholder=" + placeholder + "]"; }
}

    public static final class Plan {
	private final String profileKey;
	private final EncounterSupplyProfile.Coverage coverage;
	private final Evidence evidence;
	private final long observedAtMillis;
	private final List<Line> lines;
	private final List<Cell> cells;
	private final int usedSlots;
	private final int freeSlots;
	private final List<String> summary;
	private final List<String> warnings;
	public String profileKey() { return profileKey; }
	public EncounterSupplyProfile.Coverage coverage() { return coverage; }
	public Evidence evidence() { return evidence; }
	public long observedAtMillis() { return observedAtMillis; }
	public List<Line> lines() { return lines; }
	public List<Cell> cells() { return cells; }
	public int usedSlots() { return usedSlots; }
	public int freeSlots() { return freeSlots; }
	public List<String> summary() { return summary; }
	public List<String> warnings() { return warnings; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Plan)) return false;
		Plan o = (Plan) other;
		return java.util.Objects.equals(profileKey, o.profileKey) && java.util.Objects.equals(coverage, o.coverage) && java.util.Objects.equals(evidence, o.evidence) && observedAtMillis == o.observedAtMillis && java.util.Objects.equals(lines, o.lines) && java.util.Objects.equals(cells, o.cells) && usedSlots == o.usedSlots && freeSlots == o.freeSlots && java.util.Objects.equals(summary, o.summary) && java.util.Objects.equals(warnings, o.warnings);
	}
	@Override public int hashCode() { return java.util.Objects.hash(profileKey, coverage, evidence, observedAtMillis, lines, cells, usedSlots, freeSlots, summary, warnings); }
	@Override public String toString() { return "Plan[" + "profileKey=" + profileKey + ", " + "coverage=" + coverage + ", " + "evidence=" + evidence + ", " + "observedAtMillis=" + observedAtMillis + ", " + "lines=" + lines + ", " + "cells=" + cells + ", " + "usedSlots=" + usedSlots + ", " + "freeSlots=" + freeSlots + ", " + "summary=" + summary + ", " + "warnings=" + warnings + "]"; }

        public Plan(String profileKey, EncounterSupplyProfile.Coverage coverage, Evidence evidence, long observedAtMillis, List<Line> lines, List<Cell> cells, int usedSlots, int freeSlots, List<String> summary, List<String> warnings) {
            lines=List.copyOf(lines); cells=Collections.unmodifiableList(new ArrayList<>(cells));
            summary=List.copyOf(summary); warnings=List.copyOf(warnings);
		this.profileKey = profileKey;
		this.coverage = coverage;
		this.evidence = evidence;
		this.observedAtMillis = observedAtMillis;
		this.lines = lines;
		this.cells = cells;
		this.usedSlots = usedSlots;
		this.freeSlots = freeSlots;
		this.summary = summary;
		this.warnings = warnings;
	}
        public Optional<Line> line(String key) { return lines.stream().filter(l->l.need().key().equals(key)).findFirst(); }
        /** Units of one item ID packed across all lines (allocation audit). */
        public int packed(int itemId) {
            return lines.stream().flatMap(l->l.packs().stream()).filter(p->p.itemId()==itemId).mapToInt(Pack::quantity).sum();
        }
    }

    private static int priority(Role r) {
        return gg.feral.burrow.Java11Compat.on(r, __sel15 -> { switch (__sel15) {
case ACCESS: return 0;
case TELEPORT: return 1;
case SWITCH: return 2;
case RUNES: case AMMO: case CHARGES: return 3;
case ANTIPOISON: case ANTIFIRE: return 4;
case PRAYER: return 5;
case BOOST: return 6;
case UTILITY: return 7;
case FOOD: return 8;
default: throw new IncompatibleClassChangeError();
} });
    }

    public static Plan plan(EncounterSupplyProfile profile, Stock stock) {
        return plan(profile,stock,INVENTORY_SLOTS);
    }

    public static Plan plan(EncounterSupplyProfile profile, Stock stock, int slotLimit) {
        Objects.requireNonNull(profile); Objects.requireNonNull(stock);
        if(slotLimit<0 || slotLimit>INVENTORY_SLOTS) throw new IllegalArgumentException("slot limit "+slotLimit);
        Map<Integer,Integer> remaining=new HashMap<>(stock.available());
        // Stable order: priority, then FILL needs last, then declaration order.
        List<Integer> order=new ArrayList<>();
        for(int i=0;i<profile.needs().size();i++) order.add(i);
        order.sort(Comparator.<Integer>comparingInt(i->profile.needs().get(i).quantity().kind()==Quantity.Kind.FILL?1:0)
            .thenComparingInt(i->priority(profile.needs().get(i).role())).thenComparingInt(i->i));
        Line[] lines=new Line[profile.needs().size()];
        int free=slotLimit;
        Set<Integer> stackSlotsUsed=new HashSet<>();
        for(int idx:order) {
            SupplyNeed need=profile.needs().get(idx);
            int room=free;
            if(need.quantity().kind()==Quantity.Kind.FILL) {
                // TPT-INVENTORY-W08: food never takes the cell a required, unmet need shows its placeholder in, so a
                // missing rune or protection stays visible in the grid instead of disappearing under food.
                int reserve=0;
                for(Line l:lines) if(l!=null && l.need().required() && l.need().quantity().kind()!=Quantity.Kind.FILL
                        && (l.status()==Status.MISSING || l.status()==Status.NO_SPACE)) reserve++;
                room=Math.max(0,free-reserve);
            }
            Line line=planNeed(idx,need,stock,remaining,room,stackSlotsUsed,profile.boss());
            free-=line.slots();
            lines[idx]=line;
        }
        List<Line> all=List.of(lines);
        // Cells: packed items first in profile order, then one placeholder per unmet need while space remains.
        List<Cell> cells=new ArrayList<>(Collections.nCopies(slotLimit,(Cell)null));
        int pos=0;
        // W02 shared-stack repair: a stackable ID occupies ONE cell holding everything allocated to it by every
        // need (previously a second need's 20 runes were allocated but the cell still showed the first need's 10).
        Map<Integer,Integer> stackCell=new HashMap<>();
        Map<Integer,List<String>> stackShares=new LinkedHashMap<>();
        for(Line l:all) for(Pack p:l.packs()) {
            if(p.stackable()) {
                stackShares.computeIfAbsent(p.itemId(),k->new ArrayList<>()).add(l.need().label()+" "+p.quantity());
                Integer at=stackCell.get(p.itemId());
                if(at==null) {
                    if(p.slots()==0) throw new IllegalStateException("stack without a slot: "+p.itemId());
                    stackCell.put(p.itemId(),pos);
                    cells.set(pos++,new Cell(p.itemId(),p.name(),p.quantity(),l.index(),false));
                } else {
                    Cell c=cells.get(at);
                    cells.set(at,new Cell(c.itemId(),c.name(),c.quantity()+p.quantity(),c.line(),false));
                }
                continue;
            }
            for(int s=0;s<p.slots();s++) cells.set(pos++,new Cell(p.itemId(),p.name(),1,l.index(),false));
        }
        int used=pos;
        for(Line l:all) {
            if(pos>=slotLimit) break;
            // Only REQUIRED unmet needs get a visible placeholder; optional extras and route items with
            // alternatives are reported in the line text instead of occupying the grid.
            if(l.need().required() && (l.status()==Status.MISSING || l.status()==Status.NO_SPACE
                    || l.status()==Status.ROUTE_ALTERNATIVE)) {
                Item p=l.need().planned().primary();
                cells.set(pos++,new Cell(p.id(),p.name(),Math.max(1,l.desired()),l.index(),true));
            }
        }
        List<String> warnings=warnings(profile,stock,all);
        stackShares.forEach((id,shares)->{ if(shares.size()>1)
            warnings.add("Shared stack: one "+SupplyCatalog.item(id).map(SupplyCatalog.Item::name).orElse("item "+id)
                +" slot holds "+String.join(" + ",shares)+" (single slot, total shown)"); });
        return new Plan(profile.key(),profile.coverage(),stock.evidence(),stock.observedAtMillis(),all,cells,used,
            slotLimit-used,summary(all),warnings);
    }

    private static Line planNeed(int idx, SupplyNeed need, Stock stock, Map<Integer,Integer> remaining, int free,
                                 Set<Integer> stackSlotsUsed, String boss) {
        int observed=0;
        for(Family f:need.families()) for(Item it:f.items()) observed+=remaining.getOrDefault(it.id(),0);
        // Worn protection satisfies a poison need without using a slot.
        if(need.role()==Role.ANTIPOISON) {
            for(int id:stock.worn()) if(SupplyCatalog.POISON_IMMUNE_WORN.containsKey(id))
                return new Line(idx,need,Status.SATISFIED_BY_WORN,0,0,List.of(),0,0,0,0,observed,false,
                    "Worn "+SupplyCatalog.POISON_IMMUNE_WORN.get(id)+" gives poison immunity; its charges cannot be read from the bank"
                        +" · Wiki: Dagannoth Kings/Strategies footnote");
        }
        if(need.key().equals("hammer")) {
            for(int id:stock.worn()) if(SupplyCatalog.DOOR_HAMMERS.containsKey(id))
                return new Line(idx,need,Status.SATISFIED_BY_WORN,0,0,List.of(),0,0,0,0,observed,false,
                    "Worn "+SupplyCatalog.DOOR_HAMMERS.get(id)+" can bang the Bandos Stronghold door instead of a hammer");
        }
        if(need.role()==Role.ACCESS || need.role()==Role.SWITCH) {
            for(Family f:need.families()) for(Item it:f.items()) if(stock.worn().contains(it.id()))
                return new Line(idx,need,Status.SATISFIED_BY_WORN,0,0,List.of(),0,0,0,0,observed,false,
                    need.role().label+": "+need.label()+" · worn "+it.name()+" covers it; nothing packed"
                    +(need.alternatives().isEmpty()?"":" · alternatives: "+String.join("; ",need.alternatives())));
        }
        Quantity q=need.quantity();
        boolean stackable=need.stackable();
        int desired=gg.feral.burrow.Java11Compat.on(q.kind(), __sel16 -> { switch (__sel16) {
case EXACT: case RANGE: return q.max();
case FILL: return stackable?q.max():Math.min(q.max(),free);
case UNKNOWN: return stackable?Integer.MAX_VALUE:0;
default: throw new IncompatibleClassChangeError();
} });
        List<Pack> packs=new ArrayList<>();
        int packed=0,slotsLeft=free;
        boolean limited=false;
        // W02 potion choice: for potions, slots go to the most effect-weighted doses first (doses x family
        // potency), ties to the planned supply. Four Super restore(4) now win over four Prayer potion(1).
        final List<Family> famsIn=new ArrayList<>(); final List<Item> itemsIn=new ArrayList<>();
        for(Family f:need.families()) for(Item it:f.items()) { famsIn.add(f); itemsIn.add(it); }
        boolean ranked=need.planned().potion();
        List<Integer> ix=new ArrayList<>();
        for(int i=0;i<itemsIn.size();i++) ix.add(i);
        if(ranked)
            ix.sort(Comparator.<Integer>comparingDouble(i->-itemsIn.get(i).doses()*famsIn.get(i).potency())
                .thenComparingInt(i->need.families().indexOf(famsIn.get(i))).thenComparingInt(i->-itemsIn.get(i).doses()));
        List<Family> famOf=new ArrayList<>(); List<Item> order=new ArrayList<>();
        for(int i:ix){ famOf.add(famsIn.get(i)); order.add(itemsIn.get(i)); }
        if(desired>0) {
            outer:
            for(int ci=0;ci<order.size();ci++) {
                Family f=famOf.get(ci); Item it=order.get(ci);
                if(packed>=desired) break outer;
                if(gg.feral.burrow.core.BossRegistry.freeToPlay(boss) && SupplyCatalog.membersConsumable(it.id())) continue;
                int have=remaining.getOrDefault(it.id(),0);
                if(have<=0) continue;
                int take,slots;
                if(it.stackable()) {
                    boolean needsSlot=!stackSlotsUsed.contains(it.id());
                    if(needsSlot && slotsLeft<=0){limited=true;continue;}
                    take=Math.min(have,desired-packed);
                    slots=needsSlot?1:0;
                    if(needsSlot) stackSlotsUsed.add(it.id());
                } else {
                    take=Math.min(have,Math.min(desired-packed,slotsLeft));
                    if(take<Math.min(have,desired-packed)) limited=true;
                    if(take<=0) continue;
                    slots=take;
                }
                slotsLeft-=slots;
                int left=have-take;
                if(left>0) remaining.put(it.id(),left); else remaining.remove(it.id());
                packed+=take;
                packs.add(new Pack(it.id(),it.name(),take,slots,f.key(),it.doses(),it.heal(),it.stackable()));
            }
        }
        Item primary=need.planned().primary();
        int target=q.kind()==Quantity.Kind.UNKNOWN?packed:desired;
        int plannedDoses=primary.doses()>0?target*primary.doses():0;
        int packedDoses=packs.stream().mapToInt(p->p.dosesEach()*p.quantity()).sum();
        boolean fixedHeal=primary.heal()>0 && packs.stream().allMatch(p->p.healEach()>0);
        int plannedHeal=fixedHeal?target*primary.heal():0;
        int packedHeal=fixedHeal?packs.stream().mapToInt(p->p.healEach()*p.quantity()).sum():0;
        boolean otherFamily=packs.stream().anyMatch(p->!p.family().equals(need.planned().key()));
        boolean lowerDose=packs.stream().anyMatch(p->p.dosesEach()>0 && p.dosesEach()<primary.doses());
        int minimum=gg.feral.burrow.Java11Compat.on(q.kind(), __sel17 -> { switch (__sel17) {
case EXACT: case RANGE: return q.min();
case FILL: case UNKNOWN: return 0;
default: throw new IncompatibleClassChangeError();
} });
        Status status;
        if(q.kind()==Quantity.Kind.UNKNOWN) {
            status=packed>0 || (!stackable && observed>0)?Status.QUANTITY_UNKNOWN
                :limited?Status.NO_SPACE
                :need.alternatives().isEmpty()?Status.MISSING:Status.ROUTE_ALTERNATIVE;
        } else if(packed==0) {
            status=limited?Status.NO_SPACE:need.alternatives().isEmpty()?Status.MISSING:Status.ROUTE_ALTERNATIVE;
            if(q.kind()==Quantity.Kind.FILL && !limited && desired==0) status=Status.NO_SPACE;
        } else if(packed<minimum || (q.kind()==Quantity.Kind.EXACT && packed<desired)) {
            status=Status.PARTIAL;
        } else if(otherFamily) status=Status.SUBSTITUTE;
        else if(lowerDose) status=Status.LOWER_DOSE;
        else status=Status.OBSERVED;
        return new Line(idx,need,status,q.kind()==Quantity.Kind.UNKNOWN?0:desired,packed,packs,plannedDoses,packedDoses,
            plannedHeal,packedHeal,observed,limited,detail(need,status,desired,packed,packs,plannedDoses,packedDoses,
                plannedHeal,packedHeal,observed,limited,stock.evidence()));
    }

    private static String detail(SupplyNeed need, Status status, int desired, int packed, List<Pack> packs,
                                 int plannedDoses, int packedDoses, int plannedHeal, int packedHeal, int observed,
                                 boolean limited, Evidence evidence) {
        StringBuilder sb=new StringBuilder();
        sb.append(need.role().label).append(": ").append(need.label());
        Quantity q=need.quantity();
        if(q.kind()!=Quantity.Kind.UNKNOWN) sb.append(" · wanted ").append(q.text());
        sb.append(" · ").append(status.label);
        if(!packs.isEmpty()) {
            sb.append(" · packed ");
            List<String> parts=new ArrayList<>();
            for(Pack p:packs) parts.add(p.quantity()+" × "+p.name());
            sb.append(String.join(" + ",parts));
        } else if(observed>0 && q.kind()==Quantity.Kind.UNKNOWN) sb.append(" · ").append(observed).append(" observed");
        if(plannedDoses>0 || packedDoses>0) {
            sb.append(" · ").append(packedDoses).append(" doses");
            if(q.kind()!=Quantity.Kind.UNKNOWN && q.kind()!=Quantity.Kind.FILL) sb.append(" of ").append(plannedDoses).append(" planned");
        }
        if(plannedHeal>0 && packedHeal!=plannedHeal && q.kind()!=Quantity.Kind.FILL)
            sb.append(" · fixed healing ").append(packedHeal).append(" of ").append(plannedHeal).append(" HP planned");
        if(status==Status.SUBSTITUTE) {
            Set<String> seen=new LinkedHashSet<>();
            for(Pack p:packs) if(!p.family().equals(need.planned().key()))
                SupplyCatalog.family(p.family()).ifPresent(f->seen.add(f.name()+": "+f.effect()));
            sb.append(" · differs from ").append(need.planned().name()).append(" (").append(need.planned().effect())
                .append("); ").append(String.join("; ",seen));
        }
        if(status==Status.LOWER_DOSE) sb.append(" · lower-dose potions hold fewer doses per slot");
        if(need.planned().potion() && (status==Status.SUBSTITUTE || status==Status.LOWER_DOSE || status==Status.PARTIAL))
            sb.append(" · choice: most doses per slot first, weighted by effect"
                +(need.role()==Role.ANTIPOISON?" (poison-immunity minutes per dose)":"")+"; planned supply first on ties");
        if(q.kind()==Quantity.Kind.UNKNOWN) sb.append(" · no trip quantity is known: the cell shows your whole observed stack"
            +" and Bank O does not withdraw it");
        if(limited) sb.append(" · inventory full");
        if(!need.alternatives().isEmpty() && (status==Status.ROUTE_ALTERNATIVE || status==Status.OBSERVED || status==Status.MISSING))
            sb.append(" · alternatives: ").append(String.join("; ",need.alternatives()));
        if(!need.note().isEmpty()) sb.append(" · ").append(need.note());
        sb.append(" · ").append(need.provenance().label);
        if(packed>0 && evidence.historical()) sb.append(" · from historical bank memory, not currently withdrawable");
        return sb.toString();
    }

    private static List<String> summary(List<Line> lines) {
        List<String> out=new ArrayList<>();
        for(Role r:List.of(Role.FOOD,Role.PRAYER,Role.ANTIPOISON,Role.BOOST)) {
            int items=0,doses=0,plannedDoses=0,heal=0; boolean fixed=true, any=false;
            for(Line l:lines) if(l.need().role()==r && l.desired()>0) {
                any=true; items+=l.packedUnits(); doses+=l.packedDoses(); plannedDoses+=l.plannedDoses();
                for(Pack p:l.packs()) { if(p.healEach()>0) heal+=p.healEach()*p.quantity(); else if(p.dosesEach()==0) fixed=false; }
            }
            if(!any) continue;
            String s=r.label+": "+items+" item"+(items==1?"":"s");
            String unit=r==Role.FOOD?" brew doses":" doses";
            if(doses>0 || plannedDoses>0) s+=" · "+doses+unit+(plannedDoses>0?" of "+plannedDoses+" planned":"");
            if(r==Role.FOOD && heal>0) s+=" · "+heal+" HP from fixed-heal food"+(fixed?"":" (plus variable-heal items)");
            out.add(s);
        }
        return out;
    }

    private static List<String> warnings(EncounterSupplyProfile profile, Stock stock, List<Line> lines) {
        List<String> out=new ArrayList<>();
        if(stock.evidence().historical())
            out.add("Inventory planned from historical bank memory: open the bank to confirm current stock before leaving");
        if(stock.evidence()==Evidence.LIVE_STALE)
            out.add("Inventory or worn gear changed after the bank closed: reopen the bank to refresh the inventory plan");
        if(stock.evidence()==Evidence.NONE)
            out.add("No bank snapshot: every supply below is unobserved");
        for(Line l:lines) {
            if(l.need().required() && (l.status()==Status.MISSING || l.status()==Status.NO_SPACE || l.status()==Status.PARTIAL))
                out.add(l.need().label()+": "+l.status().label.toLowerCase(Locale.ROOT)
                    +(l.need().quantity().kind()==Quantity.Kind.UNKNOWN?"":" ("+l.packedUnits()+" of "+l.need().quantity().text()+")"));
            // "Required" means it must be addressed: by the item or by one of its listed alternatives.
            if(l.status()==Status.ROUTE_ALTERNATIVE && l.need().required())
                out.add(l.need().label()+" not observed: "+String.join(" or ",l.need().alternatives()));
        }
        if(profile.coverage()!=EncounterSupplyProfile.Coverage.RESEARCHED)
            out.add("Not a researched trip: "+profile.coverage().label+"; no trip length or supply budget is claimed");
        return out;
    }
}
