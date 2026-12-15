package com.feralenterprises.raccoon.production;

import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import java.util.EnumSet;

public final class PackageSmokeTest {
	public static void main(String[] args) throws Exception {
		var catalogs = BundledSidebar.Catalogs.load();
		var routes = EnumSet.noneOf(RouteId.class);
		for (var registration : catalogs.routes) {
			if (!routes.add(registration.route())) throw new AssertionError("duplicate registration");
		}
		for (var id : new RouteId[]{RouteId.OUTFIT, RouteId.ACTIVITY, RouteId.CHRONICLE, RouteId.FILES,
			RouteId.PATHFINDER, RouteId.XPSTASH, RouteId.BOUNTIES, RouteId.FRIENDS, RouteId.BANK})
			if (!routes.contains(id)) throw new AssertionError(id);
		if (!net.runelite.client.plugins.Plugin.class.isAssignableFrom(RaccoonPlugin.class))
			throw new AssertionError("entry");
		System.out.println("PASS production entry, packaged catalogs and " + routes.size() + " distinct routes");
	}
}
