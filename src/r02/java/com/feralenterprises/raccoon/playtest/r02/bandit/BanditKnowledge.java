package com.feralenterprises.raccoon.playtest.r02.bandit;

import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.panel.outfit.CombatCatalog;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.PathfinderData;
import com.feralenterprises.raccoon.playtest.r02.panel.xpstash.BanditXp;
import java.util.Map;
import java.util.Objects;

public final class BanditKnowledge {
	final Registry registry;
	final PathfinderData pathfinder;
	final CombatCatalog outfits;
	final BanditXp xp;
	final Map<String, String> pets;

	/** Already-loaded catalogues supplied by the host. Pets map observed keys to approved display names. */
	public BanditKnowledge(Registry registry, PathfinderData pathfinder, CombatCatalog outfits, BanditXp xp, Map<String, String> pets) {
		this.registry = Objects.requireNonNull(registry);
		this.pathfinder = Objects.requireNonNull(pathfinder);
		this.outfits = Objects.requireNonNull(outfits);
		this.xp = Objects.requireNonNull(xp);
		this.pets = Map.copyOf(pets);
	}
}
