package com.feralenterprises.raccoon.playtest.r02.panel.xpstash;

import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.panel.xpstash.XpData.Recipe;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteContext;
import com.feralenterprises.raccoon.ui.component.Card;
import com.feralenterprises.raccoon.ui.component.Expandable;
import com.feralenterprises.raccoon.ui.component.RDropdown;
import com.feralenterprises.raccoon.ui.component.SearchField;
import com.feralenterprises.raccoon.ui.component.SegmentedSelector;
import com.feralenterprises.raccoon.ui.component.TextBlock;
import com.feralenterprises.raccoon.ui.component.Tone;
import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.layout.StackPanel;
import com.feralenterprises.raccoon.ui.layout.TextWrap;
import com.feralenterprises.raccoon.ui.lifecycle.Disposable;
import com.feralenterprises.raccoon.ui.paint.Paints;
import com.feralenterprises.raccoon.ui.theme.FontRole;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.image.BufferedImage;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleRole;
import javax.accessibility.AccessibleState;
import javax.accessibility.AccessibleStateSet;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;

/**
 * R02 XP Stash (frozen {@code #xpstash}): training skill, Calculator / Resources / Options, the XP projection,
 * modifiers and per-resource method choice. Functional build on shared components. All options are page state, reset
 * with the page on a scope change and kept across same-scope revisions. Account XP is shown only from exact-XP evidence;
 * a verified level alone gives the current level but no projection.
 */
final class XpStashPanel extends StackPanel implements Disposable {
	private static final String[][] MODIFIERS_PRAYER = {{"", "None"}, {"demonic", "Demonic Offering"}, {"sinister", "Sinister Offering"},
		{"gilded", "Lit Gilded Altar"}, {"ecto", "Ectofuntus"}, {"wild", "Wilderness altar"}};
	private static final String[][] MODIFIERS_SAILING = {{"", "None"}, {"lure", "Horizon’s Lure"}};
	private static final Map<String, String> GEAR = Map.of("Prayer", "Zealot’s robes", "Firemaking", "Pyromancer outfit",
		"Construction", "Carpenter’s outfit", "Farming", "Farmer’s outfit");
	private static final String[] TABS = {"Calc", "Items", "Options"};

	private final RouteContext context;
	private final UiContext uiContext;
	private final XpData data;
	private final XpEngine engine;
	private final XpEngine.Options o;
	private final Runnable textScaleChanged = this::render;
	private final RDropdown<String> skill;
	private final SegmentedSelector tabs;
	private final SearchField search;
	private final Set<String> openSections = new HashSet<>();
	private int tab;
	private String focusAfter, selectedResource;
	private final Runnable spriteLoaded = () -> SwingUtilities.invokeLater(this::repaint);

	XpStashPanel(RouteContext context, XpData data) {
		super(7);
		this.context = context;
		this.uiContext = context.ui();
		this.data = data;
		this.engine = new XpEngine(data);
		o = new XpEngine.Options(context.snapshot());
		setName("xpstash");
		setOpaque(false);
		setBorder(new EmptyBorder(0, 0, 6, 0));
		skill = new RDropdown<>(uiContext, "Training skill", data.skills, s -> s, s -> {
			o.skill = s;
			selectedResource = null;
			o.search = "";
			o.boost = 0;
			clearSearch();
			render();
		});
		skill.setName("xp-skill");
		skill.restore(o.skill);
		tabs = new SegmentedSelector(uiContext, TABS);
		tabs.setName("xp-tabs");
		tabs.addSelectionListener(i -> { tab = i; render(); });
		search = new SearchField(uiContext, "Find a resource", q -> {
			if (q.equals(o.search)) return;
			o.search = q;
			focusAfter = "xp-search";
			render();
		});
		search.setName("xp-search");
		render();
		context.onSnapshot(s -> render());
		uiContext.addChangeListener(textScaleChanged);
	}

	@Override public void dispose() { uiContext.removeChangeListener(textScaleChanged); }

	private void clearSearch() { if (!search.getText().isEmpty()) search.setText(""); }

	XpEngine.Options options() { return o; }

	XpEngine.Result result() { return engine.calculate(context.snapshot(), o); }

