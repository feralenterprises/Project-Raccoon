package com.feralenterprises.raccoon.playtest.r02.intelligence;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * STABILITY-002: what a concurrent persistence check reports when a read or write fails. Red baseline: the count only,
 * as the concurrency check did before (the cause of the one Windows failure in run 46431227240 was discarded).
 */
final class PersistenceFailures {
	private final AtomicInteger count = new AtomicInteger();

	void record(Throwable failure) { count.incrementAndGet(); }

	int count() { return count.get(); }

	String summary() { return count.get() + " times"; }
}
