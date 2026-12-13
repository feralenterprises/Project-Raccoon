package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;

import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.PathfinderData.Node;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.PathfinderModel.State;
import com.feralenterprises.raccoon.ui.component.TextBlock;
import com.feralenterprises.raccoon.ui.component.Tone;
import com.feralenterprises.raccoon.ui.layout.StackPanel;
import com.feralenterprises.raccoon.ui.layout.TextWrap;
import com.feralenterprises.raccoon.ui.paint.Paints;
import com.feralenterprises.raccoon.ui.theme.FontRole;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.geom.CubicCurve2D;
import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;
import javax.swing.plaf.basic.BasicScrollBarUI;

final class PathfinderFullMap extends JPanel {
	private static final int GRAPH_WIDTH = 730;
	private static final int CARD_WIDTH = 210;
	// Positions in the approved Bowfa route. Edges and states come from the live model.
	private static final Map<String, Point> POSITIONS = Map.ofEntries(
		Map.entry("plague", new Point(140, 22)), Map.entry("bio", new Point(140, 100)),
		Map.entry("pass", new Point(140, 178)), Map.entry("regicide", new Point(140, 256)),
		Map.entry("roving", new Point(140, 334)), Map.entry("mourn1", new Point(140, 412)),
		Map.entry("mourn2", new Point(140, 490)), Map.entry("reqs", new Point(380, 490)),
		Map.entry("sote", new Point(260, 586)), Map.entry("seed", new Point(20, 682)),
		Map.entry("shards", new Point(260, 682)), Map.entry("method", new Point(500, 682)),
		Map.entry("bow", new Point(260, 778)));
	private static final Color TERRAIN = new Color(0x22231b);
	private static final Color EDGE = new Color(0x716044);
	private static final Color COMPLETE_EDGE = new Color(0x768950);
	private static final Color GOLD = new Color(0xe8bb65);
	private static final Color INK = new Color(0xf1e0bd);

	private final UiContext uiContext;
	private final Function<Node, BufferedImage> sprites;
	private final Map<String, Milestone> milestones = new LinkedHashMap<>();
	private final Graph graph = new Graph();
	private final JScrollPane scroll = new JScrollPane(graph);
	private final StackPanel detail = new StackPanel(4);
	private final TextBlock detailTitle;
	private final TextBlock detailCopy;
	private final JButton focus;
	private PathfinderModel pathfinderModel;
	private JDialog dialog;
	private Node selected;
	private double zoom = 1;

