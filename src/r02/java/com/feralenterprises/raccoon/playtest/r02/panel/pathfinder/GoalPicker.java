package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JComponent;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/** Searchable goal list shared by the sidebar and the full map: every quest, miniquest, diary tier and collection goal. */
final class GoalPicker {
	private GoalPicker() { }

	static final class Choice {
		final String id, text;
		Choice(String id, String text) { this.id = id; this.text = text; }
		@Override public String toString() { return text; }
	}

	/**
	 * Quests the account can start right now first ("Ready now", from verified evidence), then collection goals,
	 * grandmaster quests, other quests by difficulty, miniquests and diaries. Each quest shows its state from evidence
	 * (done, started, ready); unknown and locked quests carry no tag.
	 */
	static List<Choice> choices(GoalSession session) {
		List<Choice> out = new ArrayList<>();
		Map<String, String> ready = session.readiness();
		for (Map<String, Object> g : session.goals())
			if ("READY".equals(ready.get(String.valueOf(g.get("id"))))) out.add(new Choice((String) g.get("id"), "Ready now · " + g.get("name")));
		String[] order = {"COMPOSITE", "GRANDMASTER", "MASTER", "EXPERIENCED", "INTERMEDIATE", "NOVICE", "MINIQUEST", "ACHIEVEMENT_DIARY"};
		List<Map<String, Object>> goals = session.goals();
		for (String key : order) for (Map<String, Object> g : goals) {
			String type = String.valueOf(g.get("type")), diff = String.valueOf(g.get("difficulty"));
			boolean match = key.equals(type) && ("COMPOSITE".equals(key) || "MINIQUEST".equals(key) || "ACHIEVEMENT_DIARY".equals(key))
				|| (("F2P".equals(type) || "P2P".equals(type)) && key.equals(diff));
			if (!match) continue;
			String group = "COMPOSITE".equals(key) ? "Collection" : "ACHIEVEMENT_DIARY".equals(key) ? "Diary" : "MINIQUEST".equals(key) ? "Miniquest"
				: GoalMapModel.title(key) + " quest";
			String state = ready.get(String.valueOf(g.get("id")));
			String tag = "DONE".equals(state) ? " — done" : "STARTED".equals(state) ? " — started" : "READY".equals(state) ? " — ready" : "";
			out.add(new Choice((String) g.get("id"), group + " · " + g.get("name") + tag));
		}
		return out;
	}

	static void show(JComponent anchor, GoalSession session, Runnable afterPick) {
		JPopupMenu menu = new JPopupMenu();
		menu.setBorder(BorderFactory.createLineBorder(PathfinderGoalMap.EDGE));
		JPanel box = new JPanel(new BorderLayout(0, 6));
		box.setBackground(PathfinderGoalMap.HEADER);
		box.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
		JTextField search = new JTextField();
		search.setName("pf-goal-search");
		search.getAccessibleContext().setAccessibleName("Find a goal");
		DefaultListModel<Choice> items = new DefaultListModel<>();
		List<Choice> all = choices(session);
		all.forEach(items::addElement);
		JList<Choice> list = new JList<>(items);
		list.setName("pf-goal-list");
		list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		list.setBackground(new Color(0x262119));
		list.setForeground(PathfinderGoalMap.INK);
		list.setSelectionBackground(new Color(0x5b462b));
		search.getDocument().addDocumentListener(new DocumentListener() {
			void apply() {
				String q = search.getText().trim().toLowerCase(Locale.ROOT);
				items.clear();
				for (Choice c : all) if (q.isEmpty() || c.text.toLowerCase(Locale.ROOT).contains(q)) items.addElement(c);
			}
			@Override public void insertUpdate(DocumentEvent e) { apply(); }
			@Override public void removeUpdate(DocumentEvent e) { apply(); }
			@Override public void changedUpdate(DocumentEvent e) { apply(); }
		});
		Runnable pick = () -> {
			Choice c = list.getSelectedValue();
			if (c == null && !items.isEmpty()) c = items.get(0);
			if (c == null) return;
			menu.setVisible(false);
			session.setGoal(c.id);
			if (afterPick != null) afterPick.run();
		};
		search.addActionListener(e -> pick.run());
		list.addMouseListener(new MouseAdapter() {
			@Override public void mouseClicked(MouseEvent e) { pick.run(); }
		});
		list.addKeyListener(new KeyAdapter() {
			@Override public void keyPressed(KeyEvent e) { if (e.getKeyCode() == KeyEvent.VK_ENTER) pick.run(); }
		});
		JScrollPane sp = new JScrollPane(list);
		sp.setPreferredSize(new Dimension(Math.max(260, anchor.getWidth()), 340));
		box.add(search, BorderLayout.NORTH);
		box.add(sp, BorderLayout.CENTER);
		menu.add(box);
		menu.show(anchor, 0, anchor.getHeight());
		search.requestFocusInWindow();
	}
}
