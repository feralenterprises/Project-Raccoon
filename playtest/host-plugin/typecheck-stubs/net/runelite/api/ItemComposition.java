package net.runelite.api;
public interface ItemComposition { String getName(); default String[] getInventoryActions() { return new String[5]; } default boolean isTradeable() { return false; } }
