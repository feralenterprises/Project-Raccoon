package com.feralenterprises.raccoon.playtest.r02.panel.activity.living;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Arrays;

/** Orthographic, flat-shaded cache mesh. Generates one transparent tile off the EDT. */
public final class CachePortrait {
	public static final int MODEL = 14408;
	public static final int IDLE = 5070;
	public static final int HITPOINTS = 203;
	public static final int WATER = 470;
	public static final int PILLAR = 5013;
	public static final int SIZE = 196;

	private CachePortrait() { }

	/** Arrays must be detached from the client and may be read by the worker. */
	public static BufferedImage render(float[] x, float[] y, float[] z,
			int[] a, int[] b, int[] c, short[] colors, byte[] transparency, short[] textures) {
		return render(x, y, z, a, b, c, colors, transparency, textures, 232, 17, true);
	}

	static BufferedImage render(float[] x, float[] y, float[] z, int[] a, int[] b, int[] c, short[] colors,
			byte[] transparency, short[] textures, double azimuth, double elevation) {
		return render(x, y, z, a, b, c, colors, transparency, textures, azimuth, elevation, false);
	}

	public static BufferedImage scenery(float[] x, float[] y, float[] z, int[] a, int[] b, int[] c, short[] colors,
			byte[] transparency, short[] textures) {
		return render(x, y, z, a, b, c, colors, transparency, textures, 26, 12, false);
	}

	private static BufferedImage render(float[] x, float[] y, float[] z, int[] a, int[] b, int[] c, short[] colors,
			byte[] transparency, short[] textures, double azimuth, double elevation, boolean portrait) {
		if (x.length == 0) return null;
		// Frame the head and raised body. The disconnected tail segment stays below the scenic crop.
		boolean[] visible = portrait ? mainBody(x.length, a, b, c) : null;
		double[] sx = new double[x.length], sy = new double[x.length], depth = new double[x.length];
		double yaw = Math.toRadians(azimuth), pitch = Math.toRadians(elevation);
		double minX = Double.POSITIVE_INFINITY, minY = minX, maxX = -minX, maxY = -minX;
		for (int i = 0; i < x.length; i++) {
			double rotatedZ = -x[i] * Math.sin(yaw) + z[i] * Math.cos(yaw);
			sx[i] = x[i] * Math.cos(yaw) + z[i] * Math.sin(yaw);
			sy[i] = y[i] * Math.cos(pitch) + rotatedZ * Math.sin(pitch);
			depth[i] = rotatedZ * Math.cos(pitch) - y[i] * Math.sin(pitch);
			if (visible != null && !visible[i]) continue;
			minX = Math.min(minX, sx[i]); maxX = Math.max(maxX, sx[i]);
			minY = Math.min(minY, sy[i]); maxY = Math.max(maxY, sy[i]);
		}
		BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
		if (maxX <= minX || maxY <= minY) return null;
		double scale = (SIZE - 8) / Math.max(maxX - minX, maxY - minY);
		for (int i = 0; i < x.length; i++) {
			sx[i] = (sx[i] - (minX + maxX) / 2) * scale + SIZE / 2.0;
			sy[i] = (sy[i] - (minY + maxY) / 2) * scale + SIZE / 2.0;
		}

		int[] pixels = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
		double[] zBuffer = new double[pixels.length];
		Arrays.fill(zBuffer, Double.NEGATIVE_INFINITY);
		for (int i = 0; i < a.length; i++) {
			// This study only supports the chosen untextured, opaque actor mesh.
			if ((transparency != null && transparency[i] != 0) || (textures != null && textures[i] != -1)) continue;
			int u = a[i], v = b[i], w = c[i];
			if (visible != null && !visible[u]) continue;
			double dx = sx[v] - sx[u], dy = sy[v] - sy[u], dz = (depth[v] - depth[u]) * scale;
			double ex = sx[w] - sx[u], ey = sy[w] - sy[u], ez = (depth[w] - depth[u]) * scale;
			double area = dx * ey - dy * ex;
			if (Math.abs(area) < .00001) continue;
			double nx = dy * ez - dz * ey, ny = dz * ex - dx * ez;
			double light = Math.abs((nx * -.42 + ny * -.52 + area * .73) / Math.sqrt(nx * nx + ny * ny + area * area));
			int color = colors[i] & 65535;
			int rgb = packedColor(color, portrait ? .66 + .48 * light : .66 + .44 * light);
			if (portrait) {
				int red = (rgb >>> 16) & 255, green = (rgb >>> 8) & 255, blue = rgb & 255;
				int soften = (red + green + blue) / 3;
				rgb = 0xff000000 | (red * 4 + soften) / 5 << 16 | (green * 4 + soften) / 5 << 8 | (blue * 3 + soften * 2) / 5;
			}
			int lowX = Math.max(0, (int) Math.floor(Math.min(sx[u], Math.min(sx[v], sx[w]))));
			int highX = Math.min(SIZE - 1, (int) Math.ceil(Math.max(sx[u], Math.max(sx[v], sx[w]))));
			int lowY = Math.max(0, (int) Math.floor(Math.min(sy[u], Math.min(sy[v], sy[w]))));
			int highY = Math.min(SIZE - 1, (int) Math.ceil(Math.max(sy[u], Math.max(sy[v], sy[w]))));
			for (int py = lowY; py <= highY; py++) {
				for (int px = lowX; px <= highX; px++) {
					double tx = px + .5 - sx[u], ty = py + .5 - sy[u];
					double p = (tx * ey - ty * ex) / area, q = (dx * ty - dy * tx) / area;
					if (p < 0 || q < 0 || p + q > 1) continue;
					double near = depth[u] + p * (depth[v] - depth[u]) + q * (depth[w] - depth[u]);
					int offset = py * SIZE + px;
					if (near <= zBuffer[offset]) continue;
					zBuffer[offset] = near;
					pixels[offset] = rgb;
				}
			}
		}
		int left = SIZE, right = 0, top = SIZE, bottom = 0;
		for (int py = 0; py < SIZE; py++) {
			for (int px = 0; px < SIZE; px++) {
				if (pixels[py * SIZE + px] == 0) continue;
				left = Math.min(left, px); right = Math.max(right, px);
				top = Math.min(top, py); bottom = Math.max(bottom, py);
			}
		}
		return left >= right || top >= bottom ? null : image.getSubimage(left, top, right - left + 1, bottom - top + 1);
	}

