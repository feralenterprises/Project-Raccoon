package com.feralenterprises.raccoon.playtest.r02.host;

import com.feralenterprises.raccoon.playtest.r02.shared.FriendsPreferences;
import com.feralenterprises.raccoon.playtest.r02.shared.OutfitPreferences;
import com.feralenterprises.raccoon.playtest.r02.assembly.LaneInputsArchive;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteRegistration;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.theme.FontSource;
import java.awt.BorderLayout;
import java.awt.Container;
import java.io.IOException;
import java.nio.file.Path;
import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed;
import com.feralenterprises.raccoon.playtest.r02.shared.PvpFeed;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.function.Supplier;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

/**
 * The RuneLite-independent half of the native host plugin: profile guard, run record, background package load,
 * mounting into the two sidebar containers, the account-scope guard and teardown. The plugin only adds and removes
 * its navigation buttons and forwards GameState names. Teardown is safe at any point: {@link #stop} retires the load
 * (a load finishing later is discarded unmounted), disposes the session and empties both containers.
 */
public final class HostLifecycle {
	/** Launcher-set system properties (all host-owned; none comes from the game). */
	public static final String PACKAGE = "raccoon.r02.package", LANE_INPUTS = "raccoon.r02.laneInputs", RUN = "raccoon.r02.run", HOST_SHA = "raccoon.r02.host.sha256",
		LOCK_SHA = "raccoon.r02.lock.sha256", COMMIT = "raccoon.r02.commit", MODE = "raccoon.r02.mode",
		/** The private approved-art pack (owner repair): with it the shell and components use the approved R02 look. */
		ART = "raccoon.r02.art";
	/** Launch mode. Only an explicit REVIEW request with an isolated profile can load the demo. */
	public static final String MODE_PLAY = "play";
	public static final String MODE_REVIEW = "review";

	private final Properties props;
	private final FontSource fonts;
	private final AssetProvider nativeAssets;
	private final ClassLoader laneLoader;
	private final Container shellTarget;
	private final Container controlsTarget;
	private java.util.function.Consumer<com.feralenterprises.raccoon.ui.shell.RaccoonShell> sidebarWidthMount = shell -> { };
	private com.feralenterprises.raccoon.playtest.r02.shared.BankPlacement bankPlacement;
	private volatile RunRecord record;
	private java.util.function.BiFunction<String, Runnable, java.awt.image.BufferedImage> nativeByName = (n, r) -> null;
	private com.feralenterprises.raccoon.ui.r02.art.ArtPack artPack;
	private java.util.concurrent.ExecutorService artDecoder;
	private PlaytestSession session;
	private LiveObservation pendingMountReading;
	private TypographyPreferences typographyPreferences;
	private FriendsPreferences friendsPreferences = FriendsPreferences.NONE;
	private OutfitPreferences outfitPreferences = OutfitPreferences.NONE;
	public void setOutfitPreferences(OutfitPreferences preferences) { outfitPreferences = Objects.requireNonNull(preferences); }
	private ClientPhase phase = ClientPhase.SUSPENDED;
	private int token;
	private boolean running;
	private String failure;
	private Map<String, Integer> lastTeardown;
	private String lastSize;
	private final java.awt.event.ComponentListener sizeRecorder = new java.awt.event.ComponentAdapter() {
		@Override public void componentResized(java.awt.event.ComponentEvent e) {
			String sz = shellTarget.getWidth() + "x" + shellTarget.getHeight();
			if (record != null && running && !sz.equals(lastSize)) { lastSize = sz; record.event("panel-size", sz + " scale=" + scale()); }
		}
	};

	public HostLifecycle(Properties props, FontSource fonts, AssetProvider nativeAssets, ClassLoader laneLoader,
		Container shellTarget, Container controlsTarget) {
		this.props = Objects.requireNonNull(props);
		this.fonts = Objects.requireNonNull(fonts);
		this.nativeAssets = nativeAssets;
		this.laneLoader = Objects.requireNonNull(laneLoader);
		this.shellTarget = Objects.requireNonNull(shellTarget);
		this.controlsTarget = Objects.requireNonNull(controlsTarget);
		// PLAY: Current Activity's engine (Burrow, Java 11 port) exists before the first game event reaches the glue;
		// its notes go to the run record once start() has opened it.
		if (play()) {
			ActivityFeed f = activityFeed(laneLoader, (e, d) -> { RunRecord r = record; if (r != null) r.event(e, d); });
			activityFeed = f == null ? ActivityFeed.NONE : f;
			pvpFeed = newPvpFeed();
		}
	}

