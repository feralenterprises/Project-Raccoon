package com.feralenterprises.raccoon.ui.r02.living;

import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.layout.TextWrap;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.IntFunction;
import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleRole;
import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.KeyStroke;

/**
 * The shared Living Gielinor ledger vocabulary: engraved section heads, a stat trio, ledger rows, item token strips,
 * progress blocks, prose and links. Each part is a lightweight Swing component with height-for-width layout and an
 * accessible name, updates its values in place ({@code set...}) so a data refresh never rebuilds the tree, and reads
 * its fonts from the shell so text size and weight settings apply. Parts paint on the slate tablet; none is opaque.
 */
public final class LivingParts {
	private LivingParts() { }

	static Graphics2D prepare(Graphics g) { return Materials.smooth((Graphics2D) g.create()); }

	static List<String> wrap(String s, FontMetrics fm, int w) { return TextWrap.wrap(s == null ? "" : s, fm, Math.max(1, w)); }

	/** Base for parts: no opacity, a name, an accessible role and a text the parts keep current. */
	abstract static class Part extends JComponent implements HeightForWidth {
		final UiContext ui;
		private final AccessibleRole role;

		Part(UiContext ui, String name, AccessibleRole role) {
			this.ui = Objects.requireNonNull(ui);
			this.role = role;
			setName(name);
			setOpaque(false);
		}

		abstract String spoken();

		Font font(LivingType t) { return t.font(ui); }
		FontMetrics fm(LivingType t) { return getFontMetrics(font(t)); }

		@Override public Dimension getPreferredSize() {
			int w = getWidth() > 0 ? getWidth() : 200;
			return new Dimension(w, heightForWidth(w));
		}

		/** Re-measures after a value change: height may change with wrapping. */
		void changed() {
			getAccessibleContext().setAccessibleName(spoken());
			revalidate();
			repaint();
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {
				@Override public AccessibleRole getAccessibleRole() { return role; }
				@Override public String getAccessibleName() { return spoken(); }
			};
			return accessibleContext;
		}
	}

	// ------------------------------------------------------------------ section head

	/**
	 * A section heading. With the game's stone label tab available it is drawn as that tab with a native icon and the
	 * title in interface orange; otherwise as engraved small caps with an incised rule. An optional right tag ("LIVE").
	 */
	public static final class SectionHead extends Part {
		private String text, tag;
		private Color tagDot;
		private final boolean rule;
		private final IntFunction<BufferedImage> sprites;
		private final int icon;

		public SectionHead(UiContext ui, String name, String text, boolean rule) { this(ui, name, text, rule, null, 0); }

		public SectionHead(UiContext ui, String name, String text, boolean rule, IntFunction<BufferedImage> sprites, int icon) {
			super(ui, name, AccessibleRole.HEADER);
			this.text = text;
			this.rule = rule;
			this.sprites = sprites;
			this.icon = icon;
		}

		public void setText(String t) { if (!Objects.equals(t, text)) { text = t; changed(); } }

		/** A right-aligned provenance tag ("LIVE") with a coloured dot; null hides it. */
		public void setTag(String t, Color dot) {
			if (Objects.equals(t, tag) && Objects.equals(dot, tagDot)) return;
			tag = t; tagDot = dot; changed();
		}

		@Override String spoken() { return text + (tag == null ? "" : ", " + tag); }

		private BufferedImage tabSprite() { return sprites == null ? null : sprites.apply(Materials.TAB); }

		private int top() { return tabSprite() != null ? 0 : rule ? 9 : 4; }

		@Override public int heightForWidth(int width) {
			if (tabSprite() != null) return Math.max(21, fm(LivingType.HEAD).getHeight() + 6) + 4;
			return top() + fm(LivingType.KICKER).getHeight() + 4;
		}

