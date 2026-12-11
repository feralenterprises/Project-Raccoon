package com.feralenterprises.raccoon.ui.r02.living;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Rasterizes detached game meshes off the EDT, once per pose. Colour parity with the game: when the client supplies its
 * own lit per-vertex face colours ({@code Model.getFaceColors1/2/3}) they are Gouraud-interpolated through the game's HSL
 * palette; {@link #light} reproduces the client's {@code ModelData.light()} for meshes that arrive unlit. Opaque faces
 * use a depth buffer; translucent faces (fins, water, glass) are blended back to front afterwards, as the game does.
 * 2x supersampled. Not a viewport replica: no texture mapping (textured faces take a supplied flat colour), no
 * face-priority sorting beyond depth.
 *
 * <p>Two framings: {@link Pose#size} &gt; 0 fits the mesh in a square tile (a portrait); {@link Pose#pixelsPerUnit}
 * &gt; 0 renders at a fixed world scale and reports where the model origin (its ground point) landed, so props in one
 * scene share one scale and perspective.
 */
public final class MeshPortrait {
	private MeshPortrait() { }

	/** Detached mesh data. Arrays are owned by the caller's snapshot and never touched by the client again. */
	public static final class Mesh {
		final float[] x, y, z;
		final int[] a, b, c;
		/** Unlit face colours (16-bit HSL), or null. */
		final short[] colors;
		/** Lit per-vertex HSL per face; c3 -1 = flat (use c1), -2 = hidden. Null when unavailable. */
		final int[] lit1, lit2, lit3;
		final byte[] transparency;
		final short[] textures;
		/** Face render types (0 smooth, 1 flat, 2/3 textured); null = all smooth. */
		final byte[] types;

		public Mesh(float[] x, float[] y, float[] z, int[] a, int[] b, int[] c, short[] colors, int[] lit1, int[] lit2, int[] lit3,
				byte[] transparency, short[] textures) {
			this(x, y, z, a, b, c, colors, lit1, lit2, lit3, transparency, textures, null);
		}

		public Mesh(float[] x, float[] y, float[] z, int[] a, int[] b, int[] c, short[] colors, int[] lit1, int[] lit2, int[] lit3,
				byte[] transparency, short[] textures, byte[] types) {
			this.x = x; this.y = y; this.z = z; this.a = a; this.b = b; this.c = c; this.colors = colors;
			this.lit1 = lit1; this.lit2 = lit2; this.lit3 = lit3; this.transparency = transparency; this.textures = textures; this.types = types;
		}

		public int vertices() { return x.length; }
		public float vertexX(int i) { return x[i]; }
		public float vertexY(int i) { return y[i]; }
		public float vertexZ(int i) { return z[i]; }
		public int faces() { return a.length; }
		boolean lit() { return lit1 != null && lit2 != null && lit3 != null && lit1.length == a.length; }

		/** The same mesh with other vertex positions (an animation frame). */
		public Mesh posed(float[] px, float[] py, float[] pz) {
			return new Mesh(px, py, pz, a, b, c, colors, null, null, null, transparency, textures, types);
		}

		/** Object recolours (the object definition's find/replace pairs), applied to the unlit colours. */
		public Mesh recolored(short[] find, short[] replace) {
			if (colors == null || find == null || find.length == 0) return this;
			short[] out = colors.clone();
			for (int i = 0; i < out.length; i++) for (int k = 0; k < find.length && k < replace.length; k++) if (out[i] == find[k]) { out[i] = replace[k]; break; }
			return new Mesh(x, y, z, a, b, c, out, null, null, null, transparency, textures, types);
		}
	}

	/** Camera and framing for one render. */
	public static final class Pose {
		public final double azimuth, elevation;
		/** Fit into a square tile of this many device pixels (0: fixed scale instead). */
		public final int size;
		/** Device pixels per model unit (128 units = one game tile); used when {@link #size} is 0. */
		public final double pixelsPerUnit;
		/** Frame only the largest connected part (Zulrah's detached tail segment stays out of shot). */
		public final boolean mainBodyOnly;
		/** Palette brightness exponent (the game's brightness setting: 0.6 brightest .. 0.9 darkest). */
		public final double brightness;

		public Pose(double azimuth, double elevation, int size, boolean mainBodyOnly, double brightness) {
			this(azimuth, elevation, size, 0, mainBodyOnly, brightness);
		}

		public Pose(double azimuth, double elevation, int size, double pixelsPerUnit, boolean mainBodyOnly, double brightness) {
			this.azimuth = azimuth; this.elevation = elevation; this.size = size; this.pixelsPerUnit = pixelsPerUnit;
			this.mainBodyOnly = mainBodyOnly; this.brightness = brightness;
		}

		public static Pose scaled(double azimuth, double elevation, double pixelsPerUnit, double brightness) {
			return new Pose(azimuth, elevation, 0, pixelsPerUnit, false, brightness);
		}

		public String key() { return azimuth + "/" + elevation + "/" + size + "/" + pixelsPerUnit + "/" + mainBodyOnly + "/" + brightness; }
	}

	/** A render and where the model origin (x = z = 0 on the ground plane y = 0) landed in it, in device pixels. */
	public static final class Rendered {
		public final BufferedImage image;
		public final float originX, originY;
		public Rendered(BufferedImage image, float originX, float originY) { this.image = image; this.originX = originX; this.originY = originY; }
	}

	private static final int SS = 2;

	/** The trimmed portrait (fit mode), or null when the mesh is empty, degenerate or entirely hidden. */
	public static BufferedImage render(Mesh m, Pose pose) {
		Rendered r = rendered(m, pose, null);
		return r == null ? null : r.image;
	}

	/**
	 * Renders {@code m}. {@code textureRgb} gives a flat colour for textured faces by texture id (null: textured faces are
	 * skipped). Returns null for an empty or degenerate mesh.
	 */
	public static Rendered rendered(Mesh m, Pose pose, java.util.function.IntUnaryOperator textureRgb) {
		Object[] r = raw(m, m, pose, textureRgb);
		if (r == null) return null;
		BufferedImage small = (BufferedImage) r[0];
		int[] bounds = bounds(small);
		if (bounds == null) return null;
		return crop(small, bounds, (double) r[1], (double) r[2]);
	}

	/**
	 * An animation frame of {@code ref}'s model, framed and cropped exactly like {@code render(ref, pose)} so frames can
	 * be swapped in place (same size, same origin). Null when either render is empty.
	 */
	public static BufferedImage renderLike(Mesh frame, Mesh ref, Pose pose) {
		Object[] base = raw(ref, ref, pose, null);
		Object[] r = raw(frame, ref, pose, null);
		if (base == null || r == null) return null;
		int[] bounds = bounds((BufferedImage) base[0]);
		return bounds == null ? null : crop((BufferedImage) r[0], bounds, 0, 0).image;
	}

	private static Rendered crop(BufferedImage small, int[] bounds, double offX, double offY) {
		BufferedImage out = new BufferedImage(bounds[2], bounds[3], BufferedImage.TYPE_INT_ARGB);
		out.getGraphics().drawImage(small, -bounds[0], -bounds[1], null);
		return new Rendered(out, (float) (offX / SS - bounds[0]), (float) (offY / SS - bounds[1]));
	}

	/** {small image, offX, offY}: {@code m} rasterised with the framing (scale, offsets) that fits {@code framing}. */
	private static Object[] raw(Mesh m, Mesh framing, Pose pose, java.util.function.IntUnaryOperator textureRgb) {
		int n = m.vertices();
		if (n == 0 || m.faces() == 0) return null;
		boolean[] keep = pose.mainBodyOnly ? mainBody(n, m.a, m.b, m.c) : null;
		double[] sx = new double[n], sy = new double[n], depth = new double[n];
		double yaw = Math.toRadians(pose.azimuth), pitch = Math.toRadians(pose.elevation);
		double cy = Math.cos(yaw), syw = Math.sin(yaw), cp = Math.cos(pitch), sp = Math.sin(pitch);
		double minX = Double.POSITIVE_INFINITY, minY = minX, maxX = -minX, maxY = -minX;
		for (int i = 0; i < n; i++) {
			double rz = -m.x[i] * syw + m.z[i] * cy;
			sx[i] = m.x[i] * cy + m.z[i] * syw;
			sy[i] = m.y[i] * cp + rz * sp;
			depth[i] = rz * cp - m.y[i] * sp;
			if (keep != null && !keep[i]) continue;
			minX = Math.min(minX, sx[i]); maxX = Math.max(maxX, sx[i]);
			minY = Math.min(minY, sy[i]); maxY = Math.max(maxY, sy[i]);
		}
		if (framing != m) {
			if (framing.vertices() != n) return null;
			minX = minY = Double.POSITIVE_INFINITY; maxX = maxY = Double.NEGATIVE_INFINITY;
			for (int i = 0; i < n; i++) {
				if (keep != null && !keep[i]) continue;
				double rz = -framing.x[i] * syw + framing.z[i] * cy;
				double fx = framing.x[i] * cy + framing.z[i] * syw, fy = framing.y[i] * cp + rz * sp;
				minX = Math.min(minX, fx); maxX = Math.max(maxX, fx); minY = Math.min(minY, fy); maxY = Math.max(maxY, fy);
			}
		}
		if (!(maxX > minX) || !(maxY > minY)) return null;
		double scale, offX, offY;
		int w, h;
		if (pose.size > 0) {
			w = h = pose.size * SS;
			scale = (w - 4 * SS) / Math.max(maxX - minX, maxY - minY);
			offX = w / 2.0 - (minX + maxX) / 2 * scale;
			offY = h / 2.0 - (minY + maxY) / 2 * scale;
		} else {
			scale = pose.pixelsPerUnit * SS;
			double ox = Math.min(minX, 0), oy = Math.min(minY, 0), ex = Math.max(maxX, 0), ey = Math.max(maxY, 0);
			w = (int) Math.ceil((ex - ox) * scale) + 4 * SS;
			h = (int) Math.ceil((ey - oy) * scale) + 4 * SS;
			if (w <= 0 || h <= 0 || (long) w * h > 4_000_000L) return null;
			offX = 2 * SS - ox * scale;
			offY = 2 * SS - oy * scale;
		}
		for (int i = 0; i < n; i++) { sx[i] = sx[i] * scale + offX; sy[i] = sy[i] * scale + offY; }
		int[] palette = palette(pose.brightness);
		int[] buf = new int[w * h];
		float[] zbuf = new float[w * h];
		Arrays.fill(zbuf, Float.NEGATIVE_INFINITY);
		Mesh lit = m.lit() ? m : light(m, 64, 768, -50, -10, -50);
		List<int[]> translucent = new ArrayList<>();
		double[] faceDepth = new double[m.faces()];
		for (int f = 0; f < m.faces(); f++) {
			int u = m.a[f], v = m.b[f], q = m.c[f];
			if (u < 0 || v < 0 || q < 0 || u >= n || v >= n || q >= n) continue;
			if (keep != null && !keep[u]) continue;
			int tex = m.textures != null && f < m.textures.length ? m.textures[f] : -1;
			if (tex != -1 && textureRgb == null) continue;
			int c3 = lit.lit3[f];
			if (c3 == -2) continue;
			int cu, cv, cw;
			if (tex != -1) {
				int base = textureRgb.applyAsInt(tex);
				int l1 = lit.lit1[f] & 127, l2 = c3 == -1 ? l1 : lit.lit2[f] & 127, l3 = c3 == -1 ? l1 : c3 & 127;
				cu = shade(base, l1); cv = shade(base, l2); cw = shade(base, l3);
			} else if (c3 == -1) { cu = cv = cw = palette[lit.lit1[f] & 0xffff]; }
			else { cu = palette[lit.lit1[f] & 0xffff]; cv = palette[lit.lit2[f] & 0xffff]; cw = palette[c3 & 0xffff]; }
			int alpha = m.transparency != null && f < m.transparency.length ? m.transparency[f] & 0xff : 0;
			if (alpha >= 254) continue;
			if (alpha > 0) {
				faceDepth[f] = (depth[u] + depth[v] + depth[q]) / 3;
				translucent.add(new int[] {f, cu, cv, cw, 255 - alpha});
				continue;
			}
			raster(buf, zbuf, w, h, sx[u], sy[u], depth[u], cu, sx[v], sy[v], depth[v], cv, sx[q], sy[q], depth[q], cw, 255, true);
		}
		translucent.sort((p, r) -> Double.compare(faceDepth[p[0]], faceDepth[r[0]]));
		for (int[] t : translucent) {
			int f = t[0], u = m.a[f], v = m.b[f], q = m.c[f];
			raster(buf, zbuf, w, h, sx[u], sy[u], depth[u], t[1], sx[v], sy[v], depth[v], t[2], sx[q], sy[q], depth[q], t[3], t[4], false);
		}
		return new Object[] {downsample(buf, w, h), offX, offY};
	}

	/** Scales an RGB colour by a game lightness (0..127, 64 neutral-ish) for textured faces. */
	private static int shade(int rgb, int lightness) {
		double k = Math.max(0.25, Math.min(1.6, lightness / 64.0));
		int r = (int) Math.min(255, (rgb >> 16 & 255) * k), g = (int) Math.min(255, (rgb >> 8 & 255) * k), b = (int) Math.min(255, (rgb & 255) * k);
		return 0xff000000 | r << 16 | g << 8 | b;
	}

	private static void raster(int[] buf, float[] zbuf, int w, int h, double x0, double y0, double z0, int c0,
			double x1, double y1, double z1, int c1, double x2, double y2, double z2, int c2, int alpha, boolean writeDepth) {
		double area = (x1 - x0) * (y2 - y0) - (y1 - y0) * (x2 - x0);
		if (Math.abs(area) < 1e-6) return;
		int lx = Math.max(0, (int) Math.floor(Math.min(x0, Math.min(x1, x2))));
		int hx = Math.min(w - 1, (int) Math.ceil(Math.max(x0, Math.max(x1, x2))));
		int ly = Math.max(0, (int) Math.floor(Math.min(y0, Math.min(y1, y2))));
		int hy = Math.min(h - 1, (int) Math.ceil(Math.max(y0, Math.max(y1, y2))));
		boolean flat = c0 == c1 && c1 == c2;
		for (int py = ly; py <= hy; py++) {
			double cy = py + 0.5;
			for (int px = lx; px <= hx; px++) {
				double cx = px + 0.5;
				double w0 = ((x1 - cx) * (y2 - cy) - (y1 - cy) * (x2 - cx)) / area;
				double w1 = ((x2 - cx) * (y0 - cy) - (y2 - cy) * (x0 - cx)) / area;
				double w2 = 1 - w0 - w1;
				if (w0 < 0 || w1 < 0 || w2 < 0) continue;
				float z = (float) (w0 * z0 + w1 * z1 + w2 * z2);
				int o = py * w + px;
				if (z <= zbuf[o]) continue;
				int rgb;
				if (flat) rgb = c0 & 0xffffff;
				else {
					int r = (int) (w0 * (c0 >> 16 & 255) + w1 * (c1 >> 16 & 255) + w2 * (c2 >> 16 & 255));
					int g = (int) (w0 * (c0 >> 8 & 255) + w1 * (c1 >> 8 & 255) + w2 * (c2 >> 8 & 255));
					int b = (int) (w0 * (c0 & 255) + w1 * (c1 & 255) + w2 * (c2 & 255));
					rgb = r << 16 | g << 8 | b;
				}
				if (writeDepth) { zbuf[o] = z; buf[o] = 0xff000000 | rgb; continue; }
				// translucent: blend over what is there (premultiplied-free "over" on an ARGB buffer)
				int d = buf[o], da = d >>> 24;
				int oa = alpha + da * (255 - alpha) / 255;
				if (oa == 0) continue;
				int r = ((rgb >> 16 & 255) * alpha + (d >> 16 & 255) * da * (255 - alpha) / 255) / oa;
				int g = ((rgb >> 8 & 255) * alpha + (d >> 8 & 255) * da * (255 - alpha) / 255) / oa;
				int b = ((rgb & 255) * alpha + (d & 255) * da * (255 - alpha) / 255) / oa;
				buf[o] = oa << 24 | r << 16 | g << 8 | b;
			}
		}
	}

	private static BufferedImage downsample(int[] src, int w, int h) {
		int ow = w / SS, oh = h / SS;
		BufferedImage img = new BufferedImage(Math.max(1, ow), Math.max(1, oh), BufferedImage.TYPE_INT_ARGB);
		int[] dst = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
		for (int y = 0; y < oh; y++) for (int x = 0; x < ow; x++) {
			int a = 0, r = 0, g = 0, b = 0;
			for (int j = 0; j < SS; j++) for (int i = 0; i < SS; i++) {
				int p = src[(y * SS + j) * w + x * SS + i];
				int pa = p >>> 24;
				a += pa; r += (p >> 16 & 255) * pa; g += (p >> 8 & 255) * pa; b += (p & 255) * pa;
			}
			if (a == 0) continue;
			dst[y * ow + x] = (a / (SS * SS)) << 24 | (r / a) << 16 | (g / a) << 8 | (b / a);
		}
		return img;
	}

	private static int[] bounds(BufferedImage img) {
		int w = img.getWidth(), h = img.getHeight();
		int[] px = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
		int l = w, r = -1, t = h, b = -1;
		for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
			if (px[y * w + x] >>> 24 == 0) continue;
			l = Math.min(l, x); r = Math.max(r, x); t = Math.min(t, y); b = Math.max(b, y);
		}
		return r < l || b < t ? null : new int[] {l, t, r - l + 1, b - t + 1};
	}

	// ------------------------------------------------------------------ client lighting

	/**
	 * The client's {@code ModelData.light(ambient, contrast, x, y, z)} for an unlit mesh: smooth faces take per-vertex
	 * normals summed over their smooth faces, flat faces their face normal, lightness scales the colour's own lightness.
	 * The host never needs this (RuneLite lights the model itself); the lab and unlit fallbacks do.
	 */
	public static Mesh light(Mesh m, int ambient, int contrast, int lx, int ly, int lz) {
		int n = m.vertices(), f = m.faces();
		int[] vnx = new int[n], vny = new int[n], vnz = new int[n], vmag = new int[n];
		int[] fnx = new int[f], fny = new int[f], fnz = new int[f];
		for (int i = 0; i < f; i++) {
			int u = m.a[i], v = m.b[i], q = m.c[i];
			if (u < 0 || v < 0 || q < 0 || u >= n || v >= n || q >= n) continue;
			int dx1 = (int) (m.x[v] - m.x[u]), dy1 = (int) (m.y[v] - m.y[u]), dz1 = (int) (m.z[v] - m.z[u]);
			int dx2 = (int) (m.x[q] - m.x[u]), dy2 = (int) (m.y[q] - m.y[u]), dz2 = (int) (m.z[q] - m.z[u]);
			int nx = dy1 * dz2 - dy2 * dz1, ny = dz1 * dx2 - dz2 * dx1, nz = dx1 * dy2 - dx2 * dy1;
			while (Math.abs(nx) > 8192 || Math.abs(ny) > 8192 || Math.abs(nz) > 8192) { nx >>= 1; ny >>= 1; nz >>= 1; }
			int len = (int) Math.sqrt((double) nx * nx + (double) ny * ny + (double) nz * nz);
			if (len <= 0) len = 1;
			nx = nx * 256 / len; ny = ny * 256 / len; nz = nz * 256 / len;
			int type = m.types == null || i >= m.types.length ? 0 : m.types[i] & 3;
			if (type == 0) {
				for (int k : new int[] {u, v, q}) { vnx[k] += nx; vny[k] += ny; vnz[k] += nz; vmag[k]++; }
			} else {
				fnx[i] = nx; fny[i] = ny; fnz[i] = nz;
			}
		}
		int mag = (int) Math.sqrt(lx * lx + ly * ly + lz * lz);
		int k = contrast * mag >> 8;
		int[] c1 = new int[f], c2 = new int[f], c3 = new int[f];
		for (int i = 0; i < f; i++) {
			int hsl = m.colors == null || i >= m.colors.length ? 0x2a46 : m.colors[i] & 0xffff;
			int type = m.types == null || i >= m.types.length ? 0 : m.types[i] & 3;
			if (type == 0 || type == 2) {
				int[] vs = {m.a[i], m.b[i], m.c[i]};
				int[] out = new int[3];
				for (int j = 0; j < 3; j++) {
					int vv = vs[j];
					if (vv < 0 || vv >= n || vmag[vv] == 0) { out[j] = adjust(hsl, ambient); continue; }
					int l = ambient + (lx * vnx[vv] + ly * vny[vv] + lz * vnz[vv]) / (k * vmag[vv]);
					out[j] = adjust(hsl, l);
				}
				c1[i] = out[0]; c2[i] = out[1]; c3[i] = out[2];
			} else {
				int l = ambient + (lx * fnx[i] + ly * fny[i] + lz * fnz[i]) / (k / 2 + k);
				c1[i] = adjust(hsl, l); c2[i] = c1[i]; c3[i] = -1;
			}
		}
		return new Mesh(m.x, m.y, m.z, m.a, m.b, m.c, m.colors, c1, c2, c3, m.transparency, m.textures, m.types);
	}

	private static int adjust(int hsl, int lightness) {
		lightness = lightness * (hsl & 127) >> 7;
		if (lightness < 2) lightness = 2;
		else if (lightness > 126) lightness = 126;
		return (hsl & 0xff80) + lightness;
	}

	// ------------------------------------------------------------------ palette

	private static final int[][] PALETTES = new int[4][];

	/** The game's 16-bit HSL palette (Rasterizer3D) at a brightness exponent. Cached for the four game settings. */
	static int[] palette(double brightness) {
		int slot = (int) Math.round((brightness - 0.6) * 10);
		boolean cacheable = slot >= 0 && slot < 4 && Math.abs(brightness - (0.6 + slot / 10.0)) < 1e-9;
		if (cacheable) synchronized (PALETTES) { if (PALETTES[slot] != null) return PALETTES[slot]; }
		int[] p = new int[65536];
		for (int hsl = 0; hsl < 65536; hsl++) {
			double hue = (hsl >> 10 & 63) / 64.0 + 0.0078125, sat = (hsl >> 7 & 7) / 8.0 + 0.0625, lum = (hsl & 127) / 128.0;
			double r = lum, g = lum, b = lum;
			if (sat != 0) {
				double q = lum < 0.5 ? lum * (1 + sat) : lum + sat - lum * sat, pp = 2 * lum - q;
				r = hue2rgb(pp, q, hue + 1 / 3.0);
				g = hue2rgb(pp, q, hue);
				b = hue2rgb(pp, q, hue - 1 / 3.0);
			}
			int ri = (int) (Math.pow(r, brightness) * 256), gi = (int) (Math.pow(g, brightness) * 256), bi = (int) (Math.pow(b, brightness) * 256);
			p[hsl] = 0xff000000 | Math.min(255, ri) << 16 | Math.min(255, gi) << 8 | Math.min(255, bi);
		}
		if (cacheable) synchronized (PALETTES) { PALETTES[slot] = p; }
		return p;
	}

	/** One HSL colour through the palette, for UI tints that must match the scene. */
	public static int rgb(int hsl, double brightness) { return palette(brightness)[hsl & 0xffff]; }

	private static double hue2rgb(double p, double q, double h) {
		if (h < 0) h += 1;
		if (h > 1) h -= 1;
		if (6 * h < 1) return p + (q - p) * 6 * h;
		if (2 * h < 1) return q;
		if (3 * h < 2) return p + (q - p) * (2 / 3.0 - h) * 6;
		return p;
	}

	static boolean[] mainBody(int vertices, int[] a, int[] b, int[] c) {
		int[] nodes = new int[vertices];
		for (int i = 0; i < vertices; i++) nodes[i] = i;
		for (int i = 0; i < a.length; i++) {
			if (a[i] < 0 || b[i] < 0 || c[i] < 0 || a[i] >= vertices || b[i] >= vertices || c[i] >= vertices) continue;
			int root = root(nodes, a[i]);
			nodes[root(nodes, b[i])] = root;
			nodes[root(nodes, c[i])] = root;
		}
		int[] counts = new int[vertices];
		int largest = 0;
		for (int i = 0; i < vertices; i++) {
			int g = root(nodes, i);
			if (++counts[g] > counts[largest]) largest = g;
		}
		boolean[] out = new boolean[vertices];
		for (int i = 0; i < vertices; i++) out[i] = root(nodes, i) == largest;
		return out;
	}

	private static int root(int[] nodes, int i) {
		while (nodes[i] != i) { nodes[i] = nodes[nodes[i]]; i = nodes[i]; }
		return i;
	}
}
