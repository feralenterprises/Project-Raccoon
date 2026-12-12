package com.feralenterprises.raccoon.ui.r02.paint;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

/**
 * A complete box appearance from the approved computed styles: background stack, border, box shadows, radius and
 * {@code ::before}/{@code ::after} decoration boxes, plus text colour and text shadow. Immutable and parsed once;
 * {@link #paintCached} renders the chrome once per (style, size, scale) and blits afterwards.
 */
public final class BoxStyle {
	/** A pseudo-element box: offsets from the host edges (NaN = auto) and explicit size (NaN = auto). */
	public static final class Pseudo {
		final double top, right, bottom, left, width, height;
		final BoxStyle style;
		final boolean clipToHost;
		double rotate;

		public Pseudo(double top, double right, double bottom, double left, double width, double height, BoxStyle style) {
			this(top, right, bottom, left, width, height, style, false);
		}

		/** CSS {@code transform: rotate(deg)} about the box centre (the timber head's wood runs across). */
		public Pseudo rotate(double degrees) { rotate = degrees; return this; }

		/** {@code clipToHost}: the decoration is visible only inside the host box (the host clips overflow). */
		public Pseudo(double top, double right, double bottom, double left, double width, double height, BoxStyle style, boolean clipToHost) {
			this.top = top; this.right = right; this.bottom = bottom; this.left = left; this.width = width; this.height = height; this.style = style;
			this.clipToHost = clipToHost;
		}

		void paint(Graphics2D g, Rectangle2D host, Shape hostShape, Function<String, BufferedImage> images) {
			Shape old = g.getClip();
			if (clipToHost) g.clip(hostShape);
			Rectangle2D r = rect(host);
			java.awt.geom.AffineTransform t = g.getTransform();
			if (rotate != 0) g.rotate(Math.toRadians(rotate), r.getCenterX(), r.getCenterY());
			style.paint(g, r, images);
			g.setTransform(t);
			g.setClip(old);
		}

		Rectangle2D rect(Rectangle2D host) {
			double w = !Double.isNaN(width) ? width : host.getWidth() - nz(left) - nz(right);
			double h = !Double.isNaN(height) ? height : host.getHeight() - nz(top) - nz(bottom);
			double x = !Double.isNaN(left) ? host.getX() + left : host.getMaxX() - nz(right) - w;
			double y = !Double.isNaN(top) ? host.getY() + top : host.getMaxY() - nz(bottom) - h;
			return new Rectangle2D.Double(x, y, w, h);
		}

		private static double nz(double v) { return Double.isNaN(v) ? 0 : v; }
	}

	public final LayerStack background;
	public final Border border;
	public final BoxShadow shadow;
	public final double radius;
	public final Color text;
	public final TextFx textFx;
	final List<Pseudo> before, after;
	private final String id;
	/** In-game sprite frame drawn instead of the box chrome once its sprites have loaded; null for none. */
	public final SpriteKit.Frame frame;

	private BoxStyle(String id, LayerStack background, Border border, BoxShadow shadow, double radius, Color text, TextFx textFx, List<Pseudo> before, List<Pseudo> after, SpriteKit.Frame frame) {
		this.frame = frame;
		this.id = id; this.background = background; this.border = border; this.shadow = shadow; this.radius = radius; this.text = text; this.textFx = textFx;
		this.before = Collections.unmodifiableList(before); this.after = Collections.unmodifiableList(after);
	}

	/** Builder over the layout/component computed-style strings. */
	public static Builder of(String id) { return new Builder(id); }

	public static final class Builder {
		private final String id;
		private LayerStack bg = LayerStack.EMPTY;
		private Border border = Border.NONE;
		private BoxShadow shadow = BoxShadow.NONE;
		private double radius;
		private Color text;
		private TextFx textFx = TextFx.NONE;
		private final List<Pseudo> before = new ArrayList<>(), after = new ArrayList<>();
		private SpriteKit.Frame frame;

		Builder(String id) { this.id = id; }

		/** Draw this in-game sprite frame (when loaded) instead of the box chrome. */
		public Builder sprites(SpriteKit.Frame f) { frame = f; return this; }

		public Builder background(String bgImage, String bgSize, String bgPos, String bgRepeat, String bgColor) { bg = LayerStack.parse(bgImage, bgSize, bgPos, bgRepeat, bgColor); return this; }
		public Builder background(String bgImage) { bg = LayerStack.parse(bgImage); return this; }
		public Builder color(String bgColor) { bg = LayerStack.parse(null, null, null, null, bgColor); return this; }
		public Builder border(String css) { border = Border.parse(css); return this; }
		public Builder shadow(String css) { shadow = BoxShadow.parse(css); return this; }
		public Builder radius(double r) { radius = r; return this; }
		public Builder text(String color, String textShadow) { text = Css.color(color); textFx = TextFx.parse(textShadow); return this; }
		public Builder before(Pseudo p) { before.add(p); return this; }
		public Builder after(Pseudo p) { after.add(p); return this; }
		public BoxStyle build() { return new BoxStyle(id, bg, border, shadow, radius, text, textFx, before, after, frame); }
	}

