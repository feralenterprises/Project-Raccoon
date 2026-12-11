package com.feralenterprises.raccoon.playtest.r02.runelite;

import com.feralenterprises.raccoon.playtest.r02.panel.activity.living.CachePortrait;
import com.feralenterprises.raccoon.playtest.r02.panel.activity.living.ZulrahStudy;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.runelite.api.Animation;
import net.runelite.api.Client;
import net.runelite.api.Model;
import net.runelite.api.ModelData;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.game.SpriteManager;

/** Reads the installed game cache on the client thread. The detached mesh is rasterized by the view's worker. */
final class ZulrahCacheAssets implements ZulrahStudy.Assets {
	private final Client client;
	private final ClientThread clientThread;
	private final SpriteManager sprites;

	ZulrahCacheAssets(Client client, ClientThread clientThread, SpriteManager sprites) {
		this.client = client;
		this.clientThread = clientThread;
		this.sprites = sprites;
	}

	@Override public void request(BooleanSupplier alive, Consumer<Supplier<BufferedImage>> actor, BiConsumer<Integer, BufferedImage> sprite) {
		long deadline = System.nanoTime() + 8_000_000_000L;
		requestSprite(CachePortrait.HITPOINTS, alive, deadline, sprite);
		requestSprite(CachePortrait.WATER, alive, deadline, sprite);
		clientThread.invokeLater(() -> {
			if (!alive.getAsBoolean()) return true;
			try {
				ModelData mesh = client.loadModelData(CachePortrait.MODEL);
				if (mesh != null) {
					Animation idle = client.loadAnimation(CachePortrait.IDLE);
					if (idle == null && System.nanoTime() < deadline) return false;
					Model posed = idle == null ? null : client.applyTransformations(mesh.light(), idle, 0, null, -1);
					actor.accept(snapshot(mesh, posed, true));
					return true;
				}
			} catch (RuntimeException malformedModel) {
				actor.accept(null);
				return true;
			}
			if (System.nanoTime() < deadline) return false;
			actor.accept(null);
			return true;
		});
	}

	private void requestSprite(int id, BooleanSupplier alive, long deadline, BiConsumer<Integer, BufferedImage> result) {
		clientThread.invokeLater(() -> {
			if (!alive.getAsBoolean() || System.nanoTime() >= deadline) return true;
			BufferedImage image = sprites.getSprite(id, 0);
			if (image == null) return false;
			result.accept(id, image);
			return true;
		});
	}

	@Override public void requestScenery(BooleanSupplier alive, Consumer<Supplier<BufferedImage>> scenery) {
		long deadline = System.nanoTime() + 8_000_000_000L;
		clientThread.invokeLater(() -> {
			if (!alive.getAsBoolean() || System.nanoTime() >= deadline) return true;
			try {
				ModelData mesh = client.loadModelData(CachePortrait.PILLAR);
				if (mesh == null) return false;
				scenery.accept(snapshot(mesh, null, false));
			} catch (RuntimeException unavailable) {
				scenery.accept(null);
			}
			return true;
		});
	}

	private static Supplier<BufferedImage> snapshot(ModelData model, Model posed, boolean actor) {
		int vertices = model.getVerticesCount(), faces = model.getFaceCount();
		if (vertices <= 0 || vertices > 8000 || faces <= 0 || faces > 8000) return null;
		float[] x = Arrays.copyOf(posed == null ? model.getVerticesX() : posed.getVerticesX(), vertices);
		float[] y = Arrays.copyOf(posed == null ? model.getVerticesY() : posed.getVerticesY(), vertices);
		float[] z = Arrays.copyOf(posed == null ? model.getVerticesZ() : posed.getVerticesZ(), vertices);
		int[] a = Arrays.copyOf(model.getFaceIndices1(), faces);
		int[] b = Arrays.copyOf(model.getFaceIndices2(), faces);
		int[] c = Arrays.copyOf(model.getFaceIndices3(), faces);
		short[] colors = Arrays.copyOf(model.getFaceColors(), faces);
		byte[] alpha = model.getFaceTransparencies();
		short[] textures = model.getFaceTextures();
		byte[] detachedAlpha = alpha == null ? null : Arrays.copyOf(alpha, faces);
		short[] detachedTextures = textures == null ? null : Arrays.copyOf(textures, faces);
		return () -> actor
			? CachePortrait.render(x, y, z, a, b, c, colors, detachedAlpha, detachedTextures)
			: CachePortrait.scenery(x, y, z, a, b, c, colors, detachedAlpha, detachedTextures);
	}
}
