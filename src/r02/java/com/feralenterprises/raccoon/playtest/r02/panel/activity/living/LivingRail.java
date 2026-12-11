package com.feralenterprises.raccoon.playtest.r02.panel.activity.living;

import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.ui.r02.R02Look;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Living Gielinor navigation: every rail destination drawn with a native game sprite, read through RuneLite's
 * SpriteManager like the approved rail's native entries (the set the Phase II study introduced and the owner asked to
 * restore). Labels, routes, keyboard order and accessibility are the rail's own and unchanged. Reuses the attached look's
 * skin and shared ambient clock; it never creates a second clock.
 */
public final class LivingRail {
	private LivingRail() { }

	public static final Map<RouteId, Integer> SPRITES = Map.ofEntries(
		Map.entry(RouteId.HOME, 355), Map.entry(RouteId.PATHFINDER, 3039), Map.entry(RouteId.OUTFIT, 778),
		Map.entry(RouteId.ACTIVITY, 774), Map.entry(RouteId.FILES, 776), Map.entry(RouteId.BANK, 900),
		Map.entry(RouteId.QUESTS, 835), Map.entry(RouteId.CHRONICLE, 216), Map.entry(RouteId.BOUNTIES, 1096),
		Map.entry(RouteId.FRIENDS, 782), Map.entry(RouteId.XPSTASH, 1196));

	/** The art name the rail resolves through the native sprite path for a destination. */
	public static String name(RouteId r) { return "sprite-" + SPRITES.get(r) + "_0-living"; }

	/** The same look with native rail icons; null when no look is attached (prototype painting keeps its monograms). */
	public static R02Look look(R02Look existing) {
		if (existing == null) return null;
		Map<String, String> names = new LinkedHashMap<>(existing.railIcons());
		SPRITES.forEach((route, id) -> names.put(route.id(), name(route)));
		return new R02Look(existing.skin, names);
	}
}
