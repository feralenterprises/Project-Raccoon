package com.feralenterprises.raccoon.playtest.r02.panel.bank;

import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteContext;
import com.feralenterprises.raccoon.ui.component.Card;
import com.feralenterprises.raccoon.ui.component.Expandable;
import com.feralenterprises.raccoon.ui.component.ItemSlots;
import com.feralenterprises.raccoon.ui.component.RButton;
import com.feralenterprises.raccoon.ui.component.RDropdown;
import com.feralenterprises.raccoon.ui.component.SearchField;
import com.feralenterprises.raccoon.ui.component.SegmentedSelector;
import com.feralenterprises.raccoon.ui.component.TextBlock;
import com.feralenterprises.raccoon.ui.component.Tone;
import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.layout.StackLayout;
import com.feralenterprises.raccoon.ui.layout.StackPanel;
import com.feralenterprises.raccoon.ui.layout.TextWrap;
import com.feralenterprises.raccoon.ui.lifecycle.Disposable;
import com.feralenterprises.raccoon.playtest.r02.fixture.Subscription;
import com.feralenterprises.raccoon.ui.paint.Paints;
import com.feralenterprises.raccoon.ui.theme.FontRole;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.HierarchyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleRole;
import javax.accessibility.AccessibleState;
import javax.accessibility.AccessibleStateSet;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import javax.swing.event.ChangeListener;

/**
 * R02 Bank Memory (frozen {@code #bank}): observation status and estimate, category, search, sort and grid/list
 * controls, the observed items with an expandable item detail, and About bank data. Functional build on shared
 * components; visual polish follows owner playtesting. Filters, sort, mode and selection are page state, reset on a
 * scope change (the page is discarded) and kept across same-scope revisions.
 */
final class BankPanel extends StackPanel implements Disposable {
	static final String ABOUT = "Bank Memory reads only a complete observation of the open in-game bank in this account scope. "
		+ "Closed or partial captures never establish ownership. Quantities are exact item IDs as observed; names and "
		+ "illustrative prices describe those same IDs. No live GE prices or other accounts are used.";

	private final RouteContext context;
	private final UiContext uiContext;
	private final BankInputs in;
	private final Runnable textScaleChanged = this::textScaleChanged;
	private final Runnable spriteLoaded = spriteRepaint(this);
	private final Subscription snapshots;
	private final TextBlock status, observed, note, count, countLabel, value, valueLabel, valueNote, resultCount, qtyLabel, accountNote;
	private final CategoryBar categoryBar;
	private final SearchField search;
	private final RButton clear;
	private final RDropdown<BankModel.Sort> sort;
	private final SegmentedSelector mode;
	private final StackPanel results = new StackPanel(0);
	private final ItemView itemView = new ItemView();
	private BankModel model;
	private FixtureSnapshot lastSnapshot;
	private String category = "All", query = "";
	private BankModel.Sort order = BankModel.Sort.ID;
	private boolean grid = true;
	private Integer selected;