	/**
	 * EDT. Verifies the profile (throws: the plugin must not start), opens the run record and loads the package in
	 * the background. {@code initialPhase} is read on the EDT when the session mounts.
	 */
	public void start(Path runeliteDir, Supplier<ClientPhase> initialPhase) throws IOException {
		requireEdt();
		if (running) throw new IllegalStateException("already started");
		Path profile = play() ? ProfileGuard.checkOwn(props.getProperty("user.home"), runeliteDir, props.getProperty(ProfileGuard.PROFILE_PROPERTY))
			: ProfileGuard.check(props.getProperty("user.home"), runeliteDir, props.getProperty(ProfileGuard.PROFILE_PROPERTY), false);
		playHome = profile;
		String run = props.getProperty(RUN, "run-unnamed");
		if (!run.matches("[A-Za-z0-9-]{1,64}")) throw new IllegalStateException("bad run id");
		// PLAY: beside the launcher's run record in Raccoon's own folder, never inside the owner's RuneLite folder.
		record = RunRecord.in(play() ? ProfileGuard.playRunDir(profile, run).resolve("host") : runeliteDir.resolve("raccoon-r02-playtest").resolve(run));
		record.event("start", "mode=" + (play() ? "play" : "review") + " profile=" + profile.getFileName() + " commit=" + safe(COMMIT) + " host=" + safe(HOST_SHA) + " lock=" + safe(LOCK_SHA)
			+ " java=" + System.getProperty("java.version") + " dpiaware=" + System.getProperty("sun.java2d.dpiaware", "unset")
			+ " uiScale=" + System.getProperty("sun.java2d.uiScale", "unset"));
		running = true;
		// A restart after stop(): the closed feed was retired, so this run gets a new one.
		if (play() && activityFeed == ActivityFeed.NONE) {
			ActivityFeed f = activityFeed(laneLoader, (e, d) -> { RunRecord r = record; if (r != null) r.event(e, d); });
			if (f != null) activityFeed = f;
		}
		if (play() && pvpFeed == PvpFeed.NONE) pvpFeed = newPvpFeed();
		shellTarget.addComponentListener(sizeRecorder);
		show(shellTarget, "Loading the frozen R02 package...");
		show(controlsTarget, "Loading...");
		String pkg = props.getProperty(PACKAGE);
		String laneInputs = props.getProperty(LANE_INPUTS);
		String art = props.getProperty(ART);
		int mine = ++token;
		Thread t = new Thread(() -> {
			try {
				PlaytestSession.Package loaded = PlaytestSession.Package.load(pkg == null ? null : Paths.get(pkg));
				com.feralenterprises.raccoon.ui.r02.R02Look look = art == null ? null : openLook(Paths.get(art));
				record.event("art", look == null ? "absent (prototype painting)" : "approved pack entries=" + artPack.entries()
					+ " images=" + look.skin.art.index().entries().size());
				// Lane entries read private inputs: off the EDT, after the frozen package is verified.
				FixtureDispatcher fixtures = PlaytestSession.newDispatcher(loaded);
				// Lane C: the verified lane item-sprite pack fills frozen bank items the package has no sprite for.
				if (laneInputs != null) loaded.assets.withLaneSprites(LaneInputsArchive.open(Paths.get(laneInputs)));
				List<RouteRegistration> lanes = StaticLaneRegistration.load(laneInputs == null ? null : Paths.get(laneInputs), loaded.root, fixtures);
				record.event("lanes", "static-registration" + (laneInputs == null ? " not-called=no-lane-inputs" : " routes=" + lanes.size()));
				SwingUtilities.invokeLater(() -> mount(mine, loaded, fixtures, lanes, initialPhase, look));
			} catch (IOException | RuntimeException e) {
				String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
				SwingUtilities.invokeLater(() -> fail(mine, msg));
			}
		}, "raccoon-r02-package-load");
		t.setDaemon(true);
		t.start();
	}

