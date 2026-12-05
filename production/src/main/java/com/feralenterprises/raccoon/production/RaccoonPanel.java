package com.feralenterprises.raccoon.production;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import net.runelite.client.ui.PluginPanel;

final class RaccoonPanel extends PluginPanel {
	private final Map<String, Supplier<JComponent>> routes;
	private final Set<String> mounted = new HashSet<>();
	private final CardLayout layout = new CardLayout();
	private final JPanel cards = new JPanel(layout);

	RaccoonPanel(Map<String, Supplier<JComponent>> routes) {
		this.routes = Map.copyOf(routes);
		setLayout(new BorderLayout(0, 6));
		add(new JLabel("Project Raccoon"), BorderLayout.NORTH);
		add(cards, BorderLayout.CENTER);
		showRoute(ProductionRoutes.HOME);
	}

	/** Use a registered route ID from the accepted navigation UI on the EDT. */
	boolean showRoute(String id) {
		Supplier<JComponent> route = id == null ? null : routes.get(id);
		if (route == null) return false;
		if (!mounted.contains(id)) {
			cards.add(route.get(), id);
			mounted.add(id);
		}
		layout.show(cards, id);
		return true;
	}
}
