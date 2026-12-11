package com.feralenterprises.raccoon.playtest.r02.panel.activity.living;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.Random;

/** Locally drawn geography, with an optional cache mesh placed on the far bank. */
final class ZulAndraScene {
	static final int WIDTH = 215;
	private static final Color TRANSPARENT = new Color(0, true);
	private static final BufferedImage LANTERN = makeLantern();
	private static final int[][] RIDGE = {{0,62,25,52,47,58,66,38,90,54,112,45,137,66,164,53,194,62,215,50},
		{0,83,23,69,53,75,82,64,110,87,141,72,165,79,182,66,215,77}};

	private ZulAndraScene() { }

	static BufferedImage backdrop(StudyTreatment treatment, BufferedImage texture, BufferedImage pillar) {
		int height = treatment.sceneHeight;
		BufferedImage image = new BufferedImage(WIDTH, height, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		if (treatment == StudyTreatment.CHRONICLE) {
			chronicleSky(g, height);
		} else {
			boolean old = treatment == StudyTreatment.AUTHENTIC;
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, old ? RenderingHints.VALUE_ANTIALIAS_OFF : RenderingHints.VALUE_ANTIALIAS_ON);
			int horizon = old ? 68 : 119;
			g.setPaint(new GradientPaint(0, 0, color(old ? 0x17201a : 0x0e2322), 0, horizon, color(old ? 0x44503b : 0x54715c)));
			g.fillRect(0, 0, WIDTH, height);
			int moon = old ? 152 : 127, moonY = old ? 33 : 49;
			glow(g, moon, moonY, 51, old ? 0x706842 : 0x789d77, 160);
			g.setColor(color(old ? 0x99936b : 0xc8d3a1));
			g.fillOval(moon - 11, moonY - 11, 22, 22);
			g.setColor(color(old ? 0x8f8c63 : 0xa2b884));
			g.fillOval(moon - 6, moonY - 6, 7, 4);
			land(g, RIDGE[0], horizon - 18, old ? 0x354432 : 0x34564b);
			land(g, RIDGE[1], horizon - 1, old ? 0x273529 : 0x234137);
			g.setPaint(new GradientPaint(0, horizon, color(old ? 0x465740 : 0x476e5b), 0, height, color(old ? 0x17251e : 0x102a27)));
			g.fillRect(0, horizon, WIDTH, height - horizon);
			if (texture != null) {
				g.setComposite(AlphaComposite.SrcOver.derive(old ? .34f : .17f));
				g.drawImage(texture, 0, horizon, WIDTH, height - horizon, null);
				g.setComposite(AlphaComposite.SrcOver);
			}
			Random rng = new Random(27);
			for (int i = 0; i < 430; i++) {
				int y = horizon + rng.nextInt(height - horizon), x = rng.nextInt(WIDTH);
				g.setColor(color(i % 3 == 0 ? 0x9db389 : 0x1d483e));
				g.setComposite(AlphaComposite.SrcOver.derive(i % 3 == 0 ? .15f : .24f));
				g.fillRect(x, y, 1 + rng.nextInt(5 + (y - horizon) / 6), 1);
			}
			g.setComposite(AlphaComposite.SrcOver);
			rock(g, 25, horizon - 2, 69, 23, 0x34473d);
			rock(g, 188, horizon + 4, 48, 20, 0x24382e);
			if (pillar != null) {
				BufferedImage weathered = old ? pillar : weathered(pillar);
				g.drawImage(weathered, old ? 24 : 22, horizon - (old ? 35 : 56), old ? 24 : 39, old ? 39 : 61, null);
				g.drawImage(weathered, 176, horizon - 29, 18, 34, null);
			}
			if (!old) {
				branch(g, 0, 142, 94, 0x172e27);
				branch(g, 208, 141, 105, 0x142d26);
				glow(g, 95, horizon + 7, 64, 0x789776, 55);
				g.setPaint(new GradientPaint(0, horizon + 8, new Color(177, 194, 151, 28), 0, horizon + 24, TRANSPARENT));
				g.fillRect(6, horizon + 8, 202, 16);
			}
		}
		g.dispose();
		return image;
	}

	private static void chronicleSky(Graphics2D g, int height) {
		StudyMaterials.surface(g, StudyTreatment.CHRONICLE, 0, 0, WIDTH, height);
		g.setColor(color(0xa08754));
		g.drawOval(79, 9, 125, 125);
		g.drawOval(83, 13, 117, 117);
		for (int x = 91; x < 198; x += 10) g.drawLine(x, 73, x, 75);
		for (int y = 19; y < 132; y += 10) g.drawLine(139, y, 142, y);
		g.setPaint(new GradientPaint(0, 101, color(0xc7af78), 0, height, color(0x7e7950)));
		g.fillRect(0, 111, WIDTH, height - 111);
		Random rng = new Random(41);
		g.setColor(new Color(93, 74, 43, 64));
		for (int i = 0; i < 190; i++) {
			int x = rng.nextInt(WIDTH), y = 113 + rng.nextInt(height - 113);
			g.drawLine(x, y, x + 2 + rng.nextInt(10), y);
		}
	}

