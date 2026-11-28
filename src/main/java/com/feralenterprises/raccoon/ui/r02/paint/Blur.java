package com.feralenterprises.raccoon.ui.r02.paint;

import java.awt.image.BufferedImage;

/** Three box-blur passes approximating a Gaussian (CSS blur radius = 2 sigma). Only ever used at cache-build time. */
public final class Blur {
	private Blur() { }

	public static BufferedImage gaussian(BufferedImage src, float sigma) {
		if (sigma < 0.5f) return src;
		int r = Math.max(1, Math.round(sigma * 0.95f));
		int w = src.getWidth(), h = src.getHeight();
		int[] a = src.getRGB(0, 0, w, h, null, 0, w), b = new int[a.length];
		for (int i = 0; i < 3; i++) { pass(a, b, w, h, r, true); pass(b, a, w, h, r, false); }
		BufferedImage o = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		o.setRGB(0, 0, w, h, a, 0, w);
		return o;
	}

	/** Alpha-weighted (premultiplied-equivalent) box pass so transparent edges do not darken colours. */
	private static void pass(int[] in, int[] out, int w, int h, int r, boolean horiz) {
		int n = 2 * r + 1, lines = horiz ? h : w, len = horiz ? w : h;
		for (int line = 0; line < lines; line++) {
			long sa = 0, sr = 0, sg = 0, sb = 0;
			for (int k = -r; k <= r; k++) {
				int p = at(in, w, horiz, line, Math.max(0, Math.min(len - 1, k))), A = p >>> 24;
				sa += A; sr += ((p >> 16) & 255) * A; sg += ((p >> 8) & 255) * A; sb += (p & 255) * A;
			}
			for (int i = 0; i < len; i++) {
				int A = (int) (sa / n);
				int R = sa == 0 ? 0 : (int) (sr / sa), G = sa == 0 ? 0 : (int) (sg / sa), Bc = sa == 0 ? 0 : (int) (sb / sa);
				out[horiz ? line * w + i : i * w + line] = (A << 24) | (R << 16) | (G << 8) | Bc;
				int po = at(in, w, horiz, line, Math.max(0, i - r)), pi = at(in, w, horiz, line, Math.min(len - 1, i + r + 1));
				int Ao = po >>> 24, Ai = pi >>> 24;
				sa += Ai - Ao;
				sr += ((pi >> 16) & 255) * Ai - ((po >> 16) & 255) * Ao;
				sg += ((pi >> 8) & 255) * Ai - ((po >> 8) & 255) * Ao;
				sb += (pi & 255) * Ai - (po & 255) * Ao;
			}
		}
	}

	private static int at(int[] a, int w, boolean horiz, int line, int i) { return horiz ? a[line * w + i] : a[i * w + line]; }
}
