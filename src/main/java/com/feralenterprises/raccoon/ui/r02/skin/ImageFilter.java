package com.feralenterprises.raccoon.ui.r02.skin;

import java.awt.image.BufferedImage;
import java.util.Map;
import java.util.Set;

/**
 * A skin's declarative image treatment (CSS-filter-like; data only). Applied once per source image and cached by the
 * runtime. Order: hue-rotate, saturate, brightness, contrast, tint, opacity.
 *
 * <pre>{ "hueRotate": -20, "saturate": 0.5, "brightness": 0.55, "contrast": 1.1, "tint": "#ff6a1a", "tintAmount": 0.15 }</pre>
 */
public final class ImageFilter {
	public static final ImageFilter NONE = new ImageFilter(0, 1, 1, 1, -1, 0, 1);
	private static final Set<String> KEYS = Set.of("hueRotate", "saturate", "brightness", "contrast", "tint", "tintAmount", "opacity", "note");

	final float hueRotate, saturate, brightness, contrast, tintAmount, opacity;
	final int tint;

	private ImageFilter(float hueRotate, float saturate, float brightness, float contrast, int tint, float tintAmount, float opacity) {
		this.hueRotate = hueRotate; this.saturate = saturate; this.brightness = brightness; this.contrast = contrast;
		this.tint = tint; this.tintAmount = tintAmount; this.opacity = opacity;
	}

	static ImageFilter parse(Object json, String where) {
		if (json == null) return NONE;
		Map<String, Object> o = SkinJson.obj(json, where);
		SkinJson.only(o, KEYS, where);
		float hr = o.get("hueRotate") == null ? 0 : SkinJson.num(o.get("hueRotate"), -360, 360, where + ".hueRotate");
		float sa = o.get("saturate") == null ? 1 : SkinJson.num(o.get("saturate"), 0, 4, where + ".saturate");
		float br = o.get("brightness") == null ? 1 : SkinJson.num(o.get("brightness"), 0, 4, where + ".brightness");
		float co = o.get("contrast") == null ? 1 : SkinJson.num(o.get("contrast"), 0, 4, where + ".contrast");
		int ti = o.get("tint") == null ? -1 : ColorTransform.rgb(SkinJson.str(o.get("tint"), where + ".tint"), where + ".tint");
		float ta = o.get("tintAmount") == null ? (ti < 0 ? 0 : 0.5f) : SkinJson.num(o.get("tintAmount"), 0, 1, where + ".tintAmount");
		float op = o.get("opacity") == null ? 1 : SkinJson.num(o.get("opacity"), 0, 1, where + ".opacity");
		return new ImageFilter(hr, sa, br, co, ti, ta, op);
	}

	public boolean none() { return hueRotate == 0 && saturate == 1 && brightness == 1 && contrast == 1 && (tint < 0 || tintAmount == 0) && opacity == 1; }

	/** A filtered copy (the source is never modified). */
	public BufferedImage apply(BufferedImage src) {
		if (none() || src == null) return src;
		int w = src.getWidth(), h = src.getHeight();
		int[] px = src.getRGB(0, 0, w, h, null, 0, w);
		double rad = Math.toRadians(hueRotate), cos = Math.cos(rad), sin = Math.sin(rad);
		// CSS hue-rotate matrix
		double[] m = {
			0.213 + cos * 0.787 - sin * 0.213, 0.715 - cos * 0.715 - sin * 0.715, 0.072 - cos * 0.072 + sin * 0.928,
			0.213 - cos * 0.213 + sin * 0.143, 0.715 + cos * 0.285 + sin * 0.140, 0.072 - cos * 0.072 - sin * 0.283,
			0.213 - cos * 0.213 - sin * 0.787, 0.715 - cos * 0.715 + sin * 0.715, 0.072 + cos * 0.928 + sin * 0.072};
		float tr = ((tint >> 16) & 255), tg = ((tint >> 8) & 255), tb = (tint & 255);
		for (int i = 0; i < px.length; i++) {
			int p = px[i], a = p >>> 24;
			if (a == 0) continue;
			double r = (p >> 16) & 255, g = (p >> 8) & 255, b = p & 255;
			if (hueRotate != 0) { double nr = m[0] * r + m[1] * g + m[2] * b, ng = m[3] * r + m[4] * g + m[5] * b, nb = m[6] * r + m[7] * g + m[8] * b; r = nr; g = ng; b = nb; }
			if (saturate != 1) { double y = 0.2126 * r + 0.7152 * g + 0.0722 * b; r = y + (r - y) * saturate; g = y + (g - y) * saturate; b = y + (b - y) * saturate; }
			if (brightness != 1) { r *= brightness; g *= brightness; b *= brightness; }
			if (contrast != 1) { r = (r - 127.5) * contrast + 127.5; g = (g - 127.5) * contrast + 127.5; b = (b - 127.5) * contrast + 127.5; }
			if (tint >= 0 && tintAmount > 0) { r += (tr - r) * tintAmount; g += (tg - g) * tintAmount; b += (tb - b) * tintAmount; }
			if (opacity != 1) a = Math.round(a * opacity);
			px[i] = (a << 24) | (c(r) << 16) | (c(g) << 8) | c(b);
		}
		BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		out.setRGB(0, 0, w, h, px, 0, w);
		return out;
	}

	private static int c(double v) { return (int) Math.max(0, Math.min(255, Math.round(v))); }
}
