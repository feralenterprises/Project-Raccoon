package com.feralenterprises.raccoon.playtest.r02.host;

import com.feralenterprises.raccoon.playtest.r02.shared.R02Assets;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.r02.art.ArtIndex;
import com.feralenterprises.raccoon.ui.r02.art.BuiltInArt;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * Lane assets for a normal install (no private package): approved art from the plugin's own cleared art, authentic
 * OSRS items and skill icons from RuneLite (ItemManager / SpriteManager), portraits only when their art is available
 * (cleared or supplied by an optional development pack). Anything else is null and the lane draws its labelled fallback.
 */
public final class BuiltInAssets implements R02Assets {
	private final Function<String, BufferedImage> art;
	private final AssetProvider natives;
	private final Map<String, String> byKitId = new HashMap<>();

	public BuiltInAssets(Function<String, BufferedImage> art, AssetProvider natives) throws IOException {
		this.art = art;
		this.natives = natives;
		for (ArtIndex.Entry e : ArtIndex.parse(BuiltInArt.text("art/art-index.json")).entries().values()) {
			int us = e.name.indexOf('_');
			if (us > 0 && e.name.matches("(PR|SIG)-\\d+_.*")) byKitId.putIfAbsent(e.name.substring(0, us), e.name);
		}
	}

	@Override public BufferedImage art(String artId) { String n = byKitId.get(artId); return n == null ? null : art.apply(n); }
	@Override public BufferedImage item(int itemId) { return natives == null || itemId < 0 ? null : natives.item(itemId, 1, null); }
	/** RuneLite SpriteID skill icons (archive 197-221, file 0), matched against the OSRS sprite export (skill_* 215-221 exact). */
	private static final Map<String, Integer> SKILL_SPRITES = new HashMap<>();
	static {
		String[] order = {"attack", "strength", "defence", "ranged", "prayer", "magic", "hitpoints", "agility", "herblore", "thieving", "crafting",
			"fletching", "mining", "smithing", "fishing", "cooking", "firemaking", "woodcutting", "runecraft", "slayer", "farming"};
		for (int i = 0; i < order.length; i++) SKILL_SPRITES.put(order[i], 197 + i);
		SKILL_SPRITES.put("hunter", 220);
		SKILL_SPRITES.put("construction", 221);
	}

	@Override public BufferedImage skillIcon(String skill) {
		if (skill == null) return null;
		Integer id = SKILL_SPRITES.get(skill);
		return id == null ? null : art.apply("sprite-" + id + "_0-skill-" + skill);
	}
	@Override public BufferedImage portrait(String encounterKey) { return encounterKey == null ? null : art.apply("portrait-" + encounterKey); }
}
