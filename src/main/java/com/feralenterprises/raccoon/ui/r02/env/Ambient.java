package com.feralenterprises.raccoon.ui.r02.env;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;

/**
 * The polish layer's ambient particles, ported from {@code reference/polish.css} ({@code .rp-fx} and keyframes
 * {@code rp-fall}, {@code rp-up}, {@code rp-float}, {@code rp-wisp}): deterministic per-index phases, so every open looks
 * identical. Pure function of time; painted over a cached static layer, never into it.
 */
public final class Ambient {
	private Ambient() { }

	/** Particle count per effect (snow and embers 12, the rest 8). */
	public static int count(Environment.Ambient a) {
		return a == Environment.Ambient.SNOW || a == Environment.Ambient.EMBERS ? 12 : a == Environment.Ambient.NONE ? 0 : 8;
	}

	/** Paints the effect over {@code box} at {@code seconds}; {@code glint} is the environment's --glint. */
	public static void paint(Graphics2D g, Environment.Ambient a, Rectangle2D box, double seconds, Color glint) {
		int n = count(a);
		if (n == 0) return;
		Composite oc = g.getComposite();
		Object aa = g.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		for (int i = 0; i < n; i++) {
			double left = box.getX() + box.getWidth() * (0.04 + i * 0.08);
			switch (a) {
				case SNOW: {
					double dur = 4.5 + i * 0.35, t = phase(seconds, dur, -0.7 * i);
					double op = t < 0.12 ? 0.95 * t / 0.12 : 0.95 + (0.15 - 0.95) * (t - 0.12) / 0.88;
					double x = left + (i - 6) * 3 * t, y = box.getY() - 6 - 8 + (130 + 8) * t;
					dot(g, x, y, 3, 3, Color.WHITE, op, 3);
					break;
				}
				case EMBERS: {
					double dur = 2.6 + i * 0.3, t = easeOut(phase(seconds, dur, -0.55 * i));
					double op = t < 0.15 ? 0.95 * t / 0.15 : 0.95 * (1 - (t - 0.15) / 0.85);
					double s = 1 - 0.4 * t, x = left + (i - 6) * 4 * t, y = box.getMaxY() + 4 - 3 - 120 * t;
					dot(g, x, y, 2 * s, 3 * s, com.feralenterprises.raccoon.ui.r02.skin.Ink.of(0xffcf7a), op, 4, com.feralenterprises.raccoon.ui.r02.skin.Ink.of(0xff7a2a));
					break;
				}
				case BUBBLES: {
					double dur = 3.6 + i * 0.4, t = easeIn(phase(seconds, dur, -0.8 * i));
					double op = t < 0.15 ? 0.95 * t / 0.15 : 0.95 * (1 - (t - 0.15) / 0.85);
					double s = 1 - 0.4 * t, x = left + (i - 6) * 4 * t, y = box.getMaxY() + 6 - 5 - 120 * t;
					g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) clamp(op)));
					g.setColor(mix(glint, Color.WHITE, 0.85));
					g.draw(new Ellipse2D.Double(x, y, 5 * s, 5 * s));
					break;
				}
				case SPORES:
				case MOTES: {
					boolean sp = a == Environment.Ambient.SPORES;
					double dur = (sp ? 5 : 6) + i * 0.5, t = ease(phase(seconds, dur, (sp ? -1.1 : -1.2) * i));
					double[] xy = floatPath(t);
					double top = box.getY() + box.getHeight() * ((sp ? 0.25 : 0.20) + i * 0.05);
					dot(g, left + xy[0], top + xy[1], sp ? 3 : 2, sp ? 3 : 2, glint, floatOpacity(t), sp ? 5 : 3);
					break;
				}
				case WISPS: {
					double dur = 6 + i * 0.6, t = ease(phase(seconds, dur, -1.3 * i));
					double op = t < 0.3 ? 0.55 * t / 0.3 : 0.55 * (1 - (t - 0.3) / 0.7);
					double sc = 0.8 + 0.5 * t, x = left - 20 + 80 * t, y = box.getY() + box.getHeight() * (0.15 + i * 0.06) - 18 * t;
					g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) clamp(op * 0.45)));
					g.setColor(glint);
					for (int k = 0; k < 3; k++) { double grow = 4 - k * 2; g.fill(new Ellipse2D.Double(x - grow, y - grow / 2, 16 * sc + 2 * grow, 8 * sc + grow)); }
					break;
				}
				default:
			}
		}
		g.setComposite(oc);
		if (aa != null) g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, aa);
	}

	private static void dot(Graphics2D g, double x, double y, double w, double h, Color c, double op, double glow) { dot(g, x, y, w, h, c, op, glow, c); }

	private static void dot(Graphics2D g, double x, double y, double w, double h, Color c, double op, double glow, Color glowColor) {
		float o = (float) clamp(op);
		if (o <= 0.01f) return;
		g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, o * 0.35f));
		g.setColor(glowColor);
		g.fill(new Ellipse2D.Double(x - glow / 2, y - glow / 2, w + glow, h + glow));
		g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, o));
		g.setColor(c);
		g.fill(new Ellipse2D.Double(x, y, w, h));
	}

	/** Animation progress 0..1 with a CSS negative delay. */
	static double phase(double seconds, double dur, double delay) {
		double p = ((seconds - delay) / dur) % 1.0;
		return p < 0 ? p + 1 : p;
	}

	/** rp-float path: (0,0) -> 50% (14,-12) -> 100% (-6,-26). */
	static double[] floatPath(double t) {
		if (t < 0.5) { double k = t / 0.5; return new double[] {14 * k, -12 * k}; }
		double k = (t - 0.5) / 0.5;
		return new double[] {14 - 20 * k, -12 - 14 * k};
	}

	static double floatOpacity(double t) {
		if (t < 0.2) return 0.8 * t / 0.2;
		if (t < 0.8) return 0.8 + (0.6 - 0.8) * (t - 0.2) / 0.6;
		return 0.6 * (1 - (t - 0.8) / 0.2);
	}

	static double ease(double t) { return t * t * (3 - 2 * t); }
	static double easeIn(double t) { return t * t; }
	static double easeOut(double t) { return 1 - (1 - t) * (1 - t); }
	static double clamp(double v) { return Math.max(0, Math.min(1, v)); }

	static Color mix(Color a, Color b, double wa) {
		return new Color((int) Math.round(a.getRed() * wa + b.getRed() * (1 - wa)), (int) Math.round(a.getGreen() * wa + b.getGreen() * (1 - wa)),
			(int) Math.round(a.getBlue() * wa + b.getBlue() * (1 - wa)));
	}
}
