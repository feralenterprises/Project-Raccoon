package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;

import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.AscentModel.Node;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.AscentModel.St;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.AscentModel.Track;
import com.feralenterprises.raccoon.ui.asset.NativeSprite;
import com.feralenterprises.raccoon.ui.component.RButton;
import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.layout.StackPanel;
import com.feralenterprises.raccoon.ui.theme.FontRole;
import com.feralenterprises.raccoon.ui.theme.Palette;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleRole;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

/**
 * The Ascent in RuneLite's sidebar (TPT contract: 225 px content beside the 38 px rail; also checked at 242 px). The next
 * useful action first, then the player's lead and selection, what is within reach, training targets and what is holding
 * the summit back. "Open full map" lives in a footer with its own reserved space: the list scrolls above it and never
 * runs underneath. Selecting a row selects it for the atlas too; the full map opens on that selection.
 */
final class AscentSidebar extends JPanel {
	/** Opens the atlas window: optional waypoint id, optional ledger filter. */
	private final BiConsumer<String, AscentModel.Filter> openAtlas;
	private final UiContext ctx;
	private final GoalSession session;
	private final JScrollPane scroll;
	private final Content content = new Content();
	private final JPanel footer = new JPanel(new BorderLayout(0, 4));

	AscentSidebar(UiContext ui, GoalSession session, BiConsumer<String, AscentModel.Filter> openAtlas) {
		super(new BorderLayout());
		this.ctx = ui;
		this.session = session;
		this.openAtlas = openAtlas;
		setName("pf-ascent-sidebar");
		setOpaque(false);
		scroll = new JScrollPane(content, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
		scroll.setName("pf-ascent-sidebar-scroll");
		scroll.setBorder(null);
		scroll.setOpaque(false);
		scroll.getViewport().setOpaque(false);
		scroll.getVerticalScrollBar().setUnitIncrement(16);
		scroll.getVerticalScrollBar().setPreferredSize(new Dimension(7, 0));
		add(scroll, BorderLayout.CENTER);
		footer.setName("pf-ascent-footer");
		footer.setOpaque(false);
		footer.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, pal().border), BorderFactory.createEmptyBorder(7, 0, 2, 0)));
		add(footer, BorderLayout.SOUTH);
		build();
	}

	private Palette pal() { return ctx.palette(); }

	/** Rebuilds from the session, keeping the scroll position. */
	void rebuild() {
		int y = scroll.getVerticalScrollBar().getValue();
		build();
		SwingUtilities.invokeLater(() -> scroll.getVerticalScrollBar().setValue(y));
	}

	JScrollPane scrollPane() { return scroll; }
	JPanel footer() { return footer; }

	private void build() {
		content.removeAll();
		footer.removeAll();
		AscentModel m = session.ascent();
		AscentState s = session.ascentState();
		if (!session.signedIn()) {
			content.add(section("Pathfinder"));
			content.add(text("Sign in to plan your climb from your own account. Pathfinder shows no previous account or sample data while signed out.", FontRole.SMALL, pal().muted));
			finish();
			return;
		}
		if (m == null) {
			content.add(section("Pathfinder"));
			content.add(text(session.loadError() != null ? session.loadError() : "Planning your climb…", FontRole.SMALL, pal().muted));
			finish();
			return;
		}
		// destination
		RButton goal = new RButton(ctx, AscentKit.safe(ctx.font(FontRole.BODY), AscentModel.splitGoal(m.goalLabel)[0] + " ▾"));
		goal.setName("pf-ascent-goal");
		goal.getAccessibleContext().setAccessibleDescription("Change destination");
		goal.addActionListener(e -> { if (!GraphicsEnvironment.isHeadless()) GoalPicker.show(goal, session, null); });
		content.add(goal);
		String sub = AscentModel.splitGoal(m.goalLabel)[1];
		if (session.demo()) sub = (sub.isEmpty() ? "" : sub + " · ") + "playtest fixture";
		if (!sub.isEmpty()) content.add(text(sub, FontRole.SMALL, pal().muted));
		if (m.summitReached()) {
			content.add(section("✓ Summit reached"));
			content.add(text("Completed on this account. Open the full map to walk the road behind.", FontRole.SMALL, pal().muted));
			finish();
			return;
		}
		AscentModel.Stats rs = m.reqStats(m.goal);
		content.add(new MiniAscent(m));
		content.add(text("Camp · " + (m.summitLegs <= 0 ? "ready to start" : m.summitLegs + (m.summitLegs == 1 ? " leg" : " legs") + " to go") + " · "
			+ rs.met + "/" + rs.total + " reqs", FontRole.SMALL, pal().muted));
		if (!s.previews.isEmpty()) {
			RButton clear = new RButton(ctx, AscentKit.safe(ctx.font(FontRole.BODY), "◆ Previews on · Clear"));
			clear.setName("pf-ascent-sb-clear-previews");
			clear.addActionListener(e -> session.clearPreviews());
			content.add(clear);
		}
		// the next useful action first
		if (m.suggestion != null) content.add(card("Suggested next", "planner", accent(), m.suggestion, true));
		String lead = s.lead(m.goalId);
		if (lead != null && m.exists(lead) && !lead.equals(m.suggestion)) content.add(card("⌖ Your lead", null, new Color(0x6cc28a), lead, false));
		if (s.selected != null && m.exists(s.selected)) content.add(selectedCard(m, s.selected));
		// within reach
		List<String> reach = m.legs.isEmpty() ? new ArrayList<>() : m.legs.get(0);
		content.add(section("Within reach", reach.size() + " · any order"));
		for (int i = 0; i < Math.min(5, reach.size()); i++) content.add(row(m, reach.get(i), m.statusText(m.node(reach.get(i)))));
		if (reach.size() > 5) content.add(more("+" + (reach.size() - 5) + " more in the full map", AscentModel.Filter.REACH));
		// training targets
		List<Track> train = m.trainableNow();
		if (!train.isEmpty()) {
			content.add(section("Training targets", String.valueOf(train.size())));
			for (int i = 0; i < Math.min(5, train.size()); i++) {
				Track t = train.get(i);
				Row r = row(m, t.id, null);
				r.progress = t.target == 0 ? 1 : Math.min(1, (double) t.shown / t.target);
				content.add(r);
			}
			if (train.size() > 5) content.add(more("+" + (train.size() - 5) + " more skills", AscentModel.Filter.TRAINING));
		}
		// holding the summit back
		List<Node> hold = new ArrayList<>();
		for (Node n : m.holdingBack()) if (n.st() == St.BLOCKED) hold.add(n);
		if (!hold.isEmpty()) {
			content.add(section("Holding you back", String.valueOf(hold.size())));
			for (int i = 0; i < Math.min(4, hold.size()); i++) content.add(row(m, hold.get(i).id, status(m, hold.get(i).id)));
			if (hold.size() > 4) content.add(more("+" + (hold.size() - 4) + " more", AscentModel.Filter.BLOCKED));
		}
		List<Node> unk = m.needsChecking();
		if (!unk.isEmpty()) {
			content.add(section("Needs checking", String.valueOf(unk.size())));
			for (int i = 0; i < Math.min(4, unk.size()); i++) content.add(row(m, unk.get(i).id, m.statusText(unk.get(i))));
			if (unk.size() > 4) content.add(more("+" + (unk.size() - 4) + " more", AscentModel.Filter.UNKNOWN));
		}
		finish();
	}

	private Color accent() { return pal().accent; }

	private void finish() {
		RButton open = new RButton(ctx, AscentKit.safe(ctx.font(FontRole.BODY), "Open full map ↗"));
		open.setName("pf-ascent-open");
		open.addActionListener(e -> openAtlas.accept(session.ascentState().selected, null));
		footer.add(open, BorderLayout.NORTH);
		AscentModel m = session.ascent();
		if (m != null) {
			boolean quests = Boolean.TRUE.equals(m.evidence.get("questsComplete"));
			Object note = m.evidence.get("bankNote");
			Text foot = text((quests ? "Quests read" : "Quest list not fully read") + " · bank " + (Boolean.TRUE.equals(m.evidence.get("bank")) ? note == null ? "read" : note : "not seen"),
				FontRole.SMALL, pal().muted);
			footer.add(foot, BorderLayout.CENTER);
		}
		content.revalidate();
		content.repaint();
		footer.revalidate();
		footer.repaint();
	}

	private String status(AscentModel m, String id) {
		Track t = m.track(id);
		if (t != null) return t.done ? t.preview ? "Met in preview ◆" : "Met" : t.locked() ? "Locked · " + m.name(t.lockBy.get(0)) : "Trainable now";
		Node n = m.node(id);
		if (n.st() == St.BLOCKED) {
			List<String> miss = new ArrayList<>();
			for (Node r : m.reqStats(n).reqs) if (r.st() != St.DONE) miss.add(m.name(r.id));
			return "Needs " + String.join(", ", miss.subList(0, Math.min(2, miss.size()))) + (miss.size() > 2 ? " +" + (miss.size() - 2) : "");
		}
		int leg = m.legOf(id);
		return m.statusText(n) + (leg > 0 ? " · Leg " + AscentModel.ROMAN[Math.min(leg + 1, 20)] : "");
	}

	private String rowTitle(AscentModel m, String id) {
		Track t = m.track(id);
		return t != null ? AscentModel.title(t.skill) + " " + t.shown + " → " + t.target : m.name(id);
	}

	// ---------------------------------------------------------------- pieces

	private void select(String id) {
		AscentState s = session.ascentState();
		s.selected = id.equals(s.selected) ? null : id;
		s.tab = s.selected == null ? AscentState.Tab.EXPEDITION : AscentState.Tab.WAYPOINT;
		s.from = null;
		session.ascentChanged();
	}

	private Row row(AscentModel m, String id, String sub) {
		Row r = new Row(rowTitle(m, id), sub, icon(m, id), () -> select(id));
		r.setName("pf-ascent-sb-" + id);
		r.selected = id.equals(session.ascentState().selected);
		r.tip = id.equals(m.suggestion);
		r.lead = id.equals(session.ascentState().lead(m.goalId));
		r.unknownMark = m.node(id) != null && "CHECK".equals(m.node(id).kind);
		return r;
	}

	private JComponent card(String kicker, String right, Color stripe, String id, boolean suggestion) {
		AscentModel m = session.ascent();
		Box b = new Box(stripe, pal().trough);
		b.setName(suggestion ? "pf-ascent-sb-next" : "pf-ascent-sb-lead");
		b.add(text(kicker.toUpperCase(java.util.Locale.ROOT) + (right == null ? "" : "  ·  " + right), FontRole.SMALL, stripe));
		Track t = m.track(id);
		Row r = new Row(t != null ? "Train " + rowTitle(m, id) : m.name(id), status(m, id), icon(m, id), () -> select(id));
		r.selected = id.equals(session.ascentState().selected);
		r.bold = true;
		b.add(r);
		return b;
	}

	private JComponent selectedCard(AscentModel m, String id) {
		Box b = new Box(pal().goal, pal().panelRaised);
		b.setName("pf-ascent-sb-selected");
		b.add(text("SELECTED", FontRole.SMALL, pal().goal));
		b.add(text(rowTitle(m, id), FontRole.BODY, pal().text));
		b.add(text(status(m, id), FontRole.SMALL, pal().muted));
		RButton show = new RButton(ctx, AscentKit.safe(ctx.font(FontRole.BODY), "Show in full map ↗"));
		show.setName("pf-ascent-sb-show");
		show.addActionListener(e -> openAtlas.accept(id, null));
		b.add(show);
		RButton clear = new RButton(ctx, AscentKit.safe(ctx.font(FontRole.BODY), "Clear selection"));
		clear.setName("pf-ascent-sb-unselect");
		clear.addActionListener(e -> select(id));
		b.add(clear);
		return b;
	}

	private JComponent more(String label, AscentModel.Filter f) {
		Row r = new Row(label, null, null, () -> openAtlas.accept(null, f));
		r.link = true;
		return r;
	}

	private Text section(String title) { return section(title, null); }

	private Text section(String title, String note) {
		Text t = new Text(title.toUpperCase(java.util.Locale.ROOT) + (note == null ? "" : "   " + note), ctx.font(FontRole.SMALL).deriveFont(Font.BOLD), accent());
		t.top = 8;
		return t;
	}

	private Text text(String s, FontRole role, Color c) { return new Text(s, ctx.font(role), c); }

	private BufferedImage sprite(String key) {
		try {
			return ctx.assets().nativeSprite(NativeSprite.valueOf(key), () -> SwingUtilities.invokeLater(this::repaint));
		} catch (IllegalArgumentException missing) {
			return null;
		}
	}

	private java.util.function.Supplier<BufferedImage> icon(AscentModel m, String id) {
		Track t = m.track(id);
		if (t != null) return () -> sprite("SKILL_" + t.skill);
		Node n = m.node(id);
		if (n == null || "CHECK".equals(n.kind) || "CHOICE".equals(n.kind)) return null;
		if ("SPELLBOOK".equals(n.kind)) return () -> sprite("SKILL_MAGIC");
		return () -> sprite("QUEST_TAB");
	}

	// ---------------------------------------------------------------- components

	/** Scroll content: width tracks the sidebar so nothing ever scrolls sideways. */
	private static final class Content extends StackPanel implements Scrollable {
		Content() { super(4); setOpaque(false); setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 2)); }
		@Override public Dimension getPreferredSize() {
			int w = getParent() != null && getParent().getWidth() > 0 ? getParent().getWidth() : 225;
			return new Dimension(w, heightForWidth(w));
		}
		@Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
		@Override public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return 16; }
		@Override public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return o == SwingConstants.VERTICAL ? r.height - 24 : r.width; }
		@Override public boolean getScrollableTracksViewportWidth() { return true; }
		@Override public boolean getScrollableTracksViewportHeight() { return false; }
	}

	/** Wrapped text. */
	private static final class Text extends JComponent implements HeightForWidth {
		final String s;
		final Font f;
		final Color c;
		int top;
		Text(String s, Font f, Color c) { this.s = AscentKit.safe(f, s); this.f = f; this.c = c; getAccessibleContext().setAccessibleName(s); }
		@Override public javax.accessibility.AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = new AccessibleJComponent() { private static final long serialVersionUID = 1L; };
			return accessibleContext;
		}
		@Override public int heightForWidth(int w) { return top + Math.max(1, AscentKit.wrap(s, getFontMetrics(f), w).size()) * (getFontMetrics(f).getHeight()); }
		@Override public Dimension getPreferredSize() { int w = getWidth() > 0 ? getWidth() : 220; return new Dimension(w, heightForWidth(w)); }
		@Override protected void paintComponent(Graphics g0) {
			Graphics2D g = (Graphics2D) g0.create();
			AscentKit.smooth(g);
			g.setFont(f);
			g.setColor(c);
			FontMetrics fm = g.getFontMetrics();
			int y = top + fm.getAscent();
			for (String l : AscentKit.wrap(s, fm, getWidth())) { g.drawString(l, 0, y); y += fm.getHeight(); }
			g.dispose();
		}
	}

	/** A framed card with a coloured left stripe (suggestion, lead, selection). */
	private static final class Box extends StackPanel {
		final Color stripe, bg;
		Box(Color stripe, Color bg) { super(3); this.stripe = stripe; this.bg = bg; setOpaque(false); setBorder(BorderFactory.createEmptyBorder(6, 8, 7, 6)); }
		@Override protected void paintComponent(Graphics g) {
			g.setColor(bg);
			g.fillRect(0, 0, getWidth(), getHeight());
			g.setColor(stripe);
			g.fillRect(0, 0, 2, getHeight());
		}
	}

	/** A compact, focusable sidebar row: sprite, title (wrapped), muted status, TIP and ⌖ marks, optional progress. */
	private final class Row extends JComponent implements HeightForWidth {
		final String title, sub;
		final java.util.function.Supplier<BufferedImage> icon;
		final Runnable action;
		boolean selected, tip, lead, bold, link, unknownMark, hover, focus;
		double progress = -1;

		Row(String title, String sub, java.util.function.Supplier<BufferedImage> icon, Runnable action) {
			this.title = AscentKit.safe(ctx.font(FontRole.BODY), title); this.sub = sub == null ? null : AscentKit.safe(ctx.font(FontRole.SMALL), sub); this.icon = icon; this.action = action;
			setFocusable(true);
			setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
			getAccessibleContext().setAccessibleName(title + (sub == null ? "" : ", " + sub));
			addMouseListener(new MouseAdapter() {
				@Override public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
				@Override public void mouseExited(MouseEvent e) { hover = false; repaint(); }
				@Override public void mouseClicked(MouseEvent e) { if (e.getButton() == MouseEvent.BUTTON1) action.run(); }
			});
			addKeyListener(new KeyAdapter() {
				@Override public void keyPressed(KeyEvent e) { if (e.getKeyCode() == KeyEvent.VK_ENTER || e.getKeyCode() == KeyEvent.VK_SPACE) { e.consume(); action.run(); } }
			});
			addFocusListener(new FocusAdapter() {
				@Override public void focusGained(FocusEvent e) { focus = true; repaint(); scrollRectToVisible(new Rectangle(0, 0, getWidth(), getHeight())); }
				@Override public void focusLost(FocusEvent e) { focus = false; repaint(); }
			});
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = new AccessibleJComponent() { @Override public AccessibleRole getAccessibleRole() { return AccessibleRole.PUSH_BUTTON; } };
			return accessibleContext;
		}

		private Font tf() { Font f = ctx.font(link ? FontRole.SMALL : FontRole.BODY); return bold ? f.deriveFont(Font.BOLD) : f; }
		private int iconW() { return link ? 0 : 24; }
		private int marksW() { return (tip ? 26 : 0) + (lead ? 16 : 0); }

		@Override public int heightForWidth(int w) {
			int tw = Math.max(40, w - iconW() - marksW() - 8);
			FontMetrics tm = getFontMetrics(tf()), sm = getFontMetrics(ctx.font(FontRole.SMALL));
			int h = Math.min(2, AscentKit.wrap(title, tm, tw).size()) * tm.getHeight() + (sub == null ? 0 : sm.getHeight()) + (progress >= 0 ? 6 : 0) + 6;
			return Math.max(link ? 18 : 26, h);
		}
		@Override public Dimension getPreferredSize() { int w = getWidth() > 0 ? getWidth() : 220; return new Dimension(w, heightForWidth(w)); }

		@Override protected void paintComponent(Graphics g0) {
			Graphics2D g = (Graphics2D) g0.create();
			AscentKit.smooth(g);
			int w = getWidth(), h = getHeight();
			Palette p = pal();
			if (selected) { g.setColor(new Color(0x3a3326)); g.fillRect(0, 0, w, h); g.setColor(p.accent); g.fillRect(0, 0, 2, h); }
			else if (hover || focus) { g.setColor(p.panelRaised); g.fillRect(0, 0, w, h); }
			if (focus) { g.setColor(p.focus); g.setStroke(new BasicStroke(1f)); g.drawRect(0, 0, w - 1, h - 1); }
			int x = link ? 4 : 3;
			if (!link) {
				BufferedImage img = icon == null ? null : icon.get();
				if (img != null) AscentKit.drawFit(g, img, 3, 4, 18);
				else if (unknownMark) { g.setFont(ctx.font(FontRole.BODY).deriveFont(Font.BOLD)); g.setColor(new Color(0x7fa7d1)); g.drawString("?", 8, 18); }
				x = 3 + iconW();
			}
			int tw = Math.max(40, w - x - marksW() - 4);
			Font tf = tf();
			g.setFont(tf);
			FontMetrics tm = g.getFontMetrics();
			List<String> tl = AscentKit.wrap(title, tm, tw);
			if (tl.size() > 2) { tl = new ArrayList<>(tl.subList(0, 2)); String l = tl.get(1); while (tm.stringWidth(l + "…") > tw && l.length() > 2) l = l.substring(0, l.length() - 1); tl.set(1, l + "…"); }
			int y = 3 + tm.getAscent();
			g.setColor(link ? (hover || focus ? p.accent : p.muted) : p.text);
			for (String l : tl) { g.drawString(l, x, y); y += tm.getHeight(); }
			if (sub != null) {
				g.setFont(ctx.font(FontRole.SMALL));
				FontMetrics sm = g.getFontMetrics();
				String s = sub;
				while (sm.stringWidth(s) > tw && s.length() > 3) s = s.substring(0, s.length() - 2);
				if (!s.equals(sub)) s = s.trim() + "…";
				g.setColor(p.muted);
				g.drawString(s, x, y - tm.getHeight() + tm.getHeight() - tm.getAscent() + sm.getAscent());
				y += sm.getHeight();
			}
			if (progress >= 0) {
				int by = h - 6;
				g.setColor(p.trough);
				g.fillRect(x, by, tw, 3);
				g.setColor(p.accent);
				g.fillRect(x, by, (int) Math.round(tw * progress), 3);
			}
			int mx = w - 3;
			if (lead) { mx -= 14; g.setColor(new Color(0x4f9e6c)); g.fillRoundRect(mx, 5, 13, 12, 3, 3); g.setColor(new Color(0x0e1e13)); g.setFont(ctx.font(FontRole.SMALL).deriveFont(Font.BOLD, 9f)); g.drawString(g.getFont().canDisplay('⌖') ? "⌖" : "L", mx + 3, 14); }
			if (tip) {
				mx -= 25;
				g.setColor(p.accent);
				g.fillRoundRect(mx, 5, 23, 12, 3, 3);
				g.setColor(new Color(0x1e1e1e));
				g.setFont(ctx.font(FontRole.SMALL).deriveFont(Font.BOLD, 9f));
				g.drawString("TIP", mx + 3, 14);
			}
			g.dispose();
		}
	}

	/** Camp, one segment per leg (within reach in green) and the summit diamond. */
	private final class MiniAscent extends JComponent implements HeightForWidth {
		final AscentModel m;
		@Override public javax.accessibility.AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = new AccessibleJComponent() { private static final long serialVersionUID = 1L; };
			return accessibleContext;
		}
		MiniAscent(AscentModel m) {
			this.m = m;
			getAccessibleContext().setAccessibleName("Your climb: camp, " + Math.max(0, m.summitLegs) + " legs, summit");
		}
		@Override public int heightForWidth(int w) { return 20; }
		@Override public Dimension getPreferredSize() { return new Dimension(getWidth() > 0 ? getWidth() : 220, 20); }
		@Override protected void paintComponent(Graphics g0) {
			Graphics2D g = (Graphics2D) g0.create();
			AscentKit.smooth(g);
			int w = getWidth(), h = getHeight();
			g.setColor(pal().trough);
			g.fillRoundRect(0, 0, w, h, 4, 4);
			g.setColor(new Color(0xff9b45));
			g.fillOval(6, h / 2 - 4, 8, 8);
			int n = Math.max(1, m.legs.size());
			double x = 20, end = w - 20, seg = (end - x) / n;
			for (int i = 0; i < n; i++) {
				g.setColor(i == 0 ? new Color(0x4f9e6c) : new Color(0x3a3a3a));
				g.fillRect((int) (x + i * seg) + 1, h / 2 - 3, (int) Math.max(2, seg - 3), 7);
			}
			Path2D d = AscentCanvas.poly(w - 11, h / 2.0 - 5, w - 6, h / 2.0, w - 11, h / 2.0 + 5, w - 16, h / 2.0);
			g.setColor(m.summitReached() ? new Color(0xc9a13a) : new Color(0xa33333));
			g.fill(d);
			g.dispose();
		}
	}
}