	BankPanel(RouteContext context, BankInputs in) {
		super(7);
		this.context = context;
		this.uiContext = context.ui();
		this.in = in;
		setName("bank");
		setOpaque(false);
		setBorder(new EmptyBorder(0, 0, 6, 0));

		status = text("bank-status", FontRole.TITLE, Tone.ACCENT);
		observed = text("bank-observed", FontRole.SMALL, Tone.MUTED);
		note = text("bank-note", FontRole.SMALL, Tone.TEXT);
		count = text("bank-count", FontRole.VALUE, Tone.ACCENT);
		countLabel = text("bank-count-label", FontRole.SMALL, Tone.MUTED);
		value = text("bank-value", FontRole.VALUE, Tone.ACCENT);
		valueLabel = text("bank-value-label", FontRole.SMALL, Tone.MUTED);
		valueNote = text("bank-value-note", FontRole.SMALL, Tone.MUTED);
		resultCount = text("bank-result-count", FontRole.SMALL, Tone.MUTED);
		qtyLabel = text("bank-qty-label", FontRole.SMALL, Tone.MUTED);
		accountNote = text("bank-account-note", FontRole.SMALL, Tone.MUTED);

		Card head = new Card(uiContext, "Bank observation");
		head.setName("bank-head");
		head.addAll(status, observed, note, new Pair(stack(count, countLabel), stack(value, valueLabel)), valueNote);
		add(head);

		categoryBar = new CategoryBar(c -> { category = c; selected = null; renderRows(); });
		search = new SearchField(uiContext, "Search name or ID…", q -> { query = q; selected = null; renderRows(); });
		search.setName("bank-search");
		clear = new RButton(uiContext, "Clear");
		clear.setName("bank-clear");
		clear.addActionListener(e -> {
			search.setText("");
			category = "All";
			categoryBar.select("All");
			selected = null;
			renderRows();
			search.requestFocusInWindow();
		});
		sort = new RDropdown<>(uiContext, "Sort bank items", Arrays.asList(BankModel.Sort.values()), s -> s.label, s -> { order = s; renderRows(); });
		sort.setName("bank-sort");
		mode = new SegmentedSelector(uiContext, "Grid", "List");
		mode.setName("bank-mode");
		mode.addSelectionListener(i -> { grid = i == 0; renderRows(); });
		Card controls = new Card(uiContext, "Items");
		controls.setName("bank-controls");
		controls.addAll(categoryBar, new Pair(search, clear, 0.72f), new Pair(sort, mode, 0.55f), new Pair(resultCount, qtyLabel, 0.6f), results);
		results.setOpaque(false);
		add(controls);

		add(new Expandable(uiContext, "About bank data", text("bank-about", FontRole.SMALL, Tone.TEXT, ABOUT)));
		add(accountNote);

		lastSnapshot = context.snapshot();
		model = BankModel.of(lastSnapshot, context.registry(), in);
		render();
		snapshots = context.onSnapshot(this::onSnapshot);
		uiContext.addChangeListener(textScaleChanged);
	}

	@Override public void dispose() {
		snapshots.close();
		uiContext.removeChangeListener(textScaleChanged);
		itemView.dispose();
		views.clear();
		lastSnapshot = null;
		model = null;
	}

	private void textScaleChanged() {
		itemView.invalidateMetrics();
		render();
	}

	BankModel model() { return model; }

	private void onSnapshot(FixtureSnapshot s) {
		FixtureSnapshot previous = lastSnapshot;
		lastSnapshot = s;
		if (BankModel.sameInputs(previous, s)) { rebuildsSkipped++; return; }
		BankModel next = BankModel.of(s, context.registry(), in);
		if (next.sameView(model)) { model = next; rebuildsSkipped++; return; }
		model = next;
		render();
	}

	/** Test seams: the grid/list selector and the sort dropdown, as the controls apply them. */
	void selectModeForTest(boolean gridMode) { grid = gridMode; renderRows(); }
	void selectSortForTest(BankModel.Sort s) { order = s; renderRows(); }

	/** Test seam: snapshots whose bank view was unchanged (no component rebuild). */
	int rebuildsSkipped;
	/** Test seam: item-component rebuilds. */
	int rowRebuilds;
	/** Test seam: result views built (filter, sort and item components) and views reused unchanged. */
	int viewBuilds, viewReuses;

	/** Cache filtered data only. The display has one bounded set of live item components. */
	private final Map<String, List<BankModel.Row>> views = new LinkedHashMap<String, List<BankModel.Row>>(16, 0.75f, true) {
		@Override protected boolean removeEldestEntry(Map.Entry<String, List<BankModel.Row>> e) { return size() > 12; }
	};

