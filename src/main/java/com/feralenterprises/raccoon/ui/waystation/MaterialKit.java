package com.feralenterprises.raccoon.ui.waystation;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Transparency;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

/**
 * The Native Material Kit at runtime. Everything a painter needs (piece rectangles, slice insets, repeat periods,
 * wells, anchors, offsets) comes from {@code kit.json}, so an artist can replace any asset, and change its geometry,
 * without touching painter code.
 *
 * <p>Loading never happens on the event dispatch thread: {@link #loadAsync} decodes on a single worker, verifies the
 * SHA-256 and dimensions recorded in the manifest, cuts each piece into its own compatible image (so no later draw can
 * sample a neighbouring piece), and publishes the finished kit on the EDT. Until then {@link #isReady()} is false and
 * components paint their structural fallback. Decode threads are recorded for the qualification check.</p>
 */
public final class MaterialKit {
	public static final class Asset {
		public final String name;
		public final BufferedImage image;
		public final Map<String, Piece> pieces;
		public final JsonObject json;
		public final long fileBytes;

		Asset(String name, BufferedImage image, Map<String, Piece> pieces, JsonObject json, long fileBytes) {
			this.name = name; this.image = image; this.pieces = pieces; this.json = json; this.fileBytes = fileBytes;
		}

		public Piece piece(String id) {
			Piece p = pieces.get(id);
			if (p == null) throw new IllegalArgumentException(name + " has no piece " + id + "; manifest lists " + pieces.keySet());
			return p;
		}
	}

	/** Reads a kit-relative resource ({@code kit.json}, {@code assets/<name>.png}); null when absent. */
	public interface Source { byte[] read(String relativePath) throws IOException; }

	/** The packaged Waystation kit on the plugin classpath. */
	public static Source classpath(Class<?> anchor, String root) {
		return rel -> {
			try (java.io.InputStream in = anchor.getResourceAsStream(root + rel)) {
				if (in == null) return null;
				java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
				byte[] buf = new byte[16384];
				for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
				return out.toByteArray();
			}
		};
	}

