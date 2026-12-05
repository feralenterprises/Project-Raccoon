package com.feralenterprises.raccoon.playtest.r02.panel.bank;

import com.feralenterprises.raccoon.playtest.r02.assembly.R02Composition;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures;
import com.feralenterprises.raccoon.playtest.r02.shared.Lane;
import com.feralenterprises.raccoon.playtest.r02.shared.R02Assets;
import com.feralenterprises.raccoon.playtest.r02.shared.R02RailIcons;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteRegistration;
import com.feralenterprises.raccoon.ui.asset.ArtKey;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.asset.NativeSprite;
import com.feralenterprises.raccoon.ui.component.TextBlock;
import com.feralenterprises.raccoon.ui.r02.R02Look;
import com.feralenterprises.raccoon.ui.r02.R02Skin;
import com.feralenterprises.raccoon.ui.r02.art.ArtCache;
import com.feralenterprises.raccoon.ui.r02.art.ArtIndex;
import com.feralenterprises.raccoon.ui.r02.env.AmbientClock;
import com.feralenterprises.raccoon.ui.r02.env.EnvironmentCatalog;
import com.feralenterprises.raccoon.ui.r02.env.RouteBackdrops;
import com.feralenterprises.raccoon.ui.r02.paint.PaintCache;
import com.feralenterprises.raccoon.ui.r02.paint.ShadowSliceCheck;
import com.feralenterprises.raccoon.ui.r02.type.R02Type;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.AbstractButton;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;

/**
 * Owner P0-02 (issue #10): opening Bank Memory with a real bank froze input. Measured cause (EDT sampling, 2x scale,
 * approved look): ~95% of the EDT time in BoxShadow.render -> Blur.gaussian, re-blurring a mask the full height of the
 * page-tall "Items" card (about 15,000-27,000 px for 800-1,400 items) on every paint; the mask could not stay in the 24 MB
 * shadow cache, so every hover, tooltip, scroll or live reading repainted for 0.5 s (1x) to 2.8 s (2x).
 *
 * <p>Permanent checks: sliced shadows are pixel-identical to full-height ones for every approved style; with a 1,400
 * item live bank at 2x, repeated paints cause no shadow renders and no cache evictions, and stay under a generous
 * time bound (both before/after times are printed); an unchanged bank in a new live reading rebuilds nothing; exact
 * quantities; a second account never shows the first one's rows. No private inputs.
 */
public final class BankPerformanceRegression {
	private static int passed, failed;
	static final int ITEMS = 1400, SCALE = 2;
	private static final int SYNTHETIC_ID_BASE = 40_000;
	/** Generous for shared CI runners; the fix measures ~30-110 ms here, the defect ~2,250-2,850 ms. */
	static final long REPAINT_BOUND_MS = 750;

	static void check(String name, boolean ok) {
		if (ok) passed++; else failed++;
		System.out.println((ok ? "PASS " : "FAIL ") + name);
	}

	public static void main(String[] args) throws Exception {
		List<String> diff = ShadowSliceCheck.differences(225, new int[] {120, 900, 6000}, new double[] {1, 1.25, 1.5, 2, 2.5});
		check("sliced box shadows are pixel-identical to the full-height render (" + ShadowSliceCheck.shadowedStyles()
			+ " approved styles; 1x, 1.25x, 1.5x, 2x, 2.5x; fractional origins; default and bilinear interpolation) " + diff, diff.isEmpty() && ShadowSliceCheck.shadowedStyles() > 0);
		check("a sliced shadow leaves the caller's interpolation hint unchanged", ShadowSliceCheck.hintsKept());
		SwingUtilities.invokeAndWait(BankPerformanceRegression::run);
		System.out.println("BankPerformanceRegression: " + passed + " passed, " + failed + " failed");
		System.exit(failed == 0 ? 0 : 1);
	}

	static R02Look emptyLook() {
		ArtIndex none = ArtIndex.parse("{\"schema\":\"raccoon-art-index/1\",\"entries\":[]}");
		R02Skin skin = new R02Skin(new ArtCache(none, p -> { throw new java.io.IOException("none"); }, Runnable::run, 1, true), new R02Type(),
			EnvironmentCatalog.parse("{\"outfitter_by_boss\":{},\"activity_by_state\":{}}"),
			RouteBackdrops.parse("{\"$schema\":\"raccoon-route-backgrounds/1\",\"routes\":{}}"), new AmbientClock());
		return new R02Look(skin, R02RailIcons.byDestination());
	}

