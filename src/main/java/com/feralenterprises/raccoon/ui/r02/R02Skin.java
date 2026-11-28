package com.feralenterprises.raccoon.ui.r02;

import com.feralenterprises.raccoon.ui.r02.art.ArtCache;
import com.feralenterprises.raccoon.ui.r02.env.AmbientClock;
import com.feralenterprises.raccoon.ui.r02.env.EnvironmentCatalog;
import com.feralenterprises.raccoon.ui.r02.env.RouteBackdrops;
import com.feralenterprises.raccoon.ui.r02.type.R02Type;
import java.awt.image.BufferedImage;
import java.util.Objects;
import java.util.function.Function;

/**
 * Everything the R02 visual building blocks need, in one immutable bundle created once per plugin (or test): art,
 * typography, environment and route data, and the ambient clock. Holds no account data.
 */
public final class R02Skin {
	public final ArtCache art;
	public final R02Type type;
	public final EnvironmentCatalog environments;
	public final RouteBackdrops backdrops;
	public final AmbientClock clock;
	private final Function<String, BufferedImage> nativeArt;

	public R02Skin(ArtCache art, R02Type type, EnvironmentCatalog environments, RouteBackdrops backdrops, AmbientClock clock) {
		this(art, type, environments, backdrops, clock, name -> null);
	}

	/**
	 * {@code nativeArt} resolves manifest names of native game art ({@code item-<id>-...}, {@code sprite-<archive>_<file>-...})
	 * through RuneLite's ItemManager / SpriteManager in production (non-blocking; null until loaded).
	 */
	public R02Skin(ArtCache art, R02Type type, EnvironmentCatalog environments, RouteBackdrops backdrops, AmbientClock clock,
		Function<String, BufferedImage> nativeArt) {
		this.art = Objects.requireNonNull(art);
		this.type = Objects.requireNonNull(type);
		this.environments = Objects.requireNonNull(environments);
		this.backdrops = Objects.requireNonNull(backdrops);
		this.clock = Objects.requireNonNull(clock);
		this.nativeArt = Objects.requireNonNull(nativeArt);
	}

	/** Bundled art first, then native game art; null while loading or unavailable. */
	public BufferedImage image(String name) {
		if (name == null) return null;
		BufferedImage b = art.get(name);
		return b != null ? b : nativeArt.apply(name);
	}

	/** Non-blocking image lookup for painters (null while decoding). */
	public Function<String, BufferedImage> images() { return this::image; }
}
