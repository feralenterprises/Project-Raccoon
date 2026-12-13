package com.feralenterprises.raccoon.playtest.r02.acceptance;

import com.feralenterprises.raccoon.playtest.r02.shared.R02RailIcons;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.ui.r02.R02Look;
import com.feralenterprises.raccoon.ui.r02.R02Skin;
import com.feralenterprises.raccoon.ui.r02.art.ArtCache;
import com.feralenterprises.raccoon.ui.r02.art.ArtIndex;
import com.feralenterprises.raccoon.ui.r02.env.AmbientClock;
import com.feralenterprises.raccoon.ui.r02.env.EnvironmentCatalog;
import com.feralenterprises.raccoon.ui.r02.env.RouteBackdrops;
import com.feralenterprises.raccoon.ui.r02.type.R02Type;
import com.feralenterprises.raccoon.ui.shell.NavRail.RailButton;
import com.feralenterprises.raccoon.ui.shell.Navigator;
import com.feralenterprises.raccoon.ui.shell.RaccoonShell;
import com.feralenterprises.raccoon.ui.shell.RouteRequest;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import com.feralenterprises.raccoon.ui.theme.FontRole;
import com.feralenterprises.raccoon.ui.theme.TextScale;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Component;
import java.awt.Container;
import java.awt.DefaultKeyboardFocusManager;
import java.awt.EventQueue;
import java.awt.KeyboardFocusManager;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;
import javax.swing.JComponent;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.KeyStroke;

/** Runs on the EDT through the existing R02 Look gate. Synthetic storage only. */
final class SidebarOrderTests {
	private static final String RESET = "Restore default sidebar order";
	private static final List<String> DEFAULT = List.of("home", "pathfinder", "outfit", "activity", "files", "bank",
		"quests", "chronicle", "bounties", "friends", "pvp", "xpstash");

	private SidebarOrderTests() { }

