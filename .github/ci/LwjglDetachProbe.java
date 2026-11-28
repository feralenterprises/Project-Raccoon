import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Windows CI probe for the owner playtest crash (lwjgl.dll+0x10c5, 0xC0000005): LWJGL 3.3.2's DllMain calls GetEnv
 * through a JavaVM pointer that only JNI_OnLoad sets, on every thread exit in the process.
 *
 * <pre>
 * java ... LwjglDetachProbe load-during-churn   threads keep ending while LWJGL loads (the unprotected order)
 * java ... LwjglDetachProbe preload-then-churn  LWJGL loads on the quiet main thread first (NativePreload's order),
 *                                               then the same churn, then the OpenGL binding loads during churn
 * </pre>
 * Exit 0 = survived. A crash ends the process with the Windows status instead.
 */
public final class LwjglDetachProbe {
	public static void main(String[] args) throws Exception {
		boolean preload = "preload-then-churn".equals(args[0]);
		if (preload) load();
		AtomicBoolean stop = new AtomicBoolean();
		Thread[] churn = new Thread[12];
		for (int i = 0; i < churn.length; i++) {
			churn[i] = new Thread(() -> {
				while (!stop.get()) {
					Thread t = new Thread(() -> { });
					t.start();
					try { t.join(); } catch (InterruptedException e) { return; }
				}
			}, "churn-" + i);
			churn[i].start();
		}
		Thread.sleep(300);
		if (!preload) load();
		if (preload) {
			// lwjgl_opengl.dll (the GL binding's JNI library) loads here, while threads keep ending.
			org.lwjgl.system.Library.loadSystem(System::load, System::loadLibrary, org.lwjgl.opengl.GL.class, "org.lwjgl.opengl", "lwjgl_opengl");
		}
		Thread.sleep(1500);
		stop.set(true);
		for (Thread t : churn) t.join();
		System.out.println("survived " + args[0]);
	}

	private static void load() {
		org.lwjgl.system.Configuration.SHARED_LIBRARY_EXTRACT_DIRECTORY.set("lwjgl-rl");
		org.lwjgl.system.Library.initialize();
	}
}
