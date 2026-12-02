package com.feralenterprises.raccoon.ui.r02.env;

import com.feralenterprises.raccoon.ui.r02.R02Look;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.HierarchyEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;
import java.util.Locale;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import javax.swing.JComponent;

/**
 * The approved polish layer's motion ({@code reference/polish.css} keyframes {@code rp-idle}, {@code rp-breathe},
 * {@code rp-sway}, {@code rp-grass}, {@code rp-flicker}, {@code rp-bob}, {@code rp-pulse}, {@code rp-fly}) as pure
 * functions of time, plus the hook that keeps a component on the shared {@link AmbientClock} only while it is
 * displayable. Presentation only; reduced motion freezes every value at its first frame ({@link AmbientClock#seconds}).
 */
public final class Motion {
	private Motion() { }

	/** The ambient clock of the attached R02 look, or null (prototype painting: no motion). */
	public static AmbientClock clock(UiContext ui) {
		R02Look look = R02Look.of(ui);
		return look == null ? null : look.skin.clock;
	}

	/** Seconds on the shared clock (0 without the R02 look or with reduced motion). */
	public static double seconds(UiContext ui) {
		AmbientClock c = clock(ui);
		return c == null ? 0 : c.seconds();
	}

	public static boolean still(UiContext ui) {
		AmbientClock c = clock(ui);
		return c == null || c.reducedMotion();
	}

	/**
	 * Registers {@code c} with the look's clock while it is displayable (added to a showing tree) and unregisters it
	 * when it is removed, so components rebuilt on every snapshot never accumulate on the clock. Each tick repaints
	 * {@code dirty} (component coordinates; null for the whole component).
	 */
	public static void animate(JComponent c, UiContext ui, Supplier<Rectangle> dirty) {
		AmbientClock clock = clock(ui);
		if (clock == null) return;
		AmbientClock.Animated a = new AmbientClock.Animated() {
			@Override public JComponent component() { return c; }
			@Override public Rectangle animatedBounds() {
				Rectangle r = dirty == null ? null : dirty.get();
				return r != null ? r : new Rectangle(0, 0, c.getWidth(), c.getHeight());
			}
		};
		boolean[] on = {false};
		Runnable sync = () -> {
			boolean want = c.isDisplayable();
			if (want && !on[0]) { clock.register(a); on[0] = true; }
			else if (!want && on[0]) { clock.unregister(a); on[0] = false; }
			clock.update();
		};
		c.addHierarchyListener(e -> {
			if ((e.getChangeFlags() & (HierarchyEvent.DISPLAYABILITY_CHANGED | HierarchyEvent.SHOWING_CHANGED)) != 0) sync.run();
		});
		sync.run();
	}

	// ------------------------------------------------------------------ keyframes

	/** Progress 0..1 of an infinite animation with a CSS delay (negative delays start mid-cycle). */
	public static double phase(double seconds, double duration, double delay) {
		double p = ((seconds - delay) / duration) % 1.0;
		return p < 0 ? p + 1 : p;
	}

	/** {@code 0%,100% -> a; 50% -> b} with ease-in-out: 0 at the ends, 1 at the middle. */
	public static double wave(double seconds, double duration, double delay) {
		return 0.5 - 0.5 * Math.cos(2 * Math.PI * phase(seconds, duration, delay));
	}

	/** rp-sway: rotate(-1.2deg) -> rotate(1.4deg) -> rotate(-1.2deg); radians. */
	public static double sway(double seconds, double duration, double delay) {
		return Math.toRadians(-1.2 + 2.6 * wave(seconds, duration, delay));
	}

	/** rp-grass: skewX(0) -> skewX(-3deg) -> skewX(0); the shear factor (tan). */
	public static double grass(double seconds, double duration, double delay) {
		return Math.tan(Math.toRadians(-3 * wave(seconds, duration, delay)));
	}

	/** rp-bob: translateY(0) -> -2px -> 0. */
	public static double bob(double seconds, double duration, double delay) {
		return -2 * wave(seconds, duration, delay);
	}

	/**
	 * rp-flicker brightness: 0%/100% 1, 20% 1.18, 45% .94, 70% 1.1. {@code steps > 0} quantises time like CSS
	 * {@code steps(n)} (the tripod's fire); otherwise linear between keyframes (eased enough at this amplitude).
	 */
	public static double flicker(double seconds, double duration, int steps) {
		double t = phase(seconds, duration, 0);
		if (steps > 0) t = Math.floor(t * steps) / steps;
		double[] at = {0, 0.20, 0.45, 0.70, 1}, v = {1, 1.18, 0.94, 1.10, 1};
		for (int i = 1; i < at.length; i++) {
			if (t <= at[i]) { double k = (t - at[i - 1]) / (at[i] - at[i - 1]); return v[i - 1] + (v[i] - v[i - 1]) * k; }
		}
		return 1;
	}

