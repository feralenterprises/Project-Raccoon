package com.feralenterprises.raccoon.playtest.r02.panel.outfit;

import com.feralenterprises.raccoon.playtest.r02.assembly.R02Composition;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures;
import com.feralenterprises.raccoon.playtest.r02.panel.chronicle.ChroniclePanels;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.shared.R02Assets;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.component.TextBlock;
import com.feralenterprises.raccoon.ui.shell.RouteRequest;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Component;
import java.awt.Container;
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.JComboBox;
import javax.swing.SwingUtilities;

/** Synthetic catalog rows drive the real routes without relying on private review assets. */
public final class WildernessParityTests {
	private static final List<String> FAILURES = new ArrayList<>();
	private static int checks;

	public static void main(String[] args) throws Exception {
		CombatCatalog catalog = catalog();
		SwingUtilities.invokeAndWait(() -> panels(catalog));
		for (String failure : FAILURES) System.err.println("FAIL " + failure);
		if (!FAILURES.isEmpty()) throw new AssertionError(FAILURES.size() + " of " + checks + " Wilderness parity checks failed");
		System.out.println("WildernessParityTests: " + checks + " passed");
	}

	private static CombatCatalog catalog() throws Exception {
		Constructor<CombatCatalog.Encounter> row = CombatCatalog.Encounter.class.getDeclaredConstructor(Map.class, Map.class, List.class);
		row.setAccessible(true);
		Map<String, CombatCatalog.Encounter> entries = new LinkedHashMap<>();
		for (String[] e : new String[][] {
			{"vorkath", "Vorkath", "Regular"},
			{"king-black-dragon", "King Black Dragon", "Wilderness access"},
			{"artio", "Artio", "Wilderness"}, {"callisto", "Callisto", "Wilderness"},
			{"spindel", "Spindel", "Wilderness"}, {"venenatis", "Venenatis", "Wilderness"},
			{"calvarion", "Calvar’ion", "Wilderness"}, {"vetion", "Vet'ion", "Wilderness"}
		}) {
			entries.put(e[0], row.newInstance(Map.of("key", e[0], "name", e[1], "group", e[2], "kitStyle", "ranged", "kits", Map.of()),
				Map.of("strategyReference", Map.of()), List.of("Unrated")));
		}
		Constructor<CombatCatalog> constructor = CombatCatalog.class.getDeclaredConstructor(Map.class, Map.class, FrozenCombatArt.class);
		constructor.setAccessible(true);
		return constructor.newInstance(entries, Map.of(), FrozenCombatArt.NONE);
	}

	private static void panels(CombatCatalog catalog) {
		Registry registry = new Registry(List.of(), List.of());
		FixtureDispatcher dispatcher = new FixtureDispatcher(registry, TestFixtures.clock());
		UiContext ui = new UiContext(new DefaultFontSource(), new AssetProvider() {
			@Override public java.awt.image.BufferedImage art(com.feralenterprises.raccoon.ui.asset.ArtKey key) { return null; }
			@Override public java.awt.image.BufferedImage nativeSprite(com.feralenterprises.raccoon.ui.asset.NativeSprite key, Runnable ready) { return null; }
			@Override public java.awt.image.BufferedImage item(int id, int quantity, Runnable ready) { return null; }
			@Override public String provenance() { return "Synthetic Wilderness test"; }
		});
		R02Composition composition = new R02Composition(ui, dispatcher, R02Assets.none(),
			List.of(OutfitPanels.registration(catalog), ChroniclePanels.registration(catalog)));
		int[] requests = {0};
		composition.setCombatAdvisor(new CombatAdvisor() {
			@Override public boolean supports(String name, String style) { return true; }
			@Override public void bestInBank(com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot snapshot,
					String name, String style, java.util.function.Consumer<Plan> ready) {
				requests[0]++;
				ready.accept(BestInBankSlotsTests.plan("Unexpected owned plan", ""));
			}
		});
		dispatcher.bind();
		composition.start(BestInBankSlotsTests.live("live-aaaaaaaaaaaa", Map.of(9185, 1L), Map.of(), 70, 1000));
		try {
			for (CombatCatalog.Encounter encounter : catalog.encounters()) {
				boolean wild = !encounter.key.equals("vorkath");
				boolean travel = encounter.key.equals("king-black-dragon");
				composition.navigator().navigate(RouteRequest.of("outfit", RouteRequest.Param.ENCOUNTER, encounter.key));
				Component page = composition.shell();
				String warning = travel ? "outside the Wilderness" : "PvP risk";
				check(encounter.key + " Outfitter warning", contains(page, warning) == wild);
				JComboBox<?> source = (JComboBox<?>) find(page, "outfit-source");
				source.setSelectedIndex(1);
				check(encounter.key + " restricted source has a visible reason", contains(page, "Best in Bank is off") == wild);
				check(encounter.key + " restricted source never calls advisor", requests[0] == 1);
				source.setSelectedIndex(0);
				composition.navigator().navigate(RouteRequest.of("chronicle", RouteRequest.Param.ENCOUNTER, encounter.key));
				check(encounter.key + " Chronicle matches Outfitter warning", contains(page, warning) == wild);
			}
		} finally {
			composition.dispose();
		}
	}

	private static Component find(Component c, String name) {
		if (name.equals(c.getName())) return c;
		if (c instanceof Container) for (Component child : ((Container) c).getComponents()) {
			Component result = find(child, name);
			if (result != null) return result;
		}
		return null;
	}

	private static boolean contains(Component c, String text) {
		if (!c.isVisible()) return false;
		if (c instanceof TextBlock && ((TextBlock) c).text().contains(text)) return true;
		if (c instanceof Container) for (Component child : ((Container) c).getComponents()) if (contains(child, text)) return true;
		return false;
	}

	private static void check(String id, boolean passed) {
		checks++;
		if (!passed) FAILURES.add(id);
	}
}
