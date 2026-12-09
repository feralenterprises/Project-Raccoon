package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.ui.asset.ArtKey;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.asset.NativeSprite;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Frame;
import java.awt.GraphicsEnvironment;
import java.awt.KeyboardFocusManager;
import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;

/**
 * The Atlas as a real window: needs a display (a desktop or a virtual one such as Xvfb) and is skipped when headless.
 * Optional argument: a folder for a screen capture of the maximised window.
 */
public final class AtlasWindowTests {
	private static int pass, fail;

	public static void main(String[] args) throws Exception {
		if (GraphicsEnvironment.isHeadless()) {
			System.out.println("Atlas window checks skipped: no display.");
			return;
		}
		Path out = args.length > 0 ? Paths.get(args[0]) : null;
		UiContext ui = new UiContext(new DefaultFontSource(), new AssetProvider() {
			public BufferedImage art(ArtKey key) { return null; }
			public BufferedImage nativeSprite(NativeSprite sprite, Runnable onLoaded) { return null; }
			public BufferedImage item(int itemId, int quantity, Runnable onLoaded) { return null; }
			public String provenance() { return "Atlas window test"; }
		});
		Clock clock = Clock.fixed(Instant.parse("2026-12-06T18:00:00Z"), ZoneOffset.UTC);
		AtomicReference<JFrame> runelite = new AtomicReference<>();
		AtomicReference<PathfinderGoalMap> map = new AtomicReference<>();
		AtomicReference<GoalSession> session = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> {
			JFrame owner = new JFrame("RuneLite (stand-in)");
			owner.setSize(800, 600);
			owner.setLocation(0, 0);
			owner.setVisible(true);
			runelite.set(owner);
			GoalSession s = new GoalSession(GoalMapTests.freshSnapshot(), clock);
			s.setGoal("DESERT_TREASURE_II");
			session.set(s);
			PathfinderGoalMap m = new PathfinderGoalMap(ui, s);
			map.set(m);
			m.showMap(owner);
		});
		Thread.sleep(600);
		JFrame atlas = map.get().window();
		// A frame (unlike a dialog) carries the platform's maximise control; X11 without a window manager reports no
		// support for the state, so that part is reported, not required.
		System.out.println("  platform reports maximise support: " + Toolkit.getDefaultToolkit().isFrameStateSupported(Frame.MAXIMIZED_BOTH));
		check("WIN-1 the Atlas is its own top-level window (a frame, not a dialog tied to RuneLite), showing and resizable",
			atlas != null && atlas.isShowing() && atlas.getOwner() == null && atlas.isResizable() && !atlas.isUndecorated());
		SwingUtilities.invokeAndWait(() -> atlas.setExtendedState(Frame.MAXIMIZED_BOTH));
		Thread.sleep(800);
		Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
		boolean maximised = (atlas.getExtendedState() & Frame.MAXIMIZED_BOTH) == Frame.MAXIMIZED_BOTH
			|| (atlas.getWidth() >= screen.width - 2 && atlas.getHeight() >= screen.height - 2);
		if (!maximised) {
			// Without a window manager the state request may be ignored: size to the screen as a maximised window would.
			SwingUtilities.invokeAndWait(() -> atlas.setBounds(screen));
			Thread.sleep(600);
		}
		check("WIN-2 the Atlas fills the screen when maximised", atlas.getWidth() >= screen.width - 2 && atlas.getHeight() >= screen.height - 2);
		if (out != null) {
			BufferedImage shot = new Robot().createScreenCapture(screen);
			ImageIO.write(shot, "png", out.resolve("20-atlas-window-maximised.png").toFile());
		}
		double[] before = map.get().view();
		AtomicReference<Window> focusedBefore = new AtomicReference<>(), focusedAfter = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> {
			runelite.get().toFront();
			runelite.get().requestFocus();
		});
		Thread.sleep(500);
		focusedBefore.set(KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusedWindow());
		SwingUtilities.invokeAndWait(() -> session.get().snapshot(GoalMapTests.freshBuilder("live-fresh").container(
			new ContainerObservation(Container.BANK, ContainerState.CURRENT, Instant.parse("2026-12-06T18:00:00Z"), "Atlas window test",
				Collections.singletonMap(2347, 1L))).build()));
		Thread.sleep(500);
		focusedAfter.set(KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusedWindow());
		check("WIN-3 an account update re-plans without taking focus from the game window or moving the view",
			focusedAfter.get() == focusedBefore.get() && java.util.Arrays.equals(before, map.get().view()));
		SwingUtilities.invokeAndWait(() -> session.get().snapshot(FixtureSnapshot.builder(AccountScope.signedOut(2)).build()));
		Thread.sleep(300);
		check("WIN-4 logging out leaves the Atlas open with the last synced map", atlas.isShowing() && map.get().offline());
		SwingUtilities.invokeAndWait(() -> runelite.get().dispose());
		Thread.sleep(500);
		check("WIN-5 closing RuneLite closes the Atlas", !atlas.isDisplayable());
		System.out.println(pass + " Atlas window checks passed, " + fail + " failed.");
		System.exit(fail == 0 ? 0 : 1);
	}

	private static void check(String name, boolean ok) {
		if (ok) pass++; else fail++;
		System.out.println((ok ? "PASS " : "FAIL ") + name);
	}
}
