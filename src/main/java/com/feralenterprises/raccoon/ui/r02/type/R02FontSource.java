package com.feralenterprises.raccoon.ui.r02.type;

import com.feralenterprises.raccoon.ui.theme.FontRole;
import com.feralenterprises.raccoon.ui.theme.FontSource;
import com.feralenterprises.raccoon.ui.theme.TextScale;
import java.awt.Font;

/** Maps framework roles to the approved R02 typography presets. */
public final class R02FontSource implements FontSource {
	private final R02Type type;

	public R02FontSource(R02Type type) { this.type = type; }

	@Override
	public Font font(FontRole role, TextScale scale) {
		TextSize s = scale == TextScale.DEFAULT ? type.size() : scale.r02Size();
		switch (role) {
			case TITLE: return type.font(TypeRole.SUMMARY_HEAD, s);
			case VALUE: return type.font(TypeRole.ROW_TITLE, s);
			case SMALL: return type.font(TypeRole.COPY, s);
			case QUANTITY: return new Font(type.family(TypeRole.Family.BODY), Font.BOLD, 10);
			case BODY:
			default: return type.font(TypeRole.BODY, s);
		}
	}
}
