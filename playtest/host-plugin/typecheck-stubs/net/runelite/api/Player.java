package net.runelite.api;
public interface Player extends Actor {
	default PlayerComposition getPlayerComposition() { return null; }
	/** PVP-001: the local player's own skull icon (-1 when not skulled), for Risk Preview. */
	default int getSkullIcon() { return -1; }
}
