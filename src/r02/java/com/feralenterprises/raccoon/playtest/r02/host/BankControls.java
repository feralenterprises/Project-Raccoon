package com.feralenterprises.raccoon.playtest.r02.host;

import com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation;
import com.feralenterprises.raccoon.playtest.r02.shared.BankShelf;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * BIB-001.4 (PAR-05): the player's own bank preparation controls, as a RuneLite-free state machine run on the client
 * thread. Two buttons in the open bank: Outfit shows what the Outfitter offers for the signed-in account; Pre-pot
 * (BIB-003.3, owner decision 2026-11-30) is Burrow's standalone shelf of the open bank's own potions, food, boosts,
 * protection, restoration, teleports and special preparation, independent of any boss, Outfitter selection or
 * Pathfinder. Each shows as one temporary bank view. The player withdraws by hand; nothing here withdraws, equips,
 * drinks or clicks anything.
 * <p>
 * Solis review of #34, synchronization: an offer is read once with its version ({@link BankPreparation.Offered}); it is
 * bound to the client login it was first seen in and refused after a logout until the Outfitter offers again; a plan
 * made for a members world is refused on a free world (a hop) and the reverse; the offer is checked again after the view
 * opens, and the view closes if it changed meanwhile. Ownership: a view stays ours until its close fully succeeded; a
 * failed close is retried on the next refresh and never forgotten.
 * <p>
 * {@link Native} is the only native surface (implemented by the RuneLite glue); everything else is decided here.
 */
public final class BankControls {
	public enum Button { OUTFIT, PRE_POT }
	public enum Replacement { APPLIED, DEFERRED, RETIRED }

	/** Client-thread projection of the existing collector. Each usable opening has a new identity. */
	public interface PrePotSource {
		Object opening();
		/** Null while stock is settling, stale, hidden or otherwise unqualified. */
		QualifiedStock stock();
	}

	/** A qualified BANK capture and its original observation time, tied to the opening that accepted it. */
	public static final class QualifiedStock {
		public final Object opening;
		public final BankCapture.Accepted capture;

		public QualifiedStock(Object opening, BankCapture.Accepted capture) {
			this.opening = Objects.requireNonNull(opening);
			this.capture = Objects.requireNonNull(capture);
		}
	}

	/** What the open bank can do; client thread only. */
	public interface Native {
		/** The bank interface is open and usable (logged in, no PIN or other storage interface over it). */
		boolean bankOpen();
		/** The signed-in account's opaque key, or null. */
		String account();
		/** The client's current world kind (true = members), or null when unknown. */
		Boolean membersWorld();
		/** Logouts seen by the client so far (a new login always follows a logout). */
		long logouts();
		/** RuneLite's Bank Tags plugin is enabled (the temporary view uses its layout API). */
		boolean bankTagsAvailable();
		/** Shows or updates the two buttons (idempotent); {@code press} runs on the client thread. */
		void showButtons(Label outfit, Label prePot, Consumer<Button> press);
		/** A temporary, non-persisted view of exactly {@code itemIds} (8-column rows, -1 = empty). True when shown. */
		boolean openView(String name, int[] itemIds);
		/** Opens the standalone Pre-Pot view, including the headings for its reserved rows. */
		boolean openPrePot(BankShelf shelf);
		/** Live callers supply an authority check for the headings; legacy open remains supported. */
		default boolean openPrePot(BankShelf shelf, BooleanSupplier headingsCurrent) { return false; }
		/** Swap the exact owned active tag/layout. The caller rechecks current opening and publication. */
		default Replacement replaceView(String name, BankShelf shelf, BooleanSupplier current) { return Replacement.DEFERRED; }
		default void finishRetirement() { }
		/** True while our view {@code name} is the bank's active view. */
		boolean viewShown(String name);
		/** Releases our view {@code name} completely (closes it if still active, drops its membership); throws if it could not. */
		void closeView(String name);
		/** BIB-003.3: the open bank's items (item ID to quantity), or empty when the bank is not open or not read. */
		default Map<Integer, Long> bankItems() { return Map.of(); }
	}

	/** One button's text, tooltip and state. */
	public static final class Label {
		public final String text, tooltip;
		public final boolean enabled, open;

