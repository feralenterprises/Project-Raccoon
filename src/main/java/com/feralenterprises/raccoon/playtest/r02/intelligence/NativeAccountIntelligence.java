package com.feralenterprises.raccoon.playtest.r02.intelligence;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.fixture.EncounterDef;
import com.feralenterprises.raccoon.playtest.r02.host.AccountIntelligence;
import com.feralenterprises.raccoon.playtest.r02.host.AccountStore;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import net.runelite.api.Player;
import net.runelite.client.hiscore.HiscoreClient;
import net.runelite.client.hiscore.HiscoreEndpoint;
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
import net.runelite.client.hiscore.HiscoreSkill;
import net.runelite.client.hiscore.HiscoreSkillType;

/**
 * Checkpoint 7: the live connection of central account intelligence to the host, loaded by name in PLAY. One binding
 * per host live scope: an {@link AccountPublication} bridge (EDT consumer) for exactly that scope, binding generation and
 * authenticated hash, attached to {@link NativeAccountEvents} on the client thread; its saved history restored as stale
 * through the existing {@link AccountHistoryWorker} on the existing store worker. Native reads happen only in the client
 * thread handlers below; signals reach the EDT coalesced (at most one pending refresh). A detached producer (hop, refused
 * delivery) is replaced for the same host scope with history restored from the store worker, which serializes the final
 * write before that read. The host ends a scope exactly once ({@link #end}): producer fenced, final history queued.
 * No game input or new worker threads. Optional login calibration queries only the public official Hiscores by player name.
 */
public final class NativeAccountIntelligence implements AccountIntelligence {
	/** These Hiscores activities have separate chest/completion/subdue/harvest metrics, not literal boss kills.
	 * Keep their native evidence available until a unit-aware projection is defined. */
	private static final Set<String> NON_KILL = Set.of("barrowschests", "lunarchests", "chambersofxeric",
		"chambersofxericchallengemode", "theatreofblood", "theatreofbloodhardmode",
		"tombsofamascut", "tombsofamascutexpertmode", "gauntlet", "corruptedgauntlet",
		"wintertodt", "tempoross", "zalcano");

	/** The pinned catalogue includes activity score rows as well as boss kills. */
	private static final Map<HiscoreSkill, String> ACTIVITY_METRICS = Map.ofEntries(
		Map.entry(HiscoreSkill.BARROWS_CHESTS, "chest:barrows chests"),
		Map.entry(HiscoreSkill.LUNAR_CHESTS, "chest:lunar chests"),
		Map.entry(HiscoreSkill.THE_GAUNTLET, "completion:the gauntlet"),
		Map.entry(HiscoreSkill.THE_CORRUPTED_GAUNTLET, "completion:the corrupted gauntlet"),
		Map.entry(HiscoreSkill.TOMBS_OF_AMASCUT, "completion:tombs of amascut"),
		Map.entry(HiscoreSkill.TOMBS_OF_AMASCUT_EXPERT, "completion:tombs of amascut expert mode"),
		Map.entry(HiscoreSkill.TZTOK_JAD, "completion:tztok-jad"),
		Map.entry(HiscoreSkill.TEMPOROSS, "subdue:tempoross"),
		Map.entry(HiscoreSkill.WINTERTODT, "subdue:wintertodt"),
		Map.entry(HiscoreSkill.RIFTS_CLOSED, "rift:guardians of the rift")
	);

	static boolean activityMetric(String key) { return ACTIVITY_METRICS.containsValue(key); }

