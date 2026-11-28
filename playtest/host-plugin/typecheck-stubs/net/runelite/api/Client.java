package net.runelite.api;
public interface Client {
	GameState getGameState();
	Player getLocalPlayer();
	int getRealSkillLevel(Skill skill);
	int getSkillExperience(Skill skill);
	ItemContainer getItemContainer(int id);
	/** Declared on com.jagex.oldscape.pub.OAuthApi, which the real Client extends. */
	long getAccountHash();
}
