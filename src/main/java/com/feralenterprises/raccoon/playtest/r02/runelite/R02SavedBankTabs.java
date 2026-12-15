package com.feralenterprises.raccoon.playtest.r02.runelite;

import com.feralenterprises.raccoon.playtest.r02.host.BankCapture;
import com.feralenterprises.raccoon.playtest.r02.host.BankControls.Button;
import com.feralenterprises.raccoon.playtest.r02.host.BankTagRetention;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation;
import com.feralenterprises.raccoon.playtest.r02.shared.BankShelf;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.ConfigProfile;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.plugins.bank.BankSearch;
import net.runelite.client.plugins.banktags.BankTagsConfig;
import net.runelite.client.plugins.banktags.BankTagsPlugin;
import net.runelite.client.plugins.banktags.BankTagsService;
import net.runelite.client.plugins.banktags.TagManager;
import net.runelite.client.plugins.banktags.tabs.Layout;
import net.runelite.client.plugins.banktags.tabs.LayoutManager;
import net.runelite.client.plugins.banktags.tabs.TabManager;
import net.runelite.client.plugins.banktags.tabs.TagTab;
import net.runelite.client.util.Text;

/**
 * The saved rail uses the BiS Bank Tabs lifecycle at b77bb5e. The priority-1 bank
 * callback is the sole writer of the list so the native rail never holds a stale
 * list when Raccoon appends, replaces or restores entries.
 */
final class R02SavedBankTabs {
	static final String GROUP = "raccoonBankTabs";
	static final String PLACEMENT = "placement";
	static final String RESTORE_PERSONAL = "restorePersonal";
	static final String RESTORE_OWNED = "restoreOwned";
	private static final String BANK_TAGS = "banktags";
	private static final String LIST = "tagtabs";
	private static final String CONSENT = "consent";
	private static final String BACKUP = "personalBackup";
	private static final String DELETED = "";
	private static final List<Button> ORDER = List.of(Button.PRE_POT, Button.OUTFIT);

	enum Choice { KEEP, REPLACE, OFF }
	interface Consent { void ask(List<String> names, Consumer<Choice> answer); }

	private final R02BankNative bank;
	private final BankPreparation.Board board;
	private final Function<Map<Integer, Long>, BankShelf> supplies;
	private final Consent consent;
	private final Runnable turnOff;
	private final LongSupplier ticks;
	private final Supplier<BankCapture.Accepted> capture;
	private final Runnable beginCapture;
	private final Consumer<String> record;
	private final Map<Button, Tab> owned = new EnumMap<>(Button.class);
	private ConfigManager config;
	private ConfigProfile profile;
	private ConfigProfile asked;
	private volatile long profileEpoch;
	private long boundProfileEpoch;
	private List<String> approvedList;
	private Choice approval;
	private BankTagsPlugin plugin;
	private BankTagsService service;
	private TagManager tags;
	private LayoutManager layouts;
	private TabManager tabs;
	private BankSearch search;
	private Object opening;
	private Object loadedRailAttempt;
	private List<String> bankSnapshot = List.of();
	private Map<Integer, Long> stock;
	private BankShelf shelf;
	private String account;
	private long login;
	private long revokedVersion = -1;
	private long retiredThroughRevision = -1;
	private BankPreparation.PlanInput retiredReadyInput;
	private boolean headerPlacement;
	private String preparing;
	private BankPreparation preparation;
	private BankPreparation.Publication installed;
	private BankTagRetention.Episode retention;
	private BankCapture.Accepted beforeOpening;
	/** The account the Best in Bank icon was last chosen for in this client session (TPT-ICON-001). */
	private String iconAccount;
	private boolean refreshing;
	private boolean stopped;

	private static final class Tab {
		final Button button;
		final String name, rawName;
		Set<Integer> members = Set.of();
		TagTab nativeTab;
		Tab(Button button, String rawName) {
			this.button = button; this.rawName = rawName; this.name = Text.standardize(rawName);
		}
	}

