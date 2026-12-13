package com.feralenterprises.raccoon.playtest.r02.runelite;

import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.playtest.r02.host.HostAssets;
import com.feralenterprises.raccoon.playtest.r02.shared.R02Assets;
import com.feralenterprises.raccoon.playtest.r02.shared.R02RailIcons;
import com.feralenterprises.raccoon.ui.r02.R02Look;
import com.feralenterprises.raccoon.ui.r02.R02Skin;
import com.feralenterprises.raccoon.ui.r02.art.ArtCache;
import com.feralenterprises.raccoon.ui.r02.art.ArtIndex;
import com.feralenterprises.raccoon.ui.r02.env.AmbientClock;
import com.feralenterprises.raccoon.ui.r02.env.EnvironmentCatalog;
import com.feralenterprises.raccoon.ui.r02.env.RouteBackdrops;
import com.feralenterprises.raccoon.ui.r02.type.R02Type;
import com.feralenterprises.raccoon.ui.shell.Environment;
import com.feralenterprises.raccoon.ui.shell.PageHost;
import com.feralenterprises.raccoon.ui.shell.Navigator;
import com.feralenterprises.raccoon.ui.shell.RaccoonShell;
import com.feralenterprises.raccoon.ui.shell.RaccoonShell.NavigationMode;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;
import javax.swing.JComponent;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;
import javax.swing.plaf.basic.BasicTabbedPaneUI;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.ConfigProfile;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.ProfileChanged;

/** Sidebar preference regression at the plugin-panel/profile boundary, with test-only config storage. */
public final class SidebarWidthTests {
	private static final String GROUP = "raccoon-r02-appearance";
	private static final String KEY = "sidebarTotalWidth";
	private static final String ORDER = RaccoonShell.SIDEBAR_ORDER_KEY;
	private static final String MODE = RaccoonShell.NAVIGATION_MODE_KEY;

	private SidebarWidthTests() { }

