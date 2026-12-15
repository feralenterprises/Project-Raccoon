package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;

import static com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.AscentKit.*;

import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.AscentCanvas.Hit;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.AscentLayout.Mark;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.AscentModel.Filter;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.AscentModel.Track;
import com.feralenterprises.raccoon.ui.asset.NativeSprite;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Pathfinder · The Ascent: the full atlas window. Owns the camera, disclosure and journal; shares selection, focus,
 * leads and previews with the sidebar through {@link GoalSession}. Live evidence updates repaint in place: they never
 * move the camera, reset a panel, or take focus.
 */
final class AscentAtlas extends JPanel implements AscentCanvas.Host, AscentJournal.Actions {
	private final UiContext ui;
	private final GoalSession session;
	private final Runnable onSession = this::sessionChanged;
	private final AscentCanvas canvas;
	private final Stage stage = new Stage();
	private final JPanel railPanel = new Overlay(), navPanel = new Overlay(), legendPanel = new Overlay(), focusBar = new Overlay();
	private final JLabel toast = new JLabel();
	private final JPanel journal = new JPanel(new BorderLayout());
	private final JScrollPane journalScroll;
	private final Map<AscentState.Tab, Tab> tabs = new EnumMap<>(AscentState.Tab.class);
	private final JTextField search = new JTextField();
	private final JLabel goalLabel = new JLabel(), accountLabel = new JLabel(), evidenceLabel = new JLabel();
	private final HeaderButton previewChip;
	private HeaderButton maximize;
	private final Timer anim, toastTimer;
	private final Map<String, BufferedImage> sprites = new HashMap<>();
	private AscentModel model;
	private AscentLayout layout;
	private String layoutKey, cameraGoal, pageKey;
	private AscentJournal.Actions self = this;
	private AscentKit.Page ledgerPage;
	private int ledgerHeadCount;
	private JFrame dialog;
	private boolean legendMin;
	private int dragX, dragY;
	private double dragTx, dragTy;
	private boolean dragged;

	private final HeaderButton resync = new HeaderButton("Resync", "Request fresh account readings. Open the bank to update saved stock.");
	private final Predicate<Consumer<Boolean>> request;
	private Timer pending;
	private boolean disposed;

