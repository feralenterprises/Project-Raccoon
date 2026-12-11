package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.JTree;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeCellRenderer;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import javax.swing.tree.TreeSelectionModel;

/**
 * Destination picker shared by the sidebar and the full map: a collapsible tree of every quest, miniquest, diary tier
 * and collection goal. "Ready now" (from verified evidence) comes first and opens by default; then collections,
 * quests by difficulty, miniquests and diaries by region. Completed goals leave the tree so it only holds what is
 * still ahead; searching still finds them (marked done), so a finished journey can be reopened to walk its road.
 */
final class GoalPicker {
	private GoalPicker() { }

	static final class Choice {
		final String id, text;
		Choice(String id, String text) { this.id = id; this.text = text; }
		@Override public String toString() { return text; }
	}

	/** A tree entry: a group (id null) or a goal. {@code label} is what the tree shows; {@code tag} is ready/started/done. */
	static final class Entry {
		final String id, label, tag;
		int count;
		Entry(String id, String label, String tag) { this.id = id; this.label = label; this.tag = tag; }
		boolean group() { return id == null; }
		@Override public String toString() { return group() ? label + "  " + count : label + (tag == null ? "" : " — " + tag); }
	}

	private static final String[] ORDER = {"COMPOSITE", "GRANDMASTER", "MASTER", "EXPERIENCED", "INTERMEDIATE", "NOVICE", "MINIQUEST", "ACHIEVEMENT_DIARY"};

	private static String key(Map<String, Object> g) {
		String type = String.valueOf(g.get("type")), diff = String.valueOf(g.get("difficulty"));
		if ("COMPOSITE".equals(type) || "MINIQUEST".equals(type) || "ACHIEVEMENT_DIARY".equals(type)) return type;
		return "F2P".equals(type) || "P2P".equals(type) ? diff : null;
	}

	private static String groupName(String key) {
		switch (key) {
			case "COMPOSITE": return "Collections";
			case "MINIQUEST": return "Miniquests";
			case "ACHIEVEMENT_DIARY": return "Achievement diaries";
			default: return GoalMapModel.title(key) + " quests";
		}
	}

	private static String tag(String state) {
		return "DONE".equals(state) ? "done" : "STARTED".equals(state) ? "started" : "READY".equals(state) ? "ready" : null;
	}

	/**
	 * Flat list in tree order (still-open goals only): "Ready now" first, then each group. Used by tests and by the
	 * search's first-match pick.
	 */
	static List<Choice> choices(GoalSession session) {
		List<Choice> out = new ArrayList<>();
		Map<String, String> ready = session.readiness();
		for (Map<String, Object> g : session.goals())
			if ("READY".equals(ready.get(String.valueOf(g.get("id"))))) out.add(new Choice((String) g.get("id"), "Ready now · " + g.get("name")));
		for (String k : ORDER) for (Map<String, Object> g : session.goals()) {
			if (!k.equals(key(g))) continue;
			String state = ready.get(String.valueOf(g.get("id")));
			if ("DONE".equals(state)) continue;
			String t = tag(state);
			out.add(new Choice((String) g.get("id"), groupName(k) + " · " + g.get("name") + (t == null ? "" : " — " + t)));
		}
		return out;
	}

	/**
	 * The tree. With no query: open goals only, grouped (diaries by region). With a query: every goal whose name
	 * matches, completed ones included and tagged done, in the same groups.
	 */
	static DefaultMutableTreeNode tree(GoalSession session, String query) {
		String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
		boolean searching = !q.isEmpty();
		Map<String, String> ready = session.readiness();
		DefaultMutableTreeNode root = new DefaultMutableTreeNode(new Entry(null, "Destinations", null));
		List<Map<String, Object>> goals = session.goals();
		// Ready now
		DefaultMutableTreeNode now = group("Ready now");
		for (Map<String, Object> g : goals) {
			String id = String.valueOf(g.get("id")), name = String.valueOf(g.get("name"));
			if ("READY".equals(ready.get(id)) && matches(name, q)) add(now, new Entry(id, name, null));
		}
		attach(root, now);
		for (String k : ORDER) {
			DefaultMutableTreeNode grp = group(groupName(k));
			Map<String, DefaultMutableTreeNode> regions = new LinkedHashMap<>();
			List<Map<String, Object>> members = new ArrayList<>();
			for (Map<String, Object> g : goals) if (k.equals(key(g))) members.add(g);
			if (!"ACHIEVEMENT_DIARY".equals(k) && !"COMPOSITE".equals(k)) members.sort(Comparator.comparing(g -> String.valueOf(g.get("name")).replaceFirst("^The ", "")));
			for (Map<String, Object> g : members) {
				String id = String.valueOf(g.get("id")), name = String.valueOf(g.get("name")), state = ready.get(id);
				if ("DONE".equals(state) && !searching) continue;
				if (!matches(name, q)) continue;
				if ("ACHIEVEMENT_DIARY".equals(k)) {
					String region = name.replaceFirst(" (Easy|Medium|Hard|Elite) Diary$", "");
					String tier = name.length() > region.length() ? name.substring(region.length()).replace(" Diary", "").trim() : name;
					DefaultMutableTreeNode r = regions.computeIfAbsent(region, GoalPicker::group);
					add(r, new Entry(id, tier, tag(state)));
				} else add(grp, new Entry(id, name, tag(state)));
			}
			for (DefaultMutableTreeNode r : regions.values()) attach(grp, r);
			attach(root, grp);
		}
		return root;
	}

