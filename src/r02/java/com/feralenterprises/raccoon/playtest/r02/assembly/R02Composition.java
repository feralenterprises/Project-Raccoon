package com.feralenterprises.raccoon.playtest.r02.assembly;

import com.feralenterprises.raccoon.playtest.r02.fixture.Appearance;
import com.feralenterprises.raccoon.playtest.r02.shared.FriendsPreferences;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.host.AccountIntelligence;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureAction;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureClock;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.fixture.Subscription;
import com.feralenterprises.raccoon.playtest.r02.shared.Lane;
import com.feralenterprises.raccoon.playtest.r02.shared.R02Assets;
import com.feralenterprises.raccoon.playtest.r02.shared.R02Environment;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteContext;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteRegistration;
import com.feralenterprises.raccoon.ui.component.StateNotice;
import com.feralenterprises.raccoon.ui.lifecycle.Disposable;
import com.feralenterprises.raccoon.ui.shell.Destination;
import com.feralenterprises.raccoon.ui.shell.Navigator;
import com.feralenterprises.raccoon.ui.shell.Placeholder;
import com.feralenterprises.raccoon.ui.shell.RaccoonShell;
import com.feralenterprises.raccoon.ui.shell.RouteRequest;
import com.feralenterprises.raccoon.ui.theme.TextScale;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;

/**
 * The R02 composition root (shared owner only). Builds the 14-route navigator and the existing adaptive shell,
 * installs lane registrations (each checked against the dispatch ownership table), binds the fixture dispatcher as
 * the shell's single account source and enforces the scope rule: a new scope discards every route page, closes every
 * page subscription and resets history to Home.
 */
public final class R02Composition implements Disposable {
	private final UiContext ui;
	private final FixtureDispatcher fixtures;
	private AccountIntelligence accountIntelligence;
	public void setAccountIntelligence(AccountIntelligence value) { requireEdt(); accountIntelligence = value; }
	/** PLAY: the host's combat planner (Burrow core); NONE otherwise. Set once, before pages are built. */
	private com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor combatAdvisor = com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.NONE;

	private com.feralenterprises.raccoon.playtest.r02.objective.Objectives objectives = com.feralenterprises.raccoon.playtest.r02.objective.Objectives.NONE;
	/** OBJ-001: the host's objective service for every page; NONE keeps REVIEW and demo unchanged. EDT. */
	public void setObjectives(com.feralenterprises.raccoon.playtest.r02.objective.Objectives o) {
		objectives = o == null ? com.feralenterprises.raccoon.playtest.r02.objective.Objectives.NONE : o;
	}

	private com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed activityFeed = com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed.NONE;
	/** PLAY: Current Activity from Burrow's engine; NONE in REVIEW, demo and tests. EDT, before pages read it. */
	public void setActivityFeed(com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed f) { activityFeed = java.util.Objects.requireNonNull(f); }
	public void setCombatAdvisor(com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor a) { combatAdvisor = java.util.Objects.requireNonNull(a); }
	/** PLAY (BIB-001.4): the bank-preparation offer; cleared whenever the page changes, so it is only ever what is shown. */
	private com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation.Board bankPreparation = com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation.Board.NONE;
	public void setBankPreparation(com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation.Board b) { bankPreparation = java.util.Objects.requireNonNull(b); }
	private FriendsPreferences friendsPreferences = FriendsPreferences.NONE;
	public void setFriendsPreferences(FriendsPreferences preferences) { friendsPreferences = Objects.requireNonNull(preferences); }
	private final boolean nativeSettings;
	private com.feralenterprises.raccoon.playtest.r02.shared.BankPlacement bankPlacement;
	public void setBankPlacement(com.feralenterprises.raccoon.playtest.r02.shared.BankPlacement placement) { bankPlacement = placement; }
	private final R02Assets assets;
	private final Navigator nav;
	private final RaccoonShell shell;
	private final Object source = new Object();
	private final Map<RouteId, RouteRegistration> registrations = new EnumMap<>(RouteId.class);
	private final List<Subscription> pageSubscriptions = new ArrayList<>();
	private final Runnable onClear = this::closePageSubscriptions;
	private boolean disposed;

