package com.feralenterprises.raccoon.playtest.r02.runelite;

import com.feralenterprises.raccoon.playtest.r02.host.BankControls;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import java.awt.Rectangle;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.widgets.JavaScriptCallback;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetPositionMode;
import net.runelite.api.widgets.WidgetSizeMode;
import net.runelite.api.widgets.WidgetTextAlignment;
import net.runelite.api.widgets.WidgetType;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.banktags.BankTagsConfig;
import net.runelite.client.plugins.banktags.BankTagsPlugin;
import net.runelite.client.plugins.banktags.TagManager;
import net.runelite.client.plugins.banktags.tabs.Layout;
import net.runelite.client.plugins.banktags.tabs.LayoutManager;

/**
 * BIB-001.4 (PAR-05): the native half of {@link BankControls}, client thread only. Two text buttons beside the bank's
 * own header buttons, and one temporary Bank Tags view through RuneLite's public Bank Tags API (the donor Burrow
 * approach): a non-persisted membership filter plus an explicit layout, closed and unregistered by us.
 * <p>
 * Boundaries: the buttons are client-only (click mask 0; no action is ever sent to the game); no menu entry is
 * added or changed; nothing is withdrawn, deposited, equipped or saved; the player's own tags, tabs and layouts are
 * never modified (a persisted copy of OUR layout, which native dragging can create, is removed; theirs never is).
 */
final class R02BankNative implements BankControls.Native {
	private static final int BUTTON_WIDTH = 46, GAP = 3, ENABLED = 0xff981f, DISABLED = 0x8f8265, OPEN = 0x57c98f;
	private static final int OPTION_HIDE_TAG_NAME = 0x2; // BankTagsService.OPTION_HIDE_TAG_NAME (pinned)
	/** gameval Bankmain / BankpinKeypad component ids at the pinned RuneLite (StubSignatureCheck). */
	static final int BANK_UNIVERSE = 0x000c_0001, BANK_TITLE = 0x000c_0003, BANK_TUT = 0x000c_0004, BANK_MENU_BUTTON = 0x000c_006a,
		BANKPIN_UNIVERSE = 0x00d5_0000;

	private final Client client;
	private final PluginManager plugins;
	private final Consumer<String> record;
	/** Our two header widgets, created in the bank root; null when not shown. */
	private Widget root, outfit, prePot;
	private Consumer<BankControls.Button> press;
	private long lastPress;
	private String placement = "";
	/** The temporary view we opened: its layout, our registered filter, and the player's tab to restore. */
	private Layout owned;
	private String filter, previousTab;
	private Object profile;

	R02BankNative(Client client, PluginManager plugins, Consumer<String> record) {
		this.client = client;
		this.plugins = plugins;
		this.record = record;
	}

	// ------------------------------------------------------------------ state

	@Override public boolean bankOpen() {
		if (client.getGameState() != GameState.LOGGED_IN) return false;
		Widget bank = client.getWidget(BANK_UNIVERSE);
		Widget pin = client.getWidget(BANKPIN_UNIVERSE);
		return bank != null && !bank.isHidden() && (pin == null || pin.isHidden());
	}

	@Override public String account() {
		long hash = client.getAccountHash();
		return hash == -1 ? null : LiveObservation.accountKey(hash);
	}

	@Override public boolean bankTagsAvailable() { return bankTags() != null; }

	/** Red baseline: declared, not yet used by the controls. */
	@Override public Boolean membersWorld() { return null; }
	@Override public long logouts() { return 0; }
	void loggedOut() { }

	private BankTagsPlugin bankTags() {
		for (Plugin p : plugins.getPlugins())
			if (p instanceof BankTagsPlugin && plugins.isPluginEnabled(p)) return (BankTagsPlugin) p;
		return null;
	}

	// ------------------------------------------------------------------ buttons

	@Override public void showButtons(BankControls.Label o, BankControls.Label p, Consumer<BankControls.Button> press) {
		this.press = press;
		Widget bank = client.getWidget(BANK_UNIVERSE);
		Rectangle[] boxes = place(bank);
		if (boxes == null) { removeButtons(); return; }
		if (bank != root || !attached(outfit) || !attached(prePot)) {
			removeButtons();
			root = bank;
			outfit = create(bank, BankControls.Button.OUTFIT);
			prePot = create(bank, BankControls.Button.PRE_POT);
		}
		Rectangle r = bank.getBounds();
		style(outfit, boxes[0], r, o);
		style(prePot, boxes[1], r, p);
	}

