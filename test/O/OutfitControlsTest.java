package com.feralenterprises.raccoon.playtest.r02.panel.outfit;

import com.feralenterprises.raccoon.playtest.r02.fixture.*;
import com.feralenterprises.raccoon.playtest.r02.shared.*;
import com.feralenterprises.raccoon.playtest.r02.combat.BurrowCombatAdvisor;
import com.feralenterprises.raccoon.ui.shell.RouteRequest;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import com.feralenterprises.raccoon.ui.asset.*;
import java.awt.Component;
import java.awt.Container;
import java.awt.Font;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.function.Consumer;
import java.nio.file.Files;
import javax.swing.*;

/** Exercises actual route controls and advisor against disposable records, with no installed client. */
public final class OutfitControlsTest implements RouteContext {
	private final Map<String,String> config = new HashMap<>();
	private final OutfitPreferences prefs = new OutfitPreferences(config::get,config::put);
	private final FixtureSnapshot snap = OutfitterRecovery.account(OutfitterRecovery.A);
	private final Registry registry = new Registry(List.of(),List.of());
	private final UiContext ui = new UiContext((role,scale) -> new Font("Dialog",Font.PLAIN,12), new AssetProvider() {
		public BufferedImage art(ArtKey k) { return null; }
		public BufferedImage nativeSprite(NativeSprite s, Runnable r) { return null; }
		public BufferedImage item(int i,int q,Runnable r) { return null; }
		public String provenance() { return "test"; }
	});
	private BurrowCombatAdvisor advisor;
	private OutfitPanel panel;
	public UiContext ui() { return ui; }
	public RouteId route() { return RouteId.OUTFIT; }
	public OutfitPreferences outfitPreferences() { return prefs; }
	public CombatAdvisor combatAdvisor() { return advisor; }
	public FixtureSnapshot snapshot() { return snap; }
	public Registry registry() { return registry; }
	public R02Assets assets() { return R02Assets.none(); }
	public FixtureClock clock() { return new FixtureClock(java.time.Instant.EPOCH); }
	public Appearance appearance() { return Appearance.DEFAULTS; }
	public Subscription onSnapshot(Consumer<FixtureSnapshot> c) { return () -> {}; }
	public Subscription onAppearance(Consumer<Appearance> c) { return () -> {}; }
	public void navigate(RouteId id) { }
	public void navigate(RouteId id, RouteRequest.Param p, String key) { }
	public void dispatch(FixtureAction action) { }

	private static Component find(Container parent,String name) {
		for (Component child : parent.getComponents()) {
			if (name.equals(child.getName())) return child;
			if (child instanceof Container) {
				Component c = find((Container)child,name);
				if (c != null) return c;
			}
		}
		return null;
	}
	private void click(String key) throws Exception {
		for (int n=0; n<100; n++) {
			boolean[] done = {false};
			SwingUtilities.invokeAndWait(() -> {
				Component c = find(panel,key);
				if (c instanceof JButton && c.isEnabled()) {
					((JButton)c).doClick(0);
					done[0] = true;
				}
			});
			if (done[0]) return;
			Thread.sleep(40);
		}
		throw new AssertionError(key);
	}
	public static void main(String[] args) throws Exception {
		CombatCatalog catalog = CombatCatalog.bundled();
		var dir = Files.createTempDirectory("tpt-controls-");
		var ctx = new OutfitControlsTest();
		var store = new OutfitterRecovery.Storage(dir);
		ctx.advisor = BurrowCombatAdvisor.usingFiles((a,b)->{},store);
		try {
			SwingUtilities.invokeAndWait(() -> {
				ctx.prefs.remember(ctx.snap.scope(),"zulrah");
				ctx.panel = new OutfitPanel(ctx,catalog);
				JComboBox<?> source = (JComboBox<?>)find(ctx.panel,"outfit-source");
				if (source.getSelectedItem()!=OutfitPanel.Source.BANK || source.getItemCount()!=2)
					throw new AssertionError("source");
				source.setSelectedItem(OutfitPanel.Source.CUSTOM);
			});
			ctx.click("outfit-save-current");
			CombatAdvisor.Loadouts saved = OutfitterRecovery.await(done -> ctx.advisor.loadouts(ctx.snap,done));
			if (saved.all.size()!=1 || !saved.all.get(0).encounter.equals("Zulrah")) throw new AssertionError("capture");
			OutfitterRecovery.compare(OutfitterRecovery.setup("Zulrah").inventory,saved.all.get(0).inventory);
			SwingUtilities.invokeAndWait(() -> {
				if (find(ctx.panel,"outfit-save-wiki")!=null) throw new AssertionError("Wiki exposure");
			});
			System.out.println("PASS live-scope panel control to isolated advisor save and restore");
		} finally {
			SwingUtilities.invokeAndWait(() -> { if(ctx.panel!=null)ctx.panel.dispose(); });
			ctx.advisor.close();
			try (var entries = Files.list(dir)) {
				for (var file : (Iterable<java.nio.file.Path>)entries::iterator) Files.delete(file);
			}
			Files.delete(dir);
		}
	}
}
