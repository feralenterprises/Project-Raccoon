package com.feralenterprises.raccoon.playtest.r02.shared;

import com.feralenterprises.raccoon.ui.r02.env.Motion;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.HierarchyEvent;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/** Shared illustrated environments. The activity key chooses artwork only. */
public enum SceneArt {
	ROOF(0xcba790), MARKET(0xd3a473), RAEUN(0x8fccc1), COAST(0xa4c5b9), STORM(0x9dc8e4),
	WOODS(0xaec491), MEADOW(0xc6ce89), FARM(0xd5c281), HUNT(0xbdc688),
	MINE(0xbbaba5), MOTHERLODE(0xdabc7d), FORGE(0xe1aa84), LAB(0xc6d58e), BANK(0xd2c19d),
	RIFT(0xaebfe4), WINTER(0xaecee5), HEARTH(0xddb47b), WORKSHOP(0xd6af86),
	CRYPT(0xc0b5d7), SEPULCHRE(0xafbbdf), PYRAMID(0xdfbd8a), SLAYER(0xc9ac88),
	SWAMP(0xb2c685), VOLCANO(0xdf9e81), LEDGER(0xd4ae79);

	public final Color accent;

	SceneArt(int accent) { this.accent = new Color(accent); }

	/** Selects from exact activity/catalog keys or the existing banking state. */
	public static SceneArt activity(String id, String state, SceneArt fallback) {
		if ("Banking · clock paused".equals(state)) return BANK;
		if (id == null) return fallback;
		switch (id) {
			case "agility": return ROOF;
			case "prison_of_raeun": return RAEUN;
			case "sepulchre": case "hallowed-sepulchre": return SEPULCHRE;
			case "thieving": case "rogues-den": return MARKET;
			case "pyramid-plunder": return PYRAMID;
			case "slayer": return SLAYER;
			case "fishing": case "fishing-trawler": return COAST;
			case "tempoross": return STORM;
			case "woodcutting": return WOODS;
			case "mining": return MINE;
			case "motherlode": case "motherlode-mine": return MOTHERLODE;
			case "farming": case "tithe-farm": return FARM;
			case "hunter": case "herbiboar": case "chompy-bird-hunting": return HUNT;
			case "smithing": case "giants-foundry": case "blast-furnace": return FORGE;
			case "herblore": return LAB;
			case "gotr": case "guardians-of-the-rift": case "runecraft": case "runecrafting": return RIFT;
			case "construction": case "mahogany-homes": case "crafting": case "gem-cutting": case "fletching": return WORKSHOP;
			case "wintertodt": return WINTER;
			case "nmz": case "nightmare-zone": case "enchant-bolts": case "bolt-enchanting": return CRYPT;
			case "barbarian-assault": return SLAYER;
			case "banking": return BANK;
			case "cooking": case "firemaking": case "idle": case "paused": return HEARTH;
			default: return fallback;
		}
	}

	/** Individual encounters retain approved portraits and location artwork wherever those exist. */
	public static SceneArt encounter(String id, String environment) {
		if (id != null) {
			switch (id) {
				case "zulrah": case "hespori": case "vardorvis": return SWAMP;
				case "vorkath": case "duke-sucellus": case "phantom-muspah": return WINTER;
				case "the-leviathan": case "leviathan": case "kraken": case "dagannoth-kings": return RAEUN;
				case "grotesque-guardians": return ROOF;
				case "kalphite-queen": return PYRAMID;
				case "giant-mole": return MINE;
				case "barrows": case "the-whisperer": case "whisperer": return SEPULCHRE;
				case "yama": case "cerberus": case "king-black-dragon": return VOLCANO;
				default: break;
			}
		}
		String key = environment == null ? "" : environment;
		if (key.contains("frozen") || key.contains("glacial")) return WINTER;
		if (key.contains("swamp") || key.contains("moss") || key.contains("root")) return SWAMP;
		if (key.contains("tidal") || key.contains("water") || key.contains("leviathan")) return RAEUN;
		if (key.contains("infernal") || key.contains("demon") || key.contains("blood")) return VOLCANO;
		if (key.contains("desert") || key.contains("pyramid")) return PYRAMID;
		if (key.contains("wilderness") || key.contains("skeletal")) return SLAYER;
		return CRYPT;
	}

