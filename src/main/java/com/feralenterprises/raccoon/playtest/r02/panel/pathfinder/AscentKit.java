package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;

import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.layout.StackPanel;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Supplier;
import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleRole;
import javax.swing.JComponent;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;

/**
 * Palette, fonts and small custom-painted components of the Ascent (approved visual identity: an ancient expedition
 * atlas). Journal components wrap to the width they are given ({@link HeightForWidth}), so the journal reflows at any
 * window size. Painted, not HTML: authentic sprites sit inline and nothing is styled as a browser link.
 */
final class AscentKit {
	private AscentKit() { }

	// ---------------------------------------------------------------- palette
	static final Color DESK = new Color(0x0d0906), LEATHER = new Color(0x170f09), LEATHER2 = new Color(0x21160d), LEATHER3 = new Color(0x2e2014),
		LEATHER4 = new Color(0x3d2b1b);
	static final Color BRONZE = new Color(0xb98a4a), BRONZE2 = new Color(0x8a6634), BRONZE3 = new Color(0x5c4322), BRONZE_HI = new Color(0xe4be7c);
	static final Color GOLD = new Color(0xd6a441), GOLD2 = new Color(0x9a6d1c), GOLD_HI = new Color(0xf6d78a);
	static final Color REACH = new Color(0x5fb27e), REACH2 = new Color(0x2d6b45), REACH_HI = new Color(0xb9e8c6);
	static final Color EMBER = new Color(0xff9b45), EMBER2 = new Color(0xd2562a);
	static final Color CRIMSON = new Color(0xa8331f), CRIMSON2 = new Color(0x6e1d12), CRIMSON_HI = new Color(0xe06a48);
	static final Color SLATE = new Color(0x7fa3c4), SLATE2 = new Color(0x3f5f7d);
	static final Color VIOLET = new Color(0xb391dc), VIOLET2 = new Color(0x6a4597);
	static final Color MAPINK = new Color(0xecd8ab), MAPINK2 = new Color(0xc8ad7c), MAPINK3 = new Color(0x9c8460);
	/** Journal page (the refined, slightly darker candlelit vellum) and its ink. */
	static final Color PAGE = new Color(0xd2b98a), PAGE2 = new Color(0xc3a777), PAGE_HI = new Color(0xdec9a0);
	static final Color INK = new Color(0x1f140a), INK2 = new Color(0x46331f), INK3 = new Color(0x5c4529), LINK = new Color(0x6e2513);
	static final Color RULE = new Color(0xa88b5a);

	static Color alpha(Color c, double a) { return new Color(c.getRed(), c.getGreen(), c.getBlue(), (int) Math.round(255 * Math.max(0, Math.min(1, a)))); }

	// ---------------------------------------------------------------- fonts
	private static final Set<String> FAMILIES = new HashSet<>();
	static {
		try {
			FAMILIES.addAll(Arrays.asList(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames(Locale.ROOT)));
		} catch (RuntimeException | Error ignored) {
			// no font list: logical fonts below
		}
	}

	private static String pick(String fallback, String... names) {
		for (String n : names) if (FAMILIES.contains(n)) return n;
		return fallback;
	}

	static final String SERIF = pick(Font.SERIF, "Palatino Linotype", "Book Antiqua", "Palatino", "URW Palladio L", "P052", "Georgia", "DejaVu Serif");
	static final String SANS = pick(Font.SANS_SERIF, "Segoe UI", "Inter", "Roboto", "Helvetica Neue", "DejaVu Sans", "Arial");

	/**
	 * Drops symbols the font cannot draw (some Windows and Linux fonts lack ▾, ⌖ or ◎), so text never shows boxes. Plain
	 * letters, digits and punctuation are always kept.
	 */
	static String safe(Font f, String s) {
		if (s == null || f.canDisplayUpTo(s) == -1) return s;
		StringBuilder b = new StringBuilder(s.length());
		for (int i = 0; i < s.length(); ) {
			int cp = s.codePointAt(i);
			if (cp < 0x80 || f.canDisplay(cp)) b.appendCodePoint(cp);
			i += Character.charCount(cp);
		}
		return b.toString().replaceAll("\\s{2,}", " ").trim();
	}

	static Font serif(int style, float size) { return new Font(SERIF, style, 12).deriveFont(size); }
	static Font sans(int style, float size) { return new Font(SANS, style, 12).deriveFont(size); }

	static void smooth(Graphics2D g) {
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
		g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
	}