	private void render() {
		views.clear();
		status.setText(model.statusLabel);
		observed.setText(model.observed);
		note.setText(model.statusNote);
		count.setText(model.countText);
		countLabel.setText(model.countLabel);
		value.setText(model.valueText);
		valueLabel.setText(model.valueLabel);
		valueNote.setText(model.valueNote);
		accountNote.setText(model.accountNote);
		boolean on = model.controlsEnabled();
		for (JComponent c : new JComponent[] {search, clear, sort, mode, categoryBar}) c.setEnabled(on);
		renderRows();
	}

	private void renderRows() {
		rowRebuilds++;
		String key = category + '\u0000' + query + '\u0000' + order;
		List<BankModel.Row> rows = views.get(key);
		if (rows == null) {
			rows = model.rows(category, query, order);
			views.put(key, rows);
			viewBuilds++;
		} else viewReuses++;

		BankModel.Row selection = null;
		if (selected != null) {
			for (BankModel.Row row : rows) if (row.id == selected) { selection = row; break; }
			if (selection == null) selected = null;
		}
		resultCount.setText(model.resultCount(rows.size()));
		qtyLabel.setText(model.quantityLabel);

		JComponent body = itemView;
		String[] msg = model.message(rows.size());
		if (msg != null) {
			itemView.setRows(List.of(), grid);
			body = stack(text("bank-message-title", FontRole.BODY, Tone.ACCENT, msg[0]), text("bank-message", FontRole.SMALL, Tone.TEXT, msg[1]));
			body.setName("bank-message-box");
		} else itemView.setRows(rows, grid);
		if (results.getComponentCount() == 0 || results.getComponent(0) != body) {
			results.removeAll();
			results.add(body);
		} else if (results.getComponentCount() > 1) results.remove(1);
		if (selection != null) results.add(detail(selection));
		results.revalidate();
		results.repaint();
	}

	private JComponent detail(BankModel.Row r) {
		Card c = new Card(uiContext, r.name);
		c.setName("bank-selection");
		String verified = model.current ? "verified" : "last verified";
		c.addAll(text("bank-selection-qty", FontRole.BODY, Tone.ACCENT, "× " + r.exactQuantity() + " · " + verified),
			text("bank-selection-id", FontRole.SMALL, Tone.TEXT, "Item ID: " + r.id),
			text("bank-selection-category", FontRole.SMALL, Tone.TEXT, "Category: " + r.category),
			text("bank-selection-price", FontRole.SMALL, Tone.TEXT, "Est. per item: " + (r.unitPrice == null ? "Unpriced" : BankModel.fmt(r.unitPrice) + " gp")),
			text("bank-selection-stack", FontRole.SMALL, Tone.TEXT, "Est. stack: " + (r.unitPrice == null ? "Unknown" : BankModel.fmt(r.stackValue()) + " gp")),
			text("bank-selection-note", FontRole.SMALL, Tone.MUTED, (model.current ? "Observed in open bank." : "Historical count; current quantity unknown.")
				+ (model.live ? " Price: RuneLite Grand Exchange guide." : " Prices are illustrative fixture values.")));
		return c;
	}

	private void toggle(int id) {
		if (model == null) return;
		selected = selected != null && selected == id ? null : id;
		renderRows();
	}

	// ------------------------------------------------------------------ helpers

	private TextBlock text(String name, FontRole role, Tone tone) { return text(name, role, tone, ""); }

	private TextBlock text(String name, FontRole role, Tone tone, String t) {
		TextBlock b = new TextBlock(uiContext, t, role, tone);
		b.setName(name);
		return b;
	}

	private static StackPanel stack(JComponent... c) {
		StackPanel p = new StackPanel(0);
		p.setOpaque(false);
		for (JComponent x : c) p.add(x);
		return p;
	}

	static JComponent find(java.awt.Component c, String name) {
		if (name.equals(c.getName()) && c instanceof JComponent) return (JComponent) c;
		if (c instanceof java.awt.Container) for (java.awt.Component k : ((java.awt.Container) c).getComponents()) {
			JComponent j = find(k, name);
			if (j != null) return j;
		}
		return null;
	}