	/** Paints {@code brightness > 1} as a white wash and {@code < 1} as a dark wash over {@code r} (CSS filter: brightness). */
	public static void brightness(Graphics2D g, Rectangle2D r, double brightness) {
		if (Math.abs(brightness - 1) < 0.005) return;
		Composite oc = g.getComposite();
		float a = (float) Math.min(1, Math.abs(brightness - 1));
		g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_ATOP, a));
		g.setColor(brightness > 1 ? Color.WHITE : Color.BLACK);
		g.fill(r);
		g.setComposite(oc);
	}

	/**
	 * Fireflies (.rp-flies, 8 over the Home burrow footer, 6 over the Friends burrow): 3 px #fff4a8 dots with a warm
	 * glow, left 8% + i*11%, top 30% + (i*37 mod 50)%, wandering on rp-fly over 3.5 s + i*.45 s.
	 */
	public static void fireflies(Graphics2D g0, Rectangle2D box, double seconds, int count) {
		Graphics2D g = (Graphics2D) g0.create();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		for (int i = 0; i < count; i++) {
			double t = phase(seconds, 3.5 + i * 0.45, -0.9 * i);
			double[] xy = flyPath(t);
			double x = box.getX() + box.getWidth() * (0.08 + i * 0.11) + xy[0];
			double y = box.getY() + box.getHeight() * (0.30 + ((i * 37) % 50) / 100.0) + xy[1];
			float o = (float) Math.max(0, Math.min(1, xy[2]));
			g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, o * 0.45f));
			g.setColor(new Color(255, 226, 120));
			g.fill(new Ellipse2D.Double(x - 3, y - 3, 9, 9));
			g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, o));
			g.setColor(new Color(0xfff4a8));
			g.fill(new Ellipse2D.Double(x, y, 3, 3));
		}
		g.dispose();
	}

	/** rp-fly keyframes (ease-in-out per segment): {x, y, opacity}. */
	static double[] flyPath(double t) {
		// transform keyframes at 0, 50, 75, 100; opacity at 0, 25, 50, 75, 100
		double[] tx = {0, 0.5, 0.75, 1}, xs = {0, 10, -8, 0}, ys = {0, -14, -6, 0};
		double x = 0, y = 0;
		for (int i = 1; i < tx.length; i++) if (t <= tx[i]) { double s = ease((t - tx[i - 1]) / (tx[i] - tx[i - 1])); x = xs[i - 1] + (xs[i] - xs[i - 1]) * s; y = ys[i - 1] + (ys[i] - ys[i - 1]) * s; break; }
		double[] to = {0, 0.25, 0.5, 0.75, 1}, os = {0.15, 1, 0.4, 1, 0.15};
		double o = 1;
		for (int i = 1; i < to.length; i++) if (t <= to[i]) { double s = ease((t - to[i - 1]) / (to[i] - to[i - 1])); o = os[i - 1] + (os[i] - os[i - 1]) * s; break; }
		return new double[] {x, y, o};
	}

	static double ease(double t) { return t * t * (3 - 2 * t); }

	/**
	 * The meter glint ({@code .meter .fill::after}): a band 40% of the fill wide, transparent -> rgba(255,255,230,.55)
	 * -> transparent, swept by rp-shimmer (translateX -120% to 220% of its own width over the first 60% of 3.8 s,
	 * ease-in-out, 1 s delay; resting off the end for the rest of the cycle). Clipped to the fill rectangle.
	 */
	public static void shimmer(Graphics2D g0, double x, double y, double w, double h, double seconds) {
		if (w <= 0 || h <= 0 || seconds <= 1.0) return;
		double p = phase(seconds - 1.0, 3.8, 0);
		if (p >= 0.6) return;
		double band = w * 0.4, k = ease(p / 0.6), bx = x + band * (-1.2 + 3.4 * k);
		Graphics2D g = (Graphics2D) g0.create();
		g.clip(new Rectangle2D.Double(x, y, w, h));
		Color hi = new Color(255, 255, 230, 140), none = new Color(255, 255, 230, 0);
		g.setPaint(new java.awt.LinearGradientPaint((float) bx, 0f, (float) (bx + band), 0f, new float[] {0f, 0.5f, 1f}, new Color[] {none, hi, none}));
		g.fill(new Rectangle2D.Double(bx, y, band, h));
		g.dispose();
	}

	// ------------------------------------------------------------------ entrance

	/**
	 * rp-rise: a top-level card settles in when its destination opens (opacity 0 -> 1, translateY 6px -> 0 over .38 s,
	 * cubic-bezier(.2,.8,.2,1)); the 2nd..5th sibling cards start .05 s apart (.2 s from the 5th on). Plays each time the
	 * card becomes visible on screen, as the master's animation replays when a route is shown. A short timer drives
	 * the half second; nothing stays registered. Skipped without the R02 look, offscreen and with reduced motion.
	 */
	public static final class Rise {
		private static final long DURATION_MS = 380;
		private final JComponent c;
		private final UiContext ui;
		private final java.util.function.IntSupplier stagger;
		private long start = -1;
		private javax.swing.Timer timer;

		public Rise(JComponent c, UiContext ui, java.util.function.IntSupplier stagger) {
			this.c = c;
			this.ui = ui;
			this.stagger = stagger;
			c.addHierarchyListener(e -> {
				if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) == 0) return;
				if (!c.isShowing()) { stop(); return; }
				// Only when the destination opens: a card rebuilt inside an already open page (a live data refresh)
				// appears at once, so pages that refresh with the account never flicker.
				java.awt.Component page = javax.swing.SwingUtilities.getAncestorOfClass(com.feralenterprises.raccoon.ui.shell.PageHost.class, c);
				java.awt.Component changed = e.getChanged();
				if (page != null && changed != page && javax.swing.SwingUtilities.isDescendingFrom(changed, page)) return;
				play();
			});
		}

		private void play() {
			if (clock(ui) == null || still(ui)) return;
			int i = Math.max(0, stagger.getAsInt());
			start = System.currentTimeMillis() + Math.round(Math.min(i, 4) * 50.0);
			if (timer == null) {
				timer = new javax.swing.Timer(16, e -> {
					if (start < 0 || System.currentTimeMillis() - start > DURATION_MS) stop();
					c.repaint();
				});
				timer.setCoalesce(true);
			}
			timer.restart();
		}

		private void stop() {
			start = -1;
			if (timer != null) timer.stop();
		}

		/** Graphics to paint the card through while it rises (caller disposes), or null when at rest. */
		public Graphics2D begin(java.awt.Graphics g) {
			if (start < 0) return null;
			long now = System.currentTimeMillis();
			double p = now < start ? 0 : Math.min(1, (now - start) / (double) DURATION_MS);
			if (p >= 1) { start = -1; return null; }
			double k = bezier(0.2, 0.8, 0.2, 1.0, p);
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) k));
			g2.translate(0, 6 * (1 - k));
			return g2;
		}
	}

	/** CSS cubic-bezier(x1,y1,x2,y2) easing at progress t. */
	static double bezier(double x1, double y1, double x2, double y2, double t) {
		double lo = 0, hi = 1, u = t;
		for (int i = 0; i < 30; i++) {
			u = (lo + hi) / 2;
			double x = 3 * (1 - u) * (1 - u) * u * x1 + 3 * (1 - u) * u * u * x2 + u * u * u;
			if (x < t) lo = u; else hi = u;
		}
		return 3 * (1 - u) * (1 - u) * u * y1 + 3 * (1 - u) * u * u * y2 + u * u * u;
	}

	/** The index of {@code c} among its parent's visible children of the same kind (CSS :nth-child stagger). */
	public static int siblingIndex(JComponent c, Class<?> kind) {
		java.awt.Container p = c.getParent();
		if (p == null) return 0;
		int i = 0;
		for (java.awt.Component k : p.getComponents()) {
			if (k == c) return i;
			if (kind.isInstance(k) && k.isVisible()) i++;
		}
		return 0;
	}

	// ------------------------------------------------------------------ environments

	private static final Object[][] FX = {
		{Environment.Ambient.SNOW, Pattern.compile("frozen|glacial|duke|summit")},
		{Environment.Ambient.EMBERS, Pattern.compile("infernal|hell|demonic|zamorak|kbd|doom|blood|chaos|elemental|scorpion")},
		{Environment.Ambient.BUBBLES, Pattern.compile("kraken|tidal|leviathan|conch|water")},
		{Environment.Ambient.WISPS, Pattern.compile("nightmare|phosani|whisperer|spectral|essence|guthix|eclipse|neypotzli-blue|mad-angel|smoke|barrows|vetion|skeletal")},
		{Environment.Ambient.SPORES, Pattern.compile("swamp|tar|overgrowth|rooted|maggot|mossy|shaman|hydra|pasture|web|silk|araxyte")},
	};

	/** The polish layer's ambient effect for an environment preset name (fxFor in the approved master; default motes). */
	public static Environment.Ambient fxFor(String environment) {
		String e = environment == null ? "" : environment.toLowerCase(Locale.ROOT);
		for (Object[] row : FX) if (((Pattern) row[1]).matcher(e).find()) return (Environment.Ambient) row[0];
		return Environment.Ambient.MOTES;
	}
}
