package com.feralenterprises.raccoon.playtest.r02.panel.bounties;

import com.feralenterprises.raccoon.playtest.r02.shared.CombatEvidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.assembly.R02Composition;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures;
import com.feralenterprises.raccoon.playtest.r02.shared.R02Assets;
import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.QuestState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Subscription;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteContext;
import com.feralenterprises.raccoon.ui.component.RButton;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Component;
import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;

/** Instance-level regression of the native Bounties component, without private inputs or RuneLite. */
public final class BountiesReadinessTests {
	private static final Instant NOW = Instant.parse("2026-12-07T12:00:00Z");
	private static int assertions;

	public static void main(String[] args) throws Exception {
		SwingUtilities.invokeAndWait(BountiesReadinessTests::mounted);
		automaticScan();
		System.out.println("Bounties readiness: " + assertions + "/" + assertions + " passed");
	}

	private static void automaticScan() throws Exception {
		var done = new java.util.concurrent.CountDownLatch(1);
		var app = new R02Composition[1];
		SwingUtilities.invokeAndWait(() -> {
			Fake host = new Fake();
			host.waiting = true;
			host.done = done;
			var data = new BountiesData(List.of(
				new BountiesData.Entry("Scurrius", "Scurrius", "", "", "", "scurrius", 1),
				new BountiesData.Entry("Barrows", "Barrows", "", "", "", "barrows", 1)), Map.of());
			var fixtures = new FixtureDispatcher(TestFixtures.registry(), TestFixtures.clock());
			fixtures.bind();
			app[0] = new R02Composition(host.ui, fixtures, R02Assets.none(), List.of(BountiesPanels.registration(data)));
			app[0].setCombatAdvisor(host);
			app[0].start(host.state);
			check("home".equals(app[0].navigator().current()), "launch stays on Home");
		});
		try {
			check(done.await(5, java.util.concurrent.TimeUnit.SECONDS),
				"Swing timers advance to a second boss when another panel owns the objective callback");
		} finally {
			SwingUtilities.invokeAndWait(() -> { app[0].dispose(); });
		}
	}

