package com.feralenterprises.raccoon.ui.shell;

import com.feralenterprises.raccoon.ui.paint.Paints;
import com.feralenterprises.raccoon.ui.paint.ThemedToolTip;
import com.feralenterprises.raccoon.ui.theme.Palette;
import com.feralenterprises.raccoon.ui.theme.Tokens;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Dimension;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Polygon;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JToolTip;
import javax.swing.JViewport;

/**
 * Holds the rail's scroll pane (zero-width bar, wheel and focus scrolling) and adds accessible overflow cues: a chevron
 * button appears at an edge only while more destinations lie beyond it, so short sidebars (e.g. 1080p at 200 %) keep
 * every destination reachable by mouse without a permanent scrollbar or separator (owner correction UI-002/UI-003).
 */
final class RailContainer extends JPanel {
	static final int CUE_H = 14;
	private final JScrollPane scroll;
	private final Cue up, down;

	RailContainer(UiContext ctx, JScrollPane scroll) {
		super(null);
		this.scroll = scroll;
		this.ctxRef = ctx;
		setOpaque(false);
		if (ctx.look() != null) {
			scroll.setOpaque(false);
			scroll.getViewport().setOpaque(false);
		}
		up = new Cue(ctx, true);
		down = new Cue(ctx, false);
		add(up);
		add(down);
		add(scroll);
		scroll.getViewport().addChangeListener(e -> updateCues());
	}

	private UiContext ctxRef;

	/** R02: the approved rail surface behind the (transparent) scroll pane and buttons, full height. */
	@Override
	protected void paintComponent(java.awt.Graphics g) {
		com.feralenterprises.raccoon.ui.r02.R02Look look = com.feralenterprises.raccoon.ui.r02.R02Look.of(ctxRef);
		if (look == null) return;
		com.feralenterprises.raccoon.ui.waystation.Waystation ws = com.feralenterprises.raccoon.ui.waystation.Waystation.of(ctxRef);
		if (ws != null) {
			// Gate C: FR-ART-006 rail backing (quarried stone at reduced brightness). RL-02/03/04/07 art is missing; the
			// R02 inner edge is kept as the rail-to-content separator until RL-04 is commissioned.
			java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
			ws.railBacking(g2, 0, 0, getWidth(), getHeight());
			g2.setColor(new java.awt.Color(0, 0, 0, 150));
			g2.fillRect(getWidth() - 2, 0, 1, getHeight());
			g2.setColor(new java.awt.Color(201, 162, 90, 70));
			g2.fillRect(getWidth() - 1, 0, 1, getHeight());
			g2.dispose();
			return;
		}
		java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
		g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
		com.feralenterprises.raccoon.ui.r02.R02Look.RAIL.paint(g2, new java.awt.geom.Rectangle2D.Double(0, 0, getWidth(), getHeight()), look.skin.images(), false);
		g2.dispose();
	}

	/** Cues overlap the scroll pane, so optimized (non-overlapping) drawing must be off. */
	@Override public boolean isOptimizedDrawingEnabled() { return false; }

	Cue upCue() { return up; }
	Cue downCue() { return down; }

	@Override
	public void doLayout() {
		scroll.setBounds(0, 0, getWidth(), getHeight());
		scroll.doLayout();
		up.setBounds(0, 0, getWidth(), CUE_H);
		down.setBounds(0, getHeight() - CUE_H, getWidth(), CUE_H);
		updateCues();
	}

	void updateCues() {
		JViewport vp = scroll.getViewport();
		if (vp.getView() == null) return;
		int y = vp.getViewPosition().y, max = vp.getView().getHeight() - vp.getHeight();
		up.setVisible(y > 0);
		down.setVisible(max > 0 && y < max);
	}

	private void step(int direction) {
		JViewport vp = scroll.getViewport();
		int max = Math.max(0, vp.getView().getHeight() - vp.getHeight());
		int y = Math.max(0, Math.min(max, vp.getViewPosition().y + direction * (ctxRef.look() != null ? com.feralenterprises.raccoon.ui.r02.R02Look.RAIL_BUTTON_H + com.feralenterprises.raccoon.ui.r02.R02Look.RAIL_GAP : Tokens.RAIL_BUTTON_HEIGHT + 2)));
		vp.setViewPosition(new Point(0, y));
		updateCues();
	}

	final class Cue extends JButton {
		private final UiContext ctx;
		private final boolean upward;

		Cue(UiContext ctx, boolean upward) {
			this.ctx = ctx;
			this.upward = upward;
			setContentAreaFilled(false);
			setBorderPainted(false);
			setFocusPainted(false);
			setOpaque(false);
			setVisible(false);
			String label = upward ? "Scroll destinations up" : "Scroll destinations down";
			setToolTipText(label);
			getAccessibleContext().setAccessibleName(label);
			addActionListener(e -> step(upward ? -1 : 1));
		}

		@Override public JToolTip createToolTip() { return ThemedToolTip.create(ctx, this); }
		@Override public Dimension getPreferredSize() { return new Dimension(Tokens.RAIL_WIDTH, CUE_H); }

		@Override
		protected void paintComponent(Graphics g) {
			Graphics2D g2 = Paints.prepare(g);
			Palette p = ctx.palette();
			int w = getWidth(), h = getHeight();
			g2.setPaint(new GradientPaint(0, upward ? 0 : h, ctx.themed() ? p.background : p.panelRaised, 0, upward ? h : 0,
				Paints.alpha(ctx.themed() ? p.background : p.panelRaised, 0)));
			g2.fillRect(0, 0, w, h);
			g2.setColor(getModel().isRollover() ? p.focus : p.accent);
			int cx = w / 2, cy = h / 2;
			Polygon tri = upward ? new Polygon(new int[]{cx - 5, cx + 5, cx}, new int[]{cy + 2, cy + 2, cy - 3}, 3)
				: new Polygon(new int[]{cx - 5, cx + 5, cx}, new int[]{cy - 2, cy - 2, cy + 3}, 3);
			g2.fillPolygon(tri);
			g2.dispose();
		}
	}
}