	/** Any thread: the client's GameState name. */
	public void gameState(String name) {
		// The gameplay result (not just startup): the first time the client reaches the game world.
		if ("LOGGED_IN".equals(name) && !loggedIn && record != null) { loggedIn = true; record.event("logged-in", "first"); }
		dispatch.gameState(name);
	}

	/** Phases and readings reach the session on the EDT through one fenced, coalescing dispatch. */
	private final LiveDispatch dispatch = new LiveDispatch(new LiveDispatch.Target() {
		@Override public void phase(ClientPhase p) { applyPhase(p); }
		@Override public void accountUnavailable() {
			if (session != null && running && play()) session.accountUnavailable();
		}
		@Override public void live(LiveObservation latest) {
			if (!running || !play()) return;
			if (session == null) pendingMountReading = latest;
			else publishLive(latest);
		}
	}, LiveDispatch.swing());

	private void publishLive(LiveObservation latest) {
		if (session.live(latest) && !liveRecorded) {
			liveRecorded = true;
			record.event("live", "first reading published");
		}
	}

	/**
	 * Before {@link #start}: native game art by approved manifest name ({@code sprite-<archive>_<file>-...},
	 * {@code item-<id>-...}) through RuneLite's SpriteManager/ItemManager; non-blocking, null until loaded, then the
	 * callback runs (any thread).
	 */
	public void setNativeArtByName(java.util.function.BiFunction<String, Runnable, java.awt.image.BufferedImage> f) { nativeByName = Objects.requireNonNull(f); }

	/** The normal account experience is the default. */
	public boolean play() { return !MODE_REVIEW.equals(props.getProperty(MODE)); }

	/** Any thread: a live reading from the game client (PLAY mode only; ignored before mount and after stop). */
	public void live(LiveObservation o) {
		// Coalesced: readings arrive on every XP drop and container change; only the newest pending one is published.
		dispatch.live(o);
	}

	/** Client thread: the authenticated identity has become unreadable. */
	public void liveAccountUnavailable() {
		dispatch.accountUnavailable();
	}

	private volatile boolean loggedIn;
	private volatile boolean liveRecorded;


	/** Before {@link #start}: typography uses the active RuneLite configuration profile. */
	public void setTypographyPreferences(java.util.function.Function<String, String> read,
		java.util.function.BiConsumer<String, String> write) {
		typographyPreferences = new TypographyPreferences(read, write);
	}

	public void refreshTypographyPreferences() {
		if (running && session != null && typographyPreferences != null)
			typographyPreferences.refresh(session.fixtures());
	}

	/** Install the profile-backed bank setting before the native panel mounts. EDT. */
	private com.feralenterprises.raccoon.playtest.r02.shared.SwapHighlight swapHighlight;
	public void setSwapHighlight(com.feralenterprises.raccoon.playtest.r02.shared.SwapHighlight highlight) { swapHighlight = highlight; }

	public void setBankPlacement(com.feralenterprises.raccoon.playtest.r02.shared.BankPlacement placement) {
		bankPlacement = Objects.requireNonNull(placement);
	}

	/** Bind the native width preference to the new shell before placing it in its host panel. EDT. */
	public void setSidebarWidthMount(java.util.function.Consumer<com.feralenterprises.raccoon.ui.shell.RaccoonShell> bind) {
		sidebarWidthMount = Objects.requireNonNull(bind);
	}

	/** Set before mount. The host passes existing account-scoped RuneLite configuration to Friends in PLAY. */
	public void setFriendsPreferences(FriendsPreferences preferences) {
		friendsPreferences = Objects.requireNonNull(preferences);
	}

	/** PLAY: the game client (as Object: this class has no RuneLite dependency) and the plugin's event bus hooks. */
	private Object nativeClient;
	private Object nativeHiscoreClient;
	private java.util.function.Consumer<Object> registerEvents = o -> { }, unregisterEvents = o -> { };
	private AccountIntelligence intelligence;
	private Object intelligenceEvents;