	private static void mounted() {
		Fake host = new Fake();
		BountiesData data = new BountiesData(List.of(
			new BountiesData.Entry("Scurrius", "Scurrius", "", "", "", "scurrius", 1),
			new BountiesData.Entry("Vorkath", "Vorkath", "", "", "", "vorkath", 1),
			new BountiesData.Entry("Dagannoth_Rex", "Dagannoth Rex", "", "", "", "dagannoth-kings", 1)), Map.of());
		BountiesPanel panel = new BountiesPanel(host.context(), data);
		check(named(panel, "bb-group-READY") == null, "unchecked setups do not claim Ready");
		click(panel, "bb-row-Scurrius");
		click(panel, "bb-feature");
		click(panel, "bb-check");
		check(host.callback != null && host.called.equals("Scurrius/melee"), "detail calls existing advisor for selected method");
		host.callback.accept(plan(CombatAdvisor.Plan.Validity.PROVISIONAL, CombatAdvisor.Plan.Status.RECOMMENDED, List.of()));
		check(panel.model().result("Scurrius").readiness == BountiesModel.Readiness.SETUP, "a provisional setup is distinct from missing evidence and Ready");
		check(panel.model().result("Scurrius").reason.contains("provisionally"), "a provisional recommendation says what remains");
		click(panel, "bb-check");
		host.callback.accept(plan(CombatAdvisor.Plan.Validity.INVALID, CombatAdvisor.Plan.Status.NOT_READY, List.of("More food required")));
		check(panel.model().result("Scurrius").readiness == BountiesModel.Readiness.REACH
			&& panel.model().result("Scurrius").reason.equals("More food required"), "verified planner preparation reason is actionable");
		click(panel, "bb-check");
		CombatAdvisor.Plan verified = plan(CombatAdvisor.Plan.Validity.VERIFIED, CombatAdvisor.Plan.Status.RECOMMENDED, List.of());
		host.callback.accept(verified);
		check(panel.model().result("Scurrius").readiness == BountiesModel.Readiness.READY, "verified supported setup can be Ready");
		CombatAdvisor.Plan shortage = new CombatAdvisor.Plan(CombatAdvisor.Plan.Validity.PROVISIONAL,
			CombatAdvisor.Plan.Status.RECOMMENDED, "Short supplies", "", "Melee", verified.gear, verified.inventory,
			List.of(), List.of(), List.of("Balanced: objective description"), List.of("Shark: 4 of 6"), null);
		var accessCheck = new CombatAdvisor.Plan(shortage.validity, shortage.status, "Check access", "", "Melee",
			verified.gear, verified.inventory, List.of(), List.of(), List.of("Worn/inventory: not included in this plan",
				"Encounter access: verify a complete dark totem for this attempt"), List.of(), null);
		check("Check dark totem".equals(BountiesModel.hint("", accessCheck)), "specific access check beats repeated bank warning");
		check(CombatEvidence.key(assigned(2,10)).equals(CombatEvidence.key(assigned(3,9)))
			&& !CombatEvidence.key(assigned(3,9)).equals(CombatEvidence.key(assigned(4,0))),
			"assignment cache identity changes on completion, not every kill");
		var mixed = new CombatAdvisor.Plan(shortage.validity, shortage.status, "Check access", "", "Melee",
			verified.gear, verified.inventory, List.of(), List.of(), List.of("Confirm unlock"), shortage.shortages, null);
		check(BountiesModel.liveStatus(data.entries.get(0), mixed).readiness == BountiesModel.Readiness.UNKNOWN,
			"an unresolved unlock prevents a one-fix promise");
		var weaker = new CombatAdvisor.Plan(shortage.validity, shortage.status, "Review healing", "", "Melee",
			verified.gear, verified.inventory, List.of(), List.of(), List.of(), List.of("Shark: using owned Lobster"), null);
		check(BountiesModel.liveStatus(data.entries.get(0), weaker).readiness == BountiesModel.Readiness.NOT_READY,
			"weaker substitute is neither verified nor a known shortfall");
		var zulrah = new BountiesData(List.of(new BountiesData.Entry("Zulrah", "Zulrah", "", "", "", "zulrah", 1)), Map.of());
		var partial = FixtureSnapshot.builder(snapshot(1).scope()).generation(1).revision(1)
			.quest("Regicide", Evidence.verified(QuestState.IN_PROGRESS, NOW, "test")).build();
		var access = BountiesModel.of(partial, zulrah).result("Zulrah");
		check(access.readiness == BountiesModel.Readiness.UNKNOWN && access.reason.contains("Port Tyras"),
			"partial Regicide requires a stage check");
		var kc = FixtureSnapshot.builder(partial.scope()).generation(1).revision(1)
			.quest("Regicide", Evidence.verified(QuestState.IN_PROGRESS, NOW, "test"))
			.officialKc("obor", Evidence.count(1, NOW, "test"))
			.officialKc("bryophyta", Evidence.stale(3, NOW, "test")).build();
		check(CombatEvidence.verifiedGiantAccess(kc).equals(java.util.Set.of("Obor")),
			"verified prior kill establishes access only for that giant");
		check(!CombatEvidence.authority(CombatEvidence.key(partial)).equals(CombatEvidence.authority(CombatEvidence.key(kc))),
			"first verified kill invalidates cached readiness");
		BountiesModel.Result stock = BountiesModel.liveStatus(data.entries.get(0), shortage);
		check(stock.readiness == BountiesModel.Readiness.REACH && stock.reason.contains("Shark"),
			"a single shortage in a provisional plan is actionable despite objective notes");
		check(BountiesModel.liveStatus(data.entries.get(0), plan(CombatAdvisor.Plan.Validity.INVALID,
			CombatAdvisor.Plan.Status.NOT_READY, List.of("Missing food", "Missing switch"))).readiness
			== BountiesModel.Readiness.NOT_READY, "two blockers are not one fix");
		panel.localBack();
		check(named(panel, "bb-group-READY") != null, "successful checked encounter moves into Ready group");
		check(named(panel,"bb-row-Vorkath") == null, "locked encounters stay off the shortlist");
		@SuppressWarnings("unchecked")
		var filter = (com.feralenterprises.raccoon.ui.component.RDropdown<String>) named(panel,"bb-filter");
		filter.select("all");
		click(panel, "bb-row-Vorkath");
		click(panel, "bb-feature");
		check(named(panel, "bb-check") == null && panel.model().result("Vorkath").readiness == BountiesModel.Readiness.LOCKED,
			"verified quest lock cannot trigger a planner request");
		panel.localBack();
		check(named(panel,"bb-row-Dagannoth_Rex") == null, "unsupported fights start collapsed");
		click(panel,"bb-group-UNSUPPORTED");
		click(panel,"bb-row-Dagannoth_Rex");
		check(named(panel, "bb-check") == null && named(panel,"bb-group-UNKNOWN") == null,
			"unsupported fight is separate from account evidence");
		filter.select("board");
		var search = (com.feralenterprises.raccoon.ui.component.SearchField) named(panel, "bb-search");
		search.setText("Rex");
		check(named(panel, "bb-row-Dagannoth_Rex") != null, "search can discover unsupported fights");
		click(panel,"bb-group-UNSUPPORTED");
		check(named(panel, "bb-row-Dagannoth_Rex") == null, "search results can fold");
		search.setText("");
		click(panel,"bb-evidence");
		check(named(panel,"bb-source-BANK") != null,"bank observation exposed on demand");
		click(panel,"bb-group-READY");
		check(named(panel,"bb-row-Scurrius")==null,"ready list collapses");
		click(panel,"bb-group-READY");
		click(panel, "bb-row-Scurrius");
		click(panel, "bb-feature");
		check("scurrius:bank:melee".equals(host.target), "Ready now opens the verified bank style");
		host.publish(snapshot(2));
		check(panel.model().result("Scurrius").readiness == BountiesModel.Readiness.READY,
			"new items leave the last snapshot intact");
		click(panel, "bb-refresh");
		click(panel, "bb-row-Scurrius");
		click(panel, "bb-feature");
		click(panel, "bb-check");
		Consumer<CombatAdvisor.Plan> expired = host.callback;
		host.publish(snapshot(3));
		click(panel, "bb-refresh");
		expired.accept(verified);
		check(panel.model().result("Scurrius").readiness == BountiesModel.Readiness.UNKNOWN,
			"manual refresh retires earlier checks");
		click(panel, "bb-row-Scurrius");
		click(panel, "bb-feature");
		click(panel, "bb-check");
		Consumer<CombatAdvisor.Plan> signedOut = host.callback;
		host.publish(FixtureSnapshot.builder(AccountScope.signedOut(2)).generation(2).revision(3).build());
		signedOut.accept(verified);
		check(panel.model().result("Scurrius").readiness == BountiesModel.Readiness.UNKNOWN && named(panel, "bb-check") == null,
			"signed out retains no readiness or action");
		panel.dispose();

		Fake progress = new Fake(); progress.dragonEnabled = true;
		var dragon = new BountiesData.Entry("vorkath","Vorkath","","","","vorkath",1);
		progress.state = progressSnapshot(1, null, null);
		var recommendations = new BountiesPanel(progress.context(), new BountiesData(List.of(dragon), Map.of()));
		recommendations.scanNext();
		var provisional = plan(CombatAdvisor.Plan.Validity.PROVISIONAL, CombatAdvisor.Plan.Status.RECOMMENDED,List.of());
		progress.callback.accept(provisional);
		progress.called = null;
		check(recommendations.model().result("vorkath").readiness == BountiesModel.Readiness.UNKNOWN,
			"missing quest and no KC do not establish access");
		progress.publish(progressSnapshot(2, QuestState.COMPLETE, 0));
		check(recommendations.model().result("vorkath").readiness == BountiesModel.Readiness.FIT && progress.called == null,
			"late quest completion unlocks a gear match without restarting the planner");
		recommendations.updateRows();
		check(named(recommendations,"bb-row-vorkath").getAccessibleContext().getAccessibleName().contains("First kill"),
			"verified zero offers a first kill");
		progress.publish(progressSnapshot(3, null, 12));
		recommendations.updateRows();
		check(named(recommendations,"bb-row-vorkath")==null, "repeat kills leave progression board");
		check(!BountiesPanel.allowed("vorkath",List.of("magic")) && BountiesPanel.allowed("vorkath",List.of("ranged")), "Vorkath method");
		check(!BountiesPanel.allowed("dagannoth-kings",List.of("melee")) && BountiesPanel.allowed("dagannoth-kings",List.of("melee","magic","ranged")), "all Kings styles");
		check(!BountiesPanel.allowed("demonic-gorillas",List.of("melee")), "switch required");
		@SuppressWarnings("unchecked")
		var historyFilter = (com.feralenterprises.raccoon.ui.component.RDropdown<String>) named(recommendations,"bb-filter");
		historyFilter.select("all");
		recommendations.updateRows();
		check(named(recommendations,"bb-row-vorkath").getAccessibleContext().getAccessibleName().contains("12 KC"),
			"official prior kills establish history when quest evidence is absent");
		progress.publish(progressSnapshot(4, QuestState.NOT_STARTED, 12));
		check(recommendations.model().result("vorkath").readiness == BountiesModel.Readiness.LOCKED,
			"prior kills never override a current explicit lock");
		var matched = progressSnapshot(5, QuestState.COMPLETE, 12);
		var mole = new BountiesData.Entry("giant-mole","Giant Mole","","","","giant-mole",1);
		var runs = new CombatAdvisor.Plan(shortage.validity, shortage.status, "Short supplies", "", "Melee", verified.gear, verified.inventory,
			List.of(),List.of(),List.of(),List.of("Energy potion(4) not observed"),null);
		var moleRules = new BountyAdvice(mole,progress.context().registry(),progress,"Giant Mole");
		check(moleRules.assess(matched,new BountiesModel.Result(mole,BountiesModel.Readiness.UNKNOWN,""),runs,CombatAdvisor.Fit.CLOSE).readiness == BountiesModel.Readiness.FIT,"optional run potion does not block Mole");
		var rules = new BountyAdvice(dragon, progress.context().registry(), progress,"Vorkath");
		var original = new BountiesModel.Result(dragon,BountiesModel.Readiness.UNKNOWN,"");
		check(rules.assess(matched,original,verified,CombatAdvisor.Fit.ABOVE).readiness == BountiesModel.Readiness.EXPERIENCED,
			"well above reference is not a challenge suggestion");
		check(rules.assess(matched,original,verified,CombatAdvisor.Fit.BELOW).readiness == BountiesModel.Readiness.BELOW,
			"verified equipment can still be below the reference");
		check(rules.assess(matched,original,shortage,CombatAdvisor.Fit.CLOSE).readiness == BountiesModel.Readiness.PREPARE,
			"trip quantities are separate from the equipment match");
		check(rules.assess(matched,original,provisional,CombatAdvisor.Fit.CLOSE).readiness != BountiesModel.Readiness.READY,
			"a good fit never claims a verified trip");
		recommendations.dispose();

		Fake tasks = new Fake();
		var kraken = new BountiesData(List.of(new BountiesData.Entry("kraken", "Kraken", "", "", "", "kraken", 1)), Map.of());
		var jobs = new BountiesPanel(tasks.context(), kraken);
		jobs.scanNext();
		check(tasks.called == null && named(jobs, "bb-row-kraken") == null,
			"off-task encounters stay off the job board and consume no planner requests");
		var findBoss = (com.feralenterprises.raccoon.ui.component.SearchField) named(jobs, "bb-search");
		findBoss.setText("Kraken");
		check(named(jobs, "bb-group-TASK") != null && named(jobs, "bb-row-kraken") != null,
			"search exposes the required task");
		findBoss.setText("");
		tasks.publish(assigned(2, 10));
		jobs.scanNext();
		check(tasks.called == null, "new assignment awaits manual refresh");
		click(jobs, "bb-refresh");
		jobs.scanNext();
		check("Kraken/melee".equals(tasks.called), "eligible task enters planner after refresh");
		tasks.callback.accept(verified);
		tasks.called = null;
		tasks.publish(assigned(3, 9));
		jobs.scanNext();
		check(tasks.called == null && jobs.model().result("kraken").readiness == BountiesModel.Readiness.READY,
			"each kill preserves readiness and does not scan");
		tasks.publish(assigned(4, 0));
		jobs.scanNext();
		check(tasks.called == null && jobs.model().result("kraken").readiness == BountiesModel.Readiness.TASK
			&& named(jobs, "bb-row-kraken") == null, "finished task immediately removes the job without rescanning");
		tasks.publish(assigned(5, 20));
		jobs.scanNext();
		check(tasks.called == null && jobs.model().result("kraken").readiness == BountiesModel.Readiness.TASK,
			"a second assignment does not reuse expired readiness before refresh");
		jobs.dispose();

		Fake alternate = new Fake();
		BountiesPanel board = new BountiesPanel(alternate.context(), data);
		board.addNotify();
		board.scanNext();
		check("Scurrius/melee".equals(alternate.called), "visible board checks without opening a detail");
		alternate.callback.accept(plan(CombatAdvisor.Plan.Validity.INVALID, CombatAdvisor.Plan.Status.NOT_READY, List.of("More food required")));
		board.scanNext();
		check("Scurrius/ranged".equals(alternate.called), "tries another style before settling on the blocker");
		alternate.callback.accept(verified);
		board.updateRows();
		click(board, "bb-row-Scurrius");
		click(board, "bb-feature");
		check("scurrius:bank:ranged".equals(alternate.target), "winning alternative reaches Outfitter");
		alternate.publish(FixtureSnapshot.builder(alternate.state.scope()).generation(1).revision(4).build());
		alternate.called = null;
		board.removeNotify();
		board.addNotify();
		board.scanNext();
		check(alternate.called == null && board.model().result("Scurrius").readiness == BountiesModel.Readiness.READY,
			"returning to the board never repeats the scan");
		click(board,"bb-refresh");
		board.scanNext();
		check(alternate.called == null && board.model().result("Scurrius").reason.contains("Open your bank"),
			"missing bank requests evidence and cannot plan");
		board.removeNotify();
		board.dispose();

		Fake queue = new Fake();
		var roster = new BountiesData(List.of(data.entries.get(0),
			new BountiesData.Entry("Mole", "Giant Mole", "", "", "", "giant-mole", 1),
			new BountiesData.Entry("Barrows", "Barrows", "", "", "", "barrows", 1)), Map.of());
		var live = new BountiesPanel(queue.context(), roster);
		live.addNotify();
		live.scanNext();
		live.updateRows();
		check(named(live, "bb-group-PENDING") != null && named(live, "bb-row-Mole") != null
			&& named(live, "bb-row-Barrows") != null && named(live, "bb-group-UNKNOWN") == null,
			"saved bank shows the entire queue while the first plan is outstanding");
		queue.publish(snapshot(2));
		queue.callback.accept(plan(CombatAdvisor.Plan.Validity.PROVISIONAL, CombatAdvisor.Plan.Status.RECOMMENDED, List.of()));
		live.scanNext();
		check("Giant Mole/melee".equals(queue.called), "first passes take priority over alternate styles");
		check(queue.planned.revision() == 1, "stock change mid-scan keeps one consistent snapshot");
		var late = queue.callback;
		live.checkTimedOut();
		live.scanNext();
		check("Barrows/melee".equals(queue.called), "a missing callback cannot stop later encounters");
		late.accept(verified);
		check(live.model().result("Mole").readiness != BountiesModel.Readiness.READY, "late result ignored");
		live.updateRows();
		click(live, "bb-row-Mole");
		queue.callback.accept(verified);
		live.scanNext();
		check("Giant Mole/ranged".equals(queue.called), "selected fight gets next check");
		queue.callback.accept(verified);
		live.scanNext();
		check("Scurrius/ranged".equals(queue.called), "remaining retry resumes");
		queue.callback.accept(verified);
		live.updateRows();
		check(named(live, "bb-group-PENDING") == null && named(live, "bb-scan") == null
			&& named(live, "bb-group-READY") != null, "queue drains completely");
		click(live, "bb-refresh");
		live.scanNext();
		check(queue.planned.revision() == 2, "refresh reads the latest item quantities");
		live.removeNotify();
		live.dispose();
	}

