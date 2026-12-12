package com.feralenterprises.raccoon.ui.r02.env;

import com.feralenterprises.raccoon.ui.r02.R02Json;
import com.feralenterprises.raccoon.ui.r02.paint.LayerStack;
import com.feralenterprises.raccoon.ui.r02.paint.PaintCache;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * Route-specific panel backgrounds from {@code route-backgrounds.json}: the panel stack and its {@code ::before}
 * shading, then the route root's own stacks. The master's route root is the scroll container, so its background is
 * fixed to the viewport while content scrolls over it: one cached image per (route, panel size, viewport, scale),
 * blitted every paint. Content-level decorations (burrow scenes, guild boards) are components, not part of this.
 */
public final class RouteBackdrops {
	/**
	 * Client property a template route's page sets to its current {@link Environment} (Outfitter: the selected
	 * encounter's), so the shell rebuilds the route root from it instead of the recorded default. Change it with
	 * {@code putClientProperty}; the shell repaints on the change.
	 */
	public static final String ENVIRONMENT_PROPERTY = "raccoon.r02.environment";

	/**
	 * Route roots whose background is an environment template in the master stylesheet ({@code #route} for the
	 * Outfitter, {@code #activity} for Current Activity): the route root is rebuilt from the selected environment.
	 */
	public enum Template {
		NONE, OUTFIT, ACTIVITY;

		LayerStack build(Environment e) {
			String surface = e.art.get("--surface") == null ? null : "asset:" + e.art.get("--surface");
			switch (this) {
				case OUTFIT: // #route: side shading, tint wash to ink, --surface center/145px
					return LayerStack.parse("linear-gradient(90deg, rgba(9, 11, 12, 0.6) 0%, rgba(0, 0, 0, 0) 10%, rgba(0, 0, 0, 0) 90%, rgba(9, 11, 12, 0.6) 100%), "
						+ "linear-gradient(" + mix(e.tint, 0.30) + ", rgba(0, 0, 0, 0) 45%, " + mix(e.ink, 0.65) + ")" + (surface == null ? "" : ", " + surface),
						"auto, auto, 145px auto", "0% 0%, 0% 0%, 50% 50%", "repeat", null);
				case ACTIVITY: // #activity: 5 px tinted edge bands, ink wash, --surface center/180px
					String band = "linear-gradient(90deg, rgba(8, 10, 11, 0.565), " + mix(e.tint, 0.55) + ", rgba(8, 10, 11, 0.5))";
					return LayerStack.parse(band + ", " + band + ", linear-gradient(0deg, " + mix(e.ink, 0.88) + ", " + mix(e.ink, 0.70) + ")" + (surface == null ? "" : ", " + surface),
						"5px 100%, 5px 100%, auto, 180px auto", "0% 0%, 100% 0%, 0% 0%, 50% 50%", "no-repeat, no-repeat, repeat, repeat", null);
				default:
					return null;
			}
		}

		/** CSS color-mix(in srgb, c p%, transparent): the colour at alpha p. */
		static String mix(java.awt.Color c, double p) {
			return String.format(java.util.Locale.ROOT, "rgba(%d, %d, %d, %.3f)", c.getRed(), c.getGreen(), c.getBlue(), p);
		}
	}

	/** One full-panel backdrop for a route. */
	public static final class Backdrop {
		public final String route;
		public final Template template;
		private final LayerStack panel, panelBefore;
		private final List<LayerStack> root;
		private final Map<String, LayerStack> byEnvironment = new java.util.concurrent.ConcurrentHashMap<>();

		Backdrop(String route, LayerStack panel, LayerStack panelBefore, List<LayerStack> root) {
			this.route = route; this.panel = panel; this.panelBefore = panelBefore; this.root = Collections.unmodifiableList(root);
			this.template = route.equals("outfit") ? Template.OUTFIT : route.equals("activity") ? Template.ACTIVITY : Template.NONE;
		}

		/** Asset names to preload before first paint. */
		public List<String> assets() {
			List<String> a = new ArrayList<>(panel.assets());
			a.addAll(panelBefore.assets());
			for (LayerStack s : root) a.addAll(s.assets());
			return a;
		}

		/**
		 * Paints the whole panel area ({@code width x height}); the route root covers the viewport band starting at
		 * {@code viewportTop} with {@code viewportHeight}. Uncached; see {@link #paintCached}.
		 */
		public void paint(Graphics2D g, int width, int height, int viewportTop, int viewportHeight, Function<String, BufferedImage> images) {
			paint(g, width, height, viewportTop, viewportHeight, images, null);
		}

