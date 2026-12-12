package com.feralenterprises.raccoon.ui.r02.component;

import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.r02.R02Skin;
import com.feralenterprises.raccoon.ui.r02.paint.BoxStyle;
import com.feralenterprises.raccoon.ui.r02.paint.R02Styles;
import com.feralenterprises.raccoon.ui.r02.type.TypeRole;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.util.List;
import javax.swing.ButtonModel;
import javax.swing.JButton;

/**
 * Polished R02 buttons. Behaviour, keyboard and accessibility are Swing's; only painting changes. States: hover
 * (brightness ~1.08), pressed (1 px down), selected (pressed/selected style), focus (2 px #f2d58e ring), disabled
 * (0.55 opacity). Labels wrap instead of clipping. Selection is set by the caller ({@code setSelected}).
 */
public class R02Button extends JButton implements HeightForWidth {
	public enum Variant {
		PRIMARY(R02Styles.BUTTON_PRIMARY, R02Styles.BUTTON_PRIMARY, TypeRole.PRIMARY_BUTTON, 6, 3, 30, true),
		TEXT(R02Styles.BUTTON_TEXT, R02Styles.BUTTON_TEXT, TypeRole.TEXT_ACTION, 3, 0, 0, false),
		FILTER(R02Styles.BUTTON_FILTER, R02Styles.BUTTON_FILTER_PRESSED, TypeRole.FILTER, 3, 2, 28, true),
		TAB(R02Styles.TAB, R02Styles.TAB_SELECTED, TypeRole.TAB, 7, 1, 28, true),
		HEADER(R02Styles.HEADER_BUTTON, R02Styles.HEADER_BUTTON, TypeRole.HEADER_GLYPH, 0, 0, 26, true);

		final BoxStyle idle, selected;
		final TypeRole role;
		final int padY, padX, minHeight;
		final boolean centred;

		Variant(BoxStyle idle, BoxStyle selected, TypeRole role, int padY, int padX, int minHeight, boolean centred) {
			this.idle = idle; this.selected = selected; this.role = role; this.padY = padY; this.padX = padX; this.minHeight = minHeight; this.centred = centred;
		}
	}

	private final R02Skin skin;
	private final Variant variant;

	public R02Button(R02Skin skin, Variant variant, String text) {
		super(text);
		this.skin = skin;
		this.variant = variant;
		setContentAreaFilled(false);
		setBorderPainted(false);
		setFocusPainted(false);
		setOpaque(false);
		setRolloverEnabled(true);
		skin.art.addListener(n -> { if (variant.idle.assets().contains(n) || variant.selected.assets().contains(n)) repaint(); });
	}

	public Variant variant() { return variant; }

	Font font() {
		Font f = skin.type.font(variant.role);
		return variant == Variant.FILTER && isSelected() ? f.deriveFont(Font.BOLD) : f;
	}

	/** Header Back / Settings buttons with their accessible names (the shell owns the actions). */
	public static R02Button headerBack(R02Skin skin) { return header(skin, "‹", "Back"); }
	public static R02Button headerSettings(R02Skin skin) { return header(skin, "⚙", "Settings"); }

	private static R02Button header(R02Skin skin, String glyph, String name) {
		R02Button b = new R02Button(skin, Variant.HEADER, glyph);
		b.getAccessibleContext().setAccessibleName(name);
		b.setToolTipText(name);
		return b;
	}

