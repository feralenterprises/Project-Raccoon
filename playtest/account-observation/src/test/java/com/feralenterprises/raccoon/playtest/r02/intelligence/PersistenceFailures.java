package com.feralenterprises.raccoon.playtest.r02.intelligence;

import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * STABILITY-002: what a concurrent persistence check reports when a read or write fails: how many, of which exception
 * types, and the first failure's type and message (with its cause, if any). The cause of the one Windows failure in run
 * 46431227240 was discarded; a recurrence now explains itself. Thread-safe; test diagnostics only.
 */
final class PersistenceFailures {
	private final Map<String, Integer> types = new TreeMap<>();
	private final AtomicReference<String> first = new AtomicReference<>();

	void record(Throwable failure) {
		String type = failure.getClass().getName();
		synchronized (types) { types.merge(type, 1, Integer::sum); }
		first.compareAndSet(null, type + ": " + failure.getMessage() + (failure.getCause() == null ? "" : " (cause " + failure.getCause() + ")"));
	}

	int count() {
		synchronized (types) { return types.values().stream().mapToInt(Integer::intValue).sum(); }
	}

	String summary() {
		synchronized (types) { return count() + " times " + types + "; first: " + first.get(); }
	}
}