	static void run(BiConsumer<String, Boolean> check) {
		check.accept("sidebar tests run on the EDT", EventQueue.isDispatchThread());
		Profile profile = new Profile();
		UiContext ui = context();
		RaccoonShell shell = shell(ui);
		try {
			shell.setSidebarOrderPreferences(profile::read, profile::write);
			check.accept("fresh load uses all twelve defaults and does not write", railIds(shell).equals(DEFAULT) && profile.writes == 0);
			check.accept("Tools, Capture and Settings stay off the rail and Tools stays registered",
				shell.rail().buttonCount() == DEFAULT.size() && shell.rail().button("tools") == null && shell.rail().button("capture") == null
				&& shell.rail().button("settings") == null && shell.navigator().destination("tools") != null);
			RailButton xp = shell.rail().button("xpstash");
			RailButton bank = shell.rail().button("bank");
			Navigator nav = shell.navigator();
			nav.navigate("home");
			RouteRequest boss = RouteRequest.of("chronicle", RouteRequest.Param.ENCOUNTER, "vorkath");
			nav.navigate(boss);
			int history = nav.historyDepth();
			check.accept("move commands are available on the rail and keyboard accessible",
				command(xp.getComponentPopupMenu(), "Move Spoons' Stored Supplies up").isEnabled()
				&& !command(xp.getComponentPopupMenu(), "Move Spoons' Stored Supplies down").isEnabled()
				&& xp.getInputMap(JComponent.WHEN_FOCUSED).get(KeyStroke.getKeyStroke(KeyEvent.VK_F10, InputEvent.SHIFT_DOWN_MASK)) != null);
			command(xp.getComponentPopupMenu(), "Move Spoons' Stored Supplies down").doClick(0);
			command(shell.rail().button("home").getComponentPopupMenu(), "Move Home up").doClick(0);
			check.accept("first and last bounds cause no writes", railIds(shell).equals(DEFAULT) && profile.writes == 0);
			KeyboardFocusManager previousManager = KeyboardFocusManager.getCurrentKeyboardFocusManager();
			TestFocus focus = new TestFocus();
			KeyboardFocusManager.setCurrentKeyboardFocusManager(focus);
			try {
				focus.focus(xp);
				check.accept("synthetic focus starts on the XP Stash button", xp.isFocusOwner());
				for (int i = 0; i < DEFAULT.size() - 1; i++)
					command(xp.getComponentPopupMenu(), "Move Spoons' Stored Supplies up").doClick(0);
				command(bank.getComponentPopupMenu(), "Move Bank Memory down").doClick(0);
				check.accept("stable button retains keyboard focus after repeated individual moves",
					xp.isFocusOwner() && xp == shell.rail().getComponent(0));
			} finally {
				focus.focus(null);
				KeyboardFocusManager.setCurrentKeyboardFocusManager(previousManager);
			}
			List<String> custom = List.of("xpstash", "home", "pathfinder", "outfit", "activity", "files", "quests",
				"bank", "chronicle", "bounties", "friends", "pvp");
			check.accept("arbitrary individual moves write once each using stable IDs",
				railIds(shell).equals(custom) && profile.writes == DEFAULT.size() && String.join(",", custom).equals(profile.value));
			check.accept("stored moves retain instances, icon, current typed route and Back history",
				shell.rail().button("xpstash") == xp && shell.rail().button("bank") == bank
				&& R02RailIcons.byDestination().get("xpstash").equals(xp.iconName())
				&& shell.rail().button("chronicle").isCurrent() && nav.currentRequest().equals(boss) && nav.historyDepth() == history);
			shell.setSize(263, 180);
			layout(shell);
			check.accept("reordered rail keeps 38 px geometry and overflow access",
				shell.geometry().railWidth == 38 && xp.getWidth() == 32 && xp.getHeight() == 34 && shell.railDownCue().isVisible());
			shell.setSize(225, 480);
			layout(shell);
			check.accept("collapsed menu follows custom order with all twelve links", !shell.geometry().railVisible
				&& shell.header().menu().isVisible() && menuLabels(shell).equals(labels(custom)));
			command(shell.buildDestinationMenu(), "Spoons' Stored Supplies").doClick(0);
			check.accept("collapsed click and Back preserve route identity and payload",
				xp.isCurrent() && shell.goBack() && nav.currentRequest().equals(boss) && nav.historyDepth() == history);
			for (TextScale size : TextScale.values()) for (boolean bold : new boolean[] {false, true}) {
				ui.setTypography(size, bold);
				check.accept("sidebar menu follows typography " + size + " / " + bold,
					command(shell.buildDestinationMenu(), "Spoons' Stored Supplies").getFont().equals(ui.font(FontRole.BODY))
					&& command(xp.getComponentPopupMenu(), "Move Spoons' Stored Supplies up").getFont().equals(ui.font(FontRole.BODY)));
			}
			RaccoonShell reopened = shell(context());
			try {
				reopened.setSidebarOrderPreferences(profile::read, profile::write);
				check.accept("fresh shell restores saved order without writing", railIds(reopened).equals(custom) && profile.writes == DEFAULT.size());
				reopened.setSidebarOrderPreferences(() -> "friends,tools,not-a-route,,xpstash,bank, friends ,settings,capture,!invalid!",
					value -> { throw new AssertionError("load must not write"); });
				List<String> normalized = new ArrayList<>(List.of("friends", "xpstash", "bank"));
				for (String id : DEFAULT) if (!normalized.contains(id)) normalized.add(id);
				check.accept("malformed, hidden and duplicate IDs normalize without losing known IDs",
					railIds(reopened).equals(normalized) && menuLabels(reopened).equals(labels(normalized)));
				reopened.setSidebarOrderPreferences(() -> { throw new IllegalStateException("read failure"); }, profile::write);
				check.accept("unreadable profile falls back to default and writes nothing",
					railIds(reopened).equals(DEFAULT) && profile.writes == DEFAULT.size());
				Profile other = new Profile();
				reopened.setSidebarOrderPreferences(other::read, other::write);
				command(reopened.rail().button("friends").getComponentPopupMenu(), "Move Feral Friends up").doClick(0);
				check.accept("profiles remain isolated", other.writes == 1 && profile.writes == DEFAULT.size() && railIds(shell).equals(custom)
					&& !other.value.equals(profile.value));
				reopened.setSidebarOrderPreferences(profile::read, value -> { throw new IllegalStateException("write failure"); });
				command(reopened.rail().button("xpstash").getComponentPopupMenu(), "Move Spoons' Stored Supplies down").doClick(0);
				command(reopened.buildDestinationMenu(), RESET).doClick(0);
				check.accept("a failed write leaves the saved and displayed order intact", railIds(reopened).equals(custom)
					&& menuLabels(reopened).equals(labels(custom)) && String.join(",", custom).equals(profile.value));
			} finally {
				reopened.dispose();
			}
			command(shell.buildDestinationMenu(), RESET).doClick(0);
			check.accept("collapsed reset persists default while retaining active route, typography and Back",
				railIds(shell).equals(DEFAULT) && menuLabels(shell).equals(labels(DEFAULT)) && profile.writes == DEFAULT.size() + 1
				&& nav.currentRequest().equals(boss) && nav.historyDepth() == history
				&& command(shell.buildDestinationMenu(), "Spoons' Stored Supplies").getFont().equals(ui.font(FontRole.BODY))
				&& !command(shell.buildDestinationMenu(), RESET).isEnabled());
			RaccoonShell reset = shell(context());
			try {
				reset.setSidebarOrderPreferences(profile::read, profile::write);
				check.accept("reset survives fresh-instance reload without another write", railIds(reset).equals(DEFAULT) && profile.writes == DEFAULT.size() + 1);
			} finally {
				reset.dispose();
			}
		} finally {
			shell.dispose();
		}
	}

