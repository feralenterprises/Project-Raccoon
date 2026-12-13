package com.feralenterprises.raccoon.ui.component;

import com.feralenterprises.raccoon.ui.shell.Lantern;
import com.feralenterprises.raccoon.ui.layout.StackPanel;
import com.feralenterprises.raccoon.ui.paint.FrameBorder;
import com.feralenterprises.raccoon.ui.paint.Paints;
import com.feralenterprises.raccoon.ui.theme.FontRole;
import com.feralenterprises.raccoon.ui.theme.Tokens;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import javax.swing.JComponent;

/** Framed container: stone frame (or line), its own content surface, optional live heading, stacked children. */
public class Card extends StackPanel {
	private final UiContext ctx;
	private TextBlock heading;
	private final com.feralenterprises.raccoon.ui.r02.env.Motion.Rise rise;

	public Card(UiContext ctx, String heading) {
		super(Tokens.GAP);
		this.ctx = ctx;
		setBorder(new FrameBorder(ctx, 0));
		// Polish layer: top-level cards settle in when their destination opens (rp-rise), staggered by position.
		rise = new com.feralenterprises.raccoon.ui.r02.env.Motion.Rise(this, ctx,
			() -> com.feralenterprises.raccoon.ui.r02.env.Motion.siblingIndex(this, Card.class));
		if (heading != null) {
			TextBlock h = new CardHeading(ctx, heading);
			h.setName("card-heading");
			this.heading = h;
			add(h);
		}
	}

	public Card addAll(JComponent... children) {
		for (JComponent c : children) super.add(c);
		return this;
	}

	/**
	 * R02 heading text colour; null keeps the approved default (#f1d7a5). Pages with a per-encounter environment
	 * (Outfitter: {@code .of-card .sectionhead { color: var(--light) }}) override this.
	 */
	protected java.awt.Color headingColor() { return null; }

	/** The heading component, or null for an unheaded card (pages that paint their own head band need its bounds). */
	protected JComponent headingComponent() { return heading; }

	/** R02: a headed card starts its timber head band 1 px below the border (4 px text padding). */
	@Override
	public Insets getInsets() {
		Insets in = super.getInsets();
		if (heading != null && heading.isVisible() && com.feralenterprises.raccoon.ui.r02.R02Look.of(ctx) != null) return new Insets(5, in.left, in.bottom, in.right);
		return in;
	}

	/** Nested cards ride with their parent card; only top-level cards rise on their own. */
	@Override
	public void paint(Graphics g) {
		Graphics2D r = javax.swing.SwingUtilities.getAncestorOfClass(Card.class, this) == null ? rise.begin(g) : null;
		if (r == null) { super.paint(g); return; }
		try { super.paint(r); } finally { r.dispose(); }
	}

	@Override
	protected void paintComponent(Graphics g) {
		com.feralenterprises.raccoon.ui.r02.R02Look look = com.feralenterprises.raccoon.ui.r02.R02Look.of(ctx);
		if (look != null) { paintR02((Graphics2D) g, look, false); return; }
		Graphics2D g2 = Paints.prepare(g);
		Insets in = getInsets();
		int band = Math.max(2, in.left - 4);
		g2.setColor(ctx.themed() ? Paints.alpha(ctx.palette().panel, 236) : ctx.palette().panel);
		g2.fillRect(band, band, getWidth() - 2 * band, getHeight() - 2 * band);
		g2.dispose();
	}

	@Override
	protected void paintChildren(Graphics g) {
		super.paintChildren(g);
		com.feralenterprises.raccoon.ui.r02.R02Look look = com.feralenterprises.raccoon.ui.r02.R02Look.of(ctx);
		if (look != null) paintR02((Graphics2D) g, look, true);
	}