	/**
	 * Before {@link #start}: the native client and event-bus hooks for central account intelligence (PLAY only).
	 * {@value #INTELLIGENCE}={@code off} keeps it unloaded (the previous behavior: those sources read unavailable).
	 */
	public void setNativeIntelligence(Object client, java.util.function.Consumer<Object> register, java.util.function.Consumer<Object> unregister) {
		nativeClient = client;
		registerEvents = Objects.requireNonNull(register);
		unregisterEvents = Objects.requireNonNull(unregister);
	}

	/** Optional injected RuneLite service; only PLAY account intelligence can use it. */
	public void setNativeHiscores(Object client) { nativeHiscoreClient = client; }

	/** Launcher/system property: {@code off} disables native account intelligence in PLAY. */
	public static final String INTELLIGENCE = "raccoon.r02.intelligence";

	/** The host JAR's native account intelligence, or null when absent (stub builds), disabled or failing to load. */
	static AccountIntelligence accountIntelligence(ClassLoader loader, Object client, AccountStore store,
			java.util.function.BiConsumer<String, String> record, Runnable refresh, Registry registry, Object hiscoreClient) {
		if (client == null || store == null) return null;
		try {
			Class<?> c = Class.forName("com.feralenterprises.raccoon.playtest.r02.intelligence.NativeAccountIntelligence", true, loader);
			Object a = c.getConstructor(Object.class, AccountStore.class, java.util.function.BiConsumer.class, Runnable.class, Registry.class, Object.class)
				.newInstance(client, store, record, refresh, registry, hiscoreClient);
			record.accept("account-intelligence", "native account intelligence ready (quests, diaries, mode, Slayer, logs)");
			return (AccountIntelligence) a;
		} catch (ClassNotFoundException absent) {
			return null;
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			record.accept("account-intelligence", "native account intelligence unavailable (" + e.getClass().getSimpleName() + ")");
			return null;
		}
	}

	/** Before start: the dev host delegates through its optional real-client combat module. */
	public void setNativeGson(Object gson) {
		if (gson == null) return;
		try {
			Class<?> bridge = Class.forName("gg.feral.burrow.gearlab.TptOptimizerBridge", true, laneLoader);
			Class<?> gsonType = Class.forName("com.google.gson.Gson", false, laneLoader);
			bridge.getMethod("useGson", gsonType).invoke(null, gson);
		} catch (ClassNotFoundException absent) {
			// Offline host builds omit the real combat module.
		} catch (ReflectiveOperationException failure) {
			throw new IllegalStateException("could not bind the client's Gson", failure);
		}
	}

	/** EDT. Safe before, during or after the load; idempotent. Returns the teardown report (null if never mounted). */
	/** The host JAR's combat planner, or null when it is not on this class path (stub builds, tests). */
	static com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor combatAdvisor(ClassLoader loader, java.util.function.BiConsumer<String, String> record,
			Path loadouts) {
		try {
			Class<?> c = Class.forName("com.feralenterprises.raccoon.playtest.r02.combat.BurrowCombatAdvisor", true, loader);
			Object a = c.getConstructor(java.util.function.BiConsumer.class, Path.class).newInstance(record, loadouts);
			record.accept("combat", "Best in Bank planner ready (Burrow core, Java 11 port)");
			return (com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor) a;
		} catch (ClassNotFoundException absent) {
			return null;
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			record.accept("combat", "Best in Bank planner unavailable (" + e.getClass().getSimpleName() + ")");
			return null;
		}
	}

	/** PLAY: the mounted run's combat planner, closed at stop. */
	private volatile com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor combatAdvisor;
	/** BIB-001.4 (PAR-05): the Outfitter's offer to the player's own bank controls; one per host, retracted on stop. */
	private final com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation.Live bankPreparation = new com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation.Live();

	/** Read on the RuneLite client thread by the bank controls; only ever the signed-in account's offer. */
	public com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation.Board bankPreparation() { return bankPreparation; }

	/**
	 * BIB-003.3: the standalone Pre-pot shelf for the open bank's items, from the mounted run's central planner (null
	 * before a run is mounted or after stop). Read on the RuneLite client thread; independent of the Outfitter.
	 */
	public java.util.function.Function<java.util.Map<Integer, Long>, com.feralenterprises.raccoon.playtest.r02.shared.BankShelf> prePotShelf() {
		return bank -> {
			com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor a = combatAdvisor;
			return a == null ? null : a.prePotShelf(bank);
		};
	}
	/** PLAY: Current Activity's engine; the plugin glue feeds it on the client thread (read by any thread). */
	private volatile ActivityFeed activityFeed = ActivityFeed.NONE;

