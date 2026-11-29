package net.runelite.api;
public interface Client {
	GameState getGameState();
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
}
