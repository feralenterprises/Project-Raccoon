package com.feralenterprises.raccoon.playtest.r02.host;

import com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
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
		/** True while our view {@code name} is the bank's active view. */
		boolean viewShown(String name);
		/** Releases our view {@code name} completely (closes it if still active, drops its membership); throws if it could not. */
		void closeView(String name);
		/** BIB-003.3: the open bank's items (item ID to quantity), or empty when the bank is not open or not read. */
		default Map<Integer, Long> bankItems() { return Map.of(); }
		/** Section headings for our open view {@code name}: each section's first item ID to its label (drawn above it). */
		default void viewSections(String name, Map<Integer, String> firstItemToLabel) { }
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
	private final Function<Map<Integer, Long>, int[]> prePotShelf;
	/** The Pre-pot shelf's section headings for a bank (first item ID to label), or null (no headings). */
	private Function<Map<Integer, Long>, Map<Integer, String>> prePotSections;

	/** Adds section headings ("Teleports", "Food & overheal", ...) to the Pre-pot view, like Bank Tags' auto layouts. */
	public BankControls withPrePotSections(Function<Map<Integer, Long>, Map<Integer, String>> sections) {
		prePotSections = sections;
		return this;
	}

	/** The last open bank's items and its shelf (client thread), so a tick with an unchanged bank does no work. */
	private Map<Integer, Long> shelfBank;
	private int[] shelfIds;

	public BankControls(BankPreparation.Board board, Native host, Consumer<String> record) { this(board, host, record, null); }

	public BankControls(BankPreparation.Board board, Native host, Consumer<String> record, Function<Map<Integer, Long>, int[]> prePotShelf) {
		this.board = Objects.requireNonNull(board);
		this.host = Objects.requireNonNull(host);
		this.record = record == null ? m -> { } : record;
		this.prePotShelf = prePotShelf;
	}

	/** BIB-003.3: the standalone Pre-pot shelf of the bank open now, or null when it holds nothing for the shelf. */
	private int[] shelf() {
		if (prePotShelf == null || !host.bankOpen()) return null;
		Map<Integer, Long> bank = host.bankItems();
		if (bank == null || bank.isEmpty()) return null;
		if (!bank.equals(shelfBank)) {
			shelfBank = new HashMap<>(bank);
			try { shelfIds = prePotShelf.apply(bank); }
			catch (RuntimeException e) { shelfIds = null; record.accept("pre-pot shelf unavailable (" + e.getClass().getSimpleName() + ")"); }
		}
		return shelfIds;
	}

	/** Each tick and after each bank build (client thread): keep the buttons and any open view truthful. */
	public void refresh() {
		String account = host.account();
		BankPreparation.Offered o = usable(account);
		if (shown != null) {
			String why = releasing ? "retrying a failed close"
				: !host.bankOpen() ? "bank closed"
				: !Objects.equals(account, shownAccount) ? "another account"
				: host.logouts() != shownLogouts ? "a new login"
				: shown == Button.OUTFIT && (o == null || o.version != shownVersion) ? "the Outfitter changed"
				: !host.viewShown(view(shown)) ? "another bank view was opened" : null;
			if (why != null) close(why);
		}
		if (!host.bankOpen()) { status = ""; return; }
		host.showButtons(label(Button.OUTFIT, o), label(Button.PRE_POT, o), this::press);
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
		if (!host.bankOpen()) return;
		if (shown == b && !releasing) { close("closed by the player"); refresh(); return; }
		if (shown != null) { close("switched view"); if (shown != null) { refresh(); return; } }
		String account = host.account();
		BankPreparation.Offered o = b == Button.OUTFIT ? usable(account) : null;
		int[] ids = b == Button.OUTFIT ? (o == null ? null : o.preparation.outfit()) : shelf();
		if (ids == null) { status = "Nothing to prepare"; refresh(); return; }
		if (!host.bankTagsAvailable()) { status = "Enable RuneLite's Bank Tags plugin to show this view"; refresh(); return; }
		boolean opened;
		try { opened = host.openView(view(b), ids); }
		catch (RuntimeException e) { opened = false; record.accept("bank view refused (" + e.getClass().getSimpleName() + ")"); }
		if (!opened) { status = "Close the bank tag or setup that is open, then try again"; refresh(); return; }
		shown = b; shownAccount = account; shownVersion = o == null ? -1 : o.version; shownLogouts = host.logouts(); releasing = false;
		// The offer is read again after opening: a plan that changed meanwhile is never left on screen. The Pre-pot shelf
		// is the bank's own contents, not an offer.
		BankPreparation.Offered after = b == Button.OUTFIT ? usable(account) : null;
		if (b == Button.OUTFIT && (after == null || after.version != o.version)) { close("the Outfitter changed while opening"); status = "The plan changed; try again"; }
		else {
			status = "";
			record.accept("bank view shown: " + b);
			if (b == Button.PRE_POT && prePotSections != null && shelfBank != null) {
				try { host.viewSections(view(b), prePotSections.apply(shelfBank)); }
				catch (RuntimeException e) { record.accept("pre-pot headings unavailable (" + e.getClass().getSimpleName() + ")"); }
			}
		}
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
		record.accept("bank view closed: " + was + " (" + why + ")");
	}

	/** Logged out (client thread): releases any view we own (retried at the next refresh if it fails). */
	public void loggedOut() { close("logged out"); status = ""; }

	/** Host stop or bank controls switched off (client thread): releases any view we own. */
	public void stop() { close("stopped"); status = ""; }

	/** The view we own, or null (tests). */
	Button shown() { return shown; }

	private Label label(Button b, BankPreparation.Offered o) {
		boolean open = shown == b && !releasing;
		if (b == Button.PRE_POT) {
			int[] ids = shelf();
			String tooltip = open ? "Close the pre-pot view"
				: ids == null ? (prePotShelf == null ? "Pre-pot is not available in this build" : "No potions, food, boosts or teleports in this bank")
				: "Show your pre-pot shelf: the potions, food, boosts, protection and teleports in this bank"
					+ (status.isEmpty() ? "" : " · " + status) + " (you withdraw the items yourself)";
			if (!open && ids == null && !status.isEmpty()) tooltip = tooltip + " · " + status;
			return new Label("Pre-pot", tooltip, ids != null || open, open);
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
