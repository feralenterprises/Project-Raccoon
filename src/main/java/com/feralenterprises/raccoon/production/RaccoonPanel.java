package com.feralenterprises.raccoon.production;

import java.awt.BorderLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.SwingConstants;
import net.runelite.client.ui.PluginPanel;

final class RaccoonPanel extends PluginPanel {
	RaccoonPanel() {
		super(false);
		setLayout(new BorderLayout());
		showStatus("Loading Trash Panda Tracker…");
	}

	void showStatus(String status) { showContent(new JLabel(status, SwingConstants.CENTER)); }

	void showContent(JComponent content) {
		removeAll();
		add(content, BorderLayout.CENTER);
		revalidate();
		repaint();
	}
}
