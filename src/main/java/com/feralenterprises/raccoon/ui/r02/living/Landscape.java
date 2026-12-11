package com.feralenterprises.raccoon.ui.r02.living;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.function.BooleanSupplier;

/**
 * A full-page Living Gielinor diorama: one continuous place from sky to the ground the information sits on, not a
 * picture in a box. Original Java2D only. The static layers ({@link #compose}) and the foreground occluders
 * ({@link #foreground}) are built once per size off the EDT; {@link #animate} draws the few moving parts each frame
 * from small cached stamps and a handful of shapes, so a frame stays a few hundred microseconds of Java2D.
 *
 * <p>Geometry is expressed against the hero height {@code hero}: the waterline sits at 58% of it and the ledger tablet
 * is expected to begin at {@code hero - 6}. Everything below the hero is ground that darkens towards the page foot,
 * keeping the contrast budget for text.
 */
public final class Landscape {
	/** A place: palette, props and which effects it carries. */
	public enum Biome {
		/** Zul-Andra: night swamp, teal mist, broken shrine pillars, green motes. */
		ZUL_ANDRA(0x08141a, 0x1d3a3a, 0x3d6b5c, 0x152724, 0x0e1b18, 0x0a1715, 0x2d5a52, 0x9fd0b4, 0xc9e3b0, 0x9be36b, true, true, false),
		/** Any activity or idle: warm dusk over low hills and a lodge path. */
		DUSK(0x1b1626, 0x5b3b4a, 0xd08a55, 0x2a2230, 0x1d1a1c, 0x141214, 0x4a3a40, 0xe7b07a, 0xf6d9a0, 0xf3c46a, false, true, false),
		/** Signed out: still night, stars, no water motion and no lantern. */
		NIGHT(0x05070d, 0x121a2c, 0x26324a, 0x0c111b, 0x0a0d12, 0x07090d, 0x18233a, 0x8fa6c8, 0xc9d6ee, 0x8fa6c8, false, false, true);

		final Color skyTop, skyMid, horizon, ridge, bank, ground, water, waterLit, moon, mote;
		final boolean swamp, lantern, stars;

		/** The painted lantern's flame for this biome (null: none). */
		public Point2D.Float lanternFlame(int w, int tabletTop) { return lantern ? Landscape.lanternFlame(w, tabletTop) : null; }

		Biome(int skyTop, int skyMid, int horizon, int ridge, int bank, int ground, int water, int waterLit, int moon, int mote,
				boolean swamp, boolean lantern, boolean stars) {
			this.skyTop = new Color(skyTop); this.skyMid = new Color(skyMid); this.horizon = new Color(horizon);
			this.ridge = new Color(ridge); this.bank = new Color(bank); this.ground = new Color(ground);
			this.water = new Color(water); this.waterLit = new Color(waterLit); this.moon = new Color(moon); this.mote = new Color(mote);
			this.swamp = swamp; this.lantern = lantern; this.stars = stars;
		}
	}

	private Landscape() { }

	public static int waterline(int hero) { return Math.round(hero * 0.58f); }

	/** Where the actor (portrait) stands: right third, feet in the water. {x, baseline, maxW, maxH}. */
	public static int[] actorBox(int w, int hero) {
		int maxH = hero - 8, maxW = Math.min(118, Math.round(w * 0.52f));
		return new int[] {w - maxW - 4, hero - 14, maxW, maxH};
	}

	// ------------------------------------------------------------------ static layers

