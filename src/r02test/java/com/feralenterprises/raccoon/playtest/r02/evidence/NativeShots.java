package com.feralenterprises.raccoon.playtest.r02.evidence;

import com.feralenterprises.raccoon.playtest.r02.assembly.R02Composition;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureClock;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures;
import com.feralenterprises.raccoon.playtest.r02.shared.R02Assets;
import com.feralenterprises.raccoon.playtest.r02.shared.R02RailIcons;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteRegistration;
import com.feralenterprises.raccoon.ui.r02.R02Look;
import com.feralenterprises.raccoon.ui.r02.R02Skin;
import com.feralenterprises.raccoon.ui.r02.art.ArtPack;
import com.feralenterprises.raccoon.ui.r02.type.R02FontSource;
import com.feralenterprises.raccoon.ui.r02.type.R02Type;
import com.feralenterprises.raccoon.ui.shell.RaccoonShell;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

/**
 * DEV-ONLY evidence: renders the assembled R02 shell, every destination, at the approved 263 x 900 (and 2x) with the
 * private art pack, for side-by-side review against the approved screenshots. Native game sprites (normally from
 * RuneLite's SpriteManager / ItemManager) come from a local folder of the approved masters as a stand-in, so a
 * screenshot from this tool is never evidence of the native sprite path. Lanes are supplied by the caller
 * ({@link #render}); with none, routes show the framework placeholder.
 *
 * <p>usage: NativeShots ART_PACK.zip OUT_DIR [NATIVE_STANDIN_DIR]
 */
public final class NativeShots {
	public static void main(String[] args) throws Exception {
		Path pack = Paths.get(args[0]), out = Paths.get(args[1]);
		Path standin = args.length > 2 ? Paths.get(args[2]) : null;
		render(pack, out, standin, new ArrayList<>(), 2);
		System.exit(0);
	}

	public static void render(Path packFile, Path out, Path standin, List<RouteRegistration> lanes, int scale) throws Exception {
		Files.createDirectories(out);
		Map<String, BufferedImage> natives = new HashMap<>();
		if (standin != null) for (File f : standin.toFile().listFiles()) if (f.getName().endsWith(".png")) natives.put(f.getName().replace(".png", ""), ImageIO.read(f));
		ArtPack pack = ArtPack.open(packFile);
		R02Type type = new R02Type();
		R02Skin skin = pack.skin(type, Runnable::run, natives::get);
		skin.art.preload(skin.art.index().entries().keySet());
		SwingUtilities.invokeAndWait(() -> {
			try {
				UiContext ui = new UiContext(new R02FontSource(type), new com.feralenterprises.raccoon.ui.asset.AssetProvider() {
					@Override public BufferedImage art(com.feralenterprises.raccoon.ui.asset.ArtKey k) { return null; }
					@Override public BufferedImage nativeSprite(com.feralenterprises.raccoon.ui.asset.NativeSprite s, Runnable r) { return null; }
					@Override public BufferedImage item(int id, int q, Runnable r) { return null; }
					@Override public String provenance() { return "dev evidence"; }
				});
				ui.setLook(new R02Look(skin, R02RailIcons.byDestination()));
				FixtureDispatcher fx = new FixtureDispatcher(TestFixtures.registry(), new FixtureClock(Instant.parse("2026-11-26T18:15:00Z")));
				List<RouteRegistration> all = new ArrayList<>(lanes);
				if (all.stream().noneMatch(l -> l.route() == RouteId.SETTINGS)) all.add(com.feralenterprises.raccoon.playtest.r02.panel.settings.SettingsPanels.registration(fx));
				R02Composition c = new R02Composition(ui, fx, R02Assets.none(), all);
				fx.bind();
				c.start(TestFixtures.demoA(fx.generation(), 1));
				RaccoonShell shell = c.shell();
				shell.setFootnote("Demo A · Offline", false);
				int w = shell.shellWidth(), h = 900;
				System.out.println("shell width " + w + " rail " + shell.geometry());
				shell.setSize(w, h);
				for (RouteId r : RouteId.values()) {
					c.navigator().navigate(r.id());
					layout(shell);
					BufferedImage img = new BufferedImage(w * scale, h * scale, BufferedImage.TYPE_INT_RGB);
					Graphics2D g = img.createGraphics();
					g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
					g.scale(scale, scale);
					shell.printAll(g);
					g.dispose();
					ImageIO.write(img, "png", out.resolve(r.id() + ".png").toFile());
				}
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		});
	}

	private static void layout(java.awt.Component c) {
		c.doLayout();
		if (c instanceof java.awt.Container) for (java.awt.Component k : ((java.awt.Container) c).getComponents()) layout(k);
		if (c instanceof java.awt.Container) c.validate();
	}
}
