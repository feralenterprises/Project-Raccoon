package com.feralenterprises.raccoon.playtest.r02.panel.home;

import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.r02.R02Look;
import com.feralenterprises.raccoon.ui.r02.R02Skin;
import com.feralenterprises.raccoon.ui.r02.env.Motion;
import com.feralenterprises.raccoon.ui.r02.env.SceneArt;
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
import java.awt.TexturePaint;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import javax.swing.JComponent;
import javax.swing.JPanel;

/**
 * Home's burrow-entrance footer (approved {@code #scroll .footer}): the masked burrow entrance over packed earth, ivy at
 * both top corners, mushrooms, grass and the cooking tripod, foreground grass, the "View account profile" action and
 * fireflies. Polish motion: the ivy sways (7 s, right -2.5 s), the grass bends (5 s, front-left -1.7 s), the tripod
 * fire flickers (1.4 s, steps(6)), the entrance glows (5 s) and eight fireflies wander. Art comes from the approved
 * art pack by name; a piece that is not loaded is simply not drawn. Geometry is the master's at 225 px wide.
 */
final class BurrowFooter extends JPanel implements HeightForWidth {
	static final int HEIGHT = 188;
	/** Top of the action bar: the master's .profile-action sits at y 136 (the bar adds its 4 px top inset). */
	private static final int ACTION_TOP = 132;

	private final UiContext ui;
	private final JComponent action;

	BurrowFooter(UiContext ui, JComponent actionBar) {
		super(null);
		this.ui = ui;
		this.action = actionBar;
		setOpaque(false);
		setName("home-burrow-footer");
		add(actionBar);
		getAccessibleContext().setAccessibleName("Burrow entrance");
		Motion.animate(this, ui, null);
	}

	/** True when the approved look is attached (otherwise Home keeps the plain action bar). */
	static boolean available(UiContext ui) { return R02Look.of(ui) != null; }

	private int actionHeight(int width) {
		return action instanceof HeightForWidth ? ((HeightForWidth) action).heightForWidth(width) : action.getPreferredSize().height;
	}

	@Override public int heightForWidth(int width) { return Math.max(HEIGHT, ACTION_TOP + actionHeight(width) + 17); }
	@Override public Dimension getPreferredSize() { return new Dimension(225, heightForWidth(225)); }
	@Override public int minimumContentWidth() { return action instanceof HeightForWidth ? ((HeightForWidth) action).minimumContentWidth() : 1; }
	@Override public void doLayout() { action.setBounds(0, ACTION_TOP, getWidth(), actionHeight(getWidth())); }

	private BufferedImage art(R02Skin skin, String name) { return skin.image(name); }