	R02SavedBankTabs(R02BankNative bank, BankPreparation.Board board, Function<Map<Integer, Long>, BankShelf> supplies,
			Consent consent, Runnable turnOff, Consumer<String> record, LongSupplier ticks, Supplier<BankCapture.Accepted> capture, Runnable beginCapture) {
		this.bank = bank;
		this.board = board;
		this.supplies = supplies;
		this.consent = consent;
		this.turnOff = turnOff;
		this.record = record;
		this.ticks = ticks;
		this.capture = capture;
		this.beginCapture = beginCapture;
	}

	private boolean connect() {
		BankTagsPlugin next = bank.bankTags();
		if (stopped || next == null || !next.getInjector().getInstance(BankTagsConfig.class).tabs()) {
			detach();
			return false;
		}
		ConfigManager manager = next.getInjector().getInstance(ConfigManager.class);
		ConfigProfile current = manager.getProfile();
		if (current == null) return false;
		if (plugin != next || profile != current || boundProfileEpoch != profileEpoch) {
			detach();
			plugin = next;
			service = next;
			config = manager;
			profile = current;
			boundProfileEpoch = profileEpoch;
			tags = next.getInjector().getInstance(TagManager.class);
			layouts = next.getInjector().getInstance(LayoutManager.class);
			tabs = next.getInjector().getInstance(TabManager.class);
			search = next.getInjector().getInstance(BankSearch.class);
		}
		return true;
	}

	/** Can run before the first opening so a player has time to answer without reopening the bank. */
	void prepare() {
		if (!connect()) return;
		synchronized (config) {
			if (current() && !wantsHeader() && get(CONSENT) == null) ask(readList());
		}
	}

	private void ask(List<String> names) {
		if (names.isEmpty() || asked == profile || approval != null) return;
		ConfigProfile requested = profile;
		asked = requested;
		consent.ask(List.copyOf(names), choice -> {
			if (stopped || !current() || profile != requested || asked != requested) return;
			asked = null;
			if (choice == null) return;
			if (choice == Choice.OFF) { stopped = true; turnOff.run(); return; }
			approvedList = List.copyOf(names);
			approval = choice;
		});
	}

	void beforeBankInit() {
		if (!bank.bankOpen() || bank.account() == null || !connect()) return;
		if (bank.nativeRailInitialized()) {
			// A size/search/config script can invoke BANKMAIN_INIT without reloading TabManager.
			// In that case it is unsafe to publish any list change.
			return;
		}
		Object nextOpening = bank.opening();
		if (opening == nextOpening) return;
		synchronized (config) {
			if (!current()) return;
			startOpening(nextOpening);
			List<String> list = readList();
			headerPlacement = wantsHeader();
			reconcilePlacement(list);
			rebind(list);
			if (headerPlacement && get(CONSENT) == null) return;
			refreshMembers();
			String decision = get(CONSENT);
			if (decision == null && !list.isEmpty() && approval == null) {
				ask(list);
				bankSnapshot = List.copyOf(list);
				return;
			}
			if (decision == null && approval == Choice.REPLACE && !list.equals(approvedList)) {
				approval = null;
				ask(list);
				if (!list.isEmpty()) return;
			}

			boolean firstRun = decision == null;
			if (firstRun && approval == Choice.REPLACE) {
				backup(list);
				list.clear();
			}
			if (!headerPlacement && (firstRun || Boolean.parseBoolean(get(RESTORE_OWNED)))) {
				for (Button button : ORDER) {
					if (get(key(button)) == null || DELETED.equals(get(key(button)))) create(button, list);
				}
				put(RESTORE_OWNED, null);
			}
			boolean restore = Boolean.parseBoolean(get(RESTORE_PERSONAL));
			if (restore) restore(list);
			refreshMembers();
			writeLayouts();
			// Native Bank Tags has not loaded its tabs yet, so the saved icon is enough.
			syncIcon(false);
			write(BANK_TAGS, LIST, Text.toCSV(list));
			if (firstRun) put(CONSENT, "accepted");
			if (restore) put(RESTORE_PERSONAL, null);
			bankSnapshot = List.copyOf(list);
			approval = null;
		}
	}

