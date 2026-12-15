package gg.feral.burrow.core;

import gg.feral.burrow.core.activity.CurrentActivitySnapshot;
import gg.feral.burrow.core.activity.Evidence;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/**
 * Current Activity: saved per-account totals for each activity, all time and per day (last 14 days kept).
 *
 * <p>Same storage rules as {@link CompletedSessionHistory}: one file per account under the history directory, named
 * by a salted pseudonym (the account key is never written), written atomically. Only finished sessions are saved,
 * each at most once (by session id). Only OBSERVED and PARTIAL values are summed; estimates (rates, GP) are never
 * stored. A total that includes a partial value is itself a lower bound and is shown that way.
 *
 * <p>File format, one line each: {@code day<TAB>activity<TAB>key<TAB>value}, day "all" for all time; plus
 * {@code partial<TAB>day<TAB>activity<TAB>key} for lower bounds and {@code seen<TAB>sessionId}.
 */
public final class ActivityTotals {
    private static final int KEEP_DAYS = 14, KEEP_SEEN = 500;
    public static final String ALL = "all";

    /** Totals for one activity: key to value, plus which keys are lower bounds. */
    public static final class Totals {
	private final Map<String, Long> values;
	private final Set<String> partial;
	public Map<String, Long> values() { return values; }
	public Set<String> partial() { return partial; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Totals)) return false;
		Totals o = (Totals) other;
		return java.util.Objects.equals(values, o.values) && java.util.Objects.equals(partial, o.partial);
	}
	@Override public int hashCode() { return java.util.Objects.hash(values, partial); }
	@Override public String toString() { return "Totals[" + "values=" + values + ", " + "partial=" + partial + "]"; }

        public Totals(Map<String, Long> values, Set<String> partial) { values = Map.copyOf(values); partial = Set.copyOf(partial);
		this.values = values;
		this.partial = partial;
	}
        public static final Totals EMPTY = new Totals(Map.of(), Set.of());
        public long get(String key) { return values.getOrDefault(key, 0L); }
        public boolean isPartial(String key) { return partial.contains(key); }
        public Totals plus(Totals other) {
            Map<String, Long> v = new LinkedHashMap<>(values);
            other.values.forEach((k, x) -> v.merge(k, x, Long::sum));
            Set<String> p = new HashSet<>(partial);
            p.addAll(other.partial);
            return new Totals(v, p);
        }
    }

    private final Path file;
    /** day -> activity -> totals */
    private final Map<String, Map<String, Totals>> days = new TreeMap<>();
    private final List<String> seen = new ArrayList<>();
    private String note = "";

    private ActivityTotals(Path file) { this.file = file; }

    /** Opens (and loads) one account's totals. A damaged file is set aside and totals start fresh. */
    public static ActivityTotals open(Path dir, String accountKey) throws IOException {
        Objects.requireNonNull(dir);
        if (accountKey == null || accountKey.isBlank()) throw new IllegalArgumentException("account");
        Files.createDirectories(dir);
        String name = pseudonym(installSalt(dir), accountKey);
        ActivityTotals totals = new ActivityTotals(dir.resolve(name + ".activity-totals.tsv"));
        totals.load();
        return totals;
    }

    public String note() { return note; }

    /** What one session contributes: counts, rares, XP and working seconds, never estimates. */
    public static Totals of(CurrentActivitySnapshot s) {
        Map<String, Long> v = new LinkedHashMap<>();
        Set<String> partial = new HashSet<>();
        v.put("sessions", 1L);
        v.put("seconds", s.activeSeconds());
        for (CurrentActivitySnapshot.Metric m : s.details()) {
            if (!(m.key().equals("gathered") || m.key().startsWith("gathered:") || m.key().startsWith("count:"))) continue;
            if (!m.value().present()) continue;
            // Counter keys are adapter-local numbers; the label is stable across logins.
            String key = m.key().startsWith("count:") ? "count:" + m.label() : m.key();
            v.merge(key, m.value().value(), Long::sum);
            if (m.value().evidence() == Evidence.PARTIAL) partial.add(key);
        }
        for (CurrentActivitySnapshot.Rare r : s.rares()) if (r.count() > 0) v.merge("rare:" + r.itemId(), r.count(), Long::sum);
        for (CurrentActivitySnapshot.SkillXp xp : s.xp().skills()) {
            if (!xp.activityXp().present()) continue;
            v.merge("xp:" + xp.skill(), xp.activityXp().value(), Long::sum);
            if (xp.activityXp().evidence() == Evidence.PARTIAL) partial.add("xp:" + xp.skill());
        }
        return new Totals(v, partial);
    }

    /** Saves a finished session once. Returns false if it was already saved or is not finished. */
    public synchronized boolean record(CurrentActivitySnapshot s, LocalDate day) throws IOException {
        if (s == null || s.sessionId().isEmpty() || s.state() != gg.feral.burrow.core.activity.ActivitySession.State.ENDED
                || seen.contains(s.sessionId())) return false;
        Totals add = of(s);
        for (String d : List.of(ALL, day.toString()))
            days.computeIfAbsent(d, k -> new LinkedHashMap<>()).merge(s.activityId(), add, Totals::plus);
        seen.add(s.sessionId());
        while (seen.size() > KEEP_SEEN) seen.remove(0);
        String oldest = day.minusDays(KEEP_DAYS - 1L).toString();
        days.keySet().removeIf(d -> !d.equals(ALL) && d.compareTo(oldest) < 0);
        if (file != null) save();
        return true;
    }

    public synchronized boolean recorded(String sessionId) { return seen.contains(sessionId); }
    public synchronized Totals day(String activityId, LocalDate day) { return get(day.toString(), activityId); }
    public synchronized Totals allTime(String activityId) { return get(ALL, activityId); }

    private Totals get(String day, String activityId) {
        Map<String, Totals> d = days.get(day);
        return d == null ? Totals.EMPTY : d.getOrDefault(activityId, Totals.EMPTY);
    }

    private void load() throws IOException {
        if (!Files.exists(file)) { note = "New"; return; }
        try {
            parse(Files.readAllLines(file, StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException damaged) {
            days.clear(); seen.clear();
            Path aside = file.resolveSibling(file.getFileName() + ".damaged");
            try { Files.move(file, aside, StandardCopyOption.REPLACE_EXISTING); } catch (IOException ignored) { }
            note = "Totals file was damaged and set aside; new totals started";
            return;
        }
    }

    /** Managed account files own locking and atomic replacement. A bad prior record vetoes the transaction. */
    public static ActivityTotals decode(byte[] bytes) {
        ActivityTotals result = new ActivityTotals(null);
        if (bytes != null) {
            try {
                String text = StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString();
                result.parse(java.util.Arrays.asList(text.split("\n", -1)));
            } catch (IOException | RuntimeException malformed) {
                throw new IllegalArgumentException("Unreadable activity history", malformed);
            }
        }
        return result;
    }

    private void parse(List<String> lines) throws IOException {
        Map<String, Map<String, Map<String, Long>>> v = new TreeMap<>();
        Map<String, Map<String, Set<String>>> p = new TreeMap<>();
        for (String line : lines) {
                if (line.isBlank()) continue;
                String[] f = line.split("\t", -1);
                if (f[0].equals("seen") && f.length == 2) seen.add(f[1]);
                else if (f[0].equals("partial") && f.length == 4)
                    p.computeIfAbsent(f[1], k -> new TreeMap<>()).computeIfAbsent(f[2], k -> new HashSet<>()).add(f[3]);
                else if (f.length == 4 && (f[0].equals(ALL) || LocalDate.parse(f[0]) != null) && Long.parseLong(f[3]) >= 0)
                    v.computeIfAbsent(f[0], k -> new TreeMap<>()).computeIfAbsent(f[1], k -> new LinkedHashMap<>())
                        .put(f[2], Long.parseLong(f[3]));
                else throw new IOException("bad line");
            }
        v.forEach((day, acts) -> acts.forEach((act, vals) -> days.computeIfAbsent(day, k -> new LinkedHashMap<>())
            .put(act, new Totals(vals, p.getOrDefault(day, Map.of()).getOrDefault(act, Set.of())))));
        note = "Loaded";
    }

    public byte[] encode() {
        StringBuilder b = new StringBuilder();
        days.forEach((day, acts) -> acts.forEach((act, t) -> {
            t.values().forEach((k, x) -> b.append(day).append('\t').append(clean(act)).append('\t').append(clean(k)).append('\t').append(x).append('\n'));
            t.partial().forEach(k -> b.append("partial\t").append(day).append('\t').append(clean(act)).append('\t').append(clean(k)).append('\n'));
        }));
        for (String id : seen) b.append("seen\t").append(clean(id)).append('\n');
        return b.toString().getBytes(StandardCharsets.UTF_8);
    }

    private void save() throws IOException {
        Path tmp = Files.createTempFile(file.getParent(), file.getFileName().toString(), ".tmp");
        try {
            Files.write(tmp, encode());
            try { Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
            catch (AtomicMoveNotSupportedException e) { Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(tmp); }
    }

    // Same install salt file and pseudonym scheme as CompletedSessionHistory, kept here so this class (and the
    // Current Activity text that uses it) has no dependency on the rest of the history code.
    private static String installSalt(Path dir) throws IOException {
        Path p = dir.resolve("install-salt.txt");
        if (Files.exists(p)) {
            String s = Files.readString(p, StandardCharsets.UTF_8).trim();
            if (s.matches("[0-9a-f]{32}")) return s;
        }
        String s = java.util.UUID.randomUUID().toString().replace("-", "");
        Files.writeString(p, s, StandardCharsets.UTF_8);
        return s;
    }

    private static String pseudonym(String salt, String accountKey) {
        try {
            byte[] d = java.security.MessageDigest.getInstance("SHA-256").digest((salt + ":" + accountKey).getBytes(StandardCharsets.UTF_8));
            StringBuilder b = new StringBuilder("acct-");
            for (int i = 0; i < 16; i++) b.append(String.format("%02x", d[i]));
            return b.toString();
        } catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    private static String clean(String s) { return s.replace('\t', ' ').replace('\n', ' '); }
}
