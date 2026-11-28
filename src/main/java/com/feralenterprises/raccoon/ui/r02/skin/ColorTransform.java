package com.feralenterprises.raccoon.ui.r02.skin;

import com.feralenterprises.raccoon.ui.r02.paint.Css;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A skin's declarative recolouring of the approved R02 colours (data only, no code). Applied to the RGB of every
 * {@link Ink}; alpha is never changed.
 *
 * <pre>{
 *   "map":   { "#29251d": "#17130f" },               exact R02 colour to skin colour (checked first)
 *   "rules": [                                       first matching rule wins; no match = unchanged
 *     { "when": { "hue": [70, 160] }, "keep": true },
 *     { "when": { "light": [0, 0.28] }, "hue": 14, "satScale": 0.4, "lightScale": 0.85 },
 *     { "when": { "light": [0.6, 1] }, "hue": 30, "satScale": 0.5, "lightMin": 0.84 }
 *   ]
 * }</pre>
 * Conditions use HSL: hue in degrees (ranges may wrap, e.g. [340, 20]), sat and light 0..1. Operations:
 * {@code keep}, {@code hue} (absolute), {@code hueShift}, {@code sat}, {@code satScale}, {@code light},
 * {@code lightScale}, {@code lightMin}, {@code lightMax}.
 */
public final class ColorTransform {
	public static final ColorTransform IDENTITY = new ColorTransform(Collections.emptyMap(), Collections.emptyList());

	private static final Set<String> RULE_KEYS = Set.of("when", "keep", "hue", "hueShift", "sat", "satScale", "light", "lightScale", "lightMin", "lightMax", "note");
	private static final Set<String> WHEN_KEYS = Set.of("hue", "sat", "light");

	private final Map<Integer, Integer> map;
	private final List<Rule> rules;
	private final ColorTransform parent;
	private final Map<Integer, Integer> memo = new java.util.concurrent.ConcurrentHashMap<>();

	private ColorTransform(Map<Integer, Integer> map, List<Rule> rules) { this(map, rules, null); }
	private ColorTransform(Map<Integer, Integer> map, List<Rule> rules, ColorTransform parent) { this.map = map; this.rules = rules; this.parent = parent; }

	public boolean identity() { return map.isEmpty() && rules.isEmpty() && (parent == null || parent.identity()); }

	/** Parses the JSON object form above; throws {@link IllegalArgumentException} naming the bad entry. */
	@SuppressWarnings("unchecked")
	public static ColorTransform parse(Object json, String where) {
		if (json == null) return IDENTITY;
		Map<String, Object> o = SkinJson.obj(json, where);
		SkinJson.only(o, Set.of("map", "rules", "note"), where);
		Map<Integer, Integer> m = new HashMap<>();
		if (o.get("map") != null) for (Map.Entry<String, Object> e : SkinJson.obj(o.get("map"), where + ".map").entrySet())
			m.put(rgb(e.getKey(), where + ".map"), rgb(SkinJson.str(e.getValue(), where + ".map." + e.getKey()), where + ".map"));
		List<Rule> rs = new ArrayList<>();
		if (o.get("rules") != null) {
			int i = 0;
			for (Object r : (List<Object>) SkinJson.arr(o.get("rules"), where + ".rules")) rs.add(Rule.parse(SkinJson.obj(r, where + ".rules[" + i + "]"), where + ".rules[" + i++ + "]"));
		}
		return new ColorTransform(m, rs);
	}

	/** A parent's transform followed by this one's (a child skin refines what its parent produced). */
	public ColorTransform after(ColorTransform p) {
		if (p == null || p.identity()) return this;
		return new ColorTransform(map, rules, parent == null ? p : parent.after(p));
	}

	/** Maps opaque RGB; the caller keeps alpha. */
	int rgb(int rgb) {
		rgb &= 0xffffff;
		if (parent != null) rgb = parent.rgb(rgb);
		Integer exact = map.get(rgb);
		if (exact != null) return exact;
		if (rules.isEmpty()) return rgb;
		final int in = rgb;
		return memo.computeIfAbsent(in, k -> {
			float[] hsl = hsl(k);
			for (Rule r : rules) if (r.matches(hsl)) return r.keep ? k : r.apply(hsl);
			return k;
		});
	}

	/** Maps an ARGB value (alpha preserved). */
	public int apply(int argb) { return (argb & 0xff000000) | rgb(argb); }

	static int rgb(String css, String where) {
		try {
			java.awt.Color c = Css.color(css);
			if (c.getAlpha() != 255) throw new IllegalArgumentException("must be opaque");
			return c.getRGB() & 0xffffff;
		} catch (RuntimeException e) {
			throw new IllegalArgumentException(where + ": bad colour '" + css + "' (" + e.getMessage() + ")");
		}
	}