	private void activator(JComponent c, Runnable action) {
		c.setFocusable(true);
		c.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		c.addMouseListener(new MouseAdapter() {
			@Override public void mouseClicked(MouseEvent e) { c.requestFocusInWindow(); action.run(); }
		});
		c.addKeyListener(new KeyAdapter() {
			@Override public void keyPressed(KeyEvent e) {
				if (e.getKeyCode() == KeyEvent.VK_ENTER || e.getKeyCode() == KeyEvent.VK_SPACE) { action.run(); e.consume(); }
			}
		});
		c.addFocusListener(new FocusAdapter() {
			@Override public void focusGained(FocusEvent e) {
				c.scrollRectToVisible(new Rectangle(c.getSize()));
				c.repaint();
			}
			@Override public void focusLost(FocusEvent e) { c.repaint(); itemView.scheduleMount(); }
		});
	}

	/**
	 * A live account: RuneLite's own quantity-specific item art, without embedded quantity text. Otherwise, and as fallback, the shared frozen sprite, then the verified lane
	 * sprite for the same exact ID; null shows the ID instead.
	 */
	private BufferedImage sprite(int id, long quantity, boolean repaintOnLoad) {
		if (model == null) return null;
		if (model.live) {
			BufferedImage n = uiContext.assets().itemIcon(id, (int) Math.min(Integer.MAX_VALUE, Math.max(1, quantity)), repaintOnLoad ? spriteLoaded : null);
			if (n != null) return n;
		}
		BufferedImage img = context.assets().item(id);
		return img != null ? img : in.sprite(id);
	}

	/** Pending game-cache loads must not keep an old account page or its rows alive. */
	private static Runnable spriteRepaint(BankPanel page) {
		WeakReference<BankPanel> ref = new WeakReference<>(page);
		return () -> {
			BankPanel bank = ref.get();
			if (bank != null && bank.isShowing()) bank.repaint();
		};
	}

	static Font fittedFont(Graphics2D graphics, Font font, String text, int width) {
		int textWidth = graphics.getFontMetrics(font).stringWidth(text);
		if (textWidth <= width || textWidth == 0) return font;
		float size = Math.max(1f, font.getSize2D() * Math.max(1, width - 1) / textWidth);
		Font fitted = font.deriveFont(size);
		// Platform glyph hinting does not scale linearly, especially at fractional display scales.
		while (size > 1f && graphics.getFontMetrics(fitted).stringWidth(text) > width) {
			size = Math.max(1f, size - 0.5f);
			fitted = font.deriveFont(size);
		}
		return fitted;
	}

	private static void focusRing(Graphics2D g, JComponent c, Color color) {
		if (!c.isFocusOwner()) return;
		g.setColor(color);
		g.setStroke(new BasicStroke(2f));
		g.drawRect(1, 1, c.getWidth() - 3, c.getHeight() - 3);
	}

	private static void contain(Graphics2D g, BufferedImage img, int x, int y, int w, int h) {
		if (img == null) return;
		double s = Math.min(1.0, Math.min(w / (double) img.getWidth(), h / (double) img.getHeight()));
		int dw = (int) Math.round(img.getWidth() * s), dh = (int) Math.round(img.getHeight() * s);
		g.drawImage(img, x + (w - dw) / 2, y + (h - dh) / 2, dw, dh, null);
	}

	private String accessibleQty(BankModel.Row r) {
		if (model == null) return "Bank item unavailable";
		return r.name + ", " + (model.current ? "verified quantity " : "last verified quantity ") + r.exactQuantity()
			+ (sprite(r.id, r.quantity, false) == null ? " (sprite unavailable, item " + r.id + ")" : "");
	}

	// ------------------------------------------------------------------ components

	/** Two components side by side ({@code leftShare} of the width to the first). */
	private final class Pair extends JPanel implements HeightForWidth {
		private final JComponent a, b;
		private final float share;

