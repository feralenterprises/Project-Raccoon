package com.feralenterprises.raccoon.playtest.r02.panel.activity.living;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Paint;
import java.awt.RadialGradientPaint;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.Random;

/** Original Java2D scenery. All geometry is in a fixed 224 × 247 logical stage. */
public final class SwampScene {
	public static final int WIDTH = 224;
	public static final int HEIGHT = 247;
	private static final Color CLEAR = new Color(0, true);
	private static final Color RIME = new Color(0x8cc4a3);
	private static final Color WATER = new Color(0x5ba58f);
	private static final Color LIGHT = new Color(0xffd18a);
	private static final Color REED = new Color(0x152b25);
	private static final Color REED_TIP = new Color(0x526448);

	private SwampScene() { }

	public static BufferedImage background() {
		BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		g.setPaint(new GradientPaint(0, 0, new Color(0x101e27), 72, 159, new Color(0x40685c)));
		g.fillRect(0, 0, WIDTH, HEIGHT);
		g.setPaint(new RadialGradientPaint(new Point2D.Float(151, 62), 113, new float[] {0, .62f, 1},
			new Color[] {new Color(0x779177), new Color(0x3c5d54), CLEAR}));
		g.fillRect(0, 0, WIDTH, 177);
		g.setColor(new Color(0xb5bd8d));
		g.fillOval(153, 27, 35, 35);
		g.setColor(new Color(0xa4ae84));
		g.fillOval(155, 31, 26, 24);
		poly(g, 0x517367, 0,122, 29,103, 57,112, 86,87, 100,91, 112,111, 150,101, 168,116, 182,109, 224,116, 224,157, 0,157);
		poly(g, 0x294640, 0,77, 20,82, 44,103, 52,113, 72,121, 104,125, 126,144, 0,157);
		poly(g, 0x36554b, 0,78, 17,87, 24,101, 43,105, 52,119, 28,112, 9,101, 0,104);
		poly(g, 0x2e4944, 224,66, 205,78, 195,92, 181,97, 169,120, 135,135, 144,150, 224,150);
		poly(g, 0x547067, 224,67, 203,82, 199,95, 180,104, 172,122, 198,108, 215,88, 224,89);
		for (int i = 0; i < 8; i++) {
			int x = (i * 47 + 14) % 224, h = 15 + (i * 19) % 38;
			if (x > 50 && x < 187) continue;
			tree(g, x, 143 - (i % 3) * 6, h, 0x213a35);
		}
		g.setPaint(new GradientPaint(0, 137, new Color(0x496f60), 0, HEIGHT, new Color(0x101c20)));
		g.fillRect(0, 137, WIDTH, HEIGHT - 137);
		poly(g, 0x557d69, 112,138, 159,137, 155,144, 181,158, 151,164, 185,183, 163,191, 181,205, 112,204, 121,183, 103,176, 130,158);
		Random random = new Random(14408);
		for (int i = 0; i < 3900; i++) {
			int x = random.nextInt(WIDTH), y = random.nextInt(HEIGHT);
			g.setColor(i % 2 == 0 ? new Color(221, 234, 185, 12) : new Color(7, 20, 17, 18));
			g.fillRect(x, y, y > 137 ? 2 + random.nextInt(6) : 1, 1);
		}
		for (int i = 0; i < 110; i++) {
			int x = random.nextInt(WIDTH), y = 142 + random.nextInt(101), length = 2 + random.nextInt(4 + (y - 141) / 4);
			g.setColor(i % 3 == 0 ? new Color(172, 203, 145, 46) : new Color(10, 33, 36, 60));
			g.fillRect(x, y, length, 1);
		}
		g.dispose();
		return image;
	}

