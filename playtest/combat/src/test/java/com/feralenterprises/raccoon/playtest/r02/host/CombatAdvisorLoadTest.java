package com.feralenterprises.raccoon.playtest.r02.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The PLAY host's reflective load finds the real adapter (constructor and store), as the plugin build packages it. */
public class CombatAdvisorLoadTest {
	@Test
	public void thePlayHostLoadsBurrowsAdvisorWithItsSetupStore() throws Exception {
		List<String> events = new ArrayList<>();
		CombatAdvisor a = HostLifecycle.combatAdvisor(getClass().getClassLoader(), (e, d) -> events.add(e + ": " + d),
			Files.createTempDirectory("r02-load"));
		assertNotNull(a, "loaded: " + events);
		assertEquals("com.feralenterprises.raccoon.playtest.r02.combat.BurrowCombatAdvisor", a.getClass().getName());
		assertTrue(a.storesLoadouts());
		assertTrue(a.supports("Vorkath", "ranged"));
		assertTrue(events.stream().anyMatch(e -> e.contains("planner ready")), events.toString());
	}

	@Test
	public void thePlayHostLoadsBurrowsActivityEngine() {
		List<String> events = new ArrayList<>();
		com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed f = HostLifecycle.activityFeed(getClass().getClassLoader(), (e, d) -> events.add(e + ": " + d));
		assertNotNull(f, "loaded: " + events);
		assertEquals("com.feralenterprises.raccoon.playtest.r02.combat.BurrowActivityFeed", f.getClass().getName());
		assertTrue(f.polledVars().length > 0, "Burrow's rule adapters name the vars to poll");
		assertTrue(events.stream().anyMatch(e -> e.contains("engine ready")), events.toString());
	}
}
