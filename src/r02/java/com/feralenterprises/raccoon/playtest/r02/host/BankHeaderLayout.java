package com.feralenterprises.raccoon.playtest.r02.host;

import java.awt.Rectangle;
import java.util.List;

/** Fits the bank preparation controls into free space in the bank header. */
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

	public static Placement place(Rectangle header, Rectangle text, List<Rectangle> obstacles, int preferredX,
			int y, int height, int iconWidth, int gap) {
		if (header == null || text == null || height <= 0) return new Placement(null, null);
		Rectangle pair = new Rectangle(preferredX, y, 2 * iconWidth + gap, height);
		if (free(pair, header, text, obstacles)) {
			return new Placement(new Rectangle(preferredX, y, iconWidth, height),
				new Rectangle(preferredX + iconWidth + gap, y, iconWidth, height));
		}
		Rectangle outfit = find(header, text, obstacles, null, y, height, iconWidth, gap);
		Rectangle prePot = outfit == null ? null : find(header, text, obstacles, outfit, y, height, iconWidth, gap);
		return new Placement(outfit, prePot);
	}

	private static Rectangle find(Rectangle header, Rectangle text, List<Rectangle> obstacles, Rectangle other,
			int y, int height, int width, int gap) {
		Rectangle reserved = other == null ? null : new Rectangle(other.x - gap, other.y, other.width + 2 * gap, other.height);
		Rectangle box = new Rectangle(0, y, width, height);
		for (int x = header.x + header.width - gap - width; x >= header.x + gap; x--) {
			box.x = x;
			if ((reserved == null || !box.intersects(reserved)) && free(box, header, text, obstacles)) return box;
		}
		return null;
	}
	private static boolean free(Rectangle box, Rectangle header, Rectangle text, List<Rectangle> obstacles) {
		if (!header.contains(box) || box.intersects(text)) return false;
		for (Rectangle obstacle : obstacles) if (obstacle.intersects(box)) return false;
		return true;
	}
}
