package com.feralenterprises.raccoon.ui.r02.env;

import com.feralenterprises.raccoon.ui.r02.R02Json;
import com.feralenterprises.raccoon.ui.r02.paint.Css;
import com.feralenterprises.raccoon.ui.r02.paint.LayerStack;
import java.awt.Color;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One encounter or activity environment from {@code tokens/environments.json}: the 11 colour tokens, the four art
 * roles, the hero background stack, hero image, ambient effect and labels. Immutable; parsed once.
 */
public final class Environment {
	/** Ambient effect kinds (polish layer mapping). */
	public enum Ambient { SNOW, EMBERS, BUBBLES, WISPS, SPORES, MOTES, NONE }

	/**
	 * MASTER-DATA DISCREPANCY (reported, not corrected): the approved stylesheet hides these encounters' portraits
	 * ({@code :is(#route,#activity)[data-boss=...] .of-hero img {display:none}}), but {@code environments.json} still
	 * records a portrait for all six in {@code outfitter_by_boss} (none in {@code activity_by_state}; Venenatis names
	 * {@code portrait-spindel}). The data is left untouched ({@link #heroImage}); presentation follows the
	 * approved master through {@link #displayedHeroImage()}. Owner to confirm which is intended.
	 */
	public static final java.util.Set<String> HIDDEN_PORTRAITS = java.util.Collections.unmodifiableSet(new java.util.HashSet<>(
		java.util.Arrays.asList("venenatis"))); // owner 2026-12-13: show every bundled Wilderness portrait; Venenatis has none

	/** The approved data as recorded (may name a portrait the master hides; see {@link #HIDDEN_PORTRAITS}). */
	public final String key, preset, title, kind, label, heroImage, boss;
	public final Ambient ambient;
	public final LayerStack heroBackground;
	public final Color ink, face, edge, light, shade, tint, metal, text, glint, accent, glow;
	/** Art roles ({@code --encounter-scene}, {@code --surface}, {@code --prop-a}, {@code --prop-b}) as asset names or null. */
	public final Map<String, String> art;

	Environment(String key, Map<String, Object> rec) {
		this.key = key;
		this.preset = R02Json.str(rec, "env");
		this.title = R02Json.str(rec, "title");
		this.kind = R02Json.str(rec, "kind");
		this.label = R02Json.str(rec, "label");
		this.boss = R02Json.str(rec, "boss");
		this.heroImage = R02Json.str(rec, "heroImage");
		String amb = R02Json.str(rec, "ambient");
		this.ambient = amb == null ? Ambient.NONE : Ambient.valueOf(amb.toUpperCase(java.util.Locale.ROOT));
		this.heroBackground = LayerStack.parse(R02Json.str(rec, "heroBg"), "auto, auto, cover", "0% 0%, 0% 0%, 50% 50%", "repeat", null);
		Map<String, Object> t = R02Json.obj(rec.get("tokens"));
		ink = c(t, "--ink"); face = c(t, "--face"); edge = c(t, "--edge"); light = c(t, "--light"); shade = c(t, "--shade");
		tint = c(t, "--tint"); metal = c(t, "--metal"); text = c(t, "--text"); glint = c(t, "--glint"); accent = c(t, "--accent"); glow = c(t, "--glow");
		Map<String, String> a = new LinkedHashMap<>();
		for (String role : new String[] {"--encounter-scene", "--surface", "--prop-a", "--prop-b"}) {
			String v = R02Json.str(t, role);
			a.put(role, v == null || !v.startsWith("asset:") ? null : v.substring(6));
		}
		art = Collections.unmodifiableMap(a);
	}

	/**
	 * Game pixel art (native items and sprites, bundled skill glyphs) is drawn as the master's 48 px pixelated
	 * {@code img.item-portrait} in Current Activity.
	 */
	public boolean pixelHeroImage() {
		String heroImage = displayedHeroImage();
		return heroImage != null && (heroImage.startsWith("item-") || heroImage.startsWith("sprite-") || heroImage.startsWith("skill-"));
	}

	/** True when the approved master hides this encounter's portrait (data discrepancy, see {@link #HIDDEN_PORTRAITS}). */
	public boolean portraitHidden() { return HIDDEN_PORTRAITS.contains(boss) || HIDDEN_PORTRAITS.contains(key); }

	/** The portrait the approved master actually shows, or null. */
	public String displayedHeroImage() { return portraitHidden() ? null : heroImage; }

	private static Color c(Map<String, Object> t, String k) {
		String v = R02Json.str(t, k);
		if (v == null) throw new IllegalArgumentException("environment token missing: " + k);
		return Css.color(v);
	}
}
