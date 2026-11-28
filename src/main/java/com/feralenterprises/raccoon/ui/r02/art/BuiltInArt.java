package com.feralenterprises.raccoon.ui.r02.art;

import com.feralenterprises.raccoon.ui.r02.R02Json;
import com.feralenterprises.raccoon.ui.r02.R02Skin;
import com.feralenterprises.raccoon.ui.r02.env.AmbientClock;
import com.feralenterprises.raccoon.ui.r02.env.EnvironmentCatalog;
import com.feralenterprises.raccoon.ui.r02.env.RouteBackdrops;
import com.feralenterprises.raccoon.ui.r02.type.R02Type;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.Executor;
import java.util.function.Function;

/**
 * The plugin's own R02 runtime art and data, shipped in its resources under {@value #ROOT}: the committed (cleared)
 * approved art, the art index for every approved name (with its provenance status), native aliases for authentic OSRS
 * art, environments and route backgrounds. Nothing here needs a private ZIP. Art still pending provenance is supplied
 * only by an optional verified pack (development and owner playtests); without it those names stay empty and every
 * painter falls back (monogram, no portrait).
 */
public final class BuiltInArt {
	public static final String ROOT = "/raccoon/r02";
	private static volatile Map<String, String> shaToName;

	private BuiltInArt() { }

	/** True when the resources are on the class path (the plugin and its tests; not the bare framework). */
	public static boolean present() { return BuiltInArt.class.getResource(ROOT + "/art/art-index.json") != null; }

	public static String text(String rel) throws IOException {
		try (InputStream in = BuiltInArt.class.getResourceAsStream(ROOT + "/" + rel)) {
			if (in == null) throw new IOException("missing built-in resource " + ROOT + "/" + rel);
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			byte[] b = new byte[16384];
			for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
			return new String(out.toByteArray(), StandardCharsets.UTF_8);
		}
	}

	/**
	 * The R02 skin over the built-in art. {@code supplement} (nullable) supplies names the plugin does not ship (art
	 * pending provenance) from a verified pack; every image is SHA-256 checked against the index either way.
	 * {@code nativeArt} resolves {@code sprite-}/{@code item-} names through RuneLite.
	 */
	public static R02Skin skin(R02Type type, Executor decoder, Function<String, BufferedImage> nativeArt, ArtPack supplement) throws IOException {
		return skin(type, decoder, nativeArt, supplement == null ? null : supplement::sourceFor);
	}

	/** As above with any supplement source over the index's relative paths (a development masters folder, say). */
	public static R02Skin skin(R02Type type, Executor decoder, Function<String, BufferedImage> nativeArt, Supplement supplement) throws IOException {
		ArtIndex index = ArtIndex.parse(text("art/art-index.json"));
		ArtSource builtIn = ArtSource.classpath(BuiltInArt.class, ROOT + "/art");
		ArtSource source = builtIn;
		if (supplement != null) {
			ArtSource extra = supplement.over(index);
			source = path -> { try { return builtIn.read(path); } catch (IOException e) { return extra.read(path); } };
		}
		Map<String, String> aliases = aliases();
		Map<BufferedImage, BufferedImage> trimmed = Collections.synchronizedMap(new WeakHashMap<>());
		Function<String, BufferedImage> natives = name -> {
			BufferedImage b = nativeArt.apply(name);
			if (b != null || !aliases.containsKey(name)) return b;
			BufferedImage n = nativeArt.apply(aliases.get(name));
			// the approved art is the trimmed icon; native item and sprite images carry transparent padding
			return n == null ? null : trimmed.computeIfAbsent(n, BuiltInArt::trim);
		};
		return new R02Skin(new ArtCache(index, source, decoder, 64L << 20, true), type, EnvironmentCatalog.parse(text("data/environments.json")),
			RouteBackdrops.parse(text("data/route-backgrounds.json")), new AmbientClock(), natives);
	}

	/** Supplies art the plugin does not ship, by the built-in index's paths. */
	public interface Supplement { ArtSource over(ArtIndex index) throws IOException; }

	/** Approved art name to native {@code sprite-}/{@code item-} name, for approved art that is authentic OSRS art. */
	public static Map<String, String> aliases() throws IOException {
		Map<String, Object> o = R02Json.obj(R02Json.parse(text("art/native-aliases.json")));
		Map<String, String> m = new LinkedHashMap<>();
		for (Map.Entry<String, Object> e : R02Json.obj(o.get("aliases")).entrySet()) m.put(e.getKey(), String.valueOf(e.getValue()));
		return m;
	}

	/** The approved art name of a frozen raster by its SHA-256, or null (also when the resources are absent). */
	public static String nameForSha(String sha256) {
		Map<String, String> m = shaToName;
		if (m == null) {
			m = new HashMap<>();
			try {
				for (ArtIndex.Entry e : ArtIndex.parse(text("art/art-index.json")).entries().values()) m.put(e.sha256, e.name);
			} catch (IOException | RuntimeException ignored) { /* framework without resources */ }
			shaToName = m;
		}
		return m.get(sha256);
	}

	/** A committed (cleared) approved image by its SHA-256, tagged with its art name for skins; null when not shipped. */
	public static BufferedImage imageForSha(String sha256) {
		String name = nameForSha(sha256);
		if (name == null) return null;
		try {
			ArtIndex.Entry e = ArtIndex.parse(text("art/art-index.json")).entry(name).orElse(null);
			if (e == null) return null;
			try (InputStream in = BuiltInArt.class.getResourceAsStream(ROOT + "/art/" + e.path)) {
				if (in == null) return null;
				byte[] b = in.readAllBytes();
				if (!sha256.equals(sha(b))) return null;
				return com.feralenterprises.raccoon.ui.r02.skin.SkinRuntime.tag(javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(b)), name);
			}
		} catch (IOException | RuntimeException ex) {
			return null;
		}
	}

	private static String sha(byte[] b) {
		try {
			StringBuilder sb = new StringBuilder();
			for (byte x : java.security.MessageDigest.getInstance("SHA-256").digest(b)) sb.append(String.format("%02x", x));
			return sb.toString();
		} catch (java.security.NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	static BufferedImage trim(BufferedImage b) {
		int w = b.getWidth(), h = b.getHeight(), x0 = w, y0 = h, x1 = -1, y1 = -1;
		for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) if ((b.getRGB(x, y) >>> 24) != 0) {
			x0 = Math.min(x0, x); y0 = Math.min(y0, y); x1 = Math.max(x1, x); y1 = Math.max(y1, y);
		}
		if (x1 < 0 || (x0 == 0 && y0 == 0 && x1 == w - 1 && y1 == h - 1)) return b;
		return b.getSubimage(x0, y0, x1 - x0 + 1, y1 - y0 + 1);
	}
}
