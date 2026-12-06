package net.runelite.client.events;
public class ConfigChanged {
	private String group, key;
	public String getGroup() { return group; }
	public void setGroup(String value) { group = value; }
	public String getKey() { return key; }
	public void setKey(String value) { key = value; }
}
