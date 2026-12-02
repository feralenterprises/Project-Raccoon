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
			int y, int height, int outfitWidth, int shortOutfitWidth, int prePotWidth, int gap) {
		if (header == null || text == null || height <= 0) return new Placement(null, null);
		Rectangle pair = new Rectangle(preferredX, y, outfitWidth + gap + prePotWidth, height);
		if (free(pair, header, text, obstacles)) {
			return new Placement(new Rectangle(preferredX, y, outfitWidth, height),
				new Rectangle(preferredX + outfitWidth + gap, y, prePotWidth, height));
		}
		Rectangle outfit = find(header, text, obstacles, null, y, height, outfitWidth, gap);
		Rectangle prePot = outfit == null ? null : find(header, text, obstacles, outfit, y, height, prePotWidth, gap);
		if (prePot != null) return new Placement(outfit, prePot);

		Rectangle shortOutfit = find(header, text, obstacles, null, y, height, shortOutfitWidth, gap);
		prePot = shortOutfit == null ? null : find(header, text, obstacles, shortOutfit, y, height, prePotWidth, gap);
		if (prePot != null) return new Placement(shortOutfit, prePot);

		// A narrower outfit button can use the space on the other side of the title.
		prePot = find(header, text, obstacles, null, y, height, prePotWidth, gap);
		if (prePot != null) {
			Rectangle separateOutfit = find(header, text, obstacles, prePot, y, height, shortOutfitWidth, gap);
			if (separateOutfit != null) return new Placement(separateOutfit, prePot);
		}
		return new Placement(outfit != null ? outfit : shortOutfit, null);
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