	/** Greedy word wrap; long words break by character so nothing ever overflows. */
	static List<String> wrap(String text, FontMetrics fm, int width) {
		List<String> out = new ArrayList<>();
		if (text == null || text.isEmpty()) return out;
		for (String para : text.split("\n", -1)) {
			StringBuilder line = new StringBuilder();
			for (String w : para.split(" ")) {
				String t = line.length() == 0 ? w : line + " " + w;
				if (fm.stringWidth(t) <= width || line.length() == 0 && fm.stringWidth(w) <= width) { line.setLength(0); line.append(t); continue; }
				if (line.length() > 0) { out.add(line.toString()); line.setLength(0); }
				while (fm.stringWidth(w) > width && w.length() > 1) {
					int k = w.length() - 1;
					while (k > 1 && fm.stringWidth(w.substring(0, k)) > width) k--;
					out.add(w.substring(0, k));
					w = w.substring(k);
				}
				line.append(w);
			}
			out.add(line.toString());
		}
		return out;
	}

	private static final BufferedImage MEASURE = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
	static FontMetrics metrics(Font f) {
		Graphics2D g = MEASURE.createGraphics();
		smooth(g);
		FontMetrics fm = g.getFontMetrics(f);
		g.dispose();
		return fm;
	}

	// ---------------------------------------------------------------- status glyph
	enum Glyph { DONE, READY, BLOCKED, UNKNOWN, OPTIONAL, PREVIEW, LEAD }

	static Glyph glyph(AscentModel.St s, boolean preview) {
		if (preview) return Glyph.PREVIEW;
		switch (s) {
			case DONE: return Glyph.DONE;
			case READY: return Glyph.READY;
			case BLOCKED: return Glyph.BLOCKED;
			default: return Glyph.UNKNOWN;
		}
	}

	/** Shape and mark, never colour alone: ✓ square (gold), dot (green), ✕ (crimson), ? (slate), – (optional), ◆ (violet). */
	static void paintGlyph(Graphics2D g, Glyph k, int x, int y, int d) {
		Color bg;
		String mark;
		switch (k) {
			case DONE: bg = GOLD2; mark = "✓"; break;
			case READY: bg = REACH2; mark = "•"; break;
			case BLOCKED: bg = CRIMSON; mark = "✕"; break;
			case OPTIONAL: bg = new Color(0x8f7650); mark = "–"; break;
			case PREVIEW: bg = VIOLET2; mark = "◆"; break;
			case LEAD: bg = REACH2; mark = "⌖"; break;
			default: bg = SLATE2; mark = "?";
		}
		g.setColor(bg);
		if (k == Glyph.DONE) g.fill(new RoundRectangle2D.Double(x, y, d, d, 5, 5)); else g.fillOval(x, y, d, d);
		g.setColor(k == Glyph.DONE ? new Color(0xfff6d8) : Color.WHITE);
		Font f = sans(Font.BOLD, d * 0.62f);
		if (f.canDisplayUpTo(mark) != -1) { f = new Font(Font.SANS_SERIF, Font.BOLD, 10).deriveFont(d * 0.62f); }
		g.setFont(f);
		FontMetrics fm = g.getFontMetrics();
		g.drawString(mark, x + (d - fm.stringWidth(mark)) / 2f, y + (d - fm.getHeight()) / 2f + fm.getAscent());
	}

	// ---------------------------------------------------------------- journal page
	/** The scrolling journal page: full viewport width, wraps every child to it. */
	static final class Page extends StackPanel implements Scrollable {
		Page(int gap) { super(gap); setOpaque(false); setBorder(javax.swing.BorderFactory.createEmptyBorder(14, 24, 28, 18)); }