	private static FixtureSnapshot progressSnapshot(long revision, QuestState quest, Integer kills) {
		var b = FixtureSnapshot.builder(snapshot(1).scope()).generation(1).revision(revision)
			.membersWorld(Evidence.verified(true,NOW,"test")).container(snapshot(1).container(Container.BANK));
		if (quest != null) b.quest("Dragon Slayer II",Evidence.verified(quest,NOW,"test"));
		if (kills != null) b.officialKc("vorkath",Evidence.count(kills,NOW,"test"));
		return b.build();
	}

	private static FixtureSnapshot assigned(long revision, int left) {
		return FixtureSnapshot.builder(snapshot(1).scope()).generation(1).revision(revision)
			.membersWorld(Evidence.verified(true, NOW, "test")).container(snapshot(1).container(Container.BANK))
			.slayer(new FixtureSnapshot.SlayerAssignment(Evidence.verified(left > 0, NOW, "test"), Evidence.count(left,NOW,"test"),
				Evidence.unknown(), Evidence.verified(5,NOW,"test"), Evidence.verified("Cave krakens",NOW,"test"), Evidence.unknown())).build();
	}

	private static FixtureSnapshot snapshot(long revision) {
		return FixtureSnapshot.builder(AccountScope.of(AccountScope.LIVE_PREFIX + "A", 1)).generation(1).revision(revision)
			.membersWorld(Evidence.verified(true,NOW,"test"))
			.quest("Dragon Slayer II", Evidence.verified(QuestState.NOT_STARTED, NOW, "test"))
			.container(new ContainerObservation(Container.BANK, ContainerState.HISTORICAL, NOW, "test", Map.of(1, revision))).build();
	}