		/** As above; for template routes the route root comes from {@code env} (falls back to the recorded stack). */
		public void paint(Graphics2D g, int width, int height, int viewportTop, int viewportHeight, Function<String, BufferedImage> images, Environment env) {
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			Rectangle2D all = new Rectangle2D.Double(0, 0, width, height), vp = new Rectangle2D.Double(0, viewportTop, width, viewportHeight);
			panel.paint(g, all, images);
			panelBefore.paint(g, all, images);
			if (template != Template.NONE && env != null) byEnvironment.computeIfAbsent(env.key, k -> template.build(env)).paint(g, vp, images);
			else {
				for (LayerStack s : root) s.paint(g, vp, images);
				// In-game look: warm the stone to the brown of the game's own interfaces (bank, equipment, quest list).
				// Template routes (Outfitter, Current Activity) keep their per-encounter environment.
				java.awt.Color old = g.getColor();
				BufferedImage stone = images.apply(com.feralenterprises.raccoon.ui.r02.paint.SpriteKit.SIDE_PANEL_RESIZABLE);
				if (stone != null) {
					// The game's own side-panel stone, as behind the inventory.
					java.awt.Shape oc = g.getClip();
					g.clip(vp);
					for (int y = (int) vp.getY(); y < vp.getMaxY(); y += stone.getHeight())
						for (int x = 0; x < vp.getMaxX(); x += stone.getWidth()) g.drawImage(stone, x, y, null);
					g.setClip(oc);
				} else {
					g.setColor(new java.awt.Color(70, 56, 38, 140));
					g.fill(vp);
				}
				// Burrow of Legends: warm candlelight from above and a storybook vignette at the edges.
				java.awt.Paint op = g.getPaint();
				float cx = (float) vp.getCenterX(), r = (float) Math.max(vp.getWidth(), vp.getHeight()) * 0.75f;
				g.setPaint(new java.awt.RadialGradientPaint(cx, (float) vp.getY(), (float) vp.getWidth(), new float[] {0f, 1f},
					new java.awt.Color[] {new java.awt.Color(255, 190, 110, 46), new java.awt.Color(255, 190, 110, 0)}));
				g.fill(vp);
				g.setPaint(new java.awt.RadialGradientPaint(cx, (float) vp.getCenterY(), r, new float[] {0.45f, 1f},
					new java.awt.Color[] {new java.awt.Color(0, 0, 0, 0), new java.awt.Color(0, 0, 0, 120)}));
				g.fill(vp);
				g.setPaint(op);
				g.setColor(old);
			}
		}

		/** Paints from {@link PaintCache#BACKDROPS}; the first call at a size renders (a few ms), later calls blit. */
		public void paintCached(Graphics2D g, int width, int height, int viewportTop, int viewportHeight, Function<String, BufferedImage> images) {
			paintCached(g, width, height, viewportTop, viewportHeight, images, null);
		}

		public void paintCached(Graphics2D g, int width, int height, int viewportTop, int viewportHeight, Function<String, BufferedImage> images, Environment env) {
			int s = (int) Math.max(1, Math.ceil(g.getTransform().getScaleX() - 1e-6));
			String ek = template == Template.NONE || env == null ? "" : env.key;
			boolean stone = template == Template.NONE && images.apply(com.feralenterprises.raccoon.ui.r02.paint.SpriteKit.SIDE_PANEL_RESIZABLE) != null;
			BufferedImage img = PaintCache.BACKDROPS.get(Arrays.<Object>asList("backdrop", route, ek, width, height, viewportTop, viewportHeight, s, stone), () -> {
				BufferedImage b = new BufferedImage(width * s, height * s, BufferedImage.TYPE_INT_ARGB_PRE);
				Graphics2D bg = b.createGraphics();
				bg.scale(s, s);
				paint(bg, width, height, viewportTop, viewportHeight, images, env);
				bg.dispose();
				return b;
			});
			g.drawImage(img, 0, 0, width, height, null);
		}
	}

	private final Map<String, Backdrop> routes;

	private RouteBackdrops(Map<String, Backdrop> routes) { this.routes = Collections.unmodifiableMap(routes); }

	public static RouteBackdrops parse(String json) {
		Map<String, Object> root = R02Json.obj(R02Json.parse(json));
		if (!"raccoon-route-backgrounds/1".equals(root.get("$schema"))) throw new IllegalArgumentException("unexpected route background schema");
		Map<String, Backdrop> m = new LinkedHashMap<>();
		for (Map.Entry<String, Object> e : R02Json.obj(root.get("routes")).entrySet()) {
			Map<String, Object> r = R02Json.obj(e.getValue());
			LayerStack before = LayerStack.EMPTY;
			Map<String, Object> bp = R02Json.obj(R02Json.obj(r.get("panel_pseudo")).get("::before"));
			if (!bp.isEmpty()) {
				if (!"0px 0px 0px 0px".equals(R02Json.str(bp, "inset"))) throw new IllegalArgumentException("panel ::before must cover the panel");
				before = stack(bp);
			}
			List<LayerStack> layers = new ArrayList<>();
			for (Object o : R02Json.arr(r.get("route_root"))) {
				Map<String, Object> layer = R02Json.obj(o);
				List<Object> box = R02Json.arr(layer.get("box"));
				// Only the viewport-filling route roots belong here (x 0, y 29, 225 wide, viewport tall); taller or offset
				// layers scroll with content (pf-content, of-main, burrow scenes, guild board) and belong to components.
				int x = ((Number) box.get(0)).intValue(), y = ((Number) box.get(1)).intValue(), w = ((Number) box.get(2)).intValue(), h = ((Number) box.get(3)).intValue();
				if (x != 0 || y != 29 || w != 225 || h < 800 || h > 860) continue;
				if (!layers.isEmpty()) continue; // only the route root itself; inner full-height containers scroll (bc-content)
				layers.add(stack(R02Json.obj(layer.get("style"))));
			}
			m.put(e.getKey(), new Backdrop(e.getKey(), stack(R02Json.obj(r.get("panel"))), before, layers));
		}
		return new RouteBackdrops(m);
	}

	private static LayerStack stack(Map<String, Object> s) {
		return LayerStack.parse(R02Json.str(s, "bgImage"), R02Json.str(s, "bgSize"), R02Json.str(s, "bgPos"), R02Json.str(s, "bgRepeat"), R02Json.str(s, "bg"));
	}

	public Optional<Backdrop> route(String routeId) { return Optional.ofNullable(routes.get(routeId)); }
	public Map<String, Backdrop> routes() { return routes; }
}
