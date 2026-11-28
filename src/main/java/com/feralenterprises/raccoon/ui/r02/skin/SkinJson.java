package com.feralenterprises.raccoon.ui.r02.skin;

import com.feralenterprises.raccoon.ui.r02.R02Json;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** Strict typed access to a skin manifest: every error names the manifest path; unknown keys are refused. */
final class SkinJson {
	private SkinJson() { }

	static Object parse(String text, String where) {
		try { return R02Json.parse(text); } catch (RuntimeException e) { throw new IllegalArgumentException(where + ": not valid JSON (" + e.getMessage() + ")"); }
	}

	@SuppressWarnings("unchecked")
	static Map<String, Object> obj(Object o, String where) {
		if (!(o instanceof Map)) throw new IllegalArgumentException(where + ": expected an object");
		return (Map<String, Object>) o;
	}

	static List<?> arr(Object o, String where) {
		if (!(o instanceof List)) throw new IllegalArgumentException(where + ": expected an array");
		return (List<?>) o;
	}

	static String str(Object o, String where) {
		if (!(o instanceof String)) throw new IllegalArgumentException(where + ": expected a string");
		return (String) o;
	}

	static float num(Object o, float lo, float hi, String where) {
		if (!(o instanceof Number)) throw new IllegalArgumentException(where + ": expected a number");
		float f = ((Number) o).floatValue();
		if (f < lo || f > hi || Float.isNaN(f)) throw new IllegalArgumentException(where + ": " + f + " is outside " + lo + ".." + hi);
		return f;
	}

	static void only(Map<String, Object> o, Set<String> allowed, String where) {
		Set<String> extra = new TreeSet<>(o.keySet());
		extra.removeAll(allowed);
		if (!extra.isEmpty()) throw new IllegalArgumentException(where + ": unknown key(s) " + extra + " (allowed: " + new TreeSet<>(allowed) + ")");
	}
}
