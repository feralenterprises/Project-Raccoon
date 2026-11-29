package com.feralenterprises.raccoon.playtest.r02.host;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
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
		if (scope == null || !scope.account().equals(o.accountKey())) {
			// Another account's reading: the old scope's terminal handoff runs before anything replaces it.
			endScope();
			int g = fixtures.bind();
			revision = 1;
			scope = AccountScope.of(o.accountKey(), nextEpoch.getAsInt());
			if (!fixtures.publish(LiveSnapshots.build(o, saved, scope, g, revision))) throw new IllegalStateException("live scope refused by the dispatcher");
			record.accept("scope", scope + " generation=" + g + " live");
		} else {
			revision++;
			if (!fixtures.publish(LiveSnapshots.build(o, saved, scope, fixtures.generation(), revision))) throw new IllegalStateException("live reading refused by the dispatcher");
		}
		if (store != null) store.update(o.accountKey(), o);
		name = o.displayName();
		readings++;
		last = o;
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
		if (!fixtures.publish(LiveSnapshots.build(last, saved, scope, fixtures.generation(), revision))) record.accept("account-cache", "restore refused");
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
		if (scopeEnded != null) requireEdt();
		try { if (scopeEnded != null) scopeEnded.accept(s); }
		catch (RuntimeException e) { record.accept("listener-failure", "scope end " + e.getClass().getSimpleName()); }
		finally { scope = null; }
	}

	public AccountScope scope() { return scope; }
	public String name() { return name; }
	public long readings() { return readings; }

	private static void requireEdt() {
		if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("EDT only");
	}
}