		Pair(JComponent a, JComponent b) { this(a, b, 0.5f); }

		Pair(JComponent a, JComponent b, float share) {
			super(null);
			this.a = a;
			this.b = b;
			this.share = share;
			setOpaque(false);
			add(a);
			add(b);
		}

		private int split(int w) { return Math.round((w - 6) * share); }

		/** Side by side only when the second fits at its preferred width beside a usable first; otherwise stacked. */
		private boolean stacked(int w) {
			int need = b.getPreferredSize().width;
			return w - split(w) - 6 < need && w - need - 6 < Math.min(a.getPreferredSize().width, 90);
		}

		private int right(int w) { return Math.max(w - split(w) - 6, Math.min(b.getPreferredSize().width, w - 96)); }

		@Override public int heightForWidth(int width) {
			if (stacked(width)) return StackLayout.heightFor(a, width) + 4 + StackLayout.heightFor(b, width);
			int rw = right(width);
			return Math.max(StackLayout.heightFor(a, width - rw - 6), StackLayout.heightFor(b, rw));
		}

		@Override public Dimension getPreferredSize() { return new Dimension(200, heightForWidth(200)); }

		@Override public void doLayout() {
			int w = getWidth();
			if (stacked(w)) {
				int ha = StackLayout.heightFor(a, w);
				a.setBounds(0, 0, w, ha);
				b.setBounds(0, ha + 4, w, StackLayout.heightFor(b, w));
				return;
			}
			int rw = right(w), h = getHeight();
			a.setBounds(0, 0, w - rw - 6, h);
			b.setBounds(w - rw, 0, rw, h);
		}
	}

	/** Frozen category toggles (All, Materials, Gear, Supplies, Other), wrapping as needed; pressed state exposed. */
	private final class CategoryBar extends JPanel implements HeightForWidth {
		private final java.util.function.Consumer<String> onSelect;
		private String current = "All";

		CategoryBar(java.util.function.Consumer<String> onSelect) {
			super(null);
			this.onSelect = onSelect;
			setOpaque(false);
			setName("bank-category");
			for (String c : BankModel.CATEGORIES) {
				RButton b = new RButton(uiContext, c);
				b.setName("bank-category-" + c.toLowerCase());
				b.addActionListener(e -> { select(c); this.onSelect.accept(c); });
				add(b);
			}
			select("All");
		}

		void select(String c) {
			current = c;
			for (java.awt.Component k : getComponents()) {
				RButton b = (RButton) k;
				boolean on = b.getText().equals(c);
				b.setSelected(on);
				b.getAccessibleContext().setAccessibleDescription(on ? "pressed" : null);
			}
			repaint();
		}

		String current() { return current; }

		@Override public void setEnabled(boolean e) {
			super.setEnabled(e);
			for (java.awt.Component k : getComponents()) k.setEnabled(e);
		}

		private int[] widths() {
			int[] w = new int[getComponentCount()];
			for (int i = 0; i < w.length; i++) w[i] = getComponent(i).getPreferredSize().width;
			return w;
		}

		@Override public int heightForWidth(int width) {
			int rowH = getComponent(0).getPreferredSize().height, x = 0, rows = 1;
			for (int w : widths()) {
				if (x > 0 && x + w > width) { rows++; x = 0; }
				x += w + 4;
			}
			return rows * rowH + (rows - 1) * 4;
		}

		@Override public int minimumContentWidth() { return Arrays.stream(widths()).max().orElse(0); }

		@Override public Dimension getPreferredSize() { return new Dimension(200, heightForWidth(200)); }

		@Override public void doLayout() {
			int rowH = getComponent(0).getPreferredSize().height, x = 0, y = 0;
			int[] w = widths();
			for (int i = 0; i < w.length; i++) {
				if (x > 0 && x + w[i] > getWidth()) { y += rowH + 4; x = 0; }
				getComponent(i).setBounds(x, y, Math.min(w[i], getWidth()), rowH);
				x += w[i] + 4;
			}
		}
	}

