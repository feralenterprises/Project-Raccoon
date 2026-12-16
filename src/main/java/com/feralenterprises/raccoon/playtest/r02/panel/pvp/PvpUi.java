package com.feralenterprises.raccoon.playtest.r02.panel.pvp;

import com.feralenterprises.raccoon.playtest.r02.shared.pvp.FightOutcome;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.FightRecord;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.RiskPreview;
import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.layout.StackLayout;
import com.feralenterprises.raccoon.ui.layout.StackPanel;
import com.feralenterprises.raccoon.ui.layout.TextWrap;
import com.feralenterprises.raccoon.ui.paint.Paints;
import com.feralenterprises.raccoon.ui.r02.env.Motion;
import com.feralenterprises.raccoon.ui.theme.FontRole;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.MultipleGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleRole;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;

/**
 * PVP-001: the PvP page's painted parts. One visual language: a smoked-iron card with a bronze head band (the R02 card
 * family), ember accents for risk and loss, verdigris for what is kept or dealt. Every part reports height-for-width
 * so text wraps instead of clipping at 225 px and every text size, and carries an accessible name with its facts.
 */
final class PvpUi {
	private PvpUi() { }

	// ---------------------------------------------------------------- palette

	static final Color INK = new Color(0x120e0b), FACE = new Color(0x2a2119), IRON = new Color(0x1c1814), IRON_HI = new Color(0x2f2820),
		EDGE = new Color(0x6b5136), METAL = new Color(0xc9a46a), HEAD = new Color(0xf1d7a5), TEXT = new Color(0xe6d9bf),
		MUTED = new Color(0xb5a68b), FAINT = new Color(0x8c7e68), EMBER = new Color(0xd2603f), BLOOD = new Color(0x9e2f22),
		KEPT = new Color(0x9fbf74), DEALT = new Color(0xd9b45f), ICE = new Color(0x8fc6dc), PRAYER = new Color(0xb6a4e6),
		SPLASH = new Color(0x7fa6e8), GOLD = new Color(0xe8c477), FOCUS = new Color(0xd8bc73);

	static Color outcomeColor(FightOutcome o) {
		switch (o) {
			case WIN: return KEPT;
			case DEATH: return EMBER;
			case ESCAPE: return ICE;
			case DISENGAGE: return GOLD;
			default: return FAINT;
		}
	}

	static Color kindColor(FightRecord.Kind k) {
		switch (k) {
			case HIT_TAKEN: case DIED: return EMBER;
			case HIT_DEALT: return DEALT;
			case ZERO_HIT: return MUTED;
			case SPLASH: return SPLASH;
			case ATE: case DRANK: return KEPT;
			case PRAYER: return PRAYER;
			case FROZEN: case TELEBLOCKED: return ICE;
			default: return FAINT;
		}
	}

	static Color alpha(Color c, float a) { return Paints.alpha(c, Math.max(0, Math.min(255, Math.round(a * 255)))); }

