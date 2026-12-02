package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;

import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.PathfinderData.Node;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.PathfinderModel.State;
import com.feralenterprises.raccoon.ui.component.RButton;
import com.feralenterprises.raccoon.ui.component.TextBlock;
import com.feralenterprises.raccoon.ui.component.Tone;
import com.feralenterprises.raccoon.ui.layout.StackPanel;
import com.feralenterprises.raccoon.ui.paint.Paints;
import com.feralenterprises.raccoon.ui.theme.FontRole;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.geom.CubicCurve2D;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;

final class PathfinderFullMap extends JDialog {
	// Positions in the approved Bowfa route. Dependency edges and states come from the live model.
	private static final Map<String, Point> POSITIONS = Map.ofEntries(
		Map.entry("plague", new Point(225, 24)), Map.entry("bio", new Point(225, 102)),
		Map.entry("pass", new Point(225, 180)), Map.entry("regicide", new Point(225, 258)),
		Map.entry("roving", new Point(225, 336)), Map.entry("mourn1", new Point(225, 414)),
		Map.entry("mourn2", new Point(225, 492)), Map.entry("reqs", new Point(456, 492)),
		Map.entry("sote", new Point(340, 588)), Map.entry("seed", new Point(108, 684)),
		Map.entry("shards", new Point(340, 684)), Map.entry("method", new Point(572, 684)),
		Map.entry("bow", new Point(340, 780)));
	private static final Color TERRAIN = new Color(0x29281d);
	private static final Color EDGE = new Color(0x8d7954);
	private static final Color COMPLETE_EDGE = new Color(0x8fae54);

	private final Map<String, RButton> milestones = new LinkedHashMap<>();
	private final Graph graph = new Graph();
	private final JScrollPane scroll = new JScrollPane(graph);
	private final StackPanel detail = new StackPanel(4);
	private final TextBlock detailTitle;
	private final TextBlock detailCopy;
	private final RButton focus;
	private PathfinderModel model;
	private Node selected;
	private double zoom = 1;

	PathfinderFullMap(Window owner, UiContext ui, PathfinderModel model) {
		super(owner, "Pathfinder · Full Map", ModalityType.MODELESS);
		setName("pf-full-map");
		setDefaultCloseOperation(DISPOSE_ON_CLOSE);
		setMinimumSize(new Dimension(540, 300));

		JPanel header = new JPanel(new FlowLayout(FlowLayout.TRAILING, 6, 4));
		header.setBackground(TERRAIN);
		header.add(new TextBlock(ui, "Bow of Faerdhinen", FontRole.TITLE, Tone.ACCENT));
		RButton out = new RButton(ui, "−");
		out.getAccessibleContext().setAccessibleName("Zoom out");
		out.addActionListener(e -> zoom(-0.1));
		header.add(out);
		RButton in = new RButton(ui, "+");
		in.getAccessibleContext().setAccessibleName("Zoom in");
		in.addActionListener(e -> zoom(0.1));
		header.add(in);
		focus = new RButton(ui, "Focus next step");
		focus.setName("pf-focus-next");
		focus.addActionListener(e -> center(this.model.current()));
		header.add(focus);

		scroll.getViewport().setBackground(TERRAIN);
		scroll.getVerticalScrollBar().setUnitIncrement(24);
		scroll.getHorizontalScrollBar().setUnitIncrement(24);
		detail.setBackground(TERRAIN);
		detail.setOpaque(true);
		detail.setBorder(BorderFactory.createEmptyBorder(6, 10, 8, 10));
		detailTitle = new TextBlock(ui, "", FontRole.BODY, Tone.ACCENT);
		detailCopy = new TextBlock(ui, "", FontRole.SMALL, Tone.TEXT);
		detail.add(detailTitle);
		detail.add(detailCopy);
		detail.setVisible(false);

		for (Node node : model.data.nodes) {
			RButton button = new RButton(ui, "");
			button.setName("pf-map-node-" + node.key);
			button.addActionListener(e -> {
				selected = node;
				updateDetail();
			});
			milestones.put(node.key, button);
			graph.add(button);
		}
		add(header, BorderLayout.NORTH);
		add(scroll, BorderLayout.CENTER);
		add(detail, BorderLayout.SOUTH);
		refresh(model);
		setSize(820, 670);
		setLocationRelativeTo(owner);
	}

	void showMap() {
		boolean opening = !isVisible();
		setVisible(true);
		toFront();
		if (opening) {
			SwingUtilities.invokeLater(() -> center(this.model.current()));
		}
	}

	void refresh(PathfinderModel model) {
		this.model = model;
		for (Node node : model.data.nodes) {
			RButton button = milestones.get(node.key);
			State state = model.state(node.key);
			button.setText(node.name + " · " + state.label);
			button.getModel().setSelected(state == State.CURRENT);
			button.setBorder(BorderFactory.createLineBorder(PathfinderMapPreview.stateColor(state)));
			button.setBorderPainted(true);
		}
		focus.setEnabled(model.current() != null);
		updateDetail();
		graph.revalidate();
		graph.repaint();
	}

	private void updateDetail() {
		if (selected == null) return;
		detailTitle.setText(selected.name + " · " + model.state(selected.key).label);
		detailCopy.setText(selected.detail);
		detail.setVisible(true);
	}

	private void center(Node node) {
		if (node == null || !isShowing()) return;
		Rectangle b = milestones.get(node.key).getBounds();
		moveViewport(b.getCenterX(), b.getCenterY());
	}

	private void zoom(double change) {
		double next = Math.max(0.85, Math.min(1.6, zoom + change));
		if (next == zoom) return;
		Rectangle view = scroll.getViewport().getViewRect();
		double ratio = next / zoom;
		zoom = next;
		graph.revalidate();
		validate();
		moveViewport(view.getCenterX() * ratio, view.getCenterY() * ratio);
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

	private final class Graph extends JPanel {
		Graph() {
			super(null);
			setName("pf-full-graph");
			setBackground(TERRAIN);
		}

		@Override public Dimension getPreferredSize() { return new Dimension(scaled(880), scaled(885)); }

		@Override public void doLayout() {
			milestones.forEach((key, button) -> {
				Point position = POSITIONS.get(key);
				int w = scaled(204);
				button.setBounds(scaled(position.x), scaled(position.y), w, Math.max(scaled(54), button.heightForWidth(w)));
			});
		}

		@Override protected void paintComponent(Graphics g) {
			super.paintComponent(g);
			Graphics2D g2 = Paints.prepare(g);
			g2.setStroke(new BasicStroke(2f));
			for (Node node : model.data.nodes) {
				Rectangle to = milestones.get(node.key).getBounds();
				for (String key : node.deps) {
					Rectangle from = milestones.get(key).getBounds();
					double start = from.getMaxY(), end = to.getMinY(), mid = (start + end) / 2;
					g2.setColor(model.state(key) == State.COMPLETE ? COMPLETE_EDGE : EDGE);
					g2.draw(new CubicCurve2D.Double(from.getCenterX(), start, from.getCenterX(), mid,
						to.getCenterX(), mid, to.getCenterX(), end));
				}
			}
			g2.dispose();
		}
	}
}