	/** The outer page scrolls normally. Only the visible rows and a little keyboard overscan have peers. */
	private final class ItemView extends JPanel implements HeightForWidth {
		private static final int TILE_HEIGHT = 52, GRID_GAP = 4, SMALL_VIEW = 48, OVERSCAN_ROWS = 2;
		private final TreeMap<Integer, JComponent> mounted = new TreeMap<>();
		private final ChangeListener viewportChanged = event -> scheduleMount();
		private JViewport viewport;
		private List<BankModel.Row> rows = List.of();
		private boolean gridMode = true, mountQueued, disposed;
		private int measuredAt = -1;
		private int[] listOffsets;

		ItemView() {
			super(null);
			setOpaque(false);
			setName("bank-grid");
			addHierarchyListener(event -> {
				if ((event.getChangeFlags() & HierarchyEvent.PARENT_CHANGED) != 0) bindViewport();
			});
		}

		void setRows(List<BankModel.Row> next, boolean asGrid) {
			if (rows == next && gridMode == asGrid) return;
			rows = next;
			gridMode = asGrid;
			setName(asGrid ? "bank-grid" : "bank-list");
			invalidateMetrics();
			clearMounts();
			// Review fixtures and small filtered views keep the ordinary focus order for every row.
			if (rows.size() <= SMALL_VIEW) mount(0, rows.size());
			else scheduleMount();
			revalidate();
		}

		void invalidateMetrics() { measuredAt = -1; }

		private void bindViewport() {
			JViewport next = disposed ? null : (JViewport) SwingUtilities.getAncestorOfClass(JViewport.class, this);
			if (viewport == next) return;
			if (viewport != null) viewport.removeChangeListener(viewportChanged);
			viewport = next;
			if (viewport != null) {
				viewport.addChangeListener(viewportChanged);
				scheduleMount();
			}
		}

		void scheduleMount() {
			if (mountQueued || disposed || viewport == null) return;
			mountQueued = true;
			SwingUtilities.invokeLater(() -> {
				mountQueued = false;
				if (!disposed && viewport != null) {
					doLayout();
					repaint();
				}
			});
		}

		void dispose() {
			disposed = true;
			bindViewport();
			clearMounts();
			rows = List.of();
			listOffsets = null;
		}

		private void clearMounts() {
			mounted.values().forEach(item -> item.setToolTipText(null));
			removeAll();
			mounted.clear();
		}

		private int columns(int width) { return Math.max(1, Math.min(3, (width + GRID_GAP) / (TILE_HEIGHT))); }

		private int[] offsets(int width) {
			if (measuredAt != width || listOffsets == null) {
				listOffsets = new int[rows.size() + 1];
				FontMetrics body = getFontMetrics(uiContext.font(FontRole.BODY));
				FontMetrics quantity = getFontMetrics(uiContext.font(FontRole.VALUE));
				for (int i = 0; i < rows.size(); i++) {
					BankModel.Row row = rows.get(i);
					listOffsets[i + 1] = listOffsets[i] + listRowHeight(row, width, body, quantity);
				}
				measuredAt = width;
			}
			return listOffsets;
		}

		@Override public int heightForWidth(int width) {
			if (!gridMode) return offsets(width)[rows.size()];
			int columns = columns(width), lines = (rows.size() + columns - 1) / columns;
			return Math.max(0, lines * (TILE_HEIGHT + GRID_GAP) - GRID_GAP);
		}

		@Override public int minimumContentWidth() { return 48; }
		@Override public Dimension getPreferredSize() { return new Dimension(200, heightForWidth(200)); }

