package com.feralenterprises.raccoon.playtest.r02.runelite;

/** Test access to the package-private host preload. */
public final class NativePreloadAccess {
	private NativePreloadAccess() { }

	public static String preload(boolean windows, ClassLoader loader) { return NativePreload.preloadLwjgl(windows, loader); }
}
