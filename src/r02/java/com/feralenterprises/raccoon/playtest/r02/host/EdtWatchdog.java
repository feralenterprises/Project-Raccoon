package com.feralenterprises.raccoon.playtest.r02.host;

import java.awt.EventQueue;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Native responsiveness evidence (owner P0-02 round 2): a daemon thread posts an empty event to the EDT every
 * {@value #PERIOD_MS} ms. While one is late by more than {@value #STALL_MS} ms the EDT is blocked (player input waits),
 * so its stack is sampled every {@value #SAMPLE_MS} ms; when it recovers, the stall length and its most frequent frames
 * (class.method:line only, never values or account data) go to the run record. A prolonged stall also emits one
 * bounded in-flight report before recovery, so terminating a permanently frozen client leaves evidence. At most
 * {@value #MAX_REPORTS} reports of each type per run; the final summary counts completed stalls.
 */
public final class EdtWatchdog {
	static final long PERIOD_MS = 100, STALL_MS = 250, SAMPLE_MS = 50, IN_FLIGHT_MS = 1000;
	static final int MAX_REPORTS = 20, FRAMES = 6, MAX_DISTINCT_FRAMES = 96;
	private static final Pattern UNSAFE_FRAME_CHAR = Pattern.compile("[^A-Za-z0-9_.:-]");

	private final BiConsumer<String, String> record;
	private volatile boolean running = true;
	private final AtomicLong stalls = new AtomicLong(), worst = new AtomicLong();
	/** The EDT, known from the start when started on it (mount), so a freeze at the very first probe is still sampled. */
	private final AtomicReference<Thread> edt = new AtomicReference<>();
	private Thread thread;

	public EdtWatchdog(BiConsumer<String, String> record) { this.record = Objects.requireNonNull(record); }

	public synchronized void start() {
		if (thread != null) return;
		if (EventQueue.isDispatchThread()) edt.set(Thread.currentThread());
		thread = new Thread(this::loop, "raccoon-r02-edt-watchdog");
		thread.setDaemon(true);
		thread.start();
	}

	public void stop() {
		running = false;
		Thread t;
		synchronized (this) { t = thread; }
		if (t != null) t.interrupt();
	}

	/** A failing record sink (disk full, closed log) never ends the watchdog; the report is dropped. */
	private void report(String event, String detail) {
		try { record.accept(event, detail); } catch (RuntimeException dropped) { /* keep measuring */ }
	}

	public long stalls() { return stalls.get(); }
	public long worstMs() { return worst.get(); }

	private static String topFrames(Map<String, Integer> frames) {
		return frames.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(12)
			.map(e -> e.getKey() + "x" + e.getValue()).collect(Collectors.joining(";"));
	}

	private void loop() {
		try {
			probe();
		} finally {
			// stop() may interrupt a wait or an in-progress write. The summary is best-effort on this worker.
			Thread.interrupted();
			if (stalls.get() > 0) report("edt-stall-summary", "stalls=" + stalls.get() + " worst=" + worst.get() + "ms");
		}
	}

	private void probe() {
		int reports = 0, inFlightReports = 0;
		while (running) {
			final long posted = System.nanoTime();
			CountDownLatch ran = new CountDownLatch(1);
			EventQueue.invokeLater(() -> { edt.set(Thread.currentThread()); ran.countDown(); });
			Map<String, Integer> frames = new HashMap<>();
			long samples = 0;
			boolean inFlight = false;
			try {
				while (running && !ran.await(SAMPLE_MS, TimeUnit.MILLISECONDS)) {
					long late = (System.nanoTime() - posted) / 1_000_000L;
					Thread observed = edt.get();
					if (late >= STALL_MS && observed != null && (reports < MAX_REPORTS || (!inFlight && inFlightReports < MAX_REPORTS))) {
						samples++;
						StackTraceElement[] stack = observed.getStackTrace();
						for (int n = 0; n < Math.min(FRAMES, stack.length); n++) {
							StackTraceElement e = stack[n];
							String name = e.getClassName();
							String frame = UNSAFE_FRAME_CHAR.matcher(name.substring(name.lastIndexOf('.') + 1) + "."
								+ e.getMethodName() + ":" + e.getLineNumber()).replaceAll("_");
							if (frames.size() < MAX_DISTINCT_FRAMES || frames.containsKey(frame)) {
								frames.merge(frame, 1, Integer::sum);
							}
						}
					}
					if (!inFlight && late >= IN_FLIGHT_MS && running && ran.getCount() != 0) {
						inFlight = true;
						if (inFlightReports < MAX_REPORTS) {
							inFlightReports++;
							report("edt-stall-in-progress", "ms-at-least=" + late + " samples=" + samples + " top=" + topFrames(frames));
						}
					}
				}
			} catch (InterruptedException e) { return; }
			if (!running || ran.getCount() != 0) return;
			long ms = (System.nanoTime() - posted) / 1_000_000L;
			if (ms >= STALL_MS) {
				stalls.incrementAndGet();
				worst.accumulateAndGet(ms, Math::max);
				if (reports < MAX_REPORTS) {
					reports++;
					report("edt-stall", "ms=" + ms + " samples=" + samples + " top=" + topFrames(frames));
				}
			}
			try { Thread.sleep(PERIOD_MS); } catch (InterruptedException e) { return; }
		}
	}
}
