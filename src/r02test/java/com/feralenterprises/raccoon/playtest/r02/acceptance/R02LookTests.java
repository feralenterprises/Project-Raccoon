package com.feralenterprises.raccoon.playtest.r02.acceptance;

import com.feralenterprises.raccoon.playtest.r02.assembly.R02Composition;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureClock;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures;
import com.feralenterprises.raccoon.playtest.r02.panel.settings.SettingsPanels;
import com.feralenterprises.raccoon.playtest.r02.shared.R02Assets;
import com.feralenterprises.raccoon.playtest.r02.shared.R02RailIcons;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteRegistration;
import com.feralenterprises.raccoon.ui.asset.ArtKey;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.asset.NativeSprite;
import com.feralenterprises.raccoon.ui.component.Card;
import com.feralenterprises.raccoon.ui.r02.R02Look;
import com.feralenterprises.raccoon.ui.r02.R02Skin;
import com.feralenterprises.raccoon.ui.r02.art.ArtPack;
import com.feralenterprises.raccoon.ui.r02.type.R02FontSource;
import com.feralenterprises.raccoon.ui.r02.type.R02Type;
import com.feralenterprises.raccoon.ui.shell.NavRail;
import com.feralenterprises.raccoon.ui.shell.PageHost;
import com.feralenterprises.raccoon.ui.shell.RaccoonShell;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import com.feralenterprises.raccoon.ui.theme.Palette;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Component;
import java.awt.Container;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.swing.JMenuItem;
import javax.swing.SwingUtilities;

/**
 * Owner repair (27 Nov 2026), item 1: the native R02 interface must be the approved one, not the monogram prototype.
 * Red before the repair: no R02 look existed, the rail drew two-letter monograms at 34 px, the header was 22 px tall
 * with no footnote, pages painted the prototype stone, and no approved art could reach the host.
 *
 * <p>Pack-independent checks always run. Checks that need the private art pack run when {@code -Draccoon.artPack=ZIP}
 * is given (owner candidate verification); otherwise they are reported SKIPPED, never passed.
 */
public final class R02LookTests {
	private static int pass, fail, skipped;

	private static void that(String name, boolean ok) {
		if (ok) pass++; else { fail++; System.out.println("FAIL " + name); }
	}

	public static void main(String[] args) throws Exception {
		mapping();
		artPackVerification();
		SwingUtilities.invokeAndWait(R02LookTests::prototypeUnchanged);
		SwingUtilities.invokeAndWait(R02LookTests::storedSuppliesNavigation);
		SwingUtilities.invokeAndWait(() -> SidebarOrderTests.run(R02LookTests::that));
		String pack = System.getProperty("raccoon.artPack");
		if (pack != null && Files.isRegularFile(Paths.get(pack))) SwingUtilities.invokeAndWait(() -> withPack(Paths.get(pack)));
		else { skipped += 14; }
		System.out.println("R02LookTests: " + pass + " passed, " + fail + " failed" + (skipped > 0 ? ", " + skipped + " SKIPPED (private art pack absent: -Draccoon.artPack=ZIP)" : ""));
		System.exit(fail == 0 ? 0 : 1);
	}

	/** Visible rail destinations in approved order with their approved icons. */
	static final String[][] APPROVED_RAIL = {
		{"home", "rail-home"}, {"pathfinder", "sprite-3039_0-icon-compass"}, {"outfit", "sprite-778_0-rs2-tab-equipment--v1"},
		{"activity", "rail-activity"}, {"files", "rail-files"}, {"bank", "rail-bank"},
		{"quests", "sprite-835_0-quests-page-icon-blue-quests"}, {"chronicle", "rail-chronicle"},
		{"bounties", "sprite-1096_0-bounty-hunter-target-wealth-1-very-low"}, {"friends", "rail-friends"},
		// PVP-001 (owner, 2026-12-12): PvP joins the rail after Feral Friends with the native player-killer skull.
		{"pvp", "sprite-439_0-player-killer-skull"},
		{"xpstash", "sprite-1196_0-minimap-orb-xp"}};

	private static void mapping() {
		Map<String, String> m = R02RailIcons.byDestination();
		List<String> rail = new ArrayList<>();
		for (RouteId r : RouteId.values()) if (r.inRail()) rail.add(r.id());
		List<String> want = new ArrayList<>();
		for (String[] e : APPROVED_RAIL) want.add(e[0]);
		that("rail: the 12 rail routes in the approved order", rail.equals(want));
		boolean all = true;
		for (String[] e : APPROVED_RAIL) all &= e[1].equals(m.get(e[0]));
		that("rail: every route has the approved master's icon (no monograms, none missing) " + m, all && m.size() == 12);
		that("rail: Capture, Tools and Settings have no rail icon",
			!m.containsKey("capture") && !m.containsKey("tools") && !m.containsKey("settings"));
		that("rail: native sprite ids parse", Arrays.equals(new int[] {3039, 0}, R02RailIcons.sprite("sprite-3039_0-icon-compass"))
			&& R02RailIcons.sprite("rail-home") == null);
		int bundled = 0;
		for (String v : m.values()) if (v.startsWith("rail-")) bundled++;
		that("rail: six bundled, six native (SpriteManager)", bundled == 6);
	}

