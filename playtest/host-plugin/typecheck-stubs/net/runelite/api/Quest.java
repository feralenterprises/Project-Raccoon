package net.runelite.api;
public enum Quest {
	;
	public int getId() { return 0; }
	public String getName() { return null; }
	public QuestState getState(Client client) { return QuestState.NOT_STARTED; }
}
