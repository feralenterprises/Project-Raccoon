package com.feralenterprises.raccoon.playtest.r02.shared;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;

/** Wishlist and active hunt intent in the existing RuneLite configuration. No collection or hunt evidence. */
public final class FriendsPreferences {
	public static final FriendsPreferences NONE = new FriendsPreferences(key -> null, (key, value) -> { });
	private static final String VERSION = "FFP1";
	private final Function<String, String> read;
	private final BiConsumer<String, String> write;

	public FriendsPreferences(Function<String, String> read, BiConsumer<String, String> write) {
		this.read = java.util.Objects.requireNonNull(read);
		this.write = java.util.Objects.requireNonNull(write);
	}

	public Intent load(AccountScope scope) {
		if (!authenticated(scope)) return new Intent(List.of(), null);
		String raw = read.apply(scope.account());
		Set<String> saved = new LinkedHashSet<>();
		String active = null;
		if (raw != null && raw.length() <= 4096 && raw.startsWith(VERSION + "\n")) {
			for (String line : raw.split("\n")) {
				if (!line.matches("[WA] [a-z0-9_]{1,60}")) continue;
				if (line.charAt(0) == 'A') active = line.substring(2);
				else if (saved.size() < 72) saved.add(line.substring(2));
			}
		}
		return new Intent(List.copyOf(saved), active);
	}

	public void save(AccountScope scope, Set<String> wishlist, String hunt) {
		if (!authenticated(scope)) return;
		StringBuilder raw = new StringBuilder(VERSION).append('\n');
		for (String pet : wishlist) raw.append("W ").append(pet).append('\n');
		if (hunt != null) raw.append("A ").append(hunt).append('\n');
		write.accept(scope.account(), raw.toString());
	}

	private static boolean authenticated(AccountScope scope) {
		return scope.live() && scope.account().matches("live-[0-9a-f]{12}");
	}

	public static final class Intent {
		public final List<String> wishlist;
		public final String hunt;

		private Intent(List<String> wishlist, String hunt) {
			this.wishlist = wishlist;
			this.hunt = hunt;
		}
	}
}
