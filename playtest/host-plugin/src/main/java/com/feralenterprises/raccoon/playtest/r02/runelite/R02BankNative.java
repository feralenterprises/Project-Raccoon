package com.feralenterprises.raccoon.playtest.r02.runelite;

import com.feralenterprises.raccoon.playtest.r02.host.BankControls;
import com.feralenterprises.raccoon.playtest.r02.host.BankHeaderLayout;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.shared.BankShelf;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.widgets.JavaScriptCallback;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetPositionMode;
import net.runelite.api.widgets.WidgetSizeMode;
import net.runelite.api.widgets.WidgetType;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.banktags.BankTagsConfig;
import net.runelite.client.plugins.banktags.BankTagsPlugin;
import net.runelite.client.plugins.banktags.TagManager;
import net.runelite.client.plugins.banktags.tabs.Layout;
import net.runelite.client.plugins.banktags.tabs.LayoutManager;

/**
 * BIB-001.4 (PAR-05): the native half of {@link BankControls}, client thread only. Two icon buttons beside the bank's
 * own header buttons, and one temporary Bank Tags view through Bank Tags' layout API (the donor Burrow approach): a
 * membership filter registered under a unique per-open name plus an explicit layout, both released by us.
 * <p>
 * Boundaries, stated exactly (Solis review of #34):
 * <ul>
 * <li>The widgets carry client-side options ({@code setAction}) with click mask 0. When only one widget fits, it
 * carries both options. No existing menu entry is added to, changed or consumed.</li>
 * <li>Writes outside our widgets: our temporary view's display title; the temporary filter (registered, then unregistered); an exact persisted copy of OUR
 * temporary layout, if native dragging saved one, is removed; the player's remembered Bank Tags tab is written back
 * (same profile only) after closing ours. The player's own tags, tabs, layouts and items are never written.</li>
 * <li>Nothing is withdrawn, deposited, equipped or saved.</li>
 * </ul>
 * Ownership: everything needed to release a view (the plugin, its managers, the profile and the player's tab) is captured
 * when it opens, so a release works even if Bank Tags is disabled meanwhile. Each release step is idempotent; the view
 * stays ours until all of them succeeded.
 */
final class R02BankNative implements BankControls.Native {
	static final int ICON_WIDTH = 20;
	private static final int GAP = 2;
	private static final int CLOSE_CORNER_WIDTH = 26;
	private static final int OPTION_HIDE_TAG_NAME = 0x2; // BankTagsService.OPTION_HIDE_TAG_NAME (pinned)
	/** gameval Bankmain / BankpinKeypad component ids at the pinned RuneLite (StubSignatureCheck). */
	static final int BANK_UNIVERSE = 0x000c_0001, BANK_TITLE = 0x000c_0003, BANK_TUT = 0x000c_0004, BANK_MENU_BUTTON = 0x000c_006a,
		BANK_ITEMS = 0x000c_000c, BANKPIN_UNIVERSE = 0x00d5_0000;

	private final Client client;
	private final PluginManager plugins;
	private final Consumer<String> record;
	private final ReplacementUi replacementUi;
	private boolean replacing;

	/** Requires a source-approved, non-persisting redraw and client-thread interaction/scroll access. */
	interface ReplacementUi {
		boolean interacting();
		void redraw(BankTagsPlugin plugin, String name, Layout layout);
		int maxScroll(Widget items);
		void scrollTo(Widget items, int position);
	}
	/** Our two header widgets, created in the bank root; null when not shown. */
	private Widget root, outfit, prePot;
	private boolean compact, outfitEnabled;
	static final int BANK_CHILD_SCAN = 0x9d;
	private Consumer<BankControls.Button> press;
	private long lastPress;
	private String placement = "", besideWrench = "", lastGeometry = "";

	R02BankNative(Client client, PluginManager plugins, Consumer<String> record) {
		this(client, plugins, record, null);
	}

	R02BankNative(Client client, PluginManager plugins, Consumer<String> record, ReplacementUi replacementUi) {
		this.client = client;
		this.plugins = plugins;
		this.record = record;
		this.replacementUi = replacementUi;
	}

	// ------------------------------------------------------------------ state