		Label(String text, String tooltip, boolean enabled, boolean open) {
			this.text = text; this.tooltip = tooltip; this.enabled = enabled; this.open = open;
		}

		@Override public boolean equals(Object o) {
			if (!(o instanceof Label)) return false;
			Label l = (Label) o;
			return text.equals(l.text) && tooltip.equals(l.tooltip) && enabled == l.enabled && open == l.open;
		}

		@Override public int hashCode() { return Objects.hash(text, tooltip, enabled, open); }
		@Override public String toString() { return text + (enabled ? "" : " (disabled)") + (open ? " [open]" : "") + " — " + tooltip; }
	}

	static final String OUTFIT_VIEW = "raccoon-outfitter";
	public static final String PRE_POT_VIEW = "raccoon-pre-pot";

	private final BankPreparation.Board board;
	private final Native host;
	private final Consumer<String> record;
	/** The view we own (open, or failed to close): its button, and the offer version and login it was opened for. */
	private Button shown;
	private long shownVersion, shownLogouts;
	private String shownAccount;
	private boolean releasing;
	/** The offer version last seen and the client login it was first seen in. */
	private long boundVersion = -1, boundLogouts;
	private String status = "";

	/** BIB-003.3: the central planner's standalone Pre-pot shelf for a bank, or null (no Pre-pot). */
	private final Function<Map<Integer, Long>, BankShelf> prePotShelf;
	/** The last open bank's items and its shelf (client thread), so a tick with an unchanged bank does no work. */
	private Map<Integer, Long> shelfBank;
	private BankShelf cachedShelf;
	private final PrePotSource liveSource;
	private final BiFunction<Map<Integer, Long>, BankShelf, BankShelf> livePlanner;
	private Object shelfOpening;
	private BankShelf liveShelf;
	private BankCapture.Accepted displayedStock;
	private boolean refreshing, stopped;

	public BankControls(BankPreparation.Board board, Native host, Consumer<String> record) { this(board, host, record, null); }

	public BankControls(BankPreparation.Board board, Native host, Consumer<String> record, Function<Map<Integer, Long>, BankShelf> prePotShelf) {
		this(board, host, record, prePotShelf, null, null);
	}

	/** Opt-in only after an authenticated same-opening projection and the native bridge are cleared. */
	public BankControls(BankPreparation.Board board, Native host, Consumer<String> record, PrePotSource source,
			BiFunction<Map<Integer, Long>, BankShelf, BankShelf> planner) {
		this(board, host, record, null, Objects.requireNonNull(source), Objects.requireNonNull(planner));
	}

	private BankControls(BankPreparation.Board board, Native host, Consumer<String> record,
			Function<Map<Integer, Long>, BankShelf> prePotShelf, PrePotSource source,
			BiFunction<Map<Integer, Long>, BankShelf, BankShelf> planner) {
		this.board = Objects.requireNonNull(board);
		this.host = Objects.requireNonNull(host);
		this.record = record == null ? m -> { } : record;
		this.prePotShelf = prePotShelf;
		this.liveSource = source;
		this.livePlanner = planner;
	}

	/** BIB-003.3: the standalone Pre-pot shelf of the bank open now, or null when it holds nothing for the shelf. */
	private BankShelf shelf() {
		if (prePotShelf == null || !host.bankOpen()) return null;
		Map<Integer, Long> bank = host.bankItems();
		if (bank == null || bank.isEmpty()) return null;
		if (!bank.equals(shelfBank)) {
			shelfBank = new HashMap<>(bank);
			try { cachedShelf = prePotShelf.apply(bank); }
			catch (RuntimeException e) { cachedShelf = null; record.accept("pre-pot shelf unavailable (" + e.getClass().getSimpleName() + ")"); }
		}
		return cachedShelf;
	}

	/** Each tick and after each bank build (client thread): keep the buttons and any open view truthful. */
	public void refresh() {
		if (refreshing) return;
		refreshing = true;
		try { refreshControls(); }
		finally { refreshing = false; }
	}

