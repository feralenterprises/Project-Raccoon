package com.feralenterprises.raccoon.playtest.r02.panel.bank;

import com.feralenterprises.raccoon.playtest.r02.assembly.R02Composition;
import com.feralenterprises.raccoon.playtest.r02.assembly.LaneInputsArchive;
import com.feralenterprises.raccoon.playtest.r02.fixture.Appearance;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.QuestState;
import com.feralenterprises.raccoon.playtest.r02.host.AccountStore;
import com.feralenterprises.raccoon.playtest.r02.host.HostAssets;
import com.feralenterprises.raccoon.playtest.r02.host.LaneDiscovery;
import com.feralenterprises.raccoon.playtest.r02.host.LiveSnapshots;
import com.feralenterprises.raccoon.playtest.r02.host.PlaytestSession;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import java.awt.BorderLayout;
import java.awt.Canvas;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.LockSupport;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;

/** Exercises real viewport detachment alongside a heavyweight game surface, with an offscreen variant for CI. */
public final class BankNavigationRegression {
	private static final String ACCOUNT = "live-aaaaaaaaaaaa";
	private static final Instant AT = Instant.parse("2026-11-30T10:51:00Z");

	private BankNavigationRegression() { }

	public static void main(String[] args) throws Exception {
		List<String> options = new ArrayList<>(List.of(args));
		boolean nativePeer = options.remove("--native-peer");
		if (nativePeer && GraphicsEnvironment.isHeadless()) throw new AssertionError("a display is required for native mixing");
		List<String> failures = new ArrayList<>();
		for (int size : new int[] {944, 1060}) {
			FixtureDispatcher fixtures;
			Supplier<R02Composition> compose;
			if (options.isEmpty()) {
				fixtures = new FixtureDispatcher(TestFixtures.registry(), TestFixtures.clock());
				compose = () -> BankPerformanceRegression.compose(fixtures);
			} else {
				if (options.size() != 2) throw new IllegalArgumentException("expected frozen package and lane ZIP");
				PlaytestSession.Package pkg = PlaytestSession.Package.load(Path.of(options.get(0)));
				Path lane = Path.of(options.get(1));
				pkg.assets.withLaneSprites(LaneInputsArchive.open(lane));
				fixtures = PlaytestSession.newDispatcher(pkg);
				var registrations = LaneDiscovery.load(BankNavigationRegression.class.getClassLoader(), lane, pkg.root, fixtures);
				compose = () -> {
					UiContext ui = new UiContext(new DefaultFontSource(), new HostAssets(pkg.assets, null));
					ui.setLook(BankPerformanceRegression.emptyLook());
					R02Composition mounted = new R02Composition(ui, fixtures, pkg.assets, registrations);
					if (!mounted.unregisteredRoutes().isEmpty()) throw new AssertionError(mounted.unregisteredRoutes());
					return mounted;
				};
			}
			SwingUtilities.invokeAndWait(() -> run(fixtures, compose, size, nativePeer, failures));
		}
		quantityBounds(failures);
		SwingUtilities.invokeAndWait(() -> wideListQuantity(failures));
		if (!failures.isEmpty()) throw new AssertionError(String.join("\n", failures));
		System.out.println("BankNavigationRegression: PASS (" + (nativePeer ? "mixed native peers" : "offscreen Swing") + ")");
	}

	private static void quantityBounds(List<String> failures) {
		Graphics2D graphics = new BufferedImage(225, 60, BufferedImage.TYPE_INT_ARGB).createGraphics();
		try {
			for (int width : new int[] {40, 50, 68, 90}) {
				for (String label : new String[] {"2147M", "2,147,483,647", "9,223,372,036,854,775,807"}) {
					Font large = new Font(Font.DIALOG, Font.BOLD, 21);
					Font fitted = BankPanel.fittedFont(graphics, large, label, width);
					if (graphics.getFontMetrics(fitted).stringWidth(label) > width)
						failures.add("quantity " + label + " does not fit in its " + width + " px allocation");
				}
			}
		} finally { graphics.dispose(); }
	}

