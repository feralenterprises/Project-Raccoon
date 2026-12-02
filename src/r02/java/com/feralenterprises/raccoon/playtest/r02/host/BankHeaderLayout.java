package com.feralenterprises.raccoon.playtest.r02.host;

import java.awt.Rectangle;
import java.util.List;

/** Keeps the bank preparation controls beside the settings wrench. */
public final class BankHeaderLayout {
	private BankHeaderLayout() { }

	public static final class Placement {
		public final Rectangle outfit, prePot;

		private Placement(Rectangle outfit, Rectangle prePot) {
			this.outfit = outfit;
			this.prePot = prePot;
		}

		public boolean none() { return outfit == null; }
		public boolean isCompact() { return outfit != null && prePot == null; }
	}

	public static Placement place(Rectangle header, Rectangle text, List<Rectangle> obstacles, int nextToSettings,
			int y, int height, int iconWidth, int gap) {
		if (header == null || text == null || height <= 0) return new Placement(null, null);
		Rectangle outfit = new Rectangle(nextToSettings, y, iconWidth, height);
		if (!free(outfit, header, text, obstacles)) return new Placement(null, null);
		Rectangle prePot = new Rectangle(nextToSettings + iconWidth + gap, y, iconWidth, height);
		return new Placement(outfit, free(prePot, header, text, obstacles) ? prePot : null);
	}

	private static boolean free(Rectangle box, Rectangle header, Rectangle text, List<Rectangle> obstacles) {
		if (!header.contains(box) || box.intersects(text)) return false;
		for (Rectangle obstacle : obstacles) if (obstacle.intersects(box)) return false;
		return true;
	}
}
