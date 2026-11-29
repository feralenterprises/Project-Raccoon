package com.feralenterprises.raccoon.playtest.r02.panel.settings;

import com.feralenterprises.raccoon.playtest.r02.assembly.R02Composition;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureAction;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures;
import com.feralenterprises.raccoon.playtest.r02.shared.R02Assets;
import com.feralenterprises.raccoon.ui.asset.ArtKey;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.asset.NativeSprite;
import com.feralenterprises.raccoon.ui.component.TextBlock;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Component;
import java.awt.Container;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;

/** P0-01 test access: the real Settings page, assembled headless (no lane inputs), for a given scope. */
public final class SettingsAccess {
	private SettingsAccess() { }

	/** What the page showed and did. */
	public static final class Audit {
		public final List<String> texts = new ArrayList<>();
		public boolean resetObservationsOffered;
		public String resetPreferencesLabel, confirmHeading, notice;
		public final List<FixtureAction.Kind> dispatched = new ArrayList<>();
		public boolean snapshotUnchanged;
	}

	/**
	 * Opens Settings on {@code snapshot} (built for the generation it is given), reads every text on both tabs, then
	 * resets preferences through the confirmation and, if offered, resets observations.
	 */
	public static Audit audit(IntFunction<FixtureSnapshot> snapshot) throws Exception {
		Audit a = new Audit();
		SwingUtilities.invokeAndWait(() -> {
			UiContext ui = new UiContext(new DefaultFontSource(), new AssetProvider() {
				public BufferedImage art(ArtKey key) { return null; }
				public BufferedImage nativeSprite(NativeSprite sprite, Runnable loaded) { return null; }
				public BufferedImage item(int id, int quantity, Runnable loaded) { return null; }
				public String provenance() { return "P0 settings audit"; }
			});
			FixtureDispatcher fixtures = new FixtureDispatcher(TestFixtures.registry(), TestFixtures.clock());
			int g = fixtures.bind();
			FixtureSnapshot s = snapshot.apply(g);
			fixtures.setActionHandler(x -> a.dispatched.add(x.kind()));
			R02Composition comp = new R02Composition(ui, fixtures, R02Assets.none(), List.of(SettingsPanels.registration(fixtures)));
			try {
				comp.start(s);
				comp.shell().header().settings().doClick(0);
				for (String tab : new String[] {"settings-interface", "settings-tracking"}) {
					((AbstractButton) find(page(comp), tab, true)).doClick(0);
					collect(page(comp), a.texts);
				}
				a.resetObservationsOffered = find(page(comp), "settings-reset-observations", false) != null;
				AbstractButton prefs = (AbstractButton) find(page(comp), "settings-reset-preferences", true);
				a.resetPreferencesLabel = prefs.getText();
				prefs.doClick(0);
				List<String> confirm = new ArrayList<>();
				collect(page(comp), confirm);
				a.confirmHeading = confirm.isEmpty() ? null : confirm.get(0);
				a.texts.addAll(confirm);
				((AbstractButton) find(page(comp), "settings-confirm", true)).doClick(0);
				Component n = find(page(comp), "settings-appearance-status", false);
				a.notice = n instanceof TextBlock ? ((TextBlock) n).text() : null;
				if (a.resetObservationsOffered) {
					((AbstractButton) find(page(comp), "settings-tracking", true)).doClick(0);
					Component ro = find(page(comp), "settings-reset-observations", true);
					if (ro != null) {
						((AbstractButton) ro).doClick(0);
						Component c = find(page(comp), "settings-confirm", true);
						if (c != null) ((AbstractButton) c).doClick(0);
					}
				}
				a.snapshotUnchanged = fixtures.current() == s;
			} finally {
				comp.dispose();
			}
		});
		return a;
	}

	private static JComponent page(R02Composition comp) { return comp.shell().currentHost().content(); }

	private static void collect(Container root, List<String> out) {
		for (Component c : root.getComponents()) {
			if (!c.isVisible()) continue;
			if (c instanceof TextBlock) out.add(((TextBlock) c).text());
			else if (c instanceof AbstractButton && ((AbstractButton) c).getText() != null) out.add(((AbstractButton) c).getText());
			if (c instanceof Container) collect((Container) c, out);
		}
	}

	private static Component find(Container root, String id, boolean visibleOnly) {
		for (Component c : root.getComponents()) {
			if (visibleOnly && !c.isVisible()) continue;
			if (id.equals(c.getName())) return c;
			if (c instanceof Container) {
				Component hit = find((Container) c, id, visibleOnly);
				if (hit != null) return hit;
			}
		}
		return null;
	}
}
