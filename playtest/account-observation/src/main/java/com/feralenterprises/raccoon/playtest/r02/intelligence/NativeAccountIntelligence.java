package com.feralenterprises.raccoon.playtest.r02.intelligence;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.host.AccountIntelligence;
import com.feralenterprises.raccoon.playtest.r02.host.AccountStore;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.client.eventbus.Subscribe;

/**
 * Checkpoint 7: the live connection of central account intelligence to the host, loaded by name in PLAY. One binding
 * per host live scope: an {@link AccountPublication} bridge (EDT consumer) for exactly that scope, binding generation and
 * authenticated hash, attached to {@link NativeAccountEvents} on the client thread; its saved history restored as stale
 * through the existing {@link AccountHistoryWorker} on the existing store worker. Native reads happen only in the client
 * thread handlers below; signals reach the EDT coalesced (at most one pending refresh). A detached producer (hop, refused
 * delivery) is replaced for the same host scope with history restored from the store worker, which serializes the final
 * write before that read. The host ends a scope exactly once ({@link #end}): producer fenced, final history queued.
 * No new threads, no game input, nothing sent.
 */
public final class NativeAccountIntelligence implements AccountIntelligence {
	/** Exact game names -> existing official KC keys. Keep separate from chest, raid and Slayer counters.
	 * Names and targets are witnessed by the native log fixtures and shared encounter registry.
	 * Unreviewed aliases remain native evidence, not official boss KC. */
	private static final Map<String, String> REVIEWED_KILLS = Map.ofEntries(
		Map.entry("boss:scurrius", "scurrius"), Map.entry("kill:scurrius", "scurrius"),
		Map.entry("boss:vorkath", "vorkath"), Map.entry("kill:vorkath", "vorkath"),
		Map.entry("boss:zulrah", "zulrah"), Map.entry("kill:zulrah", "zulrah"),
		Map.entry("boss:hespori", "hespori"), Map.entry("kill:hespori", "hespori"),
		Map.entry("boss:dagannoth rex", "dagannoth-rex"), Map.entry("kill:dagannoth rex", "dagannoth-rex"),
		Map.entry("boss:dagannoth prime", "dagannoth-prime"), Map.entry("kill:dagannoth prime", "dagannoth-prime"),
		Map.entry("boss:dagannoth supreme", "dagannoth-supreme"), Map.entry("kill:dagannoth supreme", "dagannoth-supreme"));
	private final Client client;
	private final AccountStore store;
	private final BiConsumer<String, String> record;
	private final Runnable refresh;
	private final NativeAccountEvents events;
	/** Client thread writes: the authenticated hash while LOGGED_IN, else -1. */
	private volatile long hash = -1;
	/** EDT offers, client thread attaches. */
	private final AtomicReference<Binding> attach = new AtomicReference<>();
	private final AtomicBoolean refreshQueued = new AtomicBoolean();
	// EDT only.
	private Binding current;
	private AccountScope wantedScope;
	private int wantedGeneration;
	private boolean closed;

	public NativeAccountIntelligence(Object client, AccountStore store, BiConsumer<String, String> record, Runnable refresh) {
		this.client = (Client) Objects.requireNonNull(client);
		this.store = Objects.requireNonNull(store);
		Objects.requireNonNull(record);
		// Receipts can never throw out of the terminal paths (the host also makes them nonblocking: DiagnosticLog).
		this.record = (event, detail) -> { try { record.accept(event, detail); } catch (RuntimeException ignored) { /* receipt only */ } };
		this.refresh = Objects.requireNonNull(refresh);
		this.events = new NativeAccountEvents(this.client, true, this::signal, this::detached);
	}

	// ------------------------------------------------------------------ host (EDT)

	@Override
	public void begin(AccountScope scope, int generation) {
		requireEdt();
		if (closed || !scope.live()) return;
		if (current != null) end(current.scope);
		wantedScope = scope;
		wantedGeneration = generation;
		bind();
	}

	/** EDT: binds the wanted scope once the client thread has reported this account's authenticated hash. */
	private void bind() {
		if (closed || wantedScope == null || current != null) return;
		long h = hash;
		if (h == -1 || !LiveObservation.accountKey(h).equals(wantedScope.account())) return; // retried when the hash arrives
		AccountPublication bridge = new AccountPublication(wantedScope, h, wantedGeneration, REVIEWED_KILLS, Map.of());
		AccountHistoryWorker worker = new AccountHistoryWorker(store, bridge, wantedScope, wantedGeneration,
			outcome -> record.accept("account-intelligence", outcome));
		Binding b = new Binding(wantedScope, wantedGeneration, h, bridge, worker);
		current = b;
		worker.request(this::requestRefresh);
		attach.set(b);
	}

