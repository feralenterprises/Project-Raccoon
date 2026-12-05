package pf;

import java.util.List;
import java.util.Map;

/**
 * Strict JSON value checks shared by the DS1 catalog model and the numeric planner (PF-E04-PREP). Moved verbatim from
 * {@link Catalog} so the numeric-only artifact does not need the catalog model; {@code Catalog} delegates here, so
 * behaviour and messages are unchanged.
 */
final class Values {
    private Values() {}

    static String text(Object value) {
        if (!(value instanceof String) || ((String) value).isBlank()) throw new IllegalArgumentException("expected nonblank text");
        return (String) value;
    }

    static String key(Object value) {
        String s = text(value);
        if (!s.matches("[a-z][a-z0-9:_-]{0,127}")) throw new IllegalArgumentException("invalid identifier " + s);
        return s;
    }

    static long unsigned(Object value) {
        if (!(value instanceof Long || value instanceof Integer)) throw new IllegalArgumentException("expected integer");
        long n = ((Number) value).longValue();
        if (n < 0 || n > 1_000_000_000_000L) throw new IllegalArgumentException("quantity out of range");
        return n;
    }

    static long positive(Object value) {
        long n = unsigned(value);
        if (n == 0) throw new IllegalArgumentException("expected positive amount");
        return n;
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> object(Object value) {
        if (!(value instanceof Map)) throw new IllegalArgumentException("expected object");
        return (Map<String, Object>) value;
    }

    static List<?> list(Object value) {
        if (!(value instanceof List)) throw new IllegalArgumentException("expected array");
        return (List<?>) value;
    }
}