		@Override public void doLayout() {
			bindViewport();
			int w = getWidth(), columns = gridMode ? columns(w) : 1;
			int[] heights = gridMode ? null : offsets(w);
			if (rows.size() <= SMALL_VIEW) mount(0, rows.size());
			else if (viewport != null && w > 0 && viewport.getHeight() > 0) {
				Rectangle visible = SwingUtilities.convertRectangle(viewport,
					new Rectangle(0, 0, viewport.getWidth(), viewport.getHeight()), this);
				if (visible.y + visible.height <= 0 || visible.y >= getHeight()) mount(0, 0);
				else {
					int y0 = Math.max(0, visible.y), y1 = Math.min(getHeight() - 1, visible.y + visible.height - 1);
					int first = gridMode ? y0 / (TILE_HEIGHT + GRID_GAP) : rowAt(heights, y0);
					int last = gridMode ? y1 / (TILE_HEIGHT + GRID_GAP) : rowAt(heights, y1);
					mount(Math.max(0, first - OVERSCAN_ROWS) * columns,
						Math.min(rows.size(), (last + OVERSCAN_ROWS + 1) * columns));
				}
			}
			int tileWidth = (w - (columns - 1) * GRID_GAP) / columns;
			mounted.forEach((index, component) -> {
				if (gridMode) component.setBounds((index % columns) * (tileWidth + GRID_GAP),
					(index / columns) * (TILE_HEIGHT + GRID_GAP), tileWidth, TILE_HEIGHT);
				else component.setBounds(0, heights[index], w, heights[index + 1] - heights[index]);
			});
		}

		private int rowAt(int[] offsets, int y) {
			int index = Arrays.binarySearch(offsets, y);
			return index >= 0 ? index : -index - 2;
		}

		private void mount(int first, int end) {
			for (var it = mounted.entrySet().iterator(); it.hasNext();) {
				var entry = it.next();
				if ((entry.getKey() < first || entry.getKey() >= end) && !entry.getValue().isFocusOwner()) {
					JComponent item = entry.getValue();
					item.setToolTipText(null);
					remove(item);
					it.remove();
				}
			}
			for (int i = first; i < end; i++) {
				if (mounted.containsKey(i)) continue;
				JComponent item = gridMode ? new Tile(rows.get(i)) : new ListRow(rows.get(i));
				add(item, mounted.headMap(i).size());
				mounted.put(i, item);
			}
		}
	}

	private final class Tile extends JComponent {
		private final BankModel.Row r;

