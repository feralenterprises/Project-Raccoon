package com.feralenterprises.raccoon.ui.waystation;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A registered plane stack (scene or footer) prepared OFF the EDT at kit load (B.2B). Every plane keeps its own raster,
 * absolute origin (parent chain resolved), z order, clip and role. Preparation does the only per-pixel work:
 * <ul>
 * <li>a plane with {@code clip: {plane: mask}} is multiplied by the mask's alpha once (DST_IN);</li>
 * <li>a light plane is split into one "light on receiver" layer per declared receiver, each = light DST_IN that
 * receiver's (clipped) alpha, inserted directly after the receiver. Anything in front of a receiver therefore occludes
 * its light, and nothing that is not a receiver is lit (no rectangular wash);</li>
 * <li>glow layers (halo, core) and light layers carry the animated intensity; flame layers carry per-frame rasters
 * with their own offsets.</li>
 * </ul>
 * Painting is then plain source-over blits at integer positions; no decode, blur or masking happens on the EDT.
 */
public final class PlaneStack {
	public static final class Layer {
		public final String id, role;
		public final int x, y;            // absolute workspace position of the raster (or of the flame origin)
		public final BufferedImage img;   // null for flame layers
		public final BufferedImage[] frames;
		public final int[][] frameOffsets;
		public final boolean intensity;   // drawn with the animated glow alpha
		public final boolean essential;
		public final List<String> slots;
		Layer(String id, String role, int x, int y, BufferedImage img, BufferedImage[] frames, int[][] fo, boolean intensity,
			boolean essential, List<String> slots) {
			this.id = id; this.role = role; this.x = x; this.y = y; this.img = img; this.frames = frames; this.frameOffsets = fo;
			this.intensity = intensity; this.essential = essential; this.slots = slots;
		}
		public Rectangle bounds(int frame) {
			if (frames == null) return new Rectangle(x, y, img.getWidth(), img.getHeight());
			int f = Math.floorMod(frame, frames.length);
			return new Rectangle(x + frameOffsets[f][0], y + frameOffsets[f][1], frames[f].getWidth(), frames[f].getHeight());
		}
		public Rectangle allFramesBounds() {
			Rectangle r = bounds(0);
			if (frames != null) for (int i = 1; i < frames.length; i++) r = r.union(bounds(i));
			return r;
		}
	}

	public final String id, kind;
	public final int width, height, exclusionRight, minContentWidth;
	public final double rateHz, breathAmplitude;
	public final int breathEveryTicks;
	public final boolean hideWhenOverlapping;
	public final int clearance;
	public final List<Layer> layers;
	public final List<String> slots;
	public final long preparedBytes;

	private PlaneStack(String id, String kind, int w, int h, int excl, int minW, double hz, double amp, int every, boolean hide,
		int clearance, List<Layer> layers, List<String> slots, long bytes) {
		this.id = id; this.kind = kind; width = w; height = h; exclusionRight = excl; minContentWidth = minW; rateHz = hz;
		breathAmplitude = amp; breathEveryTicks = every; hideWhenOverlapping = hide; this.clearance = clearance;
		this.layers = Collections.unmodifiableList(layers); this.slots = slots; preparedBytes = bytes;
	}

	public int frameCount() {
		for (Layer l : layers) if (l.frames != null) return l.frames.length;
		return 0;
	}

	/** Union of the essential layers (all frames), in workspace coordinates; null if none. */
	public Rectangle essentialBounds() {
		Rectangle r = null;
		for (Layer l : layers) if (l.essential) r = r == null ? l.allFramesBounds() : r.union(l.allFramesBounds());
		return r;
	}

	/**
	 * Left edge of the visible window for a component of width w: centred, then shifted (never resampled) just enough
	 * to keep every essential form inside [x0, x0 + w - exclusionRight). Returns the centred value when that is enough.
	 */
	public int cropX(int w) {
		int x0 = Math.floorDiv(width - w, 2);
		Rectangle e = essentialBounds();
		if (e == null) return x0;
		int right = e.x + e.width;
		if (right > x0 + w - exclusionRight) x0 = right + exclusionRight - w;
		if (e.x < x0) x0 = e.x;
		return x0;
	}

	static List<String> strs(JsonObject o, String k) {
		List<String> l = new ArrayList<>();
		if (o.has(k) && o.get(k).isJsonArray()) for (JsonElement e : o.getAsJsonArray(k)) l.add(e.getAsString());
		return l;
	}