		@Override protected void paintComponent(Graphics g0) {
			Graphics2D g = prepare(g0);
			int w = getWidth();
			BufferedImage tab = tabSprite();
			float cy;
			if (tab != null) {
				java.awt.Font f = font(LivingType.HEAD);
				BufferedImage ic = icon > 0 ? sprites.apply(icon) : null;
				int th = Math.max(21, getFontMetrics(f).getHeight() + 6);
				int tw = Math.min(w - (tag == null ? 0 : 54), getFontMetrics(f).stringWidth(text) + 18 + (ic == null ? 0 : 20));
				Materials.tab(g, 0, 0, tw, th, tab, ic, text, f);
				cy = th / 2f;
			} else {
				if (rule) Materials.incisedRule(g, 0, 3, w, false);
				g.setFont(font(LivingType.KICKER));
				FontMetrics fm = g.getFontMetrics();
				float base = top() + fm.getAscent();
				java.awt.geom.Path2D d = new java.awt.geom.Path2D.Float();
				cy = base - fm.getAscent() / 2f + 1;
				d.moveTo(1, cy); d.lineTo(4, cy - 3); d.lineTo(7, cy); d.lineTo(4, cy + 3); d.closePath();
				g.setColor(Materials.BRASS);
				g.fill(d);
				g.setColor(new Color(0, 0, 0, 200));
				Materials.tracked(g, text.toUpperCase(Locale.ROOT), 12, base + 1, 1.2f);
				g.setColor(Materials.BRASS_LIT);
				Materials.tracked(g, text.toUpperCase(Locale.ROOT), 12, base, 1.2f);
			}
			if (tag != null) {
				g.setFont(font(LivingType.FINE));
				FontMetrics f2 = g.getFontMetrics();
				String t = tag.toUpperCase(Locale.ROOT);
				int tw = Materials.trackedWidth(f2, t, 0.8f);
				g.setColor(Materials.LABEL);
				Materials.tracked(g, t, w - tw - 2, cy + (f2.getAscent() - f2.getDescent()) / 2f, 0.8f);
				if (tagDot != null) Materials.dot(g, w - tw - 10, cy, tagDot, 0.6f);
			}
			g.dispose();
		}
	}

	// ------------------------------------------------------------------ stat trio

	/** Up to three big numbers set into the stone with captions; null values read as unavailable, never zero. */
	public static final class StatTrio extends Part {
		public static final class Stat {
			final String value, label, quality;
			public Stat(String value, String label, String quality) { this.value = value; this.label = label; this.quality = quality; }
			@Override public boolean equals(Object o) {
				return o instanceof Stat && Objects.equals(value, ((Stat) o).value) && Objects.equals(label, ((Stat) o).label)
					&& Objects.equals(quality, ((Stat) o).quality);
			}
			@Override public int hashCode() { return Objects.hash(value, label, quality); }
		}

		private List<Stat> stats = List.of();

		public StatTrio(UiContext ui, String name) { super(ui, name, AccessibleRole.LABEL); }

		public void setStats(List<Stat> s) { if (!s.equals(stats)) { stats = List.copyOf(s); changed(); } }

		@Override String spoken() {
			StringBuilder b = new StringBuilder();
			for (Stat s : stats) b.append(s.label).append(": ").append(s.value == null ? "unavailable" : s.value)
				.append(s.quality == null ? "" : " (" + s.quality + ")").append(". ");
			return b.toString().trim();
		}

		private int cols() { return Math.max(1, Math.min(3, stats.size())); }

		@Override public int heightForWidth(int width) {
			int cw = Math.max(1, (width - (cols() - 1) * 6) / cols()), h = 0;
			for (Stat s : stats) {
				int lines = wrap(s.label, fm(LivingType.LABEL), cw).size();
				int q = s.quality == null ? 0 : wrap(s.quality, fm(LivingType.FINE), cw).size() * fm(LivingType.FINE).getHeight();
				h = Math.max(h, fm(LivingType.STAT).getHeight() + lines * fm(LivingType.LABEL).getHeight() + q);
			}
			return 4 + h + 6;
		}

