package com.feralenterprises.raccoon.ui.waystation;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.font.FontRenderContext;
import java.awt.font.TextLayout;
import java.awt.geom.Rectangle2D;

/**
 * Measured text (B.2). Uses {@link TextLayout}, which lays out the real fallback runs of a composite font, so the box
 * includes the ascent/descent and ink of every face actually used (e.g. Ł from the logical fallback beside RuneScape
 * glyphs), plus the 1 px drop shadow and a 1 px clearance for device-scale hinting on each side.
 */
public final class TextBox {
	public static final FontRenderContext FRC = new FontRenderContext(null, false, false);
	public final String text;
	public final Font font;
	final TextLayout layout;
	/** Distance from the top of the box to the baseline, and from the baseline to the bottom. */
	public final int top, bottom;
	/** Horizontal extent from the pen origin, including ink overhang and the shadow. */
	public final int left, width;

	private TextBox(String text, Font font) {
		this.text = text;
		this.font = font;
		if (text.isEmpty()) {
			layout = null;
			java.awt.font.LineMetrics lm = font.getLineMetrics("Xg", FRC);
			top = (int) Math.ceil(lm.getAscent()) + 1;
			bottom = (int) Math.ceil(lm.getDescent()) + 2;
			left = 0;
			width = 0;
			return;
		}
		layout = new TextLayout(text, font, FRC);
		Rectangle2D ink = layout.getBounds();
		double asc = Math.max(layout.getAscent(), -ink.getY());
		double desc = Math.max(layout.getDescent(), ink.getMaxY());
		top = (int) Math.ceil(asc) + 1;
		bottom = (int) Math.ceil(desc) + 1 + 1;
		left = (int) Math.max(0, Math.ceil(-ink.getX())) + 1;
		width = left + (int) Math.ceil(Math.max(layout.getAdvance(), ink.getMaxX())) + 1 + 1;
	}

	public static TextBox of(String text, Font font) { return new TextBox(text == null ? "" : text, font); }

	public int height() { return top + bottom; }

	/** Draws with the pen at (x + left, boxTop + top) so all ink and the shadow stay inside the measured box. */
	public void draw(Graphics2D g, int x, int boxTop, Color fg, Color shadow) {
		if (layout == null) return;
		float px = x + left, py = boxTop + top;
		g.setColor(shadow);
		layout.draw(g, px + 1, py + 1);
		g.setColor(fg);
		layout.draw(g, px, py);
	}

	/** Longest prefix + ellipsis whose measured box fits the width (never squeezes glyphs). */
	public static TextBox fit(String s, Font f, int width) {
		TextBox full = of(s, f);
		if (full.width <= width) return full;
		String e = "…";
		int lo = 0, hi = s.length();
		while (lo < hi) {
			int mid = (lo + hi + 1) / 2;
			if (of(s.substring(0, mid) + e, f).width <= width) lo = mid; else hi = mid - 1;
		}
		TextBox t = of(lo == 0 ? e : s.substring(0, lo) + e, f);
		return t.width <= width ? t : of("", f);
	}
}
