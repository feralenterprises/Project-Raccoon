package com.feralenterprises.raccoon.playtest.r02.acceptance;

import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.host.ClientPhase;
import com.feralenterprises.raccoon.playtest.r02.host.HostLifecycle;
import com.feralenterprises.raccoon.playtest.r02.host.LaneDiscovery;
import com.feralenterprises.raccoon.playtest.r02.host.PlaytestSession;
import com.feralenterprises.raccoon.playtest.r02.host.RunRecord;
import com.feralenterprises.raccoon.playtest.r02.shared.R02RailIcons;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteRegistration;
import com.feralenterprises.raccoon.ui.asset.ArtKey;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.asset.NativeSprite;
import com.feralenterprises.raccoon.ui.r02.R02Look;
import com.feralenterprises.raccoon.ui.r02.R02Skin;
import com.feralenterprises.raccoon.ui.r02.art.ArtIndex;
import com.feralenterprises.raccoon.ui.r02.art.BuiltInArt;
import com.feralenterprises.raccoon.ui.r02.paint.BoxStyle;
import com.feralenterprises.raccoon.ui.r02.paint.R02Styles;
import com.feralenterprises.raccoon.ui.r02.skin.Ink;
import com.feralenterprises.raccoon.ui.r02.skin.SkinLoader;
import com.feralenterprises.raccoon.ui.r02.skin.SkinPack;
import com.feralenterprises.raccoon.ui.r02.skin.SkinPreference;
import com.feralenterprises.raccoon.ui.r02.skin.SkinRegistry;
import com.feralenterprises.raccoon.ui.r02.skin.SkinRuntime;
import com.feralenterprises.raccoon.ui.r02.type.R02Type;
import com.feralenterprises.raccoon.ui.shell.RaccoonShell;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import com.feralenterprises.raccoon.ui.theme.Palette;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

/**
 * Permanent regressions for the multi-skin architecture (Classic Burrow default, Ashen Burrow, data-only community
 * skins) and for the plugin's self-contained art. Checks that need the private development inputs (the real session
 * with every lane) run with {@code -Draccoon.review=DIR -Draccoon.laneInputs=ZIP}; otherwise they are SKIPPED, never passed.
 */
public final class SkinTests {
	private static int pass, fail, skipped;

	private static void that(String name, boolean ok) {
		if (ok) pass++; else { fail++; System.out.println("FAIL " + name); }
	}

	public static void main(String[] args) throws Exception {
		classicIsTheApprovedLook();
		builtInSkins();
		fallback();
		communityPackages();
		contrast();
		protectedArt();
		preference();
		selfContainedArt();
		String review = System.getProperty("raccoon.review"), lanes = System.getProperty("raccoon.laneInputs");
		if (review != null && lanes != null) session(Paths.get(review), Paths.get(lanes));
		else { skipped += 6; System.out.println("SKIPPED 6 session checks (-Draccoon.review=DIR -Draccoon.laneInputs=ZIP)"); }
		SkinRuntime.reset();
		System.out.println("SkinTests: " + pass + " passed, " + fail + " failed, " + skipped + " skipped");
		System.exit(fail == 0 ? 0 : 1);
	}

	private static void classicIsTheApprovedLook() {
		SkinRuntime.reset();
		that("classic: default skin is Classic Burrow", SkinRuntime.active().classic());
		boolean same = true;
		for (int v : new int[] {0x29251d, 0xc9a25a, 0xf2d58e, 0x123456, 0xffffff, 0})
			same &= Ink.of(v).getRGB() == (0xff000000 | v);
		that("classic: every colour is exactly its approved value", same && Ink.of(1, 2, 3, 40).getRGB() == (40 << 24 | 0x010203));
		that("classic: every component style is the approved one", R02Styles.CARD.active() == R02Styles.CARD && R02Styles.HEADER.active() == R02Styles.HEADER);
		Function<String, BufferedImage> base = n -> new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
		that("classic: art lookups pass straight through", SkinRuntime.images(base) == base);
	}

