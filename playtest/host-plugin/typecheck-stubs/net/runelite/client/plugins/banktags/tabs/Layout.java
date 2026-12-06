package net.runelite.client.plugins.banktags.tabs;
public class Layout {
	private final String tag;
	private int[] layout;
	public Layout(String tag, int[] layout) { this.tag = tag; this.layout = layout; }
	public String getTag() { return tag; }
	public int[] getLayout() { return layout; }
	public void setItemAtPos(int id, int index) {
		if (index >= layout.length) {
			int previousSize = layout.length;
			layout = java.util.Arrays.copyOf(layout, index + 1);
			java.util.Arrays.fill(layout, previousSize, layout.length, -1);
		}
		layout[index] = id;
	}
}
