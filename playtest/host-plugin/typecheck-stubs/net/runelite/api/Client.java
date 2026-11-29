package net.runelite.api;
public interface Client {
	GameState getGameState();
	default boolean isClientThread() { return false; }
	default SpritePixels createItemSprite(int id, int quantity, int border, int shadowColor, int stackable, boolean noted, int scale) { return null; }
	Player getLocalPlayer();
	int getRealSkillLevel(Skill skill);
	int getSkillExperience(Skill skill);
	ItemContainer getItemContainer(int id);
	/** Declared on com.jagex.oldscape.pub.OAuthApi, which the real Client extends. */
	long getAccountHash();
}
