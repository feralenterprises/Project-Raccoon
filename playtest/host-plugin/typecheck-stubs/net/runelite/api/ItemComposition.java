package net.runelite.api;
public interface ItemComposition { String getName(); default String[] getInventoryActions() { return new String[5]; } }
