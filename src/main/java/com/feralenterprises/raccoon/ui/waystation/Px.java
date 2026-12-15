package com.feralenterprises.raccoon.ui.waystation;

import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.TexturePaint;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;

/**
 * Asset-agnostic drawing primitives. Every size, inset and period comes from the {@link Piece}; nothing here knows
 * what a stone, beam, frame or button looks like. Images are only ever drawn 1:1 in logical space (never stretched);
 * repeats end in a cropped remainder.
 *
 * <p><b>Device-space snapping (B.2).</b> Every logical edge is mapped to a device column/row with one shared rule,
 * {@link #dev(double)} = Java2D's own clip rounding ({@code ceil(v - 0.5)}). Pieces are then drawn into integer device
 * rectangles with an identity transform. Two draws that share a logical edge therefore share a device edge exactly:
 * no gap, no double coverage, and the edge coincides with Swing's child clip. Materials are phase-locked to the anchor's
 * rounded device position, so split children sample one continuous field.</p>
 */
public final class Px {
	private Px() {}

	/** Java2D clip rounding (sun.java2d.pipe.Region#clipRound): the rule Swing child clips use. */
	public static int dev(double v) { return (int) Math.ceil(v - 0.5); }

	/** Device mapping of the current transform. Only axis-aligned positive scales are snapped. */
	public static final class Map {
		public final double sx, sy, tx, ty;
		public final boolean snap, integral;
		public Map(AffineTransform t) {
			sx = t.getScaleX(); sy = t.getScaleY(); tx = t.getTranslateX(); ty = t.getTranslateY();
			snap = t.getShearX() == 0 && t.getShearY() == 0 && sx > 0 && sy > 0;
			integral = snap && isInt(sx) && isInt(sy);
		}
		public int x(double lx) { return dev(sx * lx + tx); }
		public int y(double ly) { return dev(sy * ly + ty); }
	}

