package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;

import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.PathfinderModel.State;
import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.layout.StackPanel;
import com.feralenterprises.raccoon.ui.paint.Paints;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import javax.swing.JComponent;

final class PathfinderMapPreview extends JComponent implements HeightForWidth {
	private static final int SIZE = 72;
	private static final int GAP = 6;
	private static final String[] KEYS = {"plague", "mourn2", "reqs", "sote", "seed", "shards", "method"};
	private static final int[][] POINTS = {{36, 11}, {17, 28}, {55, 28}, {36, 43}, {15, 57}, {36, 61}, {57, 57}};
	private static final int[][] EDGES = {{0, 1}, {0, 2}, {1, 3}, {2, 3}, {3, 4}, {3, 5}, {3, 6}};
	private static final Color INK = new Color(0x634e32);
	private static final RadialGradientPaint PAPER = new RadialGradientPaint(36, 37, 49,
		new float[] {0, 1}, new Color[] {new Color(0xd7bc83), new Color(0x906630)});

	private final PathfinderModel model;
	private final StackPanel controls;

	PathfinderMapPreview(PathfinderModel model, StackPanel controls) {
		this.model = model;
		this.controls = controls;
		setName("pf-mini-map");
		add(controls);
	}

	@Override public int heightForWidth(int width) {
		return Math.max(SIZE, controls.heightForWidth(Math.max(1, width - SIZE - GAP)));
	}

	@Override public void doLayout() {
		int width = Math.max(1, getWidth() - SIZE - GAP);
		int height = controls.heightForWidth(width);
		controls.setBounds(SIZE + GAP, (getHeight() - height) / 2, width, height);
	}

	@Override protected void paintComponent(Graphics g) {
		Graphics2D g2 = Paints.prepare(g);
		g2.translate(0, (getHeight() - SIZE) / 2);
		g2.setPaint(PAPER);
		g2.fillRoundRect(0, 0, SIZE, SIZE, 5, 5);
		g2.setColor(new Color(0xa47d44));
		g2.drawRoundRect(0, 0, SIZE - 1, SIZE - 1, 5, 5);
		g2.setColor(INK);
		g2.setStroke(new BasicStroke(1.6f));
		for (int[] edge : EDGES) {
			int[] a = POINTS[edge[0]], b = POINTS[edge[1]];
			g2.drawLine(a[0], a[1], b[0], b[1]);
		}
		for (int i = 0; i < KEYS.length; i++) {
			int x = POINTS[i][0] - 5, y = POINTS[i][1] - 5;
			g2.setColor(stateColor(model.state(KEYS[i])));
			g2.fillOval(x, y, 10, 10);
			g2.setColor(INK);
			g2.drawOval(x, y, 10, 10);
		}
		g2.dispose();
	}

	static Color stateColor(State state) {
		switch (state) {
			case COMPLETE: return new Color(0x789b42);
			case CURRENT: return new Color(0xe6ac38);
			case AVAILABLE: return new Color(0xe5cf99);
			case BLOCKED: return new Color(0x6e6651);
			default: return new Color(0xa99b7a);
		}
	}
}
