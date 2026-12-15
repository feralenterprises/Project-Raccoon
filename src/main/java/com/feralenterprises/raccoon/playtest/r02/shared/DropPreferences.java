package com.feralenterprises.raccoon.playtest.r02.shared;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import gg.feral.burrow.core.RareDropMath;
import gg.feral.burrow.core.RareDropStore;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;

/** Only target preferences in a dedicated config group. Counts always come from DropOdds.forAccount. */
public final class DropPreferences {
	public static final DropPreferences NONE = new DropPreferences(key -> null, (key, value) -> { });
	private final RareDropStore store;

	public DropPreferences(Function<String, String> read, BiConsumer<String, String> write) {
		store = new RareDropStore(read, write);
	}

	private static long id(AccountScope scope) {
		return scope.live() && scope.account().matches("live-[0-9a-f]{12}")
			? Long.parseLong(scope.account().substring(5), 16) : -1L;
	}

	public List<String> selected(AccountScope scope) { return store.read(id(scope)).selected(); }

	public boolean all(AccountScope scope, String encounter) {
		return store.read(id(scope)).mode(encounter) == RareDropMath.Mode.ALL;
	}

	public void toggle(AccountScope scope, String key) {
		long id = id(scope);
		if (id != -1) store.toggle(id, key);
	}

	public void mode(AccountScope scope, String encounter, boolean all) {
		long id = id(scope);
		if (id != -1) store.setMode(id, encounter, all ? RareDropMath.Mode.ALL : RareDropMath.Mode.ANY);
	}
}