	/** The feed the plugin glue passes game signals to; {@link ActivityFeed#NONE} in REVIEW or when absent. */
	public ActivityFeed activityFeed() { return activityFeed; }

	/** PVP-001, PLAY: the PvP page's feed; the glue passes the character's own signals (read by any thread). */
	private volatile PvpFeed pvpFeed = PvpFeed.NONE;
	public PvpFeed pvpFeed() { return pvpFeed; }
	private PvpFeed newPvpFeed() {
		return new com.feralenterprises.raccoon.playtest.r02.shared.pvp.LivePvpFeed((e, d) -> { RunRecord r = record; if (r != null) r.event(e, d); });
	}

	static ActivityFeed activityFeed(ClassLoader loader, java.util.function.BiConsumer<String, String> record) {
		try {
			Class<?> c = Class.forName("com.feralenterprises.raccoon.playtest.r02.combat.BurrowActivityFeed", true, loader);
			Object a = c.getConstructor(java.util.function.BiConsumer.class).newInstance(record);
			record.accept("activity", "Current Activity engine ready (Burrow core, Java 11 port)");
			return (ActivityFeed) a;
		} catch (ClassNotFoundException absent) {
			return null;
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			record.accept("activity", "Current Activity engine unavailable (" + e.getClass().getSimpleName() + ")");
			return null;
		}
	}

	/** Records EDT stalls (input freezes) with their sampled code frames while the shell is mounted. */
	private EdtWatchdog watchdog;
	/** PLAY: bounded nonblocking receipts for the store, planner and intelligence (null before mount and after stop). */
	private DiagnosticLog diagnostics;

	/** A receipt from teardown that can never throw (the record itself may be failing). */
	private void quiet(String event, String detail) {
		try { if (record != null) record.event(event, detail); } catch (RuntimeException ignored) { /* teardown continues */ }
	}

	/** PLAY: the persistent per-account record, and the owner's home it lives in. */
	private AccountStore accountStore;
	/** OBJ-001: closed before the store so its latest unsaved book is handed to the store's terminal budget. */
	private com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveService objectiveService;
	private Path playHome;

	public Map<String, Integer> stop() {
		requireEdt();
		if (!running) return lastTeardown;
		running = false;
		pendingMountReading = null;
		token++;
		if (watchdog != null) { watchdog.stop(); watchdog = null; }
		// Solis review of #17: the planner's two workers and Current Activity's publications end with the run; queued
		// deliveries are retired, nothing waits on the EDT.
		bankPreparation.retract();
		if (combatAdvisor != null) { combatAdvisor.close(); combatAdvisor = null; }
		ActivityFeed feed = activityFeed;
		activityFeed = ActivityFeed.NONE;
		feed.close();
		PvpFeed pvp = pvpFeed;
		pvpFeed = PvpFeed.NONE;
		pvp.close();
		shellTarget.removeComponentListener(sizeRecorder);
		// Lifecycle checkpoint: the session ends first, so its live scope's terminal handoff (LiveFrame scope end) is
		// submitted while the account store still accepts it; the store closes after, letting accepted writes finish.
		// Residual shutdown blocker: a failing disposal or receipt can never skip unregister, close or store close; the
		// "stopped" receipt is written last and quietly (it may itself fail).
		String stopped = "before mount";
		if (session != null) {
			try {
				session.dispose();
				lastTeardown = session.teardownReport();
				stopped = PlaytestSession.clean(lastTeardown) ? "teardown clean" : "teardown NOT clean";
			} catch (RuntimeException e) {
				lastTeardown = session.teardownReport();
				stopped = "teardown failed " + e.getClass().getSimpleName();
			} finally { session = null; }
		}
		// After the session (its live scope already ended and queued final history), before the store closes.
		// Review blocker 1: no receipt or failure here may escape before the store closes.
		if (intelligence != null) {
			try { unregisterEvents.accept(intelligenceEvents); } catch (RuntimeException e) { quiet("account-intelligence", "unregister failed " + e.getClass().getSimpleName()); }
			try { intelligence.close(); } catch (RuntimeException e) { quiet("account-intelligence", "close failed " + e.getClass().getSimpleName()); }
			intelligence = null;
			intelligenceEvents = null;
		}
		if (objectiveService != null) {
			try { objectiveService.close(); } catch (RuntimeException e) { quiet("objectives", "close failed " + e.getClass().getSimpleName()); }
			objectiveService = null;
		}
		if (accountStore != null) { accountStore.close(); accountStore = null; }
		if (diagnostics != null) { diagnostics.close(); diagnostics = null; }
		quiet("stopped", stopped);
		empty(shellTarget);
		empty(controlsTarget);
		if (artDecoder != null) { artDecoder.shutdownNow(); artDecoder = null; }
		if (artPack != null) { try { artPack.close(); } catch (IOException ignored) { } artPack = null; }
		return lastTeardown;
	}