	private static void wideListQuantity(List<String> failures) {
		FixtureDispatcher fixtures = new FixtureDispatcher(TestFixtures.registry(), TestFixtures.clock());
		R02Composition composition = BankPerformanceRegression.compose(fixtures);
		int generation = fixtures.bind();
		composition.start(FixtureSnapshot.builder(AccountScope.of(ACCOUNT, 1)).generation(generation).revision(1)
			.container(new ContainerObservation(Container.BANK, ContainerState.CURRENT, AT,
				LiveSnapshots.BANK_SOURCE, Map.of(995, Long.MAX_VALUE))).build());
		try {
			composition.navigator().navigate("bank");
			BankPanel bank = BankPerformanceRegression.page(composition.shell());
			bank.selectModeForTest(false);
			fixtures.setAppearance(fixtures.appearance()
				.withSize(Appearance.Size.EXTRA_LARGE)
				.withWeight(Appearance.Weight.BOLD));
			for (int width : new int[] {225, 263, 280}) {
				composition.shell().setSize(width, 720);
				arrange(composition, null);
				Component row = BankPanel.find(bank, "bank-item-995");
				if (row == null || row.getHeight() <= 34) {
					failures.add("wide exact bank quantity did not gain a separate text line at " + width);
					continue;
				}
				String exact = "9,223,372,036,854,775,807";
				if (!row.getAccessibleContext().getAccessibleName().contains(exact))
					failures.add("exact bank quantity is missing from the accessible row at " + width);
				BufferedImage image = new BufferedImage(row.getWidth(), row.getHeight(), BufferedImage.TYPE_INT_ARGB);
				Graphics2D graphics = image.createGraphics();
				try { row.paint(graphics); } finally { graphics.dispose(); }
				boolean amountBelowName = false;
				for (int y = row.getHeight() / 2; y < row.getHeight(); y++) {
					for (int x = 40; x < row.getWidth() - 13; x++) {
						if ((image.getRGB(x, y) & 0xffffff) == 0xf2ce79) amountBelowName = true;
					}
				}
				if (!amountBelowName) failures.add("exact bank quantity did not paint below the name at " + width);
			}
		} finally { composition.dispose(); }
	}

	private static long itemComponents(BankPanel bank) {
		return BankPerformanceRegression.JComponentHover.components(bank).stream()
			.map(Component::getName).filter(n -> n != null && n.startsWith("bank-item-")).count();
	}

