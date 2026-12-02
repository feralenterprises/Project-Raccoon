package com.feralenterprises.raccoon.playtest.r02.panel.outfit;

import com.feralenterprises.raccoon.ui.r02.R02Skin;
import com.feralenterprises.raccoon.ui.r02.env.Environment;
import com.feralenterprises.raccoon.ui.theme.Tokens;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.MultipleGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.TexturePaint;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import javax.swing.JComponent;

/**
 * Outfitter's per-encounter card painting, transcribed from the approved master's contextual theme layer
 * ({@code :is(#route,#activity) .of-card}, {@code .of-card .sectionhead}, {@code .of-gear}). Every colour comes from the
 * selected encounter's {@link Environment} tokens, so each boss gets its own palette instead of one of three tints.
 */
final class OutfitTheme {
	private OutfitTheme() { }

	private static final int RADIUS = 5;
	private static final Color BORDER_MIX = new Color(0x1d1c16);

	/**
	 * Card body ({@code .of-card}: 140deg face 75% to ink 94% over the surface at 180 px) or, for the equipment card,
	 * the recessed scene ({@code .of-gear}: tint glow and ink fade over the encounter scene), plus the head band
	 * ({@code .sectionhead}: 95deg face 80%, tint 50%, ink 70% over the surface at 160 px, edge rule).
	 */
	static void paintCard(Graphics g0, JComponent card, Environment env, R02Skin skin, boolean scene, JComponent heading,
		BufferedImage fallbackScene, BufferedImage fallbackSurface) {
		Graphics2D g = (Graphics2D) g0.create();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		int w = card.getWidth(), h = card.getHeight();
		Shape box = new RoundRectangle2D.Double(0.5, 0.5, w - 1, h - 1, RADIUS * 2, RADIUS * 2);
		g.clip(box);
		BufferedImage surface = image(skin, env, "--surface", fallbackSurface);
		g.setColor(env.ink);
		g.fillRect(0, 0, w, h);
		if (scene) {
			BufferedImage sceneArt = image(skin, env, "--encounter-scene", fallbackScene);
			if (sceneArt != null) cover(g, sceneArt, w, h);
			else if (surface != null) tile(g, surface, w, h, 180);
			// linear-gradient(0deg, ink 85%, ink 42% 50%, ink 75%)
			g.setPaint(linear(w, h, 0, new float[] {0f, 0.5f, 1f},
				new Color[] {alpha(env.ink, 0.85), alpha(env.ink, 0.42), alpha(env.ink, 0.75)}));
			g.fillRect(0, 0, w, h);
			// radial-gradient(ellipse at 50% 43%, tint 56%, transparent 60%)
			paintEllipseGlow(g, w, h, 0.5, 0.43, alpha(env.tint, 0.56), 0.60);
		} else {
			if (surface != null) tile(g, surface, w, h, 180);
			g.setPaint(linear(w, h, 140, new float[] {0f, 1f}, new Color[] {alpha(env.face, 0.75), alpha(env.ink, 0.94)}));
			g.fillRect(0, 0, w, h);
		}
		if (heading != null && heading.isVisible()) {
			int bottom = Math.min(h, heading.getY() + heading.getHeight() - (9 - Tokens.GAP));
			if (bottom > 1) {
				Rectangle band = new Rectangle(0, 0, w, bottom);
				Shape clip = g.getClip();
				g.clip(band);
				g.setColor(env.ink);
				g.fill(band);
				if (surface != null) tile(g, surface, w, bottom, 160);
				g.setPaint(linear(w, bottom, 95, new float[] {0f, 0.5f, 1f},
					new Color[] {alpha(env.face, 0.80), alpha(env.tint, 0.50), alpha(env.ink, 0.70)}));
				g.fill(band);
				// .sectionhead:after sheen: inset metal highlight at the top, dark at the foot
				g.setPaint(linear(w, bottom, 180, new float[] {0f, 0.4f, 0.75f, 1f},
					new Color[] {new Color(255, 255, 255, 0x15), new Color(255, 255, 255, 0), new Color(0, 0, 0, 0x33), new Color(255, 255, 255, 0x0b)}));
				g.fill(band);
				g.setColor(alpha(env.metal, 0.5));
				g.fillRect(0, 1, w, 1);
				g.setClip(clip);
				g.setColor(env.edge);
				g.fillRect(0, bottom - 1, w, 1);
			}
		}
		// inset 0 0 0 1px #ffffff0a
		g.setColor(new Color(255, 255, 255, 0x0a));
		g.draw(new RoundRectangle2D.Double(1.5, 1.5, w - 3, h - 3, RADIUS * 2 - 2, RADIUS * 2 - 2));
		g.dispose();
	}

