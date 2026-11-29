package gg.feral.burrow.intelligence;

import gg.feral.burrow.core.MiniJson;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * W02: read-only exact-item-ID gear intelligence catalog.
 * Source snapshots are proposals, not approved gameplay rules. No bank observation,
 * RuneLite client, account data or existing Best in Bank code is accessed.
 */
public final class GearKnowledge {
    private GearKnowledge() {}

    public enum Slot { HEAD, CAPE, NECK, AMMO, WEAPON, BODY, SHIELD, LEGS, HANDS, FEET, RING, NONE, UNKNOWN }
    public enum Hands { ONE, TWO, UNKNOWN, NOT_WEAPON }
    public enum RelationKind { AMMO_COMPATIBLE, AMMO_INCOMPATIBLE, CONTEXTUAL_ALTERNATIVE,
        MECHANIC_DIFFERENCE, COSMETIC_PEER, DIRECTED_UPGRADE }

    /** A URL with revision="UNKNOWN" is never a verified source; require immutable source identity. */
    static boolean immutableSource(IntelligenceCatalog.Source source) {
        return source != null && source.pinned() &&
            (source.revision().matches("oldid=[0-9]+") ||
             source.revision().matches("git:[0-9a-fA-F]{40}"));
    }

    public static final class Item {
	private final int itemId;
	private final String name;
	private final String family;
	private final Slot slot;
	private final Hands hands;
	private final String godAlignment;
	private final Map<String,Integer> minimumSkills;
	private final Set<String> requiredStateFlags;
	private final IntelligenceCatalog.Review review;
	private final IntelligenceCatalog.Source source;
	private final List<String> researchLanes;
	private final List<String> researchUrls;
	private final boolean identityConflict;
	public int itemId() { return itemId; }
	public String name() { return name; }
	public String family() { return family; }
	public Slot slot() { return slot; }
	public Hands hands() { return hands; }
	public String godAlignment() { return godAlignment; }
	public Map<String,Integer> minimumSkills() { return minimumSkills; }
	public Set<String> requiredStateFlags() { return requiredStateFlags; }
	public IntelligenceCatalog.Review review() { return review; }
	public IntelligenceCatalog.Source source() { return source; }
	public List<String> researchLanes() { return researchLanes; }
	public List<String> researchUrls() { return researchUrls; }
	public boolean identityConflict() { return identityConflict; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Item)) return false;
		Item o = (Item) other;
		return itemId == o.itemId && java.util.Objects.equals(name, o.name) && java.util.Objects.equals(family, o.family) && java.util.Objects.equals(slot, o.slot) && java.util.Objects.equals(hands, o.hands) && java.util.Objects.equals(godAlignment, o.godAlignment) && java.util.Objects.equals(minimumSkills, o.minimumSkills) && java.util.Objects.equals(requiredStateFlags, o.requiredStateFlags) && java.util.Objects.equals(review, o.review) && java.util.Objects.equals(source, o.source) && java.util.Objects.equals(researchLanes, o.researchLanes) && java.util.Objects.equals(researchUrls, o.researchUrls) && identityConflict == o.identityConflict;
	}
	@Override public int hashCode() { return java.util.Objects.hash(itemId, name, family, slot, hands, godAlignment, minimumSkills, requiredStateFlags, review, source, researchLanes, researchUrls, identityConflict); }
	@Override public String toString() { return "Item[" + "itemId=" + itemId + ", " + "name=" + name + ", " + "family=" + family + ", " + "slot=" + slot + ", " + "hands=" + hands + ", " + "godAlignment=" + godAlignment + ", " + "minimumSkills=" + minimumSkills + ", " + "requiredStateFlags=" + requiredStateFlags + ", " + "review=" + review + ", " + "source=" + source + ", " + "researchLanes=" + researchLanes + ", " + "researchUrls=" + researchUrls + ", " + "identityConflict=" + identityConflict + "]"; }

        public Item(int itemId, String name, String family, Slot slot, Hands hands, String godAlignment, Map<String,Integer> minimumSkills, Set<String> requiredStateFlags, IntelligenceCatalog.Review review, IntelligenceCatalog.Source source, List<String> researchLanes, List<String> researchUrls, boolean identityConflict) {
            if (itemId <= 0) throw new IllegalArgumentException("Invalid item ID");
            name = notBlank(name, "name");
            family = notBlank(family, "family");
            Objects.requireNonNull(slot);
            Objects.requireNonNull(hands);
            godAlignment = Objects.requireNonNull(godAlignment).toUpperCase(java.util.Locale.ROOT);
            Objects.requireNonNull(review);
            minimumSkills = Map.copyOf(Objects.requireNonNull(minimumSkills));
            for (var row : minimumSkills.entrySet()) {
                if (row.getKey() == null || row.getKey().isBlank() || row.getValue() == null || row.getValue() < 1 || row.getValue() > 99)
                    throw new IllegalArgumentException("Invalid skill requirement for " + itemId);
            }
            requiredStateFlags = Set.copyOf(Objects.requireNonNull(requiredStateFlags));
            researchLanes = List.copyOf(Objects.requireNonNull(researchLanes));
            researchUrls = List.copyOf(Objects.requireNonNull(researchUrls));
            if (review == IntelligenceCatalog.Review.VERIFIED_SOURCE &&
                (source == null || !immutableSource(source)))
                throw new IllegalArgumentException("Verified gear needs pinned evidence: " + itemId);
            if (slot != Slot.WEAPON && hands != Hands.NOT_WEAPON && hands != Hands.UNKNOWN)
                throw new IllegalArgumentException("Non-weapon cannot claim weapon handedness: " + itemId);
		this.itemId = itemId;
		this.name = name;
		this.family = family;
		this.slot = slot;
		this.hands = hands;
		this.godAlignment = godAlignment;
		this.minimumSkills = minimumSkills;
		this.requiredStateFlags = requiredStateFlags;
		this.review = review;
		this.source = source;
		this.researchLanes = researchLanes;
		this.researchUrls = researchUrls;
		this.identityConflict = identityConflict;
	}
        public boolean approved() { return review == IntelligenceCatalog.Review.VERIFIED_SOURCE && source != null && immutableSource(source); }
    }

    /** Relations are DIRECTIONAL. A shared name, stat total or family does not create an edge. */
    public static final class Relation {
	private final String id;
	private final int fromId;
	private final int toId;
	private final RelationKind kind;
	private final String requiredContext;
	private final IntelligenceCatalog.Review review;
	private final IntelligenceCatalog.Source source;
	private final List<String> researchLanes;
	public String id() { return id; }
	public int fromId() { return fromId; }
	public int toId() { return toId; }
	public RelationKind kind() { return kind; }
	public String requiredContext() { return requiredContext; }
	public IntelligenceCatalog.Review review() { return review; }
	public IntelligenceCatalog.Source source() { return source; }
	public List<String> researchLanes() { return researchLanes; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Relation)) return false;
		Relation o = (Relation) other;
		return java.util.Objects.equals(id, o.id) && fromId == o.fromId && toId == o.toId && java.util.Objects.equals(kind, o.kind) && java.util.Objects.equals(requiredContext, o.requiredContext) && java.util.Objects.equals(review, o.review) && java.util.Objects.equals(source, o.source) && java.util.Objects.equals(researchLanes, o.researchLanes);
	}
	@Override public int hashCode() { return java.util.Objects.hash(id, fromId, toId, kind, requiredContext, review, source, researchLanes); }
	@Override public String toString() { return "Relation[" + "id=" + id + ", " + "fromId=" + fromId + ", " + "toId=" + toId + ", " + "kind=" + kind + ", " + "requiredContext=" + requiredContext + ", " + "review=" + review + ", " + "source=" + source + ", " + "researchLanes=" + researchLanes + "]"; }

        public Relation(String id, int fromId, int toId, RelationKind kind, String requiredContext, IntelligenceCatalog.Review review, IntelligenceCatalog.Source source, List<String> researchLanes) {
            id = notBlank(id, "relation ID");
            if (fromId <= 0 || toId <= 0 || fromId == toId) throw new IllegalArgumentException("Bad relation endpoints: " + id);
            Objects.requireNonNull(kind);
            requiredContext = Objects.requireNonNull(requiredContext);
            Objects.requireNonNull(review);
            researchLanes = List.copyOf(Objects.requireNonNull(researchLanes));
            if (review == IntelligenceCatalog.Review.VERIFIED_SOURCE && (source == null || !immutableSource(source)))
                throw new IllegalArgumentException("Verified relation needs pinned evidence: " + id);
		this.id = id;
		this.fromId = fromId;
		this.toId = toId;
		this.kind = kind;
		this.requiredContext = requiredContext;
		this.review = review;
		this.source = source;
		this.researchLanes = researchLanes;
	}
        public boolean approved() { return review == IntelligenceCatalog.Review.VERIFIED_SOURCE && source != null && immutableSource(source); }
    }

    public static final class Pack {
	private final int schemaVersion;
	private final String packId;
	private final List<Item> items;
	private final List<Relation> relations;
	public int schemaVersion() { return schemaVersion; }
	public String packId() { return packId; }
	public List<Item> items() { return items; }
	public List<Relation> relations() { return relations; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Pack)) return false;
		Pack o = (Pack) other;
		return schemaVersion == o.schemaVersion && java.util.Objects.equals(packId, o.packId) && java.util.Objects.equals(items, o.items) && java.util.Objects.equals(relations, o.relations);
	}
	@Override public int hashCode() { return java.util.Objects.hash(schemaVersion, packId, items, relations); }
	@Override public String toString() { return "Pack[" + "schemaVersion=" + schemaVersion + ", " + "packId=" + packId + ", " + "items=" + items + ", " + "relations=" + relations + "]"; }

        public Pack(int schemaVersion, String packId, List<Item> items, List<Relation> relations) {
            if (schemaVersion != 2) throw new IllegalArgumentException("Expected Wave 2 schema version 2");
            packId = notBlank(packId, "pack ID");
            items = List.copyOf(Objects.requireNonNull(items));
            relations = List.copyOf(Objects.requireNonNull(relations));
            Set<Integer> ids = new HashSet<>();
            for (Item item : items)
                if (!ids.add(item.itemId())) throw new IllegalArgumentException("Duplicate exact item ID " + item.itemId());
            Set<String> edgeIds = new HashSet<>();
            for (Relation relation : relations) {
                if (!edgeIds.add(relation.id())) throw new IllegalArgumentException("Duplicate relation " + relation.id());
                if (!ids.contains(relation.fromId()) || !ids.contains(relation.toId()))
                    throw new IllegalArgumentException("Unknown relation endpoint: " + relation.id());
            }
		this.schemaVersion = schemaVersion;
		this.packId = packId;
		this.items = items;
		this.relations = relations;
	}
        public Item find(int itemId) {
            for (Item item: items) if (item.itemId() == itemId) return item;
            return null;
        }
        public Relation relation(int fromId, int toId, RelationKind kind) {
            for (Relation rel: relations)
                if (rel.fromId()==fromId && rel.toId()==toId && rel.kind()==kind) return rel;
            return null;
        }
        public long approvedItemCount() { return items.stream().filter(Item::approved).count(); }
        public long approvedRelationCount() { return relations.stream().filter(Relation::approved).count(); }
    }

    public static Pack bundled() throws IOException {
        String path = "/gg/feral/burrow/intelligence/gear-w02-research.json";
        try (InputStream stream = GearKnowledge.class.getResourceAsStream(path)) {
            if (stream == null) throw new IOException("Missing gear evidence: " + path);
            return parse(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    @SuppressWarnings("unchecked")
    public static Pack parse(String json) {
        Object parsed = MiniJson.parse(Objects.requireNonNull(json));
        if (!(parsed instanceof Map<?,?>)) throw new IllegalArgumentException("Gear pack must be object");
        Map<?,?> m = (Map<?,?>) parsed;
        if (!(m.get("schema_version") instanceof Number) || ((Number) m.get("schema_version")).intValue()!=2)
            throw new IllegalArgumentException("Expected schema_version 2");
        String id = string(m,"pack_id");
        List<Item> items = new ArrayList<>();
        for (Object v : array(m,"items")) {
            Map<?,?> item = object(v,"item");
            Map<String,Integer> skills=new HashMap<>();
            for (var e: object(item.get("minimum_skills"),"minimum_skills").entrySet()) {
                if (!(e.getKey() instanceof String) || !(e.getValue() instanceof Number)
                    || ((Number) e.getValue()).doubleValue()!=((Number) e.getValue()).intValue())
                    throw new IllegalArgumentException("Malformed skill gate");
                skills.put((String) e.getKey(),((Number) e.getValue()).intValue());
            }
            items.add(new Item(integer(item,"item_id"),string(item,"name"),string(item,"family"),
                enumValue(Slot.class,string(item,"slot")), enumValue(Hands.class,string(item,"hands")),
                string(item,"god_alignment"),skills,new HashSet<>(stringList(item,"required_state_flags")),
                enumValue(IntelligenceCatalog.Review.class,string(item,"review")),source(item.get("source")),
                stringList(item,"research_lanes"),stringList(item,"research_urls"),bool(item,"identity_conflict")));
        }
        List<Relation> relations=new ArrayList<>();
        for (Object v: array(m,"relations")) {
            Map<?,?> r=object(v,"relation");
            relations.add(new Relation(string(r,"id"),integer(r,"from_id"),integer(r,"to_id"),
                enumValue(RelationKind.class,string(r,"kind")),string(r,"required_context"),
                enumValue(IntelligenceCatalog.Review.class,string(r,"review")),
                source(r.get("source")),stringList(r,"research_lanes")));
        }
        return new Pack(2,id,items,relations);
    }
    private static IntelligenceCatalog.Source source(Object o) {
        if (o == null) return null;
        Map<?,?> m=object(o,"source");
        return new IntelligenceCatalog.Source(string(m,"url"),string(m,"revision"),
            string(m,"retrieved_utc"),string(m,"evidence_pointer"));
    }
    private static <T extends Enum<T>> T enumValue(Class<T> clazz, String name) {
        try {return Enum.valueOf(clazz,name);} catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid "+clazz.getSimpleName()+" value "+name,e);
        }
    }
    private static List<?> array(Map<?,?> m,String k) {
        if (!(m.get(k) instanceof List<?>)) throw new IllegalArgumentException("Expected array "+k);
        List<?> l = (List<?>) m.get(k);
        return l;
    }
    private static Map<?,?> object(Object o,String k) {
        if (!(o instanceof Map<?,?>)) throw new IllegalArgumentException("Expected object "+k);
        Map<?,?> m = (Map<?,?>) o;
        return m;
    }
    private static int integer(Map<?,?> m,String k) {
        if (!(m.get(k) instanceof Number) || ((Number) m.get(k)).doubleValue()!=((Number) m.get(k)).intValue()) throw new IllegalArgumentException("Expected integer "+k);
        return ((Number) m.get(k)).intValue();
    }
    private static String string(Map<?,?> m,String k) {
        if (!(m.get(k) instanceof String)) throw new IllegalArgumentException("Expected string "+k);
        String s = (String) m.get(k);
        return s;
    }
    private static boolean bool(Map<?,?> m,String k) {
        if (!(m.get(k) instanceof Boolean)) throw new IllegalArgumentException("Expected boolean "+k);
        Boolean b = (Boolean) m.get(k);
        return b;
    }
    private static List<String> stringList(Map<?,?> m,String k) {
        List<String> out=new ArrayList<>();
        for (Object o:array(m,k)) {
            if (!(o instanceof String)) throw new IllegalArgumentException("Non-string in "+k);
            String s = (String) o;
            out.add(s);
        }
        return Collections.unmodifiableList(out);
    }
    private static String notBlank(String s,String label) {
        if (s == null || s.isBlank()) throw new IllegalArgumentException("Blank "+label);
        return s;
    }
}
