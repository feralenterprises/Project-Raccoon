package com.feralenterprises.raccoon.ui.r02;

import com.feralenterprises.raccoon.ui.r02.paint.BoxStyle;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * The approved R02 look for the shared shell and framework components (owner repair, 27 Nov 2026). Attached to a
 * {@link UiContext} once, before the shell is built; when absent every framework component keeps its prototype
 * painting (framework tests and the structural skin). Holds no account data.
 *
 * <p>Rail icons are the approved master's own art names per destination id ({@code rail-home}, or a native
 * {@code sprite-<archive>_<file>-...} name resolved through RuneLite's SpriteManager). Values transcribed from
 * {@code layout/home/default.layout.json} (rail, header, footnote) unless noted.
 */
public final class R02Look {
	/** Approved rail: 38 px wide, 5/3 px padding, 3 px gap, 32x34 buttons with a 30x30 icon. */
	public static final int RAIL_WIDTH = 38, RAIL_PAD_Y = 5, RAIL_PAD_X = 3, RAIL_GAP = 3, RAIL_BUTTON_W = 32, RAIL_BUTTON_H = 34, RAIL_ICON = 30;
	public static final int HEADER_HEIGHT = 29, HEADER_BUTTON = 26, FOOTNOTE_HEIGHT = 24;
	/** Page content padding (.content: 6px 7px 0) and gap. */
	public static final int CONTENT_TOP = 6, CONTENT_SIDE = 7, CONTENT_GAP = 6;

	/** nav.rail */
	public static final BoxStyle RAIL = BoxStyle.of("rail")
		.background("linear-gradient(90deg, rgb(28, 28, 24), rgb(55, 52, 43) 75%, rgb(33, 29, 23))")
		.shadow("rgba(201, 162, 90, 0.28) -1px 0px 0px 0px inset, rgba(0, 0, 0, 0.9) -6px 0px 10px -6px inset").build();
	/** nav.rail button[aria-current=page] (breathing glow captured at its rest value) */
	public static final BoxStyle RAIL_ACTIVE = BoxStyle.of("rail-active")
		.background("radial-gradient(circle at 50% 40%, rgba(242, 213, 142, 0.3), rgba(122, 92, 46, 0.35) 60%, rgba(40, 28, 16, 0.6))")
		.border("1px 1px 1px 1px solid rgb(197, 169, 110)").radius(8)
		.shadow("rgb(202, 163, 91) 0px 0px 0px 1px inset, rgba(255, 240, 200, 0.35) 0px 1px 0px 0px inset, rgba(242, 213, 142, 0.255) 0px 0px 6.08163px 0px").build();
	/** Hover: the active frame at reduced strength (the master's :hover rule, no capture state: owner-visible, flagged). */
	public static final BoxStyle RAIL_HOVER = BoxStyle.of("rail-hover")
		.background("radial-gradient(circle at 50% 40%, rgba(242, 213, 142, 0.14), rgba(122, 92, 46, 0.16) 60%, rgba(40, 28, 16, 0.3))")
		.border("1px 1px 1px 1px solid rgba(197, 169, 110, 0.55)").radius(8).build();
	/** The active button's ::after brass tick (3x16, glow 6px). */
	public static final BoxStyle RAIL_TICK = BoxStyle.of("rail-tick").color("rgb(242, 213, 142)").radius(2)
		.shadow("rgba(242, 213, 142, 0.55) 0px 0px 6px 0px").build();
	/** header icon buttons (‹ / ⚙); disabled at opacity 0.42 */
	public static final BoxStyle HEADER_ICON = BoxStyle.of("header-icon")
		.background("linear-gradient(rgb(74, 56, 38), rgb(42, 29, 17))").border("1px 1px 1px 1px solid rgb(122, 92, 46)").radius(6)
		.shadow("rgba(255, 230, 180, 0.22) 0px 1px 0px 0px inset, rgba(0, 0, 0, 0.5) 0px -1px 0px 0px inset, rgba(0, 0, 0, 0.6) 0px 1px 2px 0px")
		.text("rgb(242, 213, 142)", "rgb(16, 10, 4) 0px 1px 2px").build();
	/** footnote ::before status dot (7x7): offline/demo grey; live green (production status wording, docs/05). */
	public static final BoxStyle DOT_OFFLINE = BoxStyle.of("dot-offline").background("linear-gradient(rgb(224, 223, 214), rgb(141, 144, 138))").radius(999)
		.shadow("rgb(0, 0, 0) 0px 1px 2px 0px").build();
	public static final BoxStyle DOT_LIVE = BoxStyle.of("dot-live").background("linear-gradient(rgb(184, 214, 128), rgb(96, 132, 52))").radius(999)
		.shadow("rgb(0, 0, 0) 0px 1px 2px 0px, rgba(169, 189, 114, 0.6) 0px 0px 5px 0px").build();

	public final R02Skin skin;
	private final Map<String, String> railIcons;
	/** FR-LAB-001 Gate C: the validated Waystation art kit, or null (then every painter keeps the R02 look above). */
	public final com.feralenterprises.raccoon.ui.waystation.Waystation waystation;

	public R02Look(R02Skin skin, Map<String, String> railIcons) { this(skin, railIcons, null); }

	public R02Look(R02Skin skin, Map<String, String> railIcons, com.feralenterprises.raccoon.ui.waystation.Waystation waystation) {
		this.skin = Objects.requireNonNull(skin);
		this.railIcons = Collections.unmodifiableMap(new LinkedHashMap<>(railIcons));
		this.waystation = waystation != null && waystation.ready() ? waystation : null;
	}

	/** The approved icon art name for a rail destination, or null (then the monogram is drawn). */
	public String railIcon(String destinationId) { return railIcons.get(destinationId); }
	public Map<String, String> railIcons() { return railIcons; }

	/** The context's look, or null when the approved skin is not attached. */
	public static R02Look of(UiContext ctx) { return ctx == null || !ctx.themed() ? null : ctx.look(); }
}
