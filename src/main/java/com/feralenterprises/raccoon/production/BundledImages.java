package com.feralenterprises.raccoon.production;

import com.feralenterprises.raccoon.playtest.r02.assembly.FrozenPackageAssets;
import com.feralenterprises.raccoon.ui.r02.art.ArtIndex;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.imageio.ImageIO;

/** Original art from the release's classpath, decoded before the panel mounts. */
final class BundledImages {
	private static final String ROOT = "/trash-panda-tracker/art/";

	private BundledImages() { }

	static Map<String, BufferedImage> load() throws IOException {
		try (InputStream source = BundledImages.class.getResourceAsStream(ROOT + "art-index.json")) {
			if (source == null) return Map.of();
			ArtIndex index = ArtIndex.parse(new String(source.readAllBytes(), StandardCharsets.UTF_8));
			Map<String, BufferedImage> images = new LinkedHashMap<>();
			for (ArtIndex.Entry entry : index.entries().values()) {
				if (!entry.path.matches("[A-Za-z0-9_.-]+\\.png")) throw new IOException("invalid bundled art path");
				try (InputStream png = BundledImages.class.getResourceAsStream(ROOT + entry.path)) {
					if (png == null) throw new IOException("missing bundled art: " + entry.name);
					byte[] bytes = png.readAllBytes();
					if (!FrozenPackageAssets.sha256(bytes).equals(entry.sha256)) throw new IOException("changed bundled art: " + entry.name);
					BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(bytes));
					if (decoded == null || decoded.getWidth() != entry.width || decoded.getHeight() != entry.height)
						throw new IOException("invalid bundled art dimensions: " + entry.name);
					images.put(entry.name, decoded);
				}
			}
			return Map.copyOf(images);
		}
	}
}