	/** The card border in the environment's edge (border-color: color-mix(edge 70%, #1d1c16)), drawn above children. */
	static void paintCardEdge(Graphics g0, JComponent card, Environment env) {
		Graphics2D g = (Graphics2D) g0.create();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setColor(mix(env.edge, BORDER_MIX, 0.70));
		g.setStroke(new BasicStroke(1f));
		g.draw(new RoundRectangle2D.Double(0.5, 0.5, card.getWidth() - 1, card.getHeight() - 1, RADIUS * 2, RADIUS * 2));
		g.dispose();
	}

	private static BufferedImage image(R02Skin skin, Environment env, String role, BufferedImage fallback) {
		String name = env.art.get(role);
		BufferedImage img = name == null ? null : skin.image(name);
		return img != null ? img : fallback;
	}

	/** CSS {@code center/cover}. */
	private static void cover(Graphics2D g, BufferedImage img, int w, int h) {
		double s = Math.max(w / (double) img.getWidth(), h / (double) img.getHeight());
		int dw = (int) Math.ceil(img.getWidth() * s), dh = (int) Math.ceil(img.getHeight() * s);
		g.drawImage(img, (w - dw) / 2, (h - dh) / 2, dw, dh, null);
	}

	/** CSS {@code center/<size>px} repeat: tiles of the given width, anchored on the box centre. */
	private static void tile(Graphics2D g, BufferedImage img, int w, int h, int size) {
		double th = size * img.getHeight() / (double) img.getWidth();
		double ox = w / 2.0 - size / 2.0, oy = h / 2.0 - th / 2.0;
		g.setPaint(new TexturePaint(img, new Rectangle2D.Double(ox, oy, size, th)));
		g.fillRect(0, 0, w, h);
	}

	/** CSS linear-gradient at {@code deg} (0 = to top, 90 = to right) across a w x h box. */
	static LinearGradientPaint linear(int w, int h, double deg, float[] stops, Color[] colors) {
		double a = Math.toRadians(deg), dx = Math.sin(a), dy = -Math.cos(a);
		double len = Math.abs(w * dx) + Math.abs(h * dy);
		double cx = w / 2.0, cy = h / 2.0;
		Point2D start = new Point2D.Double(cx - dx * len / 2, cy - dy * len / 2), end = new Point2D.Double(cx + dx * len / 2, cy + dy * len / 2);
		if (start.distance(end) < 1e-3) end = new Point2D.Double(start.getX(), start.getY() + 1);
		return new LinearGradientPaint(start, end, stops, colors, MultipleGradientPaint.CycleMethod.NO_CYCLE);
	}

	/** radial-gradient(ellipse farthest-corner at fx fy, inner, transparent stop). */
	private static void paintEllipseGlow(Graphics2D g, int w, int h, double fx, double fy, Color inner, double stop) {
		double cx = w * fx, cy = h * fy;
		double rx = Math.max(cx, w - cx) * Math.sqrt(2), ry = Math.max(cy, h - cy) * Math.sqrt(2);
		if (rx <= 0 || ry <= 0) return;
		AffineTransform t = new AffineTransform();
		t.translate(cx, cy);
		t.scale(rx, ry);
		RadialGradientPaint p = new RadialGradientPaint(new Point2D.Double(0, 0), 1f, new Point2D.Double(0, 0),
			new float[] {0f, (float) stop}, new Color[] {inner, alpha(inner, 0)}, MultipleGradientPaint.CycleMethod.NO_CYCLE,
			MultipleGradientPaint.ColorSpaceType.SRGB, t);
		g.setPaint(p);
		g.fillRect(0, 0, w, h);
	}

	static Color alpha(Color c, double a) {
		return new Color(c.getRed(), c.getGreen(), c.getBlue(), (int) Math.round(Math.max(0, Math.min(1, a)) * 255));
	}

	static Color mix(Color a, Color b, double wa) {
		return new Color((int) Math.round(a.getRed() * wa + b.getRed() * (1 - wa)), (int) Math.round(a.getGreen() * wa + b.getGreen() * (1 - wa)),
			(int) Math.round(a.getBlue() * wa + b.getBlue() * (1 - wa)));
	}
}
