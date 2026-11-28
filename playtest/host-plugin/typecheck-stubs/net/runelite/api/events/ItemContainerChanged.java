package net.runelite.api.events;
public class ItemContainerChanged {
	private final int containerId;
	private final net.runelite.api.ItemContainer itemContainer;
	public ItemContainerChanged(int containerId, net.runelite.api.ItemContainer itemContainer) { this.containerId = containerId; this.itemContainer = itemContainer; }
	public int getContainerId() { return containerId; }
	public net.runelite.api.ItemContainer getItemContainer() { return itemContainer; }
}
