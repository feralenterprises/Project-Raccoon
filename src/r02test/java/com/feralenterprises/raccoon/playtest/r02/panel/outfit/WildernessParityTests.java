package com.feralenterprises.raccoon.playtest.r02.panel.outfit;

import com.feralenterprises.raccoon.playtest.r02.assembly.R02Composition;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.ImportedLoot;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.ArchiveRecord;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures;
import com.feralenterprises.raccoon.playtest.r02.panel.chronicle.ChroniclePanels;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatEvidence;
import com.feralenterprises.raccoon.playtest.r02.shared.R02Assets;
import com.feralenterprises.raccoon.playtest.r02.shared.WildernessSafety;
import com.feralenterprises.raccoon.playtest.r02.shared.WildernessSafety.Exposure;
import com.feralenterprises.raccoon.playtest.r02.shared.WildernessSafety.OwnedPlanning;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.component.Expandable;
import com.feralenterprises.raccoon.ui.component.RButton;
import com.feralenterprises.raccoon.ui.component.TextBlock;
import com.feralenterprises.raccoon.ui.component.TextFit;
import com.feralenterprises.raccoon.ui.component.SegmentedSelector;
import com.feralenterprises.raccoon.ui.r02.R02Look;
import com.feralenterprises.raccoon.ui.r02.R02Skin;
import com.feralenterprises.raccoon.ui.r02.art.ArtCache;
import com.feralenterprises.raccoon.ui.r02.art.ArtIndex;
import com.feralenterprises.raccoon.ui.r02.env.AmbientClock;
import com.feralenterprises.raccoon.ui.r02.env.EnvironmentCatalog;
import com.feralenterprises.raccoon.ui.r02.env.RouteBackdrops;
import com.feralenterprises.raccoon.ui.r02.type.R02FontSource;
import com.feralenterprises.raccoon.ui.r02.type.R02Type;
import com.feralenterprises.raccoon.ui.shell.RaccoonShell;
import com.feralenterprises.raccoon.ui.shell.RouteRequest;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import com.feralenterprises.raccoon.ui.theme.TextScale;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Component;
import java.awt.Container;
import java.lang.reflect.Constructor;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JComboBox;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;

/** Synthetic catalog rows drive the real routes without relying on private review assets. */
public final class WildernessParityTests {
	private static final List<String> FAILURES = new ArrayList<>();
	private static int checks;

	public static void main(String[] args) throws Exception {
		policy();
		CombatCatalog catalog = catalog();
		SwingUtilities.invokeAndWait(() -> {
			panels(catalog);
			chronicleEvidence(catalog);
		});
		delayedPlans(catalog);
		bestInBankRender(catalog);
		updatingWhilePlanning(catalog);
		updatingFenceTransitions();
		updatingNeverCrossesEligibility(catalog);
		bankModes(catalog);
		bankPreparation(catalog);
		bib002Integration(catalog);
		switchLimits(catalog);
		combatStyleSelection(catalog);
		wildernessChecks(catalog);
		for (String failure : FAILURES) System.err.println("FAIL " + failure);
		if (!FAILURES.isEmpty()) throw new AssertionError(FAILURES.size() + " of " + checks + " Wilderness parity checks failed");
		System.out.println("WildernessParityTests: " + checks + " passed");
	}

	private static void chronicleEvidence(CombatCatalog catalog) {
		FixtureDispatcher dispatcher = new FixtureDispatcher(TestFixtures.registry(), TestFixtures.clock());
		R02Composition composition = composition(catalog, dispatcher);
		int generation = dispatcher.bind();
		Instant at = Instant.parse("2026-12-02T12:00:00Z");
		ArchiveRecord mixed = new ArchiveRecord("mixed", null, null, "Mixed session", ArchiveRecord.Kind.COMBAT, at,
			Evidence.unknown(), Evidence.unknown(), Evidence.count(8, at, "Game"), Evidence.unknown(), "Kills",
			Evidence.unknown(), Evidence.verified(Map.of(995, 100L, 379, 90L), at, "Loot Tracker"), Evidence.unknown(), null,
			Map.of(), Map.of("vorkath", 3L, "zulrah", 5L),
			Map.of("NPC / Vorkath", Map.of(995, 100L), "NPC / Zulrah", Map.of(379, 90L)),
			Map.of(995, "Coins", 379, "Cross-session item"), Map.of("vorkath", 3L, "zulrah", 5L), Map.of());
		FixtureSnapshot snapshot = FixtureSnapshot.builder(AccountScope.of("live-aaaaaaaaaaaa", 1)).generation(generation).revision(1)
			.officialKc("vorkath", Evidence.count(48, at, "Hiscores"))
			.nativeCount("page:vorkath:pb-ms", Evidence.quantity(1800, at, "Game log"))
			.combatAchievement(new FixtureSnapshot.CombatAchievement(1, "Observed task title", "Vorkath", 3, Evidence.unknown()))
			.cataloguedCollectionPage("Bosses:10", new FixtureSnapshot.CollectionPage("Bosses", "Vorkath",
				Map.of(995, Evidence.verified(true, at, "Log"), 379, Evidence.verified(false, at, "Log"),
					4151, Evidence.stale(false, at, "Old Log"))))
			.collectionQuantity(995, Evidence.count(2, at, "Game log"))
			.archive(Evidence.verified(true, at, "Sessions"), List.of(mixed))
			.importedLoot(List.of(new ImportedLoot("npc-vorkath", "NPC", "Vorkath", 9L, Map.of(995, 60L))))
			.build();
		composition.start(snapshot);
		try {
			composition.navigator().navigate(RouteRequest.of("chronicle", RouteRequest.Param.ENCOUNTER, "vorkath"));
			var page = composition.shell().currentHost().content();
			check("Chronicle uses scoped lifetime KC, per-boss mixed-session kills and native PB",
				contains(page, "Official KC: 48") && contains(page, "Recorded trip kills: 3") && contains(page, "Personal best: 1.80 s"));
			check("unread combat tasks render without throwing", contains(page, "Observed task title") && contains(page, "Hard · Unknown"));
			SegmentedSelector tabs = (SegmentedSelector) find(page, "chronicle-tabs");
			tabs.setSelected(1);
			check("Chronicle distinguishes Collection Log quantities, recorded loot and imported aggregates",
				contains(page, "Obtained × 2") && contains(page, "· Missing") && contains(page, "· Unknown")
					&& contains(page, "Coins × 100") && contains(page, "Coins × 60") && !contains(page, "Cross-session item"));
			for (int width : new int[] {225, 263, 280}) {
				page.setSize(width, 900);
				layoutChronicle(page);
				check("Chronicle controls fit at " + width + "px", controlsFit(page));
			}
			tabs.setSelected(2);
			check("mixed sessions link to Files with exact boss counts", find(page, "chronicle-trip-mixed") != null
				&& contains(page, "3 kills") && contains(page, "9 Loot Tracker encounters"));
		} finally {
			composition.dispose();
		}
	}

	private static void layoutChronicle(Container container) {
		container.doLayout();
		for (Component child : container.getComponents()) {
			if (child.isVisible() && child instanceof Container) layoutChronicle((Container) child);
		}
	}

	private static boolean controlsFit(Container container) {
		for (Component child : container.getComponents()) {
			if (!child.isVisible()) continue;
			if (child instanceof TextFit && child.getWidth() > 0 && !((TextFit) child).textFits(child.getWidth())) return false;
			if (child instanceof Container && !controlsFit((Container) child)) return false;
		}
		return true;
	}

	private static CombatCatalog catalog() throws Exception {
		Constructor<CombatCatalog.Encounter> row = CombatCatalog.Encounter.class.getDeclaredConstructor(Map.class, Map.class, List.class);
		row.setAccessible(true);
		Map<String, CombatCatalog.Encounter> entries = new LinkedHashMap<>();
		for (String[] e : new String[][] {
			{"vorkath", "Vorkath", "Regular"}, {"zulrah", "Zulrah", "Regular"},
			{"king-black-dragon", "King Black Dragon", "Wilderness access"},
			{"artio", "Artio", "Wilderness"}, {"callisto", "Callisto", "Wilderness"},
			{"spindel", "Spindel", "Wilderness"}, {"venenatis", "Venenatis", "Wilderness"},
			{"calvarion", "Calvar’ion", "Wilderness"}, {"vetion", "Vet'ion", "Wilderness"},
			{"chaos-elemental", "Chaos Elemental", "Wilderness"}, {"chaos-fanatic", "Chaos Fanatic", "Wilderness"},
			{"scorpia", "Scorpia", "Wilderness"}, {"crazy-archaeologist", "Crazy archaeologist", "Wilderness"}
		}) {
			entries.put(e[0], row.newInstance(Map.of("key", e[0], "name", e[1], "group", e[2], "kitStyle", "ranged", "kits", Map.of()),
				Map.of("strategyReference", e[0].equals("zulrah") ? Map.of("approaches", List.of("ranged", "magic")) : Map.of()), List.of("Unrated")));
		}
		Constructor<CombatCatalog> constructor = CombatCatalog.class.getDeclaredConstructor(Map.class, Map.class, FrozenCombatArt.class);
		constructor.setAccessible(true);
		return constructor.newInstance(entries, Map.of(), FrozenCombatArt.NONE);
	}

