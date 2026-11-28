package com.feralenterprises.raccoon.ui.r02.component;

import com.feralenterprises.raccoon.ui.layout.StackPanel;
import com.feralenterprises.raccoon.ui.r02.R02Skin;
import com.feralenterprises.raccoon.ui.r02.paint.BoxStyle;
import com.feralenterprises.raccoon.ui.r02.paint.R02Styles;
import java.awt.Graphics;
import java.awt.Graphics2D;
import javax.swing.BorderFactory;
import javax.swing.JComponent;

/**
 * The polished stone-and-brass card: textured gradient, 1 px brass border, inset highlight, ring and drop shadow,
 * bronze corner brackets and top rule. Layout is the framework's {@link StackPanel} (height-for-width, never clips):
 * an optional {@link SectionHead} flush inside the 1 px border, then a body with 6 px padding.
 */
public class R02Card extends StackPanel {
	private final R02Skin skin;
	private final BoxStyle style;
	private final StackPanel body;

	public R02Card(R02Skin skin, SectionHead head) { this(skin, head, R02Styles.CARD, 6); }

	public R02Card(R02Skin skin, SectionHead head, BoxStyle style, int bodyGap) {
		super(0);
		this.skin = skin;
		this.style = style;
		setOpaque(false);
		setBorder(BorderFactory.createEmptyBorder(1, 1, 1, 1));
		if (head != null) add(head);
		body = new StackPanel(bodyGap);
		body.setOpaque(false);
		body.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
		add(body);
		skin.art.addListener(n -> { if (style.assets().contains(n)) repaint(); });
	}

	/** Children go in the padded body. */
	public R02Card addBody(JComponent... children) {
		for (JComponent c : children) body.add(c);
		return this;
	}

	public StackPanel body() { return body; }

	public BoxStyle style() { return style; }

	@Override
	protected void paintComponent(Graphics g0) {
		Graphics2D g = (Graphics2D) g0.create();
		int w = getWidth(), h = getHeight();
		java.awt.image.BufferedImage chrome = com.feralenterprises.raccoon.ui.r02.paint.PaintCache.SHARED.get(java.util.Arrays.<Object>asList("card-body", style.id(), w, h,
			scale(g), Text.ready(skin, style.assets())), () -> render(w, h, scale(g), false));
		g.drawImage(chrome, 0, 0, w, h, null);
		g.dispose();
	}

	/** The brackets and top rule are drawn over the content (the master's card pseudo-elements sit above the head). */
	@Override
	protected void paintChildren(Graphics g0) {
		super.paintChildren(g0);
		Graphics2D g = (Graphics2D) g0.create();
		int w = getWidth(), h = getHeight();
		java.awt.image.BufferedImage deco = com.feralenterprises.raccoon.ui.r02.paint.PaintCache.SHARED.get(java.util.Arrays.<Object>asList("card-deco", style.id(), w, h,
			scale(g)), () -> render(w, h, scale(g), true));
		g.drawImage(deco, 0, 0, w, h, null);
		g.dispose();
	}

	private static int scale(Graphics2D g) { return (int) Math.max(1, Math.ceil(g.getTransform().getScaleX() - 1e-6)); }

	private java.awt.image.BufferedImage render(int w, int h, int s, boolean decorations) {
		java.awt.image.BufferedImage b = new java.awt.image.BufferedImage(w * s, h * s, java.awt.image.BufferedImage.TYPE_INT_ARGB_PRE);
		Graphics2D bg = b.createGraphics();
		bg.scale(s, s);
		java.awt.geom.Rectangle2D r = new java.awt.geom.Rectangle2D.Double(0, 0, w, h);
		if (decorations) style.paintDecorations(bg, r, skin.images()); else style.paint(bg, r, skin.images(), false, false);
		bg.dispose();
		return b;
	}
}
