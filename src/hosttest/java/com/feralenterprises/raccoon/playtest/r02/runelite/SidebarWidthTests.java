package com.feralenterprises.raccoon.playtest.r02.runelite;

import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.playtest.r02.host.HostAssets;
import com.feralenterprises.raccoon.playtest.r02.shared.R02Assets;
import com.feralenterprises.raccoon.ui.shell.Environment;
import com.feralenterprises.raccoon.ui.shell.PageHost;
import com.feralenterprises.raccoon.ui.shell.Navigator;
import com.feralenterprises.raccoon.ui.shell.RaccoonShell;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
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
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;
import javax.swing.plaf.basic.BasicTabbedPaneUI;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.ConfigProfile;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.ProfileChanged;

/** Width/profile regression at the actual plugin-panel and Swing input boundary, with test-only config storage. */
public final class SidebarWidthTests {
	private static final String GROUP = "raccoon-r02-appearance";
	private static final String KEY = "sidebarTotalWidth";

	private SidebarWidthTests() { }

	public static void run(Path work, BiConsumer<String, Boolean> check) throws Exception {
		Path disk = work.resolve("width-profile.properties");
		ProfileConfig config = new ProfileConfig(disk);
		Mounted first = mount(config);
		SwingUtilities.invokeAndWait(() -> {
			first.layout();
			var rail = first.shell.rail().getComponents();
			PageHost page = first.shell.currentHost();
			check.accept("width: 263 = 38 rail + 225 content, all eleven icons visible", first.geometry(263) && first.iconsVisible());
			check.accept("width: visible, keyboard-focusable resize handle", first.grip.isVisible() && first.grip.isFocusable()
				&& first.grip.getWidth() == 38 && first.grip.getHeight() > 0);
			first.press();
			first.drag(463);
			check.accept("width: drag previews while retaining the old allocation and makes no writes",
				first.geometry(263) && config.writes == 0);
			first.release(463);
			first.layout();
			check.accept("width: release applies 300 = 38 rail + 262 content with the same eleven icons",
				first.geometry(300) && first.iconsVisible() && first.shell.currentHost() == page
					&& page != null && Arrays.equals(rail, first.shell.rail().getComponents()));
			check.accept("width: release persists the total exactly once", "300".equals(config.getConfiguration(GROUP, KEY)) && config.writes == 1);
			first.tabs.setSelectedComponent(first.other);
			first.layout();
			check.accept("width: another RuneLite tab keeps its own 225 px preference",
				first.other.getWidth() == 225 && first.tabs.getPreferredSize().width == 225 && first.panel.getPreferredSize().width == 300);
			first.tabs.setSelectedComponent(first.panel);
			first.layout();
			first.press();
			config.select(first, config.b);
			first.release(400);
			check.accept("width: release from a stale profile before queued rebind cannot write or change width",
				config.getConfiguration(GROUP, KEY) == null && config.writes == 1 && first.geometry(300));
		});
		SwingUtilities.invokeAndWait(() -> {
			first.layout();
			check.accept("width: new profile restores the standard width", first.geometry(263));
			first.press();
			first.release(200);
			first.layout();
			check.accept("width: widest supported layout is 350 with all eleven icons", first.geometry(350) && first.iconsVisible());
			check.accept("width: second profile owns its width", "350".equals(config.getConfiguration(GROUP, KEY)) && config.writes == 2);
			first.press();
			config.select(first, config.a);
			config.select(first, config.b);
			first.release(550);
			check.accept("width: away-and-back invalidates a gesture even if profile identity matches again",
				"350".equals(config.getConfiguration(GROUP, KEY)) && config.writes == 2 && first.geometry(350));
			config.select(first, config.a);
		});
		SwingUtilities.invokeAndWait(() -> {
			first.layout();
			check.accept("width: switching back restores 300 without writing", first.geometry(300) && config.writes == 2);
			first.press();
			config.select(first, config.b);
		});
		SwingUtilities.invokeAndWait(() -> {
			first.release(580);
			first.layout();
			check.accept("width: a rebind cancels an in-progress gesture", first.geometry(350) && config.writes == 2);
			first.press();
			first.release(900);
			first.layout();
			check.accept("width: narrowing clamps to 263 and retains the rail", first.geometry(263) && first.iconsVisible());
			first.press();
			first.release(460);
			first.layout();
			check.accept("width: second profile persists a distinct width", first.geometry(303) && config.writes == 4);
			first.press();
			first.preferences.onProfileChanged(new ProfileChanged());
			first.stop();
			first.release(400);
			check.accept("width: shutdown unregisters and fences a queued rebind and release",
				first.events.registered.isEmpty() && first.shell.isDisposed() && config.writes == 4);
		});
		SwingUtilities.invokeAndWait(() -> check.accept("width: queued profile callback cannot revive a stopped shell",
			first.shell.isDisposed() && !first.grip.isVisible() && config.writes == 4));

		String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
		Process restarted = new ProcessBuilder(java, "-Djava.awt.headless=true", "-cp", System.getProperty("java.class.path"),
			SidebarWidthTests.class.getName(), disk.toString()).inheritIO().start();
		boolean exited = restarted.waitFor(30, TimeUnit.SECONDS);
		if (!exited) restarted.destroyForcibly();
		check.accept("width: a fresh JVM restores both saved profiles without writing", exited && restarted.exitValue() == 0);
	}

