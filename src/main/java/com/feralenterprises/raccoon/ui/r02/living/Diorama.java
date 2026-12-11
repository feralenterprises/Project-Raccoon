package com.feralenterprises.raccoon.ui.r02.living;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.Rectangle;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.IntFunction;

/**
 * A Living Gielinor place built from genuine game assets: scenery and creature meshes from the installed cache, posed
 * and lit as the game lights them, set into one camera at one world scale over the game's own water and ground
 * textures, with atmospheric fog by depth. The sky and light are the only painted layers. Composed once per size off the
 * EDT; the water, gaps between information plaques and the margins carry the place down the whole page.
 *
 * <p>Everything game-derived is read at runtime from the player's own client and never bundled. When an asset is not
 * available the composition still completes from what is there (and {@link Landscape} supplies a painted fallback).
 */
public final class Diorama {
	/** Where a prop stands. */
	public enum Layer { FAR, MID, NEAR, FORE }

	/** One placed game object or creature. */
	public static final class Prop {
		public final int model, animation, frame;
		public final short[] find, replace;
		public final double azimuth;
		/** Horizontal anchor (fraction of width; negative or above 1 to crop at an edge) and ground line in logical px. */
		public final float x, ground;
		/** Logical pixels per model unit (128 units are one game tile). */
		public final double scale;
		/** Atmospheric fog 0..1 towards the scene's fog colour. */
		public final float fog;
		public final Layer layer;
		/** Sunk into the water: clipped at the ground line, with a faint reflection below it. */
		public final boolean inWater;
		/** For FORE props: where the ground line sits relative to the first plaque's top (added to it). */
		public final boolean anchoredToLedger;

		public Prop(int model, int animation, int frame, short[] find, short[] replace, double azimuth, float x, float ground, double scale,
				float fog, Layer layer, boolean inWater, boolean anchoredToLedger) {
			this.model = model; this.animation = animation; this.frame = frame; this.find = find; this.replace = replace; this.azimuth = azimuth;
			this.x = x; this.ground = ground; this.scale = scale; this.fog = fog; this.layer = layer; this.inWater = inWater; this.anchoredToLedger = anchoredToLedger;
		}

		public static Prop of(int model, double azimuth, float x, float ground, double scale, float fog, Layer layer) {
			return new Prop(model, -1, 0, null, null, azimuth, x, ground, scale, fog, layer, false, false);
		}

		public Prop recolor(short[] f, short[] r) { return new Prop(model, animation, frame, f, r, azimuth, x, ground, scale, fog, layer, inWater, anchoredToLedger); }
		public Prop sunk() { return new Prop(model, animation, frame, find, replace, azimuth, x, ground, scale, fog, layer, true, anchoredToLedger); }
		public Prop onLedger() { return new Prop(model, animation, frame, find, replace, azimuth, x, ground, scale, fog, layer, inWater, true); }

		public String meshKey() { return model + "/" + animation + "/" + frame; }
	}

	/** A place: light, fog, textures and props. */
	public static final class Scene {
		public final String name;
		public final Color skyTop, skyLow, fog, waterDeep, waterLit, moon;
		public final int waterSprite, bankSprite;
		public final double elevation;
		public final List<Prop> props;
		/** Props repeated down the page margins and plaque gaps (lilies, bubbles, reeds), chosen in turn. */
		public final List<Prop> margin;
		/** Props in the open water below the information; ground is relative to where the information ends. */
		public final List<Prop> openWater;

		public Scene(String name, Color skyTop, Color skyLow, Color fog, Color waterDeep, Color waterLit, Color moon, int waterSprite, int bankSprite,
				double elevation, List<Prop> props, List<Prop> margin) {
			this(name, skyTop, skyLow, fog, waterDeep, waterLit, moon, waterSprite, bankSprite, elevation, props, margin, List.of());
		}

