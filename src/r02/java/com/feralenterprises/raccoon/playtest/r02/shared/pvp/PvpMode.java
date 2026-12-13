package com.feralenterprises.raccoon.playtest.r02.shared.pvp;

/**
 * PVP-001: where a fight happened, tagged when it is recorded. Practice modes (LMS, PvP Arena) never carry item risk
 * and are kept apart from real-stakes fights so practice can later be compared with the Wilderness.
 */
public enum PvpMode {
	WILDERNESS("Wilderness", true),
	PVP_WORLD("PvP world", true),
	LMS("Last Man Standing", false),
	PVP_ARENA("PvP Arena", false),
	/** A player fight was seen but the area could not be classified. Never treated as practice. */
	UNKNOWN("PvP (area unknown)", true);

	public final String label;
	private final boolean itemsAtRisk;

	PvpMode(String label, boolean itemsAtRisk) { this.label = label; this.itemsAtRisk = itemsAtRisk; }

	public boolean itemsAtRisk() { return itemsAtRisk; }
	public boolean practice() { return !itemsAtRisk; }

	/** Tolerant parse for stored values; unknown text maps to {@link #UNKNOWN}. */
	public static PvpMode parse(String value) {
		if (value != null) for (PvpMode mode : values()) if (mode.name().equals(value)) return mode;
		return UNKNOWN;
	}

	/**
	 * The area from world flags and the client's own area varbits (glue passes plain values); null outside PvP areas.
	 * {@code lms}: world type LAST_MAN_STANDING or the LMS in-game varbit; {@code arena}: world type PVP_ARENA;
	 * {@code pvpWorld}: a PvP world type; {@code insideWilderness} / {@code pvpArea}: the client's area varbits.
	 */
	public static PvpMode classify(boolean lms, boolean arena, boolean insideWilderness, boolean pvpWorld, boolean pvpArea) {
		if (lms) return LMS;
		if (arena) return PVP_ARENA;
		if (insideWilderness) return WILDERNESS;
		if (pvpWorld && pvpArea) return PVP_WORLD;
		return null;
	}

	/** Wilderness level from the standard surface and underground grid; null when outside its rows. */
	public static Integer wildernessLevel(int worldY) {
		int y = worldY > 6400 ? worldY - 6400 : worldY;
		int level = (y - 3520) / 8 + 1;
		return y < 3520 || level < 1 || level > 60 ? null : level;
	}
}