		Tile(BankModel.Row r) {
			this.r = r;
			setName("bank-item-" + r.id);
			setToolTipText(r.name + " × " + r.exactQuantity());
			activator(this, () -> toggle(r.id));
		}

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = Paints.prepare(g);
			g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
			int w = getWidth(), h = getHeight();
			boolean sel = selected != null && selected == r.id;
			g2.setColor(sel ? new Color(0x3d3322) : new Color(0x1d1a15));
			g2.fillRoundRect(0, 0, w - 1, h - 1, 6, 6);
			g2.setColor(sel ? new Color(0xd3a85a) : new Color(0x6f5b3b));
			g2.drawRoundRect(0, 0, w - 1, h - 1, 6, 6);
			BufferedImage img = sprite(r.id, r.quantity, true);
			if (img != null) contain(g2, img, (w - 36) / 2, 14, 36, 32);
			else {
				g2.setFont(uiContext.font(FontRole.QUANTITY));
				g2.setColor(new Color(0xc1b19a));
				String t = "#" + r.id;
				g2.drawString(t, (w - g2.getFontMetrics().stringWidth(t)) / 2, 36);
			}
			int q = (int) Math.min(Integer.MAX_VALUE, r.quantity);
			String label = ItemSlots.quantityText(q);
			Font font = uiContext.font(FontRole.QUANTITY);
			g2.setFont(fittedFont(g2, font, label, w - 10));
			g2.setColor(Color.BLACK);
			g2.drawString(label, 5, 4 + g2.getFontMetrics().getAscent());
			g2.setColor(ItemSlots.quantityColor(q));
			g2.drawString(label, 4, 3 + g2.getFontMetrics().getAscent());
			focusRing(g2, this, new Color(0xd8bc73));
			g2.dispose();
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {
				@Override public AccessibleRole getAccessibleRole() { return AccessibleRole.TOGGLE_BUTTON; }
				@Override public String getAccessibleName() { return accessibleQty(r); }
				@Override public AccessibleStateSet getAccessibleStateSet() {
					AccessibleStateSet s = super.getAccessibleStateSet();
					s.add(selected != null && selected == r.id ? AccessibleState.EXPANDED : AccessibleState.COLLAPSED);
					return s;
				}
			};
			return accessibleContext;
		}
	}

	private static int listTextWidth(int width) { return Math.max(1, width - 60); }

	private static boolean stackQuantity(String text, int width, FontMetrics quantity) {
		return quantity.stringWidth(text) > listTextWidth(width) / 2;
	}

	private static int listRowHeight(BankModel.Row row, int width, FontMetrics name, FontMetrics quantity) {
		int content = listTextWidth(width);
		String amount = row.exactQuantity();
		boolean stacked = stackQuantity(amount, width, quantity);
		int nameWidth = stacked ? content : content - quantity.stringWidth(amount);
		int height = TextWrap.wrap(row.name, name, nameWidth).size() * name.getHeight();
		if (stacked) height += TextWrap.wrap(amount, quantity, content).size() * quantity.getHeight() + 2;
		return Math.max(34, 8 + height);
	}

	/** List mode: sprite, name and full quantity. */
	private final class ListRow extends JComponent {
		private final BankModel.Row r;

		ListRow(BankModel.Row r) {
			this.r = r;
			setName("bank-item-" + r.id);
			activator(this, () -> toggle(r.id));
		}

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = Paints.prepare(g);
			int w = getWidth(), h = getHeight();
			BufferedImage img = sprite(r.id, r.quantity, true);
			if (img != null) contain(g2, img, 2, (h - 32) / 2, 36, 32);
			Font nameFont = uiContext.font(FontRole.BODY);
			Font quantity = uiContext.font(FontRole.VALUE);
			FontMetrics fm = getFontMetrics(nameFont), qm = getFontMetrics(quantity);
			String amount = r.exactQuantity();
			int content = listTextWidth(w);
			boolean stacked = stackQuantity(amount, w, qm);
			List<String> lines = TextWrap.wrap(r.name, fm, stacked ? content : content - qm.stringWidth(amount));
			List<String> amounts = stacked ? TextWrap.wrap(amount, qm, content) : List.of(amount);
			int extra = stacked ? 2 + amounts.size() * qm.getHeight() : 0;
			int y = (h - lines.size() * fm.getHeight() - extra) / 2;
			g2.setFont(nameFont);
			g2.setColor(new Color(0xf0dfbd));
			for (String line : lines) { g2.drawString(line, 42, y + fm.getAscent()); y += fm.getHeight(); }
			g2.setFont(quantity);
			g2.setColor(new Color(0xf2ce79));
			int amountY = stacked ? y + 2 : (h - qm.getHeight()) / 2;
			for (String line : amounts) {
				g2.drawString(line, w - 14 - qm.stringWidth(line), amountY + qm.getAscent());
				amountY += qm.getHeight();
			}
			g2.setColor(new Color(0xd3b681));
			g2.drawString(selected != null && selected == r.id ? "⌄" : "›", w - 9, (h + g2.getFontMetrics().getAscent()) / 2 - 2);
			g2.setColor(new Color(0x7c, 0x69, 0x43, 0x40));
			g2.fillRect(0, h - 1, w, 1);
			focusRing(g2, this, new Color(0xd8bc73));
			g2.dispose();
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {
				@Override public AccessibleRole getAccessibleRole() { return AccessibleRole.TOGGLE_BUTTON; }
				@Override public String getAccessibleName() { return accessibleQty(r); }
			};
			return accessibleContext;
		}
	}
}
