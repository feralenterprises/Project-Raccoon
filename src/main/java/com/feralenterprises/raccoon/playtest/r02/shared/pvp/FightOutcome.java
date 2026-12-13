package com.feralenterprises.raccoon.playtest.r02.shared.pvp;

import java.util.List;

/**
 * PVP-001: how a fight ended. Only a death of the local player is detected with certainty; a win is suggested when
 * the player being attacked dies. Escapes and disengages are tagged by the player, because the client cannot tell
 * them apart from a quiet pause.
 */
public enum FightOutcome {
	UNTAGGED("Not tagged"),
	WIN("Win"),
	DEATH("Death"),
	ESCAPE("Escape"),
	DISENGAGE("Disengage");

	public final String label;

	FightOutcome(String label) { this.label = label; }

	/** Outcomes the player can pick in the panel. */
	public static final List<FightOutcome> TAGGABLE = List.of(WIN, ESCAPE, DISENGAGE, DEATH);

	public static FightOutcome parse(String value) {
		if (value != null) for (FightOutcome outcome : values()) if (outcome.name().equals(value)) return outcome;
		return UNTAGGED;
	}
}
