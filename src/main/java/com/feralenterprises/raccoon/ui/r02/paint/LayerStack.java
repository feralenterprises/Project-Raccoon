package com.feralenterprises.raccoon.ui.r02.paint;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.MultipleGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.TexturePaint;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * An immutable CSS background: optional colour plus layers (top first in CSS, painted bottom-up). Parsed once from the
 * approved data ({@code bgImage}/{@code bgSize}/{@code bgPos}/{@code bgRepeat}); painting allocates only paints.
 * Supports linear and radial gradients (sized, positioned, repeated like images: the bronze corner brackets are eight
 * such layers) and {@code asset:<name>} textures tiled at their CSS size or fitted with cover/contain.
 */
public final class LayerStack {
	/** Resolves {@code asset:<name>} to a decoded image; null draws nothing (art pending or unavailable). */
	public interface Images extends Function<String, BufferedImage> { }

	public static final LayerStack EMPTY = new LayerStack(null, Collections.<Layer>emptyList());

	private final Color color;
	private final List<Layer> layers; // bottom first

	private LayerStack(Color color, List<Layer> bottomFirst) {
		this.color = color;
		this.layers = Collections.unmodifiableList(bottomFirst);
	}

	public static LayerStack parse(String bgImage, String bgSize, String bgPos, String bgRepeat, String bgColor) {
		Color c = bgColor == null ? null : Css.color(bgColor);
		if (c != null && c.getAlpha() == 0) c = null;
		if (bgImage == null || bgImage.trim().isEmpty() || bgImage.equals("none")) return new LayerStack(c, Collections.<Layer>emptyList());
		List<String> imgs = Css.split(bgImage, ',');
		List<String> sizes = Css.split(bgSize == null ? "auto" : bgSize, ',');
		List<String> poss = Css.split(bgPos == null ? "0% 0%" : bgPos, ',');
		List<String> reps = Css.split(bgRepeat == null ? "repeat" : bgRepeat, ',');
		List<Layer> out = new ArrayList<>();
		for (int i = imgs.size() - 1; i >= 0; i--) {
			Geometry geo = new Geometry(pick(sizes, i), pick(poss, i), pick(reps, i));
			String L = imgs.get(i);
			if (L.startsWith("linear-gradient")) out.add(new Linear(L, geo));
			else if (L.startsWith("radial-gradient")) out.add(new Radial(L, geo));
			else if (L.startsWith("asset:")) out.add(new Texture(L.substring(6).trim(), geo));
			else if (!L.equals("none")) throw new IllegalArgumentException("unsupported background layer " + L);
		}
		return new LayerStack(c, out);
	}

	/** Convenience for a single shorthand list with default geometry. */
	public static LayerStack parse(String bgImage) { return parse(bgImage, null, null, null, null); }

	private static String pick(List<String> l, int i) { return l.get(Math.min(i, l.size() - 1)); }

	public boolean isEmpty() { return color == null && layers.isEmpty(); }
	public int layerCount() { return layers.size(); }

	/** Asset names this stack draws, for preloading. */
	public List<String> assets() {
		List<String> a = new ArrayList<>();
		for (Layer l : layers) if (l instanceof Texture) a.add(((Texture) l).name);
		return a;
	}

	/** Paints inside {@code clip} (the box shape), positioned against {@code box}. */
	public void paint(Graphics2D g, Shape clip, Rectangle2D box, Function<String, BufferedImage> images) {
		if (isEmpty()) return;
		Shape old = g.getClip();
		g.clip(clip);
		if (color != null) { g.setColor(color); g.fill(clip); }
		for (Layer l : layers) l.paint(g, box, images);
		g.setClip(old);
	}

	public void paint(Graphics2D g, Rectangle2D box, Function<String, BufferedImage> images) { paint(g, box, box, images); }

	// ------------------------------------------------------------------ layers

	static final class Geometry {
		final String size, pos, repeat;

		Geometry(String size, String pos, String repeat) {
			this.size = size.trim();
			this.pos = pos.trim();
			this.repeat = repeat.trim();
		}

		boolean noRepeat() { return repeat.startsWith("no-repeat"); }

		/** Layer rectangle for an intrinsic size (iw x ih; gradients pass the box size). */
		Rectangle2D rect(Rectangle2D box, double iw, double ih) {
			double w = iw, h = ih;
			if (size.equals("cover") || size.equals("contain")) {
				double s = size.equals("cover") ? Math.max(box.getWidth() / iw, box.getHeight() / ih) : Math.min(box.getWidth() / iw, box.getHeight() / ih);
				w = iw * s; h = ih * s;
			} else if (!size.equals("auto")) {
				List<String> p = Css.words(size);
				boolean wa = p.get(0).equals("auto"), ha = p.size() < 2 || p.get(1).equals("auto");
				if (!wa) w = Css.length(p.get(0), (float) box.getWidth());
				if (!ha) h = Css.length(p.get(1), (float) box.getHeight());
				if (wa && !ha) w = iw * h / ih;
				if (ha && !wa) h = ih * w / iw;
			}
			List<String> pp = Css.words(pos);
			double x = box.getX() + Css.position(pp.get(0), box.getWidth(), w);
			double y = box.getY() + Css.position(pp.size() > 1 ? pp.get(1) : "50%", box.getHeight(), h);
			return new Rectangle2D.Double(x, y, w, h);
		}
	}

