package com.feralenterprises.raccoon.ui.waystation;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;

/**
 * One manifest piece, pre-cut at load time into independent images: the whole piece and, when it declares
 * insets, its nine regions (corners, one repeat period of each edge, one period of face). Painters only ever draw
 * these separate images at integer positions, so a fractional device transform cannot sample a neighbouring piece.
 * All geometry is read from the manifest.
 */
public final class Piece {
	public final String id;
	public final Rectangle rect;
	/** top, left, bottom, right; zero when the piece is not sliced. */
	public final int top, left, bottom, right;
	public final int period;
	public final String repeat;
	public final JsonObject json;
	public final BufferedImage whole;
	/** [row][col] for rows top/middle/bottom and cols left/middle/right; middle cells hold one period. */
	public final BufferedImage[][] cells = new BufferedImage[3][3];

	private Piece(JsonObject j, BufferedImage src) {
		this.json = j;
		this.id = j.get("id").getAsString();
		JsonArray r = j.getAsJsonArray("rect");
		this.rect = new Rectangle(r.get(0).getAsInt(), r.get(1).getAsInt(), r.get(2).getAsInt(), r.get(3).getAsInt());
		JsonArray in = j.has("insets") ? j.getAsJsonArray("insets") : null;
		this.top = in == null ? 0 : in.get(0).getAsInt();
		this.left = in == null ? 0 : in.get(1).getAsInt();
		this.bottom = in == null ? 0 : in.get(2).getAsInt();
		this.right = in == null ? 0 : in.get(3).getAsInt();
		int innerW = rect.width - left - right, innerH = rect.height - top - bottom;
		this.period = j.has("edgePeriod") ? j.get("edgePeriod").getAsInt() : Math.max(1, innerW);
		this.repeat = j.has("repeat") ? j.get("repeat").getAsString() : "none";
		this.whole = MaterialKit.compatible(src, rect.x, rect.y, rect.width, rect.height);
		if (in != null) {
			int[] xs = {0, left, rect.width - right};
			boolean rx = repeat.equals("x") || repeat.equals("xy") || repeat.startsWith("edges");
			boolean ry = repeat.equals("y") || repeat.equals("xy") || repeat.startsWith("edges");
			int[] ws = {left, rx ? Math.min(period, innerW) : innerW, right};
			int[] ys = {0, top, rect.height - bottom};
			int[] hs = {top, ry ? Math.min(period, innerH) : innerH, bottom};
			for (int row = 0; row < 3; row++) for (int col = 0; col < 3; col++) {
				if (ws[col] > 0 && hs[row] > 0)
					cells[row][col] = MaterialKit.compatible(src, rect.x + xs[col], rect.y + ys[row], ws[col], hs[row]);
			}
		}
	}

	static Piece from(JsonObject j, BufferedImage src) { return new Piece(j, src); }

	public boolean sliced() { return top + left + bottom + right > 0; }

	public int[] intArray(String key) {
		JsonArray a = json.getAsJsonArray(key);
		int[] out = new int[a.size()];
		for (int i = 0; i < out.length; i++) out[i] = (int) Math.round(a.get(i).getAsDouble());
		return out;
	}

	public double[] doubleArray(String key) {
		JsonArray a = json.getAsJsonArray(key);
		double[] out = new double[a.size()];
		for (int i = 0; i < out.length; i++) out[i] = a.get(i).getAsDouble();
		return out;
	}

	long decodedBytes() {
		long n = 4L * whole.getWidth() * whole.getHeight();
		for (BufferedImage[] row : cells) for (BufferedImage c : row) if (c != null) n += 4L * c.getWidth() * c.getHeight();
		return n;
	}
}