	/** Derive ordinary boss identities from the actual shared encounter registry and pinned RuneLite catalogue.
	 * No per-account state or guessed aliases. Ambiguous identities remain unprojected. */
	static Map<String, String> reviewedKills(Registry registry) {
		Map<String, Set<String>> names = new HashMap<>();
		for (EncounterDef encounter : registry.encounters()) {
			for (String kcKey : encounter.kcKeys()) {
				names.computeIfAbsent(identity(kcKey), ignored -> new HashSet<>()).add(kcKey);
				if (encounter.kcKeys().size() == 1)
					names.computeIfAbsent(identity(encounter.name()), ignored -> new HashSet<>()).add(kcKey);
			}
		}
		Map<String, Set<String>> candidates = new HashMap<>();
		Map<String, Integer> catalogueCounts = new HashMap<>();
		for (HiscoreSkill skill : HiscoreSkill.values()) {
			if (skill.getType() == HiscoreSkillType.BOSS)
				catalogueCounts.merge(identity(skill.getName()), 1, Integer::sum);
		}
		for (HiscoreSkill skill : HiscoreSkill.values()) {
			if (skill.getType() != HiscoreSkillType.BOSS) continue;
			String name = skill.getName().strip().toLowerCase(Locale.ROOT);
			String id = identity(name);
			Set<String> keys = names.getOrDefault(id, Set.of());
			if (NON_KILL.contains(id) || catalogueCounts.get(id) != 1 || keys.size() != 1) continue;
			String key = keys.iterator().next();
			for (String prefix : Set.of("boss:", "kill:")) {
				candidates.computeIfAbsent(prefix + name, ignored -> new HashSet<>()).add(key);
				if (name.startsWith("the "))
					candidates.computeIfAbsent(prefix + name.substring(4), ignored -> new HashSet<>()).add(key);
				else
					candidates.computeIfAbsent(prefix + "the " + name, ignored -> new HashSet<>()).add(key);
			}
		}
		// ACT-BOSS-01: encounters with their own count line but no Hiscores row (the three Moons). Each is added
		// only where no Hiscores identity already claims the name and the registry has exactly that one KC key.
		Set<String> hiscoreNames = new HashSet<>(candidates.keySet());
		for (gg.feral.burrow.core.activity.Bosses.Spec spec : gg.feral.burrow.core.activity.Bosses.all().values()) {
			if (spec.lootOnly) continue;
			EncounterDef encounter = registry.encounter(spec.key).orElse(null);
			if (encounter == null || encounter.kcKeys().size() != 1) continue;
			String metric = "Chests".equals(spec.unit) ? "chest:" : "kill:";
			for (String name : spec.gameNames) {
				for (String variant : name.startsWith("the ") ? List.of(name, name.substring(4)) : List.of(name, "the " + name)) {
					String key = metric + variant;
					if (!hiscoreNames.contains(key))
						candidates.computeIfAbsent(key, ignored -> new HashSet<>()).add(encounter.kcKeys().get(0));
				}
			}
		}
		Map<String, String> reviewed = new HashMap<>();
		candidates.forEach((name, keys) -> { if (keys.size() == 1) reviewed.put(name, keys.iterator().next()); });
		return Map.copyOf(reviewed);
	}

	private static String identity(String name) {
		String value = name.strip().toLowerCase(Locale.ROOT).replaceFirst("^the ", "");
		return value.replaceAll("[^a-z0-9]", "");
	}

	private final Map<String, String> reviewedKills;
	private final Set<String> manualKeys;
	private final Function<String, CompletableFuture<Map<String, Long>>> hiscores;
	// Client-thread only. One attempt per authenticated host login scope, not per hop.
	private AccountScope calibrationAttempted;
	private Binding calibrationBinding;
	private int calibrationTicks;
	private final Client client;
	private final AccountStore store;
	private final BiConsumer<String, String> record;
	private final Runnable refresh;
	private final NativeAccountEvents events;
	private final MaintenanceObservations maintenance;
	/** Client thread writes: the authenticated hash while LOGGED_IN, else -1. */
	private volatile long hash = -1;
	/** EDT offers, client thread attaches. */
	private final AtomicReference<Binding> attach = new AtomicReference<>();
	private final AtomicReference<Binding> collectionRequest = new AtomicReference<>();
	private final AtomicBoolean refreshQueued = new AtomicBoolean();
	// EDT only.
	private Binding current;
	private AccountScope wantedScope;
	private int wantedGeneration;
	private boolean closed;
	private AccountHistoryWorker.HistoryFiles historyFiles;

	public NativeAccountIntelligence(Object client, AccountStore store, BiConsumer<String, String> record, Runnable refresh, Registry registry) {
		this(client, store, record, refresh, registry, (Function<String, CompletableFuture<Map<String, Long>>>) null);
	}

	public NativeAccountIntelligence(Object client, AccountStore store, BiConsumer<String, String> record, Runnable refresh,
			Registry registry, Object hiscoreClient) {
		this(client, store, record, refresh, registry, hiscoreClient == null ? null :
			player -> lookup((HiscoreClient) hiscoreClient, player));
	}

