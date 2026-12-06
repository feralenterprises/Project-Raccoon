package com.feralenterprises.raccoon.playtest.r02.panel.bank;

import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.ItemDef;
import com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.host.AccountStore;
import com.feralenterprises.raccoon.playtest.r02.host.LiveSnapshots;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Bank Memory's view of one snapshot (frozen R02 {@code bankRender}). The shared bank observation of this scope is the
 * only authority: {@code CURRENT} is a verified open bank (empty when it has no items), {@code HISTORICAL} the last
 * complete capture (changes since unknown), {@code INCOMPLETE} withholds its own partial records (no ownership claim)
 * and shows only the earlier complete capture it retains, as historical (frozen {@code incompleteRetained}),
 * {@code UNAVAILABLE} awaits a capture, signed out exposes nothing. Item identity is the exact item ID; the frozen
 * catalog supplies only name, category and an illustrative price for that same ID.
 */
final class BankModel {
	enum State { POPULATED, EMPTY, HISTORICAL, AWAITING, INCOMPLETE, LOGOUT }

	static final String UNFILTERED = "All";
	static final String[] CATEGORIES = {"Materials", "Gear", "Supplies", "Other"};

	// Exact game IDs from RuneLite 1.13.8 gamevals (including certificates where listed).
	private static final Set<Integer> SPELL_RUNES = Set.of(
		554, 555, 556, 557, 558, 559, 560, 561, 562, 563, 564, 565, 566, // standard runes
		4694, 4695, 4696, 4697, 4698, 4699, // combination runes
		9075, 21880, 28929, 30843); // astral, wrath, sunfire, aether
	private static final Set<Integer> CANNON_PARTS = Set.of(
		6, 7, 8, 9, 10, 11, 12, 13, // standard
		26520, 26521, 26522, 26523, 26524, 26525, 26526, 26527); // shattered relics
	private static final Set<Integer> MACES = Set.of(
		1420, 1421, 1422, 1423, 1424, 1425, 1426, 1427, 1428, 1429, 1430, 1431, 1432, 1433, 1434, 1435,
		6527, 6539, 6601, 6602, 24417, 24498, 25641);
	private static final Set<Integer> HERBLORE_VIALS = Set.of(227, 228, 229, 230, 22446, 22447); // water, empty, blood

	enum Sort {
		ID("Item ID ↑"), NAME("Name A–Z"), QUANTITY("Quantity ↓"), VALUE("Est. value ↓");

		final String label;

		Sort(String label) { this.label = label; }
	}

	/** Frozen {@code bankRender} note for an incomplete observation that keeps the earlier complete capture. */
	static final String RETAINED_NOTE = "Incomplete capture discarded. Showing the earlier complete snapshot only; present ownership is unknown.";

	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("d MMM yyyy · HH:mm 'UTC'", Locale.UK).withZone(ZoneOffset.UTC);
	private static final DateTimeFormatter LIVE_TIME = DateTimeFormatter.ofPattern("d MMM yyyy · HH:mm:ss 'UTC'", Locale.UK).withZone(ZoneOffset.UTC);

	/** One observed item type. */
	static final class Row {
		final int id;
		final String name, category;
		final long quantity;
		final Long unitPrice;
		private String exactQuantity;

		Row(int id, String name, String category, long quantity, Long unitPrice) {
			this.id = id;
			this.name = name;
			this.category = category;
			this.quantity = quantity;
			this.unitPrice = unitPrice;
		}

		String exactQuantity() {
			if (exactQuantity == null) exactQuantity = fmt(quantity);
			return exactQuantity;
		}

		Long stackValue() { return unitPrice == null ? null : unitPrice * quantity; }
	}

	final State state;
	final String account, statusLabel, statusNote, observed, countText, countLabel, valueText, valueLabel, valueNote, accountNote,
		quantityLabel;
	/** Null when no complete observation may be shown (awaiting, incomplete with nothing retained, signed out). */
	final List<Row> items;
	final boolean current;
	/** A live game account (PLAY). */
	final boolean live;

