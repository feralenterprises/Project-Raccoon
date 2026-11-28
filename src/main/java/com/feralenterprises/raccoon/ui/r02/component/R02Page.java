package com.feralenterprises.raccoon.ui.r02.component;

import com.feralenterprises.raccoon.ui.layout.StackPanel;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import javax.swing.BorderFactory;

/**
 * A page column with the approved rhythm (7 px gutters, 6 px between cards, 7 px top) that paints its cards' outer
 * shadows into the gutters and gaps before the cards paint themselves. Transparent: the route backdrop shows through.
 */
public class R02Page extends StackPanel {
	public R02Page() { this(7, 6); }

	public R02Page(int gutter, int gap) {
		super(gap);
		setOpaque(false);
		setBorder(BorderFactory.createEmptyBorder(gutter, gutter, gutter, gutter));
	}

	@Override
	protected void paintComponent(Graphics g0) {
		super.paintComponent(g0);
		paintChildShadows(this, (Graphics2D) g0);
	}

	/** Paints every visible {@link R02Card} child's outer shadow; any container holding cards can call this. */
	public static void paintChildShadows(java.awt.Container parent, Graphics2D g) {
		Graphics2D s = (Graphics2D) g.create();
		for (Component c : parent.getComponents()) {
			if (!(c instanceof R02Card) || !c.isVisible()) continue;
			((R02Card) c).style().paintOuterShadow(s, c.getX(), c.getY(), c.getWidth(), c.getHeight());
		}
		s.dispose();
	}
}
