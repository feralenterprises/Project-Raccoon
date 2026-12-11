package com.feralenterprises.raccoon.playtest.r02.panel.activity.living;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.TexturePaint;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.Random;

/** Small cached Java2D surfaces and hand-cut bevels. Coordinates are device-independent. */
final class StudyMaterials {
	private static final TexturePaint STONE = surface(0x364139, 29, 7);
	private static final TexturePaint LEATHER = surface(0x4b3126, 25, 8);
	private static final TexturePaint PARCHMENT = surface(0xcdb47e, 23, 19);
	private static final TexturePaint WOOD = surface(0x574333, 23, 31);

	private StudyMaterials() { }

	static void surface(Graphics2D g, StudyTreatment style, int x, int y, int w, int h) {
		g.setPaint(style == StudyTreatment.CHRONICLE ? PARCHMENT : style == StudyTreatment.AUTHENTIC ? WOOD : STONE);
		g.fillRect(x, y, w, h);
	}

	static void leather(Graphics2D g, int w, int h) {
		g.setPaint(LEATHER);
		g.fillRect(0, 0, w, h);
		g.setColor(new Color(0x7c5740));
		for (int x = 6; x < w - 5; x += 6) {
			g.drawLine(x, 4, x + 2, 4);
			g.drawLine(x, h - 5, x + 2, h - 5);
		}
	}

	static void frame(Graphics2D g, StudyTreatment style, int x, int y, int w, int h) {
		if (w < 16 || h < 16) return;
		int b = style == StudyTreatment.AUTHENTIC ? 3 : 6;
		g.setColor(new Color(0x14120f));
		g.drawRect(x, y, w - 1, h - 1);
		g.setPaint(new GradientPaint(x, y, new Color(0x938266), x, y + h, new Color(0x51402f)));
		g.fillPolygon(new Polygon(new int[] {x + 1, x + w - 1, x + w - b, x + b, x + b, x + 1},
			new int[] {y + 1, y + 1, y + b, y + b, y + h - b, y + h - 1}, 6));
		g.setPaint(new GradientPaint(x, y, new Color(0x524538), x, y + h, new Color(0x28211a)));
		g.fillPolygon(new Polygon(new int[] {x + w - 1, x + w - 1, x + 1, x + b, x + w - b, x + w - b},
			new int[] {y + 1, y + h - 1, y + h - 1, y + h - b, y + h - b, y + b}, 6));
		g.setColor(new Color(0xb8a176));
		g.drawLine(x + b, y + 1, x + w - b - 1, y + 1);
		g.setColor(new Color(0x201a13));
		g.drawRect(x + b, y + b, w - 2 * b, h - 2 * b);
		if (style != StudyTreatment.AUTHENTIC) {
			corner(g, x + 2, y + 2, 1, 1);
			corner(g, x + w - 3, y + 2, -1, 1);
			corner(g, x + 2, y + h - 3, 1, -1);
			corner(g, x + w - 3, y + h - 3, -1, -1);
		}
	}

	private static void corner(Graphics2D g, int x, int y, int sx, int sy) {
		int[] xs = {x, x + 12 * sx, x + 8 * sx, x + 5 * sx, x + 5 * sx, x};
		int[] ys = {y, y, y + 4 * sy, y + 4 * sy, y + 9 * sy, y + 13 * sy};
		g.setPaint(new GradientPaint(x, y, new Color(0xe7be71), x + 8 * sx, y + 8 * sy, new Color(0x78512b)));
		g.fillPolygon(xs, ys, xs.length);
		g.setColor(new Color(0x493322));
		g.fillOval(x + (sx > 0 ? 2 : -5), y + (sy > 0 ? 2 : -5), 3, 3);
	}

	private static TexturePaint surface(int color, int grain, long seed) {
		int size = 96;
		var image = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
		Random random = new Random(seed);
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				double wave = seed == 31 ? Math.sin(y * .39 + .44 * Math.cos(x * .074)) : Math.sin((x + y) * .17) * .4;
				int d = (int) (random.nextGaussian() * grain / 5 + wave * 5);
				image.setRGB(x, y, 0xff000000 | clamp((color >> 16) + d) << 16 |
					clamp(((color >> 8) & 255) + d) << 8 | clamp((color & 255) + d));
			}
		}
		return new TexturePaint(image, new Rectangle(0, 0, size, size));
	}

	private static int clamp(int value) { return Math.max(0, Math.min(255, value)); }
}