	private static final class Rule {
		final float[] hue, sat, light;
		final boolean keep;
		final Float setHue, hueShift, setSat, satScale, setLight, lightScale, lightMin, lightMax;

		Rule(float[] hue, float[] sat, float[] light, boolean keep, Float setHue, Float hueShift, Float setSat, Float satScale,
			Float setLight, Float lightScale, Float lightMin, Float lightMax) {
			this.hue = hue; this.sat = sat; this.light = light; this.keep = keep; this.setHue = setHue; this.hueShift = hueShift;
			this.setSat = setSat; this.satScale = satScale; this.setLight = setLight; this.lightScale = lightScale;
			this.lightMin = lightMin; this.lightMax = lightMax;
		}

		static Rule parse(Map<String, Object> o, String where) {
			SkinJson.only(o, RULE_KEYS, where);
			float[] hue = null, sat = null, light = null;
			if (o.get("when") != null) {
				Map<String, Object> w = SkinJson.obj(o.get("when"), where + ".when");
				SkinJson.only(w, WHEN_KEYS, where + ".when");
				hue = range(w.get("hue"), 0, 360, where + ".when.hue");
				sat = range(w.get("sat"), 0, 1, where + ".when.sat");
				light = range(w.get("light"), 0, 1, where + ".when.light");
			}
			return new Rule(hue, sat, light, Boolean.TRUE.equals(o.get("keep")), num(o, "hue", 0, 360, where), num(o, "hueShift", -360, 360, where),
				num(o, "sat", 0, 1, where), num(o, "satScale", 0, 4, where), num(o, "light", 0, 1, where), num(o, "lightScale", 0, 4, where),
				num(o, "lightMin", 0, 1, where), num(o, "lightMax", 0, 1, where));
		}

		boolean matches(float[] hsl) {
			if (hue != null && !(hue[0] <= hue[1] ? hsl[0] >= hue[0] && hsl[0] <= hue[1] : hsl[0] >= hue[0] || hsl[0] <= hue[1])) return false;
			if (sat != null && (hsl[1] < sat[0] || hsl[1] > sat[1])) return false;
			return light == null || (hsl[2] >= light[0] && hsl[2] <= light[1]);
		}

		int apply(float[] in) {
			float h = in[0], s = in[1], l = in[2];
			if (setHue != null) h = setHue;
			if (hueShift != null) h = ((h + hueShift) % 360 + 360) % 360;
			if (setSat != null) s = setSat;
			if (satScale != null) s *= satScale;
			if (setLight != null) l = setLight;
			if (lightScale != null) l *= lightScale;
			if (lightMin != null) l = Math.max(l, lightMin);
			if (lightMax != null) l = Math.min(l, lightMax);
			return fromHsl(h, Math.max(0, Math.min(1, s)), Math.max(0, Math.min(1, l)));
		}

		private static float[] range(Object v, float lo, float hi, String where) {
			if (v == null) return null;
			List<?> a = SkinJson.arr(v, where);
			if (a.size() != 2) throw new IllegalArgumentException(where + ": expected [from, to]");
			float x = SkinJson.num(a.get(0), lo, hi, where), y = SkinJson.num(a.get(1), lo, hi, where);
			return new float[] {x, y};
		}

		private static Float num(Map<String, Object> o, String k, float lo, float hi, String where) {
			return o.get(k) == null ? null : SkinJson.num(o.get(k), lo, hi, where + "." + k);
		}
	}

	static float[] hsl(int rgb) {
		float r = ((rgb >> 16) & 255) / 255f, g = ((rgb >> 8) & 255) / 255f, b = (rgb & 255) / 255f;
		float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), l = (max + min) / 2, h = 0, s = 0;
		float d = max - min;
		if (d > 1e-6f) {
			s = l > 0.5f ? d / (2 - max - min) : d / (max + min);
			if (max == r) h = (g - b) / d + (g < b ? 6 : 0);
			else if (max == g) h = (b - r) / d + 2;
			else h = (r - g) / d + 4;
			h *= 60;
		}
		return new float[] {h, s, l};
	}

	static int fromHsl(float h, float s, float l) {
		float c = (1 - Math.abs(2 * l - 1)) * s, hp = h / 60f, x = c * (1 - Math.abs(hp % 2 - 1)), m = l - c / 2;
		float r = 0, g = 0, b = 0;
		if (hp < 1) { r = c; g = x; } else if (hp < 2) { r = x; g = c; } else if (hp < 3) { g = c; b = x; }
		else if (hp < 4) { g = x; b = c; } else if (hp < 5) { r = x; b = c; } else { r = c; b = x; }
		return (Math.round((r + m) * 255) << 16) | (Math.round((g + m) * 255) << 8) | Math.round((b + m) * 255);
	}
}
