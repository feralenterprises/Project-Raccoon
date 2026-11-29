package gg.feral.burrow;

/** Raccoon port (Java 11): evaluates a translated switch expression. */
public final class Java11Compat {
	private Java11Compat() { }

	public static <T> T eval(java.util.function.Supplier<T> s) { return s.get(); }

	/** A translated switch expression: the selector is passed in (never captured), so loop variables work. */
	public static <S, T> T on(S selector, java.util.function.Function<S, T> arms) { return arms.apply(selector); }

	/** As {@link #on}, for numeric arms mixing int and double (Java promotes them all to double). */
	public static <S> double onDouble(S selector, java.util.function.ToDoubleFunction<S> arms) { return arms.applyAsDouble(selector); }

	/** A numeric switch expression whose arms mix int and double (Java promotes them all to double). */
	public static double evalDouble(java.util.function.DoubleSupplier s) { return s.getAsDouble(); }
}