	private final Source source;
	private final String label;
	private volatile Map<String, Asset> assets = Collections.emptyMap();
	private volatile JsonObject tokens = new JsonObject();
	private volatile boolean ready;
	private volatile String failure;
	private volatile List<String> errors = java.util.Collections.emptyList();
	private volatile long generation;
	private volatile long runtimeBytes;
	private volatile JsonObject manifestJson;
	private final List<String> listenerFailures = new CopyOnWriteArrayList<>();
	private static final java.util.concurrent.atomic.AtomicLong GENERATIONS = new java.util.concurrent.atomic.AtomicLong();
	private final List<Runnable> listeners = new CopyOnWriteArrayList<>();
	private final List<String> decodeThreads = new CopyOnWriteArrayList<>();
	private final AtomicInteger edtDecodes = new AtomicInteger();
	private volatile long loadNanos;
	private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "tpt-waystation-kit-decoder");
		t.setDaemon(true);
		return t;
	});

	public MaterialKit(Source source, String label) { this.source = source; this.label = label; }

	public boolean isReady() { return ready; }
	public String failure() { return failure; }
	public List<String> decodeThreads() { return decodeThreads; }
	public int edtDecodes() { return edtDecodes.get(); }
	public double loadMillis() { return loadNanos / 1e6; }
	public Map<String, Asset> assets() { return assets; }

	public String label() { return label; }
	/** Non-fatal manifest notes (for example a proposed budget above the trial cap). */
	public List<String> warnings() { return new java.util.ArrayList<>(warnings); }
	private volatile List<String> warnings = java.util.Collections.emptyList();

	/** Colour token from the manifest, or the given default before the kit is ready. */
	public java.awt.Color color(String key, java.awt.Color dflt) {
		JsonObject t = tokens;
		if (!t.has(key)) return dflt;
		try { return java.awt.Color.decode(t.get(key).getAsString()); } catch (RuntimeException e) { return dflt; }
	}

	public double number(String key, double dflt) {
		JsonObject t = tokens;
		return t.has(key) ? t.get(key).getAsDouble() : dflt;
	}

	public boolean has(String name) { return assets.containsKey(name); }

	public Asset asset(String name) {
		Asset a = assets.get(name);
		if (a == null) throw new IllegalStateException("asset " + name + (ready ? " missing from kit" : " not loaded yet"));
		return a;
	}

	/** Runs on the EDT once the kit is ready (immediately if it already is). */
	public void whenReady(Runnable r) {
		if (ready) { if (SwingUtilities.isEventDispatchThread()) r.run(); else SwingUtilities.invokeLater(r); }
		else listeners.add(r);
	}

	/**
	 * Decodes, validates and publishes on the calling thread, which must not be the EDT. Used before the sidebar is
	 * built (the plugin's art decoder thread), so no component can observe a half-published kit.
	 */
	public void loadNow() {
		if (SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("Waystation kit decode on the EDT");
		long t0 = System.nanoTime();
		try {
			JsonObject[] tok = new JsonObject[1];
			Map<String, Asset> loaded = decodeAll(tok);
			loadNanos = System.nanoTime() - t0;
			tokens = tok[0];
			planeStacks = pendingStacks;
			compositions = pendingComps;
			assets = loaded;
			generation = GENERATIONS.incrementAndGet();
			ready = true;
		} catch (KitInvalidException e) {
			errors = e.errors;
			failure = e.getMessage();
		} catch (Throwable e) {
			errors = java.util.Collections.singletonList("E_LOAD " + e);
			failure = "E_LOAD " + e;
		}
	}

	public void loadAsync() {
		worker.execute(() -> {
			long t0 = System.nanoTime();
			try {
				JsonObject[] tok = new JsonObject[1];
				Map<String, Asset> loaded = decodeAll(tok);
				loadNanos = System.nanoTime() - t0;
				long gen = GENERATIONS.incrementAndGet();
				SwingUtilities.invokeLater(() -> {
					assets = loaded;
					tokens = tok[0];
					planeStacks = pendingStacks;
					compositions = pendingComps;
					generation = gen;
					ready = true;
					for (Runnable r : listeners) {
						try { r.run(); } catch (RuntimeException ex) { listenerFailures.add(ex.toString()); }
					}
					listeners.clear();
				});
			} catch (KitInvalidException e) {
				errors = e.errors;
				failure = e.getMessage();
			} catch (Throwable e) {
				errors = java.util.Collections.singletonList("E_LOAD " + e);
				failure = "E_LOAD " + e;
			}
		});
	}

	/** Validation errors that refused publication (empty while loading or when ready). */
	public List<String> errors() { return new java.util.ArrayList<>(errors); }

	/** Unique id of this published kit (0 until ready). Caches key on it so a reload can never serve stale pixels. */
	public long generation() { return generation; }

	/** Test helper: blocks the calling (non-EDT) thread until the kit is published. */
	public void awaitReady(long timeoutMs) throws InterruptedException {
		long end = System.currentTimeMillis() + timeoutMs;
		while (!ready && failure == null && System.currentTimeMillis() < end) Thread.sleep(5);
		if (failure != null) throw new IllegalStateException(failure);
		if (!ready) throw new IllegalStateException("kit not ready after " + timeoutMs + " ms");
	}

	/** Thrown on the decoder thread when the manifest or its files break a rule; nothing is published. */
	static final class KitInvalidException extends Exception {
		final List<String> errors;
		KitInvalidException(List<String> errors) {
			super(errors.size() + " kit error(s): " + String.join("; ", errors.subList(0, Math.min(5, errors.size()))));
			this.errors = errors;
		}
	}

	private Map<String, Asset> decodeAll(JsonObject[] tok) throws Exception {
		JsonObject manifest;
		byte[] kitJson = source.read("kit.json");
		if (kitJson == null) throw new KitInvalidException(java.util.Collections.singletonList("E_FILE kit.json: missing"));
		try (Reader r = new InputStreamReader(new ByteArrayInputStream(kitJson), StandardCharsets.UTF_8)) {
			JsonElement parsed = new Gson().fromJson(r, JsonElement.class);
			if (parsed == null || !parsed.isJsonObject()) throw new KitInvalidException(java.util.Collections.singletonList("E_JSON kit.json: not a JSON object"));
			manifest = parsed.getAsJsonObject();
		} catch (com.google.gson.JsonParseException ex) {
			throw new KitInvalidException(java.util.Collections.singletonList("E_JSON kit.json: " + ex.getMessage()));
		}
		List<String> errs = new java.util.ArrayList<>(KitValidator.structure(manifest));
		if (!errs.isEmpty()) throw new KitInvalidException(errs);
		tok[0] = manifest.getAsJsonObject("tokens");
		String variant = manifest.get("runtimeVariant").getAsString();
		Map<String, BufferedImage> raws = new LinkedHashMap<>();
		Map<String, int[]> sizes = new LinkedHashMap<>();
		Map<String, Long> fileBytes = new LinkedHashMap<>();
		long total = 0;
		for (JsonElement el : manifest.getAsJsonArray("assets")) {
			JsonObject a = el.getAsJsonObject();
			String name = a.get("name").getAsString();
			JsonObject file = a.getAsJsonObject("files").getAsJsonObject(variant);
			String path = file.get("file").getAsString();
			byte[] bytes = KitValidator.PATH.matcher(path).matches() ? source.read(path) : null;
			if (bytes == null) {
				errs.add("E_FILE " + name + ": " + path + " is not a packaged file inside assets/");
				continue;
			}
			total += bytes.length;
			if (bytes.length != file.get("bytes").getAsLong()) errs.add("E_BYTES " + name + ": file has " + bytes.length + " B, manifest says " + file.get("bytes"));
			String got = sha256(bytes);
			if (!file.get("sha256").getAsString().equals(got)) { errs.add("E_SHA " + name + ": SHA-256 " + got + " != manifest " + file.get("sha256").getAsString()); continue; }
			if (SwingUtilities.isEventDispatchThread()) edtDecodes.incrementAndGet();
			decodeThreads.add(Thread.currentThread().getName());
			BufferedImage raw = ImageIO.read(new ByteArrayInputStream(bytes));
			if (raw == null) { errs.add("E_DECODE " + name + ": not a decodable PNG"); continue; }
			JsonArray size = file.getAsJsonArray("size");
			if (raw.getWidth() != size.get(0).getAsInt() || raw.getHeight() != size.get(1).getAsInt()) {
				errs.add("E_SIZE " + name + ": decoded " + raw.getWidth() + "x" + raw.getHeight() + " != manifest " + size);
				continue;
			}
			raws.put(name, raw);
			sizes.put(name, new int[]{raw.getWidth(), raw.getHeight()});
			fileBytes.put(name, (long) bytes.length);
		}
		List<String> warn = new java.util.ArrayList<>();
		errs.addAll(KitValidator.budget(manifest, total, warn));
		warnings = warn;
		errs.addAll(KitValidator.geometry(manifest, sizes));
		if (manifest.has("compositions")) errs.addAll(CompositionValidator.geometry(manifest, sizes));
		if (!errs.isEmpty()) throw new KitInvalidException(errs);
		Map<String, Asset> out = new LinkedHashMap<>();
		for (JsonElement el : manifest.getAsJsonArray("assets")) {
			JsonObject a = el.getAsJsonObject();
			String name = a.get("name").getAsString();
			BufferedImage raw = raws.get(name);
			BufferedImage img = compatible(raw, 0, 0, raw.getWidth(), raw.getHeight());
			Map<String, Piece> pieces = new LinkedHashMap<>();
			for (JsonElement pe : a.getAsJsonArray("pieces")) {
				Piece p = Piece.from(pe.getAsJsonObject(), raw);
				pieces.put(p.id, p);
			}
			out.put(name, new Asset(name, img, pieces, a, fileBytes.get(name)));
		}
		Map<String, PlaneStack> stacks = new LinkedHashMap<>();
		Map<String, JsonObject> comps = new LinkedHashMap<>();
		if (manifest.has("compositions")) for (JsonElement ce : manifest.getAsJsonArray("compositions")) {
			JsonObject c = ce.getAsJsonObject();
			comps.put(c.get("id").getAsString(), c);
			String kind = c.get("kind").getAsString();
			if (kind.equals("scene") || kind.equals("footer")) stacks.put(c.get("id").getAsString(), PlaneStack.prepare(c, out));
		}
		pendingStacks = stacks;
		pendingComps = comps;
		runtimeBytes = total;
		manifestJson = manifest;
		return out;
	}

	public long runtimeBytes() { return runtimeBytes; }

	private volatile Map<String, PlaneStack> pendingStacks = Collections.emptyMap(), planeStacks = Collections.emptyMap();
	private volatile Map<String, JsonObject> pendingComps = Collections.emptyMap(), compositions = Collections.emptyMap();

	/** Prepared scene/footer stacks (schema v2), by composition id. */
	public PlaneStack stack(String id) { return planeStacks.get(id); }
	/** Raw validated composition JSON (rail, beam, openFrame, details), by id; null if absent. */
	public JsonObject composition(String id) { return compositions.get(id); }
	public Map<String, JsonObject> compositions() { return compositions; }
	public long preparedPlaneBytes() { long n = 0; for (PlaneStack s : planeStacks.values()) n += s.preparedBytes; return n; }
	public JsonObject manifest() { return manifestJson; }

	static BufferedImage compatible(BufferedImage src, int x, int y, int w, int h) {
		BufferedImage out = GraphicsEnvironment.isHeadless()
			? new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE)
			: GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().getDefaultConfiguration()
				.createCompatibleImage(w, h, Transparency.TRANSLUCENT);
		Graphics2D g = out.createGraphics();
		g.drawImage(src, 0, 0, w, h, x, y, x + w, y + h, null);
		g.dispose();
		return out;
	}

	static String sha256(byte[] b) {
		try {
			StringBuilder s = new StringBuilder(64);
			for (byte x : MessageDigest.getInstance("SHA-256").digest(b)) s.append(String.format("%02x", x));
			return s.toString();
		} catch (Exception e) { throw new IllegalStateException(e); }
	}

	/** Bytes held by decoded pieces and whole assets (ARGB, 4 bytes per pixel). */
	public long decodedBytes() {
		long n = 0;
		for (Asset a : assets.values()) {
			n += 4L * a.image.getWidth() * a.image.getHeight();
			for (Piece p : a.pieces.values()) n += p.decodedBytes();
		}
		return n;
	}

	public List<String> names() { return new ArrayList<>(assets.keySet()); }

	public void shutdown() { worker.shutdownNow(); }
}
