package com.feralenterprises.raccoon.playtest.r02.host;

import com.feralenterprises.raccoon.playtest.r02.fixture.ImportedLoot;
import com.feralenterprises.raccoon.playtest.r02.panel.home.MiniJson;
import java.io.IOException;
import java.io.Reader;
import java.util.function.BooleanSupplier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;

/** Java 11 adaptation of Burrow's RuneLiteLootHistory and RuneLiteLootImportStore. Account worker only. */
public final class RuneLiteLootArchive {
    public static final int MAX_SOURCES = 1024;
    public static final int MAX_ROW_CHARS = 65_536;
    public static final int MAX_TOTAL_CHARS = 1_000_000;
    private static final String UPDATED = "archive.updated-at";
    private static final long MAX_FILE_BYTES = 8_000_000L;

    private RuneLiteLootArchive() { }

    public static final class Preview {
        private final Map<String, String> supported;
        private final List<ImportedLoot> rows;
        private final int skipped;
        private final String account;
        private final BooleanSupplier current;

        private Preview(Map<String, String> supported, List<ImportedLoot> rows, int skipped) {
            this(supported, rows, skipped, null, () -> true);
        }

        private Preview(Map<String, String> supported, List<ImportedLoot> rows, int skipped,
                        String account, BooleanSupplier current) {
            this.account = account;
            this.current = current;
            this.supported = Map.copyOf(supported);
            this.rows = List.copyOf(rows);
            this.skipped = skipped;
        }

        /** Only bind after the second client-thread read agrees with the confirmed preview. */
        public Preview confirmed(String key, BooleanSupplier valid) {
            storageName(key);
            if (account != null) throw new IllegalStateException("already confirmed");
            return new Preview(supported, rows, skipped, key, valid);
        }

        public List<ImportedLoot> rows() { return rows; }

        public String results(List<ImportedLoot> prior, boolean saved) {
            Map<String, ImportedLoot> old = new LinkedHashMap<>();
            for (ImportedLoot row : prior) old.put(row.key(), row);
            int imported = 0, updated = 0, duplicates = 0, conflicts = 0;
            for (ImportedLoot next : rows) {
                ImportedLoot before = old.remove(next.key());
                if (before == null) imported++;
                else if (sameTotals(before, next)) duplicates++;
                else if (regresses(before, next)) conflicts++;
                else updated++;
            }
            conflicts += old.size();
            return "Sources discovered: " + (rows.size() + skipped)
                + "\nRecords imported: " + (saved ? imported : 0)
                + "\nRecords updated: " + (saved ? updated : 0)
                + "\nRecords skipped: " + (saved ? skipped + duplicates : rows.size() + skipped)
                + "\nDuplicate records prevented: " + duplicates
                + "\nUnsupported or unreadable records: " + skipped
                + "\nConflicting records: " + conflicts;
        }
        public int skipped() { return skipped; }
    }

    public static Preview inspect(Map<String, String> raw) {
        if (raw.size() > MAX_SOURCES) throw new IllegalArgumentException("too many sources");
        Map<String, String> supported = new LinkedHashMap<>();
        List<ImportedLoot> rows = new ArrayList<>();
        long chars = 0;
        for (Map.Entry<String, String> e : new TreeMap<>(raw).entrySet()) {
            chars += (long) e.getKey().length() + e.getValue().length();
            if (chars > MAX_TOTAL_CHARS) throw new IllegalArgumentException("source too large");
            ImportedLoot row = parse(e.getKey(), e.getValue());
            if (row == null) continue;
            supported.put(e.getKey(), e.getValue());
            rows.add(row);
        }
        return new Preview(supported, rows, raw.size() - rows.size());
    }

    private static ImportedLoot parse(String key, String json) {
        // ConfigLoot is a shallow object with a flat drop array. Bound nesting before entering the parser.
        if (json.length() > MAX_ROW_CHARS || !shallow(json)) return null;
        try {
            Object value = MiniJson.parse(json);
            if (!(value instanceof Map)) return null;
            Map<?, ?> fields = (Map<?, ?>) value;
            Object type = fields.get("type"), name = fields.get("name"), kills = fields.get("kills"), drops = fields.get("drops");
            if (!"NPC".equals(type) && !"EVENT".equals(type)) return null;
            if (!(name instanceof String) || ((String) name).isBlank() || ((String) name).length() > 250
                || !key.equals("drops_" + type + "_" + name)) return null;
            if (!(kills instanceof Long) || (long) kills < 0 || (long) kills > Integer.MAX_VALUE || !(drops instanceof List)) return null;
            List<?> pairs = (List<?>) drops;
            if (pairs.size() % 2 != 0 || pairs.size() > 4096) return null;
            Map<Integer, Long> items = new LinkedHashMap<>();
            for (int i = 0; i < pairs.size(); i += 2) {
                Object id = pairs.get(i), qty = pairs.get(i + 1);
                if (!(id instanceof Long) || !(qty instanceof Long) || (long) id <= 0 || (long) id > Integer.MAX_VALUE
                    || (long) qty <= 0 || (long) qty > Integer.MAX_VALUE) return null;
                items.merge(((Long) id).intValue(), (Long) qty, Math::addExact);
            }
            return new ImportedLoot(key, (String) type, (String) name, (long) kills, items);
        } catch (RuntimeException malformed) {
            return null;
        }
    }

    private static boolean shallow(String json) {
        int depth = 0;
        boolean quoted = false, escaped = false;
        for (int i = 0; i < json.length(); i++) {
            char c = json.charAt(i);
            if (quoted) {
                if (escaped) escaped = false;
                else if (c == '\\') escaped = true;
                else if (c == '"') quoted = false;
            } else if (c == '"') quoted = true;
            else if (c == '{' || c == '[') {
                if (++depth > 4) return false;
            } else if (c == '}' || c == ']') {
                if (--depth < 0) return false;
            }
        }
        return depth == 0 && !quoted;
    }