		@Override protected void paintComponent(Graphics g0) {
			Graphics2D g = prepare(g0);
			int n = cols(), cw = Math.max(1, (getWidth() - (n - 1) * 6) / n);
			for (int i = 0; i < stats.size() && i < 3; i++) {
				Stat s = stats.get(i);
				int x = i * (cw + 6), y = 4;
				if (i > 0) { // a hairline cut between columns
					g.setColor(new Color(0, 0, 0, 120));
					g.fillRect(x - 4, y + 3, 1, getHeight() - 14);
					g.setColor(new Color(255, 240, 200, 18));
					g.fillRect(x - 3, y + 3, 1, getHeight() - 14);
				}
				Font vf = font(s.value == null ? LivingType.STAT_MUTED : LivingType.STAT);
				String raw = s.value == null ? "Unavailable" : s.value;
				// a long value steps down in size (never below 70%) before it would ever be cut
				for (int step = 0; step < 6 && getFontMetrics(vf).stringWidth(raw) > cw; step++) vf = vf.deriveFont(vf.getSize2D() * 0.93f);
				g.setFont(vf);
				FontMetrics fm = g.getFontMetrics();
				String v = Materials.fit(fm, raw, cw);
				int sh = fm(LivingType.STAT).getHeight();
				Materials.engrave(g, v, x, y + sh - fm(LivingType.STAT).getDescent() - (s.value == null ? 2 : 0), s.value == null ? Materials.DIM : Materials.CREAM);
				y += sh;
				g.setFont(font(LivingType.LABEL));
				FontMetrics lm = g.getFontMetrics();
				for (String l : wrap(s.label, lm, cw)) { g.setColor(Materials.LABEL); g.drawString(l, x, y + lm.getAscent()); y += lm.getHeight(); }
				if (s.quality != null) {
					g.setFont(font(LivingType.FINE));
					FontMetrics qm = g.getFontMetrics();
					for (String l : wrap(s.quality, qm, cw)) { g.setColor(Materials.DIM); g.drawString(l, x, y + qm.getAscent()); y += qm.getHeight(); }
				}
			}
			g.dispose();
		}
	}

	// ------------------------------------------------------------------ ledger row

	/** Label left, value right (wrapping under the label when narrow); optional native item sprite at the left. */
	public static final class LedgerRow extends Part {
		private String label, value;
		private int itemId;
		private boolean indent;
		private final IntFunction<BufferedImage> sprites;

		public LedgerRow(UiContext ui, String name, IntFunction<BufferedImage> sprites) {
			super(ui, name, AccessibleRole.LABEL);
			this.sprites = sprites;
		}

		public void set(String l, String v, int item, boolean in) {
			if (Objects.equals(l, label) && Objects.equals(v, value) && item == itemId && in == indent) return;
			label = l; value = v; itemId = item; indent = in;
			changed();
		}

		private String shown() { return value == null ? "Unavailable" : value; }
		private int iconW() { return itemId > 0 && sprite() != null ? 22 : 0; }
		private BufferedImage sprite() { return itemId > 0 && sprites != null ? sprites.apply(itemId) : null; }
		private int inset() { return indent ? 10 : 0; }
		private boolean stacked(int w) { return w - inset() - iconW() - fm(LivingType.VALUE).stringWidth(shown()) - 8 < Math.min(70, w / 2); }

		@Override String spoken() { return label + ": " + shown(); }

		@Override public int heightForWidth(int width) {
			FontMetrics l = fm(LivingType.LABEL), v = fm(LivingType.VALUE);
			int lw = width - inset() - iconW();
			if (stacked(width)) return 3 + wrap(label, l, lw).size() * l.getHeight() + wrap(shown(), v, lw).size() * v.getHeight() + 3;
			int lines = wrap(label, l, lw - v.stringWidth(shown()) - 8).size();
			return 3 + Math.max(iconW() > 0 ? 20 : 0, Math.max(lines * l.getHeight(), v.getHeight())) + 3;
		}

