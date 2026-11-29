package com.feralenterprises.raccoon.playtest.r02.itemicon;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.IntFunction;
import java.util.function.LongSupplier;
import javax.swing.SwingUtilities;

/** Shared cache for base item sprites (quantity 1, no stack count). Treat returned images as read-only. */
public final class ItemIconCache implements AutoCloseable {
	static final int MEMORY_CAPACITY = 2048;
	static final int BANK_CAPACITY = 4096;
	static final int VISIBLE_CAPACITY = 512;
	static final long RENDER_INTERVAL = TimeUnit.MILLISECONDS.toNanos(100);
	static final long RETRY_INTERVAL = TimeUnit.SECONDS.toNanos(5);

	private final Path cacheFile;
	private final int revision;
	private final IntFunction<BufferedImage> render;
	private final Runnable repaint;
	private final LongSupplier clock;
	private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
		Thread thread = new Thread(task, "raccoon-item-icons");
		thread.setDaemon(true);
		thread.setPriority(Thread.MIN_PRIORITY);
		return thread;
	});
	private final Map<Integer, BufferedImage> memory = new LinkedHashMap<>(64, 0.75f, true);
	private final Map<Integer, Long> failures = new LinkedHashMap<>();
	private final Set<Integer> visible = new LinkedHashSet<>();
	private Set<Integer> bank = new LinkedHashSet<>();
	private int accountGeneration;
	private int bankGeneration;
	private Request active;
	private boolean lookupQueued;
	private boolean diskMiss;
	private boolean rendering;
	private boolean repaintQueued;
	private int repaintGeneration;
	private boolean closed;
	private long lastRender;
	private boolean rendered;

	// Disk state belongs exclusively to the worker.
	private ItemIconStore store;
	private boolean storeAttempted;

	/** The owner supplies a profile-local file (or null), a renderer revision, and a cheap EDT repaint callback. */
	public ItemIconCache(Path cacheFile, int revision, IntFunction<BufferedImage> render, Runnable repaint) {
		this(cacheFile, revision, render, repaint, System::nanoTime);
	}

	ItemIconCache(Path cacheFile, int revision, IntFunction<BufferedImage> render, Runnable repaint, LongSupplier clock) {
		this.cacheFile = cacheFile;
		this.revision = revision;
		this.render = Objects.requireNonNull(render);
		this.repaint = Objects.requireNonNull(repaint);
		this.clock = clock;
	}

	/** Use the current account's verified or saved IDs. Submit membership changes, including empty banks. */
	public void warmBank(Collection<Integer> ids) {
		Set<Integer> next = new LinkedHashSet<>();
		// Bound the number of inspected entries as well as the resulting set.
		Iterator<Integer> it = ids.iterator();
		for (int i = 0; i < BANK_CAPACITY && it.hasNext(); i++) {
			Integer id = it.next();
			if (id != null && id >= 0) next.add(id);
		}
		synchronized (this) {
			if (closed) return;
			bank = next;
			bankGeneration++;
			advance();
		}
	}

	/** Call at account detach/switch. In-flight generic art may finish; old demand is discarded. */
	public synchronized void clearDemand() {
		if (closed) return;
		accountGeneration++;
		bankGeneration++;
		visible.clear();
		bank.clear();
		advance();
	}

	/** Drop requests from the previous viewport when it changes, while preserving bank prefetch. */
	public synchronized void clearVisibleDemand() {
		visible.clear();
		advance();
	}

	/** Returns a memory hit immediately. A miss queues visible demand and returns null. */
	public synchronized BufferedImage getOrRequest(int itemId) {
		if (closed || itemId < 0) return null;
		BufferedImage image = memory.get(itemId);
		if (image != null || coolingDown(itemId)) return image;
		if (visible.size() == VISIBLE_CAPACITY && !visible.contains(itemId)) removeFirst(visible);
		visible.add(itemId);
		advance();
		return null;
	}

	/** Call only on the client thread when the game is ready for sprite creation. No disk work occurs here. */
	public void onClientTick() {
		Request request;
		synchronized (this) {
			advance();
			long now = clock.getAsLong();
			if (closed || !diskMiss || rendering || (rendered && now - lastRender < RENDER_INTERVAL)) return;
			request = active;
			rendering = true;
			lastRender = now;
			rendered = true;
		}
		BufferedImage image;
		try {
			image = render.apply(request.id);
		} catch (RuntimeException e) {
			image = null;
		}
		synchronized (this) {
			if (closed) return;
			if (image != null && image.getWidth() == ItemIconStore.WIDTH && image.getHeight() == ItemIconStore.HEIGHT) {
				BufferedImage sprite = image;
				publish(request.id, sprite);
				worker.execute(() -> {
					write(request.id, sprite);
					complete();
				});
			} else {
				if (request.accountGeneration == accountGeneration) {
					failures.put(request.id, clock.getAsLong());
					if (failures.size() > VISIBLE_CAPACITY) removeFirst(failures.keySet());
				}
				finish(request, null);
			}
		}
	}

	// Called with the monitor held. At most one disk lookup, staged miss, or write is active.
	private void advance() {
		if (closed || rendering) return;
		if (diskMiss) {
			boolean wanted = visible.contains(active.id);
			boolean bankWants = bank.contains(active.id) || (active.bankDemand && active.bankGeneration == bankGeneration);
			if (wanted || (bankWants && visible.isEmpty())) return;
			if (bankWants) bank.add(active.id);
			active = null;
			diskMiss = false;
		}
		if (active == null && !lookupQueued && (!visible.isEmpty() || !bank.isEmpty())) {
			lookupQueued = true;
			worker.execute(this::lookup);
		}
	}

	private void lookup() {
		Request request;
		synchronized (this) {
			if (closed) return;
			Set<Integer> queue = visible.isEmpty() ? bank : visible;
			lookupQueued = false;
			if (queue.isEmpty()) return;
			int id = queue.iterator().next();
			request = new Request(id, accountGeneration, bankGeneration, bank.remove(id));
			active = request;
			BufferedImage hit = memory.get(id);
			if (hit != null || coolingDown(id)) {
				finish(request, hit);
				return;
			}
		}
		BufferedImage hit = read(request.id);
		synchronized (this) {
			if (closed) return;
			if (hit != null) {
				finish(request, hit);
			} else {
				diskMiss = true;
				advance();
			}
		}
	}

	private synchronized void finish(Request request, BufferedImage image) {
		if (closed) return;
		publish(request.id, image);
		complete();
	}

	private void publish(int id, BufferedImage image) {
		if (image != null) {
			memory.put(id, image);
			if (memory.size() > MEMORY_CAPACITY) removeFirst(memory.keySet());
		}
		bank.remove(id);
		if (visible.remove(id) && image != null) queueRepaint();
	}

	private synchronized void complete() {
		active = null;
		diskMiss = false;
		rendering = false;
		advance();
	}

	private boolean coolingDown(int id) {
		Long failedAt = failures.get(id);
		return failedAt != null && clock.getAsLong() - failedAt < RETRY_INTERVAL;
	}

	private void queueRepaint() {
		repaintGeneration = accountGeneration;
		if (repaintQueued) return;
		repaintQueued = true;
		SwingUtilities.invokeLater(() -> {
			synchronized (this) {
				repaintQueued = false;
				if (closed || repaintGeneration != accountGeneration) return;
			}
			repaint.run();
		});
	}

	private BufferedImage read(int id) {
		try {
			if (!storeAttempted) {
				storeAttempted = true;
				if (cacheFile != null) store = new ItemIconStore(cacheFile, revision);
			}
			return store == null ? null : store.read(id);
		} catch (IOException | RuntimeException e) {
			closeStore();
			return null;
		}
	}

	private void write(int id, BufferedImage image) {
		try {
			if (store != null) store.write(id, image);
		} catch (IOException | RuntimeException e) {
			closeStore();
		}
	}

	private void closeStore() {
		if (store == null) return;
		try {
			store.close();
		} catch (IOException ignored) {
			// Cache data is disposable.
		}
		store = null;
	}

	/** Stop accepting work immediately and release the store on the worker. Safe on the EDT. */
	@Override
	public synchronized void close() {
		if (closed) return;
		closed = true;
		bank.clear();
		visible.clear();
		memory.clear();
		failures.clear();
		active = null;
		worker.execute(this::closeStore);
		worker.shutdown();
	}

	private static <T> void removeFirst(Set<T> items) {
		Iterator<T> iterator = items.iterator();
		iterator.next();
		iterator.remove();
	}

	private static final class Request {
		private final int id;
		private final int accountGeneration;
		private final int bankGeneration;
		private final boolean bankDemand;

		private Request(int id, int accountGeneration, int bankGeneration, boolean bankDemand) {
			this.id = id;
			this.accountGeneration = accountGeneration;
			this.bankGeneration = bankGeneration;
			this.bankDemand = bankDemand;
		}
	}
}