	private void startOpening(Object nextOpening) {
		opening = nextOpening;
		account = bank.account();
		login = bank.logouts();
		stock = null;
		shelf = null;
		retirePlan();
		beforeOpening = capture.get();
		beginCapture.run();
	}

	/** Reattach persisted ownership if RuneLite hydrated its rail before this writer saw the opening. */
	private void bindLoadedRail() {
		Object nextOpening = bank.opening();
		if (nextOpening == opening || nextOpening == loadedRailAttempt || bank.account() == null || !bank.nativeRailInitialized()) return;
		loadedRailAttempt = nextOpening;
		if (wantsHeader() || get(CONSENT) == null) return;
		List<String> list = readList();
		for (Button button : ORDER) {
			String name = get(key(button));
			if (name != null && !name.isEmpty() && get(hidden(button)) == null
					&& listed(list, name) && bank.nativeRailContains(name)) bind(button, name);
			else unbind(button);
		}
		if (owned.isEmpty()) return;
		startOpening(nextOpening);
		headerPlacement = false;
		bankSnapshot = List.copyOf(list);
	}

	private boolean wantsHeader() { return R02BankTabSettings.Placement.HEADER.name().equals(get(PLACEMENT)); }

	private void reconcilePlacement(List<String> list) {
		List<String> original = List.copyOf(list);
		Map<Integer, String> restore = new java.util.TreeMap<>();
		for (Button button : ORDER) {
			String name = get(key(button));
			if (name == null || name.isEmpty()) continue;
			String location = get(hidden(button));
			if (location != null && listed(original, name)) {
				// Another tab took the name while the TPT entry was hidden.
				put(key(button), DELETED);
				put(hidden(button), null);
				continue;
			}
			if (headerPlacement) {
				for (int i = 0; i < original.size(); i++) {
					String entry = original.get(i);
					if (!Text.standardize(entry).equals(name)) continue;
					put(hidden(button), Integer.toString(i));
					list.remove(entry);
					if (name.equals(Text.standardize(value(config.getConfiguration(BANK_TAGS, "tab"))))) {
						write(BANK_TAGS, "tab", "");
					}
					break;
				}
			} else if (location != null) {
				restore.put(Integer.parseInt(location), name);
				put(hidden(button), null);
			}
		}
		restore.forEach((index, name) -> list.add(Math.max(0, Math.min(index, list.size())), name));
	}

	private void rebind(List<String> list) {
		for (Button button : ORDER) {
			String name = get(key(button));
			if (name != null && !name.isEmpty() && listed(list, name)) {
				bind(button, name);
			} else {
				unbind(button);
				if (name != null && !name.isEmpty() && get(hidden(button)) == null) put(key(button), DELETED);
			}
		}
	}

	private void create(Button button, List<String> list) {
		String label = button == Button.PRE_POT ? "pre-pot" : "best in bank";
		String name = label;
		List<String> reserved = backedUpNames();
		for (int suffix = 1; listed(list, name) || listed(reserved, name) || hasMetadata(name); suffix++) {
			name = "tpt " + label + (suffix == 1 ? "" : " " + suffix);
		}
		bind(button, name);
		put(key(button), name);
		String icon = button == Button.PRE_POT ? "2434" : Integer.toString(BankTabIcons.DEFAULT);
		write(BANK_TAGS, "icon_" + name, icon);
		if (button == Button.OUTFIT) put(generatedIcon(button), icon);
		Layout layout = new Layout(name, new int[0]);
		layouts.saveLayout(layout);
		put(generated(button), "");
		list.add(name);
	}

	private void bind(Button button, String name) {
		unbind(button);
		Tab tab = new Tab(button, name);
		owned.put(button, tab);
		net.runelite.client.plugins.banktags.BankTag filter = id -> bound() && owned.get(button) == tab && tab.members.contains(id);
		tags.registerTag(tab.name, filter);
		if (!tab.rawName.equals(tab.name)) tags.registerTag(tab.rawName, filter);
	}

