package com.feralenterprises.raccoon.ui.r02.paint;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;

/** The polished card's bronze corner brackets: four L-shapes of 1 px strokes, inset from the card edge. */
public final class Brackets {
	public static final Color COLOR = com.feralenterprises.raccoon.ui.r02.skin.Ink.of(226, 190, 118, 179); // rgba(226,190,118,.70)
	public static final int INSET = 2, LENGTH = 9;

	private Brackets() { }

	public static void paint(Graphics2D g, Rectangle2D r, Color color, int inset, int length) {
		g.setColor(color);
		double x0 = r.getX() + inset, y0 = r.getY() + inset, x1 = r.getMaxX() - inset - 1, y1 = r.getMaxY() - inset - 1;
		fill(g, x0, y0, length, 1); fill(g, x0, y0, 1, length);
		fill(g, x1 - length + 1, y0, length, 1); fill(g, x1, y0, 1, length);
		fill(g, x0, y1, length, 1); fill(g, x0, y1 - length + 1, 1, length);
		fill(g, x1 - length + 1, y1, length, 1); fill(g, x1, y1 - length + 1, 1, length);
	}

	public static void paint(Graphics2D g, Rectangle2D r) { paint(g, r, COLOR, INSET, LENGTH); }

	private static void fill(Graphics2D g, double x, double y, double w, double h) { g.fill(new Rectangle2D.Double(x, y, w, h)); }
}