		@Override public Dimension getPreferredSize() {
			int w = getParent() != null && getParent().getWidth() > 0 ? getParent().getWidth() : 380;
			return new Dimension(w, heightForWidth(w));
		}
		@Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
		@Override public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return 18; }
		@Override public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return o == SwingConstants.VERTICAL ? r.height - 40 : r.width; }
		@Override public boolean getScrollableTracksViewportWidth() { return true; }
		@Override public boolean getScrollableTracksViewportHeight() { return false; }
	}

	/** Base for wrapped, painted journal pieces. */
	abstract static class Piece extends JComponent implements HeightForWidth {
		Piece() { setOpaque(false); setAlignmentX(LEFT_ALIGNMENT); }
		@Override public javax.accessibility.AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = new AccessibleJComponent() { private static final long serialVersionUID = 1L; };
			return accessibleContext;
		}
		@Override public Dimension getPreferredSize() { int w = getWidth() > 0 ? getWidth() : 340; return new Dimension(w, heightForWidth(w)); }
		@Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE, getPreferredSize().height); }
		@Override protected final void paintComponent(Graphics g0) {
			Graphics2D g = (Graphics2D) g0.create();
			smooth(g);
			paint2(g, getWidth(), getHeight());
			g.dispose();
		}
		abstract void paint2(Graphics2D g, int w, int h);
	}

	/** Wrapped text in one font and colour. */
	static final class Para extends Piece {
		final String text;
		final Font font;
		final Color color;
		final float lineGap;
		Para(String text, Font font, Color color) { this(text, font, color, 1.38f); }
		Para(String text, Font font, Color color, float lineGap) {
			this.text = safe(font, text); this.font = font; this.color = color; this.lineGap = lineGap;
			getAccessibleContext().setAccessibleName(text);
		}
		@Override public int heightForWidth(int w) {
			FontMetrics fm = metrics(font);
			return Math.max(1, wrap(text, fm, w).size()) * Math.round(font.getSize2D() * lineGap) + 2;
		}
		@Override void paint2(Graphics2D g, int w, int h) {
			g.setFont(font);
			g.setColor(color);
			FontMetrics fm = g.getFontMetrics();
			int lh = Math.round(font.getSize2D() * lineGap), y = fm.getAscent() + (lh - fm.getHeight()) / 2;
			for (String l : wrap(text, fm, w)) { g.drawString(l, 0, y); y += lh; }
		}
	}

	/** Section heading: small caps label, optional muted right note, rule beneath. */
	static final class Heading extends Piece {
		final String title, note;
		Heading(String title, String note) { this.title = title.toUpperCase(Locale.ROOT); this.note = note; getAccessibleContext().setAccessibleName(title); }
		@Override public int heightForWidth(int w) { return 34; }
		@Override void paint2(Graphics2D g, int w, int h) {
			Font f = sans(Font.BOLD, 11f);
			g.setFont(f);
			g.setColor(new Color(0x6b3f17));
			FontMetrics fm = g.getFontMetrics();
			int base = h - 9;
			drawTracked(g, title, 0, base, 1.4f);
			if (note != null) {
				g.setFont(sans(Font.PLAIN, 11.5f));
				g.setColor(INK3);
				FontMetrics nm = g.getFontMetrics();
				String n = note;
				int max = w - trackedWidth(fm, title, 1.4f) - 12;
				while (nm.stringWidth(n) > max && n.length() > 4) n = n.substring(0, n.length() - 2);
				if (!n.equals(note)) n = n.trim() + "…";
				g.drawString(n, w - nm.stringWidth(n), base);
			}
			g.setColor(new Color(0xb09468));
			g.fillRect(0, h - 4, w, 1);
		}
	}

	static void drawTracked(Graphics2D g, String s, float x, float y, float track) {
		FontMetrics fm = g.getFontMetrics();
		for (char c : s.toCharArray()) { g.drawString(String.valueOf(c), x, y); x += fm.charWidth(c) + track; }
	}

	static int trackedWidth(FontMetrics fm, String s, float track) { return Math.round(fm.stringWidth(s) + track * s.length()); }

	/** A tag shown after a row title: shared ×3, either path, any of 44, in cloud, locked. */
	static final class Tag {
		final String text;
		final Color edge, ink;
		final boolean dashed;
		Tag(String text, Color edge, Color ink, boolean dashed) { this.text = safe(sans(Font.BOLD, 10f), text); this.edge = edge; this.ink = ink; this.dashed = dashed; }
		static Tag shared(int n) { return new Tag("shared ×" + n, new Color(0xb98a2a), new Color(0x6b4a08), false); }
		static Tag alt(String t) { return new Tag(t, new Color(0x7d9cb8), new Color(0x2a4b68), false); }
		static Tag plain(String t) { return new Tag(t, RULE, INK2, false); }
		static Tag cloud() { return new Tag("in cloud", RULE, INK2, true); }
		static Tag lead() { return new Tag("⌖ lead", REACH2, new Color(0x1d4a2e), false); }
		static Tag suggested() { return new Tag("suggested", CRIMSON, new Color(0x7e2312), false); }
	}

	/**
	 * A journal row: status glyph, an authentic sprite in a small vellum disc, a wrapped title with tags, a muted line and an
	 * optional right note. Clickable rows are keyboard focusable (Enter or Space).
	 */
	static final class Row extends Piece {
		final Glyph glyph;
		final Supplier<BufferedImage> icon;
		final String fallback, title, sub, right;
		final List<Tag> tags;
		final Runnable action;
		final boolean square;
		private boolean hover, focus;
		/** Optional highlighted substring (ledger search). */
		String mark;

		Row(Glyph glyph, Supplier<BufferedImage> icon, String fallback, boolean square, String title, List<Tag> tags, String sub, String right, Runnable action) {
			this.glyph = glyph; this.icon = icon; this.fallback = fallback; this.square = square; this.title = safe(sans(Font.BOLD, 13.5f), title);
			this.tags = tags == null ? new ArrayList<>() : tags; this.sub = sub; this.right = right; this.action = action;
			getAccessibleContext().setAccessibleName(title + (sub == null ? "" : ", " + sub) + (right == null ? "" : ", " + right));
			if (action != null) {
				setFocusable(true);
				setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
				addMouseListener(new MouseAdapter() {
					@Override public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
					@Override public void mouseExited(MouseEvent e) { hover = false; repaint(); }
					@Override public void mouseClicked(MouseEvent e) { if (e.getButton() == MouseEvent.BUTTON1) action.run(); }
				});
				addKeyListener(new KeyAdapter() {
					@Override public void keyPressed(KeyEvent e) {
						if (e.getKeyCode() == KeyEvent.VK_ENTER || e.getKeyCode() == KeyEvent.VK_SPACE) { e.consume(); action.run(); }
					}
				});
				addFocusListener(new FocusAdapter() {
					@Override public void focusGained(FocusEvent e) { focus = true; repaint(); scrollRectToVisible(new Rectangle(0, 0, getWidth(), getHeight())); }
					@Override public void focusLost(FocusEvent e) { focus = false; repaint(); }
				});
			}
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {
				@Override public AccessibleRole getAccessibleRole() { return action == null ? AccessibleRole.LABEL : AccessibleRole.PUSH_BUTTON; }
			};
			return accessibleContext;
		}

		private static final int PAD = 7, GLYPH = 16, ICON = 28;
		private int textX() { return PAD + GLYPH + 9 + ICON + 9; }
		private int rightW(int w) { if (right == null) return 0; return Math.min(110, metrics(sans(Font.PLAIN, 12f)).stringWidth(right) + 6); }

		@Override public int heightForWidth(int w) {
			int tw = Math.max(60, w - textX() - PAD - rightW(w));
			int lines = titleLines(tw).size();
			int h = lines * 18 + (sub == null ? 0 : wrap(sub, metrics(sans(Font.PLAIN, 12f)), tw).size() * 16) + 12;
			return Math.max(42, h);
		}

		private List<String> titleLines(int tw) {
			StringBuilder t = new StringBuilder(title);
			for (Tag tag : tags) t.append("  [").append(tag.text).append("]");
			return wrap(t.toString(), metrics(sans(Font.BOLD, 13.5f)), tw);
		}

		@Override void paint2(Graphics2D g, int w, int h) {
			if (hover || focus) {
				g.setColor(alpha(new Color(0xfff4d7), 0.42));
				g.fill(new RoundRectangle2D.Double(0.5, 0.5, w - 1, h - 1, 8, 8));
				g.setColor(focus ? LINK : new Color(0xa88b5a));
				g.setStroke(new BasicStroke(focus ? 1.6f : 1f));
				g.draw(new RoundRectangle2D.Double(0.5, 0.5, w - 1, h - 1, 8, 8));
			}
			int cy = h / 2;
			paintGlyph(g, glyph, PAD, cy - GLYPH / 2, GLYPH);
			int ix = PAD + GLYPH + 9;
			g.setColor(square ? new Color(0xe2cd9f) : new Color(0xe9d7ae));
			if (square) g.fill(new RoundRectangle2D.Double(ix, cy - ICON / 2.0, ICON, ICON, 8, 8)); else g.fillOval(ix, cy - ICON / 2, ICON, ICON);
			g.setColor(RULE);
			g.setStroke(new BasicStroke(1f));
			if (square) g.draw(new RoundRectangle2D.Double(ix, cy - ICON / 2.0, ICON, ICON, 8, 8)); else g.drawOval(ix, cy - ICON / 2, ICON, ICON);
			BufferedImage img = icon == null ? null : icon.get();
			if (img != null) drawFit(g, img, ix + 2, cy - ICON / 2 + 2, ICON - 4);
			else if (fallback != null) {
				g.setFont(serif(Font.BOLD, 15f));
				g.setColor(new Color(0x2a4b68));
				FontMetrics fm = g.getFontMetrics();
				g.drawString(fallback, ix + (ICON - fm.stringWidth(fallback)) / 2f, cy + fm.getAscent() / 2f - 2);
			}
			int tx = textX(), tw = Math.max(60, w - tx - PAD - rightW(w));
			int total = heightForWidth(w) - 12;
			int y = (h - total) / 2;
			// title (tags drawn as framed chips on the last line)
			Font tf = sans(Font.BOLD, 13.5f);
			g.setFont(tf);
			FontMetrics fm = g.getFontMetrics();
			List<String> tl = wrap(title, fm, tw);
			int ty = y + fm.getAscent();
			float lastEnd = tx;
			for (String l : tl) { drawMarked(g, l, tx, ty, INK); lastEnd = tx + fm.stringWidth(l); ty += 18; }
			ty -= 18;
			Font chip = sans(Font.BOLD, 10f);
			for (Tag tag : tags) {
				FontMetrics cm = g.getFontMetrics(chip);
				String txt = tag.text.toUpperCase(Locale.ROOT);
				int cw = trackedWidth(cm, txt, 0.6f) + 10;
				float cx = lastEnd + 6;
				if (cx + cw > tx + tw) { ty += 18; cx = tx; }
				g.setColor(tag.edge);
				g.setStroke(tag.dashed ? new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 4, new float[]{3, 2}, 0) : new BasicStroke(1f));
				g.draw(new RoundRectangle2D.Double(cx, ty - 11, cw, 15, 5, 5));
				g.setFont(chip);
				g.setColor(tag.ink);
				drawTracked(g, txt, cx + 5, ty, 0.6f);
				lastEnd = cx + cw;
			}
			ty += 18;
			if (sub != null) {
				g.setFont(sans(Font.PLAIN, 12f));
				FontMetrics sm = g.getFontMetrics();
				int sy = ty - 18 + 16;
				for (String l : wrap(sub, sm, tw)) { drawMarked(g, l, tx, sy, INK3); sy += 16; }
			}
			if (right != null) {
				g.setFont(sans(Font.PLAIN, 12f));
				g.setColor(INK2);
				FontMetrics rm = g.getFontMetrics();
				String r = right;
				while (rm.stringWidth(r) > rightW(w) - 4 && r.length() > 3) r = r.substring(0, r.length() - 2);
				g.drawString(r, w - PAD - rm.stringWidth(r), cy + rm.getAscent() / 2f - 2);
			}
		}

		private void drawMarked(Graphics2D g, String l, float x, float y, Color ink) {
			FontMetrics fm = g.getFontMetrics();
			if (mark != null && !mark.isEmpty()) {
				int i = AscentModel.fold(l).indexOf(mark);
				if (i >= 0 && i + mark.length() <= l.length()) {
					float mx = x + fm.stringWidth(l.substring(0, i));
					g.setColor(alpha(GOLD, 0.45));
					g.fill(new RoundRectangle2D.Double(mx - 1, y - fm.getAscent() + 1, fm.stringWidth(l.substring(i, i + mark.length())) + 2, fm.getAscent() + 2, 3, 3));
				}
			}
			g.setColor(ink);
			g.drawString(l, x, y);
		}
	}

	static void drawFit(Graphics2D g, BufferedImage img, int x, int y, int size) {
		double s = Math.min((double) size / img.getWidth(), (double) size / img.getHeight());
		int w = (int) Math.round(img.getWidth() * s), h = (int) Math.round(img.getHeight() * s);
		Object old = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, s >= 1 ? RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR : RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.drawImage(img, x + (size - w) / 2, y + (size - h) / 2, w, h, null);
		if (old != null) g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, old);
	}

	/** Verdict or note box: tinted panel with a glyph and wrapped text; a bold lead-in where given. */
	static final class Note extends Piece {
		enum Kind { READY, BLOCKED, UNKNOWN, DONE, PREVIEW, PLAIN, SLATE, REACH }
		final Kind kind;
		final Glyph glyph;
		final String bold, text;
		Note(Kind kind, Glyph glyph, String bold, String text) {
			this.kind = kind; this.glyph = glyph; this.bold = bold; this.text = text;
			getAccessibleContext().setAccessibleName((bold == null ? "" : bold + " ") + text);
		}
		private int textX() { return glyph == null ? 12 : 34; }
		@Override public int heightForWidth(int w) {
			return Math.max(36, wrap(full(), metrics(sans(Font.PLAIN, 13f)), w - textX() - 10).size() * 18 + 16);
		}
		private String full() { return (bold == null ? "" : bold + " ") + text; }
		@Override void paint2(Graphics2D g, int w, int h) {
			Color bg, edge;
			boolean dashed = false;
			switch (kind) {
				case READY: bg = alpha(REACH, 0.17); edge = new Color(0x5f9b74); break;
				case BLOCKED: bg = alpha(CRIMSON, 0.09); edge = new Color(0xb5705e); break;
				case UNKNOWN: bg = alpha(SLATE, 0.15); edge = new Color(0x7d9cb8); dashed = true; break;
				case DONE: bg = alpha(GOLD, 0.2); edge = new Color(0xb98a2a); break;
				case PREVIEW: bg = alpha(VIOLET, 0.16); edge = VIOLET2; break;
				case SLATE: bg = alpha(SLATE, 0.14); edge = SLATE2; break;
				case REACH: bg = alpha(REACH, 0.13); edge = REACH2; break;
				default: bg = alpha(new Color(0xfff4d7), 0.3); edge = BRONZE2;
			}
			RoundRectangle2D r = new RoundRectangle2D.Double(0.5, 0.5, w - 1, h - 1, 10, 10);
			g.setColor(bg);
			g.fill(r);
			g.setColor(edge);
			g.setStroke(dashed ? new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 4, new float[]{4, 3}, 0) : new BasicStroke(1f));
			g.draw(r);
			if (glyph != null) paintGlyph(g, glyph, 10, 10, 16);
			Font f = sans(Font.PLAIN, 13f), fb = sans(Font.BOLD, 13f);
			FontMetrics fm = metrics(f);
			int y = 8 + fm.getAscent();
			boolean first = true;
			for (String l : wrap(full(), fm, w - textX() - 10)) {
				float x = textX();
				if (first && bold != null && l.startsWith(bold)) {
					g.setFont(fb);
					g.setColor(INK);
					g.drawString(bold, x, y);
					x += g.getFontMetrics().stringWidth(bold);
					l = l.substring(bold.length());
				}
				g.setFont(f);
				g.setColor(INK);
				g.drawString(l, x, y);
				y += 18;
				first = false;
			}
		}
	}

	/** Pills in a wrapping row. */
	static final class Pills extends Piece {
		static final class P { final String text; final Color bg, edge, ink; final boolean dashed; P(String t, Color bg, Color edge, Color ink, boolean dashed) { text = safe(sans(Font.BOLD, 11.5f), t); this.bg = bg; this.edge = edge; this.ink = ink; this.dashed = dashed; } }
		static P ready(String t) { return new P(t, new Color(0xd5e8cf), new Color(0x3f8a5c), new Color(0x174a2c), false); }
		static P blocked(String t) { return new P(t, new Color(0xefd2c3), new Color(0xb5705e), new Color(0x7e2312), false); }
		static P unknown(String t) { return new P(t, new Color(0xd8e1e6), new Color(0x7d9cb8), new Color(0x2a4b68), true); }
		static P done(String t) { return new P(t, new Color(0xf1dc9e), new Color(0xb98a2a), new Color(0x5a3c06), false); }
		static P opt(String t) { return new P(t, new Color(0xe6d3ab), new Color(0xa48a5e), INK2, false); }
		static P preview(String t) { return new P(t, new Color(0xe4d8ee), new Color(0x9a7cc0), new Color(0x4d2c75), false); }
		static P lead(String t) { return new P(t, REACH2, new Color(0x1d4a2e), new Color(0xe2f5e6), false); }
		final List<P> pills;
		Pills(List<P> pills) { this.pills = pills; StringBuilder s = new StringBuilder(); for (P p : pills) s.append(p.text).append(". "); getAccessibleContext().setAccessibleName(s.toString()); }
		@Override public int heightForWidth(int w) { return layout(w, null) + 4; }
		@Override void paint2(Graphics2D g, int w, int h) { layout(w, g); }
		private int layout(int w, Graphics2D g) {
			Font f = sans(Font.BOLD, 11.5f);
			FontMetrics fm = metrics(f);
			int x = 0, y = 2, rowH = 22;
			for (P p : pills) {
				int pw = fm.stringWidth(p.text) + 18;
				if (x > 0 && x + pw > w) { x = 0; y += rowH + 4; }
				if (g != null) {
					RoundRectangle2D r = new RoundRectangle2D.Double(x + 0.5, y + 0.5, pw - 1, rowH - 1, rowH, rowH);
					g.setColor(p.bg);
					g.fill(r);
					g.setColor(p.edge);
					g.setStroke(p.dashed ? new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 4, new float[]{3, 2}, 0) : new BasicStroke(1f));
					g.draw(r);
					g.setFont(f);
					g.setColor(p.ink);
					g.drawString(p.text, x + 9, y + (rowH + fm.getAscent() - fm.getDescent()) / 2f);
				}
				x += pw + 6;
			}
			return y + rowH;
		}
	}

	/** A thin progress meter (gold when it measures completion). */
	static final class Meter extends Piece {
		final double fraction;
		final boolean bronze;
		Meter(double fraction, boolean bronze) { this.fraction = Math.max(0, Math.min(1, fraction)); this.bronze = bronze; }
		@Override public int heightForWidth(int w) { return 11; }
		@Override void paint2(Graphics2D g, int w, int h) {
			g.setColor(new Color(0xb39a6b));
			g.fill(new RoundRectangle2D.Double(0, 2, w, 7, 7, 7));
			if (fraction > 0) {
				g.setPaint(bronze ? new GradientPaint(0, 0, BRONZE2, w, 0, new Color(0xc99a55)) : new GradientPaint(0, 0, GOLD2, w, 0, GOLD));
				g.fill(new RoundRectangle2D.Double(0, 2, Math.max(7, w * fraction), 7, 7, 7));
			}
		}
	}

	/** One clickable cell of a horizontal set (at-a-glance strip, ledger filter chips, journal buttons). */
	static final class Cell {
		final String big, small;
		final Runnable action;
		final boolean pressed;
		final Color tone;
		Cell(String big, String small, Runnable action, boolean pressed, Color tone) { this.big = safe(sans(Font.BOLD, 12.5f), big); this.small = small; this.action = action; this.pressed = pressed; this.tone = tone; }
	}

	/**
	 * A wrapping strip of clickable cells. GLANCE: big number over a caption (four across). CHIPS: filter pills with counts.
	 * BUTTONS: journal action buttons. Keyboard: Tab focuses the strip, arrows move, Enter activates.
	 */
	static final class Strip extends Piece {
		enum Style { GLANCE, CHIPS, BUTTONS }
		final Style style;
		final List<Cell> cells;
		private final List<Rectangle> hits = new ArrayList<>();
		private int hover = -1, cursor = -1;

		Strip(Style style, List<Cell> cells) {
			this.style = style;
			this.cells = cells;
			setFocusable(true);
			setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
			StringBuilder s = new StringBuilder();
			for (Cell c : cells) s.append(c.big).append(c.small == null ? "" : " " + c.small).append(". ");
			getAccessibleContext().setAccessibleName(s.toString());
			addMouseListener(new MouseAdapter() {
				@Override public void mouseClicked(MouseEvent e) { int i = at(e.getX(), e.getY()); if (i >= 0 && cells.get(i).action != null) cells.get(i).action.run(); }
				@Override public void mouseExited(MouseEvent e) { hover = -1; repaint(); }
			});
			addMouseMotionListener(new MouseAdapter() {
				@Override public void mouseMoved(MouseEvent e) { int i = at(e.getX(), e.getY()); if (i != hover) { hover = i; repaint(); } }
			});
			addKeyListener(new KeyAdapter() {
				@Override public void keyPressed(KeyEvent e) {
					if (cells.isEmpty()) return;
					if (e.getKeyCode() == KeyEvent.VK_RIGHT || e.getKeyCode() == KeyEvent.VK_DOWN) { cursor = (Math.max(cursor, -1) + 1) % cells.size(); repaint(); e.consume(); }
					else if (e.getKeyCode() == KeyEvent.VK_LEFT || e.getKeyCode() == KeyEvent.VK_UP) { cursor = (cursor <= 0 ? cells.size() : cursor) - 1; repaint(); e.consume(); }
					else if ((e.getKeyCode() == KeyEvent.VK_ENTER || e.getKeyCode() == KeyEvent.VK_SPACE) && cursor >= 0 && cells.get(cursor).action != null) { e.consume(); cells.get(cursor).action.run(); }
				}
			});
			addFocusListener(new FocusAdapter() {
				@Override public void focusGained(FocusEvent e) { if (cursor < 0) cursor = 0; repaint(); }
				@Override public void focusLost(FocusEvent e) { repaint(); }
			});
		}

		private int at(int x, int y) { for (int i = 0; i < hits.size(); i++) if (hits.get(i).contains(x, y)) return i; return -1; }

		@Override public int heightForWidth(int w) { return layout(w, null) + 2; }
		@Override void paint2(Graphics2D g, int w, int h) { layout(w, g); }

		private int layout(int w, Graphics2D g) {
			if (g != null) hits.clear();
			if (style == Style.GLANCE) {
				int n = Math.max(1, cells.size()), gap = 4, cw = (w - gap * (n - 1)) / n;
				int ch = 0;
				for (Cell c : cells) ch = Math.max(ch, 22 + wrap(c.small, metrics(sans(Font.PLAIN, 10.5f)), cw - 14).size() * 13 + 6);
				for (int i = 0; i < cells.size(); i++) {
					Rectangle r = new Rectangle(i * (cw + gap), 0, cw, ch);
					if (g != null) {
						hits.add(r);
						boolean hl = i == hover || hasFocus() && i == cursor;
						g.setColor(alpha(new Color(0xfff4d7), hl ? 0.6 : 0.32));
						g.fill(new RoundRectangle2D.Double(r.x + .5, r.y + .5, r.width - 1, r.height - 1, 9, 9));
						g.setColor(hasFocus() && i == cursor ? LINK : new Color(0xb09468));
						g.draw(new RoundRectangle2D.Double(r.x + .5, r.y + .5, r.width - 1, r.height - 1, 9, 9));
						Cell c = cells.get(i);
						g.setFont(serif(Font.BOLD, 17f));
						g.setColor(INK);
						g.drawString(c.big, r.x + 7, r.y + 20);
						g.setFont(sans(Font.PLAIN, 10.5f));
						g.setColor(INK3);
						int y = r.y + 34;
						for (String l : wrap(c.small, g.getFontMetrics(), cw - 14)) { g.drawString(l, r.x + 7, y); y += 13; }
					}
				}
				return ch;
			}
			boolean chips = style == Style.CHIPS;
			Font f = chips ? sans(Font.BOLD, 11.5f) : sans(Font.BOLD, 12.5f);
			Font fs = sans(Font.PLAIN, 11.5f);
			FontMetrics fm = metrics(f), sm = metrics(fs);
			int x = 0, y = 0, rowH = chips ? 24 : 30, gap = chips ? 4 : 6;
			for (int i = 0; i < cells.size(); i++) {
				Cell c = cells.get(i);
				int cw = fm.stringWidth(c.big) + (c.small == null ? 0 : sm.stringWidth(" " + c.small)) + (chips ? 18 : 22);
				if (x > 0 && x + cw > w) { x = 0; y += rowH + gap; }
				Rectangle r = new Rectangle(x, y, Math.min(cw, w), rowH);
				if (g != null) {
					hits.add(r);
					boolean hl = i == hover, kf = hasFocus() && i == cursor;
					RoundRectangle2D rr = new RoundRectangle2D.Double(r.x + .5, r.y + .5, r.width - 1, r.height - 1, chips ? rowH : 9, chips ? rowH : 9);
					Color tone = c.tone;
					if (chips) {
						g.setColor(c.pressed ? LEATHER3 : alpha(new Color(0xfff4d7), hl ? 0.55 : 0.3));
						g.fill(rr);
						g.setColor(c.pressed ? LEATHER3 : RULE);
					} else if (tone != null && tone.equals(LEATHER3)) {
						g.setPaint(new GradientPaint(0, r.y, hl ? new Color(0x4d3621) : new Color(0x3d2a19), 0, r.y + r.height, hl ? new Color(0x2e1f12) : new Color(0x24180e)));
						g.fill(rr);
						g.setColor(BRONZE3);
					} else {
						Color top = tone == null ? new Color(0xead8af) : tone.brighter(), bot = tone == null ? new Color(0xd9c08c) : tone;
						if (hl) { top = top.brighter(); }
						g.setPaint(new GradientPaint(0, r.y, top, 0, r.y + r.height, bot));
						g.fill(rr);
						g.setColor(tone == null ? new Color(0xa0814e) : tone.darker());
					}
					g.setStroke(new BasicStroke(1f));
					g.draw(rr);
					if (kf) { g.setColor(LINK); g.setStroke(new BasicStroke(1.6f)); g.draw(new RoundRectangle2D.Double(r.x - 1.5, r.y - 1.5, r.width + 2, r.height + 2, 10, 10)); }
					boolean dark = chips && c.pressed || tone != null && tone.equals(LEATHER3);
					g.setFont(f);
					g.setColor(dark ? new Color(0xf3e3bd) : INK);
					float ty = r.y + (rowH + fm.getAscent() - fm.getDescent()) / 2f;
					g.drawString(c.big, r.x + (chips ? 9 : 11), ty);
					if (c.small != null) { g.setFont(fs); g.setColor(dark ? MAPINK2 : INK3); g.drawString(" " + c.small, r.x + (chips ? 9 : 11) + fm.stringWidth(c.big), ty); }
				}
				x += cw + gap;
			}
			return y + rowH;
		}
	}

	/** A framed card holding other journal pieces (the suggestion and the personal lead). */
	static final class Frame extends StackPanel {
		final Color edge;
		Frame(Color edge) { super(4); this.edge = edge; setOpaque(false); setBorder(javax.swing.BorderFactory.createEmptyBorder(9, 11, 10, 11)); }
		@Override protected void paintComponent(Graphics g0) {
			Graphics2D g = (Graphics2D) g0.create();
			smooth(g);
			RoundRectangle2D r = new RoundRectangle2D.Double(0.5, 0.5, getWidth() - 1, getHeight() - 1, 12, 12);
			g.setPaint(new GradientPaint(0, 0, new Color(0xe6d3aa), 0, getHeight(), new Color(0xd6be8f)));
			g.fill(r);
			g.setColor(edge);
			g.draw(r);
			g.dispose();
		}
	}

	/** Vertical space. */
	static final class Gap extends Piece {
		final int h;
		Gap(int h) { this.h = h; }
		@Override public int heightForWidth(int w) { return h; }
		@Override void paint2(Graphics2D g, int w, int hh) { }
	}
}
