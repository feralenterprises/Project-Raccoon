package com.feralenterprises.raccoon.ui.r02.paint;

/**
 * The shared polished styles, transcribed verbatim from {@code tokens/components.json} (source states noted). Panels
 * that need a panel-specific variant build one the same way from their own components.json entry, so appearance stays
 * data, never hand-tuned colours.
 */
public final class R02Styles {
	private R02Styles() { }

	static final double A = Double.NaN;

	/** In-game interface colours (OSRS): orange titles, yellow figures, green progress, all over a hard black shadow. */
	public static final java.awt.Color OSRS_ORANGE = new java.awt.Color(0xff981f), OSRS_YELLOW = new java.awt.Color(0xffff00),
		OSRS_GREEN = new java.awt.Color(0x4cc43a), OSRS_SHADOW = new java.awt.Color(0, 0, 0, 235);

	/** Burrow of Legends: gold leaf (filigree, rules, rings) and its warm glow. */
	public static final java.awt.Color GOLD_LEAF = new java.awt.Color(0xe2b85c), GOLD_GLOW = new java.awt.Color(255, 214, 130);

	/**
	 * The in-game frame: black outer line, a brass ring, a dark ring, then a bevel lit from the top-left. Every card
	 * painter uses this (as box-style strings here, or {@link #ingameFrame} for hand-painted cards) so frames match.
	 */
	public static final String INGAME_BORDER = "1px 1px 1px 1px solid rgb(10, 8, 5)";
	public static final String INGAME_SHADOW = "rgb(196, 156, 82) 0px 0px 0px 1px inset, rgb(46, 36, 24) 0px 0px 0px 2px inset, "
		+ "rgba(255, 236, 190, 0.13) 3px 3px 0px 0px inset, rgba(0, 0, 0, 0.45) -3px -3px 0px 0px inset, rgba(0, 0, 0, 0.85) 0px 6px 14px -6px";

