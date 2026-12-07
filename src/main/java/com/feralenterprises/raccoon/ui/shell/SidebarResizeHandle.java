package com.feralenterprises.raccoon.ui.shell;

import com.feralenterprises.raccoon.ui.r02.R02Look;
import com.feralenterprises.raccoon.ui.theme.Tokens;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Cursor;
import java.awt.Graphics;
import java.awt.event.ActionEvent;
import java.awt.event.HierarchyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.IntPredicate;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;

/** TPT's resize control, measured in logical pixels including the icon rail. EDT only. */
final class SidebarResizeHandle extends JButton {
	static final int MIN_WIDTH = Tokens.CONTENT_WIDTH + R02Look.RAIL_WIDTH;
	static final int MAX_WIDTH = 350;
	static final int HEIGHT = 20;
	private static final String GRIP = "\u2194";
	private static final int KEY_STEP = 8;

	private final RaccoonShell shell;
	private final UiContext ui;
	private IntPredicate save;
	private boolean dragging;
	private int startX, startWidth, previewWidth;

	SidebarResizeHandle(RaccoonShell shell, UiContext ui) {
		super(GRIP);
		this.shell = shell;
		this.ui = ui;
		setName("sidebar-resize");
		setToolTipText("Drag left to widen the sidebar. Left and Right arrow keys also resize it.");
		getAccessibleContext().setAccessibleName("Resize TPT sidebar");
		getAccessibleContext().setAccessibleDescription(getToolTipText());
		setCursor(Cursor.getPredefinedCursor(Cursor.E_RESIZE_CURSOR));
		setBorder(BorderFactory.createEmptyBorder());
		setContentAreaFilled(false);
		setFocusPainted(false);
		setVisible(false);
		MouseAdapter mouse = new MouseAdapter() {
			@Override public void mousePressed(MouseEvent event) {
				if (save == null || !SwingUtilities.isLeftMouseButton(event)) return;
				requestFocusInWindow();
				startX = event.getXOnScreen();
				startWidth = shell.shellWidth();
				dragging = true;
				previewWidth = startWidth;
				repaint();
			}
			@Override public void mouseDragged(MouseEvent event) {
				if (dragging) {
					previewWidth = widthAt(event);
					repaint();
				}
			}
			@Override public void mouseReleased(MouseEvent event) {
				if (!dragging || !SwingUtilities.isLeftMouseButton(event)) return;
				int width = widthAt(event);
				cancelDrag();
				commitWidth(width);
			}
		};
		addMouseListener(mouse);
		addMouseMotionListener(mouse);
		addHierarchyListener(event -> {
			if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && !isShowing()) cancelDrag();
		});
		bindKey("LEFT", KEY_STEP);
		bindKey("RIGHT", -KEY_STEP);
	}

	void bind(String storedWidth, IntPredicate writer) {
		cancelDrag();
		save = writer;
		int width = MIN_WIDTH;
		if (storedWidth != null) {
			try { width = clamp(Integer.parseInt(storedWidth)); }
			catch (NumberFormatException ignored) { /* A malformed value falls back to the approved width. */ }
		}
		applyWidth(width);
	}

	boolean isBound() { return save != null; }

	void unbind() {
		cancelDrag();
		save = null;
		setVisible(false);
	}

	private void bindKey(String key, int change) {
		getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(key), key);
		getActionMap().put(key, new AbstractAction() {
			@Override public void actionPerformed(ActionEvent event) {
				if (!dragging) commitWidth(clamp(shell.shellWidth() + change));
			}
		});
	}

	private void cancelDrag() {
		if (!dragging) return;
		dragging = false;
		repaint();
	}

	private int widthAt(MouseEvent event) {
		return clamp(startWidth + startX - event.getXOnScreen());
	}

	boolean commitWidth(int requested) {
		int width = clamp(requested);
		if (save == null) return false;
		if (width == shell.shellWidth()) return true;
		if (!save.test(width)) return false;
		applyWidth(width);
		return true;
	}

	private void applyWidth(int totalWidth) {
		int contentWidth = totalWidth - R02Look.RAIL_WIDTH;
		if (contentWidth != shell.contentWidth()) shell.setContentWidth(contentWidth);
	}

	private static int clamp(int width) {
		return Math.max(MIN_WIDTH, Math.min(MAX_WIDTH, width));
	}

	@Override protected void paintComponent(Graphics graphics) {
		var palette = ui.palette();
		var metrics = graphics.getFontMetrics(getFont());
		graphics.setFont(getFont());
		graphics.setColor(getModel().isRollover() || dragging ? palette.panelRaised : palette.panel);
		graphics.fillRect(0, 0, getWidth(), getHeight());
		graphics.setColor(hasFocus() ? palette.focus : palette.border);
		graphics.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
		graphics.setColor(palette.text);
		if (dragging) {
			String label = Integer.toString(previewWidth);
			graphics.drawString(label, (getWidth() - metrics.stringWidth(label)) / 2,
				(getHeight() - metrics.getHeight()) / 2 + metrics.getAscent());
		} else {
			int x = getWidth() / 2, y = getHeight() / 2;
			graphics.drawLine(x - 8, y, x + 8, y);
			graphics.drawLine(x - 8, y, x - 4, y - 4);
			graphics.drawLine(x - 8, y, x - 4, y + 4);
			graphics.drawLine(x + 8, y, x + 4, y - 4);
			graphics.drawLine(x + 8, y, x + 4, y + 4);
		}
	}
}
