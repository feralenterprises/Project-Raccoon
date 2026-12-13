package com.feralenterprises.raccoon.production;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.SwingConstants;
import net.runelite.client.ui.PluginPanel;

/** Unwrapped sidebar panel; as wide as its content asks (never narrower than RuneLite's 225 px). */
final class RaccoonPanel extends PluginPanel {
	RaccoonPanel() {
		super(false);
		setBackground(new Color(0x1e1b16));
		setLayout(new BorderLayout());
		showStatus("Loading Trash Panda Tracker…");
	}

	@Override public Dimension getPreferredSize() {
		Dimension d = super.getPreferredSize();
		int w = getComponentCount() == 0 ? PANEL_WIDTH : Math.max(PANEL_WIDTH, getComponent(0).getPreferredSize().width);
		return new Dimension(w, d.height);
	}

	void showStatus(String status) { showContent(new JLabel(status, SwingConstants.CENTER)); }

	void showContent(JComponent content) {
		removeAll();
		add(content, BorderLayout.CENTER);
		revalidate();
		repaint();
	}
}
