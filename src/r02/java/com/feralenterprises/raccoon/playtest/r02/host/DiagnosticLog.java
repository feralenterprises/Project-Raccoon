package com.feralenterprises.raccoon.playtest.r02.host;

import java.util.Objects;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;

/**
 * Bounded, nonblocking, nonthrowing diagnostic receipts for paths that run on the EDT or in terminal handoff (account
 * store, account intelligence, combat planner). {@link #accept} only offers to a bounded queue: it never waits for a
 * disk, never takes the target's monitor and never throws; when full the receipt is dropped and counted. One daemon
 * thread writes to the target (a separate {@link RunRecord} file, as the watchdog's), swallowing its failures. Shutdown
 * never waits for that writer.
 */
public final class DiagnosticLog implements BiConsumer<String, String> {
	static final int CAPACITY = 256;

	private final BiConsumer<String, String> target;
	private final BlockingQueue<String[]> queue;
	private final AtomicLong dropped = new AtomicLong(), failed = new AtomicLong();
	private volatile boolean closed;

	public DiagnosticLog(BiConsumer<String, String> target) { this(target, CAPACITY); }

	public DiagnosticLog(BiConsumer<String, String> target, int capacity) {
		this.target = Objects.requireNonNull(target);
		this.queue = new ArrayBlockingQueue<>(capacity);
		Thread t = new Thread(this::drain, "raccoon-r02-diagnostics");
		t.setDaemon(true);
		t.start();
	}

	/** Any thread, never blocks or throws. */
	@Override
	public void accept(String event, String detail) {
		// Still accepted after close (bounded): the store's terminal receipts arrive just after it closes.
		if (!queue.offer(new String[] {event, detail})) dropped.incrementAndGet();
	}

	/** The writer finishes once the queue stays empty for a second; receipts arriving meanwhile (the store's
	 * terminal receipts after a nonwaiting close) are still written. A receipt arriving later stays queued, bounded:
	 * a missing receipt never means lost history. Never waits. Idempotent. */
	public void close() {
		closed = true;
	}

	public long dropped() { return dropped.get(); }
	public long failed() { return failed.get(); }

	private void drain() {
		while (true) {
			String[] r;
			try { r = queue.poll(1, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException e) { return; }
			if (r == null) { if (closed) return; continue; }
			try { target.accept(r[0], r[1]); } catch (RuntimeException e) { failed.incrementAndGet(); }
		}
	}
}
