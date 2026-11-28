package com.feralenterprises.raccoon.ui.r02.art;

import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Transparency;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

/**
 * Decoded R02 art by manifest name. Decoding never happens on the EDT through {@link #get}: a miss schedules a decode on
 * the supplied executor and returns null (callers draw their labelled placeholder); listeners are told on the EDT when
 * the image arrives. Small art (textures, icons, frames) stays resident; large art (portraits, scenes, environments)
 * lives in a byte-bounded LRU. Every decoded file must match its indexed SHA-256 (fail closed: refused names stay null).
 */
public final class ArtCache {
	/** Decoded size at or below which an image stays resident (160x160 ARGB texture = 100 KB). */
	public static final long RESIDENT_MAX_BYTES = 128L << 10;

	private final ArtIndex index;
	private final ArtSource source;
	private final Executor decoder;
	private final long largeCapBytes;
	private final boolean verify;
	private final Map<String, BufferedImage> resident = new ConcurrentHashMap<>();
	private final LinkedHashMap<String, BufferedImage> large = new LinkedHashMap<>(32, 0.75f, true);
	private long largeBytes;
	private final Set<String> pending = ConcurrentHashMap.newKeySet();
	private final Map<String, String> refused = new ConcurrentHashMap<>();
	private final List<Consumer<String>> listeners = new CopyOnWriteArrayList<>();
	private volatile long decodeNanos, decodes;

	public ArtCache(ArtIndex index, ArtSource source, Executor decoder, long largeCapBytes, boolean verifySha256) {
		this.index = index;
		this.source = source;
		this.decoder = decoder;
		this.largeCapBytes = largeCapBytes;
		this.verify = verifySha256;
	}

	public ArtIndex index() { return index; }

	/** Called on the EDT with the name of every image that becomes available. */
	public void addListener(Consumer<String> l) { listeners.add(l); }
	public void removeListener(Consumer<String> l) { listeners.remove(l); }

	/** The decoded image, or null while it decodes (scheduled) or when it is unknown or refused. Never blocks. */
	public BufferedImage get(String name) {
		BufferedImage b = peek(name);
		if (b != null || refused.containsKey(name) || !index.entry(name).isPresent()) return b;
		if (pending.add(name)) decoder.execute(() -> {
			BufferedImage img = load(name);
			pending.remove(name);
			if (img != null) SwingUtilities.invokeLater(() -> listeners.forEach(l -> l.accept(name)));
		});
		return null;
	}

	/** Decodes synchronously on the calling thread (preload threads and tests only; never the EDT). */
	public BufferedImage getNow(String name) {
		BufferedImage b = peek(name);
		return b != null ? b : load(name);
	}

	/** Decodes every name on the calling (background) thread. */
	public void preload(Iterable<String> names) { for (String n : names) getNow(n); }

	private BufferedImage peek(String name) {
		BufferedImage b = resident.get(name);
		if (b != null) return b;
		synchronized (large) { return large.get(name); }
	}

	private BufferedImage load(String name) {
		ArtIndex.Entry e = index.entry(name).orElse(null);
		if (e == null || refused.containsKey(name)) return null;
		long t = System.nanoTime();
		try {
			byte[] bytes = source.read(e.path);
			if (verify && !e.sha256.equals(sha256(bytes))) { refused.put(name, "SHA-256 mismatch"); return null; }
			BufferedImage raw;
			synchronized (ImageIO.class) { raw = ImageIO.read(new ByteArrayInputStream(bytes)); }
			if (raw == null) { refused.put(name, "not decodable"); return null; }
			if (raw.getWidth() != e.width || raw.getHeight() != e.height) { refused.put(name, "size differs from index"); return null; }
			BufferedImage img = compatible(raw);
			store(e, img);
			return img;
		} catch (IOException ex) {
			refused.put(name, ex.toString());
			return null;
		} finally {
			decodeNanos += System.nanoTime() - t;
			decodes++;
		}
	}

	private void store(ArtIndex.Entry e, BufferedImage img) {
		if (e.decodedBytes() <= RESIDENT_MAX_BYTES) { resident.put(e.name, img); return; }
		synchronized (large) {
			BufferedImage prev = large.put(e.name, img);
			if (prev == null) largeBytes += e.decodedBytes();
			Iterator<Map.Entry<String, BufferedImage>> it = large.entrySet().iterator();
			while (largeBytes > largeCapBytes && it.hasNext()) {
				Map.Entry<String, BufferedImage> old = it.next();
				if (old.getKey().equals(e.name)) continue;
				largeBytes -= 4L * old.getValue().getWidth() * old.getValue().getHeight();
				it.remove();
			}
		}
	}

	static BufferedImage compatible(BufferedImage raw) {
		BufferedImage out = GraphicsEnvironment.isHeadless()
			? new BufferedImage(raw.getWidth(), raw.getHeight(), BufferedImage.TYPE_INT_ARGB_PRE)
			: GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().getDefaultConfiguration()
				.createCompatibleImage(raw.getWidth(), raw.getHeight(), Transparency.TRANSLUCENT);
		Graphics2D g = out.createGraphics();
		g.drawImage(raw, 0, 0, null);
		g.dispose();
		return out;
	}

	static String sha256(byte[] b) {
		try {
			StringBuilder s = new StringBuilder(64);
			for (byte x : MessageDigest.getInstance("SHA-256").digest(b)) s.append(String.format("%02x", x));
			return s.toString();
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	public Map<String, String> refused() { return refused; }
	public int residentCount() { return resident.size(); }
	public long largeBytes() { synchronized (large) { return largeBytes; } }
	public int largeCount() { synchronized (large) { return large.size(); } }
	public long decodes() { return decodes; }
	public double decodeMillis() { return decodeNanos / 1e6; }
}
