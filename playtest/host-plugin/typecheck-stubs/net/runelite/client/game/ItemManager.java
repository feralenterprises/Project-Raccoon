package net.runelite.client.game;
public class ItemManager {
	public final java.util.Map<Integer, String> names = new java.util.HashMap<>();
	/** Test double: images handed out (RuneLite caches them by id, quantity and stackable). */
	public final java.util.Map<String, net.runelite.client.util.AsyncBufferedImage> images = new java.util.HashMap<>();
	public java.util.function.Consumer<Runnable> clientThread = r -> r.run();
	public int imageCalls;
	public final java.util.Map<Integer, Long> prices = new java.util.HashMap<>();
	public final java.util.Map<Integer, String[]> actions = new java.util.HashMap<>();
	/** Test double: lookups per item ID (definitions and prices). */
	public final java.util.Map<Integer, Integer> lookups = new java.util.HashMap<>();
	public long getItemPrice(int itemID) { lookups.merge(itemID, 1, Integer::sum); return prices.getOrDefault(itemID, 0L); }
	public net.runelite.api.ItemComposition getItemComposition(int itemId) {
		lookups.merge(itemId, 1, Integer::sum);
		String n = names.get(itemId);
		if (n == null) return null;
		String[] a = actions.get(itemId);
		return new net.runelite.api.ItemComposition() {
			public String getName() { return n; }
			public String[] getInventoryActions() { return a == null ? new String[5] : a; }
		};
	}
	public java.awt.image.BufferedImage getItemOutline(int itemId, int quantity, java.awt.Color color) { return null; }
	public net.runelite.client.util.AsyncBufferedImage getImage(int itemId, int quantity, boolean stackable) {
		imageCalls++;
		return images.computeIfAbsent(itemId + ":" + quantity + ":" + stackable, k -> new net.runelite.client.util.AsyncBufferedImage(clientThread, 36, 32, java.awt.image.BufferedImage.TYPE_INT_ARGB));
	}
}