	/**
	 * Sky, ridge, props, water and ground for a {@code w x h} logical page at device {@code scale}. Returns an opaque
	 * image in device pixels. {@code cancelled} is polled between layers.
	 */
	public static BufferedImage compose(Biome b, int w, int h, int hero, double scale, BooleanSupplier cancelled) {
		int dw = Math.max(1, (int) Math.ceil(w * scale)), dh = Math.max(1, (int) Math.ceil(h * scale));
		BufferedImage img = new BufferedImage(dw, dh, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = Materials.smooth(img.createGraphics());
		g.scale(scale, scale);
		int wl = waterline(hero);
		sky(g, b, w, wl);
		if (cancelled.getAsBoolean()) { g.dispose(); return null; }
		ridge(g, b, w, wl);
		props(g, b, w, wl, hero);
		water(g, b, w, wl, hero);
		if (cancelled.getAsBoolean()) { g.dispose(); return null; }
		ground(g, b, w, h, hero);
		vignette(g, w, h, hero);
		g.dispose();
		return img;
	}

	private static void sky(Graphics2D g, Biome b, int w, int wl) {
		g.setPaint(new LinearGradientPaint(0, 0, 0, wl, new float[] {0f, 0.6f, 1f}, new Color[] {b.skyTop, b.skyMid, b.horizon}));
		g.fillRect(0, 0, w, wl + 1);
		// moon or low sun behind thin cloud, upper left so it never sits behind the actor's head
		float mx = w * 0.24f, my = wl * 0.30f;
		g.setPaint(new RadialGradientPaint(new Point2D.Float(mx, my), wl * 1.1f, new float[] {0f, 0.18f, 1f},
			new Color[] {Materials.alpha(b.moon, 0.50f), Materials.alpha(b.moon, 0.14f), Materials.alpha(b.moon, 0f)}));
		g.fillRect(0, 0, w, wl + 1);
		if (b != Biome.DUSK) {
			g.setPaint(new RadialGradientPaint(new Point2D.Float(mx - 2, my - 2), 9, new float[] {0f, 1f},
				new Color[] {Materials.alpha(Materials.mix(b.moon, Color.WHITE, 0.6f), 0.97f), Materials.alpha(b.moon, 0.9f)}));
			g.fill(new Ellipse2D.Float(mx - 7, my - 7, 14, 14));
			g.setColor(Materials.alpha(Materials.mix(b.moon, b.skyMid, 0.7f), 0.30f)); // faint maria
			g.fill(new Ellipse2D.Float(mx - 3, my - 3, 5, 4));
			g.fill(new Ellipse2D.Float(mx + 1, my + 1, 3, 3));
		} else {
			g.setColor(Materials.alpha(b.moon, 0.85f));
			g.fill(new Ellipse2D.Float(mx - 9, wl - 18, 18, 18));
		}
		// cloud bands
		long s = 11;
		for (int i = 0; i < 5; i++) {
			s = s * 6364136223846793005L + 1442695040888963407L;
			float y = wl * (0.18f + 0.13f * i), x = (s >>> 40) % Math.max(1, w) - w * 0.3f;
			g.setColor(Materials.alpha(Materials.mix(b.moon, b.skyMid, 0.18f), 0.05f + 0.02f * (i % 2)));
			g.fill(new RoundRectangle2D.Float(x, y, w * 0.8f, 3 + i % 2, 3, 3));
		}
		if (b.stars) {
			for (int i = 0; i < 46; i++) {
				s = s * 6364136223846793005L + 1442695040888963407L;
				float x = (s >>> 33) % Math.max(1, w), y = ((s >>> 13) & 1023) / 1023f * wl * 0.85f;
				int a = 60 + (int) ((s >>> 50) & 127);
				g.setColor(new Color(220, 228, 255, a));
				g.fill(new Rectangle2D.Float(x, y, (i % 7 == 0) ? 1.6f : 1f, (i % 7 == 0) ? 1.6f : 1f));
			}
		}
	}

	private static float wave(float x, float seed) {
		return (float) (Math.sin(x * 0.045 + seed) * 0.5 + Math.sin(x * 0.11 + seed * 2.1) * 0.3 + Math.sin(x * 0.27 + seed * 0.7) * 0.2);
	}

	private static void ridge(Graphics2D g, Biome b, int w, int wl) {
		// far ridge, hazed towards the horizon colour
		Path2D far = new Path2D.Float();
		far.moveTo(0, wl);
		for (int x = 0; x <= w; x += 3) far.lineTo(x, wl - 16 - 7 * wave(x, 1.3f));
		far.lineTo(w, wl);
		far.closePath();
		g.setColor(Materials.mix(b.ridge, b.horizon, 0.55f));
		g.fill(far);
		// near ridge
		Path2D near = new Path2D.Float();
		near.moveTo(0, wl);
		for (int x = 0; x <= w; x += 2) near.lineTo(x, wl - 7 - 6 * wave(x + 40, 4.1f) - (x < w * 0.35f ? 4 : 0));
		near.lineTo(w, wl);
		near.closePath();
		g.setColor(b.ridge);
		g.fill(near);
		// mist sitting on the water
		g.setPaint(new GradientPaint(0, wl - 10, Materials.alpha(b.horizon, 0f), 0, wl + 2, Materials.alpha(b.horizon, 0.35f)));
		g.fillRect(0, wl - 10, w, 12);
	}

	private static void props(Graphics2D g, Biome b, int w, int wl, int hero) {
		if (b == Biome.ZUL_ANDRA) {
			// the shrine island, centre-right: a low rock shelf with broken pillars and a fallen lintel. An actor from
			// the game cache stands in front of it; without one the ruins alone hold the right of the frame.
			float ix = w * 0.46f, iw = w * 0.50f;
			Path2D island = new Path2D.Float();
			island.moveTo(ix, wl + 1);
			island.curveTo(ix + iw * 0.10f, wl - 6, ix + iw * 0.30f, wl - 7, ix + iw * 0.55f, wl - 6);
			island.curveTo(ix + iw * 0.80f, wl - 5, ix + iw * 0.95f, wl - 3, ix + iw, wl + 1);
			island.closePath();
			g.setColor(Materials.mix(b.ridge, Color.BLACK, 0.35f));
			g.fill(island);
			pillar(g, b, ix + iw * 0.14f, wl - 5, 6, 27, 0.2f);
			pillar(g, b, ix + iw * 0.36f, wl - 6, 7, 38, 0.6f);
			pillar(g, b, ix + iw * 0.70f, wl - 5, 6, 22, 0.9f);
			g.setColor(Materials.mix(b.ridge, b.horizon, 0.18f));
			g.fill(new Rectangle2D.Float(ix + iw * 0.12f, wl - 34, iw * 0.30f, 4)); // lintel resting on two pillars
			g.setColor(Materials.alpha(b.moon, 0.18f));
			g.fill(new Rectangle2D.Float(ix + iw * 0.12f, wl - 34, iw * 0.30f, 1));
			// venom clouds drifting low on the water in front of the shrine (the encounter's own hazard, kept faint)
			for (int i = 0; i < 3; i++) {
				float cx = ix + iw * (0.30f + i * 0.24f), cy = wl + 6 + (i % 2) * 5;
				g.setPaint(new RadialGradientPaint(new Point2D.Float(cx, cy), 13 + i * 2, new float[] {0f, 1f},
					new Color[] {new Color(120, 190, 60, 46), new Color(120, 190, 60, 0)}));
				g.fill(new Ellipse2D.Float(cx - 16 - i * 2, cy - 7, 32 + i * 4, 14));
			}
			// dead tree on the far left bank, small and behind the title's line of sight
			g.setColor(Materials.mix(b.ridge, Color.BLACK, 0.5f));
			g.setStroke(new BasicStroke(1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			float tx = w * 0.06f;
			Path2D tree = new Path2D.Float();
			tree.moveTo(tx, wl - 2); tree.lineTo(tx + 1, wl - 18); tree.lineTo(tx - 4, wl - 24);
			tree.moveTo(tx + 1, wl - 14); tree.lineTo(tx + 6, wl - 21);
			g.draw(tree);
		} else if (b == Biome.DUSK) {
			// pines along the ridge and a lodge with one warm window, right of centre
			for (int i = 0; i < 7; i++) pine(g, Materials.mix(b.ridge, b.horizon, 0.15f + 0.05f * (i % 3)), w * (0.04f + i * 0.06f), wl + 1, 8 + (i * 7) % 8);
			float lx = w * 0.70f, ly = wl - 2;
			g.setColor(Materials.mix(b.ridge, Color.BLACK, 0.35f));
			Path2D lodge = new Path2D.Float();
			lodge.moveTo(lx - 3, ly - 12); lodge.lineTo(lx + 12, ly - 22); lodge.lineTo(lx + 27, ly - 12); lodge.closePath();
			g.fill(lodge);
			g.fill(new Rectangle2D.Float(lx, ly - 12, 24, 12));
			g.fill(new Rectangle2D.Float(lx + 17, ly - 24, 3, 7)); // chimney
			g.setColor(new Color(0xffc56a));
			g.fill(new Rectangle2D.Float(lx + 9, ly - 9, 5, 4));
			g.setPaint(new RadialGradientPaint(new Point2D.Float(lx + 11.5f, ly - 7), 14, new float[] {0f, 1f},
				new Color[] {new Color(255, 190, 100, 70), new Color(255, 190, 100, 0)}));
			g.fill(new Ellipse2D.Float(lx - 3, ly - 21, 29, 29));
			for (int i = 0; i < 3; i++) pine(g, Materials.mix(b.ridge, Color.BLACK, 0.25f), w * (0.86f + i * 0.055f), wl + 2, 13 + (i * 5) % 9);
		} else {
			for (int i = 0; i < 7; i++) pine(g, Materials.mix(b.ridge, Color.BLACK, 0.2f), w * (0.05f + i * 0.13f), wl + 1, 8 + (i * 5) % 8);
		}
	}

	private static void pillar(Graphics2D g, Biome b, float x, float base, float width, float height, float broken) {
		Color stone = Materials.mix(b.ridge, b.horizon, 0.3f);
		g.setColor(stone);
		Path2D p = new Path2D.Float();
		p.moveTo(x, base); p.lineTo(x, base - height); p.lineTo(x + width * 0.4f, base - height - 2 + broken * 4);
		p.lineTo(x + width * 0.7f, base - height + 1); p.lineTo(x + width, base - height + broken * 3); p.lineTo(x + width, base);
		p.closePath();
		g.fill(p);
		g.setColor(Materials.alpha(b.moon, 0.10f));
		g.fill(new Rectangle2D.Float(x, base - height + 2, 1.2f, height - 2));
		g.setColor(Materials.mix(stone, b.horizon, 0.6f));
		g.fill(new Rectangle2D.Float(x - 1, base - 3, width + 2, 3));
	}

	private static void pine(Graphics2D g, Color c, float x, float base, float h) {
		g.setColor(c);
		Path2D p = new Path2D.Float();
		p.moveTo(x, base - h); p.lineTo(x + h * 0.32f, base); p.lineTo(x - h * 0.32f, base); p.closePath();
		g.fill(p);
	}

	private static void water(Graphics2D g, Biome b, int w, int wl, int hero) {
		int bottom = hero + 26;
		g.setPaint(new LinearGradientPaint(0, wl, 0, bottom, new float[] {0f, 0.35f, 1f},
			new Color[] {Materials.mix(b.water, b.horizon, 0.55f), b.water, Materials.mix(b.water, Color.BLACK, 0.55f)}));
		g.fillRect(0, wl, w, bottom - wl);
		// reflected ridge, broken into bands
		for (int y = wl + 1; y < wl + 14; y += 2) {
			g.setColor(Materials.alpha(b.ridge, 0.35f - (y - wl) * 0.02f));
			float off = (float) Math.sin(y * 1.7) * 2;
			for (int x = 0; x < w; x += 7) {
				float len = 4 + (float) (Math.sin(x * 0.3 + y) + 1) * 2;
				g.fill(new Rectangle2D.Float(x + off, y, len, 1));
			}
		}
		// moon path on the water (dusk: low sun streak)
		float mx = w * 0.24f;
		for (int y = wl + 2, i = 0; y < bottom - 6; y += 3, i++) {
			float spread = 3 + (y - wl) * 0.35f;
			float a = Math.max(0, 0.30f - (y - wl) / (float) (bottom - wl) * 0.3f);
			g.setColor(Materials.alpha(b.waterLit, a));
			g.fill(new Rectangle2D.Float(mx - spread / 2 + (i % 3 - 1) * 1.5f, y, spread * (0.6f + (i % 2) * 0.4f), 1));
		}
		// still water lines
		g.setColor(Materials.alpha(b.waterLit, 0.08f));
		for (int y = wl + 5; y < bottom; y += 6) g.fill(new Rectangle2D.Float(0, y, w, 1));
		if (b.swamp) {
			// lily pads and duckweed along the near-left margin
			for (int i = 0; i < 6; i++) {
				float x = 4 + i * 13 + (i % 2) * 4, y = hero - 22 + (i % 3) * 5;
				g.setColor(new Color(0x2f4f2a));
				g.fill(new Ellipse2D.Float(x, y, 9 - i % 3, 3));
				g.setColor(new Color(0x4b7a3a));
				g.fill(new Ellipse2D.Float(x + 1, y, 6 - i % 3, 1.5f));
			}
		}
		// the near shore where water meets the ground (the tablet will sit into this)
		g.setPaint(new GradientPaint(0, hero - 8, Materials.alpha(b.bank, 0f), 0, bottom, b.bank));
		g.fillRect(0, hero - 8, w, bottom - hero + 8);
	}

	private static void ground(Graphics2D g, Biome b, int w, int h, int hero) {
		int top = hero + 26;
		if (h <= top) return;
		g.drawImage(Materials.grain(w, h - top, b.ordinal() + 31L, b.ground, 5, 0.004f), 0, top, null);
		g.setPaint(new GradientPaint(0, top - 2, b.bank, 0, top + 60, Materials.alpha(b.ground, 0f)));
		g.fillRect(0, top - 2, w, 62);
		// roots and stones in the bank, low contrast so the tablet stays the subject
		long s = 97 + b.ordinal();
		for (int i = 0; i < 18; i++) {
			s = s * 6364136223846793005L + 1442695040888963407L;
			float x = (s >>> 33) % Math.max(1, w), y = top + ((s >>> 13) & 1023) / 1023f * (h - top);
			g.setColor(new Color(255, 245, 220, 6 + (int) ((s >>> 50) & 7)));
			g.fill(new Ellipse2D.Float(x, y, 6 + i % 5, 2 + i % 3));
		}
		g.setPaint(new GradientPaint(0, h - 80, Materials.alpha(Color.BLACK, 0f), 0, h, Materials.alpha(Color.BLACK, 0.55f)));
		g.fillRect(0, Math.max(top, h - 80), w, Math.min(80, h - top));
	}

	private static void vignette(Graphics2D g, int w, int h, int hero) {
		g.setPaint(new GradientPaint(0, 0, new Color(0, 0, 0, 70), 14, 0, new Color(0, 0, 0, 0)));
		g.fillRect(0, 0, 14, h);
		g.setPaint(new GradientPaint(w - 14, 0, new Color(0, 0, 0, 0), w, 0, new Color(0, 0, 0, 90)));
		g.fillRect(w - 14, 0, 14, h);
		g.setPaint(new GradientPaint(0, 0, new Color(0, 0, 0, 90), 0, 18, new Color(0, 0, 0, 0)));
		g.fillRect(0, 0, w, 18);
	}

	// ------------------------------------------------------------------ foreground

	/**
	 * Occluders that sit in front of the ledger's top corners: reeds at the left, a mossy stone (and the lantern, where
	 * the biome carries one) at the right. Transparent ARGB, {@code w x (hero + 30)} logical at device scale.
	 * {@code tabletTop} is where the tablet begins; the occluders overlap it by a few pixels only, never its text.
	 */
	public static BufferedImage foreground(Biome b, int w, int hero, int tabletTop, double scale) {
		int fh = tabletTop + 22;
		BufferedImage img = new BufferedImage(Math.max(1, (int) Math.ceil(w * scale)), Math.max(1, (int) Math.ceil(fh * scale)), BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = Materials.smooth(img.createGraphics());
		g.scale(scale, scale);
		Color reedDark = b == Biome.NIGHT ? new Color(0x0b1016) : Materials.mix(b.bank, Color.BLACK, 0.45f);
		Color reedLit = b == Biome.DUSK ? new Color(0x6b5a3c) : b == Biome.NIGHT ? new Color(0x1c2636) : new Color(0x3c5a35);
		// reeds: a tall clump hugging the left edge (left of every text column) and short ones along the tablet's lip
		g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		for (int i = 0; i < 12; i++) {
			boolean tall = i < 5;
			float x = tall ? 0.5f + i * 1.7f : 8 + (i - 5) * 3.1f + (i % 2);
			float base = tabletTop + 14, top = tall ? tabletTop - 26 - (i * 9) % 22 : tabletTop - 3 - (i * 5) % 7;
			float lean = tall ? (i % 3) * 1.3f : (i % 4 - 1.5f) * 1.6f;
			GeneralPath r = new GeneralPath();
			r.moveTo(x, base);
			r.quadTo(x + lean * 0.3f, (base + top) / 2, x + lean, top);
			g.setColor(i % 3 == 0 ? reedLit : reedDark);
			g.draw(r);
			if (tall && i % 2 == 1 && b != Biome.NIGHT) { // a bulrush head
				g.setColor(b == Biome.DUSK ? new Color(0x5a3a22) : new Color(0x3a2a1a));
				g.fill(new RoundRectangle2D.Float(x + lean - 1.6f, top + 2, 3.2f, 8, 3, 3));
			}
		}
		// right: a low mossy stone the tablet corner tucks behind
		float sx = w - 34, sy = tabletTop - 6;
		g.setColor(new Color(0, 0, 0, 120));
		g.fill(new Ellipse2D.Float(sx - 2, sy + 12, 40, 10));
		Path2D stone = new Path2D.Float();
		stone.moveTo(sx, sy + 18); stone.curveTo(sx + 2, sy + 3, sx + 14, sy - 2, sx + 24, sy + 2);
		stone.curveTo(sx + 32, sy + 5, sx + 37, sy + 12, sx + 36, sy + 20); stone.closePath();
		Color rock = b == Biome.NIGHT ? new Color(0x151b26) : Materials.mix(b.bank, new Color(0x4a4a40), 0.5f);
		g.setPaint(new GradientPaint(sx, sy, Materials.mix(rock, Color.WHITE, 0.82f), sx, sy + 20, Materials.mix(rock, Color.BLACK, 0.6f)));
		g.fill(stone);
		if (b != Biome.NIGHT) {
			g.setColor(new Color(b == Biome.DUSK ? 0x5c6b34 : 0x47703a));
			g.fill(new Ellipse2D.Float(sx + 6, sy + 1, 18, 5));
			g.setColor(new Color(b == Biome.DUSK ? 0x7a8a44 : 0x5f8f48));
			g.fill(new Ellipse2D.Float(sx + 9, sy + 1, 9, 2.5f));
		}
		if (b.lantern) lanternPost(g, w - 9, sy - 30);
		g.dispose();
		return img;
	}

	private static void lanternPost(Graphics2D g, float x, float y) {
		g.setColor(new Color(0x231a12));
		g.fill(new Rectangle2D.Float(x, y + 6, 2.2f, 34));
		g.fill(new Rectangle2D.Float(x - 5, y + 6, 8, 1.6f));
		g.setColor(new Color(0x2c2116));
		g.fill(new RoundRectangle2D.Float(x - 8, y + 7, 7, 10, 2, 2));
		g.setColor(new Color(0xffcf7a));
		g.fill(new RoundRectangle2D.Float(x - 6.8f, y + 9, 4.6f, 6, 1.5f, 1.5f));
	}

	/** Lantern flame centre, for the animated glow: matches {@link #lanternPost}. */
	public static Point2D.Float lanternFlame(int w, int tabletTop) {
		return new Point2D.Float(w - 9 - 4.5f, tabletTop - 6 - 30 + 12);
	}

	// ------------------------------------------------------------------ motion

	/** Cached stamps for the animated pass (one per biome and device scale). */
	public static final class Stamps {
		final BufferedImage glow, fog;
		final Biome biome;
		final int fogWidth;

		Stamps(Biome b, int w, int wl, double scale) {
			biome = b;
			glow = radial(new Color(255, 196, 110), 22, scale);
			fogWidth = w * 2;
			fog = fogStrip(b, fogWidth, 16, scale);
		}
	}

	public static Stamps stamps(Biome b, int w, int hero, double scale) { return new Stamps(b, w, waterline(hero), scale); }

	private static BufferedImage radial(Color c, int r, double scale) {
		int d = (int) Math.ceil(2 * r * scale);
		BufferedImage img = new BufferedImage(d, d, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		g.setPaint(new RadialGradientPaint(new Point2D.Float(d / 2f, d / 2f), d / 2f, new float[] {0f, 0.35f, 1f},
			new Color[] {Materials.alpha(c, 0.55f), Materials.alpha(c, 0.18f), Materials.alpha(c, 0f)}));
		g.fillRect(0, 0, d, d);
		g.dispose();
		return img;
	}

	private static BufferedImage fogStrip(Biome b, int w, int h, double scale) {
		BufferedImage img = new BufferedImage((int) Math.ceil(w * scale), (int) Math.ceil(h * scale), BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = Materials.smooth(img.createGraphics());
		g.scale(scale, scale);
		Color c = Materials.mix(b.horizon, b.moon, 0.7f);
		long s = 5;
		for (int i = 0; i < 16; i++) {
			s = s * 6364136223846793005L + 1442695040888963407L;
			float x = (s >>> 33) % Math.max(1, w), y = 3 + ((s >>> 13) & 7);
			float len = 30 + (s >>> 55) % 40;
			g.setPaint(new GradientPaint(x, 0, Materials.alpha(c, 0f), x + len / 2, 0, Materials.alpha(c, 0.10f), true));
			g.fill(new RoundRectangle2D.Float(x, y, len, 3 + i % 3, 4, 4));
			if (x + len > w) g.fill(new RoundRectangle2D.Float(x - w, y, len, 3 + i % 3, 4, 4));
		}
		g.dispose();
		return img;
	}

	/**
	 * The moving parts for time {@code t} (seconds; 0 is the still frame): mist drifting along the waterline, light
	 * catching the water around the actor's base, slow motes, and the lantern's breath. Draws only within
	 * {@link #animatedBand}. {@code actorBase} is the waterline x-range under the actor (or null).
	 */
	public static void animate(Graphics2D g0, Stamps st, int w, int hero, int tabletTop, double t, float[] actorBase) {
		animate(g0, st, w, hero, tabletTop, t, actorBase, st.biome.lantern ? lanternFlame(w, tabletTop) : null, waterline(hero));
	}

	/** As {@link #animate}, with the lamp's flame at {@code lantern} (null: none) and the water surface at {@code wl}. */
	public static void animate(Graphics2D g0, Stamps st, int w, int hero, int tabletTop, double t, float[] actorBase, Point2D.Float lantern, int wl) {
		Biome b = st.biome;
		if (b == Biome.NIGHT) return;
		Graphics2D g = (Graphics2D) g0.create();
		g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
		// mist: 3 px/s drift
		double sx = g.getTransform().getScaleX();
		float off = (float) ((t * 3) % st.fogWidth);
		AffineTransform at = g.getTransform();
		g.translate(-off, wl - 9);
		g.scale(1 / sx, 1 / sx);
		g.drawImage(st.fog, 0, 0, null);
		g.drawImage(st.fog, (int) Math.round(st.fogWidth * sx), 0, null);
		g.setTransform(at);
		// ripples around the actor's base (concentric, expanding, fading)
		if (actorBase != null) {
			float cx = (actorBase[0] + actorBase[1]) / 2, half = (actorBase[1] - actorBase[0]) / 2;
			for (int i = 0; i < 3; i++) {
				double p = ((t / 3.2) + i / 3.0) % 1.0;
				float rx = (float) (half * (0.7 + 0.9 * p)), ry = rx * 0.16f;
				g.setColor(Materials.alpha(b.waterLit, (float) (0.32 * (1 - p))));
				g.setStroke(new BasicStroke(1f));
				g.draw(new Ellipse2D.Float(cx - rx, actorBase[2] - ry, 2 * rx, 2 * ry));
			}
		}
		// glints travelling along the moon path
		for (int i = 0; i < 4; i++) {
			double p = ((t * 0.18) + i * 0.27) % 1.0;
			float y = wl + 4 + i * 7, x = (float) (w * 0.21 - 10 + Math.sin(t * 0.9 + i * 1.7) * 6);
			g.setColor(Materials.alpha(b.waterLit, (float) (0.35 * Math.sin(Math.PI * p))));
			g.fill(new Rectangle2D.Float(x, y, 6 + i % 2 * 3, 1));
		}
		// motes: slow, few, never over the title
		for (int i = 0; i < 6; i++) {
			double ph = (t * (0.05 + i * 0.011) + i * 0.173) % 1.0;
			float x = (float) (w * (0.40 + 0.1 * i) % w + Math.sin(t * 0.7 + i) * 5);
			float y = (float) (wl - 6 - ph * (wl * 0.55));
			float a = (float) (Math.sin(Math.PI * ph) * (0.55 + 0.3 * Math.sin(t * 3 + i)));
			g.setColor(Materials.alpha(b.mote, Math.max(0, a) * 0.5f));
			g.fill(new Ellipse2D.Float(x - 2, y - 2, 4, 4));
			g.setColor(Materials.alpha(Materials.mix(b.mote, Color.WHITE, 0.5f), Math.max(0, a)));
			g.fill(new Ellipse2D.Float(x - 0.7f, y - 0.7f, 1.4f, 1.4f));
		}
		if (lantern != null) {
			Point2D.Float f = lantern;
			float breath = (float) (0.75 + 0.15 * Math.sin(t * 2.3) + 0.08 * Math.sin(t * 7.1));
			g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.min(1f, breath)));
			int r = st.glow.getWidth();
			AffineTransform at2 = g.getTransform();
			g.translate(f.x, f.y);
			g.scale(1 / sx, 1 / sx);
			g.drawImage(st.glow, -r / 2, -r / 2, null);
			g.setTransform(at2);
		}
		g.dispose();
	}

	/** The rectangle {@link #animate} may touch, for localized repaints. */
	public static java.awt.Rectangle animatedBand(int w, int hero, int tabletTop, Biome b) {
		if (b == Biome.NIGHT) return new java.awt.Rectangle();
		int wl = waterline(hero);
		int top = Math.max(0, (int) (wl - wl * 0.6f) - 4);
		int bottom = b.lantern ? tabletTop + 2 : hero;
		return new java.awt.Rectangle(0, top, w, bottom - top);
	}
}