	private void unbind(Button button) {
		Tab old = owned.remove(button);
		if (old != null) {
			tags.unregisterTag(old.name);
			if (!old.rawName.equals(old.name)) tags.unregisterTag(old.rawName);
		}
	}

	/** Native Rename retains the same TagTab instance. A delete, merge or import does not. */
	void configChanged(ConfigChanged change) {
		if (!BANK_TAGS.equals(change.getGroup()) || !LIST.equals(change.getKey())
				|| opening == null || !bank.onClientThread() || !bound() || !bank.nativeRailInitialized()) return;
		synchronized (config) {
			if (!bound()) return;
			List<String> next = readList();
			for (Button button : ORDER) {
				Tab tab = owned.get(button);
				if (tab == null || !listed(bankSnapshot, tab.name) || listed(next, tab.name)) continue;
				String renamed = tab.nativeTab == null ? null : Text.standardize(tab.nativeTab.getTag());
				if (renamed != null && listed(next, renamed) && !listed(bankSnapshot, renamed)
						&& tabs.getTabs().stream().anyMatch(candidate -> candidate == tab.nativeTab) && !listed(backedUpNames(), renamed)) {
					Set<Integer> items = tab.members;
					bind(button, tab.nativeTab.getTag());
					owned.get(button).nativeTab = tab.nativeTab;
					owned.get(button).members = items;
					put(key(button), renamed);
				} else {
					unbind(button);
					put(key(button), DELETED);
					put(generated(button), null);
					put(generatedIcon(button), null);
				}
			}
			bankSnapshot = List.copyOf(next);
		}
	}

	void refresh(boolean redraw) {
		if (refreshing || !connect()) return;
		if (!bank.bankOpen()) { opening = null; loadedRailAttempt = null; return; }
		refreshing = true;
		try {
			synchronized (config) {
				if (!current()) return;
				bindLoadedRail();
				if (!bound()) return;
				for (Tab tab : owned.values()) {
					tab.nativeTab = tabs.getTabs().stream().filter(t -> Text.standardize(t.getTag()).equals(tab.name)).findFirst().orElse(null);
				}
				if (!redraw || !bank.nativeRailInitialized() || bank.interacting()) return;
				boolean changed = refreshMembers();
				boolean activeLayoutChanged = writeLayouts();
				boolean iconChanged = syncIcon(true);
				// BANKMAIN_FINISHBUILDING makes native Bank Tags rebuild the rail from TagTab.iconItemId.
				if (iconChanged || active() != null && (changed || activeLayoutChanged)) search.layoutBank();
			}
		} finally {
			refreshing = false;
		}
	}

	private boolean refreshMembers() {
		Map<Integer, Long> newest = bank.bankItems();
		if (!newest.equals(stock) || shelf == null && !newest.isEmpty()) {
			shelf = newest.isEmpty() ? null : supplies.apply(newest);
			stock = newest;
		}
		refreshPlan();
		return updateMembers(Button.PRE_POT, supplySlots()) | updateMembers(Button.OUTFIT, outfit());
	}

