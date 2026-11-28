package com.feralenterprises.raccoon.ui.r02.test;

import com.feralenterprises.raccoon.ui.layout.StackLayout;
import com.feralenterprises.raccoon.ui.r02.R02Json;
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
import com.feralenterprises.raccoon.ui.r02.paint.Border;
import com.feralenterprises.raccoon.ui.r02.paint.BoxShadow;
import com.feralenterprises.raccoon.ui.r02.paint.Css;
import com.feralenterprises.raccoon.ui.r02.paint.LayerStack;
import com.feralenterprises.raccoon.ui.r02.paint.PaintCache;
import com.feralenterprises.raccoon.ui.r02.type.R02Type;
import com.feralenterprises.raccoon.ui.r02.type.TextSize;
import com.feralenterprises.raccoon.ui.r02.type.TypeRole;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import javax.imageio.ImageIO;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;

/**
 * Targeted tests for the R02 visual foundation. Part A needs no inputs (parsers, caches, typography, art loading on
 * synthetic images, layout behaviour). Part B (optional, args {@code <handoff-dir> <route-backgrounds.json>}) checks
 * the catalogs against the approved data. Exit code 1 on any failure.
 */
public final class R02FoundationTests {
	private static int pass, fail;

	static void check(String name, boolean ok) {
		if (ok) pass++; else fail++;
		System.out.println((ok ? "PASS " : "FAIL ") + name);
	}

	public static void main(String[] a) throws Exception {
		css();
		layers();
		cache();
		typography();
		art();
		SwingUtilities.invokeAndWait(() -> { try { components(); } catch (Exception e) { e.printStackTrace(); check("components ran", false); } });
		if (a.length >= 2) approvedData(Paths.get(a[0]), Paths.get(a[1]));
		else System.out.println("SKIP approved-data checks (pass <handoff-dir> <route-backgrounds.json>)");
		System.out.println("R02FoundationTests: " + pass + " passed, " + fail + " failed");
		if (fail > 0) System.exit(1);
	}

	static void css() {
		check("css: rgba", Css.color("rgba(176, 140, 83, 0.75)").equals(new Color(176, 140, 83, 191)));
		Color c = Css.color("color(srgb 0.784314 0.960784 1 / 0.48)");
		check("css: color(srgb / a)", c.getRed() == 200 && c.getGreen() == 245 && c.getBlue() == 255 && c.getAlpha() == 122);
		check("css: hex and short hex", Css.color("#f2d58e").equals(new Color(0xf2d58e)) && Css.color("#fff").equals(Color.WHITE));
		check("css: lengths px % calc", Css.length("12px", 0) == 12 && Css.length("50%", 200) == 100 && Css.length("calc(100% - 4px)", 200) == 196);
		check("css: split ignores commas in functions", Css.split("rgba(0, 0, 0, 0.5) 0px 1px, rgb(1, 2, 3) 0 0", ',').size() == 2);
		Border b = Border.parse("1px 0px 0px 0px solid color(srgb 0.556863 0.556863 0.490196 / 0.16) / bottom rgb(213, 210, 195)");
		check("css: border with slash colour and side override", b.top() == 1 && b.bottom() == 0);
		check("css: box-shadow list (inset and outer)", !BoxShadow.parse("rgba(0, 0, 0, 0.5) -90px 0px 60px -40px inset, rgba(0, 0, 0, 0.6) 0px 2px 8px 0px").isEmpty());
	}