	abstract static class Layer {
		final Geometry geo;

		Layer(Geometry geo) { this.geo = geo; }

		abstract void paint(Graphics2D g, Rectangle2D box, Function<String, BufferedImage> images);
	}

	/** One colour stop; position null means distribute evenly (CSS). */
	static final class Stop {
		final Color color;
		final String at;

		Stop(Color color, String at) {
			this.color = color;
			this.at = at;
		}
	}

	static List<Stop> stops(List<String> parts, int from) {
		List<Stop> out = new ArrayList<>();
		for (int k = from; k < parts.size(); k++) {
			Color c = null;
			List<String> at = new ArrayList<>();
			for (String t : Css.words(parts.get(k))) { if (Css.isColor(t)) c = Css.color(t); else at.add(t); }
			Objects.requireNonNull(c, "gradient stop without colour: " + parts.get(k));
			if (at.isEmpty()) out.add(new Stop(c, null));
			for (String a : at) out.add(new Stop(c, a)); // double-position stops become two
		}
		return out;
	}

	/** Strictly increasing fractions for Java's gradient paints, with CSS fix-up rules. */
	static float[] fractions(List<Stop> stops, float length) {
		int n = stops.size();
		float[] f = new float[n];
		boolean[] set = new boolean[n];
		for (int i = 0; i < n; i++) if (stops.get(i).at != null) { f[i] = Css.length(stops.get(i).at, length) / Math.max(length, 1e-3f); set[i] = true; }
		if (!set[0]) { f[0] = 0; set[0] = true; }
		if (!set[n - 1]) { f[n - 1] = 1; set[n - 1] = true; }
		for (int i = 1; i < n - 1; i++) if (!set[i]) {
			int j = i; while (!set[j]) j++;
			for (int m = i; m < j; m++) { f[m] = f[i - 1] + (f[j] - f[i - 1]) * (m - i + 1) / (j - i + 1); set[m] = true; }
		}
		float prev = 0;
		for (int i = 0; i < n; i++) { f[i] = Math.max(0, Math.min(1, Math.max(f[i], prev))); prev = f[i]; }
		for (int i = 1; i < n; i++) if (f[i] <= f[i - 1]) f[i] = Math.min(1f, f[i - 1] + 1e-5f);
		for (int i = n - 1; i > 0; i--) if (f[i] <= f[i - 1]) f[i - 1] = f[i] - 1e-5f;
		return f;
	}

	/**
	 * CSS interpolates gradients in premultiplied space, so a fade to {@code transparent} keeps the neighbour's hue;
	 * Java interpolates straight colour and would fade through black. Transparent stops therefore take the RGB of the
	 * nearest visible stop (exactly equivalent for the two-stop fades the design uses).
	 */
	static Color[] colors(List<Stop> stops) {
		Color[] c = new Color[stops.size()];
		for (int i = 0; i < c.length; i++) c[i] = stops.get(i).color;
		for (int i = 0; i < c.length; i++) {
			if (c[i].getAlpha() != 0) continue;
			Color n = null;
			for (int d = 1; d < c.length && n == null; d++) {
				if (i - d >= 0 && stops.get(i - d).color.getAlpha() > 0) n = stops.get(i - d).color;
				else if (i + d < c.length && stops.get(i + d).color.getAlpha() > 0) n = stops.get(i + d).color;
			}
			if (n != null) c[i] = com.feralenterprises.raccoon.ui.r02.skin.Ink.withAlpha(n, 0);
		}
		return c;
	}

	/** Gradient layers obey size/position/repeat like images. */
	abstract static class Gradient extends Layer {
		Gradient(Geometry geo) { super(geo); }

		@Override
		final void paint(Graphics2D g, Rectangle2D box, Function<String, BufferedImage> images) {
			Rectangle2D t = geo.rect(box, box.getWidth(), box.getHeight());
			boolean once = geo.noRepeat() || (Math.abs(t.getWidth() - box.getWidth()) < 0.5 && Math.abs(t.getHeight() - box.getHeight()) < 0.5);
			if (once) { fill(g, t); return; }
			if (t.getWidth() < 1 || t.getHeight() < 1) return;
			double x0 = t.getX() - Math.ceil((t.getX() - box.getX()) / t.getWidth()) * t.getWidth();
			double y0 = t.getY() - Math.ceil((t.getY() - box.getY()) / t.getHeight()) * t.getHeight();
			for (double y = y0; y < box.getMaxY(); y += t.getHeight())
				for (double x = x0; x < box.getMaxX(); x += t.getWidth()) fill(g, new Rectangle2D.Double(x, y, t.getWidth(), t.getHeight()));
		}

		abstract void fill(Graphics2D g, Rectangle2D r);
	}

