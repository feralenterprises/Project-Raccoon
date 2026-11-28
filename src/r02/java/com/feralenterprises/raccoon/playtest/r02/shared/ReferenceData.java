package com.feralenterprises.raccoon.playtest.r02.shared;

import com.feralenterprises.raccoon.ui.r02.R02Json;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The plugin's own redistributable reference catalogs ({@value #ROOT}), so no private ZIP is needed to run: project
 * catalogs, OSRS Wiki-derived catalogs (CC BY-NC-SA 3.0, separately licensed folder with sources and revision ids),
 * Banked Experience XP data (BSD 2-Clause), and empty production placeholders for development-only demo files (no
 * account, bank, KC, session or progress data ever ships). Files keep their lane-input relative paths, and every file
 * is SHA-256 checked against {@code MANIFEST.json} (fail closed).
 */
public final class ReferenceData {
	public static final String ROOT = "/raccoon/r02/reference";
	private static volatile Map<String, byte[]> files;
	private static volatile Map<String, String> licences;

	private ReferenceData() { }

	public static boolean present() { return ReferenceData.class.getResource(ROOT + "/MANIFEST.json") != null; }

	/** Every reference file by lane-relative path ({@code B/outfitter.json}), verified. */
	public static Map<String, byte[]> files() throws IOException {
		Map<String, byte[]> f = files;
		if (f != null) return f;
		Map<String, Object> manifest = R02Json.obj(R02Json.parse(new String(read(ROOT + "/MANIFEST.json"), StandardCharsets.UTF_8)));
		Map<String, byte[]> out = new LinkedHashMap<>();
		Map<String, String> lic = new LinkedHashMap<>();
		for (Map.Entry<String, Object> e : R02Json.obj(manifest.get("files")).entrySet()) {
			Map<String, Object> m = R02Json.obj(e.getValue());
			byte[] b = read(ROOT + "/" + m.get("folder") + "/" + e.getKey());
			if (!String.valueOf(m.get("sha256")).equals(sha256(b))) throw new IOException("reference file altered: " + e.getKey());
			out.put(e.getKey(), b);
			lic.put(e.getKey(), String.valueOf(m.get("licence")));
		}
		licences = Collections.unmodifiableMap(lic);
		return files = Collections.unmodifiableMap(out);
	}

	/** Licence of each reference file (for the About screen and audits). */
	public static Map<String, String> licences() throws IOException { files(); return licences; }

	/** The attribution notice shipped with the reference data. */
	public static String notice() throws IOException { return new String(read(ROOT + "/NOTICE.txt"), StandardCharsets.UTF_8); }

	private static byte[] read(String path) throws IOException {
		try (InputStream in = ReferenceData.class.getResourceAsStream(path)) {
			if (in == null) throw new IOException("missing built-in reference resource " + path);
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			byte[] buf = new byte[16384];
			for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
			return out.toByteArray();
		}
	}

	public static String sha256(byte[] b) {
		try {
			StringBuilder sb = new StringBuilder();
			for (byte x : MessageDigest.getInstance("SHA-256").digest(b)) sb.append(String.format("%02x", x));
			return sb.toString();
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}
}
