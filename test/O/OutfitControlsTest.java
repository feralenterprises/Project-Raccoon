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
	private final BankPreparation.Live board = new BankPreparation.Live();
	public BankPreparation.Board bankPreparation() { return board; }
	private FixtureSnapshot snap = OutfitterRecovery.account(OutfitterRecovery.A);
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
	private static boolean showsMagic(Container parent) {
		for (Component c : parent.getComponents()) {
			if (c instanceof com.feralenterprises.raccoon.ui.component.TextBlock
				&& "Magic".equals(((com.feralenterprises.raccoon.ui.component.TextBlock)c).text())) return true;
			if (c instanceof Container && showsMagic((Container)c)) return true;
		}
		return false;
	}

	/** Same advisor, same bank. A policy change alone must retire cached escape switches. */
	private void scorpia(CombatCatalog catalog) throws Exception {
		var now = java.time.Instant.now();
		Map<Integer,Long> items = new HashMap<>();
		for (int id : new int[]{4091,4093,4708,12002,11791,6889,7462,4097,12601,2412,1523,11941,
			2503,2497,24598,6685,12625}) items.put(id,10L);
		for (int id : new int[]{29784,24607,24589,554,556,21880}) items.put(id,10000L);
		var builder = FixtureSnapshot.builder(snap.scope()).membersWorld(Evidence.verified(true,now,"test"))
			.bankOpen(Evidence.verified(true,now,"test"))
			.container(new ContainerObservation(com.feralenterprises.raccoon.playtest.r02.fixture.Container.BANK,
				ContainerState.CURRENT,now,"test",items));
		for (String skill : AccountSkills.ALL) builder.skill(skill,new SkillObservation(Evidence.count(95,now,"test"),Evidence.unknown()));
		builder.quest("Desert Treasure I",Evidence.verified(QuestState.COMPLETE,now,"test"));
		var account = builder.build();
		var risk = gg.feral.burrow.core.WildernessDeathRisk.standardRules();
		for (boolean on : new boolean[]{true,false}) {
			SwingUtilities.invokeAndWait(() -> {
				panel.dispose();
				board.retract();
				snap = account;
				gg.feral.burrow.core.WildernessBestInBankPolicy.enable(risk,on);
				prefs.remember(snap.scope(),"scorpia");
				panel = new OutfitPanel(this,catalog);
			});
			for (int i=0; i<500 && board.current(snap.scope().account())==null; i++) Thread.sleep(40);
			SwingUtilities.invokeAndWait(() -> {
				var offered = board.current(snap.scope().account());
				assert offered!=null : "No Scorpia bank layout";
				assert offered.preparation.label.startsWith("Scorpia · Magic · Best in Bank") : offered.preparation.label;
				assert showsMagic(panel);
				int[] grid = offered.preparation.outfit();
				// The three spell rune stacks leave room for only the stronger of the two switches.
				assert Arrays.stream(grid).anyMatch(v -> v==2503)==on : Arrays.toString(grid);
				assert Arrays.stream(grid).noneMatch(v -> v==2497);
				for (int id : new int[]{29784,1523,554,556,21880}) assert Arrays.stream(grid).anyMatch(v -> v==id);
			});
		}
		System.out.println("PASS Scorpia equipment, bank heading and same-bank Wilderness setting change");
	}

	public static void main(String[] args) throws Exception {
		gg.feral.burrow.gearlab.TptOptimizerBridge.useGson(new com.google.gson.Gson());
		CombatCatalog catalog = CombatCatalog.bundled();
		var dir = Files.createTempDirectory("tpt-controls-");
		var ctx = new OutfitControlsTest();
		var store = new OutfitterRecovery.Storage(dir);
		ctx.advisor = BurrowCombatAdvisor.usingFiles((a,b)->{},store);
		try {
			SwingUtilities.invokeAndWait(() -> {
				var scorpia = catalog.encounter("scorpia");
				String style = OutfitPanel.defaultStyle(scorpia, true, s -> ctx.advisor.supports("Scorpia", s));
				assert "Magic".equals(CombatCatalog.styleName(style)) : style;
				assert OutfitPanel.defaultStyle(scorpia, false, s -> true).isEmpty();
				assert OutfitPanel.defaultStyle(scorpia, true, s -> false).isEmpty();
				assert OutfitPanel.defaultStyle(catalog.encounter("kalphite-queen"), true, s -> true).isEmpty();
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
			ctx.scorpia(catalog);
			System.out.println("PASS live-scope panel control to isolated advisor save and restore");
		} finally {
			SwingUtilities.invokeAndWait(() -> { if(ctx.panel!=null)ctx.panel.dispose(); });
			ctx.advisor.close();
			gg.feral.burrow.core.WildernessBestInBankPolicy.disable();
			try (var entries = Files.list(dir)) {
				for (var file : (Iterable<java.nio.file.Path>)entries::iterator) Files.delete(file);
			}
			Files.delete(dir);
		}
	}
}