	static Map<Integer, Long> bank(int n, int base) {
		Map<Integer, Long> m = new LinkedHashMap<>();
		for (int i = 0; i < n; i++) m.put(base + i * 3, (long) (i * 7 + 1));
		return m;
	}

	static FixtureSnapshot live(String account, int epoch, int g, long rev, Map<Integer, Long> items, Instant at) {
		return FixtureSnapshot.builder(AccountScope.of(account, epoch)).generation(g).revision(rev)
			.container(new ContainerObservation(com.feralenterprises.raccoon.playtest.r02.fixture.Container.BANK, ContainerState.HISTORICAL, at,
				"Live game client (bank, when last opened)", items)).build();
	}

	static long paint(R02Composition comp) {
		BufferedImage img = new BufferedImage(268 * SCALE, 900 * SCALE, BufferedImage.TYPE_INT_ARGB);
		long t = System.nanoTime();
		Graphics2D g = img.createGraphics();
		g.scale(SCALE, SCALE);
		comp.shell().paint(g);
		g.dispose();
		return (System.nanoTime() - t) / 1_000_000L;
	}

	static long misses() {
		String s = PaintCache.SHARED.stats();
		return Long.parseLong(s.replaceAll(".*misses=(\\d+).*", "$1"));
	}

	static long evictions() { return Long.parseLong(PaintCache.SHARED.stats().replaceAll(".*evictions=(\\d+).*", "$1")); }

	static BankPanel page(Component c) {
		if (c instanceof BankPanel) return (BankPanel) c;
		if (c instanceof java.awt.Container) for (Component k : ((java.awt.Container) c).getComponents()) { BankPanel p = page(k); if (p != null) return p; }
		return null;
	}

	static R02Composition compose(FixtureDispatcher fx) {
		UiContext ui = new UiContext(new DefaultFontSource(), new AssetProvider() {
			public BufferedImage art(ArtKey key) { return null; }
			public BufferedImage nativeSprite(NativeSprite s, Runnable r) { return null; }
			public BufferedImage item(int i, int q, Runnable r) { return null; }
			public String provenance() { return "P0-02 regression"; }
		});
		ui.setLook(emptyLook());
		List<RouteRegistration> pages = new ArrayList<>();
		pages.add(BankPanels.registration(interactionInputs()));
		pages.add(com.feralenterprises.raccoon.playtest.r02.panel.settings.SettingsPanels.registration(fx));
		pages.add(new RouteRegistration(RouteId.HOME, Lane.ADVENTURE.name(), c -> new JLabel("home")));
		return new R02Composition(ui, fx, R02Assets.none(), pages);
	}

	static void layoutAll(java.awt.Container p) {
		p.doLayout();
		for (Component c : p.getComponents()) if (c instanceof java.awt.Container) layoutAll((java.awt.Container) c);
	}

	static long[] repaints(R02Composition comp, int n) {
		long[] t = new long[n];
		for (int i = 0; i < n; i++) t[i] = paint(comp);
		return t;
	}

	static long max(long[] a) { return Arrays.stream(a).max().orElse(0); }

	/** Catalog with every category populated (60 named items), so Materials, Gear and Supplies are real filters. */
	static BankInputs interactionInputs() {
		Map<Integer, BankInputs.CatalogItem> c = new java.util.HashMap<>(RetainedBankRegression.inputs().catalog);
		String[] cats = {"Materials", "Weapons", "Supplies", "Equipment", "Resources", "Other"};
		for (int i = 0; i < 60; i++) c.put(20_000 + i, BankInputs.item(20_000 + i, "Catalog item " + i, cats[i % cats.length], i % 3 == 0 ? null : 100L + i));
		return BankInputs.synthetic(c, RetainedBankRegression.inputs().states);
	}

	/** EDT time of one action: the handler, then layout and a full 2x paint (what Swing does before the next input). */
	static long act(R02Composition comp, Runnable action) {
		long t = System.nanoTime();
		action.run();
		layoutAll(comp.shell());
		paint(comp);
		return (System.nanoTime() - t) / 1_000_000L;
	}

	static void click(R02Composition comp, String name) { ((AbstractButton) BankPanel.find(comp.shell(), name)).doClick(0); }

	/** Generous for shared CI runners (local: ~20-60 ms); a freeze is seconds. */
	static final long ACTION_BOUND_MS = 600;

