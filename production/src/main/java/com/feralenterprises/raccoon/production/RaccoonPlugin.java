package com.feralenterprises.raccoon.production;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;

@PluginDescriptor(
	name = "Trash Panda Tracker",
	internalName = "trash-panda-tracker",
	description = "An Old School RuneScape account and progression companion",
	tags = {"account", "progression", "bank"}
)
public final class RaccoonPlugin extends Plugin {
	@Inject
	private ClientToolbar toolbar;

	// Only accessed on the Swing event dispatch thread.
	private NavigationButton navigation;

	@Override
	protected void startUp() {
		SwingUtilities.invokeLater(() -> {
			if (navigation != null) return;
			navigation = NavigationButton.builder()
				.tooltip("Trash Panda Tracker")
				.icon(toolbarIcon())
				.panel(new RaccoonPanel(ProductionRoutes.create()))
				.build();
			toolbar.addNavigation(navigation);
		});
	}

	@Override
	protected void shutDown() {
		SwingUtilities.invokeLater(() -> {
			if (navigation == null) return;
			toolbar.removeNavigation(navigation);
			navigation = null;
		});
	}

	private static BufferedImage toolbarIcon() {
		BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = image.createGraphics();
		try {
			graphics.setColor(new Color(0xd3a467));
			graphics.fillRect(3, 3, 2, 11);
			graphics.drawRect(4, 3, 6, 5);
			graphics.drawLine(6, 8, 12, 14);
		} finally {
			graphics.dispose();
		}
		return image;
	}
}