		@Override protected void paintComponent(Graphics g0) {
			Graphics2D g = prepare(g0);
			int w = getWidth(), x = inset();
			BufferedImage sp = sprite();
			if (sp != null) {
				int sh = Math.min(20, sp.getHeight()), sw = Math.round(sp.getWidth() * sh / (float) sp.getHeight());
				g.drawImage(sp, x + (20 - sw) / 2, 3 + (20 - sh) / 2, sw, sh, null);
				x += 22;
			}
			FontMetrics l = fm(LivingType.LABEL), v = fm(LivingType.VALUE);
			boolean st = stacked(w);
			int y = 3, lw = w - x - (st ? 0 : v.stringWidth(shown()) + 8);
			g.setFont(font(LivingType.LABEL));
			for (String line : wrap(label, l, lw)) {
				g.setColor(Materials.LABEL);
				g.drawString(line, x, y + l.getAscent());
				y += l.getHeight();
			}
			g.setFont(font(LivingType.VALUE));
			Color vc = value == null ? Materials.DIM : Materials.CREAM;
			if (st) {
				for (String line : wrap(shown(), v, w - x)) { Materials.engrave(g, line, x, y + v.getAscent(), vc); y += v.getHeight(); }
			} else {
				Materials.engrave(g, shown(), w - v.stringWidth(shown()), 3 + v.getAscent() + Math.max(0, (l.getHeight() - v.getHeight()) / 2), vc);
			}
			g.dispose();
		}
	}

	// ------------------------------------------------------------------ token strip

	/**
	 * Items as the game draws them: sprite in a carved socket with the stack number in the game's yellow. When any
	 * sprite is not available (no client, or still loading) the strip reads as a compact text list instead, so nothing
	 * is shown as an empty box. Collection tokens dim what is missing and mark unknown status.
	 */
	public static final class TokenStrip extends Part {
		public static final class Token {
			final int itemId;
			final String name;
			final long quantity;
			final Boolean obtained;
			public Token(int itemId, String name, long quantity, Boolean obtained) { this.itemId = itemId; this.name = name; this.quantity = quantity; this.obtained = obtained; }
			@Override public boolean equals(Object o) {
				if (!(o instanceof Token)) return false;
				Token t = (Token) o;
				return itemId == t.itemId && quantity == t.quantity && Objects.equals(name, t.name) && Objects.equals(obtained, t.obtained);
			}
			@Override public int hashCode() { return Objects.hash(itemId, name, quantity, obtained); }
		}

		private static final int CELL_W = 38, CELL_H = 34, GAP = 3;
		private static final Color STACK = new Color(0xffff00), STACK_10K = new Color(0xffffff), STACK_10M = new Color(0x00ff80);
		private final IntFunction<BufferedImage> sprites;
		private final boolean collection;
		private List<Token> tokens = List.of();
		private String caption;

		public TokenStrip(UiContext ui, String name, IntFunction<BufferedImage> sprites, boolean collection) {
			super(ui, name, AccessibleRole.LIST);
			this.sprites = sprites;
			this.collection = collection;
		}

		public void set(List<Token> t, String cap) {
			if (t.equals(tokens) && Objects.equals(cap, caption)) return;
			tokens = List.copyOf(t);
			caption = cap;
			changed();
		}

		private boolean pictures() {
			if (tokens.isEmpty() || sprites == null) return false;
			for (Token t : tokens) if (sprites.apply(t.itemId) == null) return false;
			return true;
		}

		@Override String spoken() {
			StringBuilder b = new StringBuilder(caption == null ? "" : caption + ": ");
			for (Token t : tokens) b.append(text(t)).append(", ");
			return b.length() > 2 ? b.substring(0, b.length() - 2) : b.toString();
		}