	private void refreshControls() {
		String account = host.account();
		BankPreparation.Offered o = usable(account);
		if (shown != null) {
			String why = releasing ? "retrying a failed close"
				: !host.bankOpen() ? "bank closed"
				: !Objects.equals(account, shownAccount) ? "another account"
				: host.logouts() != shownLogouts ? "a new login"
				: shown == Button.PRE_POT && liveSource != null && liveSource.opening() != shelfOpening ? "bank opening changed"
				: shown == Button.OUTFIT && (o == null || o.version != shownVersion) ? "the Outfitter changed"
				: !host.viewShown(view(shown)) ? "another bank view was opened" : null;
			if (why != null) close(why);
			else if (shown == Button.PRE_POT && liveSource != null) refreshShelf();
		}
		if (shown == null) host.finishRetirement();
		if (stopped) return;
		if (!host.bankOpen()) { status = ""; return; }
		host.showButtons(label(Button.OUTFIT, o), label(Button.PRE_POT, o), this::press);
	}

	private BankCapture.Accepted stock(Object opening) {
		if (opening == null || stopped || !host.bankOpen() || liveSource.opening() != opening) return null;
		QualifiedStock stock = liveSource.stock();
		return stock != null && stock.opening == opening && liveSource.opening() == opening
			&& Objects.equals(host.account(), LiveObservation.accountKey(stock.capture.account)) ? stock.capture : null;
	}

	private boolean headingsCurrent(Object opening) {
		return shown == Button.PRE_POT && !releasing && opening == shelfOpening && displayedStock != null
			&& host.logouts() == shownLogouts && stock(opening) == displayedStock;
	}

	private void refreshShelf() {
		Object opening = shelfOpening;
		BankCapture.Accepted newest = stock(opening);
		if (newest == null || newest == displayedStock || !newest.at.isAfter(displayedStock.at)) return;
		try {
			BankShelf next = livePlanner.apply(newest.items, liveShelf);
			if (next == null || stock(opening) != newest) return;
			if (!next.sameLayout(liveShelf)) {
				Replacement result = host.replaceView(PRE_POT_VIEW, next, () -> shown == Button.PRE_POT && !releasing
					&& shelfOpening == opening && host.logouts() == shownLogouts && stock(opening) == newest);
				if (result == Replacement.DEFERRED) return;
				if (result == Replacement.RETIRED) { close("replacement ownership ended"); return; }
			}
			liveShelf = next;
			displayedStock = newest;
		} catch (RuntimeException failure) {
			close("Pre-Pot refresh failed");
		}
	}

	/** The offer usable now: this account, bound to this login, on the kind of world it was made for; else null. */
	private BankPreparation.Offered usable(String account) {
		BankPreparation.Offered o = board.current(account);
		if (o == null) return null;
		if (o.version != boundVersion) { boundVersion = o.version; boundLogouts = host.logouts(); }
		if (boundLogouts != host.logouts()) return null; // offered before a logout: wait for the Outfitter's next offer
		Boolean world = o.preparation.membersWorld;
		return world == null || world.equals(host.membersWorld()) ? o : null;
	}

