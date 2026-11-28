package com.feralenterprises.raccoon.ui.r02.test;

import com.feralenterprises.raccoon.ui.r02.R02Json;
import com.feralenterprises.raccoon.ui.r02.R02Skin;
import com.feralenterprises.raccoon.ui.r02.art.ArtCache;
import com.feralenterprises.raccoon.ui.r02.art.ArtIndex;
import com.feralenterprises.raccoon.ui.r02.art.ArtSource;
import com.feralenterprises.raccoon.ui.r02.env.AmbientClock;
import com.feralenterprises.raccoon.ui.r02.env.Environment;
import com.feralenterprises.raccoon.ui.r02.env.EnvironmentCatalog;
import com.feralenterprises.raccoon.ui.r02.env.HeaderHero;
import com.feralenterprises.raccoon.ui.r02.env.RouteBackdrops;
import com.feralenterprises.raccoon.ui.r02.paint.BoxStyle;
import com.feralenterprises.raccoon.ui.r02.paint.PaintCache;
import com.feralenterprises.raccoon.ui.r02.paint.R02Styles;
import com.feralenterprises.raccoon.ui.r02.type.R02Type;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

/**
 * Visual conformance of the R02 building blocks against pixels of the approved master.
 *
 * <ul>
 * <li><b>Chrome</b>: 13 shared styles rendered over the master's own underlay and compared with the master element
 *     (text hidden in both, so fonts do not enter the measurement). References: {@code capture.py}.</li>
 * <li><b>Backdrops</b>: 14 route backgrounds against the master with all route content hidden.</li>
 * <li><b>Headers</b>: 60 encounter and 123 activity heroes against the approved variant screenshots, title/subtitle
 *     block masked (account-dependent copy and platform fonts).</li>
 * </ul>
 * Metric: mean absolute difference per channel (0..255) and the share of pixels within 16 levels. Gates are set just
 * above measured values so regressions fail. Args: {@code <handoff> <route-backgrounds.json> <reference-dir> <out-dir>}.
 */
public final class R02Conformance {
	static int pass, fail;
	static final StringBuilder REPORT = new StringBuilder();

	public static void main(String[] a) throws Exception {
		Path handoff = Paths.get(a[0]), routes = Paths.get(a[1]), ref = Paths.get(a[2]), out = Paths.get(a[3]);
		Files.createDirectories(out);
		R02Skin skin = skin(handoff, routes);
		SwingUtilities.invokeAndWait(() -> {
			try {
				chrome(skin, ref, out);
				backdrops(skin, ref, out);
				heroes(skin, ref, out);
			} catch (IOException e) { throw new RuntimeException(e); }
		});
		REPORT.append(String.format("cache: %s%n", PaintCache.SHARED.stats()));
		Files.write(out.resolve("conformance-report.txt"), REPORT.toString().getBytes(StandardCharsets.UTF_8));
		System.out.print(REPORT);
		System.out.println("R02Conformance: " + pass + " passed, " + fail + " failed");
		if (fail > 0) System.exit(1);
	}

	static void gate(String name, double mad, double gate) {
		boolean ok = mad <= gate;
		if (ok) pass++; else fail++;
		REPORT.append(String.format(Locale.ROOT, "%s %-48s MAD %6.2f (gate %.1f)%n", ok ? "PASS" : "FAIL", name, mad, gate));
	}

	static R02Skin skin(Path handoff, Path routes) throws IOException {
		ArtIndex index = ArtIndex.parse(ArtIndexTool.generate(handoff, false));
		ArtCache art = new ArtCache(index, ArtSource.directory(handoff), Runnable::run, 64L << 20, true);
		art.preload(index.entries().keySet());
		// The approved captures were rendered with Liberation Serif / Sans standing in for Georgia / Arial.
		R02Type type = new R02Type(Arrays.asList("Liberation Serif", java.awt.Font.SERIF), Arrays.asList("Liberation Sans", java.awt.Font.SANS_SERIF));
		AmbientClock clock = new AmbientClock();
		clock.setReducedMotion(true);
		// Stand-in for ItemManager / SpriteManager: the master's embedded copies of the native art.
		Map<String, BufferedImage> nat = new ConcurrentHashMap<>();
		Path masters = handoff.resolve("assets/masters/prototype-embedded");
		return new R02Skin(art, type, EnvironmentCatalog.parse(TestSkin.read(handoff.resolve("tokens/environments.json"))),
			RouteBackdrops.parse(TestSkin.read(routes)), clock, name -> nat.computeIfAbsent(name, n -> {
				for (String dir : new String[] {"osrs-sprites", "osrs-items"}) {
					File f = masters.resolve(dir).resolve(n + ".png").toFile();
					if (f.exists()) try { return ImageIO.read(f); } catch (IOException e) { return null; }
				}
				return null;
			}));
	}

