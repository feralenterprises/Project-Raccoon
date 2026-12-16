package com.feralenterprises.raccoon.playtest.r02.assembly;

import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.PathfinderPanels;

import com.feralenterprises.raccoon.playtest.r02.fixture.Appearance;
import com.feralenterprises.raccoon.playtest.r02.shared.FriendsPreferences;
import com.feralenterprises.raccoon.playtest.r02.shared.OutfitPreferences;
import com.feralenterprises.raccoon.playtest.r02.shared.DropPreferences;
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
	private java.util.function.BiConsumer<String, java.util.function.Consumer<Boolean>> resync;
	public void setResync(java.util.function.BiConsumer<String, java.util.function.Consumer<Boolean>> action) {
		requireEdt();
		resync = action;
	}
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
	private com.feralenterprises.raccoon.playtest.r02.shared.PvpFeed pvpFeed = com.feralenterprises.raccoon.playtest.r02.shared.PvpFeed.NONE;
	/** PVP-001, PLAY: the PvP page's feed; NONE in REVIEW, demo and tests. EDT, before pages read it. */
	public void setPvpFeed(com.feralenterprises.raccoon.playtest.r02.shared.PvpFeed f) { pvpFeed = java.util.Objects.requireNonNull(f); }
	/** PLAY (BIB-001.4): the bank-preparation offer; cleared whenever the page changes, so it is only ever what is shown. */
	private com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation.Board bankPreparation = com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation.Board.NONE;
	public void setBankPreparation(com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation.Board b) { bankPreparation = java.util.Objects.requireNonNull(b); }
	private FriendsPreferences friendsPreferences = FriendsPreferences.NONE;
	public void setFriendsPreferences(FriendsPreferences preferences) { friendsPreferences = Objects.requireNonNull(preferences); }
	private OutfitPreferences outfitPreferences = OutfitPreferences.NONE;
	private DropPreferences dropPreferences = DropPreferences.NONE;
	public void setOutfitPreferences(OutfitPreferences preferences) { outfitPreferences = Objects.requireNonNull(preferences); }
	public void setDropPreferences(DropPreferences preferences) { dropPreferences = Objects.requireNonNull(preferences); }
	private com.feralenterprises.raccoon.playtest.r02.shared.WildernessSettings wildernessSettings = com.feralenterprises.raccoon.playtest.r02.shared.WildernessSettings.NONE;
	public void setWildernessSettings(com.feralenterprises.raccoon.playtest.r02.shared.WildernessSettings settings) { wildernessSettings = Objects.requireNonNull(settings); }
	private final boolean nativeSettings;
	private com.feralenterprises.raccoon.playtest.r02.shared.SwapHighlight swapHighlight;
	public void setSwapHighlight(com.feralenterprises.raccoon.playtest.r02.shared.SwapHighlight highlight) { swapHighlight = highlight; }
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
	private StateNotice.Presence unavailable;
	private String reconnectingAccount;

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

	/** Publishes a neutral scope, replacing every page and retiring account-specific subscriptions. */
	public void accountUnavailable(StateNotice.Presence notice, int epoch) {
		requireEdt();
		if (disposed || notice == unavailable) return;
		FixtureSnapshot current = fixtures.current();
		if (notice == StateNotice.Presence.RECONNECTING && current != null && current.scope().live())
			reconnectingAccount = current.scope().account();
		else if (notice == StateNotice.Presence.SIGNED_OUT) reconnectingAccount = null;
		unavailable = Objects.requireNonNull(notice);
		fixtures.publishUnavailable(epoch);
	}

	private void scopeChanged(FixtureSnapshot s) {
		if (disposed || shell.isDisposed()) return;
		// Keep only the destination through a temporary game transition. Old pages, payloads and back history retire.
		boolean keepRoute = reconnectingAccount != null && (!s.scope().signedIn()
			|| reconnectingAccount.equals(s.scope().account()));
		if (s.scope().signedIn()) reconnectingAccount = null;
		if (s.scope().live()) unavailable = null;
		// With the Pathfinder atlas window open, the sidebar stays on (or returns to) Pathfinder so the window is picked
		// straight back up by the new page: signed out it shows nothing, signed in it shows that account's own climb.
		String next = keepRoute ? nav.current() : PathfinderPanels.atlasOpen() ? RouteId.PATHFINDER.id() : RouteId.HOME.id();
		nav.resetHistory(RouteRequest.of(next));
		shell.showAccount(source, s.scope());
		if (s.scope().live() && registrations.containsKey(RouteId.BOUNTIES)
				&& combatAdvisor != com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.NONE)
			shell.prepareAccountPage(RouteId.BOUNTIES.id());
	}

	private JComponent page(RouteId r) {
		if (unavailable != null && !referenceRoute(r)) return new StateNotice(ui, unavailable);
		RouteRegistration reg = registrations.get(r);
		if (reg == null) return Placeholder.forDestination(ui, nav.destination(r.id()));
		return reg.factory().create(new PageContext(r));
	}

	private boolean referenceRoute(RouteId r) {
		switch (r) {
			case HOME:
				return unavailable == StateNotice.Presence.SIGNED_OUT;
			case SETTINGS:
			case PATHFINDER:
			case OUTFIT:
			case CHRONICLE:
			case FRIENDS:
				return true;
			default:
				return false;
		}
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
		PathfinderPanels.shutdown();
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
		private final AccountScope owner;
		private final FixtureSnapshot detached;
		private final boolean preview;

		PageContext(RouteId route) {
			this.route = route;
			FixtureSnapshot initial = fixtures.current();
			owner = initial == null ? AccountScope.signedOut(0) : initial.scope();
			preview = unavailable == null && !owner.live();
			detached = FixtureSnapshot.builder(AccountScope.signedOut(owner.epoch())).build();
		}

		private boolean current() {
			FixtureSnapshot s = fixtures.current();
			return !disposed && s != null && owner.equals(s.scope()) && s.generation() == fixtures.generation();
		}

		@Override public boolean preview() { return preview; }

		@Override public RouteId route() { return route; }
		@Override public UiContext ui() { return ui; }
		@Override public FixtureSnapshot snapshot() { return current() ? fixtures.current() : detached; }
		@Override public Registry registry() { return fixtures.registry(); }
		@Override public R02Assets assets() { return assets; }
		@Override public com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor combatAdvisor() { return owner.live() && current() ? combatAdvisor : com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.NONE; }
		@Override public com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed activityFeed() { return ((owner.live() && current()) || settingsAccountSnapshot() != null) ? activityFeed : com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed.NONE; }
		@Override public com.feralenterprises.raccoon.playtest.r02.shared.PvpFeed pvpFeed() { return owner.live() && current() ? pvpFeed : com.feralenterprises.raccoon.playtest.r02.shared.PvpFeed.NONE; }
		@Override public com.feralenterprises.raccoon.playtest.r02.objective.Objectives objectives() { return owner.live() && current() ? objectives : com.feralenterprises.raccoon.playtest.r02.objective.Objectives.NONE; }
		@Override public com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation.Board bankPreparation() { return owner.live() && current() ? bankPreparation : com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation.Board.NONE; }
		@Override public com.feralenterprises.raccoon.playtest.r02.shared.SwapHighlight swapHighlight() {
			return owner.live() && current() ? swapHighlight : null;
		}
		@Override public FixtureClock clock() { return fixtures.clock(); }
		@Override public FriendsPreferences friendsPreferences() { return owner.live() && current() ? friendsPreferences : FriendsPreferences.NONE; }
		@Override public OutfitPreferences outfitPreferences() { return owner.live() && current() ? outfitPreferences : OutfitPreferences.NONE; }
		@Override public DropPreferences dropPreferences() { return owner.live() && current() ? dropPreferences : DropPreferences.NONE; }
		@Override public com.feralenterprises.raccoon.playtest.r02.shared.WildernessSettings wildernessSettings() { return wildernessSettings; }
		@Override public Appearance appearance() { return fixtures.appearance(); }
		@Override public RaccoonShell settingsShell() { return nativeSettings && route == RouteId.SETTINGS && !disposed ? shell : null; }
		@Override public FixtureSnapshot settingsAccountSnapshot() {
			FixtureSnapshot s = fixtures.current();
			return settingsShell() != null && s != null && s.scope().live() && s.generation() == fixtures.generation() ? s : null;
		}
		@Override public com.feralenterprises.raccoon.playtest.r02.shared.BankPlacement bankPlacement() { return bankPlacement; }

		@Override public Subscription onSnapshot(Consumer<FixtureSnapshot> l) { return track(fixtures.onSnapshot(l)); }
		@Override public Subscription onAppearance(Consumer<Appearance> l) { return track(fixtures.onAppearance(l)); }

		private Subscription track(Subscription s) {
			pageSubscriptions.add(s);
			return () -> { pageSubscriptions.remove(s); s.close(); };
		}

		@Override public void navigate(RouteId r) { if (current() || (r == RouteId.CAPTURE && settingsAccountSnapshot() != null)) nav.navigate(r.id()); }
		@Override public void navigate(RouteId r, RouteRequest.Param p, String id) { if (current()) nav.navigate(RouteRequest.of(r.id(), p, id)); }
		@Override public boolean requestResync(java.util.function.Consumer<Boolean> result) {
			FixtureSnapshot active = settingsAccountSnapshot();
            if (active == null && current() && owner.live()) active = snapshot();
            if (active == null || resync == null) return false;
            AccountScope requested = active.scope();
            resync.accept(requested.account(), ok -> {
                FixtureSnapshot fresh = fixtures.current();
                if (!disposed && fresh != null && requested.equals(fresh.scope()) && (current() || settingsAccountSnapshot() != null))
                    result.accept(ok);
            });
			return true;
		}
		@Override public boolean requestCollectionSync(AccountScope scope) {
			FixtureSnapshot s=fixtures.current();
			return (current() || settingsAccountSnapshot() != null)&&accountIntelligence!=null&&s!=null&&s.scope().equals(scope)&&s.generation()==fixtures.generation()&&accountIntelligence.requestCollectionSync(scope);
		}
		@Override public boolean canEnterManualKc(AccountScope scope, String key) {
			FixtureSnapshot current = fixtures.current();
			return current() && accountIntelligence != null && current != null && current.scope().equals(scope)
				&& current.generation() == fixtures.generation() && !current.officialKc(key).hasValue()
				&& accountIntelligence.canEnterManualKc(scope, key);
		}

		@Override public boolean enterManualKc(AccountScope scope, String key, int value) {
			return canEnterManualKc(scope, key) && accountIntelligence.enterManualKc(scope, key, value);
		}

		@Override public void dispatch(FixtureAction a) { if (current()) fixtures.dispatch(a); }
		@Override public void setAppearance(Appearance a) { if (current() || settingsShell() != null) fixtures.setAppearance(a); }
	}
}