		public Scene(String name, Color skyTop, Color skyLow, Color fog, Color waterDeep, Color waterLit, Color moon, int waterSprite, int bankSprite,
				double elevation, List<Prop> props, List<Prop> margin, List<Prop> openWater) {
			this.openWater = List.copyOf(openWater);
			this.name = name; this.skyTop = skyTop; this.skyLow = skyLow; this.fog = fog; this.waterDeep = waterDeep; this.waterLit = waterLit;
			this.moon = moon; this.waterSprite = waterSprite; this.bankSprite = bankSprite; this.elevation = elevation;
			this.props = List.copyOf(props); this.margin = List.copyOf(margin);
		}
	}

	private Diorama() { }

	/** Flat colours for textured faces (texture id to RGB), set by the page from its scene data; null skips them. */
	public static final java.util.concurrent.atomic.AtomicReference<java.util.function.IntUnaryOperator> TEXTURES = new java.util.concurrent.atomic.AtomicReference<>();

	public static int waterline(int hero) { return Math.round(hero * 0.50f); }

	/**
	 * The static page layers: sky, far bank, water carried down the whole height, props by depth and the margin and gap
	 * scenery. {@code gaps} are the vertical bands (logical y, height) between information plaques. FORE props are not
	 * drawn here (see {@link #foreground}).
	 */
	public static BufferedImage compose(Scene s, Map<String, MeshPortrait.Mesh> meshes, IntFunction<BufferedImage> sprites,
			int w, int h, int hero, int ledgerTop, List<int[]> gaps, double scale, BooleanSupplier cancelled) {
		return compose(s, meshes, sprites, w, h, hero, ledgerTop, gaps, h, scale, cancelled);
	}

	/** As above; {@code ledgerBottom} is where open water begins below the information (dressed with {@link Scene#openWater}). */
	public static BufferedImage compose(Scene s, Map<String, MeshPortrait.Mesh> meshes, IntFunction<BufferedImage> sprites,
			int w, int h, int hero, int ledgerTop, List<int[]> gaps, int ledgerBottom, double scale, BooleanSupplier cancelled) {
		int dw = Math.max(1, (int) Math.ceil(w * scale)), dh = Math.max(1, (int) Math.ceil(h * scale));
		BufferedImage img = new BufferedImage(dw, dh, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = Materials.smooth(img.createGraphics());
		g.scale(scale, scale);
		int wl = waterline(hero);
		sky(g, s, w, wl);
		bank(g, s, sprites, w, wl);
		water(g, s, sprites, w, wl, h, scale);
		if (cancelled.getAsBoolean()) { g.dispose(); return null; }
		for (Layer layer : new Layer[] {Layer.FAR, Layer.MID, Layer.NEAR}) {
			for (Prop p : s.props) {
				if (p.layer != layer) continue;
				place(g, s, p, meshes.get(p.meshKey()), w, p.ground, scale);
				if (cancelled.getAsBoolean()) { g.dispose(); return null; }
			}
		}
		// depth: the water darkens away from the scene towards the page foot
		g.setPaint(new GradientPaint(0, hero, new Color(0, 0, 0, 0), 0, h, new Color(0, 0, 0, 95)));
		g.fillRect(0, hero, w, Math.max(0, h - hero));
		if (h - ledgerBottom > 64) for (Prop p : s.openWater) place(g, s, p, meshes.get(p.meshKey()), w, ledgerBottom + p.ground, scale);
		vignette(g, w, h);
		g.dispose();
		return img;
	}

	/** FORE props over the plaques' upper corners (transparent), anchored to the first plaque top. */
	public static BufferedImage foreground(Scene s, Map<String, MeshPortrait.Mesh> meshes, int w, int ledgerTop, double scale) {
		int fh = ledgerTop + 40;
		BufferedImage img = new BufferedImage(Math.max(1, (int) Math.ceil(w * scale)), Math.max(1, (int) Math.ceil(fh * scale)), BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = Materials.smooth(img.createGraphics());
		g.scale(scale, scale);
		for (Prop p : s.props) if (p.layer == Layer.FORE) place(g, s, p, meshes.get(p.meshKey()), w, p.anchoredToLedger ? ledgerTop + p.ground : p.ground, scale);
		g.dispose();
		return img;
	}

	/** Renders one prop at the scene's camera and places its ground point. Returns its device bounds, or null. */
	static Rectangle place(Graphics2D g, Scene s, Prop p, MeshPortrait.Mesh mesh, int w, float ground, double scale) {
		if (mesh == null) return null;
		// recolours were applied at the source (the client's ModelData.recolor before it lit the model)
		MeshPortrait.Rendered r = MeshPortrait.rendered(mesh, MeshPortrait.Pose.scaled(p.azimuth, s.elevation, p.scale * scale, 0.7), TEXTURES.get());
		if (r == null) return null;
		BufferedImage im = r.image;
		if (p.fog > 0) im = fogged(im, s.fog, p.fog);
		double x = p.x * w, dx = x - r.originX / scale, dy = ground - r.originY / scale;
		Graphics2D q = (Graphics2D) g.create();
		if (p.inWater) q.clip(new Rectangle(0, 0, w, Math.round(ground)));
		q.translate(dx, dy);
		q.scale(1 / scale, 1 / scale);
		q.drawImage(im, 0, 0, null);
		q.dispose();
		if (p.inWater) { // the reflection: what is above the surface, mirrored and faint
			Graphics2D rf = (Graphics2D) g.create();
			rf.clip(new Rectangle(0, Math.round(ground), w, 40));
			rf.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.22f));
			rf.translate(0, 2 * ground);
			rf.scale(1, -1);
			rf.translate(dx, dy);
			rf.scale(1 / scale, 1 / scale);
			rf.drawImage(im, 0, 0, null);
			rf.dispose();
		}
		return new Rectangle((int) dx, (int) dy, (int) (im.getWidth() / scale), (int) (im.getHeight() / scale));
	}

