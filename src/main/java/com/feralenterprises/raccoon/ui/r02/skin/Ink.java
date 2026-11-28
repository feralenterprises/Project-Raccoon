package com.feralenterprises.raccoon.ui.r02.skin;

import java.awt.Color;

/**
 * A colour written once in code or data (the approved R02 value) and resolved through the active skin each time it is
 * painted. With the default R02 skin it is exactly its R02 value. Every Java2D path reads colours through
 * {@link #getRGB()} ({@code setColor}, {@code setPaint}, gradient contexts, Swing foregrounds), so the components,
 * lanes and styles that already hold these colours switch skin on their next repaint without being rebuilt.
 *
 * <p>Alpha is never changed by a skin: translucent washes stay translucent. {@link Domain#ENVIRONMENT} colours (boss
 * and activity scenes) use the skin's separate environment transform, which defaults to unchanged.
 */
public final class Ink extends Color {
	private static final long serialVersionUID = 1L;

	/** Which transform of the active skin applies. */
	public enum Domain { UI, ENVIRONMENT }

	private final int base;
	private final Domain domain;
	private transient int gen = -1;
	private transient int value;

	private Ink(int argb, Domain domain) {
		super(argb, true);
		this.base = argb;
		this.domain = domain;
	}

	/** Opaque {@code 0xRRGGBB}. */
	public static Ink of(int rgb) { return new Ink(0xff000000 | rgb, Domain.UI); }
	public static Ink of(int argb, boolean hasAlpha) { return new Ink(hasAlpha ? argb : 0xff000000 | argb, Domain.UI); }
	public static Ink of(int r, int g, int b) { return of(r, g, b, 255); }
	public static Ink of(int r, int g, int b, int a) { return new Ink(pack(r, g, b, a), Domain.UI); }
	public static Ink of(float r, float g, float b, float a) {
		return of(Math.round(r * 255), Math.round(g * 255), Math.round(b * 255), Math.round(a * 255));
	}
	public static Ink environment(int argb) { return new Ink(argb, Domain.ENVIRONMENT); }

	/** The same base colour with another alpha (keeps resolving through the skin; plain colours stay plain). */
	public static Color withAlpha(Color c, int alpha) {
		if (c instanceof Ink) { Ink i = (Ink) c; return new Ink((i.base & 0xffffff) | (clamp(alpha) << 24), i.domain); }
		return new Color(c.getRed(), c.getGreen(), c.getBlue(), clamp(alpha));
	}

	/** The approved R02 value this colour was written as. */
	public int base() { return base; }
	public Domain domain() { return domain; }

	@Override
	public int getRGB() {
		int g = SkinRuntime.generation();
		if (g != gen) { value = SkinRuntime.map(base, domain); gen = g; }
		return value;
	}

	@Override public int getRed() { return (getRGB() >> 16) & 0xff; }
	@Override public int getGreen() { return (getRGB() >> 8) & 0xff; }
	@Override public int getBlue() { return getRGB() & 0xff; }
	@Override public int getAlpha() { return (base >>> 24) & 0xff; }
	@Override public int getTransparency() {
		int a = getAlpha();
		return a == 0xff ? OPAQUE : a == 0 ? BITMASK : TRANSLUCENT;
	}

	@Override
	public float[] getRGBComponents(float[] out) {
		float[] f = out == null ? new float[4] : out;
		int v = getRGB();
		f[0] = ((v >> 16) & 0xff) / 255f; f[1] = ((v >> 8) & 0xff) / 255f; f[2] = (v & 0xff) / 255f; f[3] = getAlpha() / 255f;
		return f;
	}

	@Override
	public float[] getRGBColorComponents(float[] out) {
		float[] f = out == null ? new float[3] : out;
		int v = getRGB();
		f[0] = ((v >> 16) & 0xff) / 255f; f[1] = ((v >> 8) & 0xff) / 255f; f[2] = (v & 0xff) / 255f;
		return f;
	}

	@Override public float[] getComponents(float[] out) { return getRGBComponents(out); }
	@Override public float[] getColorComponents(float[] out) { return getRGBColorComponents(out); }

	@Override public Color brighter() { Color c = new Color(getRGB(), true).brighter(); return new Color(c.getRed(), c.getGreen(), c.getBlue(), getAlpha()); }
	@Override public Color darker() { Color c = new Color(getRGB(), true).darker(); return new Color(c.getRed(), c.getGreen(), c.getBlue(), getAlpha()); }

	/** Same contract as {@link Color#equals}: equal to any colour with the same current ARGB (identical to Color under Classic Burrow). */
	@Override public boolean equals(Object o) { return o instanceof Color && ((Color) o).getRGB() == getRGB(); }
	@Override public int hashCode() { return getRGB(); }
	@Override public String toString() { return String.format("Ink[#%08x %s]", base, domain); }

	static int pack(int r, int g, int b, int a) { return (clamp(a) << 24) | (clamp(r) << 16) | (clamp(g) << 8) | clamp(b); }
	private static int clamp(int v) { return Math.max(0, Math.min(255, v)); }
}
