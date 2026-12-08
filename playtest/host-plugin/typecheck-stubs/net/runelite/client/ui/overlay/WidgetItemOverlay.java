package net.runelite.client.ui.overlay;

public abstract class WidgetItemOverlay extends Overlay {
	protected void showOnInterfaces(int... ids) { }
	@Override public java.awt.Dimension render(java.awt.Graphics2D graphics) { return null; }
	public abstract void renderItemOverlay(java.awt.Graphics2D graphics, int itemId, net.runelite.api.widgets.WidgetItem item);
}