	/**
	 * Two boxes beside the bank's own header buttons (settings, tutorial) inside the title bar, never over the title
	 * text or those buttons; null when the measured header has no room (nothing is drawn then).
	 */
	private Rectangle[] place(Widget bank) {
		Widget title = client.getWidget(BANK_TITLE);
		Widget settings = client.getWidget(BANK_MENU_BUTTON);
		Widget tutorial = client.getWidget(BANK_TUT);
		if (bank == null || bank.isHidden() || title == null || title.isHidden() || settings == null || settings.isHidden())
			return reject("header not ready");
		Rectangle header = title.getBounds(), s = settings.getBounds(), r = bank.getBounds();
		if (header == null || s == null || r == null || header.width <= 0 || s.width <= 0 || !r.contains(header)) return reject("header geometry");
		Rectangle t = tutorial != null && !tutorial.isHidden() ? tutorial.getBounds() : null;
		int width = title.getFont() == null || title.getText() == null ? header.width : title.getFont().getTextWidth(title.getText());
		Rectangle text = new Rectangle(header.x + (header.width - width) / 2 - 4, header.y, width + 8, header.height);
		int left = t == null ? s.x : Math.min(s.x, t.x), right = t == null ? s.x + s.width : Math.max(s.x + s.width, t.x + t.width);
		for (int x : new int[] {left - GAP - 2 * BUTTON_WIDTH - GAP, right + GAP}) {
			Rectangle a = new Rectangle(x, s.y, BUTTON_WIDTH, s.height), b = new Rectangle(x + BUTTON_WIDTH + GAP, s.y, BUTTON_WIDTH, s.height);
			Rectangle both = a.union(b);
			if (header.contains(both) && !both.intersects(text) && !both.intersects(s) && (t == null || !both.intersects(t))) {
				if (!"placed".equals(placement)) { placement = "placed"; record.accept("bank controls placed in the bank header"); }
				return new Rectangle[] {a, b};
			}
		}
		return reject("no room in the bank header");
	}

	private Rectangle[] reject(String why) {
		if (!why.equals(placement)) { placement = why; record.accept("bank controls not shown: " + why); }
		return null;
	}

	private Widget create(Widget bank, BankControls.Button b) {
		Widget[] children = bank.getChildren();
		int free = children == null ? 0 : children.length;
		if (children != null) for (int i = 0; i < children.length; i++) if (children[i] == null) { free = i; break; }
		Widget w = bank.createChild(free, WidgetType.TEXT);
		w.setOnOpListener((JavaScriptCallback) e -> { if (e != null && e.getSource() == w && e.getOp() == 1) pressed(b); });
		w.setHasListener(true);
		w.setClickMask(0); // client-only: never transmitted to the game
		w.setNoClickThrough(true);
		return w;
	}

	private void pressed(BankControls.Button b) {
		long now = System.nanoTime();
		if (now - lastPress < 150_000_000L) return; // one press, however the client reports it
		lastPress = now;
		Consumer<BankControls.Button> p = press;
		if (p != null) p.accept(b);
	}

	private static void style(Widget w, Rectangle box, Rectangle root, BankControls.Label l) {
		w.setPos(box.x - root.x, box.y - root.y, WidgetPositionMode.ABSOLUTE_LEFT, WidgetPositionMode.ABSOLUTE_TOP);
		w.setSize(box.width, box.height, WidgetSizeMode.ABSOLUTE, WidgetSizeMode.ABSOLUTE);
		w.setText(l.text);
		w.setFontId(494); // the plain 11 font RuneLite uses for small bank controls
		w.setTextColor(l.open ? OPEN : l.enabled ? ENABLED : DISABLED);
		w.setTextShadowed(true);
		w.setXTextAlignment(WidgetTextAlignment.CENTER);
		w.setYTextAlignment(WidgetTextAlignment.CENTER);
		w.setAction(0, l.open ? "Close" : l.enabled ? "Show" : "Info");
		w.setName("<col=ff9040>" + l.tooltip + "</col>");
		w.setHidden(false);
		w.revalidate();
	}

