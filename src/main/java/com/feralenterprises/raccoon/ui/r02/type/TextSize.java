package com.feralenterprises.raccoon.ui.r02.type;

/**
 * The four approved text sizes (master Settings: Compact, Default, Large, Extra large). Non-default sizes set an
 * absolute px size on scalable roles (paragraphs, buttons, labels, summaries, inputs); headings, stat numbers and
 * fixed-role text keep their size. Line heights keep their ratio.
 */
public enum TextSize {
	COMPACT(10), DEFAULT(0), LARGE(13), EXTRA(15);

	private final int px;

	TextSize(int px) { this.px = px; }

	/** The px size for a scalable role whose default size is {@code base}. */
	public int scaled(int base) { return px == 0 ? base : px; }
}