	private static void builtInSkins() throws IOException {
		SkinRegistry r = SkinRegistry.load(SkinTests.class, null);
		that("built-in: no built-in skin refused " + r.refused(), r.refused().isEmpty());
		that("built-in: Classic Burrow first, Ashen Burrow present", r.skins().size() >= 2 && r.skins().get(0).classic() && r.get("ashen-burrow") != null);
		r.activate("ashen-burrow");
		that("ashen: recolours the approved brass", Ink.of(0xc9a25a).getRGB() != 0xffc9a25a);
		that("ashen: keeps alpha", Ink.of(0xc9, 0xa2, 0x5a, 77).getAlpha() == 77);
		that("ashen: keeps semantic greens (progress, live)", Ink.of(0x869a59).getRGB() == 0xff869a59);
		that("ashen: restyles the card block", R02Styles.CARD.active() != R02Styles.CARD && R02Styles.CARD.active().skinned());
		that("ashen: a block it does not name stays approved", R02Styles.FIELD.active() == R02Styles.FIELD);
		that("ashen: supplies no navigation icons (approved icons stay)", allNull(SkinPack.NAV_SLOTS));
		SkinRuntime.reset();
		that("switch back: approved values again", Ink.of(0xc9a25a).getRGB() == 0xffc9a25a && R02Styles.CARD.active() == R02Styles.CARD);
	}

	private static boolean allNull(List<String> ids) {
		for (String d : ids) if (SkinRuntime.navIcon(d) != null) return false;
		return true;
	}

	private static void fallback() throws IOException {
		SkinRegistry r = SkinRegistry.load(SkinTests.class, null);
		that("fallback: unknown id is Classic Burrow", r.getOrClassic("no-such-skin").classic() && r.getOrClassic(null).classic());
		Path dir = Files.createTempDirectory("skins");
		write(dir.resolve("orphan/skin.json"), manifest("orphan", "\"parent\": \"gone-skin\", \"blocks\": {\"field\": {\"border\": \"1px 1px 1px 1px solid rgb(255, 0, 0)\"}}"));
		SkinRegistry c = SkinRegistry.load(SkinTests.class, dir);
		SkinPack orphan = c.get("orphan");
		that("fallback: a skin whose parent is missing still loads", orphan != null && c.chain(orphan).size() == 1);
		c.activate("orphan");
		that("fallback: its one block applies, everything else is approved", R02Styles.FIELD.active().skinned() && R02Styles.CARD.active() == R02Styles.CARD
			&& Ink.of(0xc9a25a).getRGB() == 0xffc9a25a);
		SkinRuntime.reset();
	}