	private void render() {
		removeAll();
		FixtureSnapshot s = context.snapshot();
		XpEngine.Result r = engine.calculate(s, o);
		Card head = new Card(uiContext, "Training skill");
		head.setName("xp-heading");
		head.addAll(skill, tabs);
		add(head);
		if (tab == 2) options(s);
		else {
			if (tab == 0) {
				add(projection(r));
				add(modifiers());
			}
			add(resources(r));
		}
		revalidate();
		repaint();
		if (focusAfter != null) {
			String f = focusAfter;
			focusAfter = null;
			SwingUtilities.invokeLater(() -> {
				JComponent c = find(this, f);
				if (c != null) c.requestFocusInWindow();
			});
		}
	}

	// ------------------------------------------------------------------ sections

	private JComponent projection(XpEngine.Result r) {
		Card c = new Card(uiContext, "XP projection");
		c.setName("xp-projection");
		Integer projected = r.projectedLevel();
		c.addAll(line("Current level", XpEngine.money(r.currentLevel)), line("Account XP", XpEngine.money(r.currentXp)),
			line("Projected level", XpEngine.money(projected)), line("Projected XP", XpEngine.money(r.projectedXp)),
			line("Trainable now", XpEngine.money(r.trainable)), line("Additional potential XP", XpEngine.money(r.potential)));
		if (projected != null && projected < 99)
			c.addAll(line("XP to level " + (projected + 1), XpEngine.money(XpEngine.threshold(projected + 1) - r.projectedXp), "xp-next-level"));
		else if (projected != null) c.addAll(text("xp-next-level", "Projected to reach the level cap."));
		String w = XpEngine.warning(r, o);
		if (w != null) c.addAll(text("xp-warning", w));
		if (o.respect && r.currentLevel == null) c.addAll(text("xp-level-note", "Skill-level evidence unavailable. Methods are listed without a level filter."));
		if (r.cyclic) c.addAll(text("xp-cyclic", "Cyclic outputs excluded from cascading."));
		return c;
	}

	private JComponent modifiers() {
		StackPanel body = new StackPanel(4);
		body.setOpaque(false);
		String[][] mods = o.skill.equals("Prayer") ? MODIFIERS_PRAYER : o.skill.equals("Sailing") ? MODIFIERS_SAILING : null;
		if (mods != null) {
			List<String[]> list = Arrays.asList(mods);
			RDropdown<String[]> d = new RDropdown<>(uiContext, "Method modifier", list, m -> m[1], m -> {
				o.modifiers.put(o.skill, m[0]);
				focusAfter = "xp-modifier";
				render();
			});
			d.setName("xp-modifier");
			String current = o.modifiers.getOrDefault(o.skill, "");
			list.stream().filter(m -> m[0].equals(current)).findFirst().ifPresent(d::restore);
			body.add(text("xp-modifier-label", "Method modifier"));
			body.add(d);
		}
		String gear = GEAR.get(o.skill);
		if (gear != null) {
			body.add(text("xp-gear", gear));
			Set<Integer> pieces = o.pieces.computeIfAbsent(o.skill, k -> new HashSet<>());
			String[] slots = {"Head", "Body", "Legs", "Feet"};
			for (int i = 0; i < 4; i++) {
				final int index = i;
				body.add(check("piece:" + i, slots[i], pieces.contains(i), on -> {
					if (on) pieces.add(index);
					else pieces.remove(index);
				}));
			}
		}
		if (mods == null && gear == null) body.add(text("xp-no-modifier", "No modifier in the supplied calculator for this skill."));
		Expandable e = new Expandable(uiContext, "Modifiers", body);
		e.setName("xp-modifiers");
		e.setExpanded(openSections.contains("modifiers"));
		e.addExpansionListener(x -> { if (x) openSections.add("modifiers"); else openSections.remove("modifiers"); });
		return e;
	}