	private static boolean matches(String name, String q) { return q.isEmpty() || name.toLowerCase(Locale.ROOT).contains(q); }

	private static DefaultMutableTreeNode group(String name) { return new DefaultMutableTreeNode(new Entry(null, name, null)); }

	private static void add(DefaultMutableTreeNode parent, Entry e) {
		parent.add(new DefaultMutableTreeNode(e, false));
		((Entry) parent.getUserObject()).count++;
	}

	/** Adds a group only when it holds something; its count includes everything beneath it. */
	private static void attach(DefaultMutableTreeNode parent, DefaultMutableTreeNode group) {
		if (group.getChildCount() == 0) return;
		int n = 0;
		Enumeration<?> e = group.depthFirstEnumeration();
		while (e.hasMoreElements()) { Object o = ((DefaultMutableTreeNode) e.nextElement()).getUserObject(); if (o instanceof Entry && !((Entry) o).group()) n++; }
		((Entry) group.getUserObject()).count = n;
		parent.add(group);
	}

	static void show(JComponent anchor, GoalSession session, Runnable afterPick) {
		JPopupMenu menu = new JPopupMenu();
		menu.setBorder(BorderFactory.createLineBorder(PathfinderGoalMap.EDGE));
		JPanel box = new JPanel(new BorderLayout(0, 6));
		box.setBackground(PathfinderGoalMap.HEADER);
		box.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
		JTextField search = new JTextField();
		search.setName("pf-goal-search");
		search.getAccessibleContext().setAccessibleName("Find a destination");
		search.setToolTipText("Type to search every quest and diary, including completed ones");
		JTree tree = new JTree(new DefaultTreeModel(tree(session, "")));
		tree.setName("pf-goal-list");
		tree.setRootVisible(false);
		tree.setShowsRootHandles(true);
		tree.setToggleClickCount(1);
		tree.setRowHeight(0);
		tree.getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
		tree.setBackground(new Color(0x262119));
		tree.setCellRenderer(new Renderer());
		String current = session.goal();
		openDefault(tree, current);
		search.getDocument().addDocumentListener(new DocumentListener() {
			void apply() {
				String q = search.getText();
				tree.setModel(new DefaultTreeModel(tree(session, q)));
				if (q.trim().isEmpty()) openDefault(tree, current);
				else for (int i = 0; i < tree.getRowCount(); i++) tree.expandRow(i);
			}
			@Override public void insertUpdate(DocumentEvent e) { apply(); }
			@Override public void removeUpdate(DocumentEvent e) { apply(); }
			@Override public void changedUpdate(DocumentEvent e) { apply(); }
		});
		Runnable pick = () -> {
			Entry e = selected(tree);
			if (e == null || e.group()) e = firstGoal(tree);
			if (e == null) return;
			menu.setVisible(false);
			session.setGoal(e.id);
			if (afterPick != null) afterPick.run();
		};
		search.addActionListener(e -> pick.run());
		search.addKeyListener(new KeyAdapter() {
			@Override public void keyPressed(KeyEvent e) { if (e.getKeyCode() == KeyEvent.VK_DOWN) { tree.requestFocusInWindow(); if (tree.getSelectionCount() == 0) tree.setSelectionRow(0); } }
		});
		tree.addMouseListener(new MouseAdapter() {
			@Override public void mouseClicked(MouseEvent e) {
				TreePath p = tree.getPathForLocation(e.getX(), e.getY());
				if (p == null) return;
				Entry en = (Entry) ((DefaultMutableTreeNode) p.getLastPathComponent()).getUserObject();
				if (!en.group()) { tree.setSelectionPath(p); pick.run(); }
			}
		});
		tree.addKeyListener(new KeyAdapter() {
			@Override public void keyPressed(KeyEvent e) {
				if (e.getKeyCode() != KeyEvent.VK_ENTER) return;
				Entry en = selected(tree);
				if (en == null) return;
				e.consume();
				if (en.group()) { int r = tree.getLeadSelectionRow(); if (tree.isExpanded(r)) tree.collapseRow(r); else tree.expandRow(r); }
				else pick.run();
			}
		});
		JScrollPane sp = new JScrollPane(tree);
		sp.setBorder(BorderFactory.createLineBorder(new Color(0x3a3024)));
		sp.getVerticalScrollBar().setUnitIncrement(16);
		sp.setPreferredSize(new Dimension(Math.max(260, anchor.getWidth()), 360));
		JLabel hint = new JLabel("Completed goals are hidden · search finds them");
		hint.setForeground(new Color(0x9c8460));
		hint.setFont(hint.getFont().deriveFont(Font.PLAIN, 11f));
		box.add(search, BorderLayout.NORTH);
		box.add(sp, BorderLayout.CENTER);
		box.add(hint, BorderLayout.SOUTH);
		menu.add(box);
		menu.show(anchor, 0, anchor.getHeight());
		search.requestFocusInWindow();
	}

