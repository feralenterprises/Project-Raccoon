package com.feralenterprises.raccoon.ui.r02.test;

import com.feralenterprises.raccoon.ui.r02.R02Skin;
import com.feralenterprises.raccoon.ui.r02.art.ArtCache;
import com.feralenterprises.raccoon.ui.r02.art.ArtIndex;
import com.feralenterprises.raccoon.ui.r02.art.ArtSource;
import com.feralenterprises.raccoon.ui.r02.env.AmbientClock;
import com.feralenterprises.raccoon.ui.r02.env.EnvironmentCatalog;
import com.feralenterprises.raccoon.ui.r02.env.RouteBackdrops;
import com.feralenterprises.raccoon.ui.r02.type.R02Type;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Builds a skin over an extracted handoff package (assets verified by SHA-256) and the readiness route data. */
public final class TestSkin {
	private TestSkin() { }

	public static R02Skin create(Path handoff, Path routeBackgrounds, boolean masters) throws IOException {
		ArtIndex index = ArtIndex.parse(ArtIndexTool.generate(handoff, masters));
		ArtCache art = new ArtCache(index, ArtSource.directory(handoff), Runnable::run, 64L << 20, true);
		art.preload(index.entries().keySet());
		R02Type type = new R02Type();
		return new R02Skin(art, type, EnvironmentCatalog.parse(read(handoff.resolve("tokens/environments.json"))),
			RouteBackdrops.parse(read(routeBackgrounds)), new AmbientClock());
	}

	/** Uses the approved metric-compatible substitutes when Georgia/Arial are absent (as the reference capture did). */
	public static void registerFonts(R02Type type, Path... ttf) throws IOException {
		for (Path p : ttf) try (InputStream in = Files.newInputStream(p)) { type.register(in); }
	}

	static String read(Path p) throws IOException { return new String(Files.readAllBytes(p), StandardCharsets.UTF_8); }
}
