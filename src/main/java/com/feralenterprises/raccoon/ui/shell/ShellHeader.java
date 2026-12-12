package com.feralenterprises.raccoon.ui.shell;

import com.feralenterprises.raccoon.ui.asset.ArtKey;
import com.feralenterprises.raccoon.ui.component.RButton;
import com.feralenterprises.raccoon.ui.component.TextBlock;
import com.feralenterprises.raccoon.ui.component.Tone;
import com.feralenterprises.raccoon.ui.layout.StackLayout;
import com.feralenterprises.raccoon.ui.paint.Paints;
import com.feralenterprises.raccoon.ui.r02.R02Look;
import com.feralenterprises.raccoon.ui.theme.FontRole;
import com.feralenterprises.raccoon.ui.theme.Palette;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.BasicStroke;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import javax.swing.JPanel;

/**
 * The one compact header every page shares (owner clarification, roadmap #1): panel name on the left; Back and Settings
 * are adjacent fixed controls at the far right, Settings rightmost. While the rail is hidden, a destinations menu
 * button sits left of the title. Height is about 29 px at Default text; the title wraps rather than clips.
 */
public final class ShellHeader extends JPanel {
	private static final int BTN = 22;
	private static final int PAD = 4, GAP = 2;
	private final UiContext ctx;
	private final GlyphButton back, settings, menu;
	private final TextBlock title;

	public ShellHeader(UiContext ctx) {
		this.ctx = ctx;
		setOpaque(true);
		back = new GlyphButton(ctx, "Back", true);
		settings = new GlyphButton(ctx, "Settings", false);
		menu = new GlyphButton(ctx, "Destinations", null);
		menu.setVisible(false);
		title = new HeaderTitle(ctx);
		add(back);
		add(menu);
		add(title);
		add(settings);
		setLayout(new Layout());
	}

	public RButton back() { return back; }
	public RButton settings() { return settings; }
	public TextBlock title() { return title; }
	/** Destination menu shown only while the rail is hidden, so navigation is never duplicated. */
	public RButton menu() { return menu; }

	private boolean r02() { return R02Look.of(ctx) != null; }
	private int btn() { return r02() ? R02Look.HEADER_BUTTON : BTN; }
	/** R02 header padding: 2px 4px 2px 8px. */
	private int leftControls() { return (menu.isVisible() ? PAD + btn() + GAP : (r02() ? 8 - GAP : PAD)); }
	private int rightControls() { return 2 * btn() + GAP + PAD; }

	private int titleWidth(int w) { return Math.max(1, w - leftControls() - rightControls() - 2 * GAP); }

	@Override
	public Dimension getPreferredSize() {
		int w = getWidth() > 0 ? getWidth() : 225;
		if (r02()) return new Dimension(w, Math.max(R02Look.HEADER_HEIGHT, StackLayout.heightFor(title, titleWidth(w)) + 13));
		return new Dimension(w, Math.max(BTN, StackLayout.heightFor(title, titleWidth(w))) + 7);
	}

	@Override public boolean isOpaque() { return !r02(); }

	@Override
	protected void paintComponent(Graphics g) {
		R02Look look = R02Look.of(ctx);
		if (look != null) {
			Graphics2D g2 = Paints.prepare(g);
			// Shadow below (0 3px 8px) is painted by the column over the page; here the timber band and its rule.
			com.feralenterprises.raccoon.ui.r02.paint.R02Styles.HEADER.paint(g2, new java.awt.geom.Rectangle2D.Double(0, 0, getWidth(), getHeight()), look.skin.images(), false);
			if (!sparkling) { sparkling = true; com.feralenterprises.raccoon.ui.r02.env.Motion.animate(this, ctx, null); }
			paintSparkles(g2, getWidth(), getHeight(), com.feralenterprises.raccoon.ui.r02.env.Motion.seconds(ctx));
			g2.dispose();
			return;
		}
		Graphics2D g2 = Paints.prepare(g);
		Palette p = ctx.palette();
		g2.setColor(ctx.themed() ? p.panel : p.panelRaised);
		g2.fillRect(0, 0, getWidth(), getHeight());
		if (ctx.themed()) {
			Paints.tile(g2, ctx.assets().art(ArtKey.SURFACE_TIMBER), 0, 0, getWidth(), getHeight(), 0.30f);
			g2.setColor(Paints.alpha(p.accent, 150));
		} else g2.setColor(p.border);
		g2.drawLine(0, getHeight() - 1, getWidth(), getHeight() - 1);
		g2.dispose();
	}

	private boolean sparkling;

