package com.feralenterprises.raccoon.playtest.r02.runelite;

import com.feralenterprises.raccoon.ui.asset.ArtKey;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.asset.NativeSprite;
import java.awt.image.BufferedImage;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.util.AsyncBufferedImage;

/**
 * Authentic game-cache images for the framework: interface sprites via SpriteManager.getSpriteAsync(id, file, consumer)
 * and item images via ItemManager.getImage(id, quantity, stackable), which fills in asynchronously. Art is never
 * answered here (HostAssets takes it from the verified frozen package). Same pattern as the UI-004 probe provider.
 */
final class NativeAssets implements AssetProvider {
	private final SpriteManager sprites;
	private final ItemManager items;
	private final Map<Integer, BufferedImage> loaded = new ConcurrentHashMap<>();
	private final Map<Integer, Boolean> requested = new ConcurrentHashMap<>();

	NativeAssets(SpriteManager sprites, ItemManager items) {
		this.sprites = sprites;
		this.items = items;
	}

	@Override public BufferedImage art(ArtKey key) { return null; }

	@Override
	public BufferedImage nativeSprite(NativeSprite sprite, Runnable onLoaded) {
		if (!sprite.resolved()) return null;
		BufferedImage img = loaded.get(sprite.spriteId());
		if (img == null && requested.putIfAbsent(sprite.spriteId(), Boolean.TRUE) == null) {
			sprites.getSpriteAsync(sprite.spriteId(), sprite.file(), i -> {
				if (i != null) loaded.put(sprite.spriteId(), i);
				if (onLoaded != null) onLoaded.run();
			});
		}
		return img;
	}

	@Override
	public BufferedImage item(int itemId, int quantity, Runnable onLoaded) {
		AsyncBufferedImage img = items.getImage(itemId, quantity, quantity > 1);
		if (img != null && onLoaded != null) img.onLoaded(onLoaded);
		return img;
	}

	private final Map<String, BufferedImage> named = new ConcurrentHashMap<>();
	private final Map<String, Boolean> namedRequested = new ConcurrentHashMap<>();

	/**
	 * Native game art by approved manifest name (owner repair): {@code sprite-<archive>_<file>-...} through
	 * SpriteManager.getSpriteAsync, {@code item-<id>-...} through ItemManager. Null until loaded; then onLoaded runs.
	 */
	BufferedImage byName(String name, Runnable onLoaded) {
		if (name == null) return null;
		BufferedImage have = named.get(name);
		if (have != null) return have;
		int[] sp = com.feralenterprises.raccoon.playtest.r02.shared.R02RailIcons.sprite(name);
		if (sp != null) {
			if (namedRequested.putIfAbsent(name, Boolean.TRUE) == null) sprites.getSpriteAsync(sp[0], sp[1], i -> {
				if (i != null) named.put(name, i);
				if (onLoaded != null) onLoaded.run();
			});
			return null;
		}
		if (name.startsWith("item-")) {
			int dash = name.indexOf('-', 5);
			try {
				int id = Integer.parseInt(dash < 0 ? name.substring(5) : name.substring(5, dash));
				return item(id, 1, onLoaded);
			} catch (NumberFormatException e) {
				return null;
			}
		}
		return null;
	}

	@Override
	public String provenance() { return "RuneLite SpriteManager/ItemManager (game cache)"; }
}
