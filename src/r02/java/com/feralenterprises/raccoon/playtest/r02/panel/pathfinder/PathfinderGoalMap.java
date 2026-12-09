package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;

import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.GoalMapModel.MapNode;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.GoalMapModel.Section;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.GoalMapModel.Status;
import com.feralenterprises.raccoon.ui.layout.TextWrap;
import com.feralenterprises.raccoon.ui.paint.Paints;
import com.feralenterprises.raccoon.ui.theme.FontRole;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RadialGradientPaint;
import java.awt.Stroke;
import java.awt.Window;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.CubicCurve2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;

/**
 * Pathfinder full map: a Slay-the-Spire-style branching progression tree for the chosen goal. The goal sits on top,
 * every prerequisite branches below it, paths split and converge, and every node is clickable. The dock under the map
 * explains the selected node: what it accomplishes, requirements, what the account has, what is missing, alternative
 * ways, what it unlocks and the next action. Wheel zooms around the cursor, drag pans, Fit/Goal/Next jump, Back undoes.
 */
final class PathfinderGoalMap extends JPanel {
	static final Color TERRAIN_TOP = new Color(0x26352e), TERRAIN_BOTTOM = new Color(0x141c18);
	static final Color STONE_TOP = new Color(0x3d3528), STONE_BOTTOM = new Color(0x221e17);
	static final Color EDGE = new Color(0x716044), GOLD = new Color(0xe8bb65), BRONZE = new Color(0xb98a45);
	static final Color INK = new Color(0xf1e0bd), MUTED = new Color(0xb0a48b), DIM = new Color(0x8c836f);
	static final Color GREEN = new Color(0x58a548), GREEN_EDGE = new Color(0x7a9a52), BLUE = new Color(0x6f9fe0);
	static final Color LOCK = new Color(0x77705f), UNKNOWN = new Color(0x8f97a6), HEADER = new Color(0x32291d);

	private final UiContext uiContext;
	private final GoalSession session;
	private final Runnable onSessionChange = this::sessionChanged;
	private final Canvas canvas;
	private final Dock dock;
	/** The map canvas and the numbered journey list share the window; the Journey button switches between them. */
	private final JPanel centerCards = new JPanel(new java.awt.CardLayout());
	private final JourneyView journey;
	private JButton journeyButton;
	private boolean showingJourney;
	private final JLabel goalTitle = new JLabel();
	private final JLabel goalProgress = new JLabel();
	private final JLabel zoomLabel = new JLabel("100%");
	private final JButton hideDoneButton;
	private final JButton backButton;
	private final JLabel location = new JLabel();
	private final JLabel updated = new JLabel();
	private final JPanel nextActions = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
	private final Deque<String> selectionHistory = new ArrayDeque<>();
	private GoalMapModel model;
	private String selected;
	private JFrame dialog;
	private boolean fog = true;
	private boolean exploring;
	private final List<AtlasEdge> atlasEdges = new ArrayList<>();
	private final java.util.Map<String, Integer> proximity = new java.util.HashMap<>();
	private Set<String> activeRoute = java.util.Collections.emptySet();

	private static final Color SAGE = new Color(0xb6e4ae);
	private static final Color TEAL = new Color(0x78ada2);
	private static final Color ARCHIVE = new Color(0xa48e69);
	private static final Color EVIDENCE = new Color(0xd19689);

	private static final class AtlasEdge {
		final MapNode from, to;
		final boolean alternate;
		final CubicCurve2D path;
		AtlasEdge(MapNode from, MapNode to, boolean alternate, CubicCurve2D path) {
			this.from = from; this.to = to; this.alternate = alternate; this.path = path;
		}
	}
	private double scale = 1, tx, ty;
	private boolean fitPending = true;

