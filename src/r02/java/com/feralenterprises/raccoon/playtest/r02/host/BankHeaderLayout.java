package com.feralenterprises.raccoon.playtest.r02.host;

import java.awt.Rectangle;
import java.util.List;

/** Prefers the settings wrench and falls back to free space in the same header. */
public final class BankHeaderLayout {
	private BankHeaderLayout() { }

	public static final class Placement {
		public final Rectangle outfit, prePot, titleReservation;

		private Placement(Rectangle outfit, Rectangle prePot) {
			this(outfit, prePot, null);
		}

		private Placement(Rectangle outfit, Rectangle prePot, Rectangle titleReservation) {
			this.outfit = outfit;
			this.prePot = prePot;
			this.titleReservation = titleReservation;
		}

		public boolean none() { return outfit == null; }
		public boolean isCompact() { return outfit != null && prePot == null; }
	}

	public static Placement place(Rectangle header, Rectangle text, List<Rectangle> obstacles, int nextToSettings,
			int y, int height, int iconWidth, int gap) {
		return place(header, text, obstacles, nextToSettings, y, height, iconWidth, gap, null);
	}

	/**
	 * Keeps the preferred pair if the complete title can be centered in a new lane beside it.
	 * Supply a title lane only for native title widgets whose geometry the caller can safely change.
	 * Text bounds include the ink padding. A non-null reservation must be applied before showing the pair.
	 */
	public static Placement place(Rectangle header, Rectangle text, List<Rectangle> obstacles, int nextToSettings,
			int y, int height, int iconWidth, int gap, Rectangle titleLane) {
		if (header == null || text == null || height <= 0) return new Placement(null, null);
		Rectangle outfit = new Rectangle(nextToSettings, y, iconWidth, height);
		boolean outfitFits = free(outfit, header, text, obstacles);
		Rectangle prePot = new Rectangle(nextToSettings + iconWidth + gap, y, iconWidth, height);
		if (outfitFits && free(prePot, header, text, obstacles)) return new Placement(outfit, prePot);

		int pairWidth = 2 * iconWidth + gap;
		Rectangle cluster = new Rectangle(outfit.x, y, pairWidth, height);
		if (titleLane != null && free(cluster, header, obstacles)) {
			Rectangle reservation = reserveTitle(header, titleLane, text.width, obstacles, cluster, gap);
			if (reservation != null) return new Placement(outfit, prePot, reservation);
		}

		Rectangle pair = find(header, text, obstacles, y, height, pairWidth);
		if (pair != null) return pairAt(pair, iconWidth, gap, null);
		if (titleLane != null) {
			// As in the donor, try a free cluster against the movable title before withdrawing the pair.
			for (int x = header.x + header.width - pairWidth; x >= header.x; x--) {
				cluster.x = x;
				if (!free(cluster, header, obstacles)) continue;
				Rectangle reservation = reserveTitle(header, titleLane, text.width, obstacles, cluster, gap);
				if (reservation != null) return pairAt(cluster, iconWidth, gap, reservation);
			}
		}
		return new Placement(outfitFits ? outfit : find(header, text, obstacles, y, height, iconWidth), null);
	}

	private static Placement pairAt(Rectangle pair, int iconWidth, int gap, Rectangle titleReservation) {
		return new Placement(new Rectangle(pair.x, pair.y, iconWidth, pair.height),
			new Rectangle(pair.x + iconWidth + gap, pair.y, iconWidth, pair.height), titleReservation);
	}

	private static Rectangle reserveTitle(Rectangle header, Rectangle titleLane, int textWidth,
			List<Rectangle> obstacles, Rectangle cluster, int gap) {
		int left = Math.max(titleLane.x, cluster.x + cluster.width + gap);
		int right = Math.min(header.x + header.width, titleLane.x + titleLane.width);
		Rectangle lane = new Rectangle(left, titleLane.y, right - left, titleLane.height);
		if (lane.width < textWidth || lane.height <= 0) return null;
		for (Rectangle obstacle : obstacles) {
			if (lane.intersects(obstacle)) right = Math.min(right, obstacle.x - gap);
		}
		lane.width = right - left;
		return lane.width >= textWidth ? lane : null;
	}

	private static Rectangle find(Rectangle header, Rectangle text, List<Rectangle> obstacles,
			int y, int height, int width) {
		Rectangle candidate = new Rectangle(0, y, width, height);
		for (int x = header.x + header.width - width; x >= header.x; x--) {
			candidate.x = x;
			if (free(candidate, header, text, obstacles)) return candidate;
		}
		return null;
	}

	private static boolean free(Rectangle box, Rectangle header, Rectangle text, List<Rectangle> obstacles) {
		return !box.intersects(text) && free(box, header, obstacles);
	}

	private static boolean free(Rectangle box, Rectangle header, List<Rectangle> obstacles) {
		if (!header.contains(box)) return false;
		for (Rectangle obstacle : obstacles) if (obstacle.intersects(box)) return false;
		return true;
	}
}
