package com.feralenterprises.raccoon.ui.r02.living;

import com.feralenterprises.raccoon.ui.r02.env.AmbientClock;
import java.awt.Rectangle;
import java.awt.event.HierarchyEvent;
import java.awt.image.BufferedImage;
import java.util.Objects;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;

/**
 * Drives one Living Gielinor stage: composes its static layers off the EDT, caches them, and keeps a cadence-limited
 * subscription on the shell's existing {@link AmbientClock} only while the host is showing, animated and not under
 * reduced motion. Nothing here ever runs on a hidden panel: the clock subscription and any pending composition are
 * dropped as soon as the host leaves the screen, and a result that arrives late for an old size, scene or disposed
 * host is discarded rather than installed.
 *
 * <p>Threading: {@link #request} and every accessor are EDT-only; {@link Composer#compose} runs on one shared, bounded,
 * daemon worker and must only read its own detached inputs.
 */
public final class SceneDriver implements AmbientClock.Animated {
	/** Builds the static layers for one key. Runs off the EDT. Return null when nothing could be composed. */
	@FunctionalInterface
	public interface Composer {
		BufferedImage compose(BooleanSupplier cancelled);
	}

	/** One worker for every stage; at most four queued jobs (the oldest is dropped: it is stale by then). */
	private static final ThreadPoolExecutor WORKER = new ThreadPoolExecutor(1, 1, 30, TimeUnit.SECONDS,
		new ArrayBlockingQueue<>(4), r -> {
			Thread t = new Thread(r, "raccoon-living-compose");
			t.setDaemon(true);
			t.setPriority(Thread.MIN_PRIORITY);
			return t;
		}, new ThreadPoolExecutor.DiscardOldestPolicy());
	static { WORKER.allowCoreThreadTimeOut(true); }

	/** Composed layers for all stages; 1.6 Mpx is about two full-height pages at 2x. */
	private static final LayerCache LAYERS = new LayerCache(1_600_000);

	private final JComponent host;
	private final AmbientClock clock;
	private final long minIntervalNanos;
	private final Supplier<Rectangle> dirty;
	private final long started = System.nanoTime();
	private boolean animated = true, registered, disposed;
	private long lastRepaint;
	private String key, pending;
	private BufferedImage base;
	private final AtomicLong generation = new AtomicLong();
	// telemetry (EDT)
	private long ticks, composes, cacheHits, dropped;

	/**
	 * @param fps     the most frames per second this stage repaints at (the shared clock runs at 30)
	 * @param dirty   the animated region in host coordinates (null: the whole host)
	 */
	public SceneDriver(JComponent host, AmbientClock clock, int fps, Supplier<Rectangle> dirty) {
		this.host = Objects.requireNonNull(host);
		this.clock = clock;
		this.minIntervalNanos = 1_000_000_000L / Math.max(1, Math.min(30, fps)) - 4_000_000L;
		this.dirty = dirty;
		host.addHierarchyListener(e -> {
			if ((e.getChangeFlags() & (HierarchyEvent.SHOWING_CHANGED | HierarchyEvent.DISPLAYABILITY_CHANGED)) != 0) sync();
		});
	}

	// ------------------------------------------------------------------ motion

	/** Animated (true) or a still frame (false). Reduced motion on the shell always wins. */
	public void setAnimated(boolean on) {
		if (animated == on) return;
		animated = on;
		sync();
		host.repaint();
	}

	public boolean animated() { return animated; }

	/** True when frames are actually advancing: animated, not reduced motion, and showing. */
	public boolean moving() { return animated && clock != null && !clock.reducedMotion() && host.isShowing(); }

	/** Seconds for motion, or 0 when still (every effect is drawn at its rest frame). */
	public double seconds() { return moving() ? (System.nanoTime() - started) / 1e9 : 0; }

	/** Re-evaluates the clock subscription. Called on show, hide, dispose and motion changes. */
	public void sync() {
		boolean want = !disposed && clock != null && animated && host.isShowing();
		if (want && !registered) { clock.register(this); registered = true; }
		else if (!want && registered) { clock.unregister(this); registered = false; }
		if (clock != null) clock.update();
		if (!host.isShowing()) pending = null; // a hidden stage composes nothing
	}

	public void dispose() {
		disposed = true;
		generation.incrementAndGet();
		pending = null;
		sync();
	}

	@Override public JComponent component() { return host; }

	@Override public Rectangle animatedBounds() {
		Rectangle r = dirty == null ? null : dirty.get();
		return r != null ? r : new Rectangle(0, 0, host.getWidth(), host.getHeight());
	}

	@Override public boolean repaintOnTick(long nowNanos) {
		if (!moving()) return false;
		if (nowNanos - lastRepaint < minIntervalNanos) return false;
		lastRepaint = nowNanos;
		ticks++;
		return true;
	}

	// ------------------------------------------------------------------ static layers

	/** The installed static layers (null until the first composition for the current key lands). */
	public BufferedImage base() { return base; }

	public String key() { return key; }

	/**
	 * Ensures the static layers for {@code nextKey} (which must encode everything that changes the pixels: scene,
	 * data revision, logical size and device scale). A cached raster is installed at once; otherwise the previous
	 * raster stays on screen while the worker composes the new one, and the host repaints when it lands.
	 */
	public void request(String nextKey, Composer composer) {
		if (disposed || nextKey.equals(key) || nextKey.equals(pending)) return;
		BufferedImage cached = LAYERS.get(nextKey);
		if (cached != null) {
			cacheHits++;
			install(nextKey, cached);
			return;
		}
		if (!host.isShowing()) return; // composed when it is shown again
		pending = nextKey;
		long gen = generation.incrementAndGet();
		BooleanSupplier cancelled = () -> gen != generation.get();
		WORKER.execute(() -> {
			if (cancelled.getAsBoolean()) return;
			BufferedImage img;
			try {
				img = composer.compose(cancelled);
			} catch (RuntimeException failure) {
				img = null;
			}
			BufferedImage result = img;
			SwingUtilities.invokeLater(() -> {
				if (cancelled.getAsBoolean() || disposed || !nextKey.equals(pending)) { dropped++; return; }
				pending = null;
				composes++;
				if (result != null) LAYERS.put(nextKey, result);
				install(nextKey, result);
			});
		});
	}

	private void install(String k, BufferedImage img) {
		key = k;
		base = img;
		host.repaint();
	}

	/**
	 * A one-off composition on the shared worker (an actor portrait): a cached result is delivered at once; otherwise
	 * {@code onEdt} runs on the EDT with the result (or null), unless {@code alive} has turned false by then.
	 */
	public static void submit(String key, BooleanSupplier alive, Composer composer, java.util.function.Consumer<BufferedImage> onEdt) {
		BufferedImage cached = LAYERS.get(key);
		if (cached != null) { onEdt.accept(cached); return; }
		BooleanSupplier cancelled = () -> !alive.getAsBoolean();
		WORKER.execute(() -> {
			if (cancelled.getAsBoolean()) return;
			BufferedImage img;
			try { img = composer.compose(cancelled); } catch (RuntimeException failure) { img = null; }
			BufferedImage result = img;
			if (result != null) LAYERS.put(key, result);
			SwingUtilities.invokeLater(() -> { if (alive.getAsBoolean()) onEdt.accept(result); });
		});
	}

	// ------------------------------------------------------------------ telemetry

	public long ticks() { return ticks; }
	public long composes() { return composes; }
	public long cacheHits() { return cacheHits; }
	public long dropped() { return dropped; }
	public boolean registered() { return registered; }
	public static LayerCache layers() { return LAYERS; }
}