	private static void communityPackages() throws IOException {
		Path dir = Files.createTempDirectory("skins");
		// the documented template is a valid community skin as shipped
		Path template = Paths.get("docs/skin-template");
		if (Files.isDirectory(template)) {
			SkinPack t = SkinLoader.community(template);
			that("template: docs/skin-template loads", t.id.equals("my-burrow") && t.artBlocks() >= 2);
		} else { skipped++; System.out.println("SKIPPED template (run from the repository root)"); }
		refused(dir, "code file", "a.class", new byte[] {(byte) 0xca, (byte) 0xfe});
		refused(dir, "script", "art/x.js", "alert(1)".getBytes(StandardCharsets.UTF_8));
		refused(dir, "svg", "art/x.svg", "<svg/>".getBytes(StandardCharsets.UTF_8));
		refusedManifest(dir, "unknown key", "\"run\": \"x\"");
		refusedManifest(dir, "unknown block", "\"blocks\": {\"nope\": {}}");
		refusedManifest(dir, "bad css", "\"blocks\": {\"card\": {\"box-shadow\": \"url(javascript:x)\"}}");
		refusedManifest(dir, "item sprite substitution", "\"art\": {\"item-*\": {\"filter\": {\"brightness\": 0.5}}}");
		refusedManifest(dir, "skill icon substitution", "\"art\": {\"skill-slayer\": {\"filter\": {\"brightness\": 0.5}}}");
		refusedManifest(dir, "portrait substitution", "\"art\": {\"portrait-vorkath\": {\"filter\": {\"brightness\": 0.5}}}");
		refusedManifest(dir, "unknown navigation slot", "\"art\": {\"nav-bankz\": {\"file\": \"art/i.png\"}}");
		refusedManifest(dir, "reserved id", null);
		Path zip = dir.resolve("slip.zip");
		try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(zip))) {
			z.putNextEntry(new ZipEntry("skin.json")); z.write(manifest("slip", null).getBytes(StandardCharsets.UTF_8)); z.closeEntry();
			z.putNextEntry(new ZipEntry("../evil.png")); z.write(new byte[] {1}); z.closeEntry();
		}
		that("refused: path traversal in a ZIP", isRefused(zip));
		Path big = dir.resolve("big");
		write(big.resolve("skin.json"), manifest("big", "\"art\": {\"nav-home\": {\"file\": \"art/i.png\"}}"));
		BufferedImage huge = new BufferedImage(2048, 8, BufferedImage.TYPE_INT_ARGB);
		Files.createDirectories(big.resolve("art"));
		ImageIO.write(huge, "png", big.resolve("art/i.png").toFile());
		that("refused: image larger than 1024 px", isRefused(big));
		Path nav = dir.resolve("nav");
		write(nav.resolve("skin.json"), manifest("navtest", "\"art\": {\"nav-bank\": {\"file\": \"art/b.png\"}}"));
		Files.createDirectories(nav.resolve("art"));
		ImageIO.write(new BufferedImage(30, 30, BufferedImage.TYPE_INT_ARGB), "png", nav.resolve("art/b.png").toFile());
		SkinRegistry r = SkinRegistry.load(SkinTests.class, nav.getParent());
		r.activate("navtest");
		that("community: may supply its own navigation artwork for a fixed destination", SkinRuntime.navIcon("bank") != null && SkinRuntime.navIcon("home") == null);
		SkinRuntime.reset();
		that("community: a refused package never hides the others", r.get("navtest") != null && r.refused().containsKey("big") && r.get("ashen-burrow") != null);
	}

	private static void refused(Path dir, String what, String file, byte[] bytes) throws IOException {
		Path p = dir.resolve("bad-" + what.replace(' ', '-'));
		write(p.resolve("skin.json"), manifest("bad-pack", null));
		Path f = p.resolve(file);
		Files.createDirectories(f.getParent());
		Files.write(f, bytes);
		that("refused: " + what, isRefused(p));
	}

	private static void refusedManifest(Path dir, String what, String extra) throws IOException {
		Path p = dir.resolve("m-" + what.replace(' ', '-'));
		write(p.resolve("skin.json"), what.equals("reserved id") ? manifest("classic-burrow", null) : manifest("m-skin", extra));
		if (what.equals("reserved id")) {
			SkinRegistry r = SkinRegistry.load(SkinTests.class, dir);
			that("refused: " + what, r.refused().containsKey(p.getFileName().toString()));
			return;
		}
		that("refused: " + what, isRefused(p));
	}

	private static boolean isRefused(Path p) {
		try { SkinLoader.community(p); return false; } catch (IOException e) { return true; }
	}

	private static String manifest(String id, String extra) {
		return "{\"schema\": \"raccoon-skin/1\", \"id\": \"" + id + "\", \"name\": \"Test\", \"version\": \"1\"" + (extra == null ? "" : ", " + extra) + "}";
	}

	private static void write(Path p, String s) throws IOException {
		Files.createDirectories(p.getParent());
		Files.write(p, s.getBytes(StandardCharsets.UTF_8));
	}

	/** WCAG contrast of text tokens and text-bearing blocks, measured on the rendered block, in every built-in skin. */
	private static void contrast() throws IOException {
		SkinRegistry r = SkinRegistry.load(SkinTests.class, null);
		R02Skin art = BuiltInArt.skin(new R02Type(), Runnable::run, n -> null, (BuiltInArt.Supplement) null);
		images = n -> art.art.getNow(n);
		for (SkinPack p : r.skins()) {
			r.activate(p.id);
			Palette pal = Palette.R02;
			double worst = 99;
			for (Color t : new Color[] {pal.text, pal.muted}) for (Color s : new Color[] {pal.background, pal.panel, pal.panelRaised}) worst = Math.min(worst, ratio(t, s));
			that(p.id + ": text and muted text on every surface >= 4.5:1 (worst " + round(worst) + ")", worst >= 4.5);
			for (BoxStyle b : new BoxStyle[] {R02Styles.CARD, R02Styles.HEADER, R02Styles.FOOTNOTE, R02Styles.FIELD, R02Styles.SELECT, R02Styles.TAB,
				R02Styles.TAB_SELECTED, R02Styles.BUTTON_PRIMARY, R02Styles.BUTTON_FILTER, R02Styles.HEAD_PARCHMENT, R02Styles.HEAD_TIMBER}) {
				BoxStyle a = b.active();
				if (a.text == null) continue;
				double c = ratio(a.text, rendered(b));
				if (p.classic()) System.out.println("  baseline classic-burrow " + b.id() + " text " + round(c) + ":1 (approved design, reported)");
				else that(p.id + ": " + b.id() + " text >= 4.5:1 (" + round(c) + ")", c >= 4.5);
			}
		}
		SkinRuntime.reset();
	}

	/** The block's own painted colour, averaged (textures without art fall back to their gradient layers). */
	private static Color rendered(BoxStyle b) {
		BufferedImage img = new BufferedImage(120, 28, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		g.setColor(Palette.R02.background);
		g.fillRect(0, 0, 120, 28);
		b.paint(g, new Rectangle2D.Double(0, 0, 120, 28), images, false);
		g.dispose();
		long r = 0, gg = 0, bb = 0, n = 0;
		for (int y = 6; y < 22; y++) for (int x = 10; x < 110; x++) { int v = img.getRGB(x, y); r += (v >> 16) & 255; gg += (v >> 8) & 255; bb += v & 255; n++; }
		return new Color((int) (r / n), (int) (gg / n), (int) (bb / n));
	}

	private static Function<String, BufferedImage> images = n -> null;

	static double ratio(Color a, Color b) {
		double la = lum(a), lb = lum(b);
		return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
	}

	private static double lum(Color c) {
		double[] v = {c.getRed() / 255.0, c.getGreen() / 255.0, c.getBlue() / 255.0};
		for (int i = 0; i < 3; i++) v[i] = v[i] <= 0.03928 ? v[i] / 12.92 : Math.pow((v[i] + 0.055) / 1.055, 2.4);
		return 0.2126 * v[0] + 0.7152 * v[1] + 0.0722 * v[2];
	}

	private static String round(double d) { return String.format("%.2f", d); }

	private static void protectedArt() throws IOException {
		SkinRegistry r = SkinRegistry.load(SkinTests.class, null);
		r.activate("ashen-burrow");
		BufferedImage icon = new BufferedImage(30, 30, BufferedImage.TYPE_INT_ARGB), tex = new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB);
		Function<String, BufferedImage> base = n -> n.startsWith("PR-") ? tex : icon;
		Function<String, BufferedImage> skinned = SkinRuntime.images(base);
		boolean untouched = true;
		for (String n : Arrays.asList("rail-home", "rail-bank", "rail-files", "rail-chronicle", "sprite-3039_0-icon-compass", "item-385-shark", "skill-slayer", "portrait-vorkath", "scene-baby_mole"))
			untouched &= skinned.apply(n) == icon;
		that("ashen: approved navigation icons, OSRS sprites, items, skills and portraits are drawn unchanged", untouched);
		that("ashen: Construction Kit textures are treated", skinned.apply("PR-032_rough_timber") != tex);
		SkinRuntime.reset();
	}

	private static void preference() throws IOException {
		Path dir = Files.createTempDirectory("pref");
		SkinPreference p = new SkinPreference(dir);
		that("preference: nothing saved is Classic Burrow", p.load().equals(SkinPack.CLASSIC));
		p.save("ashen-burrow");
		that("preference: saved choice survives a restart", new SkinPreference(dir).load().equals("ashen-burrow"));
		Files.write(p.file(), "skin=../../etc".getBytes(StandardCharsets.UTF_8));
		that("preference: a corrupt value is Classic Burrow", p.load().equals(SkinPack.CLASSIC));
	}

	/** The plugin's art and data need no private ZIP; committed art is byte-identical and recorded in the provenance manifest. */
	private static void selfContainedArt() throws Exception {
		that("self-contained: built-in art and data on the class path", BuiltInArt.present());
		ArtIndex index = ArtIndex.parse(BuiltInArt.text("art/art-index.json"));
		String prov = new String(Files.readAllBytes(Paths.get("docs/ASSET-PROVENANCE.json")), StandardCharsets.UTF_8);
		Map<String, Map<String, Object>> byName = new java.util.HashMap<>();
		for (Object o : com.feralenterprises.raccoon.ui.r02.R02Json.arr(com.feralenterprises.raccoon.ui.r02.R02Json.obj(com.feralenterprises.raccoon.ui.r02.R02Json.parse(prov)).get("assets"))) {
			Map<String, Object> m = com.feralenterprises.raccoon.ui.r02.R02Json.obj(o);
			byName.put((String) m.get("name"), m);
		}
		int committed = 0, ok = 0, unlisted = 0;
		long bytes = 0;
		for (ArtIndex.Entry e : index.entries().values()) {
			Map<String, Object> rec = byName.get(e.name);
			if (rec == null) unlisted++;
			java.io.InputStream in = BuiltInArt.class.getResourceAsStream(BuiltInArt.ROOT + "/art/" + e.path);
			if (in == null) continue;
			byte[] b;
			try (java.io.InputStream s = in) { b = s.readAllBytes(); }
			committed++;
			bytes += b.length;
			if (rec != null && sha(b).equals(e.sha256) && e.sha256.equals(rec.get("sha256")) && "committed".equals(rec.get("status"))
				&& ((Number) rec.get("bytes")).intValue() == b.length) ok++;
		}
		that("provenance: every approved art name is in docs/ASSET-PROVENANCE.json", unlisted == 0);
		that("provenance: every shipped image is byte-identical and recorded as committed (" + ok + "/" + committed + ")", committed > 0 && ok == committed);
		that("provenance: no image pending provenance ships (" + committed + " shipped)", committed == count(prov, "\"status\": \"committed\""));
		that("size: shipped art under 1.5 MB (" + bytes + " B)", bytes < 1_500_000);
		R02Skin skin = BuiltInArt.skin(new R02Type(), Runnable::run, n -> null, (BuiltInArt.Supplement) null);
		that("self-contained: committed art decodes with no pack (PR-002 knight)", skin.art.getNow("PR-002_armored_knight") != null);
		that("self-contained: art pending provenance is empty without a pack, never a crash", skin.art.getNow("portrait-vorkath") == null);
	}

	private static int count(String s, String needle) { int n = 0; for (int i = s.indexOf(needle); i >= 0; i = s.indexOf(needle, i + 1)) n++; return n; }

	private static String sha(byte[] b) throws Exception {
		StringBuilder sb = new StringBuilder();
		for (byte x : MessageDigest.getInstance("SHA-256").digest(b)) sb.append(String.format("%02x", x));
		return sb.toString();
	}

	/** The real session: switching skins preserves state and changes only paint (identical geometry on every page). */
	private static void session(Path review, Path laneZip) throws Exception {
		PlaytestSession.Package pkg = PlaytestSession.Package.load(review);
		FixtureDispatcher fx = PlaytestSession.newDispatcher(pkg);
		List<RouteRegistration> lanes = LaneDiscovery.load(HostLifecycle.class.getClassLoader(), laneZip, pkg.root, fx);
		R02Skin skin = BuiltInArt.skin(new R02Type(), Runnable::run, n -> null, (BuiltInArt.Supplement) null);
		R02Look look = new R02Look(skin, R02RailIcons.byDestination());
		SkinRegistry reg = SkinRegistry.load(SkinTests.class, null);
		Path prefDir = Files.createTempDirectory("pref");
		SkinPreference pref = new SkinPreference(prefDir);
		SwingUtilities.invokeAndWait(() -> {
			try {
				PlaytestSession s = new PlaytestSession(pkg, fx, new DefaultFontSource(), new NoAssets(), lanes, RunRecord.memory(), look);
				s.ui().setSkins(reg, id -> { try { pref.save(id); } catch (IOException e) { throw new RuntimeException(e); } });
				s.start(ClientPhase.OPEN);
				RaccoonShell shell = s.shell();
				shell.setSize(shell.shellWidth(), 900);
				s.ui().selectSkin("classic-burrow");
				Map<RouteId, List<String>> classic = new java.util.EnumMap<>(RouteId.class);
				for (RouteId r : RouteId.values()) { s.composition().navigator().navigate(r.id()); layout(shell); classic.put(r, geometry(shell)); }
				// state before switching, mid-page
				s.composition().navigator().navigate(RouteId.BANK.id());
				layout(shell);
				String route = s.composition().navigator().current();
				Object snap = s.fixtures().current();
				IdentityHashMap<Component, Boolean> before = new IdentityHashMap<>();
				collect(shell, before);
				s.ui().selectSkin("ashen-burrow");
				layout(shell);
				IdentityHashMap<Component, Boolean> after = new IdentityHashMap<>();
				collect(shell, after);
				that("session: switching keeps the destination", route.equals(s.composition().navigator().current()));
				that("session: switching keeps the account snapshot (same object)", snap == s.fixtures().current());
				java.util.Set<String> gone = new java.util.TreeSet<>(), added = new java.util.TreeSet<>();
				for (Component c : before.keySet()) if (c.getName() != null && !after.containsKey(c)) gone.add(c.getName());
				for (Component c : after.keySet()) if (c.getName() != null && !before.containsKey(c)) added.add(c.getName());
				// A page may re-render a list on any appearance change (as for text size): same entries, same page instance.
				java.util.Set<String> pages = new java.util.TreeSet<>();
				for (Component c : before.keySet()) if (c.getName() != null && c.getName().startsWith("r02-") && !after.containsKey(c)) pages.add(c.getName());
				that("session: switching keeps every page and panel instance " + pages, pages.isEmpty());
				that("session: switching shows exactly the same named entries (re-rendered: " + gone.size() + ")", gone.equals(added));
				that("session: the choice is saved", pref.load().equals("ashen-burrow"));
				int same = 0;
				List<String> diff = new ArrayList<>();
				for (RouteId r : RouteId.values()) {
					s.composition().navigator().navigate(r.id());
					layout(shell);
					if (geometry(shell).equals(classic.get(r))) same++; else diff.add(r.id());
				}
				that("session: every destination has identical layout in Ashen Burrow (titles, filters, targets, banners) " + diff, same == RouteId.values().length);
				s.ui().selectSkin("classic-burrow");
				that("session: back to Classic Burrow", SkinRuntime.active().classic());
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		});
	}

	private static List<String> geometry(Container root) {
		List<String> out = new ArrayList<>();
		walk(root, root, out);
		return out;
	}

	private static void walk(Container root, Component c, List<String> out) {
		if (!c.isShowing() && c != root && !c.isVisible()) return;
		Rectangle b = SwingUtilities.convertRectangle(c.getParent() == null ? c : c.getParent(), c.getBounds(), root);
		out.add(c.getClass().getSimpleName() + (c.getName() == null ? "" : "#" + c.getName()) + b.x + "," + b.y + "," + b.width + "," + b.height);
		if (c instanceof Container) for (Component k : ((Container) c).getComponents()) walk(root, k, out);
	}

	private static void collect(Component c, IdentityHashMap<Component, Boolean> m) {
		m.put(c, true);
		if (c instanceof Container) for (Component k : ((Container) c).getComponents()) collect(k, m);
	}

	private static void layout(Component c) {
		c.doLayout();
		if (c instanceof Container) for (Component k : ((Container) c).getComponents()) layout(k);
		if (c instanceof Container) c.validate();
	}

	private static final class NoAssets implements AssetProvider {
		@Override public BufferedImage art(ArtKey key) { return null; }
		@Override public BufferedImage nativeSprite(NativeSprite s, Runnable r) { return null; }
		@Override public BufferedImage item(int id, int q, Runnable r) { return null; }
		@Override public String provenance() { return "none"; }
	}

	static void unused(OutputStream o) { }
}
