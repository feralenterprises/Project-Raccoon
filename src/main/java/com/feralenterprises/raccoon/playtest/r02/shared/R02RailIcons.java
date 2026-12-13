package com.feralenterprises.raccoon.playtest.r02.shared;

import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Approved icons for the visible R02 rail destinations. Six use the master's bundled art, and six use
 * native OSRS sprites drawn through RuneLite's SpriteManager (PvP added by the owner on 2026-12-12).
 */
public final class R02RailIcons {
	private R02RailIcons() { }

	private static final Map<RouteId, String> ICONS;
	static {
		Map<RouteId, String> m = new EnumMap<>(RouteId.class);
		m.put(RouteId.HOME, "rail-home");
		m.put(RouteId.PATHFINDER, "sprite-3039_0-icon-compass");
		m.put(RouteId.OUTFIT, "sprite-778_0-rs2-tab-equipment--v1");
		m.put(RouteId.ACTIVITY, "rail-activity");
		m.put(RouteId.FILES, "rail-files");
		m.put(RouteId.BANK, "rail-bank");
		m.put(RouteId.QUESTS, "sprite-835_0-quests-page-icon-blue-quests");
		m.put(RouteId.CHRONICLE, "rail-chronicle");
		m.put(RouteId.BOUNTIES, "sprite-1096_0-bounty-hunter-target-wealth-1-very-low");
		m.put(RouteId.FRIENDS, "rail-friends");
		// PVP-001: native player-killer skull (legacy SpriteID.PLAYER_KILLER_SKULL = 439, file 0).
		m.put(RouteId.PVP, "sprite-439_0-player-killer-skull");
		m.put(RouteId.XPSTASH, "sprite-1196_0-minimap-orb-xp");
		ICONS = Collections.unmodifiableMap(m);
	}

	public static Map<RouteId, String> byRoute() { return ICONS; }

	/** Destination id -> art name, for the framework rail. */
	public static Map<String, String> byDestination() {
		Map<String, String> out = new LinkedHashMap<>();
		ICONS.forEach((r, n) -> out.put(r.id(), n));
		return out;
	}

	/** The native sprite (archive, file) of a {@code sprite-<archive>_<file>-...} name, or null for bundled art. */
	public static int[] sprite(String name) {
		if (name == null || !name.startsWith("sprite-")) return null;
		int us = name.indexOf('_'), dash = name.indexOf('-', 7);
		if (us < 0 || dash < us) return null;
		return new int[] {Integer.parseInt(name.substring(7, us)), Integer.parseInt(name.substring(us + 1, dash))};
	}
}
