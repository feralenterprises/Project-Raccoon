package com.feralenterprises.raccoon.playtest.host.test;

import com.feralenterprises.raccoon.playtest.r02.assembly.R02Composition;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Appearance;
import com.feralenterprises.raccoon.playtest.r02.fixture.CaptureState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureClock;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.panel.settings.SettingsPanels;
import com.feralenterprises.raccoon.playtest.r02.shared.BankPlacement;
import com.feralenterprises.raccoon.playtest.r02.shared.R02Assets;
import com.feralenterprises.raccoon.ui.asset.ArtKey;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.asset.NativeSprite;
import com.feralenterprises.raccoon.ui.component.TextBlock;
import com.feralenterprises.raccoon.ui.shell.RaccoonShell.NavigationMode;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import java.awt.Component;
import java.awt.Container;
import java.awt.image.BufferedImage;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import javax.swing.AbstractButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JSlider;
import javax.swing.SwingUtilities;

final class SettingsConsolidationTests {
	private SettingsConsolidationTests() { }

	static void run(BiConsumer<String, Boolean> check) throws Exception {
		SwingUtilities.invokeAndWait(() -> exercise(check));
	}

	private static void exercise(BiConsumer<String, Boolean> check) {
		Instant observed = Instant.parse("2026-12-04T19:10:00Z");
		FixtureDispatcher fixtures = new FixtureDispatcher(new Registry(List.of(), List.of()), new FixtureClock(observed));
		UiContext ui = new UiContext(new DefaultFontSource(), new AssetProvider() {
			@Override public BufferedImage art(ArtKey key) { return null; }
			@Override public BufferedImage nativeSprite(NativeSprite sprite, Runnable loaded) { return null; }
			@Override public BufferedImage item(int id, int quantity, Runnable loaded) { return null; }
			@Override public String provenance() { return "Native Settings test"; }
		});
		R02Composition composition = new R02Composition(ui, fixtures, R02Assets.none(),
			List.of(SettingsPanels.registration(fixtures)), true);
		final class Bank implements BankPlacement {
			private Preference preference = Preference.AUTO;
			@Override public Preference preference() { return preference; }
			@Override public boolean setPreference(Preference value) { preference = value; return true; }
			@Override public Status effective() { return new Status(Effective.HEADER, Effective.RAIL); }
		}
		Bank bank = new Bank();
		composition.setBankPlacement(bank);
		AtomicInteger saved = new AtomicInteger(263);
		composition.shell().bindSidebarWidth(null, value -> { saved.set(value); return true; });
		AtomicReference<NavigationMode> savedMode = new AtomicReference<>();
		composition.shell().bindNavigationMode(null, mode -> { savedMode.set(mode); return true; });
		try {
			composition.suspend();
			composition.shell().header().settings().doClick(0);
			JComponent page = composition.shell().currentHost().content();
			JSlider slider = (JSlider) find(page, "settings-width");
			check.accept("native Settings stays accessible before a live account publishes", slider != null && slider.isEnabled());
			check.accept("native Settings has one width setting", slider.getValue() == 263);
			slider.setValue(312);
			check.accept("Settings width writes the native width preference", saved.get() == 312 && composition.shell().contentWidth() == 274);
			composition.shell().resizeSidebar(327);
			check.accept("native width changes update the Settings slider", slider.getValue() == 327);
			((AbstractButton) find(page, "settings-reset-width")).doClick(0);
			check.accept("width reset uses the same preference", slider.getValue() == 263 && saved.get() == 263);
			composition.shell().bindSidebarWidth("305", value -> false);
			slider.setValue(310);
			check.accept("Settings shows the profile width and rolls back a refused write", slider.getValue() == 305);
			JComboBox<?> navigation = (JComboBox<?>) find(page, "settings-sidebar-navigation");
			navigation.setSelectedItem(NavigationMode.DROPDOWN_ONLY);
			composition.shell().setSize(305, 480);
			composition.shell().doLayout();
			check.accept("Settings saves dropdown-only and expands the content across the old rail",
				savedMode.get() == NavigationMode.DROPDOWN_ONLY && composition.shell().header().menu().isVisible()
					&& composition.shell().geometry().contentWidth == 305 && slider.getValue() == 305);
			composition.shell().bindNavigationMode(NavigationMode.DROPDOWN_ONLY.name(), mode -> false);
			navigation.setSelectedItem(NavigationMode.ICON_RAIL);
			check.accept("Settings rolls back a refused navigation preference",
				navigation.getSelectedItem() == NavigationMode.DROPDOWN_ONLY);
			JComboBox<?> destination = (JComboBox<?>) find(page, "settings-order-destination");
			JComboBox<?> position = (JComboBox<?>) find(page, "settings-order-position");
			destination.setSelectedItem("xpstash");
			position.setSelectedItem(1);
			((AbstractButton) find(page, "settings-move-destination")).doClick(0);
			check.accept("Settings can move a page directly to the first position while the rail is hidden",
				composition.shell().rail().orderedIds().get(0).equals("xpstash") && destination.getItemAt(0).equals("xpstash")
					&& position.getSelectedItem().equals(1));
			((AbstractButton) find(page, "settings-reset-order")).doClick(0);
			check.accept("Settings restores default page order and retains the selected page",
				destination.getItemAt(0).equals("home") && destination.getSelectedItem().equals("xpstash")
					&& position.getSelectedItem().equals(12)); // PVP-001: twelve rail pages
			((JComboBox<?>) find(page, "settings-bank-placement")).setSelectedItem(BankPlacement.Preference.HEADER);
			check.accept("bank Settings writes the shared placement preference", bank.preference() == BankPlacement.Preference.HEADER);
			check.accept("appearance starts at the current default",
				((JComboBox<?>) find(page, "settings-size")).getSelectedItem() == Appearance.Size.DEFAULT);
			((JComboBox<?>) find(page, "settings-size")).setSelectedItem(Appearance.Size.LARGE);
			check.accept("native appearance updates the shared typography", fixtures.appearance().size() == Appearance.Size.LARGE);
			((AbstractButton) find(page, "settings-reset-appearance")).doClick(0);
			check.accept("appearance reset leaves bank placement intact", fixtures.appearance().size() == Appearance.Size.DEFAULT
				&& bank.preference() == BankPlacement.Preference.HEADER);

			FixtureSnapshot first = FixtureSnapshot.builder(AccountScope.of("live-account-a", 1))
				.generation(fixtures.bind()).revision(1)
				.capture("skills", Evidence.verified(CaptureState.VERIFIED, observed, "Game observation")).build();
			composition.start(first);
			composition.shell().header().settings().doClick(0);
			TextBlock skill = (TextBlock) find(page, "settings-evidence-skills");
			check.accept("native Settings formats a verified capture from the current account", skill.text().contains("Verified")
				&& skill.text().contains("2026"));
			composition.accountUnavailable(com.feralenterprises.raccoon.ui.component.StateNotice.Presence.SIGNED_OUT, 3);
			check.accept("suspending account data clears Settings evidence immediately", skill.text().isEmpty());
			FixtureSnapshot next = FixtureSnapshot.builder(AccountScope.of("live-account-b", 2))
				.generation(fixtures.bind()).revision(1).build();
			composition.start(next);
			composition.shell().header().settings().doClick(0);
			check.accept("another account sees only its own evidence", skill.text().equals("Skills · No capture yet"));
			((JComboBox<?>) find(page, "settings-size")).setSelectedItem(Appearance.Size.LARGE);
			check.accept("native appearance still updates after switching accounts", fixtures.appearance().size() == Appearance.Size.LARGE);
			((AbstractButton) find(page, "settings-capture")).doClick(0);
			check.accept("native Settings opens Capture for the new account", composition.navigator().current().equals(RouteId.CAPTURE.id()));
			check.accept("Bank Memory shortcut was removed", find(page, "settings-bank") == null);
		} finally {
			composition.dispose();
		}
	}

	private static Component find(Container root, String name) {
		for (Component child : root.getComponents()) {
			if (name.equals(child.getName())) return child;
			if (child instanceof Container) {
				Component match = find((Container) child, name);
				if (match != null) return match;
			}
		}
		return null;
	}
}