	public PlaytestSession session() { return session; }
	public RunRecord record() { return record; }
	public String failure() { return failure; }
	public boolean running() { return running; }

	/** Off the EDT: opens and verifies the art pack, and builds the approved look over it (decoding on a daemon thread). */
	private com.feralenterprises.raccoon.ui.r02.R02Look openLook(java.nio.file.Path file) throws IOException {
		artPack = com.feralenterprises.raccoon.ui.r02.art.ArtPack.open(file);
		artDecoder = java.util.concurrent.Executors.newSingleThreadExecutor(r -> { Thread d = new Thread(r, "raccoon-r02-art"); d.setDaemon(true); return d; });
		java.util.function.Function<String, java.awt.image.BufferedImage> natives = n -> nativeByName.apply(n, () -> SwingUtilities.invokeLater(() -> {
			if (session != null && running) session.shell().repaint();
		}));
		com.feralenterprises.raccoon.ui.r02.R02Skin skin = artPack.skin(new com.feralenterprises.raccoon.ui.r02.type.R02Type(), artDecoder, natives);
		skin.art.preload(skin.art.index().entries().keySet());
		return new com.feralenterprises.raccoon.ui.r02.R02Look(skin, com.feralenterprises.raccoon.playtest.r02.shared.R02RailIcons.byDestination());
	}

