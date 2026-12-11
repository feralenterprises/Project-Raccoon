package com.feralenterprises.raccoon.playtest.r02.runelite;

import com.feralenterprises.raccoon.playtest.r02.shared.EncounterArt;
import com.feralenterprises.raccoon.ui.r02.living.MeshPortrait;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.runelite.api.Animation;
import net.runelite.api.Client;
import net.runelite.api.Model;
import net.runelite.api.ModelData;
import net.runelite.client.callback.ClientThread;

/**
 * Living Gielinor (opt-in): reads allowlisted meshes from the player's installed game cache on RuneLite's client
 * thread and hands back detached arrays only. The posed model's own lit face colours are copied so the portrait
 * matches in-game shading. Each (model, animation, frame) is read at most once per client session: the result,
 * success or failure, is remembered, so a page can never cause repeated cache reads. A read that has not resolved
 * after {@value #DEADLINE_MS} ms (cache not ready) is a failure. Nothing is written, bundled or fetched.
 */
final class RuneLiteEncounterArt implements EncounterArt {
	/** Exactly the scene data's models (Zul-Andra, riverside, Zulrah 14408) and Zulrah's idle sequence 5070. */
	static final Set<Integer> MODELS = com.feralenterprises.raccoon.playtest.r02.panel.activity.living.LivingActivityPanel.allowedModels();
	static final Set<Integer> ANIMATIONS = Set.of(5070);
	static final Set<Integer> SPRITES = com.feralenterprises.raccoon.playtest.r02.panel.activity.living.LivingActivityPanel.allowedSprites();
	static final long DEADLINE_MS = 8_000;
	static final int MAX_VERTICES = 8000, MAX_FACES = 8000;
	private static final Object FAILED = new Object();

	private final Client client;
	private final ClientThread clientThread;
	private final net.runelite.client.game.SpriteManager spriteManager;
	private final Map<Integer, Object> spriteResults = new ConcurrentHashMap<>();
	private final Map<String, Object> done = new ConcurrentHashMap<>();
	private final Map<String, List<Consumer<MeshPortrait.Mesh>>> waiting = new ConcurrentHashMap<>();

	RuneLiteEncounterArt(Client client, ClientThread clientThread, net.runelite.client.game.SpriteManager spriteManager) {
		this.client = client;
		this.clientThread = clientThread;
		this.spriteManager = spriteManager;
	}

	/** Allowlisted sprites through SpriteManager's own bounded cache; answered once and remembered. */
	@Override public void sprite(int id, int frame, Consumer<java.awt.image.BufferedImage> result) {
		if (!SPRITES.contains(id) || frame != 0 || spriteManager == null) { result.accept(null); return; }
		Object known = spriteResults.get(id);
		if (known != null) { result.accept(known == FAILED ? null : (java.awt.image.BufferedImage) known); return; }
		spriteManager.getSpriteAsync(id, frame, img -> {
			spriteResults.put(id, img == null ? FAILED : img);
			result.accept(img);
		});
	}

	@Override public String provenance() { return "RuneLite installed game cache (allowlisted models, read on the client thread)"; }

	@Override public void mesh(int model, int animation, int frame, short[] find, short[] replace, BooleanSupplier alive, Consumer<MeshPortrait.Mesh> result) {
		if (!MODELS.contains(model) || (animation >= 0 && !ANIMATIONS.contains(animation)) || frame < 0 || frame > 64) {
			result.accept(null);
			return;
		}
		String key = model + "/" + animation + "/" + frame + "/" + java.util.Arrays.toString(find) + java.util.Arrays.toString(replace);
		Object known = done.get(key);
		if (known != null) { result.accept(known == FAILED ? null : (MeshPortrait.Mesh) known); return; }
		boolean first;
		synchronized (waiting) {
			known = done.get(key);
			if (known != null) { result.accept(known == FAILED ? null : (MeshPortrait.Mesh) known); return; }
			List<Consumer<MeshPortrait.Mesh>> list = waiting.computeIfAbsent(key, k -> new ArrayList<>());
			first = list.isEmpty();
			list.add(result);
		}
		if (!first) return;
		long deadline = System.nanoTime() + DEADLINE_MS * 1_000_000L;
		clientThread.invokeLater(() -> {
			try {
				ModelData data = client.loadModelData(model);
				Animation anim = animation < 0 ? null : client.loadAnimation(animation);
				if ((data == null || (animation >= 0 && anim == null)) && System.nanoTime() < deadline) return false; // cache not ready: next tick
				MeshPortrait.Mesh mesh = data == null || (animation >= 0 && anim == null) ? null : detach(recolored(data, find, replace), anim, frame);
				finish(key, mesh);
			} catch (RuntimeException malformed) {
				finish(key, null);
			}
			return true;
		});
	}

	/** Client thread: the lit (and posed) model copied into plain arrays before the client can reuse its buffers. */
	private MeshPortrait.Mesh detach(ModelData data, Animation anim, int frame) {
		Model lit = data.light();
		if (lit == null) return null;
		Model posed = anim == null ? lit : client.applyTransformations(lit, anim, frame, null, -1);
		if (posed == null) return null;
		int v = posed.getVerticesCount(), f = posed.getFaceCount();
		if (v <= 0 || v > MAX_VERTICES || f <= 0 || f > MAX_FACES) return null;
		int[] c1 = copy(posed.getFaceColors1(), f), c2 = copy(posed.getFaceColors2(), f), c3 = copy(posed.getFaceColors3(), f);
		byte[] alpha = posed.getFaceTransparencies();
		short[] textures = posed.getFaceTextures();
		return new MeshPortrait.Mesh(Arrays.copyOf(posed.getVerticesX(), v), Arrays.copyOf(posed.getVerticesY(), v), Arrays.copyOf(posed.getVerticesZ(), v),
			Arrays.copyOf(posed.getFaceIndices1(), f), Arrays.copyOf(posed.getFaceIndices2(), f), Arrays.copyOf(posed.getFaceIndices3(), f),
			Arrays.copyOf(data.getFaceColors(), Math.min(f, data.getFaceCount())), c1, c2, c3,
			alpha == null ? null : Arrays.copyOf(alpha, f), textures == null ? null : Arrays.copyOf(textures, f));
	}

	/** The object's own colour replacements on a private copy, before the client lights it (cache data is untouched). */
	private static ModelData recolored(ModelData data, short[] find, short[] replace) {
		if (find == null || replace == null || find.length == 0) return data;
		ModelData copy = data.shallowCopy().cloneColors();
		for (int i = 0; i < find.length && i < replace.length; i++) copy = copy.recolor(find[i], replace[i]);
		return copy;
	}

	private static int[] copy(int[] a, int n) { return a == null || a.length < n ? null : Arrays.copyOf(a, n); }

	private void finish(String key, MeshPortrait.Mesh mesh) {
		List<Consumer<MeshPortrait.Mesh>> run;
		synchronized (waiting) {
			done.put(key, mesh == null ? FAILED : mesh);
			run = waiting.remove(key);
		}
		if (run != null) for (Consumer<MeshPortrait.Mesh> c : run) c.accept(mesh);
	}

	/** Test seam: how many distinct reads were scheduled. */
	int reads() { return done.size() + waiting.size(); }
}
