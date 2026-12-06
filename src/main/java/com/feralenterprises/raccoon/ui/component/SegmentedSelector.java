package com.feralenterprises.raccoon.ui.component;

import com.feralenterprises.raccoon.ui.layout.TextWrap;
import com.feralenterprises.raccoon.ui.paint.Paints;
import com.feralenterprises.raccoon.ui.theme.FontRole;
import com.feralenterprises.raccoon.ui.theme.Palette;
import com.feralenterprises.raccoon.ui.theme.Tokens;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.BasicStroke;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.IntConsumer;

/**
 * Single-choice selector. Options share a row while their labels fit, otherwise the selector flows into more rows,
 * so it never overflows horizontally at 225 px or with Large text. Mouse and keyboard (arrows, Home, End).
 */
public class SegmentedSelector extends RComponent implements TextFit {
	private final List<String> options;
	private final List<IntConsumer> listeners = new CopyOnWriteArrayList<>();
	private int selected;
	private int hover = -1;

	public SegmentedSelector(UiContext ctx, String... options) {
		super(ctx);
		if (options.length == 0) throw new IllegalArgumentException("options");
		this.options = new ArrayList<>(Arrays.asList(options));
		setFocusable(true);
		getAccessibleContext().setAccessibleName("Selector");
		MouseAdapter mouse = new MouseAdapter() {
			@Override public void mousePressed(MouseEvent e) {
				int i = indexAt(e.getX(), e.getY());
				if (i >= 0) { requestFocusInWindow(); setSelected(i); }
			}
			@Override public void mouseMoved(MouseEvent e) { int i = indexAt(e.getX(), e.getY()); if (i != hover) { hover = i; repaint(); } }
			@Override public void mouseExited(MouseEvent e) { hover = -1; repaint(); }
		};
		addMouseListener(mouse);
		addMouseMotionListener(mouse);
		addKeyListener(new KeyAdapter() {
			@Override public void keyPressed(KeyEvent e) {
				int n = SegmentedSelector.this.options.size();
				switch (e.getKeyCode()) {
					case KeyEvent.VK_LEFT: case KeyEvent.VK_UP: setSelected((selected + n - 1) % n); break;
					case KeyEvent.VK_RIGHT: case KeyEvent.VK_DOWN: setSelected((selected + 1) % n); break;
					case KeyEvent.VK_HOME: setSelected(0); break;
					case KeyEvent.VK_END: setSelected(n - 1); break;
					default: return;
				}
				e.consume();
			}
		});
		addFocusListener(new FocusAdapter() {
			@Override public void focusGained(FocusEvent e) { repaint(); }
			@Override public void focusLost(FocusEvent e) { repaint(); }
		});
	}

	public int selected() { return selected; }
	public String selectedOption() { return options.get(selected); }
	public int optionCount() { return options.size(); }
	public void addSelectionListener(IntConsumer l) { listeners.add(l); }

	public void setSelected(int i) {
		if (i < 0 || i >= options.size() || i == selected) return;
		selected = i;
		repaint();
		listeners.forEach(l -> l.accept(i));
	}

	/** Number of columns used at a width; exposed for layout tests. */
	private com.feralenterprises.raccoon.ui.r02.R02Look look() { return com.feralenterprises.raccoon.ui.r02.R02Look.of(ctx); }

	private FontMetrics tabMetrics() {
		com.feralenterprises.raccoon.ui.r02.R02Look l = look();
		return l == null ? ctx.metrics(FontRole.BODY) : l.skin.type.metrics(com.feralenterprises.raccoon.ui.r02.type.TypeRole.TAB);
	}

	/** R02 tabs sit side by side and wrap to two lines (approved Pathfinder / Settings tabs); one row while words fit. */
	private int columnsR02(int width) {
		FontMetrics fm = tabMetrics();
		int n = options.size();
		for (int c = Math.min(n, 4); c > 1; c--) {
			int cw = (width - (c - 1) * 5) / c;
			boolean fits = true;
			for (String o : options) {
				for (String word : o.split("\\s+")) if (fm.stringWidth(word) + 2 * 4 > cw) fits = false;
				if (TextWrap.wrap(o, fm, cw - 8).size() > 2) fits = false;
			}
			if (fits) return c;
		}
		return 1;
	}

	public int columnsFor(int width) {
		if (look() != null) return columnsR02(width);
		FontMetrics fm = ctx.metrics(FontRole.BODY);
		int n = options.size();
		for (int c = n; c > 1; c--) {
			int cw = (width - (c - 1) * Tokens.GAP_SMALL) / c;
			boolean fits = true;
			for (String o : options) if (fm.stringWidth(o) + 2 * Tokens.PAD_X > cw) { fits = false; break; }
			if (fits) return c;
		}
		return 1;
	}

	private int cellHeight(int width) {
		boolean r02 = look() != null;
		int gap = r02 ? 5 : Tokens.GAP_SMALL;
		int columns = columnsFor(width);
		int cellWidth = (width - (columns - 1) * gap) / columns;
		FontMetrics fm = tabMetrics();
		int lines = 1;
		for (String option : options) {
			lines = Math.max(lines, TextWrap.wrap(option, fm, cellWidth - (r02 ? 8 : 2 * Tokens.PAD_X)).size());
		}
		int height = lines * fm.getHeight() + (r02 ? 14 : 2 * Tokens.PAD_Y + 2);
		return r02 ? Math.max(28, height) : height;
	}