	private void refreshPlan() {
		preparing = null;
		BankPreparation.Offered offered = board.current(account);
		BankPreparation.Publication publication = board.publication(account);
		Tab active = active();
		boolean activeOutfit = active != null && active.button == Button.OUTFIT;
		BankCapture.Accepted latest = capture.get();
		boolean qualified = latest != null && latest != beforeOpening
			&& account.equals(LiveObservation.accountKey(latest.account)) && latest.items.equals(stock);
		boolean bestInBank = publication != null && publication.source == BankPreparation.Source.BEST_IN_BANK;
		boolean freshPlan = !bestInBank || (qualified && latest.at.equals(publication.input.observedAt));
		boolean ready = offered != null && offered.version != revokedVersion && worldMatches(offered.preparation)
			&& (publication == null || (publication.revision > retiredThroughRevision
				&& publication.preparation == offered.preparation)) && freshPlan
			&& (!bestInBank || !publication.input.equals(retiredReadyInput));
		long tick = ticks.getAsLong();
		if (retention != null && activeOutfit && installed != null && worldMatches(preparation)) {
			boolean verified = qualified && (publication == null || publication.state != BankPreparation.State.READY || ready);
			BankTagRetention.Step step = retention.evaluate(tick, publication, bound(), verified, outfit());
			retention = step.next;
			switch (step.decision) {
				case HOLD_PENDING:
					if (!publication.input.targetName.isEmpty()) preparing = "Preparing " + publication.input.targetName + "…";
					return;
				case HOLD_UNVERIFIED:
					return;
				case MAINTAIN:
				case REPLACE:
					if (ready && publication == board.publication(account)) {
						preparation = publication.preparation;
						installed = publication;
						retention = step.adopted();
					}
					return;
				default:
					retiredThroughRevision = Math.max(retiredThroughRevision, installed.revision);
					if (bestInBank && publication.state == BankPreparation.State.READY && !ready) {
						retiredThroughRevision = Math.max(retiredThroughRevision, publication.revision);
						retiredReadyInput = publication.input;
					}
					retirePlan();
					return;
			}
		}
		if (!ready) { retirePlan(); return; }
		preparation = offered.preparation;
		installed = publication;
		retention = activeOutfit && bestInBank
			? new BankTagRetention.Episode(publication.authorizationEpoch, tick, publication.revision) : null;
	}

	private void retirePlan() {
		preparation = null;
		installed = null;
		retention = null;
		preparing = null;
	}

	private boolean worldMatches(BankPreparation candidate) {
		return candidate.membersWorld == null || candidate.membersWorld.equals(bank.membersWorld());
	}

	private int[] supplySlots() { return shelf == null ? null : shelf.items(); }

	private int[] outfit() { return preparation == null ? null : preparation.outfit(); }

	private boolean updateMembers(Button button, int[] slots) {
		Tab tab = owned.get(button);
		if (tab == null) return false;
		Set<Integer> next = new HashSet<>();
		if (slots != null) for (int id : slots) if (id > 0 && stock.containsKey(id)) next.add(id);
		if (next.equals(tab.members)) return false;
		tab.members = Set.copyOf(next);
		return true;
	}

	private boolean writeLayouts() {
		Tab active = bank.nativeRailInitialized() ? active() : null;
		boolean redraw = false;
		for (Tab tab : owned.values()) {
			String original = config.getConfiguration(BANK_TAGS, "layout_" + tab.name);
			if (original == null || !original.equals(get(generated(tab.button)))) continue;
			int[] next = tab.button == Button.PRE_POT ? supplySlots() : outfit();
			int offset = tab.button == Button.OUTFIT && next != null ? BankPreparation.COLUMNS : 0;
			int[] slots = next == null ? new int[0] : new int[next.length + offset];
			Arrays.fill(slots, -1);
			if (next != null) {
				for (int i = 0; i < next.length; i++) {
					if (tab.members.contains(next[i])) slots[i + offset] = next[i];
				}
			}
			slots = stripTrailingBlanks(slots);
			String csv = layoutCsv(slots);
			if (original.equals(csv)) continue;
			layouts.saveLayout(new Layout(tab.name, slots));
			put(generated(tab.button), csv);
			// Native Bank Tags is already holding this layout object. Update it in place
			// so an automatic refresh preserves the remembered tab and any chatbox input.
			Layout shown = tab == active ? plugin.getActiveLayout() : null;
			if (shown != null && tab.name.equals(Text.standardize(shown.getTag()))) {
				int[] old = shown.getLayout();
				if (original.equals(layoutCsv(stripTrailingBlanks(old)))) {
					for (int i = 0; i < Math.max(old.length, slots.length); i++) {
						shown.setItemAtPos(i < slots.length ? slots[i] : -1, i);
					}
					redraw = true;
				}
			}
		}
		return redraw;
	}

