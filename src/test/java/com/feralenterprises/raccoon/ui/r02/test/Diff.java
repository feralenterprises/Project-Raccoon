package com.feralenterprises.raccoon.ui.r02.test;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** Pixel comparison helpers for conformance tests. */
final class Diff {
	private Diff() { }

	/**
	 * Mean absolute per-channel difference over the common area. {@code skipRows} = {y0, y1} excluded rows;
	 * {@code mask} = {x0, y0, x1, y1} excluded rectangle (in image pixels).
	 */
	static double mad(BufferedImage a, BufferedImage b, int[] skipRows, int... mask) {
		int w = Math.min(a.getWidth(), b.getWidth()), h = Math.min(a.getHeight(), b.getHeight());
		double sum = 0;
		long n = 0;
		for (int y = 0; y < h; y++) {
			if (skipRows != null && y >= skipRows[0] && y < skipRows[1]) continue;
			for (int x = 0; x < w; x++) {
				if (mask.length == 4 && x >= mask[0] && x < mask[2] && y >= mask[1] && y < mask[3]) continue;
				int p = a.getRGB(x, y), q = b.getRGB(x, y);
				sum += (Math.abs(((p >> 16) & 255) - ((q >> 16) & 255)) + Math.abs(((p >> 8) & 255) - ((q >> 8) & 255)) + Math.abs((p & 255) - (q & 255))) / 3.0;
				n++;
			}
		}
		return n == 0 ? 0 : sum / n;
	}

	/** reference | mine | amplified difference. */
	static void sheet(BufferedImage ref, BufferedImage mine, Path file) throws IOException {
		int w = ref.getWidth(), h = ref.getHeight();
		BufferedImage s = new BufferedImage(3 * w + 20, h, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = s.createGraphics();
		g.drawImage(ref, 0, 0, null);
		g.drawImage(mine, w + 10, 0, null);
		for (int y = 0; y < h; y++) for (int x = 0; x < w && x < mine.getWidth(); x++) {
			int p = ref.getRGB(x, y), q = mine.getRGB(x, y);
			int d = (Math.abs(((p >> 16) & 255) - ((q >> 16) & 255)) + Math.abs(((p >> 8) & 255) - ((q >> 8) & 255)) + Math.abs((p & 255) - (q & 255))) / 3;
			int v = Math.min(255, d * 4);
			s.setRGB(2 * w + 20 + x, y, (v << 16) | (v / 3 << 8));
		}
		g.dispose();
		ImageIO.write(s, "png", file.toFile());
	}
}
