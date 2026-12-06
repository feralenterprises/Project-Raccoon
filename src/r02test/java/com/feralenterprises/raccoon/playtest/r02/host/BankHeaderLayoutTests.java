package com.feralenterprises.raccoon.playtest.r02.host;

import java.awt.Rectangle;
import java.util.List;

/**
 * NATIVE-AUDIT-001 F-08 (PAR-05.01), CI-runnable: the bank controls must find room in a title bar that carries RuneLite's
 * Bank-plugin valuation, without covering the title text, its valuation or any visible header widget. Geometry below is
 * proportional to the owner's native bank at 8a14db6 (run-20261201-232409): count box and settings at the left, the
 * close button at the right, title "The Bank of Gielinor (GE: 180M) (HA: 39.3M)" centred. Before the correction the only
 * candidates were beside the settings button, so the controls were placed for the bare title and withdrawn 15 ms later.
 */
public final class BankHeaderLayoutTests {
	private static int checks;
	static final int ICON_WIDTH = 20, GAP = 2;
	static final Rectangle HEADER = new Rectangle(0, 0, 488, 24);
	static final Rectangle COUNT = new Rectangle(4, 2, 26, 20), SETTINGS = new Rectangle(31, 2, 22, 20), CLOSE = new Rectangle(462, 2, 22, 20);

	static Rectangle text(int width) { return new Rectangle(HEADER.x + (HEADER.width - width) / 2 - 4, HEADER.y, width + 8, HEADER.height); }
	private static BankHeaderLayout.Placement place(Rectangle header, Rectangle text, List<Rectangle> obstacles) {
		return BankHeaderLayout.place(header, text, obstacles, SETTINGS.x + SETTINGS.width + GAP, 2, 20,
			ICON_WIDTH, GAP);
	}

	public static void main(String[] args) {
		List<Rectangle> obstacles = List.of(COUNT, SETTINGS, CLOSE);

		// A short title: keep the position beside the settings button when both icons fit.
		Rectangle bare = text(112);
		BankHeaderLayout.Placement p = place(HEADER, bare, obstacles);
		check("bare title: two controls in the original place beside the settings button",
			!p.isCompact() && p.outfit != null && p.outfit.x == SETTINGS.x + SETTINGS.width + GAP);
		clean("bare title", p, bare, obstacles);

		// The owner's stretched bank header, measured in game-canvas units.
		Rectangle valuation = text(281);
		p = place(HEADER, valuation, obstacles);
		check("GE/HA title: both icons are alongside the settings wrench",
			!p.none() && !p.isCompact() && p.outfit.x == SETTINGS.getMaxX() + GAP
				&& p.prePot.x == p.outfit.getMaxX() + GAP && p.prePot.getMaxX() <= valuation.x);
		clean("GE/HA title", p, valuation, obstacles);

		// The first preferred slot is clear, but a header widget blocks the second. A pair still fits on the right.
		Rectangle blockedPrePot = new Rectangle(77, 2, 20, 20);
		List<Rectangle> blockedSecondSlot = List.of(COUNT, SETTINGS, blockedPrePot, CLOSE);
		p = place(HEADER, valuation, blockedSecondSlot);
		check("blocked second preferred slot: Best in Bank and Pre-Pot both move to the free side",
			p.outfit != null && p.prePot != null && p.outfit.x >= valuation.getMaxX()
				&& p.prePot.x == p.outfit.getMaxX() + GAP);
		clean("blocked second preferred slot", p, valuation, blockedSecondSlot);

		// A longer valuation blocks the second wrench slot, but the right side still has room for both.
		Rectangle owner = text(318);
		p = place(HEADER, owner, obstacles);
		check("long title: use the available pair before choosing compact mode",
			p.outfit != null && p.prePot != null && p.outfit.x >= owner.getMaxX()
				&& p.prePot.x == p.outfit.getMaxX() + GAP);
		clean("long title", p, owner, obstacles);

		// With the right-side gap also obstructed, only the compact control fits beside the wrench.
		Rectangle rightControl = new Rectangle(430, 2, 20, 20);
		List<Rectangle> compactObstacles = List.of(COUNT, SETTINGS, rightControl, CLOSE);
		p = place(HEADER, owner, compactObstacles);
		check("no usable pair: the compact control stays at the wrench", p.isCompact() && p.outfit.x == SETTINGS.getMaxX() + GAP);
		clean("compact at wrench", p, owner, compactObstacles);

		Rectangle blocked = new Rectangle(56, 2, 24, 20);
		List<Rectangle> blockedWrench = List.of(COUNT, SETTINGS, blocked, CLOSE);
		p = place(HEADER, valuation, blockedWrench);
		check("blocked wrench slot: both controls move together to the free side",
			p.outfit != null && p.prePot != null && p.outfit.x >= valuation.getMaxX()
				&& p.prePot.x == p.outfit.getMaxX() + GAP);
		clean("blocked wrench slot", p, valuation, blockedWrench);

		Rectangle wideValuation = text(365);
		p = place(HEADER, wideValuation, obstacles);
		check("valuation covers the wrench slot: compact control uses the remaining space",
			p.isCompact() && p.outfit.x >= wideValuation.getMaxX());
		clean("compact fallback", p, wideValuation, obstacles);

		// A title that fills the bar: nothing is drawn, as before (never over the text).
		Rectangle full = text(440);
		p = place(HEADER, full, obstacles);
		check("full title: nothing placed", p.none());

		// Unknown geometry never places anything.
		check("no header: nothing placed", place(null, owner, obstacles).none());
		check("no text box: nothing placed", place(HEADER, null, obstacles).none());

		// Stable: the same inputs give the same boxes (no flip between ticks).
		BankHeaderLayout.Placement a = place(HEADER, owner, obstacles);
		BankHeaderLayout.Placement b = place(HEADER, owner, obstacles);
		check("deterministic placement", a.outfit.equals(b.outfit) && a.prePot.equals(b.prePot));
		stableReservation(obstacles, compactObstacles, blockedSecondSlot);
		System.out.println("BankHeaderLayoutTests: " + checks + " passed, 0 failed");
	}

