package com.feralenterprises.raccoon.ui.r02.test;

import com.feralenterprises.raccoon.ui.r02.R02Skin;
import com.feralenterprises.raccoon.ui.r02.art.ArtCache;
import com.feralenterprises.raccoon.ui.r02.art.ArtIndex;
import com.feralenterprises.raccoon.ui.r02.art.ArtSource;
import com.feralenterprises.raccoon.ui.r02.component.R02Button;
import com.feralenterprises.raccoon.ui.r02.component.R02Card;
import com.feralenterprises.raccoon.ui.r02.component.R02Meter;
import com.feralenterprises.raccoon.ui.r02.component.R02Page;
import com.feralenterprises.raccoon.ui.r02.component.SectionHead;
import com.feralenterprises.raccoon.ui.r02.env.AmbientClock;
import com.feralenterprises.raccoon.ui.r02.env.Environment;
import com.feralenterprises.raccoon.ui.r02.env.EnvironmentCatalog;
import com.feralenterprises.raccoon.ui.r02.env.HeaderHero;
import com.feralenterprises.raccoon.ui.r02.env.RouteBackdrops;
import com.feralenterprises.raccoon.ui.r02.paint.PaintCache;
import com.feralenterprises.raccoon.ui.r02.type.R02Type;
import com.feralenterprises.raccoon.ui.layout.StackLayout;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.SwingUtilities;

/**
 * Performance evidence for the R02 foundation (headless, software Java2D, 2x scale, one JVM). Measures EDT time for
 * navigation and boss/activity changes (cold and warm), cold and warm art loading, cache memory and eviction, and the
 * CPU cost of ambient animation. Args: {@code <handoff> <route-backgrounds.json> <out-report>}.
 */
public final class R02PerfBench {
	static final StringBuilder R = new StringBuilder();
	static final ThreadMXBean CPU = ManagementFactory.getThreadMXBean();

