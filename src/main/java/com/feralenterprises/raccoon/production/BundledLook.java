package com.feralenterprises.raccoon.production;

import com.feralenterprises.raccoon.playtest.r02.shared.R02RailIcons;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.ui.r02.R02Look;
import com.feralenterprises.raccoon.ui.r02.R02Skin;
import com.feralenterprises.raccoon.ui.r02.art.ArtCache;
import com.feralenterprises.raccoon.ui.r02.art.ArtIndex;
import com.feralenterprises.raccoon.ui.r02.env.AmbientClock;
import com.feralenterprises.raccoon.ui.r02.env.EnvironmentCatalog;
import com.feralenterprises.raccoon.ui.r02.env.RouteBackdrops;
import com.feralenterprises.raccoon.ui.r02.type.R02Type;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.function.Function;

/**
 * The approved R02 look over the cleared release art: the bundled index lists only the owner's approved artwork, the
 * construction kit's SIG-03 signature and the owner toolbar icon. Game artwork is never bundled; native names resolve
 * through RuneLite at runtime, and any art name outside the index paints its existing fallback.
 */
final class BundledLook {
	private static final String ROOT = "/trash-panda-tracker/look/";

	private BundledLook() { }

	/** Off the EDT. Builds the skin and decodes the bundled art before the sidebar mounts. */
	static R02Look load(Executor decoder, Function<String, BufferedImage> nativeArt) throws IOException {
		ArtIndex index = ArtIndex.parse(text("art-index.json"));
		ArtCache art = new ArtCache(index, path -> bytes("/" + path), decoder, 64L << 20, true);
		R02Skin skin = new R02Skin(art, new R02Type(), EnvironmentCatalog.parse(text("environments.json")),
			RouteBackdrops.parse(text("route-backgrounds.json")), new AmbientClock(), nativeArt);
		art.preload(index.entries().keySet());
		return new R02Look(skin, railIcons());
	}

	/** The approved rail: native sprites as in the playtest, with RuneLite game art where the playtest used private icons. */
	static Map<String, String> railIcons() {
		Map<String, String> icons = new LinkedHashMap<>(R02RailIcons.byDestination());
		icons.put(RouteId.HOME.id(), "tpt-rail-home");
		icons.put(RouteId.ACTIVITY.id(), "sprite-898_0-side-icon-stats");
		icons.put(RouteId.FILES.id(), "item-1494-old-journal");
		icons.put(RouteId.BANK.id(), "item-995-coins");
		icons.put(RouteId.CHRONICLE.id(), "item-13660-chronicle");
		icons.put(RouteId.FRIENDS.id(), "item-1558-kitten");
		return icons;
	}

	private static String text(String name) throws IOException {
		return new String(bytes(ROOT + name), StandardCharsets.UTF_8);
	}

	private static byte[] bytes(String resource) throws IOException {
		try (InputStream in = BundledLook.class.getResourceAsStream(resource)) {
			if (in == null) throw new IOException("missing bundled look resource " + resource);
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			byte[] buffer = new byte[16384];
			for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
			return out.toByteArray();
		}
	}
}
