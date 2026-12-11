package com.feralenterprises.raccoon.playtest.r02.panel.activity.living;

import com.feralenterprises.raccoon.playtest.r02.shared.R02Environment;
import com.feralenterprises.raccoon.playtest.r02.shared.R02RailIcons;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.ui.asset.ArtKey;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.asset.NativeSprite;
import com.feralenterprises.raccoon.ui.r02.R02Look;
import com.feralenterprises.raccoon.ui.r02.R02Skin;
import com.feralenterprises.raccoon.ui.r02.art.ArtCache;
import com.feralenterprises.raccoon.ui.r02.art.ArtIndex;
import com.feralenterprises.raccoon.ui.r02.env.AmbientClock;
import com.feralenterprises.raccoon.ui.r02.env.EnvironmentCatalog;
import com.feralenterprises.raccoon.ui.r02.env.RouteBackdrops;
import com.feralenterprises.raccoon.ui.r02.type.R02Type;
import com.feralenterprises.raccoon.ui.shell.Navigator;
import com.feralenterprises.raccoon.ui.shell.RaccoonShell;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import com.sun.management.OperatingSystemMXBean;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.KeyboardFocusManager;
import java.awt.Robot;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import java.util.zip.GZIPInputStream;
import javax.imageio.ImageIO;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import net.runelite.cache.definitions.FrameDefinition;
import net.runelite.cache.definitions.FramemapDefinition;
import net.runelite.cache.definitions.ModelDefinition;
import net.runelite.cache.definitions.NpcDefinition;
import net.runelite.cache.definitions.loaders.FrameLoader;
import net.runelite.cache.definitions.loaders.FramemapLoader;
import net.runelite.cache.definitions.loaders.NpcLoader;
import net.runelite.cache.definitions.loaders.SequenceLoader;
import net.runelite.cache.fs.ArchiveFiles;
import net.runelite.cache.fs.FSFile;
import net.runelite.cache.index.ArchiveData;
import net.runelite.cache.index.FileData;
import net.runelite.cache.index.IndexData;
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream;
import net.runelite.cache.definitions.SpriteDefinition;
import net.runelite.cache.definitions.loaders.ModelLoader;
import net.runelite.cache.definitions.loaders.SpriteLoader;

/** Development-only harness. Uses actual OSRS cache groups and a visible R02 Swing shell. */
public final class StudyEvidence {
	private static final int HEIGHT = 540;
	private static final int WINDOW_MS = 4000;
	private static final OperatingSystemMXBean CPU = ManagementFactory.getPlatformMXBean(OperatingSystemMXBean.class);
	private static final List<Long> PAINTS = new ArrayList<>();
	private static final List<Long> TICKS = new ArrayList<>();
	private static final AtomicLong BUILD_TIME = new AtomicLong();
	private static final AmbientClock CLOCK = new AmbientClock();
	private static final ThreadMXBean THREADS = ManagementFactory.getThreadMXBean();
	private static boolean studyStill;
	private static long edtId;
	private static JFrame frame;
	private static JPanel root;
	private static RaccoonShell shell;
	private static JTextField focusProbe;
	private static ZulrahStudy study;
	private static int created;

	private StudyEvidence() { }

