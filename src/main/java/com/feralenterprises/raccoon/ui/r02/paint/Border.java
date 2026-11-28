package com.feralenterprises.raccoon.ui.r02.paint;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.List;

/** CSS border widths and colours per side (the layout format {@code "T R B L style color / bottom color"}), parsed once. */
public final class Border {
	public static final Border NONE = new Border(new float[4], new Color[4]);

	private final float[] w; // top right bottom left
	private final Color[] c;

	private Border(float[] w, Color[] c) { this.w = w; this.c = c; }

	public static Border uniform(float width, Color color) { return new Border(new float[] {width, width, width, width}, new Color[] {color, color, color, color}); }

	public static Border bottom(float width, Color color) { return new Border(new float[] {0, 0, width, 0}, new Color[] {color, color, color, color}); }

	public static Border parse(String css) {
		if (css == null) return NONE;
		String[] halves = css.split(" / (?=(top|right|bottom|left) )");
		List<String> p = Css.words(halves[0]);
		float[] w = new float[4];
		for (int i = 0; i < 4; i++) w[i] = Css.length(p.get(i), 0);
		Color main = Css.color(p.get(5));
		Color[] c = {main, main, main, main};
		for (int k = 1; k < halves.length; k++) {
			String[] s = halves[k].trim().split(" ", 2);
			int idx = s[0].equals("top") ? 0 : s[0].equals("right") ? 1 : s[0].equals("bottom") ? 2 : 3;
			c[idx] = Css.color(s[1]);
		}
		return new Border(w, c);
	}

	public float top() { return w[0]; }
	public float right() { return w[1]; }
	public float bottom() { return w[2]; }
	public float left() { return w[3]; }

	public void paint(Graphics2D g, Rectangle2D r, double radius) {
		boolean uniform = w[0] > 0 && w[0] == w[1] && w[1] == w[2] && w[2] == w[3] && c[0].equals(c[1]) && c[1].equals(c[2]) && c[2].equals(c[3]);
		if (uniform) {
			float t = w[0];
			double rr = Math.max(0, radius - t / 2);
			g.setColor(c[0]);
			g.setStroke(new BasicStroke(t));
			g.draw(new RoundRectangle2D.Double(r.getX() + t / 2, r.getY() + t / 2, r.getWidth() - t, r.getHeight() - t, 2 * rr, 2 * rr));
			return;
		}
		if (w[0] > 0) { g.setColor(c[0]); g.fill(new Rectangle2D.Double(r.getX(), r.getY(), r.getWidth(), w[0])); }
		if (w[2] > 0) { g.setColor(c[2]); g.fill(new Rectangle2D.Double(r.getX(), r.getMaxY() - w[2], r.getWidth(), w[2])); }
		if (w[3] > 0) { g.setColor(c[3]); g.fill(new Rectangle2D.Double(r.getX(), r.getY(), w[3], r.getHeight())); }
		if (w[1] > 0) { g.setColor(c[1]); g.fill(new Rectangle2D.Double(r.getMaxX() - w[1], r.getY(), w[1], r.getHeight())); }
	}
}
