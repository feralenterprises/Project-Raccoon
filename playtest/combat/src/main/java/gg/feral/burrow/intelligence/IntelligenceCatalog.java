package gg.feral.burrow.intelligence;

import gg.feral.burrow.core.MiniJson;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * W01: read-only, versioned activity intelligence. This is intentionally not wired to the
 * live Best in Bank planner or bank observer. A reviewed fact is NOT a claim of ownership.
 * No account data is serialized here. No network calls are made.
 */
public final class IntelligenceCatalog {
    private IntelligenceCatalog() {}

    public enum Review { STAGING, CHECK, VERIFIED_SOURCE, REJECTED }
    public enum Role { REQUIRED, RECOMMENDED, OPTIONAL_UPGRADE }
    public enum Domain { GEAR, BOSS, CLUE, FARMING, SKILLING, TRANSPORT, COMBAT_ACHIEVEMENT }

    /** Source provenance is an audit assertion, NOT independent proof of Wiki accuracy. */
    public static final class Source {
	private final String url;
	private final String revision;
	private final String retrievedUtc;
	private final String evidencePointer;
	public String url() { return url; }
	public String revision() { return revision; }
	public String retrievedUtc() { return retrievedUtc; }
	public String evidencePointer() { return evidencePointer; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Source)) return false;
		Source o = (Source) other;
		return java.util.Objects.equals(url, o.url) && java.util.Objects.equals(revision, o.revision) && java.util.Objects.equals(retrievedUtc, o.retrievedUtc) && java.util.Objects.equals(evidencePointer, o.evidencePointer);
	}
	@Override public int hashCode() { return java.util.Objects.hash(url, revision, retrievedUtc, evidencePointer); }
	@Override public String toString() { return "Source[" + "url=" + url + ", " + "revision=" + revision + ", " + "retrievedUtc=" + retrievedUtc + ", " + "evidencePointer=" + evidencePointer + "]"; }

        public Source(String url, String revision, String retrievedUtc, String evidencePointer) {
            url = Objects.requireNonNull(url);
            revision = Objects.requireNonNull(revision);
            retrievedUtc = Objects.requireNonNull(retrievedUtc);
            evidencePointer = Objects.requireNonNull(evidencePointer);
		this.url = url;
		this.revision = revision;
		this.retrievedUtc = retrievedUtc;
		this.evidencePointer = evidencePointer;
	}
        public boolean pinned() {
            if (!url.startsWith("https://") || revision.isBlank() || evidencePointer.isBlank()) return false;
            try { Instant.parse(retrievedUtc); return true; }
            catch (RuntimeException e) { return false; }
        }
    }

    public static final class Fact {
	private final String id;
	private final Domain domain;
	private final String activity;
	private final String subject;
	private final String context;
	private final Role role;
	private final Review review;
	private final Source source;
	public String id() { return id; }
	public Domain domain() { return domain; }
	public String activity() { return activity; }
	public String subject() { return subject; }
	public String context() { return context; }
	public Role role() { return role; }
	public Review review() { return review; }
	public Source source() { return source; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Fact)) return false;
		Fact o = (Fact) other;
		return java.util.Objects.equals(id, o.id) && java.util.Objects.equals(domain, o.domain) && java.util.Objects.equals(activity, o.activity) && java.util.Objects.equals(subject, o.subject) && java.util.Objects.equals(context, o.context) && java.util.Objects.equals(role, o.role) && java.util.Objects.equals(review, o.review) && java.util.Objects.equals(source, o.source);
	}
	@Override public int hashCode() { return java.util.Objects.hash(id, domain, activity, subject, context, role, review, source); }
	@Override public String toString() { return "Fact[" + "id=" + id + ", " + "domain=" + domain + ", " + "activity=" + activity + ", " + "subject=" + subject + ", " + "context=" + context + ", " + "role=" + role + ", " + "review=" + review + ", " + "source=" + source + "]"; }

        public Fact(String id, Domain domain, String activity, String subject, String context, Role role, Review review, Source source) {
            if (id == null || !id.matches("[A-Za-z0-9][A-Za-z0-9._:-]{2,95}"))
                throw new IllegalArgumentException("Invalid fact ID");
            Objects.requireNonNull(domain);
            activity = requireText(activity, "activity");
            subject = requireText(subject, "subject");
            context = requireText(context, "context");
            Objects.requireNonNull(role);
            Objects.requireNonNull(review);
            if (review == Review.VERIFIED_SOURCE && (source == null || !source.pinned()))
                throw new IllegalArgumentException("VERIFIED_SOURCE requires pinned provenance: " + id);
		this.id = id;
		this.domain = domain;
		this.activity = activity;
		this.subject = subject;
		this.context = context;
		this.role = role;
		this.review = review;
		this.source = source;
	}
        /** Even verified reference data does not imply an item is owned, equipped or usable. */
        public boolean eligibleForEvaluation() { return review == Review.VERIFIED_SOURCE; }
    }

    public static final class Snapshot {
	private final int schemaVersion;
	private final String packId;
	private final List<Fact> facts;
	public int schemaVersion() { return schemaVersion; }
	public String packId() { return packId; }
	public List<Fact> facts() { return facts; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Snapshot)) return false;
		Snapshot o = (Snapshot) other;
		return schemaVersion == o.schemaVersion && java.util.Objects.equals(packId, o.packId) && java.util.Objects.equals(facts, o.facts);
	}
	@Override public int hashCode() { return java.util.Objects.hash(schemaVersion, packId, facts); }
	@Override public String toString() { return "Snapshot[" + "schemaVersion=" + schemaVersion + ", " + "packId=" + packId + ", " + "facts=" + facts + "]"; }

        public Snapshot(int schemaVersion, String packId, List<Fact> facts) {
            if (schemaVersion != 1) throw new IllegalArgumentException("Unsupported intelligence schema");
            packId = requireText(packId, "pack ID");
            facts = Collections.unmodifiableList(new ArrayList<>(Objects.requireNonNull(facts)));
            Set<String> ids = new HashSet<>();
            for (Fact fact : facts) {
                if (!ids.add(fact.id())) throw new IllegalArgumentException("Duplicate intelligence ID: " + fact.id());
            }
		this.schemaVersion = schemaVersion;
		this.packId = packId;
		this.facts = facts;
	}
    }

    public static Snapshot bundled() throws IOException {
        String path = "/gg/feral/burrow/intelligence/wave1-catalog.json";
        try (InputStream stream = IntelligenceCatalog.class.getResourceAsStream(path)) {
            if (stream == null) throw new IOException("Missing bundled intelligence catalog: " + path);
            return parse(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    @SuppressWarnings("unchecked")
    public static Snapshot parse(String json) {
        Object root = MiniJson.parse(Objects.requireNonNull(json));
        if (!(root instanceof Map<?,?>)) throw new IllegalArgumentException("Catalog root must be object");
        Map<?,?> raw = (Map<?,?>) root;
        Map<String,Object> m = (Map<String,Object>)raw;
        if (!(m.get("schema_version") instanceof Number) || ((Number) m.get("schema_version")).intValue()!=1)
            throw new IllegalArgumentException("schema_version must be 1");
        String packId = value(m,"pack_id");
        if (!(m.get("facts") instanceof List<?>)) throw new IllegalArgumentException("facts must be array");
        List<?> facts = (List<?>) m.get("facts");
        List<Fact> out = new ArrayList<>();
        for (Object candidate : facts) {
            if (!(candidate instanceof Map<?,?>)) throw new IllegalArgumentException("fact must be object");
            Map<?,?> item = (Map<?,?>) candidate;
            Map<String,Object> row = (Map<String,Object>)item;
            Source source = null;
            Object provenance = row.get("source");
            if (provenance != null) {
                if (!(provenance instanceof Map<?,?>)) throw new IllegalArgumentException("source must be object");
                Map<?,?> sourceMap = (Map<?,?>) provenance;
                Map<String,Object> s = (Map<String,Object>)sourceMap;
                source = new Source(value(s,"url"),value(s,"revision"),value(s,"retrieved_utc"),value(s,"evidence_pointer"));
            }
            out.add(new Fact(value(row,"id"),enumValue(Domain.class,value(row,"domain")),
                value(row,"activity"),value(row,"subject"),value(row,"context"),
                enumValue(Role.class,value(row,"role")),
                enumValue(Review.class,value(row,"review")),source));
        }
        return new Snapshot(1,packId,out);
    }
    private static <E extends Enum<E>> E enumValue(Class<E> type, String raw) {
        try { return Enum.valueOf(type,raw); }
        catch (IllegalArgumentException e) { throw new IllegalArgumentException("Invalid " + type.getSimpleName() + ": " + raw,e); }
    }
    private static String value(Map<String,Object> map,String key) {
        if (!(map.get(key) instanceof String)) throw new IllegalArgumentException("Expected string " + key);
        String s = (String) map.get(key);
        return s;
    }
    private static String requireText(String s,String label) {
        if (s==null || s.isBlank()) throw new IllegalArgumentException("Blank " + label);
        return s;
    }
}
