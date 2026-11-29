package com.feralenterprises.raccoon.playtest.r02.runelite;

import com.feralenterprises.raccoon.playtest.r02.itemicon.ItemIconCache;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import net.runelite.api.Client;
import net.runelite.api.Constants;
import net.runelite.api.GameState;
import net.runelite.api.SpritePixels;
import net.runelite.api.widgets.ItemQuantityMode;

/** Native adapter for one playtest host lifecycle. The host supplies the revision from the ready client. */
public final class RuneLiteItemIcons implements AutoCloseable {
	private final Client client;
	private final ItemIconCache cache;

	public RuneLiteItemIcons(Client client, Path cacheFile, int gameRevision, Runnable repaint) {
		this.client = client;
		this.cache = new ItemIconCache(cacheFile, gameRevision, this::render, repaint);
	}

	public ItemIconCache cache() {
		return cache;
	}

	/** Call from the host's ClientTick subscriber. Disk hits can warm independently of this event. */
	public void onClientTick() {
		if (client.isClientThread() && client.getGameState() == GameState.LOGGED_IN) cache.onClientTick();
	}

	private BufferedImage render(int itemId) {
		// Match ItemManager's base sprite parameters without its potentially indefinite client-thread retries.
		SpritePixels sprite = client.createItemSprite(itemId, 1, 1, SpritePixels.DEFAULT_SHADOW_COLOR,
			ItemQuantityMode.NEVER, false, Constants.CLIENT_DEFAULT_ZOOM);
		if (sprite == null) return null;
		BufferedImage image = new BufferedImage(Constants.ITEM_SPRITE_WIDTH, Constants.ITEM_SPRITE_HEIGHT, BufferedImage.TYPE_INT_ARGB);
		sprite.toBufferedImage(image);
		return image;
	}

	@Override
	public void close() {
		cache.close();
	}
}