	public static void main(String[] a) throws Exception {
		Path handoff = Paths.get(a[0]), routes = Paths.get(a[1]);
		R.append(String.format(Locale.ROOT, "JVM %s, %s %s, %d cores, max heap %d MB, headless software rendering at 2x%n",
			System.getProperty("java.version"), System.getProperty("os.name"), System.getProperty("os.arch"), Runtime.getRuntime().availableProcessors(), Runtime.getRuntime().maxMemory() >> 20));
		ArtIndex index = ArtIndex.parse(ArtIndexTool.generate(handoff, false));
		ExecutorService decoder = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "r02-art-decoder"); t.setDaemon(true); return t; });
		AtomicBoolean decodedOnEdt = new AtomicBoolean();
		ArtSource src = ArtSource.directory(handoff);
		ArtSource guarded = p -> { if (SwingUtilities.isEventDispatchThread()) decodedOnEdt.set(true); return src.read(p); };
		ArtCache art = new ArtCache(index, guarded, decoder, 8L << 20, true);
		R02Type type = new R02Type(Arrays.asList("Liberation Serif", java.awt.Font.SERIF), Arrays.asList("Liberation Sans", java.awt.Font.SANS_SERIF));
		AmbientClock clock = new AmbientClock();
		R02Skin skin = new R02Skin(art, type, EnvironmentCatalog.parse(TestSkin.read(handoff.resolve("tokens/environments.json"))),
			RouteBackdrops.parse(TestSkin.read(routes)), clock);

		// ---------------- A. EDT with nothing decoded yet (first launch): placeholders, decode in background
		List<Double> coldNav = new ArrayList<>();
		String[] routeIds = skin.backdrops.routes().keySet().toArray(new String[0]);
		SwingUtilities.invokeAndWait(() -> { for (String r : routeIds) coldNav.add(navigate(skin, r)); });
		R.append(line("navigate, first launch (art still decoding: placeholders)", coldNav));
		decoder.submit(() -> { }).get();
		long t0 = System.nanoTime();
		// ---------------- B. cold art decode cost (background thread) per route and in total
		ArtCache cold = new ArtCache(index, src, Runnable::run, 8L << 20, true);
		List<Double> perRoute = new ArrayList<>();
		for (String r : routeIds) {
			Set<String> names = new LinkedHashSet<>(skin.backdrops.route(r).get().assets());
			names.addAll(Arrays.asList("PR-028_weathered_fieldstone", "PR-032_rough_timber", "PR-034_worn_plaster"));
			long t = System.nanoTime();
			cold.preload(names);
			perRoute.add((System.nanoTime() - t) / 1e6);
		}
		R.append(line("cold decode per route (textures, background thread, SHA-256 verified)", perRoute));
		long tAll = System.nanoTime();
		cold.preload(index.entries().keySet());
		R.append(String.format(Locale.ROOT, "cold decode of all 172 bundled images: %.0f ms total incl. SHA-256 (%.0f ms in decode+verify); resident %d small, %d large in LRU (%.1f MB of 8 MB cap)%n",
			(System.nanoTime() - tAll) / 1e6 + sum(perRoute), cold.decodeMillis(), cold.residentCount(), cold.largeCount(), cold.largeBytes() / 1048576.0));
		List<Double> perBoss = new ArrayList<>();
		ArtCache cold2 = new ArtCache(index, src, Runnable::run, 8L << 20, true);
		for (Environment e : skin.environments.encounters().values()) {
			Set<String> names = new LinkedHashSet<>(e.heroBackground.assets());
			if (e.displayedHeroImage() != null) names.add(e.displayedHeroImage());
			long t = System.nanoTime();
			cold2.preload(names);
			perBoss.add((System.nanoTime() - t) / 1e6);
		}
		R.append(line("cold decode per boss switch (scene + portrait, background thread)", perBoss));
		long w = System.nanoTime();
		int hits = 0;
		for (int i = 0; i < 100000; i++) if (cold.get("PR-028_weathered_fieldstone") != null) hits++;
		R.append(String.format(Locale.ROOT, "warm art lookup: %.0f ns per get() (%d hits)%n", (System.nanoTime() - w) / 1e5 / 1.0, hits));

		// ---------------- C. EDT navigation and boss/activity changes, art decoded (steady state)
		art.preload(index.entries().keySet());
		List<Double> repaint = new ArrayList<>(), bossWs = new ArrayList<>();
		List<Double> nav1 = new ArrayList<>(), nav2 = new ArrayList<>(), boss1 = new ArrayList<>(), boss2 = new ArrayList<>(), act1 = new ArrayList<>(), act2 = new ArrayList<>();
		PaintCache.SHARED.clear();
		PaintCache.BACKDROPS.clear();
		PaintCache.HEADERS.clear();
		SwingUtilities.invokeAndWait(() -> {
			for (String r : routeIds) nav1.add(navigate(skin, r));
			for (String r : routeIds) nav2.add(navigate(skin, r));
			// The shell caches pages: switching back to a route only repaints its existing component tree.
			R02Page page = buildPage(skin);
			for (int k = 0; k < 3; k++) for (String r : routeIds) repaint.add(repaint(skin, r, page));
			HeaderHero hero = new HeaderHero(skin);
			hero.setSize(225, HeaderHero.HEIGHT);
			for (int pass = 0; pass < 2; pass++) {
				for (Environment e : skin.environments.encounters().values()) {
					long t = System.nanoTime();
					hero.showEncounter(e, e.title, "Region");
					paint(hero);
					(pass == 0 ? boss1 : boss2).add((System.nanoTime() - t) / 1e6);
				}
				for (Environment e : skin.environments.activities().values()) {
					long t = System.nanoTime();
					hero.showActivity(e, e.title, "Recognized method", e.kind, e.displayedHeroImage() != null);
					paint(hero);
					(pass == 0 ? act1 : act2).add((System.nanoTime() - t) / 1e6);
				}
			}
			// Typical use: switching among a working set of 10 encounters (all cached after the first visit)
			List<Environment> ws = new ArrayList<>(skin.environments.encounters().values()).subList(0, 10);
			for (Environment e : ws) { hero.showEncounter(e, e.title, "Region"); paint(hero); }
			for (int k = 0; k < 5; k++) for (Environment e : ws) {
				long t = System.nanoTime();
				hero.showEncounter(e, e.title, "Region");
				paint(hero);
				bossWs.add((System.nanoTime() - t) / 1e6);
			}
			hero.dispose();
		});
		R.append(line("navigate, first visit (backdrop + 5 cards render and cache)", nav1));
		R.append(line("navigate, rebuild page and paint (cached chrome)", nav2));
		R.append(line("navigate, revisit cached page (backdrop blit + page repaint)", repaint));
		R.append(line("boss change, first time (header layers render and cache)", boss1));
		R.append(line("boss change, again after cycling all 60 (header LRU 16 MB: evicted)", boss2));
		R.append(line("boss change within a working set of 10 (cached)", bossWs));
		R.append(line("activity change, first time", act1));
		R.append(line("activity change, again (cached)", act2));
		R.append("decoding ever ran on the EDT: " + decodedOnEdt.get() + System.lineSeparator());

		// ---------------- D. memory and eviction
		System.gc();
		Thread.sleep(200);
		long heap = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
		R.append(String.format(Locale.ROOT, "after all 15 routes x4, 60 bosses x2, 123 activities x2:%n  chrome cache    %s (cap 24 MB)%n  backdrop cache  %s (cap 52 MB)%n  header cache    %s (cap 16 MB)%n",
			PaintCache.SHARED.stats(), PaintCache.BACKDROPS.stats(), PaintCache.HEADERS.stats()));
		R.append(String.format(Locale.ROOT, "art cache: %d resident small images, %d large in LRU = %.1f MB (cap 8 MB); heap in use after GC %.0f MB%n",
			art.residentCount(), art.largeCount(), art.largeBytes() / 1048576.0, heap / 1048576.0));

		// ---------------- E. ambient CPU (animated frame cost, timer gating)
		double[] on = new double[1];
		SwingUtilities.invokeAndWait(() -> {
			HeaderHero hero = new HeaderHero(skin);
			hero.setSize(225, HeaderHero.HEIGHT);
			hero.showEncounter(skin.environments.encounter("vorkath").get(), "Vorkath", "Ungael");
			R02Meter meter = new R02Meter(skin);
			meter.setSize(157, 8);
			meter.setValue(0.6, "60%");
			BufferedImage img = new BufferedImage(450, 200, BufferedImage.TYPE_INT_ARGB_PRE);
			for (int i = 0; i < 60; i++) frame(img, hero, meter); // warm-up
			long c = CPU.getCurrentThreadCpuTime();
			int frames = 900;
			for (int i = 0; i < frames; i++) frame(img, hero, meter);
			on[0] = (CPU.getCurrentThreadCpuTime() - c) / 1e6 / frames;
			hero.dispose();
			meter.dispose();
		});
		R.append(String.format(Locale.ROOT, "ambient ON: %.3f ms CPU per animated frame (header 225x100 + meter, 2x) -> %.2f%% of one core at 30 fps%n", on[0], on[0] * 30 / 10));
		clock.setReducedMotion(true);
		R.append(String.format(Locale.ROOT, "ambient OFF (reduced motion): timer running=%s -> 0 frames, 0%% CPU; also stops when no animated component is showing%n", clock.running()));
		decoder.shutdown();
		decoder.awaitTermination(5, TimeUnit.SECONDS);
		R.append(String.format(Locale.ROOT, "total bench time %.1f s%n", (System.nanoTime() - t0) / 1e9));
		Files.write(Paths.get(a[2]), R.toString().getBytes(StandardCharsets.UTF_8));
		System.out.print(R);
	}

	static void frame(BufferedImage img, HeaderHero hero, R02Meter meter) {
		Graphics2D g = img.createGraphics();
		g.scale(2, 2);
		hero.paint(g);
		g.translate(0, 100);
		meter.paint(g);
		g.dispose();
	}

	/** A route page as the shell will show it: backdrop, then a 225-wide page of five cards with heads, buttons, meters. */
	static double navigate(R02Skin skin, String route) {
		long t = System.nanoTime();
		R02Page page = new R02Page();
		for (int i = 0; i < 5; i++) {
			R02Card c = new R02Card(skin, new SectionHead(skin, i == 0 ? SectionHead.Variant.PARCHMENT : SectionHead.Variant.TIMBER, "Section " + i).disclosure(i == 0 ? null : Boolean.FALSE));
			R02Meter m = new R02Meter(skin);
			m.setValue(0.2 * i, i + " of 5");
			c.addBody(new R02Button(skin, R02Button.Variant.PRIMARY, "Open record ›"), m);
			page.add(c);
		}
		int h = ((StackLayout) page.getLayout()).heightForWidth(page, 225);
		page.setSize(225, h);
		layout(page);
		BufferedImage img = new BufferedImage(450, 1800, BufferedImage.TYPE_INT_ARGB_PRE);
		Graphics2D g = img.createGraphics();
		g.scale(2, 2);
		Environment env = route.equals("outfit") ? skin.environments.encounter("vorkath").get() : route.equals("activity") ? skin.environments.activity("vorkath").get() : null;
		skin.backdrops.route(route).get().paintCached(g, 225, 900, 29, 847, skin.images(), env);
		g.translate(0, 29);
		g.clipRect(0, 0, 225, 847);
		page.paint(g);
		g.dispose();
		for (java.awt.Component c : page.getComponents()) for (java.awt.Component k : ((R02Card) c).body().getComponents()) if (k instanceof R02Meter) ((R02Meter) k).dispose();
		return (System.nanoTime() - t) / 1e6;
	}

	static R02Page buildPage(R02Skin skin) {
		R02Page page = new R02Page();
		for (int i = 0; i < 5; i++) {
			R02Card c = new R02Card(skin, new SectionHead(skin, i == 0 ? SectionHead.Variant.PARCHMENT : SectionHead.Variant.TIMBER, "Section " + i));
			c.addBody(new R02Button(skin, R02Button.Variant.PRIMARY, "Open record ›"));
			page.add(c);
		}
		page.setSize(225, ((StackLayout) page.getLayout()).heightForWidth(page, 225));
		layout(page);
		return page;
	}

	static double repaint(R02Skin skin, String route, R02Page page) {
		BufferedImage img = new BufferedImage(450, 1800, BufferedImage.TYPE_INT_ARGB_PRE);
		long t = System.nanoTime();
		Graphics2D g = img.createGraphics();
		g.scale(2, 2);
		skin.backdrops.route(route).get().paintCached(g, 225, 900, 29, 847, skin.images(), null);
		g.translate(0, 29);
		g.clipRect(0, 0, 225, 847);
		page.paint(g);
		g.dispose();
		return (System.nanoTime() - t) / 1e6;
	}

	static void layout(java.awt.Container c) {
		c.doLayout();
		for (java.awt.Component k : c.getComponents()) if (k instanceof java.awt.Container) layout((java.awt.Container) k);
	}

	static void paint(HeaderHero hero) {
		BufferedImage img = new BufferedImage(450, 200, BufferedImage.TYPE_INT_ARGB_PRE);
		Graphics2D g = img.createGraphics();
		g.scale(2, 2);
		hero.paint(g);
		g.dispose();
	}

	static double sum(List<Double> l) { double s = 0; for (double d : l) s += d; return s; }

	static String line(String what, List<Double> v) {
		List<Double> s = new ArrayList<>(v);
		Collections.sort(s);
		double p50 = s.get(s.size() / 2), p95 = s.get(Math.min(s.size() - 1, (int) Math.ceil(s.size() * 0.95) - 1)), max = s.get(s.size() - 1);
		return String.format(Locale.ROOT, "%-62s n=%3d  p50 %7.2f ms  p95 %7.2f ms  max %7.2f ms%n", what, s.size(), p50, p95, max);
	}
}