	private static void artPackVerification() throws IOException {
		Path dir = Files.createTempDirectory("r02-artpack");
		Map<String, byte[]> files = new LinkedHashMap<>();
		files.put("a.txt", "approved".getBytes(StandardCharsets.UTF_8));
		files.put("b/c.txt", "art".getBytes(StandardCharsets.UTF_8));
		Path good = zip(dir.resolve("good.zip"), files, sums(files), null);
		try (ArtPack p = ArtPack.open(good)) { that("pack: a complete, matching pack opens", p.entries() == 2 && "art".equals(p.text("b/c.txt"))); }
		Map<String, byte[]> altered = new LinkedHashMap<>(files);
		altered.put("a.txt", "changed".getBytes(StandardCharsets.UTF_8));
		refused("pack: an altered entry is refused", zip(dir.resolve("altered.zip"), altered, sums(files), null), "altered");
		refused("pack: an unlisted entry is refused", zip(dir.resolve("extra.zip"), files, sums(files), "extra.png"), "not in");
		Map<String, byte[]> less = new LinkedHashMap<>(files);
		less.remove("b/c.txt");
		refused("pack: a missing entry is refused", zip(dir.resolve("missing.zip"), less, sums(files), null), "missing");
		refused("pack: a ZIP without sums is refused", zip(dir.resolve("nosums.zip"), files, null, null), "not an R02 art pack");
	}

	@SuppressWarnings("try") // the pack is opened only to be refused
	private static void refused(String name, Path p, String msg) {
		try (ArtPack x = ArtPack.open(p)) { that(name, false); } catch (IOException e) { that(name + " (" + e.getMessage() + ")", e.getMessage().contains(msg)); }
	}

	private static String sums(Map<String, byte[]> files) {
		StringBuilder b = new StringBuilder();
		files.forEach((k, v) -> b.append(sha(v)).append("  ").append(k).append('\n'));
		return b.toString();
	}

	private static Path zip(Path out, Map<String, byte[]> files, String sums, String extra) throws IOException {
		try (OutputStream o = Files.newOutputStream(out); ZipOutputStream z = new ZipOutputStream(o)) {
			for (Map.Entry<String, byte[]> e : files.entrySet()) { z.putNextEntry(new ZipEntry(e.getKey())); z.write(e.getValue()); z.closeEntry(); }
			if (extra != null) { z.putNextEntry(new ZipEntry(extra)); z.write(1); z.closeEntry(); }
			if (sums != null) { z.putNextEntry(new ZipEntry(ArtPack.SUMS)); z.write(sums.getBytes(StandardCharsets.UTF_8)); z.closeEntry(); }
		}
		return out;
	}

