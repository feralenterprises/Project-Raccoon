package net.runelite.api;
public interface Client {
	default boolean isMenuOpen() { return false; }
	default net.runelite.api.widgets.Widget getDraggedWidget() { return null; }
	GameState getGameState();
	default Point getMouseCanvasPosition() { return null; }
	default int getMouseCurrentButton() { return 0; }
	default SpritePixels createItemSprite(int id, int quantity, int border, int shadowColor, int stackable, boolean noted, int scale) { return null; }
	default boolean isClientThread() { return false; }
	Player getLocalPlayer();
	int getRealSkillLevel(Skill skill);
	int getSkillExperience(Skill skill);
	ItemContainer getItemContainer(int id);
	/** Declared on com.jagex.oldscape.pub.OAuthApi, which the real Client extends. */
	long getAccountHash();
	/** Bank capture gate (P0 round 2): widget visibility and the bank-tab count varbits; read-only. */
	default net.runelite.api.widgets.Widget getWidget(int componentId) { return null; }
	default int getVarbitValue(int varbit) { return 0; }
	/** Current Activity (Burrow's engine): the loaded map regions and the varps its rule adapters read; read-only. */
	default int[] getMapRegions() { return null; }
	default int getVarpValue(int varpId) { return 0; }
	/** Best in Bank (BIB-001): the current world's type set; only the MEMBERS flag is read. */
	default java.util.EnumSet<WorldType> getWorldType() { return java.util.EnumSet.noneOf(WorldType.class); }
	/** PVP-001 (PvP page): the local player's boosted Hitpoints, own prayer states and the loaded players (contact yes/no only). */
	default int getBoostedSkillLevel(Skill skill) { return 0; }
	default boolean isPrayerActive(Prayer prayer) { return false; }
	default WorldView getTopLevelWorldView() { return null; }
}
