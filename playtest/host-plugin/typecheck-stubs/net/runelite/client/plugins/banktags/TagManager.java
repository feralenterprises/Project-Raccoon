package net.runelite.client.plugins.banktags;
public class TagManager {
	public boolean isHidden(String name) { return false; }
	public java.util.List<Integer> getItemsForTag(String tag) { return java.util.Collections.emptyList(); }
	public void registerTag(String name, BankTag tag) { }
	public void unregisterTag(String name) { }
}