	private static void policy() {
		AccountScope account = AccountScope.of("live-aaaaaaaaaaaa", 1);
		FixtureSnapshot snapshot = FixtureSnapshot.builder(account).generation(3).revision(2).build();
		WildernessSafety.Result kbd = WildernessSafety.boss(snapshot, "KBD", "Regular");
		check("known approach takes precedence over a conflicting category", kbd.exposure == Exposure.WILDERNESS_APPROACH);
		check("all alternate apostrophe spellings agree", WildernessSafety.boss(snapshot, "Vet’ion", null).exposure
			== WildernessSafety.boss(snapshot, "Vet'ion", null).exposure);
		check("unknown boss remains blocked", WildernessSafety.boss(snapshot, "New boss", null).ownedPlanning
			== OwnedPlanning.UNKNOWN_ENCOUNTER);
		check("future Wilderness activity stays reference-only", WildernessSafety.activity(snapshot, "wilderness-slayer-magic").ownedPlanning
			== OwnedPlanning.ACTIVITY_REFERENCE_ONLY);
		check("unknown activity is denied", WildernessSafety.activity(snapshot, "new-activity").ownedPlanning
			== OwnedPlanning.UNKNOWN_ENCOUNTER);
		check("bank permission requires scoped death evidence", kbd.ownedPlanning == OwnedPlanning.NEEDS_SCOPED_DEATH_EVIDENCE);
		check("projection identifies its own snapshot", kbd.matches(snapshot));
		for (FixtureSnapshot other : List.of(
			FixtureSnapshot.builder(AccountScope.of("live-bbbbbbbbbbbb", 1)).generation(3).revision(2).build(),
			FixtureSnapshot.builder(AccountScope.of("live-aaaaaaaaaaaa", 2)).generation(3).revision(2).build(),
			FixtureSnapshot.builder(account).generation(3).revision(3).build(),
			FixtureSnapshot.builder(account).generation(4).revision(2).build())) {
			check("foreign or stale result cannot match scope/generation/revision", !kbd.matches(other));
		}
	}

	private static void panels(CombatCatalog catalog) {
		Registry registry = new Registry(List.of(), List.of());
		FixtureDispatcher dispatcher = new FixtureDispatcher(registry, TestFixtures.clock());
		R02Composition composition = composition(catalog, dispatcher);
		int[] requests = {0};
		composition.setCombatAdvisor(new CombatAdvisor() {
			@Override public boolean supports(String name, String style) { return true; }
			@Override public void bestInBank(com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot snapshot,
					String name, String style, java.util.function.Consumer<Plan> ready) {
				requests[0]++;
				ready.accept(BestInBankSlotsTests.plan("Unexpected owned plan", ""));
			}
		});
		dispatcher.bind();
		composition.start(BestInBankSlotsTests.live("live-aaaaaaaaaaaa", Map.of(9185, 1L), Map.of(), 70, 1000));
		try {
			for (CombatCatalog.Encounter encounter : catalog.encounters()) {
				boolean wild = !"Regular".equals(encounter.category);
				boolean travel = encounter.key.equals("king-black-dragon");
				composition.navigator().navigate(RouteRequest.of("outfit", RouteRequest.Param.ENCOUNTER, encounter.key));
				Component page = composition.shell();
				String warning = travel ? "PvP risk on approach" : "Wilderness · PvP risk";
				check(encounter.key + " Outfitter warning", checkWarning(page, warning, wild));
				if (travel) {
					Expandable detail = (Expandable) find(page, "wilderness-details");
					check("KBD cautions start collapsed", !contains(page, "lair is outside"));
					detail.setExpanded(true);
					check("KBD disclosure distinguishes lair and approach", contains(page, "lair is outside the Wilderness"));
					detail.setExpanded(false);
				}
				chooseSource(page, 0);
				JComboBox<?> source = (JComboBox<?>) find(page, "outfit-source");
				int before = requests[0];
				source.setSelectedIndex(1);
				check(encounter.key + " restricted source has a visible reason", contains(page, "Best in Bank is off") == wild);
				check(encounter.key + " restricted source never calls advisor", requests[0] - before == (wild ? 0 : 1));
				source.setSelectedIndex(0);
				composition.navigator().navigate(RouteRequest.of("chronicle", RouteRequest.Param.ENCOUNTER, encounter.key));
				check(encounter.key + " Chronicle matches Outfitter warning", checkWarning(page, warning, wild));
			}
			composition.navigator().navigate(RouteRequest.of("outfit", RouteRequest.Param.ENCOUNTER, "vorkath"));
			Component page = composition.shell();
			((JComboBox<?>) find(page, "outfit-source")).setSelectedIndex(1);
			JComboBox<?> bankSource = (JComboBox<?>) find(page, "outfit-source");
			int beforeMovement = requests[0];
			check("WASD on closed Gear Source keeps Best in Bank and its planning request",
				!bankSource.selectWithKeyChar('w') && !bankSource.selectWithKeyChar('a') && !bankSource.selectWithKeyChar('s')
					&& !bankSource.selectWithKeyChar('d') && bankSource.getSelectedIndex() == 1 && requests[0] == beforeMovement);
			check("camera arrows on closed Gear Source do not select or open an option",
				!closedSourceArrow(bankSource, java.awt.event.KeyEvent.VK_UP)
					&& !closedSourceArrow(bankSource, java.awt.event.KeyEvent.VK_DOWN)
					&& bankSource.getSelectedIndex() == 1 && requests[0] == beforeMovement);
			int beforeActivity = requests[0];
			selectEncounter(page, WildernessSafety.WILDERNESS_SLAYER);
			JComboBox<?> source = (JComboBox<?>) find(page, "outfit-source");
			check("Wilderness Slayer has only the reference source", source.getItemCount() == 1
				&& requests[0] == beforeActivity);
			check("activity shares the encounter selector", visible(find(page, "outfit-encounter"))
				&& find(page, "outfit-wilderness-slayer") == null && find(page, "outfit-return-boss") == null);
			check("activity keeps the existing 11 equipment and 28 inventory slots",
				((Container) find(page, "outfit-paperdoll")).getComponentCount() == 11
				&& ((Container) find(page, "outfit-inventory")).getComponentCount() == 28);
			check("Wilderness Slayer renders short preparation notes", contains(page, "teleport depth")
				&& contains(page, "ether"));
			selectEncounter(page, "vorkath");
			check("selector returns to the regular boss", find(page, "outfit-source") != null
				&& find(page, "wilderness-warning") == null);
			composition.navigator().navigate(RouteRequest.of("outfit", RouteRequest.Param.ENCOUNTER, WildernessSafety.WILDERNESS_SLAYER));
			check("typed activity route uses the same guard", checkWarning(page, "Wilderness · PvP risk", true)
				&& ((JComboBox<?>) find(page, "outfit-source")).getItemCount() == 1);

		} finally {
			composition.dispose();
		}
	}

	private static boolean closedSourceArrow(JComboBox<?> source, int code) {
		var event = new java.awt.event.KeyEvent(source, java.awt.event.KeyEvent.KEY_PRESSED, 0, 0, code,
			java.awt.event.KeyEvent.CHAR_UNDEFINED);
		try {
			var binding = source.getClass().getDeclaredMethod("processKeyBinding", javax.swing.KeyStroke.class,
				java.awt.event.KeyEvent.class, int.class, boolean.class);
			binding.setAccessible(true);
			return (Boolean) binding.invoke(source, javax.swing.KeyStroke.getKeyStrokeForEvent(event), event,
				javax.swing.JComponent.WHEN_FOCUSED, true);
		} catch (ReflectiveOperationException failure) {
			throw new AssertionError(failure);
		}
	}

	private static R02Composition composition(CombatCatalog catalog, FixtureDispatcher dispatcher) {
		return composition(catalog, dispatcher, null);
	}

	private static R02Composition composition(CombatCatalog catalog, FixtureDispatcher dispatcher, R02Look look) {
		UiContext ui = new UiContext(look == null ? new DefaultFontSource() : new R02FontSource(look.skin.type), new AssetProvider() {
			@Override public java.awt.image.BufferedImage art(com.feralenterprises.raccoon.ui.asset.ArtKey key) { return null; }
			@Override public java.awt.image.BufferedImage nativeSprite(com.feralenterprises.raccoon.ui.asset.NativeSprite key, Runnable ready) { return null; }
			@Override public java.awt.image.BufferedImage item(int id, int quantity, Runnable ready) { return null; }
			@Override public String provenance() { return "Synthetic Wilderness test"; }
		});
		if (look != null) ui.setLook(look);
		return new R02Composition(ui, dispatcher, R02Assets.none(),
			List.of(OutfitPanels.registration(catalog), ChroniclePanels.registration(catalog),
				com.feralenterprises.raccoon.playtest.r02.panel.settings.SettingsPanels.registration(dispatcher)));
	}

