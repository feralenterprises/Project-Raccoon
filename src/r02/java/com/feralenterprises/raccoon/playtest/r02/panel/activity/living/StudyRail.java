package com.feralenterprises.raccoon.playtest.r02.panel.activity.living;

import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.ui.r02.R02Look;
import com.feralenterprises.raccoon.ui.r02.R02Skin;
import com.feralenterprises.raccoon.ui.r02.art.ArtCache;
import com.feralenterprises.raccoon.ui.r02.art.ArtIndex;
import com.feralenterprises.raccoon.ui.r02.env.AmbientClock;
import com.feralenterprises.raccoon.ui.r02.env.EnvironmentCatalog;
import com.feralenterprises.raccoon.ui.r02.env.RouteBackdrops;
import com.feralenterprises.raccoon.ui.r02.type.R02Type;
import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

/** Maps the research launch's existing R02 destinations to native cache sprites. */
public final class StudyRail {
	public static final Map<RouteId, Integer> SPRITES = Map.ofEntries(
		Map.entry(RouteId.HOME, 355), Map.entry(RouteId.PATHFINDER, 3039), Map.entry(RouteId.OUTFIT, 778),
		Map.entry(RouteId.ACTIVITY, 774), Map.entry(RouteId.FILES, 776), Map.entry(RouteId.BANK, 900),
		Map.entry(RouteId.QUESTS, 835), Map.entry(RouteId.CHRONICLE, 216), Map.entry(RouteId.BOUNTIES, 1096),
		Map.entry(RouteId.FRIENDS, 782), Map.entry(RouteId.XPSTASH, 1196));

	private StudyRail() { }

	public static R02Look look(R02Look existing, AmbientClock clock, Function<String, BufferedImage> nativeArt) {
		R02Skin skin = existing == null ? new R02Skin(
			new ArtCache(ArtIndex.parse("{\"schema\":\"raccoon-art-index/1\",\"entries\":[]}"),
				name -> null, Runnable::run, 1, true),
			new R02Type(), EnvironmentCatalog.parse("{\"outfitter_by_boss\":{},\"activity_by_state\":{}}"),
			RouteBackdrops.parse("{\"$schema\":\"raccoon-route-backgrounds/1\",\"routes\":{}}"), clock, nativeArt)
			: existing.skin;
		Map<String, String> names = new LinkedHashMap<>();
		SPRITES.forEach((route, id) -> names.put(route.id(), "sprite-" + id + "_0-research"));
		return new R02Look(skin, names);
	}
}
