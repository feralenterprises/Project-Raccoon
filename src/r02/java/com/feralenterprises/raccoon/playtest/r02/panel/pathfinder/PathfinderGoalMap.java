package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;

import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.AtlasLayout.Stop;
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
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Arc2D;
import java.awt.geom.CubicCurve2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Line2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;

/**
 * Pathfinder Atlas: the full map in its own window, drawn from the same plan as the sidebar.
 *
 * <p>The map shows the journey's stops (quests, quest starts, quest point gates, diary tasks and tiers, the destination)
 * joined by the planner's own requirements ({@link AtlasLayout}); skills, items and checks fold into the stop that needs
 * them and are listed when it is selected. Requirements that must all be met gather at a knot before the stop they
 * unlock, with how many are met. Fog lights the road ahead on the planner's route and lets the rest recede; it changes
 * presentation only. The window is independent (movable, resizable, maximisable, on any monitor), keeps the last map
 * planned for a signed-in account while signed out, never mixes accounts, and never takes focus on updates.
 */
final class PathfinderGoalMap extends JPanel {
	// Shared palette used by the sidebar's journey list and older views.
	static final Color TERRAIN_TOP = new Color(0x2c2d22), TERRAIN_BOTTOM = new Color(0x15160f);
	static final Color STONE_TOP = new Color(0x3d3528), STONE_BOTTOM = new Color(0x221e17);
	static final Color EDGE = new Color(0x716044), GOLD = new Color(0xe8bb65), BRONZE = new Color(0xb98a45);
	static final Color INK = new Color(0xf1e0bd), MUTED = new Color(0xb0a48b), DIM = new Color(0x8c836f);
	static final Color GREEN = new Color(0x58a548), GREEN_EDGE = new Color(0x7a9a52), BLUE = new Color(0x6f9fe0);
	static final Color LOCK = new Color(0x77705f), UNKNOWN = new Color(0x8f97a6), HEADER = new Color(0x32291d);

	// Atlas palette: the strongest contrast belongs to what can be done; finished work is quiet; red means evidence.
	static final Color NIGHT_TOP = new Color(0x18201c), NIGHT_BOTTOM = new Color(0x0b0f0d);
	static final Color PANEL = new Color(0x131a17), PANEL_EDGE = new Color(0x2b3731), CONTROL = new Color(0x1d2622);
	static final Color EMERALD = new Color(0x93d6a2), EMERALD_DEEP = new Color(0x2d6b46);
	static final Color TEAL = new Color(0x5ba7a2), TEAL_DEEP = new Color(0x1a3836);
	static final Color SLATE = new Color(0x5a646d), SLATE_DEEP = new Color(0x1c2125);
	static final Color ARCHIVE = new Color(0x9b7f58), ARCHIVE_DEEP = new Color(0x29241d);
	static final Color EVIDENCE = new Color(0xb4625b), EVIDENCE_DEEP = new Color(0x2c1f1e);
	static final Color LANTERN = new Color(0xe8d9aa);
	static final Color TEXT = new Color(0xe3ebe5), TEXT_MUTED = new Color(0x9aa69f), TEXT_DIM = new Color(0x6d7872);

	/**
	 * The smallest zoom "Whole map" uses: below it the map stops reading as a shape (owner bug hunt: Fit at 10%). A
	 * larger map is shown at this zoom around your position; the player can still zoom further out by hand.
	 */
	static final double READABLE = 0.3;

	private final UiContext uiContext;
	private final GoalSession session;
	private final Runnable onSessionChange = this::sessionChanged;
	private final Canvas canvas;
	private final Dock dock;
	/** The Atlas and the numbered journey list share the window; the Journey button switches between them. */
	private final JPanel centerCards = new JPanel(new java.awt.CardLayout());
	private final JourneyView journey;
	private JButton journeyButton;
	private boolean showingJourney;
	private final JLabel goalTitle = new JLabel();
	private final JLabel goalProgress = new JLabel();
	private final JLabel syncLabel = new JLabel();
	private final JLabel zoomLabel = new JLabel("100%");
	private final JButton backButton, fogButton, changeButton, resyncButton;
	private final Deque<String> selectionHistory = new ArrayDeque<>();
	private GoalMapModel model;
	private AtlasLayout atlas;
	/** The selected plan step (a stop or one of its requirements); the map highlights the stop it belongs to. */
	private String selected;
	private JFrame frame;
	private Window owner;
	private final WindowAdapter ownerClosed = new WindowAdapter() {
		@Override public void windowClosed(WindowEvent e) { dispose(); }
	};
	private double scale = 1, tx, ty;
	/** Frame "my position" at the next paint: first open, a new goal or a new account. Never on evidence updates. */
	private boolean positionPending = true;
	private boolean fog = true;
	/** Signed out with a map kept from the last signed-in account. */
	private boolean offline;
	private String shownAccount;
	private Instant syncedAt;

