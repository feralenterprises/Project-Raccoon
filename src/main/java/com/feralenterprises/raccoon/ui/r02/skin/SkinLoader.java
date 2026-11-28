package com.feralenterprises.raccoon.ui.r02.skin;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.imageio.ImageIO;

/**
 * Reads skin packages. A package is data only: {@code skin.json}, PNG files and optional README/LICENSE/NOTICE text.
 * Any other file (class, jar, script, HTML, SVG, font, executable, link) refuses the whole package, as do oversized
 * or malformed files. Limits keep a community skin well inside the plugin's 10 MB budget.
 */
public final class SkinLoader {
	public static final long MAX_PACK_BYTES = 2_000_000;
	public static final int MAX_FILES = 80, MAX_IMAGE_BYTES = 512 * 1024, MAX_IMAGE_SIDE = 1024;
	private static final Pattern ALLOWED = Pattern.compile("skin\\.json|README(\\.md|\\.txt)?|LICEN[CS]E(\\.md|\\.txt)?|NOTICE(\\.md|\\.txt)?|art/[A-Za-z0-9_.-]{1,80}\\.png");
	private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10};

	private SkinLoader() { }

	/** A built-in skin shipped in the plugin under {@code root} (for example {@code /raccoon/r02/skins/ashen-burrow}). */
	public static SkinPack classpath(Class<?> anchor, String root) throws IOException {
		byte[] manifest = resource(anchor, root + "/skin.json");
		if (manifest == null) throw new IOException("no built-in skin at " + root);
		Map<String, BufferedImage> cache = new HashMap<>();
		return parse(manifest, f -> {
			if (!ALLOWED.matcher(f).matches() || !f.endsWith(".png")) return null;
			return cache.computeIfAbsent(f, k -> {
				try { byte[] b = resource(anchor, root + "/" + k); return b == null ? null : png(k, b); } catch (IOException e) { return null; }
			});
		}, "built-in");
	}

	/** A community skin: a folder holding {@code skin.json}, or a ZIP of one. */
	public static SkinPack community(Path p) throws IOException {
		Map<String, byte[]> files = Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS) ? readDir(p) : readZip(p);
		byte[] manifest = files.get("skin.json");
		if (manifest == null) throw new IOException("no skin.json at the top of the package");
		Map<String, BufferedImage> images = new HashMap<>();
		for (Map.Entry<String, byte[]> e : files.entrySet()) if (e.getKey().endsWith(".png")) images.put(e.getKey(), png(e.getKey(), e.getValue()));
		return parse(manifest, images::get, p.getFileName().toString());
	}

	private static SkinPack parse(byte[] manifest, java.util.function.Function<String, BufferedImage> files, String origin) throws IOException {
		try {
			return SkinPack.parse(new String(manifest, StandardCharsets.UTF_8), files, origin);
		} catch (IllegalArgumentException e) {
			throw new IOException(e.getMessage(), e);
		}
	}

	private static Map<String, byte[]> readDir(Path dir) throws IOException {
		Map<String, byte[]> out = new HashMap<>();
		long[] total = {0};
		try (Stream<Path> w = Files.walk(dir)) {
			for (Path f : (Iterable<Path>) w::iterator) {
				if (f.equals(dir)) continue;
				if (Files.isSymbolicLink(f)) throw new IOException("links are not allowed in a skin: " + dir.relativize(f));
				if (Files.isDirectory(f, LinkOption.NOFOLLOW_LINKS)) {
					String d = dir.relativize(f).toString().replace('\\', '/');
					if (!d.equals("art")) throw new IOException("unexpected folder in a skin: " + d);
					continue;
				}
				String rel = dir.relativize(f).toString().replace('\\', '/');
				long size = Files.size(f);
				admit(out, rel, size, total);
				out.put(rel, Files.readAllBytes(f));
			}
		}
		return out;
	}

	private static Map<String, byte[]> readZip(Path zip) throws IOException {
		if (Files.size(zip) > MAX_PACK_BYTES) throw new IOException("skin ZIP is larger than " + MAX_PACK_BYTES + " bytes");
		Map<String, byte[]> out = new HashMap<>();
		long[] total = {0};
		try (ZipInputStream in = new ZipInputStream(Files.newInputStream(zip))) {
			for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
				String n = e.getName();
				if (e.isDirectory()) { if (!n.equals("art/")) throw new IOException("unexpected folder in a skin: " + n); continue; }
				admit(out, n, 0, total);
				ByteArrayOutputStream b = new ByteArrayOutputStream();
				byte[] buf = new byte[16384];
				for (int k; (k = in.read(buf)) > 0; ) {
					b.write(buf, 0, k);
					total[0] += k;
					if (total[0] > MAX_PACK_BYTES) throw new IOException("skin is larger than " + MAX_PACK_BYTES + " bytes uncompressed");
					if (n.endsWith(".png") && b.size() > MAX_IMAGE_BYTES) throw new IOException(n + " is larger than " + MAX_IMAGE_BYTES + " bytes");
				}
				out.put(n, b.toByteArray());
			}
		}
		return out;
	}

	private static void admit(Map<String, byte[]> seen, String name, long size, long[] total) throws IOException {
		if (name.contains("..") || name.startsWith("/") || name.contains("\\") || name.contains(":")) throw new IOException("unsafe path in skin: " + name);
		if (!ALLOWED.matcher(name).matches()) throw new IOException("skins are data only (skin.json, art/*.png, README, LICENSE, NOTICE); refused file: " + name);
		if (seen.containsKey(name)) throw new IOException("duplicate file in skin: " + name);
		if (seen.size() + 1 > MAX_FILES) throw new IOException("skin has more than " + MAX_FILES + " files");
		if (name.endsWith(".png") && size > MAX_IMAGE_BYTES) throw new IOException(name + " is larger than " + MAX_IMAGE_BYTES + " bytes");
		total[0] += size;
		if (total[0] > MAX_PACK_BYTES) throw new IOException("skin is larger than " + MAX_PACK_BYTES + " bytes");
	}

	/** Decodes a PNG after checking the signature and header dimensions (no decompression bombs). */
	static BufferedImage png(String name, byte[] b) throws IOException {
		if (b.length < 33 || b.length > MAX_IMAGE_BYTES) throw new IOException(name + ": not a PNG within " + MAX_IMAGE_BYTES + " bytes");
		for (int i = 0; i < PNG.length; i++) if (b[i] != PNG[i]) throw new IOException(name + ": not a PNG file");
		int w = ((b[16] & 255) << 24) | ((b[17] & 255) << 16) | ((b[18] & 255) << 8) | (b[19] & 255);
		int h = ((b[20] & 255) << 24) | ((b[21] & 255) << 16) | ((b[22] & 255) << 8) | (b[23] & 255);
		if (w <= 0 || h <= 0 || w > MAX_IMAGE_SIDE || h > MAX_IMAGE_SIDE) throw new IOException(name + ": " + w + "x" + h + " exceeds " + MAX_IMAGE_SIDE + " px");
		BufferedImage img = ImageIO.read(new ByteArrayInputStream(b));
		if (img == null) throw new IOException(name + ": PNG could not be decoded");
		return img;
	}

	private static byte[] resource(Class<?> anchor, String path) throws IOException {
		try (InputStream in = anchor.getResourceAsStream(path)) {
			if (in == null) return null;
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			byte[] buf = new byte[16384];
			for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
			return out.toByteArray();
		}
	}
}