	/** The prop raster pulled towards the fog colour (keeps alpha). */
	static BufferedImage fogged(BufferedImage im, Color fog, float amount) {
		BufferedImage out = new BufferedImage(im.getWidth(), im.getHeight(), BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = out.createGraphics();
		g.drawImage(im, 0, 0, null);
		g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_ATOP, Math.max(0, Math.min(1, amount))));
		g.setColor(fog);
		g.fillRect(0, 0, im.getWidth(), im.getHeight());
		g.dispose();
		return out;
	}

	private static void sky(Graphics2D g, Scene s, int w, int wl) {
		g.setPaint(new LinearGradientPaint(0, 0, 0, wl, new float[] {0f, 0.7f, 1f}, new Color[] {s.skyTop, s.skyLow, s.fog}));
		g.fillRect(0, 0, w, wl + 1);
		float mx = w * 0.20f, my = wl * 0.32f;
		g.setPaint(new RadialGradientPaint(new Point2D.Float(mx, my), wl * 1.2f, new float[] {0f, 0.16f, 1f},
			new Color[] {Materials.alpha(s.moon, 0.45f), Materials.alpha(s.moon, 0.12f), Materials.alpha(s.moon, 0f)}));
		g.fillRect(0, 0, w, wl + 1);
		g.setPaint(new RadialGradientPaint(new Point2D.Float(mx - 2, my - 2), 8, new float[] {0f, 1f},
			new Color[] {Materials.mix(s.moon, Color.WHITE, 0.5f), s.moon}));
		g.fill(new Ellipse2D.Float(mx - 6, my - 6, 12, 12));
	}

	private static void bank(Graphics2D g, Scene s, IntFunction<BufferedImage> sprites, int w, int wl) {
		java.awt.geom.Path2D far = new java.awt.geom.Path2D.Float();
		far.moveTo(0, wl + 1);
		for (int x = 0; x <= w; x += 3) far.lineTo(x, wl - 4 - 3 * Math.sin(x * 0.05 + 1.3) - 2 * Math.sin(x * 0.13));
		far.lineTo(w, wl + 1);
		far.closePath();
		BufferedImage mud = s.bankSprite > 0 ? sprites.apply(s.bankSprite) : null;
		Graphics2D q = (Graphics2D) g.create();
		q.clip(far);
		if (mud != null) for (int x = 0; x < w; x += mud.getWidth() / 2) q.drawImage(mud, x, wl - 12, mud.getWidth() / 2, mud.getHeight() / 2, null);
		q.setColor(Materials.alpha(s.fog, mud == null ? 1f : 0.62f));
		q.fillRect(0, wl - 14, w, 16);
		q.dispose();
	}

	private static void water(Graphics2D g, Scene s, IntFunction<BufferedImage> sprites, int w, int wl, int h, double scale) {
		BufferedImage tex = s.waterSprite > 0 ? sprites.apply(s.waterSprite) : null;
		g.setColor(s.waterDeep);
		g.fillRect(0, wl, w, h - wl);
		if (tex != null) {
			// the game's water surface, foreshortened near the horizon and full size below the scene
			int y = wl;
			for (int row = 0; y < h; row++) {
				float k = Math.min(1f, 0.22f + row * 0.18f);
				int th = Math.max(4, Math.round(tex.getHeight() * k * 0.55f)), tw = Math.round(tex.getWidth() * Math.min(1f, 0.5f + k * 0.5f) * 0.55f);
				for (int x = -(row * 17) % tw; x < w; x += tw) g.drawImage(tex, x, y, tw, th, null);
				y += th;
			}
			g.setColor(Materials.alpha(s.waterDeep, 0.46f));
			g.fillRect(0, wl, w, h - wl);
		}
		g.setPaint(new GradientPaint(0, wl, Materials.alpha(s.fog, 0.85f), 0, wl + 22, Materials.alpha(s.fog, 0f)));
		g.fillRect(0, wl, w, 22);
		// moon path
		float mx = w * 0.20f;
		for (int y = wl + 2, i = 0; y < wl + 60; y += 3, i++) {
			float spread = 3 + (y - wl) * 0.3f, a = Math.max(0, 0.28f - (y - wl) / 60f * 0.28f);
			g.setColor(Materials.alpha(s.waterLit, a));
			g.fill(new java.awt.geom.Rectangle2D.Float(mx - spread / 2 + (i % 3 - 1) * 1.5f, y, spread * (0.6f + (i % 2) * 0.4f), 1));
		}
	}

	/**
	 * Margin dressing in front of the plaques' outer edges, beside each gap between them: reeds and lilies alternate
	 * sides so the water reads all the way down. {x fraction, ground y} per placement, cycling {@link Scene#margin}.
	 * Kept to the frame and padding (never over text).
	 */
	public static List<Object[]> marginPlacements(Scene s, List<int[]> gaps) {
		List<Object[]> out = new ArrayList<>();
		if (s.margin.isEmpty()) return out;
		for (int i = 0; i < gaps.size(); i++) {
			int[] gap = gaps.get(i);
			Prop p = s.margin.get(i % s.margin.size());
			out.add(new Object[] {p, i % 2 == 0 ? -0.005f : 1.005f, (float) (gap[0] + gap[1] + 4)});
		}
		return out;
	}

	/** One prop rendered at the scene's camera (cached by the caller), with its fog applied. */
	public static MeshPortrait.Rendered render(Scene s, Prop p, MeshPortrait.Mesh mesh, double scale) {
		if (mesh == null) return null;
		MeshPortrait.Rendered r = MeshPortrait.rendered(mesh, MeshPortrait.Pose.scaled(p.azimuth, s.elevation, p.scale * scale, 0.7), TEXTURES.get());
		if (r == null || p.fog <= 0) return r;
		return new MeshPortrait.Rendered(fogged(r.image, s.fog, p.fog), r.originX, r.originY);
	}

	private static void vignette(Graphics2D g, int w, int h) {
		g.setPaint(new GradientPaint(0, 0, new Color(0, 0, 0, 80), 16, 0, new Color(0, 0, 0, 0)));
		g.fillRect(0, 0, 16, h);
		g.setPaint(new GradientPaint(w - 16, 0, new Color(0, 0, 0, 0), w, 0, new Color(0, 0, 0, 100)));
		g.fillRect(w - 16, 0, 16, h);
	}
}