	static final class Linear extends Gradient {
		final double angle;
		final List<Stop> stops;

		Linear(String css, Geometry geo) {
			super(geo);
			List<String> p = Css.split(css.substring(css.indexOf('(') + 1, css.lastIndexOf(')')), ',');
			double a = 180;
			int from = 0;
			String h = p.get(0);
			if (h.endsWith("deg")) { a = Double.parseDouble(h.substring(0, h.length() - 3)); from = 1; }
			else if (h.startsWith("to ")) { a = h.contains("right") ? 90 : h.contains("left") ? 270 : h.contains("top") ? 0 : 180; from = 1; }
			angle = a;
			stops = stops(p, from);
		}

		@Override
		void fill(Graphics2D g, Rectangle2D r) {
			double th = Math.toRadians(angle), dx = Math.sin(th), dy = -Math.cos(th);
			double len = Math.abs(r.getWidth() * dx) + Math.abs(r.getHeight() * dy);
			if (stops.size() == 1 || len < 1e-3) { g.setColor(stops.get(0).color); g.fill(r); return; }
			double cx = r.getCenterX(), cy = r.getCenterY();
			g.setPaint(new LinearGradientPaint(new Point2D.Double(cx - dx * len / 2, cy - dy * len / 2), new Point2D.Double(cx + dx * len / 2, cy + dy * len / 2),
				fractions(stops, (float) len), colors(stops), MultipleGradientPaint.CycleMethod.NO_CYCLE));
			g.fill(r);
		}
	}

	static final class Radial extends Gradient {
		final String atX, atY, rx, ry;
		final boolean circle;
		final List<Stop> stops;

		Radial(String css, Geometry geo) {
			super(geo);
			List<String> p = Css.split(css.substring(css.indexOf('(') + 1, css.lastIndexOf(')')), ',');
			String h = p.get(0);
			boolean header = h.startsWith("at ") || h.contains(" at ") || h.startsWith("circle") || h.startsWith("ellipse") || h.matches("^[-0-9.]+(%|px) .*");
			String shape = "", at = null;
			if (header) {
				int k = h.indexOf("at ");
				shape = k >= 0 ? h.substring(0, k).trim() : h;
				at = k >= 0 ? h.substring(k + 3).trim() : null;
			}
			circle = shape.startsWith("circle");
			String[] sz = shape.replace("circle", "").replace("ellipse", "").trim().split("\\s+");
			rx = sz.length >= 1 && !sz[0].isEmpty() ? sz[0] : null;
			ry = sz.length >= 2 ? sz[1] : rx != null && circle ? rx : null;
			List<String> a = at == null ? null : Css.words(at);
			atX = a == null ? "50%" : a.get(0);
			atY = a == null || a.size() < 2 ? "50%" : a.get(1);
			stops = stops(p, header ? 1 : 0);
		}

		@Override
		void fill(Graphics2D g, Rectangle2D r) {
			double cx = r.getX() + Css.length(atX, (float) r.getWidth()), cy = r.getY() + Css.length(atY, (float) r.getHeight());
			double x, y;
			if (rx != null && ry != null) { x = Css.length(rx, (float) r.getWidth()); y = Css.length(ry, (float) r.getHeight()); }
			else { // farthest-corner
				double fx = Math.max(cx - r.getX(), r.getMaxX() - cx), fy = Math.max(cy - r.getY(), r.getMaxY() - cy);
				if (circle) x = y = Math.hypot(fx, fy); else { x = fx * Math.sqrt(2); y = fy * Math.sqrt(2); }
			}
			if (stops.size() == 1) { g.setColor(stops.get(0).color); g.fill(r); return; }
			x = Math.max(x, 1e-3); y = Math.max(y, 1e-3);
			AffineTransform t = AffineTransform.getTranslateInstance(cx, cy);
			t.scale(1, y / x);
			t.translate(-cx, -cy);
			g.setPaint(new RadialGradientPaint(new Point2D.Double(cx, cy), (float) x, new Point2D.Double(cx, cy), fractions(stops, (float) x), colors(stops),
				MultipleGradientPaint.CycleMethod.NO_CYCLE, MultipleGradientPaint.ColorSpaceType.SRGB, t));
			g.fill(r);
		}
	}

	static final class Texture extends Layer {
		final String name;

		Texture(String name, Geometry geo) {
			super(geo);
			this.name = name;
		}

		@Override
		void paint(Graphics2D g, Rectangle2D box, Function<String, BufferedImage> images) {
			BufferedImage img = images == null ? null : images.apply(name);
			if (img == null) return;
			Rectangle2D t = geo.rect(box, img.getWidth(), img.getHeight());
			Object old = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			if (geo.noRepeat()) g.drawImage(img, (int) Math.round(t.getX()), (int) Math.round(t.getY()), (int) Math.round(t.getWidth()), (int) Math.round(t.getHeight()), null);
			else { g.setPaint(new TexturePaint(img, t)); g.fill(box); }
			if (old != null) g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, old);
		}
	}
}
