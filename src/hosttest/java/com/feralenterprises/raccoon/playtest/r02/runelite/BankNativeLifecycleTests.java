package com.feralenterprises.raccoon.playtest.r02.runelite;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.host.BankCapture;
import com.feralenterprises.raccoon.playtest.r02.host.BankControls;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.shared.BankShelf;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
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
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.plugins.bank.BankSearch;
import net.runelite.client.plugins.banktags.tabs.TabManager;
import net.runelite.client.plugins.banktags.tabs.TagTab;
import net.runelite.client.util.Text;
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
		boolean failUnregister, failRegister;
		@Override public void registerTag(String name, BankTag tag) {
			registered.put(name, tag);
			if (failRegister) throw new IllegalStateException("simulated partial registration");
		}
		@Override public void unregisterTag(String name) {
			if (failUnregister) throw new IllegalStateException("simulated");
			registered.remove(name);
		}
		@Override public List<Integer> getItemsForTag(String tag) { return List.of(); }
	}

	static final class Layouts extends LayoutManager {
		final Map<String, Layout> saved = new HashMap<>();
		boolean everyNameTaken;
		Profiles persisted;
		@Override public void saveLayout(Layout l) {
			saved.put(l.getTag(), l);
			if (persisted != null) persisted.setConfiguration("banktags", "layout_" + l.getTag(),
				Text.toCSV(Arrays.stream(l.getLayout()).mapToObj(Integer::toString).collect(java.util.stream.Collectors.toList())));
		}
		@Override public Layout loadLayout(String tag) { return everyNameTaken ? new Layout(tag, new int[0]) : saved.get(tag); }
		@Override public void removeLayout(String tag) { saved.remove(tag); }
	}

	static final class Config implements BankTagsConfig {
		String tab = "";
		boolean enabledTabs = true;
		@Override public boolean tabs() { return enabledTabs; }
		@Override public String tab() { return tab; }
		@Override public void tab(String t) { tab = t; }
	}

	static final class Profiles extends ConfigManager {
		ConfigProfile profile = new ConfigProfile();
		final Map<ConfigProfile, Map<String, String>> values = new HashMap<>();
		Map<String, String> current() { return values.computeIfAbsent(profile, key -> new HashMap<>()); }
		@Override public ConfigProfile getProfile() { return profile; }
		@Override public String getConfiguration(String group, String key) { return current().get(group + "." + key); }
		@Override public void setConfiguration(String group, String key, String value) { current().put(group + "." + key, value); }
		@Override public void unsetConfiguration(String group, String key) { current().remove(group + "." + key); }
	}

	static final class BankTags extends BankTagsPlugin {
		String active;
		Layout layout;
		final Layouts inventoryLayouts;
		boolean throwOnOpen;
		int closes;
		final Config config;
		final List<TagTab> loaded = new ArrayList<>();
		int redraws;
		BankTags(Tags t, Layouts l, Config c, Profiles p) {
			config = c;
			inventoryLayouts = l;
			Map<Class<?>, Object> in = new HashMap<>();
			in.put(TabManager.class, new TabManager() {
				@Override public List<TagTab> getTabs() { return loaded; }
			});
			in.put(BankSearch.class, new BankSearch() {
				@Override public void layoutBank() { redraws++; }
			});
			in.put(TagManager.class, t); in.put(LayoutManager.class, l); in.put(BankTagsConfig.class, c); in.put(ConfigManager.class, p);
			injector = new com.google.inject.Injector() {
				@Override public <T> T getInstance(Class<T> type) { return type.cast(in.get(type)); }
			};
		}
		@Override public void openBankTag(String tag, int options) {
			redraws++;
			openTag(tag, inventoryLayouts.loadLayout(tag), options);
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
		int index = -1, scrollY, scrollX;
		int xMode, yMode, widthMode, heightMode, revalidations;
		boolean interactive;
		W parent;
		Rectangle staleDraw;
		boolean hidden;
		String text, name;
		int itemId = -1;
		@Override public int getItemId() { return itemId; }
		@Override public String getName() { return name; }
		@Override public String[] getActions() { return actions.values().toArray(new String[0]); }
		/** NATIVE-AUDIT-002 F-08: our client-side op listener and options, captured to drive them as the client would. */
		Object[] listener;
		final Map<Integer, String> actions = new HashMap<>();
		W(Rectangle b) { bounds = b; }
		@Override public void setOnOpListener(Object... args) { listener = args; }
		@Override public void setAction(int i, String option) { actions.put(i, option); }
		@Override public void clearActions() { actions.clear(); }
		@Override public Widget setName(String value) { name = value; return this; }
		@Override public Widget setText(String t) { text = t; return this; }
		@Override public boolean isHidden() { return hidden; }
		@Override public Rectangle getBounds() { return staleDraw == null ? bounds : staleDraw; }
		@Override public int getType() { return text == null ? 0 : net.runelite.api.widgets.WidgetType.TEXT; }
		@Override public Widget getParent() { return parent; }
		@Override public int getRelativeX() { return bounds.x; }
		@Override public int getRelativeY() { return bounds.y; }
		@Override public int getWidth() { return bounds.width; }
		@Override public int getHeight() { return bounds.height; }
		@Override public int getScrollX() { return scrollX; }
		@Override public int getOriginalX() { return bounds.x; }
		@Override public int getOriginalY() { return bounds.y; }
		@Override public int getOriginalWidth() { return bounds.width; }
		@Override public int getOriginalHeight() { return bounds.height; }
		@Override public int getXPositionMode() { return xMode; }
		@Override public int getYPositionMode() { return yMode; }
		@Override public int getWidthMode() { return widthMode; }
		@Override public int getHeightMode() { return heightMode; }
		@Override public int getXTextAlignment() { return 1; }
		@Override public boolean hasListener() { return interactive; }
		@Override public void revalidate() { revalidations++; }
		@Override public int getScrollY() { return scrollY; }
		@Override public Widget[] getChildren() { return children; }
		@Override public void setChildren(Widget[] c) { children = c; }
		@Override public int getIndex() { return index; }
		@Override public String getText() { return text; }
		@Override public net.runelite.api.FontTypeFace getFont() { return s -> s.length() * 6; }
		@Override public Widget setHidden(boolean h) { hidden = h; return this; }
		@Override public Widget setPos(int x, int y, int xm, int ym) { bounds = new Rectangle(x, y, bounds == null ? 0 : bounds.width, bounds == null ? 0 : bounds.height); xMode = xm; yMode = ym; return this; }
		@Override public Widget setSize(int w, int h, int wm, int hm) { bounds = new Rectangle(bounds.x, bounds.y, w, h); widthMode = wm; heightMode = hm; return this; }
		@Override public Widget createChild(int i, int type) {
			int n = children == null ? 0 : children.length;
			Widget[] next = java.util.Arrays.copyOf(children == null ? new Widget[0] : children, Math.max(n, i + 1));
			W w = new W(new Rectangle());
			w.index = i;
			w.parent = this;
			next[i] = w;
			children = next;
			return w;
		}
	}

	static final class FakeClient implements Client {
		final Map<Integer, Widget> widgets = new HashMap<>();
		@Override public boolean isClientThread() { return true; }
		@Override public GameState getGameState() { return GameState.LOGGED_IN; }
		@Override public Player getLocalPlayer() { return null; }
		@Override public int getRealSkillLevel(Skill skill) { return 1; }
		@Override public int getSkillExperience(Skill skill) { return 0; }
		ItemContainer bankItems;
		@Override public ItemContainer getItemContainer(int id) {
			return id == net.runelite.api.gameval.InventoryID.BANK ? bankItems : null;
		}
		long account = 42;
		@Override public long getAccountHash() { return account; }
		@Override public Widget getWidget(int id) {
			Widget widget = widgets.get(id);
			if (widget instanceof W && id != R02BankNative.BANK_UNIVERSE && ((W) widget).parent == null)
				((W) widget).parent = (W) widgets.get(R02BankNative.BANK_UNIVERSE);
			return widget;
		}
	}


	private static final class SavedFixture {
		final Tags tags = new Tags();
		final Layouts layouts = new Layouts();
		final Profiles profiles = new Profiles();
		final Config settings = new Config();
		final BankTags plugin = new BankTags(tags, layouts, settings, profiles);
		final Plugins plugins = new Plugins();
		final FakeClient client = new FakeClient();
		final BankPreparation.Live board = new BankPreparation.Live();
		final BankCapture capture = new BankCapture();
		long tick;
		final W rail = new W(new Rectangle(0, 30, 44, 275));
		final List<String> notes = new ArrayList<>();
		R02BankNative bank;
		R02SavedBankTabs writer;
		java.util.function.Consumer<R02SavedBankTabs.Choice> answer;
		int turnOffs, shelfReads;
		BankShelf testShelf;
		net.runelite.api.Item[] items = {};

		SavedFixture() {
			layouts.persisted = profiles;
			plugins.all.add(plugin);
			client.widgets.put(R02BankNative.BANK_RAIL, rail);
			client.bankItems = new ItemContainer() {
				@Override public int getId() { return net.runelite.api.gameval.InventoryID.BANK; }
				@Override public net.runelite.api.Item[] getItems() { return items; }
			};
			newBank();
			restart();
		}

		void restart() {
			bank = new R02BankNative(client, plugins, notes::add);
			writer = new R02SavedBankTabs(bank, board, stock -> {
				shelfReads++;
				return testShelf != null ? testShelf : stock.containsKey(2434) ? new BankShelf(new int[] {2434, -1, 2436}, List.of()) : null;
			}, (names, callback) -> answer = callback, () -> turnOffs++, notes::add, () -> tick, capture::accepted, capture::closed);
			bank.savedTabs(writer);
		}

		void newBank() {
			rail.children = null;
			client.widgets.put(R02BankNative.BANK_UNIVERSE, new W(new Rectangle(0, 0, 500, 336)));
			W title = new W(new Rectangle(200, 3, 95, 22));
			title.text = "The Bank";
			client.widgets.put(R02BankNative.BANK_TITLE, title);
			client.widgets.put(R02BankNative.BANK_MENU_BUTTON, new W(new Rectangle(36, 2, 22, 20)));
			client.widgets.put(R02BankNative.BANK_TUT, new W(new Rectangle(466, 2, 22, 20)));
		}

		void loadNative() {
			plugin.loaded.clear();
			List<Widget> children = new ArrayList<>();
			W controls = new W(new Rectangle());
			controls.setAction(1, "New tag tab");
			children.add(controls);
			for (String name : Text.fromCSV(list())) {
				TagTab tab = new TagTab();
				tab.setTag(Text.standardize(name));
				plugin.loaded.add(tab);
				W widget = new W(new Rectangle());
				widget.name = "<col=ff0000>" + name + "</col>";
				widget.setAction(1, "View tag tab");
				children.add(widget);
			}
			rail.children = children.toArray(new Widget[0]);
			writer.refresh(false);
		}

		void open() { newBank(); writer.beforeBankInit(); loadNative(); }
		String list() { return java.util.Objects.toString(profiles.getConfiguration("banktags", "tagtabs"), ""); }
		void list(String csv) { profiles.setConfiguration("banktags", "tagtabs", csv); }
		String data(String key) { return profiles.getConfiguration("banktags", key); }
		void edit(String csv) {
			list(csv);
			ConfigChanged event = new ConfigChanged();
			event.setGroup("banktags");
			event.setKey("tagtabs");
			writer.configChanged(event);
		}
		void headers() { bank.showButtons(label("Best in Bank"), label("Pre-pot"), button -> { }); }
		boolean contains(String tab, int item) {
			BankTag predicate = tags.registered.get(tab);
			return predicate != null && predicate.contains(item);
		}
		void items(int doseCount) {
			items = new net.runelite.api.Item[] {new net.runelite.api.Item(2434, doseCount),
				new net.runelite.api.Item(4151, 1), new net.runelite.api.Item(2436, 0)};
		}
		BankPreparation preparation(long account, Boolean members, String label, int id) {
			var gear = new ArrayList<>(java.util.Collections.<CombatAdvisor.Cell>nCopies(11, null));
			gear.set(0, new CombatAdvisor.Cell(CombatAdvisor.Cell.Kind.OWNED, id, 1, id, "Equipment", ""));
			return BankPreparation.of(LiveObservation.accountKey(account), 1, members, label, gear,
				java.util.Collections.nCopies(28, null), null);
		}

		void qualify() {
			List<BankCapture.Slot> slots = new ArrayList<>();
			for (net.runelite.api.Item item : items) slots.add(new BankCapture.Slot(item.getId(), item.getQuantity(), true));
			BankCapture.Raw raw = new BankCapture.Raw(true, true, true, false, client.account, client.account, slots, slots.size());
			capture.offer(raw, ++tick, Instant.EPOCH.plusSeconds(tick));
			capture.offer(raw, ++tick, Instant.EPOCH.plusSeconds(tick));
		}
	}

	private static void savedBankTabs(BiConsumer<String, Boolean> t) {
		SavedFixture f = new SavedFixture();
		f.list("Supplies,PRE-POT");
		f.profiles.setConfiguration("banktags", "icon_pre-pot", "23");
		f.profiles.setConfiguration("banktags", "layout_supplies", "315,-1,379");
		f.profiles.setConfiguration("banktags", "item_315", "supplies");
		f.items(3);
		f.board.savedSetup(f.preparation(42, null, "Zulrah · Melee", 4151));
		Map<String, String> original = Map.copyOf(f.profiles.current());
		f.open();
		t.accept("saved tabs ask before touching existing data", f.answer != null && f.profiles.current().equals(original));
		f.answer.accept(R02SavedBankTabs.Choice.KEEP);
		f.writer.beforeBankInit();
		t.accept("saved tabs cannot publish against an already loaded native list", f.profiles.current().equals(original));
		f.headers();
		t.accept("saved tabs fall back before native placement is available", f.bank.outfitIconBounds() != null && f.bank.prePotIconBounds() != null);
		f.newBank();
		f.writer.beforeBankInit();
		t.accept("saved tabs publish ordered filters and metadata before native hydration",
			f.list().equals("Supplies,PRE-POT,tpt pre-pot,best in bank")
				&& f.contains("tpt pre-pot", 2434) && f.contains("best in bank", 4151)
				&& "2434".equals(f.data("icon_tpt pre-pot")) && "4587".equals(f.data("icon_best in bank"))
				&& "2434".equals(f.data("layout_tpt pre-pot")));
		t.accept("saved tabs keep personal layout, icon and membership",
			"23".equals(f.data("icon_pre-pot")) && "315,-1,379".equals(f.data("layout_supplies"))
				&& "supplies".equals(f.data("item_315")));
		t.accept("saved tabs use exact owned positive quantities", !f.contains("tpt pre-pot", 2436) && !f.contains("best in bank", 2434));
		f.loadNative();
		f.headers();
		t.accept("saved tabs suppress both duplicate headers", f.bank.outfitIconBounds() == null && f.bank.prePotIconBounds() == null);
		f.plugin.openBankTag("tpt pre-pot", 1);
		int initialRedraws = f.plugin.redraws;
		f.items(0);
		f.writer.refresh(true);
		t.accept("saved tabs refresh active membership and layout after quantity reaches zero",
			!f.contains("tpt pre-pot", 2434) && f.plugin.redraws > initialRedraws);
		f.items(11);
		f.writer.refresh(true);
		t.accept("saved tabs automatically repopulate after a deposit", f.contains("tpt pre-pot", 2434));
		f.profiles.setConfiguration("banktags", "icon_tpt pre-pot", "444");
		f.profiles.setConfiguration("banktags", "layout_tpt pre-pot", "-1,2434");
		f.writer.refresh(true);
		t.accept("saved tabs leave player icon and customized layout intact",
			"444".equals(f.data("icon_tpt pre-pot")) && "-1,2434".equals(f.data("layout_tpt pre-pot")));
		TagTab renamed = f.plugin.loaded.get(2);
		renamed.setTag("My Potions");
		f.edit("Supplies,PRE-POT,best in bank,My Potions");
		t.accept("saved tabs follow the actual native rename and never claim the old name",
			f.contains("My Potions", 2434) && f.contains("my potions", 2434) && !f.tags.registered.containsKey("tpt pre-pot"));
		f.plugin.loaded.removeIf(tab -> "best in bank".equals(tab.getTag()));
		f.profiles.unsetConfiguration("banktags", "icon_best in bank");
		f.profiles.unsetConfiguration("banktags", "layout_best in bank");
		f.edit("Supplies,PRE-POT,My Potions,Imported");
		t.accept("saved tabs treat deletion plus a different tab instance as deletion, not rename",
			!f.tags.registered.containsKey("best in bank") && !f.tags.registered.containsKey("imported"));
		BankTag previous = f.tags.registered.get("my potions");
		f.writer.stop();
		f.restart();
		f.open();
		t.accept("saved tabs survive fresh instances, do not undo rename or resurrect deletion",
			!previous.contains(2434) && f.contains("my potions", 2434) && !f.list().contains("best in bank")
				&& !f.list().contains("tpt pre-pot"));
		f.profiles.setConfiguration(R02SavedBankTabs.GROUP, R02SavedBankTabs.RESTORE_OWNED, "true");
		f.open();
		t.accept("saved tabs restore a deleted action only on explicit request", f.list().endsWith(",best in bank"));
		BankTag previousProfile = f.tags.registered.get("my potions");
		ConfigProfile a = f.profiles.profile;
		f.profiles.profile = new ConfigProfile();
		f.writer.profileChanged();
		f.client.account = 99;
		f.open();
		t.accept("saved tabs rebind profile, stock and account independently",
			!previousProfile.contains(2434) && f.list().equals("pre-pot,best in bank")
				&& f.contains("pre-pot", 2434) && !f.contains("best in bank", 4151));
		f.profiles.profile = a;
		f.writer.profileChanged();
		f.client.account = 42;
		f.open();
		t.accept("saved tabs resume prior profile ownership", f.contains("my potions", 2434) && f.contains("best in bank", 4151));
		BankTag beforeAwayBack = f.tags.registered.get("my potions");
		f.profiles.profile = new ConfigProfile();
		f.writer.profileChanged();
		f.profiles.profile = a;
		f.writer.profileChanged();
		t.accept("saved tabs fence an A to B to A profile switch before another tick", !beforeAwayBack.contains(2434));
		f.open();
		f.bank.loggedOut();
		f.open();
		t.accept("saved tabs reject an offer from before logout", !f.contains("best in bank", 4151) && f.contains("my potions", 2434));
		f.settings.enabledTabs = false;
		f.open();
		f.headers();
		t.accept("saved tabs safely release filters and use fallback when Tag Tabs are off",
			f.tags.registered.isEmpty() && f.bank.outfitIconBounds() != null && f.bank.prePotIconBounds() != null);

		SavedFixture replacement = new SavedFixture();
		replacement.list("gear,pre-pot,food");
		replacement.profiles.setConfiguration("banktags", "icon_gear", "2");
		replacement.profiles.setConfiguration("banktags", "layout_food", "315,-1,379");
		replacement.writer.prepare();
		replacement.answer.accept(R02SavedBankTabs.Choice.REPLACE);
		replacement.list("gear,pre-pot,food,new");
		replacement.open();
		t.accept("saved tabs request fresh consent if the replace-all list changes", replacement.list().endsWith(",new"));
		replacement.answer.accept(R02SavedBankTabs.Choice.REPLACE);
		replacement.open();
		t.accept("saved tabs replace only after approval and reserve backed-up names",
			replacement.list().equals("tpt pre-pot,best in bank") && replacement.data("icon_gear").equals("2"));
		replacement.profiles.unsetConfiguration("banktags", "layout_food");
		replacement.profiles.setConfiguration(R02SavedBankTabs.GROUP, R02SavedBankTabs.RESTORE_PERSONAL, "true");
		replacement.writer.beforeBankInit();
		t.accept("saved tabs defer restore while the current list is still held", replacement.list().equals("tpt pre-pot,best in bank"));
		replacement.open();
		t.accept("saved tabs restore original order, icon and layout from backup",
			replacement.list().equals("gear,pre-pot,food,new,tpt pre-pot,best in bank")
				&& "2".equals(replacement.data("icon_gear")) && "315,-1,379".equals(replacement.data("layout_food")));
		replacement.writer.stop();
		t.accept("saved tabs release every predicate on disable without removing personal metadata", replacement.tags.registered.isEmpty()
			&& replacement.list().startsWith("gear,pre-pot,food,new"));

		SavedFixture off = new SavedFixture();
		off.list("mine");
		off.writer.prepare();
		off.answer.accept(R02SavedBankTabs.Choice.OFF);
		off.open();
		t.accept("saved tabs turn off without any native configuration write", off.turnOffs == 1
			&& off.profiles.current().equals(Map.of("banktags.tagtabs", "mine")));
	}

	private static void savedOutfitRetention(BiConsumer<String, Boolean> t) {
		SavedFixture f = new SavedFixture();
		f.items = new net.runelite.api.Item[] {new net.runelite.api.Item(4151, 1), new net.runelite.api.Item(4587, 1)};
		AccountScope scope = AccountScope.of(LiveObservation.accountKey(42), 1);
		f.open();
		f.qualify();
		Instant recognized = f.capture.accepted().at;
		BankPreparation.PlanInput first = new BankPreparation.PlanInput(scope, 1, 1, "Zulrah", List.of(), recognized, false, "Zulrah");
		BankPreparation.PlanInput next = new BankPreparation.PlanInput(scope, 1, 2, "Vorkath", List.of(), recognized, false, "Vorkath");
		f.board.bestInBank(BankPreparation.State.READY, first, f.preparation(42, false, "Zulrah · Magic · Best in Bank", 4151));
		f.writer.refresh(true);
		f.plugin.openBankTag("best in bank", 1);
		f.writer.refresh(true);
		int[] initialSlots = f.plugin.layout.getLayout();
		t.accept("saved Best in Bank reserves exactly one row above the existing equipment grid",
			Arrays.stream(initialSlots, 0, BankPreparation.COLUMNS).allMatch(id -> id == -1)
				&& initialSlots[BankPreparation.COLUMNS + BankPreparation.GEAR_POSITIONS.get(0)] == 4151);
		f.client.widgets.put(R02BankNative.BANK_ITEMS, new W(new Rectangle(10, 60, 420, 90)));
		t.accept("saved Best in Bank paints the boss's centered divider in the reserved row",
			centeredDivider(draw(new R02BankIcons(f.client, f.bank))));

		f.board.bestInBank(BankPreparation.State.PENDING, next, null);
		f.tick++;
		f.writer.refresh(true);
		t.accept("saved Best in Bank retains qualified installed items and their label while the next plan is pending",
			f.contains("best in bank", 4151) && f.bank.bankHeadings().equals(List.of(new BankShelf.Heading("Zulrah · Magic", 0, "Preparing Vorkath…"))));
		f.board.bestInBank(BankPreparation.State.READY, next, f.preparation(42, false, "Vorkath · Ranged · Best in Bank", 4587));
		f.tick++;
		f.writer.refresh(true);
		t.accept("saved Best in Bank adopts the ready gear and label together on the same native view",
			!f.contains("best in bank", 4151) && f.contains("best in bank", 4587) && f.bank.bankHeadings().equals(List.of(new BankShelf.Heading("Vorkath · Ranged", 0)))
				&& "best in bank".equals(f.settings.tab()) && Arrays.stream(f.plugin.layout.getLayout()).anyMatch(id -> id == 4587));
		net.runelite.api.Item[] stock = f.items;
		f.items = new net.runelite.api.Item[] {new net.runelite.api.Item(4151, 2), new net.runelite.api.Item(4587, 1)};
		for (int i = 0; i <= com.feralenterprises.raccoon.playtest.r02.host.BankTagRetention.VERIFYING_LIMIT; i++) {
			f.tick++;
			f.writer.refresh(true);
		}
		t.accept("saved Best in Bank clears gear and heading after verification expires",
			!f.contains("best in bank", 4587) && f.bank.bankHeadings().isEmpty());
		f.items = stock;
		f.tick++;
		f.writer.refresh(true);
		t.accept("saved Best in Bank does not re-adopt the expired READY publication on refresh",
			!f.contains("best in bank", 4587) && f.bank.bankHeadings().isEmpty());
		f.board.bestInBank(BankPreparation.State.PENDING, next, null);
		f.board.bestInBank(BankPreparation.State.READY, next, f.preparation(42, false, "Vorkath · Ranged · Best in Bank", 4587));
		f.tick++;
		f.writer.refresh(true);
		t.accept("saved Best in Bank rejects the same expired input republished as a new READY revision",
			!f.contains("best in bank", 4587) && f.bank.bankHeadings().isEmpty());
		f.capture.closed();
		f.qualify();
		BankPreparation.PlanInput fresh = new BankPreparation.PlanInput(scope, 1, 3, "Vorkath", List.of(),
			f.capture.accepted().at, false, "Vorkath");
		f.board.bestInBank(BankPreparation.State.READY, fresh, f.preparation(42, false, "Vorkath · Ranged · Best in Bank", 4587));
		f.writer.refresh(true);
		t.accept("saved Best in Bank accepts a new verified publication after timeout", f.contains("best in bank", 4587));
		f.board.retract();
		f.tick++;
		f.writer.refresh(true);
		t.accept("saved Best in Bank hard retraction retires gear and label with tab still present",
			!f.contains("best in bank", 4587) && f.bank.bankHeadings().isEmpty() && f.list().contains("best in bank"));
	}

	private static void savedOutfitAfterNativeInit(BiConsumer<String, Boolean> t) {
		SavedFixture f = new SavedFixture();
		f.items(3);
		f.list("Supplies");
		f.profiles.setConfiguration("banktags", "layout_supplies", "315,-1,379");
		f.open();
		f.answer.accept(R02SavedBankTabs.Choice.KEEP);
		f.open();
		f.writer.stop();
		f.restart();
		f.plugin.openBankTag("best in bank", 1);
		String list = f.list();
		f.writer.refresh(false);
		f.qualify();
		AccountScope scope = AccountScope.of(LiveObservation.accountKey(42), 1);
		BankPreparation.PlanInput fresh = new BankPreparation.PlanInput(scope, 1, 1, "Sarachnis", List.of(),
			f.capture.accepted().at, false, "Sarachnis");
		f.board.bestInBank(BankPreparation.State.READY, fresh,
			f.preparation(42, false, "Sarachnis · Melee · Best in Bank", 4151));
		f.writer.refresh(true);
		t.accept("an already loaded Best in Bank tab receives a current plan after the writer attaches",
			f.contains("best in bank", 4151) && Arrays.stream(f.plugin.layout.getLayout()).anyMatch(id -> id == 4151)
				&& f.bank.bankHeadings().equals(List.of(new BankShelf.Heading("Sarachnis · Melee", 0))));
		t.accept("late attachment leaves the native tab order and personal layout intact",
			f.list().equals(list) && "315,-1,379".equals(f.data("layout_supplies")) && !f.tags.registered.containsKey("supplies"));
	}

	private static void savedPrePotDividers(BiConsumer<String, Boolean> t) {
		SavedFixture f = new SavedFixture();
		f.items(3);
		int[] slots = new int[9];
		Arrays.fill(slots, -1);
		slots[8] = 2434;
		f.testShelf = new BankShelf(slots, List.of(new BankShelf.Heading("Teleports", 0)));
		f.open();
		f.plugin.openBankTag("pre-pot", 1);
		f.client.widgets.put(R02BankNative.BANK_ITEMS, new W(new Rectangle(10, 60, 420, 90)));
		t.accept("saved native Pre-Pot paints the same centered divider as Best in Bank",
			centeredDivider(draw(new R02BankIcons(f.client, f.bank))));
		f.plugin.layout.setItemAtPos(2434, 0);
		t.accept("saved native Pre-Pot leaves an occupied divider row clear", f.bank.bankHeadings().isEmpty());
	}

	private static void savedHeaderMode(BiConsumer<String, Boolean> t) {
		SavedFixture f = new SavedFixture();
		f.list("player gear,player supplies");
		f.writer.prepare();
		f.answer.accept(R02SavedBankTabs.Choice.KEEP);
		f.open();
		String autoOrder = f.list();
		f.profiles.setConfiguration(R02SavedBankTabs.GROUP, R02SavedBankTabs.PLACEMENT, "HEADER");
		f.headers();
		t.accept("changing placement never creates duplicate controls in an already-open bank",
			f.bank.outfitIconBounds() == null && f.bank.prePotIconBounds() == null);
		f.open();
		f.headers();
		t.accept("Header mode hides both native entries and leaves the personal rail intact",
			"player gear,player supplies".equals(f.list()) && f.bank.outfitIconBounds() != null && f.bank.prePotIconBounds() != null
				&& "2434".equals(f.data("icon_pre-pot")));
		f.writer.stop();
		f.restart();
		f.open();
		t.accept("Header mode remains active after restart", "player gear,player supplies".equals(f.list()));
		f.profiles.setConfiguration(R02SavedBankTabs.GROUP, R02SavedBankTabs.PLACEMENT, "AUTO");
		f.open();
		f.headers();
		t.accept("Auto reuses the saved tabs in their original order and removes the fallback",
			autoOrder.equals(f.list()) && f.bank.outfitIconBounds() == null && f.bank.prePotIconBounds() == null);
	}

	public static void run(BiConsumer<String, Boolean> t) {
		savedBankTabs(t);
		savedOutfitRetention(t);
		savedOutfitAfterNativeInit(t);
		savedPrePotDividers(t);
		savedHeaderMode(t);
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
		client.widgets.put(R02BankNative.BANK_MENU_BUTTON, new W(new Rectangle(36, 2, 22, 20)));
		client.widgets.put(R02BankNative.BANK_TUT, new W(new Rectangle(466, 2, 20, 20)));
		com.feralenterprises.raccoon.playtest.r02.host.BankControls.Label l = label("Best in Bank");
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
		header(t, n, client, root, title);
		viewTitles(t, n, bankTags, title, ids);
		headerRebuilds(t, n, client, root, title);
		bankTags.active = null;
		prePotHeadings(t, n, bankTags, client);
		livePrePot(t);
		replacementFailures(t);
		replacementForOutfit(t);
	}

	private static final int DOSE_FOUR = 2440, DOSE_THREE = 157, FOOD = 385, UNRELATED = 4151;

	/** Uses the real collector and native controller with explicit opening and redraw doubles. */
	private static final class LiveShelf implements BankControls.PrePotSource, R02BankNative.ReplacementUi {
		final Tags tags = new Tags();
		final Layouts layouts = new Layouts();
		final Config config = new Config();
		final Profiles profiles = new Profiles();
		final BankTags provider = new BankTags(tags, layouts, config, profiles);
		final Plugins plugins = new Plugins();
		final FakeClient client = new FakeClient();
		final W root = new W(new Rectangle(0, 0, 488, 300));
		final W items = new W(new Rectangle(10, 60, 420, 90));
		final BankCapture collector = new BankCapture();
		final R02BankNative nativeBank;
		final BankControls controls;
		final BankPreparation.Live board = new BankPreparation.Live();
		Object opening = new Object();
		BankControls.QualifiedStock stock;
		long tick;
		int redraws, plans, scrollMax = 1000;
		boolean menu, drag, exactBeforeRedraw, bothBeforeRedraw, failRedraw, writeRemembered;
		Runnable duringRedraw = () -> { };

		LiveShelf() {
			plugins.all.add(provider);
			W original = new W(new Rectangle(5, 5, 10, 10));
			original.index = 0;
			root.children = new Widget[] {original};
			client.widgets.put(R02BankNative.BANK_UNIVERSE, root);
			client.widgets.put(R02BankNative.BANK_ITEMS, items);
			client.widgets.put(R02BankNative.BANK_MENU_BUTTON, new W(new Rectangle(36, 2, 22, 20)));
			W title = new W(new Rectangle(0, 0, 488, 24));
			title.text = "The Bank of Gielinor";
			client.widgets.put(R02BankNative.BANK_TITLE, title);
			config.tab = "personal";
			layouts.saved.put("personal", new Layout("personal", new int[] {UNRELATED}));
			nativeBank = new R02BankNative(client, plugins, m -> { }, this);
			controls = new BankControls(board, nativeBank, m -> { }, this, this::plan);
			publish(Map.of(DOSE_FOUR, 3, FOOD, 8));
			controls.refresh();
			clickPrePot();
		}

		@Override public Object opening() { return opening; }
		@Override public BankControls.QualifiedStock stock() { return stock; }
		@Override public boolean interacting() { return menu || drag; }
		@Override public int maxScroll(Widget widget) { return scrollMax; }
		@Override public void scrollTo(Widget widget, int position) { ((W) widget).scrollY = position; }
		@Override public void redraw(BankTagsPlugin plugin, String name, Layout layout) {
			BankTag filter = tags.registered.get(name);
			exactBeforeRedraw = filter != null && !filter.contains(-1) && !filter.contains(UNRELATED)
				&& Arrays.stream(layout.getLayout()).filter(id -> id > 0).allMatch(filter::contains);
			bothBeforeRedraw = tags.registered.containsKey(provider.active);
			provider.active = name;
			provider.layout = layout;
			if (writeRemembered) config.tab(name);
			redraws++;
			duringRedraw.run();
			if (failRedraw) throw new IllegalStateException("simulated redraw after mutation");
		}

		void publish(Map<Integer, Integer> quantities) {
			List<BankCapture.Slot> slots = new ArrayList<>();
			quantities.forEach((id, amount) -> slots.add(new BankCapture.Slot(id, amount, true)));
			long account = client.account;
			BankCapture.Raw raw = new BankCapture.Raw(true, true, true, false, account, account, slots, slots.size());
			BankCapture.Outcome outcome = BankCapture.Outcome.STABILIZING;
			for (int i = 0; i < BankCapture.STABLE_EMPTY_READS; i++) outcome = collector.offer(raw, ++tick, Instant.ofEpochSecond(tick));
			if (outcome != BankCapture.Outcome.ACCEPTED) throw new AssertionError("test stock was not qualified");
			stock = new BankControls.QualifiedStock(opening, collector.accepted());
		}

		void read(Map<Integer, Integer> quantities) { publish(quantities); controls.refresh(); }

		private BankShelf plan(Map<Integer, Long> stock, BankShelf previous) {
			plans++;
			boolean food = stock.containsKey(FOOD), four = stock.containsKey(DOSE_FOUR), three = stock.containsKey(DOSE_THREE);
			if (previous == null && !food && !four && !three) return null;
			int[] ids = new int[56];
			Arrays.fill(ids, -1);
			List<BankShelf.Heading> headings = new ArrayList<>();
			if (food) { ids[8] = FOOD; headings.add(new BankShelf.Heading("Food", 0)); }
			if (four || three) {
				ids[24] = four ? DOSE_FOUR : DOSE_THREE;
				if (four && three) ids[25] = DOSE_THREE;
				headings.add(new BankShelf.Heading("Melee", 2));
			}
			return new BankShelf(ids, headings, List.of(1, 1));
		}

		void clickPrePot() {
			W button = ours(root).stream().filter(w -> "Show Pre-pot".equals(w.actions.get(0))).findFirst().orElse(null);
			op(button, 1);
		}

		boolean slotsHave(int id) { return provider.layout != null && Arrays.stream(provider.layout.getLayout()).anyMatch(i -> i == id); }
		boolean released() { return tags.registered.isEmpty() && !nativeBank.viewShown(BankControls.PRE_POT_VIEW); }
	}

	private static void livePrePot(BiConsumer<String, Boolean> t) {
		LiveShelf h = new LiveShelf();
		t.accept("live Pre-Pot: opens with verified stock and two headings", h.slotsHave(DOSE_FOUR) && h.nativeBank.bankHeadings().size() == 2);
		int plans = h.plans;
		for (int i = 0; i < 100; i++) h.controls.refresh();
		t.accept("live Pre-Pot: 100 unchanged refreshes do no planning or redraw", h.plans == plans && h.redraws == 0);
		h.read(Map.of(DOSE_FOUR, 2, FOOD, 8, UNRELATED, 1));
		t.accept("live Pre-Pot: quantity-only and unrelated changes keep the layout", h.redraws == 0);
		String old = h.provider.active, remembered = h.config.tab();
		h.layouts.saved.put(old, new Layout(old, h.provider.layout.getLayout().clone()));
		h.items.scrollY = 180;
		h.menu = true;
		h.read(Map.of(DOSE_FOUR, 2, DOSE_THREE, 1, FOOD, 8));
		h.menu = false;
		h.drag = true;
		h.read(Map.of(DOSE_THREE, 1, FOOD, 8));
		t.accept("live Pre-Pot: menu and drag defer redraw and hide unverifiable headings",
			h.redraws == 0 && h.slotsHave(DOSE_FOUR) && h.nativeBank.bankHeadings().isEmpty());
		h.drag = false;
		h.duringRedraw = h.controls::refresh;
		h.controls.refresh();
		t.accept("live Pre-Pot: one redraw uses the newest exact dose, with both filters held during redraw",
			h.redraws == 1 && !h.slotsHave(DOSE_FOUR) && h.slotsHave(DOSE_THREE)
				&& h.exactBeforeRedraw && h.bothBeforeRedraw && h.tags.registered.size() == 1);
		t.accept("live Pre-Pot: synchronous reentry never closes the bank or duplicates replacement",
			h.provider.closes == 0 && remembered.equals(h.config.tab()) && h.items.scrollY == 180
				&& !h.layouts.saved.containsKey(old) && h.layouts.saved.containsKey("personal"));
		BankControls.QualifiedStock older = h.stock;
		h.stock = null;
		h.controls.refresh();
		t.accept("live Pre-Pot: unknown stock holds the layout without headings", h.redraws == 1 && h.nativeBank.bankHeadings().isEmpty());
		h.scrollMax = 37;
		h.read(Map.of());
		t.accept("live Pre-Pot: verified last withdrawal clears slots and clamps scroll",
			h.redraws == 2 && !h.slotsHave(DOSE_THREE) && !h.slotsHave(FOOD) && h.items.scrollY == 37 && h.nativeBank.bankHeadings().isEmpty());
		h.stock = older;
		h.controls.refresh();
		t.accept("live Pre-Pot: stale capture cannot restore the withdrawn dose", h.redraws == 2 && !h.slotsHave(DOSE_THREE));
		h.read(Map.of(DOSE_FOUR, 1));
		t.accept("live Pre-Pot: refill restores the same category position and only its heading",
			h.redraws == 3 && h.provider.layout.getLayout()[24] == DOSE_FOUR && h.provider.layout.getLayout()[8] == -1
				&& h.nativeBank.bankHeadings().size() == 1);
		h.provider.layout.getLayout()[0] = UNRELATED;
		h.controls.refresh();
		t.accept("live Pre-Pot: mutating native positions suppresses headings without rebuilding",
			h.redraws == 3 && h.nativeBank.bankHeadings().isEmpty() && h.provider.layout.getLayout()[0] == UNRELATED);
		h.controls.stop();
		t.accept("live Pre-Pot: shutdown restores personal remembered tab and releases filters",
			h.released() && "personal".equals(h.config.tab()) && h.layouts.saved.containsKey("personal"));
	}

	private static void replacementFailures(BiConsumer<String, Boolean> t) {
		LiveShelf foreign = new LiveShelf();
		Layout alien = new Layout(foreign.provider.active, new int[] {UNRELATED});
		foreign.provider.layout = alien;
		foreign.read(Map.of(DOSE_THREE, 1));
		t.accept("live Pre-Pot: foreign same-name layout is never closed", foreign.provider.closes == 0
			&& foreign.provider.layout == alien && foreign.released() && foreign.nativeBank.bankHeadings().isEmpty());
		LiveShelf hop = new LiveShelf();
		hop.opening = new Object();
		hop.controls.refresh();
		t.accept("live Pre-Pot: same-kind hop retires opening without reopening", hop.released() && hop.provider.active == null && hop.redraws == 0);
		LiveShelf account = new LiveShelf();
		account.client.account = 43;
		account.read(Map.of(DOSE_THREE, 1));
		account.client.account = 42;
		account.opening = new Object();
		account.controls.refresh();
		t.accept("live Pre-Pot: A-B-A account transition does not reuse opening authority", account.released() && account.redraws == 0);
		LiveShelf pin = new LiveShelf();
		pin.client.widgets.put(R02BankNative.BANKPIN_UNIVERSE, new W(new Rectangle(1, 1)));
		pin.controls.refresh();
		pin.client.widgets.remove(R02BankNative.BANKPIN_UNIVERSE);
		pin.controls.refresh();
		t.accept("live Pre-Pot: PIN and reopen leave no active preparation view", pin.released() && pin.provider.active == null);
		LiveShelf closing = new LiveShelf();
		closing.root.hidden = true;
		closing.controls.refresh();
		closing.root.hidden = false;
		closing.opening = new Object();
		closing.controls.refresh();
		t.accept("live Pre-Pot: close/reopen clears the old layout and headings",
			closing.released() && closing.nativeBank.bankHeadings().isEmpty() && closing.redraws == 0);
		LiveShelf disabled = new LiveShelf();
		disabled.plugins.enabled = false;
		disabled.controls.refresh();
		t.accept("live Pre-Pot: disabled provider releases without driving the stopped plugin", disabled.released() && disabled.provider.closes == 0);
		LiveShelf profile = new LiveShelf();
		profile.profiles.profile = new ConfigProfile();
		profile.config.tab = "other-profile";
		profile.read(Map.of(DOSE_THREE, 1));
		t.accept("live Pre-Pot: profile retirement preserves the other remembered tab",
			profile.released() && profile.provider.closes == 0 && "other-profile".equals(profile.config.tab));
		LiveShelf registration = new LiveShelf();
		registration.tags.failRegister = true;
		registration.read(Map.of(DOSE_THREE, 1));
		t.accept("live Pre-Pot: partial registration retires both generations before redraw",
			registration.released() && registration.redraws == 0 && registration.provider.active == null);
		LiveShelf redraw = new LiveShelf();
		redraw.failRedraw = true;
		redraw.tags.failUnregister = true;
		redraw.read(Map.of(DOSE_THREE, 1));
		t.accept("live Pre-Pot: partial redraw fails closed and holds both filters for retry",
			redraw.provider.active == null && redraw.tags.registered.size() == 2 && redraw.nativeBank.bankHeadings().isEmpty());
		redraw.tags.failUnregister = false;
		redraw.controls.refresh();
		t.accept("live Pre-Pot: cleanup retry releases both filters once and restores prior tab",
			redraw.released() && redraw.provider.closes == 1 && "personal".equals(redraw.config.tab()));
		LiveShelf expired = new LiveShelf();
		expired.duringRedraw = () -> expired.opening = new Object();
		expired.read(Map.of(DOSE_THREE, 1));
		t.accept("live Pre-Pot: authority revoked during redraw retires the replacement", expired.released() && expired.provider.active == null);
		LiveShelf remembers = new LiveShelf();
		remembers.writeRemembered = true;
		remembers.read(Map.of(DOSE_THREE, 1));
		t.accept("live Pre-Pot: a redraw that writes the remembered tab is refused and restores custody",
			remembers.released() && "personal".equals(remembers.config.tab()));
	}

	private static void replacementForOutfit(BiConsumer<String, Boolean> t) {
		LiveShelf h = new LiveShelf();
		var item = new CombatAdvisor.Cell(CombatAdvisor.Cell.Kind.OWNED, DOSE_FOUR, 1, DOSE_FOUR, "Fixture", "");
		h.board.offer(BankPreparation.of(LiveObservation.accountKey(42), 1, null, "Fixture",
			java.util.Collections.nCopies(11, item), java.util.Collections.nCopies(28, item), null));
		h.controls.refresh();
		try { Thread.sleep(200); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
		W button = ours(h.root).stream().filter(w -> "Show Best in Bank".equals(w.actions.get(0))).findFirst().orElse(null);
		op(button, 1);
		String before = h.provider.active;
		t.accept("live Pre-Pot: switching to Best in Bank removes the shelf and headings",
			before != null && before.startsWith("raccoon-outfitter-") && h.nativeBank.bankHeadings().isEmpty()
				&& h.provider.closes == 1 && h.tags.registered.size() == 1);
		if (before == null || h.provider.layout == null) return;
		BankShelf same = new BankShelf(h.provider.layout.getLayout(), List.of());
		t.accept("shared replacement: identical Outfit layout is adopted without redraw",
			h.nativeBank.replaceView("raccoon-outfitter", same, () -> true) == BankControls.Replacement.APPLIED && h.redraws == 0);
		int[] changed = same.items();
		for (int i = 0; i < changed.length; i++) if (changed[i] == DOSE_FOUR) changed[i] = DOSE_THREE;
		t.accept("shared replacement: owned Outfit can replace in place while Legacy controller is unchanged",
			h.nativeBank.replaceView("raccoon-outfitter", new BankShelf(changed, List.of()), () -> true) == BankControls.Replacement.APPLIED
				&& h.redraws == 1 && h.provider.closes == 1 && h.slotsHave(DOSE_THREE));
		h.controls.stop();
		t.accept("shared replacement: close releases the latest Outfit and restores original remembered tab",
			h.tags.registered.isEmpty() && "personal".equals(h.config.tab()) && h.provider.closes == 2);
	}

	private static void prePotHeadings(BiConsumer<String, Boolean> t, R02BankNative bank, BankTags tags, FakeClient client) {
		W items = new W(new Rectangle(10, 60, 420, 90));
		client.widgets.put(R02BankNative.BANK_ITEMS, items);
		int[] ids = new int[32];
		java.util.Arrays.fill(ids, -1);
		ids[8] = 2552;
		ids[24] = 12695;
		BankShelf shelf = new BankShelf(ids, List.of(new BankShelf.Heading("Teleports", 0), new BankShelf.Heading("Melee Boosts", 2)));
		t.accept("Pre-Pot headings: the temporary shelf opens", bank.openPrePot(shelf));
		R02BankIcons overlay = new R02BankIcons(client, bank);
		BufferedImage initial = draw(overlay);
		t.accept("Pre-Pot headings: text and rule use the reserved first row", centeredDivider(initial)
			&& !painted(initial, new Rectangle(61, 96, 350, 36)));
		t.accept("Pre-Pot headings: the second divider is clipped at the item viewport", !painted(initial, new Rectangle(61, 150, 350, 20)));
		items.scrollY = 36;
		BufferedImage scrolled = draw(overlay);
		t.accept("Pre-Pot headings: headers move with the bank and never paint over the tab bar",
			painted(scrolled, new Rectangle(395, 114, 12, 1)) && !painted(scrolled, new Rectangle(61, 35, 350, 24)));
		tags.layout.getLayout()[16] = 4151;
		t.accept("Pre-Pot headings: an occupied reserved row does not get a label", !painted(draw(overlay), new Rectangle(61, 100, 350, 30)));
		tags.layout.getLayout()[16] = -1;
		tags.active = "player-tag";
		t.accept("Pre-Pot headings: the player's own tag never gets Pre-Pot labels", !painted(draw(overlay), items.bounds));
		bank.closeView(BankControls.PRE_POT_VIEW);
		t.accept("Pre-Pot headings: closing the shelf removes its labels", bank.bankHeadings().isEmpty());
		tags.active = null;
		items.scrollY = 0;
		t.accept("Pre-Pot headings: the shelf draws again after reopening",
			bank.openPrePot(shelf) && painted(draw(overlay), new Rectangle(395, 78, 12, 1)));
		bank.closeView(BankControls.PRE_POT_VIEW);
	}

	private static boolean centeredDivider(BufferedImage image) {
		// The label is centered between both rules. The adjacent rows contain no divider paint.
		return painted(image, new Rectangle(231, 70, 20, 8))
			&& painted(image, new Rectangle(61, 78, 12, 1))
			&& painted(image, new Rectangle(395, 78, 12, 1));
	}

	private static BufferedImage draw(R02BankIcons overlay) {
		BufferedImage image = new BufferedImage(460, 200, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = image.createGraphics();
		try { overlay.render(graphics); }
		finally { graphics.dispose(); }
		return image;
	}

	private static void viewTitles(BiConsumer<String, Boolean> t, R02BankNative n, BankTags tags, W title, int[] ids) {
		var outfit = label("Best in Bank");
		var prePot = label("Pre-pot");
		String original = "The Bank of Gielinor (GE: 177M) (HA: 39.3M)";
		title.text = original;
		for (String base : List.of("raccoon-outfitter", "raccoon-pre-pot")) {
			t.accept("title: opens " + base, n.openView(base, ids));
			String ours = tags.active;
			String expected = base.endsWith("pre-pot") ? "TPT Pre-Pot" : "TPT Outfitter";
			title.text = "Tag tab <col=ff0000>" + ours + "</col> (GE: 6.93M) (HA: 787K)";
			n.showButtons(outfit, prePot, b -> { });
			String valuation = " (GE: 6.93M) (HA: 787K)";
			t.accept("title: short display name keeps the full valuation and tag identity",
				(expected + valuation).equals(title.text) && ours.equals(tags.active));
			title.text += " (GE: 6.93M)";
			n.showButtons(outfit, prePot, b -> { });
			t.accept("title: valuation refresh keeps the display name and every value",
				(expected + valuation + " (GE: 6.93M)").equals(title.text));
			n.closeView(base);
			t.accept("title: closing restores the original bank title", original.equals(title.text));
		}
		n.openView("raccoon-pre-pot", ids);
		tags.active = "player-tab";
		title.text = "Tag tab <col=ff0000>player-tab</col> (GE: 4M)";
		String playerTitle = title.text;
		n.showButtons(outfit, prePot, b -> { });
		n.closeView("raccoon-pre-pot");
		t.accept("title: another bank tag keeps its own header", playerTitle.equals(title.text));
	}

	private static boolean painted(BufferedImage image, Rectangle box) {
		for (int y = box.y; y < box.y + box.height; y++)
			for (int x = box.x; x < box.x + box.width; x++)
				if ((image.getRGB(x, y) >>> 24) != 0) return true;
		return false;
	}

	/** Ours among the root's children (never the player's widget at index 0). */
	private static List<W> ours(W root) {
		List<W> out = new ArrayList<>();
		if (root.children != null) for (int i = 1; i < root.children.length; i++) if (root.children[i] != null && !((W) root.children[i]).hidden) out.add((W) root.children[i]);
		return out;
	}

	private static void op(W w, int op) {
		op((net.runelite.api.widgets.JavaScriptCallback) w.listener[0], w, op);
	}

	private static void op(net.runelite.api.widgets.JavaScriptCallback callback, W w, int op) {
		callback.run(new net.runelite.api.ScriptEvent() {
			public Widget getSource() { return w; }
			public int getOp() { return op; }
		});
	}

	private static Rectangle textBox(W title) {
		int width = title.getFont().getTextWidth(title.text.replaceAll("<[^>]*>", ""));
		return new Rectangle(title.bounds.x + (title.bounds.width - width) / 2 - 4, title.bounds.y, width + 8, title.bounds.height);
	}

	/**
	 * NATIVE-AUDIT-002 F-08: the owner's video showed Outfit and Pre-pot over the GE/HA title and intermittently gone.
	 * The title grows after placement (valuation appended, search text), the bank is rebuilt and resized; at every step
	 * our controls must be re-placed clear of the finished title and every header widget, switch between the pair and
	 * the compact control without leftovers, and each option must dispatch the action it names (standalone Pre-pot too).
	 */
	private static void header(BiConsumer<String, Boolean> t, R02BankNative n, FakeClient client, W root, W title) throws RuntimeException {
		try { Thread.sleep(200); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
		List<com.feralenterprises.raccoon.playtest.r02.host.BankControls.Button> pressed = new ArrayList<>();
		// A realistic header: count box at the left, settings beside it, close at the right, no tutorial.
		root.bounds = new Rectangle(0, 0, 488, 300);
		title.bounds = new Rectangle(0, 0, 488, 24);
		client.widgets.put(R02BankNative.BANK_MENU_BUTTON, new W(new Rectangle(36, 2, 22, 20)));
		client.widgets.remove(R02BankNative.BANK_TUT);
		W count = new W(new Rectangle(4, 2, 30, 20)), close = new W(new Rectangle(462, 2, 22, 20));
		client.widgets.put(0x000c_0005, count);
		client.widgets.put(0x000c_0098, close); // above child 127: must still be an obstacle
		com.feralenterprises.raccoon.playtest.r02.host.BankControls.Label o = label("Best in Bank"), p = label("Pre-pot");

		title.text = "The Bank of Gielinor"; // as the game built it, before the Bank plugin's valuation
		n.showButtons(o, p, pressed::add);
		t.accept("header: bare title: the pair is shown", ours(root).size() == 2);
		Rectangle chestBox = n.outfitIconBounds(), potBox = n.prePotIconBounds();
		BufferedImage rendered = new BufferedImage(488, 24, BufferedImage.TYPE_INT_ARGB);
		var graphics = rendered.createGraphics();
		try { new R02BankIcons(client, n).render(graphics); } finally { graphics.dispose(); }
		t.accept("header: both approved images paint within their click targets",
			chestBox != null && potBox != null && painted(rendered, chestBox) && painted(rendered, potBox));
		t.accept("header: separate controls have concise menu actions",
			ours(root).stream().allMatch(w -> "".equals(w.name))
				&& ours(root).stream().anyMatch(w -> "Show Pre-pot".equals(w.actions.get(0))));
		title.text = "The Bank of Gielinor (GE: 180M) (HA: 39.3M)"; // the valuation appended
		n.showButtons(o, p, pressed::add);
		List<W> now = ours(root);
		boolean clear = !now.isEmpty();
		for (W w : now) {
			clear &= !w.bounds.intersects(textBox(title)) && !w.bounds.intersects(close.bounds) && !w.bounds.intersects(count.bounds)
				&& new Rectangle(0, 0, root.bounds.width, 24).contains(w.bounds);
		}
		t.accept("header: GE/HA title: both icons stay at the wrench, clear of the title and close button",
			clear && now.size() == 2 && now.get(0).bounds.x == 60 && now.get(1).bounds.x == 82);
		t.accept("header: GE/HA title: the valuation text is not changed", title.text.endsWith("(GE: 180M) (HA: 39.3M)"));

		// A visible bank control can occupy the wrench slot after a client rebuild.
		client.widgets.put(R02BankNative.BANK_TUT, new W(new Rectangle(60, 2, 42, 20)));
		n.showButtons(o, p, pressed::add);
		Rectangle movedChest = n.outfitIconBounds(), movedPot = n.prePotIconBounds();
		t.accept("header: blocked wrench slot still displays Best in Bank and standalone Pre-pot",
			ours(root).size() == 2 && movedChest != null && movedPot != null
				&& movedChest.x >= textBox(title).getMaxX() && movedPot.getMaxX() <= close.bounds.x);
		client.widgets.remove(R02BankNative.BANK_TUT);
		n.showButtons(o, p, pressed::add);
		Rectangle restoredChest = n.outfitIconBounds();
		t.accept("header: controls return beside the wrench when space clears",
			ours(root).size() == 2 && restoredChest != null && restoredChest.x == 60);

		// Search: the game rewrites the title; the controls follow without leftovers.
		for (String q : new String[] {"Showing items: a", "Showing items: abyssal", "Showing items: abyssal whip (GE: 3.1M) (HA: 72K)"}) {
			title.text = q;
			n.showButtons(o, p, pressed::add);
			boolean ok = true;
			for (W w : ours(root)) ok &= !w.bounds.intersects(textBox(title)) && !w.bounds.intersects(close.bounds) && new Rectangle(0, 0, root.bounds.width, 24).contains(w.bounds);
			t.accept("header: search \"" + q + "\": clear of the title and widgets", ok);
			int live = 0;
			for (int i = 1; i < root.children.length; i++) if (root.children[i] != null) live++;
			t.accept("header: search \"" + q + "\": no leftover widgets (" + live + ")", live == ours(root).size() && live <= 2);
		}

		// The long valuation reaches the second slot until the native title is given a safe lane.
		title.text = "The Bank of Gielinor (GE: 1,234,567,890) (HA: 345K)";
		n.showButtons(o, p, pressed::add);
		now = ours(root);
		Rectangle valuationChest = n.outfitIconBounds(), valuationPot = n.prePotIconBounds();
		t.accept("header: long valuation keeps both original coordinates without covering the title",
			now.size() == 2 && chestBox.equals(valuationChest) && potBox.equals(valuationPot)
				&& !valuationChest.intersects(textBox(title)) && !valuationPot.intersects(textBox(title)));
		t.accept("header: long valuation keeps two independent single-action controls",
			now.stream().anyMatch(w -> w.bounds.equals(valuationChest) && "Show Best in Bank".equals(w.actions.get(0)) && w.actions.get(1) == null)
				&& now.stream().anyMatch(w -> w.bounds.equals(valuationPot) && "Show Pre-pot".equals(w.actions.get(0)) && w.actions.get(1) == null));

		// Interactive title geometry cannot be borrowed. Stage A's alternate pair still works.
		title.interactive = true;
		n.showButtons(o, p, pressed::add);
		Rectangle alternateChest = n.outfitIconBounds(), alternatePot = n.prePotIconBounds();
		t.accept("header: unreservable valuation keeps two buttons in the clear right slot",
			alternateChest != null && alternatePot != null && alternateChest.x >= textBox(title).getMaxX()
				&& alternatePot.x == alternateChest.getMaxX() + 2 && alternatePot.getMaxX() <= close.bounds.x
				&& title.bounds.equals(new Rectangle(0, 0, 488, 24)));
		title.interactive = false;

		// A right-side bank control blocks the reserved title lane and the alternate pair.
		client.widgets.put(R02BankNative.BANK_TUT, new W(new Rectangle(414, 2, 32, 20)));
		n.showButtons(o, p, pressed::add);
		now = ours(root);
		t.accept("compact: no clear pair leaves one visible button", now.size() == 1);
		if (now.size() == 1) {
			W c = now.get(0);
			t.accept("compact: the chest has a left-click outfit and right-click Pre-pot",
				c.text == null && "Show Best in Bank".equals(c.actions.get(0)) && "Show Pre-pot".equals(c.actions.get(1)));
			t.accept("compact: the menu does not concatenate plan and shelf descriptions", "".equals(c.name));
			t.accept("compact: stays next to the settings wrench", c.bounds.x == 60 && c.bounds.getMaxX() <= textBox(title).x);
			pressed.clear();
			op(c, 1);
			try { Thread.sleep(200); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
			op(c, 2);
			t.accept("compact: option 1 opens Outfit, option 2 opens Pre-pot " + pressed, pressed.equals(java.util.Arrays.asList(
				com.feralenterprises.raccoon.playtest.r02.host.BankControls.Button.OUTFIT, com.feralenterprises.raccoon.playtest.r02.host.BankControls.Button.PRE_POT)));
		}

		// Back to a short title: the pair returns, the compact control is gone, each button dispatches its own action.
		client.widgets.remove(R02BankNative.BANK_TUT);
		title.text = "The Bank of Gielinor";
		n.showButtons(o, p, pressed::add);
		now = ours(root);
		t.accept("pair again: exactly two of ours, no compact leftover", now.size() == 2 && now.stream().anyMatch(w -> "Show Best in Bank".equals(w.actions.get(0))));
		if (now.size() == 2) {
			pressed.clear();
			try { Thread.sleep(200); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
			W outfit = now.stream().filter(w -> "Show Best in Bank".equals(w.actions.get(0))).findFirst().orElse(null), pre = now.stream().filter(w -> "Show Pre-pot".equals(w.actions.get(0))).findFirst().orElse(null);
			op(outfit, 1);
			try { Thread.sleep(200); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
			op(pre, 1);
			try { Thread.sleep(200); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
			op(outfit, 2); // a pair button has one option: a stale second op does nothing
			t.accept("pair: Outfit opens Outfit, standalone Pre-pot opens Pre-pot, no stale second option " + pressed, pressed.equals(java.util.Arrays.asList(
				com.feralenterprises.raccoon.playtest.r02.host.BankControls.Button.OUTFIT, com.feralenterprises.raccoon.playtest.r02.host.BankControls.Button.PRE_POT)));
		}

		// Bank resized narrower: re-placed inside the new header, or withdrawn, never outside it.
		root.bounds = new Rectangle(0, 0, 300, 300);
		title.bounds = new Rectangle(0, 0, 300, 24);
		close.bounds = new Rectangle(274, 2, 22, 20);
		title.text = "The Bank of Gielinor (GE: 180M) (HA: 39.3M)";
		n.showButtons(o, p, pressed::add);
		boolean inside = true;
		for (W w : ours(root)) inside &= new Rectangle(0, 0, root.bounds.width, 24).contains(w.bounds) && !w.bounds.intersects(textBox(title));
		t.accept("resize: narrower bank: inside the header and clear of the title (" + ours(root).size() + ")", inside);

		// Title hidden or the header not ready: nothing of ours is drawn.
		title.hidden = true;
		n.showButtons(o, p, pressed::add);
		t.accept("header not ready: nothing of ours remains", ours(root).isEmpty());
		title.hidden = false;
		n.removeButtons();

		// The plugin re-places after the Bank plugin appended its valuation (priority below 0) and after a search refresh.
		try {
			java.lang.reflect.Method m = R02PlaytestPlugin.class.getMethod("onScriptPostFired", net.runelite.api.events.ScriptPostFired.class);
			net.runelite.client.eventbus.Subscribe sub = m.getAnnotation(net.runelite.client.eventbus.Subscribe.class);
			t.accept("plugin: bank rebuild handled after RuneLite's Bank plugin (priority < 0)", sub != null && sub.priority() < 0);
		} catch (NoSuchMethodException e) { t.accept("plugin: onScriptPostFired exists", false); }
		t.accept("plugin: the search refresh script is handled (ScriptID 283)", R02PlaytestPlugin.BANKMAIN_SEARCH_REFRESH == 283);
	}

	private static void headerRebuilds(BiConsumer<String, Boolean> t, R02BankNative n, FakeClient client, W root, W originalTitle) {
		var outfit = label("Best in Bank");
		var prePot = label("Pre-pot");
		List<com.feralenterprises.raccoon.playtest.r02.host.BankControls.Button> manualActions = new ArrayList<>();
		root.bounds = new Rectangle(0, 0, 488, 300);
		W menu = (W) client.getWidget(R02BankNative.BANK_MENU_BUTTON);
		W close = (W) client.getWidget(0x000c_0098);
		close.bounds = new Rectangle(462, 2, 22, 20);
		menu.staleDraw = new Rectangle(420, 2, 22, 20);
		root.staleDraw = new Rectangle(0, 0, 300, 300);
		originalTitle.bounds = new Rectangle(0, 0, 488, 24);
		originalTitle.staleDraw = new Rectangle(0, 0, 300, 24);
		originalTitle.text = "Tab 1";
		n.showButtons(outfit, prePot, manualActions::add);
		Rectangle x0 = n.outfitIconBounds(), x1 = n.prePotIconBounds();
		t.accept("logical layout: stale drawn menu, title and root size cannot move the pair",
			new Rectangle(60, 2, 20, 20).equals(x0) && new Rectangle(82, 2, 20, 20).equals(x1));
		W firstOutfit = ours(root).get(0);
		String valuation = "<col=ffff00>The Bank of Gielinor</col> (GE: 1,234,567,890) (HA: 345K)";
		originalTitle.xMode = 1;
		originalTitle.widthMode = 2;
		for (String nativeText : List.of(valuation, "Tab 2", valuation, "Showing items: abyssal whip", valuation)) {
			originalTitle.text = nativeText;
			n.showButtons(outfit, prePot, manualActions::add);
			t.accept("logical layout: tab, valuation and search retain both widgets and initial coordinates",
				x0.equals(n.outfitIconBounds()) && x1.equals(n.prePotIconBounds()) && ours(root).get(0) == firstOutfit);
			t.accept("logical layout: valuation and formatting are intact", nativeText.equals(originalTitle.text));
		}
		t.accept("logical layout: only the title geometry was reserved",
			originalTitle.bounds.x >= x1.getMaxX() && textBox(originalTitle).getMaxX() <= close.bounds.x
				&& menu.bounds.equals(new Rectangle(36, 2, 22, 20)));
		n.removeButtons();
		t.accept("close: both axes and native sizing modes are restored",
			originalTitle.bounds.equals(new Rectangle(0, 0, 488, 24)) && originalTitle.xMode == 1
				&& originalTitle.widthMode == 2 && valuation.equals(originalTitle.text) && ours(root).isEmpty());

		// Reopen on a frame whose visible title is dynamic child 1, with parent-relative offsets.
		W frame = new W(new Rectangle(12, 0, 464, 24));
		frame.parent = root;
		frame.scrollX = 3;
		client.widgets.put(R02BankNative.BANK_FRAME, frame);
		W dynamic = new W(new Rectangle(3, 0, 464, 24));
		dynamic.index = 1;
		dynamic.parent = frame;
		dynamic.text = valuation;
		frame.children = new Widget[] {null, dynamic};
		originalTitle.hidden = true;
		n.showButtons(outfit, prePot, manualActions::add);
		t.accept("dynamic title: pair stays beside settings and reserves relative to the scrolled frame",
			x0.equals(n.outfitIconBounds()) && x1.equals(n.prePotIconBounds()) && dynamic.bounds.x == 95
				&& valuation.equals(dynamic.text));
		W dynamicOutfit = ours(root).get(0);
		var staleClick = (net.runelite.api.widgets.JavaScriptCallback) dynamicOutfit.listener[0];
		W rebuilt = new W(new Rectangle(3, 0, 464, 24));
		rebuilt.index = 1;
		rebuilt.parent = frame;
		rebuilt.text = valuation;
		frame.children[1] = rebuilt;
		int detachedWrites = dynamic.revalidations;
		op(dynamicOutfit, 1);
		t.accept("dynamic title: a callback from before reconstruction is ignored", manualActions.isEmpty());
		n.showButtons(outfit, prePot, manualActions::add);
		t.accept("dynamic title: reconstructed title gets its own reservation without touching its predecessor",
			x0.equals(n.outfitIconBounds()) && x1.equals(n.prePotIconBounds()) && rebuilt.bounds.x == 95
				&& dynamic.revalidations == detachedWrites);
		op(staleClick, dynamicOutfit, 1);
		W refreshedOutfit = ours(root).get(0);
		t.accept("dynamic title: the previous widget stays retired after refresh",
			refreshedOutfit != dynamicOutfit && manualActions.isEmpty());
		op(refreshedOutfit, 1);
		t.accept("dynamic title: the refreshed manual action is available", manualActions.size() == 1);

		Rectangle newer = new Rectangle(32, 0, 402, 24);
		rebuilt.bounds = newer;
		rebuilt.xMode = 2;
		n.removeButtons();
		t.accept("shutdown cleanup: preserves newer third-party geometry and its modes",
			newer.equals(rebuilt.bounds) && rebuilt.xMode == 2 && valuation.equals(rebuilt.text) && ours(root).isEmpty());

		// Resize without updating drawn bounds. The wider root still admits the preferred pair.
		client.widgets.remove(R02BankNative.BANK_FRAME);
		originalTitle.hidden = false;
		root.bounds = new Rectangle(0, 0, 520, 300);
		originalTitle.bounds = new Rectangle(0, 0, 520, 24);
		close.bounds = new Rectangle(494, 2, 22, 20);
		n.showButtons(outfit, prePot, manualActions::add);
		t.accept("resize and reopen: logical widths keep the pair fixed when the valuation fits",
			x0.equals(n.outfitIconBounds()) && x1.equals(n.prePotIconBounds()) && valuation.equals(originalTitle.text));
		W oldButton = ours(root).get(0);
		W newRoot = new W(new Rectangle(0, 0, 520, 300));
		client.widgets.put(R02BankNative.BANK_UNIVERSE, newRoot);
		int calls = manualActions.size();
		op(oldButton, 1);
		t.accept("reopen: callback from the previous bank root cannot dispatch", manualActions.size() == calls);
		n.removeButtons();
		t.accept("reopen cleanup: previous buttons are released without touching the new bank",
			ours(root).isEmpty() && newRoot.children == null);
		client.widgets.put(R02BankNative.BANK_UNIVERSE, root);
		originalTitle.bounds = new Rectangle(0, 0, 520, 24);
		originalTitle.staleDraw = null;
		root.staleDraw = null;
		menu.staleDraw = null;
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
