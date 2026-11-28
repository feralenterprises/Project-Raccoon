package com.feralenterprises.raccoon.research.ds1;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Minimal JSON reader/writer so the prototype needs no runtime dependency.
 * Objects become insertion-ordered maps, arrays lists, integers Long, other numbers Double.
 */
public final class Json {
	private final String s;
	private int i;

	private Json(String s) { this.s = s; }

	public static Object parse(String text) {
		Json p = new Json(text);
		p.ws();
		Object v = p.value();
		p.ws();
		if (p.i != p.s.length()) throw p.err("trailing content");
		return v;
	}

	@SuppressWarnings("unchecked")
	public static Map<String, Object> parseObject(String text) {
		Object v = parse(text);
		if (!(v instanceof Map)) throw new IllegalArgumentException("JSON root is not an object");
		return (Map<String, Object>) v;
	}

	private Object value() {
		if (i >= s.length()) throw err("unexpected end");
		char c = s.charAt(i);
		if (c == '{') return object();
		if (c == '[') return array();
		if (c == '"') return string();
		if (s.startsWith("true", i)) { i += 4; return Boolean.TRUE; }
		if (s.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
		if (s.startsWith("null", i)) { i += 4; return null; }
		return number();
	}

	private Map<String, Object> object() {
		Map<String, Object> m = new LinkedHashMap<>();
		i++;
		ws();
		if (peek() == '}') { i++; return m; }
		while (true) {
			ws();
			if (peek() != '"') throw err("expected key");
			String k = string();
			ws();
			expect(':');
			ws();
			if (m.containsKey(k)) throw err("duplicate key " + k);
			m.put(k, value());
			ws();
			char c = next();
			if (c == '}') return m;
			if (c != ',') throw err("expected , or }");
		}
	}

	private List<Object> array() {
		List<Object> l = new ArrayList<>();
		i++;
		ws();
		if (peek() == ']') { i++; return l; }
		while (true) {
			ws();
			l.add(value());
			ws();
			char c = next();
			if (c == ']') return l;
			if (c != ',') throw err("expected , or ]");
		}
	}

	private String string() {
		expect('"');
		StringBuilder b = new StringBuilder();
		while (true) {
			char c = next();
			if (c == '"') return b.toString();
			if (c == '\\') {
				char e = next();
				switch (e) {
					case '"': b.append('"'); break;
					case '\\': b.append('\\'); break;
					case '/': b.append('/'); break;
					case 'b': b.append('\b'); break;
					case 'f': b.append('\f'); break;
					case 'n': b.append('\n'); break;
					case 'r': b.append('\r'); break;
					case 't': b.append('\t'); break;
					case 'u': b.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); i += 4; break;
					default: throw err("bad escape");
				}
			} else {
				b.append(c);
			}
		}
	}

	private Object number() {
		int start = i;
		if (peek() == '-') i++;
		while (i < s.length() && "0123456789.eE+-".indexOf(s.charAt(i)) >= 0) i++;
		String n = s.substring(start, i);
		if (n.isEmpty() || n.equals("-")) throw err("bad value");
		if (n.contains(".") || n.contains("e") || n.contains("E")) return Double.parseDouble(n);
		return Long.parseLong(n);
	}

