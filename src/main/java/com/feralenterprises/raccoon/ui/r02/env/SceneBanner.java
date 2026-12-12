package com.feralenterprises.raccoon.ui.r02.env;

import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.r02.R02Look;
import com.feralenterprises.raccoon.ui.r02.paint.R02Styles;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.swing.JComponent;

/**
 * Burrow of Legends (Project Firefly direction): a framed painting of a Gielinor location at the top of a page, from
 * the construction kit already in the art pack. The camera drifts slowly across it and ambient particles (fireflies,
 * pollen, marsh wisps, embers) play over it on the shared clock; reduced motion holds the first frame. Decorative only:
 * no data, no focus, no accessible text beyond the location name.
 */
public final class SceneBanner extends JComponent implements HeightForWidth {
	public static final int HEIGHT = 88;

	/** One page's location: art name, caption, ambient effect and its colour. */
	public static final class Location {
		final String art, caption;
		final Environment.Ambient ambient;
		final Color glint;

		Location(String art, String caption, Environment.Ambient ambient, Color glint) {
			this.art = art; this.caption = caption; this.ambient = ambient; this.glint = glint;
		}
	}

	private static final Color FIREFLY = new Color(0xffd982), POLLEN = new Color(0xfff2b0), MARSH = new Color(0xb9e3b0),
		CAVE = new Color(0x7dff8a), EMBER = new Color(0xffb15a);

	/** Route id to location. Outfitter and Current Activity keep their own encounter heroes; Friends its burrow. */
	public static final Map<String, Location> BY_ROUTE;
	static {
		Map<String, Location> m = new LinkedHashMap<>();
		m.put("home", new Location("PR-014_lumbridge_approach", "Lumbridge", Environment.Ambient.MOTES, FIREFLY));
		m.put("pathfinder", new Location("PR-026_adventurer_camp", "Adventurers' Camp", Environment.Ambient.EMBERS, EMBER));
		m.put("files", new Location("PR-013_varrock_square", "Varrock Square", Environment.Ambient.MOTES, FIREFLY));
		m.put("bank", new Location("PR-023_mining_tunnel", "Dwarven Mine", Environment.Ambient.SPORES, POLLEN));
		m.put("quests", new Location("PR-016_falador_gardens", "Falador Park", Environment.Ambient.SPORES, POLLEN));
		m.put("chronicle", new Location("PR-024_slayer_cave", "Slayer Cave", Environment.Ambient.WISPS, CAVE));
		m.put("bounties", new Location("PR-022_morytania_swamp", "Mort Myre Swamp", Environment.Ambient.WISPS, MARSH));
		m.put("tools", new Location("PR-017_gnome_stronghold", "Tree Gnome Stronghold", Environment.Ambient.MOTES, FIREFLY));
		m.put("xpstash", new Location("PR-027_port_sarim_docks", "Port Sarim", Environment.Ambient.MOTES, FIREFLY));
		m.put("capture", new Location("SIG-03_burrow_entrance", "The Burrow", Environment.Ambient.MOTES, FIREFLY));
		m.put("settings", new Location("SIG-03_burrow_entrance", "The Burrow", Environment.Ambient.MOTES, FIREFLY));
		BY_ROUTE = Collections.unmodifiableMap(m);
	}

	private final UiContext ui;
	private final Location where;

	public SceneBanner(UiContext ui, Location where) {
		this.ui = ui;
		this.where = where;
		setOpaque(false);
		setName("scene-banner");
		R02Look look = R02Look.of(ui);
		if (look != null) look.skin.art.addListener(n -> { if (where.art.equals(n)) repaint(); });
		Motion.animate(this, ui, null);
	}

	@Override public int heightForWidth(int width) { return HEIGHT; }

	@Override
	public javax.accessibility.AccessibleContext getAccessibleContext() {
		if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {
			@Override public javax.accessibility.AccessibleRole getAccessibleRole() { return javax.accessibility.AccessibleRole.ICON; }
			@Override public String getAccessibleName() { return where.caption; }
		};
		return accessibleContext;
	}

	@Override public Dimension getPreferredSize() { return new Dimension(213, HEIGHT); }

	@Override
	protected void paintComponent(Graphics g0) {
		R02Look look = R02Look.of(ui);
		if (look == null) return;
		Graphics2D g = com.feralenterprises.raccoon.ui.paint.Paints.prepare(g0);
		int w = getWidth(), h = getHeight();
		double t = Motion.seconds(ui);
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.clipRect(0, 0, w, h);
		g.setColor(new Color(18, 14, 10));
		g.fillRect(0, 0, w, h);
		BufferedImage art = look.skin.image(where.art);
		if (art != null) {
			// Cover the banner with a little headroom, then drift slowly side to side (a storybook camera).
			double s = Math.max((w + 10) / (double) art.getWidth(), (h + 6) / (double) art.getHeight());
			int dw = (int) Math.ceil(art.getWidth() * s), dh = (int) Math.ceil(art.getHeight() * s);
			double drift = (dw - w) / 2.0 * Math.sin(2 * Math.PI * t / 24.0);
			int x = (int) Math.round((w - dw) / 2.0 + drift), y = (int) Math.round((h - dh) * 0.45);
			g.drawImage(art, x, y, dw, dh, null);
		}
		// Warm light from above, dusk at the foot (caption sits on it).
		g.setPaint(new GradientPaint(0, 0, new Color(255, 200, 120, 34), 0, h * 0.5f, new Color(255, 200, 120, 0)));
		g.fillRect(0, 0, w, h);
		g.setPaint(new GradientPaint(0, h * 0.5f, new Color(10, 7, 4, 0), 0, h, new Color(10, 7, 4, 200)));
		g.fillRect(0, 0, w, h);
		if (!Motion.still(ui)) Ambient.paint(g, where.ambient, new Rectangle2D.Double(0, 0, w, h), t, where.glint);
		g.setComposite(AlphaComposite.SrcOver);
		paintCaption(g, look, w, h);
		R02Styles.ingameFrame(g, w, h, 3);
		R02Styles.BRACKETS.paint(g, new Rectangle2D.Double(2, 2, w - 4, h - 4), look.skin.images());
		g.dispose();
	}

	private void paintCaption(Graphics2D g, R02Look look, int w, int h) {
		Font f = look.skin.type.font(com.feralenterprises.raccoon.ui.r02.type.TypeRole.SUMMARY_HEAD);
		g.setFont(f);
		FontMetrics fm = g.getFontMetrics();
		int x = 10, y = h - 9;
		// Gold-leaf rule under the name, fading out to the right.
		int rw = Math.min(w - 20, fm.stringWidth(where.caption) + 24);
		g.setPaint(new GradientPaint(x, 0, new Color(226, 184, 92, 230), x + rw, 0, new Color(226, 184, 92, 0)));
		g.fillRect(x, y + 3, rw, 1);
		g.setColor(R02Styles.OSRS_SHADOW);
		g.drawString(where.caption, x + 1, y + 1);
		g.setColor(R02Styles.OSRS_ORANGE);
		g.drawString(where.caption, x, y);
	}
}
