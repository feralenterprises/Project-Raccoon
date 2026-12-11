package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;

import static com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.AscentKit.*;

import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.AscentLayout.Band;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.AscentLayout.Item;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.AscentModel.Node;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.AscentModel.Req;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.AscentModel.St;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.AscentModel.Track;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.MultipleGradientPaint;
import java.awt.Paint;
import java.awt.RadialGradientPaint;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Stroke;
import java.awt.TexturePaint;
import java.awt.geom.AffineTransform;
import java.awt.geom.CubicCurve2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import javax.swing.JComponent;

/**
 * The painted atlas: aged umber vellum lit by the campfire, the climb from camp to summit, and every waypoint, track and
 * seal. Soft terrain is rendered once per layout into an image; text, nodes and trails are drawn live in world
 * coordinates so they stay crisp at any zoom. Holds the camera and answers hit tests; the window owns behaviour.
 */
final class AscentCanvas extends JComponent {
	/** Something clickable on the map. */
	static final class Hit {
		enum Kind { NODE, MORE, FOLD, SCOUT, SCOUT_ALL, ROAD_OPEN, ROAD_FOLD, SPOILS }
		final Kind kind;
		final String id;
		final Rectangle2D world;
		Hit(Kind kind, String id, Rectangle2D world) { this.kind = kind; this.id = id; this.world = world; }
	}

	/** What the canvas needs from its window. */
	interface Host {
		AscentModel model();
		AscentLayout atlasLayout();
		AscentState state();
		/** A skill icon ("SKILL_AGILITY"), the quest icon ("QUEST_TAB") or null while it loads. */
		BufferedImage sprite(String key);
		BufferedImage item(int itemId);
	}

	private final Host host;
	double tx, ty, k = 1;
	/** Animation phase for the ember trail and the fire (0 when motion is reduced). */
	double phase;
	private BufferedImage terrain;
	private AscentLayout terrainFor;
	private String terrainGoal;
	private final List<Hit> hits = new ArrayList<>();
	private static TexturePaint grain;


	@Override public javax.accessibility.AccessibleContext getAccessibleContext() {
		if (accessibleContext == null) accessibleContext = new AccessibleJComponent() { private static final long serialVersionUID = 1L; };
		return accessibleContext;
	}

	AscentCanvas(Host host) {
		this.host = host;
		setOpaque(true);
		setName("ascent-canvas");
		setFocusable(true);
		getAccessibleContext().setAccessibleName("Adventure map. Drag or scroll to explore, plus and minus to zoom, Home returns to camp.");
	}

	// ------------------------------------------------------------------ camera

	Point2D toWorld(double sx, double sy) { return new Point2D.Double((sx - tx) / k, (sy - ty) / k); }

	/** Keeps the atlas in view: centred when it fits, never dragged entirely off screen. */
	void clamp() {
		AscentLayout L = host.atlasLayout();
		if (L == null) return;
		double vw = Math.max(1, getWidth()), vh = Math.max(1, getHeight());
		double W = L.width * k, H = L.height() * k;
		if (W <= vw) tx = (vw - W) / 2; else tx = Math.min(30, Math.max(vw - W - 30, tx));
		double top = L.minY * k, bot = L.maxY * k;
		if (H <= vh) ty = (vh - H) / 2 - top; else ty = Math.min(40 - top, Math.max(vh - 70 - bot, ty));
	}

	Hit hit(int sx, int sy) {
		Point2D w = toWorld(sx, sy);
		for (int i = hits.size() - 1; i >= 0; i--) if (hits.get(i).world.contains(w)) return hits.get(i);
		return null;
	}

	/** Screen rectangle of a world rectangle (for partial repaints). */
	Rectangle screen(Rectangle2D w) {
		return new Rectangle((int) Math.floor(tx + w.getX() * k) - 2, (int) Math.floor(ty + w.getY() * k) - 2, (int) Math.ceil(w.getWidth() * k) + 4, (int) Math.ceil(w.getHeight() * k) + 4);
	}

	void invalidateTerrain() { terrain = null; }

	// ------------------------------------------------------------------ painting

	@Override protected void paintComponent(Graphics g0) {
		Graphics2D g = (Graphics2D) g0.create();
		smooth(g);
		int vw = getWidth(), vh = getHeight();
		g.setPaint(new RadialGradientPaint(new Point2D.Double(vw / 2.0, vh * 0.6), Math.max(vw, vh) * 0.75f, new float[]{0, 1},
			new Color[]{new Color(0x1c130b), new Color(0x0b0705)}));
		g.fillRect(0, 0, vw, vh);
		AscentModel m = host.model();
		AscentLayout L = host.atlasLayout();
		if (m == null || L == null) { g.dispose(); return; }
		if (terrain == null || terrainFor != L || !m.goalId.equals(terrainGoal)) { terrain = renderTerrain(m, L); terrainFor = L; terrainGoal = m.goalId; }
		AffineTransform base = g.getTransform();
		g.translate(tx, ty);
		g.scale(k, k);
		double ts = L.width / terrain.getWidth();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.drawImage(terrain, 0, (int) L.minY, (int) L.width, (int) Math.round(terrain.getHeight() * ts), null);
		Rectangle2D view = new Rectangle2D.Double(-tx / k - 200, -ty / k - 200, vw / k + 400, vh / k + 400);
		hits.clear();
		try { paintBandText(g, m, L); } catch (RuntimeException failed) { reportPaintFailure(failed); }
		try { paintTrails(g, m, L); } catch (RuntimeException failed) { reportPaintFailure(failed); }
		Dim dim = dimming(m, L);
		try { paintThreads(g, m, L, dim); } catch (RuntimeException failed) { reportPaintFailure(failed); }
		for (Item it : L.items) {
			if (!view.contains(it.x, it.y)) continue;
			try {
				paintItem(g, m, L, it, dim);
			} catch (RuntimeException failed) {
				reportPaintFailure(failed); // one bad waypoint must never stop the rest of the atlas from drawing
			}
		}
		if (L.fog != null) paintFogLabel(g, m, L);
		g.setTransform(base);
		// vignette over the sheet
		g.setPaint(new RadialGradientPaint(new Point2D.Double(vw / 2.0, vh / 2.0), (float) Math.hypot(vw, vh) * 0.62f, new float[]{0.55f, 1f},
			new Color[]{new Color(6, 3, 1, 0), new Color(6, 3, 1, 190)}));
		g.fillRect(0, 0, vw, vh);
		g.setPaint(new GradientPaint(0, 0, new Color(5, 3, 1, 90), 0, vh * 0.22f, new Color(5, 3, 1, 0)));
		g.fillRect(0, 0, vw, (int) (vh * 0.22));
		g.dispose();
	}

	private boolean paintFailureReported;
	/** The first drawing failure, kept so tests can prove a full animated paint is clean. */
	RuntimeException firstPaintFailure;

	private void reportPaintFailure(RuntimeException e) {
		if (paintFailureReported) return;
		paintFailureReported = true;
		firstPaintFailure = e;
		System.err.println("Pathfinder Ascent: a map element failed to draw and was skipped: " + e);
	}

	// ------------------------------------------------------------------ terrain (cached)

	private static double rnd(Random r) { return r.nextDouble(); }

