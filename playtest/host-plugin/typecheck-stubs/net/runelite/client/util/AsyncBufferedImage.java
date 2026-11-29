package net.runelite.client.util;
/** Signature double with RuneLite 1.13.8's semantics: once loaded, onLoaded(r) runs r later on the client thread, every call. */
public class AsyncBufferedImage extends java.awt.image.BufferedImage {
	private final java.util.List<Runnable> listeners = new java.util.ArrayList<>();
	private final java.util.function.Consumer<Runnable> clientThread;
	private boolean loaded;
	public AsyncBufferedImage(int w, int h, int type) { this(r -> r.run(), w, h, type); }
	public AsyncBufferedImage(java.util.function.Consumer<Runnable> clientThread, int w, int h, int type) { super(w, h, type); this.clientThread = clientThread; }
	public synchronized void loaded() { loaded = true; for (Runnable r : listeners) r.run(); listeners.clear(); }
	public synchronized void onLoaded(Runnable r) { if (loaded) { clientThread.accept(r); return; } listeners.add(r); }
	public synchronized int waiting() { return listeners.size(); }
}
