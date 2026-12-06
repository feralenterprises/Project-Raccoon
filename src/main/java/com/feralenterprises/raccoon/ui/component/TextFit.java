package com.feralenterprises.raccoon.ui.component;

/**
 * Controls report a preferred width for text (for example, a single-line dropdown label).
 * At narrower widths, wrapping controls can preserve text by growing taller.
 */
public interface TextFit {
	/** Text width threshold, in pixels, for sizing and layout audits. */
	int requiredTextWidth();

	/** True when the control meets its preferred text width. */
	default boolean textFits(int actualWidth) { return actualWidth >= requiredTextWidth(); }
}