	private static boolean[] mainBody(int vertices, int[] a, int[] b, int[] c) {
		int[] nodes = new int[vertices];
		for (int i = 0; i < nodes.length; i++) nodes[i] = i;
		for (int i = 0; i < a.length; i++) {
			int root = root(nodes, a[i]);
			nodes[root(nodes, b[i])] = root;
			nodes[root(nodes, c[i])] = root;
		}
		int[] counts = new int[vertices];
		int largest = 0;
		for (int i = 0; i < nodes.length; i++) {
			int group = root(nodes, i);
			if (++counts[group] > counts[largest]) largest = group;
		}
		boolean[] result = new boolean[vertices];
		for (int i = 0; i < nodes.length; i++) result[i] = root(nodes, i) == largest;
		return result;
	}

	private static int root(int[] nodes, int i) {
		while (nodes[i] != i) {
			nodes[i] = nodes[nodes[i]];
			i = nodes[i];
		}
		return i;
	}

	private static int packedColor(int value, double brightness) {
		double h = ((value >> 10) + .5) / 64, s = (((value >> 7) & 7) + .5) / 8;
		double l = Math.min(.94, Math.max(.045, (value & 127) / 128.0 * brightness));
		double chroma = (1 - Math.abs(2 * l - 1)) * s, m = l - chroma / 2;
		return 0xff000000 | channel(h, chroma, m, 0) << 16 | channel(h, chroma, m, 8) << 8 | channel(h, chroma, m, 4);
	}

	private static int channel(double h, double c, double m, int offset) {
		double phase = (offset + h * 12) % 12;
		double wave = Math.max(-1, Math.min(1, Math.min(phase - 3, 9 - phase)));
		return (int) Math.round(255 * (m + c * (1 - wave) / 2));
	}
}