	private static final ThreadPoolExecutor WORKER = new ThreadPoolExecutor(0, 1, 20, TimeUnit.SECONDS,
		new ArrayBlockingQueue<>(96), task -> {
			Thread thread = new Thread(task, "tpt-scene-art");
			thread.setDaemon(true);
			return thread;
		});
	private static final Map<SceneArt, BufferedImage> ORIGINALS = new EnumMap<>(SceneArt.class);
	private static final Map<Frame, BufferedImage> FRAMES = new LinkedHashMap<Frame, BufferedImage>(24, .75f, true) {
		@Override protected boolean removeEldestEntry(Map.Entry<Frame, BufferedImage> eldest) {
			return size() > 24;
		}
	};

	// Width/height buckets absorb fractional and transient resize changes.
	private static final class Frame {
		final SceneArt art;
		final int width, height;
		final BufferedImage location;
		final boolean feather;

		Frame(SceneArt art, BufferedImage location, boolean feather, int width, int height) {
			this.art = art;
			this.location = location;
			this.feather = feather;
			this.width = Math.max(32, Math.min(960, (width + 31) / 32 * 32));
			this.height = Math.max(32, Math.min(640, (height + 31) / 32 * 32));
		}

		@Override public boolean equals(Object other) {
			if (!(other instanceof Frame)) return false;
			Frame frame = (Frame) other;
			return art == frame.art && location == frame.location && feather == frame.feather && width == frame.width && height == frame.height;
		}

		@Override public int hashCode() { return (((art.ordinal() * 31 + System.identityHashCode(location)) * 31 + (feather ? 1 : 0)) * 31 + width) * 31 + height; }
	}

	private static BufferedImage load(SceneArt art) {
		try (var input = SceneArt.class.getResourceAsStream("scenery/" + art.name().toLowerCase(Locale.ROOT) + ".jpg")) {
			return input == null ? null : ImageIO.read(input);
		} catch (IOException ex) {
			return null;
		}
	}

	private static BufferedImage compose(Frame frame) {
		if (!ORIGINALS.containsKey(frame.art)) ORIGINALS.put(frame.art, load(frame.art));
		BufferedImage original = ORIGINALS.get(frame.art);
		if (original == null) return null;
		BufferedImage result = new BufferedImage(frame.width, frame.height, frame.feather ? BufferedImage.TYPE_INT_ARGB_PRE : BufferedImage.TYPE_INT_RGB);
		Graphics2D g = result.createGraphics();
		try {
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			cover(g, original, frame.width, frame.height, .34f, .53f);
			if (frame.location != null) {
				g.setComposite(AlphaComposite.SrcOver.derive(.60f));
				cover(g, frame.location, frame.width, frame.height, .50f, .52f);
			}
			if (frame.feather) {
				g.setComposite(AlphaComposite.DstIn);
				int w = frame.width, h = frame.height;
				Color clear = new Color(0, 0, 0, 0);
				g.setPaint(new GradientPaint(0, 0, clear, 0, h * .22f, Color.BLACK));
				g.fillRect(0, 0, w, h);
				g.setPaint(new GradientPaint(0, h * .42f, Color.BLACK, 0, h, clear));
				g.fillRect(0, 0, w, h);
				g.setPaint(new GradientPaint(0, 0, clear, w * .09f, 0, Color.BLACK));
				g.fillRect(0, 0, w, h);
				g.setPaint(new GradientPaint(w * .90f, 0, Color.BLACK, w, 0, clear));
				g.fillRect(0, 0, w, h);
			}

		} finally { g.dispose(); }
		return result;
	}

	private static void cover(Graphics2D g, BufferedImage image, int width, int height, float anchorX, float anchorY) {
		double scale = Math.max(width / (double) image.getWidth(), height / (double) image.getHeight());
		int w = (int) Math.ceil(image.getWidth() * scale), h = (int) Math.ceil(image.getHeight() * scale);
		g.drawImage(image, Math.round((width - w) * anchorX), Math.round((height - h) * anchorY), w, h, null);
	}

	/** Paints a bounded, fading landscape without changing the owner component's layout. */
	public static final class Layer {
		private final JComponent owner;
		private final UiContext ui;
		private final boolean transitions, feather;
		private final Timer timer;
		private Frame wanted, pending, displayed;
		private BufferedImage image, previous;
		private long transitionStart, highlightStart;
		private int dirtyHeight;

		public Layer(JComponent owner, UiContext ui, boolean transitions) {
			this(owner, ui, transitions, false);
		}

		public Layer(JComponent owner, UiContext ui, boolean transitions, boolean feather) {
			this.owner = owner;
			this.ui = ui;
			this.feather = feather;
			this.transitions = transitions;
			timer = transitions ? new Timer(32, e -> tick()) : null;
			if (timer != null) owner.addHierarchyListener(e -> {
				if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && !owner.isShowing()) stop();
			});
		}

