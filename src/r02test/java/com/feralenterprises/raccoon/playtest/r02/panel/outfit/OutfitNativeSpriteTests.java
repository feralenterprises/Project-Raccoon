package com.feralenterprises.raccoon.playtest.r02.panel.outfit;

import com.feralenterprises.raccoon.playtest.r02.shared.R02Assets;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.asset.ArtKey;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * NATIVE-AUDIT-001 F-02, CI-runnable (no package): the Outfitter's slot sprites must come from the live host's
 * game-cache item images before the frozen archive. Native evidence (run-20261201-232409, 8a14db6): owned items 4151,
 * 26770, 29039, 29280, 868, 31081, 173, 3024, 4162 and 11936 were drawn as raw numbers because the Outfitter asked only
 * the frozen package, which has no sprite for them, while Bank Memory showed the same items with RuneLite's sprites.
 */
public final class OutfitNativeSpriteTests {
	private static int checks;

	public static void main(String[] args) {
		BufferedImage nativeImage = new BufferedImage(36, 32, BufferedImage.TYPE_INT_ARGB);
		BufferedImage frozenImage = new BufferedImage(36, 32, BufferedImage.TYPE_INT_ARGB);
		Set<Integer> loaded = new HashSet<>();
		List<Runnable> waiting = new ArrayList<>();
		AssetProvider live = new AssetProvider() {
			@Override public BufferedImage art(ArtKey key) { return null; }
			@Override public String provenance() { return "test game cache"; }
			@Override public BufferedImage nativeSprite(com.feralenterprises.raccoon.ui.asset.NativeSprite s, Runnable onLoaded) { return null; }
			@Override public BufferedImage item(int itemId, int quantity, Runnable onLoaded) {
				if (loaded.contains(itemId)) return nativeImage;
				if (onLoaded != null) waiting.add(onLoaded);
				return null; // RuneLite fills the image in later
			}
		};
		R02Assets frozen = new R02Assets() {
			@Override public BufferedImage art(String artId) { return null; }
			@Override public BufferedImage item(int itemId) { return itemId == 9185 ? frozenImage : null; }
			@Override public BufferedImage skillIcon(String skill) { return null; }
			@Override public BufferedImage portrait(String encounterKey) { return null; }
		};
		int[] repaints = {0};
		Runnable repaint = () -> repaints[0]++;

		for (int id : new int[] {4151, 26770, 29039, 29280, 11936}) {
			check(id + " unresolved before the game cache loads (label, not a guess)", OutfitPanel.itemSprite(live, frozen, null, id, repaint) == null);
		}
		check("each pending load registers the page's repaint", waiting.size() == 5);
		loaded.add(4151); loaded.add(26770); loaded.add(29039); loaded.add(29280); loaded.add(11936);
		waiting.forEach(Runnable::run);
		check("a load completion repaints", repaints[0] == 5);
		for (int id : new int[] {4151, 26770, 29039, 29280, 11936}) {
			check(id + " uses the game-cache sprite once loaded", OutfitPanel.itemSprite(live, frozen, null, id, repaint) == nativeImage);
		}
		check("the frozen sprite remains the fallback", OutfitPanel.itemSprite(live, frozen, null, 9185, repaint) == frozenImage);
		check("no live host (review launch): frozen only", OutfitPanel.itemSprite(null, frozen, null, 9185, null) == frozenImage);
		check("no live host and no frozen sprite: unresolved", OutfitPanel.itemSprite(null, frozen, null, 4151, null) == null);
		check("an empty or invalid id never asks for an image", OutfitPanel.itemSprite(live, frozen, null, 0, repaint) == null);
		asyncPaint();
		names();
		System.out.println("OutfitNativeSpriteTests: " + checks + " passed, 0 failed");
	}

	/** Centre pixel of {@code c} painted at w x h. */
	private static int paintCentre(javax.swing.JComponent c, int w, int h) {
		c.setSize(w, h);
		BufferedImage canvas = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		java.awt.Graphics2D g = canvas.createGraphics();
		c.paint(g);
		g.dispose();
		return canvas.getRGB(w / 2, h / 2);
	}

	private static BufferedImage solid(int argb) {
		BufferedImage i = new BufferedImage(36, 32, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 32; y++) for (int x = 0; x < 36; x++) i.setRGB(x, y, argb);
		return i;
	}