	@Override
	protected void paintComponent(Graphics g0) {
		R02Look look = R02Look.of(ui);
		if (look == null) return;
		R02Skin skin = look.skin;
		Graphics2D g = (Graphics2D) g0.create();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		int w = getWidth(), h = getHeight();
		double t = Motion.seconds(ui);
		boolean still = Motion.still(ui);
		Color shade = new Color(19, 19, 13, 85);

		// .footer background: radial-gradient(at 50% 48%, rgba(143,119,79,.15), transparent 70%)
		radial(g, w, h, 0.5, 0.48, new Color(143, 119, 79, 38), 0.70);

		// z1 .earth: bottom 84 px of packed earth (110 px tiles) under a soft wash, faded in from the top (mask 0 -> 30%)
		BufferedImage earth = art(skin, "PR-035_packed_earth");
		if (earth != null) {
			int eh = 84, ey = h - eh;
			BufferedImage layer = new BufferedImage(Math.max(1, w), eh, BufferedImage.TYPE_INT_ARGB);
			Graphics2D lg = layer.createGraphics();
			lg.setPaint(new TexturePaint(earth, new Rectangle2D.Double(w / 2.0 - 55, eh / 2.0 - 55, 110, 110)));
			lg.fillRect(0, 0, w, eh);
			lg.setPaint(new LinearGradientPaint(0, eh, 0, 0, new float[] {0f, 1f}, new Color[] {new Color(39, 37, 27, 80), new Color(39, 37, 27, 16)}));
			lg.fillRect(0, 0, w, eh);
			lg.setComposite(java.awt.AlphaComposite.DstIn);
			lg.setPaint(new LinearGradientPaint(0, 0, 0, eh, new float[] {0f, 0.3f, 1f}, new Color[] {new Color(0, 0, 0, 0), Color.BLACK, Color.BLACK}));
			lg.fillRect(0, 0, w, eh);
			lg.dispose();
			Place.at(0, ey, w, eh).fill().opacity(0.95).paint(g, layer);
		}

		// z1 ivy: left (hanging vines) and right (creeping ivy, mirrored), swaying about their tops
		Place.at(-4, -12, 69, 72).opacity(0.98).origin(0.5, 0).rotate(still ? 0 : Motion.sway(t, 7, 0))
			.shadow(0, 2, 2, shade).paint(g, art(skin, "PR-041_hanging_vines"));
		Place.at(w - 61, -7, 68, 64).opacity(0.93).flip().origin(0.5, 0).rotate(still ? 0 : -Motion.sway(t, 7, -2.5))
			.shadow(0, 2, 2, shade).paint(g, art(skin, "PR-052_creeping_ivy"));

		// z2 the burrow entrance, masked to its matte, with its slow glow (rp-flicker 5 s)
		BufferedImage entrance = art(skin, "SIG-03_burrow_entrance");
		if (entrance != null) {
			BufferedImage e = SceneArt.masked(entrance, art(skin, "m-entrance"));
			if (!still) e = SceneArt.brightness(e, Motion.flicker(t, 5, 0));
			int ew = Math.min(225, w);
			Place.at((w - ew) / 2.0, 4, ew, 127).paint(g, e);
		}

		// z3 scenery: mushrooms, grass, the cooking tripod (rp-flicker 1.4 s steps(6)), foreground grass
		BufferedImage grass = art(skin, "PR-046_grass_and_weeds");
		Place.at(w - 43, 105, 44, 35).shadow(0, 2, 2, shade).paint(g, art(skin, "PR-045_mushroom_cluster"));
		Place.at(-3, 99, 36, 38).origin(0.5, 1).skewX(still ? 0 : Motion.grass(t, 5, 0)).shadow(0, 2, 2, shade).paint(g, grass);
		BufferedImage tripod = art(skin, "PR-068_cooking_tripod");
		if (tripod != null && !still) tripod = SceneArt.brightness(tripod, Motion.flicker(t, 1.4, 6));
		Place.at(26, 102, 22, 28).shadow(0, 2, 2, shade).paint(g, tripod);
		Place.at(-4, h - 39, 47, 42).opacity(0.90).origin(0.5, 1).skewX(still ? 0 : Motion.grass(t, 5, -1.7)).shadow(0, 2, 2, shade).paint(g, grass);
		Place.at(w - 43, h - 39, 47, 42).opacity(0.90).flip().origin(0.5, 1).skewX(still ? 0 : -Motion.grass(t, 5, 0)).shadow(0, 2, 2, shade).paint(g, grass);
		g.dispose();
	}

	/** z5: the action is a child; the fireflies drift over everything (8, .rp-flies over the footer). */
	@Override
	protected void paintChildren(Graphics g) {
		super.paintChildren(g);
		if (R02Look.of(ui) == null || Motion.still(ui)) return;
		Motion.fireflies((Graphics2D) g, new Rectangle2D.Double(0, 0, getWidth(), getHeight()), Motion.seconds(ui), 8);
	}

	static void radial(Graphics2D g, int w, int h, double fx, double fy, Color inner, double stop) {
		double cx = w * fx, cy = h * fy, rx = Math.max(cx, w - cx) * Math.sqrt(2), ry = Math.max(cy, h - cy) * Math.sqrt(2);
		if (rx <= 0 || ry <= 0) return;
		AffineTransform at = new AffineTransform();
		at.translate(cx, cy);
		at.scale(rx, ry);
		g.setPaint(new RadialGradientPaint(new Point2D.Double(0, 0), 1f, new Point2D.Double(0, 0), new float[] {0f, (float) stop},
			new Color[] {inner, new Color(inner.getRed(), inner.getGreen(), inner.getBlue(), 0)}, MultipleGradientPaint.CycleMethod.NO_CYCLE,
			MultipleGradientPaint.ColorSpaceType.SRGB, at));
		g.fillRect(0, 0, w, h);
	}
}