	/**
	 * Owner P0-02 round 2 (native: Materials, Gear, Gear again and Settings froze input): representative interactions on
	 * the populated live bank, each timed end to end on the EDT; returning to an already built view reuses it.
	 */
	static void interactions(R02Composition comp, FixtureDispatcher fx, int g, Map<Integer, Long> a, Instant at) {
		comp.navigator().navigate("bank");
		layoutAll(comp.shell());
		paint(comp);
		BankPanel p = page(comp.shell());
		String uncategorized = "bank-item-" + SYNTHETIC_ID_BASE;
		String itemId = Integer.toString(SYNTHETIC_ID_BASE);
		String[] filters = {"bank-category-materials", "bank-category-gear", "bank-category-supplies", "bank-category-other", "bank-clear"};
		TextBlock resultCount = (TextBlock) BankPanel.find(comp.shell(), "bank-result-count");
		String fullBankCount = a.size() + " item types";
		check("the initial bank has no All button or selected category and includes every item type",
			BankPanel.find(comp.shell(), "bank-category-all") == null && resultCount.text().equals(fullBankCount)
				&& Arrays.stream(filters).limit(filters.length - 1)
					.noneMatch(name -> ((AbstractButton) BankPanel.find(comp.shell(), name)).isSelected()));
		List<Long> cold = new ArrayList<>(), warm = new ArrayList<>();
		int builds0 = p.viewBuilds;
		for (String filter : filters) cold.add(act(comp, () -> click(comp, filter)));
		int builds1 = p.viewBuilds, reuses1 = p.viewReuses;
		long m0 = misses();
		for (int round = 0; round < 5; round++) for (String filter : filters) warm.add(act(comp, () -> click(comp, filter)));
		long warmMisses = misses() - m0;
		System.out.println("Category switching, " + ITEMS + " live items, 2x: cold " + cold + " ms; warm " + warm + " ms; views built " + (builds1 - builds0)
			+ ", reused " + (p.viewReuses - reuses1) + "; paint-cache misses while warm " + warmMisses);
		check("repeated category switching and clearing on an unchanged bank builds each view once (" + (p.viewBuilds - builds0) + " builds, "
			+ (p.viewReuses - reuses1) + " reuses)", p.viewBuilds - builds0 <= filters.length && p.viewReuses - reuses1 == 5 * filters.length);
		check("each category view really filters (Gear and Materials hold only their catalog items)", p.model().rows("Gear", "", BankModel.Sort.ID).size() == 20
			&& p.model().rows("Materials", "", BankModel.Sort.ID).size() == 20 && p.model().rows("All", "", BankModel.Sort.ID).size() == a.size());
		check("warm category switches render no chrome or shadow again (paint-cache misses " + warmMisses + ")", warmMisses == 0);
		check("every category switch stays under " + ACTION_BOUND_MS + " ms end to end (cold max " + cold.stream().mapToLong(x -> x).max().getAsLong()
			+ ", warm max " + warm.stream().mapToLong(x -> x).max().getAsLong() + ")", cold.stream().allMatch(x -> x < ACTION_BOUND_MS) && warm.stream().allMatch(x -> x < ACTION_BOUND_MS));

		Map<String, Long> other = new LinkedHashMap<>();
		com.feralenterprises.raccoon.ui.component.SearchField search = (com.feralenterprises.raccoon.ui.component.SearchField) BankPanel.find(comp.shell(), "bank-search");
		click(comp, "bank-category-gear");
		search.setText(itemId);
		check("an active Gear filter excludes an uncategorized item",
			BankPanel.find(comp.shell(), uncategorized) == null);
		click(comp, "bank-clear");
		check("Clear removes the category and query and restores the full bank",
			search.getText().isEmpty() && !((AbstractButton) BankPanel.find(comp.shell(), "bank-category-gear")).isSelected()
				&& resultCount.text().equals(fullBankCount));
		search.setText("item " + itemId);
		check("full-bank search finds the uncategorized item by name",
			BankPanel.find(comp.shell(), uncategorized) != null && BankPanel.find(comp.shell(), "bank-item-20000") == null);
		search.setText(itemId);
		check("full-bank search finds the uncategorized item by exact ID",
			BankPanel.find(comp.shell(), uncategorized) != null && BankPanel.find(comp.shell(), "bank-item-20000") == null);

		other.put("search 'catalog'", act(comp, () -> search.setText("catalog")));
		other.put("search by id", act(comp, () -> search.setText("20003")));
		other.put("clear search", act(comp, () -> search.setText("")));
		BankPanel bp = p;
		other.put("list mode", act(comp, () -> bp.selectModeForTest(false)));
		other.put("grid mode", act(comp, () -> bp.selectModeForTest(true)));
		for (BankModel.Sort s : BankModel.Sort.values()) other.put("sort " + s, act(comp, () -> bp.selectSortForTest(s)));
		other.put("locate item by ID", act(comp, () -> search.setText("20002")));
		other.put("select an item", act(comp, () -> BankPanel.find(comp.shell(), "bank-item-20002").getMouseListeners()[0]
			.mouseClicked(new java.awt.event.MouseEvent(BankPanel.find(comp.shell(), "bank-item-20002"), java.awt.event.MouseEvent.MOUSE_CLICKED, 0, 0, 5, 5, 1, false))));
		other.put("clear item search", act(comp, () -> search.setText("")));
		javax.swing.JViewport vp = (javax.swing.JViewport) javax.swing.SwingUtilities.getAncestorOfClass(javax.swing.JViewport.class, p);
		for (int y : new int[] {2000, 8000, 16000, 0}) other.put("scroll to " + y, act(comp, () -> { if (vp != null) vp.setViewPosition(new java.awt.Point(0, y)); }));
		JComponentHover.hoverAll(p, 40);
		other.put("hover 40 tiles", act(comp, () -> JComponentHover.hoverAll(bp, 40)));
		Map<Integer, Long> changed = new LinkedHashMap<>(a);
		changed.put(20_001, 77L);
		int b0 = p.viewBuilds;
		other.put("live bank update", act(comp, () -> fx.publish(live("live-aaaaaaaaaaaa", 1, g, 100, changed, at.plusSeconds(600)))));
		check("a changed bank invalidates the built views and rebuilds only the one shown (" + (p.viewBuilds - b0) + ")", p.viewBuilds - b0 == 1
			&& p.model().items.stream().filter(r -> r.id == 20_001).findFirst().get().quantity == 77L);
		other.put("Settings", act(comp, () -> comp.navigator().navigate("settings")));
		other.put("back to Bank", act(comp, () -> comp.navigator().navigate("bank")));
		long nm = misses();
		other.put("Settings again", act(comp, () -> comp.navigator().navigate("settings")));
		other.put("Bank again", act(comp, () -> comp.navigator().navigate("bank")));
		long navMisses = misses() - nm;
		System.out.println("Interactions, " + ITEMS + " live items, 2x (ms): " + other);
		check("search, sort, grid/list, selection, scrolling, hovering, a live update and Settings navigation each stay under " + ACTION_BOUND_MS + " ms (max "
			+ other.values().stream().mapToLong(x -> x).max().getAsLong() + ")", other.values().stream().allMatch(x -> x < ACTION_BOUND_MS));
		check("returning to Settings and Bank renders no chrome again (paint-cache misses " + navMisses + ")", navMisses == 0);
	}