	public static void main(String[] args) throws Exception {
		ProfileConfig config = new ProfileConfig(Path.of(args[0]));
		Mounted restarted = mount(config);
		SwingUtilities.invokeAndWait(() -> {
			restarted.layout();
			if (!restarted.geometry(300)) throw new AssertionError("Profile A should restore 300");
			config.select(restarted, config.b);
		});
		SwingUtilities.invokeAndWait(() -> {
			restarted.layout();
			if (!restarted.geometry(303) || config.writes != 0) throw new AssertionError("Profile B should restore 303 without a write");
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
		final JComponent grip;

		Mounted(ProfileConfig config) {
			var destinations = Arrays.stream(RouteId.values()).map(RouteId::destination).collect(Collectors.toList());
			shell = new RaccoonShell(new UiContext(new DefaultFontSource(), new HostAssets(R02Assets.none(), null)), new Navigator(destinations));
			shell.register("home", Environment.PLAIN, JPanel::new);
			Object owner = new Object();
			shell.attachAccountSource(owner, () -> { });
			shell.showAccount(owner, "width-test");
			shell.navigator().navigate("home");
			preferences = new SidebarWidthProfile(config, events);
			preferences.start();
			preferences.mount(shell);
			grip = (JComponent) Arrays.stream(shell.getComponents())
				.filter(component -> "sidebar-resize".equals(component.getName())).findFirst().orElseThrow();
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
			return shell.rail().buttonCount() == 11 && Arrays.stream(shell.rail().getComponents())
				.allMatch(icon -> icon.isVisible() && icon.getWidth() > 0 && icon.getHeight() > 0 && visible.contains(icon.getBounds()));
		}

		void press() { mouse(MouseEvent.MOUSE_PRESSED, 500, MouseEvent.BUTTON1); }
		void drag(int screenX) { mouse(MouseEvent.MOUSE_DRAGGED, screenX, MouseEvent.NOBUTTON); }
		void release(int screenX) { mouse(MouseEvent.MOUSE_RELEASED, screenX, MouseEvent.BUTTON1); }
		void mouse(int id, int screenX, int button) {
			grip.dispatchEvent(new MouseEvent(grip, id, 0, id == MouseEvent.MOUSE_RELEASED ? 0 : InputEvent.BUTTON1_DOWN_MASK,
				15, 10, screenX, 100, 1, false, button));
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
		final ConfigProfile a = new ConfigProfile(), b = new ConfigProfile();
		final Properties values = new Properties();
		final Path disk;
		ConfigProfile selected = a;
		int writes;

		ProfileConfig(Path disk) throws IOException {
			this.disk = disk;
			if (Files.exists(disk)) {
				try (var input = Files.newInputStream(disk)) { values.load(input); }
			}
		}

		synchronized void select(Mounted mounted, ConfigProfile profile) {
			selected = profile;
			mounted.preferences.onProfileChanged(new ProfileChanged());
		}

		@Override public synchronized ConfigProfile getProfile() { return selected; }

		@Override public synchronized String getConfiguration(String group, String key) {
			return values.getProperty((selected == a ? "a." : "b.") + group + "." + key);
		}

		@Override public synchronized void setConfiguration(String group, String key, String value) {
			if (!List.of(GROUP, KEY).equals(List.of(group, key))) throw new AssertionError("Unexpected config write: " + group + "." + key);
			values.setProperty((selected == a ? "a." : "b.") + group + "." + key, value);
			try (var output = Files.newOutputStream(disk)) { values.store(output, "Width test profiles"); }
			catch (IOException e) { throw new AssertionError(e); }
			writes++;
		}
	}
}
