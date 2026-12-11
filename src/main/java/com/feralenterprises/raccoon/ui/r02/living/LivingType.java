package com.feralenterprises.raccoon.ui.r02.living;

import com.feralenterprises.raccoon.ui.theme.FontRole;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Font;

/**
 * Living Gielinor typography, derived from the shell's font roles so the player's text size and weight settings
 * apply everywhere (in RuneLite the roles are the game's own RuneScape fonts). Sizes are relative to the role's
 * base so Compact and Extra Large scale every element together.
 */
public enum LivingType {
	/** Encounter or activity name in the scene. */
	TITLE(FontRole.TITLE, Font.BOLD, 22f / 13f),
	/** Long names wrap at this smaller size. */
	TITLE_LONG(FontRole.TITLE, Font.BOLD, 16f / 13f),
	/** Small-caps kind line above the title and section headings. */
	KICKER(FontRole.QUANTITY, Font.BOLD, 1f),
	/** Big session numbers. */
	STAT(FontRole.TITLE, Font.BOLD, 18f / 13f),
	/** A stat that is unavailable rather than zero. */
	STAT_MUTED(FontRole.TITLE, Font.BOLD, 13f / 13f),
	/** Section heading text. */
	HEAD(FontRole.TITLE, Font.BOLD, 1f),
	/** Row labels and captions. */
	LABEL(FontRole.SMALL, Font.PLAIN, 1f),
	/** Row values. */
	VALUE(FontRole.VALUE, Font.BOLD, 1f),
	/** Running prose (notes, insight sentences). */
	BODY(FontRole.BODY, Font.PLAIN, 1f),
	/** Fine print: provenance and quality tags. */
	FINE(FontRole.QUANTITY, Font.PLAIN, 1f);

	private final FontRole role;
	private final int weight;
	private final float scale;

	LivingType(FontRole role, int weight, float scale) {
		this.role = role;
		this.weight = weight;
		this.scale = scale;
	}

	public Font font(UiContext ui) {
		Font f = ui.font(role);
		int style = ui.boldText() && (role == FontRole.BODY || role == FontRole.SMALL) ? weight | Font.BOLD : weight;
		return f.deriveFont(style, f.getSize2D() * scale);
	}
}