	public R02Composition(UiContext ui, FixtureDispatcher fixtures, R02Assets assets, Collection<RouteRegistration> lanes) {
		this(ui, fixtures, assets, lanes, false);
	}

	public R02Composition(UiContext ui, FixtureDispatcher fixtures, R02Assets assets, Collection<RouteRegistration> lanes,
			boolean nativeSettings) {
		requireEdt();
		this.nativeSettings = nativeSettings;
		this.ui = Objects.requireNonNull(ui);
		this.fixtures = Objects.requireNonNull(fixtures);
		this.assets = Objects.requireNonNull(assets);
		for (RouteRegistration r : lanes) {
			Lane owner = Lane.owning(r.route());
			if (!owner.name().equals(r.owner()))
				throw new IllegalArgumentException(r.route() + " is owned by " + owner + ", not " + r.owner());
			if (registrations.put(r.route(), r) != null) throw new IllegalArgumentException("duplicate registration for " + r.route());
		}
		List<Destination> all = new ArrayList<>();
		for (RouteId r : RouteId.values()) {
			Destination d = r.destination();
			all.add(nativeSettings && r == RouteId.SETTINGS
				? new Destination(d.id(), d.label(), d.monogram(), d.group(), d.deferred(), false, d.inRail()) : d);
		}
		nav = new Navigator(all);
		applyTypography(fixtures.appearance());
		shell = new RaccoonShell(ui, nav);
		for (RouteId r : RouteId.values()) shell.register(r.id(), R02Environment.of(r).frameworkEnvironment(), () -> page(r));
		shell.addClearListener(onClear);
		shell.attachAccountSource(source, this::shellDisposed);
		appearanceSubscription = fixtures.onAppearance(this::applyTypography);
		fixtures.setOnScopeChange(this::scopeChanged);
	}

	public RaccoonShell shell() { return shell; }
	public Navigator navigator() { return nav; }
	public FixtureDispatcher fixtures() { return fixtures; }
	/** Routes with no lane registration yet render the framework placeholder; a complete candidate has none. */
	public List<RouteId> unregisteredRoutes() {
		List<RouteId> out = new ArrayList<>();
		for (RouteId r : RouteId.values()) if (!registrations.containsKey(r)) out.add(r);
		return Collections.unmodifiableList(out);
	}
	public int openPageSubscriptions() { return pageSubscriptions.size(); }

	/** Publishes the first snapshot (bind generation first) and opens Home. EDT only. */
	public void start(FixtureSnapshot first) {
		requireEdt();
		if (!fixtures.publish(first)) throw new IllegalArgumentException("initial snapshot refused (generation " + first.generation() + ")");
	}

	/**
	 * Hides every scoped value now (host account-scope guard): retires the binding generation so queued publications
	 * are refused, clears held values, closes page subscriptions and shows the shared "unavailable" notice. The next
	 * publication must carry a new scope, which discards the old pages. EDT only; no-op once disposed.
	 */
	public void suspend() {
		requireEdt();
		if (disposed || shell.isDisposed()) return;
		fixtures.bind();
		shell.hideAccount(source, StateNotice.Presence.UNAVAILABLE);
		closePageSubscriptions();
	}

	private void scopeChanged(FixtureSnapshot s) {
		if (disposed || shell.isDisposed()) return;
		nav.resetHistory(RouteRequest.of(RouteId.HOME.id()));
		shell.showAccount(source, s.scope());
	}

	private JComponent page(RouteId r) {
		RouteRegistration reg = registrations.get(r);
		if (reg == null) return Placeholder.forDestination(ui, nav.destination(r.id()));
		return reg.factory().create(new PageContext(r));
	}

