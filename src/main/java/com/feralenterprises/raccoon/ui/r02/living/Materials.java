package com.feralenterprises.raccoon.ui.r02.living;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;

/**
 * Shared Living Gielinor materials: one palette, procedural grain and the carved-slate, brass and incised-line
 * vocabulary every panel can reuse (lodge, armory, trophy hall, treasury, journal, sanctuary). Everything here is
 * original Java2D; no raster is bundled. Rasters are produced once per size and device scale and kept in a bounded
 * cache, so painting a frame is a handful of image copies.
 */
public final class Materials {
	private Materials() { }

	// ------------------------------------------------------------------ palette

	/** Text on slate: parchment cream (values), warm grey (labels), dim (fine print). */
	public static final Color CREAM = new Color(0xeadfbf), LABEL = new Color(0xb3ab90), DIM = new Color(0x8a8571);
	/** Brass ornament: shadow, body and lit edge. */
	public static final Color BRASS_DARK = new Color(0x6b5126), BRASS = new Color(0xb08d4e), BRASS_LIT = new Color(0xe7c983);
	/** Slate body, its lit lip and the deep cut. */
	public static final Color SLATE = new Color(0x1e201c), SLATE_LIT = new Color(0x2d2f29), SLATE_LIP = new Color(0x77735c), CUT = new Color(0x0b0c0a);
	/** Progress: verified green, completed gold, paused ash. */
	public static final Color PROGRESS = new Color(0x86b04c), COMPLETE = new Color(0xe8c46a), PAUSED = new Color(0x7c7b6c);
	/** Status dots: active, waiting, unavailable. */
	public static final Color LIVE = new Color(0xa9ca7c), WAITING = new Color(0xd4b66d), OFF = new Color(0x9a9b95);