	NativeAccountIntelligence(Object client, AccountStore store, BiConsumer<String, String> record, Runnable refresh,
			Registry registry, Function<String, CompletableFuture<Map<String, Long>>> hiscores) {
		this.hiscores = hiscores;
		this.reviewedKills = reviewedKills(Objects.requireNonNull(registry));
		Set<String> keys = new HashSet<>();
		for (EncounterDef encounter : registry.encounters()) keys.addAll(encounter.kcKeys());
		this.manualKeys = Set.copyOf(keys);
		this.client = (Client) Objects.requireNonNull(client);
		this.store = Objects.requireNonNull(store);
		Objects.requireNonNull(record);
		// Receipts can never throw out of the terminal paths (the host also makes them nonblocking: DiagnosticLog).
		this.record = (event, detail) -> { try { record.accept(event, detail); } catch (RuntimeException ignored) { /* receipt only */ } };
		this.refresh = Objects.requireNonNull(refresh);
		this.maintenance = new MaintenanceObservations(this.client);
		this.events = new NativeAccountEvents(this.client, true, this::signal, this::detached);
	}

	/** Install the normal client's archive backend before registering for events. */
	public void setHistoryFiles(AccountHistoryWorker.HistoryFiles files) {
		requireEdt();
		if (current != null || wantedScope != null || closed) throw new IllegalStateException("account intelligence already active");
		historyFiles = Objects.requireNonNull(files);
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
		AccountPublication bridge = new AccountPublication(wantedScope, h, wantedGeneration, reviewedKills, Map.of());
		AccountHistoryWorker worker = new AccountHistoryWorker(store, bridge, wantedScope, wantedGeneration,
			outcome -> record.accept("account-intelligence", outcome), historyFiles);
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
		Instant now = Instant.now();
		var storedTears = b.bridge.tearsReadiness();
        builder.maintenance(maintenance.forAccount(b.hash, now,
            storedTears != null && (storedTears.status() == com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus.STALE
                || now.isAfter(storedTears.observedAt().plus(java.time.Duration.ofDays(1)))) ? storedTears : null));
		b.worker.checkpoint(now, false);
		return true;
	}

	@Override
	public boolean requestCollectionSync(AccountScope scope) {
		requireEdt();Binding b=current;
		return !closed&&b!=null&&b.scope.equals(scope)&&b.hash==hash&&!b.bridge.retired()&&collectionRequest.compareAndSet(null,b);
	}

	@Override
	public boolean canEnterManualKc(AccountScope scope, String key) {
		requireEdt();
		Binding b = current;
		return !closed && b != null && b.scope.equals(scope) && b.hash == hash && !b.bridge.retired()
			&& manualKeys.contains(key);
	}

	@Override
	public boolean enterManualKc(AccountScope scope, String key, int value) {
		requireEdt();
		if (value < 0 || !canEnterManualKc(scope, key)) return false;
		Binding b = current;
		Instant now = Instant.now();
		AccountObservation row = new AccountObservation(b.scope, b.hash, AccountObservation.Source.MANUAL_KC,
			AccountObservation.State.INCOMPLETE, ++b.manualSequence, now,
			Map.of(key, Evidence.count(value, now, "Manual entry (unverified)")), Set.of());
		if (!b.bridge.offer(List.of(row))) return false;
		requestRefresh();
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
		if (b != null && loggedIn && h == b.hash && attach.compareAndSet(b, null)) {
			if (events.attach(b.scope, b.hash, b.bridge)) {
				calibrationBinding = b;
				calibrationTicks = 0;
			} else if (!b.bridge.retired()) attach.compareAndSet(null, b);
		}
		Instant now = Instant.now();
		if (maintenance.tick(now)) signalMaintenance();
        recordTears();
		events.tick(now);
		Binding request=collectionRequest.getAndSet(null);
		if (request != null && loggedIn && request.hash == h && !request.bridge.retired())
			events.requestCollectionSync(request.scope, Instant.now());
		calibrate();
	}

	/** Normal Hiscores includes ordinary and Ironman accounts. Nonstandard worlds are excluded by the
	 * same policy as native account observations. Use the injected RuneLite asynchronous client. */
	private static CompletableFuture<Map<String, Long>> lookup(HiscoreClient client, String player) {
		return client.lookupAsync(player, HiscoreEndpoint.NORMAL).thenApply(result -> {
			Map<String, Long> rows = new HashMap<>();
			if (result == null || !player.equalsIgnoreCase(result.getPlayer())) return rows;
			for (HiscoreSkill skill : HiscoreSkill.values()) {
				String key = ACTIVITY_METRICS.get(skill);
				if (key == null) {
					if (skill.getType() != HiscoreSkillType.BOSS) continue;
					key = "boss:" + skill.getName().strip().toLowerCase(Locale.ROOT);
				}
				net.runelite.client.hiscore.Skill entry = result.getSkill(skill);
				if (entry != null && entry.getLevel() >= 0)
					rows.put(key, (long) entry.getLevel());
			}
			return rows;
		});
	}