	static BufferedImage copy(BufferedImage src) {
		BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB_PRE);
		Graphics2D g = out.createGraphics();
		g.drawImage(src, 0, 0, null);
		g.dispose();
		return out;
	}

	/** Builds the stack from a validated composition. Runs on the kit decoder thread. */
	static PlaneStack prepare(JsonObject c, Map<String, MaterialKit.Asset> assets) {
		String id = c.get("id").getAsString(), kind = c.get("kind").getAsString();
		int[] ws = KitValidator.ints(c, "workspace", 2);
		Map<String, JsonObject> byId = new LinkedHashMap<>();
		List<JsonObject> order = new ArrayList<>();
		for (JsonElement pe : c.getAsJsonArray("planes")) { JsonObject p = pe.getAsJsonObject(); byId.put(p.get("id").getAsString(), p); order.add(p); }
		Map<String, int[]> origin = new HashMap<>();
		for (JsonObject p : order) origin.put(p.get("id").getAsString(), CompositionValidator.absOrigin(byId, p, 0));
		Map<String, BufferedImage> prepared = new HashMap<>();
		long bytes = 0;
		// 1. rasters, with mask clips applied once
		for (JsonObject p : order) {
			if (p.has("frames")) continue;
			String pid = p.get("id").getAsString();
			BufferedImage img = copy(assets.get(p.get("asset").getAsString()).piece(p.get("piece").getAsString()).whole);
			if (p.has("clip")) {
				String mp = p.getAsJsonObject("clip").get("plane").getAsString();
				JsonObject mask = byId.get(mp);
				BufferedImage mimg = assets.get(mask.get("asset").getAsString()).piece(mask.get("piece").getAsString()).whole;
				int[] o = origin.get(pid), mo = origin.get(mp);
				Graphics2D g = img.createGraphics();
				g.setComposite(AlphaComposite.DstIn);
				// outside the mask raster nothing survives: clear, then multiply by the mask where it exists
				BufferedImage clipped = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_ARGB_PRE);
				Graphics2D gc = clipped.createGraphics();
				gc.drawImage(mimg, mo[0] - o[0], mo[1] - o[1], null);
				gc.dispose();
				g.drawImage(clipped, 0, 0, null);
				g.dispose();
			}
			prepared.put(pid, img);
		}
		// 2. layers in z order; lights expanded per receiver
		List<Object[]> sortable = new ArrayList<>();
		for (int i = 0; i < order.size(); i++) {
			JsonObject p = order.get(i);
			String pid = p.get("id").getAsString();
			String role = p.has("role") ? p.get("role").getAsString() : "static";
			int z = p.get("z").getAsInt();
			boolean ess = p.has("essential") && p.get("essential").getAsBoolean();
			List<String> slots = strs(p, "slots");
			int[] o = origin.get(pid);
			if (role.equals("mask")) continue;
			if (role.equals("light")) {
				BufferedImage light = prepared.get(pid);
				for (String rid : strs(p, "receivers")) {
					BufferedImage rimg = prepared.get(rid);
					int[] ro = origin.get(rid);
					Rectangle lr = new Rectangle(o[0], o[1], light.getWidth(), light.getHeight());
					Rectangle rr = new Rectangle(ro[0], ro[1], rimg.getWidth(), rimg.getHeight());
					Rectangle ir = lr.intersection(rr);
					if (ir.isEmpty()) continue;
					BufferedImage on = new BufferedImage(ir.width, ir.height, BufferedImage.TYPE_INT_ARGB_PRE);
					Graphics2D g = on.createGraphics();
					g.drawImage(light, o[0] - ir.x, o[1] - ir.y, null);
					g.setComposite(AlphaComposite.DstIn);
					g.drawImage(rimg, ro[0] - ir.x, ro[1] - ir.y, null);
					g.dispose();
					JsonObject rp = byId.get(rid);
					int rIndex = order.indexOf(rp);
					sortable.add(new Object[]{rp.get("z").getAsInt() + 0.5, (double) rIndex, new Layer(pid + "@" + rid, "light", ir.x, ir.y, on, null, null, true, false, slots)});
					bytes += 4L * ir.width * ir.height;
				}
				continue;
			}
			Layer layer;
			if (p.has("frames")) {
				List<String> fr = strs(p, "frames");
				BufferedImage[] frames = new BufferedImage[fr.size()];
				int[][] offs = new int[fr.size()][];
				for (int k = 0; k < fr.size(); k++) {
					Piece fp = assets.get(p.get("asset").getAsString()).piece(fr.get(k));
					frames[k] = fp.whole;
					offs[k] = fp.intArray("offset");
				}
				layer = new Layer(pid, role, o[0], o[1], null, frames, offs, false, ess, slots);
			} else {
				BufferedImage img = prepared.get(pid);
				layer = new Layer(pid, role, o[0], o[1], img, null, null, role.equals("glow") || role.equals("halo"), ess, slots);
				bytes += 4L * img.getWidth() * img.getHeight();
			}
			sortable.add(new Object[]{(double) z, (double) i, layer});
		}
		sortable.sort(Comparator.<Object[]>comparingDouble(a -> (Double) a[0]).thenComparingDouble(a -> (Double) a[1]));
		List<Layer> layers = new ArrayList<>();
		for (Object[] s : sortable) layers.add((Layer) s[2]);
		int excl = KitValidator.intOr(c, "exclusionRight", 0);
		return new PlaneStack(id, kind, ws[0], ws[1], excl, KitValidator.intOr(c, "minContentWidth", ws[0]),
			c.has("rateHz") ? c.get("rateHz").getAsDouble() : 10, c.has("glowBreathAmplitude") ? c.get("glowBreathAmplitude").getAsDouble() : 0.1,
			KitValidator.intOr(c, "glowBreathEveryTicks", 4), c.has("hideWhenOverlapping") && c.get("hideWhenOverlapping").getAsBoolean(),
			KitValidator.intOr(c, "clearance", 0), layers, strs(c, "slots"), bytes);
	}
}
