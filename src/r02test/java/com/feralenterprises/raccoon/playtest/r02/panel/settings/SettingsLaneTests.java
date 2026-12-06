package com.feralenterprises.raccoon.playtest.r02.panel.settings;

import com.feralenterprises.raccoon.playtest.r02.assembly.R02Composition;
import com.feralenterprises.raccoon.playtest.r02.fixture.Appearance;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureAction;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.panel.capture.CaptureAccess;
import com.feralenterprises.raccoon.playtest.r02.panel.chronicle.ChroniclePanels;
import com.feralenterprises.raccoon.playtest.r02.panel.outfit.CombatCatalog;
import com.feralenterprises.raccoon.playtest.r02.shared.Lane;
import com.feralenterprises.raccoon.playtest.r02.shared.R02Assets;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteRegistration;
import com.feralenterprises.raccoon.ui.asset.ArtKey;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.asset.NativeSprite;
import com.feralenterprises.raccoon.ui.component.Expandable;
import com.feralenterprises.raccoon.ui.component.SegmentedSelector;
import com.feralenterprises.raccoon.ui.shell.RouteRequest;
import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import com.feralenterprises.raccoon.ui.theme.TextScale;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Component;
import java.awt.Container;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.lang.reflect.Constructor;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipFile;
import javax.swing.AbstractButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;

public final class SettingsLaneTests {
	private static int passed;
	private final UiContext ui = new UiContext(new DefaultFontSource(), new AssetProvider() {
		public BufferedImage art(ArtKey key) { return null; }
		public BufferedImage nativeSprite(NativeSprite sprite, Runnable loaded) { return null; }
		public BufferedImage item(int id, int quantity, Runnable loaded) { return null; }
		public String provenance() { return "Lane E headless tests"; }
	});
	private final FixtureDispatcher fixtures = new FixtureDispatcher(TestFixtures.registry(), TestFixtures.clock());
	private final int generation = fixtures.bind();
	private final List<FixtureAction> actions = new ArrayList<>();
	private final R02Composition comp = new R02Composition(ui, fixtures, R02Assets.none(), List.of(
		SettingsPanels.registration(fixtures), CaptureAccess.registration(), new RouteRegistration(RouteId.ACTIVITY, Lane.ADVENTURE.name(), context -> {
			JLabel label = new JLabel(context.appearance().size().name());
			context.onAppearance(a -> label.setText(a.size().name()));
			return label;
		})));

	public static void main(String[] args) throws Exception {
		if (args.length > 1) throw new IllegalArgumentException("Optional argument: verified Lane Inputs ZIP");
		if (args.length == 1) verifyInputs(Path.of(args[0]));
		runHeadless();
	}

