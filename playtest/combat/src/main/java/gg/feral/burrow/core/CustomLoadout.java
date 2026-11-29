package gg.feral.burrow.core;

import java.util.*;

/**
 * TPT-CUSTOM-LOADOUT-R01: one player-captured gear + inventory setup. Pure data; no RuneLite types.
 *
 * <p>This is NOT a recommendation. It preserves exactly what the player wore and carried when they captured it:
 * exact item IDs, quantities, equipment slots and empty inventory positions. A {@code null} entry is an empty slot.
 *
 * <p>Equipment uses the Outfitter's 11-slot order (the same order the sidebar paints and that
 * {@link Outfitter#GEAR_POSITIONS} maps into the 8x7 Bank O grid): HEAD, CAPE, NECK, AMMO, WEAPON, BODY, SHIELD,
 * LEGS, GLOVES, BOOTS, RING. {@link #RUNELITE_EQUIPMENT_INDEX} maps each to RuneLite's equipment container index.
 *
 * <p>{@code bankItemId} is the ID the bank stores for this item. It differs from {@code itemId} only for a noted
 * inventory item (the bank holds the unnoted item; the player withdraws it as a note). It is captured from the
 * client's own item definition, never guessed.
 */
public final class CustomLoadout {
	private final String id;
	private final String name;
	private final String boss;
	private final String method;
	private final long createdAtMillis;
	private final List<Slot> equipment;
	private final List<Slot> inventory;
	private final RunePouchEvidence runePouch;
	public String id() { return id; }
	public String name() { return name; }
	public String boss() { return boss; }
	public String method() { return method; }
	public long createdAtMillis() { return createdAtMillis; }
	public List<Slot> equipment() { return equipment; }
	public List<Slot> inventory() { return inventory; }
	public RunePouchEvidence runePouch() { return runePouch; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof CustomLoadout)) return false;
		CustomLoadout o = (CustomLoadout) other;
		return java.util.Objects.equals(id, o.id) && java.util.Objects.equals(name, o.name) && java.util.Objects.equals(boss, o.boss) && java.util.Objects.equals(method, o.method) && createdAtMillis == o.createdAtMillis && java.util.Objects.equals(equipment, o.equipment) && java.util.Objects.equals(inventory, o.inventory) && java.util.Objects.equals(runePouch, o.runePouch);
	}
	@Override public int hashCode() { return java.util.Objects.hash(id, name, boss, method, createdAtMillis, equipment, inventory, runePouch); }
	@Override public String toString() { return "CustomLoadout[" + "id=" + id + ", " + "name=" + name + ", " + "boss=" + boss + ", " + "method=" + method + ", " + "createdAtMillis=" + createdAtMillis + ", " + "equipment=" + equipment + ", " + "inventory=" + inventory + ", " + "runePouch=" + runePouch + "]"; }

    private static final String ACTIVITY_PREFIX = "activity:";

    public CustomLoadout(String id, String name, String boss, String method, long createdAtMillis,
                         List<Slot> equipment, List<Slot> inventory) {
        this(id, name, boss, method, createdAtMillis, equipment, inventory, RunePouchEvidence.UNKNOWN);
    }

    public static String activityAssociation(String activityId) {
        return ACTIVITY_PREFIX + activityId;
    }

    public static boolean isActivityAssociation(String association) {
        return association != null && association.startsWith(ACTIVITY_PREFIX);
    }

    public boolean activityPreset() { return isActivityAssociation(boss); }

    public static final int EQUIPMENT_SLOTS = 11;
    public static final int INVENTORY_SLOTS = 28;
    public static final int MAX_NAME_LENGTH = 32;
    public static final List<String> SLOT_NAMES =
        List.of("HEAD","CAPE","NECK","AMMO","WEAPON","BODY","SHIELD","LEGS","GLOVES","BOOTS","RING");
    /** Outfitter order -> RuneLite {@code EquipmentInventorySlot} index (HEAD 0, CAPE 1, AMULET 2, AMMO 13, ...). */
    public static final List<Integer> RUNELITE_EQUIPMENT_INDEX = List.of(0,1,2,13,3,4,5,7,9,10,12);

    public static final class Slot {
	private final int itemId;
	private final int quantity;
	private final int bankItemId;
	private final String name;
	public int itemId() { return itemId; }
	public int quantity() { return quantity; }
	public int bankItemId() { return bankItemId; }
	public String name() { return name; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Slot)) return false;
		Slot o = (Slot) other;
		return itemId == o.itemId && quantity == o.quantity && bankItemId == o.bankItemId && java.util.Objects.equals(name, o.name);
	}
	@Override public int hashCode() { return java.util.Objects.hash(itemId, quantity, bankItemId, name); }
	@Override public String toString() { return "Slot[" + "itemId=" + itemId + ", " + "quantity=" + quantity + ", " + "bankItemId=" + bankItemId + ", " + "name=" + name + "]"; }

        public Slot(int itemId, int quantity, int bankItemId, String name) {
            if(itemId<=0 || quantity<=0 || bankItemId<=0)throw new IllegalArgumentException("positive item slot required");
            name=name==null || name.isBlank()?"Item "+itemId:name.strip();
		this.itemId = itemId;
		this.quantity = quantity;
		this.bankItemId = bankItemId;
		this.name = name;
	}
        public Slot(int itemId,int quantity,String name){this(itemId,quantity,itemId,name);}
        public boolean noted(){return bankItemId!=itemId;}
    }

    public CustomLoadout(String id, String name, String boss, String method, long createdAtMillis, List<Slot> equipment, List<Slot> inventory, RunePouchEvidence runePouch) {
        if(id==null || !id.matches("[a-z0-9]{1,24}"))throw new IllegalArgumentException("loadout id");
        name=cleanName(name).orElseThrow(()->new IllegalArgumentException("loadout name"));
        boss=boss==null || boss.isBlank()?null:boss.strip();
        method=method==null || method.isBlank()?null:method.strip();
        if(createdAtMillis<0)throw new IllegalArgumentException("created");
        if(equipment==null || equipment.size()!=EQUIPMENT_SLOTS || inventory==null || inventory.size()!=INVENTORY_SLOTS)
            throw new IllegalArgumentException("custom loadout needs 11 equipment and 28 inventory positions");
        equipment=Collections.unmodifiableList(new ArrayList<>(equipment));
        inventory=Collections.unmodifiableList(new ArrayList<>(inventory));
        Objects.requireNonNull(runePouch);
        if (runePouch.itemId() > 0 && inventory.stream().noneMatch(s -> s != null && s.itemId() == runePouch.itemId()))
            throw new IllegalArgumentException("Rune pouch must be in the captured inventory");
		this.id = id;
		this.name = name;
		this.boss = boss;
		this.method = method;
		this.createdAtMillis = createdAtMillis;
		this.equipment = equipment;
		this.inventory = inventory;
		this.runePouch = runePouch;
	}

    /** Trimmed, single-line, at most {@value #MAX_NAME_LENGTH} characters; empty means invalid. */
    public static Optional<String> cleanName(String raw) {
        if(raw==null)return Optional.empty();
        String cleaned=raw.replaceAll("[\\p{Cntrl}]"," ").replaceAll("\\s+"," ").strip();
        if(cleaned.isEmpty())return Optional.empty();
        if(cleaned.length()>MAX_NAME_LENGTH)cleaned=cleaned.substring(0,MAX_NAME_LENGTH).strip();
        return Optional.of(cleaned);
    }

    public CustomLoadout renamed(String next) {
        return new CustomLoadout(id,next,boss,method,createdAtMillis,equipment,inventory,runePouch);
    }
    public boolean isEmpty() {
        return equipment.stream().allMatch(Objects::isNull) && inventory.stream().allMatch(Objects::isNull);
    }
    public int itemCount() {
        return (int)(equipment.stream().filter(Objects::nonNull).count()+inventory.stream().filter(Objects::nonNull).count());
    }
    /**
     * Stable Outfitter destination, never a loadout name or a displayed heading.
     * Existing v1 saves wrote the boss name into this field. Only a registry-confirmed
     * boss id / unique registry alias may be promoted in memory. Missing, unknown or
     * ambiguous legacy ownership stays unassigned until the player explicitly assigns it.
     * No stored bytes are changed on read.
     */
    public String destinationId() {
        if(boss==null)return null;
        if(boss.startsWith("activity:")) {
            String id=boss.substring("activity:".length());
            return id.matches("[a-z0-9]+(?:-[a-z0-9]+)*")?boss:null;
        }
        String candidate=boss.startsWith("boss:")?boss.substring("boss:".length()):boss;
        return BossRegistry.find(candidate).map(e->"boss:"+e.id()).orElse(null);
    }
    public boolean matchesDestination(String stableDestinationId) {
        String owned=destinationId();
        return owned!=null && owned.equals(stableDestinationId);
    }
    public boolean unassigned() { return destinationId()==null; }
    /** Explicit owner assignment of an unclaimed legacy setup; gear and id are unchanged. */
    public CustomLoadout assignedTo(String stableDestinationId) {
        if(stableDestinationId==null || !(stableDestinationId.startsWith("boss:") ||
            stableDestinationId.startsWith("activity:")))
            throw new IllegalArgumentException("stable destination required");
        CustomLoadout updated=new CustomLoadout(id,name,stableDestinationId,method,
            createdAtMillis,equipment,inventory,runePouch);
        if(!stableDestinationId.equals(updated.destinationId()))
            throw new IllegalArgumentException("unknown destination");
        return updated;
    }
    /** Human-readable label, never used for destination matching. */
    public String association() {
        String id=destinationId();
        String label=id==null?"Unassigned legacy setup":id.startsWith("boss:")
            ?id.substring(5):id.substring("activity:".length());
        return method==null?label:label+" · "+method;
    }
    /** Compatibility for legacy callers; resolve through the stable boss registry id. */
    public boolean associatedWith(String selectedBoss) {
        if (isActivityAssociation(selectedBoss)) return matchesDestination(selectedBoss);
        return BossRegistry.find(selectedBoss).map(e->matchesDestination("boss:"+e.id())).orElse(false);
    }
}
