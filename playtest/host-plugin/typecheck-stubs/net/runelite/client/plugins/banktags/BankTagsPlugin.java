package net.runelite.client.plugins.banktags;
public class BankTagsPlugin extends net.runelite.client.plugins.Plugin implements BankTagsService {
	public void openBankTag(String tag, int options) { }
	public static final int BANK_ITEM_HEIGHT = 32;
	public static final int BANK_ITEM_Y_PADDING = 4;
	public static final int BANK_ITEMS_PER_ROW = 8;
	public static final int BANK_ITEM_START_X = 51;
	public void openTag(String tag, net.runelite.client.plugins.banktags.tabs.Layout layout, int options) { }
	public void closeBankTag() { }
	public String getActiveTag() { return null; }
	public net.runelite.client.plugins.banktags.tabs.Layout getActiveLayout() { return null; }
}
