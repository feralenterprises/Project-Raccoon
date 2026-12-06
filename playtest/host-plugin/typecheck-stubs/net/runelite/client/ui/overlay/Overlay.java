package net.runelite.client.ui.overlay;
public abstract class Overlay {
	protected void drawAfterInterface(int interfaceId) { }
	public void setPosition(OverlayPosition position) { }
	public void setLayer(OverlayLayer layer) { }
	public abstract java.awt.Dimension render(java.awt.Graphics2D graphics);
}
