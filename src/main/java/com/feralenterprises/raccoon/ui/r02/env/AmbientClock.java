package com.feralenterprises.raccoon.ui.r02.env;

import java.awt.Rectangle;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.swing.JComponent;
import javax.swing.Timer;

/**
 * One 30 fps Swing timer for every animated R02 layer. It runs only while at least one registered component is
 * showing and reduced motion is off; each tick repaints only the registered dirty rectangles. Never touches account
 * data; time is wall-clock seconds since the clock started.
 */
public final class AmbientClock {
	/** A component and the rectangle (component coordinates) its animation dirties. */
	public interface Animated {
		JComponent component();
		Rectangle animatedBounds();
		default boolean repaintOnTick(long nowNanos) { return true; }
	}

	private final Timer timer;
	private final List<Animated> targets = new CopyOnWriteArrayList<>();
	private final long start = System.nanoTime();
	private volatile boolean reducedMotion;

	public AmbientClock() {
		timer = new Timer(33, e -> tick());
		timer.setCoalesce(true);
	}

	public double seconds() { return reducedMotion ? 0 : (System.nanoTime() - start) / 1e9; }
	public boolean reducedMotion() { return reducedMotion; }

	/** Reduced motion freezes every effect at its first frame and stops the timer. */
	public void setReducedMotion(boolean on) {
		reducedMotion = on;
		update();
		for (Animated a : targets) a.component().repaint();
	}

	public void register(Animated a) { targets.add(a); update(); }
	public void unregister(Animated a) { targets.remove(a); update(); }
	public boolean running() { return timer.isRunning(); }

	/** Re-evaluates whether the timer should run (call on show/hide; components do this from a HierarchyListener). */
	public void update() {
		boolean any = !reducedMotion && targets.stream().anyMatch(a -> a.component().isShowing());
		if (any && !timer.isRunning()) timer.start();
		else if (!any && timer.isRunning()) timer.stop();
	}

	private void tick() {
		boolean any = false;
		long now = System.nanoTime();
		for (Animated a : targets) {
			JComponent c = a.component();
			if (!c.isShowing()) continue;
			any = true;
			if (!a.repaintOnTick(now)) continue;
			Rectangle r = a.animatedBounds();
			c.repaint(r.x, r.y, r.width, r.height);
		}
		if (!any) timer.stop();
	}

	public void dispose() { timer.stop(); targets.clear(); }
}
