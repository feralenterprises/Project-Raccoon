package com.feralenterprises.raccoon.ui.r02.type;

import com.feralenterprises.raccoon.ui.theme.FontRole;
import com.feralenterprises.raccoon.ui.theme.FontSource;
import com.feralenterprises.raccoon.ui.theme.TextScale;
import java.awt.Font;

/**
 * Adapter so existing framework components ({@code TextBlock}, {@code RButton}, ...) pick up R02 typography through the
 * unchanged {@link FontSource} contract. The framework's {@link TextScale} has only DEFAULT and LARGE, so COMPACT and
 * EXTRA are reached through {@link R02Type#setSize} (integration note: extend TextScale to the four approved sizes).
 */
public final class R02FontSource implements FontSource {
	private final R02Type type;

	public R02FontSource(R02Type type) { this.type = type; }

	@Override
	public Font font(FontRole role, TextScale scale) {
		TextSize s = scale == TextScale.LARGE && type.size() == TextSize.DEFAULT ? TextSize.LARGE : type.size();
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