	private void mount(int mine, PlaytestSession.Package loaded, FixtureDispatcher fixtures, List<RouteRegistration> lanes,
		Supplier<ClientPhase> initialPhase, com.feralenterprises.raccoon.ui.r02.R02Look look) {
		if (mine != token || !running) { if (record != null) record.event("discarded", "late package load after stop"); return; }
		if (typographyPreferences != null) typographyPreferences.bind(fixtures);
		PlaytestSession s = new PlaytestSession(loaded, fixtures, fonts, nativeAssets, lanes, record, look, play());
		if (play()) {
			s.setMode(PlaytestSession.Mode.PLAY);
			s.setLiveAccountCheck(dispatch::acceptsAccount);
			s.composition().setBankPlacement(bankPlacement);
			s.composition().setSwapHighlight(swapHighlight);
			s.composition().setFriendsPreferences(friendsPreferences);
			s.composition().setOutfitPreferences(outfitPreferences);
			// Raccoon's own folder in the owner's home, beside the PLAY run records; one file per opaque account key.
			// Store, planner and intelligence receipts run on the EDT and in terminal handoff: bounded, nonblocking,
			// nonthrowing, written to account-events.log by their own daemon writer (review blocker 1).
			diagnostics = new DiagnosticLog(record.accountRecord()::event);
			accountStore = new AccountStore(playHome.resolve(".raccoon-r02-playtest").resolve("accounts"), diagnostics);
			s.setAccountStore(accountStore);
			// The combat planner (Burrow core, Java 11 port) ships only in the real host JAR: loaded by name, absent in stubs.
			com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor advisor = combatAdvisor(laneLoader, diagnostics, playHome.resolve(".raccoon-r02-playtest").resolve("loadouts"));
			if (advisor != null) s.setCombatAdvisor(advisor);
			s.setBankPreparation(bankPreparation);
			combatAdvisor = advisor;
			activityFeed.attachHistory(accountStore, fixtures.registry(), () -> {
				if (running && session == s) s.refreshLive();
			});
			s.setActivityFeed(activityFeed);
			pvpFeed.attachStore(accountStore);
			s.setPvpFeed(pvpFeed);
			// OBJ-001: persistent objectives over Central Intelligence snapshots and ACT-02 evidence; reads and writes
			// share the account store's single worker. Wall time stamps objectives (archived sessions carry wall time).
			com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveService objectives =
				new com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveService(accountStore, fixtures::current, activityFeed,
					java.time.Instant::now, diagnostics);
			// Same-scope revisions credit new evidence even with no page open; a new scope binds on its first revision.
			fixtures.setOnPublication(snapshot -> { if (running && session == s) objectives.sync(); });
			s.setObjectives(objectives);
			objectiveService = objectives;
			if (!"off".equals(props.getProperty(INTELLIGENCE, System.getProperty(INTELLIGENCE)))) {
				AccountIntelligence ai = accountIntelligence(laneLoader, nativeClient, accountStore, diagnostics, () -> {
					if (session != null && running) session.refreshLive();
				}, fixtures.registry(), nativeHiscoreClient);
				if (ai != null) {
					try {
						ai.setSessionCounts(activityFeed::sessionCounts);
					registerEvents.accept(ai);
						intelligence = ai;
						intelligenceEvents = ai;
						s.setAccountIntelligence(ai);
					} catch (RuntimeException e) {
						diagnostics.accept("account-intelligence", "event registration failed " + e.getClass().getSimpleName());
						try { ai.close(); } catch (RuntimeException closeFailure) { diagnostics.accept("account-intelligence", "close failed"); }
					}
				}
			}
		}
		sidebarWidthMount.accept(s.shell());
		// PLAY: the simulated-data controls are never mounted (the plugin adds no toolbar button for them either).
		PlaytestControls c = play() ? null : new PlaytestControls(s);
		session = s;
		if (watchdog == null) { watchdog = new EdtWatchdog(record.watchdogRecord()::event); watchdog.start(); }
		place(shellTarget, s.shell());
		if (c != null) place(controlsTarget, c);
		phase = initialPhase.get();
		s.start(phase);
		LiveObservation waiting = pendingMountReading;
		pendingMountReading = null;
		if (waiting != null && phase == ClientPhase.AUTHENTICATED && dispatch.acceptsAccount(waiting.accountKey()))
			publishLive(waiting);
	}

	private void fail(int mine, String msg) {
		if (mine != token || !running) return;
		failure = msg;
		record.event("refused", "package: " + msg.replaceAll("\\S*[/\\\\]\\S*", "<path>").replaceAll("[^A-Za-z0-9 _.,:;=+()#<>-]", "_"));
		show(shellTarget, "<html>The R02 playtest could not start.<br>" + escape(msg) + "</html>");
		show(controlsTarget, "Not started");
	}

	private void applyPhase(ClientPhase p) {
		phase = p;
		if (session != null && running) session.clientPhase(p);
	}

	/** The device scale of the panel's screen (1.0 when unknown or headless). */
	private String scale() {
		java.awt.GraphicsConfiguration gc = shellTarget.getGraphicsConfiguration();
		return gc == null ? "unknown" : String.valueOf(gc.getDefaultTransform().getScaleX());
	}

	private static void place(Container target, JComponent c) {
		target.removeAll();
		target.setLayout(new BorderLayout());
		target.add(c, BorderLayout.CENTER);
		target.revalidate();
		target.repaint();
	}

	private static void show(Container target, String text) {
		JLabel l = new JLabel(text, SwingConstants.CENTER);
		l.setForeground(java.awt.Color.LIGHT_GRAY);
		JComponent box = new javax.swing.JPanel(new BorderLayout());
		box.setOpaque(false);
		box.add(l, BorderLayout.NORTH);
		place(target, box);
	}

	private static void empty(Container target) {
		target.removeAll();
		target.revalidate();
		target.repaint();
	}

	private String safe(String key) {
		String v = props.getProperty(key, "unset");
		return v.matches("[A-Za-z0-9.-]{1,80}") ? v : "invalid";
	}

	private static String escape(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }

	private static void requireEdt() {
		if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("EDT only");
	}
}