	/** Ready now open; the group holding the current destination open with it selected; everything else folded. */
	static void openDefault(JTree tree, String current) {
		DefaultMutableTreeNode root = (DefaultMutableTreeNode) tree.getModel().getRoot();
		for (int i = 0; i < root.getChildCount(); i++) {
			DefaultMutableTreeNode g = (DefaultMutableTreeNode) root.getChildAt(i);
			if ("Ready now".equals(((Entry) g.getUserObject()).label)) tree.expandPath(new TreePath(g.getPath()));
		}
		Enumeration<?> e = root.depthFirstEnumeration();
		while (e.hasMoreElements()) {
			DefaultMutableTreeNode n = (DefaultMutableTreeNode) e.nextElement();
			Object o = n.getUserObject();
			if (o instanceof Entry && current != null && current.equals(((Entry) o).id) && !"Ready now".equals(((Entry) ((DefaultMutableTreeNode) n.getParent()).getUserObject()).label)) {
				TreePath p = new TreePath(n.getPath());
				tree.expandPath(p.getParentPath());
				tree.setSelectionPath(p);
				SwingUtilities.invokeLater(() -> tree.scrollPathToVisible(p));
				return;
			}
		}
	}

	private static Entry selected(JTree tree) {
		TreePath p = tree.getSelectionPath();
		return p == null ? null : (Entry) ((DefaultMutableTreeNode) p.getLastPathComponent()).getUserObject();
	}

	private static Entry firstGoal(JTree tree) {
		Enumeration<?> e = ((DefaultMutableTreeNode) tree.getModel().getRoot()).preorderEnumeration();
		while (e.hasMoreElements()) { Entry en = (Entry) ((DefaultMutableTreeNode) e.nextElement()).getUserObject(); if (!en.group()) return en; }
		return null;
	}

	/** Groups in gold with their count; goals plain with a quiet ready/started/done tag; no folder icons. */
	private static final class Renderer extends DefaultTreeCellRenderer {
		private static final long serialVersionUID = 1L;
		Renderer() {
			setLeafIcon(null);
			setOpenIcon(null);
			setClosedIcon(null);
			setBackgroundNonSelectionColor(new Color(0x262119));
			setBackgroundSelectionColor(new Color(0x5b462b));
			setBorderSelectionColor(new Color(0x8a6634));
		}
		@Override public Component getTreeCellRendererComponent(JTree tree, Object value, boolean sel, boolean expanded, boolean leaf, int row, boolean focus) {
			super.getTreeCellRendererComponent(tree, value, sel, expanded, leaf, row, focus);
			Object o = ((DefaultMutableTreeNode) value).getUserObject();
			Entry e = o instanceof Entry ? (Entry) o : null;
			Font base = tree.getFont();
			setBorder(BorderFactory.createEmptyBorder(3, 2, 3, 4));
			if (e != null && e.group()) {
				setFont(base.deriveFont(Font.BOLD));
				setForeground(new Color(0xdc8a00));
				setText(e.label + "  (" + e.count + ")");
			} else if (e != null) {
				setFont(base.deriveFont(Font.PLAIN));
				setForeground("done".equals(e.tag) ? new Color(0x8f8a76) : PathfinderGoalMap.INK);
				setText(e.tag == null ? e.label : e.label + "  · " + e.tag);
			}
			return this;
		}
	}
}