	private BufferedImage renderTerrain(AscentModel m, AscentLayout L) {
		double H = L.height(), W = L.width;
		double s = Math.min(1, 4600 / H);
		BufferedImage img = new BufferedImage((int) Math.ceil(W * s), (int) Math.ceil(H * s), BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		smooth(g);
		g.scale(s, s);
		g.translate(0, -L.minY);
		double minY = L.minY, maxY = L.maxY;
		boolean desert = m.goalId.contains("DESERT") || m.goalId.contains("TOURIST") || m.goalId.contains("ICTHLARIN");
		Color[] tint = desert ? new Color[]{new Color(0x7a5326), new Color(0x5e3d1b)} : new Color[]{new Color(0x3c4a26), new Color(0x2a3a20)};
		float campF = (float) Math.max(0.5, Math.min(0.95, (L.campY - minY) / H));
		g.setPaint(new LinearGradientPaint(0, (float) minY, 0, (float) maxY, new float[]{0f, 0.45f, campF, 1f},
			new Color[]{new Color(0x1d140b), new Color(0x33251a), new Color(0x46341f), new Color(0x2a1e12)}));
		g.fill(new Rectangle2D.Double(0, minY, W, H));
		Random r = new Random(AscentLayout.hash(m.goalId));
		for (int i = 0; i < Math.ceil(H / 240); i++) {
			double x = rnd(r) * W, y = minY + rnd(r) * H, rr = 160 + rnd(r) * 260;
			Color c = tint[i % 2];
			radial(g, x, y, rr * 1.6, rr, new float[]{0, 1}, new Color[]{alpha(c, i % 2 == 1 ? 0.42 : 0.5), alpha(c, 0)});
		}
		Random ra = new Random(AscentLayout.hash(m.goalId) + 21);
		for (int i = 0; i < Math.ceil(H / 420); i++) {
			double x = rnd(ra) * W, y = minY + rnd(ra) * H, rr = 70 + rnd(ra) * 190, rot = Math.toRadians(rnd(ra) * 40 - 20);
			AffineTransform t = g.getTransform();
			g.rotate(rot, x, y);
			Color st = new Color(0x0c0703);
			radial(g, x, y, rr * (1 + rnd(ra) * 0.6), rr, new float[]{0, 0.7f, 1}, new Color[]{alpha(st, 0.55), alpha(st, 0.18), alpha(st, 0)});
			g.setTransform(t);
			if (i % 3 == 1) {
				double cx = rnd(ra) * W, cy = minY + rnd(ra) * H, cr = 36 + rnd(ra) * 40;
				Color ring = new Color(0x140a04);
				radial(g, cx, cy, cr, cr, new float[]{0.78f, 0.9f, 1}, new Color[]{alpha(ring, 0), alpha(ring, 0.3), alpha(ring, 0)});
			}
		}
		for (int i = 0; i < Math.ceil(H / 70); i++) {
			g.setColor(alpha(new Color(0x120904), 0.15 + rnd(ra) * 0.25));
			double d = 1 + rnd(ra) * 3.5;
			g.fill(new Ellipse2D.Double(rnd(ra) * W, minY + rnd(ra) * H, d * 2, d * 2));
		}
		g.setPaint(grain());
		g.fill(new Rectangle2D.Double(0, minY, W, H));
		Color ink = new Color(0xd6ae6e);
		// contours: denser towards the summit
		double cy = maxY - 40;
		int i = 0;
		while (cy > minY + 40) {
			double t = (cy - minY) / H, gap = 26 + t * 60;
			g.setColor(alpha(ink, 0.05 + (1 - t) * 0.09));
			g.setStroke(new BasicStroke(i % 5 == 0 ? 1.3f : 0.8f));
			g.draw(wave(-20, W + 20, cy, 10 + (1 - t) * 16, AscentLayout.hash(m.goalId) + i, 36));
			cy -= gap;
			i++;
		}
		// creases of a folded atlas
		for (double fx : new double[]{W * 0.33, W * 0.67}) {
			g.setStroke(new BasicStroke(2f));
			g.setColor(new Color(0, 0, 0, 56));
			g.draw(new java.awt.geom.Line2D.Double(fx, minY, fx + 6, maxY));
			g.setStroke(new BasicStroke(1.5f));
			g.setColor(alpha(new Color(0xe8c48c), 0.05));
			g.draw(new java.awt.geom.Line2D.Double(fx + 2, minY, fx + 8, maxY));
		}
		for (double fy = maxY - 700; fy > minY + 200; fy -= 1100) {
			g.setStroke(new BasicStroke(2f));
			g.setColor(new Color(0, 0, 0, 46));
			g.draw(new java.awt.geom.Line2D.Double(0, fy, W, fy - 8));
		}
		for (Band b : L.bands) {
			if ("leg".equals(b.kind)) {
				g.setColor(alpha(ink, 0.3));
				g.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 4, new float[]{2, 6}, 0));
				g.draw(wave(30, W - 30, b.y0, 6, b.leg * 31 + 5, 30));
			} else if ("train".equals(b.kind)) {
				RoundRectangle2D rr = new RoundRectangle2D.Double(18, b.y0, W - 36, b.y1 - b.y0, 28, 28);
				g.setColor(new Color(11, 7, 3, 66));
				g.fill(rr);
				g.setColor(alpha(ink, 0.26));
				g.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 4, new float[]{3, 5}, 0));
				g.draw(rr);
			} else if ("low".equals(b.kind)) {
				Shape river = wave(-20, W + 20, b.y0 + 18, 16, 99, 40);
				g.setStroke(new BasicStroke(14f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
				g.setColor(alpha(new Color(0x0e1a1c), 0.55));
				g.draw(river);
				g.setStroke(new BasicStroke(8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
				g.setColor(alpha(new Color(0x2f4e55), 0.7));
				g.draw(river);
				Random rf = new Random(404);
				g.setStroke(new BasicStroke(0.8f));
				for (int f = 0; f < 10; f++) {
					double x = rnd(rf) * W, y = b.y0 + 50 + rnd(rf) * (b.y1 - b.y0 - 50), w = 60 + rnd(rf) * 120, h = 30 + rnd(rf) * 50;
					AffineTransform t = g.getTransform();
					g.rotate(Math.toRadians(rnd(rf) * 20 - 10), x, y);
					Shape clip = g.getClip();
					g.clip(new Rectangle2D.Double(x, y, w, h));
					g.setColor(alpha(ink, 0.18));
					for (double hx = x - h; hx < x + w + h; hx += 7) g.draw(new java.awt.geom.Line2D.Double(hx, y + h, hx + h * 0.7, y));
					g.setClip(clip);
					g.setTransform(t);
				}
				for (int tt = 0; tt < 30; tt++) tree(g, rnd(rf) * W, b.y0 + 40 + rnd(rf) * (b.y1 - b.y0 - 40), desert);
			}
		}
		Random rd = new Random(AscentLayout.hash(m.goalId) + 3);
		for (int tt = 0; tt < Math.ceil(H / 150); tt++) {
			boolean leftSide = rnd(rd) < 0.35;
			double x = leftSide ? 40 + rnd(rd) * 60 : W - 30 - rnd(rd) * (L.usable > 700 ? 110 : 40), y = minY + 300 + rnd(rd) * (H - 500);
			if (y > -120 && y < 140) continue;
			boolean nearLabel = false;
			for (Band b : L.bands) if ("leg".equals(b.kind) && y > b.y0 && y < b.y0 + 90) nearLabel = true;
			if (leftSide && nearLabel) continue;
			if (desert) { if (rnd(rd) < 0.5) dune(g, x, y, ink); else rock(g, x, y, ink); }
			else { tree(g, x, y, false); tree(g, x + 14, y + 6, false); if (rnd(rd) < 0.5) tree(g, x - 12, y + 10, false); }
		}
		// summit massif and its glow
		radial(g, L.cx, L.summitY, 420, 230, new float[]{0, 0.5f, 1}, new Color[]{alpha(new Color(0xe0904f), 0.26), alpha(CRIMSON, 0.1), alpha(CRIMSON, 0)});
		massif(g, m, L.cx, L.summitY + 70, desert, ink);
		// firelight: the camp lights the country nearest to it; the unknown recedes into the dark
		Composite c0 = g.getComposite();
		radial(g, L.cx, L.campY - 60, Math.min(W * 0.62, 900), 640, new float[]{0, 0.22f, 0.55f, 1},
			new Color[]{alpha(new Color(0xffc77a), 0.30), alpha(new Color(0xe8924a), 0.16), alpha(new Color(0xa95a26), 0.06), alpha(new Color(0xa95a26), 0)});
		radial(g, L.cx, L.campY - 10, 300, 190, new float[]{0, 0.45f, 1}, new Color[]{alpha(new Color(0xffb468), 0.26), alpha(new Color(0xd9702f), 0.09), alpha(new Color(0xd9702f), 0)});
		g.setComposite(c0);
		// fog: darkness beyond the firelight with pale drifting mist
		if (L.fog != null) {
			AscentLayout.Fog f = L.fog;
			double fh = f.y1 - f.y0;
			g.setPaint(new LinearGradientPaint(0, (float) f.y0, 0, (float) f.y1, new float[]{0, 0.25f, 0.75f, 1},
				new Color[]{alpha(new Color(0x0d0805), 0), alpha(new Color(0x0d0805), 0.78), alpha(new Color(0x0d0805), 0.78), alpha(new Color(0x0d0805), 0)}));
			g.fill(new Rectangle2D.Double(-40, f.y0, W + 80, fh));
			Random rf = new Random(77);
			for (int c = 0; c < 22; c++) {
				double ex = rnd(rf) * W, ey = f.y0 + 30 + rnd(rf) * (fh - 60), rx = 140 + rnd(rf) * 200, ry = 46 + rnd(rf) * 50;
				Color mist = new Color(0x0d0805);
				radial(g, ex, ey, rx, ry, new float[]{0, 0.7f, 1}, new Color[]{alpha(mist, 0.85), alpha(mist, 0.5), alpha(mist, 0)});
			}
			for (int c = 0; c < 9; c++) {
				double ex = rnd(rf) * W, ey = f.y0 + 40 + rnd(rf) * (fh - 80);
				radial(g, ex, ey, 160 + rnd(rf) * 220, 18 + rnd(rf) * 22, new float[]{0, 1}, new Color[]{alpha(new Color(0xb9a07a), 0.16), alpha(new Color(0xb9a07a), 0)});
			}
		}
		compass(g, W - 92, minY + 115);
		g.setStroke(new BasicStroke(2f));
		g.setColor(alpha(BRONZE, 0.38));
		g.draw(new Rectangle2D.Double(8, minY + 8, W - 16, H - 16));
		g.setStroke(new BasicStroke(0.8f));
		g.setColor(alpha(BRONZE, 0.28));
		g.draw(new Rectangle2D.Double(15, minY + 15, W - 30, H - 30));
		g.setStroke(new BasicStroke(3f));
		g.setColor(alpha(new Color(0xd9b06a), 0.55));
		double[][] corners = {{8, minY + 8, 1, 1}, {W - 8, minY + 8, -1, 1}, {8, maxY - 8, 1, -1}, {W - 8, maxY - 8, -1, -1}};
		for (double[] c : corners) {
			Path2D p = new Path2D.Double();
			p.moveTo(c[0], c[1] + c[3] * 34);
			p.lineTo(c[0], c[1]);
			p.lineTo(c[0] + c[2] * 34, c[1]);
			g.draw(p);
			g.fill(new Ellipse2D.Double(c[0] + c[2] * 7 - 3, c[1] + c[3] * 7 - 3, 6, 6));
		}
		g.dispose();
		return img;
	}

	private static void radial(Graphics2D g, double x, double y, double rx, double ry, float[] f, Color[] c) {
		AffineTransform t = g.getTransform();
		g.translate(x, y);
		g.scale(1, ry / rx);
		Paint p = g.getPaint();
		g.setPaint(new RadialGradientPaint(new Point2D.Double(0, 0), (float) rx, f, c, MultipleGradientPaint.CycleMethod.NO_CYCLE));
		g.fill(new Ellipse2D.Double(-rx, -rx, rx * 2, rx * 2));
		g.setPaint(p);
		g.setTransform(t);
	}

	private static Path2D wave(double x0, double x1, double y, double amp, int seed, double step) {
		Random r = new Random(seed);
		double p1 = r.nextDouble() * 6.28, p2 = r.nextDouble() * 6.28, f1 = 0.004 + r.nextDouble() * 0.004, f2 = 0.011 + r.nextDouble() * 0.01;
		Path2D path = new Path2D.Double();
		double[] prev = null;
		for (double x = x0; x <= x1 + step; x += step) {
			double yy = y + amp * Math.sin(x * f1 + p1) + amp * 0.45 * Math.sin(x * f2 + p2);
			if (prev == null) path.moveTo(x, yy); else path.quadTo(prev[0], prev[1], (prev[0] + x) / 2, (prev[1] + yy) / 2);
			prev = new double[]{x, yy};
		}
		return path;
	}

	private static void tree(Graphics2D g, double x, double y, boolean desert) {
		g.setStroke(new BasicStroke(1.4f));
		g.setColor(alpha(new Color(0x1a110a), 0.7));
		g.draw(new java.awt.geom.Line2D.Double(x, y, x, y + 9));
		g.setColor(alpha(desert ? new Color(0x5c5a2c) : new Color(0x2c5236), 0.72));
		g.fill(new Ellipse2D.Double(x - 7, y - 9, 14, 14));
		g.setColor(alpha(new Color(0x0d1a10), 0.7));
		g.setStroke(new BasicStroke(0.8f));
		g.draw(new Ellipse2D.Double(x - 7, y - 9, 14, 14));
		g.setColor(alpha(new Color(0x5f8a5a), 0.35));
		g.fill(new Ellipse2D.Double(x - 4.4, y - 6.4, 4.8, 4.8));
	}

	private static void dune(Graphics2D g, double x, double y, Color ink) {
		Path2D p = new Path2D.Double();
		p.moveTo(x - 40, y);
		p.quadTo(x - 20, y - 14, x, y - 6);
		p.quadTo(x + 18, y + 2, x + 40, y - 4);
		g.setColor(alpha(ink, 0.32));
		g.setStroke(new BasicStroke(1.2f));
		g.draw(p);
	}

	private static void rock(Graphics2D g, double x, double y, Color ink) {
		Path2D p = new Path2D.Double();
		p.moveTo(x - 14, y + 6);
		p.lineTo(x - 6, y - 8);
		p.lineTo(x + 3, y - 4);
		p.lineTo(x + 12, y + 6);
		p.closePath();
		g.setColor(new Color(0x5a4329));
		g.fill(p);
		g.setColor(alpha(ink, 0.4));
		g.draw(p);
	}

	private static void massif(Graphics2D g, AscentModel m, double cx, double y, boolean desert, Color ink) {
		Random r = new Random(AscentLayout.hash(m.goalId) + 11);
		Path2D p = new Path2D.Double();
		p.moveTo(cx - 420, y);
		double x = cx - 420;
		List<double[]> peaks = new ArrayList<>();
		while (x < cx + 420) {
			double w = 50 + r.nextDouble() * 70, h = (1 - Math.abs((x + w / 2 - cx) / 470)) * (110 + r.nextDouble() * 70);
			peaks.add(new double[]{x + w / 2, y - h});
			p.lineTo(x + w / 2, y - h);
			p.lineTo(x + w, y - h * 0.25 - r.nextDouble() * 14);
			x += w;
		}
		p.lineTo(cx + 420, y);
		p.closePath();
		g.setColor(alpha(desert ? new Color(0x3e2c18) : new Color(0x2a2c1c), 0.85));
		g.fill(p);
		g.setColor(alpha(ink, 0.45));
		g.setStroke(new BasicStroke(1.3f));
		g.draw(p);
		g.setStroke(new BasicStroke(0.8f));
		for (double[] pk : peaks) {
			Path2D snow = new Path2D.Double();
			snow.moveTo(pk[0], pk[1]);
			snow.lineTo(pk[0] - 7, pk[1] + 12);
			snow.lineTo(pk[0] - 2, pk[1] + 10);
			snow.lineTo(pk[0] + 1, pk[1] + 17);
			snow.lineTo(pk[0] + 5, pk[1] + 8);
			snow.lineTo(pk[0] + 9, pk[1] + 11);
			snow.closePath();
			g.setColor(alpha(new Color(0xe8d4a8), 0.22));
			g.fill(snow);
			g.setColor(alpha(ink, 0.2));
			for (int k = 1; k < 6; k++) g.draw(new java.awt.geom.Line2D.Double(pk[0] + k * 4, pk[1] + k * 7, pk[0] + k * 4 + 10, pk[1] + k * 7 + 16));
		}
		if (!desert) for (int k = 0; k < 16; k++) tree(g, cx - 380 + k * 50 + r.nextDouble() * 20, y + 8 + r.nextDouble() * 10, false);
	}

	private static void compass(Graphics2D g, double x, double y) {
		AffineTransform t = g.getTransform();
		g.translate(x, y);
		Composite c = g.getComposite();
		g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.75f));
		g.setColor(alpha(new Color(0x0d0804), 0.35));
		g.fill(new Ellipse2D.Double(-42, -42, 84, 84));
		g.setColor(BRONZE);
		g.setStroke(new BasicStroke(1f));
		g.draw(new Ellipse2D.Double(-42, -42, 84, 84));
		g.setStroke(new BasicStroke(0.6f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 4, new float[]{2, 3}, 0));
		g.draw(new Ellipse2D.Double(-34, -34, 68, 68));
		g.setColor(alpha(CRIMSON, 0.85));
		g.fill(poly(0, -48, 7, 0, 0, 48, -7, 0));
		g.setColor(alpha(CRIMSON_HI, 0.6));
		g.fill(poly(0, -48, 7, 0, 0, 0));
		g.setColor(alpha(BRONZE, 0.55));
		g.fill(poly(-48, 0, 0, -7, 48, 0, 0, 7));
		g.setColor(BRONZE_HI);
		g.setFont(serif(Font.PLAIN, 12f));
		g.drawString("N", -4, -53);
		g.setComposite(c);
		g.setTransform(t);
	}

	static Path2D poly(double... xy) {
		Path2D p = new Path2D.Double();
		p.moveTo(xy[0], xy[1]);
		for (int i = 2; i < xy.length; i += 2) p.lineTo(xy[i], xy[i + 1]);
		p.closePath();
		return p;
	}

	private static TexturePaint grain() {
		if (grain != null) return grain;
		BufferedImage n = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
		Random r = new Random(7);
		for (int y = 0; y < 256; y++) for (int x = 0; x < 256; x++) {
			boolean light = r.nextDouble() < 0.5;
			int v = light ? 210 + (int) (r.nextDouble() * 45) : 20 + (int) (r.nextDouble() * 40);
			int a = light ? 6 + (int) (r.nextDouble() * 16) : 10 + (int) (r.nextDouble() * 26);
			n.setRGB(x, y, a << 24 | v << 16 | (int) (v * 0.86) << 8 | (int) (v * 0.66));
		}
		Graphics2D g = n.createGraphics();
		smooth(g);
		for (int i = 0; i < 70; i++) {
			g.setColor(r.nextDouble() < 0.5 ? new Color(230, 200, 150, (int) (8 + r.nextDouble() * 12)) : new Color(20, 10, 4, (int) (8 + r.nextDouble() * 12)));
			g.setStroke(new BasicStroke((float) (0.6 + r.nextDouble())));
			double x = r.nextDouble() * 256, y = r.nextDouble() * 256, a = r.nextDouble() * 6.28, l = 6 + r.nextDouble() * 22;
			g.draw(new java.awt.geom.QuadCurve2D.Double(x, y, x + Math.cos(a + 0.4) * l * 0.5, y + Math.sin(a + 0.4) * l * 0.5, x + Math.cos(a) * l, y + Math.sin(a) * l));
		}
		g.dispose();
		grain = new TexturePaint(n, new Rectangle2D.Double(0, 0, 256, 256));
		return grain;
	}

	// ------------------------------------------------------------------ live layers

	private void paintBandText(Graphics2D g, AscentModel m, AscentLayout L) {
		for (Band b : L.bands) {
			if ("leg".equals(b.kind)) {
				g.setFont(serif(Font.BOLD, 22f));
				outlined(g, b.label, 28, b.y0 + 46, b.leg == 0 ? new Color(0xf0dcae) : alpha(new Color(0xe2c995), 0.85));
				g.setFont(sans(Font.PLAIN, 11.5f));
				g.setColor(MAPINK2);
				g.drawString(b.sub, 28, (float) (b.y0 + 65));
			} else if ("train".equals(b.kind)) {
				g.setFont(serif(Font.BOLD, 18f));
				outlined(g, b.label, 28, b.y0 + 25, alpha(new Color(0xf0dcae), 0.92));
				g.setFont(sans(Font.PLAIN, 11.5f));
				g.setColor(MAPINK2);
				g.drawString(b.sub, 28, (float) (b.y0 + 42));
			}
		}
	}

	private static void outlined(Graphics2D g, String s, double x, double y, Color fill) {
		g.setColor(new Color(13, 8, 4, 150));
		for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) if (dx != 0 || dy != 0) g.drawString(s, (float) x + dx, (float) y + dy);
		g.setColor(fill);
		g.drawString(s, (float) x, (float) y);
	}

	private static CubicCurve2D curve(double x1, double y1, double x2, double y2) {
		double my = (y1 + y2) / 2;
		return new CubicCurve2D.Double(x1, y1, x1, my, x2, my, x2, y2);
	}

	static double topOf(AscentModel m, String id, double[] p) {
		return id.equals(m.goalId) ? p[1] + 122 : id.startsWith(AscentModel.TRACK) ? p[1] + 62 : p[1] + 78;
	}

	private void paintTrails(Graphics2D g, AscentModel m, AscentLayout L) {
		AscentState S = host.state();
		boolean focus = S.focus != null;
		Stroke dotted = new BasicStroke(1.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 4, new float[]{1, 6}, 0);
		g.setStroke(dotted);
		for (Item it : L.items) {
			if (it.type != AscentLayout.Type.WAYPOINT) continue;
			String d = m.primaryDependent(it.id);
			double[] to = d == null ? null : L.trailTarget(m, d);
			if (to != null) {
				double tx2 = Double.isNaN(to[0]) ? it.x + (L.cx - it.x) * 0.25 : to[0];
				double ty2 = Double.isNaN(to[0]) ? to[1] : topOf(m, d, to);
				g.setColor(alpha(new Color(0xd9b67a), focus ? 0.12 : 0.3));
				g.draw(curve(it.x, it.y - 34, tx2, ty2));
			}
			if (it.leg == 0 && !it.id.equals(m.suggestion)) {
				g.setColor(alpha(new Color(0xd9b67a), focus ? 0.1 : 0.26));
				g.draw(curve(L.cx, L.campY - 32, it.x, it.y + 76));
			}
		}
		// the suggestion, lit like a trail of embers: camp to the step, then one hop along its quiet trail
		boolean quiet = focus || S.selected != null && !S.selected.equals(m.suggestion);
		Composite c0 = g.getComposite();
		if (quiet) g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.3f));
		if (m.suggestion != null && L.at(m.suggestion) != null) {
			double[] p = L.at(m.suggestion);
			if (m.suggestion.startsWith(AscentModel.TRACK)) ember(g, curve(L.cx, L.campY - 32, p[0], p[1] + 62), 1);
			else {
				ember(g, curve(L.cx, L.campY - 32, p[0], p[1] + 76), 1);
				List<String> up = m.leadsTo(m.suggestion);
				if (!up.isEmpty() && !up.get(0).equals(m.goalId) && L.at(up.get(0)) != null) {
					double[] q = L.at(up.get(0));
					ember(g, curve(p[0], p[1] - 34, q[0], topOf(m, up.get(0), q)), 0.45);
				}
			}
		} else if (L.legs.isEmpty() && L.fog == null && !m.summitReached()) ember(g, curve(L.cx, L.campY - 32, L.cx, L.summitY + 122), 1);
		g.setComposite(c0);
		// branch focus: every open waypoint-to-waypoint requirement inside the branch
		if (focus) {
			for (String x : S.focus.set) {
				double[] P = L.at(x);
				if (P == null || x.startsWith(AscentModel.TRACK)) continue;
				for (Req r : m.reqList(x)) {
					if (r.met || r.id.startsWith(AscentModel.TRACK) || !S.focus.set.contains(r.id)) continue;
					double[] a = L.at(r.id);
					if (a == null) continue;
					CubicCurve2D c = curve(a[0], a[1] - 32, P[0], topOf(m, x, P));
					g.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
					g.setColor(new Color(13, 8, 4, 128));
					g.draw(c);
					g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
					g.setColor(alpha(BRONZE_HI, 0.7));
					g.draw(c);
				}
			}
		}
	}

	private void ember(Graphics2D g, Shape path, double strength) {
		for (int i = 4; i >= 1; i--) {
			g.setStroke(new BasicStroke((float) (2 + 4 * i * strength), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g.setColor(alpha(new Color(0xff8a3a), 0.07 * strength));
			g.draw(path);
		}
		g.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g.setColor(alpha(new Color(0x2a0d04), 0.5 * strength));
		g.draw(path);
		g.setStroke(new BasicStroke((float) (1.6 + 1.6 * strength), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 4, new float[]{8, 6}, (float) (14 - phase % 14)));  // dash phase must be >= 0: flows toward the step
		g.setColor(alpha(new Color(0xffb066), 0.45 + 0.5 * strength));
		g.draw(path);
	}

	/** Which items fade: everything outside a focused branch, or what is unrelated to the selection. */
	static final class Dim {
		Set<String> far = Collections.emptySet(), related;
		boolean focus;
		double alphaFor(String id) {
			if (id == null) return 1;
			if (focus) return far.contains(id) ? 0.14 : 1;
			if (related != null) return related.contains(id) ? 1 : 0.3;
			return 1;
		}
	}

	private List<String> selReqs = new ArrayList<>(), selMet = new ArrayList<>(), selDeps = new ArrayList<>();

	private Dim dimming(AscentModel m, AscentLayout L) {
		AscentState S = host.state();
		Dim d = new Dim();
		selReqs = new ArrayList<>();
		selMet = new ArrayList<>();
		selDeps = new ArrayList<>();
		String sel = S.selected;
		if (sel != null && L.at(sel) != null) {
			Track t = m.track(sel);
			if (t != null) {
				for (String gId : t.gatedOpen) if (L.at(gId) != null) selDeps.add(gId);
				for (String gId : t.lockBy) if (L.at(gId) != null) selReqs.add(gId);
			} else {
				for (Req r : m.reqList(sel)) {
					if (L.at(r.id) == null) continue;
					if (r.met) { if (!selMet.contains(r.id) && !selReqs.contains(r.id)) selMet.add(r.id); }
					else if (!selReqs.contains(r.id)) { selReqs.add(r.id); selMet.remove(r.id); }
				}
				for (String dep : m.dependents.getOrDefault(sel, Collections.emptyList())) {
					Node dn = m.node(dep);
					String x = dn != null && "SKILL".equals(dn.kind) ? AscentModel.TRACK + dn.str("skill") : dep;
					if (L.at(x) != null && !selDeps.contains(x)) selDeps.add(x);
				}
			}
		}
		if (S.focus != null) {
			d.focus = true;
			Set<String> far = new HashSet<>();
			for (Item it : L.items) if (it.id != null && !S.focus.set.contains(it.id) && !it.id.equals(m.goalId)) far.add(it.id);
			for (Item it : L.items) if (it.type == AscentLayout.Type.MORE) far.add(it.id);
			d.far = far;
		} else if (sel != null && L.at(sel) != null) {
			Set<String> rel = new HashSet<>(selReqs);
			rel.addAll(selMet);
			rel.addAll(selDeps);
			rel.add(sel);
			if (m.goalId != null) rel.add(m.goalId);
			d.related = rel;
		}
		return d;
	}

	private void paintThreads(Graphics2D g, AscentModel m, AscentLayout L, Dim dim) {
		String sel = host.state().selected;
		double[] P = sel == null ? null : L.at(sel);
		if (P == null) return;
		for (String r : selMet) {
			double[] a = L.at(r);
			g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 4, new float[]{2, 5}, 0));
			g.setColor(alpha(GOLD, 0.45));
			g.draw(curve(a[0], a[1] - 30, P[0], topOf(m, sel, P)));
		}
		for (String r : selReqs) {
			double[] a = L.at(r);
			CubicCurve2D c = curve(a[0], a[1] - 30, P[0], topOf(m, sel, P));
			g.setStroke(new BasicStroke(6.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g.setColor(new Color(13, 8, 4, 140));
			g.draw(c);
			g.setStroke(new BasicStroke(3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g.setColor(alpha(BRONZE_HI, 0.95));
			g.draw(c);
		}
		for (String d0 : selDeps) {
			double[] a = L.at(d0);
			CubicCurve2D c = curve(P[0], P[1] - 32, a[0], topOf(m, d0, a));
			g.setStroke(new BasicStroke(5.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g.setColor(new Color(13, 8, 4, 128));
			g.draw(c);
			g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 4, new float[]{7, 5}, 0));
			g.setColor(alpha(new Color(0xe9d6ad), 0.85));
			g.draw(c);
		}
	}

	// ------------------------------------------------------------------ items

	private void paintItem(Graphics2D g, AscentModel m, AscentLayout L, Item it, Dim dim) {
		Composite c0 = g.getComposite();
		double a = dim.alphaFor(it.id);
		if (a < 1) g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) a));
		switch (it.type) {
			case WAYPOINT: waypoint(g, m, it); break;
			case TRACK: track(g, m, it); break;
			case SUMMIT: summit(g, m, it); break;
			case CAMP: camp(g, it); break;
			case MORE: more(g, it); break;
			case SEAL: case SEAL_TRACK: seal(g, m, it); break;
			case FOLD: pill(g, it.x, it.y, "Fold training", false, new Hit(Hit.Kind.FOLD, it.key, null)); break;
			case LOW_LABEL: lowLabel(g, m, it); break;
			default: break;
		}
		g.setComposite(c0);
	}

	private String leadId() { AscentModel m = host.model(); return host.state().lead(m == null ? null : m.goalId); }

	private void ribbons(Graphics2D g, AscentModel m, String id, double x, double top) {
		boolean sug = id.equals(m.suggestion), lead = id.equals(leadId());
		if (sug) ribbon(g, x, top, "SUGGESTED", new Color(0xb8402a), new Color(0x8a2716), new Color(0xffe9cf), true);
		if (lead) ribbon(g, x, sug ? top - 19 : top, "⌖ YOUR LEAD", new Color(0x2f6b45), new Color(0x1d4a2e), new Color(0xe2f5e6), false);
	}

	private static void ribbon(Graphics2D g, double x, double y, String text, Color top, Color bot, Color ink, boolean glow) {
		Font f = sans(Font.BOLD, 10f);
		if (f.canDisplayUpTo(text) != -1) { f = new Font(Font.SANS_SERIF, Font.BOLD, 10); text = text.replace("⌖ ", ""); }
		FontMetrics fm = g.getFontMetrics(f);
		double w = trackedWidth(fm, text, 1.3f) + 16, h = 15;
		Rectangle2D r = new Rectangle2D.Double(x - w / 2, y - h, w, h);
		if (glow) { g.setColor(alpha(new Color(0xff783c), 0.22)); g.fill(new RoundRectangle2D.Double(r.getX() - 4, r.getY() - 3, w + 8, h + 6, 8, 8)); }
		g.setColor(new Color(0x2a0b06));
		g.fill(poly(r.getX(), r.getMaxY(), r.getX() + 4, r.getMaxY() + 4, r.getX() + 4, r.getMaxY()));
		g.fill(poly(r.getMaxX(), r.getMaxY(), r.getMaxX() - 4, r.getMaxY() + 4, r.getMaxX() - 4, r.getMaxY()));
		g.setPaint(new GradientPaint(0, (float) r.getY(), top, 0, (float) r.getMaxY(), bot));
		g.fill(r);
		g.setFont(f);
		g.setColor(ink);
		drawTracked(g, text, (float) (r.getX() + 8), (float) (r.getMaxY() - 4), 1.3f);
	}

	private void waypoint(Graphics2D g, AscentModel m, Item it) {
		Node n = m.node(it.id);
		if (n == null) return;
		St s = n.st();
		String sel = host.state().selected;
		double x = it.x, y = it.y, r = "MINIQUEST".equals(n.kind) ? 24 : 30;
		boolean ready = s == St.READY, check = "CHECK".equals(n.kind);
		// lantern halo for what is within reach
		if (ready) radial(g, x, y, r + 26, r + 26, new float[]{0.45f, 1f}, new Color[]{alpha(REACH, 0.32), alpha(REACH, 0)});
		Shape face;
		if ("CHOICE".equals(n.kind)) face = poly(x, y - 33, x + 33, y, x, y + 33, x - 33, y);
		else if ("SPELLBOOK".equals(n.kind)) face = new RoundRectangle2D.Double(x - r, y - r, r * 2, r * 2, 26, 26);
		else if ("QUEST_START".equals(n.kind)) {
			Path2D p = new Path2D.Double();
			p.moveTo(x - r, y - r + 8); p.quadTo(x - r, y - r, x - r + 8, y - r); p.lineTo(x + r - 8, y - r); p.quadTo(x + r, y - r, x + r, y - r + 8);
			p.lineTo(x + r, y); p.curveTo(x + r, y + r * 0.55, x + r * 0.55, y + r, x, y + r); p.curveTo(x - r * 0.55, y + r, x - r, y + r * 0.55, x - r, y); p.closePath();
			face = p;
		} else face = new Ellipse2D.Double(x - r, y - r, r * 2, r * 2);
		// drop shadow
		g.setColor(new Color(0, 0, 0, 110));
		g.fill(AffineTransform.getTranslateInstance(0, 4).createTransformedShape(face));
		if (ready) {
			ring(g, face, 7, REACH2);
			ring(g, face, 5, new Color(0xd8efd9));
			ring(g, face, 3, REACH2);
			g.setPaint(new RadialGradientPaint(new Point2D.Double(x - r * 0.2, y - r * 0.35), (float) (r * 1.3), new float[]{0, 0.72f},
				new Color[]{new Color(0xfff6dc), new Color(0xe3c98f)}));
		} else if (s == St.DONE) {
			ring(g, face, 2, new Color(0x5a3e0c));
			g.setPaint(new RadialGradientPaint(new Point2D.Double(x - r * 0.25, y - r * 0.4), (float) (r * 1.2), new float[]{0, 0.45f, 0.85f},
				new Color[]{GOLD_HI, GOLD, GOLD2}));
		} else if (check) {
			ring(g, face, 2, new Color(0x1a242d));
			g.setPaint(new RadialGradientPaint(new Point2D.Double(x - r * 0.2, y - r * 0.3), (float) (r * 1.25), new float[]{0, 0.75f},
				new Color[]{new Color(0x2b3c4c), new Color(0x172129)}));
		} else if ("SPELLBOOK".equals(n.kind)) {
			ring(g, face, 2, new Color(0x6a5c8c));
			g.setPaint(new RadialGradientPaint(new Point2D.Double(x, y), (float) (r * 1.2), new float[]{0, 1}, new Color[]{new Color(0x3a3352), new Color(0x1c1828)}));
		} else {
			ring(g, face, 5.5, new Color(0x6a4f2a));
			ring(g, face, 4, new Color(0x1d140b));
			ring(g, face, 2, BRONZE2);
			g.setPaint(new RadialGradientPaint(new Point2D.Double(x - r * 0.2, y - r * 0.36), (float) (r * 1.25), new float[]{0, 0.72f},
				new Color[]{new Color(0x7d6440), new Color(0x45321e)}));
		}
		g.fill(face);
		if (s == St.UNKNOWN || check) dashedRing(g, face, check ? 4 : 5, SLATE);
		if (n.preview) dashedRing(g, face, 6, VIOLET);
		if (it.id.equals(sel)) { g.setColor(BRONZE_HI); g.setStroke(new BasicStroke(2f)); g.draw(grow(face, 9)); }
		// emblem
		if (check || "CHOICE".equals(n.kind) && s != St.READY) {
			g.setFont(serif(Font.BOLD, 26f));
			g.setColor(check ? new Color(0xb9d3ea) : BRONZE_HI);
			String q = check ? "?" : "⑂";
			if (g.getFont().canDisplayUpTo(q) != -1) q = "Y";
			FontMetrics fm = g.getFontMetrics();
			g.drawString(q, (float) (x - fm.stringWidth(q) / 2.0), (float) (y + fm.getAscent() / 2.0 - 3));
		} else {
			BufferedImage icon = "SPELLBOOK".equals(n.kind) ? host.sprite("SKILL_MAGIC") : "CHOICE".equals(n.kind) ? null : host.sprite("QUEST_TAB");
			int is = (int) (r * 1.07);
			Composite c0 = g.getComposite();
			if (s == St.BLOCKED) g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, ((AlphaComposite) c0).getAlpha() * 0.85f));
			if (icon != null) drawFit(g, icon, (int) (x - is / 2.0), (int) (y - is / 2.0), is);
			else if ("CHOICE".equals(n.kind)) { g.setFont(serif(Font.BOLD, 24f)); g.setColor(INK2); g.drawString("⑂", (float) x - 8, (float) y + 8); }
			g.setComposite(c0);
		}
		// notch: missing count, unverified, preview
		AscentModel.Stats rs = m.reqStats(n);
		int missing = rs.total - rs.met;
		String notch = null;
		Color nc = CRIMSON;
		if (n.preview) { notch = "◆"; nc = VIOLET2; }
		else if (s == St.BLOCKED && missing > 0) notch = String.valueOf(missing);
		else if (s == St.UNKNOWN && !check) { notch = "?"; nc = SLATE2; }
		if (notch != null) {
			Font nf = sans(Font.BOLD, 11f);
			if (nf.canDisplayUpTo(notch) != -1) nf = new Font(Font.SANS_SERIF, Font.BOLD, 11);
			FontMetrics fm = g.getFontMetrics(nf);
			double w = Math.max(20, fm.stringWidth(notch) + 8);
			RoundRectangle2D rr = new RoundRectangle2D.Double(x + r * 0.72 - w / 2 + 5, y + r * 0.62 - 6, w, 20, 20, 20);
			g.setColor(new Color(0x140c06));
			g.fill(grow(rr, 2));
			g.setColor(nc);
			g.fill(rr);
			g.setFont(nf);
			g.setColor(Color.WHITE);
			g.drawString(notch, (float) (rr.getCenterX() - fm.stringWidth(notch) / 2.0), (float) (rr.getY() + 14.5));
		}
		ribbons(g, m, it.id, x, y - r - 8);
		// label plate
		double top = y + r + 5;
		Rectangle2D plate = plate(g, x, top, n.label, m.statusText(n), ready, s == St.UNKNOWN, it.id.equals(sel));
		// level gates
		List<Node> gates = m.openGates(n);
		double gy = plate.getMaxY() + 4;
		if (!gates.isEmpty()) gateRow(g, m, x, gy, gates);
		Rectangle2D hit = new Rectangle2D.Double(x - 72, y - r - 6, 144, plate.getMaxY() - (y - r - 6));
		hits.add(new Hit(Hit.Kind.NODE, it.id, hit));
	}

	private static Shape grow(Shape s, double d) {
		Rectangle2D b = s.getBounds2D();
		if (s instanceof Ellipse2D) return new Ellipse2D.Double(b.getX() - d, b.getY() - d, b.getWidth() + 2 * d, b.getHeight() + 2 * d);
		return new RoundRectangle2D.Double(b.getX() - d, b.getY() - d, b.getWidth() + 2 * d, b.getHeight() + 2 * d, 18 + d, 18 + d);
	}

	private static void ring(Graphics2D g, Shape face, double d, Color c) { g.setColor(c); g.fill(grow(face, d)); }

	private static void dashedRing(Graphics2D g, Shape face, double d, Color c) {
		g.setColor(c);
		g.setStroke(new BasicStroke(2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 4, new float[]{5, 4}, 0));
		g.draw(grow(face, d));
	}

	/** Label plate under a medallion: light vellum for what is within reach, dark for everything else. */
	private Rectangle2D plate(Graphics2D g, double x, double top, String title, String sub, boolean light, boolean unverified, boolean selected) {
		Font tf = serif(Font.BOLD, 14.5f), sf = sans(light ? Font.BOLD : Font.PLAIN, 11.5f);
		FontMetrics tm = g.getFontMetrics(tf), sm = g.getFontMetrics(sf);
		List<String> lines = wrap(title, tm, 128);
		if (lines.size() > 4) { lines = new ArrayList<>(lines.subList(0, 4)); lines.set(3, lines.get(3) + "…"); }
		List<String> subs = wrap(sub, sm, 128);
		int w = 0;
		for (String l : lines) w = Math.max(w, tm.stringWidth(l));
		for (String l : subs) w = Math.max(w, sm.stringWidth(l));
		double pw = w + 16, ph = lines.size() * 17 + subs.size() * 14 + 8;
		RoundRectangle2D r = new RoundRectangle2D.Double(x - pw / 2, top, pw, ph, 6, 6);
		g.setColor(new Color(0, 0, 0, 90));
		g.fill(new RoundRectangle2D.Double(r.getX(), r.getY() + 2, pw, ph, 6, 6));
		if (light) {
			g.setPaint(new GradientPaint(0, (float) top, new Color(0xefdfb8), 0, (float) (top + ph), new Color(0xdcc694)));
			g.fill(r);
			g.setColor(REACH2);
		} else {
			g.setColor(new Color(26, 17, 9, 232));
			g.fill(r);
			g.setColor(alpha(BRONZE, 0.45));
		}
		if (selected) { g.setColor(BRONZE_HI); g.setStroke(new BasicStroke(2f)); } else g.setStroke(new BasicStroke(1f));
		g.draw(r);
		double y = top + 4 + tm.getAscent();
		g.setFont(tf);
		g.setColor(light ? new Color(0x1f150b) : new Color(0xead8b0));
		for (String l : lines) { g.drawString(l, (float) (x - tm.stringWidth(l) / 2.0), (float) y); y += 17; }
		y += -17 + 14 + 1;
		g.setFont(sf);
		g.setColor(light ? new Color(0x1f5a37) : unverified ? new Color(0x9cc0de) : new Color(0xd6bd8e));
		for (String l : subs) { g.drawString(l, (float) (x - sm.stringWidth(l) / 2.0), (float) y); y += 14; }
		return r.getBounds2D();
	}

	private void gateRow(Graphics2D g, AscentModel m, double x, double y, List<Node> gates) {
		Font f = sans(Font.BOLD, 11f);
		FontMetrics fm = g.getFontMetrics(f);
		List<double[]> widths = new ArrayList<>();
		List<String> texts = new ArrayList<>();
		List<BufferedImage> icons = new ArrayList<>();
		List<Boolean> locks = new ArrayList<>();
		int shown = Math.min(3, gates.size());
		for (int i = 0; i < shown; i++) {
			Node gt = gates.get(i);
			String t;
			BufferedImage ic;
			boolean lock = false;
			if ("QUEST_POINTS".equals(gt.kind)) { t = gt.num("need") + " QP"; ic = host.sprite("QUEST_TAB"); }
			else { t = String.valueOf(gt.num("level")); ic = host.sprite("SKILL_" + gt.str("skill")); Track tr = m.tracks.get(gt.str("skill")); lock = tr != null && tr.locked(); }
			texts.add(t); icons.add(ic); locks.add(lock);
			widths.add(new double[]{fm.stringWidth(t) + 26});
		}
		if (gates.size() > 3) { texts.add("+" + (gates.size() - 3)); icons.add(null); locks.add(false); widths.add(new double[]{fm.stringWidth("+" + (gates.size() - 3)) + 12}); }
		double total = -3;
		for (double[] w : widths) total += w[0] + 3;
		double cx = x - total / 2;
		for (int i = 0; i < texts.size(); i++) {
			double w = widths.get(i)[0];
			RoundRectangle2D r = new RoundRectangle2D.Double(cx, y, w, 18, 18, 18);
			g.setColor(new Color(0, 0, 0, 120));
			g.fill(new RoundRectangle2D.Double(cx, y + 1.5, w, 18, 18, 18));
			g.setColor(new Color(0xead9b2));
			g.fill(r);
			g.setColor(CRIMSON);
			g.setStroke(locks.get(i) ? new BasicStroke(1.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 4, new float[]{3, 2}, 0) : new BasicStroke(1.5f));
			g.draw(r);
			double tx2 = cx + 6;
			if (icons.get(i) != null) { drawFit(g, icons.get(i), (int) cx + 2, (int) y + 1, 16); tx2 = cx + 20; }
			g.setFont(f);
			g.setColor(new Color(0x7e2312));
			g.drawString(texts.get(i), (float) tx2, (float) (y + 13));
			cx += w + 3;
		}
	}

	private void track(Graphics2D g, AscentModel m, Item it) {
		Track t = m.track(it.id);
		if (t == null) return;
		double x = it.x, y = it.y;
		boolean pvMet = t.done && t.preview, lock = t.locked() && !pvMet, sel = it.id.equals(host.state().selected);
		Path2D flag = poly(x - 23, y - 26, x + 23, y - 26, x + 23, y + 17.7, x, y + 30, x - 23, y + 17.7);
		// glow
		if (it.id.equals(m.suggestion)) radial(g, x, y, 46, 50, new float[]{0.3f, 1}, new Color[]{alpha(EMBER, 0.5), alpha(EMBER, 0)});
		else if (pvMet) radial(g, x, y, 42, 46, new float[]{0.3f, 1}, new Color[]{alpha(VIOLET, 0.45), alpha(VIOLET, 0)});
		else if (!lock) radial(g, x, y, 40, 44, new float[]{0.3f, 1}, new Color[]{alpha(REACH, 0.3), alpha(REACH, 0)});
		g.setColor(new Color(0, 0, 0, 120));
		g.fill(AffineTransform.getTranslateInstance(0, 3).createTransformedShape(flag));
		g.setPaint(lock ? new GradientPaint(0, (float) y - 26, new Color(0x5a4630), 0, (float) y + 30, new Color(0x3a2a19))
			: new GradientPaint(0, (float) y - 26, new Color(0xf3e3bd), 0, (float) y + 30, new Color(0xd4b77e)));
		g.fill(flag);
		Shape clip = g.getClip();
		g.clip(flag);
		g.setStroke(new BasicStroke(sel ? 6f : lock ? 4f : 6f));
		g.setColor(sel ? BRONZE_HI : pvMet ? VIOLET2 : lock ? new Color(0x7a5d38) : REACH2);
		g.draw(flag);
		g.setClip(clip);
		BufferedImage ic = host.sprite("SKILL_" + t.skill);
		if (ic != null) {
			Composite c0 = g.getComposite();
			if (lock) g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, ((AlphaComposite) c0).getAlpha() * 0.6f));
			drawFit(g, ic, (int) x - 13, (int) y - 17, 26);
			g.setComposite(c0);
		}
		ribbons(g, m, it.id, x, y - 30);
		String lv = pvMet ? "◆ " + t.previewLevel + " preview" : t.shown + " → " + t.target + (t.preview ? " ◆" : "");
		Font lf = sans(Font.BOLD, 12.5f);
		if (lf.canDisplayUpTo(lv) != -1) lf = new Font(Font.SANS_SERIF, Font.BOLD, 12).deriveFont(12.5f);
		FontMetrics fm = g.getFontMetrics(lf);
		double pw = fm.stringWidth(lv) + 14, py = y + 35;
		RoundRectangle2D pr = new RoundRectangle2D.Double(x - pw / 2, py, pw, 18, 6, 6);
		g.setColor(new Color(20, 13, 7, 220));
		g.fill(pr);
		g.setColor(sel ? BRONZE_HI : pvMet ? VIOLET2 : alpha(BRONZE, 0.3));
		g.setStroke(new BasicStroke(sel ? 2f : 1f));
		g.draw(pr);
		g.setFont(lf);
		if (pvMet) { g.setColor(new Color(0xe6d6f6)); g.drawString(lv, (float) (x - pw / 2 + 7), (float) (py + 13.5)); }
		else {
			String a = t.shown + " → ", b = String.valueOf(t.target);
			float sx = (float) (x - pw / 2 + 7);
			g.setColor(new Color(0xecdcb6));
			g.drawString(a, sx, (float) (py + 13.5));
			g.setColor(new Color(0xf19a78));
			g.drawString(b + (t.preview ? " ◆" : ""), sx + fm.stringWidth(a), (float) (py + 13.5));
		}
		double by = py + 22;
		g.setColor(new Color(0x1a110a));
		g.fill(new RoundRectangle2D.Double(x - 42, by, 84, 5, 5, 5));
		double pct = pvMet ? 1 : Math.min(1, t.target == 0 ? 1 : (double) t.shown / t.target);
		if (pct > 0) {
			g.setPaint(pvMet ? new GradientPaint(0, 0, VIOLET2, 0, 0, VIOLET) : new GradientPaint((float) (x - 42), 0, BRONZE2, (float) (x + 42), 0, BRONZE_HI));
			g.fill(new RoundRectangle2D.Double(x - 42, by, 84 * pct, 5, 5, 5));
		}
		g.setColor(alpha(BRONZE, 0.35));
		g.setStroke(new BasicStroke(1f));
		g.draw(new RoundRectangle2D.Double(x - 42, by, 84, 5, 5, 5));
		g.setFont(sans(Font.PLAIN, 11.5f));
		String nm = (lock ? "Locked · " : "") + AscentModel.title(t.skill);
		FontMetrics nm2 = g.getFontMetrics();
		g.setColor(new Color(0, 0, 0, 160));
		g.drawString(nm, (float) (x - nm2.stringWidth(nm) / 2.0 + 1), (float) (by + 19));
		g.setColor(lock ? MAPINK2 : new Color(0xdcc69c));
		g.drawString(nm, (float) (x - nm2.stringWidth(nm) / 2.0), (float) (by + 18));
		hits.add(new Hit(Hit.Kind.NODE, it.id, new Rectangle2D.Double(x - 50, y - 30, 100, by + 22 - (y - 30))));
	}

	private void summit(Graphics2D g, AscentModel m, Item it) {
		Node n = m.goal;
		if (n == null) return;
		double x = it.x, y = it.y;
		boolean done = n.st() == St.DONE, sel = it.id.equals(host.state().selected);
		Path2D crest = poly(x, y - 104, x + 52, y - 87, x + 52, y - 32, x, y + 16, x - 52, y - 32, x - 52, y - 87);
		radial(g, x, y - 44, 80, 90, new float[]{0.2f, 1}, new Color[]{alpha(done ? GOLD : CRIMSON, 0.45), alpha(done ? GOLD : CRIMSON, 0)});
		g.setColor(new Color(0, 0, 0, 150));
		g.fill(AffineTransform.getTranslateInstance(0, 6).createTransformedShape(crest));
		g.setPaint(new GradientPaint((float) (x - 52), (float) (y - 104), new Color(0xc8964f), (float) (x + 52), (float) (y + 16), new Color(0x5c4322)));
		g.fill(crest);
		Path2D inner = poly(x, y - 98, x + 47, y - 83, x + 47, y - 35, x, y + 10, x - 47, y - 35, x - 47, y - 83);
		g.setPaint(done ? new GradientPaint((float) (x - 47), (float) (y - 98), GOLD_HI, (float) (x + 47), (float) (y + 10), GOLD2)
			: new GradientPaint((float) (x - 47), (float) (y - 98), CRIMSON, (float) (x + 47), (float) (y + 10), new Color(0x4a130b)));
		g.fill(inner);
		BufferedImage ic = host.sprite("QUEST_TAB");
		if (ic != null) drawFit(g, ic, (int) x - 24, (int) y - 72, 48);
		String[] nm = AscentModel.splitGoal(n.label);
		Font tf = serif(Font.BOLD, 25f), sf = serif(Font.ITALIC, 14f);
		FontMetrics tm = g.getFontMetrics(tf), sm = g.getFontMetrics(sf);
		double w = Math.max(tm.stringWidth(nm[0]), nm[1].isEmpty() ? 0 : sm.stringWidth(nm[1])) + 28, h = nm[1].isEmpty() ? 38 : 56, ty = y + 26;
		RoundRectangle2D tr = new RoundRectangle2D.Double(x - w / 2, ty, w, h, 6, 6);
		g.setColor(new Color(16, 10, 5, 220));
		g.fill(tr);
		g.setColor(sel ? BRONZE_HI : alpha(BRONZE, 0.45));
		g.setStroke(new BasicStroke(sel ? 2f : 1f));
		g.draw(tr);
		g.setFont(tf);
		g.setColor(new Color(0xf3e3bd));
		g.drawString(nm[0], (float) (x - tm.stringWidth(nm[0]) / 2.0), (float) (ty + 28));
		if (!nm[1].isEmpty()) { g.setFont(sf); g.setColor(MAPINK2); g.drawString(nm[1], (float) (x - sm.stringWidth(nm[1]) / 2.0), (float) (ty + 47)); }
		AscentModel.Stats rs = m.reqStats(n);
		String meta = done ? "Summit reached" : n.st() == St.READY ? "All start requirements met" + (n.preview ? " (preview)" : "") : rs.met + " of " + rs.total + " start requirements met";
		String diff = n.str("difficulty");
		if (diff != null) meta = AscentModel.title(diff) + " · " + meta;
		g.setFont(sans(Font.PLAIN, 12.5f));
		FontMetrics mm = g.getFontMetrics();
		double mw = mm.stringWidth(meta) + 18, my = ty + h + 7;
		g.setColor(new Color(16, 10, 5, 205));
		g.fill(new RoundRectangle2D.Double(x - mw / 2, my, mw, 20, 6, 6));
		g.setColor(MAPINK2);
		g.drawString(meta, (float) (x - mm.stringWidth(meta) / 2.0), (float) (my + 14.5));
		hits.add(new Hit(Hit.Kind.NODE, it.id, new Rectangle2D.Double(x - Math.max(60, w / 2), y - 108, Math.max(120, w), my + 20 - (y - 108))));
		int rw = n.unlocks.size();
		if (rw > 0) {
			String sp = rw + " rewards beyond the summit";
			g.setFont(sans(Font.PLAIN, 12.5f));
			FontMetrics fm = g.getFontMetrics();
			double sw = fm.stringWidth(sp) + 22, sx = x + 235 - sw / 2, sy = y - 72;
			RoundRectangle2D r = new RoundRectangle2D.Double(sx, sy, sw, 26, 26, 26);
			g.setColor(new Color(16, 10, 5, 220));
			g.fill(r);
			g.setColor(BRONZE2);
			g.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 4, new float[]{4, 3}, 0));
			g.draw(r);
			g.setColor(MAPINK);
			g.drawString(sp, (float) (sx + 11), (float) (sy + 17.5));
			hits.add(new Hit(Hit.Kind.SPOILS, it.id, r.getBounds2D()));
		}
	}

	private void camp(Graphics2D g, Item it) {
		double x = it.x, y = it.y;
		double flick = 1 + 0.06 * Math.sin(phase * 0.21) + 0.03 * Math.sin(phase * 0.53);
		radial(g, x, y, 35 * flick, 35 * flick, new float[]{0, 0.3f, 0.55f, 0.72f},
			new Color[]{new Color(255, 226, 160, 240), new Color(255, 155, 69, 178), new Color(210, 86, 42, 64), new Color(210, 86, 42, 0)});
		BufferedImage fire = host.sprite("SKILL_FIREMAKING");
		if (fire != null) drawFit(g, fire, (int) x - 18, (int) y - 18, 36);
		String here = "YOU ARE HERE";
		Font f = sans(Font.BOLD, 11f);
		FontMetrics fm = g.getFontMetrics(f);
		double w = trackedWidth(fm, here, 2.6f) + 22, py = y + 40;
		radial(g, x, py + 10, w * 0.7, 20, new float[]{0, 1}, new Color[]{alpha(EMBER, 0.3), alpha(EMBER, 0)});
		RoundRectangle2D r = new RoundRectangle2D.Double(x - w / 2, py, w, 22, 3, 3);
		g.setPaint(new GradientPaint(0, (float) py, new Color(0x2a1a0e), 0, (float) py + 22, new Color(0x160d06)));
		g.fill(r);
		g.setColor(BRONZE2);
		g.setStroke(new BasicStroke(1f));
		g.draw(r);
		g.setFont(f);
		g.setColor(new Color(0xffe9c6));
		drawTracked(g, here, (float) (x - w / 2 + 11), (float) (py + 15.5), 2.6f);
	}

	/** Screen bounds of the animated parts (camp fire and the ember trail), for cheap partial repaints. */
	Rectangle animatedBounds() {
		AscentLayout L = host.atlasLayout();
		AscentModel m = host.model();
		if (L == null || m == null) return null;
		double x0 = L.cx - 60, x1 = L.cx + 60, y0 = L.campY - 60, y1 = L.campY + 70;
		if (m.suggestion != null && L.at(m.suggestion) != null) {
			double[] p = L.at(m.suggestion);
			x0 = Math.min(x0, p[0] - 20); x1 = Math.max(x1, p[0] + 20); y0 = Math.min(y0, p[1] - 40);
			List<String> up = m.leadsTo(m.suggestion);
			if (!up.isEmpty() && L.at(up.get(0)) != null) { double[] q = L.at(up.get(0)); x0 = Math.min(x0, q[0] - 20); x1 = Math.max(x1, q[0] + 20); y0 = Math.min(y0, q[1]); }
		}
		return screen(new Rectangle2D.Double(x0, y0, x1 - x0, y1 - y0));
	}

	private void more(Graphics2D g, Item it) {
		double x = it.x, y = it.y;
		Ellipse2D c = new Ellipse2D.Double(x - 29, y - 29, 58, 58);
		g.setColor(new Color(20, 13, 7, 200));
		g.fill(c);
		g.setColor(BRONZE);
		g.setStroke(new BasicStroke(2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 4, new float[]{5, 4}, 0));
		g.draw(c);
		g.setFont(serif(Font.BOLD, 16f));
		g.setColor(BRONZE_HI);
		String n = "+" + it.count;
		FontMetrics fm = g.getFontMetrics();
		g.drawString(n, (float) (x - fm.stringWidth(n) / 2.0), (float) (y + 6));
		String line = it.count + (" more " + ("train".equals(it.key) ? "skills to train" : "0".equals(it.key) ? "within reach" : "on this leg"));
		g.setFont(sans(Font.PLAIN, 12f));
		FontMetrics lm = g.getFontMetrics();
		double w = Math.max(lm.stringWidth(line), lm.stringWidth("Show all")) + 16, ty = y + 34;
		RoundRectangle2D r = new RoundRectangle2D.Double(x - w / 2, ty, w, 36, 6, 6);
		g.setColor(new Color(20, 13, 7, 215));
		g.fill(r);
		g.setColor(alpha(BRONZE, 0.3));
		g.setStroke(new BasicStroke(1f));
		g.draw(r);
		g.setColor(MAPINK2);
		g.drawString(line, (float) (x - lm.stringWidth(line) / 2.0), (float) (ty + 14));
		g.setColor(BRONZE_HI);
		float sx = (float) (x - lm.stringWidth("Show all") / 2.0);
		g.drawString("Show all", sx, (float) (ty + 29));
		g.fill(new Rectangle2D.Double(sx, ty + 31, lm.stringWidth("Show all"), 1));
		hits.add(new Hit(Hit.Kind.MORE, it.key, new Rectangle2D.Double(x - Math.max(30, w / 2), y - 30, Math.max(60, w), 100)));
	}

	private void seal(Graphics2D g, AscentModel m, Item it) {
		double x = it.x, y = it.y + 22;
		boolean pv = false;
		String name;
		BufferedImage ic;
		if (it.type == AscentLayout.Type.SEAL) {
			Node n = m.node(it.id);
			if (n == null) return;
			pv = n.preview;
			name = n.label;
			ic = "SPELLBOOK".equals(n.kind) ? host.sprite("SKILL_MAGIC") : "CHECK".equals(n.kind) ? null : host.sprite("QUEST_TAB");
		} else {
			Track t = m.track(it.id);
			if (t == null) return;
			name = AscentModel.title(t.skill) + " " + t.target;
			ic = host.sprite("SKILL_" + t.skill);
		}
		Path2D wax = new Path2D.Double();
		for (int i = 0; i < 24; i++) {
			double a = Math.PI * 2 * i / 24 - Math.PI / 2, rr = i % 2 == 0 ? 21 : 18.5;
			if (i == 0) wax.moveTo(x + Math.cos(a) * rr, y + Math.sin(a) * rr); else wax.lineTo(x + Math.cos(a) * rr, y + Math.sin(a) * rr);
		}
		wax.closePath();
		g.setColor(new Color(0, 0, 0, 110));
		g.fill(AffineTransform.getTranslateInstance(0, 2).createTransformedShape(wax));
		g.setPaint(new RadialGradientPaint(new Point2D.Double(x - 5, y - 8), 26f, new float[]{0, 0.45f, 0.85f},
			pv ? new Color[]{new Color(0xe6d6f6), VIOLET, VIOLET2} : new Color[]{GOLD_HI, GOLD, GOLD2}));
		g.fill(wax);
		g.setColor(alpha(pv ? VIOLET2 : new Color(0x5a3e0c), 0.55));
		g.setStroke(new BasicStroke(1.5f));
		g.draw(new Ellipse2D.Double(x - 15, y - 15, 30, 30));
		if (ic != null) drawFit(g, ic, (int) x - 11, (int) y - 11, 22);
		String ck = pv ? "◆" : "✓";
		g.setColor(new Color(0x2a1a08));
		g.fill(new Ellipse2D.Double(x + 9, y - 25, 16, 16));
		g.setColor(pv ? VIOLET2 : GOLD2);
		g.draw(new Ellipse2D.Double(x + 9, y - 25, 16, 16));
		Font cf = sans(Font.BOLD, 10f);
		if (cf.canDisplayUpTo(ck) != -1) cf = new Font(Font.SANS_SERIF, Font.BOLD, 10);
		g.setFont(cf);
		g.setColor(pv ? new Color(0xe6d6f6) : GOLD_HI);
		g.drawString(ck, (float) (x + 17 - g.getFontMetrics().stringWidth(ck) / 2.0), (float) (y - 13.5));
		Font nf = serif(Font.PLAIN, 12.5f);
		FontMetrics fm = g.getFontMetrics(nf);
		List<String> ls = wrap(name + (pv ? " · preview" : ""), fm, 104);
		if (ls.size() > 2) { ls = new ArrayList<>(ls.subList(0, 2)); ls.set(1, ls.get(1) + "…"); }
		int w = 0;
		for (String l : ls) w = Math.max(w, fm.stringWidth(l));
		double py = y + 26, ph = ls.size() * 14 + 5;
		RoundRectangle2D r = new RoundRectangle2D.Double(x - w / 2.0 - 6, py, w + 12, ph, 6, 6);
		g.setColor(new Color(20, 13, 7, 200));
		g.fill(r);
		if (it.id.equals(host.state().selected)) { g.setColor(BRONZE_HI); g.setStroke(new BasicStroke(2f)); g.draw(r); }
		g.setFont(nf);
		g.setColor(pv ? new Color(0xd9c6f0) : new Color(0xe6d1a1));
		double ly = py + 12;
		for (String l : ls) { g.drawString(l, (float) (x - fm.stringWidth(l) / 2.0), (float) ly); ly += 14; }
		hits.add(new Hit(Hit.Kind.NODE, it.id, new Rectangle2D.Double(x - 56, y - 26, 112, py + ph - (y - 26))));
	}

	private void lowLabel(Graphics2D g, AscentModel m, Item it) {
		double x = it.x, y = it.y;
		g.setFont(serif(Font.BOLD, 20f));
		FontMetrics fm = g.getFontMetrics();
		outlined(g, "The road behind", x - fm.stringWidth("The road behind") / 2.0, y - 6, new Color(0xead6a8));
		String sub = it.count + (it.count == 1 ? " accomplishment" : " accomplishments") + " on this journey already behind you";
		g.setFont(sans(Font.PLAIN, 12.5f));
		FontMetrics sm = g.getFontMetrics();
		g.setColor(MAPINK2);
		g.drawString(sub, (float) (x - sm.stringWidth(sub) / 2.0), (float) (y + 14));
		if (!"open".equals(it.key) && !"0".equals(it.key)) pill(g, x, y + 36, "Walk the whole road · " + it.key + " more", true, new Hit(Hit.Kind.ROAD_OPEN, null, null));
		else if ("open".equals(it.key) && !m.summitReached()) pill(g, x, y + 36, "Fold the road", true, new Hit(Hit.Kind.ROAD_FOLD, null, null));
	}

	/** A small leather pill button drawn on the map; centred on x when {@code centred}, else left-aligned. */
	private void pill(Graphics2D g, double x, double y, String text, boolean centred, Hit proto) {
		g.setFont(sans(Font.PLAIN, 12.5f));
		FontMetrics fm = g.getFontMetrics();
		double w = fm.stringWidth(text) + 24, h = 26, rx = centred ? x - w / 2 : x;
		RoundRectangle2D r = new RoundRectangle2D.Double(rx, y - h / 2, w, h, h, h);
		g.setColor(new Color(20, 13, 7, 225));
		g.fill(r);
		g.setColor(BRONZE2);
		g.setStroke(new BasicStroke(1f));
		g.draw(r);
		g.setColor(MAPINK);
		g.drawString(text, (float) (rx + 12), (float) (y + 4.5));
		hits.add(new Hit(proto.kind, proto.id, r.getBounds2D()));
	}

	private void paintFogLabel(Graphics2D g, AscentModel m, AscentLayout L) {
		AscentLayout.Fog f = L.fog;
		double x = L.cx, y = (f.y0 + f.y1) / 2 - 30;
		int quests = 0, unv = 0;
		for (String id : f.ids) { Node n = m.node(id); if (n == null) continue; if ("QUEST".equals(n.kind) || "MINIQUEST".equals(n.kind)) quests++; if (n.st() == St.UNKNOWN) unv++; }
		g.setFont(serif(Font.BOLD, 22f));
		FontMetrics fm = g.getFontMetrics();
		outlined(g, "Uncharted country", x - fm.stringWidth("Uncharted country") / 2.0, y, new Color(0xe6d2a6));
		String p = f.legs + (f.legs > 1 ? " more legs lie" : " more leg lies") + " beyond the firelight: " + f.ids.size() + (f.ids.size() == 1 ? " waypoint" : " waypoints")
			+ (quests > 0 ? ", " + quests + " of them quests" : "") + (unv > 0 ? ", " + unv + " unverified" : "") + ". Nothing here is dropped. Scout when you're curious, or search the Ledger.";
		g.setFont(sans(Font.PLAIN, 13f));
		FontMetrics pm = g.getFontMetrics();
		double ly = y + 24;
		for (String l : wrap(p, pm, 480)) {
			g.setColor(new Color(0, 0, 0, 170));
			g.drawString(l, (float) (x - pm.stringWidth(l) / 2.0 + 1), (float) ly + 1);
			g.setColor(MAPINK2);
			g.drawString(l, (float) (x - pm.stringWidth(l) / 2.0), (float) ly);
			ly += 18;
		}
		// two buttons side by side
		String a = "☁ Scout the next leg", b = "Reveal the whole climb";
		g.setFont(sans(Font.BOLD, 13f));
		FontMetrics bm = g.getFontMetrics();
		if (bm.getFont().canDisplayUpTo(a) != -1) a = "Scout the next leg";
		double aw = bm.stringWidth(a) + 26, bw = bm.stringWidth(b) + 26, total = aw + bw + 8, bx = x - total / 2, by = ly + 6;
		RoundRectangle2D ra = new RoundRectangle2D.Double(bx, by, aw, 32, 10, 10), rb = new RoundRectangle2D.Double(bx + aw + 8, by, bw, 32, 10, 10);
		g.setPaint(new GradientPaint(0, (float) by, new Color(0xc99a55), 0, (float) by + 32, new Color(0x8f6730)));
		g.fill(ra);
		g.setColor(BRONZE_HI);
		g.draw(ra);
		g.setColor(new Color(0x1a0f06));
		g.drawString(a, (float) (bx + 13), (float) (by + 21));
		g.setColor(new Color(20, 13, 8, 200));
		g.fill(rb);
		g.setColor(BRONZE2);
		g.draw(rb);
		g.setFont(sans(Font.PLAIN, 13f));
		g.setColor(MAPINK);
		g.drawString(b, (float) (bx + aw + 8 + 13), (float) (by + 21));
		hits.add(new Hit(Hit.Kind.SCOUT, null, ra.getBounds2D()));
		hits.add(new Hit(Hit.Kind.SCOUT_ALL, null, rb.getBounds2D()));
	}

}
