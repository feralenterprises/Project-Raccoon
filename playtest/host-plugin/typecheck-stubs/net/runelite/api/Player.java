package net.runelite.api;
public interface Player extends Actor {
	String getName();
	default PlayerComposition getPlayerComposition() { return null; }
	/** Declared on Actor, which the real Player extends (Current Activity: animation and tile). */
	default int getAnimation() { return -1; }
	default net.runelite.api.coords.WorldPoint getWorldLocation() { return null; }
}
