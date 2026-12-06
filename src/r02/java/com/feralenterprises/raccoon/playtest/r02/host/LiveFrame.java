package com.feralenterprises.raccoon.playtest.r02.host;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.IntSupplier;
import javax.swing.SwingUtilities;

/**
 * PLAY mode scope rules for live readings, separate from the demo driver so they are testable without the private
 * package. A new account, or the first reading after {@link #reset}, always opens a brand-new scope (fresh epoch and
 * binding generation), so no page built for the demo or for another account is ever reused; later readings of the
 * same account are same-scope revisions. EDT only.
 */
public final class LiveFrame {
	private final FixtureDispatcher fixtures;
	private final IntSupplier nextEpoch;
	private final BiConsumer<String, String> record;
	private AccountScope scope;
	private String name;
	private long revision;
	private long readings;
	/** PLAY: the persistent per-account record, or null (tests, REVIEW). */
	private final AccountStore store;

	/** @param record (event, detail) for the run record; details never carry the character name */
	public LiveFrame(FixtureDispatcher fixtures, IntSupplier nextEpoch, BiConsumer<String, String> record) { this(fixtures, nextEpoch, record, null); }

	public LiveFrame(FixtureDispatcher fixtures, IntSupplier nextEpoch, BiConsumer<String, String> record, AccountStore store) {
		this.store = store;
		this.fixtures = Objects.requireNonNull(fixtures);
		this.nextEpoch = Objects.requireNonNull(nextEpoch);
		this.record = Objects.requireNonNull(record);
	}

	/** PLAY: central account intelligence for each live scope (null: none, as in REVIEW and tests). */
	private AccountIntelligence intelligence;
	private int generation;
	private BiConsumer<String, FixtureSnapshot.Builder> historyProjection = (account, builder) -> { };

	void setHistoryProjection(BiConsumer<String, FixtureSnapshot.Builder> projection) {
		historyProjection = Objects.requireNonNull(projection);
	}

	/**
	 * PF-N01-C3: told on the EDT after the dispatcher accepted a live publication, with the exact accepted snapshot,
	 * the observation it was built from and the saved record used (null when none). Nothing is called while unset.
	 */
	public interface Acceptance { void accepted(FixtureSnapshot snapshot, LiveObservation origin, AccountStore.Saved saved); }
	private Acceptance acceptance;

	/** EDT: the accepted-publication hook (null: none, the default). Snapshot building and refusals are unchanged. */
	public void setAcceptance(Acceptance hook) {
		requireEdt();
		acceptance = hook;
	}

	private void accepted(FixtureSnapshot snapshot, LiveObservation origin, AccountStore.Saved saved) {
		Acceptance a = acceptance;
		if (a == null) return;
		try { a.accepted(snapshot, origin, saved); }
		catch (RuntimeException e) { note("listener-failure", "planner acceptance " + e.getClass().getSimpleName()); }
	}

	/** EDT, before the first reading: the intelligence that begins, projects into and ends with each live scope. */
	public void setIntelligence(AccountIntelligence ai) {
		requireEdt();
		if (scope != null || readings > 0) throw new IllegalStateException("set the account intelligence before the first live reading");
		intelligence = ai;
	}

	/** This scope's snapshot with its intelligence projected (base only when absent or refused). */
	private FixtureSnapshot snapshot(LiveObservation o, AccountStore.Saved saved, AccountScope s, int g, long rev) {
		AccountIntelligence ai = intelligence;
		return LiveSnapshots.build(o, saved, s, g, rev,
			ai == null ? null : (b, gen) -> ai.project(s, gen, b), b -> historyProjection.accept(s.account(), b));
	}

	/**
	 * EDT: the intelligence has news for the current scope. Publishes a same-scope revision of the newest observation
	 * (pages kept); nothing when no live scope is shown or the session ended.
	 */
	public void refresh() {
		requireEdt();
		if (ended || scope == null || last == null || !last.accountKey().equals(scope.account()) || fixtures.generation() != generation) return;
		AccountStore.Saved saved = store == null ? null : store.cached(last.accountKey());
		revision++;
		FixtureSnapshot published = snapshot(last, saved, scope, generation, revision);
		if (!fixtures.publish(published)) record.accept("account-intelligence", "refresh refused");
		else accepted(published, last, saved);
	}

	/** Terminal handoff for the scope that is ending (null: none). */
	private java.util.function.Consumer<AccountScope> scopeEnded;
	private boolean ended;

