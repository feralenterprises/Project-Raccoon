package com.feralenterprises.raccoon.playtest.r02.panel.bank;

import com.feralenterprises.raccoon.playtest.r02.assembly.R02Composition;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import java.awt.BorderLayout;
import java.awt.Canvas;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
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
		boolean nativePeer = args.length == 1 && args[0].equals("--native-peer");
		if (nativePeer && GraphicsEnvironment.isHeadless()) throw new AssertionError("a display is required for native mixing");
		List<String> failures = new ArrayList<>();
		for (int size : new int[] {944, 1060}) SwingUtilities.invokeAndWait(() -> run(size, nativePeer, failures));
		if (!failures.isEmpty()) throw new AssertionError(String.join("\n", failures));
		System.out.println("BankNavigationRegression: PASS (" + (nativePeer ? "mixed native peers" : "offscreen Swing") + ")");
	}

	private static long itemComponents(BankPanel bank) {
		return BankPerformanceRegression.JComponentHover.components(bank).stream()
			.map(Component::getName).filter(n -> n != null && n.startsWith("bank-item-")).count();
	}

	private static void run(int size, boolean nativePeer, List<String> failures) {
		FixtureDispatcher fx = new FixtureDispatcher(TestFixtures.registry(), TestFixtures.clock());
		R02Composition comp = BankPerformanceRegression.compose(fx);
		int generation = fx.bind();
		comp.start(BankPerformanceRegression.live(ACCOUNT, 1, generation, 1, BankPerformanceRegression.bank(size, 1_000), AT));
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
				long peakItems = itemComponents(bank);
				long slowestExit = 0;
				AtomicInteger shapeSamples = new AtomicInteger();
				AtomicReference<StackTraceElement[]> stack = new AtomicReference<>();
				for (RouteId destination : RouteId.values()) {
					if (destination == RouteId.BANK) continue;
					viewport.setViewPosition(new Point(0, Math.max(0, viewport.getViewSize().height - viewport.getHeight())));
					arrange(comp, window);
					peakItems = Math.max(peakItems, itemComponents(bank));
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
					if (!destination.id().equals(comp.navigator().current()) || bank.isShowing())
						failures.add("bank page did not detach for " + destination);
					comp.navigator().navigate("bank");
					arrange(comp, window);
				}
				System.out.println(size + " items " + (grid ? "grid" : "list") + ": " + peakItems
					+ " item components, slowest exit " + slowestExit + " ms, shape traversal samples " + shapeSamples);
				if (stack.get() != null) for (StackTraceElement frame : stack.get()) System.out.println("  at " + frame);
				if (peakItems > 96) failures.add(size + " items should mount at most 96 visible/nearby items, held " + peakItems);
			}
		} finally {
			comp.dispose();
			if (window != null) window.dispose();
		}
	}

	private static void arrange(R02Composition comp, JFrame window) {
		if (window == null) BankPerformanceRegression.layoutAll(comp.shell());
		else window.validate();
	}
}