		public void highlight() {
			if (timer == null || !owner.isShowing() || Motion.still(ui)) return;
			highlightStart = System.nanoTime();
			timer.start();
		}

		private float elapsed(long start, int milliseconds) {
			return start == 0 ? 1 : Math.min(1, (System.nanoTime() - start) / (milliseconds * 1_000_000f));
		}

		private void tick() {
			if (Motion.still(ui) || !owner.isShowing() || (elapsed(transitionStart, 340) >= 1 && elapsed(highlightStart, 580) >= 1)) stop();
			owner.repaint(0, 0, owner.getWidth(), dirtyHeight);
		}

		private void stop() {
			timer.stop();
			previous = null;
			transitionStart = 0;
			highlightStart = 0;
		}

		private void request(Frame frame) {
			wanted = frame;
			if (frame.equals(displayed) || pending != null) return;
			BufferedImage cached;
			boolean found;
			synchronized (FRAMES) {
				cached = FRAMES.get(frame);
				found = cached != null || FRAMES.containsKey(frame);
			}
			if (found) { show(frame, cached); return; }
			pending = frame;
			try {
				WORKER.execute(() -> {
					BufferedImage scaled = compose(frame);
					synchronized (FRAMES) { FRAMES.put(frame, scaled); }
					SwingUtilities.invokeLater(() -> {
						pending = null;
						if (frame.equals(wanted)) show(frame, scaled);
						if (owner.isShowing()) owner.repaint(0, 0, owner.getWidth(), dirtyHeight);
					});
				});
			} catch (java.util.concurrent.RejectedExecutionException ex) {
				pending = null;
			}
		}

		private void show(Frame frame, BufferedImage next) {
			if (timer != null && displayed != null && displayed.art != frame.art && image != null && next != null
				&& owner.isShowing() && !Motion.still(ui)) {
				previous = image;
				transitionStart = System.nanoTime();
				timer.start();
			}
			displayed = frame;
			image = next;
		}

		public void paint(Graphics2D target, SceneArt art, int width, int height, Color ink, float exposure) {
			paint(target, art, null, width, height, ink, exposure);
		}

		public void paint(Graphics2D target, SceneArt art, BufferedImage location, int width, int height, Color ink, float exposure) {
			if (width <= 0 || height <= 0) return;
			dirtyHeight = height;
			double scale = Math.max(1, Math.hypot(target.getTransform().getScaleY(), target.getTransform().getShearY()));
			request(new Frame(art, location, feather, (int) Math.ceil(width * scale), (int) Math.ceil(height * scale)));
			if (image == null) return;
			if (!transitions && (displayed.art != art || displayed.location != location)) return;
			Graphics2D g = (Graphics2D) target.create();
			try {
				float fade = previous == null || Motion.still(ui) ? 1 : elapsed(transitionStart, 340);
				if (fade < 1) {
					g.setComposite(AlphaComposite.SrcOver.derive(exposure));
					draw(g, previous, width, height);
				}
				g.setComposite(AlphaComposite.SrcOver.derive(exposure * fade));
				draw(g, image, width, height);
				g.setComposite(AlphaComposite.SrcOver);
				if (!feather) {
					g.setPaint(new GradientPaint(0, height * .32f, alpha(ink, 0), 0, height, ink));
					g.fillRect(0, 0, width, height);
					g.setPaint(new GradientPaint(width * .30f, 0, alpha(ink, 0), width, 0, alpha(ink, 177)));
					g.fillRect(0, 0, width, height);
				}
				float flare = Motion.still(ui) ? 0 : 1 - elapsed(highlightStart, 580);
				if (flare > 0) {
					g.setPaint(new GradientPaint(0, 0, alpha(art.accent, (int) (flare * 75)), 0, 18, alpha(art.accent, 0)));
					g.fillRect(0, 0, width, 18);
				}
			} finally { g.dispose(); }
		}

		private static void draw(Graphics2D g, BufferedImage art, int width, int height) {
			// The worker caches physical-pixel buckets. Cover the exact viewport without stretching.
			double scale = Math.max(width / (double) art.getWidth(), height / (double) art.getHeight());
			int w = (int) Math.ceil(art.getWidth() * scale), h = (int) Math.ceil(art.getHeight() * scale);
			var clip = g.getClip();
			g.clipRect(0, 0, width, height);
			g.drawImage(art, (width - w) / 2, (height - h) / 2, w, h, null);
			g.setClip(clip);
		}
	}

	public static Color alpha(Color color, int opacity) {
		return new Color(color.getRed(), color.getGreen(), color.getBlue(), opacity);
	}
}