	static Color mix(Color a, Color b, float t) {
		return new Color(Math.round(a.getRed() + (b.getRed() - a.getRed()) * t), Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
			Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
	}

	// ---------------------------------------------------------------- type

	/** A framework font role (so the appearance's text size still scales), a weight and a size relative to the role. */
	enum Style {
		KICKER(FontRole.QUANTITY, Font.BOLD, 1f), HERO(FontRole.TITLE, Font.BOLD, 20f / 13f), HEAD(FontRole.TITLE, Font.BOLD, 1f),
		BIG(FontRole.TITLE, Font.BOLD, 18f / 13f), ROW(FontRole.SMALL, Font.BOLD, 1f), BODY(FontRole.BODY, Font.PLAIN, 1f),
		SMALL(FontRole.SMALL, Font.PLAIN, 1f), TINY(FontRole.QUANTITY, Font.PLAIN, 1f);

		final FontRole role;
		final int weight;
		final float scale;

		Style(FontRole role, int weight, float scale) { this.role = role; this.weight = weight; this.scale = scale; }

		Font font(UiContext ui) {
			Font f = ui.font(role);
			int style = ui.boldText() && (role == FontRole.BODY || role == FontRole.SMALL) ? weight | Font.BOLD : weight;
			return f.deriveFont(style, f.getSize2D() * scale);
		}
	}

	static Graphics2D prepare(Graphics g) {
		Graphics2D g2 = Paints.prepare(g);
		g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		return g2;
	}

	/** Wrapped text with a 1 px drop shadow; returns the y below it. */
	static int text(Graphics2D g, String s, Font f, Color c, int x, int y, int width, boolean shadow) {
		g.setFont(f);
		FontMetrics fm = g.getFontMetrics();
		for (String l : TextWrap.wrap(s, fm, Math.max(1, width))) {
			if (shadow) { g.setColor(new Color(0, 0, 0, 170)); g.drawString(l, x, y + fm.getAscent() + 1); }
			g.setColor(c);
			g.drawString(l, x, y + fm.getAscent());
			y += fm.getHeight();
		}
		return y;
	}

	static int lines(JComponent c, String s, Font f, int width) { return TextWrap.wrap(s, c.getFontMetrics(f), Math.max(1, width)).size(); }

	/** The smoked-iron surface shared by sections and tiles. */
	static void iron(Graphics2D g, int x, int y, int w, int h, float arc) {
		RoundRectangle2D r = new RoundRectangle2D.Float(x, y, w, h, arc, arc);
		g.setPaint(new GradientPaint(x, y, IRON_HI, x, y + h, IRON));
		g.fill(r);
		g.setPaint(new RadialGradientPaint(new Point2D.Float(x + w * 0.15f, y), Math.max(w, h), new float[] {0f, 1f},
			new Color[] {new Color(255, 214, 160, 18), new Color(255, 214, 160, 0)}));
		g.fill(r);
	}

	/** Bronze frame: dark outer line, lit inner line. */
	static void frame(Graphics2D g, int x, int y, int w, int h, float arc, Color edge) {
		g.setStroke(new BasicStroke(1f));
		g.setColor(new Color(0x0b0806));
		g.draw(new RoundRectangle2D.Float(x + 0.5f, y + 0.5f, w - 1, h - 1, arc, arc));
		g.setColor(edge);
		g.draw(new RoundRectangle2D.Float(x + 1.5f, y + 1.5f, w - 3, h - 3, arc - 1, arc - 1));
	}

	/** Activates on click, Enter or Space; repaints on focus and hover. */
	static void activator(JComponent c, Runnable action) {
		c.setFocusable(true);
		c.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		c.addMouseListener(new MouseAdapter() {
			@Override public void mouseClicked(MouseEvent e) { if (c.isEnabled()) { c.requestFocusInWindow(); action.run(); } }
			@Override public void mouseEntered(MouseEvent e) { c.putClientProperty("pvp.hover", Boolean.TRUE); c.repaint(); }
			@Override public void mouseExited(MouseEvent e) { c.putClientProperty("pvp.hover", null); c.repaint(); }
		});
		c.addKeyListener(new KeyAdapter() {
			@Override public void keyPressed(KeyEvent e) {
				if (e.getKeyCode() == KeyEvent.VK_ENTER || e.getKeyCode() == KeyEvent.VK_SPACE) { action.run(); e.consume(); }
			}
		});
		c.addFocusListener(new FocusAdapter() {
			@Override public void focusGained(FocusEvent e) { c.repaint(); }
			@Override public void focusLost(FocusEvent e) { c.repaint(); }
		});
	}

	static boolean hover(JComponent c) { return Boolean.TRUE.equals(c.getClientProperty("pvp.hover")); }

	static void focusRing(Graphics2D g, JComponent c, float arc) {
		if (!c.isFocusOwner()) return;
		g.setColor(FOCUS);
		g.setStroke(new BasicStroke(1.6f));
		g.draw(new RoundRectangle2D.Float(1, 1, c.getWidth() - 3, c.getHeight() - 3, arc, arc));
	}

	/** A painted part that is a fixed design width at rest and wraps with the page. */
	abstract static class Part extends JComponent implements HeightForWidth {
		private static final long serialVersionUID = 1L;
		final UiContext ui;
		Part(UiContext ui, String name) { this.ui = ui; setName(name); setOpaque(false); }
		Font font(Style s) { return s.font(ui); }
		@Override public Dimension getPreferredSize() { int w = getWidth() > 0 ? getWidth() : 213; return new Dimension(w, heightForWidth(w)); }

		/** An accessible context whose name is computed from the part's current facts. */
		AccessibleContext accessible(AccessibleRole role, java.util.function.Supplier<String> name) {
			return new AccessibleJComponent() {
				private static final long serialVersionUID = 1L;
				@Override public AccessibleRole getAccessibleRole() { return role; }
				@Override public String getAccessibleName() { return name.get(); }
			};
		}
	}

	// ---------------------------------------------------------------- hero

	/**
	 * The page's head: an ember-lit iron band with a skull medallion, the area kicker, the title and the character's
	 * skull / Protect Item state. A recording dot breathes while a fight is being recorded (motion follows Settings).
	 */
	static final class Hero extends Part {
		private static final long serialVersionUID = 1L;
		private final String kicker, title, state;
		private final boolean recording, danger;

		Hero(UiContext ui, String kicker, String title, String state, boolean recording, boolean danger) {
			super(ui, "pvp-hero");
			this.kicker = kicker;
			this.title = title;
			this.state = state;
			this.recording = recording;
			this.danger = danger;
			Motion.animate(this, ui, null);
		}

		private int copyX() { return com.feralenterprises.raccoon.ui.waystation.Waystation.of(ui) == null ? 76 : 63; }

		@Override public int heightForWidth(int width) {
			int cw = width - copyX() - 8;
			int h = 12 + lines(this, kicker, font(Style.KICKER), cw) * getFontMetrics(font(Style.KICKER)).getHeight() + 2
				+ lines(this, title, font(Style.HERO), cw) * getFontMetrics(font(Style.HERO)).getHeight() + 2
				+ lines(this, state, font(Style.SMALL), cw) * getFontMetrics(font(Style.SMALL)).getHeight() + 12;
			return Math.max(com.feralenterprises.raccoon.ui.waystation.Waystation.of(ui) == null ? 86 : 72, h);
		}

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = prepare(g);
			int w = getWidth(), h = getHeight();
			double t = Motion.seconds(ui);
			boolean still = Motion.still(ui);
			var ws = com.feralenterprises.raccoon.ui.waystation.Waystation.of(ui);
			if (ws != null) {
				ws.card(g2, 0, 0, w, h);
				medallion(g2, 32, h / 2, 19);
				int x = copyX(), cw = Math.max(1, w - x - 8);
				int block = lines(this, kicker, font(Style.KICKER), cw) * getFontMetrics(font(Style.KICKER)).getHeight() + 2
					+ lines(this, title, font(Style.HERO), cw) * getFontMetrics(font(Style.HERO)).getHeight() + 2
					+ lines(this, state, font(Style.SMALL), cw) * getFontMetrics(font(Style.SMALL)).getHeight();
				int y = (h - block) / 2;
				y = text(g2, kicker, font(Style.KICKER), danger ? EMBER : ws.color("text.secondary"), x, y, cw, true) + 2;
				y = text(g2, title, font(Style.HERO), ws.color("text.header"), x, y, cw, true) + 2;
				text(g2, state, font(Style.SMALL), ws.color("text.primary"), x, y, cw, true);
				if (recording) { g2.setColor(EMBER); g2.fillOval(13, 9, 6, 6); }
				g2.dispose(); return;
			}
			RoundRectangle2D shape = new RoundRectangle2D.Float(0, 0, w, h, 8, 8);
			g2.clip(shape);
			g2.setPaint(new LinearGradientPaint(0, 0, w, h, new float[] {0f, 0.55f, 1f},
				new Color[] {new Color(0x2a1610), new Color(0x1a110d), INK}));
			g2.fillRect(0, 0, w, h);
			// Hatched iron: faint diagonal strokes, the R02 stone without its texture.
			g2.setColor(new Color(255, 230, 190, 9));
			g2.setStroke(new BasicStroke(1f));
			for (int x = -h; x < w; x += 6) g2.drawLine(x, h, x + h, 0);
			// Ember glow behind the medallion, breathing over 5 s.
			double breathe = still ? 1 : 0.78 + 0.22 * Motion.wave(t, 5, 0);
			Color glow = danger ? EMBER : GOLD;
			g2.setPaint(new RadialGradientPaint(new Point2D.Float(38, h / 2f), 72f, new float[] {0f, 1f},
				new Color[] {alpha(glow, (float) (0.42 * breathe)), alpha(glow, 0f)}));
			g2.fillRect(0, 0, w, h);
			g2.setPaint(new GradientPaint(0, h - 22, alpha(INK, 0f), 0, h, alpha(INK, 0.9f)));
			g2.fillRect(0, 0, w, h);
			medallion(g2, 38, h / 2, 26);
			int x = copyX(), cw = w - x - 8;
			int block = lines(this, kicker, font(Style.KICKER), cw) * getFontMetrics(font(Style.KICKER)).getHeight() + 2
				+ lines(this, title, font(Style.HERO), cw) * getFontMetrics(font(Style.HERO)).getHeight() + 2
				+ lines(this, state, font(Style.SMALL), cw) * getFontMetrics(font(Style.SMALL)).getHeight();
			int y = (h - block) / 2;
			y = text(g2, kicker.toUpperCase(Locale.ROOT), font(Style.KICKER), danger ? EMBER : METAL, x, y, cw, true) + 2;
			y = text(g2, title, font(Style.HERO), HEAD, x, y, cw, true) + 2;
			text(g2, state, font(Style.SMALL), TEXT, x, y, cw, true);
			if (recording) {
				double pulse = still ? 1 : 0.55 + 0.45 * Motion.wave(t, 1.4, 0);
				g2.setColor(alpha(EMBER, (float) (0.35 * pulse)));
				g2.fill(new Ellipse2D.Float(w - 19, 7, 12, 12));
				g2.setColor(EMBER);
				g2.fill(new Ellipse2D.Float(w - 16, 10, 6, 6));
			}
			g2.setClip(null);
			frame(g2, 0, 0, w, h, 8, mix(EDGE, glow, 0.35f));
			g2.dispose();
		}

		/** Iron medallion with a bronze ring and a bone skull (vector, scales with the display). */
		private static void medallion(Graphics2D g, int cx, int cy, int r) {
			g.setPaint(new RadialGradientPaint(new Point2D.Float(cx - r / 3f, cy - r / 3f), r * 1.4f, new float[] {0f, 1f},
				new Color[] {new Color(0x3b3027), new Color(0x0f0c0a)}));
			g.fill(new Ellipse2D.Float(cx - r, cy - r, 2 * r, 2 * r));
			g.setStroke(new BasicStroke(2.2f));
			g.setPaint(new GradientPaint(cx, cy - r, new Color(0xf0cf8e), cx, cy + r, new Color(0x7a5a33)));
			g.draw(new Ellipse2D.Float(cx - r + 1, cy - r + 1, 2 * r - 2, 2 * r - 2));
			g.setStroke(new BasicStroke(1f));
			g.setColor(new Color(0, 0, 0, 120));
			g.draw(new Ellipse2D.Float(cx - r + 4, cy - r + 4, 2 * r - 8, 2 * r - 8));
			// Skull: cranium, cheekbones, jaw.
			float s = r / 26f;
			AffineTransform keep = g.getTransform();
			g.translate(cx, cy + 1);
			g.scale(s, s);
			GeneralPath skull = new GeneralPath();
			skull.moveTo(-13, 2);
			skull.curveTo(-15, -14, -7, -19, 0, -19);
			skull.curveTo(7, -19, 15, -14, 13, 2);
			skull.curveTo(12, 6, 9, 7, 8, 9);
			skull.lineTo(8, 14);
			skull.lineTo(-8, 14);
			skull.lineTo(-8, 9);
			skull.curveTo(-9, 7, -12, 6, -13, 2);
			skull.closePath();
			g.setPaint(new GradientPaint(0, -19, new Color(0xf3e9d2), 0, 14, new Color(0xb9aa8c)));
			g.fill(skull);
			g.setColor(new Color(0x2a1d14));
			g.setStroke(new BasicStroke(1.4f));
			g.draw(skull);
			g.setColor(new Color(0x1b120c));
			g.fill(new Ellipse2D.Float(-10, -6, 8, 8));
			g.fill(new Ellipse2D.Float(2, -6, 8, 8));
			g.setColor(EMBER);
			g.fill(new Ellipse2D.Float(-7.5f, -3.5f, 3f, 3f));
			g.fill(new Ellipse2D.Float(4.5f, -3.5f, 3f, 3f));
			Path2D nose = new Path2D.Float();
			nose.moveTo(0, 2);
			nose.lineTo(-2.5f, 6.5f);
			nose.lineTo(2.5f, 6.5f);
			nose.closePath();
			g.setColor(new Color(0x1b120c));
			g.fill(nose);
			g.setStroke(new BasicStroke(1.2f));
			for (int i = -4; i <= 4; i += 4) g.drawLine(i, 9, i, 14);
			g.setTransform(keep);
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = accessible(AccessibleRole.HEADER,
				() -> kicker + ", " + title + ", " + state + (recording ? ", recording a fight" : ""));
			return accessibleContext;
		}
	}