	private static void stableReservation(List<Rectangle> obstacles, List<Rectangle> compactObstacles,
			List<Rectangle> blockedSecondSlot) {
		int start = SETTINGS.x + SETTINGS.width + GAP;
		BankHeaderLayout.Placement initial = BankHeaderLayout.place(
			HEADER, text(112), obstacles, start, 2, 20, ICON_WIDTH, GAP, HEADER);
		check("initial pair has no reservation", initial.titleReservation == null);
		for (int width : new int[] {318, 185, 349, 112, 281, 318}) {
			Rectangle original = text(width);
			BankHeaderLayout.Placement next = BankHeaderLayout.place(
				HEADER, original, obstacles, start, 2, 20, ICON_WIDTH, GAP, HEADER);
			check("tab, valuation and search retain the original pair at title width " + width,
				initial.outfit.equals(next.outfit) && initial.prePot.equals(next.prePot));
			Rectangle lane = next.titleReservation;
			Rectangle ink = original;
			if (original.intersects(next.prePot)) {
				check("reservation fits the full padded title", lane != null && lane.width >= original.width);
				check("reservation stays past the pair and before the close control",
					HEADER.contains(lane) && lane.x >= next.prePot.getMaxX() + GAP && lane.getMaxX() <= CLOSE.x - GAP);
				ink = new Rectangle(lane.x + (lane.width - original.width) / 2, original.y, original.width, original.height);
			} else {
				check("clear title keeps native geometry", lane == null);
			}
			clean("stable width " + width, next, ink, obstacles);
		}

		Rectangle valuation = text(325);
		BankHeaderLayout.Placement compact = BankHeaderLayout.place(
			HEADER, valuation, compactObstacles, start, 2, 20, ICON_WIDTH, GAP, HEADER);
		check("compact when neither the reserved title nor an alternate pair fits",
			compact.isCompact() && initial.outfit.equals(compact.outfit) && compact.titleReservation == null);
		clean("compact with reservation available", compact, valuation, compactObstacles);

		BankHeaderLayout.Placement blocked = BankHeaderLayout.place(
			HEADER, valuation, blockedSecondSlot, start, 2, 20, ICON_WIDTH, GAP, HEADER);
		check("a native control in the preferred pair still allows a free alternate pair",
			blocked.outfit != null && blocked.prePot != null && blocked.outfit.x >= valuation.getMaxX()
				&& blocked.titleReservation == null);
		clean("blocked preferred pair", blocked, valuation, blockedSecondSlot);

		Rectangle shiftedValuation = text(350);
		List<Rectangle> edgeObstacles = List.of(COUNT, SETTINGS, new Rectangle(96, 2, 1, 20), CLOSE);
		check("the original title and a blocked preferred slot leave only one free control",
			place(HEADER, shiftedValuation, edgeObstacles).isCompact());
		BankHeaderLayout.Placement shifted = BankHeaderLayout.place(
			HEADER, shiftedValuation, edgeObstacles, start, 2, 20, ICON_WIDTH, GAP, HEADER);
		Rectangle shiftedLane = shifted.titleReservation;
		check("reserve for a safe alternate pair before compacting",
			shifted.outfit != null && shifted.prePot != null && shifted.outfit.x == start - 1
				&& shiftedLane != null && shiftedLane.width >= shiftedValuation.width);
		Rectangle shiftedInk = new Rectangle(shiftedLane.x + (shiftedLane.width - shiftedValuation.width) / 2,
			shiftedValuation.y, shiftedValuation.width, shiftedValuation.height);
		clean("alternate reserved pair", shifted, shiftedInk, edgeObstacles);

		Rectangle narrowLane = new Rectangle(110, 0, 318, HEADER.height);
		BankHeaderLayout.Placement constrained = BankHeaderLayout.place(
			HEADER, valuation, obstacles, start, 2, 20, ICON_WIDTH, GAP, narrowLane);
		check("a limited title parent prevents reservation beyond its bounds",
			constrained.outfit != null && constrained.prePot != null && constrained.outfit.x >= valuation.getMaxX()
				&& constrained.titleReservation == null);
	}

	private static void clean(String what, BankHeaderLayout.Placement p, Rectangle text, List<Rectangle> obstacles) {
		for (Rectangle box : new Rectangle[] {p.outfit, p.prePot}) {
			if (box == null) continue;
			check(what + ": inside the title bar", HEADER.contains(box));
			check(what + ": never over the title text or its valuation", !box.intersects(text));
			for (Rectangle o : obstacles) check(what + ": never over a header widget " + o, !box.intersects(o));
		}
		if (p.outfit != null && p.prePot != null) check(what + ": the two controls do not overlap", !p.outfit.intersects(p.prePot));
	}

	private static void check(String what, boolean ok) {
		if (!ok) throw new AssertionError("FAILED: " + what);
		checks++;
	}
}