	private static void delayedPlans(CombatCatalog catalog) throws Exception {
		String account = "live-aaaaaaaaaaaa";
		FixtureDispatcher dispatcher = new FixtureDispatcher(new Registry(List.of(), List.of()), TestFixtures.clock());
		List<Consumer<CombatAdvisor.Plan>> callbacks = new ArrayList<>();
		List<String> requests = new ArrayList<>();
		R02Composition[] holder = new R02Composition[1];
		SwingUtilities.invokeAndWait(() -> {
			R02Composition c = composition(catalog, dispatcher);
			holder[0] = c;
			c.setCombatAdvisor(new CombatAdvisor() {
				@Override public boolean supports(String name, String style) { return true; }
				@Override public void bestInBank(FixtureSnapshot snapshot, String name, String style, Consumer<Plan> ready) {
					requests.add(name);
					callbacks.add(ready);
				}
				@Override public boolean storesLoadouts() { return true; }
				@Override public void loadouts(FixtureSnapshot snapshot, Consumer<Loadouts> ready) {
					SwingUtilities.invokeLater(() -> ready.accept(new Loadouts(snapshot.scope().account(), true, false, "", List.of())));
				}
			});
			dispatcher.bind();
			c.start(BestInBankSlotsTests.live(account, Map.of(9185, 1L), Map.of(), 70, 1000));
			c.navigator().navigate(RouteRequest.of("outfit", RouteRequest.Param.ENCOUNTER, "vorkath"));
			chooseSource(c.shell(), 1);
			selectEncounter(c.shell(), "artio");
			chooseSource(c.shell(), 2);
			callbacks.get(0).accept(BestInBankSlotsTests.plan("Delayed prior boss", "Delayed pre-pot"));
		});
		try {
			SwingUtilities.invokeAndWait(() -> {
				R02Composition c = holder[0];
				Component page = c.shell();
				Component save = find(page, "outfit-save-bank");
				check("Wilderness Custom blocks pending owned plan and saving", requests.equals(List.of("Vorkath"))
					&& save instanceof AbstractButton && !save.isEnabled()
					&& !contains(page, "Delayed prior boss") && find(page, "outfit-prepot") == null);
				selectEncounter(page, "vorkath");
				chooseSource(page, 1);
				int last = callbacks.size() - 1;
				selectEncounter(page, WildernessSafety.WILDERNESS_SLAYER);
				check("activity cannot request or save owned gear", requests.stream().allMatch("Vorkath"::equals)
					&& find(page, "outfit-save-bank") == null && find(page, "outfit-prepot") == null);
				selectEncounter(page, "vorkath");
				chooseSource(page, 1);
				check("returning across an activity takes a fresh request", callbacks.size() == last + 2);
				callbacks.get(last).accept(BestInBankSlotsTests.plan("Delayed before activity", "Delayed pre-pot"));
			});
			SwingUtilities.invokeAndWait(() -> {
				R02Composition c = holder[0];
				check("pre-activity plan cannot replace the new boss request", !contains(c.shell(), "Delayed before activity"));
				check("new epoch is published", dispatcher.publish(FixtureSnapshot.builder(AccountScope.of(account, 2))
					.generation(1).revision(1).build()));
				c.navigator().navigate(RouteRequest.of("outfit", RouteRequest.Param.ENCOUNTER, "artio"));
				chooseSource(c.shell(), 2);
				callbacks.get(callbacks.size() - 1).accept(BestInBankSlotsTests.plan("Delayed previous login", "Delayed pre-pot"));
			});
			SwingUtilities.invokeAndWait(() -> {
				Component page = holder[0].shell();
				Component save = find(page, "outfit-save-bank");
				check("same account new epoch stays isolated", save instanceof AbstractButton && !save.isEnabled()
					&& !contains(page, "Delayed previous login") && find(page, "outfit-prepot") == null
					&& requests.stream().allMatch("Vorkath"::equals));
			});
		} finally {
			SwingUtilities.invokeAndWait(holder[0]::dispose);
		}
	}

