package gg.feral.burrow.core;

/**
 * Item stack arithmetic. RuneLite reports item quantities as {@code int}, and a single stack can already hold
 * {@link Integer#MAX_VALUE} (a max-cash bank). Adding a carried stack of the same item must never throw: the
 * combined count saturates at {@link Integer#MAX_VALUE}, which is the most the game can hold of one item anyway.
 */
public final class ItemQuantities {
    private ItemQuantities() {}

    /** Sum of two item quantities, clamped to the {@code int} range instead of overflowing. */
    public static int add(int a, int b) {
        long sum = (long) a + (long) b;
        if (sum > Integer.MAX_VALUE) return Integer.MAX_VALUE;
        if (sum < Integer.MIN_VALUE) return Integer.MIN_VALUE;
        return (int) sum;
    }

    /** Same as {@link #add(int, int)}, boxed for {@code Map.merge}. */
    public static Integer merge(Integer a, Integer b) {
        return add(a == null ? 0 : a, b == null ? 0 : b);
    }
}