	// ---------------------------------------------------------------- section

	/** An R02 card: smoked iron with a bronze head band and an optional right-hand tag. */
	static final class Section extends JPanel implements HeightForWidth {
		private static final long serialVersionUID = 1L;
		final StackPanel body = new StackPanel(5);
		private final UiContext ctx;
		private final Color accent;

		Section(UiContext ui, String name, String title, String tag, Color accent) {
			super(new StackLayout(0));
			this.ctx = ui;
			this.accent = accent;
			setName(name);
			setOpaque(false);
			setBorder(new EmptyBorder(2, 2, 2, 2));
			body.setOpaque(false);
			body.setBorder(new EmptyBorder(6, 7, 8, 7));
			add(new Head(title, tag));
			add(body);
		}

		Section with(JComponent... parts) { for (JComponent p : parts) body.add(p); return this; }

		@Override public int heightForWidth(int width) { return ((StackLayout) getLayout()).heightForWidth(this, width); }
		@Override public Dimension getPreferredSize() { int w = getWidth() > 0 ? getWidth() : 213; return new Dimension(w, heightForWidth(w)); }

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = prepare(g);
			var ws = com.feralenterprises.raccoon.ui.waystation.Waystation.of(ctx);
			if (ws != null) com.feralenterprises.raccoon.ui.shell.Lantern.panel(g2, ctx.look(), getWidth(), getHeight(), getComponent(0).getHeight() + 2);
			else iron(g2, 0, 0, getWidth(), getHeight(), 8);
			g2.dispose();
		}

		@Override protected void paintBorder(Graphics g) {
			Graphics2D g2 = prepare(g);
			if (com.feralenterprises.raccoon.ui.waystation.Waystation.of(ctx) == null)
				frame(g2, 0, 0, getWidth(), getHeight(), 8, mix(EDGE, accent, 0.25f));
			g2.dispose();
		}

		private final class Head extends JComponent implements HeightForWidth {
			private static final long serialVersionUID = 1L;
			private final String title, tag;

			Head(String title, String tag) { this.title = title; this.tag = tag; setName("pvp-section-head"); }

			private int tagWidth() { return tag == null ? 0 : getFontMetrics(Style.TINY.font(ctx)).stringWidth(tag.toUpperCase(Locale.ROOT)) + 14; }

			@Override public int heightForWidth(int width) {
				FontMetrics fm = getFontMetrics(Style.HEAD.font(ctx));
				return Math.max(26, 9 + TextWrap.wrap(title, fm, Math.max(1, width - 16 - tagWidth())).size() * fm.getHeight());
			}

			@Override public Dimension getPreferredSize() { int w = getWidth() > 0 ? getWidth() : 209; return new Dimension(w, heightForWidth(w)); }

			@Override protected void paintComponent(Graphics g) {
				Graphics2D g2 = prepare(g);
				int w = getWidth(), h = getHeight();
				g2.clip(new RoundRectangle2D.Float(0, 0, w, h + 8, 7, 7));
				if (com.feralenterprises.raccoon.ui.waystation.Waystation.of(ctx) == null) {
				g2.setPaint(new LinearGradientPaint(0, 0, w, 0, new float[] {0f, 0.6f, 1f},
					new Color[] {new Color(0x4a3524), new Color(0x35271b), new Color(0x221a13)}));
				g2.fillRect(0, 0, w, h);
				g2.setPaint(new GradientPaint(0, 0, new Color(255, 236, 200, 26), 0, h, new Color(0, 0, 0, 60)));
				g2.fillRect(0, 0, w, h);
				g2.setColor(alpha(METAL, 0.55f));
				g2.fillRect(0, 0, w, 1);
				g2.setPaint(new GradientPaint(0, 0, alpha(accent, 0.9f), w, 0, alpha(accent, 0f)));
				g2.fillRect(0, h - 1, w, 1);
				}
				g2.setColor(accent);
				g2.fillRect(6, (h - 10) / 2, 2, 10);
				int y = (h - lines(this, title, Style.HEAD.font(ctx), w - 16 - tagWidth()) * getFontMetrics(Style.HEAD.font(ctx)).getHeight()) / 2;
				text(g2, title, Style.HEAD.font(ctx), HEAD, 12, y, w - 16 - tagWidth(), true);
				if (tag != null) {
					String t = tag.toUpperCase(Locale.ROOT);
					g2.setFont(Style.TINY.font(ctx));
					FontMetrics fm = g2.getFontMetrics();
					int tw = fm.stringWidth(t) + 10, th = fm.getHeight() + 2, tx = w - tw - 6, ty = (h - th) / 2;
					g2.setColor(alpha(accent, 0.18f));
					g2.fill(new RoundRectangle2D.Float(tx, ty, tw, th, th, th));
					g2.setColor(alpha(accent, 0.7f));
					g2.draw(new RoundRectangle2D.Float(tx + 0.5f, ty + 0.5f, tw - 1, th - 1, th, th));
					g2.setColor(mix(accent, HEAD, 0.4f));
					g2.drawString(t, tx + 5, ty + 1 + fm.getAscent());
				}
				g2.dispose();
			}