	/** BIB-003.3: the open bank's items (client thread) for the standalone Pre-pot shelf; empty when not open. */
	@Override public java.util.Map<Integer, Long> bankItems() {
		if (!bankOpen()) return java.util.Map.of();
		net.runelite.api.ItemContainer c = client.getItemContainer(net.runelite.api.gameval.InventoryID.BANK);
		if (c == null || c.getItems() == null) return java.util.Map.of();
		java.util.Map<Integer, Long> out = new java.util.HashMap<>();
		for (net.runelite.api.Item i : c.getItems())
			if (i != null && i.getId() > 0 && i.getQuantity() > 0) out.merge(i.getId(), (long) i.getQuantity(), Long::sum);
		return out;
	}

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

	private BankTagsPlugin bankTags() {
		for (Plugin p : plugins.getPlugins())
			if (p instanceof BankTagsPlugin && plugins.isPluginEnabled(p)) return (BankTagsPlugin) p;
		return null;
	}

	// ------------------------------------------------------------------ buttons

	@Override public void showButtons(BankControls.Label o, BankControls.Label p, Consumer<BankControls.Button> press) {
		this.press = press;
		outfitEnabled = o.enabled;
		Widget bank = client.getWidget(BANK_UNIVERSE);
		Widget title = client.getWidget(BANK_TITLE);
		shortenTitle(title);
		BankHeaderLayout.Placement at = place(bank, title);
		if (at == null || at.none()) { removeButtons(); return; }
		boolean wantCompact = at.isCompact();
		if (bank != root || wantCompact != compact || !attached(outfit) || (!wantCompact && !attached(prePot))) {
			removeButtons();
			root = bank;
			compact = wantCompact;
			outfit = create(bank, BankControls.Button.OUTFIT);
			prePot = wantCompact ? null : create(bank, BankControls.Button.PRE_POT);
		}
		Rectangle r = bank.getBounds();
		style(outfit, at.outfit, r, o);
		if (wantCompact) outfit.setAction(1, action(p));
		else style(prePot, at.prePot, r, p);
	}

	/**
	 * Free space in the title bar, accounting for the title and the bank's own header controls.
	 */
	private BankHeaderLayout.Placement place(Widget bank, Widget title) {
		Widget settings = client.getWidget(BANK_MENU_BUTTON);
		Widget tutorial = client.getWidget(BANK_TUT);
		if (bank == null || bank.isHidden() || title == null || title.isHidden() || settings == null || settings.isHidden())
			return reject("header not ready");
		Rectangle header = title.getBounds(), s = settings.getBounds(), r = bank.getBounds();
		if (header == null || s == null || r == null || header.width <= 0 || s.width <= 0 || !r.contains(header)) return reject("header geometry");
		Rectangle t = tutorial != null && !tutorial.isHidden() ? tutorial.getBounds() : null;
		// Measure what is shown: colour tags (bank value plugins add <col=...>) are not drawn and take no width.
		String shown = title.getText() == null ? null : title.getText().replaceAll("<[^>]*>", "");
		int width = title.getFont() == null || shown == null ? header.width : title.getFont().getTextWidth(shown);
		Rectangle text = new Rectangle(header.x + (header.width - width) / 2 - 4, header.y, width + 8, header.height);
		java.util.List<Rectangle> obstacles = new java.util.ArrayList<>();
		// Reserve the close corner even when the frame control is absent from the static component scan.
		obstacles.add(new Rectangle(r.x + r.width - CLOSE_CORNER_WIDTH, header.y, CLOSE_CORNER_WIDTH, header.height));
		obstacles.add(s);
		if (t != null) obstacles.add(t);
		// The whole title-bar row of the bank: the counter and wrench can sit outside the (centred) title widget's box.
		Rectangle band = new Rectangle(r.x, Math.min(header.y, s.y), r.width, Math.max(header.y + header.height, s.y + s.height) - Math.min(header.y, s.y));
		for (int i = 0; i <= BANK_CHILD_SCAN; i++) {
			int id = 0x000c_0000 | i;
			if (id == BANK_UNIVERSE || id == BANK_TITLE || id == BANK_MENU_BUTTON || id == BANK_TUT) continue;
			Widget w = client.getWidget(id);
			Rectangle b = w == null || w.isHidden() ? null : w.getBounds();
			// Only icon-sized controls are obstacles (item count, tutorial, other plugins' buttons). The bar's frame and
			// background pieces are wide and only decorate; counting them kept the space beside the wrench "taken".
			if (b != null && b.width > 0 && b.height > 0 && b.intersects(band) && !b.contains(header)
				&& b.width <= 3 * ICON_WIDTH && b.height <= 2 * band.height) obstacles.add(b);
		}
		// The title widget can start right of the wrench (it is centred on the bar), which made the spot beside the
		// wrench look "outside the header" and sent the buttons to the far right. The header row runs from the wrench on.
		// The wrench is the rightmost control left of the title (after the item counter). BANK_MENU_BUTTON is the menu
		// button by the close corner in the current bank, so anchoring to it put the buttons beside the X.
		Rectangle wrench = null;
		for (Rectangle o : obstacles)
			if (o.x + o.width <= text.x && o.x < r.x + r.width / 2 && o.y < band.y + band.height && o.y + o.height > band.y
				&& (wrench == null || o.x + o.width > wrench.x + wrench.width)) wrench = o;
		if (s.x + s.width <= text.x && (wrench == null || s.x + s.width > wrench.x + wrench.width)) wrench = s;
		Rectangle anchor = wrench != null ? wrench : s;
		int startX = anchor.x + anchor.width + GAP;
		Rectangle row = band;
		BankHeaderLayout.Placement p = BankHeaderLayout.place(
			row, text, obstacles, startX, s.y, s.height, ICON_WIDTH, GAP);
		String geometry = "header " + header + ", title text " + text + ", menu button " + s + ", wrench " + anchor;
		if (!geometry.equals(lastGeometry)) { lastGeometry = geometry; record.accept("bank header geometry: " + geometry); }
		if (p.outfit != null && p.outfit.x != startX && !"not-beside-wrench".equals(besideWrench)) {
			besideWrench = "not-beside-wrench";
			StringBuilder why = new StringBuilder("bank controls not beside the wrench: ");
			Rectangle want = new Rectangle(startX, s.y, ICON_WIDTH, s.height);
			if (want.intersects(text)) why.append("title text ");
			for (Rectangle o : obstacles) if (o != s && o.intersects(want)) why.append(o).append(' ');
			record.accept(why.toString().trim());
		} else if (p.outfit != null && p.outfit.x == startX) besideWrench = "beside";
		if (p.none()) { reject("no room in the bank header"); return null; }
		String how = p.isCompact() ? "compact" : "placed";
		if (!how.equals(placement)) { placement = how; record.accept(p.isCompact() ? "bank controls placed in the bank header (compact: one control, both options)" : "bank controls placed in the bank header"); }
		return p;
	}

