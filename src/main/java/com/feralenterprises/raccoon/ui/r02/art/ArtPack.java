package com.feralenterprises.raccoon.ui.r02.art;

import com.feralenterprises.raccoon.ui.r02.R02Skin;
import com.feralenterprises.raccoon.ui.r02.env.AmbientClock;
import com.feralenterprises.raccoon.ui.r02.env.EnvironmentCatalog;
import com.feralenterprises.raccoon.ui.r02.env.RouteBackdrops;
import com.feralenterprises.raccoon.ui.r02.type.R02Type;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.function.Function;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * The private R02 art pack (owner repair, 27 Nov 2026): a ZIP of the approved master bytes of every "bundle" asset,
 * {@code art-index.json}, {@code tokens/environments.json}, {@code data/route-backgrounds.json} and
 * {@code ART-SHA256SUMS.txt}. Built outside the repository from the approved handoff; never committed. Every entry is
 * checked against the sums file on open, and every image again by the cache before decoding.
 */
public final class ArtPack implements Closeable {
	public static final String SUMS = "ART-SHA256SUMS.txt";
	private final ZipFile zip;
	private final Map<String, String> sums;

	private ArtPack(ZipFile zip, Map<String, String> sums) { this.zip = zip; this.sums = sums; }

	/** Opens and fully verifies the pack (refuses a missing, extra or altered entry). */
	public static ArtPack open(Path file) throws IOException {
		ZipFile z = new ZipFile(file.toFile());
		try {
			ZipEntry se = z.getEntry(SUMS);
			if (se == null) throw new IOException("not an R02 art pack (no " + SUMS + ")");
			Map<String, String> sums = new LinkedHashMap<>();
			for (String line : new String(read(z, se), StandardCharsets.UTF_8).split("\n")) {
				if (line.trim().isEmpty()) continue;
				int sp = line.indexOf("  ");
				if (sp != 64) throw new IOException("bad sums line: " + line);
				sums.put(line.substring(sp + 2), line.substring(0, 64));
			}
			Enumeration<? extends ZipEntry> en = z.entries();
			int files = 0;
			while (en.hasMoreElements()) {
				ZipEntry e = en.nextElement();
				if (e.isDirectory() || e.getName().equals(SUMS)) continue;
				String want = sums.get(e.getName());
				if (want == null) throw new IOException("art pack entry not in " + SUMS + ": " + e.getName());
				if (!want.equals(sha256(read(z, e)))) throw new IOException("art pack entry altered: " + e.getName());
				files++;
			}
			if (files != sums.size()) throw new IOException("art pack is missing " + (sums.size() - files) + " listed entries");
			return new ArtPack(z, sums);
		} catch (IOException | RuntimeException ex) {
			z.close();
			throw ex;
		}
	}

	public int entries() { return sums.size(); }

	public String text(String path) throws IOException { return new String(bytes(path), StandardCharsets.UTF_8); }

	public byte[] bytes(String path) throws IOException {
		ZipEntry e = zip.getEntry(path);
		if (e == null) throw new IOException("missing art pack entry " + path);
		return read(zip, e);
	}

	public ArtSource source() { return this::bytes; }

	/**
	 * Reads by {@code index}'s paths, through this pack's own index (same names): lets the built-in art index take
	 * names the plugin does not ship (pending provenance) from this verified pack.
	 */
	public ArtSource sourceFor(ArtIndex index) throws IOException {
		ArtIndex mine = ArtIndex.parse(text("art-index.json"));
		Map<String, String> paths = new LinkedHashMap<>();
		for (ArtIndex.Entry e : index.entries().values()) mine.entry(e.name).ifPresent(m -> paths.put(e.path, m.path));
		return path -> {
			String p = paths.get(path);
			if (p == null) throw new IOException("not in the art pack: " + path);
			return bytes(p);
		};
	}

	/**
	 * The approved skin over this pack. {@code nativeArt} resolves native game art names (SpriteManager/ItemManager in
	 * RuneLite; null where unavailable).
	 */
	public R02Skin skin(R02Type type, Executor decoder, Function<String, BufferedImage> nativeArt) throws IOException {
		ArtIndex index = ArtIndex.parse(text("art-index.json"));
		ArtCache art = new ArtCache(index, source(), decoder, 64L << 20, true);
		return new R02Skin(art, type, EnvironmentCatalog.parse(text("tokens/environments.json")),
			RouteBackdrops.parse(text("data/route-backgrounds.json")), new AmbientClock(), nativeArt);
	}

	@Override public void close() throws IOException { zip.close(); }

	private static byte[] read(ZipFile z, ZipEntry e) throws IOException {
		try (InputStream in = z.getInputStream(e)) {
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			byte[] b = new byte[16384];
			for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
			return out.toByteArray();
		}
	}

	static String sha256(byte[] b) {
		try {
			StringBuilder sb = new StringBuilder();
			for (byte x : MessageDigest.getInstance("SHA-256").digest(b)) sb.append(String.format("%02x", x));
			return sb.toString();
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}
}
