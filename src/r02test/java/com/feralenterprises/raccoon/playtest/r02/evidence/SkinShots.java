package com.feralenterprises.raccoon.playtest.r02.evidence;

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
import com.feralenterprises.raccoon.ui.r02.art.ArtSource;
import com.feralenterprises.raccoon.ui.r02.art.BuiltInArt;
import com.feralenterprises.raccoon.ui.r02.skin.SkinRegistry;
import com.feralenterprises.raccoon.ui.r02.skin.SkinRuntime;
import com.feralenterprises.raccoon.ui.r02.type.R02Type;
import com.feralenterprises.raccoon.ui.shell.RaccoonShell;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

/**
 * DEV-ONLY evidence: the real playtest session (frozen package, every lane, simulated Demo A), rendered for every
 * destination in every built-in skin at the native panel size, switching skins in place (no rebuild). Native game
 * art (normally RuneLite's SpriteManager / ItemManager) comes from local stand-in folders, so these screenshots are not
 * evidence of the native sprite path.
 *
 * <p>usage: SkinShots REVIEW_DIR LANE_INPUTS_ZIP OUT_DIR SCALE [STANDIN_DIR [ITEMS_DIR [SPRITES_DIR [PENDING_ART_DIR]]]]
 * <br>PENDING_ART_DIR: approved masters for art still pending provenance (omit to render an ordinary install).
 */
public final class SkinShots {
	public static void main(String[] a) throws Exception {
		// "-" "-": a normal install (no private ZIPs: built-in reference catalogs, no demo data)
		Path review = a[0].equals("-") ? null : Paths.get(a[0]), lanesZip = a[1].equals("-") ? null : Paths.get(a[1]), out = Paths.get(a[2]);
		int scale = Integer.parseInt(a[3]);
		Path standin = a.length > 4 ? Paths.get(a[4]) : null, items = a.length > 5 ? Paths.get(a[5]) : null;
		Path sprites = a.length > 6 ? Paths.get(a[6]) : null, pending = a.length > 7 ? Paths.get(a[7]) : null;
		Files.createDirectories(out);
		Natives natives = new Natives(standin, items, sprites);
		PlaytestSession.Package pkg = review == null ? PlaytestSession.Package.builtIn() : PlaytestSession.Package.load(review);
		FixtureDispatcher fx = PlaytestSession.newDispatcher(pkg);
		List<RouteRegistration> lanes = LaneDiscovery.load(HostLifecycle.class.getClassLoader(), lanesZip, pkg.root, fx);
		R02Skin skin = BuiltInArt.skin(new R02Type(), Runnable::run, natives::byName, pending == null ? null : i -> ArtSource.directory(pending));
		SkinRuntime.setArtSource(skin::image);
		skin.art.preload(skin.art.index().entries().keySet());
		R02Look look = new R02Look(skin, R02RailIcons.byDestination());
		SkinRegistry reg = SkinRegistry.load(SkinShots.class, null);
		if (!reg.refused().isEmpty()) throw new IllegalStateException("built-in skins refused: " + reg.refused());
		SwingUtilities.invokeAndWait(() -> {
			try {
				PlaytestSession s = new PlaytestSession(pkg, fx, new DefaultFontSource(), natives, lanes, RunRecord.memory(), look);
				s.ui().setSkins(reg, id -> { });
				s.start(ClientPhase.OPEN);
				RaccoonShell shell = s.shell();
				shell.setFootnote(review == null ? "Not signed in" : "Demo A · Offline", false);
				int w = shell.shellWidth(), h = 900;
				shell.setSize(w, h);
				System.out.println("shell " + w + "x" + h + " lanes=" + lanes.size());
				for (com.feralenterprises.raccoon.ui.r02.skin.SkinPack p : reg.skins()) {
					s.ui().selectSkin(p.id);
					for (RouteId r : RouteId.values()) {
						s.composition().navigator().navigate(r.id());
						layout(shell);
						ImageIO.write(render(shell, w, h, scale), "png", out.resolve(p.id + "-" + r.id() + ".png").toFile());
					}
				}
				s.ui().selectSkin("classic-burrow");
			} catch (IOException e) {
				throw new RuntimeException(e);
			}
		});
		System.out.println("natives requested=" + natives.requested.size() + " missing=" + natives.missing.size());
		System.exit(0);
	}

	static BufferedImage render(RaccoonShell shell, int w, int h, int scale) {
		BufferedImage img = new BufferedImage(w * scale, h * scale, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.scale(scale, scale);
		shell.printAll(g);
		g.dispose();
		return img;
	}

	static void layout(Component c) {
		c.doLayout();
		if (c instanceof Container) for (Component k : ((Container) c).getComponents()) layout(k);
		if (c instanceof Container) c.validate();
	}

	/** Stand-ins for RuneLite's SpriteManager and ItemManager (local copies of cache images). */
	static final class Natives implements AssetProvider {
		final Map<String, BufferedImage> cache = new ConcurrentHashMap<>();
		final Map<String, Boolean> requested = new ConcurrentHashMap<>(), missing = new ConcurrentHashMap<>();
		final Path standin, items, sprites;

		Natives(Path standin, Path items, Path sprites) { this.standin = standin; this.items = items; this.sprites = sprites; }

		BufferedImage byName(String name) {
			if (name == null) return null;
			requested.put(name, true);
			int[] sp = R02RailIcons.sprite(name);
			BufferedImage b = null;
			if (sp != null) b = load(sprites, sp[0] + "_" + sp[1]);
			else if (name.startsWith("item-")) {
				int dash = name.indexOf('-', 5);
				try { b = item(Integer.parseInt(dash < 0 ? name.substring(5) : name.substring(5, dash)), 1, null); } catch (NumberFormatException e) { b = null; }
			}
			if (b == null) b = load(standin, name);
			if (b == null) missing.put(name, true);
			return b;
		}

		BufferedImage load(Path dir, String base) {
			if (dir == null) return null;
			return cache.computeIfAbsent(dir + "/" + base, k -> {
				File f = dir.resolve(base + ".png").toFile();
				try { return f.isFile() ? ImageIO.read(f) : null; } catch (IOException e) { return null; }
			});
		}

		@Override public BufferedImage art(ArtKey key) { return null; }
		@Override public BufferedImage nativeSprite(NativeSprite s, Runnable r) { return s.resolved() ? load(sprites, s.spriteId() + "_" + s.file()) : null; }
		@Override public BufferedImage item(int id, int q, Runnable r) {
			BufferedImage b = load(items, String.valueOf(id));
			if (b == null && standin != null) {
				File[] f = standin.toFile().listFiles((d, n) -> n.startsWith("item-" + id + "-"));
				if (f != null && f.length > 0) b = load(standin, f[0].getName().replace(".png", ""));
			}
			return b;
		}
		@Override public String provenance() { return "DEV stand-in for SpriteManager/ItemManager"; }

		Function<String, BufferedImage> names() { return this::byName; }
	}
}