	/**
	 * NATIVE-AUDIT-002 (Solis review): RuneLite returns an item image at once and fills its pixels later. A mounted
	 * picture must show the filled pixels on its next paint, without being rebuilt, and must move from the frozen
	 * fallback to the game-cache image when that loads. Round 1 scaled the first (blank) frame once and kept it.
	 */
	private static void asyncPaint() {
		AssetProvider nothing = new AssetProvider() {
			@Override public BufferedImage art(ArtKey key) { return null; }
			@Override public String provenance() { return "test"; }
			@Override public BufferedImage nativeSprite(com.feralenterprises.raccoon.ui.asset.NativeSprite s, Runnable r) { return null; }
			@Override public BufferedImage item(int itemId, int quantity, Runnable onLoaded) { return null; }
		};
		com.feralenterprises.raccoon.ui.theme.UiContext ui = new com.feralenterprises.raccoon.ui.theme.UiContext(
			new com.feralenterprises.raccoon.ui.theme.DefaultFontSource(), nothing);
		BufferedImage async = new BufferedImage(36, 32, BufferedImage.TYPE_INT_ARGB); // blank, as RuneLite returns it
		javax.swing.JComponent pic = CombatUi.livePicture(ui, () -> async, "Abyssal whip", 34, 30);
		check("async: blank before the image loads", (paintCentre(pic, 34, 30) >>> 24) == 0);
		for (int y = 0; y < 32; y++) for (int x = 0; x < 36; x++) async.setRGB(x, y, 0xffcc0000); // RuneLite fills it in
		check("async: the same mounted picture shows the loaded pixels on its next paint", paintCentre(pic, 34, 30) == 0xffcc0000);

		BufferedImage frozen = solid(0xff0000cc), nat = solid(0xff00cc00);
		boolean[] loaded = {false};
		AssetProvider live = new AssetProvider() {
			@Override public BufferedImage art(ArtKey key) { return null; }
			@Override public String provenance() { return "test"; }
			@Override public BufferedImage nativeSprite(com.feralenterprises.raccoon.ui.asset.NativeSprite s, Runnable r) { return null; }
			@Override public BufferedImage item(int itemId, int quantity, Runnable onLoaded) { return loaded[0] ? nat : null; }
		};
		R02Assets frozenSet = new R02Assets() {
			@Override public BufferedImage art(String artId) { return null; }
			@Override public BufferedImage item(int itemId) { return frozen; }
			@Override public BufferedImage skillIcon(String skill) { return null; }
			@Override public BufferedImage portrait(String encounterKey) { return null; }
		};
		javax.swing.JComponent swap = CombatUi.livePicture(ui, () -> OutfitPanel.itemSprite(live, frozenSet, null, 4151, null), "Abyssal whip", 34, 30);
		check("swap: the frozen fallback first", paintCentre(swap, 34, 30) == 0xff0000cc);
		loaded[0] = true;
		check("swap: the game-cache image replaces it on the next paint, no rebuild", paintCentre(swap, 34, 30) == 0xff00cc00);
		javax.swing.JComponent none = CombatUi.livePicture(ui, () -> null, "Item 1", 17, 17);
		check("no image at all: an accessible name remains", "Item 1".equals(none.getAccessibleContext().getAccessibleName()));
	}

	/** NATIVE-AUDIT-002 F-06: the live game-cache name for this account, else the registry name; never "Item <id>" when known. */
	private static void names() {
		com.feralenterprises.raccoon.playtest.r02.fixture.Registry reg = new com.feralenterprises.raccoon.playtest.r02.fixture.Registry(
			java.util.List.of(), java.util.List.of());
		com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot live = com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot
			.builder(com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope.of("live-abc", 1)).generation(1).revision(1)
			.observedItem(29280, new com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem("Live body name", "Gear", null)).build();
		boolean isLive = live.scope().live();
		check("names: a live account's observed name replaces 'Item <id>' (live=" + isLive + ")",
			!isLive || "Live body name".equals(OutfitPanel.itemName(live, reg, 29280)));
		check("names: an unobserved item keeps the registry text", "Item 4151".equals(OutfitPanel.itemName(live, reg, 4151)));
		com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot demo = com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot
			.builder(com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope.of("A", 1)).generation(1).revision(1)
			.observedItem(29280, new com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem("Demo", "Gear", null)).build();
		check("names: a non-live (demo) scope never uses observed names", demo.scope().live() || "Item 29280".equals(OutfitPanel.itemName(demo, reg, 29280)));
		check("names: the live scope is recognised", isLive);
	}

	private static void check(String what, boolean ok) {
		if (!ok) throw new AssertionError("FAILED: " + what);
		checks++;
	}
}
