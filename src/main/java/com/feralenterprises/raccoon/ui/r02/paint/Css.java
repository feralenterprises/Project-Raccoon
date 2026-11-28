package com.feralenterprises.raccoon.ui.r02.paint;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Load-time parsing of the computed CSS values recorded in the approved R02 data files (colours, lengths, value lists).
 * Painters never parse at paint time: data is parsed once into immutable paint objects.
 */
public final class Css {
	private static final Pattern CALC = Pattern.compile("calc\\(\\s*([-0-9.]+)%\\s*([+-])\\s*([-0-9.]+)px\\s*\\)");

	private Css() { }

	/** Splits on {@code sep} outside parentheses; trims parts. */
	public static List<String> split(String s, char sep) {
		List<String> out = new ArrayList<>();
		int depth = 0, st = 0;
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			if (c == '(') depth++;
			else if (c == ')') depth--;
			else if (c == sep && depth == 0) { add(out, s.substring(st, i)); st = i + 1; }
		}
		add(out, s.substring(st));
		return out;
	}

	private static void add(List<String> out, String part) { String t = part.trim(); if (!t.isEmpty()) out.add(t); }

	/** Whitespace-separated tokens outside parentheses. */
	public static List<String> words(String s) { return split(s.trim().replaceAll("\\s+", " "), ' '); }

	public static boolean isColor(String t) {
		return t.startsWith("rgb") || t.startsWith("color(") || t.startsWith("#") || t.equals("transparent") || t.equals("currentcolor");
	}

	/** A parsed colour that resolves through the active skin (an {@link com.feralenterprises.raccoon.ui.r02.skin.Ink}). */
	public static Color color(String c) { return com.feralenterprises.raccoon.ui.r02.skin.Ink.of(argb(c), true); }

	/** A boss/activity scene colour: resolves through the skin's environment transform (unchanged by default). */
	public static Color environmentColor(String c) { return com.feralenterprises.raccoon.ui.r02.skin.Ink.environment(argb(c)); }

	/** The approved ARGB value of a CSS colour. */
	public static int argb(String c) {
		c = c.trim();
		if (c.equals("transparent")) return 0;
		if (c.startsWith("#")) {
			String h = c.substring(1);
			if (h.length() == 3) h = "" + h.charAt(0) + h.charAt(0) + h.charAt(1) + h.charAt(1) + h.charAt(2) + h.charAt(2);
			long v = Long.parseLong(h, 16);
			if (h.length() == 6) return 0xff000000 | (int) v;
			if (h.length() != 8) throw new IllegalArgumentException("bad hex colour " + c);
			return pack((int) (v >> 24) & 255, (int) (v >> 16) & 255, (int) (v >> 8) & 255, (int) v & 255);
		}
		if (!c.startsWith("rgb") && !c.startsWith("color(")) throw new IllegalArgumentException("unsupported colour " + c);
		String inner = c.substring(c.indexOf('(') + 1, c.lastIndexOf(')'));
		if (c.startsWith("color(")) {
			String[] p = inner.replace("srgb", " ").replace("/", " ").trim().split("\\s+");
			float a = p.length > 3 ? Float.parseFloat(p[3]) : 1f;
			return pack(Math.round(unit(p[0]) * 255), Math.round(unit(p[1]) * 255), Math.round(unit(p[2]) * 255), Math.round(clamp(a) * 255));
		}
		String[] p = inner.split("[,/\\s]+");
		int a = p.length > 3 ? Math.round(Float.parseFloat(p[3]) * 255) : 255;
		return pack(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]), a);
	}

	private static int pack(int r, int g, int b, int a) {
		return (cl(a) << 24) | (cl(r) << 16) | (cl(g) << 8) | cl(b);
	}

	private static int cl(int v) { return Math.max(0, Math.min(255, v)); }

	private static float unit(String v) { return clamp(Float.parseFloat(v)); }
	private static float clamp(float f) { return Math.max(0f, Math.min(1f, f)); }

	/** A CSS length against a reference size: px, %, unitless 0, or calc(P% +/- Npx). */
	public static float length(String v, float ref) {
		v = v.trim();
		if (v.startsWith("calc(")) {
			Matcher m = CALC.matcher(v);
			if (!m.find()) throw new IllegalArgumentException("unsupported calc " + v);
			return Float.parseFloat(m.group(1)) / 100f * ref + ("-".equals(m.group(2)) ? -1 : 1) * Float.parseFloat(m.group(3));
		}
		if (v.endsWith("%")) return Float.parseFloat(v.substring(0, v.length() - 1)) / 100f * ref;
		if (v.endsWith("px")) return Float.parseFloat(v.substring(0, v.length() - 2));
		return Float.parseFloat(v);
	}

	/** Background-position along one axis: percentages align the layer, as CSS does. */
	public static double position(String v, double box, double layer) {
		v = v.trim();
		if (v.startsWith("calc(")) {
			Matcher m = CALC.matcher(v);
			if (!m.find()) throw new IllegalArgumentException("unsupported calc " + v);
			return (box - layer) * Double.parseDouble(m.group(1)) / 100 + ("-".equals(m.group(2)) ? -1 : 1) * Double.parseDouble(m.group(3));
		}
		if (v.endsWith("%")) return (box - layer) * Double.parseDouble(v.substring(0, v.length() - 1)) / 100;
		if (v.equals("left") || v.equals("top")) return 0;
		if (v.equals("right") || v.equals("bottom")) return box - layer;
		if (v.equals("center")) return (box - layer) / 2;
		return length(v, (float) box);
	}

	public static String hex(Color c) {
		return c.getAlpha() == 255 ? String.format("#%02x%02x%02x", c.getRed(), c.getGreen(), c.getBlue())
			: String.format("#%02x%02x%02x%02x", c.getRed(), c.getGreen(), c.getBlue(), c.getAlpha());
	}

	public static Color withAlpha(Color c, double alpha) {
		return com.feralenterprises.raccoon.ui.r02.skin.Ink.withAlpha(c, (int) Math.round(Math.max(0, Math.min(1, alpha)) * 255));
	}
}
