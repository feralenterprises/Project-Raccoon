package com.feralenterprises.raccoon.playtest.r02.shared;

import com.feralenterprises.raccoon.playtest.r02.host.AccountStore;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.FightOutcome;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.FightRecorder;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.PvpSnapshot;
import java.util.Map;

/**
 * PVP-001, PLAY: the PvP page (Risk Preview, Last Encounter, Death Recap) from the signed-in character's own game
 * signals, RuneLite-free. The plugin glue reads the client (read-only, client thread) and passes plain values here;
 * REVIEW, demo and tests use {@link #NONE}. Views are delivered on the EDT.
 *
 * <p><b>Own character only.</b> Other players reach this interface as one yes/no ("this character is in player
 * combat"), so monster damage is never called PvP. No other player's name, equipment, prayers, freeze state or
 * location is passed, kept or shown. Nothing here advises, warns or changes a menu.
 */
public interface PvpFeed {
	PvpFeed NONE = new PvpFeed() { };

	/** Client varbits the glue polls: the character's own area and status (ids pinned to RuneLite 1.13.8 gameval). */
	int VARBIT_INSIDE_WILDERNESS = 5963;
	int VARBIT_LMS_IN_GAME = 5314;
	int VARBIT_PVP_AREA = 8121;
	int VARBIT_TELEBLOCK = 4163;

	/** One game tick of the character's own state. Boxed values are null when unread; maps may be null when unread. */
	final class Tick {
		public final boolean lmsWorld, arenaWorld, pvpWorld;
		public final int insideWilderness, lmsInGame, pvpArea, teleblock;
		public final Integer worldY, hp;
		public final FightRecorder.Protection protection;
		public final Map<Integer, Long> inventory, worn;
		public final String weapon;
		public final boolean playerContact, frozen;
		public final Boolean skulled, protectItem;

		public Tick(boolean lmsWorld, boolean arenaWorld, boolean pvpWorld, int insideWilderness, int lmsInGame, int pvpArea,
				int teleblock, Integer worldY, Integer hp, FightRecorder.Protection protection, Map<Integer, Long> inventory,
				Map<Integer, Long> worn, String weapon, boolean playerContact, boolean frozen, Boolean skulled, Boolean protectItem) {
			this.lmsWorld = lmsWorld;
			this.arenaWorld = arenaWorld;
			this.pvpWorld = pvpWorld;
			this.insideWilderness = insideWilderness;
			this.lmsInGame = lmsInGame;
			this.pvpArea = pvpArea;
			this.teleblock = teleblock;
			this.worldY = worldY;
			this.hp = hp;
			this.protection = protection;
			this.inventory = inventory;
			this.worn = worn;
			this.weapon = weapon;
			this.playerContact = playerContact;
			this.frozen = frozen;
			this.skulled = skulled;
			this.protectItem = protectItem;
		}
	}

	// ---------------------------------------------------------------- host (EDT, before live data)

	/** Account persistence for saved fights; the same single disk worker as the rest of the account record. */
	default void attachStore(AccountStore store) { }

	// ---------------------------------------------------------------- client thread (plugin glue)

	/** Bind to a signed-in account (opaque live key); anything from an earlier account is closed and cleared. */
	default void login(String accountKey) { }
	default void tick(Tick tick) { }
	/** True when the Risk Preview is due and the glue should pass {@link #prices} for the carried items. */
	default boolean riskDue() { return false; }
	/** GE guide prices and cache names of the carried items, read only when {@link #riskDue()}. */
	default void prices(Map<Integer, Long> prices, Map<Integer, String> names) { }
	/** A damage hitsplat on this character (heals excluded by the glue). */
	default void hitTaken(int amount) { }
	/** This character's own hitsplat on a player; 0 is a hit that did no damage. */
	default void hitDealt(int amount) { }
	/** A failed-spell (splash) graphic on the player this character is attacking. */
	default void splash() { }
	default void localDeath() { }
	/** The player this character was attacking died. */
	default void targetDeath() { }
	/** Hop or disconnect: an open fight ends untagged; this account's list stays. */
	default void endSession() { }
	/** Signed out: the view is withdrawn. */
	default void logout() { }
	/** Host stop: nothing is published afterwards. */
	default void close() { }

	// ---------------------------------------------------------------- EDT (page)

	default PvpSnapshot view() { return PvpSnapshot.SIGNED_OUT; }
	/** Runs on the EDT when the view changes; returns a handle that removes the listener. */
	default Runnable onChange(Runnable listener) { return () -> { }; }
	/** The player's own outcome tag for one of this account's fights. */
	default void retag(String accountKey, String fightId, FightOutcome outcome) { }
}