	public static void main(String[] args) throws Exception {
		Locale.setDefault(Locale.ROOT);
		Path inputs = Path.of(args[0]), output = Path.of(args[1]);
		int scale = Integer.parseInt(args[2]);
		boolean export = args.length == 4;
		Files.createDirectories(output);
		long start = System.nanoTime();
		ModelDefinition model = new ModelLoader().load(CachePortrait.MODEL, group(inputs.resolve("zulrah.dat")));
		if (args.length == 4 && args[3].equals("identify")) {
			int frame = frameId(inputs);
			System.out.println("frame_archive=" + (frame >>> 16));
			if (Files.exists(inputs.resolve("idle-frames.dat"))) {
				byte[] record = archive(inputs.resolve("frames-index.dat"), inputs.resolve("idle-frames.dat"), frame >>> 16, frame & 65535);
				System.out.println("skeleton=" + (ByteBuffer.wrap(record).getShort() & 65535));
			}
			return;
		}
		pose(model, inputs);
		long modelRead = System.nanoTime() - start;
		start = System.nanoTime();
		BufferedImage sprite = sprite(CachePortrait.HITPOINTS, inputs.resolve("hitpoints.dat"));
		BufferedImage water = sprite(CachePortrait.WATER, inputs.resolve("water.dat"));
		System.out.printf("model_and_pose_decode_ms=%.3f two_sprites_decode_ms=%.3f vertices=%d faces=%d sprite=%dx%d water=%dx%d%n",
			ms(modelRead), ms(System.nanoTime() - start), model.vertexCount, model.faceCount, sprite.getWidth(), sprite.getHeight(),
			water.getWidth(), water.getHeight());
		System.out.println("device_scale_label=" + scale);
		ZulrahStudy.Assets assets = (alive, actor, icons) -> {
			actor.accept(() -> {
				long began = System.nanoTime();
				BufferedImage result = raster(model);
				BUILD_TIME.set(System.nanoTime() - began);
				return result;
			});
			icons.accept(CachePortrait.HITPOINTS, sprite);
			icons.accept(CachePortrait.WATER, water);
		};
		try {
			edt(() -> open(assets));
			long wait = System.nanoTime();
			waitForAssets();
			System.out.printf("actor_raster_ms=%.3f initial_ready_ms=%.3f shell_width=%d rail_width=%d actual_scale=%.2f%n",
				ms(BUILD_TIME.get()), ms(System.nanoTime() - wait), shell.getWidth(), shell.geometry().railWidth,
				frame.getGraphicsConfiguration().getDefaultTransform().getScaleX());
			if (export && args[3].equals("preview")) {
				ImageIO.write(shot(1), "png", output.resolve("preview.png").toFile());
				return;
			}
			Thread.sleep(2200);
			edt(() -> focusProbe.requestFocusInWindow());
			Thread.sleep(150);
			edt(() -> require(focus() == focusProbe, "focus probe never acquired keyboard focus"));
			Robot robot = new Robot();
			robot.keyPress(KeyEvent.VK_Z);
			robot.keyRelease(KeyEvent.VK_Z);
			robot.waitForIdle();
			edt(() -> require(focusProbe.getText().contains("z"), "keyboard input was lost while scene was active"));
			probe("visible", true);
			edt(() -> require(focus() == focusProbe, "painting changed the keyboard focus owner"));
			edt(() -> shell.navigator().navigate(RouteId.HOME.id()));
			probe("route_hidden", false);
			edt(() -> shell.navigator().navigate(RouteId.ACTIVITY.id()));
			edt(() -> require(created == 1 && study.isShowing(), "route revisit rebuilt or failed to restore study"));
			probe("reopened", true);
			edt(() -> shell.setVisible(false));
			probe("sidebar_hidden", false);
			edt(() -> shell.setVisible(true));
			if (export) {
				for (int width : new int[] {225, 300, 350}) {
					edt(() -> resize(width));
					probe("width_" + width, true, 2100);
				}
				edt(() -> resize(265));
				export(output, model, water);
			}
			edt(() -> studyStill = true);
			probe("study_still", false);
			edt(() -> CLOCK.setReducedMotion(true));
			probe("whole_shell_still", false);
		} finally {
			if (frame != null) edt(() -> { shell.dispose(); CLOCK.dispose(); frame.dispose(); });
		}
	}