	/**
	 * TPT-ICON-001: show the encounter of the loadout actually installed in the Best in Bank tab, through the same
	 * native icon the "Change icon" option sets. The one persistent tab is kept; a player-chosen icon is never replaced.
	 *
	 * @param live true when native Bank Tags has loaded its rail, so its TagTab must change together with the config
	 * @return true when the native rail must be rebuilt to show the new icon
	 */
	private boolean syncIcon(boolean live) {
		Tab tab = owned.get(Button.OUTFIT);
		if (tab == null || account == null) return false;
		Integer want = BankTabIcons.next(installed, iconAccount == null || iconAccount.equals(account));
		if (want == null) return false;
		String key = "icon_" + tab.name;
		String current = config.getConfiguration(BANK_TAGS, key);
		if (!BankTabIcons.owns(current, get(generatedIcon(Button.OUTFIT)))) return false;
		String next = Integer.toString(want);
		TagTab shown = live ? tabs.find(tab.name) : null;
		// Without the loaded TagTab a later native save would put the old icon back; try again on the next refresh.
		if (live && shown == null) return false;
		iconAccount = account;
		if (next.equals(current) && (shown == null || shown.getIconItemId() == want)) {
			put(generatedIcon(Button.OUTFIT), next);
			return false;
		}
		write(BANK_TAGS, key, next);
		put(generatedIcon(Button.OUTFIT), next);
		if (shown == null) return false;
		shown.setIconItemId(want);
		return true;
	}

	private static int[] stripTrailingBlanks(int[] slots) {
		int end = slots.length;
		while (end > 0 && slots[end - 1] == -1) end--;
		return end == slots.length ? slots : Arrays.copyOf(slots, end);
	}

	private static String layoutCsv(int[] slots) {
		return Text.toCSV(Arrays.stream(slots).mapToObj(Integer::toString).collect(java.util.stream.Collectors.toList()));
	}

	private Tab active() {
		if (!bound()) return null;
		String name = service.getActiveTag();
		if (name == null) return null;
		for (Tab tab : owned.values()) if (tab.name.equals(Text.standardize(name))) return tab;
		return null;
	}

	List<BankShelf.Heading> activeHeadings() {
		Tab tab = active();
		if (tab == null) return List.of();
		if (tab.button == Button.PRE_POT) return shelf == null ? List.of() : shelf.headings;
		if (preparation == null || tab.members.isEmpty()) return List.of();
		String label = Text.removeTags(preparation.label).strip();
		if (installed != null && installed.source == BankPreparation.Source.BEST_IN_BANK) {
			// Keep the encounter and combat styles from the installed Outfitter plan.
			// Saved setups keep the player's full name as entered.
			int separator = label.lastIndexOf(" · Best in Bank");
			if (separator >= 0) label = label.substring(0, separator);
		}
		return label.isEmpty() ? List.of() : List.of(new BankShelf.Heading(label, 0, preparing));
	}

	Layout activeLayout() { return plugin.getActiveLayout(); }

	boolean isDeleted(Button button) { return DELETED.equals(get(key(button))); }

	boolean hasPlacement(Button button) {
		if (headerPlacement || !current() || !bank.nativeRailInitialized()) return false;
		Tab tab = owned.get(button);
		// A player deletion intentionally removes the action from the bank.
		return isDeleted(button) || tab != null && bank.nativeRailContains(tab.name);
	}

	void profileChanged() { profileEpoch++; }

	void loggedOut() {
		BankPreparation.Offered old = board.current(account);
		if (old != null) revokedVersion = old.version;
		opening = null;
		loadedRailAttempt = null;
		account = null;
		stock = null;
	}

	void stop() {
		stopped = true;
		try {
			if (bound() && active() != null && bank.bankTags() == plugin) service.closeBankTag();
		} finally {
			detach();
		}
	}

	private boolean current() { return profile != null && boundProfileEpoch == profileEpoch && config.getProfile() == profile; }
	private boolean bound() {
		return current() && opening != null && opening == bank.opening() && bank.bankOpen()
			&& account != null && account.equals(bank.account()) && login == bank.logouts();
	}

