package com.feralenterprises.raccoon.playtest.r02.panel.activity.living;

import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.objective.Objective;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveProgress;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveText;
import com.feralenterprises.raccoon.playtest.r02.objective.Objectives;
import com.feralenterprises.raccoon.playtest.r02.panel.activity.ActivityInputs;
import com.feralenterprises.raccoon.playtest.r02.panel.activity.ActivityModelView;
import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed;
import com.feralenterprises.raccoon.playtest.r02.shared.DropOdds;
import com.feralenterprises.raccoon.playtest.r02.shared.PersonalGoalDialog;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteContext;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.layout.StackLayout;
import com.feralenterprises.raccoon.ui.layout.TextWrap;
import com.feralenterprises.raccoon.ui.lifecycle.Disposable;
import com.feralenterprises.raccoon.ui.r02.R02Look;
import com.feralenterprises.raccoon.ui.r02.env.AmbientClock;
import com.feralenterprises.raccoon.ui.r02.living.Diorama;
import com.feralenterprises.raccoon.ui.r02.living.Landscape;
import com.feralenterprises.raccoon.ui.r02.living.LayerCache;
import com.feralenterprises.raccoon.ui.r02.living.LivingParts;
import com.feralenterprises.raccoon.ui.r02.living.LivingType;
import com.feralenterprises.raccoon.ui.r02.living.Materials;
import com.feralenterprises.raccoon.ui.r02.living.MeshPortrait;
import com.feralenterprises.raccoon.ui.r02.living.SceneDriver;
import com.feralenterprises.raccoon.ui.shell.PageHost;
import com.feralenterprises.raccoon.ui.shell.RouteRequest;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.HierarchyEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntFunction;
import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleRole;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * Operation Living Gielinor, Phase III: Current Activity as one continuous place. The scene runs edge to edge behind
 * the whole page; the information sits on a slate tablet set into the shore, with reeds and stone in front of its
 * corners. Values come from the same models as the standard page ({@link ActivityModelView}) plus the session
 * recorder's login evidence ({@link EncounterEvidence}); nothing is simulated in a live scope.
 *
 * <p>Cost discipline: the static scene is composed off the EDT and cached; frames repaint only the animated band at
 * most {@value #FPS} times a second through the shell's shared {@link AmbientClock}, and only while this page is on
 * screen and motion is wanted. Data refreshes update values in place; the component tree is rebuilt only when the
 * set of sections changes. A hidden page defers every refresh until it is shown again. Opt-in: see {@link #ENABLE}.
 */
public final class LivingActivityPanel extends JPanel implements HeightForWidth, Disposable {
	/** JVM property that selects this page for Current Activity (the launcher's {@code --living-gielinor}). */
	public static final String ENABLE = "raccoon.livingGielinor";
	/** JVM property: {@code still} starts with scenery motion off. */
	public static final String MOTION = "raccoon.livingGielinor.motion";
	static final int FPS = 12;
	static final int HERO = 150, TABLET_INSET = 5, GROUND_BAND = 120, PLAQUE_GAP = 11;

	/**
	 * Wall time for live scopes. The session recorder and objective service stamp live evidence with wall time while the
	 * shared R02 fixture clock stays at the package's dataset time, so "how long ago" must be read against the wall.
	 * Replaceable for deterministic lab runs only.
	 */
	static java.util.function.Supplier<Instant> wallClock = Instant::now;

	/** The game-cache models this page may ask the host for (its scene data). Hosts allowlist exactly these. */
	public static java.util.Set<Integer> allowedModels() { return java.util.Collections.unmodifiableSet(LivingScenes.models()); }

	/** The interface sprites and textures this page may ask for. */
	public static java.util.Set<Integer> allowedSprites() {
		java.util.Set<Integer> ids = new java.util.LinkedHashSet<>();
		for (int id : LivingScenes.SPRITES) ids.add(id);
		return java.util.Collections.unmodifiableSet(ids);
	}

	/** The session's scenery-motion choice, shared by every instance (EDT). */
	/** True when launched static ({@link #MOTION} = still). */
	public static boolean staticMode() { return "still".equalsIgnoreCase(System.getProperty(MOTION, "")); }
	private static boolean sceneryMotion = !"still".equalsIgnoreCase(System.getProperty(MOTION, ""));

	private final RouteContext context;
	private final UiContext ux;
	private final ActivityInputs inputs;
	private final SceneDriver driver;
	private final Tablet tablet;
	private final HeroCopy hero;
	private final Timer statusTimer;
	private final Runnable stopFeed, stopObjectives, textChanged = this::textChanged;
	private LivingModel model;
	private boolean disposed, stale, refreshQueued, detailsOpen;
	// actor (game-cache mesh) state
	private String actorKey;
	private BufferedImage actorImage;
	/** Every idle frame, rendered once per scale (index = sequence frame); actorImage is frame 0. */
	private BufferedImage[] actorFrames;
	private LivingModel.Actor actor;
	private ActorState actorState = ActorState.NONE;
	private Landscape.Stamps stamps;
	private String stampsKey;
	private static final LayerCache FOREGROUND = new LayerCache(220_000);
	// paint telemetry (lab measurements read these)
	private long paints;
	private final long[] paintNanos = new long[512];

	enum ActorState { NONE, LOADING, READY, UNAVAILABLE }

	public LivingActivityPanel(RouteContext context, ActivityInputs inputs) {
		super(null);
		this.context = Objects.requireNonNull(context);
		this.ux = context.ui();
		this.inputs = inputs;
		setName("activity");
		setOpaque(true);
		putClientProperty(PageHost.FULL_BLEED, Boolean.TRUE);
		putClientProperty(PageHost.FILL_VIEWPORT, Boolean.TRUE);
		R02Look look = R02Look.of(ux);
		AmbientClock clock = look == null ? null : look.skin.clock;
		driver = new SceneDriver(this, clock, FPS, this::dirtyBand);
		driver.setAnimated(sceneryMotion);
		hero = new HeroCopy();
		tablet = new Tablet();
		add(hero);
		add(tablet);
		statusTimer = new Timer(1000, e -> tickStatus());
		statusTimer.setCoalesce(true);
		addHierarchyListener(e -> {
			if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) == 0) return;
			if (showing() && stale) refresh();
			syncStatusTimer();
		});
		model = build();
		apply(model, true);
		context.onSnapshot(s -> refreshLater());
		stopFeed = context.activityFeed().onChange(this::refreshLater);
		stopObjectives = context.objectives().onChange(this::refreshLater);
		ux.addChangeListener(textChanged);
	}

	@Override public void dispose() {
		if (disposed) return;
		disposed = true;
		statusTimer.stop();
		driver.dispose();
		ux.removeChangeListener(textChanged);
		stopFeed.run();
		stopObjectives.run();
	}

	// ------------------------------------------------------------------ data

	/** Coalesced; a hidden page only marks itself stale (no work while hidden). */
	private void refreshLater() {
		if (disposed) return;
		if (!showing()) { stale = true; return; }
		if (refreshQueued) return;
		refreshQueued = true;
		SwingUtilities.invokeLater(() -> { refreshQueued = false; if (!disposed) refresh(); });
	}

	void refresh() {
		refreshes++;
		stale = false;
		LivingModel next = build();
		apply(next, false);
		model = next;
	}

	LivingModel model() { return model; }

	/** On-screen test; tests replace it to drive visibility without a display. */
	static java.util.function.Predicate<java.awt.Component> showingTest = java.awt.Component::isShowing;
	private boolean showing() { return showingTest.test(this); }
	/** Refreshes since construction (tests: a hidden page does none). */
	int refreshes() { return refreshes; }
	private int refreshes;

	private LivingModel build() {
		FixtureSnapshot s = context.snapshot();
		Instant now = now(s);
		ActivityFeed.View view = context.activityFeed().view();
		LivingModel.Inputs in = new LivingModel.Inputs();
		in.snapshot = s;
		in.registry = context.registry();
		in.view = view;
		in.now = now;
		boolean live = s.scope().live();
		in.activity = inputs == null && !live && s.scope().signedIn() ? null : ActivityModelView.of(s, context.registry(), inputs, now, view);
		Objectives objectives = context.objectives();
		Function<String, List<ObjectiveProgress>> relevant = key -> {
			if (key == null || key.isEmpty()) return List.of();
			List<ObjectiveProgress> list = new ArrayList<>(objectives.relevantTo(key));
			list.sort(Comparator.comparing(p -> p.objective.goal == null));
			return list;
		};
		in.goalsFor = relevant;
		String activityId = in.activity == null ? null : in.activity.activityId();
		in.goals = relevant.apply(activityId);
		in.canCreateGoalFor = key -> key != null && !key.isEmpty() && live && PersonalGoalDialog.supports(context, key)
			&& objectives.board().availability == Objectives.Availability.READY;
		in.dropOdds = key -> DropOdds.forAccount(context, key, null);
		in.collection = s::collectionItemStatus;
		in.dataDetails = in.activity == null ? "" : in.activity.dataDetails();
		in.artProvenance = "Scenery: original Java2D. Game models and item images: " + context.encounterArt().provenance() + ".";
		return in.activity == null && s.scope().signedIn() && !live ? previewUnavailable(s) : LivingModel.of(in);
	}

	/** A non-live scope without the private review inputs: say so rather than guess. */
	private static LivingModel previewUnavailable(FixtureSnapshot s) {
		return LivingModel.previewUnavailable("Simulated review inputs are not installed.");
	}

	private void apply(LivingModel m, boolean first) {
		hero.set(m);
		tablet.apply(m, first);
		if (m.stage.actor != null) ensureActor(m.stage.actor);
		else { actorKey = null; actorImage = null; actorState = ActorState.NONE; }
		syncStatusTimer();
		revalidate();
		repaint();
	}

	private void textChanged() {
		hero.revalidate();
		tablet.remeasure();
		revalidate();
		repaint();
	}

	private void syncStatusTimer() {
		boolean want = !disposed && showing() && model != null && model.statusSince != null;
		if (want && !statusTimer.isRunning()) statusTimer.start();
		else if (!want && statusTimer.isRunning()) statusTimer.stop();
	}

	/** Once a second: the "N ago" status, and the hand-over to idle when the encounter evidence ages out. */
	private void tickStatus() {
		if (model == null || model.statusSince == null) { syncStatusTimer(); return; }
		Duration since = Duration.between(model.statusSince, now(context.snapshot()));
		if (model.mode == LivingModel.Mode.ENCOUNTER && since.compareTo(EncounterEvidence.RECENT) > 0) { refresh(); return; }
		hero.setStatus(model.statusPrefix + " " + LivingModel.ago(since.isNegative() ? Duration.ZERO : since) + " ago");
	}

	private Instant now(FixtureSnapshot s) { return s.scope().live() ? wallClock.get() : context.clock().now(); }

	// ------------------------------------------------------------------ motion

	/** Scenery motion for this session (every Living page): on, or a still frame. The shell's reduced motion still wins. */
	void setSceneryMotion(boolean on) {
		sceneryMotion = on;
		driver.setAnimated(on);
		tablet.motionChanged();
	}

	boolean sceneryMotion() { return driver.animated(); }
	SceneDriver driver() { return driver; }

	private int tabletTop() { return HERO - 10; }

	private Rectangle dirtyBand() {
		int w = getWidth();
		Rectangle band = Landscape.animatedBand(w, HERO, tabletTop(), model.stage.biome);
		if (band.isEmpty()) return band;
		int[] box = Landscape.actorBox(w, HERO);
		band.add(new Rectangle(box[0] - 4, box[1] - box[3] - 4, box[2] + 8, box[3] + 8));
		return band.intersection(new Rectangle(0, 0, w, tabletTop() + 4));
	}

	// ------------------------------------------------------------------ game art

	/** Genuine scene assets delivered by the game cache (EDT): meshes by request key, sprites by id. */
	private final java.util.Map<String, MeshPortrait.Mesh> meshes = new java.util.HashMap<>();
	private final java.util.Map<Integer, BufferedImage> sprites = new java.util.HashMap<>();
	private int artPending, artRevision;
	private boolean artRequested;
	private final IntFunction<BufferedImage> spriteLookup = sprites::get;

	/** Requests every allowlisted mesh and sprite once, the first time the page is on screen. Results arrive once each. */
	private void requestArt() {
		if (artRequested || disposed || !showing()) return;
		artRequested = true;
		com.feralenterprises.raccoon.playtest.r02.shared.EncounterArt art = context.encounterArt();
		java.util.function.BooleanSupplier alive = () -> !disposed;
		java.util.Set<String> keys = new java.util.LinkedHashSet<>();
		java.util.List<Diorama.Prop> props = new ArrayList<>(LivingScenes.meshes(LivingScenes.ZUL_ANDRA));
		props.addAll(LivingScenes.meshes(LivingScenes.RIVERSIDE));
		for (int f = 0; f < LivingModel.ZULRAH.frames(); f++)
			props.add(new Diorama.Prop(LivingScenes.ZULRAH_MODEL, LivingScenes.ZULRAH_IDLE, f, null, null, 0, 0, 0, 0, 0, Diorama.Layer.NEAR, false, false));
		for (Diorama.Prop p : props) {
			if (!keys.add(p.meshKey())) continue;
			artPending++;
			String key = p.meshKey();
			art.mesh(p.model, p.animation, p.frame, p.find, p.replace, alive, m -> SwingUtilities.invokeLater(() -> {
				if (m != null) meshes.put(key, m);
				artLanded();
			}));
		}
		for (int id : LivingScenes.SPRITES) {
			artPending++;
			art.sprite(id, 0, img -> SwingUtilities.invokeLater(() -> {
				if (img != null) sprites.put(id, img);
				artLanded();
			}));
		}
	}

	/** One request resolved: recompose once everything has answered (each answers exactly once, success or not). */
	private void artLanded() {
		if (disposed) return;
		if (--artPending > 0) return;
		artRevision++;
		Diorama.TEXTURES.set(id -> LivingScenes.TEXTURE_RGB.getOrDefault(id, 0x4a5a30));
		tablet.artChanged();
		actorKey = null;
		if (model.stage.actor != null) ensureActor(model.stage.actor);
		revalidate();
		repaint();
	}

	/** The genuine scene for the current state, or null for the painted fallback (no client, or the cache did not answer). */
	private Diorama.Scene scene() {
		if (artPending > 0 || !artRequested || meshes.isEmpty() || sprites.get(LivingScenes.WATER) == null) return null;
		switch (model.stage.biome) {
			case ZUL_ANDRA: return LivingScenes.ZUL_ANDRA;
			case NIGHT: return LivingScenes.NIGHT;
			default: return LivingScenes.RIVERSIDE;
		}
	}

	boolean genuineScene() { return scene() != null; }

	// ------------------------------------------------------------------ actor

	private void ensureActor(LivingModel.Actor a) {
		double scale = deviceScale();
		String key = a.key() + "@" + scale + "#" + artRevision;
		if (key.equals(actorKey)) return;
		actorKey = key;
		actorImage = null;
		actorFrames = null;
		actor = a;
		MeshPortrait.Mesh mesh = meshes.get(a.model + "/" + a.animation + "/" + a.frame);
		if (artPending > 0 || !artRequested) { actorState = ActorState.LOADING; return; }
		if (mesh == null) { actorState = ActorState.UNAVAILABLE; return; }
		actorState = ActorState.LOADING;
		MeshPortrait.Pose pose = new MeshPortrait.Pose(a.pose.azimuth, a.pose.elevation, (int) Math.round(a.pose.size * scale),
			a.pose.mainBodyOnly, a.pose.brightness);
		java.util.List<MeshPortrait.Mesh> frames = new ArrayList<>();
		for (int f = 0; f < a.frames(); f++) frames.add(meshes.get(a.model + "/" + a.animation + "/" + f));
		java.util.function.BooleanSupplier alive = () -> !disposed && key.equals(actorKey);
		SceneDriver.submit("actor/" + key, alive, cancelled -> MeshPortrait.render(mesh, pose), img -> {
			actorImage = img;
			actorState = img == null ? ActorState.UNAVAILABLE : ActorState.READY;
			revalidate();
			repaint();
			if (img == null || frames.size() < 2) return;
			// The idle loop: every frame shares frame 0's framing (same pose and fit) so the body sways in place.
			BufferedImage[] out = new BufferedImage[frames.size()];
			out[0] = img;
			java.util.concurrent.atomic.AtomicInteger left = new java.util.concurrent.atomic.AtomicInteger(frames.size() - 1);
			for (int f = 1; f < frames.size(); f++) {
				int fi = f;
				MeshPortrait.Mesh fm = frames.get(f);
				SceneDriver.submit("actor/" + key + "/f" + f, alive, cancelled -> fm == null ? null : MeshPortrait.renderLike(fm, mesh, pose), fimg -> {
					out[fi] = fimg;
					if (left.decrementAndGet() == 0 && key.equals(actorKey)) actorFrames = out;
				});
			}
		});
	}

	ActorState actorState() { return actorState; }

	private double deviceScale() {
		java.awt.GraphicsConfiguration gc = getGraphicsConfiguration();
		return gc == null ? 1.0 : gc.getDefaultTransform().getScaleX();
	}

	// ------------------------------------------------------------------ layout

	@Override public int heightForWidth(int width) {
		return tabletTop() + tablet.heightForWidth(Math.max(1, width - 2 * TABLET_INSET)) + 18;
	}

	@Override public Dimension getPreferredSize() {
		int w = getWidth() > 0 ? getWidth() : 227;
		return new Dimension(w, heightForWidth(w));
	}

	@Override public void doLayout() {
		int w = getWidth();
		int right = model.stage.actor != null && actorImage != null ? Math.round(Landscape.actorBox(w, HERO)[2] * 0.52f)
			: model.emblemItem > 0 && context.assets().item(model.emblemItem) != null ? 62 : 26;
		int copyW = Math.max(60, w - 13 - right);
		int ch = hero.heightForWidth(copyW);
		hero.setBounds(13, Math.max(4, tabletTop() - 7 - ch), copyW, ch);
		int tw = Math.max(1, w - 2 * TABLET_INSET);
		tablet.setBounds(TABLET_INSET, tabletTop(), tw, tablet.heightForWidth(tw));
	}

	// ------------------------------------------------------------------ painting

	@Override protected void paintComponent(Graphics g0) {
		long start = System.nanoTime();
		requestArt();
		Graphics2D g = (Graphics2D) g0.create();
		int w = getWidth(), h = getHeight();
		double scale = g.getTransform().getScaleX();
		Landscape.Biome biome = model.stage.biome;
		Diorama.Scene scene = scene();
		int tabletTop = tabletTop();
		if (w > 0) {
			if (scene != null) {
				List<int[]> gaps = tablet.gaps();
				int ch = ((h + 63) / 64) * 64; // height bucket: a few pixels of growth never recompose
				String key = "dio/" + scene.name + "/" + w + "x" + ch + "@" + scale + "/" + artRevision + "/" + gapKey(gaps);
				int ledgerBottom = tablet.getY() + tablet.getHeight();
				String k2 = key + "/" + ledgerBottom;
				driver.request(k2, cancelled -> Diorama.compose(scene, meshes, spriteLookup, w, ch, HERO, tabletTop, gaps, ledgerBottom, scale, cancelled));
			} else {
				int sceneH = HERO + GROUND_BAND;
				String key = biome + "/" + w + "x" + sceneH + "@" + scale;
				driver.request(key, cancelled -> Landscape.compose(biome, w, sceneH, HERO, scale, cancelled));
			}
		}
		BufferedImage base = driver.base();
		boolean painted = false;
		if (base != null && driver.key() != null) {
			drawDevice(g, base, 0, 0, scale);
			painted = true;
			if (!driver.key().startsWith("dio/")) paintGround(g, w, h, HERO + GROUND_BAND, biome);
		}
		if (!painted) {
			g.setPaint(new GradientPaint(0, 0, new Color(0x0d1518), 0, h, new Color(0x0b100f)));
			g.fillRect(0, 0, w, h);
		}
		float[] actorBase = paintActor(g, w, scale);
		Graphics2D a = (Graphics2D) g.create();
		a.clipRect(0, 0, w, tabletTop);
		java.awt.geom.Point2D.Float lamp = scene != null ? lampFlame(scene, w, tabletTop) : biome.lanternFlame(w, tabletTop);
		Landscape.animate(a, stamps(biome, w, scale), w, HERO, tabletTop, driver.seconds(), actorBase, lamp,
			scene != null ? Diorama.waterline(HERO) : Landscape.waterline(HERO));
		a.dispose();
		if (model.emblemItem > 0) paintEmblem(g, w);
		g.dispose();
		long took = System.nanoTime() - start;
		paintNanos[(int) (paints++ % paintNanos.length)] = took;
	}

	/** The genuine lamp prop's head, for its animated glow (null when the scene has no lamp). */
	private static java.awt.geom.Point2D.Float lampFlame(Diorama.Scene s, int w, int ledgerTop) {
		for (Diorama.Prop p : s.props) {
			if (p.model == 32611) return new java.awt.geom.Point2D.Float(p.x * w - 6, ledgerTop + p.ground - 30);
			if (p.model == 1324) return new java.awt.geom.Point2D.Float(p.x * w, ledgerTop + p.ground - 46);
		}
		return null;
	}

	private static String gapKey(List<int[]> gaps) {
		StringBuilder b = new StringBuilder();
		for (int[] g : gaps) b.append(g[0]).append(':').append(g[1]).append(',');
		return b.toString();
	}

	private void paintGround(Graphics2D g, int w, int h, int top, Landscape.Biome b) {
		if (h <= top) return;
		Color ground = b == Landscape.Biome.NIGHT ? new Color(0x07090d) : b == Landscape.Biome.DUSK ? new Color(0x141214) : new Color(0x0a1715);
		g.setColor(ground);
		g.fillRect(0, top, w, h - top);
		BufferedImage tile = Materials.grain(Math.max(1, w), 96, b.ordinal() + 31L, ground, 5, 0.004f);
		for (int y = top; y < h; y += 96) g.drawImage(tile, 0, y, null);
		g.setPaint(new GradientPaint(0, Math.max(top, h - 140), new Color(0, 0, 0, 0), 0, h, new Color(0, 0, 0, 150)));
		g.fillRect(0, Math.max(top, h - 140), w, Math.min(140, h - top));
	}

	private Landscape.Stamps stamps(Landscape.Biome b, int w, double scale) {
		String k = b + "/" + w + "@" + scale;
		if (!k.equals(stampsKey)) { stamps = Landscape.stamps(b, w, HERO, scale); stampsKey = k; }
		return stamps;
	}

	/** Draws the cache actor standing in the water; returns its waterline span for the ripples (or a quiet disturbance). */
	private float[] paintActor(Graphics2D g, int w, double scale) {
		int[] box = Landscape.actorBox(w, HERO);
		BufferedImage actorImage = this.actorImage;
		if (actorFrames != null && actor != null && driver.moving()) {
			BufferedImage f = actorFrames[Math.min(actorFrames.length - 1, actor.frameAt(driver.seconds()))];
			if (f != null && f.getWidth() == actorImage.getWidth() && f.getHeight() == actorImage.getHeight()) actorImage = f;
		}
		if (actorImage == null) {
			return model.stage.biome == Landscape.Biome.ZUL_ANDRA ? new float[] {box[0] + box[2] * 0.30f, box[0] + box[2] * 0.75f, box[1]} : null;
		}
		double iw = actorImage.getWidth() / scale, ih = actorImage.getHeight() / scale;
		double k = Math.min(box[2] / iw, box[3] / ih);
		double dw = iw * k, dh = ih * k;
		double t = driver.seconds();
		double bob = Math.sin(t * 2 * Math.PI / 4.6) * 1.4;
		double dx = box[0] + box[2] - dw, dy = box[1] - dh + dh * 0.12 + bob;
		Graphics2D a = (Graphics2D) g.create();
		a.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		a.clipRect(0, 0, w, box[1]);
		a.drawImage(actorImage, (int) Math.round(dx), (int) Math.round(dy), (int) Math.round(dw), (int) Math.round(dh), null);
		a.dispose();
		Graphics2D r = (Graphics2D) g.create();
		r.clipRect(0, box[1], w, Math.max(0, tabletTop() - box[1]));
		r.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.20f));
		AffineTransform at = r.getTransform();
		r.translate(0, 2 * box[1]);
		r.scale(1, -1);
		r.drawImage(actorImage, (int) Math.round(dx), (int) Math.round(dy), (int) Math.round(dw), (int) Math.round(dh), null);
		r.setTransform(at);
		r.dispose();
		return new float[] {(float) (dx + dw * 0.22), (float) (dx + dw * 0.78), box[1]};
	}

	/** The activity's own item sprite in a carved roundel at the right of the scene. */
	private void paintEmblem(Graphics2D g0, int w) {
		BufferedImage sprite = context.assets().item(model.emblemItem);
		if (sprite == null) return;
		Graphics2D g = Materials.smooth((Graphics2D) g0.create());
		float cx = w - 40, cy = HERO - 50, r = 23;
		g.setColor(new Color(0, 0, 0, 120));
		g.fill(new Ellipse2D.Float(cx - r, cy - r + 3, 2 * r, 2 * r));
		g.setPaint(new GradientPaint(cx, cy - r, Materials.BRASS_LIT, cx, cy + r, Materials.BRASS_DARK));
		g.fill(new Ellipse2D.Float(cx - r, cy - r, 2 * r, 2 * r));
		g.setPaint(new GradientPaint(cx, cy - r, Materials.SLATE_LIT, cx, cy + r, Materials.CUT));
		g.fill(new Ellipse2D.Float(cx - r + 3, cy - r + 3, 2 * r - 6, 2 * r - 6));
		g.drawImage(sprite, Math.round(cx - sprite.getWidth() / 2f), Math.round(cy - sprite.getHeight() / 2f), null);
		g.dispose();
	}

	@Override protected void paintChildren(Graphics g0) {
		super.paintChildren(g0);
		Graphics2D g = (Graphics2D) g0.create();
		double scale = g.getTransform().getScaleX();
		int w = getWidth();
		Diorama.Scene scene = scene();
		String key = (scene == null ? model.stage.biome.name() : "dio/" + scene.name + "/" + artRevision) + "/" + w + "/" + tabletTop() + "@" + scale;
		BufferedImage fg = FOREGROUND.get(key);
		if (fg == null) {
			fg = scene != null ? Diorama.foreground(scene, meshes, w, tabletTop(), scale) : Landscape.foreground(model.stage.biome, w, HERO, tabletTop(), scale);
			FOREGROUND.put(key, fg);
		}
		drawDevice(g, fg, 0, 0, scale);
		if (scene != null) for (Object[] m : Diorama.marginPlacements(scene, tablet.gaps())) {
			Diorama.Prop p = (Diorama.Prop) m[0];
			String rk = "margin/" + scene.name + "/" + p.meshKey() + "/" + p.azimuth + "/" + p.scale + "@" + scale + "#" + artRevision;
			MeshPortrait.Rendered r = MARGINS.get(rk);
			if (r == null && !MARGINS.containsKey(rk)) { r = Diorama.render(scene, p, meshes.get(p.meshKey()), scale); MARGINS.put(rk, r); }
			if (r == null) continue;
			float x = (Float) m[1] * w, ground = (Float) m[2];
			drawDevice(g, r.image, (int) Math.round(x - r.originX / scale), (int) Math.round(ground - r.originY / scale), scale);
		}
		g.dispose();
	}

	/** Rendered margin props by scene, model, pose and scale (small, bounded by the scene data). */
	private static final java.util.Map<String, MeshPortrait.Rendered> MARGINS = java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<String, MeshPortrait.Rendered>(16, 0.75f, true) {
		@Override protected boolean removeEldestEntry(java.util.Map.Entry<String, MeshPortrait.Rendered> e) { return size() > 32; }
	});

	private static void drawDevice(Graphics2D g, BufferedImage img, int x, int y, double scale) {
		AffineTransform at = g.getTransform();
		g.translate(x, y);
		g.scale(1 / scale, 1 / scale);
		g.drawImage(img, 0, 0, null);
		g.setTransform(at);
	}

	// ------------------------------------------------------------------ telemetry (lab)

	long paints() { return paints; }

	/** Paint-method durations (ns) of the most recent paints, oldest first. */
	long[] recentPaintNanos() {
		int n = (int) Math.min(paints, paintNanos.length);
		long[] out = new long[n];
		for (int i = 0; i < n; i++) out[i] = paintNanos[(int) ((paints - n + i) % paintNanos.length)];
		return out;
	}

	// ------------------------------------------------------------------ hero copy

	/** Kind line, name and status over the water, with halos for contrast. A header for assistive technology. */
	private final class HeroCopy extends JComponent {
		private String kicker = "", title = "", status = "";
		private Color tone = Materials.OFF;

		HeroCopy() { setName("activity-hero"); setOpaque(false); }

		void set(LivingModel m) {
			kicker = m.kicker; title = m.title; status = m.status;
			tone = m.tone == LivingModel.StatusTone.LIVE ? Materials.LIVE : m.tone == LivingModel.StatusTone.WAITING ? Materials.WAITING : Materials.OFF;
			revalidate();
			repaint();
		}

		void setStatus(String s) { if (!s.equals(status)) { status = s; repaint(); } }

		private LivingType titleType(int width) {
			FontMetrics fm = getFontMetrics(LivingType.TITLE.font(ux));
			return fm.stringWidth(title) > width ? LivingType.TITLE_LONG : LivingType.TITLE;
		}

		int heightForWidth(int width) {
			FontMetrics k = getFontMetrics(LivingType.KICKER.font(ux)), t = getFontMetrics(titleType(width).font(ux)), s = getFontMetrics(LivingType.LABEL.font(ux));
			return k.getHeight() + TextWrap.wrap(title, t, width).size() * t.getHeight() + 2 + TextWrap.wrap(status, s, width - 12).size() * s.getHeight();
		}

		@Override protected void paintComponent(Graphics g0) {
			Graphics2D g = Materials.smooth((Graphics2D) g0.create());
			int w = getWidth(), y = 0;
			g.setFont(LivingType.KICKER.font(ux));
			FontMetrics k = g.getFontMetrics();
			String kc = kicker.toUpperCase(Locale.ROOT);
			g.setColor(new Color(0, 0, 0, 170));
			Materials.tracked(g, kc, 1, y + k.getAscent() + 1, 1.4f);
			g.setColor(Materials.mix(Materials.BRASS_LIT, Materials.CREAM, 0.6f));
			Materials.tracked(g, kc, 0, y + k.getAscent(), 1.4f);
			y += k.getHeight();
			g.setFont(titleType(w).font(ux));
			FontMetrics t = g.getFontMetrics();
			for (String l : TextWrap.wrap(title, t, w)) { Materials.titleText(g, l, 0, y + t.getAscent(), Materials.CREAM); y += t.getHeight(); }
			y += 2;
			g.setFont(LivingType.LABEL.font(ux));
			FontMetrics s = g.getFontMetrics();
			boolean first = true;
			for (String l : TextWrap.wrap(status, s, w - 12)) {
				if (first) Materials.dot(g, 4, y + s.getHeight() / 2f, tone, 1f);
				Materials.titleText(g, l, 12, y + s.getAscent(), Materials.mix(Materials.CREAM, Materials.LABEL, 0.5f));
				y += s.getHeight();
				first = false;
			}
			g.dispose();
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {
				@Override public AccessibleRole getAccessibleRole() { return AccessibleRole.HEADER; }
				@Override public String getAccessibleName() {
					String actor = model.stage.actor == null ? "" : actorState == ActorState.READY ? ". Scene shows " + model.stage.actor.label
						: actorState == ActorState.LOADING ? ". Scene model loading" : ". Scene model unavailable";
					return kicker + ", " + title + ". " + status + actor;
				}
			};
			return accessibleContext;
		}
	}

	// ------------------------------------------------------------------ tablet

	/** One slot of the ledger: its plaque, a stable id, how to create its component and how to update it in place. */
	private static final class Slot {
		final String group, id;
		final java.util.function.Supplier<JComponent> create;
		final Consumer<JComponent> update;
		Slot(String group, String id, java.util.function.Supplier<JComponent> create, Consumer<JComponent> update) {
			this.group = group; this.id = id; this.create = create; this.update = update;
		}
	}

	/** One section in the game's stone interface frame. */
	private final class Plaque extends JPanel implements HeightForWidth {
		private String slabKey;
		private BufferedImage slab;

		Plaque(String group) {
			super(new StackLayout(1));
			setName("activity-plaque-" + group);
			setOpaque(false);
			setBorder(javax.swing.BorderFactory.createEmptyBorder(9, 11, 10, 11));
		}

		void artChanged() { slabKey = null; repaint(); }

		@Override public int heightForWidth(int width) { return ((StackLayout) getLayout()).heightForWidth(this, width); }

		@Override public Dimension getPreferredSize() {
			int w = getWidth() > 0 ? getWidth() : 215;
			return new Dimension(w, heightForWidth(w));
		}

		@Override protected void paintComponent(Graphics g0) {
			Graphics2D g = (Graphics2D) g0.create();
			double scale = g.getTransform().getScaleX();
			int w = getWidth(), h = getHeight();
			String key = w + "x" + h + "@" + scale + "#" + sprites.size();
			if (!key.equals(slabKey)) {
				slab = new BufferedImage(Math.max(1, (int) Math.ceil((w + 4) * scale)), Math.max(1, (int) Math.ceil((h + 6) * scale)), BufferedImage.TYPE_INT_ARGB);
				Graphics2D sg = slab.createGraphics();
				sg.scale(scale, scale);
				sg.translate(2, 0);
				Materials.plaque(sg, w, h, spriteLookup);
				sg.dispose();
				slabKey = key;
			}
			AffineTransform at = g.getTransform();
			g.translate(-2, 0);
			g.scale(1 / scale, 1 / scale);
			g.drawImage(slab, 0, 0, null);
			g.setTransform(at);
			g.dispose();
		}
	}

	/** The ledger: one plaque per section, in reading order; components are rebuilt only when the slot ids change. */
	private final class Tablet extends JPanel implements HeightForWidth {
		private List<String> ids = List.of();
		private final java.util.Map<String, JComponent> parts = new java.util.HashMap<>();
		private final List<Plaque> plaques = new ArrayList<>();
		private LivingParts.TextLink motionLink;

		Tablet() {
			super(new StackLayout(PLAQUE_GAP));
			setName("activity-ledger");
			setOpaque(false);
		}

		void apply(LivingModel m, boolean first) {
			List<Slot> plan = plan(m);
			List<String> next = new ArrayList<>();
			for (Slot s : plan) next.add(s.group + "|" + s.id);
			if (!next.equals(ids)) {
				removeAll();
				parts.clear();
				plaques.clear();
				Plaque current = null;
				String group = null;
				for (Slot s : plan) {
					if (!s.group.equals(group)) { group = s.group; current = new Plaque(group); plaques.add(current); add(current); }
					JComponent c = s.create.get();
					parts.put(s.group + "|" + s.id, c);
					current.add(c);
				}
				ids = next;
				rebuilds++;
			}
			for (Slot s : plan) s.update.accept(parts.get(s.group + "|" + s.id));
			revalidate();
			repaint();
		}

		void artChanged() {
			for (Plaque p : plaques) p.artChanged();
			for (JComponent c : parts.values()) { c.invalidate(); c.repaint(); }
			revalidate();
		}

		/** The bands between plaques, in page coordinates: {y, height}. */
		List<int[]> gaps() {
			List<int[]> out = new ArrayList<>();
			for (int i = 0; i + 1 < plaques.size(); i++) {
				Plaque a = plaques.get(i), b = plaques.get(i + 1);
				out.add(new int[] {getY() + a.getY() + a.getHeight(), b.getY() - a.getY() - a.getHeight()});
			}
			return out;
		}

		void remeasure() { for (Component c : getComponents()) c.invalidate(); revalidate(); repaint(); }

		void motionChanged() { if (motionLink != null) motionLink.setText(motionText()); }

		@Override public int heightForWidth(int width) { return ((StackLayout) getLayout()).heightForWidth(this, width); }

		@Override public Dimension getPreferredSize() {
			int w = getWidth() > 0 ? getWidth() : 215;
			return new Dimension(w, heightForWidth(w));
		}

		// ---------------------------------------------------------------- plan

		private List<Slot> plan(LivingModel m) {
			List<Slot> out = new ArrayList<>();
			IntFunction<BufferedImage> items = id -> id > 0 ? context.assets().item(id) : null;
			String tag = m.sourceTag;
			Color dot = tag == null ? null : "Live".equals(tag) ? Materials.LIVE : Materials.WAITING;
			// 1. This session / login
			String g = "session";
			out.add(head(g, m.sessionHeading == null ? "This session" : m.sessionHeading, tag, dot, 168));
			if (!m.stats.isEmpty()) out.add(new Slot(g, "stats", () -> new LivingParts.StatTrio(ux, "activity-stats"), c -> {
				List<LivingParts.StatTrio.Stat> st = new ArrayList<>();
				for (LivingModel.Stat s : m.stats) st.add(new LivingParts.StatTrio.Stat(s.value, s.label, s.quality));
				((LivingParts.StatTrio) c).setStats(st);
			}));
			for (int i = 0; i < m.session.size(); i++) {
				LivingModel.Row r = m.session.get(i);
				out.add(new Slot(g, "row-" + i + "-" + r.label, () -> new LivingParts.LedgerRow(ux, "line-" + slug(r.label), items),
					c -> ((LivingParts.LedgerRow) c).set(r.label, r.value, r.itemId, r.indent)));
			}
			if (!m.supplies.isEmpty()) out.add(strip(g, "supplies", m.suppliesHeading, m.supplies, items, false));
			if (!m.loot.isEmpty()) out.add(strip(g, "loot", m.lootHeading, m.loot, items, false));
			for (int i = 0; i < m.notes.size(); i++) out.add(prose(g, "note-" + i, m.notes.get(i), LivingType.FINE, Materials.LABEL));
			// 2. Course sections from the live engine (Ræun)
			for (LivingModel.Section sec : m.sections) {
				String sg = sec.id;
				out.add(head(sg, sec.heading, null, null, 0));
				for (int i = 0; i < sec.rows.size(); i++) {
					LivingModel.Row r = sec.rows.get(i);
					out.add(new Slot(sg, "row-" + i + "-" + r.label, () -> new LivingParts.LedgerRow(ux, "line-" + slug(r.label), items),
						c -> ((LivingParts.LedgerRow) c).set(r.label, r.value, 0, false)));
				}
				if (sec.note != null) out.add(prose(sg, "note", sec.note, LivingType.FINE, Materials.DIM));
			}
			// 3. Working toward
			if (!m.goals.isEmpty() || m.canCreateGoal) {
				String gg = "goals";
				out.add(head(gg, "Working toward", null, null, 776));
				int shown = 0;
				for (ObjectiveProgress p : m.goals) {
					if (shown++ == 3) {
						out.add(link(gg, "goals-more", "More objectives in Feral Files ›",
							() -> context.navigate(RouteId.FILES, RouteRequest.Param.OBJECTIVE, p.objective.id)));
						break;
					}
					String id = p.objective.id;
					out.add(new Slot(gg, "goal-" + id, () -> new LivingParts.GoalBlock(ux, "activity-objective-" + p.objective.templateId),
						c -> ((LivingParts.GoalBlock) c).set(p.objective.title, ObjectiveText.summary(p), ObjectiveText.fraction(p),
							ObjectiveText.gold(p), p.objective.state == Objective.State.PAUSED)));
					List<ActivityModelView.LineView> lines = ActivityModelView.goalLines(p);
					for (int i = 0; i < lines.size(); i++) {
						ActivityModelView.LineView l = lines.get(i);
						out.add(new Slot(gg, "goal-" + id + "-" + i + "-" + l.label(), () -> new LivingParts.LedgerRow(ux, "line-" + slug(l.label()), items),
							c -> ((LivingParts.LedgerRow) c).set(l.label(), l.value(), 0, false)));
					}
					out.add(link(gg, "goal-link-" + id, "View in Feral Files ›",
						() -> context.navigate(RouteId.FILES, RouteRequest.Param.OBJECTIVE, p.objective.id)));
				}
				if (m.goalNote != null) out.add(prose(gg, "goals-note", m.goalNote, LivingType.FINE, Materials.DIM));
				if (m.canCreateGoal) {
					String activity = m.goalActivity;
					out.add(link(gg, "goal-new", m.goals.isEmpty() ? "Set a goal ›" : "Create personal goal ›",
						() -> PersonalGoalDialog.create(LivingActivityPanel.this, context, activity)));
				}
			}
			// 4. Helpful context (existing models only)
			if (m.insight != null) {
				LivingModel.Insight in = m.insight;
				String ig = "insight";
				out.add(head(ig, "Helpful context", null, null, 216));
				out.add(new Slot(ig, "insight-row", () -> new LivingParts.LedgerRow(ux, "activity-drop-odds", items),
					c -> ((LivingParts.LedgerRow) c).set(in.headline, in.body, 0, false)));
				out.add(prose(ig, "insight-source", in.source, LivingType.FINE, Materials.DIM));
				if (!in.collection.isEmpty()) {
					List<LivingModel.Token> col = in.collection;
					out.add(new Slot(ig, "collection", () -> new LivingParts.TokenStrip(ux, "activity-collection", items, true), c -> {
						List<LivingParts.TokenStrip.Token> t = new ArrayList<>();
						for (LivingModel.Token x : col) t.add(new LivingParts.TokenStrip.Token(x.itemId, x.name, x.quantity, x.obtained));
						((LivingParts.TokenStrip) c).set(t, in.collectionLabel);
					}));
				}
			}
			// 5. Footer
			String fg = "footer";
			out.add(link(fg, "details", detailsOpen ? "Data details ‹" : "Data details ›", () -> {
				detailsOpen = !detailsOpen;
				apply(model, false);
			}));
			if (detailsOpen) for (int i = 0; i < m.details.size(); i++) if (!m.details.get(i).isEmpty())
				out.add(prose(fg, "detail-" + i, m.details.get(i), LivingType.FINE, Materials.DIM));
			if (m.mode != LivingModel.Mode.SIGNED_OUT) {
				out.add(new Slot(fg, "motion", () -> {
					motionLink = new LivingParts.TextLink(ux, "activity-motion", motionText());
					motionLink.addActionListener(e -> setSceneryMotion(!driver.animated()));
					return motionLink;
				}, c -> ((LivingParts.TextLink) c).setText(motionText())));
			}
			return out;
		}

		private String motionText() { return driver.animated() ? "Pause scenery motion" : "Animate scenery"; }

		private Slot head(String group, String text, String tag, Color dot, int icon) {
			return new Slot(group, "head", () -> new LivingParts.SectionHead(ux, "head-" + group, text, false, spriteLookup, icon), c -> {
				((LivingParts.SectionHead) c).setText(text);
				((LivingParts.SectionHead) c).setTag(tag, dot);
			});
		}

		private Slot strip(String group, String id, String caption, List<LivingModel.Token> tokens, IntFunction<BufferedImage> items, boolean collection) {
			return new Slot(group, "strip-" + id, () -> new LivingParts.TokenStrip(ux, "activity-" + id, items, collection), c -> {
				List<LivingParts.TokenStrip.Token> t = new ArrayList<>();
				for (LivingModel.Token x : tokens) t.add(new LivingParts.TokenStrip.Token(x.itemId, x.name, x.quantity, x.obtained));
				((LivingParts.TokenStrip) c).set(t, caption);
			});
		}

		private Slot prose(String group, String id, String text, LivingType type, Color color) {
			return new Slot(group, "prose-" + id, () -> new LivingParts.Prose(ux, "activity-" + id, text, type, color),
				c -> ((LivingParts.Prose) c).setText(text));
		}

		private Slot link(String group, String id, String text, Runnable action) {
			Runnable[] current = {action};
			return new Slot(group, "link-" + id, () -> {
				LivingParts.TextLink l = new LivingParts.TextLink(ux, "activity-" + id, text);
				l.putClientProperty("living.action", current);
				l.addActionListener(e -> ((Runnable[]) l.getClientProperty("living.action"))[0].run());
				return l;
			}, c -> {
				((LivingParts.TextLink) c).setText(text);
				c.putClientProperty("living.action", current);
			});
		}
	}

	private int rebuilds;

	/** Tablet rebuild count (lab and tests: a value refresh must not rebuild). */
	int rebuilds() { return rebuilds; }

	private static String slug(String s) { return s.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-"); }

}