	public Rectangle cell(int i, int width) {
		int c = columnsFor(width), gap = look() != null ? 5 : Tokens.GAP_SMALL;
		int cw = (width - (c - 1) * gap) / c;
		int row = i / c, col = i % c;
		int ch = cellHeight(width);
		int x = col * (cw + gap);
		int w = (col == c - 1) ? width - x : cw;
		return new Rectangle(x, row * (ch + gap), w, ch);
	}

	private int indexAt(int x, int y) {
		for (int i = 0; i < options.size(); i++) if (cell(i, getWidth()).contains(x, y)) return i;
		return -1;
	}

	/** One-column width for single-line options. Narrow cells wrap. */
	@Override
	public int requiredTextWidth() { return minimumContentWidth(); }

	@Override
	public int minimumContentWidth() {
		FontMetrics fm = ctx.metrics(FontRole.BODY);
		int m = 0;
		for (String o : options) m = Math.max(m, fm.stringWidth(o) + 2 * Tokens.PAD_X);
		return m;
	}

	@Override
	public int heightForWidth(int width) {
		int c = columnsFor(width);
		int rows = (options.size() + c - 1) / c;
		return rows * cellHeight(width) + (rows - 1) * (look() != null ? 5 : Tokens.GAP_SMALL);
	}

	@Override
	protected void paintComponent(Graphics g) {
		if (look() != null) { paintR02((Graphics2D) g, look()); return; }
		Graphics2D g2 = Paints.prepare(g);
		Palette p = ctx.palette();
		g2.setFont(ctx.font(FontRole.BODY));
		FontMetrics fm = tabMetrics();
		for (int i = 0; i < options.size(); i++) {
			Rectangle r = cell(i, getWidth());
			boolean on = i == selected;
			g2.setColor(on ? p.accentDim : (i == hover ? p.panelRaised : p.panel));
			g2.fillRect(r.x, r.y, r.width, r.height);
			g2.setColor(on ? p.accent : p.border);
			g2.drawRect(r.x, r.y, r.width - 1, r.height - 1);
			if (on && isFocusOwner()) {
				g2.setColor(p.focus);
				g2.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[]{2f, 2f}, 0f));
				g2.drawRect(r.x + 2, r.y + 2, r.width - 5, r.height - 5);
				g2.setStroke(new BasicStroke(1f));
			}
			g2.setColor(on ? p.text : p.muted);
			List<String> lines = TextWrap.wrap(options.get(i), fm, r.width - 2 * Tokens.PAD_X);
			int y = r.y + (r.height - lines.size() * fm.getHeight()) / 2 + fm.getAscent();
			for (String line : lines) {
				g2.drawString(line, r.x + (r.width - fm.stringWidth(line)) / 2, y);
				y += fm.getHeight();
			}
		}
		g2.dispose();
	}

	/** Approved tabs: TAB / TAB_SELECTED (pathfinder__tab-map), Georgia 11, wrapped and centred. */
	private void paintR02(Graphics2D g0, com.feralenterprises.raccoon.ui.r02.R02Look look) {
		Graphics2D g2 = Paints.prepare(g0);
		java.awt.Font f = look.skin.type.font(com.feralenterprises.raccoon.ui.r02.type.TypeRole.TAB);
		g2.setFont(f);
		FontMetrics fm = tabMetrics();
		for (int i = 0; i < options.size(); i++) {
			Rectangle r = cell(i, getWidth());
			boolean on = i == selected;
			java.awt.geom.Rectangle2D box = new java.awt.geom.Rectangle2D.Double(r.x, r.y, r.width, r.height);
			(on ? com.feralenterprises.raccoon.ui.r02.paint.R02Styles.TAB_SELECTED : com.feralenterprises.raccoon.ui.r02.paint.R02Styles.TAB).paint(g2, box, look.skin.images());
			if (!on && i == hover) { g2.setColor(new java.awt.Color(242, 213, 142, 28)); g2.fill(new java.awt.geom.RoundRectangle2D.Double(r.x + 1, r.y + 1, r.width - 2, r.height - 2, 8, 8)); }
			java.util.List<String> lines = TextWrap.wrap(options.get(i), fm, r.width - 8);
			int y = r.y + (r.height - lines.size() * fm.getHeight()) / 2 + fm.getAscent();
			for (String l : lines) {
				g2.setColor(on ? new java.awt.Color(0xffe3a2) : new java.awt.Color(0xeadac0));
				g2.drawString(l, r.x + (r.width - fm.stringWidth(l)) / 2, y);
				y += fm.getHeight();
			}
			if (on && isFocusOwner()) {
				g2.setColor(com.feralenterprises.raccoon.ui.r02.paint.R02Styles.FOCUS);
				g2.setStroke(new BasicStroke(2f));
				g2.draw(new java.awt.geom.RoundRectangle2D.Double(r.x - 1, r.y - 1, r.width + 1, r.height + 1, 12, 12));
				g2.setStroke(new BasicStroke(1f));
			}
		}
		g2.dispose();
	}
}