	/** {@link #INGAME_SHADOW} hand-painted over a w x h card (outer line, rings, bevel); radius in px. */
	public static void ingameFrame(java.awt.Graphics2D g, int w, int h, int radius) {
		java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
		g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
		g2.setColor(new java.awt.Color(196, 156, 82)); g2.drawRoundRect(1, 1, w - 3, h - 3, Math.max(0, 2 * radius - 2), Math.max(0, 2 * radius - 2));
		g2.setColor(new java.awt.Color(46, 36, 24)); g2.drawRoundRect(2, 2, w - 5, h - 5, Math.max(0, 2 * radius - 4), Math.max(0, 2 * radius - 4));
		g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_OFF);
		g2.setColor(new java.awt.Color(255, 236, 190, 33)); g2.fillRect(3, 3, w - 6, 1); g2.fillRect(3, 4, 1, h - 7);
		g2.setColor(new java.awt.Color(0, 0, 0, 115)); g2.fillRect(3, h - 4, w - 6, 1); g2.fillRect(w - 4, 3, 1, h - 7);
		g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
		g2.setColor(new java.awt.Color(10, 8, 5)); g2.drawRoundRect(0, 0, w - 1, h - 1, 2 * radius, 2 * radius);
		g2.dispose();
	}
	private static final String BRASS = "rgba(255, 210, 120, 0.95)";

	/** Bronze corner brackets: eight 9x1 / 1x9 gradient layers, inset 2 px (card ::before). */
	public static final BoxStyle BRACKETS = BoxStyle.of("brackets").background(repeat("linear-gradient(" + BRASS + ", " + BRASS + ")", 8),
		"13px 2px, 2px 13px, 13px 2px, 2px 13px, 13px 2px, 2px 13px, 13px 2px, 2px 13px",
		"0% 0%, 0% 0%, 100% 0%, 100% 0%, 0% 100%, 0% 100%, 100% 100%, 100% 100%", "no-repeat", null).build();

	/** home__default section.card */
	public static final BoxStyle CARD = BoxStyle.of("card").sprites(SpriteKit.IRON)
		.background("radial-gradient(circle at 50% 0%, rgba(255, 196, 110, 0.13), rgba(255, 196, 110, 0) 65%), linear-gradient(170deg, rgba(38, 32, 24, 0.95), rgba(22, 18, 13, 0.95)), asset:PR-028_weathered_fieldstone", "auto, auto, auto", "0% 0%, 0% 0%, 0% 0%", "no-repeat, repeat, repeat", null)
		.border(INGAME_BORDER).radius(3)
		.shadow(INGAME_SHADOW)
		.text("rgb(234, 220, 196)", null)
		.before(new BoxStyle.Pseudo(2, 2, 2, 2, A, A, BRACKETS))
		.after(new BoxStyle.Pseudo(0, 8, A, 8, A, 1, BoxStyle.of("card-rule").background("linear-gradient(90deg, rgba(255, 214, 130, 0), rgba(255, 214, 130, 0.8), rgba(255, 214, 130, 0))").build()))
		.build();

	/** home__default h2.sectionhead (parchment ribbon) */
	public static final BoxStyle HEAD_PARCHMENT = BoxStyle.of("head-parchment")
		.background("asset:PR-034_worn_plaster", "100% auto", "50% 50%", "repeat", null)
		.border("0px 0px 1px 0px none rgb(52, 37, 25) / bottom rgb(151, 115, 69)").radius(2)
		.shadow("rgba(0, 0, 0, 0.55) 0px 1px 0px 0px, rgba(201, 162, 90, 0.25) 0px 2px 0px 0px")
		.text("rgb(52, 37, 25)", "rgba(246, 224, 177, 0.467) 0px 1px 0px")
		.after(new BoxStyle.Pseudo(0, 0, 0, 0, A, A, BoxStyle.of("head-parchment-sheen")
			.background("linear-gradient(rgba(255, 240, 184, 0.173), rgba(172, 134, 81, 0.1), rgba(80, 51, 17, 0.19))")
			.shadow("rgba(246, 211, 162, 0.667) 0px 1px 1px 0px inset").build()))
		.build();

	/** home__default summary.sectionhead (timber disclosure head) */
	public static final BoxStyle HEAD_TIMBER = BoxStyle.of("head-timber")
		.border("0px 0px 1px 0px none rgb(241, 215, 165) / bottom rgb(226, 184, 92)")
		.shadow("rgba(0, 0, 0, 0.55) 0px 1px 0px 0px, rgba(255, 214, 130, 0.35) 0px 2px 0px 0px")
		.text("rgb(255, 152, 31)", "rgb(0, 0, 0) 1px 1px 0px")
		.before(new BoxStyle.Pseudo(-100, -100, -100, -100, A, A, BoxStyle.of("head-timber-wood")
			.background("asset:PR-032_rough_timber", "130px 130px", "50% 50%", "repeat", null).build(), true).rotate(90))
		.after(new BoxStyle.Pseudo(0, 0, 1, 0, A, A, BoxStyle.of("head-timber-sheen")
			.background("linear-gradient(rgba(188, 152, 107, 0.2), rgba(44, 26, 12, 0.267) 45%, rgba(42, 25, 10, 0.333) 80%, rgba(194, 156, 98, 0.267))")
			.shadow("rgba(197, 162, 120, 0.533) 0px 1px 1px 0px inset, rgb(20, 13, 6) 0px -1px 1px 0px inset").build()))
		.build();

	/** home__default button.primary */
	public static final BoxStyle BUTTON_PRIMARY = BoxStyle.of("button-primary")
		.background("linear-gradient(rgba(255, 255, 255, 0.08), rgba(255, 255, 255, 0) 45%), linear-gradient(rgb(98, 118, 62), rgb(66, 82, 38))")
		.border("1px 1px 1px 1px solid rgb(10, 8, 5)").radius(2)
		.shadow("rgba(230, 240, 180, 0.35) 1px 1px 0px 0px inset, rgba(0, 0, 0, 0.5) -1px -1px 0px 0px inset, rgba(0, 0, 0, 0.8) 0px 4px 10px -4px")
		.text("rgb(255, 152, 31)", "rgb(0, 0, 0) 1px 1px 0px").build();

	/** home__default button.textaction */
	public static final BoxStyle BUTTON_TEXT = BoxStyle.of("button-text").text("rgb(201, 189, 165)", null).build();

	/** bank__populated filter button (idle) */
	public static final BoxStyle BUTTON_FILTER = BoxStyle.of("button-filter").sprites(SpriteKit.BUTTON)
		.background("linear-gradient(rgb(80, 68, 52), rgb(56, 47, 35))").border("1px 1px 1px 1px solid rgb(10, 8, 5)").radius(1)
		.shadow("rgba(255, 240, 200, 0.22) 1px 1px 0px 0px inset, rgba(0, 0, 0, 0.55) -1px -1px 0px 0px inset").text("rgb(241, 228, 200)", null).build();

	/** bank__populated-filter-gear filter button (aria-pressed=true) */
	public static final BoxStyle BUTTON_FILTER_PRESSED = BoxStyle.of("button-filter-pressed").sprites(SpriteKit.BUTTON_LIT)
		.background("linear-gradient(rgb(58, 48, 34), rgb(44, 36, 26))").border("1px 1px 1px 1px solid rgb(10, 8, 5)").radius(1)
		.shadow("rgba(0, 0, 0, 0.55) 1px 1px 0px 0px inset, rgba(255, 240, 200, 0.12) -1px -1px 0px 0px inset, rgb(255, 152, 31) 0px 0px 0px 1px inset").text("rgb(255, 152, 31)", "rgb(0, 0, 0) 1px 1px 0px").build();

	/** pathfinder__tab-map tab (idle) */
	public static final BoxStyle TAB = BoxStyle.of("tab").sprites(SpriteKit.BUTTON)
		.background("linear-gradient(rgb(80, 68, 52), rgb(56, 47, 35))").border("1px 1px 1px 1px solid rgb(10, 8, 5)").radius(1)
		.shadow("rgba(255, 240, 200, 0.22) 1px 1px 0px 0px inset, rgba(0, 0, 0, 0.55) -1px -1px 0px 0px inset").text("rgb(234, 218, 192)", null).build();

	/** pathfinder__tab-map tab (aria-selected=true) */
	public static final BoxStyle TAB_SELECTED = BoxStyle.of("tab-selected").sprites(SpriteKit.BUTTON_LIT)
		.background("linear-gradient(rgb(58, 48, 34), rgb(44, 36, 26))").border("1px 1px 1px 1px solid rgb(10, 8, 5)").radius(1)
		.shadow("rgba(0, 0, 0, 0.55) 1px 1px 0px 0px inset, rgba(255, 240, 200, 0.12) -1px -1px 0px 0px inset, rgb(255, 152, 31) 0px 0px 0px 1px inset").text("rgb(255, 152, 31)", "rgb(0, 0, 0) 1px 1px 0px").build();

	/** bank__populated input (search) */
	public static final BoxStyle FIELD = BoxStyle.of("field").color("rgb(24, 21, 16)").border("1px 1px 1px 1px solid rgb(10, 8, 5)").radius(1)
		.shadow("rgba(0, 0, 0, 0.6) 1px 1px 0px 0px inset, rgba(255, 240, 200, 0.12) -1px -1px 0px 0px inset").text("rgb(243, 229, 201)", null).build();

	/** bank__populated select */
	public static final BoxStyle SELECT = BoxStyle.of("select").sprites(SpriteKit.BUTTON).background("linear-gradient(rgb(80, 68, 52), rgb(56, 47, 35))")
		.border("1px 1px 1px 1px solid rgb(10, 8, 5)").radius(1)
		.shadow("rgba(255, 240, 200, 0.22) 1px 1px 0px 0px inset, rgba(0, 0, 0, 0.55) -1px -1px 0px 0px inset").text("rgb(243, 229, 201)", null).build();

	/** home__default meter track */
	public static final BoxStyle METER_TRACK = BoxStyle.of("meter-track").color("rgb(24, 24, 19)").border("1px 1px 1px 1px solid rgb(187, 149, 94)").radius(999)
		.shadow("rgba(0, 0, 0, 0.8) 0px 1px 3px 0px inset, rgba(255, 230, 180, 0.1) 0px 1px 0px 0px").build();

	/** home__default meter fill (glint band animated separately) */
	public static final BoxStyle METER_FILL = BoxStyle.of("meter-fill").background("linear-gradient(rgb(96, 214, 72), rgb(36, 128, 24))").radius(999)
		.shadow("rgba(220, 255, 200, 0.45) 0px 1px 0px 0px inset, rgba(76, 196, 58, 0.45) 0px 0px 6px 0px").build();

	/** home__default header.shared-header */
	public static final BoxStyle HEADER = BoxStyle.of("header")
		.background("linear-gradient(rgba(175, 138, 85, 0.23), rgba(42, 25, 14, 0.55)), asset:PR-032_rough_timber", "auto, 130px 130px", "0% 0%, 50% 50%", "repeat, repeat", null)
		.border("0px 0px 1px 0px none rgb(234, 220, 196) / bottom rgb(154, 121, 80)").shadow("rgb(0, 0, 0) 0px 1px 0px 0px, rgba(0, 0, 0, 0.6) 0px 3px 8px 0px")
		.text("rgb(255, 152, 31)", "rgba(0, 0, 0, 0.85) 0px -1px 0px, rgba(255, 225, 160, 0.18) 0px 1px 0px, rgba(242, 213, 142, 0.18) 0px 0px 10px")
		.after(new BoxStyle.Pseudo(A, 0, 0, 0, A, 1, BoxStyle.of("header-rule")
			.background("linear-gradient(90deg, rgba(201, 162, 90, 0), rgb(201, 162, 90) 18%, rgb(242, 213, 142) 50%, rgb(201, 162, 90) 82%, rgba(201, 162, 90, 0))").build()))
		.build();

	/** home__default header icon button (‹, ⚙) */
	public static final BoxStyle HEADER_BUTTON = BoxStyle.of("header-button").sprites(SpriteKit.BUTTON).background("linear-gradient(rgb(80, 64, 44), rgb(48, 36, 24))")
		.border("1px 1px 1px 1px solid rgb(10, 8, 5)").radius(1).shadow("rgba(255, 240, 200, 0.22) 1px 1px 0px 0px inset, rgba(0, 0, 0, 0.55) -1px -1px 0px 0px inset").text("rgb(255, 152, 31)", null).build();

	/** home__default div.footnote */
	public static final BoxStyle FOOTNOTE = BoxStyle.of("footnote").color("rgb(41, 36, 29)").border("1px 0px 0px 0px solid rgb(108, 86, 59)")
		.text("rgb(228, 207, 170)", null).build();

	/** Focus ring: 2 px #f2d58e, 1 px outside the control. */
	public static final java.awt.Color FOCUS = new java.awt.Color(0xf2d58e);

	private static String repeat(String s, int n) {
		StringBuilder b = new StringBuilder();
		for (int i = 0; i < n; i++) b.append(i == 0 ? "" : ", ").append(s);
		return b.toString();
	}
}