	private JComponent resources(XpEngine.Result r) {
		Card c = new Card(uiContext, o.catalog ? "Recipe catalog" : "Skill resources");
		c.setName("xp-resources");
		if (tab == 1 || o.catalog || !o.search.isEmpty())
			c.addAll(search, check("catalog", "Browse recipe catalog", o.catalog, on -> o.catalog = on));
		List<XpEngine.Entry> list = engine.visible(r, o);
		if (!list.isEmpty()) {
			XpEngine.Entry selected = list.stream().filter(e -> e.key.equals(selectedResource)).findFirst().orElse(list.get(0));
			c.addAll(resource(selected, r.known));
			ResourceGrid grid = new ResourceGrid();
			for (XpEngine.Entry e : list) grid.add(new ResourceTile(e, e == selected, r.known));
			c.addAll(grid);
		}
		if (list.isEmpty()) c.addAll(text("xp-empty", !o.search.isEmpty() ? "No matching resources."
			: r.known ? "No matching observed resources." : "Resource quantities unavailable."));
		return c;
	}

	/** A conversion step (logs to planks) gives no XP itself; say what it makes instead of "0 XP". */
	private String methodGain(Recipe m) {
		if (m.xp <= 0 && m.outputId != null) return "makes " + data.displayId(m.outputId);
		return XpEngine.money(m.xp) + " XP";
	}

	private JComponent resource(XpEngine.Entry e, boolean known) {
		StackPanel p = new StackPanel(3);
		p.setOpaque(false);
		p.setName("xp-entry-" + e.key);
		p.setBorder(new EmptyBorder(5, 0, 5, 0));
		String qty = known ? XpEngine.money(e.original) + (e.piped > 0 ? " + " + XpEngine.money(e.piped) + " linked" : "") : "Quantity unavailable";
		TextBlock name = new TextBlock(uiContext, data.displayId(e.items.ids[0]), FontRole.BODY, Tone.ACCENT);
		name.setName("xp-entry-name-" + e.key);
		p.add(name);
		p.add(text("xp-entry-qty-" + e.key, qty + (e.items.byDose ? " · doses" : "")));
		p.add(check("ignore:" + e.key, "Ignore", e.ignored, on -> { if (on) o.ignored.add(e.key); else o.ignored.remove(e.key); }));
		if (!e.eligible.isEmpty()) {
			RDropdown<Recipe> method = new RDropdown<>(uiContext, "Method for " + data.displayId(e.items.ids[0]), e.eligible,
				m -> m.name + " · L" + m.level + " · " + methodGain(m), m -> {
					o.choices.put(e.key, m.key);
					focusAfter = "xp-method-" + e.key;
					render();
				});
			method.setName("xp-method-" + e.key);
			if (e.chosen != null) {
				method.restore(e.chosen);
				p.add(text("xp-method-label-" + e.key, method.labelOf(e.chosen)));
			}
			method.setClosedLabel("Change method");
			p.add(method);
		}
		int locked = e.all.size() - e.eligible.size();
		if (locked > 0 && e.chosen != null)
			p.add(text("xp-locked-" + e.key, locked + " method" + (locked == 1 ? "" : "s") + " above your level"));
		if (!o.catalog && !e.ignored) {
			if (e.chosen == null) {
				int level = e.all.stream().mapToInt(m -> m.level).min().orElse(1);
				p.add(text("xp-gate-" + e.key, "Requires level " + level));
			}
			else if (e.chosen.xp <= 0 && e.chosen.outputId != null)
				p.add(text("xp-estimate-" + e.key, "Makes " + data.displayId(e.chosen.outputId) + "; its XP counts when you use those."));
			else p.add(line(e.chosen.rng ? "Expected XP · RNG" : "Estimated XP", known ? XpEngine.money(e.xp) : "Unavailable", "xp-estimate-" + e.key));
		}
		if (o.limit && known && !e.ignored) p.add(line("Actions under current limits", XpEngine.money(e.runs), "xp-runs-" + e.key));
		boolean missing = e.needs.stream().anyMatch(n -> n.available != null && n.wanted > n.available);
		if (!o.secondaries && !e.ignored && missing) p.add(text("xp-missing-" + e.key, "Some required ingredients are unavailable."));
		if (!e.needs.isEmpty() && o.secondaries) {
			StackPanel needs = new StackPanel(2);
			needs.setOpaque(false);
			for (XpEngine.Need n : e.needs) needs.add(line(n.label, XpEngine.money(n.available) + " / " + XpEngine.money(n.wanted), "xp-need-" + e.key + "-" + n.label));
			Expandable x = new Expandable(uiContext, "Secondaries", needs);
			x.setName("xp-secondaries-" + e.key);
			x.setExpanded(openSections.contains("sec:" + e.key));
			x.addExpansionListener(v -> { if (v) openSections.add("sec:" + e.key); else openSections.remove("sec:" + e.key); });
			p.add(x);
		}
		return p;
	}

