package com.feralenterprises.raccoon.playtest.r02.shared;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountSkills;
import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.SkillObservation;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Solis review of #17: the evidence a Best in Bank plan depends on, as one comparable key. Equal keys mean the plan
 * still describes the account: the same account, the same bank (items, time, source, state), the same carried items
 * when observed, and the same verified levels and quest states in the same login epoch. Experience alone is not part of it, so an XP drop never discards a plan;
 * a bank change, an item moved or eaten, or a level gained does.
 */
public final class CombatEvidence {
	private CombatEvidence() { }

	public static List<Object> key(FixtureSnapshot s) {
		if (s == null) return Collections.emptyList();
		ContainerObservation bank = s.container(Container.BANK), inv = s.container(Container.INVENTORY), worn = s.container(Container.EQUIPMENT);
		return Collections.unmodifiableList(Arrays.asList(s.scope(),
			bank.state(), bank.items(), bank.observedAt(), bank.source(),
			inv.state(), inv.state() == ContainerState.CURRENT ? inv.items() : null,
			worn.state(), worn.state() == ContainerState.CURRENT ? worn.items() : null,
			levels(s), s.verifiedQuests(), s.membersWorld().status(),
			s.membersWorld().status() == EvidenceStatus.VERIFIED ? s.membersWorld().value() : null));
	}

	/** Verified real levels only, by skill key. */
	public static Map<String, Integer> levels(FixtureSnapshot s) {
		Map<String, Integer> out = new LinkedHashMap<>();
		for (String k : AccountSkills.ALL) {
			SkillObservation o = s.skill(k);
			if (o == null || o.level().status() != EvidenceStatus.VERIFIED) continue;
			Integer v = o.level().value();
			if (v != null) out.put(k, v);
		}
		return out;
	}
}