	private static void open(ZulrahStudy.Assets assets) {
		edtId = Thread.currentThread().getId();
		AssetProvider empty = new AssetProvider() {
			@Override public BufferedImage art(ArtKey key) { return null; }
			@Override public BufferedImage nativeSprite(NativeSprite sprite, Runnable onLoaded) { return null; }
			@Override public BufferedImage item(int id, int quantity, Runnable onLoaded) { return null; }
			@Override public String provenance() { return "lab shell"; }
		};
		ArtIndex art = ArtIndex.parse("{\"schema\":\"raccoon-art-index/1\",\"entries\":[]}");
		R02Skin skin = new R02Skin(new ArtCache(art, name -> { throw new IOException(name); }, Runnable::run, 1, true),
			new R02Type(), EnvironmentCatalog.parse("{\"outfitter_by_boss\":{},\"activity_by_state\":{}}"),
			RouteBackdrops.parse("{\"$schema\":\"raccoon-route-backgrounds/1\",\"routes\":{}}"), CLOCK);
		UiContext ui = new UiContext(new DefaultFontSource(), empty);
		ui.setLook(new R02Look(skin, R02RailIcons.byDestination()));
		Navigator nav = new Navigator(Arrays.stream(RouteId.values()).map(RouteId::destination).collect(Collectors.toList()));
		shell = new RaccoonShell(ui, nav);
		shell.register(RouteId.HOME.id(), R02Environment.of(RouteId.HOME).frameworkEnvironment(), JPanel::new);
		shell.register(RouteId.ACTIVITY.id(), R02Environment.of(RouteId.ACTIVITY).frameworkEnvironment(), () -> {
			created++;
			study = new ZulrahStudy(assets, () -> studyStill || CLOCK.reducedMotion(), PAINTS::add, TICKS::add);
			return study;
		});
		Object owner = new Object();
		shell.attachAccountSource(owner, () -> { });
		shell.showAccount(owner, "synthetic-lab");
		nav.navigate(RouteId.ACTIVITY.id());
		frame = new JFrame("Living Gielinor • native Swing study");
		frame.setUndecorated(true);
		root = new JPanel(new BorderLayout());
		focusProbe = new JTextField("Focus probe");
		focusProbe.setPreferredSize(new Dimension(120, HEIGHT));
		root.add(focusProbe, BorderLayout.WEST);
		root.add(shell, BorderLayout.CENTER);
		frame.setContentPane(root);
		frame.setSize(385, HEIGHT);
		frame.setLocation(10, 10);
		frame.setVisible(true);
		resize(265);
	}

	private static void resize(int width) {
		frame.setSize(width + 120, HEIGHT);
		frame.validate();
		require(shell.getWidth() == width, "unexpected shell width");
	}

	private static void waitForAssets() throws Exception {
		for (int i = 0; i < 240; i++) {
			boolean[] ready = {false};
			edt(() -> ready[0] = hasText(study, "OSRS cache model"));
			if (ready[0]) return;
			Thread.sleep(25);
		}
		throw new AssertionError("asset delivery timed out");
	}

	private static boolean hasText(Component c, String expected) {
		if (c instanceof JLabel && ((JLabel) c).getText().startsWith(expected)) return true;
		if (c instanceof Container) for (Component child : ((Container) c).getComponents()) {
			if (hasText(child, expected)) return true;
		}
		return false;
	}

	private static Component focus() { return KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner(); }

	private static void probe(String label, boolean visible) throws Exception { probe(label, visible, WINDOW_MS); }

	private static void probe(String label, boolean visible, int windowMs) throws Exception {
		Thread.sleep(175);
		System.gc();
		Thread.sleep(175);
		edt(() -> { PAINTS.clear(); TICKS.clear(); });
		long start = System.nanoTime(), cpu = CPU.getProcessCpuTime(), edtCpu = THREADS.getThreadCpuTime(edtId), heap = used();
		List<Long> latency = new ArrayList<>();
		while (System.nanoTime() - start < windowMs * 1_000_000L) {
			long sent = System.nanoTime();
			edt(() -> latency.add(System.nanoTime() - sent));
			Thread.sleep(100);
		}
		double wall = System.nanoTime() - start;
		double process = 100.0 * (CPU.getProcessCpuTime() - cpu) / wall;
		double edtProcess = 100.0 * (THREADS.getThreadCpuTime(edtId) - edtCpu) / wall;
		long workingHeap = used();
		System.gc();
		Thread.sleep(150);
		long retained = used();
		edt(() -> {
			require(visible ? TICKS.size() >= windowMs / 110 : TICKS.isEmpty() && PAINTS.isEmpty(), "visibility timer gate: " + label);
			System.out.printf("%s ticks=%d paints=%d cpu_pct_one_core=%.2f edt_cpu_pct_one_core=%.2f paint_p50_ms=%.3f paint_p95_ms=%.3f paint_max_ms=%.3f edt_p95_ms=%.3f edt_max_ms=%.3f heap_start_bytes=%d heap_end_bytes=%d heap_post_gc_bytes=%d%n",
				label, TICKS.size(), PAINTS.size(), process, edtProcess, pct(PAINTS, .50), pct(PAINTS, .95), pct(PAINTS, 1),
				pct(latency, .95), pct(latency, 1), heap, workingHeap, retained);
		});
	}