	private boolean attached(Widget w) {
		if (w == null || root == null) return false;
		Widget[] children = root.getChildren();
		int i = w.getIndex();
		return children != null && i >= 0 && i < children.length && children[i] == w;
	}

	/** Our two widgets only, identity-checked in the current child array; never another plugin's or the game's. */
	void removeButtons() {
		if (root != null) {
			Widget[] now = root.getChildren();
			if (now != null) {
				Widget[] next = now.clone();
				boolean changed = false;
				for (Widget w : new Widget[] {outfit, prePot}) {
					if (w == null) continue;
					w.setHidden(true);
					w.setOnOpListener((Object[]) null);
					w.clearActions();
					w.setHasListener(false);
					int i = w.getIndex();
					if (i >= 0 && i < next.length && next[i] == w) { next[i] = null; changed = true; }
				}
				if (changed) {
					int length = next.length;
					while (length > 0 && next[length - 1] == null) length--;
					root.setChildren(java.util.Arrays.copyOf(next, length));
				}
			}
		}
		root = null; outfit = null; prePot = null;
	}

	// ------------------------------------------------------------------ the temporary view

	@Override public boolean openView(String name, int[] itemIds) {
		BankTagsPlugin tags = bankTags();
		if (tags == null || owned != null) return false;
		if (tags.getActiveTag() != null) return false; // the player has a tag or setup open: never replace theirs
		LayoutManager layouts = tags.getInjector().getInstance(LayoutManager.class);
		TagManager tagManager = tags.getInjector().getInstance(TagManager.class);
		if (layouts.loadLayout(name) != null || !tagManager.getItemsForTag(name).isEmpty()) return false; // name in use: change nothing
		Set<Integer> members = new HashSet<>();
		for (int id : itemIds) if (id > 0) members.add(id);
		Set<Integer> exact = java.util.Collections.unmodifiableSet(members);
		Layout layout = new Layout(name, itemIds.clone());
		BankTagsConfig config = tags.getInjector().getInstance(BankTagsConfig.class);
		profile = tags.getInjector().getInstance(net.runelite.client.config.ConfigManager.class).getProfile();
		previousTab = config.tab();
		// Exact, non-persisted membership: Bank Tags filters real bank items before the layout places them, so the
		// player sees their own items (with native quantities) where the plan puts them.
		tagManager.registerTag(name, exact::contains);
		filter = name;
		owned = layout;
		try { tags.openTag(name, layout, OPTION_HIDE_TAG_NAME); }
		catch (RuntimeException | Error e) { forget(tagManager); throw e; }
		if (!name.equals(tags.getActiveTag()) || tags.getActiveLayout() != layout) { closeView(name); return false; }
		return true;
	}

	@Override public boolean viewShown(String name) {
		BankTagsPlugin tags = bankTags();
		return tags != null && owned != null && name.equals(tags.getActiveTag()) && tags.getActiveLayout() == owned;
	}

	@Override public void closeView(String name) {
		BankTagsPlugin tags = bankTags();
		if (tags == null) { owned = null; filter = null; previousTab = null; profile = null; return; }
		TagManager tagManager = tags.getInjector().getInstance(TagManager.class);
		try {
			if (owned != null) {
				LayoutManager layouts = tags.getInjector().getInstance(LayoutManager.class);
				Layout saved = layouts.loadLayout(owned.getTag());
				// Native dragging can persist even our read-only layout: remove only an exact copy of ours.
				if (saved != null && java.util.Arrays.equals(saved.getLayout(), owned.getLayout())) layouts.removeLayout(owned.getTag());
				if (name.equals(tags.getActiveTag()) && tags.getActiveLayout() == owned) {
					BankTagsConfig config = tags.getInjector().getInstance(BankTagsConfig.class);
					Object nowProfile = tags.getInjector().getInstance(net.runelite.client.config.ConfigManager.class).getProfile();
					tags.closeBankTag();
					// closeBankTag clears the remembered tab; give the player's own tab back (same profile only).
					if (nowProfile == profile && previousTab != null && !previousTab.isEmpty() && config.tab().isEmpty()) config.tab(previousTab);
				}
			}
		} finally {
			forget(tagManager);
		}
	}

	private void forget(TagManager tagManager) {
		String f = filter;
		owned = null; filter = null; previousTab = null; profile = null;
		if (f != null) tagManager.unregisterTag(f);
	}
}