	private static RaccoonShell shell(UiContext ui) {
		List<com.feralenterprises.raccoon.ui.shell.Destination> routes = Arrays.stream(RouteId.values())
			.map(RouteId::destination).collect(Collectors.toList());
		return new RaccoonShell(ui, new Navigator(routes));
	}

	private static UiContext context() {
		ArtIndex none = ArtIndex.parse("{\"schema\":\"raccoon-art-index/1\",\"entries\":[]}");
		R02Skin skin = new R02Skin(new ArtCache(none, p -> { throw new IOException("no test art"); }, Runnable::run, 1, true),
			new R02Type(), EnvironmentCatalog.parse("{\"outfitter_by_boss\":{},\"activity_by_state\":{}}"),
			RouteBackdrops.parse("{\"$schema\":\"raccoon-route-backgrounds/1\",\"routes\":{}}"), new AmbientClock());
		UiContext ui = new UiContext(new DefaultFontSource(), R02LookTests.NO_ASSETS);
		ui.setLook(new R02Look(skin, R02RailIcons.byDestination()));
		return ui;
	}

	private static List<String> railIds(RaccoonShell shell) {
		return Arrays.stream(shell.rail().getComponents()).map(RailButton.class::cast)
			.map(button -> button.destination().id()).collect(Collectors.toList());
	}

	private static List<String> menuLabels(RaccoonShell shell) {
		return Arrays.stream(shell.buildDestinationMenu().getComponents()).filter(JMenuItem.class::isInstance)
			.map(JMenuItem.class::cast).map(JMenuItem::getText).filter(label -> !RESET.equals(label)).collect(Collectors.toList());
	}

	private static List<String> labels(List<String> ids) {
		return ids.stream().map(RouteId::of).map(RouteId::label).collect(Collectors.toList());
	}

	private static JMenuItem command(JPopupMenu menu, String text) {
		if (menu != null) for (Component c : menu.getComponents()) {
			if (c instanceof JMenuItem && text.equals(((JMenuItem) c).getText())) return (JMenuItem) c;
		}
		throw new AssertionError("Missing sidebar command: " + text);
	}

	private static void layout(Component component) {
		component.doLayout();
		if (component instanceof Container) for (Component child : ((Container) component).getComponents()) layout(child);
	}

	private static final class Profile {
		String value;
		int writes;
		String read() { return value; }
		void write(String value) { this.value = value; writes++; }
	}

	private static final class TestFocus extends DefaultKeyboardFocusManager {
		void focus(Component component) { setGlobalFocusOwner(component); }
	}
}