	public static void run(Path work, BiConsumer<String, Boolean> check) throws Exception {
		Path disk = work.resolve("width-profile.properties");
		ProfileConfig config = new ProfileConfig(disk);
		Mounted first = mount(config);
		SwingUtilities.invokeAndWait(() -> {
			first.layout();
			var rail = first.shell.rail().getComponents();
			PageHost page = first.shell.currentHost();
			check.accept("width: 263 = 38 rail + 225 content, all twelve icons visible", first.geometry(263) && first.iconsVisible());
			check.accept("width: navigation rail starts at the top and has no resize handle",
				SwingUtilities.convertPoint(first.shell.railScrollPane(), 0, 0, first.shell).y == 0
					&& Arrays.stream(first.shell.getComponents()).noneMatch(c -> "sidebar-resize".equals(c.getName())));

			config.refreshProfileObject();
			check.accept("width: same-profile config sync still allows a width write", first.shell.resizeSidebar(300));
			first.layout();
			check.accept("width: Settings action applies 300 with the same page and twelve icon instances",
				first.geometry(300) && first.iconsVisible() && first.shell.currentHost() == page
					&& page != null && Arrays.equals(rail, first.shell.rail().getComponents()));
			check.accept("width: native action persists the total exactly once", "300".equals(config.getConfiguration(GROUP, KEY)) && config.writes == 1);

			JMenuItem move = (JMenuItem) first.shell.rail().button("xpstash").getComponentPopupMenu().getComponent(0);
			move.doClick(0);
			check.accept("order: rail context menu can save after same-profile config sync",
				first.shell.rail().orderedIds().get(10).equals("xpstash") && config.writes == 2); // PVP-001: second to last of twelve
			check.accept("order: an arbitrary move writes once and keeps all pages", first.shell.rail().moveToPosition("xpstash", 0)
				&& first.shell.rail().orderedIds().get(0).equals("xpstash") && config.writes == 3);
			check.accept("navigation: dropdown-only is saved after config sync", first.shell.setNavigationMode(NavigationMode.DROPDOWN_ONLY)
				&& NavigationMode.DROPDOWN_ONLY.name().equals(config.getConfiguration(GROUP, MODE)) && config.writes == 4);
			first.layout();
			check.accept("navigation: dropdown replaces the rail, reclaims its space and follows the saved order",
				first.dropdownGeometry(300) && first.shell.currentHost() == page
					&& first.shell.buildDestinationMenu().getComponentCount() == 12
					&& ((JMenuItem) first.shell.buildDestinationMenu().getComponent(0)).getText().equals(RouteId.XPSTASH.label()));

			((JMenuItem) first.shell.buildDestinationMenu().getComponent(0)).doClick(0);
			check.accept("navigation: dropdown opens the selected page and Back returns to Home",
				first.shell.navigator().current().equals("xpstash") && first.shell.goBack()
					&& first.shell.currentHost() == page);

			first.tabs.setSelectedComponent(first.other);
			first.layout();
			check.accept("width: another RuneLite tab keeps its own 225 px preference",
				first.other.getWidth() == 225 && first.tabs.getPreferredSize().width == 225 && first.panel.getPreferredSize().width == 300);
			first.tabs.setSelectedComponent(first.panel);
			first.layout();
			config.select(first, 2);
			check.accept("sidebar: a stale binding cannot write to the new profile before rebind",
				!first.shell.resizeSidebar(340) && !first.shell.rail().restoreDefaultOrder()
					&& !first.shell.setNavigationMode(NavigationMode.ICON_RAIL) && config.writes == 4 && first.dropdownGeometry(300));
		});
		SwingUtilities.invokeAndWait(() -> {
			first.layout();
			check.accept("sidebar: another profile starts with the standard width, rail and order",
				first.geometry(263) && first.iconsVisible() && first.shell.rail().orderedIds().get(0).equals("home"));
			first.shell.resizeSidebar(500);
			first.layout();
			check.accept("width: widest supported layout is 350 with all twelve icons", first.geometry(350) && first.iconsVisible());
			check.accept("width: second profile owns its width", "350".equals(config.getConfiguration(GROUP, KEY)) && config.writes == 5);
			config.select(first, 1);
			config.select(first, 2);
			check.accept("sidebar: switching away and back invalidates the old binding even when the profile ID matches",
				!first.shell.resizeSidebar(320) && !first.shell.rail().moveToPosition("xpstash", 0)
					&& !first.shell.setNavigationMode(NavigationMode.DROPDOWN_ONLY) && config.writes == 5);
			config.select(first, 1);
		});
		SwingUtilities.invokeAndWait(() -> {
			first.layout();
			check.accept("sidebar: switching back restores width, dropdown and order without writing",
				first.dropdownGeometry(300) && first.shell.rail().orderedIds().get(0).equals("xpstash") && config.writes == 5);
			first.shell.setNavigationMode(NavigationMode.ICON_RAIL);
			first.layout();
			check.accept("navigation: restoring the rail preserves its order and the selected width",
				first.geometry(300) && first.iconsVisible() && first.shell.rail().orderedIds().get(0).equals("xpstash"));
			first.shell.setNavigationMode(NavigationMode.DROPDOWN_ONLY);
			config.select(first, 2);
		});
		SwingUtilities.invokeAndWait(() -> {
			first.shell.resizeSidebar(200);
			first.layout();
			check.accept("width: narrowing clamps to 263 and retains the rail", first.geometry(263) && first.iconsVisible());
			first.shell.resizeSidebar(303);
			first.layout();
			check.accept("width: second profile persists a distinct width", first.geometry(303) && config.writes == 9);
			first.preferences.onProfileChanged(new ProfileChanged());
			first.stop();
			check.accept("sidebar: shutdown unregisters and fences later edits",
				first.events.registered.isEmpty() && first.shell.isDisposed() && !first.shell.resizeSidebar(329)
					&& !first.shell.setNavigationMode(NavigationMode.DROPDOWN_ONLY) && config.writes == 9);
		});
		SwingUtilities.invokeAndWait(() -> check.accept("sidebar: queued profile callback cannot revive a stopped shell",
			first.shell.isDisposed() && config.writes == 9));

		String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
		Process restarted = new ProcessBuilder(java, "-Djava.awt.headless=true", "-cp", System.getProperty("java.class.path"),
			SidebarWidthTests.class.getName(), disk.toString()).inheritIO().start();
		boolean exited = restarted.waitFor(30, TimeUnit.SECONDS);
		if (!exited) restarted.destroyForcibly();
		check.accept("sidebar: a fresh JVM restores both saved profiles without writing", exited && restarted.exitValue() == 0);
	}

	public static void main(String[] args) throws Exception {
		ProfileConfig config = new ProfileConfig(Path.of(args[0]));
		Mounted restarted = mount(config);
		SwingUtilities.invokeAndWait(() -> {
			restarted.layout();
			if (!restarted.dropdownGeometry(300) || !restarted.shell.rail().orderedIds().get(0).equals("xpstash"))
				throw new AssertionError("Profile A should restore width, dropdown and order");
			config.select(restarted, 2);
		});
		SwingUtilities.invokeAndWait(() -> {
			restarted.layout();
			if (!restarted.geometry(303) || !restarted.shell.rail().orderedIds().get(0).equals("home") || config.writes != 0) throw new AssertionError("Profile B should restore 303 without a write");
			restarted.stop();
		});
	}

	private static Mounted mount(ProfileConfig config) throws Exception {
		Mounted[] result = new Mounted[1];
		SwingUtilities.invokeAndWait(() -> result[0] = new Mounted(config));
		return result[0];
	}

	private static final class Mounted {
		final EventBus events = new EventBus();
		final SidebarWidthProfile preferences;
		final RaccoonShell shell;
		final R02PlaytestPlugin.HostPanel panel = new R02PlaytestPlugin.HostPanel();
		final JPanel other = new JPanel();
		final JTabbedPane tabs = new JTabbedPane();