	public static BufferedImage foreground() {
		BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB_PRE);
		Graphics2D g = image.createGraphics();
		poly(g, 0x142528, 0,177, 19,181, 31,194, 57,204, 78,225, 109,233, 130,247, 0,247);
		poly(g, 0x45564a, 0,184, 16,180, 31,196, 51,203, 59,216, 40,209, 11,202, 0,205);
		poly(g, 0x233537, 0,208, 14,198, 41,207, 54,226, 75,227, 85,247, 0,247);
		poly(g, 0x58614c, 0,211, 14,200, 31,205, 19,210, 18,223, 0,225);
		poly(g, 0x142226, 224,178, 210,184, 202,197, 186,209, 159,215, 140,226, 121,247, 224,247);
		poly(g, 0x42534b, 224,182, 208,188, 203,202, 181,216, 175,229, 208,231, 224,221);
		poly(g, 0x293b39, 224,200, 208,207, 195,220, 188,233, 155,235, 145,247, 224,247);
		tree(g, 212, 211, 107, 0x192927);
		tree(g, 7, 205, 110, 0x162925);
		poly(g, 0x4a3d32, 18,192, 25,192, 25,222, 20,227);
		poly(g, 0x8b6850, 20,196, 22,196, 22,219, 20,220);
		poly(g, 0x231e21, 16,190, 21,185, 25,185, 29,190, 26,201, 19,201);
		Random random = new Random(403);
		for (int i = 0; i < 48; i++) {
			int x = i < 23 ? random.nextInt(55) : 158 + random.nextInt(66);
			int y = 217 + random.nextInt(30), h = 5 + random.nextInt(26), bend = random.nextInt(11) - 5;
			g.setColor(i % 4 == 0 ? REED_TIP : REED);
			g.drawLine(x, y, x + bend, y - h);
			if (i % 3 == 0) g.drawLine(x + bend, y - h, x + bend + 2, y - h - 4);
		}
		g.setPaint(new GradientPaint(0, 218, CLEAR, 0, HEIGHT, new Color(9, 17, 17, 225)));
		g.fillRect(0, 218, WIDTH, HEIGHT - 218);
		g.dispose();
		return image;
	}

	static BufferedImage fog() { return glow(108, 20, RIME); }
	static BufferedImage lantern() { return glow(44, 44, LIGHT); }

	private static BufferedImage glow(int width, int height, Color color) {
		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB_PRE);
		Graphics2D g = image.createGraphics();
		g.scale(width, height);
		Paint gradient = new RadialGradientPaint(new Point2D.Float(.5f, .5f), .5f, new float[] {0, .5f, 1},
			new Color[] {color, new Color(color.getRed(), color.getGreen(), color.getBlue(), 96), CLEAR});
		g.setPaint(gradient);
		g.fillRect(0, 0, 1, 1);
		g.dispose();
		return image;
	}

	static void effects(Graphics2D g, BufferedImage fog, BufferedImage lantern, double seconds) {
		g.setColor(WATER);
		for (int i = 0; i < 25; i++) {
			double movement = seconds * (.13 + .007 * i) + i * .367;
			double t = movement - Math.floor(movement);
			int x = (i * 53 + (int) (t * 20)) % WIDTH;
			int y = 142 + i * 71 % 91;
			g.setComposite(AlphaComposite.SrcOver.derive((float) (.43 * Math.sin(Math.PI * t))));
			g.drawLine(x, y, x + 4 + i % 13, y);
		}
		for (int i = 0; i < 3; i++) {
			double phase = seconds * .43 + i * .333;
			double t = phase - Math.floor(phase);
			int radius = 13 + (int) (42 * t);
			g.setComposite(AlphaComposite.SrcOver.derive((float) (.35 * Math.sin(Math.PI * t))));
			g.drawArc(111 - radius, 196 - radius / 7, radius * 2, radius / 4, 202, 161);
		}
		for (int i = 0; i < 4; i++) {
			double movement = seconds * (.036 + .006 * i) + i * .273;
			int x = (int) ((movement - Math.floor(movement)) * 340) - 109;
			g.setComposite(AlphaComposite.SrcOver.derive(i % 2 == 0 ? .24f : .15f));
			g.drawImage(fog, x, 139 + i * 12, null);
		}
		g.setComposite(AlphaComposite.SrcOver.derive((float) (.48 + .14 * Math.sin(seconds * 9) + .08 * Math.sin(seconds * 17))));
		g.drawImage(lantern, 0, 172, null);
		g.setComposite(AlphaComposite.SrcOver);
		g.setColor(LIGHT);
		g.fillRect(21, 191, 3, 6);
		for (int i = 0; i < 9; i++) {
			double move = seconds * (.17 + i * .004) + i * .271;
			double t = move - Math.floor(move);
			g.setComposite(AlphaComposite.SrcOver.derive((float) (.68 * Math.sin(Math.PI * t))));
			g.fillRect(11 + i * 37 % 198 + (int) (3 * Math.sin(t * 7 + i)), 205 - i * 3 - (int) (35 * t), 1 + i % 2, 1);
		}
		g.setComposite(AlphaComposite.SrcOver);
	}

	private static void tree(Graphics2D g, int x, int y, int h, int color) {
		int b = Math.max(3, h / 10);
		poly(g, color, x-b,y, x-b/2,y-h/2, x-2*b,y-3*h/4, x-b,y-2*h/3,
			x+b/3,y-h, x+b/2,y-2*h/3, x+2*b,y-4*h/5, x+b,y-h/2, x+b,y);
	}

	private static void poly(Graphics2D g, int rgb, int... points) {
		int[] x = new int[points.length / 2], y = new int[x.length];
		for (int i = 0; i < x.length; i++) { x[i] = points[i * 2]; y[i] = points[i * 2 + 1]; }
		g.setColor(new Color(rgb));
		g.fillPolygon(x, y, x.length);
	}
}