	private final class ResourceGrid extends JPanel implements HeightForWidth {
		private static final int COLUMNS = 4, GAP = 3;

		ResourceGrid() {
			super(new GridLayout(0, COLUMNS, GAP, GAP));
			setName("xp-resource-grid");
			setOpaque(false);
		}

		@Override public int heightForWidth(int width) {
			int rows = (getComponentCount() + COLUMNS - 1) / COLUMNS;
			int line = uiContext.metrics(FontRole.SMALL).getHeight();
			return rows * (Math.max(29, 2 * line + 4) + line) + Math.max(0, rows - 1) * GAP;
		}

		@Override public Dimension getPreferredSize() { return new Dimension(192, heightForWidth(192)); }
	}

	private final class ResourceTile extends JToggleButton {
		private final String itemName, count;
		private final int itemId, spriteQuantity;
		private final boolean ignored, locked;

		ResourceTile(XpEngine.Entry entry, boolean selected, boolean known) {
			setName("xp-tile-" + entry.key);
			itemId = entry.items.ids[0];
			itemName = data.displayId(itemId);
			long quantity = entry.original + entry.piped;
			spriteQuantity = (int) Math.max(1, Math.min(Integer.MAX_VALUE, quantity));
			count = !known ? "?" : quantity >= 1_000_000 ? (quantity / 1_000_000) + "M"
				: quantity >= 100_000 ? (quantity / 1_000) + "K" : Long.toString(quantity);
			ignored = entry.ignored;
			locked = entry.eligible.isEmpty();
			setSelected(selected);
			setOpaque(false);
			setBorderPainted(false);
			setRolloverEnabled(true);
			setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
			String description = itemName + " · " + (known ? XpEngine.money(quantity) : "quantity unavailable")
				+ (ignored ? " · ignored" : locked ? " · level locked" : "");
			setToolTipText(description);
			getAccessibleContext().setAccessibleName(description);
			addActionListener(ev -> {
				selectedResource = entry.key;
				focusAfter = getName();
				render();
			});
		}

		@Override protected void paintComponent(Graphics graphics) {
			Graphics2D g = Paints.prepare(graphics);
			var palette = uiContext.palette();
			int w = getWidth(), h = getHeight();
			g.setColor(isSelected() ? palette.accentDim : getModel().isRollover() ? palette.panelRaised : palette.trough);
			g.fillRoundRect(0, 0, w, h, 5, 5);
			g.setColor(isFocusOwner() ? palette.focus : isSelected() ? palette.accent : palette.border);
			g.drawRoundRect(0, 0, w - 1, h - 1, 5, 5);
			g.setFont(uiContext.font(FontRole.SMALL));
			FontMetrics fm = g.getFontMetrics();
			int imageHeight = h - fm.getHeight() - 4;
			boolean live = context.snapshot().scope().live();
			BufferedImage image = live ? uiContext.assets().itemIcon(itemId, spriteQuantity, spriteLoaded) : context.assets().item(itemId);
			if (image == null) image = live ? context.assets().item(itemId) : uiContext.assets().itemIcon(itemId, spriteQuantity, spriteLoaded);
			if (image != null) {
				double scale = Math.min(1, Math.min((w - 4.0) / image.getWidth(), imageHeight / (double) image.getHeight()));
				int iw = (int) Math.round(image.getWidth() * scale), ih = (int) Math.round(image.getHeight() * scale);
				if (ignored || locked) g.setComposite(java.awt.AlphaComposite.SrcOver.derive(.55f));
				g.drawImage(image, (w - iw) / 2, 2 + (imageHeight - ih) / 2, iw, ih, null);
				g.setComposite(java.awt.AlphaComposite.SrcOver);
			} else {
				g.setColor(palette.text);
				List<String> lines = TextWrap.wrap(itemName, fm, Math.max(1, w - 4));
				for (int i = 0; i < Math.min(lines.size(), 2); i++) {
					String line = lines.get(i);
					g.drawString(line, Math.max(2, (w - fm.stringWidth(line)) / 2), 2 + fm.getAscent() + i * fm.getHeight());
				}
			}
			g.setColor(ignored || locked ? palette.muted : palette.text);
			String visibleCount = fm.stringWidth(count) > w - 4 && spriteQuantity >= 1000
				? (spriteQuantity / 1000) + "K" : count;
			g.drawString(visibleCount, Math.max(2, (w - fm.stringWidth(visibleCount)) / 2), h - 3 - fm.getDescent());
			g.dispose();
		}
	}