	/** A button press (client thread): open this view, or close it when it is already open. */
	void press(Button b) {
		if (refreshing || stopped || !host.bankOpen()) return;
		if (shown == b && !releasing) { close("closed by the player"); refresh(); return; }
		if (shown != null) { close("switched view"); if (shown != null) { refresh(); return; } }
		String account = host.account();
		BankPreparation.Offered o = b == Button.OUTFIT ? usable(account) : null;
		Object opening = b == Button.PRE_POT && liveSource != null ? liveSource.opening() : null;
		BankCapture.Accepted verified = opening == null ? null : stock(opening);
		long login = host.logouts();
		BankShelf supplies;
		try {
			supplies = b != Button.PRE_POT ? null : liveSource == null ? shelf()
				: verified == null ? null : livePlanner.apply(verified.items, null);
		} catch (RuntimeException failure) {
			status = "Pre-Pot shelf unavailable";
			refresh(); return;
		}
		int[] outfit = o == null ? null : o.preparation.outfit();
		if (supplies == null && outfit == null) { status = "Nothing to prepare"; refresh(); return; }
		if (!host.bankTagsAvailable()) { status = "Enable RuneLite's Bank Tags plugin to show this view"; refresh(); return; }
		boolean opened;
		try { opened = supplies == null ? host.openView(OUTFIT_VIEW, outfit) : liveSource == null ? host.openPrePot(supplies)
			: stock(opening) == verified && host.openPrePot(supplies, () -> headingsCurrent(opening)); }
		catch (RuntimeException e) { opened = false; record.accept("bank view refused (" + e.getClass().getSimpleName() + ")"); }
		if (!opened) { status = "Close the bank tag or setup that is open, then try again"; refresh(); return; }
		shown = b; shownAccount = account; shownVersion = o == null ? -1 : o.version; shownLogouts = host.logouts(); releasing = false;
		if (verified != null) {
			shelfOpening = opening; displayedStock = verified; liveShelf = supplies;
			if (host.logouts() != login || stock(opening) != verified) { close("opening changed during Pre-Pot open"); refresh(); return; }
		}
		// The offer is read again after opening: a plan that changed meanwhile is never left on screen. The Pre-pot shelf
		// is the bank's own contents, not an offer.
		BankPreparation.Offered after = b == Button.OUTFIT ? usable(account) : null;
		if (b == Button.OUTFIT && (after == null || after.version != o.version)) { close("the Outfitter changed while opening"); status = "The plan changed; try again"; }
		else { status = ""; record.accept("bank view shown: " + b); }
		refresh();
	}

	/** Releases our view; on failure it stays ours and is retried on the next refresh. */
	private void close(String why) {
		if (shown == null) return;
		Button was = shown;
		try { host.closeView(view(was)); }
		catch (RuntimeException e) {
			if (!releasing) record.accept("bank view close failed (" + e.getClass().getSimpleName() + "); kept and retried");
			releasing = true;
			return;
		}
		shown = null; shownAccount = null; releasing = false;
		shelfOpening = null; displayedStock = null; liveShelf = null;
		record.accept("bank view closed: " + was + " (" + why + ")");
	}

	/** Logged out (client thread): releases any view we own (retried at the next refresh if it fails). */
	public void loggedOut() { close("logged out"); status = ""; }

	/** Host stop or bank controls switched off (client thread): releases any view we own. */
	public void stop() { stopped = true; close("stopped"); if (shown == null) host.finishRetirement(); status = ""; }

	/** The view we own, or null (tests). */
	Button shown() { return shown; }

	private Label label(Button b, BankPreparation.Offered o) {
		boolean open = shown == b && !releasing;
		if (b == Button.PRE_POT) {
			if (liveSource != null) {
				String tooltip = open ? (headingsCurrent(shelfOpening) ? "Close the pre-pot view" : "Verifying bank stock · Close the pre-pot view")
					: "Show your pre-pot shelf from verified bank stock";
				return new Label("Pre-pot", tooltip, open || stock(liveSource.opening()) != null, open);
			}
			BankShelf supplies = shelf();
			String tooltip = open ? "Close the pre-pot view"
				: supplies == null ? (prePotShelf == null ? "Pre-pot is not available in this build" : "No potions, food, boosts or teleports in this bank")
				: "Show your pre-pot shelf: the potions, food, boosts, protection and teleports in this bank"
					+ (status.isEmpty() ? "" : " · " + status) + " (you withdraw the items yourself)";
			if (!open && supplies == null && !status.isEmpty()) tooltip = tooltip + " · " + status;
			return new Label("Pre-pot", tooltip, supplies != null || open, open);
		}
		BankPreparation p = o == null ? null : o.preparation;
		int[] ids = p == null ? null : p.outfit();
		String text = "Best in Bank";
		String tooltip;
		if (open) tooltip = "Close the Best in Bank view";
		else if (ids == null) tooltip = p == null ? "Open a Best in Bank plan or saved setup in Raccoon's Outfitter"
			: "No owned equipment in the Outfitter's plan";
		else tooltip = "Show " + p.label + (status.isEmpty() ? "" : " · " + status) + " (you withdraw the items yourself)";
		if (!open && ids == null && !status.isEmpty()) tooltip = tooltip + " · " + status;
		return new Label(text, tooltip, ids != null || open, open);
	}

	private static String view(Button b) { return b == Button.OUTFIT ? OUTFIT_VIEW : PRE_POT_VIEW; }
}
