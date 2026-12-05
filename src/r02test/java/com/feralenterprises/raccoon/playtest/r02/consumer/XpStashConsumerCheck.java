package com.feralenterprises.raccoon.playtest.r02.consumer;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.SkillObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures;
import com.feralenterprises.raccoon.playtest.r02.panel.bank.LaneInputs;
import com.feralenterprises.raccoon.playtest.r02.panel.xpstash.XpData;
import com.feralenterprises.raccoon.playtest.r02.panel.xpstash.XpEngine;
import java.nio.file.Paths;
import java.util.Map;

/**
 * PAR-11: a consumer outside the XP Stash page (as Pathfinder or Bandit would be) reads the same calculation through the
 * public typed API, with no arithmetic of its own. Args: Lane Inputs ZIP.
 */
public final class XpStashConsumerCheck {
	public static void main(String[] args) throws Exception {
		XpEngine engine = new XpEngine(XpData.load(LaneInputs.open(Paths.get(args[0]))));
		FixtureSnapshot s = FixtureSnapshot.builder(AccountScope.of("A", 1)).generation(1).revision(1)
			.container(new ContainerObservation(Container.BANK, ContainerState.CURRENT, TestFixtures.T0, "bank", Map.of(1511, 10L)))
			.skill("firemaking", new SkillObservation(Evidence.verified(50, TestFixtures.T0, "x"), Evidence.verified(101_333L, TestFixtures.T0, "x")))
			.build();
		XpEngine.Options o = new XpEngine.Options();
		o.skill = "Firemaking";
		XpEngine.Result r = engine.calculate(s, o);
		boolean ok = Double.valueOf(400d).equals(r.total()) && r.complete() && !r.levelUnknown() && r.leftover().get(1511) == 0
			&& r.entries().stream().anyMatch(e -> "BURN_LOGS".equals(e.method()) && e.runs() == 10 && e.xp() == 400d
				&& Boolean.TRUE.equals(e.trainableNow()) && e.level() >= 1)
			// PAR-11: trainable-now and potential XP, source status and the prerequisite flag come from the same API.
			&& Double.valueOf(400d).equals(r.trainable()) && Double.valueOf(400d).equals(r.potential()) && !r.toolsAndQuestsChecked()
			&& "observed".equals(XpEngine.sourceStatus(s, "bank")) && "unavailable".equals(XpEngine.sourceStatus(s, "bag"));
		System.out.println("XP Stash consumer API: " + (ok ? "1/1" : "0/1") + " checks passed");
		if (!ok) System.exit(1);
	}
}