	/**
	 * Burrow of Legends: a few gold four-point sparkles that twinkle in and out across the title band (fixed places,
	 * staggered phases, never over the buttons). Reduced motion freezes them at their first frame (all faint).
	 */
	private void paintSparkles(Graphics2D g, int w, int h, double t) {
		double[][] at = {{0.18, 0.30, 3.1, 0.0}, {0.36, 0.72, 4.3, 1.2}, {0.52, 0.22, 3.7, 2.1}, {0.64, 0.66, 5.2, 0.6}, {0.27, 0.80, 4.8, 3.0}, {0.46, 0.50, 6.1, 4.4}};
		int right = w - rightControls();
		java.awt.Composite oc = g.getComposite();
		for (double[] s : at) {
			double x = leftControls() + s[0] * (right - leftControls()) * 1.3, y = s[1] * h;
			if (x > right - 6) continue;
			double k = Math.pow(Math.max(0, Math.sin(2 * Math.PI * (t / s[2]) + s[3])), 4);
			float a = (float) (0.12 + 0.88 * k);
			double r = 1.5 + 2.5 * k;
			g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, a * 0.45f));
			g.setColor(com.feralenterprises.raccoon.ui.r02.paint.R02Styles.GOLD_GLOW);
			g.fill(new java.awt.geom.Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r));
			g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, a));
			g.setColor(new java.awt.Color(255, 246, 214));
			java.awt.geom.Path2D.Double star = new java.awt.geom.Path2D.Double();
			double l = r * 1.6, q = r * 0.28;
			star.moveTo(x, y - l); star.lineTo(x + q, y - q); star.lineTo(x + l, y); star.lineTo(x + q, y + q);
			star.lineTo(x, y + l); star.lineTo(x - q, y + q); star.lineTo(x - l, y); star.lineTo(x - q, y - q); star.closePath();
			g.fill(star);
		}
		g.setComposite(oc);
	}

	private final class Layout implements LayoutManager {
		@Override
		public void layoutContainer(Container c) {
			int w = getWidth(), h = getHeight(), b = btn();
			int y = r02() ? 1 : (h - b) / 2;
			if (menu.isVisible()) menu.setBounds(PAD, y, b, b);
			settings.setBounds(w - PAD - b, y, b, b);
			back.setBounds(w - PAD - 2 * b - GAP, y, b, b);
			int tw = titleWidth(w), th = StackLayout.heightFor(title, tw);
			title.setBounds(leftControls() + GAP, (h - th) / 2, tw, th);
		}

		@Override public Dimension preferredLayoutSize(Container c) { return getPreferredSize(); }
		@Override public Dimension minimumLayoutSize(Container c) { return getPreferredSize(); }
		@Override public void addLayoutComponent(String n, Component c) { }
		@Override public void removeLayoutComponent(Component c) { }
	}

	/** Icon-only control drawn with vector shapes (no font glyph dependence), labelled for tooltips and a11y. */
	static final class GlyphButton extends RButton {
		private final Boolean backGlyph;

		GlyphButton(UiContext ctx, String label, Boolean backGlyph) {
			super(ctx, "");
			this.backGlyph = backGlyph;
			setToolTipText(label);
			getAccessibleContext().setAccessibleName(label);
			setName(label.toLowerCase());
		}

		@Override public Dimension getPreferredSize() { int b = R02Look.of(context()) != null ? R02Look.HEADER_BUTTON : BTN; return new Dimension(b, b); }
		@Override public int heightForWidth(int w) { return getPreferredSize().height; }

		@Override
		protected void paintComponent(Graphics g) {
			R02Look look = R02Look.of(context());
			if (look != null) { paintR02(g, look); return; }
			super.paintComponent(g);
			Graphics2D g2 = Paints.prepare(g);
			UiContext c = context();
			g2.setColor(isEnabled() ? c.palette().text : c.palette().muted);
			g2.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			int w = getWidth(), h = getHeight();
			if (backGlyph == null) {
				for (int i = 0; i < 3; i++) g2.drawLine((int) (w * 0.3), (int) (h * (0.32 + 0.18 * i)), (int) (w * 0.7), (int) (h * (0.32 + 0.18 * i)));
			} else if (backGlyph) {
				Path2D a = new Path2D.Float();
				a.moveTo(w * 0.58, h * 0.28); a.lineTo(w * 0.36, h * 0.5); a.lineTo(w * 0.58, h * 0.72);
				g2.draw(a);
			} else {
				double cx = w / 2.0, cy = h / 2.0;
				for (int i = 0; i < 8; i++) {
					double t = Math.PI * i / 4;
					g2.draw(new java.awt.geom.Line2D.Double(cx + Math.cos(t) * 4.5, cy + Math.sin(t) * 4.5, cx + Math.cos(t) * 7.5, cy + Math.sin(t) * 7.5));
				}
				g2.draw(new Ellipse2D.Double(cx - 4.5, cy - 4.5, 9, 9));
			}
			g2.dispose();
		}
	
		/** Approved header icon button: 26x26 bronze, glyph #f2d58e, disabled at 0.42 opacity (Back on Home). */
		private void paintR02(Graphics g, R02Look look) {
			Graphics2D g2 = Paints.prepare(g);
			if (!isEnabled()) g2.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, 0.42f));
			int w = getWidth(), h = getHeight();
			R02Look.HEADER_ICON.paint(g2, new java.awt.geom.Rectangle2D.Double(1, 1, w - 2, h - 2), look.skin.images());
			if (getModel().isRollover() && isEnabled()) { g2.setColor(new java.awt.Color(242, 213, 142, 40)); g2.fill(new java.awt.geom.RoundRectangle2D.Double(1, 1, w - 2, h - 2, 12, 12)); }
			double s = 18 / 18.0 * (w - 2) / 24.0, cx = w / 2.0, cy = h / 2.0;
			for (int pass = 0; pass < 2; pass++) {
				// text-shadow 0 1px 2px #100a04 under the glyph
				g2.setColor(pass == 0 ? new java.awt.Color(16, 10, 4, 200) : new java.awt.Color(242, 213, 142));
				double oy = pass == 0 ? 1 : 0;
				g2.setStroke(new BasicStroke((float) (1.8 * s), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
				if (backGlyph == null) {
					for (int i = 0; i < 3; i++) g2.draw(new java.awt.geom.Line2D.Double(cx - 5 * s, cy - 4 * s + 4 * s * i + oy, cx + 5 * s, cy - 4 * s + 4 * s * i + oy));
				} else if (backGlyph) {
					Path2D a = new Path2D.Double();
					a.moveTo(cx + 2.5 * s, cy - 5 * s + oy); a.lineTo(cx - 2.5 * s, cy + oy); a.lineTo(cx + 2.5 * s, cy + 5 * s + oy);
					g2.draw(a);
				} else {
					for (int i = 0; i < 8; i++) {
						double t = Math.PI * i / 4;
						g2.draw(new java.awt.geom.Line2D.Double(cx + Math.cos(t) * 4.5 * s, cy + Math.sin(t) * 4.5 * s + oy, cx + Math.cos(t) * 7 * s, cy + Math.sin(t) * 7 * s + oy));
					}
					g2.draw(new java.awt.geom.Ellipse2D.Double(cx - 4.5 * s, cy - 4.5 * s + oy, 9 * s, 9 * s));
					g2.draw(new java.awt.geom.Ellipse2D.Double(cx - 1.6 * s, cy - 1.6 * s + oy, 3.2 * s, 3.2 * s));
				}
			}
			if (isFocusOwner()) {
				g2.setComposite(java.awt.AlphaComposite.SrcOver);
				g2.setColor(com.feralenterprises.raccoon.ui.r02.paint.R02Styles.FOCUS);
				g2.setStroke(new BasicStroke(2f));
				g2.draw(new java.awt.geom.RoundRectangle2D.Double(0, 0, w - 1, h - 1, 12, 12));
			}
			g2.dispose();
		}
	}

	/** The panel title: approved Georgia 14 bold #f1d7a5 with its engraved shadow while the R02 look is attached. */
	static final class HeaderTitle extends TextBlock {
		HeaderTitle(UiContext ctx) { super(ctx, "", FontRole.TITLE, Tone.TEXT); }

		private java.awt.Font r02Font() {
			R02Look l = R02Look.of(ctx);
			return l == null ? null : l.skin.type.font(com.feralenterprises.raccoon.ui.r02.type.TypeRole.PANEL_TITLE);
		}

		@Override
		public int heightForWidth(int width) {
			java.awt.Font f = r02Font();
			if (f == null) return super.heightForWidth(width);
			java.awt.FontMetrics fm = getFontMetrics(f);
			return Math.max(1, com.feralenterprises.raccoon.ui.layout.TextWrap.wrap(text(), fm, width).size()) * 16;
		}

		@Override
		protected void paintComponent(Graphics g) {
			java.awt.Font f = r02Font();
			if (f == null) { super.paintComponent(g); return; }
			Graphics2D g2 = Paints.prepare(g);
			g2.setFont(f);
			java.awt.FontMetrics fm = g2.getFontMetrics();
			int lh = 16, y = (lh - fm.getHeight()) / 2 + fm.getAscent();
			for (String l : com.feralenterprises.raccoon.ui.layout.TextWrap.wrap(text(), fm, getWidth())) {
				// text-shadow: rgba(0,0,0,.85) 0 -1px, rgba(255,225,160,.18) 0 1px, then the glyphs
				// in-game title: orange over a hard 1 px black shadow
				g2.setColor(com.feralenterprises.raccoon.ui.r02.paint.R02Styles.OSRS_SHADOW); g2.drawString(l, 1, y + 1);
				g2.setColor(com.feralenterprises.raccoon.ui.r02.paint.R02Styles.OSRS_ORANGE); g2.drawString(l, 0, y);
				y += lh;
			}
			g2.dispose();
		}
	}
}