	/** Nearest-neighbour at integral device scales, bilinear only when the device transform is fractional. */
	public static void imageHints(Graphics2D g) {
		AffineTransform t = g.getTransform();
		boolean integral = t.getShearX() == 0 && t.getShearY() == 0 && isInt(t.getScaleX()) && isInt(t.getScaleY());
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
			integral ? RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR : RenderingHints.VALUE_INTERPOLATION_BILINEAR);
	}

	static boolean isInt(double v) { return Math.abs(v - Math.rint(v)) < 1e-9; }

	/** A graphics in device space (identity transform, device clip kept) with interpolation for the given mapping. */
	static Graphics2D device(Graphics2D g, Map m) {
		Graphics2D d = (Graphics2D) g.create();
		d.setTransform(new AffineTransform());
		d.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
			m.integral ? RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR : RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		return d;
	}

	/** Draws source rect (sx,sy,sw,sh) of img into the logical rect (x,y,sw,sh), snapped to device pixels. */
	static void blit(Graphics2D d, Map m, BufferedImage img, double x, double y, int sx, int sy, int sw, int sh) {
		int x0 = m.x(x), x1 = m.x(x + sw), y0 = m.y(y), y1 = m.y(y + sh);
		if (x1 <= x0 || y1 <= y0) return;
		if (!m.integral && sx == 0 && sy == 0 && sw == img.getWidth() && sh == img.getHeight()) {
			BufferedImage pre = SCALED.get(img, x1 - x0, y1 - y0);
			if (pre != null) { d.drawImage(pre, x0, y0, null); return; }
		}
		d.drawImage(img, x0, y0, x1, y1, sx, sy, sx + sw, sy + sh, null);
	}

	/**
	 * Gate C bounded pre-scaled cache for fractional device scales (125 %, 150 %): a whole kit image resampled once
	 * (bilinear, as the direct blit would) to its exact device size. Keyed by image identity (a new kit generation
	 * brings new images) and device size (a transform change gives a new key); least recently used entries are evicted
	 * above the byte cap. Integral scales never use it (nearest-neighbour blits are already cheap).
	 */
	public static final class ScaledCache {
		private final long capBytes;
		private long bytes, hits, misses, evictions;
		private final java.util.LinkedHashMap<Object, BufferedImage> map = new java.util.LinkedHashMap<>(64, 0.75f, true);

		ScaledCache(long capBytes) { this.capBytes = capBytes; }

		private static final class Key {
			final BufferedImage img; final int w, h;
			Key(BufferedImage img, int w, int h) { this.img = img; this.w = w; this.h = h; }
			@Override public boolean equals(Object o) { return o instanceof Key && ((Key) o).img == img && ((Key) o).w == w && ((Key) o).h == h; }
			@Override public int hashCode() { return System.identityHashCode(img) * 31 + w * 7919 + h; }
		}

		synchronized BufferedImage get(BufferedImage img, int w, int h) {
			long need = 4L * w * h;
			if (need > capBytes / 4) return null;
			Key k = new Key(img, w, h);
			BufferedImage got = map.get(k);
			if (got != null) { hits++; return got; }
			misses++;
			BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
			Graphics2D g = out.createGraphics();
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			g.drawImage(img, 0, 0, w, h, null);
			g.dispose();
			map.put(k, out);
			bytes += need;
			java.util.Iterator<java.util.Map.Entry<Object, BufferedImage>> it = map.entrySet().iterator();
			while (bytes > capBytes && it.hasNext()) {
				BufferedImage e = it.next().getValue();
				bytes -= 4L * e.getWidth() * e.getHeight();
				it.remove();
				evictions++;
			}
			return out;
		}

		public synchronized void clear() { map.clear(); bytes = 0; }
		public synchronized long bytes() { return bytes; }
		public synchronized long capBytes() { return capBytes; }
		public synchronized String stats() { return "entries " + map.size() + ", " + bytes + " B of " + capBytes + " B, hits " + hits + ", misses " + misses + ", evictions " + evictions; }
	}

	/** 8 MiB: the whole scene, footer and chrome at 150 % fit with room to spare (see the Gate C memory table). */
	public static final ScaledCache SCALED = new ScaledCache(8L << 20);

	/**
	 * Repeats {@code img} over the rectangle, starting the first block at source offset (sx0, sy0); later blocks
	 * start at 0. Remainders are cropped from the source image, never scaled.
	 */
	public static void tile(Graphics2D g, BufferedImage img, int x, int y, int w, int h, int sx0, int sy0) {
		if (img == null || w <= 0 || h <= 0) return;
		Map m = new Map(g.getTransform());
		if (!m.snap) { tileUser(g, img, x, y, w, h, sx0, sy0); return; }
		Graphics2D d = device(g, m);
		tileDev(d, m, img, x, y, w, h, sx0, sy0);
		d.dispose();
	}

	static void tileDev(Graphics2D d, Map m, BufferedImage img, int x, int y, int w, int h, int sx0, int sy0) {
		int iw = img.getWidth(), ih = img.getHeight();
		int sy = sy0;
		for (int dy = 0; dy < h; ) {
			int bh = Math.min(ih - sy, h - dy);
			int sx = sx0;
			for (int dx = 0; dx < w; ) {
				int bw = Math.min(iw - sx, w - dx);
				blit(d, m, img, x + dx, y + dy, sx, sy, bw, bh);
				dx += bw;
				sx = 0;
			}
			dy += bh;
			sy = 0;
		}
	}

	static void tileUser(Graphics2D g, BufferedImage img, int x, int y, int w, int h, int sx0, int sy0) {
		int iw = img.getWidth(), ih = img.getHeight();
		int sy = sy0;
		for (int dy = 0; dy < h; ) {
			int bh = Math.min(ih - sy, h - dy);
			int sx = sx0;
			for (int dx = 0; dx < w; ) {
				int bw = Math.min(iw - sx, w - dx);
				g.drawImage(img, x + dx, y + dy, x + dx + bw, y + dy + bh, sx, sy, sx + bw, sy + bh, null);
				dx += bw;
				sx = 0;
			}
			dy += bh;
			sy = 0;
		}
	}

	public static void tile(Graphics2D g, BufferedImage img, int x, int y, int w, int h) { tile(g, img, x, y, w, h, 0, 0); }

	/** Draws a whole image at a logical position (1:1, snapped). */
	public static void image(Graphics2D g, BufferedImage img, int x, int y) {
		if (img == null) return;
		tile(g, img, x, y, img.getWidth(), img.getHeight(), 0, 0);
	}

	/**
	 * Nine-slice with fixed corners, edges repeated from the corner joint, optional repeated face. If the target is
	 * smaller than the two corners, each corner is cropped from its outer side (never scaled).
	 */
	public static void nineSlice(Graphics2D g, Piece p, int x, int y, int w, int h, boolean face) {
		if (w <= 0 || h <= 0) return;
		Map m = new Map(g.getTransform());
		Graphics2D d = m.snap ? device(g, m) : g;
		int l = p.left, r = p.right, t = p.top, b = p.bottom;
		if (w < l + r) { l = Math.min(l, w * l / Math.max(1, l + r)); r = w - l; }
		if (h < t + b) { t = Math.min(t, h * t / Math.max(1, t + b)); b = h - t; }
		BufferedImage[][] c = p.cells;
		int iw = w - l - r, ih = h - t - b;
		Tiler T = m.snap ? (img, tx, ty, tw, th, ox, oy) -> tileDev(d, m, img, tx, ty, tw, th, ox, oy)
			: (img, tx, ty, tw, th, ox, oy) -> tileUser(g, img, tx, ty, tw, th, ox, oy);
		if (c[0][0] != null) T.tile(c[0][0], x, y, l, t, 0, 0);
		if (c[0][2] != null) T.tile(c[0][2], x + w - r, y, r, t, c[0][2].getWidth() - r, 0);
		if (c[2][0] != null) T.tile(c[2][0], x, y + h - b, l, b, 0, c[2][0].getHeight() - b);
		if (c[2][2] != null) T.tile(c[2][2], x + w - r, y + h - b, r, b, c[2][2].getWidth() - r, c[2][2].getHeight() - b);
		if (c[0][1] != null) T.tile(c[0][1], x + l, y, iw, t, 0, 0);
		if (c[2][1] != null) T.tile(c[2][1], x + l, y + h - b, iw, b, 0, c[2][1].getHeight() - b);
		if (c[1][0] != null) T.tile(c[1][0], x, y + t, l, ih, 0, 0);
		if (c[1][2] != null) T.tile(c[1][2], x + w - r, y + t, r, ih, c[1][2].getWidth() - r, 0);
		if (face && c[1][1] != null) T.tile(c[1][1], x + l, y + t, iw, ih, 0, 0);
		if (d != g) d.dispose();
	}

	interface Tiler { void tile(BufferedImage img, int x, int y, int w, int h, int ox, int oy); }

	/**
	 * Seamless material, phase-locked to an anchor (panel origin) so neighbouring components share one continuous
	 * field. The area and the anchor are snapped to device pixels with the shared rule; integral scales blit the
	 * tile (nearest), fractional scales fill with a device-space TexturePaint (bilinear, wrapping across tiles).
	 */
	public static void material(Graphics2D g, BufferedImage tile, Rectangle area, int anchorX, int anchorY) {
		if (tile == null || area.isEmpty()) return;
		Map m = new Map(g.getTransform());
		if (!m.snap) {
			java.awt.Paint old = g.getPaint();
			g.setPaint(new TexturePaint(tile, new Rectangle(anchorX, anchorY, tile.getWidth(), tile.getHeight())));
			g.fill(area);
			g.setPaint(old);
			return;
		}
		int x0 = m.x(area.x), x1 = m.x(area.x + area.width), y0 = m.y(area.y), y1 = m.y(area.y + area.height);
		if (x1 <= x0 || y1 <= y0) return;
		int ax = m.x(anchorX), ay = m.y(anchorY);
		Graphics2D d = device(g, m);
		d.clipRect(x0, y0, x1 - x0, y1 - y0);
		if (m.integral) {
			int k = (int) Math.rint(m.sx), kk = (int) Math.rint(m.sy);
			int tw = tile.getWidth() * k, th = tile.getHeight() * kk;
			Rectangle cb = d.getClipBounds();
			if (cb != null && !cb.isEmpty()) {
				int sx = cb.x - Math.floorMod(cb.x - ax, tw), sy = cb.y - Math.floorMod(cb.y - ay, th);
				for (int yy = sy; yy < cb.y + cb.height; yy += th)
					for (int xx = sx; xx < cb.x + cb.width; xx += tw)
						d.drawImage(tile, xx, yy, xx + tw, yy + th, 0, 0, tile.getWidth(), tile.getHeight(), null);
			}
		} else {
			d.setPaint(new TexturePaint(tile, new Rectangle2D.Double(ax, ay, tile.getWidth() * m.sx, tile.getHeight() * m.sy)));
			d.fillRect(x0, y0, x1 - x0, y1 - y0);
		}
		d.dispose();
	}

	/** Horizontal three-part strip: fixed left cap, middle repeated with a cropped remainder, fixed right cap. */
	public static void threePart(Graphics2D g, BufferedImage left, BufferedImage mid, BufferedImage right, int x, int y, int w) {
		int lw = left.getWidth(), rw = right.getWidth();
		if (w < lw + rw) {
			int l = Math.min(lw, w * lw / Math.max(1, lw + rw)), r = w - l;
			tile(g, left, x, y, l, left.getHeight(), 0, 0);
			tile(g, right, x + l, y, r, right.getHeight(), rw - r, 0);
			return;
		}
		tile(g, mid, x + lw, y, w - lw - rw, mid.getHeight(), 0, 0);
		tile(g, left, x, y, lw, left.getHeight(), 0, 0);
		tile(g, right, x + w - rw, y, rw, right.getHeight(), 0, 0);
	}
}
