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
public final class NativeAssets implements AssetProvider {
	private final SpriteManager sprites;
	private final ItemManager items;
	private final Map<Integer, BufferedImage> loaded = new ConcurrentHashMap<>();
	private final Map<Integer, Boolean> requested = new ConcurrentHashMap<>();

	public NativeAssets(SpriteManager sprites, ItemManager items) {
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

	/**
	 * Item images by (id, quantity), each requested from ItemManager once. A paint may ask for the same image on every
	 * frame; RuneLite's {@code onLoaded} runs its callback again (later, on the client thread) for an image that has
	 * already loaded, so registering a repaint per paint made each paint schedule the next: an endless repaint loop that
	 * kept the EDT busy and froze player input (owner P0-02 round 2). The callback now runs once, when the image loads.
	 */
	private final Map<Long, Item> itemImages = java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<Long, Item>(256, 0.75f, true) {
		@Override protected boolean removeEldestEntry(Map.Entry<Long, Item> e) { return size() > MAX_ITEM_IMAGES; }
	});
	static final int MAX_ITEM_IMAGES = 4096;

	private static final class Item {
		final AsyncBufferedImage img;
		boolean loaded;
		final java.util.List<Runnable> waiting = new java.util.ArrayList<>(2);
		Item(AsyncBufferedImage img) { this.img = img; }
	}

	@Override
	public BufferedImage item(int itemId, int quantity, Runnable onLoaded) {
		return item(itemId, quantity, quantity > 1, onLoaded);
	}

	@Override
	public BufferedImage itemIcon(int itemId, int quantity, Runnable onLoaded) {
		return item(itemId, quantity, false, onLoaded);
	}

	private BufferedImage item(int itemId, int quantity, boolean annotated, Runnable onLoaded) {
		// Positive quantity uses 31 bits. Keep annotated and plain sprites in distinct cache entries.
		int variant = annotated ? quantity | Integer.MIN_VALUE : quantity;
		long key = ((long) itemId << 32) | (variant & 0xffffffffL);
		Item it = itemImages.get(key);
		boolean fresh = false;
		if (it == null) {
			AsyncBufferedImage img = items.getImage(itemId, quantity, annotated);
			if (img == null) return null;
			it = new Item(img);
			itemImages.put(key, it);
			fresh = true;
		}
		synchronized (it) {
			if (it.loaded) return it.img;
			// Keep a bounded number of callbacks (repaints of the components waiting); never one per frame.
			if (onLoaded != null && it.waiting.size() < 8 && !it.waiting.contains(onLoaded)) it.waiting.add(onLoaded);
		}
		if (fresh) {
			final Item mine = it;
			it.img.onLoaded(() -> {
				java.util.List<Runnable> run;
				synchronized (mine) { mine.loaded = true; run = new java.util.ArrayList<>(mine.waiting); mine.waiting.clear(); }
				for (Runnable r : run) r.run();
			});
		}
		return it.img;
	}

	/** Test seam: item images held. */
	int itemImageCount() { return itemImages.size(); }

	private final Map<String, BufferedImage> named = new ConcurrentHashMap<>();
	private final Map<String, Boolean> namedRequested = new ConcurrentHashMap<>();

	/**
	 * Native game art by approved manifest name (owner repair): {@code sprite-<archive>_<file>-...} through
	 * SpriteManager.getSpriteAsync, {@code item-<id>-...} through ItemManager. Null until loaded; then onLoaded runs.
	 */
	public BufferedImage byName(String name, Runnable onLoaded) {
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
	@Override public boolean openLink(java.net.URI uri) {
		net.runelite.client.util.LinkBrowser.browse(uri.toString());
		return true;
	}

}