		private String text(Token t) {
			if (collection) return t.name + (t.obtained == null ? " (unknown)" : t.obtained ? " (obtained)" : " (not yet)");
			return t.name + " ×" + String.format(Locale.US, "%,d", t.quantity);
		}

		private int captionHeight(int w) { return caption == null ? 0 : wrap(caption, fm(LivingType.LABEL), w).size() * fm(LivingType.LABEL).getHeight() + 2; }

		@Override public int heightForWidth(int width) {
			if (pictures()) {
				int per = Math.max(1, (width + GAP) / (CELL_W + GAP)), rows = (tokens.size() + per - 1) / per;
				return captionHeight(width) + rows * (CELL_H + GAP) + 2;
			}
			return captionHeight(width) + rowCount() * fm(LivingType.LABEL).getHeight() + 3;
		}

		/** Text fallback: one aligned row per item (two columns for a collection), at most five rows of items. */
		private int rowCount() {
			if (collection) return (tokens.size() + 1) / 2;
			return Math.min(tokens.size(), MAX_ROWS) + (tokens.size() > MAX_ROWS ? 1 : 0);
		}

		private static final int MAX_ROWS = 4;

		private void paintRows(Graphics2D g, int y, int w) {
			g.setFont(font(LivingType.LABEL));
			FontMetrics fm = g.getFontMetrics();
			if (collection) {
				int cw = (w - 6) / 2;
				for (int i = 0; i < tokens.size(); i++) {
					Token t = tokens.get(i);
					int x = (i % 2) * (cw + 6), ry = y + (i / 2) * fm.getHeight();
					boolean got = Boolean.TRUE.equals(t.obtained);
					String mark = t.obtained == null ? "?" : got ? "✓" : "–";
					g.setColor(got ? Materials.PROGRESS : Materials.DIM);
					g.drawString(mark, x, ry + fm.getAscent());
					g.setColor(got ? Materials.CREAM : Materials.DIM);
					g.drawString(Materials.fit(fm, t.name, cw - 11), x + 11, ry + fm.getAscent());
				}
				return;
			}
			int shown = Math.min(tokens.size(), MAX_ROWS);
			for (int i = 0; i < shown; i++) {
				Token t = tokens.get(i);
				String q = "×" + String.format(Locale.US, "%,d", t.quantity);
				int qw = fm.stringWidth(q), ry = y + i * fm.getHeight();
				g.setColor(Materials.LABEL);
				g.drawString(Materials.fit(fm, t.name, w - qw - 8), 0, ry + fm.getAscent());
				Materials.engrave(g, q, w - qw, ry + fm.getAscent(), Materials.CREAM);
			}
			if (tokens.size() > MAX_ROWS) {
				g.setColor(Materials.DIM);
				g.drawString("and " + (tokens.size() - MAX_ROWS) + " more", 0, y + shown * fm.getHeight() + fm.getAscent());
			}
		}

