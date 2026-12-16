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
	private static final int KEY_SIZE = 18;
	private static final int SPELLBOOK = 17;

	private CombatEvidence() { }

	public static List<Object> key(FixtureSnapshot s) {
		if (s == null) return Collections.emptyList();
		ContainerObservation bank = s.container(Container.BANK), inv = s.container(Container.INVENTORY), worn = s.container(Container.EQUIPMENT);
		return Collections.unmodifiableList(Arrays.asList(s.scope(),
			bank.state(), bank.items(), bank.observedAt(), bank.source(),
			inv.state(), inv.state() == ContainerState.CURRENT ? inv.items() : null,
			worn.state(), worn.state() == ContainerState.CURRENT ? worn.items() : null,
			levels(s), s.verifiedQuests(), s.membersWorld().status(),
			s.membersWorld().status() == EvidenceStatus.VERIFIED ? s.membersWorld().value() : null,
			// Owner live audit 2026-12-12: an open, current bank changes what the plan may call withdrawable now.
			s.bankCurrent(), verifiedGiantAccess(s), assignment(s), s.runePouch(),
			s.spellbook().status() == EvidenceStatus.VERIFIED ? s.spellbook().value() : null));
	}

	/** Changes of assignment affect gear, but each kill on the same task does not. */
	public static List<Object> assignment(FixtureSnapshot s) {
		var task = s.slayer();
		if (task.active().status() != EvidenceStatus.VERIFIED) return List.of();
		if (!Boolean.TRUE.equals(task.active().value())) return List.of(false);
		return Arrays.asList(true, task.remaining().status() == EvidenceStatus.VERIFIED && task.remaining().value() > 0,
			task.target().status() == EvidenceStatus.VERIFIED ? task.target().value() : null,
			task.master().status() == EvidenceStatus.VERIFIED ? task.master().value() : null,
			task.area().status() == EvidenceStatus.VERIFIED ? task.area().value() : null);
	}

	/** Only a verified previous kill establishes permanent first-entry access. */
	public static java.util.Set<String> verifiedGiantAccess(FixtureSnapshot s) {
		java.util.Set<String> unlocked = new java.util.LinkedHashSet<>();
		for (String boss : List.of("Obor", "Bryophyta")) {
			var kc = s.officialKc(boss.toLowerCase(java.util.Locale.ROOT));
			if (kc.status() == EvidenceStatus.VERIFIED && kc.value() > 0) unlocked.add(boss);
		}
		return java.util.Set.copyOf(unlocked);
	}

	/**
	 * Solis review of #32: the part of {@link #key} that decides eligibility and authority: the account and login, the
	 * container states and bank source, verified levels and quests, and the world. Only item contents and the bank's
	 * observation time are left out. A previous plan may be shown (as updating, never used) only while this is equal.
	 */
	public static List<Object> authority(Object key) {
		if (!(key instanceof List) || ((List<?>) key).size() != KEY_SIZE) return null;
		List<?> k = (List<?>) key;
		return Collections.unmodifiableList(Arrays.asList(k.get(0), k.get(1), k.get(4), k.get(5), k.get(7), k.get(9), k.get(10), k.get(11), k.get(12), k.get(13), k.get(14), k.get(15), k.get(16), k.get(SPELLBOOK)));
	}

	/** An armed swap tolerates changes in carried, pouch and worn item contents only. */
	public static List<Object> swapAuthority(List<Object> key) {
		if (key.size() != KEY_SIZE) return List.of();
		return Collections.unmodifiableList(Arrays.asList(key.get(0), key.get(1), key.get(2), key.get(3),
			key.get(4), key.get(5), key.get(7), key.get(9), key.get(10), key.get(11), key.get(12), key.get(14), key.get(15), key.get(SPELLBOOK)));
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