	private void closePageSubscriptions() {
		bankPreparation.retract(); // another page, another account or a stop: nothing stays offered from the old page
		List<Subscription> copy = new ArrayList<>(pageSubscriptions);
		pageSubscriptions.clear();
		copy.forEach(Subscription::close);
	}

	/** Disposes the shell; the shell's disposal callback closes every page subscription. Idempotent. EDT only. */
	@Override
	public void dispose() {
		requireEdt();
		if (!shell.isDisposed()) shell.dispose();
		shellDisposed();
	}

	private void applyTypography(Appearance a) {
		ui.setTypography(TextScale.valueOf(a.size().name()),
			a.weight() == Appearance.Weight.BOLD);
	}

	private void shellDisposed() {
		if (disposed) return;
		disposed = true;
		if (appearanceSubscription != null) appearanceSubscription.close();
		closePageSubscriptions();
		fixtures.setOnScopeChange(s -> { });
	}

	private Subscription appearanceSubscription;

	private static void requireEdt() {
		if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("EDT only");
	}

	private final class PageContext implements RouteContext {
		private final RouteId route;
		PageContext(RouteId route) { this.route = route; }

		@Override public RouteId route() { return route; }
		@Override public UiContext ui() { return ui; }
		@Override public FixtureSnapshot snapshot() { return fixtures.current(); }
		@Override public Registry registry() { return fixtures.registry(); }
		@Override public R02Assets assets() { return assets; }
		@Override public com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor combatAdvisor() { return combatAdvisor; }
		@Override public com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed activityFeed() { return activityFeed; }
		@Override public com.feralenterprises.raccoon.playtest.r02.objective.Objectives objectives() { return objectives; }
		@Override public com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation.Board bankPreparation() { return bankPreparation; }
		@Override public FixtureClock clock() { return fixtures.clock(); }
		@Override public FriendsPreferences friendsPreferences() { return friendsPreferences; }
		@Override public Appearance appearance() { return fixtures.appearance(); }
		@Override public RaccoonShell settingsShell() { return nativeSettings ? shell : null; }
		@Override public FixtureSnapshot settingsAccountSnapshot() {
			FixtureSnapshot s = fixtures.current();
			return !disposed && s != null && s.scope().live() && s.generation() == fixtures.generation() ? s : null;
		}
		@Override public com.feralenterprises.raccoon.playtest.r02.shared.BankPlacement bankPlacement() { return bankPlacement; }

		@Override public Subscription onSnapshot(Consumer<FixtureSnapshot> l) { return track(fixtures.onSnapshot(l)); }
		@Override public Subscription onAppearance(Consumer<Appearance> l) { return track(fixtures.onAppearance(l)); }

		private Subscription track(Subscription s) {
			pageSubscriptions.add(s);
			return () -> { pageSubscriptions.remove(s); s.close(); };
		}

		@Override public void navigate(RouteId r) { nav.navigate(r.id()); }
		@Override public void navigate(RouteId r, RouteRequest.Param p, String id) { nav.navigate(RouteRequest.of(r.id(), p, id)); }
		@Override public boolean requestCollectionSync(AccountScope scope) {
			FixtureSnapshot s=fixtures.current();
			return !disposed&&accountIntelligence!=null&&s!=null&&s.scope().equals(scope)&&s.generation()==fixtures.generation()&&accountIntelligence.requestCollectionSync(scope);
		}
		@Override public boolean canEnterManualKc(AccountScope scope, String key) {
			FixtureSnapshot current = fixtures.current();
			return !disposed && accountIntelligence != null && current != null && current.scope().equals(scope)
				&& current.generation() == fixtures.generation() && !current.officialKc(key).hasValue()
				&& accountIntelligence.canEnterManualKc(scope, key);
		}

		@Override public boolean enterManualKc(AccountScope scope, String key, int value) {
			return canEnterManualKc(scope, key) && accountIntelligence.enterManualKc(scope, key, value);
		}

		@Override public void dispatch(FixtureAction a) { fixtures.dispatch(a); }
		@Override public void setAppearance(Appearance a) { fixtures.setAppearance(a); }
	}
}
