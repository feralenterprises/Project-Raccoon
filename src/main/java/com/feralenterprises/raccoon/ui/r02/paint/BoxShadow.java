package com.feralenterprises.raccoon.ui.r02.paint;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Area;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * CSS {@code box-shadow} list (outer and inset, offset, blur, spread), parsed once. Each shadow is rendered once per
 * (size, radius, device scale) as a blurred mask in {@link PaintCache#SHARED} and blitted afterwards.
 */
public final class BoxShadow {
	public static final BoxShadow NONE = new BoxShadow(Collections.<One>emptyList(), "");

	static final class One {
		final Color color;
		final float x, y, blur, spread;
		final boolean inset;

		One(Color color, float x, float y, float blur, float spread, boolean inset) {
			this.color = color; this.x = x; this.y = y; this.blur = blur; this.spread = spread; this.inset = inset;
		}
	}

	private final List<One> shadows; // CSS order: first is on top
	private final String key;

	private BoxShadow(List<One> shadows, String key) {
		this.shadows = Collections.unmodifiableList(shadows);
		this.key = key;
	}

	public static BoxShadow parse(String css) {
		if (css == null || css.trim().isEmpty() || css.trim().equals("none")) return NONE;
		List<One> out = new ArrayList<>();
		for (String s : Css.split(css, ',')) {
			Color c = null;
			boolean inset = false;
			List<Float> n = new ArrayList<>();
			for (String t : Css.words(s)) {
				if (t.equals("inset")) inset = true;
				else if (Css.isColor(t)) c = Css.color(t);
				else n.add(Css.length(t, 0));
			}
			if (c == null || c.getAlpha() == 0) continue;
			out.add(new One(c, n.get(0), n.get(1), n.size() > 2 ? n.get(2) : 0, n.size() > 3 ? n.get(3) : 0, inset));
		}
		return new BoxShadow(out, css.trim());
	}

	public boolean isEmpty() { return shadows.isEmpty(); }

	public void paintOuter(Graphics2D g, Rectangle2D box, double radius) { paint(g, box, radius, false); }

	public void paintInset(Graphics2D g, Rectangle2D box, double radius) { paint(g, box, radius, true); }

	private void paint(Graphics2D g, Rectangle2D box, double radius, boolean inset) {
		int W = (int) Math.ceil(box.getWidth()), H = (int) Math.ceil(box.getHeight());
		if (W <= 0 || H <= 0) return;
		int scale = deviceScale(g);
		Shape box0 = radius > 0 ? new RoundRectangle2D.Double(box.getX(), box.getY(), box.getWidth(), box.getHeight(), 2 * radius, 2 * radius) : box;
		for (int i = shadows.size() - 1; i >= 0; i--) {
			One s = shadows.get(i);
			if (s.inset != inset) continue;
			int pad = (int) Math.ceil(s.blur + Math.abs(s.spread) + Math.max(Math.abs(s.x), Math.abs(s.y))) + 2;
			if (inset) pad = (int) Math.ceil(s.blur) + 2;
			final int p = pad;
			int core = coreHeight(s, radius, p);
			// Tall boxes (a Bank Memory page with hundreds of items is ~15,000 px): the mask rows between the corner
			// bands are identical, so a mask of height core is rendered once and its middle row stretched. Rendering the
			// full height blurred megapixels on every paint and could not stay in the cache (owner P0-02).
			final int mh = sliced(H, core) ? core : H;
			BufferedImage img = PaintCache.SHARED.get(Collections.unmodifiableList(java.util.Arrays.<Object>asList("shadow", key, i, W, mh, radius, scale)),
				() -> render(s, W, mh, radius, p, scale));
			Shape old = g.getClip();
			if (inset) g.clip(box0);
			int x0 = (int) Math.floor(box.getX()) - p, y0 = (int) Math.floor(box.getY()) - p;
			if (mh == H) g.drawImage(img, x0, y0, W + 2 * p, H + 2 * p, null);
			else drawSliced(g, img, x0, y0, W + 2 * p, H + 2 * p, mh + 2 * p, core / 2 + p, scale);
			g.setClip(old);
		}
	}

	/**
	 * Height of a mask whose middle row is the cross-section of any taller box: both halves hold the full corner, the
	 * offset/spread, the pad and the blur reach (3 box passes of radius about blur/2 each), with a safety margin.
	 */
	static int coreHeight(One s, double radius, int pad) {
		int half = pad + (int) Math.ceil(radius + Math.abs(s.spread) + Math.abs(s.y) + 1.5 * s.blur) + 8;
		return 2 * half;
	}

	static boolean sliced(int H, int core) { return SLICING && H > core + 16; }

	/** Tests turn slicing off to compare against the full-height render. */
	static volatile boolean SLICING = true;

	/**
	 * Top band, stretched middle rows, bottom band; logical destination, device-pixel source. The two seams are moved
	 * (a few rows, still inside the mask's uniform middle) onto whole device pixels, so a fractional display scale
	 * (Windows 125%, 150%) never blends a seam twice. All three draws use the caller's interpolation; no rendering
	 * hint is changed.
	 */
	private static void drawSliced(Graphics2D g0, BufferedImage img, int x, int y, int w, int h, int srcH, int band, int S) {
		java.awt.geom.AffineTransform at = g0.getTransform();
		double sy = at.getScaleY(), ty = at.getTranslateY();
		int top = aligned(ty, sy, y, band, +1), rest = srcH - band;
		int bottomStart = aligned(ty, sy, y + h, -rest, -1);
		int bottomRows = y + h - bottomStart;
		if (top < 1 || bottomRows < 1 || top > band + SEAM_SHIFT || bottomRows > rest + SEAM_SHIFT || y + top >= bottomStart) {
			top = band;
			bottomRows = rest;
			bottomStart = y + h - rest;
		}
		int sw = img.getWidth(), mid = band * S;
		g0.drawImage(img, x, y, x + w, y + top, 0, 0, sw, top * S, null);
		g0.drawImage(img, x, bottomStart, x + w, y + h, 0, (srcH - bottomRows) * S, sw, srcH * S, null);
		// The mask's middle rows are identical, so stretching one of them is exact with the caller's own interpolation
		// (vertical samples clamp to identical rows; horizontal filtering is the same as the full-height draw).
		g0.drawImage(img, x, y + top, x + w, bottomStart, 0, mid, sw, mid + S, null);
	}

	/** Rows a seam may move from the mask's centre: coreHeight keeps 8 uniform rows on each side of it. */
	private static final int SEAM_SHIFT = 6;

	/**
	 * The offset from {@code base} (logical, at least {@code from} in direction {@code dir}) whose device row is whole:
	 * ty + (base + offset) * sy integral. Returns from unchanged when none is found within SEAM_SHIFT rows.
	 */
	private static int aligned(double ty, double sy, int base, int from, int dir) {
		for (int k = 0; k <= SEAM_SHIFT; k++) {
			int off = from + dir * k;
			double d = ty + (base + off) * sy;
			if (Math.abs(d - Math.rint(d)) < 1e-6) return dir > 0 ? off : base + off;
		}
		return dir > 0 ? from : base + from;
	}

	static int deviceScale(Graphics2D g) { return (int) Math.max(1, Math.ceil(g.getTransform().getScaleX() - 1e-6)); }

	private static BufferedImage render(One s, int W, int H, double radius, int pad, int S) {
		BufferedImage m = new BufferedImage((W + 2 * pad) * S, (H + 2 * pad) * S, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = m.createGraphics();
		g.scale(S, S);
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setColor(s.color);
		if (!s.inset) {
			double r = radius + s.spread;
			g.fill(new RoundRectangle2D.Double(pad + s.x - s.spread, pad + s.y - s.spread, W + 2 * s.spread, H + 2 * s.spread, 2 * Math.max(0, r), 2 * Math.max(0, r)));
		} else {
			Area a = new Area(new Rectangle2D.Double(0, 0, W + 2 * pad, H + 2 * pad));
			double r = Math.max(0, radius - s.spread);
			a.subtract(new Area(new RoundRectangle2D.Double(pad + s.x + s.spread, pad + s.y + s.spread, W - 2 * s.spread, H - 2 * s.spread, 2 * r, 2 * r)));
			g.fill(a);
		}
		g.dispose();
		if (s.blur > 0) m = Blur.gaussian(m, s.blur * S / 2f);
		if (!s.inset) { // CSS paints outer shadows only outside the border box
			Graphics2D h = m.createGraphics();
			h.scale(S, S);
			h.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			h.setComposite(AlphaComposite.Clear);
			h.fill(new RoundRectangle2D.Double(pad, pad, W, H, 2 * radius, 2 * radius));
			h.dispose();
		}
		return m;
	}
}