	PathfinderFullMap(UiContext ui, PathfinderModel model, Function<Node, BufferedImage> sprites) {
		super(new BorderLayout());
		this.uiContext = ui;
		this.sprites = sprites;
		setName("pf-full-map");

		JPanel header = new JPanel(new BorderLayout(14, 0));
		header.setBackground(new Color(0x32291d));
		header.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, EDGE),
			BorderFactory.createEmptyBorder(10, 16, 10, 16)));
		JLabel title = new JLabel("Bow of Faerdhinen");
		title.setFont(uiContext.font(FontRole.TITLE).deriveFont(Font.BOLD, 17f));
		title.setForeground(INK);
		header.add(title, BorderLayout.CENTER);
		JPanel tools = new JPanel(new FlowLayout(FlowLayout.RIGHT, 5, 0));
		tools.setOpaque(false);
		tools.add(control("−", "Zoom out", () -> zoom(-0.1)));
		tools.add(control("+", "Zoom in", () -> zoom(0.1)));
		focus = control("Focus next step", "Focus next step", () -> center(pathfinderModel.current()));
		focus.setName("pf-focus-next");
		tools.add(focus);
		header.add(tools, BorderLayout.EAST);

		scroll.setBorder(BorderFactory.createEmptyBorder());
		scroll.getViewport().setBackground(TERRAIN);
		styleScrollBar(scroll.getVerticalScrollBar());
		styleScrollBar(scroll.getHorizontalScrollBar());
		detail.setBackground(new Color(0x32291d));
		detail.setOpaque(true);
		detail.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, EDGE),
			BorderFactory.createEmptyBorder(9, 16, 10, 16)));
		detailTitle = new TextBlock(ui, "", FontRole.BODY, Tone.ACCENT);
		detailCopy = new TextBlock(ui, "", FontRole.SMALL, Tone.TEXT);
		detail.add(detailTitle);
		detail.add(detailCopy);
		detail.setVisible(false);

		for (Node node : model.data.nodes) {
			Milestone button = new Milestone(node);
			milestones.put(node.key, button);
			graph.add(button);
		}
		add(header, BorderLayout.NORTH);
		add(scroll, BorderLayout.CENTER);
		add(detail, BorderLayout.SOUTH);
		refresh(model);
	}

	void showMap(Window owner) {
		if (dialog == null) {
			dialog = new JDialog(owner, "Pathfinder · Full Map", JDialog.ModalityType.MODELESS);
			dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
			dialog.setContentPane(this);
			dialog.setMinimumSize(new Dimension(540, 300));
			dialog.setSize(820, 670);
			dialog.setLocationRelativeTo(owner);
		}
		boolean opening = !dialog.isVisible();
		dialog.setVisible(true);
		dialog.toFront();
		if (opening) SwingUtilities.invokeLater(() -> center(pathfinderModel.current()));
	}

	void close() {
		if (dialog != null) dialog.dispose();
	}

	void refresh(PathfinderModel model) {
		this.pathfinderModel = model;
		for (Milestone card : milestones.values()) {
			State state = model.state(card.node.key);
			card.getAccessibleContext().setAccessibleName(card.node.name + ", " + state.label);
			card.repaint();
		}
		focus.setEnabled(model.current() != null);
		updateDetail();
		graph.revalidate();
		graph.repaint();
	}

	private JButton control(String label, String accessible, Runnable action) {
		JButton button = new JButton(label) {
			@Override protected void paintComponent(Graphics g) {
				Graphics2D g2 = Paints.prepare(g);
				Color edge = hasFocus() ? GOLD : EDGE;
				Color fill = getModel().isRollover() ? new Color(0x5b462b) : new Color(0x443625);
				paintBox(g2, getWidth(), getHeight(), fill, new Color(0x2c261d), edge);
				g2.setFont(getFont());
				g2.setColor(isEnabled() ? INK : new Color(0x988a74));
				FontMetrics fm = g2.getFontMetrics();
				g2.drawString(label, (getWidth() - fm.stringWidth(label)) / 2, (getHeight() - fm.getHeight()) / 2 + fm.getAscent());
				g2.dispose();
			}
		};
		styleButton(button);
		button.setFont(uiContext.font(FontRole.BODY).deriveFont(Font.BOLD, 12f));
		int textWidth = button.getFontMetrics(button.getFont()).stringWidth(label);
		button.setPreferredSize(new Dimension(Math.max(32, textWidth + 22), 30));
		button.getAccessibleContext().setAccessibleName(accessible);
		button.addActionListener(e -> action.run());
		return button;
	}

	private static void styleScrollBar(JScrollBar bar) {
		bar.setUnitIncrement(24);
		bar.setUI(new BasicScrollBarUI() {
			@Override protected void configureScrollBarColors() {
				scrollBarWidth = 10;
				trackColor = new Color(0x211d16);
				thumbColor = new Color(0x847052);
			}

			@Override protected void paintThumb(Graphics g, javax.swing.JComponent c, Rectangle bounds) {
				if (bounds.isEmpty() || !c.isEnabled()) return;
				Graphics2D g2 = Paints.prepare(g);
				g2.setColor(thumbColor);
				g2.fillRoundRect(bounds.x + 1, bounds.y + 1, bounds.width - 2, bounds.height - 2, 5, 5);
				g2.dispose();
			}

			@Override protected JButton createDecreaseButton(int orientation) { return scrollArrow(); }
			@Override protected JButton createIncreaseButton(int orientation) { return scrollArrow(); }
		});
	}

	private static JButton scrollArrow() {
		JButton button = new JButton();
		button.setPreferredSize(new Dimension(0, 0));
		button.setFocusable(false);
		return button;
	}

	private static void styleButton(JButton button) {
		button.setOpaque(false);
		button.setContentAreaFilled(false);
		button.setBorderPainted(false);
		button.setFocusPainted(false);
		button.setRolloverEnabled(true);
	}

	private static void paintBox(Graphics2D g, int w, int h, Color top, Color bottom, Color border) {
		g.setPaint(new GradientPaint(0, 0, top, 0, h, bottom));
		g.fillRoundRect(1, 1, w - 2, h - 2, 9, 9);
		g.setColor(border);
		g.drawRoundRect(1, 1, w - 3, h - 3, 9, 9);
	}

	private void updateDetail() {
		if (selected == null) return;
		detailTitle.setText(selected.name + " · " + pathfinderModel.state(selected.key).label);
		detailCopy.setText(selected.detail);
		detail.setVisible(true);
		revalidate();
	}

	private void center(Node node) {
		if (node == null || !isShowing()) return;
		Rectangle b = milestones.get(node.key).getBounds();
		moveViewport(b.getCenterX(), b.getCenterY());
	}

	private void zoom(double change) {
		double next = Math.max(0.8, Math.min(1.6, zoom + change));
		if (next == zoom) return;
		Rectangle view = scroll.getViewport().getViewRect();
		double ratio = next / zoom;
		double graphX = graph.offset();
		zoom = next;
		graph.revalidate();
		validate();
		moveViewport(graph.offset() + (view.getCenterX() - graphX) * ratio, view.getCenterY() * ratio);
		graph.repaint();
	}

	private void moveViewport(double x, double y) {
		JViewport viewport = scroll.getViewport();
		Dimension view = viewport.getExtentSize();
		Dimension size = viewport.getViewSize();
		viewport.setViewPosition(new Point(
			Math.max(0, Math.min(size.width - view.width, (int) Math.round(x - view.width / 2.0))),
			Math.max(0, Math.min(size.height - view.height, (int) Math.round(y - view.height / 2.0)))));
	}

	private int scaled(int value) { return (int) Math.round(value * zoom); }

	private final class Milestone extends JButton {
		private final Node node;

		Milestone(Node node) {
			this.node = node;
			setName("pf-map-node-" + node.key);
			styleButton(this);
			addActionListener(e -> {
				Milestone previous = selected == null ? null : milestones.get(selected.key);
				selected = node;
				if (previous != null) previous.repaint();
				repaint();
				updateDetail();
			});
		}

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = Paints.prepare(g);
			State state = pathfinderModel.state(node.key);
			boolean current = state == State.CURRENT;
			boolean active = selected == node || hasFocus() || getModel().isRollover();
			Color status = PathfinderMapPreview.stateColor(state);
			Color border = current || active ? GOLD : state == State.COMPLETE ? COMPLETE_EDGE : EDGE;
			Color top = current ? new Color(0x554023) : new Color(0x3b3427);
			if (active) top = top.brighter();
			paintBox(g2, getWidth(), getHeight(), top, new Color(0x211e17), border);

			BufferedImage sprite = sprites.apply(node);
			int left = scaled(12);
			if (sprite != null) {
				int size = scaled(23);
				double factor = Math.min(size / (double) sprite.getWidth(), size / (double) sprite.getHeight());
				int w = Math.max(1, (int) Math.round(sprite.getWidth() * factor));
				int h = Math.max(1, (int) Math.round(sprite.getHeight() * factor));
				Paints.sprite(g2, sprite, left + (size - w) / 2, (getHeight() - h) / 2, w, h, 1f);
				left += size + scaled(8);
			}
			Font title = uiContext.font(FontRole.BODY).deriveFont(Font.BOLD, Math.max(11, scaled(13)));
			Font subtitle = uiContext.font(FontRole.SMALL).deriveFont((float) Math.max(10, scaled(11)));
			g2.setFont(title);
			FontMetrics fm = g2.getFontMetrics();
			List<String> lines = TextWrap.wrap(node.name, fm, getWidth() - left - scaled(10));
			int titleLine = scaled(18), statusLine = scaled(16), gap = scaled(3);
			int y = (getHeight() - (lines.size() * titleLine + gap + statusLine)) / 2;
			g2.setColor(state == State.BLOCKED ? new Color(0xc3b7a0) : INK);
			for (String line : lines) {
				g2.drawString(line, left, y + (titleLine - fm.getHeight()) / 2 + fm.getAscent());
				y += titleLine;
			}
			y += gap;
			g2.setFont(subtitle);
			g2.setColor(status);
			int dot = scaled(6);
			g2.fillOval(left, y + (statusLine - dot) / 2, dot, dot);
			g2.setColor(state == State.BLOCKED ? new Color(0xb0a48b) : status);
			FontMetrics small = g2.getFontMetrics();
			g2.drawString(state.label, left + dot + scaled(5), y + (statusLine - small.getHeight()) / 2 + small.getAscent());
			g2.dispose();
		}
	}

	private final class Graph extends JPanel {
		Graph() {
			super(null);
			setName("pf-full-graph");
			setBackground(TERRAIN);
		}

		int offset() { return Math.max(0, (getWidth() - scaled(GRAPH_WIDTH)) / 2); }

		@Override public Dimension getPreferredSize() { return new Dimension(scaled(GRAPH_WIDTH), scaled(870)); }

		@Override public void doLayout() {
			milestones.forEach((key, card) -> {
				Point position = POSITIONS.get(key);
				card.setBounds(offset() + scaled(position.x), scaled(position.y), scaled(CARD_WIDTH), scaled(65));
			});
		}

		@Override protected void paintComponent(Graphics g) {
			super.paintComponent(g);
			Graphics2D g2 = Paints.prepare(g);
			g2.setPaint(new GradientPaint(0, 0, new Color(0x313326), getWidth(), getHeight(), new Color(0x191b15)));
			g2.fillRect(0, 0, getWidth(), getHeight());
			g2.setStroke(new BasicStroke(1.6f));
			for (Node node : pathfinderModel.data.nodes) {
				Rectangle to = milestones.get(node.key).getBounds();
				for (String key : node.deps) {
					Rectangle from = milestones.get(key).getBounds();
					double start = from.getMaxY() - 1, end = to.getMinY() + 1, mid = (start + end) / 2;
					g2.setColor(pathfinderModel.state(key) == State.COMPLETE ? COMPLETE_EDGE : EDGE);
					g2.draw(new CubicCurve2D.Double(from.getCenterX(), start, from.getCenterX(), mid,
						to.getCenterX(), mid, to.getCenterX(), end));
				}
			}
			g2.dispose();
		}
	}
}
