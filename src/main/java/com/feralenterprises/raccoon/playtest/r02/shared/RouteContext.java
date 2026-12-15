package com.feralenterprises.raccoon.playtest.r02.shared;

import com.feralenterprises.raccoon.playtest.r02.fixture.Appearance;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureAction;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureClock;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.fixture.Subscription;
import com.feralenterprises.raccoon.ui.shell.RouteRequest;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.util.function.Consumer;

/**
 * Everything a route page may use; the narrowest interface the dispatch allows. One context per page instance: its
 * subscriptions close automatically when the shell discards the page (scope change), so a page never sees another
 * scope's data. Cross-panel links go through {@link #navigate} with route ids and stable payload ids only.
 */
public interface RouteContext {
	RouteId route();
	UiContext ui();

	/** The current immutable snapshot; never null while the page exists. */
	FixtureSnapshot snapshot();
	/** Whether this page is running with the explicit offline review. */
	default boolean preview() { return !snapshot().scope().live(); }
	Registry registry();
	R02Assets assets();
	FixtureClock clock();
	Appearance appearance();

	/** The native configuration surface and its current, account-scoped publication, when mounted in PLAY. */
	default com.feralenterprises.raccoon.ui.shell.RaccoonShell settingsShell() { return null; }
	default FixtureSnapshot settingsAccountSnapshot() { return null; }
	default BankPlacement bankPlacement() { return null; }

	/** Newer revisions of the same scope, on the EDT. Closed automatically with the page. */
	Subscription onSnapshot(Consumer<FixtureSnapshot> listener);
	/** Appearance changes, on the EDT. Closed automatically with the page. */
	Subscription onAppearance(Consumer<Appearance> listener);

	void navigate(RouteId route);
	void navigate(RouteId route, RouteRequest.Param param, String id);
	void dispatch(FixtureAction action);

	/**
	 * Changes the shared appearance (Settings). Every page receives it through {@link #onAppearance}. Added for Lane E,
	 * whose Settings page previously needed the whole dispatcher. Implementations that cannot change it refuse.
	 */
	default void setAppearance(Appearance appearance) { throw new UnsupportedOperationException("appearance is read-only here"); }

	/** Self-reported KC fallback. The scope is captured before any modal input and checked again at submission. */
	/** Request a new live observation. Callback on EDT reports dispatch, never bank freshness. */
	default boolean requestResync(Consumer<Boolean> result) { return false; }
	default boolean requestCollectionSync(AccountScope scope) { return false; }
	default boolean canEnterManualKc(AccountScope scope, String key) { return false; }
	default boolean enterManualKc(AccountScope scope, String key, int value) { return false; }

	/** PLAY: account-aware combat planning (Best in Bank); {@link CombatAdvisor#NONE} in REVIEW, demo and tests. */
	default CombatAdvisor combatAdvisor() { return CombatAdvisor.NONE; }

	/** PLAY: Current Activity from the account's own game signals; {@link ActivityFeed#NONE} in REVIEW, demo and tests. */
	default ActivityFeed activityFeed() { return ActivityFeed.NONE; }

	/** PVP-001, PLAY: the PvP page's feed from the character's own game signals; {@link PvpFeed#NONE} in REVIEW, demo and tests. */
	default PvpFeed pvpFeed() { return PvpFeed.NONE; }

	default FriendsPreferences friendsPreferences() { return FriendsPreferences.NONE; }
	default OutfitPreferences outfitPreferences() { return OutfitPreferences.NONE; }
	default DropPreferences dropPreferences() { return DropPreferences.NONE; }
	/** Wilderness Best in Bank opt-in and kit limits (production host only). */
	default WildernessSettings wildernessSettings() { return WildernessSettings.NONE; }

	/** PLAY (BIB-001.4): what the Outfitter offers the player's own bank controls; {@link BankPreparation.Board#NONE} otherwise. */
	default BankPreparation.Board bankPreparation() { return BankPreparation.Board.NONE; }

	default SwapHighlight swapHighlight() { return null; }

	/** OBJ-001: the account's persistent objectives (Feral Files manages, Current Activity reads); NONE in REVIEW and demo. */
	default com.feralenterprises.raccoon.playtest.r02.objective.Objectives objectives() {
		return com.feralenterprises.raccoon.playtest.r02.objective.Objectives.NONE;
	}
}
