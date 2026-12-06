package com.feralenterprises.raccoon.playtest.r02.intelligence;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.client.eventbus.Subscribe;

/** PAR-02.09: opt-in native event subscriber. No registration or activation by default.
 * Host supplies the exact authenticated login bridge, and nonblocking, scope-fenced consumer notifications.
 * Client calls occur only on the client thread; the host owns EDT publication and final storage. */
public final class NativeAccountEvents {
	private final Client client;
	private final boolean enabled;
	private final Consumer<AccountScope> signal;
	private final Consumer<AccountScope> detached;
	private final AtomicReference<Binding> active = new AtomicReference<>();
	private volatile java.util.function.BiConsumer<String, java.util.Map<String, Long>> sessionCounts = (account, rows) -> { };

	void setSessionCounts(java.util.function.BiConsumer<String, java.util.Map<String, Long>> listener) {
		sessionCounts = Objects.requireNonNull(listener);
	}

	public NativeAccountEvents(Client client, boolean enabled, Consumer<AccountScope> signal,
			Consumer<AccountScope> detached) {
		this.client = Objects.requireNonNull(client);
		this.enabled = enabled;
		this.signal = Objects.requireNonNull(signal);
		this.detached = Objects.requireNonNull(detached);
	}

	/** Called on the client thread after the host allocates its scope and generation. Never replaces a live binding. */
	public boolean attach(AccountScope scope, long hash, AccountPublication bridge) {
		if (!enabled || !client.isClientThread() || client.getGameState() != GameState.LOGGED_IN
				|| hash == -1 || client.getAccountHash() != hash || !bridge.matches(scope, hash)) return false;
		return active.compareAndSet(null, new Binding(scope, hash, bridge,
			new RuneLiteAccountObserver(client, scope, hash)));
	}

	/** Any thread: cancel precisely this scope. No native calls here. */
	public void detach(AccountScope scope) {
		Binding binding = active.get();
		if (binding != null && binding.scope.equals(scope)) remove(binding);
	}

	private void remove(Binding binding) {
		// Fence the exact old bridge before freeing the attachment slot or notifying the host.
		// A delivery already past the active check is still refused by the closed producer.
		binding.bridge.closeProducer();
		if (active.compareAndSet(binding, null)) detached.accept(binding.scope);
	}

	private Binding current() {
		if (!enabled) return null;
		Binding binding = active.get();
		if (binding == null || !client.isClientThread()) return null;
		if (client.getGameState() != GameState.LOGGED_IN || client.getAccountHash() != binding.hash
				|| binding.bridge.retired()) {
			remove(binding);
			return null;
		}
		return binding;
	}

	private void deliver(Binding binding, List<AccountObservation> batch) {
		if (batch.isEmpty() || active.get() != binding) return;
		if (!binding.bridge.offer(batch)) { remove(binding); return; }
		if (active.get() == binding) signal.accept(binding.scope);
	}

	@Subscribe public void onGameTick(GameTick event) { tick(Instant.now()); }

	void tick(Instant now) {
		Binding binding = current();
		if (binding != null) deliver(binding, binding.observer.tick(binding.scope, now));
	}

	@Subscribe public void onVarbitChanged(VarbitChanged event) {
		if (event != null) varChanged(event.getVarpId(), event.getVarbitId());
	}

	void varChanged(int varp, int varbit) {
		Binding binding = current();
		if (binding != null) binding.observer.varChanged(binding.scope, varp, varbit);
	}

	@Subscribe public void onWidgetLoaded(WidgetLoaded event) {
		if (event != null) widgetLoaded(event.getGroupId());
	}

	void widgetLoaded(int group) {
		Binding binding = current();
		if (binding != null) binding.observer.widgetLoaded(binding.scope, group);
	}

	void requestCollectionSync(AccountScope scope, Instant now) {
		Binding binding = current();
		if (binding != null && binding.scope.equals(scope))
			deliver(binding, binding.observer.requestCollectionSync(scope, now));
	}
	@Subscribe public void onScriptPreFired(net.runelite.api.events.ScriptPreFired e) {
		Binding b=current();if(b!=null)b.observer.collectionScript(b.scope,e);
	}

	@Subscribe public void onScriptPostFired(ScriptPostFired event) {
		if (event != null) scriptFinished(event.getScriptId());
	}

	void scriptFinished(int script) {
		Binding binding = current();
		if (binding != null) binding.observer.scriptFinished(binding.scope, script);
	}

	@Subscribe public void onChatMessage(ChatMessage event) {
		Binding binding = current();
		if (binding == null) return;
		List<AccountObservation> batch = binding.observer.chat(binding.scope, event, Instant.now());
		deliver(binding, batch);
		if (active.get() != binding || binding.bridge.retired()) return;
		for (AccountObservation observation : batch) {
			if (observation.source() != AccountObservation.Source.OFFICIAL_KC) continue;
			java.util.Map<String, Long> counts = new java.util.LinkedHashMap<>();
			observation.rows().forEach((key, row) -> {
				if (key.startsWith("kill:") && row.hasValue() && row.value() instanceof Long)
					counts.put(key.substring("kill:".length()), (Long) row.value());
			});
			if (!counts.isEmpty()) sessionCounts.accept(binding.scope.account(), counts);
		}
	}

	@Subscribe public void onGameStateChanged(GameStateChanged event) {
		if (event != null) phase(event.getGameState());
	}

	void phase(GameState state) {
		if (state == GameState.LOGGED_IN) return;
		Binding binding = active.get();
		if (binding != null) remove(binding);
	}

	private static final class Binding {
		final AccountScope scope;
		final long hash;
		final AccountPublication bridge;
		final RuneLiteAccountObserver observer;

		Binding(AccountScope scope, long hash, AccountPublication bridge, RuneLiteAccountObserver observer) {
			this.scope = scope;
			this.hash = hash;
			this.bridge = bridge;
			this.observer = observer;
		}
	}
}