	/** Approved card (home__default section.card) with its timber head (summary.sectionhead) when headed. */
	private void paintR02(Graphics2D g0, com.feralenterprises.raccoon.ui.r02.R02Look look, boolean decorations) {
		if (Lantern.active(this)) {
			if (!decorations) {
				int band = heading != null && heading.isVisible()
					? heading.getY() + CardHeading.textHeight(ctx, heading, heading.getWidth()) + 4 : 0;
				Lantern.panel(g0, look, getWidth(), getHeight(), band);
			}
			return;
		}
		Graphics2D g2 = Paints.prepare(g0);
		int w = getWidth(), h = getHeight();
		java.awt.geom.Rectangle2D r = new java.awt.geom.Rectangle2D.Double(0, 0, w, h);
		com.feralenterprises.raccoon.ui.r02.paint.BoxStyle card = com.feralenterprises.raccoon.ui.r02.paint.R02Styles.CARD;
		if (decorations) {
			card.paintDecorations(g2, r, look.skin.images());
		} else {
			card.paint(g2, r, look.skin.images(), true, false);
			if (heading != null && heading.isVisible()) {
				int bottom = heading.getY() + CardHeading.textHeight(ctx, heading, heading.getWidth()) + 4;
				java.awt.Shape clip = g2.getClip();
				g2.clip(new java.awt.geom.RoundRectangle2D.Double(1, 1, w - 2, h - 2, 8, 8));
				com.feralenterprises.raccoon.ui.r02.paint.R02Styles.HEAD_TIMBER.paint(g2, new java.awt.geom.Rectangle2D.Double(1, 1, w - 2, bottom), look.skin.images(), false);
				g2.setClip(clip);
			}
		}
		g2.dispose();
	}

	/** Card heading: R02 Georgia 13 bold #f1d7a5 on the timber head; prototype TITLE text otherwise. */
	static final class CardHeading extends TextBlock {
		CardHeading(UiContext ctx, String text) { super(ctx, text, FontRole.TITLE, Tone.TEXT); }

		static java.awt.Font font(UiContext ctx) {
			com.feralenterprises.raccoon.ui.r02.R02Look l = com.feralenterprises.raccoon.ui.r02.R02Look.of(ctx);
			return l == null ? null : l.skin.type.font(com.feralenterprises.raccoon.ui.r02.type.TypeRole.SUMMARY_HEAD);
		}

		static int lineHeight(UiContext ctx) {
			com.feralenterprises.raccoon.ui.r02.R02Look l = com.feralenterprises.raccoon.ui.r02.R02Look.of(ctx);
			return l == null ? 0 : l.skin.type.lineHeight(com.feralenterprises.raccoon.ui.r02.type.TypeRole.SUMMARY_HEAD);
		}

		static int textHeight(UiContext ctx, TextBlock t, int width) {
			java.awt.Font f = font(ctx);
			java.awt.FontMetrics fm = t.getFontMetrics(f);
			return Math.max(1, com.feralenterprises.raccoon.ui.layout.TextWrap.wrap(t.text(), fm, Math.max(1, width)).size()) * lineHeight(ctx);
		}

		/** Text, then 4 px head padding, 1 px rule and the 6 px body padding (less the stack gap that follows). */
		@Override
		public int heightForWidth(int width) {
			if (font(ctx) == null) return super.heightForWidth(width);
			return textHeight(ctx, this, width) + 4 + 1 + 6 - com.feralenterprises.raccoon.ui.theme.Tokens.GAP + 2;
		}

		@Override
		protected void paintComponent(Graphics g) {
			java.awt.Font f = font(ctx);
			if (f == null) { super.paintComponent(g); return; }
			Graphics2D g2 = Paints.prepare(g);
			g2.setFont(f);
			java.awt.FontMetrics fm = g2.getFontMetrics();
			int lh = lineHeight(ctx), y = (lh - fm.getHeight()) / 2 + fm.getAscent();
			java.awt.Color custom = getParent() instanceof Card ? ((Card) getParent()).headingColor() : null;
			java.awt.Color face = custom != null ? custom : Lantern.active(this) ? Lantern.GOLD : new java.awt.Color(241, 215, 165);
			for (String l : com.feralenterprises.raccoon.ui.layout.TextWrap.wrap(text(), fm, getWidth())) {
				g2.setColor(new java.awt.Color(16, 10, 4, 220)); g2.drawString(l, 0, y + 1);
				g2.setColor(face); g2.drawString(l, 0, y);
				y += lh;
			}
			g2.dispose();
		}
	}
}