	private BankHeaderLayout.Placement reject(String why) {
		if (!why.equals(placement)) { placement = why; record.accept("bank controls not shown: " + why); }
		return null;
	}

	private Widget create(Widget bank, BankControls.Button b) {
		Widget[] children = bank.getChildren();
		int free = children == null ? 0 : children.length;
		if (children != null) for (int i = 0; i < children.length; i++) if (children[i] == null) { free = i; break; }
		Widget w = bank.createChild(free, WidgetType.TEXT);
		w.setOnOpListener((JavaScriptCallback) e -> {
			if (e == null || e.getSource() != w || !attached(w)) return;
			if (e.getOp() == 1) pressed(b);
			else if (e.getOp() == 2 && compact && b == BankControls.Button.OUTFIT) pressed(BankControls.Button.PRE_POT);
		});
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

	private static void style(Widget w, Rectangle box, Rectangle root, BankControls.Label label) {
		w.setPos(box.x - root.x, box.y - root.y, WidgetPositionMode.ABSOLUTE_LEFT, WidgetPositionMode.ABSOLUTE_TOP);
		w.setSize(box.width, box.height, WidgetSizeMode.ABSOLUTE, WidgetSizeMode.ABSOLUTE);
		w.setAction(0, action(label));
		w.setName(""); // RuneLite displays the action alone in both mouseover and right-click menus.
		w.setHidden(false);
		w.revalidate();
	}

	Rectangle outfitIconBounds() { return iconBounds(outfit); }
	Rectangle prePotIconBounds() { return iconBounds(prePot); }
	boolean outfitEnabled() { return outfitEnabled; }

	private Rectangle iconBounds(Widget w) {
		return root == client.getWidget(BANK_UNIVERSE) && bankOpen() && attached(w) && !w.isHidden() ? w.getBounds() : null;
	}

	private static String action(BankControls.Label label) {
		return (label.open ? "Close " : label.enabled ? "Show " : "Info ") + label.text;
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

	/** A view we own, with what is needed to release it. */
	private static final class Owned {
		final String base, name;
		final BankTagsPlugin plugin;
		final TagManager tags;
		final LayoutManager layouts;
		final BankTagsConfig config;
		final net.runelite.client.config.ConfigManager configManager;
		final Object profile;
		final String previousTab;
		final Layout layout;
		final List<BankShelf.Heading> headings;
		final int[] expectedSlots;
		final Widget originalTitleWidget;
		final String originalTitle, displayTitle;
		Owned previous;
		Widget openingRoot;
		BooleanSupplier headingsCurrent;
		boolean retiring, bankTagClosed, restoreTab, copyRemoved, filterReleased;

		Owned(String base, String name, BankTagsPlugin plugin, TagManager tags, LayoutManager layouts, BankTagsConfig config,
				net.runelite.client.config.ConfigManager configManager, Object profile, String previousTab, Layout layout, Widget titleWidget,
				List<BankShelf.Heading> headings) {
			this.base = base; this.name = name; this.plugin = plugin; this.tags = tags; this.layouts = layouts; this.config = config;
			this.configManager = configManager; this.profile = profile; this.previousTab = previousTab; this.layout = layout;
			this.headings = headings;
			expectedSlots = layout.getLayout().clone();
			originalTitleWidget = titleWidget;
			originalTitle = titleWidget == null ? null : titleWidget.getText();
			displayTitle = BankControls.PRE_POT_VIEW.equals(base) ? "TPT Pre-Pot" : "TPT Outfitter";
		}

		Owned(Owned old, Layout replacement, String name, List<BankShelf.Heading> headings) {
			base = old.base; this.name = name; plugin = old.plugin; tags = old.tags; layouts = old.layouts;
			config = old.config; configManager = old.configManager; profile = old.profile; previousTab = old.previousTab;
			layout = replacement; this.headings = headings; expectedSlots = layout.getLayout().clone();
			originalTitleWidget = old.originalTitleWidget; originalTitle = old.originalTitle; displayTitle = old.displayTitle;
			openingRoot = old.openingRoot; headingsCurrent = old.headingsCurrent; previous = old;
		}
	}

	private Owned owned;
	private final java.security.SecureRandom names = new java.security.SecureRandom();
	private volatile long logouts;

	/** Plugin, on reaching the login screen (any thread). */
	void loggedOut() { logouts++; }

	@Override public long logouts() { return logouts; }

	@Override public Boolean membersWorld() {
		java.util.EnumSet<net.runelite.api.WorldType> types = client.getWorldType();
		return types == null ? null : types.contains(net.runelite.api.WorldType.MEMBERS);
	}

	@Override public boolean openView(String base, int[] itemIds) {
		return openView(base, itemIds, List.of(), null);
	}

	@Override public boolean openPrePot(BankShelf shelf) {
		return openView(BankControls.PRE_POT_VIEW, shelf.items(), shelf.headings, null);
	}

	@Override public boolean openPrePot(BankShelf shelf, BooleanSupplier headingsCurrent) {
		return replacementUi != null && openView(BankControls.PRE_POT_VIEW, shelf.items(), shelf.headings, headingsCurrent);
	}

	private boolean openView(String base, int[] itemIds, List<BankShelf.Heading> headings, BooleanSupplier headingsCurrent) {
		BankTagsPlugin plugin = bankTags();
		if (plugin == null || owned != null) return false;
		if (plugin.getActiveTag() != null) return false; // the player has a tag or setup open: never replace theirs
		com.google.inject.Injector in = plugin.getInjector();
		LayoutManager layouts = in.getInstance(LayoutManager.class);
		TagManager tags = in.getInstance(TagManager.class);
		BankTagsConfig config = in.getInstance(BankTagsConfig.class);
		net.runelite.client.config.ConfigManager configManager = in.getInstance(net.runelite.client.config.ConfigManager.class);
		// A unique name per open: TagManager's registered-filter lookup is not public at the pinned RuneLite, so no other
		// party can hold this name. A saved layout or tag of that name (never expected) still refuses with nothing changed.
		String name = availableName(base, layouts, tags);
		if (name == null) return false;
		Layout layout = new Layout(name, itemIds.clone());
		Owned o = new Owned(base, name, plugin, tags, layouts, config, configManager, configManager.getProfile(), config.tab(), layout, client.getWidget(BANK_TITLE), headings);
		o.openingRoot = client.getWidget(BANK_UNIVERSE);
		o.headingsCurrent = headingsCurrent;
		owned = o; // retain cleanup authority even if registration fails after changing the provider
		try {
			register(o, itemIds);
			plugin.openTag(name, layout, OPTION_HIDE_TAG_NAME);
		} catch (RuntimeException | Error failure) {
			try { release(o); } catch (RuntimeException ignored) { /* still owned; the controls retry the release */ }
			throw failure;
		}
		if (!name.equals(plugin.getActiveTag()) || plugin.getActiveLayout() != layout) { release(o); return false; }
		return true;
	}

	private String availableName(String base, LayoutManager layouts, TagManager tags) {
		String name = base + "-" + Long.toHexString(names.nextLong() & Long.MAX_VALUE);
		return layouts.loadLayout(name) == null && tags.getItemsForTag(name).isEmpty() ? name : null;
	}

	private static void register(Owned o, int[] items) {
		Set<Integer> members = new HashSet<>();
		for (int id : items) if (id > 0) members.add(id);
		Set<Integer> exact = Set.copyOf(members);
		o.tags.registerTag(o.name, exact::contains);
	}

	/** Swap owned layouts in one redraw. The bridge is deliberately absent from the shipping constructor. */
	@Override public BankControls.Replacement replaceView(String base, BankShelf shelf, BooleanSupplier current) {
		if (replacing || replacementUi == null) return BankControls.Replacement.DEFERRED;
		Owned old = owned;
		if (old == null || !old.base.equals(base)) return BankControls.Replacement.RETIRED;
		replacing = true;
		try {
			if (!replaceable(old, current)) return retireReplacement(old);
			int[] slots = shelf.items();
			if (java.util.Arrays.equals(slots, old.layout.getLayout()) && shelf.headings.equals(old.headings))
				return BankControls.Replacement.APPLIED;
			if (replacementUi.interacting()) return BankControls.Replacement.DEFERRED;
			Widget items = client.getWidget(BANK_ITEMS);
			if (items == null || items.isHidden()) return BankControls.Replacement.DEFERRED;
			int scroll = items.getScrollY();
			String name = availableName(base, old.layouts, old.tags);
			if (name == null) return retireReplacement(old);
			Owned next = new Owned(old, new Layout(name, slots.clone()), name, shelf.headings);
			if (!replaceable(old, current)) return retireReplacement(old);
			String remembered = old.config.tab();
			owned = next;
			register(next, slots);
			if (!replaceable(old, current)) return retireReplacement(next);
			replacementUi.redraw(next.plugin, name, next.layout);
			if (!replaceable(next, current) || !java.util.Objects.equals(remembered, next.config.tab()))
				return retireReplacement(next);
			Widget rebuilt = client.getWidget(BANK_ITEMS);
			if (rebuilt != null && !rebuilt.isHidden())
				replacementUi.scrollTo(rebuilt, Math.max(0, Math.min(scroll, replacementUi.maxScroll(rebuilt))));
			if (!replaceable(next, current)) return retireReplacement(next);
			releaseResources(old);
			if (!replaceable(next, current)) return retireReplacement(next);
			next.previous = null;
			return BankControls.Replacement.APPLIED;
		} catch (RuntimeException failure) {
			record.accept("bank replacement failed (" + failure.getClass().getSimpleName() + ")");
			return retireReplacement(owned);
		} finally {
			replacing = false;
		}
	}

	private boolean replaceable(Owned o, BooleanSupplier current) {
		return !o.retiring && bankOpen() && o.openingRoot == client.getWidget(BANK_UNIVERSE)
			&& bankTags() == o.plugin && o.configManager.getProfile() == o.profile && exactActive(o) && current.getAsBoolean()
			&& bankOpen() && o.openingRoot == client.getWidget(BANK_UNIVERSE)
			&& bankTags() == o.plugin && exactActive(o) && o.configManager.getProfile() == o.profile;
	}

	private BankControls.Replacement retireReplacement(Owned o) {
		try { release(o); }
		catch (RuntimeException failure) { record.accept("bank replacement cleanup pending retry"); }
		return BankControls.Replacement.RETIRED;
	}

	private static boolean exactActive(Owned o) {
		return o.name.equals(o.plugin.getActiveTag()) && o.plugin.getActiveLayout() == o.layout;
	}

	/** Bank Tags writes its internal identity into the title on each rebuild. Only replace our own title. */
	private void shortenTitle(Widget title) {
		Owned o = owned;
		if (o == null || title == null || title.isHidden() || !viewShown(o.base)) return;
		String current = title.getText();
		if (current != null && (current.startsWith("Tag tab <col=ff0000>" + o.name + "</col>")
				|| current.startsWith(o.displayTitle + " ("))) title.setText(o.displayTitle);
	}

	@Override public boolean viewShown(String base) {
		Owned o = owned;
		BankTagsPlugin plugin = bankTags();
		return o != null && !o.retiring && o.base.equals(base) && plugin == o.plugin && exactActive(o)
			&& (replacementUi == null || (bankOpen() && o.openingRoot == client.getWidget(BANK_UNIVERSE)
				&& o.configManager.getProfile() == o.profile));
	}

	List<BankShelf.Heading> prePotHeadings() {
		Owned o = owned;
		if (replacing || o == null || o.headings.isEmpty() || !bankOpen() || !viewShown(BankControls.PRE_POT_VIEW)
				|| (o.headingsCurrent != null && (!o.headingsCurrent.getAsBoolean()
					|| !java.util.Arrays.equals(o.expectedSlots, o.layout.getLayout())))) return List.of();
		int[] slots = o.layout.getLayout();
		int columns = BankTagsPlugin.BANK_ITEMS_PER_ROW;
		List<BankShelf.Heading> visible = new ArrayList<>(o.headings.size());
		for (BankShelf.Heading heading : o.headings) {
			int start = heading.row * columns;
			// Bank Tags can fill slots during a rebuild. Draw only where the reserved row is still empty.
			int slot = start;
			while (slot >= 0 && slot < slots.length && slot - start < columns && slots[slot] == -1) slot++;
			if (slot - start == columns) visible.add(heading);
		}
		return visible;
	}

	@Override public void closeView(String base) {
		Owned o = owned;
		if (o == null || !o.base.equals(base)) return;
		if (replacing) throw new IllegalStateException("Bank replacement is in progress");
		release(o);
	}

	@Override public void finishRetirement() {
		if (!replacing && owned != null && owned.retiring) release(owned);
	}

	/** Keep every generation until close, remembered-tab restoration and all captured cleanup steps succeed. */
	private void release(Owned o) {
		if (o == null) return;
		o.retiring = true;
		if (!o.bankTagClosed) {
			Owned active = exactActive(o) ? o : o.previous != null && exactActive(o.previous) ? o.previous : null;
			boolean sameProfile = o.configManager.getProfile() == o.profile;
			if (active != null && plugins.isPluginEnabled(o.plugin)
					&& (sameProfile || (o.previous == null && o.headingsCurrent == null && replacementUi == null))) {
				o.restoreTab = sameProfile;
				o.plugin.closeBankTag();
			}
			o.bankTagClosed = true;
		}
		if (o.restoreTab) {
			if (o.configManager.getProfile() == o.profile && o.plugin.getActiveTag() == null
					&& o.previousTab != null && !o.previousTab.isEmpty() && o.config.tab().isEmpty())
				o.config.tab(o.previousTab);
			o.restoreTab = false;
		}
		Widget title = client.getWidget(BANK_TITLE);
		if (o.plugin.getActiveTag() == null && title != null && title == o.originalTitleWidget && o.originalTitle != null
				&& o.displayTitle.equals(title.getText())) title.setText(o.originalTitle);
		releaseResources(o);
		if (o.previous != null) releaseResources(o.previous);
		if (owned == o) owned = null;
	}

	private void releaseResources(Owned o) {
		if (!o.copyRemoved) {
			// Native dragging can persist even our temporary layout: remove only an exact copy of ours (same profile).
			if (o.configManager.getProfile() == o.profile) {
				Layout saved = o.layouts.loadLayout(o.name);
				if (saved != null && java.util.Arrays.equals(saved.getLayout(), o.layout.getLayout())) o.layouts.removeLayout(o.name);
			}
			o.copyRemoved = true;
		}
		if (!o.filterReleased) {
			o.tags.unregisterTag(o.name); // the captured manager: works even if Bank Tags was disabled meanwhile
			o.filterReleased = true;
		}
	}
}
