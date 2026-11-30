package com.feralenterprises.raccoon.playtest.r02.runelite;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.ItemContainer;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.widgets.Widget;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.ConfigProfile;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.banktags.BankTag;
import net.runelite.client.plugins.banktags.BankTagsConfig;
import net.runelite.client.plugins.banktags.BankTagsPlugin;
import net.runelite.client.plugins.banktags.TagManager;
import net.runelite.client.plugins.banktags.tabs.Layout;
import net.runelite.client.plugins.banktags.tabs.LayoutManager;

/**
 * Solis review of #34: the native bank view's ownership, driven through the real {@link R02BankNative} against Bank
 * Tags doubles that keep the pinned behavior (openTag sets the active tag and layout; closeBankTag clears them and the
 * remembered tab; the managers hold registered filters and saved layouts). Lifecycle: open and close, Bank Tags
 * disabled and re-enabled, a failing open, a persisted copy of our layout next to the player's own, a profile change,
 * a name in use, the player's own view, and a failing release.
 */
public final class BankNativeLifecycleTests {
	private BankNativeLifecycleTests() { }

	static final class Tags extends TagManager {
		final Map<String, BankTag> registered = new HashMap<>();
		boolean failUnregister;
		@Override public void registerTag(String name, BankTag tag) { registered.put(name, tag); }
		@Override public void unregisterTag(String name) {
			if (failUnregister) throw new IllegalStateException("simulated");
			registered.remove(name);
		}
		@Override public List<Integer> getItemsForTag(String tag) { return List.of(); }
	}

	static final class Layouts extends LayoutManager {
		final Map<String, Layout> saved = new HashMap<>();
		boolean everyNameTaken;
		@Override public Layout loadLayout(String tag) { return everyNameTaken ? new Layout(tag, new int[0]) : saved.get(tag); }
		@Override public void removeLayout(String tag) { saved.remove(tag); }
	}

	static final class Config implements BankTagsConfig {
		String tab = "";
		@Override public String tab() { return tab; }
		@Override public void tab(String t) { tab = t; }
	}

	static final class Profiles extends ConfigManager {
		ConfigProfile profile = new ConfigProfile();
		@Override public ConfigProfile getProfile() { return profile; }
	}

	static final class BankTags extends BankTagsPlugin {
		String active;
		Layout layout;
		boolean throwOnOpen;
		int closes;
		final Config config;
		BankTags(Tags t, Layouts l, Config c, Profiles p) {
			config = c;
			Map<Class<?>, Object> in = new HashMap<>();
			in.put(TagManager.class, t); in.put(LayoutManager.class, l); in.put(BankTagsConfig.class, c); in.put(ConfigManager.class, p);
			injector = new com.google.inject.Injector() {
				@Override public <T> T getInstance(Class<T> type) { return type.cast(in.get(type)); }
			};
		}
		@Override public void openTag(String tag, Layout l, int options) {
			active = tag; layout = l; config.tab(tag);
			if (throwOnOpen) throw new IllegalStateException("simulated partial open");
		}
		@Override public void closeBankTag() { closes++; active = null; layout = null; config.tab(""); }
		@Override public String getActiveTag() { return active; }
		@Override public Layout getActiveLayout() { return layout; }
	}

	static final class Plugins extends PluginManager {
		final List<Plugin> all = new ArrayList<>();
		boolean enabled = true;
		@Override public boolean isPluginEnabled(Plugin plugin) { return enabled; }
		@Override public java.util.Collection<Plugin> getPlugins() { return all; }
	}

	static final class W implements Widget {
		Rectangle bounds;
		Widget[] children;
		int index = -1;
		boolean hidden;
		String text;
		W(Rectangle b) { bounds = b; }
		@Override public boolean isHidden() { return hidden; }
		@Override public Rectangle getBounds() { return bounds; }
		@Override public Widget[] getChildren() { return children; }
		@Override public void setChildren(Widget[] c) { children = c; }
		@Override public int getIndex() { return index; }
		@Override public String getText() { return text; }
		@Override public net.runelite.api.FontTypeFace getFont() { return s -> s.length() * 6; }
		@Override public Widget setHidden(boolean h) { hidden = h; return this; }
		@Override public Widget setPos(int x, int y, int xm, int ym) { bounds = new Rectangle(x, y, bounds == null ? 0 : bounds.width, bounds == null ? 0 : bounds.height); return this; }
		@Override public Widget setSize(int w, int h, int wm, int hm) { bounds = new Rectangle(bounds.x, bounds.y, w, h); return this; }
		@Override public Widget createChild(int i, int type) {
			int n = children == null ? 0 : children.length;
			Widget[] next = java.util.Arrays.copyOf(children == null ? new Widget[0] : children, Math.max(n, i + 1));
			W w = new W(new Rectangle());
			w.index = i;
			next[i] = w;
			children = next;
			return w;
		}
	}

