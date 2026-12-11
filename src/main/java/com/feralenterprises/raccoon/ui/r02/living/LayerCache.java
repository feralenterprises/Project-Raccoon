package com.feralenterprises.raccoon.ui.r02.living;

import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Bounded LRU of composed raster layers, keyed by everything that determines their pixels (scene, revision, pose,
 * logical size and device scale). The budget is in pixels, not entries, so one large page layer cannot hide many
 * small ones; an image larger than the whole budget is returned to the caller but never retained. Thread-safe: the
 * worker installs and the EDT reads.
 */
public final class LayerCache {
	private final long budgetPixels;
	private long held;
	private final LinkedHashMap<String, BufferedImage> map = new LinkedHashMap<>(16, 0.75f, true);

	public LayerCache(long budgetPixels) {
		if (budgetPixels <= 0) throw new IllegalArgumentException("budget");
		this.budgetPixels = budgetPixels;
	}

	public synchronized BufferedImage get(String key) { return map.get(key); }

	public synchronized void put(String key, BufferedImage image) {
		if (image == null) return;
		long px = pixels(image);
		BufferedImage old = map.remove(key);
		if (old != null) held -= pixels(old);
		if (px > budgetPixels) return;
		map.put(key, image);
		held += px;
		var it = map.entrySet().iterator();
		while (held > budgetPixels && it.hasNext()) {
			Map.Entry<String, BufferedImage> e = it.next();
			if (e.getKey().equals(key)) continue;
			held -= pixels(e.getValue());
			it.remove();
		}
	}

	public synchronized void clear() { map.clear(); held = 0; }
	public synchronized int size() { return map.size(); }
	public synchronized long heldPixels() { return held; }
	public long budgetPixels() { return budgetPixels; }

	private static long pixels(BufferedImage i) { return (long) i.getWidth() * i.getHeight(); }
}
