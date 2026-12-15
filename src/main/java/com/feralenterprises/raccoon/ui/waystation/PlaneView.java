package com.feralenterprises.raccoon.ui.waystation;

import java.awt.AlphaComposite;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import javax.swing.JComponent;

/**
 * A registered plane stack (scene or footer, schema v2) painted at the component width with a centred crop that never
 * resamples and keeps the essential forms out of the right exclusion (ported from the B.2 lab StackPanel). The scene
 * animates its flame frames and breathes its light at no more than the kit rate (capped at 10 Hz) through the shared
 * {@link WaystationClock}, which stops when the view is hidden, scrolled out of view, detached or reduced motion is on.
 * Only the changed rectangles are repainted. The view is decorative: it is not focusable and has no accessible role.
 */
public final class PlaneView extends JComponent implements WaystationClock.Tick {
	private final Waystation ws;
	private final String stackId;
	private int frame;
	private float glow = 1f;
	private long ticks;
	private boolean lit = true;
	private final Rectangle lastDirty = new Rectangle();

	public PlaneView(Waystation ws, String stackId) {
		this.ws = ws;
		this.stackId = stackId;
		setOpaque(false);
		setFocusable(false);
		setName(stackId);
	}

	public PlaneStack stack() { return ws.kit.stack(stackId); }
	public int workspaceHeight() { PlaneStack s = stack(); return s == null ? 0 : s.height; }

	@Override public Dimension getPreferredSize() {
		PlaneStack s = stack();
		return s == null ? new Dimension(0, 0) : new Dimension(s.width, s.height);
	}

	public int cropX() { PlaneStack s = stack(); return s == null ? 0 : s.cropX(getWidth()); }

	/** Footer rule: visible only when it fits below the content bottom (+ clearance) inside the given height. */
	public boolean fits(int height, int contentBottom) {
		PlaneStack s = stack();
		return s != null && (!s.hideWhenOverlapping || contentBottom + s.clearance <= height - s.height);
	}

	/** Extinguishes (false) or lights the lantern: light, glow, halo and flame layers are hidden when unlit. */
	public void setLit(boolean on) { if (lit != on) { lit = on; repaint(); } }
	public boolean lit() { return lit; }

	/** Test hook: a fixed animation state for still captures. */
	public void setStateForTest(float glow, int frame) { this.glow = glow; this.frame = frame; repaint(); }
	public int frameIndex() { return frame; }
	public float glow() { return glow; }
	public Rectangle lastDirty() { return new Rectangle(lastDirty); }
	public long ticks() { return ticks; }

	@Override public void addNotify() {
		super.addNotify();
		PlaneStack s = stack();
		if (s != null && s.frameCount() > 0) WaystationClock.get().attach(this);
	}

	@Override public void removeNotify() { WaystationClock.get().detach(this); super.removeNotify(); }
	@Override public JComponent component() { return this; }
	@Override public double hz() { PlaneStack s = stack(); return Math.min(ws.kit.number("animationHz", 8), s == null ? 8 : s.rateHz); }

	private Rectangle toLocal(Rectangle r) { return new Rectangle(r.x - cropX(), r.y, r.width, r.height); }

	@Override public void tick(long n) {
		PlaneStack s = stack();
		if (s == null || !lit || WaystationClock.get().reducedMotion() || s.frameCount() == 0) return;
		ticks++;
		int old = frame;
		frame = (frame + 1) % s.frameCount();
		Rectangle dirty = null;
		for (PlaneStack.Layer l : s.layers) if (l.frames != null) {
			Rectangle r = l.bounds(old).union(l.bounds(frame));
			dirty = dirty == null ? r : dirty.union(r);
		}
		if (s.breathEveryTicks >= 1 && ticks % s.breathEveryTicks == 0) {
			float next = (float) (1 - s.breathAmplitude * (0.5 + 0.5 * Math.sin(ticks * 0.9) * Math.cos(ticks * 0.37)));
			if (next != glow) {
				glow = next;
				for (PlaneStack.Layer l : s.layers) if (l.intensity) dirty = dirty == null ? l.bounds(0) : dirty.union(l.bounds(0));
			}
		}
		if (dirty == null) return;
		Rectangle local = toLocal(dirty);
		lastDirty.setBounds(local);
		repaint(local);
	}

	private static boolean lightRole(PlaneStack.Layer l) {
		return l.frames != null || l.intensity || "light".equals(l.role) || "glow".equals(l.role) || "halo".equals(l.role);
	}

	@Override protected void paintComponent(Graphics g0) {
		PlaneStack s = stack();
		if (s == null) return;
		Graphics2D g = (Graphics2D) g0.create();
		try {
			int x0 = cropX();
			boolean still = WaystationClock.get().reducedMotion();
			float a = still ? 1f : glow;
			int fi = still ? 0 : frame;
			Rectangle clip = g.getClipBounds();
			for (PlaneStack.Layer l : s.layers) {
				if (!lit && lightRole(l)) continue;
				if (l.frames != null) {
					Rectangle b = l.bounds(fi);
					if (clip != null && !clip.intersects(b.x - x0, b.y, b.width, b.height)) continue;
					Px.image(g, l.frames[Math.floorMod(fi, l.frames.length)], b.x - x0, b.y);
					continue;
				}
				if (clip != null && !clip.intersects(l.x - x0, l.y, l.img.getWidth(), l.img.getHeight())) continue;
				if (l.intensity && a < 1f) {
					Graphics2D gl = (Graphics2D) g.create();
					gl.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, a));
					Px.image(gl, l.img, l.x - x0, l.y);
					gl.dispose();
				} else Px.image(g, l.img, l.x - x0, l.y);
			}
		} finally {
			g.dispose();
		}
	}
}
