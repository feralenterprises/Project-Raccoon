package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;

import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.GoalMapModel.Chapter;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.GoalMapModel.MapNode;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.GoalMapModel.Status;
import com.feralenterprises.raccoon.ui.theme.FontRole;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;

/**
 * The full journey as a numbered list: every remaining step from where the player stands to the destination, grouped
 * into chapters that each end at a quest. A fresh account sees the whole path from level one. Clicking a step shows it
 * on the map. Advice only: alternatives and optional preparation remain on the map.
 */
final class JourneyView extends JPanel {
	private final UiContext ui;
	private final Consumer<String> onPick;
	private final JPanel list = new JPanel();
	private final JLabel summary = new JLabel();

	JourneyView(UiContext ui, Consumer<String> onPick) {
		super(new BorderLayout());
		this.ui = ui;
		this.onPick = onPick;
		setName("pf-journey");
		setBackground(PathfinderGoalMap.TERRAIN_BOTTOM);
		summary.setName("pf-journey-summary");
		summary.setForeground(PathfinderGoalMap.MUTED);
		summary.setFont(ui.font(FontRole.SMALL).deriveFont(12f));
		summary.setBorder(BorderFactory.createEmptyBorder(8, 16, 6, 16));
		list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
		list.setBackground(PathfinderGoalMap.TERRAIN_BOTTOM);
		list.setBorder(BorderFactory.createEmptyBorder(0, 16, 16, 16));
		JScrollPane scroll = new JScrollPane(list, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
		scroll.setBorder(null);
		scroll.getViewport().setBackground(PathfinderGoalMap.TERRAIN_BOTTOM);
		scroll.getVerticalScrollBar().setUnitIncrement(24);
		add(summary, BorderLayout.NORTH);
		add(scroll, BorderLayout.CENTER);
	}

	void show(GoalMapModel model) {
		list.removeAll();
		if (model == null) {
			summary.setText("No plan yet.");
			revalidate();
			repaint();
			return;
		}
		List<Chapter> chapters = model.journey();
		int n = 0, ch = 0;
		for (Chapter c : chapters) {
			ch++;
			JLabel head = label("Chapter " + ch + " · " + c.title, PathfinderGoalMap.GOLD, FontRole.BODY, Font.BOLD);
			head.setName("pf-journey-chapter-" + ch);
			head.setBorder(BorderFactory.createEmptyBorder(ch == 1 ? 4 : 14, 0, 4, 0));
			list.add(head);
			for (int i = 0; i < c.steps.size(); i++) {
				MapNode s = c.steps.get(i);
				String text = s.label;
				// Consecutive milestones of one skill read as one training step to the highest of them.
				Object skill = "SKILL".equals(s.kind) ? s.detail.get("skill") : null;
				if (skill != null) {
					StringBuilder levels = new StringBuilder(String.valueOf(s.detail.get("level")));
					int runs = 0;
					while (i + 1 < c.steps.size() && "SKILL".equals(c.steps.get(i + 1).kind) && skill.equals(c.steps.get(i + 1).detail.get("skill"))) {
						s = c.steps.get(++i);
						levels.append(" · ").append(s.detail.get("level"));
						runs++;
					}
					text = "Train " + title(String.valueOf(skill)) + " to " + s.detail.get("level") + (runs > 0 ? " (milestones " + levels + ")" : "");
				}
				n++;
				JLabel row = label(n + ".  " + safe(mark(s.status)) + "  " + text + (s.sub == null || s.sub.isEmpty() ? "" : "  —  " + s.sub),
					color(s.status), FontRole.SMALL, Font.PLAIN);
				row.setName("pf-journey-step-" + n);
				row.setToolTipText(kindText(s.kind) + " · " + s.status.label + " · click to show on the map");
				row.setBorder(BorderFactory.createEmptyBorder(2, 14, 2, 0));
				row.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
				String id = s.id;
				row.addMouseListener(new MouseAdapter() {
					@Override public void mouseClicked(MouseEvent e) { onPick.accept(id); }
				});
				list.add(row);
			}
		}
		String steps = n == 0 ? "Nothing left on this journey." : n + " steps in " + chapters.size()
			+ " chapters from where you stand · recommended order; any available step may be taken first";
		summary.setText(model.trainingText == null || n == 0 ? steps
			: "<html>" + escape(steps) + "<br>" + escape(model.trainingText) + "</html>");
		list.add(Box.createVerticalGlue());
		revalidate();
		repaint();
	}

	private static String escape(String t) { return t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }

	private JLabel label(String text, Color color, FontRole role, int style) {
		JLabel l = new JLabel(text);
		l.setForeground(color);
		l.setFont(ui.font(role).deriveFont(style, role == FontRole.BODY ? 14f : 12.5f));
		l.setAlignmentX(LEFT_ALIGNMENT);
		l.setMaximumSize(new Dimension(Integer.MAX_VALUE, l.getPreferredSize().height + 6));
		return l;
	}

	private static String title(String skill) {
		return skill.isEmpty() ? skill : skill.charAt(0) + skill.substring(1).toLowerCase(java.util.Locale.ROOT);
	}

	/** The mark itself when the panel font can draw it, else a plain character, so no step shows an empty box. */
	private String safe(String mark) {
		java.awt.Font f = ui.font(FontRole.SMALL);
		if (mark.isEmpty() || f.canDisplayUpTo(mark) == -1) return mark;
		return "✓".equals(mark) ? "+" : "○".equals(mark) ? ">" : "~".equals(mark) ? "~" : "·".equals(mark) ? "-" : "?";
	}

	static String mark(Status s) {
		switch (s) {
			case DONE: return "✓";
			case READY: return "○";
			case BLOCKED: return "·";
			case UNTRACKED: return "~";
			case INFO: return "·";
			default: return "?";
		}
	}

	private static Color color(Status s) {
		switch (s) {
			case DONE: return PathfinderGoalMap.GOLD;
			case READY: return PathfinderGoalMap.INK;
			case BLOCKED: return PathfinderGoalMap.MUTED;
			default: return PathfinderGoalMap.UNKNOWN;
		}
	}

	private static String kindText(String kind) {
		switch (kind) {
			case "QUEST": return "Quest";
			case "MINIQUEST": return "Miniquest";
			case "QUEST_START": return "Start a quest";
			case "SKILL": return "Train";
			case "ITEM": return "Item to bring";
			case "SOURCE": return "Way to get an item";
			case "QUEST_POINTS": return "Quest points";
			case "DIARY_TIER": case "DIARY_TASK": return "Achievement diary";
			default: return "Step";
		}
	}
}
