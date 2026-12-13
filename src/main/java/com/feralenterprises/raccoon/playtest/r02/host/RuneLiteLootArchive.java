package com.feralenterprises.raccoon.playtest.r02.host;

import com.feralenterprises.raccoon.playtest.r02.fixture.ImportedLoot;
import com.feralenterprises.raccoon.playtest.r02.panel.home.MiniJson;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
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
    private static final long MAX_FILE_BYTES = 8_000_000L;

    private RuneLiteLootArchive() { }

    public static final class Preview {
        private final Map<String, String> supported;
        private final List<ImportedLoot> rows;
        private final int skipped;

        private Preview(Map<String, String> supported, List<ImportedLoot> rows, int skipped) {
            this.supported = Map.copyOf(supported);
            this.rows = List.copyOf(rows);
            this.skipped = skipped;
        }

        public List<ImportedLoot> rows() { return rows; }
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
        return inspect(read(file(dir, account))).rows();
    }

    /** Replace the account's previous source snapshot. Re-importing identical rows performs no write. */
    public static void save(Path dir, String account, Preview preview) throws IOException {
        if (preview.rows.isEmpty()) throw new IllegalArgumentException("no supported sources");
        Path file = file(dir, account);
        if (read(file).equals(preview.supported)) return;
        Files.createDirectories(dir);
        Path temp = Files.createTempFile(dir, "loot-", ".tmp");
        try {
            Properties values = new Properties();
            values.putAll(preview.supported);
            try (Writer output = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                values.store(output, "Raccoon retained RuneLite Loot Tracker sources");
            }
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
        if (bytes == null) return List.of();
        if (bytes.length > MAX_FILE_BYTES) throw new IOException("too large");
        try (Reader reader = new java.io.InputStreamReader(new java.io.ByteArrayInputStream(bytes), StandardCharsets.UTF_8)) {
            return inspect(read(reader)).rows();
        }
    }

    public static byte[] encode(Preview preview, byte[] previous) throws IOException {
        if (preview.rows.isEmpty()) throw new IllegalArgumentException("no supported sources");
        if (previous != null) {
            try (Reader reader = new java.io.InputStreamReader(new java.io.ByteArrayInputStream(previous), StandardCharsets.UTF_8)) {
                if (read(reader).equals(preview.supported)) return previous;
            }
        }
        Properties props = new Properties();
        props.putAll(preview.supported);
        java.io.StringWriter writer = new java.io.StringWriter();
        props.store(writer, "Raccoon retained RuneLite Loot Tracker sources");
        return writer.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static Map<String, String> read(Path file) throws IOException {
        if (!Files.exists(file)) return Collections.emptyMap();
        if (Files.size(file) > MAX_FILE_BYTES) throw new IOException("too large");
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) { return read(reader); }
    }

    private static Map<String, String> read(Reader reader) throws IOException {
        Properties values = new Properties();
        values.load(reader);
        Map<String, String> raw = new LinkedHashMap<>();
        for (String key : values.stringPropertyNames()) raw.put(key, values.getProperty(key));
        return raw;
    }
}