			@Override public AccessibleContext getAccessibleContext() {
				if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {
					private static final long serialVersionUID = 1L;
					@Override public AccessibleRole getAccessibleRole() { return AccessibleRole.HEADER; }
					@Override public String getAccessibleName() { return title + (tag == null ? "" : ", " + tag); }
				};
				return accessibleContext;
			}
		}
	}

	// ---------------------------------------------------------------- text

	/** A wrapping line of text in one style and colour; its accessible name is its text. */
	static final class Line extends Part {
		private static final long serialVersionUID = 1L;
		final String text;
		private final Style style;
		private final Color color;
		private final int indent;

		Line(UiContext ui, String name, String text, Style style, Color color) { this(ui, name, text, style, color, 0); }

		Line(UiContext ui, String name, String text, Style style, Color color, int indent) {
			super(ui, name);
			this.text = text;
			this.style = style;
			this.color = color;
			this.indent = indent;
		}

		@Override public int heightForWidth(int width) {
			return lines(this, text, font(style), width - indent) * getFontMetrics(font(style)).getHeight();
		}

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = prepare(g);
			text(g2, text, font(style), color, indent, 0, getWidth() - indent, false);
			g2.dispose();
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = accessible(AccessibleRole.LABEL, () -> text);
			return accessibleContext;
		}
	}

	/** A hairline rule with a faded end. */
	static final class Rule extends Part {
		private static final long serialVersionUID = 1L;
		Rule(UiContext ui) { super(ui, "pvp-rule"); }
		@Override public int heightForWidth(int width) { return 5; }
		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = prepare(g);
			g2.setPaint(new GradientPaint(0, 0, alpha(EDGE, 0.9f), getWidth(), 0, alpha(EDGE, 0f)));
			g2.fillRect(0, 2, getWidth(), 1);
			g2.dispose();
		}
	}

	// ---------------------------------------------------------------- Risk Preview

	/**
	 * The four death scenarios as a 2x2 board: each tile names the skull / Protect Item state, the GE-estimated loss in
	 * large type and how many items it keeps. The character's current state wears the gold frame and a NOW tag.
	 */
	static final class ScenarioBoard extends Part {
		private static final long serialVersionUID = 1L;
		private final List<RiskPreview.Line> lines;

		ScenarioBoard(UiContext ui, List<RiskPreview.Line> lines) { super(ui, "pvp-scenarios"); this.lines = List.copyOf(lines); }

		/** Tile money: 950, 8.0k, 210k, 1.7M, 42M (the full figure is in the accessible name). */
		static String compact(long v) {
			if (v < 1_000) return String.valueOf(v);
			if (v < 10_000) return String.format(Locale.ROOT, "%.1fk", v / 1_000d);
			if (v < 1_000_000) return String.format(Locale.ROOT, "%.0fk", v / 1_000d);
			if (v < 10_000_000) return String.format(Locale.ROOT, "%.1fM", v / 1_000_000d);
			if (v < 1_000_000_000) return String.format(Locale.ROOT, "%.0fM", v / 1_000_000d);
			return String.format(Locale.ROOT, "%.1fB", v / 1_000_000_000d);
		}

		private int tileHeight(int tileWidth) {
			FontMetrics k = getFontMetrics(font(Style.TINY)), b = getFontMetrics(font(Style.BIG)), s = getFontMetrics(font(Style.TINY));
			int labels = 0;
			int pill = getFontMetrics(font(Style.TINY)).stringWidth("NOW") + 12;
			for (RiskPreview.Line l : lines) labels = Math.max(labels, labelLines(l, tileWidth - 12 - (l.current ? pill : 0)));
			return 7 + labels * k.getHeight() + 3 + b.getHeight() + 1 + s.getHeight() + 7;
		}

		private int labelLines(RiskPreview.Line l, int w) {
			return lines(this, top(l.scenario), font(Style.TINY), w) + lines(this, bottom(l.scenario), font(Style.TINY), w + (l.current ? getFontMetrics(font(Style.TINY)).stringWidth("NOW") + 12 : 0));
		}

		private static String top(RiskPreview.Scenario s) { return s == RiskPreview.Scenario.SKULLED || s == RiskPreview.Scenario.SKULLED_PROTECTED ? "SKULLED" : "NOT SKULLED"; }
		private static String bottom(RiskPreview.Scenario s) { return s == RiskPreview.Scenario.PROTECTED || s == RiskPreview.Scenario.SKULLED_PROTECTED ? "+ Protect Item" : "No prayer"; }

		@Override public int heightForWidth(int width) { int tw = (width - 6) / 2; return 2 * tileHeight(tw) + 6; }

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = prepare(g);
			int tw = (getWidth() - 6) / 2, th = tileHeight(tw);
			for (int i = 0; i < lines.size() && i < 4; i++) {
				int x = (i % 2) * (tw + 6), y = (i / 2) * (th + 6);
				tile(g2, lines.get(i), x, y, tw, th);
			}
			g2.dispose();
		}

		private void tile(Graphics2D g, RiskPreview.Line l, int x, int y, int w, int h) {
			boolean now = l.current;
			RoundRectangle2D r = new RoundRectangle2D.Float(x, y, w, h, 7, 7);
			g.setPaint(new GradientPaint(x, y, now ? new Color(0x3a2b1c) : new Color(0x221c17), x, y + h, now ? new Color(0x1e1610) : new Color(0x15110e)));
			g.fill(r);
			if (now) {
				g.setPaint(new RadialGradientPaint(new Point2D.Float(x + w / 2f, y + h), w, new float[] {0f, 1f},
					new Color[] {alpha(GOLD, 0.22f), alpha(GOLD, 0f)}));
				g.fill(r);
			}
			g.setStroke(new BasicStroke(now ? 1.6f : 1f));
			g.setColor(now ? GOLD : new Color(0x4a3a2a));
			g.draw(new RoundRectangle2D.Float(x + 0.5f, y + 0.5f, w - 1, h - 1, 7, 7));
			int cx = x + 6, cw = w - 12, cy = y + 7;
			int pill = now ? g.getFontMetrics(font(Style.TINY)).stringWidth("NOW") + 12 : 0;
			cy = text(g, top(l.scenario), font(Style.TINY), now ? GOLD : MUTED, cx, cy, cw - pill, false);
			cy = text(g, bottom(l.scenario), font(Style.TINY), now ? HEAD : FAINT, cx, cy, cw, false) + 3;
			String value = l.risk == null ? "?" : "~" + compact(l.risk);
			Color vc = l.risk == null ? MUTED : l.risk == 0 ? KEPT : now ? mix(EMBER, HEAD, 0.25f) : mix(EMBER, MUTED, 0.45f);
			g.setFont(font(Style.BIG));
			FontMetrics fm = g.getFontMetrics();
			g.setColor(new Color(0, 0, 0, 160));
			g.drawString(value, cx, cy + fm.getAscent() + 1);
			g.setColor(vc);
			g.drawString(value, cx, cy + fm.getAscent());
			cy += fm.getHeight() + 1;
			text(g, l.risk == null ? "risk unverified" : "at risk", font(Style.TINY), FAINT, cx, cy, cw, false);
			if (now) {
				g.setFont(font(Style.TINY));
				FontMetrics t = g.getFontMetrics();
				int pw = t.stringWidth("NOW") + 8, ph = t.getHeight();
				g.setColor(GOLD);
				g.fill(new RoundRectangle2D.Float(x + w - pw - 4, y + 4, pw, ph, ph, ph));
				g.setColor(new Color(0x24180c));
				g.drawString("NOW", x + w - pw, y + 4 + t.getAscent());
			}
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = accessible(AccessibleRole.LABEL, () -> {
				StringBuilder b = new StringBuilder();
				for (RiskPreview.Line l : lines) b.append(l.current ? "Now: " : "").append(l.scenario.label).append(": ").append(l.text).append(". ");
				return b.toString().trim();
			});
			return accessibleContext;
		}
	}

	/**
	 * Items as in-game icons in inventory-style slots (the game cache's own sprites). A slot whose sprite is not loaded
	 * yet shows the item's name instead; it repaints when the sprite arrives. Names are always in the accessible name.
	 */
	static final class ItemStrip extends Part {
		private static final long serialVersionUID = 1L;
		private static final int SLOT_W = 38, SLOT_H = 34, GAP = 4;
		private final String label;
		private final List<Integer> ids;
		private final List<String> names;
		private final List<Integer> counts;
		private final java.util.function.BiFunction<Integer, Runnable, java.awt.image.BufferedImage> icons;

		ItemStrip(UiContext ui, String name, String label, List<Integer> ids, List<String> names, List<Integer> counts,
				java.util.function.BiFunction<Integer, Runnable, java.awt.image.BufferedImage> icons) {
			super(ui, name);
			this.label = label;
			this.ids = List.copyOf(ids);
			this.names = List.copyOf(names);
			this.counts = List.copyOf(counts);
			this.icons = icons;
		}

		private String spoken() {
			List<String> out = new java.util.ArrayList<>();
			for (int i = 0; i < names.size(); i++) {
				int n = i < counts.size() ? counts.get(i) : 1;
				out.add(n > 1 ? names.get(i) + " ×" + n : names.get(i));
			}
			return String.join(", ", out);
		}

		private int perRow(int width) { return Math.max(1, (width + GAP) / (SLOT_W + GAP)); }

		@Override public int heightForWidth(int width) {
			int rows = ids.isEmpty() ? 0 : (ids.size() + perRow(width) - 1) / perRow(width);
			int head = getFontMetrics(font(Style.KICKER)).getHeight() + 3;
			return head + (ids.isEmpty() ? getFontMetrics(font(Style.SMALL)).getHeight() : rows * SLOT_H + (rows - 1) * GAP);
		}

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = prepare(g);
			g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
			int y = text(g2, label.toUpperCase(Locale.ROOT), font(Style.KICKER), KEPT, 0, 0, getWidth(), false) + 3;
			if (ids.isEmpty()) { text(g2, "Nothing", font(Style.SMALL), MUTED, 0, y, getWidth(), false); g2.dispose(); return; }
			int per = perRow(getWidth());
			for (int i = 0; i < ids.size(); i++) {
				int x = (i % per) * (SLOT_W + GAP), sy = y + (i / per) * (SLOT_H + GAP);
				RoundRectangle2D slot = new RoundRectangle2D.Float(x, sy, SLOT_W, SLOT_H, 5, 5);
				g2.setPaint(new GradientPaint(x, sy, new Color(0x3a3127), x, sy + SLOT_H, new Color(0x241e18)));
				g2.fill(slot);
				g2.setColor(new Color(0x0e0b08));
				g2.draw(new RoundRectangle2D.Float(x + 0.5f, sy + 0.5f, SLOT_W - 1, SLOT_H - 1, 5, 5));
				g2.setColor(alpha(KEPT, 0.45f));
				g2.draw(new RoundRectangle2D.Float(x + 1.5f, sy + 1.5f, SLOT_W - 3, SLOT_H - 3, 4, 4));
				java.awt.image.BufferedImage img = icons == null ? null : icons.apply(ids.get(i), this::repaint);
				if (img != null) {
					double s = Math.min(1, Math.min((SLOT_W - 4.0) / img.getWidth(), (SLOT_H - 2.0) / img.getHeight()));
					int iw = (int) Math.round(img.getWidth() * s), ih = (int) Math.round(img.getHeight() * s);
					g2.drawImage(img, x + (SLOT_W - iw) / 2, sy + (SLOT_H - ih) / 2, iw, ih, null);
				} else {
					// Sprite not loaded yet: the name's initials (the full name is in the accessible name), never a broken word.
					String n = i < names.size() ? names.get(i) : "item " + ids.get(i);
					StringBuilder ini = new StringBuilder();
					for (String w : n.split("[^A-Za-z0-9]+")) if (!w.isEmpty() && ini.length() < 3) ini.append(Character.toUpperCase(w.charAt(0)));
					g2.setFont(font(Style.ROW));
					FontMetrics fm = g2.getFontMetrics();
					g2.setColor(MUTED);
					g2.drawString(ini.toString(), x + (SLOT_W - fm.stringWidth(ini.toString())) / 2, sy + (SLOT_H + fm.getAscent()) / 2 - 2);
				}
				int n = i < counts.size() ? counts.get(i) : 1;
				if (n > 1) { // In-game stack number: yellow, top-left, black shadow.
					g2.setFont(font(Style.ROW).deriveFont(java.awt.Font.BOLD));
					FontMetrics cm = g2.getFontMetrics();
					String q = Integer.toString(n);
					g2.setColor(Color.BLACK);
					g2.drawString(q, x + 4, sy + 2 + cm.getAscent());
					g2.setColor(new Color(0xffff00));
					g2.drawString(q, x + 3, sy + 1 + cm.getAscent());
				}
			}
			g2.dispose();
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = accessible(AccessibleRole.LABEL,
				() -> label + ": " + (names.isEmpty() ? "nothing" : spoken()));
			return accessibleContext;
		}
	}

	// ---------------------------------------------------------------- Last Encounter

	/** The outcome as a coloured seal with its word, and the where / how long / when line beside it. */
	static final class OutcomeBadge extends Part {
		private static final long serialVersionUID = 1L;
		private final FightOutcome outcome;
		private final String verdict, meta;

		OutcomeBadge(UiContext ui, FightOutcome outcome, String verdict, String meta) {
			super(ui, "pvp-outcome");
			this.outcome = outcome;
			this.verdict = verdict;
			this.meta = meta;
		}

		@Override public int heightForWidth(int width) {
			int cw = width - 44;
			return Math.max(36, lines(this, verdict, font(Style.ROW), cw) * getFontMetrics(font(Style.ROW)).getHeight()
				+ lines(this, meta, font(Style.TINY), cw) * getFontMetrics(font(Style.TINY)).getHeight() + 6);
		}

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = prepare(g);
			Color c = outcomeColor(outcome);
			int h = getHeight(), d = 30, sy = (h - d) / 2;
			g2.setPaint(new RadialGradientPaint(new Point2D.Float(15, sy + 10), 22f, new float[] {0f, 1f},
				new Color[] {mix(c, Color.WHITE, 0.15f), mix(c, INK, 0.55f)}));
			g2.fill(new Ellipse2D.Float(0, sy, d, d));
			g2.setColor(alpha(Color.BLACK, 0.55f));
			g2.setStroke(new BasicStroke(1.2f));
			g2.draw(new Ellipse2D.Float(0.5f, sy + 0.5f, d - 1, d - 1));
			g2.setColor(alpha(Color.WHITE, 0.28f));
			g2.draw(new Ellipse2D.Float(2.5f, sy + 2.5f, d - 5, d - 5));
			glyph(g2, outcome, 15, sy + 15);
			int cw = getWidth() - 44;
			int block = lines(this, verdict, font(Style.ROW), cw) * getFontMetrics(font(Style.ROW)).getHeight()
				+ lines(this, meta, font(Style.TINY), cw) * getFontMetrics(font(Style.TINY)).getHeight();
			int y = (h - block) / 2;
			y = text(g2, verdict, font(Style.ROW), outcome == FightOutcome.UNTAGGED ? TEXT : mix(c, HEAD, 0.35f), 40, y, cw, false);
			text(g2, meta, font(Style.TINY), MUTED, 40, y, cw, false);
			g2.dispose();
		}

		private static void glyph(Graphics2D g, FightOutcome o, int cx, int cy) {
			g.setColor(new Color(0x1a110b));
			g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			switch (o) {
				case WIN: g.drawLine(cx - 6, cy, cx - 2, cy + 4); g.drawLine(cx - 2, cy + 4, cx + 6, cy - 5); break;
				case DEATH: g.drawLine(cx - 5, cy - 5, cx + 5, cy + 5); g.drawLine(cx + 5, cy - 5, cx - 5, cy + 5); break;
				case ESCAPE: g.drawLine(cx - 6, cy, cx + 5, cy); g.drawLine(cx + 1, cy - 4, cx + 5, cy); g.drawLine(cx + 1, cy + 4, cx + 5, cy); break;
				case DISENGAGE: g.drawLine(cx - 4, cy - 5, cx - 4, cy + 5); g.drawLine(cx + 4, cy - 5, cx + 4, cy + 5); break;
				default: g.drawLine(cx - 5, cy, cx - 4, cy); g.drawLine(cx, cy, cx + 1, cy); g.drawLine(cx + 5, cy, cx + 6, cy); break;
			}
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = accessible(AccessibleRole.LABEL, () -> verdict + ", " + meta);
			return accessibleContext;
		}
	}

	/** Dealt against taken as one split bar, numbers at each end. */
	static final class DuelBar extends Part {
		private static final long serialVersionUID = 1L;
		private final int dealt, taken;

		DuelBar(UiContext ui, int dealt, int taken) { super(ui, "pvp-duel"); this.dealt = dealt; this.taken = taken; }

		@Override public int heightForWidth(int width) { return getFontMetrics(font(Style.TINY)).getHeight() + 2 + 10 + getFontMetrics(font(Style.BIG)).getHeight(); }

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = prepare(g);
			int w = getWidth();
			FontMetrics k = g2.getFontMetrics(font(Style.TINY)), b = g2.getFontMetrics(font(Style.BIG));
			g2.setFont(font(Style.TINY));
			g2.setColor(MUTED);
			g2.drawString("DEALT", 0, k.getAscent());
			g2.drawString("TAKEN", w - k.stringWidth("TAKEN"), k.getAscent());
			int y = k.getHeight() + 2;
			g2.setFont(font(Style.BIG));
			String l = String.valueOf(dealt), r = String.valueOf(taken);
			g2.setColor(DEALT);
			g2.drawString(l, 0, y + b.getAscent());
			g2.setColor(mix(EMBER, HEAD, 0.2f));
			g2.drawString(r, w - b.stringWidth(r), y + b.getAscent());
			int by = y + b.getHeight() + 2, bh = 7;
			int total = Math.max(1, dealt + taken), split = dealt + taken == 0 ? w / 2 : Math.round(w * (dealt / (float) total));
			RoundRectangle2D trough = new RoundRectangle2D.Float(0, by, w, bh, bh, bh);
			g2.setColor(new Color(0x0d0a08));
			g2.fill(trough);
			g2.clip(trough);
			g2.setPaint(new GradientPaint(0, by, mix(DEALT, Color.WHITE, 0.2f), 0, by + bh, mix(DEALT, INK, 0.35f)));
			g2.fillRect(0, by, split, bh);
			g2.setPaint(new GradientPaint(0, by, mix(EMBER, Color.WHITE, 0.1f), 0, by + bh, BLOOD));
			g2.fillRect(split, by, w - split, bh);
			g2.setClip(null);
			g2.setColor(INK);
			g2.fillRect(Math.max(1, Math.min(w - 2, split)) - 1, by - 1, 2, bh + 2);
			g2.setColor(alpha(Color.BLACK, 0.6f));
			g2.draw(new RoundRectangle2D.Float(0.5f, by + 0.5f, w - 1, bh - 1, bh, bh));
			g2.dispose();
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = accessible(AccessibleRole.LABEL, () -> "Dealt " + dealt + ", taken " + taken);
			return accessibleContext;
		}
	}

	/** Facts in two columns: value over label, small print under. */
	static final class Facts extends Part {
		private static final long serialVersionUID = 1L;
		static final class Fact {
			final String value, label, note;
			final Color color;
			Fact(String value, String label, String note, Color color) { this.value = value; this.label = label; this.note = note; this.color = color; }
		}
		private final List<Fact> facts;

		Facts(UiContext ui, List<Fact> facts) { super(ui, "pvp-facts"); this.facts = List.copyOf(facts); }

		private int cell(Fact f, int w) {
			return getFontMetrics(font(Style.BIG)).getHeight() + lines(this, f.label, font(Style.TINY), w) * getFontMetrics(font(Style.TINY)).getHeight()
				+ (f.note == null ? 0 : lines(this, f.note, font(Style.TINY), w) * getFontMetrics(font(Style.TINY)).getHeight());
		}

		@Override public int heightForWidth(int width) {
			int cw = (width - 8) / 2, h = 0;
			for (int i = 0; i < facts.size(); i += 2)
				h += Math.max(cell(facts.get(i), cw), i + 1 < facts.size() ? cell(facts.get(i + 1), cw) : 0) + (i + 2 < facts.size() ? 8 : 0);
			return h;
		}

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = prepare(g);
			int cw = (getWidth() - 8) / 2, y = 0;
			for (int i = 0; i < facts.size(); i += 2) {
				int a = paint(g2, facts.get(i), 0, y, cw);
				int b = i + 1 < facts.size() ? paint(g2, facts.get(i + 1), cw + 8, y, cw) : y;
				int rowBottom = Math.max(a, b);
				if (i + 1 < facts.size()) {
					g2.setColor(alpha(EDGE, 0.5f));
					g2.fillRect(cw + 3, y + 2, 1, rowBottom - y - 4);
				}
				y = rowBottom + 8;
			}
			g2.dispose();
		}

		private int paint(Graphics2D g, Fact f, int x, int y, int w) {
			g.setFont(font(Style.BIG));
			FontMetrics fm = g.getFontMetrics();
			g.setColor(f.color);
			g.drawString(f.value, x, y + fm.getAscent());
			y += fm.getHeight();
			y = text(g, f.label.toUpperCase(Locale.ROOT), font(Style.TINY), MUTED, x, y, w, false);
			if (f.note != null) y = text(g, f.note, font(Style.TINY), FAINT, x, y, w, false);
			return y;
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = accessible(AccessibleRole.LABEL, () -> {
				StringBuilder b = new StringBuilder();
				for (Fact f : facts) b.append(f.label).append(": ").append(f.value).append(f.note == null ? "" : " (" + f.note + ")").append(". ");
				return b.toString().trim();
			});
			return accessibleContext;
		}
	}

	/** A pill button: outlined at rest, filled in its colour when chosen; keyboard and screen-reader operable. */
	static final class Pill extends JButton implements HeightForWidth {
		private static final long serialVersionUID = 1L;
		private final UiContext ui;
		private final Color color;
		private final boolean chosen;

		Pill(UiContext ui, String name, String label, Color color, boolean chosen, Runnable action) {
			super(label);
			this.ui = ui;
			this.color = color;
			this.chosen = chosen;
			setName(name);
			setContentAreaFilled(false);
			setBorderPainted(false);
			setFocusPainted(false);
			setOpaque(false);
			setRolloverEnabled(true);
			setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
			addActionListener(e -> action.run());
		}

		@Override public int heightForWidth(int width) {
			FontMetrics fm = getFontMetrics(Style.ROW.font(ui));
			return Math.max(24, 8 + TextWrap.wrap(getText(), fm, Math.max(1, width - 12)).size() * fm.getHeight());
		}

		@Override public Dimension getPreferredSize() { int w = getWidth() > 0 ? getWidth() : 100; return new Dimension(w, heightForWidth(w)); }

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = prepare(g);
			int w = getWidth(), h = getHeight();
			boolean over = getModel().isRollover(), down = getModel().isPressed();
			RoundRectangle2D r = new RoundRectangle2D.Float(0.5f, 0.5f, w - 1, h - 1, h, h);
			if (chosen) {
				g2.setPaint(new GradientPaint(0, 0, mix(color, Color.WHITE, 0.12f), 0, h, mix(color, INK, 0.45f)));
				g2.fill(r);
			} else {
				g2.setColor(down ? alpha(color, 0.3f) : over ? alpha(color, 0.16f) : new Color(0x18130f));
				g2.fill(r);
			}
			g2.setStroke(new BasicStroke(1f));
			g2.setColor(chosen ? alpha(Color.BLACK, 0.55f) : alpha(color, over ? 0.95f : 0.6f));
			g2.draw(r);
			g2.setFont(Style.ROW.font(ui));
			FontMetrics fm = g2.getFontMetrics();
			List<String> ls = TextWrap.wrap(getText(), fm, Math.max(1, w - 12));
			int y = (h - ls.size() * fm.getHeight()) / 2 + fm.getAscent();
			for (String l : ls) {
				g2.setColor(chosen ? new Color(0x1a1009) : mix(color, HEAD, 0.4f));
				g2.drawString(l, (w - fm.stringWidth(l)) / 2, y);
				y += fm.getHeight();
			}
			focusRing(g2, this, h);
			g2.dispose();
		}
	}

	/** Two-column grid of equal cells (tag pills). */
	static final class Grid2 extends JPanel implements HeightForWidth {
		private static final long serialVersionUID = 1L;
		private final int gap;

		Grid2(String name, int gap) { super(null); this.gap = gap; setName(name); setOpaque(false); }

		private int col(int width) { return Math.max(1, (width - gap) / 2); }

		@Override public int heightForWidth(int width) {
			int h = 0, cw = col(width);
			for (int i = 0; i < getComponentCount(); i += 2) {
				int a = StackLayout.heightFor(getComponent(i), cw), b = i + 1 < getComponentCount() ? StackLayout.heightFor(getComponent(i + 1), cw) : 0;
				h += Math.max(a, b) + (i + 2 < getComponentCount() ? gap : 0);
			}
			return h;
		}

		@Override public Dimension getPreferredSize() { int w = getWidth() > 0 ? getWidth() : 199; return new Dimension(w, heightForWidth(w)); }

		@Override public void doLayout() {
			int cw = col(getWidth()), y = 0;
			for (int i = 0; i < getComponentCount(); i += 2) {
				Component a = getComponent(i), b = i + 1 < getComponentCount() ? getComponent(i + 1) : null;
				int h = Math.max(StackLayout.heightFor(a, cw), b == null ? 0 : StackLayout.heightFor(b, cw));
				a.setBounds(0, y, cw, h);
				if (b != null) b.setBounds(cw + gap, y, cw, h);
				y += h + gap;
			}
		}
	}

	// ---------------------------------------------------------------- Death Recap

	/**
	 * The last six seconds as a chart: the Hitpoints line over time (stepped, as the game reports it), hits taken as
	 * ember drops with their damage, eating and drinking as verdigris beads, prayer changes as violet ticks, freezes
	 * as ice ticks, and the death at zero. Facts only; nothing is judged.
	 */
	static final class HpChart extends Part {
		private static final long serialVersionUID = 1L;
		private final List<int[]> trace;
		private final List<FightRecord.TimelineEntry> moments;
		private final int window;

		HpChart(UiContext ui, List<int[]> trace, List<FightRecord.TimelineEntry> moments, int window) {
			super(ui, "pvp-hp-chart");
			this.trace = new ArrayList<>(trace);
			this.moments = List.copyOf(moments);
			this.window = Math.max(1, window);
		}

		@Override public int heightForWidth(int width) { return 86 + getFontMetrics(font(Style.TINY)).getHeight(); }

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = prepare(g);
			FontMetrics k = g2.getFontMetrics(font(Style.TINY));
			int w = getWidth(), left = 20, right = w - 6, top = 12, bottom = 78;
			int max = 1;
			for (int[] p : trace) max = Math.max(max, p[1]);
			max = (int) Math.ceil(max / 10.0) * 10;
			// plate
			g2.setPaint(new GradientPaint(0, top, new Color(0x1a1411), 0, bottom, new Color(0x0e0b09)));
			g2.fill(new RoundRectangle2D.Float(left - 2, top - 4, right - left + 4, bottom - top + 8, 6, 6));
			g2.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 1f, new float[] {2f, 3f}, 0f));
			g2.setColor(alpha(EDGE, 0.45f));
			for (int i = 0; i <= 2; i++) { int y = top + (bottom - top) * i / 2; g2.drawLine(left, y, right, y); }
			g2.setStroke(new BasicStroke(1f));
			g2.setFont(font(Style.TINY));
			g2.setColor(FAINT);
			g2.drawString(String.valueOf(max), 0, top + k.getAscent() / 2);
			g2.drawString("0", 0, bottom + k.getAscent() / 2);
			// time axis
			int ay = bottom + 6 + k.getAscent();
			for (int s = 0; s <= 6; s += 2) {
				long ticks = Math.round(s / 0.6);
				if (ticks > window) continue;
				int x = xFor(ticks, left, right);
				String l = s == 0 ? "death" : "-" + s + "s";
				g2.setColor(FAINT);
				g2.drawString(l, Math.max(left - 4, Math.min(right - k.stringWidth(l), x - k.stringWidth(l) / 2)), ay);
			}
			if (!trace.isEmpty()) {
				Path2D line = new Path2D.Float(), area = new Path2D.Float();
				int[] first = trace.get(0);
				float px = xFor(first[0], left, right), py = yFor(first[1], max, top, bottom);
				line.moveTo(px, py);
				area.moveTo(px, bottom);
				area.lineTo(px, py);
				for (int i = 1; i < trace.size(); i++) {
					int[] p = trace.get(i);
					float x = xFor(p[0], left, right), y = yFor(p[1], max, top, bottom);
					line.lineTo(x, py);
					line.lineTo(x, y);
					area.lineTo(x, py);
					area.lineTo(x, y);
					px = x;
					py = y;
				}
				float dx = xFor(0, left, right);
				line.lineTo(dx, py);
				line.lineTo(dx, bottom);
				area.lineTo(dx, py);
				area.lineTo(dx, bottom);
				area.closePath();
				g2.setPaint(new GradientPaint(0, top, alpha(EMBER, 0.38f), 0, bottom, alpha(BLOOD, 0.05f)));
				g2.fill(area);
				g2.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
				g2.setColor(new Color(0xf4dcb0));
				g2.draw(line);
			}
			// markers; a damage number is drawn only where it does not run into the previous one
			int labelEnd = Integer.MIN_VALUE;
			for (FightRecord.TimelineEntry m : moments) {
				int x = xFor(m.tick, left, right);
				Color c = kindColor(m.kind);
				switch (m.kind) {
					case HIT_TAKEN: {
						g2.setColor(EMBER);
						g2.fill(drop(x, top - 2));
						String n = m.text.replaceAll("[^0-9]", "");
						int lx = Math.min(right - k.stringWidth(n), x + 4);
						if (!n.isEmpty() && lx > labelEnd + 2) {
							g2.setFont(font(Style.TINY));
							g2.setColor(new Color(0xffd9c6));
							g2.drawString(n, lx, top + k.getAscent() - 2);
							labelEnd = lx + k.stringWidth(n);
						}
						break;
					}
					case ATE: case DRANK:
						g2.setColor(c);
						g2.fill(new Ellipse2D.Float(x - 3, bottom - 7, 6, 6));
						break;
					case PRAYER: case FROZEN: case TELEBLOCKED:
						g2.setColor(c);
						g2.fillRect(x - 1, bottom - 12, 2, 12);
						break;
					default: break;
				}
			}
			int dx = xFor(0, left, right);
			g2.setColor(EMBER);
			g2.setStroke(new BasicStroke(1.4f));
			g2.drawLine(dx - 3, bottom - 3, dx + 3, bottom + 3);
			g2.drawLine(dx + 3, bottom - 3, dx - 3, bottom + 3);
			g2.dispose();
		}

		private static Path2D drop(int x, int y) {
			Path2D p = new Path2D.Float();
			p.moveTo(x, y + 7);
			p.lineTo(x - 3, y);
			p.lineTo(x + 3, y);
			p.closePath();
			return p;
		}

		private int xFor(long ticksBefore, int left, int right) {
			return Math.round(right - (right - left) * Math.min(window, Math.max(0, ticksBefore)) / (float) window);
		}

		private static float yFor(int hp, int max, int top, int bottom) { return bottom - (bottom - top) * Math.max(0, Math.min(max, hp)) / (float) max; }

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = accessible(AccessibleRole.LABEL, () -> {
				StringBuilder b = new StringBuilder("Hitpoints over the last seconds: ");
				for (int[] p : trace) b.append(String.format(Locale.ROOT, "%.1fs before, %d; ", p[0] * 0.6, p[1]));
				return b.append("died.").toString();
			});
			return accessibleContext;
		}
	}

	/** One moment: a coloured bead, the time, the fact. */
	static final class Moment extends Part {
		private static final long serialVersionUID = 1L;
		private final String time, text;
		private final Color color;

		Moment(UiContext ui, String time, String text, Color color) { super(ui, "pvp-moment"); this.time = time; this.text = text; this.color = color; }

		private int timeWidth() { return getFontMetrics(font(Style.TINY)).stringWidth("At death") + 6; }

		@Override public int heightForWidth(int width) {
			return Math.max(getFontMetrics(font(Style.SMALL)).getHeight(), lines(this, text, font(Style.SMALL), width - 12 - timeWidth()) * getFontMetrics(font(Style.SMALL)).getHeight()) + 2;
		}

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = prepare(g);
			FontMetrics s = g2.getFontMetrics(font(Style.SMALL)), k = g2.getFontMetrics(font(Style.TINY));
			int cy = s.getHeight() / 2;
			g2.setColor(alpha(color, 0.3f));
			g2.fill(new Ellipse2D.Float(0, cy - 5, 10, 10));
			g2.setColor(color);
			g2.fill(new Ellipse2D.Float(2.5f, cy - 2.5f, 5, 5));
			g2.setFont(font(Style.TINY));
			g2.setColor(FAINT);
			g2.drawString(time, 13, cy + k.getAscent() / 2 - 1);
			text(g2, text, font(Style.SMALL), TEXT, 13 + timeWidth(), 0, getWidth() - 13 - timeWidth(), false);
			g2.dispose();
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = accessible(AccessibleRole.LABEL, () -> time + ", " + text);
			return accessibleContext;
		}
	}

	// ---------------------------------------------------------------- recent fights

	/** One saved fight: outcome bead, mode and outcome, when; the one shown wears a gold bar. Operable by keyboard. */
	static final class FightRow extends Part {
		private static final long serialVersionUID = 1L;
		private final String title, when;
		private final Color color;
		private final boolean showing, practice;

		FightRow(UiContext ui, String name, String title, String when, Color color, boolean showing, boolean practice, Runnable open) {
			super(ui, name);
			this.title = title;
			this.when = when;
			this.color = color;
			this.showing = showing;
			this.practice = practice;
			activator(this, open);
		}

		private int whenWidth() { return getFontMetrics(font(Style.TINY)).stringWidth(when) + 8; }

		@Override public int heightForWidth(int width) {
			return Math.max(24, 8 + lines(this, title, font(Style.ROW), width - 26 - whenWidth()) * getFontMetrics(font(Style.ROW)).getHeight());
		}

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = prepare(g);
			int w = getWidth(), h = getHeight();
			RoundRectangle2D r = new RoundRectangle2D.Float(0, 0, w, h, 6, 6);
			g2.setColor(showing ? new Color(0x2e2419) : hover(this) ? new Color(0x241d16) : new Color(0x18130f));
			g2.fill(r);
			if (showing) { g2.setColor(GOLD); g2.fillRect(0, 3, 2, h - 6); }
			g2.setColor(alpha(EDGE, showing ? 0.9f : 0.45f));
			g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f, w - 1, h - 1, 6, 6));
			g2.setColor(color);
			if (practice) { g2.setStroke(new BasicStroke(1.6f)); g2.draw(new Ellipse2D.Float(8, h / 2f - 4, 8, 8)); }
			else g2.fill(new Ellipse2D.Float(8, h / 2f - 4, 8, 8));
			int block = lines(this, title, font(Style.ROW), w - 26 - whenWidth()) * getFontMetrics(font(Style.ROW)).getHeight();
			text(g2, title, font(Style.ROW), showing ? HEAD : TEXT, 22, (h - block) / 2, w - 26 - whenWidth(), false);
			g2.setFont(font(Style.TINY));
			FontMetrics k = g2.getFontMetrics();
			g2.setColor(FAINT);
			g2.drawString(when, w - k.stringWidth(when) - 6, (h + k.getAscent()) / 2 - 1);
			focusRing(g2, this, 6);
			g2.dispose();
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = accessible(AccessibleRole.PUSH_BUTTON,
				() -> title + ", " + when + (practice ? ", practice" : "") + (showing ? ", showing" : ""));
			return accessibleContext;
		}
	}

	/** A quiet full-width toggle row with a chevron (the fight timeline). */
	static final class Toggle extends Part {
		private static final long serialVersionUID = 1L;
		private final String label;
		private final boolean open;

		Toggle(UiContext ui, String name, String label, boolean open, Runnable action) {
			super(ui, name);
			this.label = label;
			this.open = open;
			activator(this, action);
		}

		@Override public int heightForWidth(int width) { return Math.max(22, 6 + lines(this, label, font(Style.ROW), width - 24) * getFontMetrics(font(Style.ROW)).getHeight()); }

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = prepare(g);
			int w = getWidth(), h = getHeight();
			if (hover(this)) { g2.setColor(new Color(0x241d16)); g2.fill(new RoundRectangle2D.Float(0, 0, w, h, 6, 6)); }
			g2.setColor(METAL);
			g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			int cx = 8, cy = h / 2;
			if (open) { g2.drawLine(cx - 4, cy - 2, cx, cy + 2); g2.drawLine(cx, cy + 2, cx + 4, cy - 2); }
			else { g2.drawLine(cx - 2, cy - 4, cx + 2, cy); g2.drawLine(cx + 2, cy, cx - 2, cy + 4); }
			int block = lines(this, label, font(Style.ROW), w - 24) * getFontMetrics(font(Style.ROW)).getHeight();
			text(g2, label, font(Style.ROW), HEAD, 18, (h - block) / 2, w - 24, false);
			focusRing(g2, this, 6);
			g2.dispose();
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = accessible(AccessibleRole.PUSH_BUTTON, () -> label + (open ? ", expanded" : ", collapsed"));
			return accessibleContext;
		}
	}
}
