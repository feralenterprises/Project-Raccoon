package com.feralenterprises.raccoon.ui.r02.paint;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.TextAttribute;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * CSS {@code text-shadow} lists and letter-spacing, parsed once. Hard shadows are drawn directly; blurred glows are
 * rendered once per (text, font, colour, blur, scale) into {@link PaintCache#SHARED}.
 */
public final class TextFx {
	public static final TextFx NONE = new TextFx(Collections.<One>emptyList());

	static final class One {
		final Color color;
		final float x, y, blur;

		One(Color color, float x, float y, float blur) { this.color = color; this.x = x; this.y = y; this.blur = blur; }
	}

	private final List<One> shadows; // CSS order: first is on top

	private TextFx(List<One> shadows) { this.shadows = Collections.unmodifiableList(shadows); }

	public static TextFx parse(String css) {
		if (css == null || css.trim().isEmpty() || css.trim().equals("none")) return NONE;
		List<One> out = new ArrayList<>();
		for (String s : Css.split(css, ',')) {
			Color c = null;
			List<Float> n = new ArrayList<>();
			for (String t : Css.words(s)) { if (Css.isColor(t)) c = Css.color(t); else n.add(Css.length(t, 0)); }
			if (c != null && c.getAlpha() > 0) out.add(new One(c, n.get(0), n.get(1), n.size() > 2 ? n.get(2) : 0));
		}
		return new TextFx(out);
	}

	/** A font with CSS letter-spacing in px applied as tracking (em units). */
	public static Font tracked(Font f, float letterSpacingPx) {
		if (letterSpacingPx == 0) return f;
		Map<TextAttribute, Object> a = new HashMap<>();
		a.put(TextAttribute.TRACKING, letterSpacingPx / f.getSize2D());
		return f.deriveFont(a);
	}

	/** Draws shadows then text at the baseline. The font should already carry tracking if any. */
	public void draw(Graphics2D g, String text, Font font, Color color, float x, float baseline) {
		if (text == null || text.isEmpty()) return;
		g.setFont(font);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
		for (int i = shadows.size() - 1; i >= 0; i--) {
			One s = shadows.get(i);
			if (s.blur < 0.6f) { g.setColor(s.color); g.drawString(text, x + s.x, baseline + s.y); continue; }
			FontMetrics fm = g.getFontMetrics();
			int pad = (int) Math.ceil(s.blur) + 2, W = fm.stringWidth(text) + 2 * pad, H = fm.getHeight() + 2 * pad, asc = fm.getAscent();
			int S = BoxShadow.deviceScale(g);
			BufferedImage glow = PaintCache.SHARED.get(Arrays.<Object>asList("textglow", text, font, s.color.getRGB(), s.blur, S), () -> {
				BufferedImage m = new BufferedImage(W * S, H * S, BufferedImage.TYPE_INT_ARGB);
				Graphics2D mg = m.createGraphics();
				mg.scale(S, S);
				mg.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
				mg.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
				mg.setFont(font);
				mg.setColor(s.color);
				mg.drawString(text, pad, pad + asc);
				mg.dispose();
				return Blur.gaussian(m, s.blur * S / 2f);
			});
			g.drawImage(glow, Math.round(x + s.x - pad), Math.round(baseline + s.y - asc - pad), W, H, null);
		}
		g.setColor(color);
		g.drawString(text, x, baseline);
	}
}
