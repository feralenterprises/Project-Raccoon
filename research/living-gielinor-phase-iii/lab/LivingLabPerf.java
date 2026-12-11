package com.feralenterprises.raccoon.playtest.r02.panel.activity.living;

import java.awt.AWTEvent;
import java.awt.EventQueue;
import java.awt.Toolkit;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import javax.swing.SwingUtilities;

/**
 * Matched performance runs (development only). One configuration per JVM, the Zulrah encounter on screen at 265 px
 * on a real (Xvfb) display, 5 s warm-up then a measured window. Configurations:
 * shell (lab.living=false: the stock shell, whose ambient motion always runs, with a static page),
 * shell-reduced (the same with the shell's reduced motion), living (animated scenery, 12 fps), living-still
 * (raccoon.livingGielinor.motion=still), living-offroute (another route selected), living-hidden (the sidebar closed:
 * frame hidden). Writes one JSON line per run to OUT/perf.jsonl.
 */
public final class LivingLabPerf {
	public static void main(String[] args) throws Exception {
		String config = System.getProperty("lab.config", "living");
		int seconds = Integer.getInteger("lab.seconds", 20);
		Path out = Path.of(args[1]);
		Files.createDirectories(out);
		LivingLab lab = new LivingLab();
		lab.open(265, 760);
		lab.toEncounter();
		if (config.endsWith("reduced") || LivingActivityPanel.staticMode()) SwingUtilities.invokeAndWait(() -> lab.clock.setReducedMotion(true));
		if (config.endsWith("offroute")) SwingUtilities.invokeAndWait(() -> lab.comp.navigator().navigate("chronicle"));
		if (config.endsWith("hidden")) SwingUtilities.invokeAndWait(() -> lab.frame.setVisible(false));

		Timing timing = new Timing();
		Toolkit.getDefaultToolkit().getSystemEventQueue().push(timing);
		Thread.sleep(5000);

		com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
		com.sun.management.OperatingSystemMXBean os = (com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
		long[] edt = new long[1];
		SwingUtilities.invokeAndWait(() -> edt[0] = Thread.currentThread().getId());
		LivingActivityPanel page = lab.page();
		long ticks0 = page == null ? 0 : page.driver().ticks(), composes0 = page == null ? 0 : page.driver().composes();
		long cpu0 = os.getProcessCpuTime(), edtCpu0 = threads.getThreadCpuTime(edt[0]);
		long alloc0 = allocated(threads), gc0 = gcCount(), gcT0 = gcTime();
		timing.reset();
		Probe probe = new Probe();
		probe.start();
		long wall0 = System.nanoTime();
		Thread.sleep(seconds * 1000L);
		long wall = System.nanoTime() - wall0;
		probe.halt();
		long cpu = os.getProcessCpuTime() - cpu0, edtCpu = threads.getThreadCpuTime(edt[0]) - edtCpu0;
		long alloc = allocated(threads) - alloc0, gc = gcCount() - gc0, gcT = gcTime() - gcT0;
		long ticks = page == null ? 0 : page.driver().ticks() - ticks0, composes = page == null ? 0 : page.driver().composes() - composes0;
		double s = wall / 1e9;
		long[] ev = timing.durations(), q = probe.delays();
		String line = String.format(Locale.ROOT,
			"{\"config\":\"%s\",\"seconds\":%.1f,\"processCpuPct\":%.2f,\"edtCpuPct\":%.2f,\"edtBusyPct\":%.2f,\"events\":%d,"
				+ "\"eventP50us\":%d,\"eventP95us\":%d,\"eventMaxus\":%d,\"queueP50us\":%d,\"queueP95us\":%d,\"queueMaxus\":%d,"
				+ "\"allocMBps\":%.2f,\"gcPerMin\":%.1f,\"gcMs\":%d,\"sceneTicks\":%d,\"sceneComposes\":%d}",
			config, s, 100.0 * cpu / wall, 100.0 * edtCpu / wall, 100.0 * timing.busy / wall, ev.length,
			pct(ev, 50) / 1000, pct(ev, 95) / 1000, pct(ev, 100) / 1000, pct(q, 50) / 1000, pct(q, 95) / 1000, pct(q, 100) / 1000,
			alloc / s / 1e6, gc * 60 / s, gcT, ticks, composes);
		System.out.println(line);
		Files.writeString(out.resolve("perf.jsonl"), line + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		SwingUtilities.invokeAndWait(() -> { lab.comp.dispose(); lab.frame.dispose(); });
		System.exit(0);
	}

	static long allocated(com.sun.management.ThreadMXBean t) {
		long sum = 0;
		for (long v : t.getThreadAllocatedBytes(t.getAllThreadIds())) if (v > 0) sum += v;
		return sum;
	}
	static long gcCount() { long n = 0; for (GarbageCollectorMXBean g : ManagementFactory.getGarbageCollectorMXBeans()) n += Math.max(0, g.getCollectionCount()); return n; }
	static long gcTime() { long n = 0; for (GarbageCollectorMXBean g : ManagementFactory.getGarbageCollectorMXBeans()) n += Math.max(0, g.getCollectionTime()); return n; }
	static long pct(long[] v, int p) {
		if (v.length == 0) return 0;
		long[] c = v.clone(); Arrays.sort(c);
		return c[Math.min(c.length - 1, (int) Math.ceil(p / 100.0 * c.length) - 1 < 0 ? 0 : (int) Math.ceil(p / 100.0 * c.length) - 1)];
	}

	/** Times every EDT event dispatch. */
	static final class Timing extends EventQueue {
		private final List<Long> d = new ArrayList<>();
		volatile long busy;
		@Override protected void dispatchEvent(AWTEvent e) {
			long t = System.nanoTime();
			super.dispatchEvent(e);
			long n = System.nanoTime() - t;
			synchronized (d) { d.add(n); busy += n; }
		}
		void reset() { synchronized (d) { d.clear(); busy = 0; } }
		long[] durations() { synchronized (d) { return d.stream().mapToLong(Long::longValue).toArray(); } }
	}

	/** EDT queue delay: posts a probe every 20 ms and records how long it waited. */
	static final class Probe extends Thread {
		private final List<Long> d = new ArrayList<>();
		private volatile boolean run = true;
		Probe() { setDaemon(true); }
		@Override public void run() {
			while (run) {
				long t = System.nanoTime();
				SwingUtilities.invokeLater(() -> { synchronized (d) { d.add(System.nanoTime() - t); } });
				try { Thread.sleep(20); } catch (InterruptedException e) { return; }
			}
		}
		void halt() { run = false; }
		long[] delays() { synchronized (d) { return d.stream().mapToLong(Long::longValue).toArray(); } }
	}
}