	/**
	 * BIB-001.1 (Solis review of #30): the actual Outfitter selection and render path. A style with no archived Wiki
	 * kit is offered in Best in Bank when the planner supports it; a Viable alternative renders its owned equipment; an
	 * equipment problem (two-handed weapon with a shield) renders no kit and names the problem; readiness alone keeps
	 * the owned equipment and lists what to prepare.
	 */
	private static void bestInBankRender(CombatCatalog catalog) throws Exception {
		String account = "live-aaaaaaaaaaaa";
		FixtureDispatcher dispatcher = new FixtureDispatcher(new Registry(List.of(), List.of()), TestFixtures.clock());
		R02Composition[] holder = new R02Composition[1];
		SwingUtilities.invokeAndWait(() -> {
			R02Composition c = composition(catalog, dispatcher, readinessLook());
			holder[0] = c;
			c.setCombatAdvisor(new CombatAdvisor() {
				@Override public boolean supports(String name, String style) { return true; }
				@Override public void bestInBank(FixtureSnapshot snapshot, String name, String style, Consumer<Plan> ready) {
					SwingUtilities.invokeLater(() -> ready.accept(renderPlan(style)));
				}
			});
			dispatcher.bind();
			c.start(BestInBankSlotsTests.live(account, Map.of(11907, 1L, 4151, 1L), Map.of(), 70, 1000));
			c.navigator().navigate(RouteRequest.of("outfit", RouteRequest.Param.ENCOUNTER, "vorkath"));
			Component page = c.shell();
			chooseSource(page, 0);
			check("Wiki source: a style without an archived kit stays disabled", find(page, "outfit-style-magic") instanceof AbstractButton
				&& !((AbstractButton) find(page, "outfit-style-magic")).isEnabled());
			chooseSource(page, 1);
			AbstractButton magic = (AbstractButton) find(page, "outfit-style-magic");
			check("Best in Bank: the planner-supported style is offered without a Wiki kit", magic != null && magic.isEnabled());
			magic.doClick();
		});
		try {
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> {
				Component page = holder[0].shell();
				check("a Viable alternative renders its owned equipment", contains(page, "Viable alternative") && contains(page, "Magic")
					&& !contains(page, "Blocked:"));
				((AbstractButton) find(page, "outfit-style-melee")).doClick();
			});
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> {
				Component page = holder[0].shell();
				check("an equipment problem shows Not ready and no kit", contains(page, "× Not ready") && contains(page, "Unknown"));
				Component grid = find(page, "outfit-paperdoll");
				Component details = find(page, "outfit-plan-details");
				Component badge = find(page, "outfit-readiness");
				check("readiness shares the Equipment header and details follow the gear grid", contains(badge.getParent(), "Equipment")
					&& badge.getParent().getParent() == grid.getParent() && details.getParent() == grid.getParent()
					&& grid.getParent().getComponentZOrder(grid) + 1 == details.getParent().getComponentZOrder(details));
				((AbstractButton) find(page, "outfit-readiness-action")).doClick();
				check("the equipment action reveals the blocker", contains(page, "Blocked: Weapon"));
				readinessLayout(holder[0].shell());
				((AbstractButton) find(page, "outfit-style-ranged")).doClick();
			});
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> {
				Component page = holder[0].shell();
				check("readiness alone keeps the owned equipment and shows Not ready", contains(page, "× Not ready")
					&& !contains(page, "Prepare: Essential supply"));
				((AbstractButton) find(page, "outfit-readiness-action")).doClick();
				check("the readiness action reveals what to prepare", contains(page, "Prepare: Essential supply")
					&& contains(page, "best available owned equipment") && !contains(page, "Blocked:"));
			});
		} finally {
			SwingUtilities.invokeAndWait(holder[0]::dispose);
		}
	}

	private static void combatStyleSelection(CombatCatalog catalog) throws Exception {
		FixtureDispatcher dispatcher = new FixtureDispatcher(new Registry(List.of(), List.of()), TestFixtures.clock());
		List<List<String>> requests = new ArrayList<>();
		List<Consumer<CombatAdvisor.Plan>> callbacks = new ArrayList<>();
		R02Composition[] holder = new R02Composition[1];
		try {
			SwingUtilities.invokeAndWait(() -> {
				R02Composition c = composition(catalog, dispatcher);
				holder[0] = c;
				c.setCombatAdvisor(new CombatAdvisor() {
					@Override public boolean supports(String encounter, String style) { return true; }
					@Override public void bestInBank(FixtureSnapshot s, String encounter, String style, Consumer<Plan> ready) {
						bestInBank(s, encounter, List.of(style), Mode.BALANCED, ready);
					}
					@Override public List<List<String>> switchStyleCombinations(String encounter) {
						return "Zulrah".equals(encounter) ? List.of(List.of("magic", "ranged")) : List.of();
					}
					@Override public void bestInBank(FixtureSnapshot s, String encounter, List<String> styles, Mode mode, Consumer<Plan> ready) {
						requests.add(styles);
						callbacks.add(ready);
					}
				});
				dispatcher.bind();
				c.start(BestInBankSlotsTests.live("live-aaaaaaaaaaaa", Map.of(11907, 1L), Map.of(), 70, 1000));
				c.navigator().navigate(RouteRequest.of("outfit", RouteRequest.Param.ENCOUNTER, "zulrah"));
				chooseSource(c.shell(), 1);
				AbstractButton ranged = (AbstractButton) find(c.shell(), "outfit-style-ranged");
				AbstractButton magic = (AbstractButton) find(c.shell(), "outfit-style-magic");
				AbstractButton melee = (AbstractButton) find(c.shell(), "outfit-style-melee");
				check("style sprites use accessible names and Chronicle approaches", "Ranged".equals(ranged.getAccessibleContext().getAccessibleName())
					&& magic.getToolTipText() != null && magic.getToolTipText().contains("Boss Chronicle")
					&& (melee.getToolTipText() == null || !melee.getToolTipText().contains("Boss Chronicle")));
				magic.doClick();
				check("magic adds to ranged and requests one combined plan", requests.get(requests.size() - 1).equals(List.of("ranged", "magic"))
					&& ((AbstractButton) find(c.shell(), "outfit-style-ranged")).isSelected()
					&& ((AbstractButton) find(c.shell(), "outfit-style-magic")).isSelected());
				CombatAdvisor.Plan base = renderPlan("magic");
				CombatAdvisor.Plan combined = new CombatAdvisor.Plan(base.validity, base.status, base.headline, base.trust, base.method,
					base.gear, base.inventory, base.blockers, base.readiness, base.checks, base.shortages, null, List.of("Magic → Ranged"));
				callbacks.get(callbacks.size() - 1).accept(combined);
			});
			SwingUtilities.invokeAndWait(() -> {
				Component shell = holder[0].shell();
				check("the combined plan displays its gear swap instructions", find(shell, "outfit-gear-swaps") != null);
				((AbstractButton) find(shell, "outfit-style-magic")).doClick();
				check("clicking a selected style returns to the solo plan", requests.get(requests.size() - 1).equals(List.of("ranged"))
					&& !((AbstractButton) find(shell, "outfit-style-magic")).isSelected()
					&& find(shell, "outfit-gear-swaps") == null);
				((AbstractButton) find(shell, "outfit-style-melee")).doClick();
				check("an incompatible style opens its solo plan", requests.get(requests.size() - 1).equals(List.of("melee")));
			});
		} finally {
			if (holder[0] != null) SwingUtilities.invokeAndWait(holder[0]::dispose);
		}
	}

	private static R02Look readinessLook() {
		ArtIndex index = ArtIndex.parse("{\"schema\":\"raccoon-art-index/1\",\"entries\":[]}");
		String tokens = String.join(",", List.of("--ink", "--face", "--edge", "--light", "--shade", "--tint",
			"--metal", "--text", "--glint", "--accent", "--glow").stream().map(k -> "\"" + k + "\":\"#807060\"")
			.collect(java.util.stream.Collectors.toList()));
		R02Skin skin = new R02Skin(new ArtCache(index, p -> { throw new java.io.IOException("No test art"); },
			Runnable::run, 1, true), new R02Type(),
			EnvironmentCatalog.parse("{\"outfitter_by_boss\":{\"vorkath\":{\"tokens\":{" + tokens + "}}},\"activity_by_state\":{}}"),
			RouteBackdrops.parse("{\"$schema\":\"raccoon-route-backgrounds/1\",\"routes\":{}}"), new AmbientClock());
		return new R02Look(skin, Map.of());
	}

	private static void readinessLayout(RaccoonShell shell) {
		RButton action = (RButton) find(shell, "outfit-readiness-action");
		UiContext ui = action.context();
		int previousWidth = shell.contentWidth();
		try {
			for (TextScale scale : List.of(TextScale.DEFAULT, TextScale.LARGE)) {
				boolean bold = scale == TextScale.LARGE;
				ui.setTypography(scale, bold);
				for (int width : List.of(225, 263, 280)) {
					shell.setContentWidth(width);
					shell.setSize(shell.shellWidth(), 850);
					Component badge = find(shell, "outfit-readiness");
					Container header = badge.getParent();
					TextBlock heading = (TextBlock) find(header, "card-heading");
					Expandable details = (Expandable) find(shell, "outfit-plan-details");
					details.setExpanded(false);
					layout(shell);
					String at = width + " px " + scale + (bold ? " Bold" : " Regular");
					check(at + " Equipment heading and readiness badge fit side by side",
						heading.getHeight() >= heading.heightForWidth(heading.getWidth())
							&& badge.getX() >= heading.getX() + heading.getWidth()
							&& badge.getX() + badge.getWidth() <= header.getWidth()
							&& badge.getWidth() >= badge.getPreferredSize().width
							&& badge.getHeight() >= badge.getPreferredSize().height);
					check(at + " action and collapsed summary fit",
						action.getWidth() > 0 && details.getWidth() > 0 && action.getHeight() >= action.heightForWidth(action.getWidth()) && !details.expanded()
							&& details.getHeight() == details.heightForWidth(details.getWidth()));
					int collapsed = details.getHeight();
					action.doClick(0);
					layout(shell);
					check(at + " readiness action expands and lays out the blocker",
						details.expanded() && contains(details, "Blocked: Weapon")
							&& details.getHeight() > collapsed && details.getHeight() == details.heightForWidth(details.getWidth()));
				}
			}
		} finally {
			ui.setTypography(TextScale.DEFAULT, false);
			shell.setContentWidth(previousWidth);
		}
	}

	private static void layout(Container parent) {
		parent.doLayout();
		for (Component child : parent.getComponents()) if (child instanceof Container) layout((Container) child);
	}

	/**
	 * Native "prolonged Preparing" (2026-11-30): after a bank change the page showed only "Preparing" and Unknown slots
	 * until a multi-second plan finished. It keeps showing the previous result for the same account, login, boss and
	 * style, labelled as updating, with saving disabled; another account never sees it.
	 */
	private static void updatingWhilePlanning(CombatCatalog catalog) throws Exception {
		String account = "live-aaaaaaaaaaaa";
		FixtureDispatcher dispatcher = new FixtureDispatcher(new Registry(List.of(), List.of()), TestFixtures.clock());
		List<Consumer<CombatAdvisor.Plan>> callbacks = new ArrayList<>();
		R02Composition[] holder = new R02Composition[1];
		SwingUtilities.invokeAndWait(() -> {
			R02Composition c = composition(catalog, dispatcher);
			holder[0] = c;
			c.setCombatAdvisor(new CombatAdvisor() {
				@Override public boolean supports(String name, String style) { return true; }
				@Override public void bestInBank(FixtureSnapshot snapshot, String name, String style, Consumer<Plan> ready) { callbacks.add(ready); }
			});
			dispatcher.bind();
			c.start(BestInBankSlotsTests.live(account, Map.of(11907, 1L, 4151, 1L), Map.of(), 70, 1000));
			c.navigator().navigate(RouteRequest.of("outfit", RouteRequest.Param.ENCOUNTER, "vorkath"));
			chooseSource(c.shell(), 1);
			((AbstractButton) find(c.shell(), "outfit-style-magic")).doClick();
			callbacks.get(callbacks.size() - 1).accept(renderPlan("magic"));
		});
		try {
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> {
				check("updating: the first plan is shown", contains(holder[0].shell(), "Viable alternative"));
				// A bank change (one more whip): a new plan is requested and has not arrived yet.
				check("updating: the bank change is published", dispatcher.publish(revised(account, Map.of(11907, 1L, 4151, 2L), 2)));
			});
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> {
				Component page = holder[0].shell();
				Component save = find(page, "outfit-save-bank");
				check("updating: the previous result stays visible, labelled, while the new plan is prepared",
					contains(page, "Updating") && contains(page, "Magic") && !contains(page, "Preparing Best in Bank"));
				check("updating: an outdated result can never be saved", !(save instanceof AbstractButton) || !save.isEnabled());
				check("updating: a new request was made for the new evidence", callbacks.size() >= 2);
				// Another account appears: nothing of the first account is shown.
				dispatcher.publish(BestInBankSlotsTests.live("live-bbbbbbbbbbbb", Map.of(11907, 1L), Map.of(), 70, 1000));
			});
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> {
				Component page = holder[0].shell();
				check("updating: another account never sees the previous account's result",
					!contains(page, "Updating") && !contains(page, "Viable alternative"));
			});
		} finally {
			SwingUtilities.invokeAndWait(holder[0]::dispose);
		}
	}

	/**
	 * BIB-003 objectives (owner decision 2026-11-30): DPS, Balanced and Defensive, chosen in the Outfitter and kept per
	 * account and boss; Balanced for a boss not yet chosen; no account-wide control in Settings. The Outfitter plans only
	 * for the known objective, and a change retires the shown plan (never shown as updating, never saved).
	 */
	private static void bankModes(CombatCatalog catalog) throws Exception {
		String a = "live-aaaaaaaaaaaa", b = "live-bbbbbbbbbbbb";
		FixtureDispatcher dispatcher = new FixtureDispatcher(new Registry(List.of(), List.of()), TestFixtures.clock());
		List<Consumer<CombatAdvisor.Plan>> callbacks = new ArrayList<>();
		List<String> requested = new ArrayList<>(), reads = new ArrayList<>(), saved = new ArrayList<>();
		Map<String, CombatAdvisor.Mode> objectives = new java.util.HashMap<>(Map.of(a + "|Vorkath", CombatAdvisor.Mode.DPS));
		java.util.Set<String> loaded = new java.util.HashSet<>();
		R02Composition[] holder = new R02Composition[1];
		SwingUtilities.invokeAndWait(() -> {
			R02Composition c = composition(catalog, dispatcher);
			holder[0] = c;
			c.setCombatAdvisor(new CombatAdvisor() {
				@Override public boolean supports(String name, String style) { return true; }
				@Override public void bestInBank(FixtureSnapshot snapshot, String name, String style, Consumer<Plan> ready) {
					requested.add(snapshot.scope().account() + " 4-arg"); callbacks.add(ready);
				}
				@Override public void bestInBank(FixtureSnapshot snapshot, String name, String style, Mode mode, Consumer<Plan> ready) {
					requested.add(snapshot.scope().account() + " " + name + " " + mode); callbacks.add(ready);
				}
				@Override public boolean storesSettings() { return true; }
				@Override public Mode objective(String account, String encounter) {
					return loaded.contains(account) ? objectives.getOrDefault(account + "|" + encounter, Mode.BALANCED) : null;
				}
				@Override public void loadObjectives(FixtureSnapshot snapshot, Runnable done) {
					String key = snapshot.scope().account();
					reads.add(key);
					SwingUtilities.invokeLater(() -> { loaded.add(key); done.run(); });
				}
				@Override public void setObjective(FixtureSnapshot snapshot, String encounter, Mode mode, Runnable done) {
					objectives.put(snapshot.scope().account() + "|" + encounter, mode);
					saved.add(snapshot.scope().account() + " " + encounter + " " + mode);
					SwingUtilities.invokeLater(done);
				}
			});
			dispatcher.bind();
			c.start(BestInBankSlotsTests.live(a, Map.of(11907, 1L, 4151, 1L), Map.of(), 70, 1000));
			c.navigator().navigate(RouteRequest.of("outfit", RouteRequest.Param.ENCOUNTER, "vorkath"));
			chooseSource(c.shell(), 1);
			((AbstractButton) find(c.shell(), "outfit-style-magic")).doClick();
		});
		try {
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> {
				check("objectives: nothing is planned before the account's choices are read", reads.contains(a));
				check("objectives: the plan is requested for this boss's saved objective", requested.contains(a + " Vorkath DPS") && !requested.contains(a + " 4-arg"));
				callbacks.get(callbacks.size() - 1).accept(renderPlan("magic"));
			});
			SwingUtilities.invokeAndWait(() -> { });
			int before = requested.size();
			SwingUtilities.invokeAndWait(() -> {
				Component page = holder[0].shell();
				check("objectives: the DPS plan is shown", contains(page, "Viable alternative"));
				Component objective = find(page, "outfit-objective");
				check("objectives: the Outfitter offers the objective for this boss", objective instanceof JComboBox && visible(objective));
				check("objectives: DPS, Balanced and Defensive", objective instanceof JComboBox && ((JComboBox<?>) objective).getItemCount() == 3);
				check("objectives: the saved choice is shown", objective instanceof JComboBox && ((JComboBox<?>) objective).getSelectedItem() == CombatAdvisor.Mode.DPS);
				check("objectives: explained", contains(find(page, "outfit-objective-detail"), "DPS: the highest damage"));
				if (objective instanceof JComboBox) ((JComboBox<?>) objective).setSelectedIndex(2);
			});
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> {
				Component page = holder[0].shell();
				check("objectives: the choice is saved for this account and boss only", saved.equals(List.of(a + " Vorkath DEFENSIVE")));
				check("objectives: a Defensive plan is requested after the change", requested.subList(before, requested.size()).contains(a + " Vorkath DEFENSIVE"));
				check("objectives: the DPS plan is retired, not shown or updating", !contains(page, "Viable alternative") && !contains(page, "Updating"));
				check("objectives: Defensive is explained", contains(find(page, "outfit-objective-detail"), "Defensive: the most defence"));
				Component save = find(page, "outfit-save-bank");
				check("objectives: nothing from the other objective can be saved", !(save instanceof AbstractButton) || !save.isEnabled());
				// Settings has no account-wide objective (no global override).
				holder[0].shell().header().settings().doClick(0);
				((AbstractButton) find(holder[0].shell(), "settings-tracking")).doClick(0);
				((Expandable) find(holder[0].shell(), "settings-best-in-bank")).setExpanded(true);
				check("objectives: Settings has no account-wide objective control", find(holder[0].shell(), "settings-best-in-bank-mode") == null);
				check("objectives: Settings says where the objective is chosen", contains(holder[0].shell(), "chosen for each boss in the Outfitter"));
				dispatcher.publish(BestInBankSlotsTests.live(b, Map.of(11907, 1L), Map.of(), 70, 1000));
			});
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> {
				holder[0].navigator().navigate(RouteRequest.of("outfit", RouteRequest.Param.ENCOUNTER, "vorkath"));
				chooseSource(holder[0].shell(), 1);
				((AbstractButton) find(holder[0].shell(), "outfit-style-magic")).doClick();
			});
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> {
				check("objectives: another account reads its own choices", reads.contains(b));
				check("objectives: a boss another account never chose is Balanced", requested.contains(b + " Vorkath BALANCED")
					&& !requested.contains(b + " Vorkath DEFENSIVE") && !requested.contains(b + " Vorkath DPS"));
				check("objectives: the first account's choice is untouched and nothing else is saved",
					objectives.get(a + "|Vorkath") == CombatAdvisor.Mode.DEFENSIVE && saved.size() == 1);
			});
		} finally {
			SwingUtilities.invokeAndWait(holder[0]::dispose);
		}
		// Without stored choices (REVIEW, demo): no control; Settings states Balanced.
		FixtureDispatcher review = new FixtureDispatcher(new Registry(List.of(), List.of()), TestFixtures.clock());
		SwingUtilities.invokeAndWait(() -> {
			R02Composition c = composition(catalog, review);
			try {
				review.bind();
				c.start(BestInBankSlotsTests.live(a, Map.of(11907, 1L), Map.of(), 70, 1000));
				c.navigator().navigate(RouteRequest.of("outfit", RouteRequest.Param.ENCOUNTER, "vorkath"));
				chooseSource(c.shell(), 1);
				check("objectives: no stored choices, no objective control", find(c.shell(), "outfit-objective") == null);
				c.shell().header().settings().doClick(0);
				((AbstractButton) find(c.shell(), "settings-tracking")).doClick(0);
				((Expandable) find(c.shell(), "settings-best-in-bank")).setExpanded(true);
				check("objectives: no stored choices states Balanced", contains(c.shell(), "Optimization objective: Balanced"));
			} finally { c.dispose(); }
		});
	}

	/** A live reading with chosen world, Attack level and bank state, same account and login (scope epoch 1). */
	private static FixtureSnapshot observed(String key, Map<Integer, Long> bank, Boolean members, int attack, long revision) {
		com.feralenterprises.raccoon.playtest.r02.host.LiveObservation.Builder b =
			com.feralenterprises.raccoon.playtest.r02.host.LiveObservation.builder(key, BestInBankSlotsTests.T).displayName("Feralologist");
		for (String k : com.feralenterprises.raccoon.playtest.r02.fixture.AccountSkills.ALL)
			b.skill(k.toUpperCase(java.util.Locale.ROOT), k.equals("attack") ? attack : 70, k.equals("woodcutting") ? 1000 : 737_627L);
		b.equipment(new LinkedHashMap<>()).inventory(Map.of()).bank(bank, BestInBankSlotsTests.T).membersWorld(members);
		return com.feralenterprises.raccoon.playtest.r02.host.LiveSnapshots.build(b.build(), AccountScope.of(key, 1), 1, revision);
	}

	/**
	 * Solis review of #32: a retired plan may be shown as Updating only while everything that decides eligibility and
	 * authority is unchanged (account, login, world, levels, quests, container states and sources); only item contents
	 * may differ. Style, mode or source changes, an explicit clear and an accepted delivery retire it for good.
	 */
	private static void updatingFenceTransitions() {
		String a = "live-aaaaaaaaaaaa", key = "vorkath|magic|DPS", other = "vorkath|ranged|DPS";
		Map<Integer, Long> bank1 = Map.of(11907, 1L), bank2 = Map.of(11907, 1L, 4151, 1L);
		Object base = CombatEvidence.key(observed(a, bank1, true, 70, 1));
		CombatAdvisor.Plan p1 = renderPlan("magic");
		// [transition, current evidence, expected: previous shown?]
		Object[][] cases = {
			{"bank items only", CombatEvidence.key(observed(a, bank2, true, 70, 2)), true},
			{"members -> free world", CombatEvidence.key(observed(a, bank2, false, 70, 2)), false},
			{"members -> world unknown", CombatEvidence.key(observed(a, bank2, null, 70, 2)), false},
			{"a level changed", CombatEvidence.key(observed(a, bank2, true, 71, 2)), false},
			{"another account", CombatEvidence.key(observed("live-bbbbbbbbbbbb", bank2, true, 70, 2)), false},
			{"bank authority changed (state/source)", withBankAuthority(CombatEvidence.key(observed(a, bank2, true, 70, 2))), false},
		};
		for (Object[] c : cases) {
			BankPlanFence f = new BankPlanFence();
			BankPlanFence.Request r = f.request(key, base);
			f.deliver(r, p1, key, base);
			f.invalidate(c[1]);
			check("fence: " + c[0] + (((Boolean) c[2]) ? " keeps the previous result as Updating" : " never shows the previous result"),
				(f.updating(key, c[1]) != null) == (Boolean) c[2]);
		}
		Object changed = CombatEvidence.key(observed(a, bank2, true, 70, 2));
		Object free = CombatEvidence.key(observed(a, bank2, false, 70, 3));
		BankPlanFence f = new BankPlanFence();
		f.deliver(f.request(key, base), p1, key, base);
		f.invalidate(changed);
		f.invalidate(free);
		check("fence: a later incompatible change retires a previous result kept by an earlier one", f.updating(key, free) == null);

		f = new BankPlanFence();
		f.deliver(f.request(key, base), p1, key, base);
		f.invalidate(changed);
		f.request(other, changed); // another style requested
		f.request(key, changed);   // and back to the first
		check("fence: returning to the prior style never resurrects a retired result", f.updating(key, changed) == null);

		f = new BankPlanFence();
		f.deliver(f.request(key, base), p1, key, base);
		f.invalidate(changed);
		f.clear();
		check("fence: an explicit clear retires the previous result", f.updating(key, changed) == null);

		f = new BankPlanFence();
		f.deliver(f.request(key, base), p1, key, base);
		f.invalidate(changed);
		CombatAdvisor.Plan p2 = renderPlan("ranged");
		f.deliver(f.request(key, changed), p2, key, changed);
		check("fence: an accepted delivery retires the previous result", f.current(key, changed) == p2 && f.updating(key, changed) == null);
		Object third = CombatEvidence.key(observed(a, Map.of(11907, 2L), true, 70, 3));
		f.invalidate(third);
		check("fence: after a delivery only the newest result can show as Updating", f.updating(key, third) == p2);
	}

	/** The same evidence with the bank's state and source replaced (a saved bank instead of this session's). */
	private static Object withBankAuthority(Object key) {
		List<Object> k = new ArrayList<>((List<?>) key);
		k.set(1, com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState.HISTORICAL);
		k.set(4, "Saved from an earlier observation");
		return java.util.Collections.unmodifiableList(k);
	}

	/** Rendered: a members-world plan never shows as Updating once the same login is on a free world. */
	private static void updatingNeverCrossesEligibility(CombatCatalog catalog) throws Exception {
		String account = "live-aaaaaaaaaaaa";
		FixtureDispatcher dispatcher = new FixtureDispatcher(new Registry(List.of(), List.of()), TestFixtures.clock());
		List<Consumer<CombatAdvisor.Plan>> callbacks = new ArrayList<>();
		R02Composition[] holder = new R02Composition[1];
		SwingUtilities.invokeAndWait(() -> {
			R02Composition c = composition(catalog, dispatcher);
			holder[0] = c;
			c.setCombatAdvisor(new CombatAdvisor() {
				@Override public boolean supports(String name, String style) { return true; }
				@Override public void bestInBank(FixtureSnapshot snapshot, String name, String style, Consumer<Plan> ready) { callbacks.add(ready); }
			});
			dispatcher.bind();
			c.start(observed(account, Map.of(11907, 1L, 4151, 1L), true, 70, 1));
			c.navigator().navigate(RouteRequest.of("outfit", RouteRequest.Param.ENCOUNTER, "vorkath"));
			chooseSource(c.shell(), 1);
			((AbstractButton) find(c.shell(), "outfit-style-magic")).doClick();
			callbacks.get(callbacks.size() - 1).accept(renderPlan("magic"));
		});
		try {
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> {
				check("eligibility: the members plan is shown", contains(holder[0].shell(), "Viable alternative"));
				dispatcher.publish(observed(account, Map.of(11907, 1L, 4151, 2L), false, 70, 2));
			});
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> check("eligibility: a free world never shows the members result, not even as Updating",
				!contains(holder[0].shell(), "Updating") && !contains(holder[0].shell(), "Viable alternative")));
		} finally {
			SwingUtilities.invokeAndWait(holder[0]::dispose);
		}
	}

	/**
	 * BIB-001.4: the Outfitter offers the bank controls exactly what it shows (current owned equipment and the pre-pot
	 * routine), only for its own account, and withdraws the offer at once when the plan updates, stops showing
	 * equipment, or the page or account changes.
	 */
	private static void bankPreparation(CombatCatalog catalog) throws Exception {
		String a = "live-aaaaaaaaaaaa", b = "live-bbbbbbbbbbbb";
		com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation.Live board = new com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation.Live();
		check("prep: geometry, inventory slot 0", com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation.inventoryPosition(0) == 4);
		check("prep: geometry, inventory slot 27", com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation.inventoryPosition(27) == 55);
		FixtureDispatcher dispatcher = new FixtureDispatcher(new Registry(List.of(), List.of()), TestFixtures.clock());
		List<Consumer<CombatAdvisor.Plan>> callbacks = new ArrayList<>();
		R02Composition[] holder = new R02Composition[1];
		SwingUtilities.invokeAndWait(() -> {
			R02Composition c = composition(catalog, dispatcher);
			holder[0] = c;
			c.setBankPreparation(board);
			c.setCombatAdvisor(new CombatAdvisor() {
				@Override public boolean supports(String name, String style) { return true; }
				@Override public void bestInBank(FixtureSnapshot snapshot, String name, String style, Consumer<Plan> ready) { callbacks.add(ready); }
			});
			dispatcher.bind();
			c.start(observed(a, Map.of(11907, 1L, 4151, 1L, 2434, 4L), true, 70, 1));
			c.navigator().navigate(RouteRequest.of("outfit", RouteRequest.Param.ENCOUNTER, "vorkath"));
			check("prep: nothing offered before a plan", board.current(a) == null);
			chooseSource(c.shell(), 1);
			((AbstractButton) find(c.shell(), "outfit-style-magic")).doClick();
			callbacks.get(callbacks.size() - 1).accept(withPrePot(renderPlan("magic")));
		});
		try {
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> {
				com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation.Offered o = board.current(a);
				com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation p = o == null ? null : o.preparation;
				check("prep: the shown plan is offered", p != null && p.outfit() != null);
				check("prep: the weapon is in its bank position", p != null && p.outfit()[com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation.GEAR_POSITIONS.get(4)] == 11907);
				check("prep: unknown or empty slots are never filled", p != null && java.util.Arrays.stream(p.outfit()).filter(id -> id > 0).count() == 1);
				check("prep: the outfit offer carries no pre-pot routine (Pre-pot is standalone)", p != null && p.prePot() == null);
				check("prep: labelled with boss, style and source", p != null && p.label.contains("Vorkath") && p.label.contains("Best in Bank"));
				check("prep: never another account's", board.current(b) == null);
				check("prep: the offer carries its login and the world it was planned for", p != null && p.epoch == 1 && Boolean.TRUE.equals(p.membersWorld));
				// A bank change: the plan is retired; the offer goes at once, even while the old result shows as updating.
				dispatcher.publish(observed(a, Map.of(11907, 1L, 4151, 2L, 2434, 4L), true, 70, 2));
			});
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> {
				check("prep: an updating result is never offered", contains(holder[0].shell(), "Updating") && board.current(a) == null);
				callbacks.get(callbacks.size() - 1).accept(renderPlan("ranged"));
			});
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> {
				check("prep: Not ready with owned equipment is offered (readiness is not equipment)", board.current(a) != null);
				dispatcher.publish(observed(a, Map.of(11907, 1L, 4151, 3L, 2434, 4L), true, 70, 3));
			});
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> callbacks.get(callbacks.size() - 1).accept(renderPlan("melee")));
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> {
				check("prep: a plan without usable equipment is not offered", board.current(a) == null);
				holder[0].shell().header().settings().doClick(0);
				check("prep: leaving the Outfitter withdraws the offer", board.current(a) == null);
			});
			SwingUtilities.invokeAndWait(() -> {
				holder[0].navigator().navigate(RouteRequest.of("outfit", RouteRequest.Param.ENCOUNTER, "vorkath"));
			});
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> {
				chooseSource(holder[0].shell(), 1);
				((AbstractButton) find(holder[0].shell(), "outfit-style-ranged")).doClick();
				callbacks.get(callbacks.size() - 1).accept(renderPlan("magic"));
			});
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> {
				check("prep: the plan is shown again", contains(holder[0].shell(), "Viable alternative"));
				check("prep: offered again when shown again", board.current(a) != null);
				long before = board.version();
				dispatcher.publish(observed(b, Map.of(11907, 1L), true, 70, 1));
				check("prep: another account withdraws the offer", board.current(a) == null && board.current(b) == null && board.version() > before);
				holder[0].navigator().navigate(RouteRequest.of("outfit", RouteRequest.Param.ENCOUNTER, "vorkath"));
				check("prep: Wiki reference gear is never offered", board.current(b) == null && board.current(a) == null);
			});
		} finally {
			SwingUtilities.invokeAndWait(holder[0]::dispose);
		}
	}

	/**
	 * BIB-002 integration: Best in Bank in the account's saved mode, readiness, a hybrid plan's inventory switches, the
	 * pre-pot routine and the native Outfit/Pre-pot offer work together. A mode change never leaves the other mode's
	 * offer. Under Wilderness rules nothing reaches the bank controls, not even a saved setup: the Outfitter's
	 * death-outcome warning for it is not shown in the bank, so the bank shortcut is withheld there.
	 */
	private static void bib002Integration(CombatCatalog catalog) throws Exception {
		String a = "live-aaaaaaaaaaaa";
		com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation.Live board = new com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation.Live();
		FixtureDispatcher dispatcher = new FixtureDispatcher(new Registry(List.of(), List.of()), TestFixtures.clock());
		List<Consumer<CombatAdvisor.Plan>> callbacks = new ArrayList<>();
		List<String> requested = new ArrayList<>();
		Map<String, CombatAdvisor.Mode> modes = new java.util.HashMap<>();
		List<CombatAdvisor.Loadout> setups = List.of(setup("artio-1", "My Artio setup", "Artio"), setup("vork-1", "My Vorkath setup", "Vorkath"));
		R02Composition[] holder = new R02Composition[1];
		SwingUtilities.invokeAndWait(() -> {
			R02Composition c = composition(catalog, dispatcher);
			holder[0] = c;
			c.setBankPreparation(board);
			c.setCombatAdvisor(new CombatAdvisor() {
				@Override public boolean supports(String name, String style) { return true; }
				@Override public void bestInBank(FixtureSnapshot snapshot, String name, String style, Consumer<Plan> ready) {
					requested.add(name.toLowerCase(java.util.Locale.ROOT) + " 4-arg"); callbacks.add(ready);
				}
				@Override public void bestInBank(FixtureSnapshot snapshot, String name, String style, Mode mode, Consumer<Plan> ready) {
					requested.add(name.toLowerCase(java.util.Locale.ROOT) + " " + mode); callbacks.add(ready);
				}
				@Override public boolean storesSettings() { return true; }
				@Override public Mode objective(String account, String encounter) { return modes.get(account); }
				@Override public void loadObjectives(FixtureSnapshot snapshot, Runnable loaded) {
					String key = snapshot.scope().account();
					SwingUtilities.invokeLater(() -> { modes.putIfAbsent(key, Mode.BALANCED); loaded.run(); });
				}
				@Override public void setObjective(FixtureSnapshot snapshot, String encounter, Mode mode, Runnable done) {
					modes.put(snapshot.scope().account(), mode);
					SwingUtilities.invokeLater(done);
				}
				@Override public boolean storesLoadouts() { return true; }
				@Override public void loadouts(FixtureSnapshot snapshot, Consumer<Loadouts> ready) {
					String key = snapshot.scope().account();
					SwingUtilities.invokeLater(() -> ready.accept(new Loadouts(key, true, false, "", setups)));
				}
			});
			dispatcher.bind();
			c.start(observed(a, Map.of(11907, 1L, 4151, 1L, 2434, 4L), true, 70, 1));
			c.navigator().navigate(RouteRequest.of("outfit", RouteRequest.Param.ENCOUNTER, "vorkath"));
			chooseSource(c.shell(), 1);
		});
		try {
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> {
				check("integration: planned in the account's saved mode", requested.contains("vorkath BALANCED") && !requested.contains("vorkath 4-arg"));
				callbacks.get(callbacks.size() - 1).accept(withPrePot(hybridPlan()));
			});
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> {
				com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation p = prepared(board, a);
				check("integration: a Balanced plan is offered and labelled with its mode", p != null && p.label.endsWith("Best in Bank (Balanced)"));
				check("integration: a hybrid plan's worn weapon is in its bank position", p != null
					&& p.outfit()[com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation.GEAR_POSITIONS.get(4)] == 11907);
				check("integration: a hybrid plan's switch is in its inventory position", p != null
					&& p.outfit()[com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation.inventoryPosition(0)] == 4151);
				check("integration: Pre-pot is standalone, not part of the plan's offer", p != null && p.prePot() == null);
				// Change this boss's objective in the Outfitter: the Balanced offer must not survive into the DPS plan.
				Component objective = find(holder[0].shell(), "outfit-objective");
				check("integration: the Outfitter offers this boss's objective", objective instanceof JComboBox);
				if (objective instanceof JComboBox) ((JComboBox<?>) objective).setSelectedIndex(0);
			});
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> {
				check("integration: the new mode is planned", requested.get(requested.size() - 1).equals("vorkath DPS"));
				check("integration: the other mode's offer is gone while the new mode plans", board.current(a) == null);
				callbacks.get(callbacks.size() - 1).accept(renderPlan("ranged"));
			});
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> {
				com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation p = prepared(board, a);
				check("integration: Not ready with owned equipment is offered in the new mode", p != null && p.label.endsWith("Best in Bank (DPS)"));
				// Wilderness rules: Best in Bank is off and nothing is offered.
				holder[0].navigator().navigate(RouteRequest.of("outfit", RouteRequest.Param.ENCOUNTER, "artio"));
				chooseSource(holder[0].shell(), 1);
				check("integration: Wilderness Best in Bank offers nothing", board.current(a) == null);
				chooseSource(holder[0].shell(), 2);
			});
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> {
				check("integration: the Wilderness saved setup is shown with its death-outcome warning",
					contains(holder[0].shell(), "My Artio setup") && contains(holder[0].shell(), "death outcomes"));
				check("integration: a Wilderness saved setup is never offered to the bank controls", board.current(a) == null);
				holder[0].navigator().navigate(RouteRequest.of("outfit", RouteRequest.Param.ENCOUNTER, "vorkath"));
				chooseSource(holder[0].shell(), 2);
			});
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> {
				com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation p = prepared(board, a);
				check("integration: a saved setup is offered under standard rules", p != null && p.label.equals("My Vorkath setup")
					&& p.membersWorld == null && p.prePot() == null);
			});
		} finally {
			SwingUtilities.invokeAndWait(holder[0]::dispose);
		}
	}

	/**
	 * BIB-003.2: the player's maximum equipment actions per style change, chosen in the Outfitter per account and boss,
	 * shown only where the plan changes combat style; a change re-plans and retires the shown plan.
	 */
	private static void switchLimits(CombatCatalog catalog) throws Exception {
		String a = "live-aaaaaaaaaaaa";
		FixtureDispatcher dispatcher = new FixtureDispatcher(new Registry(List.of(), List.of()), TestFixtures.clock());
		List<Consumer<CombatAdvisor.Plan>> callbacks = new ArrayList<>();
		List<String> requested = new ArrayList<>(), saved = new ArrayList<>();
		Map<String, Integer> limits = new java.util.HashMap<>();
		R02Composition[] holder = new R02Composition[1];
		SwingUtilities.invokeAndWait(() -> {
			R02Composition c = composition(catalog, dispatcher);
			holder[0] = c;
			c.setCombatAdvisor(new CombatAdvisor() {
				@Override public boolean supports(String name, String style) { return true; }
				@Override public void bestInBank(FixtureSnapshot snapshot, String name, String style, Consumer<Plan> ready) { }
				@Override public void bestInBank(FixtureSnapshot snapshot, String name, String style, Mode mode, Consumer<Plan> ready) {
					requested.add(name + " " + style + " " + limits.getOrDefault(name, 0)); callbacks.add(ready);
				}
				@Override public boolean storesSettings() { return true; }
				@Override public Mode objective(String account, String encounter) { return Mode.BALANCED; }
				@Override public boolean switchesStyles(String encounter, String style) { return "magic".equals(style); }
				@Override public int switchLimit(String account, String encounter) { return limits.getOrDefault(encounter, 0); }
				@Override public void setSwitchLimit(FixtureSnapshot snapshot, String encounter, int limit, Runnable done) {
					limits.put(encounter, limit); saved.add(snapshot.scope().account() + " " + encounter + " " + limit); SwingUtilities.invokeLater(done);
				}
			});
			dispatcher.bind();
			c.start(BestInBankSlotsTests.live(a, Map.of(11907, 1L, 4151, 1L), Map.of(), 70, 1000));
			c.navigator().navigate(RouteRequest.of("outfit", RouteRequest.Param.ENCOUNTER, "vorkath"));
			chooseSource(c.shell(), 1);
			((AbstractButton) find(c.shell(), "outfit-style-magic")).doClick();
		});
		try {
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> callbacks.get(callbacks.size() - 1).accept(renderPlan("magic")));
			SwingUtilities.invokeAndWait(() -> { });
			int before = requested.size();
			SwingUtilities.invokeAndWait(() -> {
				Component page = holder[0].shell();
				check("switches: the plan is shown", contains(page, "Viable alternative"));
				Component limit = find(page, "outfit-switch-limit");
				check("switches: a style-changing setup offers the limit", limit instanceof JComboBox && visible(limit));
				check("switches: No limit first, then the offered limits", limit instanceof JComboBox
					&& ((JComboBox<?>) limit).getItemCount() == CombatAdvisor.SWITCH_LIMITS.size() && ((JComboBox<?>) limit).getSelectedIndex() == 0);
				check("switches: the counting rule is explained", contains(page, "two-handed weapon removing a shield"));
				if (limit instanceof JComboBox) ((JComboBox<?>) limit).setSelectedIndex(2);
			});
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> {
				Component page = holder[0].shell();
				check("switches: the limit is saved for this account and boss", saved.equals(List.of(a + " Vorkath 2")));
				check("switches: the plan for the limit is requested", requested.subList(before, requested.size()).contains("Vorkath magic 2"));
				check("switches: the plan made without the limit is retired", !contains(page, "Viable alternative") && !contains(page, "Updating"));
				((AbstractButton) find(page, "outfit-style-ranged")).doClick();
			});
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> check("switches: a single-style setup has no limit control", find(holder[0].shell(), "outfit-switch-limit") == null));
		} finally {
			SwingUtilities.invokeAndWait(holder[0]::dispose);
		}
	}

	/**
	 * WILD-001: under Wilderness rules a saved setup is checked against the account's Never Risk items (switches
	 * included) and its reading is shown; the setup is never changed. At a normal boss nothing changes.
	 */
	private static void wildernessChecks(CombatCatalog catalog) throws Exception {
		String a = "live-aaaaaaaaaaaa";
		FixtureDispatcher dispatcher = new FixtureDispatcher(new Registry(List.of(), List.of()), TestFixtures.clock());
		List<String> writes = new ArrayList<>(), reads = new ArrayList<>();
		java.util.Set<String> loaded = new java.util.HashSet<>();
		List<CombatAdvisor.Loadout> setups = List.of(setup("artio-1", "My Artio setup", "Artio"), setup("vork-1", "My Vorkath setup", "Vorkath"));
		R02Composition[] holder = new R02Composition[1];
		SwingUtilities.invokeAndWait(() -> {
			R02Composition c = composition(catalog, dispatcher);
			holder[0] = c;
			c.setCombatAdvisor(new CombatAdvisor() {
				@Override public boolean supports(String name, String style) { return true; }
				@Override public void bestInBank(FixtureSnapshot snapshot, String name, String style, Consumer<Plan> ready) { }
				@Override public boolean storesLoadouts() { return true; }
				@Override public void loadouts(FixtureSnapshot snapshot, Consumer<Loadouts> ready) {
					String key = snapshot.scope().account();
					SwingUtilities.invokeLater(() -> ready.accept(new Loadouts(key, true, false, "", setups)));
				}
				@Override public void saveLoadout(FixtureSnapshot snapshot, Loadout loadout, Consumer<Loadouts> done) { writes.add("save"); }
				@Override public void deleteLoadout(FixtureSnapshot snapshot, String id, Consumer<Loadouts> done) { writes.add("delete"); }
				@Override public java.util.Set<Integer> neverRisk(String account) { return loaded.contains(account) ? java.util.Set.of(4151) : null; }
				@Override public void loadWilderness(FixtureSnapshot snapshot, Runnable done) {
					reads.add(snapshot.scope().account());
					SwingUtilities.invokeLater(() -> { loaded.add(snapshot.scope().account()); done.run(); });
				}
				@Override public com.feralenterprises.raccoon.playtest.r02.shared.WildernessCheck wildernessCheck(FixtureSnapshot snapshot, List<Cell> gear, List<Cell> inventory) {
					boolean conflict = false;
					for (Cell cell : gear) conflict |= cell.itemId == 4151;
					for (Cell cell : inventory) conflict |= cell.itemId == 4151;
					return new com.feralenterprises.raccoon.playtest.r02.shared.WildernessCheck(conflict
						? com.feralenterprises.raccoon.playtest.r02.shared.WildernessCheck.Verdict.NEVER_RISK_CONFLICT
						: com.feralenterprises.raccoon.playtest.r02.shared.WildernessCheck.Verdict.UNKNOWN,
						conflict ? List.of("Abyssal whip") : List.of(), List.of(), List.of(), null, List.of("estimated GP loss is not calculated yet"));
				}
			});
			dispatcher.bind();
			c.start(observed(a, Map.of(11907, 1L, 4151, 1L), true, 70, 1));
			c.navigator().navigate(RouteRequest.of("outfit", RouteRequest.Param.ENCOUNTER, "artio"));
			chooseSource(c.shell(), 2);
		});
		try {
			for (int i = 0; i < 4; i++) SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> {
				Component page = holder[0].shell();
				check("wilderness: the account's Never Risk items are read", reads.contains(a));
				check("wilderness: the saved setup is checked", find(page, "outfit-wilderness-check") != null && contains(page, "Wilderness check: Never Risk item in this setup"));
				check("wilderness: the Never Risk item is named", contains(page, "Never Risk: Abyssal whip"));
				check("wilderness: unknowns are stated, never safe", contains(page, "Unknown: estimated GP loss is not calculated yet") && !contains(page, "Within your GP-loss budget"));
				check("wilderness: the setup is not changed", writes.isEmpty());
				holder[0].navigator().navigate(RouteRequest.of("outfit", RouteRequest.Param.ENCOUNTER, "vorkath"));
				chooseSource(holder[0].shell(), 2);
			});
			for (int i = 0; i < 3; i++) SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> {
				Component page = holder[0].shell();
				check("wilderness: a normal boss's saved setup is unchanged in behaviour", contains(page, "My Vorkath setup") && find(page, "outfit-wilderness-check") == null);
				check("wilderness: still nothing changed", writes.isEmpty());
			});
		} finally {
			SwingUtilities.invokeAndWait(holder[0]::dispose);
		}
	}

	private static com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation prepared(
			com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation.Live board, String account) {
		com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation.Offered o = board.current(account);
		return o == null ? null : o.preparation;
	}

	/** A hybrid-shaped plan: the magic weapon worn and a melee switch in the first inventory slot, both owned. */
	private static CombatAdvisor.Plan hybridPlan() {
		CombatAdvisor.Plan base = renderPlan("magic");
		List<CombatAdvisor.Cell> inv = new ArrayList<>(base.inventory);
		inv.set(0, new CombatAdvisor.Cell(CombatAdvisor.Cell.Kind.OWNED, 4151, 1, 4151, "Weapon 4151", ""));
		return new CombatAdvisor.Plan(base.validity, base.status, base.headline, base.trust, "Hybrid switch", base.gear, inv,
			base.blockers, base.readiness, base.checks, base.shortages, base.prePot);
	}

	/** A saved ranged setup for {@code encounter} holding one owned weapon. */
	private static CombatAdvisor.Loadout setup(String id, String name, String encounter) {
		List<CombatAdvisor.Cell> g = new ArrayList<>(), inv = new ArrayList<>();
		for (int i = 0; i < 11; i++) g.add(i == 4 ? new CombatAdvisor.Cell(CombatAdvisor.Cell.Kind.OWNED, 4151, 1, 4151, "Weapon 4151", "")
			: new CombatAdvisor.Cell(CombatAdvisor.Cell.Kind.EMPTY, 0, 0, 0, "", ""));
		for (int i = 0; i < 28; i++) inv.add(new CombatAdvisor.Cell(CombatAdvisor.Cell.Kind.EMPTY, 0, 0, 0, "", ""));
		return new CombatAdvisor.Loadout(id, name, encounter, "ranged", g, inv);
	}

	private static CombatAdvisor.Plan withPrePot(CombatAdvisor.Plan p) {
		CombatAdvisor.PrePot routine = new CombatAdvisor.PrePot(List.of(
			new CombatAdvisor.PrePot.Step(1, "Super combat", "Owned", "", 2434),
			new CombatAdvisor.PrePot.Step(2, "Antifire", "Missing", "", 2452),
			new CombatAdvisor.PrePot.Step(3, "Drink", "", "instruction", 0)), List.of());
		return new CombatAdvisor.Plan(p.validity, p.status, p.headline, p.trust, p.method, p.gear, p.inventory, p.blockers, p.readiness,
			p.checks, p.shortages, routine);
	}

	/** The same account and login with a later revision (a bank change). */
	private static FixtureSnapshot revised(String key, Map<Integer, Long> bank, long revision) {
		com.feralenterprises.raccoon.playtest.r02.host.LiveObservation.Builder b =
			com.feralenterprises.raccoon.playtest.r02.host.LiveObservation.builder(key, BestInBankSlotsTests.T).displayName("Feralologist");
		for (String k : com.feralenterprises.raccoon.playtest.r02.fixture.AccountSkills.ALL) b.skill(k.toUpperCase(java.util.Locale.ROOT), 70, k.equals("woodcutting") ? 1000 : 737_627L);
		b.equipment(new LinkedHashMap<>()).inventory(Map.of()).bank(bank, BestInBankSlotsTests.T);
		return com.feralenterprises.raccoon.playtest.r02.host.LiveSnapshots.build(b.build(), AccountScope.of(key, 1), 1, revision);
	}

	private static CombatAdvisor.Plan renderPlan(String style) {
		List<CombatAdvisor.Cell> g = new ArrayList<>(), inv = new ArrayList<>();
		int weapon = "magic".equals(style) ? 11907 : 4151;
		for (int i = 0; i < 11; i++) g.add(i == 4 ? new CombatAdvisor.Cell(CombatAdvisor.Cell.Kind.OWNED, weapon, 1, weapon, "Weapon " + weapon, "")
			: new CombatAdvisor.Cell(CombatAdvisor.Cell.Kind.EMPTY, 0, 0, 0, "", ""));
		for (int i = 0; i < 28; i++) inv.add(new CombatAdvisor.Cell(CombatAdvisor.Cell.Kind.EMPTY, 0, 0, 0, "", ""));
		switch (style) {
			case "magic": return new CombatAdvisor.Plan(CombatAdvisor.Plan.Validity.PROVISIONAL, CombatAdvisor.Plan.Status.VIABLE_ALTERNATIVE,
				"Viable alternative · PROVISIONAL", "", "Magic — engine-only", g, inv, List.of(), List.of(), List.of(), List.of(), null);
			case "melee": return new CombatAdvisor.Plan(CombatAdvisor.Plan.Validity.INVALID, CombatAdvisor.Plan.Status.NOT_READY,
				"Not ready · no usable owned equipment for this style", "", "Melee", g, inv,
				List.of("Weapon Twisted bow is two-handed and cannot be worn with Twisted buckler"), List.of(), List.of(), List.of(), null);
			default: return new CombatAdvisor.Plan(CombatAdvisor.Plan.Validity.INVALID, CombatAdvisor.Plan.Status.NOT_READY,
				"Not ready · best available owned equipment · 1 to prepare", "", "Ranged", g, inv,
				List.of(), List.of("Essential supply: Rope not observed"), List.of(), List.of(), null);
		}
	}

	private static void chooseSource(Component page, int index) {
		((JComboBox<?>) find(page, "outfit-source")).setSelectedIndex(index);
	}

	private static void selectEncounter(Component page, String key) {
		JComboBox<?> picker = (JComboBox<?>) find(page, "outfit-encounter");
		for (int i = 0; i < picker.getItemCount(); i++) {
			if (((CombatCatalog.Encounter) picker.getItemAt(i)).key.equals(key)) { picker.setSelectedIndex(i); return; }
		}
		throw new AssertionError("Missing encounter " + key);
	}

	private static boolean checkWarning(Component page, String label, boolean expected) {
		Expandable disclosure = (Expandable) find(page, "wilderness-details");
		if (!expected) return disclosure == null;
		return disclosure != null && !disclosure.expanded() && disclosure.heightForWidth(200) <= 26
			&& label.equals(disclosure.summary().getAccessibleContext().getAccessibleName());
	}

	private static Component find(Component c, String name) {
		if (name.equals(c.getName())) return c;
		if (c instanceof Container) for (Component child : ((Container) c).getComponents()) {
			Component result = find(child, name);
			if (result != null) return result;
		}
		return null;
	}

	private static boolean visible(Component c) {
		if (c == null) return false;
		for (Component ancestor = c; ancestor != null; ancestor = ancestor.getParent()) if (!ancestor.isVisible()) return false;
		return true;
	}

	private static boolean contains(Component c, String text) {
		if (!c.isVisible()) return false;
		if (c instanceof TextBlock && ((TextBlock) c).text().contains(text)) return true;
		if ("outfit-readiness".equals(c.getName()) && c instanceof JLabel
			&& ((JLabel) c).getText().contains(text)) return true;
		if (c instanceof Container) for (Component child : ((Container) c).getComponents()) if (contains(child, text)) return true;
		return false;
	}

	private static void check(String id, boolean passed) {
		checks++;
		if (!passed) FAILURES.add(id);
	}
}