	private static void run(FixtureDispatcher fx, Supplier<R02Composition> compose, int size, boolean nativePeer,
			List<String> failures) {
		R02Composition comp = compose.get();
		int generation = fx.bind();
		Map<Integer, Long> items = BankPerformanceRegression.bank(size, 1_000);
		ContainerObservation captured = new ContainerObservation(Container.BANK, ContainerState.HISTORICAL, AT,
			LiveSnapshots.BANK_SOURCE, items);
		int lastId = 1_000 + (size - 1) * 3;
		long revision = 1;
		comp.start(FixtureSnapshot.builder(AccountScope.of(ACCOUNT, 1)).generation(generation).revision(revision)
			.container(captured).build());
		JFrame window = nativePeer ? new JFrame("Bank exit / heavyweight Canvas") : null;
		try {
			if (window == null) comp.shell().setSize(268, 820);
			else {
				JPanel game = new JPanel(new BorderLayout());
				Canvas canvas = new Canvas();
				canvas.setPreferredSize(new Dimension(680, 820));
				game.add(canvas, BorderLayout.CENTER);
				comp.shell().setPreferredSize(new Dimension(268, 820));
				window.add(game, BorderLayout.CENTER);
				window.add(comp.shell(), BorderLayout.EAST);
				window.pack();
				window.setVisible(true);
				if (!canvas.isDisplayable() || canvas.isLightweight()) throw new AssertionError("heavyweight Canvas not mounted");
			}
			for (boolean grid : new boolean[] {true, false}) {
				comp.navigator().navigate("bank");
				BankPanel bank = BankPerformanceRegression.page(comp.shell());
				bank.selectModeForTest(grid);
				arrange(comp, window);
				JViewport viewport = (JViewport) SwingUtilities.getAncestorOfClass(JViewport.class, bank);
				if (!"Captured".equals(bank.model().statusLabel) || bank.model().current
					|| !bank.model().observed.contains("10:51:00 UTC")) failures.add("witnessed bank has misleading status or capture time");
				long peakItems = itemComponents(bank);
				long slowestExit = 0;
				AtomicInteger shapeSamples = new AtomicInteger();
				AtomicReference<StackTraceElement[]> stack = new AtomicReference<>();
				int rowUpdates = bank.rowRebuilds;
				for (RouteId destination : RouteId.values()) {
					if (destination == RouteId.BANK) continue;
					viewport.setViewPosition(new Point(0, Math.max(0, viewport.getViewSize().height - viewport.getHeight())));
					arrange(comp, window);
					if (BankPanel.find(bank, "bank-item-" + lastId) == null)
						failures.add("last item missing after scrolling " + size + " / " + destination);
					peakItems = Math.max(peakItems, itemComponents(bank));
					fx.publish(FixtureSnapshot.builder(AccountScope.of(ACCOUNT, 1)).generation(generation).revision(++revision)
						.container(captured).quest("Dragon Slayer I", Evidence.verified(
							destination.ordinal() % 2 == 0 ? QuestState.IN_PROGRESS : QuestState.COMPLETE, AT, "test")).build());
					long start = System.nanoTime();
					AtomicBoolean running = new AtomicBoolean(true);
					if (nativePeer) {
						Thread edt = Thread.currentThread();
						Thread sampler = new Thread(() -> {
							while (running.get()) {
								StackTraceElement[] trace = edt.getStackTrace();
								for (StackTraceElement frame : trace) {
									if (frame.getClassName().startsWith("java.awt.") && (frame.getMethodName().contains("CurrentShape")
										|| frame.getMethodName().equals("getOpaqueShape"))) {
										shapeSamples.incrementAndGet();
										StackTraceElement[] old = stack.get();
										if (old == null || trace.length > old.length) stack.set(trace);
										break;
									}
								}
								LockSupport.parkNanos(1_000_000);
							}
						}, "bank-exit-EDT-sampler");
						sampler.setDaemon(true);
						sampler.start();
					}
					try {
						comp.navigator().navigate(destination.id());
						arrange(comp, window);
					} finally { running.set(false); }
					long elapsed = (System.nanoTime() - start) / 1_000_000;
					slowestExit = Math.max(slowestExit, elapsed);
					if (!destination.id().equals(comp.navigator().current())
							|| SwingUtilities.getAncestorOfClass(JViewport.class, bank) != null)
						failures.add("bank page did not detach for " + destination);
					comp.navigator().navigate("bank");
					arrange(comp, window);
				}
				System.out.println(size + " items " + (grid ? "grid" : "list") + ": " + peakItems
					+ " item components, slowest exit " + slowestExit + " ms, shape traversal samples " + shapeSamples);
				if (stack.get() != null) for (StackTraceElement frame : stack.get()) System.out.println("  at " + frame);
				if (peakItems > 96) failures.add(size + " items should mount at most 96 visible/nearby items, held " + peakItems);
				if (slowestExit >= 1000) failures.add("bank exit exceeded 1000 ms, took " + slowestExit + " ms");
				if (bank.rowRebuilds != rowUpdates) failures.add("unrelated intelligence refresh rebuilt bank rows");
			}
			BankPanel old = BankPerformanceRegression.page(comp.shell());
			int nextGeneration = fx.bind();
			ContainerObservation restored = new ContainerObservation(Container.BANK, ContainerState.HISTORICAL, AT.minusSeconds(73),
				AccountStore.SAVED_SOURCE, Map.of(995, 50L));
			fx.publish(FixtureSnapshot.builder(AccountScope.of("live-bbbbbbbbbbbb", 2)).generation(nextGeneration).revision(1)
				.container(restored).build());
			comp.navigator().navigate("bank");
			arrange(comp, window);
			BankPanel fresh = BankPerformanceRegression.page(comp.shell());
			if (old == fresh || itemComponents(old) != 0 || fresh.model().items.size() != 1 || !"Saved".equals(fresh.model().statusLabel)
					|| BankPanel.find(fresh, "bank-item-995") == null || BankPanel.find(fresh, "bank-item-" + lastId) != null)
				failures.add("account switch retained old peers or exposed incorrect bank evidence");
			comp.dispose();
			if (comp.openPageSubscriptions() != 0 || itemComponents(fresh) != 0) failures.add("bank resources leaked at teardown");
		} finally {
			comp.dispose();
			if (window != null) window.dispose();
		}
	}

	private static void arrange(R02Composition comp, JFrame window) {
		if (window != null) window.validate();
		// Scroll changes queue a mount on the EDT. Lay out immediately for assertions in this EDT batch.
		BankPerformanceRegression.layoutAll(comp.shell());
	}
}
