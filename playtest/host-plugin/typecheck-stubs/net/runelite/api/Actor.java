package net.runelite.api;
public interface Actor {
	default Actor getInteracting() { return null; }
	default boolean isDead() { return false; }
}
