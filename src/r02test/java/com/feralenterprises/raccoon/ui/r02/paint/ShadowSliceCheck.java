package com.feralenterprises.raccoon.ui.r02.paint;

import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/** P0-02 test access: renders every approved shadowed style tall, sliced and full-height, and compares pixels. */
public final class ShadowSliceCheck {
	private ShadowSliceCheck() { }

	private static BufferedImage draw(BoxStyle st, int w, int h, double s, double oy, Object interpolation, boolean slicing, boolean[] hintKept) {
		boolean was = BoxShadow.SLICING;
		BoxShadow.SLICING = slicing;
		try {
			PaintCache.SHARED.clear();
			BufferedImage img = new BufferedImage((int) Math.ceil((w + 60) * s), (int) Math.ceil((h + 60) * s), BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = img.createGraphics();
			g.scale(s, s);
			if (interpolation != null) g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, interpolation);
			Object before = g.getRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION);
			st.paint(g, new Rectangle2D.Double(30.3, 30 + oy, w, h), n -> null);
			if (hintKept != null && !java.util.Objects.equals(before, g.getRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION))) hintKept[0] = false;
			g.dispose();
			return img;
		} finally {
			BoxShadow.SLICING = was;
		}
	}

	/**
	 * "STYLE scale origin interpolation height" for every case whose sliced render differs from the full render; empty
	 * when identical. Covers integer and fractional display scales (Windows 125%, 150%), fractional box origins and a
	 * caller-set bilinear interpolation.
	 */
	public static List<String> differences(int width, int[] heights, double[] scales) throws IllegalAccessException {
		List<String> out = new ArrayList<>();
		Object[] interps = {null, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR};
		for (java.lang.reflect.Field f : R02Styles.class.getFields()) {
			if (f.getType() != BoxStyle.class) continue;
			BoxStyle st = (BoxStyle) f.get(null);
			if (st.shadow.isEmpty()) continue;
			for (double s : scales) for (double oy : new double[] {0, 0.5, 0.75}) for (Object in : interps) for (int h : heights) {
				BufferedImage a = draw(st, width, h, s, oy, in, true, null), b = draw(st, width, h, s, oy, in, false, null);
				boolean same = true;
				for (int y = 0; y < a.getHeight() && same; y++) for (int x = 0; x < a.getWidth(); x++) if (a.getRGB(x, y) != b.getRGB(x, y)) { same = false; break; }
				if (!same) out.add(f.getName() + " " + s + "x y+" + oy + (in == null ? "" : " bilinear") + " " + h + "px");
			}
		}
		return out;
	}

	/** Whether painting a sliced tall shadow leaves the caller's interpolation hint as it was (also when it was unset). */
	public static boolean hintsKept() throws IllegalAccessException {
		boolean[] kept = {true};
		for (java.lang.reflect.Field f : R02Styles.class.getFields()) {
			if (f.getType() != BoxStyle.class || ((BoxStyle) f.get(null)).shadow.isEmpty()) continue;
			for (Object in : new Object[] {null, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR}) draw((BoxStyle) f.get(null), 225, 4000, 2, 0, in, true, kept);
		}
		return kept[0];
	}

	public static int shadowedStyles() throws IllegalAccessException {
		int n = 0;
		for (java.lang.reflect.Field f : R02Styles.class.getFields()) if (f.getType() == BoxStyle.class && !((BoxStyle) f.get(null)).shadow.isEmpty()) n++;
		return n;
	}

	/** Pre-fix behaviour switch for the performance comparison. */
	public static void slicing(boolean on) { BoxShadow.SLICING = on; }
}