	private void options(FixtureSnapshot s) {
		Card src = new Card(uiContext, "Resource sources");
		src.setName("xp-sources");
		String[][] labels = {{"bank", "Bank"}, {"vault", "Seed vault"}, {"inventory", "Inventory"}, {"bag", "Looting bag"}, {"potions", "Potion storage"}};
		for (String[] l : labels) {
			String key = l[0];
			boolean selected = Boolean.TRUE.equals(o.sources.get(key));
			String label = l[1] + " · " + XpEngine.sourceStatus(s, key);
			// A selected source losing evidence must remain visibly incomplete and removable.
			if (s.scope().live() && !selected && ("vault".equals(key) || "bag".equals(key)) && XpEngine.source(s, key) == null)
				src.addAll(text("xp-unavailable-" + key, label));
			else src.addAll(check("source:" + key, label, selected, on -> o.sources.put(key, on)));
		}
		add(src);
		Card calc = new Card(uiContext, "Calculation");
		calc.setName("xp-calculation");
		calc.addAll(check("cascade", "Include linked output items", o.cascade, on -> o.cascade = on),
			check("respect", "Respect current skill level", o.respect, on -> o.respect = on));
		List<Integer> boosts = new ArrayList<>();
		for (int i = -20; i <= 20; i++) boosts.add(i);
		RDropdown<Integer> boost = new RDropdown<>(uiContext, "Preview boost", boosts, b -> (b > 0 ? "+" : "") + b, b -> {
			o.boost = Math.max(-20, Math.min(20, b));
			focusAfter = "xp-boost";
			render();
		});
		boost.setName("xp-boost");
		boost.restore(o.boost);
		boost.setEnabled(o.respect);
		calc.addAll(text("xp-boost-label", "Preview boost"), boost,
			check("secondaries", "Show required secondaries", o.secondaries, on -> o.secondaries = on),
			check("limit", "Limit by observed secondaries", o.limit, on -> o.limit = on),
			text("xp-limit-note", "Limits require complete evidence for the selected sources. Recipes share available secondaries in catalog order."));
		add(calc);
	}

	// ------------------------------------------------------------------ small components

	private TextBlock text(String name, String t) {
		TextBlock b = new TextBlock(uiContext, t, FontRole.SMALL, Tone.TEXT);
		b.setName(name);
		return b;
	}

	private JComponent line(String label, String value) { return line(label, value, "xp-line-" + label.toLowerCase().replaceAll("[^a-z0-9]+", "-")); }

	private JComponent line(String label, String value, String name) {
		Line l = new Line(label, value);
		l.setName(name);
		return l;
	}

	private JComponent check(String key, String label, boolean checked, Consumer<Boolean> apply) {
		Check c = new Check(label, checked, on -> {
			apply.accept(on);
			focusAfter = "xp-check-" + key;
			render();
		});
		c.setName("xp-check-" + key);
		return c;
	}

	static JComponent find(java.awt.Component c, String name) {
		if (name.equals(c.getName()) && c instanceof JComponent) return (JComponent) c;
		if (c instanceof java.awt.Container) for (java.awt.Component k : ((java.awt.Container) c).getComponents()) {
			JComponent j = find(k, name);
			if (j != null) return j;
		}
		return null;
	}

	/** Label left, bold value right; wraps the label. */
	private final class Line extends JComponent implements HeightForWidth {
		private final String label, value;

		Line(String label, String value) {
			this.label = label;
			this.value = value;
		}

		private int valueW() { return getFontMetrics(uiContext.font(FontRole.VALUE)).stringWidth(value); }

		@Override public int heightForWidth(int width) {
			FontMetrics l = getFontMetrics(uiContext.font(FontRole.SMALL)), v = getFontMetrics(uiContext.font(FontRole.VALUE));
			return 4 + Math.max(TextWrap.wrap(label, l, Math.max(1, width - valueW() - 8)).size() * l.getHeight(), v.getHeight());
		}