	private void calibrate() {
		Binding b = calibrationBinding;
		if (hiscores == null || b == null || b.scope.equals(calibrationAttempted) ||
				b.bridge.retired() || client.getGameState() != GameState.LOGGED_IN || hash != b.hash) return;
		if (++calibrationTicks < 3) return;
		try {
			if (client.getAccountHash() != b.hash || client.getWorldType() == null ||
					!Collections.disjoint(client.getWorldType(), RuneLiteAccountObserver.NONSTANDARD_WORLDS)) return;
			Player local = client.getLocalPlayer();
			String player = local == null ? null : local.getName();
			if (player == null || player.isBlank()) return;
			calibrationAttempted = b.scope;
			Instant requested = Instant.now();
			hiscores.apply(player).orTimeout(15, TimeUnit.SECONDS).whenComplete((counts, error) -> {
				if (error != null || counts == null || b.bridge.retired() || hash != b.hash) return;
				Map<String, Evidence<?>> rows = new HashMap<>();
				counts.forEach((key, count) -> {
					if ((reviewedKills.containsKey(key) || activityMetric(key)) && count != null && count >= 0 && count <= Integer.MAX_VALUE)
						rows.put(key, Evidence.quantity(count, requested, "Official Hiscores (may lag live game)"));
				});
				if (rows.isEmpty()) return; // unranked is not zero
				AccountObservation observation = new AccountObservation(b.scope, b.hash, AccountObservation.Source.HISCORE_KC,
					AccountObservation.State.INCOMPLETE, 1, requested, rows, Set.of());
				if (b.bridge.offer(List.of(observation))) signal(b.scope);
			});
		} catch (RuntimeException unavailable) {
			// No retries and no account identifier in diagnostics.
			calibrationAttempted = b.scope;
		}
	}

	@Subscribe
	public void onVarbitChanged(VarbitChanged event) {
		if (event != null && maintenance.varChanged(event.getVarpId(), event.getVarbitId())) {
            recordTears();
            signalMaintenance();
        }
		events.onVarbitChanged(event);
	}

	@Subscribe
	public void onWidgetLoaded(WidgetLoaded event) { events.onWidgetLoaded(event); }

	@Subscribe
	public void onScriptPostFired(ScriptPostFired event) { events.onScriptPostFired(event); }
	@Subscribe public void onScriptPreFired(net.runelite.api.events.ScriptPreFired e) { events.onScriptPreFired(e); }

	@Subscribe
	public void onChatMessage(ChatMessage event) {
		if (event != null && maintenance.chat(event.getType(), event.getName(), event.getMessage(), Instant.now())) signalMaintenance();
		events.onChatMessage(event);
	}

    private void recordTears() {
        Binding binding = calibrationBinding;
        var row = maintenance.tearsReading(hash);
        if (binding == null || binding.hash != hash || row == null || row == binding.lastTears) return;
        var delta = new AccountObservation(binding.scope, hash, AccountObservation.Source.TEARS_READINESS,
            AccountObservation.State.VERIFIED, ++binding.tearsSequence, row.observedAt(), Map.of("journal", row), Set.of());
        if (binding.bridge.offer(List.of(delta))) {
            binding.lastTears = row;
            signalMaintenance();
        }
    }

	private void signalMaintenance() {
		if (!refreshQueued.compareAndSet(false, true)) return;
		SwingUtilities.invokeLater(() -> {
			refreshQueued.set(false);
			requestRefresh();
		});
	}

	@Override public void setSessionCounts(BiConsumer<String, java.util.Map<String, Long>> listener) {
		events.setSessionCounts(listener);
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event) {
		if (event != null && event.getGameState() != GameState.LOGGED_IN) {
			hash = -1;
			if (event.getGameState() != GameState.LOADING) maintenance.reset();
			calibrationBinding = null;
			collectionRequest.set(null);
		}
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
		long tearsSequence;
        com.feralenterprises.raccoon.playtest.r02.fixture.Evidence<String> lastTears;
        long manualSequence; // EDT only; independent manual source

		Binding(AccountScope scope, int generation, long hash, AccountPublication bridge, AccountHistoryWorker worker) {
			this.scope = scope;
			this.generation = generation;
			this.hash = hash;
			this.bridge = bridge;
			this.worker = worker;
		}
	}
}