	// ------------------------------------------------------------------ chrome

	static void chrome(R02Skin skin, Path ref, Path out) throws IOException {
		Map<String, Object> boxes = R02Json.obj(R02Json.parse(TestSkin.read(ref.resolve("boxes.json"))));
		Map<String, BoxStyle> styles = new LinkedHashMap<>();
		styles.put("card", R02Styles.CARD); styles.put("card-feature", R02Styles.CARD);
		styles.put("head-parchment", R02Styles.HEAD_PARCHMENT); styles.put("head-timber", R02Styles.HEAD_TIMBER);
		styles.put("button-primary", R02Styles.BUTTON_PRIMARY); styles.put("meter", R02Styles.METER_TRACK);
		styles.put("header", R02Styles.HEADER); styles.put("tab", R02Styles.TAB); styles.put("tab-selected", R02Styles.TAB_SELECTED);
		styles.put("filter", R02Styles.BUTTON_FILTER); styles.put("field", R02Styles.FIELD); styles.put("select", R02Styles.SELECT);
		styles.put("footnote", R02Styles.FOOTNOTE);
		Map<String, Double> gates = new LinkedHashMap<>();
		for (Map.Entry<String, BoxStyle> e : styles.entrySet()) {
			Map<String, Object> b = R02Json.obj(boxes.get(e.getKey()));
			int w = (int) Math.round(((Number) b.get("w")).doubleValue()), h = (int) Math.round(((Number) b.get("h")).doubleValue());
			double ox = ((Number) b.get("ox")).doubleValue(), oy = ((Number) b.get("oy")).doubleValue();
			BufferedImage reference = ImageIO.read(ref.resolve("components/" + e.getKey() + ".png").toFile());
			BufferedImage under = ImageIO.read(ref.resolve("components/" + e.getKey() + "__under.png").toFile());
			BufferedImage mine = new BufferedImage(under.getWidth(), under.getHeight(), BufferedImage.TYPE_INT_RGB);
			Graphics2D g = mine.createGraphics();
			g.drawImage(under, 0, 0, null);
			g.scale(2, 2);
			g.translate(ox, oy);
			e.getValue().paint(g, new Rectangle2D.Double(0, 0, w, h), skin.images());
			// Section heads sit inside a card whose brackets and top rule are drawn above them (as R02Card does).
			if (e.getKey().startsWith("head-")) R02Styles.CARD.paintDecorations(g, new Rectangle2D.Double(-1, -1, w + 2, 400), skin.images());
			g.dispose();
			double mad = Diff.mad(mine, reference, null);
			Diff.sheet(reference, mine, out.resolve("chrome-" + e.getKey() + ".png"));
			gates.put(e.getKey(), mad);
			// Gate 5.0: measured 0.4-4.8. Footnote/select 6.0: their status dot and chevron are separate components.
			gate("chrome " + e.getKey(), mad, e.getKey().equals("footnote") || e.getKey().equals("select") ? 6.0 : 5.0);
		}
	}

	// ------------------------------------------------------------------ backdrops

	static void backdrops(R02Skin skin, Path ref, Path out) throws IOException {
		for (String r : new String[] {"home", "pathfinder", "outfit", "activity", "files", "bank", "quests", "chronicle", "bounties", "friends", "capture", "xpstash", "tools", "settings"}) {
			BufferedImage reference = ImageIO.read(ref.resolve("backdrops/" + r + ".png").toFile());
			BufferedImage mine = new BufferedImage(reference.getWidth(), reference.getHeight(), BufferedImage.TYPE_INT_RGB);
			Graphics2D g = mine.createGraphics();
			g.scale(2, 2);
			long t = System.nanoTime();
			Environment env = r.equals("outfit") ? skin.environments.encounter("vorkath").get() : r.equals("activity") ? skin.environments.activity("vorkath").get() : null;
			skin.backdrops.route(r).get().paintCached(g, 225, 900, 29, 847, skin.images(), env);
			double first = (System.nanoTime() - t) / 1e6;
			t = System.nanoTime();
			skin.backdrops.route(r).get().paintCached(g, 225, 900, 29, 847, skin.images(), env);
			double blit = (System.nanoTime() - t) / 1e6;
			g.dispose();
			// Friends: the hero band (y 29..138) is a content component, not the backdrop.
			int[] skip = r.equals("friends") ? new int[] {29 * 2, 138 * 2} : null;
			double mad = Diff.mad(mine, reference, skip);
			Diff.sheet(reference, mine, out.resolve("backdrop-" + r + ".png"));
			REPORT.append(String.format(Locale.ROOT, "     backdrop %-10s first render %.1f ms, cached blit %.2f ms @2x%n", r, first, blit));
			// Outfitter 8.0: known residual (lower viewport ~10 levels lighter than the master; open item in the handoff).
			gate("backdrop " + r, mad, r.equals("outfit") ? 8.0 : 4.0);
		}
	}

