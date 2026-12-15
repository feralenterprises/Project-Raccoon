package com.feralenterprises.raccoon.production;

import com.feralenterprises.raccoon.playtest.r02.shared.R02RailIcons;
import com.feralenterprises.raccoon.ui.r02.R02Look;
import com.feralenterprises.raccoon.ui.r02.R02Skin;
import com.feralenterprises.raccoon.ui.r02.art.ArtCache;
import com.feralenterprises.raccoon.ui.r02.art.ArtIndex;
import com.feralenterprises.raccoon.ui.r02.env.AmbientClock;
import com.feralenterprises.raccoon.ui.r02.env.EnvironmentCatalog;
import com.feralenterprises.raccoon.ui.r02.env.RouteBackdrops;
import com.feralenterprises.raccoon.ui.r02.type.R02Type;
import com.feralenterprises.raccoon.ui.waystation.Waystation;
import com.feralenterprises.raccoon.ui.waystation.WaystationClock;
import net.runelite.client.ui.FontManager;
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
 * The approved R02 look over the bundled R02 art pack (index, environments and route backgrounds). Native game art
 * names resolve through RuneLite at runtime; any art name outside the index paints its existing fallback.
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
		// FR-LAB-001 Gate C: reduced motion for the playtest (no settings control exists in this build).
		if (Boolean.getBoolean("tpt.reducedMotion")) {
			skin.clock.setReducedMotion(true);
			WaystationClock.get().setReducedMotion(true);
		}
		return new R02Look(skin, railIcons(), waystation());
	}

	/**
	 * The commissioned Waystation kit (FR-LAB-001 Gate C), validated on this (non-EDT) thread. Null when disabled
	 * ({@code -Dtpt.waystation=false}) or refused; the existing R02 look then stays in place unchanged.
	 */
	static Waystation waystation() {
		if ("false".equalsIgnoreCase(System.getProperty("tpt.waystation", "true"))) return null;
		Waystation ws = Waystation.loadPackaged(bold -> FontManager.getRunescapeBoldFont(),
			bold -> bold ? FontManager.getRunescapeBoldFont() : FontManager.getRunescapeFont());
		for (String w : ws.warnings()) LOG.warn("Waystation kit: {}", w);
		if (!ws.ready()) {
			for (String e : ws.errors()) LOG.warn("Waystation kit refused: {}", e);
			return null;
		}
		return ws;
	}

	private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(BundledLook.class);

	/** The approved rail, as in the playtest. */
	static Map<String, String> railIcons() {
		return new LinkedHashMap<>(R02RailIcons.byDestination());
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
