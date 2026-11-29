package net.runelite.api;
public interface Player { String getName(); default PlayerComposition getPlayerComposition() { return null; } }