	private static CombatAdvisor.Plan plan(CombatAdvisor.Plan.Validity v, CombatAdvisor.Plan.Status s, List<String> readiness) {
		CombatAdvisor.Cell cell = new CombatAdvisor.Cell(CombatAdvisor.Cell.Kind.EMPTY, 0, 0, 0, "", "");
		return new CombatAdvisor.Plan(v, s, s.label, "", "Rat bone melee", Collections.nCopies(11, cell),
			Collections.nCopies(28, cell), List.of(), readiness, List.of(), List.of(), null);
	}

	private static void check(boolean pass, String reason) {
		if (!pass) throw new AssertionError(reason);
		assertions++;
	}

	private static void click(Component root, String name) {
		Component c = named(root, name);
		if (!(c instanceof RButton)) throw new AssertionError("Missing button " + name);
		((RButton) c).doClick(0);
	}

	private static Component named(Component c, String name) {
		if (name.equals(c.getName())) return c;
		if (c instanceof java.awt.Container)
			for (Component child : ((java.awt.Container) c).getComponents()) {
				Component found = named(child, name);
				if (found != null) return found;
			}
		return null;
	}

	private static final class Fake implements CombatAdvisor {
		FixtureSnapshot state = snapshot(1), planned;
		Consumer<FixtureSnapshot> listener;
		Consumer<CombatAdvisor.Plan> callback;
		String called, target;
		boolean waiting, dragonEnabled;
		java.util.concurrent.CountDownLatch done;
		@Override public Mode objective(String account, String boss) { return waiting ? null : Mode.BALANCED; }
		@Override public void loadObjectives(FixtureSnapshot snapshot, Runnable loaded) {
			SwingUtilities.invokeLater(() -> waiting = false);
		}
		final UiContext ui = new UiContext(new DefaultFontSource(), (AssetProvider) Proxy.newProxyInstance(
			AssetProvider.class.getClassLoader(), new Class<?>[] {AssetProvider.class},
			(proxy, method, args) -> method.getName().equals("provenance") ? "Bounties test" : null));