	AscentAtlas(UiContext ui, GoalSession session, Predicate<Consumer<Boolean>> request) {
		super(new BorderLayout());
		this.ui = ui;
		this.session = session;
		this.request = request;
		setName("pf-ascent-atlas");
		setBackground(DESK);
		canvas = new AscentCanvas(this);
		// ---- header
		JPanel header = new Leather(new BorderLayout(12, 0));
		header.setBorder(BorderFactory.createEmptyBorder(8, 14, 10, 14));
		JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
		left.setOpaque(false);
		JLabel brand = new JLabel("<html><span style='font-size:15pt'>Pathfinder</span><br><span style='font-size:8pt;color:#b98a4a'>THE ASCENT</span></html>");
		brand.setFont(serif(Font.PLAIN, 13f));
		brand.setForeground(MAPINK);
		left.add(brand);
		HeaderButton dest = new HeaderButton("Destination ▾", "Choose where Pathfinder plans to");
		dest.setName("pf-ascent-destination");
		dest.addActionListener(e -> GoalPicker.show(dest, session, null));
		left.add(dest);
		goalLabel.setForeground(MAPINK);
		goalLabel.setFont(serif(Font.BOLD, 15f));
		left.add(goalLabel);
		accountLabel.setFont(sans(Font.BOLD, 11f));
		accountLabel.setForeground(new Color(0xe9b98c));
		left.add(accountLabel);
		header.add(left, BorderLayout.WEST);
		JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
		right.setOpaque(false);
		previewChip = new HeaderButton("◆ Previews on · Clear", "Clear every hypothetical level; the real account was never changed");
		previewChip.setName("pf-ascent-clear-previews");
		previewChip.addActionListener(e -> { session.clearPreviews(); toast("Previews cleared. Back to verified evidence."); });
		previewChip.setVisible(false);
		right.add(previewChip);
		evidenceLabel.setFont(sans(Font.PLAIN, 12f));
		evidenceLabel.setForeground(MAPINK2);
		// Let long evidence text clip before any header controls at narrow window sizes.
		evidenceLabel.setHorizontalAlignment(JLabel.RIGHT);
		header.add(evidenceLabel, BorderLayout.CENTER);
		resync.setName("pf-ascent-resync");
		resync.addActionListener(e -> requestResync());
		left.add(resync, 2);
		maximize = new HeaderButton("⛶ Maximize", "Fill the screen (or double-click the header)");
		maximize.setName("pf-ascent-maximize");
		maximize.addActionListener(e -> toggleMaximized());
		right.add(maximize);
		header.add(right, BorderLayout.EAST);
		MouseAdapter headerClicks = new MouseAdapter() {
			@Override public void mouseClicked(MouseEvent e) { if (e.getClickCount() == 2 && e.getButton() == MouseEvent.BUTTON1) toggleMaximized(); }
		};
		for (JComponent c : new JComponent[]{header, left, right, brand, goalLabel, evidenceLabel}) c.addMouseListener(headerClicks);
		add(header, BorderLayout.NORTH);
		// ---- stage
		stage.add(canvas, JLayeredPane.DEFAULT_LAYER);
		for (JComponent o : new JComponent[]{railPanel, navPanel, legendPanel, focusBar}) stage.add(o, JLayeredPane.PALETTE_LAYER);
		toast.setOpaque(false);
		toast.setForeground(MAPINK);
		toast.setFont(sans(Font.PLAIN, 13f));
		toast.setHorizontalAlignment(JLabel.CENTER);
		toast.setVisible(false);
		JPanel toastBox = new Overlay();
		toastBox.setLayout(new BorderLayout());
		toastBox.setBorder(BorderFactory.createEmptyBorder(7, 14, 7, 14));
		toastBox.add(toast);
		toastBox.setVisible(false);
		toastBox.setName("pf-ascent-toast");
		stage.add(toastBox, JLayeredPane.POPUP_LAYER);
		buildNav();
		focusBar.setVisible(false);
		focusBar.setName("pf-ascent-focusbar");
		railPanel.setName("pf-ascent-rail");
		legendPanel.setName("pf-ascent-legend");
		add(stage, BorderLayout.CENTER);
		// ---- journal
		JPanel tabRow = new JPanel(new TabRowLayout()) {
			@Override protected void paintComponent(Graphics g) { super.paintComponent(g); g.setColor(RULE); g.fillRect(0, getHeight() - 1, getWidth(), 1); }
		};
		tabRow.setOpaque(false);
		tabRow.setBorder(BorderFactory.createEmptyBorder(10, 18, 0, 8));
		for (AscentState.Tab t : AscentState.Tab.values()) {
			Tab b = new Tab(t == AscentState.Tab.EXPEDITION ? "Expedition" : t == AscentState.Tab.WAYPOINT ? "Waypoint" : "Ledger");
			b.setName("pf-ascent-tab-" + t.name().toLowerCase(java.util.Locale.ROOT));
			b.addActionListener(e -> tab(t));
			tabs.put(t, b);
			tabRow.add(b);
		}
		journal.add(tabRow, BorderLayout.NORTH);
		journalScroll = new JScrollPane(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
		journalScroll.setBorder(null);
		journalScroll.setOpaque(false);
		journalScroll.getViewport().setOpaque(false);
		journalScroll.getVerticalScrollBar().setUnitIncrement(18);
		journal.add(journalScroll, BorderLayout.CENTER);
		JPanel journalFrame = new JournalPaper();
		journalFrame.setLayout(new BorderLayout());
		journalFrame.add(journal);
		journal.setOpaque(false);
		journalFrame.setName("pf-ascent-journal");
		add(journalFrame, BorderLayout.EAST);
		// ---- search field (kept across renders so typing never loses focus)
		search.setName("pf-ascent-search");
		search.setFont(sans(Font.PLAIN, 13.5f));
		search.setForeground(INK);
		search.setBackground(new Color(0xe6d4ad));
		search.setCaretColor(INK);
		search.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(0x8f744a)), BorderFactory.createEmptyBorder(6, 8, 6, 8)));
		search.getAccessibleContext().setAccessibleName("Search the ledger");
		search.getDocument().addDocumentListener(new DocumentListener() {
			@Override public void insertUpdate(DocumentEvent e) { queryChanged(); }
			@Override public void removeUpdate(DocumentEvent e) { queryChanged(); }
			@Override public void changedUpdate(DocumentEvent e) { queryChanged(); }
		});
		// ---- input
		MouseAdapter mouse = new MouseAdapter() {
			@Override public void mousePressed(MouseEvent e) { canvas.requestFocusInWindow(); dragX = e.getX(); dragY = e.getY(); dragTx = canvas.tx; dragTy = canvas.ty; dragged = false; }
			@Override public void mouseDragged(MouseEvent e) {
				if (!dragged && Math.hypot(e.getX() - dragX, e.getY() - dragY) < 5) return;
				dragged = true;
				canvas.setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
				canvas.tx = dragTx + e.getX() - dragX;
				canvas.ty = dragTy + e.getY() - dragY;
				cameraMoved();
			}
			@Override public void mouseReleased(MouseEvent e) { canvas.setCursor(Cursor.getDefaultCursor()); }
			@Override public void mouseClicked(MouseEvent e) { if (!dragged && e.getButton() == MouseEvent.BUTTON1) clicked(canvas.hit(e.getX(), e.getY()), e.getClickCount()); }
			@Override public void mouseMoved(MouseEvent e) { canvas.setCursor(Cursor.getPredefinedCursor(canvas.hit(e.getX(), e.getY()) != null ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR)); }
			@Override public void mouseWheelMoved(MouseWheelEvent e) {
				if (e.isControlDown() || e.isMetaDown()) zoomAt(Math.exp(-e.getPreciseWheelRotation() * 0.12), e.getX(), e.getY());
				else if (e.isShiftDown()) { canvas.tx -= e.getPreciseWheelRotation() * 60; cameraMoved(); }
				else { canvas.ty -= e.getPreciseWheelRotation() * 60; cameraMoved(); }
			}
		};
		canvas.addMouseListener(mouse);
		canvas.addMouseMotionListener(mouse);
		canvas.addMouseWheelListener(mouse);
		bindKeys();
		canvas.addComponentListener(new ComponentAdapter() {
			@Override public void componentResized(ComponentEvent e) { resized(); }
		});
		anim = new Timer(80, e -> {
			if (!isShowing() || model == null) return;
			canvas.phase += 1.4;
			Rectangle r = canvas.animatedBounds();
			if (r != null) canvas.repaint(r);
		});
		toastTimer = new Timer(2800, e -> { toast.setVisible(false); toast.getParent().setVisible(false); });
		toastTimer.setRepeats(false);
		session.onChange(onSession);
		sessionChanged();
	}

	/** Refresh through the owning route. Only normal onSnapshot events may change the plan. */
	private void requestResync() {
		if (disposed || pending != null || !session.signedIn() || session.demo()) return;
		Timer token = new Timer(10000, e -> finishResync((Timer) e.getSource(), false));
		token.setRepeats(false);
		pending = token;
		resync.setEnabled(false);
		token.start();
		try {
			if (!request.test(ok -> finishResync(token, Boolean.TRUE.equals(ok)))) finishResync(token, false);
		} catch (RuntimeException unavailable) {
			finishResync(token, false);
		}
	}

	private void finishResync(Timer token, boolean dispatched) {
		if (disposed || token != pending) return;
		token.stop();
		pending = null;
		resync.setEnabled(true);
		if (session.signedIn() && !session.demo())
			toast(dispatched ? "Account read requested. Open bank for fresh stock." : "Resync unavailable. Try again.");
	}

	void dispose() {
		disposed = true;
		if (pending != null) pending.stop();
		pending = null;
		session.removeListener(onSession);
		anim.stop();
		toastTimer.stop();
		// The page is going (log-out, world hop, another account): the window stays, showing nothing from any account.
		AscentWindow.park(this);
		dialog = null;
	}

	/** Opens (or brings back) the atlas window, optionally on one waypoint. Explicit player action only. */
	void showAtlas(Window owner, String select) {
		JFrame d = AscentWindow.get(owner);
		if (d == null) return;
		boolean wasVisible = d.isVisible() && d.getContentPane() == this;
		dialog = AscentWindow.attach(this);
		AscentWindow.onStateChange(this::updateMaximize);
		updateMaximize();
		if ((dialog.getExtendedState() & java.awt.Frame.ICONIFIED) != 0) dialog.setExtendedState(dialog.getExtendedState() & ~java.awt.Frame.ICONIFIED);
		dialog.setVisible(true);
		dialog.toFront();
		anim.start();
		if (select != null) SwingUtilities.invokeLater(() -> go(select, null));
		else if (!wasVisible && session.ascentState().selected != null) SwingUtilities.invokeLater(() -> showOnMap(session.ascentState().selected));
	}

	boolean isOpen() { return dialog != null && dialog.isVisible() && dialog.getContentPane() == this; }

	/**
	 * Takes over the atlas window left open across a log-out or world hop. It is already on screen, so it is not
	 * raised or focused; the account's saved view comes back with its state. False when there is nothing to take.
	 */
	boolean resumeOpenWindow() {
		if (!AscentWindow.waiting()) return false;
		dialog = AscentWindow.attach(this);
		AscentWindow.onStateChange(this::updateMaximize);
		cameraGoal = null;
		updateMaximize();
		anim.start();
		return true;
	}

	private void updateMaximize() {
		boolean max = AscentWindow.maximized();
		maximize.setText(safe(sans(Font.PLAIN, 13f), max ? "❐ Restore" : "⛶ Maximize"));
		maximize.setToolTipText(max ? "Back to the previous window size" : "Fill the screen (or double-click the header)");
	}

	private void toggleMaximized() { AscentWindow.toggleMaximized(); updateMaximize(); }

	// ------------------------------------------------------------------ host

	@Override public AscentModel model() { return model; }
	@Override public AscentLayout atlasLayout() { return layout; }
	@Override public AscentState state() { return session.ascentState(); }

	@Override public BufferedImage sprite(String key) {
		BufferedImage b = sprites.get(key);
		if (b != null) return b;
		NativeSprite s;
		try { s = NativeSprite.valueOf(key); } catch (IllegalArgumentException missing) { return null; }
		b = ui.assets().nativeSprite(s, () -> SwingUtilities.invokeLater(() -> { sprites.remove(key); repaint(); }));
		if (b != null) sprites.put(key, b);
		return b;
	}

	@Override public BufferedImage item(int id) { return ui.assets().itemIcon(id, 1, () -> SwingUtilities.invokeLater(this::repaint)); }

	// ------------------------------------------------------------------ model and layout

	private void sessionChanged() {
		AscentModel next = session.ascent();
		boolean goalChanged = next == null || model == null || !Objects.equals(next.goalId, model.goalId);
		model = next;
		AscentState s = state();
		if (model != null && s.selected != null && !model.exists(s.selected)) s.selected = null;
		if (model != null && s.focus != null) s.focus = model.exists(s.focus.id) ? s.focus.with(s.focus.id, model.branch(s.focus.id)) : null;
		relayout(goalChanged);
		refreshHeader();
		renderJournal(false);
	}

	private void refreshHeader() {
		resync.setVisible(session.signedIn() && !session.demo());
		if (model == null) {
			evidenceLabel.setToolTipText(null);
			goalLabel.setText(session.signedIn() ? "Planning…" : "Signed out");
			evidenceLabel.setText(session.signedIn() ? "" : "Sign in to see your own climb. Nothing from another account is shown.");
			accountLabel.setText("");
			previewChip.setVisible(false);
			return;
		}
		goalLabel.setText(AscentModel.splitGoal(model.goalLabel)[0]);
		accountLabel.setText(session.demo() ? "PLAYTEST FIXTURE" : "");
		boolean quests = Boolean.TRUE.equals(model.evidence.get("questsComplete"));
		Object note = model.evidence.get("bankNote");
		evidenceLabel.setText((quests ? "Quest list read" : "Quest list not fully read") + " · "
			+ (Boolean.TRUE.equals(model.evidence.get("bank")) ? "bank " + (note == null ? "read" : note) : "bank not seen yet") + " · "
			+ (Boolean.TRUE.equals(model.evidence.get("carriedComplete")) ? "gear seen, not assessed" : "gear not read"));
		evidenceLabel.setToolTipText(evidenceLabel.getText());
		previewChip.setVisible(!state().previews.isEmpty());
	}

	private void relayout(boolean resetCamera) {
		if (model == null) { layout = null; layoutKey = null; canvas.repaint(); updateOverlays(); return; }
		double w = canvas.getWidth() > 0 ? canvas.getWidth() : 1000;
		AscentState s = state();
		layout = new AscentLayout(model, w, s);
		layoutKey = model.goalId;
		canvas.invalidateTerrain();
		// The camera is fitted once the canvas has a real size (never before the window is laid out).
		if (resetCamera) cameraGoal = null;
		if (!model.goalId.equals(cameraGoal) && canvas.getHeight() > 0) { cameraGoal = model.goalId; fitStart(); }
		else canvas.clamp();
		updateOverlays();
		canvas.repaint();
	}

	private void resized() {
		if (model == null) return;
		double vh = canvas.getHeight();
		double wy = (vh / 2 - canvas.ty) / canvas.k;
		double oldW = layout == null ? 0 : layout.width;
		layout = new AscentLayout(model, canvas.getWidth(), state());
		canvas.invalidateTerrain();
		if (layout.width != oldW) canvas.tx = (canvas.getWidth() - layout.width * canvas.k) / 2;
		canvas.ty = vh / 2 - wy * canvas.k;
		if (cameraGoal == null || !cameraGoal.equals(model.goalId)) { cameraGoal = model.goalId; fitStart(); }
		canvas.clamp();
		updateOverlays();
		canvas.repaint();
	}

	// ------------------------------------------------------------------ camera

	private void cameraMoved() {
		canvas.clamp();
		rememberView();
		updateRail();
		canvas.repaint();
	}

	/** Keeps where the player is looking (world centre and zoom), so a log-out and back returns to the same view. */
	private void rememberView() {
		if (model == null || canvas.getWidth() <= 0 || canvas.getHeight() <= 0) return;
		AscentState s = state();
		s.view = new double[]{canvas.k, (canvas.getWidth() / 2.0 - canvas.tx) / canvas.k, (canvas.getHeight() / 2.0 - canvas.ty) / canvas.k};
		s.viewGoal = model.goalId;
	}

	private void setCam(double k, double wx, double wy, double fy) {
		canvas.k = k;
		canvas.tx = canvas.getWidth() / 2.0 - k * wx;
		canvas.ty = canvas.getHeight() * fy - k * wy;
		cameraMoved();
	}

	private void fitStart() {
		if (layout == null || canvas.getHeight() <= 0) return;
		AscentState st = state();
		if (st.view != null && model.goalId.equals(st.viewGoal)) {   // this account was here before: same view again
			canvas.k = st.view[0];
			canvas.tx = canvas.getWidth() / 2.0 - canvas.k * st.view[1];
			canvas.ty = canvas.getHeight() / 2.0 - canvas.k * st.view[2];
			cameraMoved();
			return;
		}
		double vh = canvas.getHeight();
		double top = layout.summitY - 140, bot = model.summitReached() ? layout.maxY - 20 : layout.campY + 70;
		double k = Math.min(1, (vh - 70) / (bot - top));
		if (k >= 0.86) { canvas.k = k; canvas.tx = canvas.getWidth() / 2.0 - layout.cx * k; canvas.ty = vh - 70 - bot * k; cameraMoved(); return; }
		canvas.k = 1;
		goCamp();
	}

	void goCamp() { if (layout != null) setCam(canvas.k, layout.cx, layout.campY, Math.max(0.6, (canvas.getHeight() - 130.0) / Math.max(1, canvas.getHeight()))); }
	void goSummit() { if (layout != null) setCam(canvas.k, layout.cx, layout.summitY, 0.32); }

	void goLow() {
		if (layout == null) return;
		if (model.done.isEmpty() && model.skills.stream().noneMatch(t -> t.done && !t.preview)) { toast("Nothing completed on this journey yet. The road behind is still empty."); return; }
		if (!state().road) { state().road = true; relayout(false); }
		setCam(canvas.k, layout.cx, 260, 0.38);
	}

	void zoomAt(double f, double sx, double sy) {
		double k = Math.max(0.42, Math.min(1.6, canvas.k * f));
		Point2D w = canvas.toWorld(sx, sy);
		canvas.k = k;
		canvas.tx = sx - k * w.getX();
		canvas.ty = sy - k * w.getY();
		cameraMoved();
	}

	private void fitBox(List<String> ids, double minK) {
		if (layout == null || ids.isEmpty()) return;
		double x0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y0 = Double.MAX_VALUE, y1 = -Double.MAX_VALUE;
		for (String id : ids) { double[] p = layout.at(id); if (p == null) continue; x0 = Math.min(x0, p[0]); x1 = Math.max(x1, p[0]); y0 = Math.min(y0, p[1]); y1 = Math.max(y1, p[1]); }
		if (x0 == Double.MAX_VALUE) return;
		x0 -= 110; x1 += 110; y0 -= 110; y1 += 100;
		double vw = canvas.getWidth(), vh = canvas.getHeight();
		double k = Math.max(minK, Math.min(1, Math.min((vw - 40) / (x1 - x0), (vh - 170) / (y1 - y0))));
		canvas.k = k;
		canvas.tx = vw / 2 - k * (x0 + x1) / 2;
		double cy = (y1 - y0) * k <= vh - 170 ? (y0 + y1) / 2 : y0 + (vh * 0.5 - 130) / k;
		canvas.ty = (vh + 60) / 2 - k * cy;
		cameraMoved();
	}

	private void showOnMap(String id) {
		double[] p = layout == null ? null : layout.at(id);
		if (p != null) setCam(canvas.k, p[0], p[1], 0.5);
	}

	// ------------------------------------------------------------------ actions

	private void clicked(Hit h, int clicks) {
		if (h == null) { if (clicks == 2) zoomAt(1.25, canvas.getWidth() / 2.0, canvas.getHeight() / 2.0); return; }
		AscentState s = state();
		switch (h.kind) {
			case NODE:
				if (h.id.equals(s.selected)) { s.selected = null; s.tab = AscentState.Tab.EXPEDITION; s.from = null; sharedChanged(); }
				else go(h.id, null);
				break;
			case SPOILS: go(h.id, null); jump("unlocks"); break;
			case MORE: s.expanded.add(h.id); relayout(false); break;
			case FOLD: s.expanded.remove(h.id); relayout(false); break;
			case SCOUT: scout(false); break;
			case SCOUT_ALL: scout(true); break;
			case ROAD_OPEN: s.road = true; relayout(false); break;
			case ROAD_FOLD: s.road = false; relayout(false); break;
			default: break;
		}
	}

	/** Shared state changed: tell the sidebar, re-render the journal and repaint. */
	private void sharedChanged() {
		session.ascentChanged();
	}

	@Override public void go(String id, String from) {
		if (model == null || !model.exists(id)) return;
		AscentState s = state();
		s.selected = id;
		s.tab = AscentState.Tab.WAYPOINT;
		s.from = from;
		boolean disclose = ensureVisible(id);
		if (disclose) relayout(false);
		sharedChanged();
		showOnMap(id);
		journalScroll.getVerticalScrollBar().setValue(0);
	}

	/** Scouts, expands or opens the road so a waypoint is on the map. True when disclosure changed. */
	private boolean ensureVisible(String id) {
		AscentState s = state();
		Track t = model.track(id);
		if (t != null) {
			if (t.done && !t.preview) { if (!s.road) { s.road = true; return true; } return false; }
			if (layout != null && layout.at(id) == null) { s.expanded.add("train"); return true; }
			return false;
		}
		AscentModel.Node n = model.node(id);
		if (n == null || id.equals(model.goalId) || !AscentModel.WAYPOINT.contains(n.kind)) return false;
		int k = model.legOf(id);
		boolean changed = false;
		if (k < 0) { if (!s.road && !model.done.isEmpty()) { s.road = true; changed = true; } return changed; }
		if (k > s.charted(model.legs.size())) { s.charted = k; changed = true; toast("Scouted ahead to reveal " + n.label + "."); }
		List<String> leg = k < model.legs.size() ? model.legs.get(k) : Collections.emptyList();
		if (leg.size() > AscentLayout.CAP && leg.indexOf(id) >= AscentLayout.CAP - 1 && s.expanded.add(String.valueOf(k))) changed = true;
		return changed;
	}

	@Override public void show(String id) { showOnMap(id); }

	@Override public void focus(String id) {
		AscentState s = state();
		if (model == null || !model.exists(id)) return;
		Set<String> set = model.branch(id);
		if (s.focus != null) s.focus = s.focus.with(id, set);
		else s.focus = new AscentState.Focus(id, set, s.charted, s.expandedCopy(), s.road, s.selected, s.tab, new double[]{canvas.tx, canvas.ty, canvas.k});
		int maxLeg = 0;
		for (String x : set) {
			Track t = model.track(x);
			if (t != null) continue;
			AscentModel.Node n = model.node(x);
			if (n == null || x.equals(model.goalId) || !AscentModel.WAYPOINT.contains(n.kind)) continue;
			int k = model.legOf(x);
			if (k < 0) continue;
			maxLeg = Math.max(maxLeg, k);
			List<String> leg = model.legs.get(Math.min(k, model.legs.size() - 1));
			if (leg.size() > AscentLayout.CAP && leg.indexOf(x) >= AscentLayout.CAP - 1) s.expanded.add(String.valueOf(k));
		}
		for (String x : set) if (model.track(x) != null && !model.track(x).done) s.expanded.add("train");
		if (maxLeg > s.charted(model.legs.size())) s.charted = maxLeg;
		s.selected = id;
		s.tab = AscentState.Tab.WAYPOINT;
		relayout(false);
		sharedChanged();
		AscentModel.BranchStats st = model.branchStats(id, set);
		List<String> frame = new ArrayList<>(st.now);
		frame.add(id);
		fitBox(frame, 0.55);
		double[] p = layout.at(id);
		if (p != null && canvas.toWorld(0, 0).getY() > p[1] - 120) setCam(canvas.k, (canvas.getWidth() / 2.0 - canvas.tx) / canvas.k, p[1] + (canvas.getHeight() * 0.5 - 150) / canvas.k, 0.5);
	}

	@Override public void unfocus() {
		AscentState s = state();
		AscentState.Focus f = s.focus;
		if (f == null) return;
		s.focus = null;
		s.charted = f.charted;
		s.expanded.clear();
		s.expanded.addAll(f.expanded);
		s.road = f.road;
		s.selected = f.selected;
		s.tab = f.tab;
		relayout(false);
		canvas.tx = f.camera[0];
		canvas.ty = f.camera[1];
		canvas.k = f.camera[2];
		cameraMoved();
		sharedChanged();
		toast("Back on the full chart, where you left it.");
	}

	@Override public void lead(String id) {
		state().setLead(model.goalId, id);
		sharedChanged();
		toast(id == null ? "Lead cleared." : "⌖ Marked as your lead. The planner's suggestion is unchanged.");
	}

	@Override public void preview(String skill, int level) {
		session.preview(skill, level);
		toast(level > 0 ? "◆ Preview: " + AscentModel.title(skill) + " at " + level + ". The planner re-planned; nothing on the account changed."
			: "Preview cleared. Back to verified evidence.");
	}

	@Override public void scout(boolean all) {
		if (model == null) return;
		AscentState s = state();
		int before = s.charted(model.legs.size());
		s.charted = all ? model.legs.size() - 1 : Math.min(model.legs.size() - 1, before + 1);
		relayout(false);
		if (all) {
			double k = Math.max(0.42, Math.min(1, (canvas.getHeight() - 80) / (layout.campY - layout.summitY + 300)));
			setCam(k, layout.cx, (layout.summitY + layout.campY) / 2, 0.5);
			toast("The whole climb is charted. Zoom in to read any leg.");
			return;
		}
		for (AscentLayout.LegInfo li : layout.legs) if (li.leg == before + 1) {
			setCam(canvas.k, layout.cx, (li.y0 + li.y1) / 2, 0.5);
			toast("Leg " + AscentModel.ROMAN[Math.min(li.leg + 1, 20)] + " charted: " + li.all.size() + (li.all.size() == 1 ? " waypoint." : " waypoints."));
		}
	}

	@Override public void tab(AscentState.Tab t) {
		AscentState s = state();
		if (t == AscentState.Tab.WAYPOINT && s.selected == null) return;
		s.tab = t;
		renderJournal(true);
		if (t == AscentState.Tab.LEDGER) SwingUtilities.invokeLater(() -> journalScroll.getVerticalScrollBar().setValue(s.ledgerScroll));
	}

	@Override public void back(String from) {
		AscentState s = state();
		s.from = null;
		if ("lg".equals(from)) { s.tab = AscentState.Tab.LEDGER; renderJournal(true); SwingUtilities.invokeLater(() -> { journalScroll.getVerticalScrollBar().setValue(s.ledgerScroll); if (!s.query.isEmpty()) search.requestFocusInWindow(); }); }
		else { s.tab = AscentState.Tab.EXPEDITION; renderJournal(true); }
	}

	@Override public void jump(String anchor) {
		SwingUtilities.invokeLater(() -> {
			JComponent c = anchors == null ? null : anchors.get(anchor);
			if (c == null) return;
			Rectangle r = SwingUtilities.convertRectangle(c.getParent(), c.getBounds(), journalScroll.getViewport().getView());
			journalScroll.getVerticalScrollBar().setValue(Math.max(0, r.y - 6));
		});
	}

	@Override public void filter(Filter f) { state().filter = f; if (state().tab == AscentState.Tab.LEDGER) refreshLedgerResults(); }

	@Override public void openRoad() { goLow(); }

	@Override public void spoilers(boolean on) { state().spoilers = on; renderJournal(false); }

	// ------------------------------------------------------------------ journal

	private Map<String, JComponent> anchors;

	private void renderJournal(boolean resetScroll) {
		AscentState s = state();
		if (model == null) {
			AscentKit.Page p = new AscentKit.Page(8);
			p.add(new Para(session.signedIn() ? "Planning your climb…" : "Sign in to plan from your own account.", serif(Font.BOLD, 20f), INK));
			if (!session.signedIn()) p.add(new Para("Pathfinder never shows a previous account or sample data while you are signed out.", sans(Font.PLAIN, 13f), INK2));
			journalScroll.setViewportView(p);
			for (Tab t : tabs.values()) t.setEnabled(false);
			return;
		}
		for (Tab t : tabs.values()) t.setEnabled(true);
		if (s.tab == AscentState.Tab.WAYPOINT && (s.selected == null || !model.exists(s.selected))) s.tab = AscentState.Tab.EXPEDITION;
		int charted = s.charted(model.legs.size());
		AscentJournal j = new AscentJournal(model, s, charted, self);
		String key = s.tab + "|" + s.selected + "|" + s.from;
		int keep = journalScroll.getVerticalScrollBar().getValue();
		boolean same = key.equals(pageKey) && !resetScroll;
		pageKey = key;
		JComponent page;
		if (s.tab == AscentState.Tab.LEDGER) {
			if (!Objects.equals(search.getText(), s.query)) search.setText(s.query);
			ledgerPage = j.ledgerHead(search);
			ledgerHeadCount = ledgerPage.getComponentCount();
			for (JComponent c : j.ledgerResults()) ledgerPage.add(c);
			page = ledgerPage;
		} else {
			ledgerPage = null;
			page = s.tab == AscentState.Tab.WAYPOINT ? j.waypoint(s.selected) : j.expedition();
		}
		anchors = j.anchors;
		journalScroll.setViewportView(page);
		journalScroll.revalidate();
		if (same) SwingUtilities.invokeLater(() -> journalScroll.getVerticalScrollBar().setValue(keep));
		Tab wp = tabs.get(AscentState.Tab.WAYPOINT);
		String name = s.selected == null ? "Waypoint" : model.name(s.selected);
		wp.setText(name);                 // TabRowLayout shrinks this tab and the button ellipsizes it, at any width
		wp.setToolTipText(s.selected == null ? null : name);
		wp.getParent().revalidate();
		wp.setEnabled(s.selected != null);
		for (Map.Entry<AscentState.Tab, Tab> e : tabs.entrySet()) e.getValue().selected = e.getKey() == s.tab;
		repaint();
		canvas.repaint();
		updateOverlays();
	}

	private void queryChanged() {
		AscentState s = state();
		if (Objects.equals(s.query, search.getText())) return;
		s.query = search.getText();
		refreshLedgerResults();
	}

	private void refreshLedgerResults() {
		if (ledgerPage == null || model == null) { renderJournal(false); return; }
		while (ledgerPage.getComponentCount() > ledgerHeadCount) ledgerPage.remove(ledgerPage.getComponentCount() - 1);
		AscentJournal j = new AscentJournal(model, state(), state().charted(model.legs.size()), self);
		for (JComponent c : j.ledgerResults()) ledgerPage.add(c);
		ledgerPage.revalidate();
		ledgerPage.repaint();
	}

	// ------------------------------------------------------------------ overlays

	private void buildNav() {
		navPanel.setLayout(new FlowLayout(FlowLayout.CENTER, 0, 0));
		navPanel.setName("pf-ascent-nav");
		navPanel.add(navButton("◉  Back to camp", "Return to where you stand (Home)", this::goCamp, "pf-ascent-camp"));
		navPanel.add(navButton("☁  Scout ahead", "Reveal the next leg hidden in cloud", () -> scout(false), "pf-ascent-scout"));
		navPanel.add(navButton("▲  Summit", "Look at the destination (End)", this::goSummit, "pf-ascent-summit"));
		navPanel.add(navButton("▼  Road behind", "What you have already accomplished", this::goLow, "pf-ascent-low"));
		navPanel.add(navButton("−", "Zoom out", () -> zoomAt(1 / 1.2, canvas.getWidth() / 2.0, canvas.getHeight() / 2.0), "pf-ascent-zoom-out"));
		navPanel.add(navButton("+", "Zoom in", () -> zoomAt(1.2, canvas.getWidth() / 2.0, canvas.getHeight() / 2.0), "pf-ascent-zoom-in"));
	}

	private JButton navButton(String text, String tip, Runnable r, String name) {
		JButton b = new FlatButton(text);
		b.setText(safe(b.getFont(), text));
		b.setToolTipText(tip);
		b.setName(name);
		b.getAccessibleContext().setAccessibleName(tip);
		b.addActionListener(e -> r.run());
		return b;
	}

	private void updateOverlays() {
		AscentState s = state();
		// rail
		railPanel.removeAll();
		railPanel.setLayout(new javax.swing.BoxLayout(railPanel, javax.swing.BoxLayout.Y_AXIS));
		railPanel.setBorder(BorderFactory.createEmptyBorder(7, 6, 7, 8));
		JLabel rt = new JLabel("ELEVATION");
		rt.setFont(sans(Font.BOLD, 10f));
		rt.setForeground(BRONZE);
		rt.setBorder(BorderFactory.createEmptyBorder(0, 4, 4, 0));
		railPanel.add(rt);
		if (layout != null) {
			List<Mark> marks = new ArrayList<>(layout.marks);
			marks.sort((a, b) -> Double.compare(a.y, b.y));
			for (Mark mk : marks) railPanel.add(new RailButton(mk));
		}
		// nav
		for (Component c : navPanel.getComponents()) if ("pf-ascent-scout".equals(c.getName())) c.setEnabled(layout != null && layout.fog != null);
		// focus bar
		focusBar.removeAll();
		if (s.focus != null && model != null) {
			AscentModel.BranchStats st = model.branchStats(s.focus.id, s.focus.set);
			focusBar.setLayout(new BorderLayout(14, 0));
			focusBar.setBorder(BorderFactory.createEmptyBorder(7, 14, 7, 8));
			JLabel t = new JLabel("<html><span style='font-size:8pt;color:#b98a4a'>BRANCH FOCUS</span><br><b style='font-size:11.5pt;color:#f3e3bd'>"
				+ esc(model.name(s.focus.id) + (model.track(s.focus.id) != null ? " training" : "")) + "</b><br><span style='color:#c8ad7c'>"
				+ st.waypoints.size() + (st.waypoints.size() == 1 ? " open waypoint" : " open waypoints") + " · " + st.skills.size() + (st.skills.size() == 1 ? " skill" : " skills")
				+ " · </span><span style='color:#9ed9b2'>" + st.now.size() + " can start now</span></html>");
			t.setFont(sans(Font.PLAIN, 11.5f));
			focusBar.add(t, BorderLayout.CENTER);
			JButton ret = new PrimaryButton("↩ Return to full chart");
			ret.setName("pf-ascent-return");
			ret.addActionListener(e -> unfocus());
			focusBar.add(ret, BorderLayout.EAST);
			focusBar.setVisible(true);
		} else focusBar.setVisible(false);
		// legend
		legendPanel.removeAll();
		legendPanel.setLayout(new BorderLayout());
		legendPanel.add(new Legend());
		stage.doLayout();
		updateRail();
		stage.revalidate();
		stage.repaint();
	}

	private static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;"); }

	private void updateRail() {
		if (layout == null) return;
		double y0 = canvas.toWorld(0, 0).getY(), y1 = canvas.toWorld(0, canvas.getHeight()).getY();
		for (Component c : railPanel.getComponents()) if (c instanceof RailButton) { RailButton b = (RailButton) c; boolean v = b.mark.y >= y0 && b.mark.y <= y1; if (v != b.inView) { b.inView = v; b.repaint(); } }
	}

	private void rail(Mark mk) {
		if (layout == null) return;
		String a = mk.action;
		if ("camp".equals(a)) goCamp();
		else if ("summit".equals(a)) goSummit();
		else if ("low".equals(a)) goLow();
		else if ("scout".equals(a) && layout.fog != null) setCam(canvas.k, layout.cx, (layout.fog.y0 + layout.fog.y1) / 2, 0.45);
		else setCam(canvas.k, layout.cx, mk.y, 0.5);
	}

	void toast(String msg) {
		toast.setText(msg);
		toast.setVisible(true);
		toast.getParent().setVisible(true);
		stage.doLayout();
		toastTimer.restart();
	}

	private void bindKeys() {
		bind(KeyEvent.VK_UP, 0, "up", () -> { canvas.ty += 90; cameraMoved(); });
		bind(KeyEvent.VK_DOWN, 0, "down", () -> { canvas.ty -= 90; cameraMoved(); });
		bind(KeyEvent.VK_LEFT, 0, "left", () -> { canvas.tx += 90; cameraMoved(); });
		bind(KeyEvent.VK_RIGHT, 0, "right", () -> { canvas.tx -= 90; cameraMoved(); });
		bind(KeyEvent.VK_EQUALS, 0, "zin", () -> zoomAt(1.15, canvas.getWidth() / 2.0, canvas.getHeight() / 2.0));
		bind(KeyEvent.VK_ADD, 0, "zin2", () -> zoomAt(1.15, canvas.getWidth() / 2.0, canvas.getHeight() / 2.0));
		bind(KeyEvent.VK_MINUS, 0, "zout", () -> zoomAt(1 / 1.15, canvas.getWidth() / 2.0, canvas.getHeight() / 2.0));
		bind(KeyEvent.VK_SUBTRACT, 0, "zout2", () -> zoomAt(1 / 1.15, canvas.getWidth() / 2.0, canvas.getHeight() / 2.0));
		bind(KeyEvent.VK_HOME, 0, "home", this::goCamp);
		bind(KeyEvent.VK_END, 0, "end", this::goSummit);
		bind(KeyEvent.VK_ESCAPE, 0, "esc", () -> {
			AscentState s = state();
			if (s.focus != null) unfocus();
			else if (s.selected != null) { s.selected = null; s.tab = AscentState.Tab.EXPEDITION; sharedChanged(); }
		});
	}

	private void bind(int key, int mods, String name, Runnable r) {
		canvas.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(key, mods), name);
		canvas.getActionMap().put(name, new AbstractAction() {
			private static final long serialVersionUID = 1L;
			@Override public void actionPerformed(java.awt.event.ActionEvent e) { r.run(); }
		});
	}

	// ------------------------------------------------------------------ test hooks

	AscentCanvas canvas() { return canvas; }
	JScrollPane journalScroll() { return journalScroll; }
	JTextField search() { return search; }
	JPanel focusBar() { return focusBar; }
	JLabel toastLabel() { return toast; }

	/** Lays the panel out at a size without a window (headless reviews and tests). */
	void layoutAt(int w, int h) {
		setSize(w, h);
		doLayoutDeep(this);
		resized();
		renderJournal(false);
		doLayoutDeep(this);
	}

	private static void doLayoutDeep(Component c) {
		c.doLayout();
		if (c instanceof java.awt.Container) for (Component k : ((java.awt.Container) c).getComponents()) doLayoutDeep(k);
	}

	// ------------------------------------------------------------------ components

	/** Map stage: the canvas fills it; overlays float at fixed anchors and never cover each other. */
	private final class Stage extends JLayeredPane {
		Stage() { setOpaque(true); setBackground(DESK); }
		@Override public void doLayout() {
			int w = getWidth(), h = getHeight();
			canvas.setBounds(0, 0, w, h);
			boolean narrow = w < 700;
			Dimension rp = railPanel.getPreferredSize();
			railPanel.setVisible(!narrow && layout != null);
			railPanel.setBounds(w - rp.width - 12, 14, rp.width, Math.min(rp.height, h - 90));
			Dimension np = navPanel.getPreferredSize();
			int nw = Math.min(np.width, w - 24);
			navPanel.setBounds((w - nw) / 2, h - np.height - 14, nw, np.height);
			Dimension lp = legendPanel.getPreferredSize();
			boolean legendFits = w - nw >= 2 * (lp.width + 24);
			int ly = legendFits ? h - lp.height - 14 : h - np.height - 22 - lp.height;
			legendPanel.setVisible(w >= 820 && layout != null);
			legendPanel.setBounds(12, ly, lp.width, lp.height);
			if (focusBar.isVisible()) {
				Dimension fp = focusBar.getPreferredSize();
				int maxW = narrow ? w - 24 : w - (railPanel.isVisible() ? railPanel.getWidth() + 40 : 24) - 24;
				int fw = Math.min(fp.width, maxW);
				int fx = narrow ? 12 : Math.max(12, Math.min((w - fw) / 2, w - railPanel.getWidth() - 36 - fw));
				focusBar.setBounds(fx, 12, fw, fp.height);
			}
			Component tb = toast.getParent();
			if (tb != null && tb.isVisible()) {
				Dimension tp = tb.getPreferredSize();
				int tw = Math.min(tp.width, Math.min(560, w - 40));
				int top = focusBar.isVisible() ? focusBar.getY() + focusBar.getHeight() + 8 : 14;
				tb.setBounds((w - tw) / 2, top, tw, tp.height);
			}
		}
	}

	/** Dark leather overlay panel with a bronze edge. */
	static class Overlay extends JPanel {
		Overlay() { setOpaque(false); }
		@Override protected void paintComponent(Graphics g0) {
			Graphics2D g = (Graphics2D) g0.create();
			smooth(g);
			RoundRectangle2D r = new RoundRectangle2D.Double(0.5, 0.5, getWidth() - 1, getHeight() - 1, 12, 12);
			g.setPaint(new GradientPaint(0, 0, new Color(33, 22, 13, 246), 0, getHeight(), new Color(20, 13, 8, 246)));
			g.fill(r);
			g.setColor(new Color(0x4d3721));
			g.draw(r);
			g.dispose();
		}
	}

	/** Header strip: oiled leather with a stitched rule. */
	static final class Leather extends JPanel {
		Leather(java.awt.LayoutManager l) { super(l); setOpaque(true); }
		@Override protected void paintComponent(Graphics g0) {
			Graphics2D g = (Graphics2D) g0.create();
			smooth(g);
			g.setPaint(new GradientPaint(0, 0, new Color(0x2a1c11), 0, getHeight(), new Color(0x160e08)));
			g.fillRect(0, 0, getWidth(), getHeight());
			g.setColor(alpha(BRONZE, 0.25));
			g.fillRect(0, getHeight() - 1, getWidth(), 1);
			g.setColor(alpha(new Color(0xc99b58), 0.28));
			g.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 4, new float[]{4, 3}, 0));
			g.drawLine(8, getHeight() - 5, getWidth() - 8, getHeight() - 5);
			g.dispose();
		}
	}

	/** The journal's candlelit vellum page with a leather spine. */
	static final class JournalPaper extends JPanel {
		JournalPaper() { setOpaque(true); }
		@Override public Dimension getPreferredSize() {
			int total = getParent() == null ? 1300 : getParent().getWidth();
			return new Dimension(Math.max(300, Math.min(400, (int) (total * 0.31))), 100);
		}
		@Override protected void paintComponent(Graphics g0) {
			Graphics2D g = (Graphics2D) g0.create();
			int w = getWidth(), h = getHeight();
			g.setPaint(new java.awt.LinearGradientPaint(0, 0, w, 0, new float[]{0, 0.02f, 0.06f, 0.12f, 0.92f, 1f},
				new Color[]{new Color(0x120b06), new Color(0x3d2a19), new Color(0xa98d5e), PAGE2, PAGE, new Color(0xc2a676)}));
			g.fillRect(0, 0, w, h);
			g.setPaint(new java.awt.RadialGradientPaint(new Point2D.Double(w / 2.0, 0), (float) Math.max(w, 200), new float[]{0, 1},
				new Color[]{new Color(255, 240, 205, 70), new Color(255, 240, 205, 0)}));
			g.fillRect(0, 0, w, Math.min(h, 400));
			g.setPaint(new java.awt.RadialGradientPaint(new Point2D.Double(w, h), (float) Math.max(w, 200), new float[]{0, 1},
				new Color[]{new Color(92, 58, 24, 80), new Color(92, 58, 24, 0)}));
			g.fillRect(0, Math.max(0, h - 500), w, Math.min(h, 500));
			g.setColor(Color.BLACK);
			g.fillRect(0, 0, 1, h);
			g.dispose();
		}
	}

	/** Header button: dark leather, bronze edge. */
	static class HeaderButton extends JButton {
		private static final long serialVersionUID = 1L;
		HeaderButton(String text, String tip) {
			super(safe(sans(Font.PLAIN, 13f), text));
			setToolTipText(tip);
			setFocusPainted(false);
			setContentAreaFilled(false);
			setBorderPainted(false);
			setOpaque(false);
			setForeground(MAPINK);
			setFont(sans(Font.PLAIN, 13f));
			setMargin(new Insets(6, 11, 6, 11));
			setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		}
		@Override protected void paintComponent(Graphics g0) {
			Graphics2D g = (Graphics2D) g0.create();
			smooth(g);
			RoundRectangle2D r = new RoundRectangle2D.Double(0.5, 0.5, getWidth() - 1, getHeight() - 1, 9, 9);
			boolean hl = getModel().isRollover() || hasFocus();
			g.setPaint(new GradientPaint(0, 0, new Color(0x33241a), 0, getHeight(), new Color(0x1d140c)));
			g.fill(r);
			g.setColor(hl ? BRONZE : new Color(0x4d3721));
			g.draw(r);
			g.dispose();
			super.paintComponent(g0);
		}
	}

	/** Bronze primary button (focus bar return). */
	static final class PrimaryButton extends JButton {
		private static final long serialVersionUID = 1L;
		PrimaryButton(String text) {
			super(safe(sans(Font.BOLD, 13f), text));
			setFocusPainted(false);
			setContentAreaFilled(false);
			setBorderPainted(false);
			setOpaque(false);
			setForeground(new Color(0x1a0f06));
			setFont(sans(Font.BOLD, 13f));
			setMargin(new Insets(7, 12, 7, 12));
			setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		}
		@Override protected void paintComponent(Graphics g0) {
			Graphics2D g = (Graphics2D) g0.create();
			smooth(g);
			RoundRectangle2D r = new RoundRectangle2D.Double(0.5, 0.5, getWidth() - 1, getHeight() - 1, 10, 10);
			boolean hl = getModel().isRollover() || hasFocus();
			g.setPaint(new GradientPaint(0, 0, hl ? new Color(0xd9ab63) : new Color(0xc99a55), 0, getHeight(), hl ? new Color(0x9d7238) : new Color(0x8f6730)));
			g.fill(r);
			g.setColor(BRONZE_HI);
			g.draw(r);
			g.dispose();
			super.paintComponent(g0);
		}
	}

	/** Navigation bar button. */
	static final class FlatButton extends JButton {
		private static final long serialVersionUID = 1L;
		FlatButton(String text) {
			super(text);
			setFocusPainted(false);
			setContentAreaFilled(false);
			setBorderPainted(false);
			setOpaque(false);
			setForeground(MAPINK);
			setFont(sans(Font.PLAIN, 13f));
			setMargin(new Insets(9, 13, 9, 13));
			setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		}
		@Override protected void paintComponent(Graphics g0) {
			Graphics2D g = (Graphics2D) g0.create();
			if (getModel().isRollover() && isEnabled() || hasFocus()) { g.setColor(new Color(0x33241a)); g.fillRoundRect(2, 2, getWidth() - 4, getHeight() - 4, 8, 8); }
			if (!isEnabled()) setForeground(alpha(MAPINK, 0.35)); else setForeground(MAPINK);
			g.dispose();
			super.paintComponent(g0);
		}
	}

	/** Journal tab. */
	/**
	 * One row of journal tabs that never wraps: Expedition and Ledger keep their natural width and the
	 * waypoint tab takes what is left (its label ellipsizes), so all three stay visible and clickable at any
	 * journal width. FlowLayout wrapped the Ledger tab onto a second row that BorderLayout.NORTH never showed.
	 */
	static final class TabRowLayout implements LayoutManager {
		private static final int GAP = 2;
		@Override public void addLayoutComponent(String name, Component comp) { }
		@Override public void removeLayoutComponent(Component comp) { }
		@Override public Dimension preferredLayoutSize(Container parent) {
			Insets in = parent.getInsets();
			int w = 0, h = 0;
			for (Component c : parent.getComponents()) { Dimension d = c.getPreferredSize(); w += d.width + GAP; h = Math.max(h, d.height); }
			return new Dimension(in.left + in.right + w, in.top + in.bottom + h);
		}
		@Override public Dimension minimumLayoutSize(Container parent) {
			Insets in = parent.getInsets();
			return new Dimension(in.left + in.right, preferredLayoutSize(parent).height);
		}
		@Override public void layoutContainer(Container parent) {
			Insets in = parent.getInsets();
			Component[] cs = parent.getComponents();
			int avail = parent.getWidth() - in.left - in.right - GAP * Math.max(0, cs.length - 1);
			int fixed = 0, flex = -1;
			for (int i = 0; i < cs.length; i++) {
				if ("pf-ascent-tab-waypoint".equals(cs[i].getName())) flex = i; else fixed += cs[i].getPreferredSize().width;
			}
			int x = in.left, h = parent.getHeight() - in.top - in.bottom;
			for (int i = 0; i < cs.length; i++) {
				int pref = cs[i].getPreferredSize().width;
				int w = i == flex ? Math.max(28, Math.min(pref, avail - fixed)) : pref;
				cs[i].setBounds(x, in.top, w, h);
				x += w + GAP;
			}
		}
	}

	static final class Tab extends JButton {
		private static final long serialVersionUID = 1L;
		boolean selected;
		Tab(String text) {
			super(text);
			setFocusPainted(false);
			setContentAreaFilled(false);
			setBorderPainted(false);
			setOpaque(false);
			setFont(sans(Font.BOLD, 12.5f));
			setMargin(new Insets(6, 11, 6, 11));
			setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		}
		@Override protected void paintComponent(Graphics g0) {
			Graphics2D g = (Graphics2D) g0.create();
			smooth(g);
			setForeground(!isEnabled() ? alpha(INK2, 0.45) : selected ? INK : INK2);
			if (selected) {
				g.setColor(PAGE_HI);
				g.fill(new RoundRectangle2D.Double(0.5, 0.5, getWidth() - 1, getHeight() + 6, 9, 9));
				g.setColor(RULE);
				g.draw(new RoundRectangle2D.Double(0.5, 0.5, getWidth() - 1, getHeight() + 6, 9, 9));
			} else if (getModel().isRollover() || hasFocus()) {
				g.setColor(alpha(new Color(0xfff4d7), 0.3));
				g.fill(new RoundRectangle2D.Double(0.5, 0.5, getWidth() - 1, getHeight() + 6, 9, 9));
			}
			g.dispose();
			super.paintComponent(g0);
		}
	}

	/** One elevation mark: a dot on the rail line and its label; bold while that height is in view. */
	private final class RailButton extends JButton {
		private static final long serialVersionUID = 1L;
		final Mark mark;
		boolean inView;
		RailButton(Mark mark) {
			super(mark.label);
			this.mark = mark;
			setFocusPainted(false);
			setContentAreaFilled(false);
			setBorderPainted(false);
			setOpaque(false);
			setHorizontalAlignment(LEFT);
			setFont(sans(Font.PLAIN, 12f));
			setMargin(new Insets(3, 24, 3, 6));
			setAlignmentX(LEFT_ALIGNMENT);
			setToolTipText("Go to " + mark.label);
			setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
			addActionListener(e -> rail(mark));
		}
		@Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE, getPreferredSize().height); }
		@Override public Dimension getPreferredSize() { Dimension d = super.getPreferredSize(); return new Dimension(Math.max(132, d.width), d.height); }
		@Override protected void paintComponent(Graphics g0) {
			Graphics2D g = (Graphics2D) g0.create();
			smooth(g);
			if (inView) { g.setColor(alpha(BRONZE, 0.16)); g.fillRoundRect(0, 0, getWidth(), getHeight(), 7, 7); }
			int cx = 11, cy = getHeight() / 2;
			g.setColor(new Color(0x4d3721));
			g.fillRect(cx - 1, 0, 2, getHeight());
			String cls = mark.cls == null ? "" : mark.cls;
			Color fill, edge;
			switch (cls) {
				case "reach": fill = REACH; edge = REACH2; break;
				case "cur": fill = EMBER; edge = new Color(0x7a2f10); break;
				case "low": fill = GOLD; edge = GOLD2; break;
				case "top": fill = CRIMSON; edge = new Color(0x3a0d06); break;
				default: fill = new Color(0x1a110a); edge = MAPINK3;
			}
			if ("top".equals(cls)) g.fill(AscentCanvas.poly(cx, cy - 6, cx + 6, cy, cx, cy + 6, cx - 6, cy));
			else {
				g.setColor(fill);
				g.fillOval(cx - 5, cy - 5, 10, 10);
				g.setColor(edge);
				g.setStroke("fog".equals(cls) ? new BasicStroke(1.6f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 4, new float[]{2, 2}, 0) : new BasicStroke(1.6f));
				g.drawOval(cx - 5, cy - 5, 10, 10);
			}
			setForeground(inView ? new Color(0xf3e3bd) : getModel().isRollover() ? new Color(0xfff3da) : MAPINK2);
			setFont(sans(inView ? Font.BOLD : Font.PLAIN, 12f));
			g.dispose();
			super.paintComponent(g0);
		}
	}

	/** Map legend: every state by shape and mark, never colour alone. Click to fold. */
	private final class Legend extends JComponent {
		private static final long serialVersionUID = 1L;
		@Override public javax.accessibility.AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = new AccessibleJComponent() { private static final long serialVersionUID = 1L; };
			return accessibleContext;
		}
		Legend() {
			setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
			setToolTipText("Fold or unfold the legend");
			getAccessibleContext().setAccessibleName("Legend: within reach, suggested, blocked with open count, completed, unverified, level gate, preview only, your lead");
			addMouseListener(new MouseAdapter() { @Override public void mouseClicked(MouseEvent e) { legendMin = !legendMin; updateOverlays(); } });
		}
		@Override public Dimension getPreferredSize() { return legendMin ? new Dimension(90, 30) : new Dimension(262, 128); }
		@Override protected void paintComponent(Graphics g0) {
			Graphics2D g = (Graphics2D) g0.create();
			smooth(g);
			g.setFont(sans(Font.BOLD, 11.5f));
			g.setColor(BRONZE);
			g.drawString(safe(g.getFont(), legendMin ? "Legend ▴" : "Legend ▾"), 11, 19);
			if (legendMin) { g.dispose(); return; }
			String[][] rows = {{"ready", "Within reach", "sug", "Suggested"}, {"blocked", "Blocked", "done", "Completed"}, {"unknown", "Unverified", "gate", "Level gate"},
				{"pv", "Preview only", "lead", "Your lead"}};
			g.setFont(sans(Font.PLAIN, 11.5f));
			int y = 30;
			for (String[] r : rows) {
				for (int c = 0; c < 2; c++) {
					int x = 11 + c * 126;
					swatch(g, r[c * 2], x, y);
					g.setColor(MAPINK);
					g.drawString(r[c * 2 + 1], x + 22, y + 11);
				}
				y += 19;
			}
			g.setColor(new Color(0x4d3721));
			g.fillRect(11, y + 2, getWidth() - 22, 1);
			g.setColor(MAPINK2);
			g.drawString("Higher = more legs before it can start", 11, y + 18);
			g.dispose();
		}
		private void swatch(Graphics2D g, String k, int x, int y) {
			switch (k) {
				case "ready": g.setColor(new Color(0xf3e3bd)); g.fillOval(x + 1, y + 1, 13, 13); g.setColor(REACH2); g.setStroke(new BasicStroke(2f)); g.drawOval(x + 1, y + 1, 13, 13); break;
				case "sug": g.setColor(CRIMSON); g.fillRect(x, y + 4, 18, 8); break;
				case "blocked": g.setColor(new Color(0x3a2a19)); g.fillOval(x + 1, y + 1, 13, 13); g.setColor(BRONZE2); g.setStroke(new BasicStroke(2f)); g.drawOval(x + 1, y + 1, 13, 13); mark(g, "2", x, y, Color.WHITE); break;
				case "done": g.setColor(GOLD); g.fillRoundRect(x + 1, y + 1, 13, 13, 4, 4); mark(g, "✓", x, y, new Color(0x2a1a08)); break;
				case "unknown": g.setColor(new Color(0x172129)); g.fillOval(x + 1, y + 1, 13, 13); g.setColor(SLATE); g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 4, new float[]{2, 2}, 0)); g.drawOval(x, y, 15, 15); mark(g, "?", x, y, new Color(0xb9d3ea)); break;
				case "gate": g.setColor(new Color(0xead9b2)); g.fillRoundRect(x, y + 2, 16, 12, 12, 12); g.setColor(CRIMSON); g.setStroke(new BasicStroke(1.5f)); g.drawRoundRect(x, y + 2, 16, 12, 12, 12); break;
				case "pv": g.setColor(VIOLET2); g.fillOval(x + 1, y + 1, 13, 13); mark(g, "◆", x, y, Color.WHITE); break;
				default: g.setColor(REACH2); g.fillRect(x, y + 4, 18, 8);
			}
		}
		private void mark(Graphics2D g, String s, int x, int y, Color c) {
			Font f = sans(Font.BOLD, 9f);
			if (f.canDisplayUpTo(s) != -1) f = new Font(Font.SANS_SERIF, Font.BOLD, 9);
			g.setFont(f);
			g.setColor(c);
			FontMetrics fm = g.getFontMetrics();
			g.drawString(s, x + 8 - fm.stringWidth(s) / 2f, y + 11.5f);
			g.setFont(sans(Font.PLAIN, 11.5f));
		}
	}
}