	public String id() { return id; }

	/** CSS clamps radii to half the shorter side (999 px pills). */
	public double radius(Rectangle2D r) { return Math.min(radius, Math.min(r.getWidth(), r.getHeight()) / 2); }

	public Shape shape(Rectangle2D r) {
		double rr = radius(r);
		return rr > 0 ? new RoundRectangle2D.Double(r.getX(), r.getY(), r.getWidth(), r.getHeight(), 2 * rr, 2 * rr) : r;
	}

	/** Outer shadows extend this far beyond the box; cached chrome images include the margin. */
	public int outset() { return 24; }

	/** Paints the full chrome (no text) in CSS order: outer shadow, background, ::before, inset shadow, border, ::after. */
	public void paint(Graphics2D g, Rectangle2D r, Function<String, BufferedImage> images) { paint(g, r, images, true); }

	/** As {@link #paint}, optionally without the outer shadow (painted by the parent: see {@link #paintOuterShadow}). */
	public void paint(Graphics2D g, Rectangle2D r, Function<String, BufferedImage> images, boolean outer) { paint(g, r, images, outer, true); }

	/** {@code decorations=false} leaves the pseudo-element boxes to {@link #paintDecorations} (drawn above children). */
	public void paint(Graphics2D g, Rectangle2D r, Function<String, BufferedImage> images, boolean outer, boolean decorations) {
		if (frame != null && frame.ready(images)) {
			java.awt.geom.AffineTransform t = g.getTransform();
			g.translate(r.getX(), r.getY());
			// With decorations deferred (cards), only the face goes under the content; the frame comes in paintDecorations.
			frame.paint(g, (int) Math.round(r.getWidth()), (int) Math.round(r.getHeight()), images, true, decorations);
			g.setTransform(t);
			return;
		}
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		double rad = radius(r);
		if (outer) shadow.paintOuter(g, r, rad);
		Shape s = shape(r);
		background.paint(g, s, r, images);
		if (decorations) for (Pseudo p : before) p.paint(g, r, s, images);
		shadow.paintInset(g, r, rad);
		border.paint(g, r, rad);
		if (decorations) for (Pseudo p : after) p.paint(g, r, s, images);
	}

	/** Only the ::before / ::after boxes (the card's brackets and rule sit above its content in the master). */
	public void paintDecorations(Graphics2D g, Rectangle2D r, Function<String, BufferedImage> images) {
		if (frame != null && frame.ready(images)) { // the game frame, drawn over the card's content like a window frame
			java.awt.geom.AffineTransform t = g.getTransform();
			g.translate(r.getX(), r.getY());
			frame.paint(g, (int) Math.round(r.getWidth()), (int) Math.round(r.getHeight()), images, false, true);
			g.setTransform(t);
			return;
		}
		Shape s = shape(r);
		for (Pseudo p : before) p.paint(g, r, s, images);
		for (Pseudo p : after) p.paint(g, r, s, images);
	}

	/**
	 * Paints from {@link PaintCache#SHARED}. {@code ready} must change when any art this style draws becomes available,
	 * so a placeholder render is replaced as soon as textures decode.
	 */
	public void paintCached(Graphics2D g, int w, int h, boolean ready, Function<String, BufferedImage> images) { paintCached(g, w, h, ready, images, true); }

	/**
	 * {@code outer=false} leaves the outer shadow to the parent container, because Swing clips a component's painting
	 * to its bounds and the approved shadows fall into the 7 px page gutters and 6 px gaps.
	 */
	public void paintCached(Graphics2D g, int w, int h, boolean ready, Function<String, BufferedImage> images, boolean outer) {
		int s = BoxShadow.deviceScale(g), o = outer ? outset() : 0;
		boolean framed = frame != null && frame.ready(images);
		BufferedImage img = PaintCache.SHARED.get(Arrays.<Object>asList("box", id, w, h, s, ready, outer, framed), () -> {
			BufferedImage b = new BufferedImage((w + 2 * o) * s, (h + 2 * o) * s, BufferedImage.TYPE_INT_ARGB_PRE);
			Graphics2D bg = b.createGraphics();
			bg.scale(s, s);
			paint(bg, new Rectangle2D.Double(o, o, w, h), images, outer);
			bg.dispose();
			return b;
		});
		g.drawImage(img, -o, -o, w + 2 * o, h + 2 * o, null);
	}

	/** Only the outer shadow, at {@code (x, y, w, h)} in the caller's coordinates (cached masks). */
	public void paintOuterShadow(Graphics2D g, double x, double y, double w, double h) {
		Object aa = g.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		Rectangle2D r = new Rectangle2D.Double(x, y, w, h);
		shadow.paintOuter(g, r, radius(r));
		if (aa != null) g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, aa);
	}

	/** Every texture asset this style (and its pseudo-elements) draws. */
	public List<String> assets() {
		List<String> a = new ArrayList<>(background.assets());
		if (frame != null) a.addAll(frame.sprites());
		for (Pseudo p : before) a.addAll(p.style.assets());
		for (Pseudo p : after) a.addAll(p.style.assets());
		return a;
	}
}