	private BankModel(FixtureSnapshot s, Registry registry, BankInputs in) {
		account = s.scope().signedIn() ? s.scope().account() : null;
		ContainerObservation bank = account == null ? null : s.container(Container.BANK);
		ContainerState cs = bank == null ? ContainerState.UNAVAILABLE : bank.state();
		if (account == null) state = State.LOGOUT;
		else if (cs == ContainerState.CURRENT) state = bank.items().isEmpty() ? State.EMPTY : State.POPULATED;
		else if (cs == ContainerState.HISTORICAL) state = State.HISTORICAL;
		else if (cs == ContainerState.INCOMPLETE) state = State.INCOMPLETE;
		else state = State.AWAITING;
		current = state == State.POPULATED || state == State.EMPTY;
		live = s.scope().live();
		String[] info = in.states.get(state.name().toLowerCase(Locale.ROOT));
		// The complete capture this page may show: the observation itself when complete, or the earlier complete
		// capture an incomplete observation retains (always HISTORICAL). Partial quantities are never shown or totalled.
		ContainerObservation complete = current || state == State.HISTORICAL ? bank
			: state == State.INCOMPLETE ? bank.retained() : null;
		boolean capturedHere = live && LiveSnapshots.bankCapturedThisSession(bank);
		boolean restored = live && state == State.HISTORICAL && AccountStore.SAVED_SOURCE.equals(bank.source());
		statusLabel = capturedHere ? "Captured" : restored ? "Saved" : info[0];
		statusNote = capturedHere ? "Complete capture from this session. Current contents may differ."
			: restored ? "Restored from an earlier complete capture. Current contents are unknown."
			: state == State.INCOMPLETE && complete != null ? RETAINED_NOTE : info[1];
		boolean shown = complete != null;
		observed = shown ? "Last verified: " + (live ? LIVE_TIME : TIME).format(complete.observedAt()) : "Last verified: unavailable";
		if (shown) {
			List<Row> rows = new ArrayList<>();
			for (Map.Entry<Integer, Long> e : complete.items().entrySet()) rows.add(row(e.getKey(), e.getValue(), registry, in, s));
			rows.sort(Comparator.comparingInt(r -> r.id));
			items = Collections.unmodifiableList(rows);
		} else items = null;
		countText = items == null ? "Unknown" : fmt(items.size());
		countLabel = current ? "Verified item types" : items != null ? "Last seen types" : "Item types";
		if (items == null) {
			valueText = "Unknown";
			valueLabel = "Value estimate";
			valueNote = "No valuation without a complete snapshot.";
		} else {
			long value = 0;
			int priced = 0;
			for (Row r : items) if (r.unitPrice != null) { value += r.stackValue(); priced++; }
			int unpriced = items.size() - priced;
			valueText = priced > 0 || items.isEmpty() ? gp(value) : "Unknown";
			valueLabel = unpriced > 0 ? "Partial estimate" : "Value estimate";
			valueNote = (unpriced > 0 ? priced + "/" + items.size() + " types priced · " : "")
				+ (s.scope().live() ? "RuneLite Grand Exchange guide prices; unpriced items are not counted." : "Illustrative prices, not live GE values.");
		}
		accountNote = account == null ? "No active account · Offline demo"
			: (s.scope().live() ? "Live account" : "Demo account " + account) + " · " + (current ? "Current observation" : items != null ? "Last verified only" : "No verified snapshot");
		quantityLabel = current ? "Quantity" : "Last seen";
	}

	static BankModel of(FixtureSnapshot s, Registry registry, BankInputs in) { return new BankModel(s, registry, in); }

	/**
	 * Exact identity: the observed ID names the row; the catalog and registry only describe that same ID. A live account
	 * (PLAY) is named by the game client's own cache name for the ID and priced only by RuneLite's Grand Exchange guide:
	 * the frozen catalog's illustrative prices are never presented as a real account's value (owner round 2).
	 */
	static Row row(int id, long quantity, Registry registry, BankInputs in, FixtureSnapshot s) {
		BankInputs.CatalogItem c = in.catalog.get(id);
		ItemDef d = registry.item(id).orElse(null);
		boolean live = s.scope().live();
		ObservedItem o = live ? s.observedItem(id) : null;
		String name = o != null && o.name() != null ? o.name() : c != null ? c.name : d != null ? d.name() : "Item " + id;
		String recordedCategory = c != null ? c.category : d != null ? d.category() : null;
		String category = category(id, o, recordedCategory, live && in.materialItemIds.contains(id));
		Long price = live ? (o == null ? null : o.unitPrice()) : c == null ? null : c.unitPrice;
		return new Row(id, name, category, quantity, price);
	}

	/** Shared by every displayed capture, including older saved rows with no inventory-action group. */
	private static String category(int id, ObservedItem observed, String recordedCategory, boolean recipeIngredient) {
		if (SPELL_RUNES.contains(id)) return "Supplies";
		if (CANNON_PARTS.contains(id) || MACES.contains(id)) return "Gear";
		if (HERBLORE_VIALS.contains(id)) return "Materials";
		if (observed != null && observed.group() != null) return observed.group();
		String category = group(recordedCategory);
		if ("Other".equals(category) && !"Other".equals(recordedCategory) && recipeIngredient) return "Materials";
		return category;
	}

