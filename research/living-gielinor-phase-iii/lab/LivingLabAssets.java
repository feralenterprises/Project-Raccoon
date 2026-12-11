package com.feralenterprises.raccoon.playtest.r02.panel.activity.living;

import com.feralenterprises.raccoon.playtest.r02.panel.home.MiniJson;
import com.feralenterprises.raccoon.playtest.r02.shared.EncounterArt;
import com.feralenterprises.raccoon.ui.r02.living.MeshPortrait;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import javax.imageio.ImageIO;

/**
 * LAB: genuine game assets exported from a local client cache (lab-assets/, never committed or packaged): meshes as
 * unlit arrays plus animation frames, and sprites as PNG. Serves them through the same EncounterArt contract the host
 * implements over RuneLite, so the page code path is identical; only the source differs (and the host's meshes arrive
 * already lit by the client, while these are lit by MeshPortrait.light, the port of the client's lighting).
 */
final class LivingLabAssets implements EncounterArt {
	final Path root;
	private final Map<String, MeshPortrait.Mesh> meshes = new ConcurrentHashMap<>();

	LivingLabAssets(Path root) { this.root = root; }

	@Override public String provenance() { return "LAB export of a local client cache"; }

	@Override public void mesh(int model, int animation, int frame, short[] find, short[] replace, BooleanSupplier alive, Consumer<MeshPortrait.Mesh> result) {
		MeshPortrait.Mesh m = load(model, animation, frame);
		result.accept(m == null ? null : m.recolored(find, replace));
	}

	@Override public void sprite(int id, int frame, Consumer<BufferedImage> result) { result.accept(sprite(id, frame)); }

	MeshPortrait.Mesh load(int model, int animation, int frame) {
		String key = model + "/" + animation + "/" + frame;
		return meshes.computeIfAbsent(key, k -> {
			try {
				Map<?, ?> j = (Map<?, ?>) MiniJson.parse(Files.readString(root.resolve("meshes/" + model + ".json")));
				float[] x = floats(j.get("x")), y = floats(j.get("y")), z = floats(j.get("z"));
				MeshPortrait.Mesh m = new MeshPortrait.Mesh(x, y, z, ints(j.get("a")), ints(j.get("b")), ints(j.get("c")), shorts(j.get("colors")),
					null, null, null, bytes(j.get("alpha")), shorts(j.get("tex")), bytes(j.get("types")));
				if (animation >= 0) {
					Path p = root.resolve("meshes/" + model + "_" + animation + "_" + frame + ".json");
					if (Files.exists(p)) {
						List<?> v = (List<?>) ((Map<?, ?>) MiniJson.parse(Files.readString(p))).get("v");
						float[] px = new float[v.size()], py = new float[v.size()], pz = new float[v.size()];
						for (int i = 0; i < v.size(); i++) { List<?> t = (List<?>) v.get(i); px[i] = num(t.get(0)); py[i] = -num(t.get(1)); pz[i] = -num(t.get(2)); }
						m = m.posed(px, py, pz);
					}
				}
				return m;
			} catch (Exception e) {
				return null;
			}
		});
	}

	BufferedImage sprite(int id, int frame) {
		try { Path p = root.resolve("sprites/" + id + "_" + frame + ".png"); return Files.exists(p) ? ImageIO.read(p.toFile()) : null; }
		catch (Exception e) { return null; }
	}

	private static float num(Object o) { return o == null ? 0 : ((Number) o).floatValue(); }
	private static float[] floats(Object o) { List<?> l = (List<?>) o; float[] r = new float[l.size()]; for (int i = 0; i < r.length; i++) r[i] = num(l.get(i)); return r; }
	private static int[] ints(Object o) { List<?> l = (List<?>) o; int[] r = new int[l.size()]; for (int i = 0; i < r.length; i++) r[i] = (int) num(l.get(i)); return r; }
	private static short[] shorts(Object o) { if (o == null) return null; List<?> l = (List<?>) o; short[] r = new short[l.size()]; for (int i = 0; i < r.length; i++) r[i] = (short) (int) num(l.get(i)); return r; }
	private static byte[] bytes(Object o) { if (o == null) return null; List<?> l = (List<?>) o; byte[] r = new byte[l.size()]; for (int i = 0; i < r.length; i++) r[i] = (byte) (int) num(l.get(i)); return r; }
}
