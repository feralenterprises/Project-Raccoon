package com.feralenterprises.raccoon.playtest.r02.shared;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import java.util.List;
import java.util.Set;

/** Session-only handoff from the EDT's accepted plan to the client-thread overlay. */
public final class SwapHighlight {
	@FunctionalInterface
	public interface Variants {
		int resolve(int target, Set<Integer> observed);
	}

	public static final class Selection {
		public final AccountScope scope;
		public final CombatAdvisor.SwapSet set;
		public final Variants variants;
		private final Object owner;
		private final List<Object> authority;

		private Selection(Object owner, AccountScope scope, CombatAdvisor.SwapSet set, List<Object> authority, Variants variants) {
			this.owner = owner;
			this.scope = scope;
			this.set = set;
			this.authority = authority;
			this.variants = variants;
		}
	}

	private volatile Selection selected;
	private volatile long epoch;

	public Selection selected() { return selected; }
	public long epoch() { return epoch; }

	public synchronized boolean select(long expectedEpoch, Object owner, AccountScope scope, CombatAdvisor.SwapSet set,
			List<Object> authority, Variants variants) {
		if (epoch != expectedEpoch || !scope.live() || authority.isEmpty() || set.equipment.isEmpty()) return false;
		selected = new Selection(owner, scope, set, authority, variants);
		return true;
	}

	public synchronized void validate(Object owner, List<Object> authority) {
		if (selected != null && selected.owner == owner && !selected.authority.equals(authority)) selected = null;
	}

	public synchronized void clear(Object owner) {
		if (selected != null && selected.owner == owner) selected = null;
	}

	public synchronized void retire(Selection expected) {
		if (selected == expected) retire();
	}

	public synchronized void retire() {
		epoch++;
		selected = null;
	}
}
