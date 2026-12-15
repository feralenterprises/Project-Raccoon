package com.feralenterprises.raccoon.ui.waystation;

import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.HierarchyBoundsListener;
import java.awt.event.HierarchyEvent;
import java.awt.event.HierarchyListener;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * One shared, coalescing Swing timer for every animated component (B.2).
 * <ul>
 * <li>Each subscriber declares its own rate ({@link Tick#hz()}, capped at 10 Hz); the timer runs at the fastest
 * visible subscriber's period and delivers to each subscriber no faster than its own rate.</li>
 * <li>The timer is <b>stopped</b> (not merely skipping) whenever reduced motion is on or no subscriber is showing with
 * a non-empty visible rectangle. Hierarchy, ancestor-bounds and component listeners wake it when a subscriber is
 * shown, scrolled into view, moved or resized.</li>
 * <li>Subscribers attach in addNotify and detach in removeNotify; detaching removes every listener it added.</li>
 * </ul>
 */
public final class WaystationClock {
	public interface Tick {
		void tick(long n);
		JComponent component();
		/** Desired updates per second (the clock caps it at 10). */
		default double hz() { return 10; }
	}

	private static final WaystationClock INSTANCE = new WaystationClock();
	public static WaystationClock get() { return INSTANCE; }

	private final class Sub {
		final Tick t;
		long nextDueNanos;
		final HierarchyListener h = e -> { if ((e.getChangeFlags() & (HierarchyEvent.SHOWING_CHANGED | HierarchyEvent.DISPLAYABILITY_CHANGED)) != 0) update(); };
		final HierarchyBoundsListener hb = new HierarchyBoundsListener() {
			@Override public void ancestorMoved(HierarchyEvent e) { update(); }
			@Override public void ancestorResized(HierarchyEvent e) { update(); }
		};
		final ComponentAdapter c = new ComponentAdapter() {
			@Override public void componentShown(ComponentEvent e) { update(); }
			@Override public void componentHidden(ComponentEvent e) { update(); }
			@Override public void componentMoved(ComponentEvent e) { update(); }
			@Override public void componentResized(ComponentEvent e) { update(); }
		};
		Sub(Tick t) { this.t = t; }
		void listen() { JComponent k = t.component(); k.addHierarchyListener(h); k.addHierarchyBoundsListener(hb); k.addComponentListener(c); }
		void unlisten() { JComponent k = t.component(); k.removeHierarchyListener(h); k.removeHierarchyBoundsListener(hb); k.removeComponentListener(c); }
		double hz() { return Math.max(0.1, Math.min(10.0, t.hz())); }
		long periodNanos() { return (long) (1e9 / hz()); }
	}

	private final Map<Tick, Sub> subs = new ConcurrentHashMap<>();
	private final Timer timer;
	private volatile boolean reducedMotion;
	private long n;
	private final AtomicLong delivered = new AtomicLong(), skipped = new AtomicLong(), starts = new AtomicLong(), stops = new AtomicLong();
	private double capHz = 10;

	private WaystationClock() {
		timer = new Timer(100, e -> fire());
		timer.setCoalesce(true);
		timer.setRepeats(false);   // re-armed after each fire for the earliest due subscriber
	}

	/** Upper bound for every subscriber (the B.1 API; at most 10). */
	public void setHz(double hz) { capHz = Math.min(10.0, Math.max(0.1, hz)); update(); }

	public int delayMs() { return timer.getDelay(); }

	public void setReducedMotion(boolean on) {
		reducedMotion = on;
		update();
		for (Sub s : subs.values()) s.t.component().repaint();
	}

	public boolean reducedMotion() { return reducedMotion; }

	public void attach(Tick t) {
		if (subs.containsKey(t)) return;
		Sub s = new Sub(t);
		subs.put(t, s);
		s.listen();
		update();
	}

	public void detach(Tick t) {
		Sub s = subs.remove(t);
		if (s != null) s.unlisten();
		update();
	}

	public int subscribers() { return subs.size(); }
	public boolean running() { return timer.isRunning(); }
	public long delivered() { return delivered.get(); }
	public long skipped() { return skipped.get(); }
	public long starts() { return starts.get(); }
	public long stops() { return stops.get(); }

	static boolean visible(JComponent c) { return c.isShowing() && !c.getVisibleRect().isEmpty(); }

	/** Re-evaluates the timer: running only if motion is allowed and some subscriber is visible. */
	public void update() {
		if (!SwingUtilities.isEventDispatchThread()) { SwingUtilities.invokeLater(this::update); return; }
		double fastest = 0;
		if (!reducedMotion) for (Sub s : subs.values()) if (visible(s.t.component())) fastest = Math.max(fastest, Math.min(capHz, s.hz()));
		if (fastest <= 0) {
			if (timer.isRunning()) { timer.stop(); stops.incrementAndGet(); }
			return;
		}
		if (!timer.isRunning()) { arm(); starts.incrementAndGet(); }
	}

	/** Arms the one-shot timer for the earliest due visible subscriber (never sooner than the 10 Hz cap). */
	private void arm() {
		long now = System.nanoTime(), due = Long.MAX_VALUE;
		for (Sub s : subs.values()) if (visible(s.t.component())) due = Math.min(due, Math.max(s.nextDueNanos, now));
		if (due == Long.MAX_VALUE) return;
		int ms = (int) Math.max(1, Math.ceil((due - now) / 1e6));
		if (ms > 100000) ms = 100;
		timer.setInitialDelay(ms);
		timer.setDelay(ms);
		timer.restart();
	}

	private void fire() {
		n++;
		long now = System.nanoTime();
		boolean any = false;
		for (Sub s : subs.values()) {
			JComponent c = s.t.component();
			if (!visible(c)) { skipped.incrementAndGet(); continue; }
			any = true;
			long period = Math.max(s.periodNanos(), (long) (1e9 / capHz));
			// tolerate up to 15% early firing of the shared timer so a 10 Hz subscriber is not halved by jitter
			if (now + 2_000_000L < s.nextDueNanos) continue;   // not yet due (2 ms timer slack)
			long next = s.nextDueNanos == 0 ? now + period : s.nextDueNanos + period;
			s.nextDueNanos = next < now ? now + period : next;
			delivered.incrementAndGet();
			s.t.tick(n);
		}
		if (!any || reducedMotion) { update(); return; }
		arm();
	}
}