	private void detach() {
		for (Button button : ORDER) unbind(button);
		opening = null;
		loadedRailAttempt = null;
		asked = null;
		approval = null;
		approvedList = null;
		profile = null;
		plugin = null;
		bankSnapshot = List.of();
	}

	private List<String> readList() { return new ArrayList<>(Text.fromCSV(value(config.getConfiguration(BANK_TAGS, LIST)))); }

	private boolean hasMetadata(String name) {
		return config.getConfiguration(BANK_TAGS, "icon_" + name) != null
			|| config.getConfiguration(BANK_TAGS, "layout_" + name) != null || tags.isHidden(name)
			|| !tags.getItemsForTag(name).isEmpty();
	}

	private void backup(List<String> names) {
		List<String> snapshot = new ArrayList<>();
		for (String display : names) {
			String name = Text.standardize(display);
			snapshot.add(encode(display) + ":" + encode(config.getConfiguration(BANK_TAGS, "icon_" + name))
				+ ":" + encode(config.getConfiguration(BANK_TAGS, "layout_" + name)));
		}
		put(BACKUP, String.join(",", snapshot));
		// A remembered personal tab is still searchable after it leaves the rail. Do not reopen it automatically.
		if (listed(names, Text.standardize(value(config.getConfiguration(BANK_TAGS, "tab"))))) {
			write(BANK_TAGS, "tab", "");
		}
	}

	private List<String> backedUpNames() {
		List<String> names = new ArrayList<>();
		for (String saved : Text.fromCSV(value(get(BACKUP)))) names.add(decode(saved.split(":", -1)[0]));
		return names;
	}

	private void restore(List<String> list) {
		List<String> restored = new ArrayList<>();
		for (String saved : Text.fromCSV(value(get(BACKUP)))) {
			String[] fields = saved.split(":", -1);
			String display = decode(fields[0]);
			String name = Text.standardize(display);
			if (listed(list, name)) {
				record.accept("A personal Bank Tag named " + display + " is already present. Rename it before restoring the backup.");
				continue;
			}
			String icon = decode(fields[1]);
			String layout = decode(fields[2]);
			String haveIcon = config.getConfiguration(BANK_TAGS, "icon_" + name);
			String haveLayout = config.getConfiguration(BANK_TAGS, "layout_" + name);
			if ((haveIcon != null && !Objects.equals(haveIcon, icon)) || (haveLayout != null && !Objects.equals(haveLayout, layout))) {
				record.accept("Bank Tags metadata changed for " + display + ". The original remains backed up.");
				continue;
			}
			write(BANK_TAGS, "icon_" + name, icon);
			if (layout != null && haveLayout == null) {
				int[] slots = Text.fromCSV(layout).stream().mapToInt(Integer::parseInt).toArray();
				layouts.saveLayout(new Layout(name, slots));
			}
			restored.add(display);
		}
		list.addAll(0, restored);
		// Keep the backup available even when a conflicting name prevents restoration.
	}

	private void write(String group, String key, String next) {
		if (!current() || Objects.equals(next, config.getConfiguration(group, key))) return;
		if (next == null) config.unsetConfiguration(group, key);
		else config.setConfiguration(group, key, next);
	}

	private String get(String key) { return config.getConfiguration(GROUP, key); }
	private void put(String key, String next) { write(GROUP, key, next); }
	private static boolean listed(List<String> list, String name) { return list.stream().anyMatch(s -> Text.standardize(s).equals(name)); }
	private static String key(Button button) { return "owned_" + button.name(); }
	private static String hidden(Button button) { return "hiddenIndex_" + button.name(); }
	private static String generated(Button button) { return "layout_" + button.name(); }
	private static String generatedIcon(Button button) { return "icon_" + button.name(); }
	private static String value(String s) { return s == null ? "" : s; }
	private static String encode(String s) { return s == null ? "-" : Base64.getUrlEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8)); }
	private static String decode(String s) { return "-".equals(s) ? null : new String(Base64.getUrlDecoder().decode(s), StandardCharsets.UTF_8); }
}
