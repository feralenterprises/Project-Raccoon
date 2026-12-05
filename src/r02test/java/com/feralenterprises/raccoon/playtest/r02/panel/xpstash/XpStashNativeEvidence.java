package com.feralenterprises.raccoon.playtest.r02.panel.xpstash;

import com.feralenterprises.raccoon.playtest.r02.assembly.FrozenPackageAssets;
import com.feralenterprises.raccoon.playtest.r02.assembly.R02Composition;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.SkillObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures;
import com.feralenterprises.raccoon.playtest.r02.panel.bank.LaneInputs;
import com.feralenterprises.raccoon.playtest.r02.shared.Lane;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteRegistration;
import com.feralenterprises.raccoon.ui.asset.ArtKey;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.asset.NativeSprite;
import com.feralenterprises.raccoon.ui.component.RDropdown;
import com.feralenterprises.raccoon.ui.component.SegmentedSelector;
import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import com.feralenterprises.raccoon.ui.theme.TextScale;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;

/**
 * PAR-11 rendering evidence (owner-run, private inputs; not part of {@code check}): the real composition and the real
 * Spoons' Stored Supplies page over a synthetic account (labelled evidence fixture, never the owner's account). Crafting
 * with gold bars shared between gold and gem jewellery, the Options tab with potion storage, at 225/263/280 px and every
 * text scale, audited for clipping and overflow. Args: Lane Inputs ZIP, extracted {@code Project-Raccoon-R02/}, output.
 */
public final class XpStashNativeEvidence {
	static final Instant T0 = TestFixtures.T0;
	private static final int[] WIDTHS = {225, 263, 280};

	public static void main(String[] args) throws Exception {
		XpData data = XpData.load(LaneInputs.open(Paths.get(args[0])));
		FrozenPackageAssets assets = new FrozenPackageAssets(Paths.get(args[1]));
		Path out = Paths.get(args[2]);
		Files.createDirectories(out);
		List<String> report = new ArrayList<>();
		int[] failures = {0};
		SwingUtilities.invokeAndWait(() -> {
			try { run(data, assets, out, report, failures); } catch (Exception e) { throw new RuntimeException(e); }
		});
		Files.write(out.resolve("report.txt"), report);
		report.forEach(System.out::println);
		if (failures[0] > 0) System.exit(1);
	}

	static FixtureSnapshot account(int gen, long rev) {
		Map<Integer, Long> bank = new LinkedHashMap<>();
		bank.put(1607, 40L);   // sapphire
		bank.put(2357, 100L);  // gold bar
		bank.put(1737, 10L);   // wool
		bank.put(1673, 10L);   // gold amulet (u)
		return FixtureSnapshot.builder(AccountScope.of("A", 1)).generation(gen).revision(rev)
			.container(new ContainerObservation(Container.BANK, ContainerState.CURRENT, T0, "Evidence fixture bank", bank))
			.skill("crafting", new SkillObservation(Evidence.verified(60, T0, "fixture"), Evidence.verified(XpEngine.threshold(60) + 12_000, T0, "fixture")))
			.build();
	}

