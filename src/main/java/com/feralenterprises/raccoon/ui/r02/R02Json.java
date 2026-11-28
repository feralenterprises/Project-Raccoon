package com.feralenterprises.raccoon.ui.r02;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Minimal dependency-free JSON reader for the R02 visual data files (tokens, environments, route backgrounds, art index). */
public final class R02Json {
	private final String s;
	private int i;

	private R02Json(String s) { this.s = s; }

	public static Object parse(String text) {
		R02Json j = new R02Json(text);
		j.ws();
		Object v = j.value();
		j.ws();
		if (j.i != text.length()) throw new IllegalArgumentException("trailing content at " + j.i);
		return v;
	}

	@SuppressWarnings("unchecked")
	public static Map<String, Object> obj(Object o) { return o == null ? Collections.<String, Object>emptyMap() : (Map<String, Object>) o; }

	@SuppressWarnings("unchecked")
	public static List<Object> arr(Object o) { return o == null ? Collections.emptyList() : (List<Object>) o; }

	public static String str(Map<String, Object> m, String k) { Object v = m.get(k); return v == null ? null : String.valueOf(v); }

	private void ws() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }

	private Object value() {
		char c = s.charAt(i);
		if (c == '{') {
			i++;
			Map<String, Object> m = new LinkedHashMap<>();
			ws();
			if (s.charAt(i) == '}') { i++; return m; }
			while (true) {
				ws(); String k = string(); ws(); expect(':'); ws(); m.put(k, value()); ws();
				char d = s.charAt(i++);
				if (d == '}') return m;
				if (d != ',') throw new IllegalArgumentException("expected , or } at " + (i - 1));
			}
		}
		if (c == '[') {
			i++;
			List<Object> l = new ArrayList<>();
			ws();
			if (s.charAt(i) == ']') { i++; return l; }
			while (true) {
				ws(); l.add(value()); ws();
				char d = s.charAt(i++);
				if (d == ']') return l;
				if (d != ',') throw new IllegalArgumentException("expected , or ] at " + (i - 1));
			}
		}
		if (c == '"') return string();
		if (s.startsWith("true", i)) { i += 4; return Boolean.TRUE; }
		if (s.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
		if (s.startsWith("null", i)) { i += 4; return null; }
		int st = i;
		while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
		if (st == i) throw new IllegalArgumentException("unexpected '" + c + "' at " + i);
		return Double.parseDouble(s.substring(st, i));
	}

	private void expect(char c) { if (s.charAt(i++) != c) throw new IllegalArgumentException("expected " + c + " at " + (i - 1)); }

	private String string() {
		expect('"');
		StringBuilder b = new StringBuilder();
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
}
