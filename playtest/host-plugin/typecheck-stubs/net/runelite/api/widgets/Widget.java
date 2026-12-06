package net.runelite.api.widgets;
public interface Widget {
	boolean isHidden();
	/** Native header geometry and action ownership. */
	default int getType() { return 0; }
	default int getClickMask() { return 0; }
	default Widget getParent() { return null; }
	default int getRelativeX() { return 0; }
	default int getRelativeY() { return 0; }
	default int getWidth() { return 0; }
	default int getHeight() { return 0; }
	default int getScrollX() { return 0; }
	default int getOriginalX() { return 0; }
	default int getOriginalY() { return 0; }
	default int getOriginalWidth() { return 0; }
	default int getOriginalHeight() { return 0; }
	default String[] getActions() { return null; }
	default boolean hasListener() { return false; }
	default int getXPositionMode() { return 0; }
	default int getYPositionMode() { return 0; }
	default int getXTextAlignment() { return 0; }
	default int getWidthMode() { return 0; }
	default int getHeightMode() { return 0; }
	default java.awt.Rectangle getBounds() { return null; }
	default int getScrollY() { return 0; }
	default Widget[] getChildren() { return null; }
	default Widget[] getDynamicChildren() { return null; }
	default int getItemId() { return -1; }
	default void setChildren(Widget[] children) { }
	default int getIndex() { return -1; }
	default Widget createChild(int index, int type) { return null; }
	default String getText() { return null; }
	default net.runelite.api.FontTypeFace getFont() { return null; }
	default Widget setText(String text) { return this; }
	default Widget setTextColor(int textColor) { return this; }
	default String getName() { return null; }
	default Widget setName(String name) { return this; }
	default Widget setHidden(boolean hidden) { return this; }
	default Widget setPos(int x, int y, int xMode, int yMode) { return this; }
	default Widget setSize(int width, int height, int widthMode, int heightMode) { return this; }
	default void setAction(int index, String option) { }
	default void clearActions() { }
	default void setOnOpListener(Object... args) { }
	default Widget setHasListener(boolean hasListener) { return this; }
	default Widget setClickMask(int mask) { return this; }
	default void setNoClickThrough(boolean noClickThrough) { }
	default void revalidate() { }
	default Widget setFontId(int id) { return this; }
	default Widget setTextShadowed(boolean shadowed) { return this; }
	default Widget setXTextAlignment(int xta) { return this; }
	default Widget setYTextAlignment(int yta) { return this; }
}
