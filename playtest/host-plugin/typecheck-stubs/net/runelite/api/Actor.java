package net.runelite.api;
/** PVP-001: the real Player extends Actor; these are the Actor methods the host reads (own character, contact, spot anims). */
public interface Actor {
	String getName();
	default Actor getInteracting() { return null; }
	default int getAnimation() { return -1; }
	default net.runelite.api.coords.WorldPoint getWorldLocation() { return null; }
	default boolean hasSpotAnim(int spotAnimId) { return false; }
}
