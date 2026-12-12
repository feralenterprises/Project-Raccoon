package com.feralenterprises.raccoon.playtest.r02.panel.bounties;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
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
		System.out.println("Bounties readiness: " + assertions + "/" + assertions + " passed");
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
		click(panel, "bb-check");
		check(host.callback != null && host.called.equals("Scurrius/melee"), "detail calls existing advisor for selected method");
		host.callback.accept(plan(CombatAdvisor.Plan.Validity.PROVISIONAL, CombatAdvisor.Plan.Status.RECOMMENDED, List.of()));
		check(panel.model().result("Scurrius").readiness == BountiesModel.Readiness.UNKNOWN, "provisional cannot be Ready");
		check(panel.model().result("Scurrius").reason.contains("provisionally"), "a provisional recommendation says what remains");
		click(panel, "bb-check");
		host.callback.accept(plan(CombatAdvisor.Plan.Validity.INVALID, CombatAdvisor.Plan.Status.NOT_READY, List.of("More food required")));
		check(panel.model().result("Scurrius").readiness == BountiesModel.Readiness.NOT_READY
			&& panel.model().result("Scurrius").reason.equals("More food required"), "verified planner preparation reason is actionable");
		click(panel, "bb-check");
		CombatAdvisor.Plan verified = plan(CombatAdvisor.Plan.Validity.VERIFIED, CombatAdvisor.Plan.Status.RECOMMENDED, List.of());
		host.callback.accept(verified);
		check(panel.model().result("Scurrius").readiness == BountiesModel.Readiness.READY, "verified supported setup can be Ready");
		panel.localBack();
		check(named(panel, "bb-group-READY") != null, "successful checked encounter moves into Ready group");
		click(panel, "bb-row-Vorkath");
		check(named(panel, "bb-check") == null && panel.model().result("Vorkath").readiness == BountiesModel.Readiness.LOCKED,
			"verified quest lock cannot trigger a planner request");
		panel.localBack();
		click(panel, "bb-row-Dagannoth_Rex");
		check(named(panel, "bb-check") == null, "no shared Kings setup imputed to an individual King");
		panel.localBack();
		click(panel, "bb-row-Scurrius");
		click(panel, "bb-check");
		Consumer<CombatAdvisor.Plan> expired = host.callback;
		host.publish(snapshot(2));
		expired.accept(verified);
		check(panel.model().result("Scurrius").readiness == BountiesModel.Readiness.UNKNOWN && named(panel, "bb-check").isEnabled(),
			"stock changes retire the open check and prior readiness");
		click(panel, "bb-check");
		Consumer<CombatAdvisor.Plan> signedOut = host.callback;
		host.publish(FixtureSnapshot.builder(AccountScope.signedOut(2)).generation(2).revision(3).build());
		signedOut.accept(verified);
		check(panel.model().result("Scurrius").readiness == BountiesModel.Readiness.UNKNOWN && named(panel, "bb-check") == null,
			"signed out retains no readiness or action");
		panel.dispose();
	}

	private static FixtureSnapshot snapshot(long revision) {
		return FixtureSnapshot.builder(AccountScope.of(AccountScope.LIVE_PREFIX + "A", 1)).generation(1).revision(revision)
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
		FixtureSnapshot state = snapshot(1);
		Consumer<FixtureSnapshot> listener;
		Consumer<CombatAdvisor.Plan> callback;
		String called;
		final UiContext ui = new UiContext(new DefaultFontSource(), (AssetProvider) Proxy.newProxyInstance(
			AssetProvider.class.getClassLoader(), new Class<?>[] {AssetProvider.class},
			(proxy, method, args) -> method.getName().equals("provenance") ? "Bounties test" : null));

		@Override public boolean supports(String encounter, String style) { return encounter.equals("Scurrius") && style.equals("melee"); }

		@Override public void bestInBank(FixtureSnapshot s, String encounter, String style, Consumer<CombatAdvisor.Plan> ready) {
			called = encounter + "/" + style;
			callback = ready;
		}

		void publish(FixtureSnapshot state) { this.state = state; listener.accept(state); }

		RouteContext context() {
			return (RouteContext) Proxy.newProxyInstance(RouteContext.class.getClassLoader(), new Class<?>[] {RouteContext.class}, (p, m, a) -> {
				switch (m.getName()) {
					case "snapshot": return state;
					case "ui": return ui;
					case "combatAdvisor": return this;
					case "assets": return com.feralenterprises.raccoon.playtest.r02.shared.R02Assets.none(); // row portraits: none in tests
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
