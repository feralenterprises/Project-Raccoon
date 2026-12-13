package com.feralenterprises.raccoon.production;

import java.util.Map;
import java.util.function.Supplier;
import javax.swing.JComponent;
import javax.swing.JLabel;

final class ProductionRoutes {
	static final String HOME = "home";

	private ProductionRoutes() { }

	static Map<String, Supplier<JComponent>> create() {
		// Add each accepted production panel explicitly here using its existing R02 route ID.
		return Map.of(HOME, () -> new JLabel("Account panels are pending release integration."));
	}
}
