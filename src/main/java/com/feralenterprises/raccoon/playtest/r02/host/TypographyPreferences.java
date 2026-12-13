package com.feralenterprises.raccoon.playtest.r02.host;

import com.feralenterprises.raccoon.playtest.r02.fixture.Appearance;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import java.util.Locale;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Function;

/** Profile-backed typography on the shared dispatcher, independent of account observations. */
public final class TypographyPreferences {
	private static final String SIZE = "fontSize", WEIGHT = "textWeight";
	private final Function<String, String> read;
	private final BiConsumer<String, String> write;
	private boolean restoring;

	public TypographyPreferences(Function<String, String> read, BiConsumer<String, String> write) {
		this.read = Objects.requireNonNull(read);
		this.write = Objects.requireNonNull(write);
	}

	/** EDT, before mounting pages. The dispatcher retires the listener with the session. */
	public void bind(FixtureDispatcher fixtures) {
		refresh(fixtures);
		fixtures.onAppearance(new java.util.function.Consumer<Appearance>() {
			private Appearance previous = fixtures.appearance();

			@Override public void accept(Appearance next) {
				if (!restoring) {
					if (next.size() != previous.size()) write.accept(SIZE, next.size().name());
					if (next.weight() != previous.weight()) write.accept(WEIGHT, next.weight().name());
				}
				previous = next;
			}
		});
	}

	public void refresh(FixtureDispatcher fixtures) {
		restoring = true;
		try {
			fixtures.setAppearance(fixtures.appearance()
				.withSize(choice(read.apply(SIZE), Appearance.DEFAULTS.size()))
				.withWeight(choice(read.apply(WEIGHT), Appearance.DEFAULTS.weight())));
		} finally {
			restoring = false;
		}
	}

	private static <T extends Enum<T>> T choice(String stored, T fallback) {
		if (stored == null) return fallback;
		try { return Enum.valueOf(fallback.getDeclaringClass(), stored.trim().toUpperCase(Locale.ROOT).replace(' ', '_')); }
		catch (IllegalArgumentException unknown) { return fallback; }
	}
}
