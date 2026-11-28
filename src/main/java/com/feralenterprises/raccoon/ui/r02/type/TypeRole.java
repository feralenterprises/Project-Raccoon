package com.feralenterprises.raccoon.ui.r02.type;

/**
 * Typography roles of the approved design (tokens/design-tokens.json typography, verified against the master's
 * default and large-text layouts). {@code scales} marks roles the master resizes with the text-size setting.
 */
public enum TypeRole {
	PANEL_TITLE(Family.DISPLAY, 14, true, 0.28f, 1.15f, false),
	SECTION_HEAD(Family.DISPLAY, 14, true, 0.14f, 1.13f, false),
	SUMMARY_HEAD(Family.DISPLAY, 13, true, 0.13f, 1.13f, false),
	HERO_TITLE(Family.DISPLAY, 19, true, 0f, 1.08f, false),
	PRIMARY_BUTTON(Family.DISPLAY, 13, true, 0.26f, 0f, false),
	/** Sub-navigation tab (computed pathfinder tab: Georgia 11 px, weight 400). */
	TAB(Family.DISPLAY, 11, false, 0f, 0f, false),
	/** Bank-style filter toggle (Arial 11 px; bold when pressed; fixed in every text size). */
	FILTER(Family.BODY, 11, false, 0f, 1.2f, false),
	BODY(Family.BODY, 12, false, 0f, 1.25f, true),
	COPY(Family.BODY, 10, false, 0f, 1.4f, true),
	HERO_SUBTITLE(Family.BODY, 11, false, 0f, 1.25f, true),
	LABEL(Family.BODY, 11, false, 0f, 0f, true),
	CONTROL(Family.BODY, 10, false, 0f, 0f, true),
	TEXT_ACTION(Family.BODY, 11, false, 0f, 0f, true),
	FIELD(Family.BODY, 12, false, 0f, 0f, true),
	ROW_TITLE(Family.BODY, 11, true, 0f, 1.15f, false),
	META(Family.BODY, 10, false, 0f, 1.3f, false),
	KIND_CHIP(Family.BODY, 10, false, 0f, 0f, false),
	FOOTNOTE(Family.BODY, 10, false, 0.2f, 0f, false),
	STAT(Family.BODY, 19, false, 0f, 0f, false),
	/**
	 * Header ‹ / ⚙ glyphs: 18 px. The master also resizes these buttons with the text-size setting (18 → 13 in
	 * Large); reproduced as approved, flagged for owner confirmation.
	 */
	HEADER_GLYPH(Family.BODY, 18, false, 0f, 1f, true);

	public enum Family { DISPLAY, BODY }

	public final Family family;
	public final int size;
	public final boolean bold;
	/** CSS letter-spacing in px at the default size. */
	public final float letterSpacing;
	/** Line height as a ratio of the font size; 0 means the font's natural line height. */
	public final float lineHeight;
	public final boolean scales;

	TypeRole(Family family, int size, boolean bold, float letterSpacing, float lineHeight, boolean scales) {
		this.family = family; this.size = size; this.bold = bold; this.letterSpacing = letterSpacing; this.lineHeight = lineHeight; this.scales = scales;
	}
}
