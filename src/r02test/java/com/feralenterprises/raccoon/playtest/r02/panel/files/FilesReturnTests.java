package com.feralenterprises.raccoon.playtest.r02.panel.files;

import com.feralenterprises.raccoon.playtest.r02.assembly.R02Composition;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.ArchiveRecord;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures;
import com.feralenterprises.raccoon.playtest.r02.shared.Lane;
import com.feralenterprises.raccoon.playtest.r02.shared.R02Assets;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteRegistration;
import com.feralenterprises.raccoon.ui.asset.ArtKey;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.asset.NativeSprite;
import com.feralenterprises.raccoon.ui.shell.RouteRequest;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Component;
import java.awt.Container;
import java.awt.Point;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;

/** Public regression for Feral Files' local return inside the real shell. */
public final class FilesReturnTests {
	private static int passed, failed;
	private static final AccountScope A = AccountScope.of("live-files-a", 1);

	public static void main(String[] args) throws Exception {
		for (int width : new int[] {225, 263, 280}) {
			Mounted mounted = new Mounted();
			try {
				SwingUtilities.invokeAndWait(() -> mounted.open(width));
				SwingUtilities.invokeAndWait(mounted::detailOpenedForAnotherPage);
				SwingUtilities.invokeAndWait(mounted::roundTrip);
				SwingUtilities.invokeAndWait(mounted::verifyReturnAndOpenAgain);
				SwingUtilities.invokeAndWait(mounted::removeRecordWhileElsewhere);
				SwingUtilities.invokeAndWait(mounted::verifyClampAndQueueAnotherReturn);
				SwingUtilities.invokeAndWait(mounted::verifyScopeFence);
			} finally {
				SwingUtilities.invokeAndWait(mounted::close);
			}
		}
		System.out.println("FilesReturnTests: " + passed + " passed, " + failed + " failed");
		if (failed > 0) System.exit(1);
	}

	private static final class Mounted {
		private FixtureDispatcher fixtures;
		private R02Composition composition;
		private JViewport viewport;
		private int generation, listY, width;
		private FilesPanel original;
		private JComponent opener;

		void open(int width) {
			this.width = width;
			UiContext ui = new UiContext(new DefaultFontSource(), new AssetProvider() {
				@Override public BufferedImage art(ArtKey key) { return null; }
				@Override public BufferedImage nativeSprite(NativeSprite sprite, Runnable ready) { return null; }
				@Override public BufferedImage item(int id, int quantity, Runnable ready) { return null; }
				@Override public String provenance() { return "none"; }
			});
			fixtures = new FixtureDispatcher(TestFixtures.registry(), TestFixtures.clock());
			var preview = new FilesModel.Presentation(Map.of());
			composition = new R02Composition(ui, fixtures, R02Assets.none(), List.of(
				new RouteRegistration(RouteId.FILES, Lane.ADVENTURE.name(), c -> new FilesPanel(c, preview, null, null)),
				new RouteRegistration(RouteId.CHRONICLE, Lane.COMBAT.name(), c -> new JLabel("Chronicle"))));
			generation = fixtures.bind();
			composition.start(archive(A, 1, 15));
			composition.navigator().navigate("files");
			composition.shell().setSize(width + 43, 360);
			viewport = composition.shell().scrollPane().getViewport();
			original = (FilesPanel) composition.shell().currentHost().content();
			click("files-mode-sessions");
			click("files-earlier-toggle");
			layout();
		}

		/** Owner live audit 2026-12-12: a detail another page opened returns Back to that page, not to this list. */
		void detailOpenedForAnotherPage() {
			composition.navigator().navigate("chronicle");
			composition.navigator().navigate(RouteRequest.of("files", RouteRequest.Param.SESSION, "a11"));
			layout();
			check("a detail opened from another page has no local Back", composition.shell().currentHost().content() == original
				&& !original.hasLocalBack() && named("files-detail-hero") != null);
			back();
			check("Back from it returns to the page that opened it", "chronicle".equals(composition.navigator().current()));
			composition.navigator().navigate("files");
			layout();
			check("reopening the panel shows its own list, not the old destination", !original.hasLocalBack() && named("files-detail-hero") == null);
			if (named("files-mode-sessions") != null) click("files-mode-sessions");
			if (named("files-row-a11") == null && named("files-earlier-toggle") != null) click("files-earlier-toggle");
			layout();
		}

