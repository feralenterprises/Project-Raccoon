package com.feralenterprises.raccoon.production;

import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.ui.asset.ArtKey;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.asset.NativeSprite;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Properties;
import javax.swing.SwingUtilities;
import net.runelite.client.util.Filepath;

public final class BundledSidebarSmoke {
	private BundledSidebarSmoke() { }

	public static void main(String[] args) throws Exception {
		BundledSidebar.Catalogs catalogs = BundledSidebar.Catalogs.load();
		try (AutoCloseableDirectory temp = new AutoCloseableDirectory()) {
			Filepath root = Filepath.Unchecked.getRooted(temp.path);
			verifyAccountFiles(root.joinSegment("storage-check"));
			SwingUtilities.invokeAndWait(() -> verifySidebar(catalogs, root.joinSegment("accounts")));
		}
		System.out.println("Normal sidebar mounted the full catalog, fenced account transitions, and used RuneLite Filepath storage.");
	}

	private static void verifyAccountFiles(Filepath dir) throws Exception {
		AccountFiles files = new AccountFiles(dir);
		String name = "live-000000000001.properties";
		if (files.open(name) != null) throw new AssertionError("new installation had account data");
		Properties data = new Properties();
		data.setProperty("marker", "first");
		files.replace(name, data);
		data.setProperty("marker", "second");
		files.replace(name, data);
		Properties report = new Properties();
		try (var reader = new AccountFiles(dir).open(name)) {
			report.load(reader);
		}
		if (!"second".equals(report.getProperty("marker"))) throw new AssertionError("reopen did not read the last write");
	}

	private static void verifySidebar(BundledSidebar.Catalogs catalogs, Filepath storage) {
		BundledSidebar sidebar = new BundledSidebar();
		RaccoonPanel panel = new RaccoonPanel();
		AssetProvider assets = new AssetProvider() {
			@Override public BufferedImage art(ArtKey key) { return null; }
			@Override public BufferedImage nativeSprite(NativeSprite sprite, Runnable loaded) { return null; }
			@Override public BufferedImage item(int id, int quantity, Runnable loaded) { return null; }
			@Override public String provenance() { return "Headless smoke"; }
		};
		try (sidebar) {
			String first = LiveObservation.accountKey(1);
			String second = LiveObservation.accountKey(2);
			sidebar.dispatch.gameState("LOGGED_IN");
			LiveObservation observation = LiveObservation.builder(first, Instant.now()).build();
			sidebar.dispatch.live(observation);
			sidebar.mount(catalogs, storage, assets, panel);
			if (!first.equals(catalogs.dispatcher.current().scope().account()))
				throw new AssertionError("observation during catalog load was lost");
			sidebar.dispatch.gameState("HOPPING");
			sidebar.dispatch.live(observation);
			if (catalogs.dispatcher.current().scope().signedIn())
				throw new AssertionError("account evidence survived the hop");
			sidebar.dispatch.gameState("LOGGED_IN");
			sidebar.dispatch.live(LiveObservation.builder(second, Instant.now()).build());
			if (!second.equals(catalogs.dispatcher.current().scope().account()))
				throw new AssertionError("the second identity did not get a fresh scope");
		}
		if (!catalogs.dispatcher.retired()) throw new AssertionError("sidebar did not retire its dispatcher");
	}

	private static final class AutoCloseableDirectory implements AutoCloseable {
		final Path path;

		AutoCloseableDirectory() throws Exception { path = Files.createTempDirectory("tpt-normal-client-smoke"); }

		@Override public void close() throws Exception { Filepath.Unchecked.getRooted(path).deleteRecursively(); }
	}
}
