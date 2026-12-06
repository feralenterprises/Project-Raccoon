package com.feralenterprises.raccoon.playtest.r02.objective;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * OBJ-001: the one objective service every panel reads (Feral Files manages, Current Activity consumes, Home and
 * Pathfinder may read later). EDT only. It decides <em>what</em> the player is trying to achieve and records actual
 * progress; it never plans <em>how</em> (that is Pathfinder's). REVIEW, demo and tests without a host use {@link #NONE}.
 */
public interface Objectives {
	Objectives NONE = new Objectives() { };

	/** Whether objectives can be shown and changed for the current account. */
	enum Availability {
		/** No objective service in this mode (REVIEW, demo). */
		NONE,
		/** Signed out: nothing to show. */
		SIGNED_OUT,
		/** The account's saved objectives are being read; changes wait. */
		LOADING,
		/** Ready: objectives are shown and can be changed. */
		READY,
		/** Shown, but not saved (a newer build wrote the file, or saving failed repeatedly). */
		READ_ONLY
	}

	/** Every objective of the current account with its evaluated progress, open ones first. */
	final class Board {
		public static final Board NONE = new Board(Availability.NONE, null, List.of(), null);
		public final Availability availability;
		public final String account;
		public final List<ObjectiveProgress> entries;
		/** A plain-language note about loading or saving (for example "Saved objectives were recovered from backup"). */
		public final String notice;
		public Board(Availability availability, String account, List<ObjectiveProgress> entries, String notice) {
			this.availability = availability;
			this.account = account;
			this.entries = Collections.unmodifiableList(entries);
			this.notice = notice;
		}
	}

	default Board board() { return Board.NONE; }

	/** Open objectives (active or paused) that the given activity can contribute to, for Current Activity. */
	default List<ObjectiveProgress> relevantTo(String activityId) { return List.of(); }

	/** Templates the player may create in this build. */
	default List<ObjectiveTemplates.Template> templates() { return List.of(); }

	/** Creates an objective for {@code scope}'s account; false when the scope is not current, not loaded, or invalid. */
	default boolean create(AccountScope scope, String templateId, Map<String, String> params) { return false; }

	/** Pause, resume ({@link Objective.State#ACTIVE}) or archive; false when refused. */
	default boolean setState(AccountScope scope, String objectiveId, Objective.State state) { return false; }

	/** Runs on the EDT after any change to the board; returns a handle that removes the listener. */
	default Runnable onChange(Runnable listener) { return () -> { }; }
}
