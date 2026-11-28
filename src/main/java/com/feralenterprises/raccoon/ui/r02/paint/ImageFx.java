package com.feralenterprises.raccoon.ui.r02.paint;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.Arrays;

/** Image drawing for the polished art: contain-fit, CSS {@code drop-shadow} glows (cached), crisp game sprites. */
public final class ImageFx {
	private ImageFx() { }

	/** Contain-fit rectangle {x, y, w, h} of an image inside a box, centred (object-fit: contain). */
	public static int[] contain(BufferedImage img, double x, double y, double w, double h) {
		double s = Math.min(w / img.getWidth(), h / img.getHeight());
		int iw = (int) Math.round(img.getWidth() * s), ih = (int) Math.round(img.getHeight() * s);
		return new int[] {(int) Math.round(x + (w - iw) / 2), (int) Math.round(y + (h - ih) / 2), iw, ih};
	}

	/** A drop-shadow glow of the image's alpha in {@code color}, blurred (CSS blur radius), drawn behind the image. */
	public static void glow(Graphics2D g, BufferedImage img, int x, int y, int w, int h, Color color, float blur) {
		int S = BoxShadow.deviceScale(g), pad = (int) Math.ceil(blur) + 2;
		BufferedImage m = PaintCache.SHARED.get(Arrays.<Object>asList("glow", System.identityHashCode(img), w, h, color.getRGB(), blur, S), () -> {
			BufferedImage t = new BufferedImage((w + 2 * pad) * S, (h + 2 * pad) * S, BufferedImage.TYPE_INT_ARGB);
			Graphics2D tg = t.createGraphics();
			tg.scale(S, S);
			tg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
			tg.drawImage(img, pad, pad, w, h, null);
			tg.setComposite(AlphaComposite.SrcIn);
			tg.setColor(color);
			tg.fillRect(0, 0, w + 2 * pad, h + 2 * pad);
			tg.dispose();
			return Blur.gaussian(t, blur * S / 2f);
		});
		g.drawImage(m, x - pad, y - pad, w + 2 * pad, h + 2 * pad, null);
	}

	/** Smooth art (portraits, scenes): bicubic. */
	public static void art(Graphics2D g, BufferedImage img, int x, int y, int w, int h) {
		Object old = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
		g.drawImage(img, x, y, w, h, null);
		if (old != null) g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, old);
	}

	/** Game pixel art (items, sprites): nearest neighbour so fractional display scales stay crisp. */
	public static void sprite(Graphics2D g, BufferedImage img, int x, int y, int w, int h) {
		Object old = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
		g.drawImage(img, x, y, w, h, null);
		if (old != null) g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, old);
	}
}
