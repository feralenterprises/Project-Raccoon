package com.feralenterprises.raccoon.research.ds1;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * One observation of an account value. Mirrors the Raccoon R02 fixture evidence states so the planner
 * can be fed from the same shared account facts. Only VERIFIED, VERIFIED_ZERO and STALE carry a value;
 * VERIFIED_ABSENT means "observed and not there" (a count of zero). UNKNOWN is never turned into a default.
 */
public final class Evidence<T> {
	public enum Status {
		VERIFIED, VERIFIED_ZERO, VERIFIED_ABSENT, STALE, UNKNOWN, UNAVAILABLE, NOT_APPLICABLE;

		boolean carriesValue() { return this == VERIFIED || this == VERIFIED_ZERO || this == STALE; }
	}

	private final Status status;
	private final T value;
	private final String observedAt;
	private final String source;

	private Evidence(Status status, T value, String observedAt, String source) {
		this.status = status;
		this.value = value;
		this.observedAt = observedAt;
		this.source = source;
	}

	public static <T> Evidence<T> verified(T value, String at, String source) {
		return new Evidence<>(Status.VERIFIED, Objects.requireNonNull(value), at, source);
	}

	public static <T> Evidence<T> stale(T value, String at, String source) {
		return new Evidence<>(Status.STALE, Objects.requireNonNull(value), Objects.requireNonNull(at, "stale needs observedAt"), source);
	}

	public static <T> Evidence<T> absent(String at, String source) { return new Evidence<>(Status.VERIFIED_ABSENT, null, at, source); }

	public static <T> Evidence<T> unknown() { return new Evidence<>(Status.UNKNOWN, null, null, null); }

	public Status status() { return status; }

	/** True when a value can be read. VERIFIED_ABSENT has no value; use {@link #count()} for quantities. */
	public boolean hasValue() { return status.carriesValue(); }

	public boolean isStale() { return status == Status.STALE; }

	/** Observed now (not stale) and known, including an observed absence. */
	public boolean isFresh() { return status == Status.VERIFIED || status == Status.VERIFIED_ZERO || status == Status.VERIFIED_ABSENT; }

	public boolean isUnknown() { return !hasValue() && status != Status.VERIFIED_ABSENT; }

	public T value() {
		if (!hasValue()) throw new IllegalStateException("no value: " + status);
		return value;
	}

	public String observedAt() { return observedAt; }

	public String source() { return source; }

	/** Quantity view: VERIFIED_ABSENT is a known zero; UNKNOWN stays null. */
	public Long count() {
		if (status == Status.VERIFIED_ABSENT) return 0L;
		if (!hasValue()) return null;
		Object v = value;
		if (v instanceof Number) return ((Number) v).longValue();
		throw new IllegalStateException("not a quantity");
	}

	@SuppressWarnings("unchecked")
	static <T> Evidence<T> fromJson(Object raw, Class<T> type) {
		if (!(raw instanceof Map)) return unknown();
		Map<String, Object> m = (Map<String, Object>) raw;
		String st = Json.str(m, "status");
		Status s = st == null ? Status.UNKNOWN : Status.valueOf(st);
		String at = Json.str(m, "observedAt");
		String src = Json.str(m, "source");
		Object v = m.get("value");
		if (!s.carriesValue()) return new Evidence<>(s, null, at, src);
		if (v == null) throw new IllegalArgumentException(s + " evidence needs a value");
		T typed;
		if (type == Long.class) typed = type.cast(((Number) v).longValue());
		else if (type == Integer.class) typed = type.cast(((Number) v).intValue());
		else if (type == Boolean.class) typed = type.cast(v);
		else typed = type.cast(String.valueOf(v));
		if (s == Status.STALE && at == null) throw new IllegalArgumentException("STALE evidence needs observedAt");
		if (s == Status.VERIFIED_ZERO && !(typed instanceof Number && ((Number) typed).longValue() == 0))
			throw new IllegalArgumentException("VERIFIED_ZERO must hold 0");
		return new Evidence<>(s, typed, at, src);
	}

	Map<String, Object> toJson() {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("status", status.name());
		if (hasValue()) m.put("value", value);
		if (observedAt != null) m.put("observedAt", observedAt);
		if (source != null) m.put("source", source);
		return m;
	}

	@Override
	public String toString() { return hasValue() ? status + "(" + value + ")" : status.name(); }
}
