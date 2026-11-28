package com.feralenterprises.raccoon.ui.r02.paint;

import java.awt.image.BufferedImage;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Byte-bounded LRU cache for rendered static layers (chrome, shadows, glows, background strips, hero layers). Keys must
 * include everything the pixels depend on (size, device scale, state, environment). Thread-safe; renders outside the
 * lock may race harmlessly (last writer wins, identical pixels).
 */
public final class PaintCache {
	/**
	 * Separate budgets so large layers never evict small chrome: chrome, shadows and text glows (24 MB); route
	 * backdrops (52 MB: all 15 routes at 2x, 13 MB at 1x, because a backdrop miss costs ~40-60 ms on the EDT);
	 * header layers (16 MB: about 18 encounters at 2x, LRU). Worst case 92 MB of ARGB at 2x; see the handoff for the
	 * lower-memory alternative.
	 */
	public static final PaintCache SHARED = new PaintCache(24L << 20);
	public static final PaintCache BACKDROPS = new PaintCache(52L << 20);
	public static final PaintCache HEADERS = new PaintCache(16L << 20);

	private final long capBytes;
	private final LinkedHashMap<Object, BufferedImage> map = new LinkedHashMap<>(64, 0.75f, true);
	private long bytes;
	private long hits, misses, evictions;

	public PaintCache(long capBytes) { this.capBytes = capBytes; }

	public BufferedImage get(Object key, Supplier<BufferedImage> render) {
		synchronized (this) {
			BufferedImage b = map.get(key);
			if (b != null) { hits++; return b; }
			misses++;
		}
		BufferedImage made = render.get();
		synchronized (this) {
			BufferedImage prev = map.put(key, made);
			if (prev != null) bytes -= size(prev);
			bytes += size(made);
			Iterator<Map.Entry<Object, BufferedImage>> it = map.entrySet().iterator();
			while (bytes > capBytes && it.hasNext()) {
				Map.Entry<Object, BufferedImage> e = it.next();
				if (e.getValue() == made) continue;
				bytes -= size(e.getValue());
				it.remove();
				evictions++;
			}
		}
		return made;
	}

	static long size(BufferedImage b) { return 4L * b.getWidth() * b.getHeight(); }

	public synchronized void clear() { map.clear(); bytes = 0; }
	public synchronized long bytes() { return bytes; }
	public synchronized int entries() { return map.size(); }
	public synchronized String stats() { return "entries=" + map.size() + " bytes=" + bytes + " hits=" + hits + " misses=" + misses + " evictions=" + evictions; }
}
