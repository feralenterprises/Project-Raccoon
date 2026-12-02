package com.feralenterprises.raccoon.playtest.r02.host;

import java.awt.Rectangle;
import java.util.Arrays;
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
	static final int OUTFIT_WIDTH = 76, SHORT_OUTFIT_WIDTH = 36, PRE_POT_WIDTH = 42, GAP = 3;
	static final Rectangle HEADER = new Rectangle(0, 0, 488, 24);
	static final Rectangle COUNT = new Rectangle(4, 2, 30, 20), SETTINGS = new Rectangle(36, 2, 22, 20), CLOSE = new Rectangle(462, 2, 22, 20);

	static Rectangle text(int width) { return new Rectangle(HEADER.x + (HEADER.width - width) / 2 - 4, HEADER.y, width + 8, HEADER.height); }
	private static BankHeaderLayout.Placement place(Rectangle header, Rectangle text, List<Rectangle> obstacles) {
		return BankHeaderLayout.place(header, text, obstacles, SETTINGS.x + SETTINGS.width + GAP, 2, 20,
			OUTFIT_WIDTH, SHORT_OUTFIT_WIDTH, PRE_POT_WIDTH, GAP);
	}

	public static void main(String[] args) {
		List<Rectangle> obstacles = Arrays.asList(COUNT, SETTINGS, CLOSE);

		// A short title: keep the position beside the settings button when the full labels fit.
		Rectangle bare = text(112);
		BankHeaderLayout.Placement p = place(HEADER, bare, obstacles);
		check("bare title: two controls in the original place beside the settings button",
			!p.isCompact() && p.outfit != null && p.outfit.x == SETTINGS.x + SETTINGS.width + GAP);
		clean("bare title", p, bare, obstacles);

		// Medium valuation title: the original spot overlaps the text; the right-most free span is used.
		Rectangle medium = text(220);
		p = place(HEADER, medium, obstacles);
		check("valuation title: both controls still shown (right of the title, before the close button)", !p.none() && !p.isCompact() && p.outfit.width == OUTFIT_WIDTH && p.prePot.getMaxX() <= CLOSE.x);
		clean("valuation title", p, medium, obstacles);

		// The owner's long valuation title: no room for two, one compact control carries both options.
		Rectangle owner = text(318);
		p = place(HEADER, owner, obstacles);
		check("owner's GE+HA title: one compact control instead of nothing", p.isCompact() && p.outfit.width == SHORT_OUTFIT_WIDTH);
		clean("owner's GE+HA title", p, owner, obstacles);

		// The bank has room for two controls on opposite sides, but only the short label fits on the left.
		Rectangle split = text(282);
		p = place(HEADER, split, obstacles);
		check("split header: BiB and Pre-pot each get a button",
			!p.none() && !p.isCompact() && p.outfit.width == SHORT_OUTFIT_WIDTH
				&& p.outfit.getMaxX() <= split.x && p.prePot.x >= split.getMaxX());
		clean("split header", p, split, obstacles);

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
		check("deterministic placement", a.outfit.equals(b.outfit));
		System.out.println("BankHeaderLayoutTests: " + checks + " passed, 0 failed");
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