		Mounted(ProfileConfig config) {
			var destinations = Arrays.stream(RouteId.values()).map(RouteId::destination).collect(Collectors.toList());
			UiContext ui = new UiContext(new DefaultFontSource(), new HostAssets(R02Assets.none(), null));
			ArtIndex empty = ArtIndex.parse("{\"schema\":\"raccoon-art-index/1\",\"entries\":[]}");
			R02Skin skin = new R02Skin(new ArtCache(empty, path -> { throw new IOException("no test art"); }, Runnable::run, 1, true),
				new R02Type(), EnvironmentCatalog.parse("{\"outfitter_by_boss\":{},\"activity_by_state\":{}}"),
				RouteBackdrops.parse("{\"$schema\":\"raccoon-route-backgrounds/1\",\"routes\":{}}"), new AmbientClock());
			ui.setLook(new R02Look(skin, R02RailIcons.byDestination()));
			shell = new RaccoonShell(ui, new Navigator(destinations));
			shell.register("home", Environment.PLAIN, JPanel::new);
			shell.register("xpstash", Environment.PLAIN, JPanel::new);
			Object owner = new Object();
			shell.attachAccountSource(owner, () -> { });
			shell.showAccount(owner, "width-test");
			shell.navigator().navigate("home");
			preferences = new SidebarWidthProfile(config, events);
			preferences.start();
			preferences.mount(shell);
			panel.setLayout(new BorderLayout());
			panel.add(shell, BorderLayout.CENTER);
			other.setPreferredSize(new Dimension(225, 503));
			// RuneLite's variable-size tab UI measures only the selected panel (signature pinned separately).
			tabs.setUI(new BasicTabbedPaneUI() {
				@Override public Dimension getPreferredSize(JComponent component) {
					return tabs.getSelectedComponent().getPreferredSize();
				}
			});
			tabs.addTab("TPT", panel);
			tabs.addTab("Other", other);
		}

		void layout() {
			// Model the pinned client layout: assign the selected tab's preferred width to its host.
			Component selected = tabs.getSelectedComponent();
			selected.setSize(tabs.getPreferredSize().width, 503);
			layoutTree((Container) selected);
		}

		boolean geometry(int total) {
			return panel.getPreferredSize().width == total && shell.getWidth() == total && shell.columnX() == 38
				&& shell.geometry().contentWidth == total - 38 && shell.contentWidth() == total - 38;
		}

		boolean iconsVisible() {
			var viewport = shell.railScrollPane().getViewport();
			Rectangle visible = viewport.getViewRect();
			return shell.rail().buttonCount() == 12 && Arrays.stream(shell.rail().getComponents())
				.allMatch(icon -> icon.isVisible() && icon.getWidth() > 0 && icon.getHeight() > 0 && visible.contains(icon.getBounds()));
		}

		boolean dropdownGeometry(int total) {
			return panel.getPreferredSize().width == total && shell.getWidth() == total && !shell.geometry().railVisible
				&& shell.columnX() == 0 && shell.geometry().contentWidth == total && shell.header().menu().isVisible();
		}

		void stop() {
			preferences.stop();
			shell.dispose();
		}
	}

	private static void layoutTree(Container container) {
		container.doLayout();
		for (Component child : container.getComponents()) if (child instanceof Container) layoutTree((Container) child);
	}

	private static final class ProfileConfig extends ConfigManager {
		final Properties values = new Properties();
		final Path disk;
		ConfigProfile selected = profile(1);
		int writes;

		ProfileConfig(Path disk) throws IOException {
			this.disk = disk;
			if (Files.exists(disk)) {
				try (var input = Files.newInputStream(disk)) { values.load(input); }
			}
		}

		synchronized void select(Mounted mounted, long id) {
			selected = profile(id);
			mounted.preferences.onProfileChanged(new ProfileChanged());
		}

		synchronized void refreshProfileObject() {
			selected = profile(selected.getId());
		}

		private static ConfigProfile profile(long id) {
			return new ConfigProfile() {
				@Override public long getId() { return id; }
			};
		}

		@Override public synchronized ConfigProfile getProfile() { return selected; }

		@Override public synchronized String getConfiguration(String group, String key) {
			return values.getProperty(selected.getId() + "." + group + "." + key);
		}

		@Override public synchronized void setConfiguration(String group, String key, String value) {
			if (!GROUP.equals(group) || !List.of(KEY, ORDER, MODE).contains(key)) throw new AssertionError("Unexpected config write: " + group + "." + key);
			values.setProperty(selected.getId() + "." + group + "." + key, value);
			try (var output = Files.newOutputStream(disk)) { values.store(output, "Width test profiles"); }
			catch (IOException e) { throw new AssertionError(e); }
			writes++;
		}
	}
}