	/** Frozen {@code bankCategory}. */
	private static String group(String category) {
		if ("Equipment".equals(category) || "Weapons".equals(category) || "Gear".equals(category)) return "Gear";
		if ("Materials".equals(category) || "Resources".equals(category)) return "Materials";
		if ("Supplies".equals(category)) return "Supplies";
		return "Other";
	}

	/** Quest, skill and inventory revisions usually leave the bank view inputs unchanged. */
	static boolean sameInputs(FixtureSnapshot before, FixtureSnapshot after) {
		if (!before.scope().equals(after.scope())) return false;
		ContainerObservation next = after.container(Container.BANK);
		if (!sameObservation(before.container(Container.BANK), next)) return false;
		if (!after.scope().live()) return true;
		for (int id : (next.retained() != null ? next.retained() : next).items().keySet())
			if (!Objects.equals(before.observedItem(id), after.observedItem(id))) return false;
		return true;
	}

	private static boolean sameObservation(ContainerObservation a, ContainerObservation b) {
		return a == b || a != null && b != null && a.state() == b.state()
			&& Objects.equals(a.observedAt(), b.observedAt()) && Objects.equals(a.source(), b.source())
			&& a.items().equals(b.items()) && sameObservation(a.retained(), b.retained());
	}

	/**
	 * Whether {@code o} shows exactly what this model shows. A live reading arrives on every XP drop and inventory
	 * change; when the bank part is unchanged the page keeps its components (no rebuild, focus and scroll kept).
	 */
	boolean sameView(BankModel o) {
		if (o == null || o.state != state || o.current != current || !java.util.Objects.equals(o.account, account)) return false;
		String[] a = {statusLabel, statusNote, observed, countText, countLabel, valueText, valueLabel, valueNote, accountNote, quantityLabel};
		String[] b = {o.statusLabel, o.statusNote, o.observed, o.countText, o.countLabel, o.valueText, o.valueLabel, o.valueNote, o.accountNote, o.quantityLabel};
		if (!java.util.Arrays.equals(a, b)) return false;
		if (items == null || o.items == null) return items == o.items;
		if (items.size() != o.items.size()) return false;
		for (int i = 0; i < items.size(); i++) {
			Row x = items.get(i), y = o.items.get(i);
			if (x.id != y.id || x.quantity != y.quantity || !x.name.equals(y.name) || !x.category.equals(y.category)
				|| !java.util.Objects.equals(x.unitPrice, y.unitPrice)) return false;
		}
		return true;
	}

	boolean controlsEnabled() { return items != null && !items.isEmpty(); }

	List<Row> rows(String category, String query, Sort sort) {
		if (items == null) return Collections.emptyList();
		String term = query.trim().toLowerCase(Locale.ROOT);
		Comparator<Row> byId = Comparator.comparingInt(r -> r.id);
		Comparator<Row> order;
		switch (sort) {
			case NAME: order = Comparator.comparing((Row r) -> r.name, String.CASE_INSENSITIVE_ORDER).thenComparing(byId); break;
			case QUANTITY: order = Comparator.comparingLong((Row r) -> r.quantity).reversed().thenComparing(byId); break;
			case VALUE: order = Comparator.comparing(Row::stackValue, Comparator.nullsLast(Comparator.reverseOrder())).thenComparing(byId); break;
			default: order = byId;
		}
		return items.stream().filter(r -> (UNFILTERED.equals(category) || r.category.equals(category))
			&& (term.isEmpty() || r.name.toLowerCase(Locale.ROOT).contains(term) || String.valueOf(r.id).equals(term)))
			.sorted(order).collect(Collectors.toList());
	}

	String resultCount(int shown) {
		if (items == null) return "Unavailable";
		return shown == items.size() ? shown + " item types" : shown + " of " + items.size() + " types";
	}

	/** Frozen empty-result message {title, body}; null when rows exist. */
	String[] message(int shown) {
		if (items == null) {
			if (state == State.INCOMPLETE) return new String[] {"No complete snapshot", "Partial records withheld. No ownership claims can be made."};
			if (state == State.LOGOUT) return new String[] {"Account unavailable", "Bank contents are hidden while logged out."};
			return new String[] {"No bank captured", "Items appear after a successful automatic observation."};
		}
		if (shown > 0) return null;
		if (!items.isEmpty()) return new String[] {"No matching items", "Try a different name, ID or category."};
		return current ? new String[] {"Bank is empty", "Zero item types verified."}
			: new String[] {"Last verified bank was empty", "No items at the recorded observation; current contents unknown."};
	}

	static String fmt(long n) { return String.format(Locale.US, "%,d", n); }

	static String gp(long n) {
		if (n >= 1_000_000) return String.format(Locale.US, "%.2fm gp", n / 1e6);
		if (n >= 1_000) return String.format(Locale.US, "%.1fk gp", n / 1e3);
		return fmt(n) + " gp";
	}
}