	PathfinderGoalMap(UiContext ui, GoalSession session) {
		super(new BorderLayout());
		this.uiContext = ui;
		this.session = session;
		this.canvas = new Canvas();
		this.dock = new Dock();
		this.journey = new JourneyView(ui, id -> { showJourney(false); select(id, true); });
		setName("pf-goal-map");
		setBackground(NIGHT_BOTTOM);

		JPanel header = new JPanel(new BorderLayout(12, 0));
		header.setBackground(PANEL);
		header.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, PANEL_EDGE),
			BorderFactory.createEmptyBorder(9, 16, 9, 12)));
		JPanel titles = new JPanel(new BorderLayout(0, 3));
		titles.setOpaque(false);
		goalTitle.setName("pf-goal-title");
		goalTitle.setFont(uiContext.font(FontRole.TITLE).deriveFont(Font.BOLD, 18f));
		goalTitle.setForeground(TEXT);
		goalProgress.setName("pf-goal-progress-text");
		goalProgress.setFont(uiContext.font(FontRole.SMALL).deriveFont(12.5f));
		goalProgress.setForeground(TEXT_MUTED);
		titles.add(goalTitle, BorderLayout.NORTH);
		titles.add(goalProgress, BorderLayout.SOUTH);
		header.add(titles, BorderLayout.CENTER);

		JPanel right = new JPanel(new BorderLayout(0, 4));
		right.setOpaque(false);
		JPanel tools = new JPanel(new FlowLayout(FlowLayout.RIGHT, 5, 0));
		tools.setOpaque(false);
		changeButton = control("Change goal ›", "Change goal", null);
		changeButton.setName("pf-change-goal");
		changeButton.addActionListener(e -> showGoalPicker(changeButton));
		tools.add(changeButton);
		backButton = control("Back", "Back", this::back);
		backButton.setName("pf-map-back");
		tools.add(backButton);
		JButton position = control("My position", "Return to your next step", this::toPosition);
		position.setName("pf-atlas-position");
		tools.add(position);
		fogButton = control("Fog: on", "Fog of war: dim steps further along the road (presentation only)", this::toggleFog);
		fogButton.setName("pf-atlas-fog");
		tools.add(fogButton);
		JButton whole = control("Whole map", "Show the whole map", this::fitAll);
		whole.setName("pf-atlas-whole");
		tools.add(whole);
		tools.add(control(ui.font(FontRole.BODY).canDisplay('−') ? "−" : "-", "Zoom out", () -> zoomAt(1 / 1.2, null)));
		zoomLabel.setForeground(TEXT);
		zoomLabel.setFont(uiContext.font(FontRole.SMALL).deriveFont(Font.BOLD, 12f));
		zoomLabel.setName("pf-zoom");
		tools.add(zoomLabel);
		tools.add(control("+", "Zoom in", () -> zoomAt(1.2, null)));
		journeyButton = control("Journey", "Show the whole path as a numbered list", () -> showJourney(!showingJourney));
		journeyButton.setName("pf-journey-toggle");
		tools.add(journeyButton);
		right.add(tools, BorderLayout.NORTH);
		JPanel sync = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
		sync.setOpaque(false);
		syncLabel.setName("pf-atlas-sync");
		syncLabel.setFont(uiContext.font(FontRole.SMALL).deriveFont(11.5f));
		syncLabel.setForeground(TEXT_DIM);
		sync.add(syncLabel);
		resyncButton = control("Resync", "Read your account again and re-plan", () -> session.resync());
		resyncButton.setName("pf-atlas-resync");
		resyncButton.setFont(uiContext.font(FontRole.SMALL).deriveFont(Font.BOLD, 11f));
		resyncButton.setPreferredSize(new Dimension(resyncButton.getFontMetrics(resyncButton.getFont()).stringWidth("Resync") + 18, 22));
		sync.add(resyncButton);
		right.add(sync, BorderLayout.SOUTH);
		header.add(right, BorderLayout.EAST);

		JScrollPane dockScroll = new JScrollPane(dock, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
		dockScroll.setBorder(BorderFactory.createMatteBorder(0, 1, 0, 0, PANEL_EDGE));
		dockScroll.getViewport().setBackground(PANEL);
		dockScroll.getVerticalScrollBar().setUnitIncrement(18);
		dockScroll.setPreferredSize(new Dimension(380, 400));
		add(header, BorderLayout.NORTH);
		centerCards.add(canvas, "map");
		centerCards.add(journey, "journey");
		add(centerCards, BorderLayout.CENTER);
		add(dockScroll, BorderLayout.EAST);
		session.onChange(onSessionChange);
		sessionChanged();
	}

	void dispose() {
		session.removeListener(onSessionChange);
		if (owner != null) owner.removeWindowListener(ownerClosed);
		owner = null;
		if (frame != null) frame.dispose();
		frame = null;
	}

	/**
	 * Opens (or raises) the Atlas window: an independent frame that can be moved to another monitor, resized and
	 * maximised, and that closes when the RuneLite window does. Only this explicit open raises it; updates never do.
	 */
	void showMap(Window owner) {
		if (frame == null) {
			frame = new JFrame("Pathfinder Atlas");
			frame.setName("pf-atlas-window");
			frame.setDefaultCloseOperation(JFrame.HIDE_ON_CLOSE);
			frame.setContentPane(this);
			frame.setMinimumSize(new Dimension(760, 480));
			frame.setSize(1320, 840);
			if (owner != null) {
				frame.setIconImages(owner.getIconImages());
				this.owner = owner;
				owner.addWindowListener(ownerClosed);
			}
			frame.setLocationRelativeTo(owner);
			positionPending = true;
		}
		if ((frame.getExtendedState() & JFrame.ICONIFIED) != 0) frame.setExtendedState(frame.getExtendedState() & ~JFrame.ICONIFIED);
		frame.setVisible(true);
		frame.toFront();
	}

	JFrame window() { return frame; }

	// ------------------------------------------------------------------ state

	GoalMapModel model() { return model; }
	AtlasLayout atlas() { return atlas; }
	String selected() { return selected; }
	double scale() { return scale; }
	double zoom() { return scale; }
	boolean fogOn() { return fog; }
	boolean offline() { return offline; }
	double[] view() { return new double[]{scale, tx, ty}; }

	private void sessionChanged() {
		GoalMapModel m = session.model();
		String acct = session.modelAccount();
		if (m != null && acct == null && shownAccount != null && model != null) {
			// Signed out: keep the last map planned for the signed-in account; explore it offline until sign-in.
			offline = true;
			updateHeader();
			return;
		}
		boolean accountChanged = acct != null && shownAccount != null && !acct.equals(shownAccount);
		boolean goalChanged = m != null && (model == null || !m.goalId.equals(model.goalId));
		if (acct != null) syncedAt = session.modelAt();
		shownAccount = acct;
		offline = false;
		String keep = accountChanged || goalChanged ? null : selected;
		model = m;
		atlas = m == null ? null : new AtlasLayout(m);
		selected = model != null && keep != null && model.all.containsKey(keep) ? keep : null;
		if (accountChanged || goalChanged) {
			selectionHistory.clear();
			positionPending = true;
		}
		if (selected == null && atlas != null && atlas.primary != null) selected = atlas.primary.id();
		if (selected == null && model != null) selected = model.goalId;
		refog();
		updateHeader();
		if (showingJourney) journey.show(model);
		dock.refresh();
		canvas.repaint();
	}

	private void updateHeader() {
		if (model == null || atlas == null) {
			goalTitle.setText("Pathfinder Atlas");
			goalProgress.setText(session.loadError() == null ? "" : session.loadError());
		} else {
			goalTitle.setText(model.goalLabel);
			int stops = atlas.stops.size(), done = atlas.doneCount(), now = atlas.availableNow().size();
			MapNode cur = model.current();
			String next = atlas.primary == null ? null : cur == null || cur.id.equals(atlas.primary.id()) ? atlas.primary.node.label
				: cur.label + " (for " + atlas.primary.node.label + ")";
			goalProgress.setText((next == null ? (done == stops ? "Complete" : "Nothing can be started yet") : "Next: " + next)
				+ "  ·  " + now + " available now  ·  " + done + " of " + stops + " stops complete"
				+ (model.unknown > 0 ? "  ·  " + model.unknown + " need evidence" : ""));
		}
		String time = syncedAt == null ? null : DateTimeFormatter.ofPattern("h:mm a", Locale.ROOT).withZone(ZoneId.systemDefault()).format(syncedAt);
		if (offline) syncLabel.setText("Signed out · showing your last synced map" + (time == null ? "" : " (" + time + ")"));
		else if (shownAccount == null) syncLabel.setText("Not signed in · no account progress shown");
		else syncLabel.setText(time == null ? "" : "Synced " + time);
		syncLabel.setForeground(offline ? ARCHIVE : TEXT_DIM);
		resyncButton.setEnabled(!offline && shownAccount != null);
		changeButton.setEnabled(!offline);
		changeButton.setToolTipText(offline ? "Sign in to change goal: a new goal needs your account's progress" : null);
		backButton.setEnabled(!offline && (session.canGoBack() || !selectionHistory.isEmpty()));
	}

	/** Shows the numbered journey list (true) or the Atlas (false). */
	void showJourney(boolean on) {
		showingJourney = on;
		if (on) journey.show(model);
		((java.awt.CardLayout) centerCards.getLayout()).show(centerCards, on ? "journey" : "map");
		if (journeyButton != null) journeyButton.setText(on ? "Atlas" : "Journey");
		centerCards.revalidate();
		centerCards.repaint();
	}

	boolean showingJourney() { return showingJourney; }

	/** Selects any plan step; the map highlights and (optionally) centres the stop it belongs to. Never changes the goal. */
	void select(String id, boolean center) {
		if (model == null || id == null || !model.all.containsKey(id)) return;
		if (selected != null && !selected.equals(id)) selectionHistory.push(selected);
		selected = id;
		backButton.setEnabled(!offline);
		refog();
		if (center) centerOn(selectedStop());
		dock.refresh();
		canvas.repaint();
	}

	Stop selectedStop() {
		if (atlas == null || selected == null) return null;
		String s = atlas.owner.get(selected);
		return s == null ? null : atlas.stops.get(s);
	}

	private void back() {
		if (!selectionHistory.isEmpty()) {
			String prev = selectionHistory.pop();
			if (model != null && model.all.containsKey(prev)) {
				selected = prev;
				refog();
				centerOn(selectedStop());
				dock.refresh();
				canvas.repaint();
				updateHeader();
				return;
			}
		}
		if (session.canGoBack()) session.back();
	}

	private void toggleFog() {
		fog = !fog;
		fogButton.setText(fog ? "Fog: on" : "Fog: off");
		refog();
		canvas.repaint();
	}

	/** Fog off or on (presentation only). */
	void setFog(boolean on) {
		if (on != fog) toggleFog();
	}

	private void refog() {
		if (atlas == null) return;
		Stop s = selectedStop();
		atlas.fog(fog, s == null || s.primary ? null : s.id());
	}

	// ------------------------------------------------------------------ view transform

	/**
	 * Your position: the next step a third of the way in from the left at a readable zoom, so the road ahead (what it
	 * unlocks, towards the destination) fills the view. Small maps that fit whole are shown whole.
	 */
	void toPosition() {
		positionPending = false;
		if (atlas == null || canvas.getWidth() <= 0) return;
		double[] all = {atlas.minX, atlas.minY, atlas.maxX, atlas.maxY};
		double whole = Math.min((canvas.getWidth() - 60) / (all[2] - all[0]), (canvas.getHeight() - 60) / (all[3] - all[1]));
		Stop at = atlas.primary != null ? atlas.primary : atlas.stops.get(atlas.goalId);
		if (whole >= 0.8 || at == null) { frameBounds(all, 0.55, 1.1); return; }
		scale = 0.92;
		// The road ahead goes right: leave room for it, unless this is the end of the road.
		tx = canvas.getWidth() * (at.unlocks.isEmpty() ? 0.62 : 0.32) - at.x * scale;
		ty = canvas.getHeight() * 0.46 - at.y * scale;
		zoomLabel.setText(Math.round(scale * 100) + "%");
		canvas.repaint();
	}

	/** Legacy name: frames your position. */
	void fit() { toPosition(); }

	/** Whole map: everything, or your position when the whole map would be too small to read. */
	void fitAll() {
		positionPending = false;
		if (atlas == null || canvas.getWidth() <= 0) return;
		double whole = Math.min((canvas.getWidth() - 60) / (atlas.maxX - atlas.minX), (canvas.getHeight() - 60) / (atlas.maxY - atlas.minY));
		if (whole >= READABLE) { frameBounds(new double[]{atlas.minX, atlas.minY, atlas.maxX, atlas.maxY}, READABLE, 1.1); return; }
		Stop at = atlas.primary != null ? atlas.primary : atlas.stops.get(atlas.goalId);
		scale = READABLE;
		double cx = at == null ? (atlas.minX + atlas.maxX) / 2 : Math.max(atlas.minX + canvas.getWidth() / 2.0 / scale - 30,
			Math.min(atlas.maxX - canvas.getWidth() / 2.0 / scale + 30, at.x));
		tx = canvas.getWidth() / 2.0 - cx * scale;
		ty = canvas.getHeight() / 2.0 - (at == null ? (atlas.minY + atlas.maxY) / 2 : at.y) * scale;
		zoomLabel.setText(Math.round(scale * 100) + "%");
		canvas.repaint();
	}

	private void frameBounds(double[] b, double min, double max) {
		double w = Math.max(1, b[2] - b[0]), h = Math.max(1, b[3] - b[1]);
		scale = Math.max(min, Math.min(max, Math.min((canvas.getWidth() - 60) / w, (canvas.getHeight() - 60) / h)));
		tx = canvas.getWidth() / 2.0 - (b[0] + w / 2) * scale;
		ty = canvas.getHeight() / 2.0 - (b[1] + h / 2) * scale;
		zoomLabel.setText(Math.round(scale * 100) + "%");
		canvas.repaint();
	}

	private void zoomAt(double factor, Point at) {
		double next = Math.max(0.12, Math.min(2.5, scale * factor));
		if (next == scale) return;
		Point p = at != null ? at : new Point(canvas.getWidth() / 2, canvas.getHeight() / 2);
		double mx = (p.x - tx) / scale, my = (p.y - ty) / scale;
		scale = next;
		tx = p.x - mx * scale;
		ty = p.y - my * scale;
		zoomLabel.setText(Math.round(scale * 100) + "%");
		canvas.repaint();
	}

	private void centerOn(Stop s) {
		if (s == null || canvas.getWidth() <= 0) return;
		if (scale < 0.6) scale = 0.85;
		tx = canvas.getWidth() / 2.0 - s.x * scale;
		ty = canvas.getHeight() / 2.0 - (s.y + 30) * scale;
		zoomLabel.setText(Math.round(scale * 100) + "%");
	}

	// ------------------------------------------------------------------ goal picker

	private void showGoalPicker(JComponent anchor) {
		if (offline) return;
		GoalPicker.show(anchor, session, () -> selectionHistory.clear());
	}

	List<GoalPicker.Choice> goalChoices() { return GoalPicker.choices(session); }

	private boolean settable(MapNode n) {
		return ("QUEST".equals(n.kind) || "MINIQUEST".equals(n.kind) || "DIARY_TIER".equals(n.kind)) && !n.id.equals(model.goalId);
	}

	private void setGoalFrom(MapNode n) {
		if (offline) return;
		String id = n.detail.get("questId") != null ? (String) n.detail.get("questId") : (String) n.detail.get("diaryId");
		if (id == null) return;
		selectionHistory.clear();
		session.setGoal(id);
	}

	// ------------------------------------------------------------------ painting helpers

	private JButton control(String label, String accessible, Runnable action) {
		JButton b = new JButton(label) {
			@Override protected void paintComponent(Graphics g) {
				Graphics2D g2 = Paints.prepare(g);
				Color fill = !isEnabled() ? new Color(0x161c19) : getModel().isRollover() ? new Color(0x27332d) : CONTROL;
				g2.setColor(fill);
				g2.fillRoundRect(1, 1, getWidth() - 2, getHeight() - 2, 8, 8);
				g2.setColor(hasFocus() ? EMERALD : PANEL_EDGE);
				g2.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 8, 8);
				g2.setFont(getFont());
				g2.setColor(isEnabled() ? TEXT : TEXT_DIM);
				FontMetrics fm = g2.getFontMetrics();
				g2.drawString(getText(), (getWidth() - fm.stringWidth(getText())) / 2, (getHeight() - fm.getHeight()) / 2 + fm.getAscent());
				g2.dispose();
			}
		};
		b.setOpaque(false);
		b.setContentAreaFilled(false);
		b.setBorderPainted(false);
		b.setFocusPainted(false);
		b.setFocusable(false);
		b.setRolloverEnabled(true);
		b.setFont(uiContext.font(FontRole.BODY).deriveFont(Font.BOLD, 12f));
		int w = b.getFontMetrics(b.getFont()).stringWidth(label);
		b.setPreferredSize(new Dimension(Math.max(30, w + 22), 28));
		b.setToolTipText(accessible);
		b.getAccessibleContext().setAccessibleName(accessible);
		if (action != null) b.addActionListener(e -> action.run());
		return b;
	}

	static Color statusColor(Status s) {
		switch (s) {
			case DONE: return ARCHIVE;
			case READY: return TEAL;
			case INFO: return TEXT_MUTED;
			case BLOCKED: return SLATE;
			case UNTRACKED: return TEXT_DIM;
			default: return EVIDENCE;
		}
	}

	/** Small status mark for lists: check (done), ring (available), lock (locked) or question mark (needs evidence). */
	static void medallion(Graphics2D g, Status s, double cx, double cy, double r) {
		Stroke old = g.getStroke();
		Color ring = statusColor(s);
		g.setColor(s == Status.DONE ? ARCHIVE_DEEP : s == Status.READY ? TEAL_DEEP : s == Status.BLOCKED ? SLATE_DEEP
			: s == Status.UNKNOWN ? EVIDENCE_DEEP : new Color(0x1a201d));
		g.fill(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
		g.setColor(ring);
		g.setStroke(new BasicStroke((float) Math.max(1.2, r / 5)));
		g.draw(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
		glyph(g, s, cx, cy, r * 0.62, ring.brighter());
		g.setStroke(old);
	}

	/** The state glyph: check, filled dot, padlock or question mark. Shape carries the state as well as colour. */
	static void glyph(Graphics2D g, Status s, double cx, double cy, double r, Color c) {
		g.setColor(c);
		switch (s) {
			case DONE: {
				g.setStroke(new BasicStroke((float) Math.max(1.4, r / 3.2), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
				GeneralPath p = new GeneralPath();
				p.moveTo(cx - r * 0.62, cy + r * 0.02);
				p.lineTo(cx - r * 0.15, cy + r * 0.5);
				p.lineTo(cx + r * 0.66, cy - r * 0.48);
				g.draw(p);
				break;
			}
			case READY:
				g.fill(new Ellipse2D.Double(cx - r * 0.45, cy - r * 0.45, r * 0.9, r * 0.9));
				break;
			case BLOCKED: {
				g.setStroke(new BasicStroke((float) Math.max(1.2, r / 4.2)));
				g.draw(new Arc2D.Double(cx - r * 0.42, cy - r * 0.86, r * 0.84, r * 0.9, 0, 180, Arc2D.OPEN));
				g.fill(new RoundRectangle2D.Double(cx - r * 0.62, cy - r * 0.32, r * 1.24, r * 1.0, r * 0.25, r * 0.25));
				break;
			}
			case UNKNOWN: {
				Font f = new Font(Font.SANS_SERIF, Font.BOLD, (int) Math.max(8, r * 1.9));
				g.setFont(f);
				FontMetrics fm = g.getFontMetrics();
				g.drawString("?", (float) (cx - fm.stringWidth("?") / 2.0), (float) (cy + fm.getAscent() / 2.0 - fm.getDescent() / 2.0));
				break;
			}
			default:
				g.fill(new Ellipse2D.Double(cx - r * 0.25, cy - r * 0.25, r * 0.5, r * 0.5));
		}
	}

	/** Label for a node kind (dock and accessibility). */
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

	/** One line for a stop under its name: what is still missing, or that it can be started. */
	static String stopSummary(Stop s, AtlasLayout a) {
		if (s.done()) return "Completed";
		if (s.node.status == Status.UNKNOWN) return "Needs evidence";
		List<String> parts = new ArrayList<>();
		int quests = s.needs.size() - s.needsDone(a.stops);
		if (quests > 0) parts.add(quests + (quests == 1 ? " step" : " steps") + " first");
		int sk = s.left("SKILL"), it = s.left("ITEM"), ot = s.otherLeft();
		if (sk > 0) parts.add(sk + (sk == 1 ? " skill" : " skills"));
		if (it > 0) parts.add(it + (it == 1 ? " item" : " items"));
		if (ot > 0) parts.add(ot + (ot == 1 ? " check" : " checks"));
		if (s.node.status == Status.READY) {
			String start = "QUEST_POINTS".equals(s.node.kind) ? "Met" : "DIARY_TASK".equals(s.node.kind) || "DIARY_TIER".equals(s.node.kind)
				? "Ready" : "Ready to start";
			return parts.isEmpty() ? start : start + " · bring " + String.join(", ", parts);
		}
		return parts.isEmpty() ? "Locked" : "Needs " + String.join(" · ", parts);
	}

	// ------------------------------------------------------------------ the Atlas

	final class Canvas extends JPanel {
		private Point drag, pressAt;
		/** Requirement rows of the selected stop's card, in world space, for clicks. */
		private final Map<Rectangle2D, String> rows = new LinkedHashMap<>();

		Canvas() {
			super(null);
			setName("pf-goal-canvas");
			setFocusable(true);
			setOpaque(true);
			setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
			getAccessibleContext().setAccessibleName("Pathfinder Atlas");
			MouseAdapter m = new MouseAdapter() {
				@Override public void mousePressed(MouseEvent e) { requestFocusInWindow(); drag = e.getPoint(); pressAt = e.getPoint(); }
				@Override public void mouseDragged(MouseEvent e) {
					if (drag == null) return;
					tx += e.getX() - drag.x;
					ty += e.getY() - drag.y;
					drag = e.getPoint();
					repaint();
				}
				@Override public void mouseReleased(MouseEvent e) {
					if (pressAt != null && pressAt.distance(e.getPoint()) < 4) {
						String row = hitRow(e.getPoint());
						Stop s = row == null ? hit(e.getPoint()) : null;
						if (row != null) select(row, false);
						else if (s != null) {
							if (e.getClickCount() >= 2 && settable(s.node)) setGoalFrom(s.node);
							else select(s.id(), false);
						}
					}
					drag = null;
					pressAt = null;
				}
				@Override public void mouseWheelMoved(MouseWheelEvent e) {
					zoomAt(Math.pow(1.12, -e.getPreciseWheelRotation()), e.getPoint());
					e.consume();
				}
			};
			addMouseListener(m);
			addMouseMotionListener(m);
			addMouseWheelListener(m);
			addKeyListener(new KeyAdapter() {
				@Override public void keyPressed(KeyEvent e) {
					switch (e.getKeyCode()) {
						case KeyEvent.VK_LEFT: step(-1); break;
						case KeyEvent.VK_RIGHT: step(1); break;
						case KeyEvent.VK_UP: vertical(-1); break;
						case KeyEvent.VK_DOWN: vertical(1); break;
						case KeyEvent.VK_PLUS: case KeyEvent.VK_EQUALS: case KeyEvent.VK_ADD: zoomAt(1.2, null); break;
						case KeyEvent.VK_MINUS: case KeyEvent.VK_SUBTRACT: zoomAt(1 / 1.2, null); break;
						case KeyEvent.VK_HOME: case KeyEvent.VK_0: toPosition(); break;
						case KeyEvent.VK_F: toggleFog(); break;
						case KeyEvent.VK_BACK_SPACE: back(); break;
						default: return;
					}
					e.consume();
				}
			});
		}

		/** Left: to a stop this one needs; right: to a stop it unlocks (the nearest in height). */
		private void step(int dir) {
			Stop from = selectedStop();
			if (from == null || atlas == null) return;
			Stop best = null;
			for (String id : dir < 0 ? from.needs : from.unlocks) {
				Stop s = atlas.stops.get(id);
				if (s != null && (best == null || Math.abs(s.y - from.y) < Math.abs(best.y - from.y))) best = s;
			}
			if (best != null) select(best.id(), true);
		}

		/** Up and down: the neighbouring stop in the same column. */
		private void vertical(int dir) {
			Stop from = selectedStop();
			if (from == null || atlas == null) return;
			List<Stop> col = new ArrayList<>(atlas.column(from.column));
			col.sort((a, b) -> Double.compare(a.y, b.y));
			int i = col.indexOf(from) + dir;
			if (i >= 0 && i < col.size()) select(col.get(i).id(), true);
		}

		private Stop hit(Point p) {
			if (atlas == null) return null;
			double x = (p.x - tx) / scale, y = (p.y - ty) / scale;
			Stop best = null;
			for (Stop s : atlas.stops.values()) {
				boolean in = Point2D.distance(x, y, s.x, s.y) <= s.r + 4 || (Math.abs(x - s.x) <= 92 && y >= s.y + s.r && y <= s.y + s.r + 46);
				if (in && (best == null || s.prominence > best.prominence)) best = s;
			}
			return best;
		}

		private String hitRow(Point p) {
			double x = (p.x - tx) / scale, y = (p.y - ty) / scale;
			for (Map.Entry<Rectangle2D, String> e : rows.entrySet()) if (e.getKey().contains(x, y)) return e.getValue();
			return null;
		}

		@Override public Dimension getPreferredSize() { return new Dimension(900, 560); }

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = Paints.prepare(g);
			g2.setPaint(new GradientPaint(0, 0, NIGHT_TOP, 0, getHeight(), NIGHT_BOTTOM));
			g2.fillRect(0, 0, getWidth(), getHeight());
			if (atlas == null || atlas.stops.isEmpty()) {
				g2.setColor(TEXT_MUTED);
				g2.setFont(uiContext.font(FontRole.BODY));
				g2.drawString(model == null ? "Pathfinder knowledge is not available." : "Nothing to show for this goal.", 24, 40);
				g2.dispose();
				return;
			}
			if (positionPending) toPosition();
			AffineTransform saved = g2.getTransform();
			g2.translate(tx, ty);
			g2.scale(scale, scale);
			Stop sel = selectedStop();
			paintEdges(g2, sel != null ? sel : atlas.primary);
			for (Stop s : atlas.stops.values()) if (s != sel) paintStop(g2, s);
			if (sel != null) paintStop(g2, sel);
			rows.clear();
			if (sel != null) paintCard(g2, sel);
			g2.setTransform(saved);
			if (fog) paintFog(g2, sel != null ? sel : atlas.primary);
			paintLegend(g2);
			g2.dispose();
		}

		// -------------------------------------------------------------- connections

		/** Connections; the focused stop's own (what it needs and what it unlocks) are traced in the strongest colour. */
		private void paintEdges(Graphics2D g2, Stop focus) {
			String f = focus == null ? null : focus.id();
			for (Stop t : atlas.stops.values()) {
				int k = t.needs.size();
				if (k == 0) continue;
				Point2D in = new Point2D.Double(t.x - t.r - 4, t.y);
				Point2D knot = k >= 2 ? new Point2D.Double(t.x - t.r - 34, t.y) : null;
				for (String id : t.needs) {
					Stop s = atlas.stops.get(id);
					if (s == null) continue;
					Point2D out = s.unlocks.size() >= 2 ? fan(s) : new Point2D.Double(s.x + s.r + 4, s.y);
					boolean lit = s.id().equals(f) || t.id().equals(f);
					float a = Math.min(s.prominence, t.prominence);
					Color c = lit ? EMERALD : s.done() ? ARCHIVE : s.node.status == Status.READY ? TEAL : SLATE;
					g2.setColor(Paints.alpha(c, (int) (255 * Math.min(1f, a * (lit ? 1f : 0.55f)))));
					g2.setStroke(new BasicStroke(lit ? 2.6f : 1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
					g2.draw(curve(out, knot != null ? knot : in));
				}
				if (knot != null) {
					boolean lit = t.id().equals(f);
					float a = t.prominence;
					Color c = lit ? EMERALD : t.node.status == Status.READY ? TEAL : t.done() ? ARCHIVE : SLATE;
					g2.setColor(Paints.alpha(c, (int) (255 * a)));
					g2.setStroke(new BasicStroke((float) (2 + 0.45 * Math.min(k, 6)), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
					g2.draw(new Line2D.Double(knot.getX() + 8, knot.getY(), in.getX(), in.getY()));
					paintKnot(g2, knot, t.needsDone(atlas.stops), k, a, lit);
				}
			}
			for (Stop s : atlas.stops.values()) {
				if (s.unlocks.size() < 2) continue;
				Point2D fp = fan(s);
				boolean lit = s.id().equals(f);
				Color c = lit ? EMERALD : s.done() ? ARCHIVE : s.node.status == Status.READY ? TEAL : SLATE;
				g2.setColor(Paints.alpha(c, (int) (255 * s.prominence)));
				g2.setStroke(new BasicStroke(lit ? 2.8f : 2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
				g2.draw(new Line2D.Double(s.x + s.r + 3, s.y, fp.getX(), fp.getY()));
				g2.fill(new Ellipse2D.Double(fp.getX() - 3.2, fp.getY() - 3.2, 6.4, 6.4));
			}
		}

		private Point2D fan(Stop s) { return new Point2D.Double(s.x + s.r + 24, s.y); }

		private CubicCurve2D curve(Point2D a, Point2D b) {
			double dx = Math.max(40, (b.getX() - a.getX()) * 0.5);
			return new CubicCurve2D.Double(a.getX(), a.getY(), a.getX() + dx, a.getY(), b.getX() - dx, b.getY(), b.getX(), b.getY());
		}

		/** Where requirements gather: a ring showing how many of them are met, with the count inside. */
		private void paintKnot(Graphics2D g2, Point2D p, int met, int of, float a, boolean lit) {
			double r = 9;
			int al = (int) (255 * Math.max(0.25f, a));
			g2.setColor(Paints.alpha(NIGHT_BOTTOM, al));
			g2.fill(new Ellipse2D.Double(p.getX() - r, p.getY() - r, 2 * r, 2 * r));
			g2.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
			g2.setColor(Paints.alpha(SLATE, al));
			g2.draw(new Ellipse2D.Double(p.getX() - r, p.getY() - r, 2 * r, 2 * r));
			if (met > 0) {
				g2.setColor(Paints.alpha(met == of ? (lit ? EMERALD : TEAL) : ARCHIVE, al));
				g2.draw(new Arc2D.Double(p.getX() - r, p.getY() - r, 2 * r, 2 * r, 90, -360.0 * met / of, Arc2D.OPEN));
			}
			g2.setFont(uiContext.font(FontRole.SMALL).deriveFont(Font.BOLD, 9.5f));
			FontMetrics fm = g2.getFontMetrics();
			String t = String.valueOf(of);
			g2.setColor(Paints.alpha(TEXT, al));
			g2.drawString(t, (float) (p.getX() - fm.stringWidth(t) / 2.0), (float) (p.getY() + fm.getAscent() / 2.0 - 1));
		}

		// -------------------------------------------------------------- stops

		private void paintStop(Graphics2D g2, Stop s) {
			java.awt.Composite old = g2.getComposite();
			if (s.prominence < 0.999f) g2.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, s.prominence));
			try {
				paintToken(g2, s);
				paintLabel(g2, s);
			} finally {
				g2.setComposite(old);
			}
		}

		private void paintToken(Graphics2D g2, Stop s) {
			double x = s.x, y = s.y, r = s.r;
			boolean sel = s == selectedStop();
			Status st = s.node.status;
			Color ring, deep;
			if (s.node.goal) { ring = LANTERN; deep = new Color(0x1f2621); }
			else if (s.primary) { ring = EMERALD; deep = EMERALD_DEEP; }
			else if (st == Status.DONE) { ring = ARCHIVE; deep = ARCHIVE_DEEP; }
			else if (st == Status.READY) { ring = TEAL; deep = TEAL_DEEP; }
			else if (st == Status.UNKNOWN) { ring = EVIDENCE; deep = EVIDENCE_DEEP; }
			else { ring = SLATE; deep = SLATE_DEEP; }
			// Light: the next step glows; the destination is a lantern you can see from anywhere.
			if (s.primary || s.node.goal || (st == Status.READY && s.prominence >= 0.85f)) {
				Color glow = s.node.goal ? LANTERN : s.primary ? EMERALD : TEAL;
				double gr = r * (s.primary ? 2.9 : s.node.goal ? 2.4 : 1.9);
				g2.setPaint(new RadialGradientPaint(new Point2D.Double(x, y), (float) gr, new float[]{0f, 1f},
					new Color[]{Paints.alpha(glow, s.primary ? 120 : s.node.goal ? 70 : 45), Paints.alpha(glow, 0)}));
				g2.fill(new Ellipse2D.Double(x - gr, y - gr, 2 * gr, 2 * gr));
			}
			if (sel) {
				g2.setColor(Paints.alpha(TEXT, 200));
				g2.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[]{4f, 4f}, 0f));
				g2.draw(new Ellipse2D.Double(x - r - 7, y - r - 7, 2 * r + 14, 2 * r + 14));
			}
			if ("QUEST_POINTS".equals(s.node.kind)) {
				GeneralPath d = new GeneralPath();
				d.moveTo(x, y - r - 3);
				d.lineTo(x + r + 3, y);
				d.lineTo(x, y + r + 3);
				d.lineTo(x - r - 3, y);
				d.closePath();
				g2.setPaint(new GradientPaint(0, (float) (y - r), deep.brighter(), 0, (float) (y + r), deep));
				g2.fill(d);
				g2.setColor(ring);
				g2.setStroke(new BasicStroke(s.primary ? 3f : 1.8f));
				g2.draw(d);
			} else {
				g2.setPaint(new GradientPaint(0, (float) (y - r), deep.brighter(), 0, (float) (y + r), deep));
				g2.fill(new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r));
				g2.setColor(ring);
				g2.setStroke(new BasicStroke(s.node.goal ? 2.6f : s.primary ? 3f : st == Status.READY ? 2.1f : 1.6f));
				g2.draw(new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r));
				if (s.node.goal) {
					g2.setStroke(new BasicStroke(1f));
					g2.setColor(Paints.alpha(LANTERN, 140));
					g2.draw(new Ellipse2D.Double(x - r - 5, y - r - 5, 2 * r + 10, 2 * r + 10));
				}
			}
			if ("IN_PROGRESS".equals(String.valueOf(s.node.detail.get("questState")))) {
				g2.setColor(EMERALD);
				g2.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
				g2.draw(new Arc2D.Double(x - r - 4, y - r - 4, 2 * r + 8, 2 * r + 8, 90, -180, Arc2D.OPEN));
			}
			emblem(g2, s, ring);
		}

		/** Inside the token: the state glyph for done, locked and unknown; the kind's emblem for what can be done. */
		private void emblem(Graphics2D g2, Stop s, Color ring) {
			double x = s.x, y = s.y, r = s.r;
			Status st = s.node.status;
			if (s.node.goal) {
				GeneralPath star = new GeneralPath();
				double r1 = r * 0.55, r2 = r * 0.22;
				for (int i = 0; i < 8; i++) {
					double a = Math.PI / 2 + i * Math.PI / 4;
					double rr = i % 2 == 0 ? r1 : r2;
					if (i == 0) star.moveTo(x + rr * Math.cos(a), y - rr * Math.sin(a));
					else star.lineTo(x + rr * Math.cos(a), y - rr * Math.sin(a));
				}
				star.closePath();
				g2.setPaint(new GradientPaint(0, (float) (y - r1), new Color(0xfff3cf), 0, (float) (y + r1), new Color(0xb79b5c)));
				g2.fill(star);
				return;
			}
			// The next step's stop shows what it is; its state is written under it.
			if (st != Status.READY && !s.primary) { glyph(g2, st, x, y, r * 0.55, ring.brighter()); return; }
			Color c = s.primary ? new Color(0xe9f8ec) : ring.brighter();
			g2.setColor(c);
			switch (s.node.kind) {
				case "QUEST_START": {
					GeneralPath t = new GeneralPath();
					t.moveTo(x - r * 0.25, y - r * 0.4);
					t.lineTo(x + r * 0.42, y);
					t.lineTo(x - r * 0.25, y + r * 0.4);
					t.closePath();
					g2.fill(t);
					break;
				}
				case "QUEST_POINTS": {
					g2.setFont(uiContext.font(FontRole.SMALL).deriveFont(Font.BOLD, (float) (r * 0.62)));
					FontMetrics fm = g2.getFontMetrics();
					g2.drawString("QP", (float) (x - fm.stringWidth("QP") / 2.0), (float) (y + fm.getAscent() / 2.0 - 1));
					break;
				}
				case "DIARY_TIER": case "DIARY_TASK": {
					g2.setStroke(new BasicStroke((float) (r / 9)));
					g2.draw(new RoundRectangle2D.Double(x - r * 0.42, y - r * 0.5, r * 0.84, r, r * 0.12, r * 0.12));
					g2.draw(new Line2D.Double(x - r * 0.2, y - r * 0.5, x - r * 0.2, y + r * 0.5));
					break;
				}
				default: {
					// A quest: a pennant on a staff, the adventure's marker.
					g2.setStroke(new BasicStroke((float) (r / 9), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
					g2.draw(new Line2D.Double(x - r * 0.3, y - r * 0.5, x - r * 0.3, y + r * 0.5));
					GeneralPath f = new GeneralPath();
					f.moveTo(x - r * 0.3, y - r * 0.5);
					f.lineTo(x + r * 0.45, y - r * 0.28);
					f.lineTo(x - r * 0.3, y - r * 0.04);
					f.closePath();
					g2.fill(f);
				}
			}
		}

		private void paintLabel(Graphics2D g2, Stop s) {
			boolean big = s.node.goal;
			Font title = uiContext.font(FontRole.BODY).deriveFont(Font.BOLD, big ? 16f : s.primary ? 14f : 12.5f);
			Font sub = uiContext.font(FontRole.SMALL).deriveFont(11f);
			g2.setFont(title);
			FontMetrics fm = g2.getFontMetrics();
			List<String> lines = TextWrap.wrap(s.node.label, fm, big ? 230 : 180);
			if (lines.size() > 2) {
				String second = lines.get(1);
				while (second.length() > 1 && fm.stringWidth(second + "…") > (big ? 230 : 180)) second = second.substring(0, second.length() - 1);
				lines = new ArrayList<>(lines.subList(0, 1));
				lines.add(second + "…");
			}
			Status st = s.node.status;
			Color tc = s.node.goal ? LANTERN : s.primary ? new Color(0xeef8f0) : st == Status.DONE ? new Color(0xa8977d)
				: st == Status.READY ? new Color(0xc6e0dd) : st == Status.UNKNOWN ? new Color(0xd3aaa5) : new Color(0xa3acb3);
			double y = s.y + s.r + (s.node.goal ? 12 : 8);
			for (String l : lines) {
				// A dark halo keeps text legible over lines.
				float lx = (float) (s.x - fm.stringWidth(l) / 2.0), ly = (float) (y + fm.getAscent());
				g2.setColor(Paints.alpha(NIGHT_BOTTOM, 200));
				for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) if (dx != 0 || dy != 0) g2.drawString(l, lx + dx, ly + dy);
				g2.setColor(tc);
				g2.drawString(l, lx, ly);
				y += fm.getHeight() - 1;
			}
			if (s.prominence < 0.45f && !s.primary) return;
			g2.setFont(sub);
			FontMetrics sm = g2.getFontMetrics();
			String text = s.node.goal && !s.done() ? "Destination · " + stopSummary(s, atlas) : stopSummary(s, atlas);
			while (text.length() > 2 && sm.stringWidth(text) > 210) text = text.substring(0, text.length() - 2) + "…";
			float lx = (float) (s.x - sm.stringWidth(text) / 2.0), ly = (float) (y + sm.getAscent() + 1);
			g2.setColor(Paints.alpha(NIGHT_BOTTOM, 200));
			for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) if (dx != 0 || dy != 0) g2.drawString(text, lx + dx, ly + dy);
			g2.setColor(s.primary ? EMERALD : st == Status.READY ? TEAL : TEXT_DIM);
			g2.drawString(text, lx, ly);
		}

		/**
		 * The selected stop's own requirements (skills, items, checks) as a small card under it (or above it, where that
		 * covers no other stop), each with its state. Shown only while some are unmet; never drawn over another stop.
		 * Rows can be clicked for detail; the full list is always in the panel on the right.
		 */
		private void paintCard(Graphics2D g2, Stop s) {
			if (s.reqs.isEmpty() || s.reqsDone() == s.reqs.size()) return;
			Font head = uiContext.font(FontRole.SMALL).deriveFont(Font.BOLD, 11f), body = uiContext.font(FontRole.SMALL).deriveFont(11f);
			FontMetrics hm = g2.getFontMetrics(head), bm = g2.getFontMetrics(body);
			int shown = Math.min(6, s.reqs.size());
			double w = 236, rowH = 19, h = 30 + shown * rowH + (s.reqs.size() > shown ? rowH : 0) + 6;
			double x = s.x - w / 2, y = s.y + s.r + 58;
			if (covers(s, x, y, w, h)) {
				y = s.y - s.r - 14 - h;
				if (covers(s, x, y, w, h)) return;
			}
			g2.setColor(new Color(0, 0, 0, 90));
			g2.fill(new RoundRectangle2D.Double(x + 3, y + 4, w, h, 12, 12));
			g2.setColor(new Color(0x18211d));
			g2.fill(new RoundRectangle2D.Double(x, y, w, h, 12, 12));
			g2.setColor(s.primary ? Paints.alpha(EMERALD, 150) : PANEL_EDGE);
			g2.setStroke(new BasicStroke(1.2f));
			g2.draw(new RoundRectangle2D.Double(x, y, w, h, 12, 12));
			g2.setFont(head);
			g2.setColor(TEXT);
			String title = "Requirements · " + s.reqsDone() + " of " + s.reqs.size() + " met";
			g2.drawString(title, (float) (x + 12), (float) (y + 8 + hm.getAscent()));
			double ry = y + 28;
			g2.setFont(body);
			for (int i = 0; i < shown; i++) {
				MapNode n = s.reqs.get(i);
				medallion(g2, n.status, x + 19, ry + rowH / 2, 6);
				String t = n.label + (n.sub == null || n.status == Status.DONE ? "" : " · " + n.sub);
				while (t.length() > 2 && bm.stringWidth(t) > w - 44) t = t.substring(0, t.length() - 2) + "…";
				g2.setColor(n.status == Status.DONE ? new Color(0xa8977d) : TEXT);
				g2.drawString(t, (float) (x + 32), (float) (ry + (rowH - bm.getHeight()) / 2 + bm.getAscent()));
				rows.put(new Rectangle2D.Double(x, ry, w, rowH), n.id);
				ry += rowH;
			}
			if (s.reqs.size() > shown) {
				g2.setColor(TEXT_MUTED);
				g2.drawString("+" + (s.reqs.size() - shown) + " more in the panel", (float) (x + 32), (float) (ry + (rowH - bm.getHeight()) / 2 + bm.getAscent()));
			}
		}

		/** Whether a card at this place would cover another stop's token or name. */
		private boolean covers(Stop self, double x, double y, double w, double h) {
			Rectangle2D card = new Rectangle2D.Double(x - 4, y - 4, w + 8, h + 8);
			for (Stop o : atlas.stops.values()) {
				if (o == self) continue;
				if (card.intersects(o.x - 90, o.y - o.r - 4, 180, 2 * o.r + 44)) return true;
			}
			return false;
		}

		// -------------------------------------------------------------- atmosphere

		/** The road in fog: clear around where you are (or what you are looking at), darker towards the edges. */
		private void paintFog(Graphics2D g2, Stop focus) {
			double cx = getWidth() / 2.0, cy = getHeight() / 2.0;
			if (focus != null) { cx = tx + focus.x * scale; cy = ty + focus.y * scale; }
			float radius = (float) (Math.max(getWidth(), getHeight()) * 0.85);
			g2.setPaint(new RadialGradientPaint(new Point2D.Double(cx, cy), radius, new float[]{0f, 0.38f, 1f},
				new Color[]{Paints.alpha(NIGHT_BOTTOM, 0), Paints.alpha(NIGHT_BOTTOM, 35), Paints.alpha(NIGHT_BOTTOM, 165)}));
			g2.fillRect(0, 0, getWidth(), getHeight());
		}

		private void paintLegend(Graphics2D g2) {
			Font f = uiContext.font(FontRole.SMALL).deriveFont(11f);
			g2.setFont(f);
			FontMetrics fm = g2.getFontMetrics();
			String[] labels = {"Do this next", "Available now", "Locked", "Completed", "Needs evidence"};
			Color[] rings = {EMERALD, TEAL, SLATE, ARCHIVE, EVIDENCE};
			Color[] deeps = {EMERALD_DEEP, TEAL_DEEP, SLATE_DEEP, ARCHIVE_DEEP, EVIDENCE_DEEP};
			Status[] states = {Status.READY, Status.READY, Status.BLOCKED, Status.DONE, Status.UNKNOWN};
			int w = 196, rowH = 20, h = 16 + labels.length * rowH + 2 * rowH + 6;
			int x = 14, y = getHeight() - h - 14;
			g2.setColor(Paints.alpha(PANEL, 225));
			g2.fillRoundRect(x, y, w, h, 12, 12);
			g2.setColor(PANEL_EDGE);
			g2.drawRoundRect(x, y, w, h, 12, 12);
			int ry = y + 10;
			for (int i = 0; i < labels.length; i++) {
				double cx = x + 18, cy = ry + rowH / 2.0, r = 7;
				g2.setColor(deeps[i]);
				g2.fill(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
				g2.setColor(rings[i]);
				g2.setStroke(new BasicStroke(i == 0 ? 2.2f : 1.5f));
				g2.draw(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
				glyph(g2, states[i], cx, cy, r * 0.6, rings[i].brighter());
				g2.setFont(f);
				g2.setColor(TEXT);
				g2.drawString(labels[i], x + 34, (int) (cy + fm.getAscent() / 2.0 - 1));
				ry += rowH;
			}
			paintKnot(g2, new Point2D.Double(x + 18, ry + rowH / 2.0), 2, 3, 1f, false);
			g2.setColor(TEXT);
			g2.setFont(f);
			g2.drawString("All needed: 2 of 3 met", x + 34, (int) (ry + rowH / 2.0 + fm.getAscent() / 2.0 - 1));
			ry += rowH;
			g2.setColor(TEXT_MUTED);
			g2.drawString(fog ? "Fog on · far steps fade (F)" : "Fog off · everything shown (F)", x + 12, (int) (ry + rowH / 2.0 + fm.getAscent() / 2.0 - 1));
		}
	}

	// ------------------------------------------------------------------ the detail panel

	final class Dock extends JPanel {
		private final JButton setGoal;
		private final JButton focus;
		private List<Section> sections = new ArrayList<>();
		private MapNode node;
		private String action = "";

		Dock() {
			super(null);
			setName("pf-goal-dock");
			setBackground(PANEL);
			setOpaque(true);
			setGoal = control("Set as goal", "Set this step as the goal", () -> { if (node != null && settable(node)) setGoalFrom(node); });
			setGoal.setName("pf-dock-set-goal");
			focus = control("Show on map", "Centre this step on the map", () -> { centerOn(selectedStop()); canvas.repaint(); });
			add(setGoal);
			add(focus);
		}

		void refresh() {
			node = model == null || selected == null ? null : model.all.get(selected);
			sections = node == null ? new ArrayList<>() : model.sections(node);
			action = node == null ? "" : model.nextAction(node);
			setGoal.setVisible(node != null && settable(node) && !offline);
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

		@Override public Dimension getPreferredSize() {
			int w = getParent() == null ? 380 : Math.max(300, getParent().getWidth());
			return new Dimension(w, Math.max(200, layoutHeight(w, null)));
		}

		@Override public void doLayout() {
			Dimension a = setGoal.getPreferredSize(), b = focus.getPreferredSize();
			int x = 16;
			int y = buttonsY();
			focus.setBounds(x, y, b.width, b.height);
			x += b.width + 6;
			if (setGoal.isVisible()) setGoal.setBounds(x, y, a.width, a.height);
		}

		private int buttonsY = 120;

		private int buttonsY() { return buttonsY; }

		@Override protected void paintComponent(Graphics g) {
			super.paintComponent(g);
			Graphics2D g2 = Paints.prepare(g);
			layoutHeight(getWidth(), g2);
			g2.dispose();
		}

		/** Lays out (and when {@code g} is given, paints) the panel; returns the height used. */
		private int layoutHeight(int width, Graphics2D g) {
			if (node == null || model == null) {
				if (g != null) {
					g.setColor(TEXT_MUTED);
					g.setFont(uiContext.font(FontRole.BODY));
					g.drawString(model == null ? "Pathfinder knowledge is not available." : "Select a stop to see what it needs.", 16, 30);
				}
				return 60;
			}
			Font h1 = uiContext.font(FontRole.TITLE).deriveFont(Font.BOLD, 16.5f), meta = uiContext.font(FontRole.SMALL).deriveFont(12f),
				body = uiContext.font(FontRole.BODY).deriveFont(12.5f), head = uiContext.font(FontRole.BODY).deriveFont(Font.BOLD, 12.5f);
			int x = 16, y = 16, inner = width - 2 * x;
			FontMetrics h1m = getFontMetrics(h1), mm = getFontMetrics(meta), bm = getFontMetrics(body), hm = getFontMetrics(head);
			if (g != null) medallion(g, node.status, x + 11, y + 11, 11);
			for (String l : TextWrap.wrap(node.label, h1m, inner - 32)) {
				if (g != null) { g.setFont(h1); g.setColor(TEXT); g.drawString(l, x + 30, y + h1m.getAscent()); }
				y += h1m.getHeight();
			}
			String metaText = model.kindLabel(node) + "  ·  " + node.status.label + (node.sub == null ? "" : "  ·  " + node.sub);
			for (String l : TextWrap.wrap(metaText, mm, inner - 30)) {
				if (g != null) { g.setFont(meta); g.setColor(TEXT_MUTED); g.drawString(l, x + 30, y + mm.getAscent()); }
				y += mm.getHeight();
			}
			y += 10;
			// The next action, in the strongest colour when it can be done now.
			List<String> act = TextWrap.wrap("Next: " + action, hm, inner - 20);
			int bannerH = act.size() * hm.getHeight() + 14;
			if (g != null) {
				boolean ready = node.status == Status.READY;
				g.setColor(ready ? new Color(0x1f3d2b) : new Color(0x1b2320));
				g.fillRoundRect(x, y, inner, bannerH, 10, 10);
				g.setColor(ready ? Paints.alpha(EMERALD, 170) : PANEL_EDGE);
				g.drawRoundRect(x, y, inner, bannerH, 10, 10);
				g.setFont(head);
				g.setColor(ready ? new Color(0xe6f5e9) : TEXT);
				int ty2 = y + 7;
				for (String l : act) { g.drawString(l, x + 10, ty2 + hm.getAscent()); ty2 += hm.getHeight(); }
			}
			y += bannerH + 10;
			buttonsY = y;
			y += 28 + 12;
			for (String l : TextWrap.wrap(model.accomplishes(node), bm, inner)) {
				if (g != null) { g.setFont(body); g.setColor(TEXT_MUTED); g.drawString(l, x, y + bm.getAscent()); }
				y += bm.getHeight();
			}
			y += 10;
			for (Section s : sections) {
				if (g != null) {
					g.setColor(PANEL_EDGE);
					g.drawLine(x, y, x + inner, y);
					g.setFont(head);
					g.setColor(TEAL);
					g.drawString(s.title, x, y + 8 + hm.getAscent());
				}
				y += hm.getHeight() + 12;
				for (String raw : s.lines) {
					Status mark = raw.startsWith("✓ ") ? Status.DONE : raw.startsWith("○ ") ? Status.READY : raw.startsWith("🔒 ") ? Status.BLOCKED
						: raw.startsWith("? ") ? Status.UNKNOWN : null;
					String text = mark == null ? raw : raw.substring(raw.indexOf(' ') + 1);
					int indent = text.startsWith("    ") ? 18 : 0;
					text = text.trim();
					int tx2 = x + indent + (mark == null ? 0 : 18);
					List<String> wrapped = TextWrap.wrap(text, bm, inner - (tx2 - x));
					if (g != null && mark != null) medallion(g, mark, x + indent + 7, y + bm.getHeight() / 2.0, 6);
					for (String l : wrapped) {
						if (g != null) { g.setFont(body); g.setColor(indent > 0 ? TEXT_MUTED : TEXT); g.drawString(l, tx2, y + bm.getAscent()); }
						y += bm.getHeight();
					}
					y += 3;
				}
				y += 10;
			}
			return y + 6;
		}
	}

	/** Paints the whole Atlas window into an image (headless review and tests). */
	java.awt.image.BufferedImage render(int w, int h) {
		setSize(w, h);
		doLayoutDeep(this);
		if (positionPending) toPosition();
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
