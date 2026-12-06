package com.feralenterprises.raccoon.playtest.r02.host;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;

/**
 * PLAY mode: the central account intelligence behind a live scope (quests, diaries, account mode, Slayer, Collection
 * Log, official counts), RuneLite-free so the host and its tests compile without the game client. The native
 * implementation ships only in the real host JAR and is loaded by name ({@link HostLifecycle}); absent, nothing changes.
 * Methods run on the EDT unless explicitly documented otherwise. {@link LiveFrame} drives it: a scope begins with its binding generation, each live
 * publication projects into that scope's own snapshot builder (a refused projection publishes the base snapshot only),
 * and a scope ends exactly once (terminal history handoff) before it is cleared, replaced or the account store closes.
 */
public interface AccountIntelligence {
	/** A live scope now shows this account; intelligence for any other scope must already have ended. */
	void begin(AccountScope scope, int generation);

	/** Adds this scope's account intelligence to its snapshot; false refuses the projection (base snapshot only). */
	boolean project(AccountScope scope, int generation, FixtureSnapshot.Builder builder);

	/** Optional self-reported fallback; implementations reject stale/foreign scopes and invalid keys. */
	default boolean requestCollectionSync(AccountScope scope) { return false; }
	default boolean canEnterManualKc(AccountScope scope, String key) { return false; }
	default boolean enterManualKc(AccountScope scope, String key, int value) { return false; }

	/** Any thread, as an exception to the EDT lifecycle: read the current authenticated mode witness. */
	default java.util.Optional<FixtureSnapshot.ModeWitness> modeWitness(String accountKey) { return java.util.Optional.empty(); }

	/** The scope ended (logout, relog, another account, session end): fence producers and hand off final history. */
	void end(AccountScope scope);

	/** The run ends, after every scope ended and before the account store closes. Idempotent. */
	void close();

	/** Optional recipient of admitted, live game-chat KC observations on the client thread. */
	default void setSessionCounts(java.util.function.BiConsumer<String, java.util.Map<String, Long>> listener) { }
}
