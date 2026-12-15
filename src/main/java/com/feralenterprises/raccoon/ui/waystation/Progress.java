package com.feralenterprises.raccoon.ui.waystation;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;

/**
 * Progress normalised once (B.2). Exactly one UNKNOWN state covers null, NaN, infinities, negatives and invalid
 * ratios; it is never shown as an empty (known-zero) well. Known values are kept as exact decimals: a double is read
 * through its shortest decimal form ({@code BigDecimal.valueOf}), a ratio exactly. Completion is an explicit branch:
 * only an exact 1 (or more, clamped) is complete, so {@code Math.nextDown(1.0)} can never fill the well or read 100%.
 */
public final class Progress {
	public enum State { UNKNOWN, ZERO, PARTIAL, COMPLETE }

	public final State state;
	/** Exact fraction in [0, 1]; null when UNKNOWN. */
	public final BigDecimal fraction;
	/** True when the input exceeded 1 and was clamped to COMPLETE. */
	public final boolean clamped;

	private final long num, den;

	private Progress(State s, BigDecimal f, boolean clamped) { this(s, f, clamped, -1, -1); }
	private Progress(State s, BigDecimal f, boolean clamped, long num, long den) {
		state = s; fraction = f; this.clamped = clamped; this.num = num; this.den = den;
	}

	public static final Progress UNKNOWN = new Progress(State.UNKNOWN, null, false);

	public static Progress of(Double v) {
		if (v == null || v.isNaN() || v.isInfinite() || v < 0) return UNKNOWN;
		return of(BigDecimal.valueOf(v));
	}

	public static Progress ratio(long num, long den) {
		if (den <= 0 || num < 0) return UNKNOWN;
		return of(new BigDecimal(num).divide(new BigDecimal(den), 40, RoundingMode.DOWN), num, den);
	}

	private static Progress of(BigDecimal f) {
		int c = f.compareTo(BigDecimal.ONE);
		if (f.signum() == 0) return new Progress(State.ZERO, BigDecimal.ZERO, false);
		if (c >= 0) return new Progress(State.COMPLETE, BigDecimal.ONE, c > 0);
		return new Progress(State.PARTIAL, f, false);
	}

	private static Progress of(BigDecimal f, long num, long den) {
		if (num == 0) return new Progress(State.ZERO, BigDecimal.ZERO, false);
		if (num >= den) return new Progress(State.COMPLETE, BigDecimal.ONE, num > den);
		return new Progress(State.PARTIAL, f, false, num, den);
	}

	/** Filled pixels of a well: exact floor, no minimum fill, never the whole well unless COMPLETE. */
	public int fill(int well) {
		if (well <= 0) return 0;
		switch (state) {
			case COMPLETE: return well;
			case PARTIAL: {
				if (den > 0) return (int) Math.min(well - 1, BigInteger.valueOf(num).multiply(BigInteger.valueOf(well)).divide(BigInteger.valueOf(den)).longValue());
				BigInteger px = fraction.multiply(BigDecimal.valueOf(well)).setScale(0, RoundingMode.DOWN).toBigIntegerExact();
				return Math.min(well - 1, px.intValue());
			}
			default: return 0;
		}
	}

	/** Truncated (never rounded up) to 0.1%; a non-zero value below 0.1% reads "<0.1%". */
	public String text() {
		switch (state) {
			case UNKNOWN: return "Unknown";
			case ZERO: return "0%";
			case COMPLETE: return "100%";
			default: {
				BigDecimal exact = den > 0 ? new BigDecimal(num).multiply(BigDecimal.valueOf(1000)).divide(new BigDecimal(den), 0, RoundingMode.DOWN).movePointLeft(1) : null;
				BigDecimal pct = exact != null ? exact : fraction.multiply(BigDecimal.valueOf(100)).setScale(1, RoundingMode.DOWN);
				if (pct.signum() == 0) return "<0.1%";
				return pct.stripTrailingZeros().scale() <= 0 ? pct.setScale(0, RoundingMode.UNNECESSARY).toPlainString() + "%" : pct.toPlainString() + "%";
			}
		}
	}
}