	/** Hover: the mouse entering and moving over tiles (tooltip registration, focus ring repaint). */
	static final class JComponentHover {
		static void hoverAll(BankPanel p, int n) {
			int i = 0;
			for (java.awt.Component c : components(p)) {
				if (c.getName() == null || !c.getName().startsWith("bank-item-") || i++ >= n) continue;
				for (java.awt.event.MouseMotionListener l : c.getMouseMotionListeners())
					l.mouseMoved(new java.awt.event.MouseEvent(c, java.awt.event.MouseEvent.MOUSE_MOVED, 0, 0, 4, 4, 0, false));
				for (java.awt.event.MouseListener l : c.getMouseListeners())
					l.mouseEntered(new java.awt.event.MouseEvent(c, java.awt.event.MouseEvent.MOUSE_ENTERED, 0, 0, 4, 4, 0, false));
				c.repaint();
			}
		}
		static List<java.awt.Component> components(java.awt.Container root) {
			List<java.awt.Component> out = new ArrayList<>();
			for (java.awt.Component c : root.getComponents()) { out.add(c); if (c instanceof java.awt.Container) out.addAll(components((java.awt.Container) c)); }
			return out;
		}
	}

	static void run() {
		Instant at = Instant.parse("2026-11-28T23:00:00Z");
		Map<Integer, Long> a = bank(ITEMS, SYNTHETIC_ID_BASE);
		// The defect, for the record: the same page with full-height shadows.
		ShadowSliceCheck.slicing(false);
		PaintCache.SHARED.clear();
		FixtureDispatcher fx0 = new FixtureDispatcher(TestFixtures.registry(), TestFixtures.clock());
		R02Composition before = compose(fx0);
		int g0 = fx0.bind();
		before.start(live("live-aaaaaaaaaaaa", 1, g0, 1, a, at));
		before.shell().setSize(268, 900);
		before.navigator().navigate("bank");
		layoutAll(before.shell());
		paint(before);
		long[] slow = repaints(before, 2);
		before.dispose();
		ShadowSliceCheck.slicing(true);

		PaintCache.SHARED.clear();
		FixtureDispatcher fx = new FixtureDispatcher(TestFixtures.registry(), TestFixtures.clock());
		R02Composition comp = compose(fx);
		int g = fx.bind();
		comp.start(live("live-aaaaaaaaaaaa", 1, g, 1, a, at));
		comp.shell().setSize(268, 900);
		comp.navigator().navigate("bank");
		layoutAll(comp.shell());
		long first = paint(comp);
		long m0 = misses(), e0 = evictions();
		long[] warm = repaints(comp, 5);
		System.out.println("Bank Memory, " + ITEMS + " live items, " + SCALE + "x: repaint before the fix " + Arrays.toString(slow) + " ms; after: first "
			+ first + " ms, repaints " + Arrays.toString(warm) + " ms; " + PaintCache.SHARED.stats());
		check("repaints of a " + ITEMS + "-item bank render no shadow or chrome again (cache misses " + (misses() - m0) + ")", misses() == m0);
		check("repaints evict nothing from the shadow cache (" + (evictions() - e0) + ")", evictions() == e0);
		check("the shadow cache stays small with a page-tall card (" + PaintCache.SHARED.bytes() + " bytes < 8 MB)", PaintCache.SHARED.bytes() < (8L << 20));
		check("the page really painted the tall card (shadow and chrome cached: " + PaintCache.SHARED.entries() + " entries)", PaintCache.SHARED.entries() > 5 && first > 0);
		check("the defect is measurable here: full-height shadows repaint at least 3x slower (" + max(slow) + " vs " + max(warm) + " ms)", max(slow) >= 3 * Math.max(1, max(warm)));
		check("each repaint stays under " + REPAINT_BOUND_MS + " ms (max " + max(warm) + " ms; before the fix " + max(slow) + " ms)", max(warm) < REPAINT_BOUND_MS);

		BankPanel p = page(comp.shell());
		check("Bank Memory mounted with every exact item and quantity", p != null && p.model().items.size() == ITEMS
			&& p.model().items.stream().allMatch(r -> a.get(r.id) != null && a.get(r.id) == r.quantity));
		int rebuilds = p.rowRebuilds;
		long t = System.nanoTime();
		for (int r = 2; r <= 6; r++) fx.publish(live("live-aaaaaaaaaaaa", 1, g, r, a, at));
		long publishMs = (System.nanoTime() - t) / 1_000_000L;
		check("five live readings with an unchanged bank rebuild nothing (" + publishMs + " ms total)", p.rowRebuilds == rebuilds && p.rebuildsSkipped == 5);
		Map<Integer, Long> changed = new LinkedHashMap<>(a);
		changed.put(SYNTHETIC_ID_BASE, 999_999L);
		fx.publish(live("live-aaaaaaaaaaaa", 1, g, 7, changed, at.plusSeconds(60)));
		check("a changed bank rebuilds once, with the new exact quantity", p.rowRebuilds == rebuilds + 1
			&& p.model().items.stream().filter(r -> r.id == SYNTHETIC_ID_BASE).findFirst().get().quantity == 999_999L);

		Map<Integer, Long> withCatalog = new LinkedHashMap<>(a);
		for (int i = 0; i < 60; i++) withCatalog.put(20_000 + i, (long) (i + 2));
		for (Integer k : new ArrayList<>(withCatalog.keySet())) if (withCatalog.size() > ITEMS && k > SYNTHETIC_ID_BASE) withCatalog.remove(k);
		fx.publish(live("live-aaaaaaaaaaaa", 1, g, 50, withCatalog, at.plusSeconds(90)));
		interactions(comp, fx, g, withCatalog, at);

		Map<Integer, Long> b = bank(3, 50_000);
		int g2 = fx.bind();
		fx.publish(live("live-bbbbbbbbbbbb", 2, g2, 1, b, at.plusSeconds(120)));
		comp.navigator().navigate("bank");
		layoutAll(comp.shell());
		BankPanel q = page(comp.shell());
		check("another account never shows the first account's rows", q != null && q.model().items.size() == 3
			&& q.model().items.stream().allMatch(r -> b.containsKey(r.id)));
		comp.dispose();
	}
}
