package com.feralenterprises.raccoon.ui.shell;

import com.feralenterprises.raccoon.ui.r02.R02Look;
import java.awt.Color;
import java.awt.Component;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.TexturePaint;
import java.awt.image.BufferedImage;
import javax.swing.SwingUtilities;

/** Use the owning page, never the selected tab. Cached pages keep their own skin. */
public final class Lantern {
	public static final Color GOLD = new Color(0xffcf57);
	private Lantern() { }

	public static boolean active(Component c) {
		PageHost page = (PageHost) SwingUtilities.getAncestorOfClass(PageHost.class, c);
		return page != null && page.lantern();
	}

	static void window(Graphics graphics, R02Look look, int w, int h) {
		if (w <= 0 || h <= 0 || !graphics.hitClip(0, 0, w, h)) return;
		Graphics2D g = (Graphics2D) graphics.create();
		g.clipRect(0, 0, w, h);
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		int full = Math.max(h, w / 3);
		g.drawImage(look.skin.image("lantern-window"), 0, (h - full) / 2, w, full, null);
		g.setPaint(new GradientPaint(0, h - 9, new Color(0x00130b06, true), 0, h, new Color(0x18100b)));
		g.fillRect(0, h - 9, w, 9);
		g.dispose();
	}

	/** Fixed-scale masonry under a warm wash and a stepped brass rim. */
	public static void panel(Graphics graphics, R02Look look, int w, int h, int band) {
		Graphics2D g = (Graphics2D) graphics.create();
		if (look.waystation != null && look.waystation.ready()) {
			g.clip(new java.awt.geom.RoundRectangle2D.Float(0, 0, w, h, 6, 6));
			look.waystation.pageBacking(g, 0, 0, w, h);
			g.setColor(new Color(0, 0, 0, 54)); g.fillRect(0, 0, w, h);
			if (band > 0) {
				g.setPaint(new GradientPaint(0, 0, new Color(0x3d3425), 0, Math.max(1, band), new Color(0x251f18)));
				g.fillRect(1, 1, Math.max(0, w - 2), Math.max(0, band - 1));
				g.setColor(new Color(0x746347)); g.drawLine(2, band, w - 3, band);
			}
			g.setColor(new Color(0x75664e)); g.drawRoundRect(0, 0, w - 1, h - 1, 6, 6);
			g.dispose(); return;
		}
		g.setColor(new Color(0x140e0a));
		g.fillRoundRect(0, 0, w, h, 12, 12);
		BufferedImage stone = look.skin.image("PR-028_weathered_fieldstone");
		if (stone != null) {
			g.setPaint(new TexturePaint(stone, new Rectangle(0, 0, 140, 140)));
			g.fillRoundRect(1, 1, w - 2, h - 2, 10, 10);
		}
		g.setPaint(new GradientPaint(0, 0, new Color(0xe3463020, true), 0, h, new Color(0xef231911, true)));
		g.fillRoundRect(2, 2, w - 4, h - 4, 8, 8);
		if (band > 0) {
			g.setPaint(new GradientPaint(0, 0, new Color(0xc822160f, true), w, 0, new Color(0xa4352518, true)));
			g.fillRoundRect(2, 2, w - 4, band - 2, 7, 7);
			g.setColor(new Color(0x9c7549));
			g.drawLine(3, band, w - 4, band);
			g.setColor(new Color(0x170e08));
			g.drawLine(3, band + 1, w - 4, band + 1);
		}
		g.setPaint(new GradientPaint(0, 0, new Color(0xb98b53), 0, h, new Color(0x62462e)));
		g.drawRoundRect(1, 1, w - 3, h - 3, 10, 10);
		g.setColor(new Color(0x291a0f));
		g.drawRoundRect(2, 2, w - 5, h - 5, 8, 8);
		for (int x : new int[]{4, w - 7}) {
			g.setColor(new Color(0xe1b671));
			g.fillRect(x, 3, 3, 2);
			g.setColor(new Color(0x987045));
			g.fillRect(x, h - 5, 3, 2);
		}
		g.dispose();
	}
}
