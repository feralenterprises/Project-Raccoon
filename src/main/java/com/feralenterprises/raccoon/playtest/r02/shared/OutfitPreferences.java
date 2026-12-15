package com.feralenterprises.raccoon.playtest.r02.shared;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.IntUnaryOperator;

/** Account-scoped Outfitter encounter selection. Navigation intent, never account evidence. */
public final class OutfitPreferences {
	public static final OutfitPreferences NONE = new OutfitPreferences(key -> null, (key, value) -> { });
	private final Function<String, String> read;
	private final BiConsumer<String, String> write;

	public OutfitPreferences(Function<String, String> read, BiConsumer<String, String> write) {
		this.read = Objects.requireNonNull(read);
		this.write = Objects.requireNonNull(write);
	}

	public String restoreOrChoose(AccountScope scope, List<String> known, List<String> candidates, IntUnaryOperator randomIndex) {
		String saved = authenticated(scope) ? read.apply(scope.account()) : null;
		if (saved != null && known.contains(saved)) return saved;
		List<String> pool = candidates.isEmpty() ? known : candidates;
		return pool.get(randomIndex.applyAsInt(pool.size()));
	}

	public void remember(AccountScope scope, String encounter) {
		if (authenticated(scope) && encounter != null && encounter.matches("[a-z0-9-]{1,80}")
				&& !encounter.equals(read.apply(scope.account())))
			write.accept(scope.account(), encounter);
	}

	public boolean wikiEnabled(AccountScope scope) {
		return authenticated(scope) && "true".equals(read.apply("wiki-" + scope.account()));
	}

	public void setWikiEnabled(AccountScope scope, boolean enabled) {
		if (authenticated(scope)) write.accept("wiki-" + scope.account(), Boolean.toString(enabled));
	}

	private static boolean authenticated(AccountScope scope) {
		return scope.live() && scope.account().matches("live-[0-9a-f]{12}");
	}
}