	static final class FakeClient implements Client {
		final Map<Integer, Widget> widgets = new HashMap<>();
		@Override public GameState getGameState() { return GameState.LOGGED_IN; }
		@Override public Player getLocalPlayer() { return null; }
		@Override public int getRealSkillLevel(Skill skill) { return 1; }
		@Override public int getSkillExperience(Skill skill) { return 0; }
		@Override public ItemContainer getItemContainer(int id) { return null; }
		@Override public long getAccountHash() { return 42; }
		@Override public Widget getWidget(int id) { return widgets.get(id); }
	}

	public static void run(BiConsumer<String, Boolean> t) {
		Tags tags = new Tags();
		Layouts layouts = new Layouts();
		Config config = new Config();
		Profiles profiles = new Profiles();
		BankTags bankTags = new BankTags(tags, layouts, config, profiles);
		Plugins plugins = new Plugins();
		plugins.all.add(bankTags);
		FakeClient client = new FakeClient();
		R02BankNative n = new R02BankNative(client, plugins, m -> { });
		int[] ids = new int[56];
		java.util.Arrays.fill(ids, -1);
		ids[16] = 4151;

		config.tab = "player-tab";
		t.accept("native: opens one temporary view", n.openView("raccoon-outfitter", ids) && bankTags.active != null
			&& bankTags.active.startsWith("raccoon-outfitter-") && tags.registered.containsKey(bankTags.active));
		String first = bankTags.active;
		t.accept("native: the membership is exact", tags.registered.get(first).contains(4151) && !tags.registered.get(first).contains(995));
		t.accept("native: shown while ours is active", n.viewShown("raccoon-outfitter"));
		n.closeView("raccoon-outfitter");
		t.accept("native: close releases everything and gives the player's tab back", bankTags.active == null && tags.registered.isEmpty()
			&& "player-tab".equals(config.tab) && !n.viewShown("raccoon-outfitter"));

		// Bank Tags disabled while our view is open: the captured manager still releases our filter.
		n.openView("raccoon-outfitter", ids);
		plugins.enabled = false;
		int closes = bankTags.closes;
		n.closeView("raccoon-outfitter");
		t.accept("native: disabled Bank Tags: our filter is still released", tags.registered.isEmpty());
		t.accept("native: disabled Bank Tags: the stopped plugin is not driven", bankTags.closes == closes);
		bankTags.active = null; bankTags.layout = null; // the real plugin's shutDown clears its state
		plugins.enabled = true;
		t.accept("native: re-enabled: a new open works with a new name", n.openView("raccoon-outfitter", ids) && !first.equals(bankTags.active));
		n.closeView("raccoon-outfitter");

		// A failing open after the filter was registered: everything is released and the next open works.
		bankTags.throwOnOpen = true;
		boolean threw = false;
		try { n.openView("raccoon-outfitter", ids); } catch (IllegalStateException expected) { threw = true; }
		bankTags.throwOnOpen = false;
		t.accept("native: a failing open is reported", threw);
		t.accept("native: a failing open leaves nothing behind", bankTags.active == null && tags.registered.isEmpty() && layouts.saved.isEmpty());
		t.accept("native: and is not left owned", n.openView("raccoon-outfitter", ids));
		n.closeView("raccoon-outfitter");

		// Native dragging persisted our temporary layout; the player's own layouts stay.
		layouts.saved.put("player-layout", new Layout("player-layout", new int[] {1, 2, 3}));
		n.openView("raccoon-outfitter", ids);
		String ours = bankTags.active;
		layouts.saved.put(ours, new Layout(ours, ids.clone()));
		n.closeView("raccoon-outfitter");
		t.accept("native: an exact persisted copy of ours is removed", !layouts.saved.containsKey(ours));
		t.accept("native: the player's own layout is never touched", layouts.saved.containsKey("player-layout"));
		n.openView("raccoon-outfitter", ids);
		ours = bankTags.active;
		int[] edited = ids.clone();
		edited[0] = 995;
		layouts.saved.put(ours, new Layout(ours, edited));
		n.closeView("raccoon-outfitter");
		t.accept("native: a layout that is not an exact copy of ours is kept", layouts.saved.containsKey(ours));
		layouts.saved.remove(ours);

		// A profile change while open: nothing is written into the other profile; our filter is still released.
		config.tab = "player-tab";
		n.openView("raccoon-outfitter", ids);
		ours = bankTags.active;
		layouts.saved.put(ours, new Layout(ours, ids.clone()));
		profiles.profile = new ConfigProfile();
		n.closeView("raccoon-outfitter");
		t.accept("native: another profile's tab is not written", "".equals(config.tab));
		t.accept("native: another profile's layouts are not touched", layouts.saved.containsKey(ours));
		t.accept("native: the filter is released under any profile", tags.registered.isEmpty());
		layouts.saved.remove(ours);

		// A name in use, or the player's own view open: nothing is changed.
		layouts.everyNameTaken = true;
		t.accept("native: a name in use refuses with nothing changed", !n.openView("raccoon-outfitter", ids) && tags.registered.isEmpty() && bankTags.active == null);
		layouts.everyNameTaken = false;
		bankTags.active = "player-tag";
		t.accept("native: the player's open tag is never replaced", !n.openView("raccoon-outfitter", ids) && "player-tag".equals(bankTags.active) && tags.registered.isEmpty());
		bankTags.active = null;
		n.openView("raccoon-outfitter", ids);
		bankTags.active = "player-tag"; // the player switched to their own tag
		closes = bankTags.closes;
		n.closeView("raccoon-outfitter");
		t.accept("native: the player's own tag is never closed", "player-tag".equals(bankTags.active) && bankTags.closes == closes && tags.registered.isEmpty());
		bankTags.active = null;

		// A failing release keeps the view ours; a retry completes it without repeating finished steps.
		n.openView("raccoon-outfitter", ids);
		tags.failUnregister = true;
		threw = false;
		try { n.closeView("raccoon-outfitter"); } catch (IllegalStateException expected) { threw = true; }
		t.accept("native: a failing release is reported and kept", threw && !tags.registered.isEmpty() && !n.openView("raccoon-outfitter", ids));
		tags.failUnregister = false;
		closes = bankTags.closes;
		n.closeView("raccoon-outfitter");
		t.accept("native: the retry completes the release once", tags.registered.isEmpty() && bankTags.closes == closes && n.openView("raccoon-outfitter", ids));
		n.closeView("raccoon-outfitter");

		// Header buttons: placed beside the native buttons without covering the title; only ours are removed.
		W root = new W(new Rectangle(0, 0, 500, 300));
		W player = new W(new Rectangle(5, 5, 10, 10));
		player.index = 0;
		root.children = new Widget[] {player};
		W title = new W(new Rectangle(0, 0, 500, 24));
		title.text = "The Bank of Gielinor";
		client.widgets.put(R02BankNative.BANK_UNIVERSE, root);
		client.widgets.put(R02BankNative.BANK_TITLE, title);
		client.widgets.put(R02BankNative.BANK_MENU_BUTTON, new W(new Rectangle(440, 2, 20, 20)));
		client.widgets.put(R02BankNative.BANK_TUT, new W(new Rectangle(466, 2, 20, 20)));
		com.feralenterprises.raccoon.playtest.r02.host.BankControls.Label l = label("Outfit");
		n.showButtons(l, label("Pre-pot"), b -> { });
		t.accept("native: two buttons of our own are created", root.children.length == 3 && root.children[1] != null && root.children[2] != null);
		Rectangle text = new Rectangle(250 - 60 - 4, 0, 128, 24);
		boolean clear = true;
		for (int i = 1; i < 3; i++) {
			Rectangle r = ((W) root.children[i]).bounds;
			clear &= !r.intersects(text) && r.x + r.width <= 440;
		}
		t.accept("native: never over the title text or the native buttons", clear);
		n.removeButtons();
		t.accept("native: only our buttons are removed", root.children.length == 1 && root.children[0] == player);
		title.text = "A very long title that leaves no room at all in this header bar for anything else ok";
		n.showButtons(l, label("Pre-pot"), b -> { });
		t.accept("native: no room, nothing drawn", root.children.length == 1);
	}

	private static com.feralenterprises.raccoon.playtest.r02.host.BankControls.Label label(String text) {
		try {
			java.lang.reflect.Constructor<com.feralenterprises.raccoon.playtest.r02.host.BankControls.Label> c =
				com.feralenterprises.raccoon.playtest.r02.host.BankControls.Label.class.getDeclaredConstructor(String.class, String.class, boolean.class, boolean.class);
			c.setAccessible(true);
			return c.newInstance(text, "tip", true, false);
		} catch (ReflectiveOperationException e) { throw new AssertionError(e); }
	}
}