	private void ws() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }
	private char peek() { if (i >= s.length()) throw err("unexpected end"); return s.charAt(i); }
	private char next() { char c = peek(); i++; return c; }
	private void expect(char c) { if (next() != c) throw err("expected " + c); }
	private IllegalArgumentException err(String m) { return new IllegalArgumentException("JSON " + m + " at " + i); }

	// ---- writer ----

	public static String write(Object v) {
		StringBuilder b = new StringBuilder();
		write(b, v, 0);
		b.append('\n');
		return b.toString();
	}

	@SuppressWarnings("unchecked")
	private static void write(StringBuilder b, Object v, int depth) {
		if (v == null) { b.append("null"); return; }
		if (v instanceof String) { quote(b, (String) v); return; }
		if (v instanceof Boolean || v instanceof Long || v instanceof Integer) { b.append(v); return; }
		if (v instanceof Double) {
			double d = (Double) v;
			if (d == Math.rint(d) && Math.abs(d) < 1e15) b.append((long) d); else b.append(d);
			return;
		}
		if (v instanceof Enum) { quote(b, ((Enum<?>) v).name()); return; }
		if (v instanceof Map) {
			Map<String, Object> m = (Map<String, Object>) v;
			if (m.isEmpty()) { b.append("{}"); return; }
			b.append("{\n");
			int n = 0;
			for (Map.Entry<String, Object> e : m.entrySet()) {
				indent(b, depth + 1);
				quote(b, e.getKey());
				b.append(": ");
				write(b, e.getValue(), depth + 1);
				if (++n < m.size()) b.append(',');
				b.append('\n');
			}
			indent(b, depth);
			b.append('}');
			return;
		}
		if (v instanceof List) {
			List<Object> l = (List<Object>) v;
			if (l.isEmpty()) { b.append("[]"); return; }
			boolean simple = true;
			for (Object o : l) if (o instanceof Map || o instanceof List) { simple = false; break; }
			if (simple) {
				b.append('[');
				for (int k = 0; k < l.size(); k++) { if (k > 0) b.append(", "); write(b, l.get(k), depth); }
				b.append(']');
				return;
			}
			b.append("[\n");
			for (int k = 0; k < l.size(); k++) {
				indent(b, depth + 1);
				write(b, l.get(k), depth + 1);
				if (k + 1 < l.size()) b.append(',');
				b.append('\n');
			}
			indent(b, depth);
			b.append(']');
			return;
		}
		throw new IllegalArgumentException("cannot write " + v.getClass());
	}

	private static void indent(StringBuilder b, int d) { for (int k = 0; k < d; k++) b.append("  "); }

	private static void quote(StringBuilder b, String s) {
		b.append('"');
		for (int k = 0; k < s.length(); k++) {
			char c = s.charAt(k);
			switch (c) {
				case '"': b.append("\\\""); break;
				case '\\': b.append("\\\\"); break;
				case '\n': b.append("\\n"); break;
				case '\r': b.append("\\r"); break;
				case '\t': b.append("\\t"); break;
				default:
					if (c < 0x20) b.append(String.format("\\u%04x", (int) c)); else b.append(c);
			}
		}
		b.append('"');
	}

	// ---- typed access helpers ----

	@SuppressWarnings("unchecked")
	static Map<String, Object> map(Map<String, Object> m, String k) {
		Object v = m.get(k);
		return v instanceof Map ? (Map<String, Object>) v : new LinkedHashMap<>();
	}

	@SuppressWarnings("unchecked")
	static List<Map<String, Object>> maps(Map<String, Object> m, String k) {
		Object v = m.get(k);
		List<Map<String, Object>> out = new ArrayList<>();
		if (v instanceof List) for (Object o : (List<Object>) v) if (o instanceof Map) out.add((Map<String, Object>) o);
		return out;
	}

	@SuppressWarnings("unchecked")
	static List<String> strings(Map<String, Object> m, String k) {
		Object v = m.get(k);
		List<String> out = new ArrayList<>();
		if (v instanceof List) for (Object o : (List<Object>) v) out.add(String.valueOf(o));
		return out;
	}

	static String str(Map<String, Object> m, String k) {
		Object v = m.get(k);
		return v == null ? null : String.valueOf(v);
	}

	static Long num(Map<String, Object> m, String k) {
		Object v = m.get(k);
		if (v instanceof Long) return (Long) v;
		if (v instanceof Double) return (long) (double) (Double) v;
		if (v instanceof Integer) return (long) (int) (Integer) v;
		return null;
	}

	static long num(Map<String, Object> m, String k, long dflt) {
		Long v = num(m, k);
		return v == null ? dflt : v;
	}

	static boolean bool(Map<String, Object> m, String k) {
		return Boolean.TRUE.equals(m.get(k));
	}
}