	/**
	 * EDT, before the first reading: called synchronously, exactly once per live scope, when that scope ends (a reset
	 * for loading/hop/relog, another account's reading, or {@link #end}), while it is still the published scope and
	 * before the host closes the account store. Terminal capture belongs here; it must not wait on the disk.
	 */
	public void setScopeEnded(java.util.function.Consumer<AccountScope> listener) {
		requireEdt();
		if (scope != null || readings > 0) throw new IllegalStateException("set the scope-end handoff before the first live reading");
		scopeEnded = listener;
	}

	/** EDT: the session is ending. Ends the current scope (terminal handoff) and refuses every later reading. Idempotent. */
	public void end() {
		requireEdt();
		if (ended) return;
		ended = true;
		reset();
	}

	public void publish(LiveObservation o) {
		requireEdt();
		Objects.requireNonNull(o);
		if (ended) { record.accept("refused", "live reading after the session ended"); return; }
		// Never the disk on the EDT: the saved record is used once loaded (asynchronously, fenced below).
		AccountStore.Saved saved = store == null ? null : store.cached(o.accountKey());
		FixtureSnapshot published;
		if (scope == null || !scope.account().equals(o.accountKey())) {
			// Another account's reading: the old scope's terminal handoff runs before anything replaces it.
			endScope();
			int g = fixtures.bind();
			revision = 1;
			scope = AccountScope.of(o.accountKey(), nextEpoch.getAsInt());
			generation = g;
			if (intelligence != null) {
				try { intelligence.begin(scope, g); }
				catch (RuntimeException e) { note("listener-failure", "intelligence begin " + e.getClass().getSimpleName()); }
			}
			published = snapshot(o, saved, scope, g, revision);
			if (!fixtures.publish(published)) throw new IllegalStateException("live scope refused by the dispatcher");
			record.accept("scope", scope + " generation=" + g + " live");
		} else {
			revision++;
			published = snapshot(o, saved, scope, fixtures.generation(), revision);
			if (!fixtures.publish(published)) throw new IllegalStateException("live reading refused by the dispatcher");
		}
		if (store != null) store.update(o.accountKey(), o);
		name = o.displayName();
		readings++;
		last = o;
		accepted(published, o, saved);
		if (store != null && saved == null) {
			AccountScope fenceScope = scope;
			int fenceGeneration = fixtures.generation();
			store.request(o.accountKey(), () -> restored(fenceScope, fenceGeneration));
		}
	}

	private LiveObservation last;

	/**
	 * EDT: the saved record arrived. Shown only if the same account's scope and binding generation are still current
	 * (a logout, hop or account switch meanwhile discards it); as a new revision of the newest observation, so values
	 * observed meanwhile win over the older record.
	 */
	private void restored(AccountScope fenceScope, int fenceGeneration) {
		if (scope == null || !scope.equals(fenceScope) || fixtures.generation() != fenceGeneration || last == null
			|| !last.accountKey().equals(scope.account())) { record.accept("account-cache", "restore discarded (scope changed)"); return; }
		AccountStore.Saved saved = store.cached(last.accountKey());
		if (saved == null) return;
		revision++;
		FixtureSnapshot published = snapshot(last, saved, scope, fixtures.generation(), revision);
		if (!fixtures.publish(published)) record.accept("account-cache", "restore refused");
		else accepted(published, last, saved);
	}

	/** Loading, hopping, logout or a return to the login screen: the next reading opens a fresh scope. */
	public void reset() {
		endScope();
		name = null;
	}

	/**
	 * Hands the current scope to the terminal listener once, then clears it. A listener failure never blocks the reset.
	 * The handoff itself is EDT-only (the host's case); without a listener a reset keeps its original any-thread contract.
	 */
	private void endScope() {
		AccountScope s = scope;
		if (s == null) return;
		if (scopeEnded != null || intelligence != null) requireEdt();
		try {
			// Intelligence first: its producers are fenced and its final history queued before any other handoff.
			if (intelligence != null) {
				try { intelligence.end(s); }
				catch (RuntimeException e) { note("listener-failure", "intelligence end " + e.getClass().getSimpleName()); }
			}
			if (scopeEnded != null) scopeEnded.accept(s);
		}
		catch (RuntimeException e) { note("listener-failure", "scope end " + e.getClass().getSimpleName()); }
		finally { scope = null; }
	}

	/** A failure receipt that can never escape a scope end (the record itself may be failing). */
	private void note(String event, String detail) {
		try { record.accept(event, detail); } catch (RuntimeException ignored) { /* the handoff matters more than the receipt */ }
	}

	public AccountScope scope() { return scope; }
	public String name() { return name; }
	public long readings() { return readings; }

	private static void requireEdt() {
		if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("EDT only");
	}
}
