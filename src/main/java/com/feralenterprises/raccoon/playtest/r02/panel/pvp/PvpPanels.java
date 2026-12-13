package com.feralenterprises.raccoon.playtest.r02.panel.pvp;

import com.feralenterprises.raccoon.playtest.r02.shared.Lane;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteRegistration;

/** PVP-001 (Lane B, Combat and encounters): the PvP page. Registered from {@code outfit.OutfitPanels}. */
public final class PvpPanels {
	private PvpPanels() { }

	public static RouteRegistration registration() {
		return new RouteRegistration(RouteId.PVP, Lane.COMBAT.name(), PvpPanel::new);
	}
}
