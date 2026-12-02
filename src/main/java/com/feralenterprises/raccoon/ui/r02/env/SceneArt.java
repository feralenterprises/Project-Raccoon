package com.feralenterprises.raccoon.ui.r02.env;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.awt.image.RescaleOp;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Small raster helpers for the approved scenery (burrow footer, Friends burrow): CSS {@code drop-shadow} silhouettes,
 * {@code filter: brightness} for the flicker keyframes, {@code mask-image} alpha masks, and placement with flips,
 * rotation and skew about a CSS transform-origin. Derived rasters are cached per source image.
 */
public final class SceneArt {
	private SceneArt() { }

	private static final Map<BufferedImage, Map<Object, BufferedImage>> CACHE = Collections.synchronizedMap(new WeakHashMap<>());

	private static BufferedImage cached(BufferedImage src, Object key, java.util.function.Supplier<BufferedImage> make) {
		Map<Object, BufferedImage> m = CACHE.computeIfAbsent(src, k -> Collections.synchronizedMap(new java.util.HashMap<>()));
		return m.computeIfAbsent(key, k -> make.get());
	}

	private static BufferedImage argb(BufferedImage src) {
		if (src.getType() == BufferedImage.TYPE_INT_ARGB) return src;
		BufferedImage b = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = b.createGraphics();
		g.drawImage(src, 0, 0, null);
		g.dispose();
		return b;
	}

	/** The image's alpha silhouette in {@code color} (a drop-shadow without blur; blur is approximated by the caller). */
	public static BufferedImage silhouette(BufferedImage src, Color color) {
		return cached(src, "sil" + color.getRGB(), () -> {
			BufferedImage a = argb(src), out = new BufferedImage(a.getWidth(), a.getHeight(), BufferedImage.TYPE_INT_ARGB);
			int rgb = color.getRGB() & 0xffffff, ca = color.getAlpha();
			for (int y = 0; y < a.getHeight(); y++) for (int x = 0; x < a.getWidth(); x++) {
				int al = (a.getRGB(x, y) >>> 24) * ca / 255;
				out.setRGB(x, y, (al << 24) | rgb);
			}
			return out;
		});
	}

	/** CSS {@code filter: brightness(b)}, quantised to 1/100 so flickers reuse a few cached frames. */
	public static BufferedImage brightness(BufferedImage src, double b) {
		int q = (int) Math.round(b * 100);
		if (q == 100) return src;
		return cached(src, "bri" + q, () -> {
			float f = q / 100f;
			return new RescaleOp(new float[] {f, f, f, 1f}, new float[4], null).filter(argb(src), null);
		});
	}

	/** CSS {@code mask-image} (alpha mask, {@code mask-size: 100% 100%}). */
	public static BufferedImage masked(BufferedImage src, BufferedImage mask) {
		if (mask == null) return src;
		return cached(src, mask, () -> {
			BufferedImage a = argb(src), m = new BufferedImage(a.getWidth(), a.getHeight(), BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = m.createGraphics();
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			g.drawImage(mask, 0, 0, a.getWidth(), a.getHeight(), null);
			g.dispose();
			BufferedImage out = new BufferedImage(a.getWidth(), a.getHeight(), BufferedImage.TYPE_INT_ARGB);
			for (int y = 0; y < a.getHeight(); y++) for (int x = 0; x < a.getWidth(); x++) {
				int p = a.getRGB(x, y), al = (p >>> 24) * (m.getRGB(x, y) >>> 24) / 255;
				out.setRGB(x, y, (al << 24) | (p & 0xffffff));
			}
			return out;
		});
	}

	/** One placed raster: box, opacity, horizontal flip and a transform about a CSS origin (fractions of the box). */
	public static final class Place {
		double x, y, w, h, opacity = 1, rotate, skewX, dy, ox = 0.5, oy = 0.5;
		boolean flip, contain = true;
		Color shadow;
		double shadowDx, shadowDy, shadowBlur;

		public static Place at(double x, double y, double w, double h) { Place p = new Place(); p.x = x; p.y = y; p.w = w; p.h = h; return p; }
		public Place opacity(double o) { opacity = o; return this; }
		public Place flip() { flip = true; return this; }
		public Place origin(double fx, double fy) { ox = fx; oy = fy; return this; }
		/** rotate(radians) about the origin. */
		public Place rotate(double r) { rotate = r; return this; }
		/** skewX as a shear factor (tan of the angle) about the origin. */
		public Place skewX(double s) { skewX = s; return this; }
		public Place translateY(double d) { dy = d; return this; }
		/** CSS object-fit: fill instead of contain. */
		public Place fill() { contain = false; return this; }
		/** CSS drop-shadow(dx dy blur color). */
		public Place shadow(double dx, double dy, double blur, Color c) { shadowDx = dx; shadowDy = dy; shadowBlur = blur; shadow = c; return this; }

		/** Paints {@code img} at this placement (nothing when the image is not loaded). */
		public void paint(Graphics2D g0, BufferedImage img) {
			if (img == null || w <= 0 || h <= 0 || opacity <= 0) return;
			Graphics2D g = (Graphics2D) g0.create();
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
			double px = x + w * ox, py = y + h * oy;
			AffineTransform t = new AffineTransform();
			t.translate(px, py + dy);
			if (rotate != 0) t.rotate(rotate);
			if (skewX != 0) t.shear(skewX, 0);
			t.translate(-px, -py);
			g.transform(t);
			double dw = w, dh = h, dx = x, dyy = y;
			if (contain) {
				double s = Math.min(w / img.getWidth(), h / img.getHeight());
				dw = img.getWidth() * s; dh = img.getHeight() * s;
				dx = x + (w - dw) / 2; dyy = y + (h - dh) / 2;
			}
			if (shadow != null) {
				BufferedImage sil = silhouette(img, shadow);
				int steps = shadowBlur > 0 ? 3 : 1;
				for (int i = 0; i < steps; i++) {
					double spread = steps == 1 ? 0 : shadowBlur * (i - 1) / 2.0;
					g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) (opacity / steps)));
					draw(g, sil, dx + shadowDx - spread / 2, dyy + shadowDy - spread / 2, dw + spread, dh + spread);
				}
			}
			g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.min(1, opacity)));
			draw(g, img, dx, dyy, dw, dh);
			g.dispose();
		}

		private void draw(Graphics2D g, BufferedImage img, double dx, double dy, double dw, double dh) {
			if (flip) {
				AffineTransform f = new AffineTransform();
				f.translate(dx + dw, dy);
				f.scale(-dw / img.getWidth(), dh / img.getHeight());
				g.drawImage(img, f, null);
			} else {
				AffineTransform f = new AffineTransform();
				f.translate(dx, dy);
				f.scale(dw / img.getWidth(), dh / img.getHeight());
				g.drawImage(img, f, null);
			}
		}
	}
}