    public static List<ImportedLoot> load(Path dir, String account) throws IOException {
        return decode(read(file(dir, account)));
    }

    /** Offline adapter. Use the same preservation checks as the production managed store. */
    public static synchronized void save(Path dir, String account, Preview preview) throws IOException {
        Path file = file(dir, account);
        byte[] previous = read(file);
        byte[] encoded = preview.account == null ? encode(preview, previous) : encodeConfirmed(account, preview, previous);
        if (encoded == previous) return;
        Files.createDirectories(dir);
        Path temp = Files.createTempFile(dir, "loot-", ".tmp");
        try {
            Files.write(temp, encoded);
            if (!Arrays.equals(previous, read(file))) throw new IOException("archive changed");
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static Path file(Path dir, String account) {
        return dir.resolve(storageName(account));
    }

    public static String storageName(String account) {
        if (!account.matches("live-[0-9a-f]{12}")) throw new IllegalArgumentException("account");
        return account + ".loot-tracker.properties";
    }

    public static int maximumBytes() { return (int) MAX_FILE_BYTES; }

    public static List<ImportedLoot> decode(byte[] bytes) throws IOException {
        return bytes == null ? List.of() : retained(bytes).rows;
    }

    private static Preview retained(byte[] bytes) throws IOException {
        if (bytes.length > MAX_FILE_BYTES) throw new IOException("too large");
        try (Reader reader = new java.io.InputStreamReader(new java.io.ByteArrayInputStream(bytes),
                StandardCharsets.UTF_8.newDecoder())) {
            Map<String, String> raw = read(reader);
            String updated = raw.remove(UPDATED);
            if (updated != null) java.time.Instant.parse(updated);
            Preview prior = inspect(raw);
            if (prior.skipped != 0 || prior.rows.isEmpty()) throw new IOException("unreadable saved import");
            return prior;
        } catch (IllegalArgumentException | java.time.DateTimeException malformed) {
            throw new IOException("invalid saved import", malformed);
        }
    }

    /** Called inside AccountFiles.merge, against the latest locked revision. */
    public static byte[] encodeConfirmed(String account, Preview preview, byte[] previous) throws IOException {
        if (!account.equals(preview.account) || !preview.current.getAsBoolean())
            throw new IOException("inactive loot profile");
        byte[] next = replacement(preview, previous);
        if (!preview.current.getAsBoolean()) throw new IOException("loot profile changed");
        return next;
    }

    public static byte[] encode(Preview preview, byte[] previous) throws IOException {
        if (preview.account != null) throw new IOException("use account-bound import");
        return replacement(preview, previous);
    }

    private static byte[] replacement(Preview preview, byte[] previous) throws IOException {
        if (preview.rows.isEmpty()) throw new IllegalArgumentException("no supported sources");
        if (previous != null) {
            Preview prior = retained(previous);
            Map<String, ImportedLoot> proposed = new LinkedHashMap<>();
            for (ImportedLoot row : preview.rows) proposed.put(row.key(), row);
            boolean changed = proposed.size() != prior.rows.size();
            for (ImportedLoot old : prior.rows) {
                ImportedLoot next = proposed.get(old.key());
                if (next == null || regresses(old, next)) throw new IOException("missing source or reduced quantity");
                changed |= !sameTotals(old, next);
            }
            // Equivalent totals in a different pair order or JSON formatting are still a no-op.
            if (!changed) return previous;
        }
        Properties props = new Properties();
        props.putAll(preview.supported);
        props.setProperty(UPDATED, java.time.Instant.now().toString());
        java.io.StringWriter writer = new java.io.StringWriter();
        props.store(writer, "Raccoon retained RuneLite Loot Tracker sources");
        byte[] encoded = writer.toString().getBytes(StandardCharsets.UTF_8);
        if (!retained(encoded).supported.equals(preview.supported)) throw new IOException("import verification failed");
        return encoded;
    }

    private static boolean sameTotals(ImportedLoot before, ImportedLoot after) {
        return before.encounters() == after.encounters() && before.items().equals(after.items());
    }

    private static boolean regresses(ImportedLoot before, ImportedLoot after) {
        return after.encounters() < before.encounters() || before.items().entrySet().stream()
            .anyMatch(item -> after.items().getOrDefault(item.getKey(), 0L) < item.getValue());
    }

    public static java.time.Instant lastUpdated(byte[] encoded) throws IOException {
        if (encoded == null) return null;
        try (Reader reader = new java.io.InputStreamReader(new java.io.ByteArrayInputStream(encoded),
                StandardCharsets.UTF_8.newDecoder())) {
            String value = read(reader).get(UPDATED);
            return value == null ? null : java.time.Instant.parse(value);
        } catch (IllegalArgumentException | java.time.DateTimeException invalid) {
            throw new IOException("invalid archive timestamp", invalid);
        }
    }

    private static byte[] read(Path file) throws IOException {
        try (java.io.InputStream input = Files.newInputStream(file)) {
            return input.readNBytes(maximumBytes() + 1);
        } catch (java.nio.file.NoSuchFileException absent) {
            return null;
        }
    }

    private static Map<String, String> read(Reader reader) throws IOException {
        Properties values = new Properties() {
            @Override public synchronized Object put(Object key, Object value) {
                if (containsKey(key)) throw new IllegalArgumentException("duplicate saved source");
                return super.put(key, value);
            }
        };
        values.load(reader);
        Map<String, String> raw = new LinkedHashMap<>();
        for (String key : values.stringPropertyNames()) raw.put(key, values.getProperty(key));
        return raw;
    }
}