	static void layers() {
		LayerStack s = LayerStack.parse("linear-gradient(110deg, rgba(41, 37, 29, 0.93), rgba(37, 34, 25, 0.91)), asset:PR-028_weathered_fieldstone",
			"auto, 160px 160px", "0% 0%, 0% 0%", "repeat, repeat", null);
		check("layers: parse once, two layers, texture listed", s.layerCount() == 2 && s.assets().equals(Arrays.asList("PR-028_weathered_fieldstone")));
		BufferedImage img = new BufferedImage(40, 20, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		LayerStack.parse("linear-gradient(90deg, rgb(255, 0, 0), rgb(0, 0, 255))").paint(g, new Rectangle2D.Double(0, 0, 40, 20), n -> null);
		g.dispose();
		check("layers: 90deg gradient runs left to right", (img.getRGB(1, 10) >> 16 & 255) > 200 && (img.getRGB(38, 10) & 255) > 200);
		BufferedImage br = new BufferedImage(30, 30, BufferedImage.TYPE_INT_ARGB);
		Graphics2D bg = br.createGraphics();
		com.feralenterprises.raccoon.ui.r02.paint.R02Styles.BRACKETS.paint(bg, new Rectangle2D.Double(0, 0, 30, 30), n -> null);
		bg.dispose();
		check("layers: sized no-repeat gradient layers draw only corner brackets", (br.getRGB(0, 0) >>> 24) > 100 && (br.getRGB(15, 15) >>> 24) == 0 && (br.getRGB(29, 29) >>> 24) > 100);
		boolean threw = false;
		try { LayerStack.parse("url(x.png)"); } catch (IllegalArgumentException e) { threw = true; }
		check("layers: unsupported layer fails at load, not at paint", threw);
	}

	static void cache() {
		PaintCache c = new PaintCache(4L * 100 * 100 * 2);
		AtomicInteger renders = new AtomicInteger();
		for (int i = 0; i < 3; i++) c.get("a", () -> { renders.incrementAndGet(); return new BufferedImage(100, 100, BufferedImage.TYPE_INT_ARGB); });
		check("cache: renders once per key", renders.get() == 1);
		c.get("b", () -> new BufferedImage(100, 100, BufferedImage.TYPE_INT_ARGB));
		c.get("c", () -> new BufferedImage(100, 100, BufferedImage.TYPE_INT_ARGB));
		check("cache: byte cap evicts least recently used", c.entries() == 2 && c.bytes() <= 4L * 100 * 100 * 2);
	}

	static void typography() {
		R02Type t = new R02Type();
		int[] expect = {10, 11, 13, 15}; // HERO_SUBTITLE default 11 (master), absolute 10 / 13 / 15
		boolean ok = true;
		TextSize[] sizes = TextSize.values();
		for (int i = 0; i < sizes.length; i++) ok &= t.px(TypeRole.HERO_SUBTITLE, sizes[i]) == expect[i];
		check("type: four text sizes (compact 10, default, large 13, extra 15) on scalable roles", ok);
		check("type: headings, summary heads, primary buttons and stats keep their size (master large-text layouts)",
			t.px(TypeRole.PANEL_TITLE, TextSize.EXTRA) == 14 && t.px(TypeRole.SUMMARY_HEAD, TextSize.LARGE) == 13
			&& t.px(TypeRole.PRIMARY_BUTTON, TextSize.LARGE) == 13 && t.px(TypeRole.STAT, TextSize.COMPACT) == 19 && t.px(TypeRole.FILTER, TextSize.LARGE) == 11);
		check("type: copy line height keeps its 1.4 ratio (10/14 -> 13/18.2)", Math.round(13 * TypeRole.COPY.lineHeight * 10) == 182);
		t.setBoldText(true);
		check("type: bold text weight applies to scalable roles only", t.font(TypeRole.COPY).isBold() && !t.font(TypeRole.META).isBold());
		check("type: never bundles; falls back to logical fonts", Arrays.asList("Georgia", "Gelasio R02", "Gelasio", java.awt.Font.SERIF).contains(t.family(TypeRole.Family.DISPLAY)));
	}

	static void art() throws IOException {
		Map<String, byte[]> files = new HashMap<>();
		StringBuilder idx = new StringBuilder("{\"schema\":\"raccoon-art-index/1\",\"entries\":[");
		String[] names = {"small", "bigA", "bigB", "tampered"};
		int[][] dims = {{16, 16}, {200, 200}, {200, 200}, {16, 16}};
		for (int i = 0; i < names.length; i++) {
			BufferedImage im = new BufferedImage(dims[i][0], dims[i][1], BufferedImage.TYPE_INT_ARGB);
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			ImageIO.write(im, "png", out);
			byte[] bytes = out.toByteArray();
			String sha = sha(bytes);
			if (names[i].equals("tampered")) bytes = Arrays.copyOf(bytes, bytes.length + 1);
			files.put(names[i] + ".png", bytes);
			idx.append(i == 0 ? "" : ",").append("{\"name\":\"").append(names[i]).append("\",\"path\":\"").append(names[i]).append(".png\",\"sha256\":\"")
				.append(sha).append("\",\"category\":\"t\",\"w\":").append(dims[i][0]).append(",\"h\":").append(dims[i][1]).append('}');
		}
		ArtIndex index = ArtIndex.parse(idx.append("]}").toString());
		List<Runnable> queue = new ArrayList<>();
		ArtCache cache = new ArtCache(index, files::get, queue::add, 4L * 200 * 200, true);
		check("art: get() never decodes inline (returns null, schedules)", cache.get("small") == null && queue.size() == 1);
		check("art: repeat misses do not schedule twice", cache.get("small") == null && queue.size() == 1);
		queue.remove(0).run();
		check("art: decoded after background run", cache.get("small") != null && cache.residentCount() == 1);
		check("art: SHA-256 mismatch is refused (fail closed)", cache.getNow("tampered") == null && cache.refused().containsKey("tampered"));
		cache.getNow("bigA");
		cache.getNow("bigB");
		check("art: large art LRU keeps within its byte cap", cache.largeCount() == 1 && cache.largeBytes() <= 4L * 200 * 200);
		check("art: unknown names stay null without scheduling", cache.get("nope") == null && queue.isEmpty());
	}

	static void components() throws IOException {
		R02Skin skin = emptySkin();
		R02Page page = new R02Page();
		SectionHead head = new SectionHead(skin, SectionHead.Variant.TIMBER, "Recurring Activities with a much longer title that must wrap");
		R02Card card = new R02Card(skin, head.disclosure(false));
		R02Button primary = new R02Button(skin, R02Button.Variant.PRIMARY, "View boss record ›");
		R02Meter meter = new R02Meter(skin);
		meter.setValue(null, "Unknown");
		card.addBody(primary, meter);
		page.add(card);
		boolean ok = true;
		for (TextSize s : TextSize.values()) for (int w : new int[] {225, 200}) {
			skin.type.setSize(s);
			int h = ((StackLayout) page.getLayout()).heightForWidth(page, w);
			page.setSize(w, h);
			layoutTree(page);
			ok &= head.getHeight() >= 26 && primary.getHeight() >= 30 && card.getWidth() == w - 14 && within(page, card);
		}
		skin.type.setSize(TextSize.DEFAULT);
		check("components: no clipping, approved minimums, 7 px gutters at 225/200 px in all four text sizes", ok);
		check("components: card body padding 6, head flush inside the 1 px border", head.getX() == 1 && card.body().getInsets().left == 6);
		check("components: unknown meter value stays empty (never zero)", meter.fraction() == null);
		SectionHead p = new SectionHead(skin, SectionHead.Variant.PARCHMENT, "Next Opportunity");
		check("components: parchment head 28 px, timber head 26 px", p.heightForWidth(209) == 28 && new SectionHead(skin, SectionHead.Variant.TIMBER, "Other").heightForWidth(209) == 26);
		check("components: accessible names are the live text", "Next Opportunity".equals(p.getAccessibleContext().getAccessibleName()));
		AmbientClock clock = skin.clock;
		clock.setReducedMotion(true);
		check("motion: reduced motion freezes time and stops the timer", clock.seconds() == 0 && !clock.running());
	}

	static boolean within(JComponent parent, JComponent child) { return child.getX() >= 0 && child.getX() + child.getWidth() <= parent.getWidth(); }

	static void layoutTree(java.awt.Container c) {
		c.doLayout();
		for (java.awt.Component k : c.getComponents()) if (k instanceof java.awt.Container) layoutTree((java.awt.Container) k);
	}

	static R02Skin emptySkin() {
		ArtIndex none = ArtIndex.parse("{\"schema\":\"raccoon-art-index/1\",\"entries\":[]}");
		return new R02Skin(new ArtCache(none, p -> { throw new IOException("none"); }, Runnable::run, 1, true), new R02Type(),
			EnvironmentCatalog.parse("{\"outfitter_by_boss\":{},\"activity_by_state\":{}}"),
			RouteBackdrops.parse("{\"$schema\":\"raccoon-route-backgrounds/1\",\"routes\":{}}"), new AmbientClock());
	}

	static void approvedData(Path handoff, Path routes) throws IOException {
		R02Skin skin = TestSkin.create(handoff, routes, false);
		check("data: all 172 bundled images decode and match their SHA-256", skin.art.index().size() == 172 && skin.art.refused().isEmpty());
		check("data: 60 encounter and 123 activity environments", skin.environments.encounters().size() == 60 && skin.environments.activities().size() == 123);
		boolean art = true;
		int recorded = 0;
		for (Environment e : skin.environments.encounters().values()) {
			if (e.portraitHidden()) { art &= e.displayedHeroImage() == null; if (e.heroImage != null) recorded++; }
			else art &= skin.art.getNow(e.heroImage) != null;
		}
		check("data: portraits resolve; the six the master hides are not shown", art);
		check("data: discrepancy preserved (all 6 hidden encounters still name a portrait in outfitter_by_boss)", recorded == 6);
		List<String> missing = new ArrayList<>();
		for (Environment e : skin.environments.activities().values()) for (String n : e.heroBackground.assets()) if (skin.art.getNow(n) == null) missing.add(e.key + ":" + n);
		check("data: every activity background texture is bundled", missing.isEmpty());
		check("data: 15 route backdrops parse", skin.backdrops.routes().size() == 15);
		Map<String, Object> tokens = R02Json.obj(R02Json.parse(TestSkin.read(handoff.resolve("tokens/design-tokens.json"))));
		check("data: design tokens readable", tokens.containsKey("typography"));
		functional(handoff, routes);
		HeaderHero hero = new HeaderHero(skin);
		hero.showEncounter(skin.environments.encounter("vorkath").get(), "Vorkath", "Ungael · Dragon Slayer II");
		check("hero: accessible name is the live title and subtitle", "Vorkath, Ungael · Dragon Slayer II".equals(hero.getAccessibleContext().getAccessibleName()));
		hero.dispose();
	}

	/** Dynamic values, selection states and native OSRS art stay functional under the R02 skin. */
	static void functional(Path handoff, Path routes) throws IOException {
		R02Skin skin = R02Conformance.skin(handoff, routes);
		try {
			SwingUtilities.invokeAndWait(() -> {
				R02Meter m = new R02Meter(skin);
				m.setSize(157, 8);
				m.setValue(0.25, "3 of 12 kills");
				BufferedImage a = paint(m);
				m.setValue(0.9, "11 of 12 kills");
				BufferedImage b = paint(m);
				check("functional: progress bar fill follows the value (25% vs 90%)", lit(a, 2 * 60, 8) < lit(b, 2 * 60, 8) && "11 of 12 kills".equals(m.getAccessibleContext().getAccessibleDescription()));
				R02Button tab = new R02Button(skin, R02Button.Variant.TAB, "Map");
				tab.setSize(51, 28);
				BufferedImage idle = paint(tab);
				tab.setSelected(true);
				BufferedImage sel = paint(tab);
				check("functional: selection state changes the rendering (tab idle vs selected)", Diff.mad(idle, sel, null) > 3 && tab.isSelected());
				SectionHead h = new SectionHead(skin, SectionHead.Variant.TIMBER, "KC 12");
				int h1 = h.heightForWidth(120);
				h.setTitle("Kill count 1,234 across every recorded trip this season");
				check("functional: dynamic text re-wraps (taller with longer live text)", h.heightForWidth(120) > h1 && h.title().startsWith("Kill count"));
				HeaderHero hero = new HeaderHero(skin);
				hero.setSize(225, HeaderHero.HEIGHT);
				Environment attack = skin.environments.activity("attack").get();
				hero.showActivity(attack, "Attack", "", "Skill", true);
				BufferedImage spr = paint(hero);
				hero.showActivity(attack, "Attack", "", "Skill", false);
				BufferedImage none = paint(hero);
				check("functional: authentic OSRS sprite (sprite-197_0) drawn through the native-art hook as a pixelated item portrait",
					attack.pixelHeroImage() && skin.image("sprite-197_0-skill-attack") != null && Diff.mad(crop(spr, 20, 28, 48, 48), crop(none, 20, 28, 48, 48), null) > 10);
				check("functional: native item art resolves by manifest name (item-385-shark)", skin.image("item-385-shark") != null);
				hero.dispose();
				m.dispose();
			});
		} catch (Exception e) {
			e.printStackTrace();
			check("functional suite ran", false);
		}
	}

	static BufferedImage paint(JComponent c) {
		BufferedImage img = new BufferedImage(c.getWidth() * 2, c.getHeight() * 2, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		g.scale(2, 2);
		c.paint(g);
		g.dispose();
		return img;
	}

	static BufferedImage crop(BufferedImage i, int x, int y, int w, int h) { return i.getSubimage(x * 2, y * 2, w * 2, h * 2); }

	/** Brightness of a column (fill reaches this x or not). */
	static int lit(BufferedImage i, int x, int y) { int p = i.getRGB(x * 2 > i.getWidth() - 1 ? i.getWidth() - 1 : x * 2, y); return ((p >> 16) & 255) + ((p >> 8) & 255) + (p & 255); }

	static String sha(byte[] b) {
		try {
			StringBuilder s = new StringBuilder();
			for (byte x : MessageDigest.getInstance("SHA-256").digest(b)) s.append(String.format("%02x", x));
			return s.toString();
		} catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}
}
