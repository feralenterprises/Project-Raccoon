package com.feralenterprises.raccoon.playtest.r02.host;

import com.feralenterprises.raccoon.playtest.r02.assembly.LaneInputsArchive;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteRegistration;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.theme.FontSource;
import java.awt.BorderLayout;
import java.awt.Container;
import java.io.IOException;
import java.nio.file.Path;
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
	/** {@value #MODE} value of the play launch (the owner signs in); anything else is the no-login review. */
	public static final String MODE_PLAY = "play";

	private final Properties props;
	private final FontSource fonts;
	private final AssetProvider nativeAssets;
	private final ClassLoader laneLoader;
	private final Container shellTarget;
	private final Container controlsTarget;
	private RunRecord record;
	private java.util.function.BiFunction<String, Runnable, java.awt.image.BufferedImage> nativeByName = (n, r) -> null;
	private com.feralenterprises.raccoon.ui.r02.art.ArtPack artPack;
	/** The verified playtest profile: the skin preference and community skins live here. */
	private volatile Path profileDir;
	private java.util.concurrent.ExecutorService artDecoder;
	private PlaytestSession session;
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
	}

	/**
	 * EDT. Verifies the profile (throws: the plugin must not start), opens the run record and loads the package in
	 * the background. {@code initialPhase} is read on the EDT when the session mounts.
	 */
	public void start(Path runeliteDir, Supplier<ClientPhase> initialPhase) throws IOException {
		requireEdt();
		if (running) throw new IllegalStateException("already started");
		Path profile = ProfileGuard.check(props.getProperty("user.home"), runeliteDir, props.getProperty(ProfileGuard.PROFILE_PROPERTY), play());
		profileDir = profile;
		String run = props.getProperty(RUN, "run-unnamed");
		if (!run.matches("[A-Za-z0-9-]{1,64}")) throw new IllegalStateException("bad run id");
		record = RunRecord.in(runeliteDir.resolve("raccoon-r02-playtest").resolve(run));
		record.event("start", "mode=" + (play() ? "play" : "review") + " profile=" + profile.getFileName() + " commit=" + safe(COMMIT) + " host=" + safe(HOST_SHA) + " lock=" + safe(LOCK_SHA)
			+ " java=" + System.getProperty("java.version") + " dpiaware=" + System.getProperty("sun.java2d.dpiaware", "unset")
			+ " uiScale=" + System.getProperty("sun.java2d.uiScale", "unset"));
		running = true;
		shellTarget.addComponentListener(sizeRecorder);
		show(shellTarget, "Loading the frozen R02 package...");
		show(controlsTarget, "Loading...");
		String pkg = props.getProperty(PACKAGE);
		String laneInputs = props.getProperty(LANE_INPUTS);
		String art = props.getProperty(ART);
		int mine = ++token;
		Thread t = new Thread(() -> {
			try {
				// No private review package: a normal install (reference catalogs, live account values, no demo). The private
				// lane inputs are development material and are only used together with the review package.
				PlaytestSession.Package loaded = pkg == null ? PlaytestSession.Package.builtIn() : PlaytestSession.Package.load(Paths.get(pkg));
				String lanesZip = pkg == null ? null : laneInputs;
				com.feralenterprises.raccoon.ui.r02.R02Look look = openLook(art == null ? null : Paths.get(art));
				record.event("art", look == null ? "absent (prototype painting)" : "built-in=" + com.feralenterprises.raccoon.ui.r02.art.BuiltInArt.present()
					+ " supplement=" + (artPack == null ? "none" : "approved pack entries=" + artPack.entries())
					+ " images=" + look.skin.art.index().entries().size());
				// Lane entries read private inputs: off the EDT, after the frozen package is verified.
				LaneDiscovery.Inspection found = LaneDiscovery.inspect(laneLoader);
				FixtureDispatcher fixtures = PlaytestSession.newDispatcher(loaded);
				// Lane C: the verified lane item-sprite pack fills frozen bank items the package has no sprite for.
				if (lanesZip != null) loaded.assets.withLaneSprites(LaneInputsArchive.open(Paths.get(lanesZip)));
				List<RouteRegistration> lanes = LaneDiscovery.load(laneLoader, lanesZip == null ? null : Paths.get(lanesZip), loaded.root, fixtures);
				record.event("lanes", "present=" + found.entries.keySet() + " absent=" + found.absent
					+ (lanesZip == null ? " inputs=built-in-reference" : " inputs=private-lane-zip") + " routes=" + lanes.size());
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
		ClientPhase p = ClientPhase.ofGameState(name);
		if (SwingUtilities.isEventDispatchThread()) applyPhase(p);
		else SwingUtilities.invokeLater(() -> applyPhase(p));
	}

	/**
	 * Before {@link #start}: native game art by approved manifest name ({@code sprite-<archive>_<file>-...},
	 * {@code item-<id>-...}) through RuneLite's SpriteManager/ItemManager; non-blocking, null until loaded, then the
	 * callback runs (any thread).
	 */
	public void setNativeArtByName(java.util.function.BiFunction<String, Runnable, java.awt.image.BufferedImage> f) { nativeByName = Objects.requireNonNull(f); }

	/** PLAY launch: the launcher set {@value #MODE}={@value #MODE_PLAY}. */
	public boolean play() { return MODE_PLAY.equals(props.getProperty(MODE)); }

	/** Any thread: a live reading from the game client (PLAY mode only; ignored before mount and after stop). */
	public void live(LiveObservation o) {
		java.util.Objects.requireNonNull(o);
		// Coalesced: readings arrive on every XP drop and container change; only the newest pending one is published.
		if (pendingLive.getAndSet(o) != null) return;
		Runnable r = () -> {
			LiveObservation latest = pendingLive.getAndSet(null);
			if (latest != null && session != null && running) session.live(latest);
		};
		if (SwingUtilities.isEventDispatchThread()) r.run();
		else SwingUtilities.invokeLater(r);
	}

	private final java.util.concurrent.atomic.AtomicReference<LiveObservation> pendingLive = new java.util.concurrent.atomic.AtomicReference<>();

	/** EDT. Safe before, during or after the load; idempotent. Returns the teardown report (null if never mounted). */
	public Map<String, Integer> stop() {
		requireEdt();
		if (!running) return lastTeardown;
		running = false;
		token++;
		shellTarget.removeComponentListener(sizeRecorder);
		if (session != null) {
			session.dispose();
			lastTeardown = session.teardownReport();
			record.event("stopped", PlaytestSession.clean(lastTeardown) ? "teardown clean" : "teardown NOT clean");
			session = null;
		} else {
			record.event("stopped", "before mount");
		}
		empty(shellTarget);
		empty(controlsTarget);
		if (artDecoder != null) { artDecoder.shutdownNow(); artDecoder = null; }
		if (artPack != null) { try { artPack.close(); } catch (IOException ignored) { } artPack = null; }
		return lastTeardown;
	}

	public PlaytestSession session() { return session; }

	/** EDT: the skin registry (built-ins + the profile's raccoon-skins folder) and the saved choice. */
	private void installSkins(com.feralenterprises.raccoon.ui.theme.UiContext ui) {
		java.nio.file.Path dir = profileDir;
		com.feralenterprises.raccoon.ui.r02.skin.SkinRegistry reg = com.feralenterprises.raccoon.ui.r02.skin.SkinRegistry.load(HostLifecycle.class,
			dir == null ? null : dir.resolve("raccoon-skins"));
		com.feralenterprises.raccoon.ui.r02.skin.SkinPreference pref = dir == null ? null : new com.feralenterprises.raccoon.ui.r02.skin.SkinPreference(dir);
		com.feralenterprises.raccoon.ui.r02.skin.SkinPack active = reg.activate(pref == null ? null : pref.load());
		ui.setSkins(reg, id -> {
			if (pref == null) return;
			try { pref.save(id); } catch (IOException e) { record.event("skin", "preference not saved: " + e.getMessage()); }
		});
		record.event("skin", "active=" + active.id + " available=" + reg.skins().size() + " refused=" + reg.refused().keySet());
	}
	public RunRecord record() { return record; }
	public String failure() { return failure; }
	public boolean running() { return running; }

	/**
	 * Off the EDT: builds the approved look over the plugin's built-in art (no private ZIP needed). An optional verified
	 * art pack only supplies approved art still pending provenance. Null only without built-in art and without a pack.
	 */
	private com.feralenterprises.raccoon.ui.r02.R02Look openLook(java.nio.file.Path file) throws IOException {
		boolean builtIn = com.feralenterprises.raccoon.ui.r02.art.BuiltInArt.present();
		if (file == null && !builtIn) return null;
		if (file != null) artPack = com.feralenterprises.raccoon.ui.r02.art.ArtPack.open(file);
		artDecoder = java.util.concurrent.Executors.newSingleThreadExecutor(r -> { Thread d = new Thread(r, "raccoon-r02-art"); d.setDaemon(true); return d; });
		java.util.function.Function<String, java.awt.image.BufferedImage> natives = n -> nativeByName.apply(n, () -> SwingUtilities.invokeLater(() -> {
			if (session != null && running) session.shell().repaint();
		}));
		com.feralenterprises.raccoon.ui.r02.R02Skin skin = builtIn
			? com.feralenterprises.raccoon.ui.r02.art.BuiltInArt.skin(new com.feralenterprises.raccoon.ui.r02.type.R02Type(), artDecoder, natives, artPack)
			: artPack.skin(new com.feralenterprises.raccoon.ui.r02.type.R02Type(), artDecoder, natives);
		com.feralenterprises.raccoon.ui.r02.skin.SkinRuntime.setArtSource(skin::image);
		skin.art.preload(skin.art.index().entries().keySet());
		return new com.feralenterprises.raccoon.ui.r02.R02Look(skin, com.feralenterprises.raccoon.playtest.r02.shared.R02RailIcons.byDestination());
	}

	private void mount(int mine, PlaytestSession.Package loaded, FixtureDispatcher fixtures, List<RouteRegistration> lanes,
		Supplier<ClientPhase> initialPhase, com.feralenterprises.raccoon.ui.r02.R02Look look) {
		if (mine != token || !running) { if (record != null) record.event("discarded", "late package load after stop"); return; }
		PlaytestSession s = new PlaytestSession(loaded, fixtures, fonts, nativeAssets, lanes, record, look);
		if (look != null) installSkins(s.ui());
		PlaytestControls c = new PlaytestControls(s);
		if (play()) s.setMode(PlaytestSession.Mode.PLAY);
		session = s;
		place(shellTarget, s.shell());
		place(controlsTarget, c);
		phase = initialPhase.get();
		s.start(phase);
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
