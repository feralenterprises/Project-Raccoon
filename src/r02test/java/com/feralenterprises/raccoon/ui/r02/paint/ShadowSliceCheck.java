package com.feralenterprises.raccoon.ui.r02.paint;

import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/** P0-02 test access: renders every approved shadowed style tall, sliced and full-height, and compares pixels. */
public final class ShadowSliceCheck {
	private ShadowSliceCheck() { }

	private static BufferedImage draw(BoxStyle st, int w, int h, int s, boolean slicing) {
		boolean was = BoxShadow.SLICING;
		BoxShadow.SLICING = slicing;
		try {
			PaintCache.SHARED.clear();
			BufferedImage img = new BufferedImage((w + 60) * s, (h + 60) * s, BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = img.createGraphics();
			g.scale(s, s);
			st.paint(g, new Rectangle2D.Double(30, 30, w, h), n -> null);
			g.dispose();
			return img;
		} finally {
			BoxShadow.SLICING = was;
		}
	}

	/** "STYLE scale height" for every case whose sliced render differs from the full render; empty when identical. */
	public static List<String> differences(int width, int[] heights, int[] scales) throws IllegalAccessException {
		List<String> out = new ArrayList<>();
		for (java.lang.reflect.Field f : R02Styles.class.getFields()) {
			if (f.getType() != BoxStyle.class) continue;
			BoxStyle st = (BoxStyle) f.get(null);
			if (st.shadow.isEmpty()) continue;
			for (int s : scales) for (int h : heights) {
				BufferedImage a = draw(st, width, h, s, true), b = draw(st, width, h, s, false);
				boolean same = true;
				for (int y = 0; y < a.getHeight() && same; y++) for (int x = 0; x < a.getWidth(); x++) if (a.getRGB(x, y) != b.getRGB(x, y)) { same = false; break; }
				if (!same) out.add(f.getName() + " " + s + "x " + h + "px");
			}
		}
		return out;
	}

	public static int shadowedStyles() throws IllegalAccessException {
		int n = 0;
		for (java.lang.reflect.Field f : R02Styles.class.getFields()) if (f.getType() == BoxStyle.class && !((BoxStyle) f.get(null)).shadow.isEmpty()) n++;
		return n;
	}

	/** Pre-fix behaviour switch for the performance comparison. */
	public static void slicing(boolean on) { BoxShadow.SLICING = on; }
}