		@Override public int minimumContentWidth() { return valueW() + 40; }

		@Override public Dimension getPreferredSize() { return new Dimension(200, heightForWidth(200)); }

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = Paints.prepare(g);
			FontMetrics l = g2.getFontMetrics(uiContext.font(FontRole.SMALL)), v = g2.getFontMetrics(uiContext.font(FontRole.VALUE));
			g2.setFont(uiContext.font(FontRole.SMALL));
			g2.setColor(uiContext.palette().text);
			int y = 2;
			for (String s : TextWrap.wrap(label, l, Math.max(1, getWidth() - valueW() - 8))) { g2.drawString(s, 0, y + l.getAscent()); y += l.getHeight(); }
			g2.setFont(uiContext.font(FontRole.VALUE));
			g2.setColor(uiContext.palette().accent);
			g2.drawString(value, getWidth() - valueW(), 2 + v.getAscent());
			g2.dispose();
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {
				@Override public AccessibleRole getAccessibleRole() { return AccessibleRole.LABEL; }
				@Override public String getAccessibleName() { return label + ": " + value; }
			};
			return accessibleContext;
		}
	}

	/** A themed checkbox: click, Enter or Space toggles; exposes CHECK_BOX with CHECKED state. */
	private final class Check extends JComponent implements HeightForWidth {
		private final String label;
		private boolean checked;

		Check(String label, boolean checked, Consumer<Boolean> onToggle) {
			this.label = label;
			this.checked = checked;
			setFocusable(true);
			setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
			Runnable toggle = () -> { this.checked = !this.checked; onToggle.accept(this.checked); };
			addMouseListener(new MouseAdapter() {
				@Override public void mouseClicked(MouseEvent e) { if (isEnabled()) toggle.run(); }
			});
			addKeyListener(new KeyAdapter() {
				@Override public void keyPressed(KeyEvent e) {
					if (e.getKeyCode() == KeyEvent.VK_SPACE || e.getKeyCode() == KeyEvent.VK_ENTER) { toggle.run(); e.consume(); }
				}
			});
			addFocusListener(new FocusAdapter() {
				@Override public void focusGained(FocusEvent e) { repaint(); }
				@Override public void focusLost(FocusEvent e) { repaint(); }
			});
		}

		boolean checked() { return checked; }

		@Override public int heightForWidth(int width) {
			FontMetrics fm = getFontMetrics(uiContext.font(FontRole.SMALL));
			return Math.max(18, 4 + TextWrap.wrap(label, fm, Math.max(1, width - 20)).size() * fm.getHeight());
		}

		@Override public Dimension getPreferredSize() { return new Dimension(200, heightForWidth(200)); }

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = Paints.prepare(g);
			FontMetrics fm = g2.getFontMetrics(uiContext.font(FontRole.SMALL));
			int box = 12, by = 2 + (fm.getHeight() - box) / 2;
			g2.setColor(new Color(0x1d1a15));
			g2.fillRect(1, by, box, box);
			g2.setColor(uiContext.palette().accent);
			g2.drawRect(1, by, box, box);
			if (checked) {
				g2.setStroke(new BasicStroke(2f));
				g2.drawLine(3, by + 6, 6, by + 9);
				g2.drawLine(6, by + 9, 11, by + 3);
			}
			g2.setFont(uiContext.font(FontRole.SMALL));
			g2.setColor(uiContext.palette().text);
			int y = 2;
			for (String l : TextWrap.wrap(label, fm, Math.max(1, getWidth() - 20))) { g2.drawString(l, 19, y + fm.getAscent()); y += fm.getHeight(); }
			if (isFocusOwner()) {
				g2.setColor(new Color(0xd8bc73));
				g2.setStroke(new BasicStroke(1f));
				g2.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
			}
			g2.dispose();
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {
				@Override public AccessibleRole getAccessibleRole() { return AccessibleRole.CHECK_BOX; }
				@Override public String getAccessibleName() { return label; }
				@Override public AccessibleStateSet getAccessibleStateSet() {
					AccessibleStateSet s = super.getAccessibleStateSet();
					if (checked) s.add(AccessibleState.CHECKED);
					return s;
				}
			};
			return accessibleContext;
		}
	}
}