	private static void export(Path out, ModelDefinition model, BufferedImage water) throws Exception {
		for (int width : new int[] {225, 265, 300, 350}) {
			edt(() -> resize(width));
			BufferedImage capture = shot(1);
			ImageIO.write(capture, "png", out.resolve("Living-Gielinor-" + width + "px.png").toFile());
			System.out.printf("geometry width=%d rail=%d content=%d%n", width, shell.geometry().railWidth, shell.geometry().contentWidth);
		}
		edt(() -> resize(265));
		for (double scale : new double[] {1.25, 1.5, 2}) {
			ImageIO.write(shot(scale), "png", out.resolve("Living-Gielinor-" + (int) (scale * 100) + "pct.png").toFile());
		}
		Path frames = Files.createDirectories(out.resolve("frames"));
		BufferedImage first = shot(1);
		ImageIO.write(first, "png", frames.resolve("frame-000.png").toFile());
		int changed = 0;
		long began = System.nanoTime();
		for (int i = 1; i < 100; i++) {
			long remaining = i * 67 - (long) ms(System.nanoTime() - began);
			if (remaining > 0) Thread.sleep(remaining);
			BufferedImage image = shot(1);
			if (!Arrays.equals(image.getRGB(60, 170, 160, 80, null, 0, 160), first.getRGB(60, 170, 160, 80, null, 0, 160))) changed++;
			ImageIO.write(image, "png", frames.resolve(String.format("frame-%03d.png", i)).toFile());
		}
		require(changed > 0, "animated stage did not change");
		for (Map.Entry<String, BufferedImage> layer : Map.of("model", raster(model), "background", SwampScene.background(),
			"foreground", SwampScene.foreground(), "cache-water", water).entrySet()) {
			Path png = out.resolve("scratch-" + layer.getKey() + ".png");
			ImageIO.write(layer.getValue(), "png", png.toFile());
			long start = System.nanoTime();
			for (int i = 0; i < 10; i++) ImageIO.read(png.toFile());
			System.out.printf("compression %s png_bytes=%d read_avg_ms=%.3f%n",
				layer.getKey(), Files.size(png), ms(System.nanoTime() - start) / 10);
		}
	}

	private static BufferedImage shot(double scale) throws Exception {
		BufferedImage[] image = new BufferedImage[1];
		edt(() -> {
			image[0] = new BufferedImage((int) Math.ceil(shell.getWidth() * scale), (int) (HEIGHT * scale), BufferedImage.TYPE_INT_RGB);
			Graphics2D graphics = image[0].createGraphics();
			graphics.scale(scale, scale);
			shell.printAll(graphics);
			graphics.dispose();
		});
		return image[0];
	}

	private static BufferedImage sprite(int id, Path path) throws IOException {
		SpriteDefinition def = new SpriteLoader().load(id, group(path))[0];
		BufferedImage image = new BufferedImage(def.getWidth(), def.getHeight(), BufferedImage.TYPE_INT_ARGB);
		image.setRGB(0, 0, def.getWidth(), def.getHeight(), def.getPixels(), 0, def.getWidth());
		return image;
	}

