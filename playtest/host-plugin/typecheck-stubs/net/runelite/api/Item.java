package net.runelite.api;
public class Item {
	private final int id, quantity;
	public Item(int id, int quantity) { this.id = id; this.quantity = quantity; }
	public int getId() { return id; }
	public int getQuantity() { return quantity; }
}
