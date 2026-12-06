package com.feralenterprises.raccoon.playtest.r02.host;

import com.feralenterprises.raccoon.playtest.r02.assembly.R02Composition;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Appearance;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureClock;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.panel.home.AdventureUi;
import com.feralenterprises.raccoon.playtest.r02.panel.settings.SettingsPanels;
import com.feralenterprises.raccoon.playtest.r02.shared.Lane;
import com.feralenterprises.raccoon.playtest.r02.shared.R02Assets;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteRegistration;
import com.feralenterprises.raccoon.ui.component.RDropdown;
import com.feralenterprises.raccoon.ui.r02.R02Look;
import com.feralenterprises.raccoon.ui.r02.R02Skin;
import com.feralenterprises.raccoon.ui.r02.art.ArtCache;
import com.feralenterprises.raccoon.ui.r02.art.ArtIndex;
import com.feralenterprises.raccoon.ui.r02.env.AmbientClock;
import com.feralenterprises.raccoon.ui.r02.env.EnvironmentCatalog;
import com.feralenterprises.raccoon.ui.r02.env.RouteBackdrops;
import com.feralenterprises.raccoon.ui.r02.type.R02FontSource;
import com.feralenterprises.raccoon.ui.r02.type.R02Type;
import com.feralenterprises.raccoon.ui.r02.type.TextSize;
import com.feralenterprises.raccoon.ui.r02.type.TypeRole;
import com.feralenterprises.raccoon.ui.shell.RouteRequest;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import com.feralenterprises.raccoon.ui.theme.FontRole;
import com.feralenterprises.raccoon.ui.theme.TextScale;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Component;
import java.awt.Container;
import java.awt.Font;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

/** Public-input restart regression. Fresh JVMs use the same persisted profile values and mount independent shells. */
public final class TypographyPreferencesTests {
	private TypographyPreferencesTests() { }

	public static void run(Path work, BiConsumer<String, Boolean> check) throws Exception {
		Path profile = work.resolve("typography.properties");
		for (String phase : List.of("select", "restart", "compact", "extra")) {
			String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
			Process process = new ProcessBuilder(java, "-Djava.awt.headless=true", "-cp", System.getProperty("java.class.path"),
				TypographyPreferencesTests.class.getName(), phase, profile.toString()).inheritIO().start();
			boolean exited = process.waitFor(30, TimeUnit.SECONDS);
			if (!exited) process.destroyForcibly();
			check.accept("typography: " + phase + " JVM passed", exited && process.exitValue() == 0);
		}
	}

	public static void main(String[] args) throws Exception {
		boolean select = "select".equals(args[0]);
		Path profile = Path.of(args[1]);
		Properties disk = new Properties();
		if (select) {
			disk.setProperty("accentColor", "SAPPHIRE");
			disk.setProperty("fontSize", "unknown-size");
			disk.setProperty("textWeight", " regular ");
		} else {
			try (var in = Files.newInputStream(profile)) { disk.load(in); }
		}
		List<String> writes = new ArrayList<>();
		var preferences = new TypographyPreferences(disk::getProperty, (key, value) -> {
			writes.add(key);
			disk.setProperty(key, value);
		});
		String phase = args[0];
		SwingUtilities.invokeAndWait(() -> exercise(preferences, writes, phase));
		require("unrelated profile settings retained", "SAPPHIRE".equals(disk.getProperty("accentColor")));
		if (!"extra".equals(phase)) {
			try (var out = Files.newOutputStream(profile)) { disk.store(out, "Test profile"); }
		}
	}

