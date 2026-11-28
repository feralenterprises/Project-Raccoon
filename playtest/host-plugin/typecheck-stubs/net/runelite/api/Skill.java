package net.runelite.api;
public enum Skill {
	ATTACK, DEFENCE, STRENGTH, HITPOINTS, RANGED, PRAYER, MAGIC, COOKING, WOODCUTTING, FLETCHING, FISHING, FIREMAKING,
	CRAFTING, SMITHING, MINING, HERBLORE, AGILITY, THIEVING, SLAYER, FARMING, RUNECRAFT, HUNTER, CONSTRUCTION, SAILING;
	public String getName() { String n = name().toLowerCase(java.util.Locale.ROOT); return Character.toUpperCase(n.charAt(0)) + n.substring(1); }
}
