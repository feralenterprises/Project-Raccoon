package com.feralenterprises.raccoon.playtest.r02.panel.activity.living;

import com.feralenterprises.raccoon.playtest.r02.panel.home.MiniJson;
import com.feralenterprises.raccoon.ui.r02.living.MeshPortrait;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * LAB stand-in for RuneLite's ItemManager: 36x32 item icons rendered from the item's own inventory model, 2D angles and
 * recolours in a local client cache, with the game's black outline and drop shadow. Approximate framing (fit, not the
 * client's exact zoom projection). The host uses ItemManager's genuine images.
 */
final class LivingLabItems {
	private final LivingLabAssets assets;
	private final Map<Integer, BufferedImage> icons = new ConcurrentHashMap<>();
	private Map<?, ?> defs;

	LivingLabItems(LivingLabAssets assets) { this.assets = assets; }

	BufferedImage icon(int id) {
		return icons.computeIfAbsent(id, k -> {
			try {
				if (defs == null) defs = (Map<?, ?>) MiniJson.parse(Files.readString(assets.root.resolve("items.json")));
				Map<?, ?> d = (Map<?, ?>) defs.get(String.valueOf(id));
				if (d == null) return blank();
				MeshPortrait.Mesh m = assets.load(((Number) d.get("model")).intValue(), -1, 0);
				if (m == null) return blank();
				m = m.recolored(shorts(d.get("find")), shorts(d.get("replace")));
				double xan = num(d.get("xan")) * 360 / 2048.0, yan = num(d.get("yan")) * 360 / 2048.0, zan = num(d.get("zan")) * 360 / 2048.0;
				MeshPortrait.Mesh r = rotate(m, xan, yan, zan);
				BufferedImage im = MeshPortrait.render(r, new MeshPortrait.Pose(0, 0, 30, false, 0.7));
				BufferedImage out = new BufferedImage(36, 32, BufferedImage.TYPE_INT_ARGB);
				if (im == null) return out;
				int dx = (36 - im.getWidth()) / 2, dy = (32 - im.getHeight()) / 2;
				Graphics2D g = out.createGraphics();
				g.drawImage(im, dx, dy, null);
				g.dispose();
				return outline(out);
			} catch (Exception e) {
				return blank();
			}
		});
	}

	private static BufferedImage blank() { return null; }

	/** The game's item border: a 1 px black outline, then a dark shadow one pixel down-right. */
	private static BufferedImage outline(BufferedImage src) {
		int w = src.getWidth(), h = src.getHeight();
		BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
			int p = src.getRGB(x, y);
			if ((p >>> 24) > 100) { out.setRGB(x, y, p | 0xff000000); continue; }
			boolean edge = false, shadow = false;
			for (int[] o : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
				int nx = x + o[0], ny = y + o[1];
				if (nx >= 0 && ny >= 0 && nx < w && ny < h && (src.getRGB(nx, ny) >>> 24) > 100) edge = true;
			}
			if (!edge && x > 0 && y > 0 && (src.getRGB(x - 1, y - 1) >>> 24) > 100) shadow = true;
			if (edge) out.setRGB(x, y, 0xff000001);
			else if (shadow) out.setRGB(x, y, 0xff303030);
		}
		return out;
	}

	private static MeshPortrait.Mesh rotate(MeshPortrait.Mesh m, double xan, double yan, double zan) {
		int n = m.vertices();
		float[] x = new float[n], y = new float[n], z = new float[n];
		double cy = Math.cos(Math.toRadians(yan)), sy = Math.sin(Math.toRadians(yan));
		double cz = Math.cos(Math.toRadians(zan)), sz = Math.sin(Math.toRadians(zan));
		double cx = Math.cos(Math.toRadians(xan)), sx = Math.sin(Math.toRadians(xan));
		for (int i = 0; i < n; i++) {
			double px = m.vertexX(i), py = m.vertexY(i), pz = m.vertexZ(i);
			double ax = px * cz + py * sz, ay = py * cz - px * sz; px = ax; py = ay;            // roll
			double bx = px * cy + pz * sy, bz = pz * cy - px * sy; px = bx; pz = bz;            // yaw
			double cyv = py * cx - pz * sx, czv = py * sx + pz * cx; py = cyv; pz = czv;        // pitch
			x[i] = (float) px; y[i] = (float) py; z[i] = (float) pz;
		}
		return m.posed(x, y, z);
	}

	private static double num(Object o) { return o == null ? 0 : ((Number) o).doubleValue(); }
	private static short[] shorts(Object o) {
		List<?> l = (List<?>) o; if (l == null || l.isEmpty()) return null;
		short[] r = new short[l.size()]; for (int i = 0; i < r.length; i++) r[i] = (short) ((Number) l.get(i)).intValue(); return r;
	}
}