	private static BufferedImage weathered(BufferedImage source) {
		BufferedImage result = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < source.getHeight(); y++) {
			for (int x = 0; x < source.getWidth(); x++) {
				int rgb = source.getRGB(x, y);
				if ((rgb >>> 24) == 0) continue;
				int v = (((rgb >>> 16) & 255) * 2 + ((rgb >>> 8) & 255) * 4 + (rgb & 255)) / 7;
				int moss = (x * 17 + y * 29) % 9;
				result.setRGB(x, y, (rgb & 0xff000000) | (v * 3 / 4 + 7) << 16 | (v * 3 / 4 + 16 + moss) << 8 | (v * 3 / 4 + 12));
			}
		}
		return result;
	}

	static BufferedImage foreground(StudyTreatment style) {
		int h = style.sceneHeight;
		BufferedImage image = new BufferedImage(WIDTH, h, BufferedImage.TYPE_INT_ARGB_PRE);
		Graphics2D g = image.createGraphics();
		if (style == StudyTreatment.CHRONICLE) {
			g.setColor(new Color(100, 73, 40, 105));
			g.drawLine(7, 142, 207, 142);
			g.dispose();
			return image;
		}
		boolean old = style == StudyTreatment.AUTHENTIC;
		int shore = h - (old ? 22 : 32);
		rock(g, -4, shore + 6, 43, 44, old ? 0x524a37 : 0x31473f);
		rock(g, 32, shore + 23, 49, 37, old ? 0x443e2f : 0x30473a);
		rock(g, 205, shore + 12, 47, 64, old ? 0x514631 : 0x3c5246);
		rock(g, 182, h - 2, 49, 33, old ? 0x433a29 : 0x2a4138);
		Random random = new Random(13);
		for (int i = 0; i < (old ? 28 : 66); i++) {
			int x = i % 2 == 0 ? random.nextInt(42) : 174 + random.nextInt(41);
			int y = shore + random.nextInt(30), stem = 3 + random.nextInt(old ? 16 : 34);
			int bend = random.nextInt(11) - 5;
			g.setColor(color(i % 3 == 0 ? 0x879266 : i % 3 == 1 ? 0x324d40 : 0x233a2a));
			g.drawLine(x, y, x + bend, y - stem);
			if (i % 4 == 0) g.fillOval(x + bend - 1, y - stem - 2, 3, 4);
		}
		if (!old) {
			poly(g, 0x261e15, 18, h - 30, 20, h - 68, 24, h - 70, 23, h - 30);
			poly(g, 0x796342, 19, h - 70, 25, h - 73, 30, h - 67, 28, h - 58, 20, h - 59);
		}
		g.dispose();
		return image;
	}

	static void motion(Graphics2D g, StudyTreatment treatment, double t) {
		int h = treatment.sceneHeight;
		int surface = treatment == StudyTreatment.CHRONICLE ? 125 : treatment == StudyTreatment.AUTHENTIC ? 132 : 193;
		g.setColor(color(treatment == StudyTreatment.CHRONICLE ? 0x715a36 : 0xb0c786));
		for (int i = 0; i < 14; i++) {
			double shift = t * (.22 + i * .006) + i * .619;
			double p = shift - Math.floor(shift);
			int y = surface + (i * 17) % 21, x = (i * 41 + (int) (17 * p)) % WIDTH;
			g.setComposite(AlphaComposite.SrcOver.derive((float) (.33 * Math.sin(Math.PI * p))));
			g.drawLine(x, y, x + 7 + i % 13, y);
		}
		g.setComposite(AlphaComposite.SrcOver);
	}

	static BufferedImage lantern() { return LANTERN; }

	private static BufferedImage makeLantern() {
		BufferedImage image = new BufferedImage(44, 44, BufferedImage.TYPE_INT_ARGB_PRE);
		Graphics2D g = image.createGraphics();
		glow(g, 22, 22, 22, 0xffba55, 155);
		g.dispose();
		return image;
	}

	static void glow(Graphics2D g, int x, int y, int radius, int rgb, int alpha) {
		Color center = new Color((alpha << 24) | rgb, true);
		g.setPaint(new RadialGradientPaint(x, y, radius, new float[] {0, 1}, new Color[] {center, TRANSPARENT}));
		g.fillOval(x - radius, y - radius, radius * 2, radius * 2);
	}

	private static void branch(Graphics2D g, int x, int y, int h, int color) {
		poly(g, color, x-6,y, x+2,y-h/3, x-9,y-h/2, x-15,y-h*3/4, x-5,y-h*2/3,
			x+3,y-h/2, x+13,y-h*7/8, x+16,y-h, x+17,y-h*4/5,
			x+13,y-h/2, x+21,y-h*7/10, x+27,y-h*3/4, x+25,y-h*2/3, x+14,y-h/3, x+12,y);
	}

	private static void land(Graphics2D g, int[] xy, int end, int rgb) {
		Path2D path = new Path2D.Float();
		path.moveTo(xy[0], (xy[1] - 55) * .62 + end);
		for (int i = 2; i < xy.length; i += 2) path.lineTo(xy[i], (xy[i+1] - 55) * .62 + end);
		path.lineTo(WIDTH, end + 32);
		path.lineTo(0, end + 32);
		path.closePath();
		g.setColor(color(rgb));
		g.fill(path);
	}

	private static void rock(Graphics2D g, int x, int y, int w, int h, int tone) {
		poly(g, tone, x-w/2,y, x-w/3,y-h/2, x+w/5,y-h*4/5, x+w/2,y-h/2, x+w/2,y+3, x,y+8);
		poly(g, tone + 0x17160e, x-w/3,y-h/2, x+w/5,y-h*4/5, x+w/2,y-h/2, x+w/8,y-h/3, x-w/5,y-h/4);
		poly(g, tone - 0x101110, x-w/2,y, x-w/5,y-h/4, x+w/8,y-h/3, x+w/3,y-3, x,y+8);
	}

	private static Color color(int rgb) { return new Color(rgb); }

	private static void poly(Graphics2D g, int rgb, int... points) {
		Polygon p = new Polygon();
		for (int i = 0; i < points.length; i+=2) p.addPoint(points[i], points[i+1]);
		g.setColor(color(rgb));
		g.fillPolygon(p);
	}
}