	@Override
	public boolean project(AccountScope scope, int generation, FixtureSnapshot.Builder builder) {
		requireEdt();
		Binding b = current;
		// No binding yet (hash pending) or another scope: the base snapshot stands as before.
		if (b == null || !b.scope.equals(scope) || b.generation != generation) return false;
		if (!b.bridge.project(builder, generation)) return false;
		b.worker.checkpoint(Instant.now(), false);
		return true;
	}

	@Override
	public void end(AccountScope scope) {
		requireEdt();
		if (wantedScope != null && wantedScope.equals(scope)) wantedScope = null;
		Binding b = current;
		if (b == null || !b.scope.equals(scope)) return;
		current = null;
		attach.compareAndSet(b, null);
		events.detach(scope);
		b.bridge.closeProducer();
		AccountHistoryWorker.Result r = b.worker.finish();
		record.accept("account-intelligence", "scope ended; final history " + r.name().toLowerCase(java.util.Locale.ROOT));
	}

	@Override
	public void close() {
		requireEdt();
		if (closed) return;
		if (current != null) end(current.scope);
		closed = true;
		wantedScope = null;
		attach.set(null);
	}

	/** EDT: the bridge (or restored history) has news for the shown scope. */
	private void requestRefresh() {
		if (!closed && current != null) refresh.run();
	}

	// ------------------------------------------------------------------ producer callbacks (client thread)

	private void signal(AccountScope scope) {
		if (!refreshQueued.compareAndSet(false, true)) return;
		SwingUtilities.invokeLater(() -> {
			refreshQueued.set(false);
			if (!closed && current != null && current.scope.equals(scope)) refresh.run();
		});
	}

	/** The producer for this scope was detached (hop, account mismatch, refused delivery): replace it on the EDT. */
	private void detached(AccountScope scope) {
		SwingUtilities.invokeLater(() -> {
			Binding b = current;
			if (closed || b == null || !b.scope.equals(scope)) return;
			current = null;
			attach.compareAndSet(b, null);
			b.worker.finish();
			// Same host scope still shown (a hop keeps it): a fresh bridge, history restored after the final write.
			if (wantedScope != null && wantedScope.equals(scope)) bind();
			refresh.run();
		});
	}

	// ------------------------------------------------------------------ RuneLite events (client thread)

	@Subscribe
	public void onGameTick(GameTick event) {
		boolean loggedIn = client.getGameState() == GameState.LOGGED_IN;
		long h = loggedIn ? client.getAccountHash() : -1;
		if (h != hash) {
			hash = h;
			if (h != -1) SwingUtilities.invokeLater(this::bind);
		}
		Binding b = attach.get();
		if (b != null && loggedIn && h == b.hash && attach.compareAndSet(b, null) && !events.attach(b.scope, b.hash, b.bridge))
			if (!b.bridge.retired()) attach.compareAndSet(null, b); // the previous producer is still detaching; retried next tick
		events.tick(Instant.now());
	}

	@Subscribe
	public void onVarbitChanged(VarbitChanged event) { events.onVarbitChanged(event); }

	@Subscribe
	public void onWidgetLoaded(WidgetLoaded event) { events.onWidgetLoaded(event); }

	@Subscribe
	public void onScriptPostFired(ScriptPostFired event) { events.onScriptPostFired(event); }

	@Subscribe
	public void onChatMessage(ChatMessage event) { events.onChatMessage(event); }

	@Subscribe
	public void onGameStateChanged(GameStateChanged event) {
		if (event != null && event.getGameState() != GameState.LOGGED_IN) hash = -1;
		events.onGameStateChanged(event);
	}

	private static void requireEdt() {
		if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("account intelligence host calls EDT only");
	}

	private static final class Binding {
		final AccountScope scope;
		final int generation;
		final long hash;
		final AccountPublication bridge;
		final AccountHistoryWorker worker;

		Binding(AccountScope scope, int generation, long hash, AccountPublication bridge, AccountHistoryWorker worker) {
			this.scope = scope;
			this.generation = generation;
			this.hash = hash;
			this.bridge = bridge;
			this.worker = worker;
		}
	}
}