		@Override public String slayerGate(FixtureSnapshot s, String boss) {
			return boss.equals("Kraken") && (!s.slayer().active().hasValue() || !s.slayer().active().value()) ? "Cave krakens task" : null;
		}

		@Override public Fit bountyFit(String boss, Plan p, String style) { return boss.equals("Vorkath") ? Fit.CLOSE : Fit.UNKNOWN; }
		@Override public boolean supports(String encounter, String style) {
			if (encounter.equals("Vorkath")) return dragonEnabled && style.equals("ranged");
			return List.of("Kraken", "Scurrius", "Giant Mole", "Barrows").contains(encounter) && (style.equals("melee") || style.equals("ranged")); }

		@Override public void bestInBank(FixtureSnapshot s, String encounter, String style, Consumer<CombatAdvisor.Plan> ready) {
			planned = s;
			called = encounter + "/" + style;
			callback = ready;
			if (done != null) {
				ready.accept(plan(Plan.Validity.VERIFIED, Plan.Status.RECOMMENDED, List.of()));
				if (encounter.equals("Barrows")) done.countDown();
			}
		}

		void publish(FixtureSnapshot state) { this.state = state; listener.accept(state); }

		RouteContext context() {
			return (RouteContext) Proxy.newProxyInstance(RouteContext.class.getClassLoader(), new Class<?>[] {RouteContext.class}, (p, m, a) -> {
				switch (m.getName()) {
					case "navigate": target = (String) a[2]; return null;
					case "registry": return new com.feralenterprises.raccoon.playtest.r02.fixture.Registry(List.of(), List.of());
					case "assets": return com.feralenterprises.raccoon.playtest.r02.shared.R02Assets.none();
					case "snapshot": return state;
					case "ui": return ui;
					case "combatAdvisor": return this;
					case "onSnapshot":
						@SuppressWarnings("unchecked") Consumer<FixtureSnapshot> l = (Consumer<FixtureSnapshot>) a[0];
						listener = l;
						return (Subscription) () -> listener = null;
					default: throw new AssertionError("Unexpected route access: " + m.getName());
				}
			});
		}
	}
}
