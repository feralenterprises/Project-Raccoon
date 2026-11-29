package com.feralenterprises.raccoon.playtest.r02.host;

import java.awt.EventQueue;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;

/**
 * Native responsiveness evidence (owner P0-02 round 2): a daemon thread posts an empty event to the EDT every
 * {@value #PERIOD_MS} ms. While one is late by more than {@value #STALL_MS} ms the EDT is blocked (player input waits),
 * so its stack is sampled every {@value #SAMPLE_MS} ms; when it recovers, the stall length and its most frequent frames
 * (class.method:line only, never values or account data) go to the run record. At most {@value #MAX_REPORTS} reports
 * per run; a final summary counts them all.
 */
public final class EdtWatchdog {
	static final long PERIOD_MS = 100, STALL_MS = 250, SAMPLE_MS = 50;
	static final int MAX_REPORTS = 20, FRAMES = 6;

	private final BiConsumer<String, String> record;
	private volatile boolean running = true;
	private final AtomicLong stalls = new AtomicLong(), worst = new AtomicLong();
	private Thread thread;

	public EdtWatchdog(BiConsumer<String, String> record) { this.record = Objects.requireNonNull(record); }

	public synchronized void start() {
		if (thread != null) return;
		thread = new Thread(this::loop, "raccoon-r02-edt-watchdog");
		thread.setDaemon(true);
		thread.start();
	}

	public void stop() {
		running = false;
		Thread t;
		synchronized (this) { t = thread; }
		if (t != null) t.interrupt();
		if (stalls.get() > 0) record.accept("edt-stall-summary", "stalls=" + stalls.get() + " worst=" + worst.get() + "ms");
	}

	public long stalls() { return stalls.get(); }
	public long worstMs() { return worst.get(); }

	private void loop() {
		Thread edt = null;
		int reports = 0;
		while (running) {
			final long posted = System.nanoTime();
			final boolean[] ran = {false};
			final Thread[] seen = {null};
			EventQueue.invokeLater(() -> { synchronized (ran) { ran[0] = true; seen[0] = Thread.currentThread(); ran.notifyAll(); } });
			Map<String, Integer> frames = new HashMap<>();
			int samples = 0;
			synchronized (ran) {
				try {
					while (!ran[0] && running) {
						ran.wait(SAMPLE_MS);
						long late = (System.nanoTime() - posted) / 1_000_000L;
						if (!ran[0] && late >= STALL_MS && edt != null) {
							samples++;
							StackTraceElement[] st = edt.getStackTrace();
							int n = 0;
							for (StackTraceElement e : st) {
								if (n >= FRAMES) break;
								frames.merge(e.getClassName().replaceAll(".*\\.", "") + "." + e.getMethodName() + ":" + e.getLineNumber(), 1, Integer::sum);
								n++;
							}
						}
					}
				} catch (InterruptedException e) { return; }
				if (seen[0] != null) edt = seen[0];
			}
			long ms = (System.nanoTime() - posted) / 1_000_000L;
			if (ms >= STALL_MS) {
				stalls.incrementAndGet();
				worst.accumulateAndGet(ms, Math::max);
				if (reports++ < MAX_REPORTS) {
					String top = frames.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(12)
						.map(e -> e.getKey() + "x" + e.getValue()).collect(Collectors.joining(";"));
					record.accept("edt-stall", "ms=" + ms + " samples=" + samples + " top=" + top);
				}
			}
			try { Thread.sleep(PERIOD_MS); } catch (InterruptedException e) { return; }
		}
	}
}
