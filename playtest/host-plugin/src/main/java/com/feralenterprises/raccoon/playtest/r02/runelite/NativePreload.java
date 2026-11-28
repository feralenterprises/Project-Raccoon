package com.feralenterprises.raccoon.playtest.r02.runelite;

/**
 * Loads LWJGL's core native library on the main thread before RuneLite or Raccoon start any thread (owner playtest
 * crash, 28 Nov 2026: lwjgl.dll+0x10c5, 0xC0000005, no JVM report).
 *
 * <p>LWJGL 3.3.2's Windows {@code DllMain} handles every thread exit in the process by calling {@code GetEnv} through
 * the {@code JavaVM} pointer that only {@code JNI_OnLoad} sets. If any thread ends while {@code lwjgl.dll} is mapped
 * but before {@code JNI_OnLoad} has run (the GPU plugin loads it while the client is starting many threads), the
 * pointer is null and the process dies inside the loader lock, where the JVM cannot write a crash report. Loaded here,
 * before other threads exist, {@code JNI_OnLoad} has run before any thread can end (the launcher also passes
 * {@code -XX:-UseDynamicNumberOfCompilerThreads} so the JVM's own compiler threads do not end meanwhile). The GPU plugin
 * then finds the library already loaded. Same extraction folder as the GPU plugin ({@code lwjgl-rl} under the
 * profile's temporary folder); nothing else about RuneLite or LWJGL changes.
 *
 * <p>Reflection keeps this independent of the compile-time stubs; any failure is reported and RuneLite starts as before.
 */
final class NativePreload {
	static final String LINE_PREFIX = "[raccoon-r02] LWJGL natives";

	private NativePreload() { }

	/** Returns the console line describing what happened. */
	static String preloadLwjgl(boolean windows, ClassLoader loader) {
		if (!windows) return LINE_PREFIX + " not preloaded (only needed on Windows)";
		long started = System.nanoTime();
		try {
			Class<?> configuration = Class.forName("org.lwjgl.system.Configuration", true, loader);
			Object extractDirectory = configuration.getField("SHARED_LIBRARY_EXTRACT_DIRECTORY").get(null);
			// The GPU plugin sets the same value before it first uses LWJGL.
			extractDirectory.getClass().getMethod("set", Object.class).invoke(extractDirectory, "lwjgl-rl");
			Class.forName("org.lwjgl.system.Library", true, loader).getMethod("initialize").invoke(null);
			long ms = (System.nanoTime() - started) / 1_000_000L;
			return LINE_PREFIX + " preloaded on the main thread before any other thread (" + ms + " ms, threads alive " + Thread.activeCount() + ")";
		} catch (ClassNotFoundException e) {
			return LINE_PREFIX + " not preloaded: LWJGL is not on the classpath";
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			Throwable c = e;
			while ((c instanceof java.lang.reflect.InvocationTargetException || c instanceof ExceptionInInitializerError) && c.getCause() != null) c = c.getCause();
			return LINE_PREFIX + " preload FAILED (" + c.getClass().getSimpleName() + ": " + c.getMessage() + "); RuneLite starts without it"
				+ " (the GPU plugin will report its own error if LWJGL cannot load)";
		}
	}

	static boolean windows() {
		return System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win");
	}
}
