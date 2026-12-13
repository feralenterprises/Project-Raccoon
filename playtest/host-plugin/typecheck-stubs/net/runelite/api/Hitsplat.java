package net.runelite.api;
public interface Hitsplat {
	int getHitsplatType();
	int getAmount();
	default boolean isMine() { return false; }
}