	// ------------------------------------------------------------------ headers

	static void heroes(R02Skin skin, Path ref, Path out) throws IOException {
		HeaderHero hero = new HeaderHero(skin);
		hero.setSize(225, HeaderHero.HEIGHT);
		Map<String, Object> meta = R02Json.obj(R02Json.parse(TestSkin.read(ref.resolve("heroes/meta.json"))));
		double[] sum = new double[2], worst = new double[2];
		String[] worstK = {"", ""};
		int[] n = new int[2];
		BufferedImage[] sheets = {new BufferedImage(460, 60 * 102, BufferedImage.TYPE_INT_RGB), new BufferedImage(460, 123 * 102, BufferedImage.TYPE_INT_RGB)};
		long paintNanos = 0;
		java.util.List<String> over = new java.util.ArrayList<>();
		for (int kind = 0; kind < 2; kind++) {
			for (Environment e : (kind == 0 ? skin.environments.encounters() : skin.environments.activities()).values()) {
				String id = (kind == 0 ? "encounter-" : "activity-") + e.key;
				Path p = ref.resolve("heroes/" + id + ".png");
				if (!Files.exists(p)) continue;
				BufferedImage reference = ImageIO.read(p.toFile());
				boolean noPortrait = Boolean.TRUE.equals(R02Json.obj(meta.get(id)).get("noPortrait"));
				if (kind == 0) hero.showEncounter(e, "", ""); else hero.showActivity(e, "", "", null, !noPortrait);
				hero.setPortraitPlaceholder(e.key.equals("vet-ion") ? "Portrait pending" : null);
				long t = System.nanoTime();
				BufferedImage mine = render(hero);
				paintNanos += System.nanoTime() - t;
				double mad = Diff.mad(mine, reference, new int[] {0, 4}); // rows 0..3 carry the header's drop shadow in the master
				sum[kind] += mad;
				if (mad > 6) over.add(String.format(Locale.ROOT, "%s %.1f", id, mad));
				if (mad > worst[kind]) { worst[kind] = mad; worstK[kind] = e.key; }
				paste(sheets[kind], reference, mine, n[kind]++);
			}
		}
		REPORT.append("     headers above 6.0: " + over + System.lineSeparator());
		ImageIO.write(sheets[0], "png", out.resolve("headers-encounters.png").toFile());
		ImageIO.write(sheets[1], "png", out.resolve("headers-activities.png").toFile());
		REPORT.append(String.format(Locale.ROOT, "     headers: %d encounters (worst %s %.2f), %d activities (worst %s %.2f), mean first paint %.2f ms @1x%n",
			n[0], worstK[0], worst[0], n[1], worstK[1], worst[1], paintNanos / 1e6 / Math.max(1, n[0] + n[1])));
		gate("headers: encounters mean (" + n[0] + ")", sum[0] / n[0], 4.0);
		gate("headers: encounters worst", worst[0], 8.0);
		gate("headers: activities mean (" + n[1] + ")", sum[1] / n[1], 4.0);
		gate("headers: activities worst", worst[1], 8.0);
		hero.dispose();
	}

	static BufferedImage render(HeaderHero hero) {
		BufferedImage img = new BufferedImage(225, HeaderHero.HEIGHT, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		hero.paint(g);
		g.dispose();
		return img;
	}

	static void paste(BufferedImage sheet, BufferedImage ref, BufferedImage mine, int row) {
		Graphics2D g = sheet.createGraphics();
		g.drawImage(ref, 0, row * 102, null);
		g.drawImage(mine, 235, row * 102, null);
		g.dispose();
	}
}