	private static void exercise(TypographyPreferences preferences, List<String> writes, String phase) {
		boolean select = "select".equals(phase);
		Appearance.Size expected = select ? Appearance.Size.DEFAULT : "compact".equals(phase) ? Appearance.Size.COMPACT
			: "extra".equals(phase) ? Appearance.Size.EXTRA_LARGE : Appearance.Size.LARGE;
		int bodySize = TextScale.valueOf(expected.name()).r02Size().scaled(12);
		FixtureDispatcher fixtures = new FixtureDispatcher(new Registry(List.of(), List.of()), new FixtureClock(Instant.EPOCH));
		preferences.bind(fixtures);
		UiContext ui = approvedUi();
		R02Type type = ui.look().skin.type;

		List<Font> mounted = new ArrayList<>();
		List<RouteRegistration> routes = new ArrayList<>();
		for (RouteId route : RouteId.values()) {
			if (route == RouteId.SETTINGS) routes.add(SettingsPanels.registration(fixtures));
			else routes.add(new RouteRegistration(route, Lane.owning(route).name(), context -> {
				mounted.add(AdventureUi.Style.NOTE.font(context.ui()));
				return new JPanel();
			}));
		}
		R02Composition composition = new R02Composition(ui, fixtures, R02Assets.none(), routes);
		try {
			int generation = fixtures.bind();
			composition.start(FixtureSnapshot.builder(AccountScope.of("live-a01", 1)).generation(generation).revision(1).build());
			require("Home mounts with the saved font immediately", mounted.get(0).isBold() == !select
				&& mounted.get(0).getSize() == bodySize);
			navigate(composition, RouteId.SETTINGS);
			RDropdown<?> size = find(composition.shell(), "settings-size");
			RDropdown<?> weight = find(composition.shell(), "settings-weight");
			if (expected == Appearance.Size.COMPACT || expected == Appearance.Size.EXTRA_LARGE) {
				require("additional preset restored and applied before selection", size.getSelectedItem() == expected
					&& size.getFont().isBold() && size.getFont().getSize() == bodySize
					&& weight.getSelectedItem() == Appearance.Weight.BOLD && writes.isEmpty());
				if (expected == Appearance.Size.COMPACT) {
					size.setSelectedItem(Appearance.Size.EXTRA_LARGE);
					require("Extra Large selected, applied and persisted", size.getSelectedItem() == Appearance.Size.EXTRA_LARGE
						&& ui.font(FontRole.BODY).getSize() == 15 && writes.equals(List.of("fontSize")));
				}
				return;
			}
			if (select) {
				require("unknown stored size and valid regular weight resolve independently",
					size.getSelectedItem() == Appearance.Size.DEFAULT && weight.getSelectedItem() == Appearance.Weight.REGULAR);
				size.setSelectedItem(Appearance.Size.LARGE);
				require("Large alone changes size and persists only size", writes.equals(List.of("fontSize"))
					&& ui.font(FontRole.BODY).getSize() == 13 && !ui.font(FontRole.BODY).isBold());
				weight.setSelectedItem(Appearance.Weight.BOLD);
				require("Bold persists independently without changing size", writes.equals(List.of("fontSize", "textWeight")));
			}
			require("Settings dropdowns select and render Large + Bold", size.getSelectedItem() == Appearance.Size.LARGE
				&& weight.getSelectedItem() == Appearance.Weight.BOLD && size.getFont().isBold() && size.getFont().getSize() == 13);
			require("direct R02 typography and shared context agree", type.size() == TextSize.LARGE
				&& type.font(TypeRole.LABEL).isBold() && type.font(TypeRole.LABEL).getSize() == 13
				&& ui.font(FontRole.BODY).isBold() && ui.font(FontRole.BODY).getSize() == 13
				&& AdventureUi.Style.SMALL.font(ui).isBold());
			require("fixed emphasis and sizing still follow the approved roles", type.font(TypeRole.PANEL_TITLE).isBold()
				&& type.font(TypeRole.PANEL_TITLE).getSize() == TypeRole.PANEL_TITLE.size);
			mounted.clear();
			for (RouteId route : RouteId.values()) if (route != RouteId.SETTINGS) navigate(composition, route);
			require("every route inherits Large + Bold", !mounted.isEmpty()
				&& mounted.stream().allMatch(font -> font.isBold() && font.getSize() == 13));
			navigate(composition, RouteId.SETTINGS);
			require("navigation back to Settings keeps both selections",
				find(composition.shell(), "settings-size").getSelectedItem() == Appearance.Size.LARGE
				&& find(composition.shell(), "settings-weight").getSelectedItem() == Appearance.Weight.BOLD);
			fixtures.setAppearance(fixtures.appearance().withAccent(Appearance.Accent.CRIMSON));
			require("unrelated preferences are not written, and restart never rewrites storage",
				select ? writes.equals(List.of("fontSize", "textWeight")) : writes.isEmpty());

			UiContext fallback = new UiContext(new DefaultFontSource(), ui.assets());
			fallback.setTypography(TextScale.LARGE, true);
			require("unskinned fallback also applies Large + Bold", fallback.font(FontRole.BODY).isBold()
				&& fallback.textScale() == TextScale.LARGE);
			if (!select) {
				find(composition.shell(), "settings-size").setSelectedItem(Appearance.Size.COMPACT);
				require("Compact selected, applied and persisted",
					fixtures.appearance().size() == Appearance.Size.COMPACT && ui.font(FontRole.BODY).getSize() == 10
					&& writes.equals(List.of("fontSize")));
			}
		} finally {
			composition.dispose();
			fixtures.retire();
		}
	}

	static UiContext approvedUi() {
		R02Type type = new R02Type();
		UiContext ui = new UiContext(new R02FontSource(type), new HostAssets(R02Assets.none(), null));
		ArtIndex index = ArtIndex.parse("{\"schema\":\"raccoon-art-index/1\",\"entries\":[]}");
		R02Skin skin = new R02Skin(new ArtCache(index, name -> null, Runnable::run, 1, true), type,
			EnvironmentCatalog.parse("{\"outfitter_by_boss\":{},\"activity_by_state\":{}}"),
			RouteBackdrops.parse("{\"$schema\":\"raccoon-route-backgrounds/1\",\"routes\":{}}"), new AmbientClock());
		ui.setLook(new R02Look(skin, Map.of()));

		return ui;
	}

	private static void navigate(R02Composition composition, RouteId route) {
		composition.navigator().navigate(RouteRequest.of(route.id()));
	}

	private static RDropdown<?> find(Component component, String name) {
		if (name.equals(component.getName())) return (RDropdown<?>) component;
		if (component instanceof Container) for (Component child : ((Container) component).getComponents()) {
			RDropdown<?> found = find(child, name);
			if (found != null) return found;
		}
		return null;
	}

	private static void require(String label, boolean matches) {
		if (!matches) throw new AssertionError(label);
	}
}
