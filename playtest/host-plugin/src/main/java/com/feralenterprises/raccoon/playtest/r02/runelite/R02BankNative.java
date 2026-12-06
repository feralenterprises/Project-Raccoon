package com.feralenterprises.raccoon.playtest.r02.runelite;

import com.feralenterprises.raccoon.playtest.r02.host.BankControls;
import com.feralenterprises.raccoon.playtest.r02.host.BankHeaderLayout;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.shared.BankShelf;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.widgets.JavaScriptCallback;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetPositionMode;
import net.runelite.api.widgets.WidgetSizeMode;
import net.runelite.api.widgets.WidgetType;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.ConfigProfile;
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
 * <li>Writes outside our widgets: reversible native title geometry; our temporary view's display title; the temporary filter (registered, then unregistered); an exact persisted copy of OUR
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
	private static final int HEADER_DEPTH = 8;
	private static final Widget[] EMPTY_RAIL = {};
	private static final int OPTION_HIDE_TAG_NAME = 0x2; // BankTagsService.OPTION_HIDE_TAG_NAME (pinned)
	/** gameval Bankmain / BankpinKeypad component ids at the pinned RuneLite (StubSignatureCheck). */
	static final int BANK_UNIVERSE = 0x000c_0001, BANK_FRAME = 0x000c_0002, BANK_TITLE = 0x000c_0003, BANK_TUT = 0x000c_0004, BANK_MENU_BUTTON = 0x000c_006a,
		BANK_ITEMS = 0x000c_000c, BANKPIN_UNIVERSE = 0x00d5_0000;

	private final Client client;
	private final PluginManager plugins;
	private final Consumer<String> record;
	private final ReplacementUi replacementUi;

	static final String PRE_POT_PROOF = "raccoon.r02.prePotRailProof";
	static final String PROOF_TAG = "tpt pre-pot";
	static final String PROOF_GROUP = "raccoonPrePotProof";
	static final String PROOF_OWNED_KEY = "ownedTag";
	static final String PROOF_ICON_KEY = "icon_" + PROOF_TAG;
	static final int PROOF_ICON_ID = 2434;
	static final String PROOF_ICON = Integer.toString(PROOF_ICON_ID); // Prayer potion(4)
	static final int BANK_RAIL = 0x000c_0009; // RuneLite 1.13.8 InterfaceID.Bankmain.ITEMS_CONTAINER
	private final Function<Map<Integer, Long>, BankShelf> proofShelf;
	private final String proofMode;
	private Widget proofOpening;
	private ConfigManager proofConfig;
	private ConfigProfile proofProfile;
	private String proofAccount;
	private BankTagsPlugin proofPlugin;
	private TagManager proofTags;
	private Set<Integer> proofMembers = Set.of();
	private Map<Integer, Long> proofStock;
	private boolean prePotInRail;
	private volatile Object proofProfileFence = new Object();
	private Object openingProfileFence;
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
	private List<Widget> shownTitles = List.of();
	private final List<TitleReservation> titleReservations = new ArrayList<>();
	private Rectangle shownOutfit, shownPrePot;
	private boolean compact, outfitEnabled;
	static final int BANK_CHILD_SCAN = 0x9d;
	private Consumer<BankControls.Button> press;
	private long lastPress;
	private String placement = "", besideWrench = "", lastGeometry = "";

	R02BankNative(Client client, PluginManager plugins, Consumer<String> record) {
		this(client, plugins, record, null);
	}

	R02BankNative(Client client, PluginManager plugins, Consumer<String> record, ReplacementUi replacementUi) {
		this(client, plugins, record, replacementUi, null, null);
	}

	R02BankNative(Client client, PluginManager plugins, Consumer<String> record, ReplacementUi replacementUi,
			Function<Map<Integer, Long>, BankShelf> proofShelf, String mode) {
		this.client = client;
		this.plugins = plugins;
		this.proofShelf = proofShelf;
		this.proofMode = proofShelf != null && ("on".equals(mode) || "cleanup".equals(mode)) ? mode : null;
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


	void proofProfileChanged() {
		if (proofMode != null) proofProfileFence = new Object();
	}

	/** Client-thread proof path. Core Bank Tags consumes the saved list immediately after this callback. */
	void beforeBankInit() {
		if (proofMode == null) return;
		Widget opening = client.getWidget(BANK_UNIVERSE);
		if (opening == null || opening == proofOpening || nativeRailInitialized()) return;
		proofOpening = opening;
		openingProfileFence = proofProfileFence;
		proofMembers = Set.of();
		proofStock = null;
		proofProfile = null;
		proofAccount = null;
		BankTagsPlugin plugin = bankTags();
		if (plugin == null || account() == null || client.getGameState() != GameState.LOGGED_IN) return;
		Widget pin = client.getWidget(BANKPIN_UNIVERSE);
		if (pin != null && !pin.isHidden()) return;

		com.google.inject.Injector in = plugin.getInjector();
		ConfigManager config = in.getInstance(ConfigManager.class);
		ConfigProfile profile = config.getProfile();
		if (!disposable(profile)) return;
		if ("false".equalsIgnoreCase(config.getConfiguration("banktags", "useTabs"))) return;
		TagManager tags = in.getInstance(TagManager.class);
		if (!tags.getItemsForTag(PROOF_TAG).isEmpty()
				|| config.getConfiguration("banktags", "layout_" + PROOF_TAG) != null
				|| config.getConfiguration("banktags", "hidden_" + PROOF_TAG) != null) {
			record.accept("Pre-Pot proof refused: existing membership or tag metadata");
			return;
		}

		String csv = config.getConfiguration("banktags", "tagtabs");
		List<String> tabs = new ArrayList<>(csv == null || csv.isEmpty() ? List.of() : List.of(csv.split(",", -1)));
		long matches = tabs.stream().filter(tab -> PROOF_TAG.equals(standardTab(tab))).count();
		String icon = config.getConfiguration("banktags", PROOF_ICON_KEY);
		String claim = config.getConfiguration(PROOF_GROUP, PROOF_OWNED_KEY);
		boolean own = PROOF_TAG.equals(claim) && matches == 1 && tabs.contains(PROOF_TAG) && PROOF_ICON.equals(icon);
		if ("cleanup".equals(proofMode)) {
			if (!own) {
				record.accept("Pre-Pot proof cleanup refused: ownership or saved metadata changed");
				return;
			}
			tabs.remove(PROOF_TAG);
			writeProof(config, profile, "banktags", "tagtabs", tabs.isEmpty() ? null : String.join(",", tabs));
			writeProof(config, profile, "banktags", PROOF_ICON_KEY, null);
			writeProof(config, profile, PROOF_GROUP, PROOF_OWNED_KEY, null);
			record.accept("Pre-Pot proof: removed owned rail entry and icon");
			return;
		}
		if (!own && (matches != 0 || icon != null || claim != null)) {
			record.accept("Pre-Pot proof refused: normalized name collision or incomplete ownership");
			return;
		}
		if (!own) {
			// Claim, then icon, then publish. A partial write remains a conflict instead of being auto-adopted.
			writeProof(config, profile, PROOF_GROUP, PROOF_OWNED_KEY, PROOF_TAG);
			writeProof(config, profile, "banktags", PROOF_ICON_KEY, PROOF_ICON);
			tabs.add(PROOF_TAG);
			writeProof(config, profile, "banktags", "tagtabs", String.join(",", tabs));
		}
		proofConfig = config;
		proofProfile = profile;
		proofAccount = account();
		proofPlugin = plugin;
		if (proofTags != tags) {
			if (proofTags != null) proofTags.unregisterTag(PROOF_TAG);
			proofTags = tags;
			tags.registerTag(PROOF_TAG, id -> currentProofOpening() && proofMembers.contains(id));
		}
		refreshProofMembership();
		record.accept(own ? "Pre-Pot proof: rebound saved rail entry" : "Pre-Pot proof: published saved rail entry");
	}

	private static boolean disposable(ConfigProfile profile) {
		return profile != null && !profile.isSync()
			&& ("TPT Pre-Pot Proof A".equals(profile.getName()) || "TPT Pre-Pot Proof B".equals(profile.getName()));
	}

	private static String standardTab(String name) {
		return name == null ? "" : name.replaceAll("<[^>]*>", "").replace('\u00a0', ' ')
			.trim().toLowerCase(java.util.Locale.ROOT);
	}

	private void writeProof(ConfigManager config, ConfigProfile profile, String group, String key, String value) {
		if (openingProfileFence != proofProfileFence || config.getProfile() != profile || !disposable(profile))
			throw new IllegalStateException("Pre-Pot proof profile changed");
		boolean allowedKey = "banktags".equals(group) && ("tagtabs".equals(key) || PROOF_ICON_KEY.equals(key))
			|| PROOF_GROUP.equals(group) && PROOF_OWNED_KEY.equals(key);
		if (!allowedKey) throw new IllegalArgumentException("Outside Pre-Pot proof write scope");
		if (value == null) config.unsetConfiguration(group, key);
		else config.setConfiguration(group, key, value);
	}

	private boolean currentProofOpening() {
		return proofProfile != null && openingProfileFence == proofProfileFence
			&& proofConfig.getProfile() == proofProfile && disposable(proofProfile)
			&& proofAccount.equals(account()) && proofOpening == client.getWidget(BANK_UNIVERSE)
			&& bankOpen() && plugins.isPluginEnabled(proofPlugin);
	}

	private void refreshProofMembership() {
		if (!currentProofOpening()) return;
		Map<Integer, Long> stock = bankItems();
		if (stock.equals(proofStock)) return;
		BankShelf shelf = proofShelf.apply(stock);
		Set<Integer> members = new HashSet<>();
		if (shelf != null) for (int id : shelf.items()) {
			if (id > 0 && stock.containsKey(id)) members.add(id);
		}
		if (!currentProofOpening()) return;
		proofMembers = Set.copyOf(members);
		proofStock = stock;
	}

	private Widget[] railChildren() {
		Widget rail = client.getWidget(BANK_RAIL);
		return rail == null || rail.getChildren() == null ? EMPTY_RAIL : rail.getChildren();
	}

	private boolean nativeRailInitialized() {
		for (Widget child : railChildren()) {
			if (child != null && child.getActions() != null
					&& java.util.Arrays.asList(child.getActions()).contains("New tag tab")) return true;
		}
		return false;
	}

	private boolean proofRailPresent() {
		if (!currentProofOpening()) return false;
		boolean tab = false;
		boolean icon = false;
		for (Widget child : railChildren()) {
			if (child == null || !PROOF_TAG.equals(standardTab(child.getName()))) continue;
			tab |= child.getActions() != null && java.util.Arrays.asList(child.getActions()).contains("View tag tab");
			icon |= child.getItemId() == PROOF_ICON_ID;
		}
		return tab && icon;
	}

	// ------------------------------------------------------------------ buttons

	@Override public void showButtons(BankControls.Label o, BankControls.Label p, Consumer<BankControls.Button> press) {
		this.press = press;
		outfitEnabled = o.enabled;
		restoreTitles();
		Widget bank = client.getWidget(BANK_UNIVERSE);
		if (!bankOpen()) {
			proofOpening = null;
			proofMembers = Set.of();
			proofStock = null;
			clearButtonWidgets();
			return;
		}
		refreshProofMembership();
		boolean nativePrePot = proofRailPresent();
		List<Widget> titles = headerTitles(bank);
		shortenTitle(client.getWidget(BANK_TITLE));
		Rectangle bankBox = rootBounds(bank);
		BankHeaderLayout.Placement at = place(bank, bankBox, titles);
		if (at == null || at.none()) { clearButtonWidgets(); return; }
		boolean wantCompact = at.isCompact();
		if (bank != root || !sameTitles(titles) || wantCompact != compact || nativePrePot != prePotInRail || !attached(outfit)
			|| (!wantCompact && !nativePrePot && !attached(prePot))) {
			clearButtonWidgets();
			root = bank;
			compact = wantCompact;
			prePotInRail = nativePrePot;
			outfit = create(bank, BankControls.Button.OUTFIT);
			prePot = wantCompact || nativePrePot ? null : create(bank, BankControls.Button.PRE_POT);
		}
		style(outfit, at.outfit, bank, bankBox, o);
		if (wantCompact && !nativePrePot) outfit.setAction(1, action(p));
		else if (prePot != null) style(prePot, at.prePot, bank, bankBox, p);
		shownTitles = titles;
		shownOutfit = at.outfit;
		shownPrePot = at.prePot;
	}

	// Burrow BankWidgetAdapter uses the drawn root origin and current parent-relative geometry below it.
	private static Rectangle rootBounds(Widget bank) {
		Rectangle drawn = bank.getBounds();
		return drawn == null ? null : new Rectangle(drawn.x, drawn.y, bank.getWidth(), bank.getHeight());
	}

	private static Rectangle logicalBounds(Widget widget, Widget bank, Rectangle bankBox, int remaining) {
		if (widget == bank) return bankBox;
		if (widget == null || widget.isHidden() || remaining == 0) return null;
		Widget parent = widget.getParent();
		Rectangle origin = logicalBounds(parent, bank, bankBox, remaining - 1);
		return origin == null ? null : new Rectangle(origin.x + widget.getRelativeX() - parent.getScrollX(),
			origin.y + widget.getRelativeY() - parent.getScrollY(), widget.getWidth(), widget.getHeight());
	}

	private Widget dynamicTitle(Widget bank) {
		Widget frame = client.getWidget(BANK_FRAME);
		if (frame == null || frame.getParent() != bank) return null;
		Widget[] children = frame.getChildren();
		Widget title = children == null || children.length <= 1 ? null : children[1];
		return title != null && title.getIndex() == 1 && title.getParent() == frame && title.getType() == WidgetType.TEXT
			? title : null;
	}

	private List<Widget> headerTitles(Widget bank) {
		Widget title = client.getWidget(BANK_TITLE), dynamic = dynamicTitle(bank);
		List<Widget> titles = new ArrayList<>(2);
		if (title != null && !title.isHidden()) titles.add(title);
		if (dynamic != null && dynamic != title && !dynamic.isHidden()) titles.add(dynamic);
		return titles;
	}

	private static final class Pose {
		final int x, y, width, height, xMode, yMode, widthMode, heightMode;

		Pose(int x, int y, int width, int height, int xMode, int yMode, int widthMode, int heightMode) {
			this.x = x;
			this.y = y;
			this.width = width;
			this.height = height;
			this.xMode = xMode;
			this.yMode = yMode;
			this.widthMode = widthMode;
			this.heightMode = heightMode;
		}

		static Pose read(Widget w) {
			return new Pose(w.getOriginalX(), w.getOriginalY(), w.getOriginalWidth(), w.getOriginalHeight(),
				w.getXPositionMode(), w.getYPositionMode(), w.getWidthMode(), w.getHeightMode());
		}

		boolean matches(Widget w) {
			return x == w.getOriginalX() && y == w.getOriginalY()
				&& width == w.getOriginalWidth() && height == w.getOriginalHeight()
				&& xMode == w.getXPositionMode() && yMode == w.getYPositionMode()
				&& widthMode == w.getWidthMode() && heightMode == w.getHeightMode();
		}

		void apply(Widget w) {
			w.setPos(x, y, xMode, yMode);
			w.setSize(width, height, widthMode, heightMode);
			w.revalidate();
		}
	}

	private static final class TitleReservation {
		final Widget bank, title, parent;
		final Pose original, written;

		TitleReservation(Widget bank, Widget title, Widget parent, Pose original, Pose written) {
			this.bank = bank;
			this.title = title;
			this.parent = parent;
			this.original = original;
			this.written = written;
		}
	}

	private void restoreTitles() {
		for (TitleReservation r : titleReservations) {
			try {
				if (r.bank == client.getWidget(BANK_UNIVERSE) && r.title.getParent() == r.parent
					&& (r.title == client.getWidget(BANK_TITLE) || r.title == dynamicTitle(r.bank))
					&& r.written.matches(r.title)) r.original.apply(r.title);
			} catch (RuntimeException unloaded) {
				// A frame discarded by the client no longer needs its geometry restored.
			}
		}
		titleReservations.clear();
	}

	private static Rectangle titleInk(Widget title, Rectangle box) {
		String text = title.getText();
		// Ordinary valuations may contain color tags. Inline images or line breaks need native measurement.
		if (text == null || title.getFont() == null || text.contains("<img") || text.contains("<br>"))
			return new Rectangle(box.x - 4, box.y, box.width + 8, box.height);
		int width = title.getFont().getTextWidth(text.replaceAll("<[^>]*>", ""));
		int alignment = title.getXTextAlignment();
		int x = alignment == 1 ? box.x + (box.width - width) / 2 : alignment == 2 ? box.x + box.width - width : box.x;
		return new Rectangle(x - 4, box.y, width + 8, box.height);
	}

	private static boolean reservable(Widget title) {
		if (title.getType() != WidgetType.TEXT || title.getXTextAlignment() != 1 || title.hasListener()
			|| title.getClickMask() != 0 || title.getFont() == null || title.getText() == null
			|| title.getText().contains("<img") || title.getText().contains("<br>")) return false;
		String[] actions = title.getActions();
		if (actions != null) for (String action : actions) if (action != null && !action.isEmpty()) return false;
		return true;
	}

	private BankHeaderLayout.Placement place(Widget bank, Rectangle bankBox, List<Widget> titles) {
		Widget menu = client.getWidget(BANK_MENU_BUTTON);
		Rectangle settings = logicalBounds(menu, bank, bankBox, HEADER_DEPTH);
		if (bankBox == null || settings == null || settings.width <= 0 || settings.height <= 0 || titles.isEmpty())
			return reject("header not ready");

		Rectangle ink = null;
		int left = bankBox.x, right = bankBox.x + bankBox.width;
		boolean canReserve = true;
		List<Rectangle> titleBoxes = new ArrayList<>(titles.size());
		for (Widget title : titles) {
			Rectangle box = logicalBounds(title, bank, bankBox, HEADER_DEPTH);
			Rectangle parent = logicalBounds(title.getParent(), bank, bankBox, HEADER_DEPTH);
			if (box == null || parent == null || box.width <= 0 || box.height <= 0 || !bankBox.contains(box))
				return reject("header geometry");
			titleBoxes.add(box);
			Rectangle paint = titleInk(title, box);
			ink = ink == null ? paint : ink.union(paint);
			left = Math.max(left, parent.x);
			right = Math.min(right, parent.x + parent.width);
			canReserve &= reservable(title);
		}

		int top = Math.min(ink.y, settings.y);
		int bottom = Math.max(ink.y + ink.height, settings.y + settings.height);
		Rectangle row = new Rectangle(bankBox.x, top, bankBox.width, bottom - top);
		List<Rectangle> obstacles = new ArrayList<>();
		obstacles.add(settings);
		for (int i = 0; i <= BANK_CHILD_SCAN; i++) {
			int id = 0x000c_0000 | i;
			if (id != BANK_UNIVERSE && id != BANK_FRAME && id != BANK_TITLE && id != BANK_MENU_BUTTON)
				addHeaderObstacle(client.getWidget(id), bank, bankBox, row, titles, obstacles);
		}
		addDynamicObstacles(bank, bank, bankBox, row, titles, obstacles);
		addDynamicObstacles(client.getWidget(BANK_FRAME), bank, bankBox, row, titles, obstacles);
		// Prefer the settings cluster. Some frames publish MENU_BUTTON on the close side.
		Rectangle anchor = settings;
		int middle = row.x + row.width / 2;
		if (settings.x >= middle) {
			for (Rectangle obstacle : obstacles) {
				if (obstacle.getMaxX() <= middle && (anchor == settings || obstacle.getMaxX() > anchor.getMaxX()))
					anchor = obstacle;
			}
		}
		obstacles.add(new Rectangle(row.x + row.width - CLOSE_CORNER_WIDTH, row.y, CLOSE_CORNER_WIDTH, row.height));
		int startX = anchor.x + anchor.width + GAP;
		Rectangle titleLane = canReserve ? new Rectangle(left, ink.y, right - left, ink.height) : null;
		BankHeaderLayout.Placement p = BankHeaderLayout.place(row, ink, obstacles, startX,
			anchor.y, anchor.height, ICON_WIDTH, GAP, titleLane);
		if (p.none()) return reject("no room in the bank header");
		if (p.titleReservation != null) {
			for (int i = 0; i < titles.size(); i++) {
				Widget title = titles.get(i), parent = title.getParent();
				Rectangle box = titleBoxes.get(i), parentBox = logicalBounds(parent, bank, bankBox, HEADER_DEPTH);
				Pose written = new Pose(p.titleReservation.x - parentBox.x + parent.getScrollX(),
					box.y - parentBox.y + parent.getScrollY(), p.titleReservation.width, box.height,
					WidgetPositionMode.ABSOLUTE_LEFT, WidgetPositionMode.ABSOLUTE_TOP,
					WidgetSizeMode.ABSOLUTE, WidgetSizeMode.ABSOLUTE);
				titleReservations.add(new TitleReservation(bank, title, parent, Pose.read(title), written));
				written.apply(title);
			}
		}
		String geometry = "header " + row + ", title text " + ink + ", menu button " + settings + ", wrench " + anchor;
		if (!geometry.equals(lastGeometry)) { lastGeometry = geometry; record.accept("bank header geometry: " + geometry); }
		String where = p.outfit.x == startX ? "beside" : "alternate";
		if (!where.equals(besideWrench)) {
			besideWrench = where;
			if ("alternate".equals(where)) record.accept("bank controls using alternate header space");
		}
		String how = p.isCompact() ? "compact" : "placed";
		if (!how.equals(placement)) {
			placement = how;
			record.accept(p.isCompact() ? "bank controls placed in the bank header (compact: one control, both options)"
				: "bank controls placed in the bank header");
		}
		return p;
	}

	private void addDynamicObstacles(Widget parent, Widget bank, Rectangle bankBox, Rectangle row,
			List<Widget> titles, List<Rectangle> obstacles) {
		if (parent == null || parent.isHidden()) return;
		Widget[] children = parent.getChildren();
		if (children != null) for (Widget child : children)
			addHeaderObstacle(child, bank, bankBox, row, titles, obstacles);
	}

	private void addHeaderObstacle(Widget widget, Widget bank, Rectangle bankBox, Rectangle row,
			List<Widget> titles, List<Rectangle> obstacles) {
		if (widget == null || widget == outfit || widget == prePot || titles.stream().anyMatch(t -> t == widget)) return;
		Rectangle box = logicalBounds(widget, bank, bankBox, HEADER_DEPTH);
		// Wide frame pieces decorate the row. Small native or third-party controls occupy it.
		if (box != null && box.width <= 3 * ICON_WIDTH && box.height <= 2 * row.height && box.intersects(row))
			obstacles.add(box);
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
			if (e == null || e.getSource() != w || !currentHeader(w)) return;
			if (e.getOp() == 1) pressed(b);
			else if (e.getOp() == 2 && compact && !proofRailPresent() && b == BankControls.Button.OUTFIT) pressed(BankControls.Button.PRE_POT);
		});
		w.setHasListener(true);
		w.setClickMask(0); // client-only: never transmitted to the game
		w.setNoClickThrough(true);
		return w;
	}

	private void pressed(BankControls.Button b) {
		if (b == BankControls.Button.PRE_POT && proofRailPresent()) return;
		long now = System.nanoTime();
		if (now - lastPress < 150_000_000L) return; // one press, however the client reports it
		lastPress = now;
		Consumer<BankControls.Button> p = press;
		if (p != null) p.accept(b);
	}

	private static void style(Widget w, Rectangle box, Widget bank, Rectangle root, BankControls.Label label) {
		w.setPos(box.x - root.x + bank.getScrollX(), box.y - root.y + bank.getScrollY(), WidgetPositionMode.ABSOLUTE_LEFT, WidgetPositionMode.ABSOLUTE_TOP);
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
		if (root == null || root != client.getWidget(BANK_UNIVERSE) || !bankOpen() || !attached(w) || w.isHidden())
			return null;
		return logicalBounds(w, root, rootBounds(root), HEADER_DEPTH);
	}

	private boolean currentHeader(Widget button) {
		if (root == null || root != client.getWidget(BANK_UNIVERSE) || !bankOpen()) return false;
		if (!sameTitles(headerTitles(root))) return false;
		Rectangle expected = button == outfit ? shownOutfit : button == prePot ? shownPrePot : null;
		return expected != null && expected.equals(iconBounds(button));
	}

	private boolean sameTitles(List<Widget> titles) {
		if (titles.size() != shownTitles.size()) return false;
		for (int i = 0; i < titles.size(); i++) if (titles.get(i) != shownTitles.get(i)) return false;
		return true;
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
		proofProfile = null;
		proofOpening = null;
		proofMembers = Set.of();
		proofStock = null;
		try {
			if (proofTags != null) {
				proofTags.unregisterTag(PROOF_TAG);
				proofTags = null;
			}
		} finally {
			restoreTitles();
			clearButtonWidgets();
		}
	}

	private void clearButtonWidgets() {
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
		shownTitles = List.of();
		shownOutfit = null;
		shownPrePot = null;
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
		String writtenTitle;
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
			writtenTitle = old.writtenTitle;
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
		if (current == null) return;
		String tagTitle = "Tag tab <col=ff0000>" + o.name + "</col>";
		if (current.startsWith(tagTitle)) {
			current = o.displayTitle + current.substring(tagTitle.length());
			title.setText(current);
		}
		if (title == o.originalTitleWidget && (current.equals(o.displayTitle) || current.startsWith(o.displayTitle + " ")))
			o.writtenTitle = current;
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
				&& o.writtenTitle != null && o.writtenTitle.equals(title.getText())) title.setText(o.originalTitle);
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
