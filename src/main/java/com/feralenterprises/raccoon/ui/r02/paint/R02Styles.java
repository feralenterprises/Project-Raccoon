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
	private static final String BRASS = "rgba(226, 190, 118, 0.7)";

	/** Bronze corner brackets: eight 9x1 / 1x9 gradient layers, inset 2 px (card ::before). */
	public static final BoxStyle BRACKETS = BoxStyle.of("brackets").background(repeat("linear-gradient(" + BRASS + ", " + BRASS + ")", 8),
		"9px 1px, 1px 9px, 9px 1px, 1px 9px, 9px 1px, 1px 9px, 9px 1px, 1px 9px",
		"0% 0%, 0% 0%, 100% 0%, 100% 0%, 0% 100%, 0% 100%, 100% 100%, 100% 100%", "no-repeat", null).build();

	/** home__default section.card */
	public static final BoxStyle CARD = BoxStyle.of("card")
		.background("linear-gradient(110deg, rgba(36, 32, 25, 0.94), rgba(29, 26, 20, 0.93)), asset:PR-028_weathered_fieldstone", "auto, auto", "0% 0%, 0% 0%", "repeat, repeat", null)
		.border("1px 1px 1px 1px solid rgb(14, 11, 7)").radius(3)
		.shadow("rgba(118, 96, 62, 0.95) 0px 0px 0px 1px inset, rgba(255, 236, 190, 0.13) 2px 2px 0px 0px inset, rgba(0, 0, 0, 0.5) -2px -2px 0px 0px inset, rgba(0, 0, 0, 0.85) 0px 6px 14px -6px")
		.text("rgb(234, 220, 196)", null)
		.before(new BoxStyle.Pseudo(2, 2, 2, 2, A, A, BRACKETS))
		.after(new BoxStyle.Pseudo(0, 8, A, 8, A, 1, BoxStyle.of("card-rule").background("linear-gradient(90deg, rgba(242, 213, 142, 0), rgba(242, 213, 142, 0.35), rgba(242, 213, 142, 0))").build()))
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
		.border("0px 0px 1px 0px none rgb(241, 215, 165) / bottom rgb(154, 121, 80)")
		.shadow("rgba(0, 0, 0, 0.55) 0px 1px 0px 0px, rgba(201, 162, 90, 0.25) 0px 2px 0px 0px")
		.text("rgb(255, 152, 31)", "rgb(0, 0, 0) 1px 1px 0px")
		.before(new BoxStyle.Pseudo(-100, -100, -100, -100, A, A, BoxStyle.of("head-timber-wood")
			.background("asset:PR-032_rough_timber", "130px 130px", "50% 50%", "repeat", null).build(), true).rotate(90))
		.after(new BoxStyle.Pseudo(0, 0, 1, 0, A, A, BoxStyle.of("head-timber-sheen")
			.background("linear-gradient(rgba(188, 152, 107, 0.2), rgba(44, 26, 12, 0.267) 45%, rgba(42, 25, 10, 0.333) 80%, rgba(194, 156, 98, 0.267))")
			.shadow("rgba(197, 162, 120, 0.533) 0px 1px 1px 0px inset, rgb(20, 13, 6) 0px -1px 1px 0px inset").build()))
		.build();

	/** home__default button.primary */
	public static final BoxStyle BUTTON_PRIMARY = BoxStyle.of("button-primary")
		.background("linear-gradient(rgba(255, 255, 255, 0.1), rgba(255, 255, 255, 0) 45%), linear-gradient(rgb(113, 135, 74), rgb(74, 91, 44))")
		.border("1px 1px 1px 1px solid rgb(182, 196, 126)").radius(5)
		.shadow("rgba(230, 240, 180, 0.45) 0px 1px 0px 0px inset, rgba(0, 0, 0, 0.25) 0px -2px 0px 0px inset, rgba(0, 0, 0, 0.6) 0px 0px 0px 1px, rgba(0, 0, 0, 0.8) 0px 4px 10px -4px")
		.text("rgb(234, 220, 196)", "rgba(0, 0, 0, 0.65) 0px 1px 1px").build();

	/** home__default button.textaction */
	public static final BoxStyle BUTTON_TEXT = BoxStyle.of("button-text").text("rgb(201, 189, 165)", null).build();

	/** bank__populated filter button (idle) */
	public static final BoxStyle BUTTON_FILTER = BoxStyle.of("button-filter")
		.background("linear-gradient(rgb(69, 55, 41), rgb(42, 36, 27))").border("1px 1px 1px 1px solid rgb(139, 112, 73)").radius(5)
		.text("rgb(241, 228, 200)", null).build();

	/** bank__populated-filter-gear filter button (aria-pressed=true) */
	public static final BoxStyle BUTTON_FILTER_PRESSED = BoxStyle.of("button-filter-pressed")
		.background("linear-gradient(rgb(92, 73, 39), rgb(52, 40, 21))").border("1px 1px 1px 1px solid rgb(233, 188, 86)").radius(5)
		.shadow("rgba(255, 240, 200, 0.345) 0px 1px 0px 0px inset, rgba(0, 0, 0, 0.498) 0px 0px 0px 1px, rgba(242, 213, 142, 0.275) 0px 0px 8px 0px")
		.text("rgb(241, 228, 200)", null).build();

	/** pathfinder__tab-map tab (idle) */
	public static final BoxStyle TAB = BoxStyle.of("tab")
		.background("linear-gradient(rgba(81, 75, 59, 0.686), rgba(34, 31, 24, 0.91)), asset:PR-028_weathered_fieldstone", "auto, 110px auto", "0% 0%, 50% 50%", "repeat, repeat", null)
		.border("1px 1px 1px 1px solid rgb(133, 116, 86)").radius(5).text("rgb(234, 218, 192)", null).build();

	/** pathfinder__tab-map tab (aria-selected=true) */
	public static final BoxStyle TAB_SELECTED = BoxStyle.of("tab-selected")
		.background("linear-gradient(rgb(118, 97, 59), rgb(48, 41, 28))").border("1px 1px 1px 1px solid rgb(230, 189, 104)").radius(5)
		.shadow("rgba(255, 240, 200, 0.35) 0px 1px 0px 0px inset, rgba(0, 0, 0, 0.5) 0px 0px 0px 1px, rgba(242, 213, 142, 0.28) 0px 0px 8px 0px")
		.text("rgb(234, 218, 192)", null).build();

	/** bank__populated input (search) */
	public static final BoxStyle FIELD = BoxStyle.of("field").color("rgb(28, 26, 21)").border("1px 1px 1px 1px solid rgb(144, 116, 76)").radius(5)
		.shadow("rgba(0, 0, 0, 0.55) 0px 2px 4px 0px inset, rgba(255, 230, 180, 0.08) 0px 1px 0px 0px").text("rgb(243, 229, 201)", null).build();

	/** bank__populated select */
	public static final BoxStyle SELECT = BoxStyle.of("select").background("linear-gradient(rgb(74, 60, 43), rgb(41, 36, 28))")
		.border("1px 1px 1px 1px solid rgb(144, 116, 76)").radius(5)
		.shadow("rgba(0, 0, 0, 0.55) 0px 2px 4px 0px inset, rgba(255, 230, 180, 0.08) 0px 1px 0px 0px").text("rgb(243, 229, 201)", null).build();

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
	public static final BoxStyle HEADER_BUTTON = BoxStyle.of("header-button").background("linear-gradient(rgb(74, 56, 38), rgb(42, 29, 17))")
		.border("1px 1px 1px 1px solid rgb(122, 92, 46)").radius(5).text("rgb(234, 220, 196)", null).build();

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
