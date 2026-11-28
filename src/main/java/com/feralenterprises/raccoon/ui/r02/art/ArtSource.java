package com.feralenterprises.raccoon.ui.r02.art;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Where approved artwork bytes come from. Production: the plugin's classpath (release module only; art is never
 * committed to the public repository). Development and tests: an extracted, hash-verified handoff package.
 */
public interface ArtSource {
	/** Bytes of a file at a manifest-relative path (for example {@code boss-portraits/portrait-vorkath.png}). */
	byte[] read(String path) throws IOException;

	/** Classpath resources under {@code root} (for example {@code /com/feralenterprises/raccoon/r02/art}). */
	static ArtSource classpath(Class<?> anchor, String root) {
		return path -> {
			try (InputStream in = anchor.getResourceAsStream(root + "/" + path)) {
				if (in == null) throw new IOException("missing art resource " + root + "/" + path);
				ByteArrayOutputStream out = new ByteArrayOutputStream();
				byte[] buf = new byte[16384];
				for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
				return out.toByteArray();
			}
		};
	}

	/** Files under a directory (the handoff's {@code assets/runtime} or {@code assets/masters/prototype-embedded}). */
	static ArtSource directory(Path root) {
		return path -> Files.readAllBytes(root.resolve(path));
	}
}