	PathfinderGoalMap(UiContext ui, GoalSession session) {
		super(new BorderLayout());
		this.uiContext = ui;
		this.session = session;
		this.canvas = new Canvas();
		this.dock = new Dock();
		this.journey = new JourneyView(ui, id -> { showJourney(false); select(id, true); });
		setName("pf-goal-map");
		setBackground(TERRAIN_BOTTOM);

		JPanel header = new JPanel(new BorderLayout(12, 0));
		header.setBackground(HEADER);
		header.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, EDGE),
			BorderFactory.createEmptyBorder(8, 14, 8, 14)));
		JPanel titles = new JPanel(new BorderLayout(0, 2));
		titles.setOpaque(false);
		goalTitle.setName("pf-goal-title");
		goalTitle.setFont(uiContext.font(FontRole.TITLE).deriveFont(Font.BOLD, 17f));
		goalTitle.setForeground(INK);
		goalProgress.setName("pf-goal-progress-text");
		goalProgress.setFont(uiContext.font(FontRole.SMALL).deriveFont(12f));
		goalProgress.setForeground(MUTED);
		titles.add(goalTitle, BorderLayout.NORTH);
		titles.add(goalProgress, BorderLayout.SOUTH);
		header.add(titles, BorderLayout.CENTER);

		JPanel tools = new JPanel(new FlowLayout(FlowLayout.RIGHT, 5, 0));
		tools.setOpaque(false);
		JButton change = control("Change goal ›", "Change goal", null);
		change.setName("pf-change-goal");
		change.addActionListener(e -> showGoalPicker(change));
		tools.add(change);
		backButton = control("Back", "Back", this::back);
		backButton.setName("pf-map-back");
		tools.add(backButton);
		tools.add(control("Fit", "Fit the map to the window (centres on your next step when the map is too large to read whole)", this::fitAll));
		tools.add(control(ui.font(FontRole.BODY).canDisplay('\u2212') ? "−" : "-", "Zoom out", () -> zoomAt(1 / 1.2, null)));
		zoomLabel.setForeground(INK);
		zoomLabel.setFont(uiContext.font(FontRole.SMALL).deriveFont(Font.BOLD, 12f));
		zoomLabel.setName("pf-zoom");
		tools.add(zoomLabel);
		tools.add(control("+", "Zoom in", () -> zoomAt(1.2, null)));
		journeyButton = control("Journey", "Show the whole path as a numbered list", () -> showJourney(!showingJourney));
		journeyButton.setName("pf-journey-toggle");
		tools.add(journeyButton);
		tools.add(control("Goal", "Jump to goal", () -> select(model == null || model.goal() == null ? null : model.goal().id, true)));
		tools.add(control("Back to now", "Return to active progression", this::focusNow));
		JButton fogToggle = control("Fog on", "Toggle atlas fog", null);
		fogToggle.setName("pf-atlas-fog");
		fogToggle.addActionListener(e -> {
			fog = !fog;
			fogToggle.setText(fog ? "Fog on" : "Fog off");
			canvas.repaint();
		});
		tools.add(fogToggle);
		hideDoneButton = control("Hide done", "Hide completed steps", () -> session.setHideDone(!session.hideDone()));
		hideDoneButton.setName("pf-hide-done");
		tools.add(hideDoneButton);
		JPanel commandBar = new JPanel(new BorderLayout());
		commandBar.setOpaque(false);
		nextActions.setOpaque(false);
		commandBar.add(nextActions, BorderLayout.NORTH);
		commandBar.add(tools, BorderLayout.SOUTH);
		header.add(commandBar, BorderLayout.SOUTH);
		location.setForeground(SAGE);
		location.setFont(uiContext.font(FontRole.SMALL).deriveFont(Font.BOLD, 12f));
		titles.add(location, BorderLayout.CENTER);
		updated.setForeground(MUTED);
		updated.setFont(uiContext.font(FontRole.SMALL).deriveFont(11f));
		titles.add(updated, BorderLayout.EAST);
		titles.setBorder(BorderFactory.createEmptyBorder(0, 0, 5, 0));

		JScrollPane dockScroll = new JScrollPane(dock, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
		dockScroll.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, EDGE));
		dockScroll.getViewport().setBackground(HEADER);
		dockScroll.getVerticalScrollBar().setUnitIncrement(18);
		dockScroll.setPreferredSize(new Dimension(800, 148));
		add(header, BorderLayout.NORTH);
		centerCards.add(canvas, "map");
		centerCards.add(journey, "journey");
		add(centerCards, BorderLayout.CENTER);
		add(dockScroll, BorderLayout.SOUTH);
		session.onChange(onSessionChange);
		sessionChanged();
	}

	void dispose() {
		session.removeListener(onSessionChange);
		if (dialog != null) dialog.dispose();
	}

	void showMap(Window owner) {
		if (dialog == null) {
			dialog = new JFrame("Pathfinder Atlas");
			dialog.setAutoRequestFocus(false);
			dialog.setDefaultCloseOperation(JFrame.HIDE_ON_CLOSE);
			dialog.setContentPane(this);
			dialog.setMinimumSize(new Dimension(790, 470));
			dialog.setSize(1180, 820);
			dialog.setLocationRelativeTo(owner);
		}
		dialog.setVisible(true);
		if (fitPending) SwingUtilities.invokeLater(() -> { if (fitPending) focusNow(); });
	}

	// ------------------------------------------------------------------ state

	GoalMapModel model() { return model; }
	String selected() { return selected; }
	double scale() { return scale; }

	private void sessionChanged() {
		String keep = selected;
		GoalMapModel prior = model;
		model = session.model();
		if (prior == model && prior != null) return;
		boolean newGoal = prior == null || model == null || !prior.goalId.equals(model.goalId);
		if (newGoal) { fitPending = true; selectionHistory.clear(); keep = null; }
		rebuildEdges();
		updated.setText(model == null ? "" : "Plan updated " + java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")));
		selected = model != null && keep != null && model.nodes.containsKey(keep) ? keep : null;
		if (selected == null && model != null && model.current() != null) selected = model.current().id;
		if (selected == null && model != null && model.goal() != null) selected = model.goal().id;
		if (model == null) {
			goalTitle.setText("Pathfinder");
			goalProgress.setText(session.loadError() == null ? "" : session.loadError());
		} else {
			goalTitle.setText(model.goalLabel);
			int pct = model.total == 0 ? 0 : (int) Math.round(100.0 * model.done / model.total);
			Object bankNote = model.evidence.get("bankNote");
			goalProgress.setText(model.done + " / " + model.total + " steps complete (" + pct + "%)"
				+ (model.unknown > 0 ? " · " + model.unknown + " need evidence" : "")
				+ " · quests " + (Boolean.TRUE.equals(model.evidence.get("questsComplete")) ? "read" : "not fully read")
				+ " · bank " + (Boolean.TRUE.equals(model.evidence.get("bank")) ? (bankNote == null ? "read" : bankNote) : "not seen"));
		}
		hideDoneButton.setText(session.hideDone() ? "Show done" : "Hide done");
		if (showingJourney) journey.show(model);
		backButton.setEnabled(session.canGoBack() || !selectionHistory.isEmpty());
		refreshFocus();
		refreshActions();
		dock.refresh();
		canvas.revalidate();
		canvas.repaint();
	}

	/** Shows the numbered journey list (true) or the branching map (false). */
	void showJourney(boolean on) {
		showingJourney = on;
		if (on) journey.show(model);
		((java.awt.CardLayout) centerCards.getLayout()).show(centerCards, on ? "journey" : "map");
		if (journeyButton != null) journeyButton.setText(on ? "Map" : "Journey");
		centerCards.revalidate();
		centerCards.repaint();
	}

	boolean showingJourney() { return showingJourney; }

	void select(String id, boolean center) {
		if (model == null || id == null || !model.nodes.containsKey(id)) return;
		if (selected != null && !selected.equals(id)) selectionHistory.push(selected);
		selected = id;
		exploring = false;
		refreshFocus();
		backButton.setEnabled(true);
		if (center) centerOn(model.nodes.get(id));
		dock.refresh();
		canvas.repaint();
	}

	private void back() {
		if (!selectionHistory.isEmpty()) {
			String prev = selectionHistory.pop();
			if (model != null && model.nodes.containsKey(prev)) {
				selected = prev;
				refreshFocus();
				centerOn(model.nodes.get(prev));
				dock.refresh();
				canvas.repaint();
				backButton.setEnabled(session.canGoBack() || !selectionHistory.isEmpty());
				return;
			}
		}
		if (session.canGoBack()) session.back();
	}

	// ------------------------------------------------------------------ view transform

	void focusNow() {
		if (model == null || canvas.getWidth() <= 0) return;
		showJourney(false);
		fitPending = false;
		exploring = false;
		scale = 1;
		MapNode now = model.current() == null ? model.goal() : model.current();
		if (now != null) select(now.id, true);
	}

	private void rebuildEdges() {
		atlasEdges.clear();
		if (model == null) return;
		for (MapNode to : model.nodes.values()) {
			for (String id : model.visibleRequires(to)) {
				MapNode from = model.nodes.get(id);
				if (from == null) continue;
				boolean alternate = to.optional.contains(id)
					|| (!to.requires.contains(id) && to.alternatives.stream().anyMatch(group -> group.contains(id)));
				atlasEdges.add(new AtlasEdge(from, to, alternate, canvas.curve(from, to)));
			}
		}
	}

	private void refreshActions() {
		nextActions.removeAll();
		if (model == null || model.current() == null) return;
		JLabel label = new JLabel("Ready now");
		label.setForeground(SAGE);
		nextActions.add(label);
		Set<String> ids = new java.util.LinkedHashSet<>();
		ids.add(model.current().id);
		ids.addAll(model.nextSteps);
		int shown = 0;
		for (String id : ids) {
			MapNode node = model.nodes.get(id);
			if (node == null || node.status != Status.READY) continue;
			String caption = node.label.length() > 26 ? node.label.substring(0, 25) + "…" : node.label;
			JButton action = control(caption, "Show " + node.label, () -> {
				showJourney(false);
				select(id, true);
			});
			if (shown == 0) action.setForeground(SAGE);
			nextActions.add(action);
			if (++shown == 3) break;
		}
	}

	private void refreshFocus() {
		proximity.clear();
		activeRoute = model == null ? java.util.Collections.emptySet() : model.selectedRoute(selected);
		if (model == null) { location.setText(""); return; }
		MapNode current = model.current();
		MapNode focus = selected == null ? null : model.nodes.get(selected);
		boolean atCurrent = current != null && current == focus;
		location.setText(focus == null ? "Explore requirements" : (atCurrent ? "YOU ARE HERE  ·  " : "EXPLORING  ·  ") + focus.label);
		if (focus == null) return;
		List<String> parents = model.unlocks.getOrDefault(focus.id, java.util.Collections.emptyList());
		if (!parents.isEmpty() && model.nodes.containsKey(parents.get(0))) {
			String leadsTo = "Leads to " + model.nodes.get(parents.get(0)).label;
			location.setToolTipText(leadsTo);
			if (atCurrent) location.setText(location.getText() + "  →  " + model.nodes.get(parents.get(0)).label);
		} else location.setToolTipText(null);
		Deque<String> pending = new ArrayDeque<>();
		proximity.put(focus.id, 0);
		pending.add(focus.id);
		while (!pending.isEmpty()) {
			String id = pending.remove();
			int distance = proximity.get(id);
			if (distance == 3) continue;
			List<String> next = new ArrayList<>(model.visibleRequires(model.nodes.get(id)));
			next.addAll(model.unlocks.getOrDefault(id, java.util.Collections.emptyList()));
			for (String neighbor : next) if (model.nodes.containsKey(neighbor) && !proximity.containsKey(neighbor)) {
				proximity.put(neighbor, distance + 1);
				pending.add(neighbor);
			}
		}
	}

	void fit() {
		if (model == null || canvas.getWidth() <= 0) return;
		fitPending = false;
		double s = Math.min(canvas.getWidth() / model.width, canvas.getHeight() / model.height);
		if (s < 0.45 && selected != null && model.nodes.containsKey(selected)) {
			// Too big to read when fitted: open on the selected step at a readable zoom; Fit again shows everything.
			scale = 0.85;
			MapNode n = model.nodes.get(selected);
			tx = canvas.getWidth() / 2.0 - n.cx() * scale;
			ty = canvas.getHeight() / 2.0 - n.cy() * scale;
			zoomLabel.setText(Math.round(scale * 100) + "%");
			canvas.repaint();
			return;
		}
		scale = Math.max(0.15, Math.min(1.25, s));
		tx = (canvas.getWidth() - model.width * scale) / 2;
		ty = Math.max(0, (canvas.getHeight() - model.height * scale) / 2);
		zoomLabel.setText(Math.round(scale * 100) + "%");
		canvas.repaint();
	}

	/** Fit button: always shows the whole map, however small. */
	/** The smallest zoom Fit uses: below it node labels are unreadable. */
	static final double READABLE = 0.4;

	double zoom() { return scale; }

	void fitAll() {
		if (model == null || canvas.getWidth() <= 0) return;
		fitPending = false;
		double whole = Math.min(1.25, Math.min(canvas.getWidth() / model.width, canvas.getHeight() / model.height));
		if (whole >= READABLE) {
			scale = whole;
			tx = (canvas.getWidth() - model.width * scale) / 2;
			ty = Math.max(0, (canvas.getHeight() - model.height * scale) / 2);
		} else {
			// The whole map would be too small to read: stay readable and show the player's next step (else the goal).
			scale = READABLE;
			MapNode at = model.current() != null ? model.current() : model.goal();
			tx = at == null ? (canvas.getWidth() - model.width * scale) / 2 : canvas.getWidth() / 2.0 - at.cx() * scale;
			ty = at == null ? 0 : canvas.getHeight() / 2.0 - at.cy() * scale;
		}
		zoomLabel.setText(Math.round(scale * 100) + "%");
		canvas.repaint();
	}

	private void zoomAt(double factor, Point at) {
		double next = Math.max(0.2, Math.min(2.5, scale * factor));
		if (next == scale) return;
		Point p = at != null ? at : new Point(canvas.getWidth() / 2, canvas.getHeight() / 2);
		double mx = (p.x - tx) / scale, my = (p.y - ty) / scale;
		scale = next;
		tx = p.x - mx * scale;
		ty = p.y - my * scale;
		zoomLabel.setText(Math.round(scale * 100) + "%");
		canvas.repaint();
	}

	private void centerOn(MapNode n) {
		if (n == null || canvas.getWidth() <= 0) return;
		if (scale < 0.7) scale = 0.9;
		tx = canvas.getWidth() / 2.0 - n.cx() * scale;
		ty = canvas.getHeight() / 2.0 - n.cy() * scale;
		zoomLabel.setText(Math.round(scale * 100) + "%");
	}

	private MapNode hit(Point p) {
		if (model == null) return null;
		double x = (p.x - tx) / scale, y = (p.y - ty) / scale;
		for (MapNode n : model.nodes.values()) if (x >= n.x && x <= n.x + n.w && y >= n.y && y <= n.y + n.h) return n;
		return null;
	}

	// ------------------------------------------------------------------ goal picker

	private void showGoalPicker(JComponent anchor) {
		GoalPicker.show(anchor, session, () -> { selectionHistory.clear(); fitPending = true; SwingUtilities.invokeLater(this::focusNow); });
	}

	List<GoalPicker.Choice> goalChoices() { return GoalPicker.choices(session); }

	// ------------------------------------------------------------------ painting helpers

	private JButton control(String label, String accessible, Runnable action) {
		JButton b = new JButton(label) {
			@Override protected void paintComponent(Graphics g) {
				Graphics2D g2 = Paints.prepare(g);
				Color edge = hasFocus() ? GOLD : EDGE;
				Color fill = !isEnabled() ? new Color(0x2f2920) : getModel().isRollover() ? new Color(0x5b462b) : new Color(0x443625);
				g2.setPaint(new GradientPaint(0, 0, fill, 0, getHeight(), new Color(0x2c261d)));
				g2.fillRoundRect(1, 1, getWidth() - 2, getHeight() - 2, 9, 9);
				g2.setColor(edge);
				g2.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 9, 9);
				g2.setFont(getFont());
				g2.setColor(isEnabled() ? INK : DIM);
				FontMetrics fm = g2.getFontMetrics();
				g2.drawString(getText(), (getWidth() - fm.stringWidth(getText())) / 2, (getHeight() - fm.getHeight()) / 2 + fm.getAscent());
				g2.dispose();
			}
		};
		b.setOpaque(false);
		b.setContentAreaFilled(false);
		b.setBorderPainted(false);
		b.setFocusPainted(false);
		b.setRolloverEnabled(true);
		b.setFont(uiContext.font(FontRole.BODY).deriveFont(Font.BOLD, 12f));
		int w = b.getFontMetrics(b.getFont()).stringWidth(label);
		b.setPreferredSize(new Dimension(Math.max(32, w + 20), 28));
		b.getAccessibleContext().setAccessibleName(accessible);
		if (action != null) b.addActionListener(e -> action.run());
		return b;
	}

	/** Owner directive palette: gold = completed, illuminated cream = relevant now, gray = locked, blue-gray = unknown. */
	static final Color LIT = new Color(0xfff1cf);

	static Color statusColor(Status s) {
		switch (s) {
			case DONE: return ARCHIVE;
			case READY: return TEAL;
			case INFO: return BLUE;
			case BLOCKED: return LOCK;
			default: return UNKNOWN;
		}
	}

	/** Status medallion: green check, gold ring, gray lock or a question mark. Shape differs per state, not just hue. */
	static void medallion(Graphics2D g, Status s, double cx, double cy, double r) {
		Stroke old = g.getStroke();
		g.setColor(new Color(0x1b1812));
		g.fill(new java.awt.geom.Ellipse2D.Double(cx - r - 2, cy - r - 2, 2 * r + 4, 2 * r + 4));
		switch (s) {
			case DONE: {
				g.setPaint(new RadialGradientPaint(new Point2D.Double(cx - r / 3, cy - r / 3), (float) (r * 1.6),
					new float[]{0f, 1f}, new Color[]{new Color(0xffe3a1), new Color(0x8a6428)}));
				g.fill(new java.awt.geom.Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
				g.setColor(new Color(0x3a2a10));
				g.setStroke(new BasicStroke((float) (r / 3.2), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
				GeneralPath p = new GeneralPath();
				p.moveTo(cx - r * 0.45, cy + r * 0.02);
				p.lineTo(cx - r * 0.1, cy + r * 0.38);
				p.lineTo(cx + r * 0.5, cy - r * 0.35);
				g.draw(p);
				break;
			}
			case READY: {
				g.setColor(new Color(0x263d34));
				g.fill(new java.awt.geom.Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
				g.setColor(TEAL);
				g.setStroke(new BasicStroke((float) (r / 3.5)));
				g.draw(new java.awt.geom.Ellipse2D.Double(cx - r * 0.78, cy - r * 0.78, r * 1.56, r * 1.56));
				g.fill(new java.awt.geom.Ellipse2D.Double(cx - r * 0.28, cy - r * 0.28, r * 0.56, r * 0.56));
				break;
			}
			case BLOCKED: {
				g.setColor(new Color(0x3a372f));
				g.fill(new java.awt.geom.Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
				g.setColor(new Color(0xa49d8a));
				g.setStroke(new BasicStroke((float) (r / 5)));
				g.draw(new java.awt.geom.Arc2D.Double(cx - r * 0.32, cy - r * 0.62, r * 0.64, r * 0.7, 0, 180, java.awt.geom.Arc2D.OPEN));
				g.fill(new RoundRectangle2D.Double(cx - r * 0.45, cy - r * 0.22, r * 0.9, r * 0.75, r * 0.2, r * 0.2));
				break;
			}
			default: {
				g.setColor(new Color(0x2e3340));
				g.fill(new java.awt.geom.Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
				g.setColor(new Color(0xd6dbe6));
				Font f = new Font(Font.SANS_SERIF, Font.BOLD, (int) Math.max(8, r * 1.3));
				g.setFont(f);
				FontMetrics fm = g.getFontMetrics();
				g.drawString("?", (float) (cx - fm.stringWidth("?") / 2.0), (float) (cy + fm.getAscent() / 2.0 - 1));
			}
		}
		g.setColor(s == Status.READY ? TEAL : s == Status.DONE ? ARCHIVE : EDGE);
		g.setStroke(new BasicStroke(1.2f));
		g.draw(new java.awt.geom.Ellipse2D.Double(cx - r - 1, cy - r - 1, 2 * r + 2, 2 * r + 2));
		g.setStroke(old);
	}

	/** Small glyph for the node kind, drawn in the plaque's corner. */
	static String kindGlyph(String kind) {
		switch (kind) {
			case "QUEST": return "Quest";
			case "MINIQUEST": return "Mini";
			case "QUEST_START": return "Start";
			case "SKILL": return "Skill";
			case "QUEST_POINTS": return "QP";
			case "COMBAT": return "Combat";
			case "ITEM": return "Item";
			case "CHECK": return "Check";
			case "CHOICE": return "Choice";
			case "SKILLS": return "Skills";
			case "ITEMS": return "Items";
			case "DIARY_TASK": return "Task";
			case "DIARY_TIER": return "Diary";
			default: return "";
		}
	}

	// ------------------------------------------------------------------ the map

	final class Canvas extends JPanel {
		private Point drag, pressAt;

		Canvas() {
			super(null);
			setName("pf-goal-canvas");
			setFocusable(true);
			setOpaque(true);
			setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
			getAccessibleContext().setAccessibleName("Pathfinder progression map");
			MouseAdapter m = new MouseAdapter() {
				@Override public void mousePressed(MouseEvent e) { requestFocusInWindow(); drag = e.getPoint(); pressAt = e.getPoint(); }
				@Override public void mouseDragged(MouseEvent e) {
					if (drag == null) return;
					exploring = true;
					tx += e.getX() - drag.x;
					ty += e.getY() - drag.y;
					drag = e.getPoint();
					repaint();
				}
				@Override public void mouseReleased(MouseEvent e) {
					if (pressAt != null && pressAt.distance(e.getPoint()) < 4) {
						MapNode n = hit(e.getPoint());
						if (n != null) {
							if (e.getClickCount() >= 2 && GoalMapModel.isGroup(n)) session.toggleGroup(n.id);
							else select(n.id, false);
						}
					}
					drag = null;
					pressAt = null;
				}
				@Override public void mouseWheelMoved(MouseWheelEvent e) {
					double amount = e.getPreciseWheelRotation();
					if (e.isControlDown()) zoomAt(Math.pow(1.12, -amount), e.getPoint());
					else {
						exploring = true;
						if (e.isShiftDown()) tx -= amount * 52;
						else ty -= amount * 52;
						repaint();
					}
					e.consume();
				}
			};
			addMouseListener(m);
			addMouseMotionListener(m);
			addMouseWheelListener(m);
			addKeyListener(new KeyAdapter() {
				@Override public void keyPressed(KeyEvent e) {
					switch (e.getKeyCode()) {
						case KeyEvent.VK_LEFT: step(-1, 0); break;
						case KeyEvent.VK_RIGHT: step(1, 0); break;
						case KeyEvent.VK_UP: step(0, -1); break;
						case KeyEvent.VK_DOWN: step(0, 1); break;
						case KeyEvent.VK_PLUS: case KeyEvent.VK_EQUALS: case KeyEvent.VK_ADD: zoomAt(1.2, null); break;
						case KeyEvent.VK_MINUS: case KeyEvent.VK_SUBTRACT: zoomAt(1 / 1.2, null); break;
						case KeyEvent.VK_0: case KeyEvent.VK_F: fit(); break;
						case KeyEvent.VK_HOME: focusNow(); break;
						case KeyEvent.VK_BACK_SPACE: back(); break;
						default: return;
					}
					e.consume();
				}
			});
		}

		/** Arrow keys step to the nearest node in that direction. */
		private void step(int dx, int dy) {
			if (model == null) return;
			MapNode from = selected == null ? model.goal() : model.nodes.get(selected);
			if (from == null) return;
			MapNode best = null;
			double bestScore = Double.MAX_VALUE;
			for (MapNode n : model.nodes.values()) {
				double ddx = n.cx() - from.cx(), ddy = n.cy() - from.cy();
				if (n == from || (dx != 0 && Math.signum(ddx) != dx) || (dy != 0 && Math.signum(ddy) != dy)) continue;
				if (dx != 0 && Math.abs(ddy) > 10) continue;
				double score = dx != 0 ? Math.abs(ddx) : Math.abs(ddy) * 4 + Math.abs(ddx);
				if (score < bestScore) { bestScore = score; best = n; }
			}
			if (best != null) select(best.id, true);
		}

		@Override public Dimension getPreferredSize() { return new Dimension(900, 520); }

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = Paints.prepare(g);
			g2.setPaint(new GradientPaint(0, 0, TERRAIN_TOP, 0, getHeight(), TERRAIN_BOTTOM));
			g2.fillRect(0, 0, getWidth(), getHeight());
			if (model == null) { g2.dispose(); return; }
			if (fitPending) {
				// Apply the initial camera without invalidating Swing from inside this paint.
				fitPending = false;
				MapNode now = model.current() == null ? model.goal() : model.current();
				scale = 1;
				if (now != null) centerOn(now);
			}
			AffineTransform saved = g2.getTransform();
			g2.translate(tx, ty);
			g2.scale(scale, scale);
			java.awt.geom.Rectangle2D viewport = new java.awt.geom.Rectangle2D.Double(
				-tx / scale, -ty / scale, getWidth() / scale, getHeight() / scale);
			List<MapNode> inView = new ArrayList<>();
			java.awt.geom.Path2D edgeMask = new java.awt.geom.Path2D.Double(java.awt.geom.Path2D.WIND_EVEN_ODD);
			edgeMask.append(viewport, false);
			for (MapNode node : model.nodes.values()) {
				if (!viewport.intersects(node.x - 16, node.y - 31, node.w + 32, node.h + 47)) continue;
				inView.add(node);
				if (fog && visibility(node) < .27f) continue;
				java.awt.geom.Rectangle2D plaque = viewport.createIntersection(
					new java.awt.geom.Rectangle2D.Double(node.x, node.y, node.w, node.h));
				if (!plaque.isEmpty()) edgeMask.append(plaque, false);
			}
			java.awt.Shape priorClip = g2.getClip();
			g2.clip(edgeMask);
			paintEdges(g2, viewport);
			g2.setClip(priorClip);
			for (MapNode node : inView) paintNode(g2, node);
			g2.setTransform(saved);
			paintLegend(g2);
			g2.dispose();
		}

		private float visibility(MapNode node) {
			if (!fog) return 1;
			int distance = proximity.getOrDefault(node.id, 4);
			if (distance == 0) return 1;
			double x = (node.cx() * scale + tx - getWidth() / 2.0) / Math.max(1, getWidth() / 2.0);
			double y = (node.cy() * scale + ty - getHeight() / 2.0) / Math.max(1, getHeight() / 2.0);
			float lamp = (float) Math.max(0, 1 - Math.hypot(x, y));
			float nearby = distance == 1 ? .90f : distance == 2 ? .49f : distance == 3 ? .25f : .07f;
			return exploring ? Math.max(nearby, lamp * (node.actionable ? .92f : .70f)) : nearby;
		}

		private void paintEdges(Graphics2D g2, java.awt.geom.Rectangle2D viewport) {
			for (boolean trace : new boolean[]{false, true}) for (AtlasEdge edge : atlasEdges) {
				boolean selectedEdge = activeRoute.contains(edge.from.id + ">" + edge.to.id);
				if (selectedEdge != trace || !viewport.intersects(edge.path.getBounds2D().getX() - 3,
						edge.path.getBounds2D().getY() - 3, edge.path.getBounds2D().getWidth() + 6,
						edge.path.getBounds2D().getHeight() + 6)) continue;
				float light = Math.min(visibility(edge.from), visibility(edge.to));
				if (fog && light < (trace ? .21f : .42f)) continue;
				g2.setStroke(edge.alternate ? new BasicStroke(trace ? 2.2f : 1.3f, BasicStroke.CAP_ROUND,
					BasicStroke.JOIN_ROUND, 1f, new float[]{5f, 5f}, 0f) : new BasicStroke(trace ? 2.6f : 1.25f));
				Color color = trace ? SAGE : edge.alternate ? TEAL : edge.from.status == Status.DONE ? ARCHIVE : LOCK;
				g2.setColor(Paints.alpha(color, Math.round(light * (trace ? 247 : 180))));
				g2.draw(edge.path);
			}
		}

		/** Item art for item and recommendation nodes, skill icons for skill nodes; null when unavailable. */
		private java.awt.image.BufferedImage itemIcon(MapNode n) {
			if ("SKILL".equals(n.kind)) return skillIcon(String.valueOf(n.detail.get("skill")));
			if (!"ITEM".equals(n.kind) && !"RECOMMENDATION".equals(n.kind)) return null;
			Object ids = n.detail.get("itemIds");
			if (!(ids instanceof List) || ((List<?>) ids).isEmpty()) return null;
			int id = ((Number) ((List<?>) ids).get(0)).intValue();
			Object q = n.detail.get("quantity");
			int qty = q instanceof Number ? (int) Math.max(1, Math.min(Integer.MAX_VALUE, ((Number) q).longValue())) : 1;
			try {
				return uiContext.assets().itemIcon(id, qty, this::repaint);
			} catch (RuntimeException e) {
				return null;
			}
		}

		/**
		 * Authentic skill icon from the shared sprite catalogue, looked up by name ({@code SKILL_<SKILL>}) so the map draws
		 * it as soon as the catalogue owner adds the entry, and draws the plain medallion until then. Nothing is bundled.
		 */
		private java.awt.image.BufferedImage skillIcon(String skill) {
			try {
				com.feralenterprises.raccoon.ui.asset.NativeSprite s = com.feralenterprises.raccoon.ui.asset.NativeSprite.valueOf("SKILL_" + skill);
				return uiContext.assets().nativeSprite(s, this::repaint);
			} catch (RuntimeException e) {
				return null;
			}
		}

		private CubicCurve2D curve(MapNode from, MapNode to) {
			double sx = from.cx(), sy = from.y, ex = to.cx(), ey = to.y + to.h, mid = (sy + ey) / 2;
			return new CubicCurve2D.Double(sx, sy, sx, mid, ex, mid, ex, ey);
		}

		private void paintNode(Graphics2D g2, MapNode n) {
			// No longer needed: faded into the background but kept and explorable (owner directive, the living map).
			java.awt.Composite oldComposite = g2.getComposite();
			float light = visibility(n);
			if (fog && light < .27f) {
				g2.setColor(Paints.alpha(LOCK, 105));
				g2.fill(new java.awt.geom.Ellipse2D.Double(n.cx() - 3, n.cy() - 3, 6, 6));
				return;
			}
			if ("UNNECESSARY".equals(n.relevance) && !n.id.equals(selected)) light *= .55f;
			if (light < 1) g2.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, light));
			try {
				paintNodeBody(g2, n);
			} finally {
				g2.setComposite(oldComposite);
			}
		}

		private void paintNodeBody(Graphics2D g2, MapNode n) {
			boolean sel = n.id.equals(selected);
			boolean current = model.current() != null && model.current().id.equals(n.id);
			Color border = current ? SAGE : sel ? INK : n.status == Status.DONE ? ARCHIVE
				: n.status == Status.READY ? TEAL : n.status == Status.UNKNOWN ? EVIDENCE : new Color(0x77817f);
			if (n.actionable && !sel) {
				g2.setColor(Paints.alpha(TEAL, 28));
				g2.fill(new RoundRectangle2D.Double(n.x - 5, n.y - 5, n.w + 10, n.h + 10, 16, 16));
			}
			if (sel || current) {
				g2.setColor(Paints.alpha(current ? SAGE : INK, current ? 60 : 36));
				g2.fill(new RoundRectangle2D.Double(n.x - 6, n.y - 6, n.w + 12, n.h + 12, 18, 18));
			}
			if ("CHOICE".equals(n.kind)) {
				GeneralPath d = new GeneralPath();
				d.moveTo(n.cx(), n.y);
				d.lineTo(n.x + n.w, n.cy());
				d.lineTo(n.cx(), n.y + n.h);
				d.lineTo(n.x, n.cy());
				d.closePath();
				g2.setPaint(new GradientPaint(0, (float) n.y, new Color(0x2b3550), 0, (float) (n.y + n.h), new Color(0x171c2a)));
				g2.fill(d);
				g2.setColor(sel ? GOLD : BLUE);
				g2.setStroke(new BasicStroke(1.6f));
				g2.draw(d);
				g2.setFont(uiContext.font(FontRole.SMALL).deriveFont(Font.BOLD, 10.5f));
				g2.setColor(new Color(0xd5e3fb));
				FontMetrics fm = g2.getFontMetrics();
				String t = n.label.length() > 16 ? n.label.substring(0, 15) + "…" : n.label;
				g2.drawString(t, (float) (n.cx() - fm.stringWidth(t) / 2.0), (float) (n.cy() + fm.getAscent() / 2.0 - 2));
				return;
			}
			RoundRectangle2D plaque = new RoundRectangle2D.Double(n.x, n.y, n.w, n.h, 12, 12);
			Color top = n.status == Status.DONE ? new Color(0x403829) : n.status == Status.READY ? new Color(0x28443a) : STONE_TOP;
			if (n.status == Status.BLOCKED) top = new Color(0x303936);
			g2.setPaint(new GradientPaint(0, (float) n.y, top, 0, (float) (n.y + n.h), STONE_BOTTOM));
			g2.fill(plaque);
			g2.setStroke(new BasicStroke(n.big() ? 2.6f : sel ? 2.2f : 1.5f));
			g2.setColor(border);
			g2.draw(plaque);
			if (n.big()) {
				g2.setColor(Paints.alpha(GOLD, 160));
				g2.setStroke(new BasicStroke(1f));
				g2.draw(new RoundRectangle2D.Double(n.x + 4, n.y + 4, n.w - 8, n.h - 8, 9, 9));
				// crest above the goal
				GeneralPath star = new GeneralPath();
				double cx = n.cx(), cy = n.y - 12, r1 = 13, r2 = 5.5;
				for (int i = 0; i < 8; i++) {
					double a = Math.PI / 2 + i * Math.PI / 4;
					double r = i % 2 == 0 ? r1 : r2;
					if (i == 0) star.moveTo(cx + r * Math.cos(a), cy - r * Math.sin(a));
					else star.lineTo(cx + r * Math.cos(a), cy - r * Math.sin(a));
				}
				star.closePath();
				g2.setPaint(new GradientPaint(0, (float) (cy - r1), new Color(0xffe39a), 0, (float) (cy + r1), new Color(0xb07a2e)));
				g2.fill(star);
			}
			double r = n.big() ? 15 : 12;
			medallion(g2, n.status, n.x + 8 + r, n.cy(), r);
			java.awt.image.BufferedImage icon = itemIcon(n);
			if (icon != null) {
				// Authentic item art from the client (RuneLite's item manager via the asset provider); nothing is bundled.
				double cx = n.x + 8 + r, cy = n.cy(), s = 2 * r + 4;
				g2.setColor(new Color(0x1b1812));
				g2.fill(new java.awt.geom.Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
				double k = Math.min(s / icon.getWidth(), s / icon.getHeight());
				g2.drawImage(icon, (int) Math.round(cx - icon.getWidth() * k / 2), (int) Math.round(cy - icon.getHeight() * k / 2),
					(int) Math.round(icon.getWidth() * k), (int) Math.round(icon.getHeight() * k), null);
				double pr = Math.max(4, r * 0.38);
				g2.setColor(statusColor(n.status));
				g2.fill(new java.awt.geom.Ellipse2D.Double(cx + r - pr * 1.4, cy + r - pr * 1.4, pr * 2, pr * 2));
			}
			double left = n.x + 16 + 2 * r;
			double textW = n.x + n.w - 8 - left;
			Font titleFont = uiContext.font(FontRole.BODY).deriveFont(Font.BOLD, n.big() ? 15f : 12.5f);
			Font subFont = uiContext.font(FontRole.SMALL).deriveFont(10.5f);
			g2.setFont(titleFont);
			FontMetrics fm = g2.getFontMetrics();
			List<String> lines = TextWrap.wrap(n.label, fm, (int) textW);
			if (lines.size() > 2) {
				String second = lines.get(1);
				while (second.length() > 1 && fm.stringWidth(second + "…") > textW) second = second.substring(0, second.length() - 1);
				lines = new ArrayList<>(lines.subList(0, 1));
				lines.add(second + "…");
			}
			g2.setFont(subFont);
			FontMetrics sm = g2.getFontMetrics();
			String sub = n.sub == null ? n.status.label : n.sub;
			while (sub.length() > 1 && sm.stringWidth(sub) > textW) sub = sub.substring(0, sub.length() - 2) + "…";
			double blockH = lines.size() * fm.getHeight() + sm.getHeight();
			double y = n.cy() - blockH / 2;
			g2.setFont(titleFont);
			g2.setColor(n.status == Status.BLOCKED ? new Color(0xcfc4ad) : INK);
			for (String line : lines) {
				g2.drawString(line, (float) left, (float) (y + fm.getAscent()));
				y += fm.getHeight();
			}
			g2.setFont(subFont);
			g2.setColor(n.status == Status.BLOCKED ? DIM : statusColor(n.status).brighter());
			g2.drawString(sub, (float) left, (float) (y + sm.getAscent()));
			String glyph = kindGlyph(n.kind);
			if (!glyph.isEmpty() && !n.big()) {
				g2.setFont(uiContext.font(FontRole.SMALL).deriveFont(Font.BOLD, 8.5f));
				FontMetrics gm = g2.getFontMetrics();
				g2.setColor(Paints.alpha(MUTED, 170));
				g2.drawString(glyph.toUpperCase(Locale.ROOT), (float) (n.x + n.w - 6 - gm.stringWidth(glyph.toUpperCase(Locale.ROOT))), (float) (n.y + 3 + gm.getAscent()));
			}
		}

		private void paintLegend(Graphics2D g2) {
			String text = "Drag to pan   ·   Scroll to explore   ·   Ctrl + scroll to zoom";
			g2.setFont(uiContext.font(FontRole.SMALL).deriveFont(11f));
			int w = g2.getFontMetrics().stringWidth(text) + 20, y = getHeight() - 32;
			g2.setColor(Paints.alpha(TERRAIN_BOTTOM, 222));
			g2.fillRoundRect(12, y, w, 22, 6, 6);
			g2.setColor(MUTED);
			g2.drawString(text, 22, y + 15);
		}

	}

	private boolean settable(MapNode n) {
		return ("QUEST".equals(n.kind) || "MINIQUEST".equals(n.kind) || "DIARY_TIER".equals(n.kind)) && !n.id.equals(model.goalId);
	}

	private void setGoalFrom(MapNode n) {
		String id = n.detail.get("questId") != null ? (String) n.detail.get("questId") : (String) n.detail.get("diaryId");
		if (id == null) return;
		selectionHistory.clear();
		session.setGoal(id);
	}

	// ------------------------------------------------------------------ the dock

	final class Dock extends JPanel {
		private final JButton setGoal;
		private final JButton focus;
		private final JButton expand;
		private List<Section> sections = new ArrayList<>();
		private MapNode node;
		private String action = "";

		Dock() {
			super(null);
			setName("pf-goal-dock");
			setBackground(HEADER);
			setOpaque(true);
			setGoal = control("Set as goal", "Set this step as the goal", () -> { if (node != null && settable(node)) setGoalFrom(node); });
			setGoal.setName("pf-dock-set-goal");
			focus = control("Center", "Center this step on the map", () -> { if (node != null) { centerOn(node); canvas.repaint(); } });
			expand = control("Show skills on map", "Show or hide these requirements on the map", () -> { if (node != null && GoalMapModel.isGroup(node)) session.toggleGroup(node.id); });
			expand.setName("pf-dock-expand");
			add(expand);
			add(setGoal);
			add(focus);
		}

		void refresh() {
			node = model == null || selected == null ? null : model.nodes.get(selected);
			sections = node == null ? new ArrayList<>() : model.sections(node);
			action = node == null ? "" : model.nextAction(node);
			setGoal.setVisible(node != null && settable(node));
			expand.setVisible(node != null && GoalMapModel.isGroup(node));
			if (node != null && GoalMapModel.isGroup(node)) {
				String what = "ITEMS".equals(node.kind) ? "items" : "skills";
				expand.setText(session.isExpanded(node.id) ? "Hide " + what + " on map" : "Show " + what + " on map");
				expand.setPreferredSize(new Dimension(expand.getFontMetrics(expand.getFont()).stringWidth(expand.getText()) + 22, 28));
			}
			focus.setVisible(node != null);
			getAccessibleContext().setAccessibleName(node == null ? "No step selected" : node.label + ", " + node.status.label + ". " + action);
			revalidate();
			repaint();
		}

		String text() {
			if (node == null) return "";
			StringBuilder b = new StringBuilder(node.label).append('\n').append(model.kindLabel(node)).append(" · ").append(node.status.label)
				.append('\n').append(model.accomplishes(node)).append('\n').append("Next: ").append(action);
			for (Section s : sections) {
				b.append('\n').append(s.title);
				for (String l : s.lines) b.append('\n').append(l);
			}
			return b.toString();
		}

		private int columns() { return getWidth() >= 900 ? 3 : getWidth() >= 560 ? 2 : 1; }

		@Override public Dimension getPreferredSize() {
			int w = getParent() == null ? 800 : Math.max(300, getParent().getWidth());
			return new Dimension(w, Math.max(200, layoutHeight(w, null)));
		}

		@Override public void doLayout() {
			Dimension a = setGoal.getPreferredSize(), b = focus.getPreferredSize(), c = expand.getPreferredSize();
			int x = getWidth() - 14 - b.width;
			focus.setBounds(x, 12, b.width, b.height);
			x -= 6;
			if (setGoal.isVisible()) { x -= a.width; setGoal.setBounds(x, 12, a.width, a.height); x -= 6; }
			if (expand.isVisible()) { x -= c.width; expand.setBounds(x, 12, c.width, c.height); }
		}

		@Override protected void paintComponent(Graphics g) {
			super.paintComponent(g);
			Graphics2D g2 = Paints.prepare(g);
			layoutHeight(getWidth(), g2);
			g2.dispose();
		}

		/** Lays out (and when {@code g} is given, paints) the dock; returns the height used. */
		private int layoutHeight(int width, Graphics2D g) {
			if (node == null || model == null) {
				if (g != null) {
					g.setColor(MUTED);
					g.setFont(uiContext.font(FontRole.BODY));
					g.drawString(model == null ? "Pathfinder knowledge is not available." : "Select a step on the map to see what it needs.", 16, 30);
				}
				return 60;
			}
			Font h1 = uiContext.font(FontRole.TITLE).deriveFont(Font.BOLD, 17f), meta = uiContext.font(FontRole.SMALL).deriveFont(12f),
				body = uiContext.font(FontRole.BODY).deriveFont(12.5f), head = uiContext.font(FontRole.BODY).deriveFont(Font.BOLD, 13f);
			int x = 16, y = 14;
			if (g != null) {
				medallion(g, node.status, x + 14, y + 16, 13);
				g.setFont(h1);
				g.setColor(GOLD);
				g.drawString(node.label, x + 36, y + g.getFontMetrics().getAscent());
				g.setFont(meta);
				g.setColor(MUTED);
				g.drawString(model.kindLabel(node) + "  ·  " + node.status.label + (node.sub == null ? "" : "  ·  " + node.sub), x + 36, y + 22 + g.getFontMetrics().getAscent());
			}
			y += 46;
			FontMetrics bm = getFontMetrics(body);
			for (String line : TextWrap.wrap(model.accomplishes(node), bm, width - 2 * x)) {
				if (g != null) { g.setFont(body); g.setColor(INK); g.drawString(line, x, y + bm.getAscent()); }
				y += bm.getHeight();
			}
			y += 6;
			// next action banner
			List<String> act = TextWrap.wrap("Next: " + action, getFontMetrics(head), width - 2 * x - 20);
			int bannerH = act.size() * getFontMetrics(head).getHeight() + 12;
			if (g != null) {
				Color c = node.status == Status.READY ? new Color(0x4b6b2b) : node.status == Status.DONE ? new Color(0x2f4a26) : new Color(0x3b352b);
				g.setPaint(new GradientPaint(0, y, c, 0, y + bannerH, c.darker()));
				g.fillRoundRect(x, y, width - 2 * x, bannerH, 9, 9);
				g.setColor(node.status == Status.READY ? GOLD : EDGE);
				g.drawRoundRect(x, y, width - 2 * x, bannerH, 9, 9);
				g.setFont(head);
				g.setColor(INK);
				int ty2 = y + 6;
				for (String l : act) { g.drawString(l, x + 10, ty2 + getFontMetrics(head).getAscent()); ty2 += getFontMetrics(head).getHeight(); }
			}
			y += bannerH + 10;
			int cols = columns();
			int colW = (width - 2 * x - (cols - 1) * 18) / cols;
			int[] colY = new int[cols];
			for (int i = 0; i < cols; i++) colY[i] = y;
			FontMetrics hm = getFontMetrics(head);
			for (Section s : sections) {
				int c = 0;
				for (int i = 1; i < cols; i++) if (colY[i] < colY[c]) c = i;
				int cx = x + c * (colW + 18), cy = colY[c];
				if (g != null) { g.setFont(head); g.setColor(GOLD); g.drawString(s.title, cx, cy + hm.getAscent()); }
				cy += hm.getHeight() + 2;
				for (String raw : s.lines) {
					Status mark = raw.startsWith("✓ ") ? Status.DONE : raw.startsWith("○ ") ? Status.READY : raw.startsWith("🔒 ") ? Status.BLOCKED
						: raw.startsWith("? ") ? Status.UNKNOWN : null;
					String text = mark == null ? raw : raw.substring(raw.indexOf(' ') + 1);
					int indent = text.startsWith("    ") ? 18 : 0;
					text = text.trim();
					int tx2 = cx + indent + (mark == null ? 0 : 18);
					List<String> wrapped = TextWrap.wrap(text, bm, colW - (tx2 - cx));
					if (g != null && mark != null) medallion(g, mark, cx + indent + 7, cy + bm.getHeight() / 2.0, 6);
					for (String l : wrapped) {
						if (g != null) { g.setFont(body); g.setColor(indent > 0 ? MUTED : INK); g.drawString(l, tx2, cy + bm.getAscent()); }
						cy += bm.getHeight();
					}
					cy += 2;
				}
				colY[c] = cy + 10;
			}
			int max = 0;
			for (int v : colY) max = Math.max(max, v);
			return max + 6;
		}
	}

	/** Paints the whole map window into an image (headless review and tests). */
	java.awt.image.BufferedImage render(int w, int h) { return render(w, h, false); }

	java.awt.image.BufferedImage renderAtlas(int w, int h) { return render(w, h, true); }

	private java.awt.image.BufferedImage render(int w, int h, boolean preserve) {
		setSize(w, h);
		doLayoutDeep(this);
		if (!preserve) fit();
		else if (fitPending) focusNow();
		java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		printAll(g);
		g.dispose();
		return img;
	}

	private static void doLayoutDeep(java.awt.Container c) {
		c.doLayout();
		for (java.awt.Component ch : c.getComponents()) if (ch instanceof java.awt.Container) doLayoutDeep((java.awt.Container) ch);
	}
}