	private static void verifyInputs(Path input) throws Exception {
		byte[] digest = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(input));
		check("exact Lane Inputs archive", new java.math.BigInteger(1, digest).toString(16)
			.equals("1f6a821d37705b7c7acdca9d598c2c5e7f74f7462536c9bf0f9039086545cece"));
		try (ZipFile zip = new ZipFile(input.toFile())) {
			check("frozen Settings input included", zip.getEntry("R02-Lane-Inputs/E/settings.json").getSize() > 0);
		}
	}

	public static void runHeadless() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			SettingsLaneTests t = new SettingsLaneTests();
			try { t.run(); } finally { t.comp.dispose(); }
		});
		SwingUtilities.invokeAndWait(SettingsLaneTests::chronicleCaptureLink);
		System.out.println("SettingsLaneTests: " + passed + " passed, 0 failed");
	}

	private void run() {
		FixtureSnapshot a = TestFixtures.demoA(generation, 1);
		fixtures.setActionHandler(action -> {
			actions.add(action);
			if (action.kind() == FixtureAction.Kind.RESET_OBSERVATIONS)
				fixtures.publish(FixtureSnapshot.builder(a.scope()).generation(generation).revision(2).build());
		});
		comp.start(a);
		check("Account Capture is absent from the sidebar", comp.shell().rail().button(RouteId.CAPTURE.id()) == null);
		comp.shell().rail().button(RouteId.ACTIVITY.id()).doClick(0);
		JLabel observer = (JLabel) page();
		comp.shell().header().settings().doClick(0);
		check("real header opens Settings", route(RouteId.SETTINGS));
		check("Interface has no Tools shortcut", find(page(), "settings-tools") == null);
		comp.shell().header().back().doClick(0);
		check("Settings Back returns to the originating panel", route(RouteId.ACTIVITY));
		comp.shell().header().settings().doClick(0);
		check("frozen tabs and default controls", get("settings-interface", AbstractButton.class).isSelected()
			&& pick("size").getSelectedItem() == Appearance.Size.DEFAULT && pick("surface").getSelectedItem().equals("Stone"));
		check("frozen appearance option counts", pick("size").getItemCount() == 4 && pick("accent").getItemCount() == 4
			&& pick("weight").getItemCount() == 2 && pick("surface").getItemCount() == 2);
		comp.navigator().navigate(RouteId.CAPTURE.id());
		check("Account Capture remains reachable by its route", route(RouteId.CAPTURE));
		comp.shell().header().back().doClick(0);
		check("Back returns Settings", route(RouteId.SETTINGS));
		pick("size").setSelectedItem(Appearance.Size.LARGE);
		pick("accent").setSelectedItem(Appearance.Accent.VERDIGRIS);
		pick("weight").setSelectedItem(Appearance.Weight.BOLD);
		Appearance custom = new Appearance(Appearance.Size.LARGE, Appearance.Accent.VERDIGRIS,
			Appearance.Weight.BOLD, Appearance.Surface.STONE);
		check("all supported choices publish through the shared model", fixtures.appearance().equals(custom));
		check("size repaints shared UI and open subscribers", ui.textScale() == TextScale.LARGE && observer.getText().equals("LARGE"));
		check("appearance changes leave observations untouched", fixtures.current() == a && actions.isEmpty());
		pick("size").setSelectedItem(Appearance.Size.COMPACT);
		check("Compact is applied through the shared model", fixtures.appearance().equals(custom.withSize(Appearance.Size.COMPACT))
			&& ui.textScale() == TextScale.COMPACT);
		pick("size").setSelectedItem(Appearance.Size.EXTRA_LARGE);
		check("Extra Large is applied through the shared model", fixtures.appearance().equals(custom.withSize(Appearance.Size.EXTRA_LARGE))
			&& ui.textScale() == TextScale.EXTRA_LARGE);
		pick("size").setSelectedItem(Appearance.Size.LARGE);
		pick("surface").setSelectedItem("Bronze");
		check("Bronze cannot silently map to Timber", pick("surface").getSelectedItem().equals("Stone")
			&& fixtures.appearance().surface() == Appearance.Surface.STONE);
		fixtures.setAppearance(custom.withSurface(Appearance.Surface.CANVAS));
		check("external surface observation is reflected", pick("surface").getSelectedItem().equals("Canvas"));
		pick("surface").setSelectedItem("Stone");
		check("Stone restores accepted default surface", fixtures.appearance().equals(custom));
		click("settings-tracking");
		Expandable details = get("settings-best-in-bank", Expandable.class);
		check("native options start collapsed", !details.expanded());
		details.setExpanded(true);
		check("combat guidance remains available without an Outfitter shortcut", details.expanded()
			&& find(page(), "settings-best-in-bank-objective-note") != null && find(page(), "settings-outfit") == null);
		for (RouteId target : List.of(RouteId.CAPTURE, RouteId.BANK)) {
			click("settings-" + target.id());
			check("settings opens " + target, route(target));
			if (target == RouteId.CAPTURE) {
				check("Account Capture mounts its coverage and observations", find(page(), "capture-count") != null
					&& find(page(), "capture-rows") != null);
			}
			comp.shell().header().back().doClick(0);
			check("Back preserves Combat & Tracking from " + target, route(RouteId.SETTINGS)
				&& get("settings-tracking", AbstractButton.class).isSelected() && details.expanded());
		}
		click("settings-reset-preferences");
		check("confirmation is a local view with Cancel", get("settings-cancel", AbstractButton.class).isEnabled()
			&& fixtures.appearance().equals(custom));
		click("settings-cancel");
		check("cancel writes nothing", fixtures.appearance().equals(custom) && actions.isEmpty() && fixtures.current() == a);
		click("settings-reset-observations");
		comp.shell().header().back().doClick(0);
		check("header Back cancels without consuming route history", route(RouteId.SETTINGS) && actions.isEmpty());
		click("settings-reset-observations");
		click("settings-confirm");
		check("confirm publishes only the typed observation reset", actions.size() == 1
			&& actions.get(0).kind() == FixtureAction.Kind.RESET_OBSERVATIONS && fixtures.current().revision() == 2);
		check("observation reset preserves preferences and the same-scope tab", fixtures.appearance().equals(custom)
			&& get("settings-tracking", AbstractButton.class).isSelected());
		FixtureSnapshot reset = fixtures.current();
		click("settings-reset-preferences");
		click("settings-confirm");
		check("preference reset leaves observation snapshot and action count untouched", fixtures.current() == reset
			&& actions.size() == 1 && fixtures.appearance().equals(Appearance.DEFAULTS) && ui.textScale() == TextScale.DEFAULT);
		check("preference reset returns Interface", get("settings-interface", AbstractButton.class).isSelected());

		for (int width : new int[]{200, 225, 263, 280}) for (Appearance.Size size : Appearance.Size.values()) {
			fixtures.setAppearance(Appearance.DEFAULTS.withSize(size));
			click("settings-interface");
			audit(width, "Interface " + size);
			click("settings-tracking");
			audit(width, "Tracking " + size);
			click("settings-reset-observations");
			audit(width, "Confirmation " + size);
			click("settings-cancel");
		}
		fixtures.setAppearance(custom);
		click("settings-reset-observations");
		AbstractButton retiredConfirm = get("settings-confirm", AbstractButton.class);
		JComponent retired = page();
		check("B accepted by the shared dispatcher", fixtures.publish(TestFixtures.demoB(generation, 1)));
		check("scope change clears old history and returns Home", route(RouteId.HOME) && comp.openPageSubscriptions() == 0);
		retiredConfirm.doClick(0);
		check("retired A confirmation cannot mutate B", actions.size() == 1 && fixtures.current().scope().equals(TestFixtures.demoB(generation, 1).scope()));
		comp.shell().header().settings().doClick(0);
		check("B uses new page and shared preferences", page() != retired && get("settings-interface", AbstractButton.class).isSelected()
			&& pick("size").getSelectedItem() == Appearance.Size.LARGE);
		check("logout retires page subscriptions", fixtures.publish(TestFixtures.signedOut(generation, 2))
			&& route(RouteId.HOME) && comp.openPageSubscriptions() == 0);
	}

	/**
	 * UI-A03 with Boss Chronicle #60: Account Capture is off the rail, so Chronicle's Collection Log link must still mount
	 * the real Capture page with its Collection Log sync control, return with Back, and retire with the account.
	 */
	private static void chronicleCaptureLink() {
		UiContext ui = new UiContext(new DefaultFontSource(), new AssetProvider() {
			public BufferedImage art(ArtKey key) { return null; }
			public BufferedImage nativeSprite(NativeSprite sprite, Runnable loaded) { return null; }
			public BufferedImage item(int id, int quantity, Runnable loaded) { return null; }
			public String provenance() { return "Lane E Chronicle link test"; }
		});
		FixtureDispatcher fixtures = new FixtureDispatcher(TestFixtures.registry(), TestFixtures.clock());
		R02Composition comp = new R02Composition(ui, fixtures, R02Assets.none(), List.of(SettingsPanels.registration(fixtures),
			CaptureAccess.registration(), ChroniclePanels.registration(syntheticCatalog())));
		try {
			int generation = fixtures.bind();
			AccountScope a = AccountScope.of("live-aaaaaaaaaaaa", 1), b = AccountScope.of("live-bbbbbbbbbbbb", 2);
			comp.start(FixtureSnapshot.builder(a).generation(generation).revision(1).build());
			check("Chronicle link: Capture has no rail button", comp.shell().rail().button(RouteId.CAPTURE.id()) == null);
			comp.navigator().navigate(RouteRequest.of(RouteId.CHRONICLE.id(), RouteRequest.Param.ENCOUNTER, "vorkath"));
			JComponent chronicle = comp.shell().currentHost().content();
			((SegmentedSelector) find(chronicle, "chronicle-tabs")).setSelected(1);
			AbstractButton link = (AbstractButton) find(chronicle, "chronicle-account-capture");
			check("Chronicle Collection Log offers Account Capture when page evidence is missing", link != null);
			link.doClick(0);
			JComponent capture = comp.shell().currentHost().content();
			check("Chronicle Account Capture opens the Capture route", RouteId.CAPTURE.id().equals(comp.navigator().current()));
			check("Capture mounts coverage, observations and the Collection Log sync control", find(capture, "capture-count") != null
				&& find(capture, "capture-rows") != null && find(capture, "capture-collection-sync") != null);
			((AbstractButton) find(capture, "capture-collection-sync")).doClick(0);
			Component status = find(capture, "capture-collection-status");
			check("sync without account intelligence reports unavailable, never pending", status != null
				&& String.valueOf(((JComponent) status).getAccessibleContext().getAccessibleName()).contains("unavailable"));
			comp.shell().header().back().doClick(0);
			check("Back from Capture returns to Chronicle", RouteId.CHRONICLE.id().equals(comp.navigator().current()));
			comp.shell().header().settings().doClick(0);
			((AbstractButton) find(comp.shell().currentHost().content(), "settings-tracking")).doClick(0);
			((AbstractButton) find(comp.shell().currentHost().content(), "settings-capture")).doClick(0);
			check("Settings reaches the same Capture page with sync", RouteId.CAPTURE.id().equals(comp.navigator().current())
				&& find(comp.shell().currentHost().content(), "capture-collection-sync") != null);
			JComponent retired = comp.shell().currentHost().content();
			check("account switch accepted", fixtures.publish(FixtureSnapshot.builder(b).generation(generation).revision(1).build()));
			check("account switch retires Capture and returns Home", RouteId.HOME.id().equals(comp.navigator().current())
				&& comp.openPageSubscriptions() == 0);
			comp.navigator().navigate(RouteRequest.of(RouteId.CHRONICLE.id(), RouteRequest.Param.ENCOUNTER, "vorkath"));
			((SegmentedSelector) find(comp.shell().currentHost().content(), "chronicle-tabs")).setSelected(1);
			((AbstractButton) find(comp.shell().currentHost().content(), "chronicle-account-capture")).doClick(0);
			JComponent fresh = comp.shell().currentHost().content();
			check("B reaches a new Capture page without A's sync status", fresh != retired && RouteId.CAPTURE.id().equals(comp.navigator().current())
				&& find(fresh, "capture-collection-status") != null
				&& !String.valueOf(((JComponent) find(fresh, "capture-collection-status")).getAccessibleContext().getAccessibleName()).contains("unavailable"));
		} finally {
			comp.dispose();
		}
		check("disposal retires every page subscription", comp.openPageSubscriptions() == 0);
	}

	/** The minimum Boss Chronicle catalog (as WildernessParityTests builds it): Vorkath, no Collection Log page observed. */
	private static CombatCatalog syntheticCatalog() {
		try {
			Constructor<CombatCatalog.Encounter> row = CombatCatalog.Encounter.class.getDeclaredConstructor(Map.class, Map.class, List.class);
			row.setAccessible(true);
			Map<String, CombatCatalog.Encounter> entries = new LinkedHashMap<>();
			entries.put("vorkath", row.newInstance(Map.of("key", "vorkath", "name", "Vorkath", "group", "Regular", "kitStyle", "ranged", "kits", Map.of()),
				Map.of("strategyReference", Map.of()), List.of("Unrated")));
			// FrozenCombatArt is package-private to the Outfitter lane: reached by name, its NONE value unchanged.
			Class<?> art = Class.forName("com.feralenterprises.raccoon.playtest.r02.panel.outfit.FrozenCombatArt");
			java.lang.reflect.Field none = art.getDeclaredField("NONE");
			none.setAccessible(true);
			Constructor<CombatCatalog> constructor = CombatCatalog.class.getDeclaredConstructor(Map.class, Map.class, art);
			constructor.setAccessible(true);
			return constructor.newInstance(entries, Map.of(), none.get(null));
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("synthetic Chronicle catalog", e);
		}
	}

	private boolean route(RouteId route) { return route.id().equals(comp.navigator().current()); }
	private JComponent page() { return comp.shell().currentHost().content(); }
	private JComboBox<?> pick(String id) { return get("settings-" + id, JComboBox.class); }
	private void click(String id) { get(id, AbstractButton.class).doClick(0); }
	private <T extends Component> T get(String id, Class<T> type) {
		Component hit = find(page(), id);
		if (hit == null) throw new AssertionError("Missing visible " + id);
		return type.cast(hit);
	}

	private static Component find(Container root, String id) {
		for (Component c : root.getComponents()) {
			if (!c.isVisible()) continue;
			if (id.equals(c.getName())) return c;
			if (c instanceof Container) {
				Component hit = find((Container) c, id);
				if (hit != null) return hit;
			}
		}
		return null;
	}

	private void audit(int width, String state) {
		comp.shell().setContentWidth(width);
		comp.shell().setSize(comp.shell().getPreferredSize().width, 900);
		List<String> clipped = new ArrayList<>();
		for (int i = 0; i < 3; i++) layout(comp.shell());
		measure(page(), clipped);
		check(state + " at " + width + ": " + clipped, clipped.isEmpty());
	}

	private static void layout(Container parent) {
		parent.doLayout();
		for (Component child : parent.getComponents()) if (child.isVisible() && child instanceof Container) layout((Container) child);
	}

	private static void measure(Container parent, List<String> clipped) {
		for (Component child : parent.getComponents()) {
			if (!child.isVisible()) continue;
			if (child instanceof HeightForWidth && (child.getWidth() <= 0
				|| child.getHeight() < ((HeightForWidth) child).heightForWidth(child.getWidth()))) clipped.add(child.getName());
			if (child instanceof Container) measure((Container) child, clipped);
		}
	}

	private static void check(String name, boolean value) {
		if (!value) throw new AssertionError(name);
		passed++;
	}
}
