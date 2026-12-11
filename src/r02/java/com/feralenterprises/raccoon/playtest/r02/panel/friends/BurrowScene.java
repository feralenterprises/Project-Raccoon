package com.feralenterprises.raccoon.playtest.r02.panel.friends;

import com.feralenterprises.raccoon.playtest.r02.shared.SceneArt;
import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.r02.R02Look;
import com.feralenterprises.raccoon.ui.r02.R02Skin;
import com.feralenterprises.raccoon.ui.r02.env.Motion;
import com.feralenterprises.raccoon.ui.r02.env.SceneArt.Place;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.MultipleGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleRole;
import javax.swing.JComponent;

/**
 * Feral Friends' burrow clearing (approved {@code #friends .burrow-scene}, 112 px): the gnome-stronghold burrow under a
 * warm sun glow and a green wash, five pets on the ground (Rocky, a chompy chick, a giant squirrel, a baby chinchompa
 * and a tangleroot) and six fireflies. Polish motion: each pet idles (rp-bob 2.8 s; even pets 3.4 s at -1.1 s; the 3rd
 * 2.3 s at -.6 s). Decorative; announced as one image. Art comes from the approved art pack by name.
 */
final class BurrowScene extends JComponent implements HeightForWidth {
	static final int HEIGHT = 112;
	/** Master geometry at its 217 px width: art name, x, y, w, h, mirrored, bob duration, bob delay. */
	private static final Object[][] PETS = {
		{"rail-friends", 50.4, 77.5, 29.0, 21.5, true, 2.8, 0.0},
		{"scene-chompy_chick", 123.5, 78.8, 13.0, 15.3, true, 3.4, -1.1},
		{"scene-giant_squirrel", 173.5, 78.1, 21.0, 24.9, false, 2.3, -0.6},
		{"scene-baby_chinchompa", 95.6, 92.7, 16.0, 15.3, false, 3.4, -1.1},
		{"scene-tangleroot", 18.2, 68.9, 13.0, 20.1, false, 2.8, 0.0},
	};
	private static final double MASTER_W = 217;

	private final UiContext ui;

	BurrowScene(UiContext ui) {
		this.ui = ui;
		setName("friends-burrow-scene");
		setOpaque(false);
		Motion.animate(this, ui, null);
	}

	static boolean available(UiContext ui) { return R02Look.of(ui) != null; }

	@Override public int heightForWidth(int width) { return HEIGHT; }
	@Override public Dimension getPreferredSize() { return new Dimension(217, HEIGHT); }

	@Override
	protected void paintComponent(Graphics g0) {
		R02Look look = R02Look.of(ui);
		if (look == null) return;
		R02Skin skin = look.skin;
		Graphics2D g = (Graphics2D) g0.create();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		int w = getWidth(), h = getHeight();
		g.clipRect(0, 0, w, h);
		g.setColor(new Color(0x2f3a22));
		g.fillRect(0, 0, w, h);
		// url(PR-017) 50% 66% / cover
		BufferedImage bg = skin.image("PR-017_gnome_stronghold");
		if (bg != null) {
			double s = Math.max(w / (double) bg.getWidth(), h / (double) bg.getHeight());
			double dw = bg.getWidth() * s, dh = bg.getHeight() * s;
			g.drawImage(bg, (int) Math.round((w - dw) * 0.5), (int) Math.round((h - dh) * 0.66), (int) Math.ceil(dw), (int) Math.ceil(dh), null);
		}
		// linear-gradient(rgba(238,219,152,.19), rgba(99,136,58,.082) 66%, rgba(112,143,58,.5))
		g.setPaint(new LinearGradientPaint(0, 0, 0, h, new float[] {0f, 0.66f, 1f},
			new Color[] {new Color(238, 219, 152, 48), new Color(99, 136, 58, 21), new Color(112, 143, 58, 128)}));
		g.fillRect(0, 0, w, h);
		// radial-gradient(at 78% 0%, rgba(255,223,141,.396), transparent 66%)
		double cx = w * 0.78, cy = 0, rx = Math.max(cx, w - cx) * Math.sqrt(2), ry = h * Math.sqrt(2);
		AffineTransform at = new AffineTransform();
		at.translate(cx, cy);
		at.scale(rx, ry);
		g.setPaint(new RadialGradientPaint(new Point2D.Double(0, 0), 1f, new Point2D.Double(0, 0), new float[] {0f, 0.66f},
			new Color[] {new Color(255, 223, 141, 101), new Color(255, 223, 141, 0)}, MultipleGradientPaint.CycleMethod.NO_CYCLE,
			MultipleGradientPaint.ColorSpaceType.SRGB, at));
		g.fillRect(0, 0, w, h);

		// The soil and trees meet the page's ink at the top, under the anchored entrance and pets.
		Color edge = ui.palette().panel;
		g.setPaint(new java.awt.GradientPaint(0, 0, edge, 0, h * .42f, SceneArt.alpha(edge, 0)));
		g.fillRect(0, 0, w, h);
		// ::before: the burrow (m-entrance, 77% wide, bottom 18 px up, centred) with a green drop shadow
		int iw = w - 2, ih = h - 2;
		BufferedImage burrow = skin.image("m-entrance");
		if (burrow != null) {
			double bw = iw * 0.77, bh = burrow.getHeight() * bw / burrow.getWidth();
			Place.at(1 + (iw - bw) / 2, 1 + ih - bh - 18, bw, bh).shadow(0, 3, 2, new Color(53, 74, 36)).paint(g, burrow);
		}

		double t = Motion.seconds(ui), sx = w / MASTER_W;
		boolean still = Motion.still(ui);
		Color shadow = new Color(38, 55, 27, 192);
		for (Object[] p : PETS) {
			Place place = Place.at((double) p[1] * sx, (double) p[2], (double) p[3], (double) p[4])
				.translateY(still ? 0 : Motion.bob(t, (double) p[6], (double) p[7])).shadow(1, 2, 0, shadow);
			if ((boolean) p[5]) place.flip();
			place.paint(g, skin.image((String) p[0]));
		}
		// ::after (above the pets): vines at the top right, mushrooms at the bottom left, grass at the bottom right
		corner(g, skin.image("PR-041_hanging_vines"), 46, iw, ih, true, 7, false, -11);
		corner(g, skin.image("PR-045_mushroom_cluster"), 36, iw, ih, false, -4, true, 4);
		corner(g, skin.image("PR-046_grass_and_weeds"), 42, iw, ih, true, 3, true, 4);
		if (!still) Motion.fireflies(g, new Rectangle2D.Double(0, 0, w, h), t, 6);
		g.dispose();
	}

	/** A no-repeat background layer of the given width: x from the left (or right edge + dx), y from the top (or bottom + dy). */
	private static void corner(Graphics2D g, BufferedImage img, double width, int iw, int ih, boolean right, double dx, boolean bottom, double dy) {
		if (img == null) return;
		double hh = img.getHeight() * width / img.getWidth();
		double x = right ? iw - width + dx : dx, y = bottom ? ih - hh + dy : dy;
		Place.at(1 + x, 1 + y, width, hh).fill().paint(g, img);
	}

	@Override
	public AccessibleContext getAccessibleContext() {
		if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {
			@Override public AccessibleRole getAccessibleRole() { return AccessibleRole.ICON; }
			@Override public String getAccessibleName() { return "Woodland burrow with pets on the ground"; }
		};
		return accessibleContext;
	}
}