	public static Color alpha(Color c, float a) {
		return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, Math.min(255, Math.round(255 * a))));
	}

	public static Color mix(Color a, Color b, float wa) {
		float wb = 1 - wa;
		return new Color(Math.round(a.getRed() * wa + b.getRed() * wb), Math.round(a.getGreen() * wa + b.getGreen() * wb),
			Math.round(a.getBlue() * wa + b.getBlue() * wb), Math.round(a.getAlpha() * wa + b.getAlpha() * wb));
	}

	public static Graphics2D smooth(Graphics2D g) {
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		return g;
	}

	// ------------------------------------------------------------------ grain

	private static final LayerCache GRAIN = new LayerCache(600_000);

	/**
	 * Opaque value-noise grain: {@code base} colour with luminance variation of {@code spread} and sparse light
	 * speckle (stone mica). Deterministic per seed, so every panel's slate matches. Cached.
	 */
	public static BufferedImage grain(int w, int h, long seed, Color base, int spread, float speckle) {
		w = Math.max(1, w);
		h = Math.max(1, h);
		String key = w + "x" + h + "/" + seed + "/" + base.getRGB() + "/" + spread + "/" + speckle;
		BufferedImage have = GRAIN.get(key);
		if (have != null) return have;
		BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		int[] px = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
		long s = seed * 0x9E3779B97F4A7C15L + 1;
		// two octaves of value noise on 9 px and 3 px lattices, plus per-pixel dither
		float[][] coarse = lattice(w / 9 + 2, h / 9 + 2, s), fine = lattice(w / 3 + 2, h / 3 + 2, s ^ 0x5DEECE66DL);
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				float n = 0.62f * sample(coarse, x / 9f, y / 9f) + 0.38f * sample(fine, x / 3f, y / 3f) - 0.5f;
				s = s * 6364136223846793005L + 1442695040888963407L;
				float d = ((s >>> 40) & 255) / 255f - 0.5f;
				int delta = Math.round(n * spread * 2 + d * spread * 0.5f);
				if (speckle > 0 && ((s >>> 20) & 1023) < speckle * 1024) delta += spread * 2;
				px[y * w + x] = 0xff000000 | clamp(base.getRed() + delta) << 16 | clamp(base.getGreen() + delta) << 8 | clamp(base.getBlue() + delta);
			}
		}
		GRAIN.put(key, img);
		return img;
	}

	private static float[][] lattice(int w, int h, long seed) {
		float[][] g = new float[h][w];
		long s = seed;
		for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
			s = s * 6364136223846793005L + 1442695040888963407L;
			g[y][x] = ((s >>> 33) & 0xffff) / 65535f;
		}
		return g;
	}

	private static float sample(float[][] g, float x, float y) {
		int x0 = (int) x, y0 = (int) y;
		float fx = x - x0, fy = y - y0;
		fx = fx * fx * (3 - 2 * fx);
		fy = fy * fy * (3 - 2 * fy);
		float a = g[y0][x0], b = g[y0][x0 + 1], c = g[y0 + 1][x0], d = g[y0 + 1][x0 + 1];
		return (a + (b - a) * fx) * (1 - fy) + (c + (d - c) * fx) * fy;
	}

	private static int clamp(int v) { return v < 0 ? 0 : v > 255 ? 255 : v; }

	// ------------------------------------------------------------------ carved slate tablet

	/**
	 * The ledger tablet: a slab of dark slate set into the ground. Lit top lip, chamfered sides, a soft inner shadow
	 * under the lip and brass studs at the lip corners. {@code topFade} px at the top let the scene behind show through
	 * the upper edge of the stone (the tablet rises out of the water rather than sitting on it). Paint at device scale;
	 * cache the result.
	 */
	public static void tablet(Graphics2D g0, int w, int h, int topFade) {
		Graphics2D g = smooth((Graphics2D) g0.create());
		float r = 7;
		RoundRectangle2D body = new RoundRectangle2D.Float(0.5f, 0.5f, w - 1, h - 1, r, r);
		// cast shadow into the ground behind the slab
		for (int i = 4; i >= 1; i--) {
			g.setColor(new Color(0, 0, 0, 22));
			g.fill(new RoundRectangle2D.Float(-i * 0.5f, i, w + i, h, r + i, r + i));
		}
		g.setClip(body);
		BufferedImage tile = grain(w, 160, 71, SLATE, 7, 0.006f);
		for (int y = 0; y < h; y += 160) g.drawImage(tile, 0, y, null);
		g.setPaint(new GradientPaint(0, 0, alpha(SLATE_LIT, 0.55f), 0, h, alpha(CUT, 0.35f)));
		g.fillRect(0, 0, w, h);
		// faint strata: long horizontal veins in the stone
		g.setStroke(new BasicStroke(1f));
		for (int i = 0, y = 23; y < h - 6; y += 37 + (i * 13) % 17, i++) {
			g.setColor(new Color(255, 250, 230, 7));
			Path2D vein = new Path2D.Float();
			vein.moveTo(-2, y);
			vein.curveTo(w * 0.3, y + 3 + i % 3, w * 0.6, y - 2, w + 2, y + 1 + i % 2);
			g.draw(vein);
		}
		// side chamfers: lit left, shaded right
		g.setPaint(new GradientPaint(0, 0, new Color(255, 245, 220, 26), 6, 0, new Color(255, 245, 220, 0)));
		g.fillRect(0, 0, 6, h);
		g.setPaint(new GradientPaint(w - 7, 0, new Color(0, 0, 0, 0), w, 0, new Color(0, 0, 0, 90)));
		g.fillRect(w - 7, 0, 7, h);
		// lip: a lit edge and the shadow it throws on the face below
		g.setPaint(new GradientPaint(0, 0, alpha(SLATE_LIP, 0.95f), 0, 3, alpha(SLATE_LIP, 0f)));
		g.fillRect(0, 0, w, 3);
		g.setPaint(new GradientPaint(0, 3, new Color(0, 0, 0, 110), 0, 11, new Color(0, 0, 0, 0)));
		g.fillRect(0, 3, w, 8);
		g.setPaint(new GradientPaint(0, h - 10, new Color(0, 0, 0, 0), 0, h, new Color(0, 0, 0, 120)));
		g.fillRect(0, h - 10, w, 10);
		if (topFade > 0) {
			// erase the top of the slab towards transparent so the waterline reads through it
			g.setComposite(AlphaComposite.DstIn);
			g.setPaint(new GradientPaint(0, 0, new Color(0, 0, 0, 120), 0, topFade, new Color(0, 0, 0, 255)));
			g.fillRect(0, 0, w, topFade);
			g.setComposite(AlphaComposite.SrcOver);
		}
		g.setClip(null);
		g.setColor(new Color(0, 0, 0, 170));
		g.draw(body);
		g.setColor(new Color(255, 240, 200, 26));
		g.draw(new RoundRectangle2D.Float(1.5f, 1.5f, w - 3, h - 3, r - 1, r - 1));
		rivet(g, 7, 7, 2.6f);
		rivet(g, w - 8, 7, 2.6f);
		g.dispose();
	}

	// ------------------------------------------------------------------ the game's own interface stone

	/** Interface sprites of the classic stone frame (corners, edges, T-joints) and the stone label tab. */
	public static final int FRAME_TL = 824, FRAME_TR = 825, FRAME_BL = 826, FRAME_BR = 827, EDGE_L = 821, EDGE_T = 822, EDGE_R = 823,
		EDGE_B = 828, TEE_L = 829, TEE_R = 830, TAB = 812;
	public static final int FRAME = 7;
	/** The game's interface title orange and value yellow. */
	public static final Color OSRS_ORANGE = new Color(0xff981f), OSRS_YELLOW = new Color(0xffff00);

	/** True when every frame piece has been delivered by the game cache. */
	public static boolean framed(java.util.function.IntFunction<BufferedImage> s) {
		if (s == null) return false;
		for (int id : new int[] {FRAME_TL, FRAME_TR, FRAME_BL, FRAME_BR, EDGE_L, EDGE_T, EDGE_R, EDGE_B}) if (s.apply(id) == null) return false;
		return true;
	}

	/**
	 * A plaque in the game's own stone interface frame: corner and edge sprites from the cache around a dark, slightly
	 * translucent slate field (the water behind shows faintly through), with an inner shadow under the frame. Paint at
	 * device scale and cache. Falls back to {@link #tablet} when the frame sprites are not available.
	 */
	public static void plaque(Graphics2D g0, int w, int h, java.util.function.IntFunction<BufferedImage> s) {
		if (!framed(s)) { tablet(g0, w, h, 0); return; }
		Graphics2D g = smooth((Graphics2D) g0.create());
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
		for (int i = 4; i >= 1; i--) { g.setColor(new Color(0, 0, 0, 26)); g.fill(new RoundRectangle2D.Float(-i * 0.5f, i + 1, w + i, h, 6, 6)); }
		int in = 3;
		g.setColor(new Color(22, 21, 18, 236));
		g.fillRect(in, in, w - 2 * in, h - 2 * in);
		BufferedImage tile = grain(Math.max(1, w - 2 * in), 120, 71, new Color(0x24231e), 6, 0.004f);
		Graphics2D t = (Graphics2D) g.create();
		t.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.55f));
		for (int y = in; y < h - in; y += 120) t.drawImage(tile, in, y, null);
		t.dispose();
		g.setPaint(new GradientPaint(0, FRAME, new Color(0, 0, 0, 120), 0, FRAME + 10, new Color(0, 0, 0, 0)));
		g.fillRect(in, FRAME, w - 2 * in, 10);
		g.setPaint(new GradientPaint(0, 0, new Color(255, 230, 170, 10), 0, h, new Color(0, 0, 0, 40)));
		g.fillRect(in, in, w - 2 * in, h - 2 * in);
		BufferedImage l = s.apply(EDGE_L), r = s.apply(EDGE_R), top = s.apply(EDGE_T), bot = s.apply(EDGE_B);
		for (int y = 0; y < h; y += l.getHeight()) { g.drawImage(l, 0, y, null); g.drawImage(r, w - r.getWidth(), y, null); }
		for (int x = 0; x < w; x += top.getWidth()) { g.drawImage(top, x, 0, null); g.drawImage(bot, x, h - bot.getHeight(), null); }
		BufferedImage tl = s.apply(FRAME_TL), tr = s.apply(FRAME_TR), bl = s.apply(FRAME_BL), br = s.apply(FRAME_BR);
		int cw = Math.min(tl.getWidth(), w / 2), ch = Math.min(tl.getHeight(), h / 2);
		g.drawImage(tl, 0, 0, cw, ch, 0, 0, cw, ch, null);
		g.drawImage(tr, w - cw, 0, w, ch, tr.getWidth() - cw, 0, tr.getWidth(), ch, null);
		g.drawImage(bl, 0, h - ch, cw, h, 0, bl.getHeight() - ch, cw, bl.getHeight(), null);
		g.drawImage(br, w - cw, h - ch, w, h, br.getWidth() - cw, br.getHeight() - ch, br.getWidth(), br.getHeight(), null);
		g.dispose();
	}

	/** A horizontal divider in the frame's own pieces: T-joints at the sides and the edge bar between. */
	public static void divider(Graphics2D g0, int w, int y, java.util.function.IntFunction<BufferedImage> s) {
		BufferedImage bar = s == null ? null : s.apply(EDGE_T), tl = s == null ? null : s.apply(TEE_L), tr = s == null ? null : s.apply(TEE_R);
		if (bar == null) { incisedRule(g0, 0, y, w, true); return; }
		Graphics2D g = (Graphics2D) g0.create();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
		int bh = Math.min(bar.getHeight(), 5);
		for (int x = 0; x < w; x += bar.getWidth()) g.drawImage(bar, x, y - bh / 2, Math.min(bar.getWidth(), w - x), bh, null);
		g.dispose();
	}

	/**
	 * The stone label tab (sprite 812) stretched to {@code w x h} by its end caps, with an optional native icon and the
	 * title in the game's interface orange. Falls back to engraved caps when the sprite is not available.
	 */
	public static void tab(Graphics2D g0, int x, int y, int w, int h, BufferedImage tab, BufferedImage icon, String title, java.awt.Font font) {
		Graphics2D g = smooth((Graphics2D) g0.create());
		if (tab != null) {
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			int cap = 6, tw = tab.getWidth(), th = tab.getHeight();
			g.drawImage(tab, x, y, x + cap, y + h, 0, 0, cap, th, null);
			g.drawImage(tab, x + cap, y, x + w - cap, y + h, cap, 0, tw - cap, th, null);
			g.drawImage(tab, x + w - cap, y, x + w, y + h, tw - cap, 0, tw, th, null);
			g.setColor(new Color(0, 0, 0, 70));
			g.fillRect(x + 3, y + 3, w - 6, h - 6);
		}
		int tx = x + 7;
		if (icon != null) {
			int ih = Math.min(h - 4, icon.getHeight()), iw = Math.round(icon.getWidth() * ih / (float) icon.getHeight());
			g.drawImage(icon, tx, y + (h - ih) / 2, iw, ih, null);
			tx += iw + 4;
		}
		g.setFont(font);
		FontMetrics fm = g.getFontMetrics();
		float base = y + (h + fm.getAscent() - fm.getDescent()) / 2f;
		g.setColor(Color.BLACK);
		g.drawString(title, tx + 1, base + 1);
		g.setColor(tab != null ? OSRS_ORANGE : BRASS_LIT);
		g.drawString(title, tx, base);
		g.dispose();
	}

	/** A domed brass stud with a specular point. */
	public static void rivet(Graphics2D g0, float cx, float cy, float r) {
		Graphics2D g = smooth((Graphics2D) g0.create());
		g.setColor(new Color(0, 0, 0, 150));
		g.fill(new Ellipse2D.Float(cx - r, cy - r + 1, 2 * r, 2 * r));
		g.setPaint(new RadialGradientPaint(new Point2D.Float(cx - r * 0.35f, cy - r * 0.4f), r * 1.3f, new float[] {0f, 0.55f, 1f},
			new Color[] {BRASS_LIT, BRASS, BRASS_DARK}));
		g.fill(new Ellipse2D.Float(cx - r, cy - r, 2 * r, 2 * r));
		g.dispose();
	}

	/** A line cut into the stone: shadow above, catch-light below, with a small lozenge at the centre. */
	public static void incisedRule(Graphics2D g0, int x, int y, int w, boolean ornament) {
		Graphics2D g = smooth((Graphics2D) g0.create());
		g.setPaint(new LinearGradientPaint(x, 0, x + w, 0, new float[] {0f, 0.15f, 0.85f, 1f},
			new Color[] {new Color(0, 0, 0, 0), new Color(0, 0, 0, 170), new Color(0, 0, 0, 170), new Color(0, 0, 0, 0)}));
		g.fillRect(x, y, w, 1);
		g.setPaint(new LinearGradientPaint(x, 0, x + w, 0, new float[] {0f, 0.15f, 0.85f, 1f},
			new Color[] {new Color(255, 240, 200, 0), new Color(255, 240, 200, 30), new Color(255, 240, 200, 30), new Color(255, 240, 200, 0)}));
		g.fillRect(x, y + 1, w, 1);
		if (ornament) {
			float cx = x + w / 2f, cy = y + 0.5f;
			Path2D d = new Path2D.Float();
			d.moveTo(cx, cy - 3); d.lineTo(cx + 4, cy); d.lineTo(cx, cy + 3); d.lineTo(cx - 4, cy); d.closePath();
			g.setColor(SLATE);
			g.fill(new RoundRectangle2D.Float(cx - 8, cy - 3, 16, 6, 3, 3));
			g.setColor(BRASS_DARK);
			g.fill(d);
			g.setColor(alpha(BRASS_LIT, 0.8f));
			g.draw(d);
		}
		g.dispose();
	}

	/** Text set into stone: a dark cut above-left, the face, and a faint light edge below. Returns the baseline advance. */
	public static void engrave(Graphics2D g, String s, float x, float baseline, Color face) {
		Color shade = new Color(0, 0, 0, 200);
		g.setColor(shade);
		g.drawString(s, x, baseline + 1);
		g.setColor(new Color(0, 0, 0, 90));
		g.drawString(s, x + 1, baseline + 1);
		g.setColor(face);
		g.drawString(s, x, baseline);
	}

	/** Title lettering over the scene: a soft dark halo so it holds against water and sky alike. */
	public static void titleText(Graphics2D g, String s, float x, float baseline, Color face) {
		for (int[] o : new int[][] {{0, 2}, {1, 1}, {-1, 1}, {1, 2}, {0, 1}}) {
			g.setColor(new Color(4, 8, 7, o[1] == 2 ? 150 : 110));
			g.drawString(s, x + o[0], baseline + o[1]);
		}
		g.setColor(face);
		g.drawString(s, x, baseline);
	}

	/** Letter-spaced small caps (the kicker above titles and section heads). */
	public static float tracked(Graphics2D g, String s, float x, float baseline, float tracking) {
		FontMetrics fm = g.getFontMetrics();
		for (int i = 0; i < s.length(); i++) {
			String ch = s.substring(i, i + 1);
			g.drawString(ch, x, baseline);
			x += fm.stringWidth(ch) + tracking;
		}
		return x;
	}

	public static int trackedWidth(FontMetrics fm, String s, float tracking) {
		return Math.round(fm.stringWidth(s) + Math.max(0, s.length() - 1) * tracking);
	}

	/**
	 * A sunken progress channel with a brass rim. {@code fraction} in 0..1 (negative: unknown, empty with a dashed
	 * floor). Completion is gold; paused is ash; otherwise verified green.
	 */
	public static void meter(Graphics2D g0, int x, int y, int w, int h, double fraction, boolean complete, boolean paused) {
		Graphics2D g = smooth((Graphics2D) g0.create());
		float r = h;
		g.setColor(new Color(0, 0, 0, 160));
		g.fill(new RoundRectangle2D.Float(x, y, w, h + 1, r, r));
		g.setColor(new Color(0x0d0f0c));
		g.fill(new RoundRectangle2D.Float(x, y, w, h, r, r));
		if (fraction < 0) {
			g.setColor(new Color(255, 255, 255, 28));
			g.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 1f, new float[] {2f, 3f}, 0f));
			g.drawLine(x + 3, y + h / 2, x + w - 3, y + h / 2);
		} else if (fraction > 0) {
			Color fill = complete ? COMPLETE : paused ? PAUSED : PROGRESS;
			int fw = Math.max(h, (int) Math.round(w * Math.min(1, fraction)));
			g.setPaint(new GradientPaint(0, y, mix(fill, Color.WHITE, 0.82f), 0, y + h, mix(fill, Color.BLACK, 0.62f)));
			g.fill(new RoundRectangle2D.Float(x, y, fw, h, r, r));
			g.setColor(new Color(255, 255, 255, 60));
			g.fill(new RoundRectangle2D.Float(x + 1, y + 1, Math.max(0, fw - 2), Math.max(1, h / 2f - 1), r, r));
		}
		g.setColor(alpha(BRASS, 0.75f));
		g.draw(new RoundRectangle2D.Float(x - 0.5f, y - 0.5f, w, h + 1, r + 1, r + 1));
		g.dispose();
	}

	/** A status dot with a halo. */
	public static void dot(Graphics2D g0, float cx, float cy, Color c, float halo) {
		Graphics2D g = smooth((Graphics2D) g0.create());
		if (halo > 0) {
			g.setColor(alpha(c, 0.28f * halo));
			g.fill(new Ellipse2D.Float(cx - 5.5f, cy - 5.5f, 11, 11));
		}
		g.setColor(new Color(0, 0, 0, 160));
		g.fill(new Ellipse2D.Float(cx - 3.5f, cy - 3f, 7, 7));
		g.setPaint(new RadialGradientPaint(new Point2D.Float(cx - 1, cy - 1.2f), 4.2f, new float[] {0f, 1f},
			new Color[] {mix(c, Color.WHITE, 0.55f), mix(c, Color.BLACK, 0.7f)}));
		g.fill(new Ellipse2D.Float(cx - 3.5f, cy - 3.5f, 7, 7));
		g.dispose();
	}

	/** Centre a string's cap height on {@code cy}: the baseline to use. */
	public static float baselineCentered(FontMetrics fm, float cy) { return cy + (fm.getAscent() - fm.getDescent()) / 2f; }

	/** Simple width-limited ellipsis (single line values that must never wrap, such as a stat). */
	public static String fit(FontMetrics fm, String s, int width) {
		if (fm.stringWidth(s) <= width) return s;
		String e = "…";
		for (int n = s.length() - 1; n > 0; n--) {
			String t = s.substring(0, n) + e;
			if (fm.stringWidth(t) <= width) return t;
		}
		return e;
	}
}