	private static int frameId(Path inputs) throws IOException {
		Path configs = inputs.resolve("configs-index.dat");
		NpcDefinition npc = new NpcLoader().load(2042, archive(configs, inputs.resolve("npcs.dat"), 9, 2042));
		require(npc.models[0] == CachePortrait.MODEL && npc.standingAnimation == CachePortrait.IDLE, "cache identity changed");
		return new SequenceLoader().load(CachePortrait.IDLE,
			archive(configs, inputs.resolve("sequences.dat"), 12, CachePortrait.IDLE)).frameIDs[0];
	}

	private static void pose(ModelDefinition model, Path inputs) throws IOException {
		int frame = frameId(inputs);
		int archive = frame >>> 16, file = frame & 65535;
		byte[] data = archive(inputs.resolve("frames-index.dat"), inputs.resolve("idle-frames.dat"), archive, file);
		int skeleton = ByteBuffer.wrap(data).getShort() & 65535;
		System.out.printf("idle_sequence=%d frame_archive=%d frame_file=%d skeleton=%d%n", CachePortrait.IDLE, archive, file, skeleton);
		FramemapDefinition map = new FramemapLoader().load(skeleton, group(inputs.resolve("idle-skeleton.dat")));
		FrameDefinition pose = new FrameLoader().load(map, file, data);
		for (int i = 0; i < pose.translatorCount; i++) {
			int index = pose.indexFrameIds[i];
			model.animate(map.types[index], map.frameMaps[index], pose.translator_x[i], pose.translator_y[i], pose.translator_z[i]);
		}
	}

	private static byte[] archive(Path indexPath, Path groupPath, int archiveId, int fileId) throws IOException {
		IndexData index = new IndexData();
		index.load(group(indexPath));
		for (ArchiveData archive : index.getArchives()) {
			if (archive.getId() != archiveId) continue;
			ArchiveFiles files = new ArchiveFiles();
			for (FileData entry : archive.getFiles()) files.addFile(new FSFile(entry.getId()));
			files.loadContents(group(groupPath));
			return files.findFile(fileId).getContents();
		}
		throw new IOException("missing archive " + archiveId);
	}

	private static byte[] group(Path path) throws IOException {
		ByteBuffer bytes = ByteBuffer.wrap(Files.readAllBytes(path));
		int compression = bytes.get() & 255, size = bytes.getInt();
		if (compression == 0) {
			byte[] result = new byte[size];
			bytes.get(result);
			return result;
		}
		int expected = bytes.getInt();
		InputStream payload = new ByteArrayInputStream(bytes.array(), 9, size);
		try (InputStream input = decompress(compression, payload)) {
			byte[] result = input.readAllBytes();
			if (result.length != expected) throw new IOException("invalid group length");
			return result;
		}
	}

	private static InputStream decompress(int compression, InputStream payload) throws IOException {
		if (compression == 2) return new GZIPInputStream(payload);
		if (compression == 1) {
			InputStream header = new ByteArrayInputStream(new byte[] {'B', 'Z', 'h', '1'});
			return new BZip2CompressorInputStream(new SequenceInputStream(header, payload));
		}
		throw new IOException("unexpected compression " + compression);
	}

	private static BufferedImage raster(ModelDefinition model) {
		return CachePortrait.render(floats(model.vertexX), floats(model.vertexY), floats(model.vertexZ),
			model.faceIndices1, model.faceIndices2, model.faceIndices3, model.faceColors, model.faceTransparencies, model.faceTextures);
	}

	private static float[] floats(int[] ints) {
		float[] result = new float[ints.length];
		for (int i = 0; i < ints.length; i++) result[i] = ints[i];
		return result;
	}

	private static void edt(Runnable runnable) throws Exception { SwingUtilities.invokeAndWait(runnable); }
	private static long used() { return ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed(); }
	private static double ms(long time) { return time / 1e6; }
	private static double pct(List<Long> values, double fraction) {
		if (values.isEmpty()) return 0;
		long[] sorted = values.stream().mapToLong(Long::longValue).sorted().toArray();
		return ms(sorted[(int) Math.ceil(sorted.length * fraction) - 1]);
	}
	private static void require(boolean check, String message) { if (!check) throw new AssertionError(message); }
}