	private static String sha(byte[] b) {
		try {
			StringBuilder sb = new StringBuilder();
			for (byte x : MessageDigest.getInstance("SHA-256").digest(b)) sb.append(String.format("%02x", x));
			return sb.toString();
		} catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	static final AssetProvider NO_ASSETS = new AssetProvider() {
		@Override public BufferedImage art(ArtKey k) { return null; }
		@Override public BufferedImage nativeSprite(NativeSprite s, Runnable r) { return null; }
		@Override public BufferedImage item(int id, int q, Runnable r) { return null; }
		@Override public String provenance() { return "none"; }
	};

	private static R02Composition compose(UiContext ui) {
		FixtureDispatcher fx = new FixtureDispatcher(TestFixtures.registry(), new FixtureClock(Instant.parse("2026-11-26T18:15:00Z")));
		List<RouteRegistration> lanes = new ArrayList<>();
		lanes.add(SettingsPanels.registration(fx));
		R02Composition c = new R02Composition(ui, fx, R02Assets.none(), lanes);
		fx.bind();
		c.start(TestFixtures.demoA(fx.generation(), 1));
		return c;
	}

	/** Without the look nothing changes: the framework's accepted geometry and painting stay exactly as before. */
	private static void prototypeUnchanged() {
		UiContext ui = new UiContext(new DefaultFontSource(), NO_ASSETS);
		R02Composition c = compose(ui);
		RaccoonShell s = c.shell();
		that("prototype: no look, prototype palette and geometry", ui.look() == null && ui.palette() == Palette.THEMED
			&& s.geometrySpec().railWidth == 34 && s.footnote().getPreferredSize().height == 0);
		c.dispose();
	}

	private static void storedSuppliesNavigation() {
		UiContext ui = new UiContext(new DefaultFontSource(), NO_ASSETS);
		R02Composition c = compose(ui);
		try {
			RaccoonShell shell = c.shell();
			String name = "Spoons' Stored Supplies";
			c.navigator().navigate(RouteId.XPSTASH.id());
			NavRail.RailButton button = shell.rail().button(RouteId.XPSTASH.id());
			that("Stored Supplies: selected header name", name.equals(shell.header().title().text()));
			that("Stored Supplies: rail tooltip and accessible name", name.equals(button.getToolTipText())
				&& name.equals(button.getAccessibleContext().getAccessibleName()));
			that("Stored Supplies: destination menu name", Arrays.stream(shell.buildDestinationMenu().getComponents())
				.anyMatch(item -> item instanceof JMenuItem && name.equals(((JMenuItem) item).getText())));
			that("Account Capture is absent from the destination menu", Arrays.stream(shell.buildDestinationMenu().getComponents())
				.noneMatch(item -> item instanceof JMenuItem && RouteId.CAPTURE.label().equals(((JMenuItem) item).getText())));
		} finally {
			c.dispose();
		}
	}

	private static void withPack(Path packFile) {
		try (ArtPack pack = ArtPack.open(packFile)) {
			R02Type type = new R02Type();
			R02Skin skin = pack.skin(type, Runnable::run, n -> null);
			skin.art.preload(skin.art.index().entries().keySet());
			UiContext ui = new UiContext(new R02FontSource(type), NO_ASSETS);
			ui.setLook(new R02Look(skin, R02RailIcons.byDestination()));
			R02Composition c = compose(ui);
			RaccoonShell s = c.shell();
			s.setFootnote("Demo A · Offline", false);
			int w = s.shellWidth();
			s.setSize(w, 900);
			layout(s);
			NavRail rail = s.rail();
			that("look: approved palette", ui.palette() == Palette.R02);
			that("look: shell is the approved 263 px (38 rail + 225 content, overlay bar)", w == 263 && s.geometry().railVisible && s.geometry().railWidth == 38);
			NavRail.RailButton home = rail.button("home");
			that("look: 11 rail buttons of 32x34", rail.buttonCount() == 11 && home.getWidth() == 32 && home.getHeight() == 34
				&& home.getY() == 5 && rail.button("pathfinder").getY() == 42 && rail.button("xpstash").getY() == 375);
			boolean bundledShown = true, nativeFallback = true;
			for (String[] e : APPROVED_RAIL) {
				NavRail.RailButton b = rail.button(e[0]);
				if (e[1].startsWith("rail-")) bundledShown &= b.showsIcon();
				else nativeFallback &= !b.showsIcon(); // no SpriteManager here: monogram until the game cache supplies it
			}
			that("look: the six bundled rail icons are drawn from the approved art", bundledShown);
			that("look: native rail icons wait for SpriteManager (labelled monogram, never blank)", nativeFallback);
			that("look: header 29 px with 26 px Back / Settings", s.header().getHeight() == 29 && s.header().back().getWidth() == 26);
			that("look: footnote 24 px bound to the account source", s.footnote().getHeight() == 24 && "Demo A · Offline".equals(s.footnote().text()) && !s.footnote().live());
			s.setFootnote("Ranger Name · Live", true);
			that("look: footnote shows a live account with the live dot", s.footnote().live() && s.footnote().text().contains("Live"));
			c.navigator().navigate(RouteId.SETTINGS.id());
			layout(s);
			PageHost host = s.currentHost();
			that("look: page content padding 6 px top, 7 px sides; page transparent over the fixed backdrop",
				host.content().getY() == 6 && host.content().getX() == 7 && !host.isOpaque());
			Card card = first(host, Card.class);
			that("look: cards use the approved 1+6 px body inset and timber-headed top", card != null && card.getInsets().left == 7 && card.getInsets().top == 5);
			that("look: a route backdrop exists for every rail route", allBackdrops(skin));
			that("look: art pack images verified and decoded", skin.art.refused().isEmpty() && skin.art.index().entries().size() == 172);
			that("look: rail-home art is the approved master (30x30)", skin.image("rail-home") != null && skin.image("rail-home").getWidth() == 30);
			that("look: the pack has every bundled rail icon", skin.image("rail-files") != null && skin.image("rail-chronicle") != null && skin.image("rail-friends") != null);
			c.dispose();
		} catch (IOException e) {
			that("look: pack opens (" + e.getMessage() + ")", false);
		}
	}

	/** Every frozen R02 route has its backdrop. PvP (PVP-001) is post-R02 with no frozen page: the shell draws Home's. */
	private static boolean allBackdrops(R02Skin skin) {
		for (RouteId r : RouteId.values()) if (r != RouteId.PVP && !skin.backdrops.route(r.id()).isPresent()) return false;
		return true;
	}

	private static <T> T first(Component c, Class<T> type) {
		if (type.isInstance(c)) return type.cast(c);
		if (c instanceof Container) for (Component k : ((Container) c).getComponents()) { T t = first(k, type); if (t != null) return t; }
		return null;
	}

	private static void layout(Component c) {
		c.doLayout();
		if (c instanceof Container) { for (Component k : ((Container) c).getComponents()) layout(k); c.validate(); }
	}
}
