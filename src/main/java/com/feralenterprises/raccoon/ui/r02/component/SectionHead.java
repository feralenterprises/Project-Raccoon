package com.feralenterprises.raccoon.ui.r02.component;

import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.r02.R02Skin;
import com.feralenterprises.raccoon.ui.r02.paint.BoxStyle;
import com.feralenterprises.raccoon.ui.r02.paint.ImageFx;
import com.feralenterprises.raccoon.ui.r02.paint.R02Styles;
import com.feralenterprises.raccoon.ui.r02.type.TypeRole;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;
import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleRole;
import javax.swing.JComponent;

/**
 * Card heading in its two approved variants: the parchment ribbon (feature cards, 28 px) and the timber head (26 px,
 * optionally a disclosure with a chevron). Live, wrapping title; optional 17 px icon. Behaviour (expand / collapse) is
 * owned by the caller: this component only shows the expanded state it is given.
 */
public final class SectionHead extends JComponent implements HeightForWidth {
	public enum Variant { PARCHMENT, TIMBER }

	private static final Color CHEVRON = new Color(214, 189, 138);
	private final R02Skin skin;
	private final Variant variant;
	private String title;
	private String icon;
	private Boolean expanded; // null: not a disclosure

	public SectionHead(R02Skin skin, Variant variant, String title) {
		this.skin = skin;
		this.variant = variant;
		this.title = title;
		setOpaque(false);
		skin.art.addListener(n -> { if (style().assets().contains(n) || n.equals(icon)) repaint(); });
		getAccessibleContext().setAccessibleName(title);
	}

	public SectionHead icon(String artName) { icon = artName; repaint(); return this; }
	/** Makes this a disclosure head showing {@code expanded}; null removes the chevron. */
	public SectionHead disclosure(Boolean isExpanded) { expanded = isExpanded; repaint(); return this; }
	public void setTitle(String t) { title = t; getAccessibleContext().setAccessibleName(t); revalidate(); repaint(); }
	public String title() { return title; }
	public Variant variant() { return variant; }

	BoxStyle style() { return variant == Variant.PARCHMENT ? R02Styles.HEAD_PARCHMENT : R02Styles.HEAD_TIMBER; }
	TypeRole role() { return variant == Variant.PARCHMENT ? TypeRole.SECTION_HEAD : TypeRole.SUMMARY_HEAD; }
	int minHeight() { return variant == Variant.PARCHMENT ? 28 : 26; }
	int textX() { return 6 + (icon != null ? 17 + 5 : 0); }
	int textWidth(int w) { return Math.max(1, w - textX() - 6 - (expanded != null ? 16 : 0)); }

	@Override
	public int heightForWidth(int width) {
		List<String> lines = Text.wrap(title, skin.type.metrics(role()), textWidth(width));
		return Math.max(minHeight(), 8 + lines.size() * skin.type.lineHeight(role()));
	}

	@Override public Dimension getPreferredSize() { int w = getWidth() > 0 ? getWidth() : 209; return new Dimension(w, heightForWidth(w)); }

	@Override
	public AccessibleContext getAccessibleContext() {
		if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {
			@Override public AccessibleRole getAccessibleRole() { return AccessibleRole.LABEL; }
		};
		return accessibleContext;
	}

	@Override
	protected void paintComponent(Graphics g0) {
		Graphics2D g = com.feralenterprises.raccoon.ui.r02.type.GameTextGraphics.wrap((Graphics2D) g0.create());
		int w = getWidth(), h = getHeight();
		BoxStyle st = style();
		st.paintCached(g, w, h, Text.ready(skin, st.assets()), skin.images());
		if (icon != null) {
			BufferedImage img = skin.image(icon); // bundled art or native game art (skill glyphs, sprites, items)
			if (img != null) {
				int[] r = ImageFx.contain(img, 6, (h - 17) / 2.0, 17, 17);
				boolean pixel = icon.startsWith("skill-") || icon.startsWith("sprite-") || icon.startsWith("item-");
				if (pixel) ImageFx.sprite(g, img, r[0], r[1], r[2], r[3]); else ImageFx.art(g, img, r[0], r[1], r[2], r[3]);
			}
		}
		Font f = skin.type.font(role());
		FontMetrics fm = g.getFontMetrics(f);
		int lh = skin.type.lineHeight(role());
		List<String> lines = Text.wrap(title, fm, textWidth(w));
		float y = (h - lines.size() * lh) / 2f;
		for (String l : lines) { st.textFx.draw(g, l, f, st.text, textX(), y + (lh + fm.getAscent() - fm.getDescent()) / 2f); y += lh; }
		if (expanded != null) { // vector chevron (no font glyph dependence): ⌄ closed, ⌃ open
			g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
			g.setColor(CHEVRON);
			g.setStroke(new java.awt.BasicStroke(1.6f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
			double cx = w - 11, cy = h / 2.0, d = expanded ? -1 : 1;
			java.awt.geom.Path2D p = new java.awt.geom.Path2D.Double();
			p.moveTo(cx - 4, cy - 2 * d); p.lineTo(cx, cy + 2 * d); p.lineTo(cx + 4, cy - 2 * d);
			g.draw(p);
		}
		g.dispose();
	}
}