	private void paintHeaderGlyph(Graphics2D g, int w, int h, Color c) {
		g.setColor(c);
		double s = skin.type.px(TypeRole.HEADER_GLYPH) / 18.0, cx = w / 2.0, cy = h / 2.0;
		g.setStroke(new BasicStroke((float) (1.8 * s), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		if (getText().equals("‹")) {
			java.awt.geom.Path2D p = new java.awt.geom.Path2D.Double();
			p.moveTo(cx + 2.5 * s, cy - 5 * s); p.lineTo(cx - 2.5 * s, cy); p.lineTo(cx + 2.5 * s, cy + 5 * s);
			g.draw(p);
			return;
		}
		for (int i = 0; i < 8; i++) {
			double t = Math.PI * i / 4;
			g.draw(new java.awt.geom.Line2D.Double(cx + Math.cos(t) * 4.5 * s, cy + Math.sin(t) * 4.5 * s, cx + Math.cos(t) * 7 * s, cy + Math.sin(t) * 7 * s));
		}
		g.draw(new java.awt.geom.Ellipse2D.Double(cx - 4.5 * s, cy - 4.5 * s, 9 * s, 9 * s));
		g.draw(new java.awt.geom.Ellipse2D.Double(cx - 1.6 * s, cy - 1.6 * s, 3.2 * s, 3.2 * s));
	}

	@Override
	public int heightForWidth(int width) {
		FontMetrics fm = getFontMetrics(font());
		int lh = Math.max(fm.getHeight(), skin.type.lineHeight(variant.role));
		int lines = Math.max(1, Text.wrap(getText(), fm, width - 2 * variant.padX - 2).size());
		return Math.max(variant.minHeight, lines * lh + 2 * variant.padY + 2);
	}

	@Override
	public Dimension getPreferredSize() {
		if (isPreferredSizeSet()) return super.getPreferredSize();
		FontMetrics fm = getFontMetrics(font());
		int w = Math.max(variant == Variant.HEADER ? 26 : 24, fm.stringWidth(getText()) + 2 * variant.padX + 2);
		return new Dimension(w, heightForWidth(w));
	}

	@Override
	protected void paintComponent(Graphics g0) {
		Graphics2D g = com.feralenterprises.raccoon.ui.r02.type.GameTextGraphics.wrap((Graphics2D) g0.create());
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		ButtonModel m = getModel();
		int w = getWidth(), h = getHeight();
		BoxStyle st = isSelected() ? variant.selected : variant.idle;
		if (!isEnabled()) g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.55f));
		if (m.isPressed() && m.isArmed()) g.translate(0, 1);
		st.paintCached(g, w, h, Text.ready(skin, st.assets()), skin.images(), false);
		if (isEnabled() && m.isRollover() && variant != Variant.TEXT) {
			Graphics2D hg = com.feralenterprises.raccoon.ui.r02.type.GameTextGraphics.wrap((Graphics2D) g.create());
			hg.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.07f));
			hg.setColor(Color.WHITE);
			hg.fill(st.shape(new java.awt.geom.Rectangle2D.Double(0, 0, w, h)));
			hg.dispose();
		}
		Font f = font();
		FontMetrics fm = g.getFontMetrics(f);
		int lh = Math.max(fm.getHeight(), skin.type.lineHeight(variant.role));
		List<String> lines = Text.wrap(getText(), fm, w - 2 * variant.padX - 2);
		float y = (h - lines.size() * lh) / 2f;
		Color c = st.text == null ? Color.WHITE : (isEnabled() && m.isRollover() && variant == Variant.TEXT ? st.text.brighter() : st.text);
		if (variant == Variant.HEADER && (getText().equals("‹") || getText().equals("⚙"))) { // vector glyphs: no font dependence
			paintHeaderGlyph(g, w, h, st.text);
			lines = java.util.Collections.emptyList();
		}
		for (String l : lines) {
			float x = variant.centred ? (w - fm.stringWidth(l)) / 2f : variant.padX;
			st.textFx.draw(g, l, f, c, x, y + (lh + fm.getAscent() - fm.getDescent()) / 2f);
			y += lh;
		}
		if (isFocusOwner()) {
			g.setColor(R02Styles.FOCUS);
			g.setStroke(new BasicStroke(2f));
			g.draw(new RoundRectangle2D.Double(1, 1, w - 2, h - 2, 2 * st.radius + 2, 2 * st.radius + 2));
		}
		g.dispose();
	}
}
