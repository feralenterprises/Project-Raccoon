package com.feralenterprises.raccoon.playtest.r02.pathfinder.goals;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Minimal JSON reader and deterministic writer (java.base only). Numbers parse as Long when integral, else Double. */
public final class Json {
	private final String s;
	private int i;

	private Json(String s) {
		this.s = s;
	}

	public static Object parse(String text) {
		Json p = new Json(text);
		p.ws();
		Object v = p.value();
		p.ws();
		if (p.i != p.s.length()) throw new IllegalArgumentException("trailing data at " + p.i);
		return v;
	}

	private void ws() {
		while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
	}

	private Object value() {
		if (i >= s.length()) throw new IllegalArgumentException("unexpected end");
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
		if (s.charAt(i) == '}') { i++; return m; }
		while (true) {
			ws();
			String k = string();
			ws();
			if (s.charAt(i++) != ':') throw new IllegalArgumentException("expected : at " + i);
			ws();
			if (m.containsKey(k)) throw new IllegalArgumentException("duplicate key " + k);
			m.put(k, value());
			ws();
			char c = s.charAt(i++);
			if (c == '}') return m;
			if (c != ',') throw new IllegalArgumentException("expected , at " + i);
		}
	}

	private List<Object> array() {
		List<Object> l = new ArrayList<>();
		i++;
		ws();
		if (s.charAt(i) == ']') { i++; return l; }
		while (true) {
			ws();
			l.add(value());
			ws();
			char c = s.charAt(i++);
			if (c == ']') return l;
			if (c != ',') throw new IllegalArgumentException("expected , at " + i);
		}
	}

	private String string() {
		if (s.charAt(i) != '"') throw new IllegalArgumentException("expected string at " + i);
		StringBuilder b = new StringBuilder();
		i++;
		while (true) {
			char c = s.charAt(i++);
			if (c == '"') return b.toString();
			if (c != '\\') { b.append(c); continue; }
			char e = s.charAt(i++);
			switch (e) {
				case 'n': b.append('\n'); break;
				case 't': b.append('\t'); break;
				case 'r': b.append('\r'); break;
				case 'b': b.append('\b'); break;
				case 'f': b.append('\f'); break;
				case 'u': b.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); i += 4; break;
				default: b.append(e);
			}
		}
	}

	private Object number() {
		int st = i;
		while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
		String t = s.substring(st, i);
		if (t.isEmpty()) throw new IllegalArgumentException("bad value at " + st);
		if (t.indexOf('.') < 0 && t.indexOf('e') < 0 && t.indexOf('E') < 0) return Long.parseLong(t);
		return Double.parseDouble(t);
	}

	/** Deterministic compact writer. Only Map, List, String, Boolean, Integer/Long and null are written; doubles are refused. */
	public static String write(Object v) {
		StringBuilder b = new StringBuilder();
		write(b, v);
		return b.toString();
	}

	@SuppressWarnings("unchecked")
	private static void write(StringBuilder b, Object v) {
		if (v == null) b.append("null");
		else if (v instanceof String) str(b, (String) v);
		else if (v instanceof Boolean) b.append(v);
		else if (v instanceof Integer || v instanceof Long) b.append(v);
		else if (v instanceof Map) {
			b.append('{');
			boolean first = true;
			for (Map.Entry<String, Object> e : ((Map<String, Object>) v).entrySet()) {
				if (!first) b.append(',');
				first = false;
				str(b, e.getKey());
				b.append(':');
				write(b, e.getValue());
			}
			b.append('}');
		} else if (v instanceof List) {
			b.append('[');
			boolean first = true;
			for (Object o : (List<Object>) v) {
				if (!first) b.append(',');
				first = false;
				write(b, o);
			}
			b.append(']');
		} else throw new IllegalArgumentException("unsupported JSON value " + v.getClass());
	}

	private static void str(StringBuilder b, String s) {
		b.append('"');
		for (int k = 0; k < s.length(); k++) {
			char c = s.charAt(k);
			if (c == '"' || c == '\\') b.append('\\').append(c);
			else if (c == '\n') b.append("\\n");
			else if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
			else b.append(c);
		}
		b.append('"');
	}
}
