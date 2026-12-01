package net.runelite.client.plugins.banktags.tabs;
public class Layout {
	private final String tag;
	private int[] layout;
	public Layout(String tag, int[] layout) { this.tag = tag; this.layout = layout; }
	public String getTag() { return tag; }
	public int[] getLayout() { return layout; }
}