		void roundTrip() {
			opener = named("files-row-a11");
			int rowY = SwingUtilities.convertPoint(opener, 0, 0, viewport.getView()).y;
			listY = Math.min(maxScroll(), rowY - viewport.getExtentSize().height / 2);
			check("fixture has a substantial list offset", listY >= 420);
			viewport.setViewPosition(new Point(0, listY));
			click("files-row-a11");
			click("files-detail-tab-details");
			layout();
			int detailY = Math.min(90, maxScroll());
			viewport.setViewPosition(new Point(0, detailY));
			check("fixture has distinct list and detail offsets", y() == detailY && detailY < listY);
			click("files-open-chronicle");
			check("detail uses the typed Chronicle link", composition.navigator().currentRequest()
				.equals(RouteRequest.of("chronicle", RouteRequest.Param.ENCOUNTER, "vorkath")));
			fixtures.publish(archive(A, 2, 15));
			back();
			check("route Back keeps the detail and tab after a same-scope update", original.hasLocalBack() && named("files-details") != null);
			back();
		}

		void verifyReturnAndOpenAgain() {
			check("local Back restores list offset at " + width + " px (expected " + listY + ", actual " + y() + ")", y() == listY);
			check("local Back recreates the visible opener and keeps Sessions and the expanded fold",
				named("files-search") != null && named("files-row-a11") != opener && named("files-row-a11").isFocusable());
			viewport.setViewPosition(new Point(0, listY));
			click("files-row-a11");
			click("files-detail-tab-details");
			click("files-open-chronicle");
		}

		void removeRecordWhileElsewhere() {
			fixtures.publish(archive(A, 3, 4));
			back();
		}

		void verifyClampAndQueueAnotherReturn() {
			int max = maxScroll();
			check("removed record closes detail and clamps the restored list offset (max " + max + ", actual " + y() + ")",
				max < listY && y() == max && !original.hasLocalBack() && named("files-row-a11") == null);
			click("files-row-a4");
			back();
			fixtures.publish(archive(AccountScope.of(A.account(), 2), 1, 2));
			composition.navigator().navigate("files");
			layout();
		}

		void verifyScopeFence() {
			check("new account epoch retires queued local return", composition.shell().currentHost().content() != original
				&& y() == 0 && named("files-search") == null && named("files-detail-hero") == null);
		}

		void close() { if (composition != null) composition.dispose(); }

		private FixtureSnapshot archive(AccountScope scope, long revision, int count) {
			var time = TestFixtures.T0;
			List<ArchiveRecord> records = new ArrayList<>();
			for (int i = 1; i <= count; i++)
				records.add(new ArchiveRecord("a" + i, "vorkath", "vorkath", time.minusSeconds(i), Duration.ofMinutes(10),
					3, "kills", Evidence.unavailable(), Map.of()));
			return FixtureSnapshot.builder(scope).generation(generation).revision(revision)
				.archive(Evidence.verified(true, time, "test"), records).build();
		}

		private JComponent named(String name) { return FilesPanel.find(composition.shell().currentHost(), name); }
		private int y() { return viewport.getViewPosition().y; }
		private int maxScroll() { return Math.max(0, viewport.getViewSize().height - viewport.getExtentSize().height); }

		private void back() {
			composition.shell().header().back().doClick(0);
			layout();
		}

		private void click(String name) {
			JComponent component = named(name);
			if (component == null) throw new AssertionError("Missing " + name);
			if (component instanceof AbstractButton) ((AbstractButton) component).doClick(0);
			else component.dispatchEvent(new MouseEvent(component, MouseEvent.MOUSE_CLICKED, 0, 0, 5, 5, 1, false));
			layout();
		}

		private void layout() { layoutTree(composition.shell()); layoutTree(composition.shell()); }
	}

	private static void layoutTree(Container container) {
		container.doLayout();
		for (Component child : container.getComponents())
			if (child.isVisible() && child instanceof Container) layoutTree((Container) child);
	}

	private static void check(String description, boolean condition) {
		if (condition) passed++;
		else { failed++; System.out.println("FAIL " + description); }
	}
}