		@Override protected void paintComponent(Graphics g0) {
			Graphics2D g = prepare(g0);
			int w = getWidth(), y = 0;
			if (caption != null) {
				g.setFont(font(LivingType.LABEL));
				FontMetrics cm = g.getFontMetrics();
				for (String l : wrap(caption, cm, w)) { g.setColor(Materials.LABEL); g.drawString(l, 0, y + cm.getAscent()); y += cm.getHeight(); }
				y += 2;
			}
			if (!pictures()) {
				paintRows(g, y, w);
				g.dispose();
				return;
			}
			int per = Math.max(1, (w + GAP) / (CELL_W + GAP));
			for (int i = 0; i < tokens.size(); i++) {
				Token t = tokens.get(i);
				int cx = (i % per) * (CELL_W + GAP), cy = y + (i / per) * (CELL_H + GAP);
				g.setColor(new Color(0, 0, 0, 110));
				g.fill(new RoundRectangle2D.Float(cx, cy, CELL_W, CELL_H, 5, 5));
				g.setColor(new Color(255, 240, 200, 16));
				g.draw(new RoundRectangle2D.Float(cx + 0.5f, cy + 0.5f, CELL_W - 1, CELL_H - 1, 5, 5));
				BufferedImage sp = sprites.apply(t.itemId);
				Graphics2D ig = (Graphics2D) g.create();
				if (collection && !Boolean.TRUE.equals(t.obtained)) ig.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.32f));
				ig.drawImage(sp, cx + (CELL_W - sp.getWidth()) / 2, cy + (CELL_H - sp.getHeight()) / 2, null);
				ig.dispose();
				if (!collection && t.quantity > 1) stack(g, t.quantity, cx + 2, cy + 1);
				if (collection && t.obtained == null) {
					g.setFont(font(LivingType.FINE));
					g.setColor(Materials.LABEL);
					g.drawString("?", cx + CELL_W - 8, cy + CELL_H - 4);
				}
			}
			g.dispose();
		}

		/** The game's stack text: yellow below 100k, white to 10M ("K"), green above ("M"). */
		private void stack(Graphics2D g, long q, int x, int y) {
			String s; Color c;
			if (q < 100_000) { s = Long.toString(q); c = STACK; }
			else if (q < 10_000_000) { s = q / 1000 + "K"; c = STACK_10K; }
			else { s = q / 1_000_000 + "M"; c = STACK_10M; }
			g.setFont(font(LivingType.FINE));
			FontMetrics fm = g.getFontMetrics();
			g.setColor(Color.BLACK);
			g.drawString(s, x + 1, y + fm.getAscent() + 1);
			g.setColor(c);
			g.drawString(s, x, y + fm.getAscent());
		}
	}

	// ------------------------------------------------------------------ progress block

	/** A goal: title and summary, a brass-rimmed channel, and its compact detail lines. */
	public static final class GoalBlock extends Part {
		private String title, summary;
		private double fraction;
		private boolean complete, paused;

		public GoalBlock(UiContext ui, String name) { super(ui, name, AccessibleRole.PROGRESS_BAR); }

		public void set(String t, String s, double f, boolean c, boolean p) {
			if (Objects.equals(t, title) && Objects.equals(s, summary) && f == fraction && c == complete && p == paused) return;
			title = t; summary = s; fraction = f; complete = c; paused = p;
			changed();
		}

		private String shownSummary() { return paused ? "Paused · " + summary : summary; }

		@Override String spoken() { return title + ": " + shownSummary() + (complete ? ", complete" : ""); }

		@Override public int heightForWidth(int width) {
			FontMetrics t = fm(LivingType.VALUE), s = fm(LivingType.LABEL);
			return 4 + wrap(title, t, width).size() * t.getHeight() + wrap(shownSummary(), s, width).size() * s.getHeight() + 4 + 7 + 3;
		}

		@Override protected void paintComponent(Graphics g0) {
			Graphics2D g = prepare(g0);
			int w = getWidth(), y = 4;
			g.setFont(font(LivingType.VALUE));
			FontMetrics t = g.getFontMetrics();
			for (String l : wrap(title, t, w)) { Materials.engrave(g, l, 0, y + t.getAscent(), complete ? Materials.COMPLETE : Materials.CREAM); y += t.getHeight(); }
			g.setFont(font(LivingType.LABEL));
			FontMetrics s = g.getFontMetrics();
			for (String l : wrap(shownSummary(), s, w)) { g.setColor(Materials.LABEL); g.drawString(l, 0, y + s.getAscent()); y += s.getHeight(); }
			Materials.meter(g, 0, y + 4, w, 6, fraction, complete, paused);
			g.dispose();
		}
	}

	// ------------------------------------------------------------------ prose

	/** Wrapped text in one of the ledger's voices. */
	public static final class Prose extends Part {
		private String text;
		private final LivingType type;
		private final Color color;

		public Prose(UiContext ui, String name, String text, LivingType type, Color color) {
			super(ui, name, AccessibleRole.LABEL);
			this.text = text; this.type = type; this.color = color;
		}

		public void setText(String t) { if (!Objects.equals(t, text)) { text = t; changed(); } }

		@Override String spoken() { return text; }

		@Override public int heightForWidth(int width) { return wrap(text, fm(type), width).size() * fm(type).getHeight() + 3; }

		@Override protected void paintComponent(Graphics g0) {
			Graphics2D g = prepare(g0);
			g.setFont(font(type));
			FontMetrics fm = g.getFontMetrics();
			int y = 1;
			for (String l : wrap(text, fm, getWidth())) { g.setColor(color); g.drawString(l, 0, y + fm.getAscent()); y += fm.getHeight(); }
			g.dispose();
		}
	}

	// ------------------------------------------------------------------ link

	/**
	 * A text action in brass ("View in Feral Files ›"). Keyboard reachable (Tab, Enter, Space) but never takes focus
	 * on a mouse click, so the game keeps keyboard focus while the player clicks around the panel.
	 */
	public static final class TextLink extends Part {
		private String text;
		private final List<ActionListener> listeners = new ArrayList<>();
		private boolean hover;

		public TextLink(UiContext ui, String name, String text) {
			super(ui, name, AccessibleRole.PUSH_BUTTON);
			this.text = text;
			setFocusable(true);
			setRequestFocusEnabled(false);
			setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
			addMouseListener(new MouseAdapter() {
				@Override public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
				@Override public void mouseExited(MouseEvent e) { hover = false; repaint(); }
				@Override public void mouseClicked(MouseEvent e) { if (e.getButton() == MouseEvent.BUTTON1) fire(); }
			});
			addFocusListener(new FocusAdapter() {
				@Override public void focusGained(FocusEvent e) { repaint(); }
				@Override public void focusLost(FocusEvent e) { repaint(); }
			});
			for (int k : new int[] {KeyEvent.VK_ENTER, KeyEvent.VK_SPACE}) {
				getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(k, 0), "activate");
			}
			getActionMap().put("activate", new AbstractAction() {
				@Override public void actionPerformed(ActionEvent e) { fire(); }
			});
		}

		public void addActionListener(ActionListener l) { listeners.add(l); }
		public void setText(String t) { if (!Objects.equals(t, text)) { text = t; changed(); } }
		public String text() { return text; }

		private void fire() {
			ActionEvent e = new ActionEvent(this, ActionEvent.ACTION_PERFORMED, text);
			for (ActionListener l : new ArrayList<>(listeners)) l.actionPerformed(e);
		}

		@Override String spoken() { return text; }

		@Override public int heightForWidth(int width) { return wrap(text, fm(LivingType.LABEL), width).size() * fm(LivingType.LABEL).getHeight() + 6; }

		@Override protected void paintComponent(Graphics g0) {
			Graphics2D g = prepare(g0);
			g.setFont(font(LivingType.LABEL).deriveFont(Font.BOLD));
			FontMetrics fm = g.getFontMetrics();
			int y = 3;
			Color c = hover || isFocusOwner() ? Materials.mix(Materials.BRASS_LIT, Color.WHITE, 0.75f) : Materials.BRASS_LIT;
			for (String l : wrap(text, fm, getWidth())) {
				g.setColor(new Color(0, 0, 0, 180));
				g.drawString(l, 0, y + fm.getAscent() + 1);
				g.setColor(c);
				g.drawString(l, 0, y + fm.getAscent());
				if (hover || isFocusOwner()) g.fillRect(0, y + fm.getAscent() + 2, fm.stringWidth(l), 1);
				y += fm.getHeight();
			}
			g.dispose();
		}
	}
}
