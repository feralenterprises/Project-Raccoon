package com.feralenterprises.raccoon.ui.theme;

import com.feralenterprises.raccoon.ui.r02.type.TextSize;

/** Four text presets, with proportional fallback metrics when the approved R02 font source is absent. */
public enum TextScale {
	COMPACT(0.85f, TextSize.COMPACT), DEFAULT(1.0f, TextSize.DEFAULT),
	LARGE(1.25f, TextSize.LARGE), EXTRA_LARGE(1.45f, TextSize.EXTRA);

	private final float factor;
	private final TextSize r02Size;

	TextScale(float factor, TextSize r02Size) { this.factor = factor; this.r02Size = r02Size; }

	public float factor() { return factor; }
	public TextSize r02Size() { return r02Size; }
}
