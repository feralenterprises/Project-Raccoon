package com.feralenterprises.raccoon.playtest.r02.combat;

import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.SlayerAssignment;
import gg.feral.burrow.core.activity.Observation;

/** Client-tick adapter for the shared intelligence projection. No separate task lookup or persisted task state. */
final class SlayerProgress {
	private String task;
	private int size, remaining;

	Observation.AssignmentProgress update(long tick, SlayerAssignment observed, Integer count) {
		if (count == null || count < 0 || observed.active().status() != EvidenceStatus.VERIFIED
				|| !observed.active().value() || observed.target().status() != EvidenceStatus.VERIFIED
				|| observed.remaining().status() != EvidenceStatus.VERIFIED || !count.equals(observed.remaining().value())) {
			task = null;
			return null;
		}
		String name = observed.target().value();
		int original = observed.original().status() == EvidenceStatus.VERIFIED ? observed.original().value() : 0;
		if (original < count) original = 0;
		if (name.equals(task) && size == original && remaining == count) return null;
		task = name;
		size = original;
		remaining = count;
		return new Observation.AssignmentProgress(tick, "slayer", task + "-" + size, task, count, size);
	}

	boolean available() { return task != null; }

	// Fail closed on variants and broader task groups until an approved alias mapping exists.
	boolean matches(String npc) {
		return task != null && npc != null && !npc.isBlank()
			&& (task.equalsIgnoreCase(npc) || task.equalsIgnoreCase(npc + "s"));
	}
}