	@SuppressWarnings("unchecked")
	private static void run(XpData data, FrozenPackageAssets assets, Path out, List<String> report, int[] failures) throws Exception {
		UiContext ui = new UiContext(new DefaultFontSource(), new AssetProvider() {
			public BufferedImage art(ArtKey key) {
				String f = key.candidateFile();
				return f.matches("(PR|SIG)-\\d+_.*") ? assets.art(f.substring(0, f.indexOf('_'))) : null;
			}
			public BufferedImage nativeSprite(NativeSprite sprite, Runnable onLoaded) { return null; }
			public BufferedImage item(int itemId, int quantity, Runnable onLoaded) { return null; }
			public String provenance() { return "PAR-11 evidence"; }
		});
		FixtureDispatcher fixtures = new FixtureDispatcher(TestFixtures.registry(), TestFixtures.clock());
		List<RouteRegistration> pages = new ArrayList<>();
		pages.add(XpStashPanels.registration(data));
		pages.add(new RouteRegistration(RouteId.HOME, Lane.ADVENTURE.name(), c -> new JLabel("Home")));
		R02Composition comp = new R02Composition(ui, fixtures, assets, pages);
		int gen = fixtures.bind();
		comp.start(account(gen, 1));
		comp.navigator().navigate("xpstash");
		size(comp, 225);
		((RDropdown<String>) named(comp.shell(), "xp-skill")).select("Crafting");
		XpStashPanel page = find(comp.shell());
		page.options().secondaries = true;
		fixtures.publish(account(gen, 2));
		report.add("route title: " + RouteId.XPSTASH.label() + " · rail " + RouteId.XPSTASH.railName());
		XpEngine.Result r = page.result();
		report.add("Crafting banked XP (limit off, hypothetical where secondaries are short): " + XpEngine.money(r.total));
		report.add("  leftover gold bars " + r.leftover.getOrDefault(2357, 0L) + ", balls of wool " + r.leftover.getOrDefault(1759, 0L));
		for (XpEngine.Entry e : r.entries) if (e.original > 0 || e.piped > 0)
			report.add("  " + e.key + " chosen=" + (e.chosen == null ? "locked" : e.chosen.key) + " stock=" + e.original + " free=" + e.stock + " runs=" + e.runs + " xp=" + XpEngine.money(e.xp));
		report.add(limited(page));
		String[] tabs = {"calculator", "resources", "options"};
		for (int t = 0; t < 3; t++) {
			((SegmentedSelector) named(comp.shell(), "xp-tabs")).setSelected(t);
			for (int w : WIDTHS) for (TextScale scale : TextScale.values()) {
				ui.setTextScale(scale);
				size(comp, w);
				List<String> issues = new ArrayList<>();
				audit(find(comp.shell()), issues);
				String line = tabs[t] + " @" + w + "px " + scale + ": " + (issues.isEmpty() ? "PASS" : "FAIL " + issues);
				if (!issues.isEmpty()) failures[0]++;
				report.add(line);
				if (scale == TextScale.DEFAULT || scale == TextScale.values()[TextScale.values().length - 1])
					shot(comp, out.resolve("xpstash-" + tabs[t] + "-" + w + "-" + scale.name().toLowerCase() + ".png"));
			}
			ui.setTextScale(TextScale.DEFAULT);
		}
	}

	static String limited(XpStashPanel page) {
		page.options().limit = true;
		XpEngine.Result r = page.result();
		page.options().limit = false;
		return "Crafting banked XP (limit on, feasible from observed stock): " + XpEngine.money(r.total);
	}

	private static void size(R02Composition comp, int width) {
		comp.shell().setSize(width + 43, 2600);
		layoutAll(comp.shell());
		layoutAll(comp.shell());
	}

	private static void layoutAll(java.awt.Container parent) {
		parent.doLayout();
		for (Component child : parent.getComponents()) if (child instanceof java.awt.Container) layoutAll((java.awt.Container) child);
	}

	private static XpStashPanel find(Component c) {
		if (c instanceof XpStashPanel) return (XpStashPanel) c;
		if (c instanceof java.awt.Container) for (Component k : ((java.awt.Container) c).getComponents()) {
			XpStashPanel p = find(k);
			if (p != null) return p;
		}
		return null;
	}

	private static JComponent named(Component c, String name) {
		if (!c.isVisible()) return null;
		if (name.equals(c.getName()) && c instanceof JComponent) return (JComponent) c;
		if (c instanceof java.awt.Container) for (Component k : ((java.awt.Container) c).getComponents()) {
			JComponent j = named(k, name);
			if (j != null) return j;
		}
		return null;
	}

	private static void audit(java.awt.Container c, List<String> issues) {
		for (Component child : c.getComponents()) {
			if (!child.isVisible()) continue;
			if (child.getX() < 0 || child.getX() + child.getWidth() > c.getWidth() + 1) issues.add(child.getName() + " overflows " + c.getName());
			if (child instanceof HeightForWidth && child.getWidth() > 0) {
				HeightForWidth h = (HeightForWidth) child;
				if (child.getHeight() + 1 < h.heightForWidth(child.getWidth())) issues.add(child.getName() + " clipped vertically");
				if (h.minimumContentWidth() > child.getWidth() + 1) issues.add(child.getName() + " narrower than its content");
			}
			if (child instanceof java.awt.Container) audit((java.awt.Container) child, issues);
		}
	}

	private static void shot(R02Composition comp, Path file) throws Exception {
		XpStashPanel page = find(comp.shell());
		int h = page == null ? comp.shell().getHeight() : Math.min(comp.shell().getHeight(), page.getHeight() + 70);
		BufferedImage image = new BufferedImage(comp.shell().getWidth(), Math.max(200, h), BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		try { comp.shell().printAll(g); } finally { g.dispose(); }
		ImageIO.write(image, "png", file.toFile());
	}
}
