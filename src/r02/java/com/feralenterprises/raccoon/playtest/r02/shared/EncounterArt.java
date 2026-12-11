package com.feralenterprises.raccoon.playtest.r02.shared;

import com.feralenterprises.raccoon.ui.r02.living.MeshPortrait;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Game-cache meshes for Living Gielinor scenes, read from the player's installed client (never bundled, never
 * fetched). The host reads an allowlisted model and pose on the client thread and hands back detached arrays only;
 * no client object crosses threads. A failed or unavailable read answers {@code null} once and is remembered, so a
 * page never re-requests in a loop. {@link #NONE} (REVIEW, demo, tests, lab) always answers null.
 */
public interface EncounterArt {
	EncounterArt NONE = (model, animation, frame, find, replace, alive, result) -> result.accept(null);

	/**
	 * Requests {@code model} posed at {@code frame} of {@code animation} (-1: bind pose), with an object's colour
	 * replacements ({@code find[i]} becomes {@code replace[i]}; null for none) applied before the game lights it.
	 * {@code result} runs exactly once on any thread, with the detached mesh or null. {@code alive} false cancels a
	 * request that has not run.
	 */
	void mesh(int model, int animation, int frame, short[] find, short[] replace, BooleanSupplier alive, Consumer<MeshPortrait.Mesh> result);

	/**
	 * An allowlisted interface sprite or texture from the installed cache (water surface, stone frame pieces, section
	 * icons). {@code result} runs once on any thread with the image or null.
	 */
	default void sprite(int id, int frame, Consumer<java.awt.image.BufferedImage> result) { result.accept(null); }

	/** Short provenance for Data details. */
	default String provenance() { return "Not connected (no game client)"; }
}
