package com.feralenterprises.raccoon.ui.r02.paint;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * The game's own interface parts, drawn from RuneLite's SpriteManager by name ({@code sprite-<id>_0-...}, resolved by
 * the skin's native art path like the rail icons): the iron-riveted window frame, the metal-cornered equipment button
 * (and its hovered face) and the stone side-panel background. Panels are assembled from these in-game pieces plus the
 * Raccoon Studio staples in the art pack. Until every sprite of a set has loaded, callers keep their box-style chrome.
 */
public final class SpriteKit {
	private SpriteKit() { }

	static String sprite(int id, String tag) { return "sprite-" + id + "_0-" + tag; }

	/** Stone texture behind the inventory and every side panel. */
	public static final String SIDE_PANEL = sprite(14, "rs2-side-panel-background");
	/** The resizable-mode side panel texture (a shade darker). */
	public static final String SIDE_PANEL_RESIZABLE = sprite(897, "resizeable-mode-side-panel-background");

	/**
	 * A nine-slice frame from game sprites. Missing left/bottom edges are drawn from the right/top edge mirrored (the
	 * client does the same with its flip flags). The fill is a tiled sprite or a flat colour.
	 */
	public static final class Frame {
		final String tl, tr, bl, br, top, right, left, bottom, fillTile;
		final Color fill;
		final int inset;

		Frame(String tl, String tr, String bl, String br, String top, String right, String left, String bottom, String fillTile, Color fill, int inset) {
			this.tl = tl; this.tr = tr; this.bl = bl; this.br = br; this.top = top; this.right = right; this.left = left; this.bottom = bottom;
			this.fillTile = fillTile; this.fill = fill; this.inset = inset;
		}

		/** Every sprite this frame draws (native names; resolved and loaded on first request). */
		public List<String> sprites() {
			List<String> out = new ArrayList<>();
			for (String s : Arrays.asList(tl, tr, bl, br, top, right, left, bottom, fillTile)) if (s != null) out.add(s);
			return Collections.unmodifiableList(out);
		}

		/** True once every sprite is available (requests the missing ones as a side effect). */
		public boolean ready(Function<String, BufferedImage> images) {
			boolean all = true;
			for (String s : sprites()) if (images.apply(s) == null) all = false;
			return all;
		}

		/** Paints the frame over a w x h box at the origin; returns false (painting nothing) until ready. */
		public boolean paint(Graphics2D g, int w, int h, Function<String, BufferedImage> images) { return paint(g, w, h, images, true, true); }

		/** {@code fill}: the face under content; {@code edges}: the frame drawn over content (cards draw it last). */
		public boolean paint(Graphics2D g, int w, int h, Function<String, BufferedImage> images, boolean face, boolean edges) {
			if (w <= 0 || h <= 0 || !ready(images)) return false;
			BufferedImage ctl = images.apply(tl), ctr = images.apply(tr), cbl = images.apply(bl), cbr = images.apply(br);
			BufferedImage et = images.apply(top), er = images.apply(right);
			BufferedImage el = left == null ? null : images.apply(left), eb = bottom == null ? null : images.apply(bottom);
			Graphics2D g2 = (Graphics2D) g.create();
			// Fill under the edges, inset so it never pokes past rounded corners.
			if (!face) { /* edges only */ } else if (fillTile != null) {
				BufferedImage t = images.apply(fillTile);
				g2.clipRect(inset, inset, w - 2 * inset, h - 2 * inset);
				for (int y = 0; y < h; y += t.getHeight()) for (int x = 0; x < w; x += t.getWidth()) g2.drawImage(t, x, y, null);
				g2.setClip(null);
			} else if (fill != null) {
				g2.setColor(fill);
				g2.fillRect(inset, inset, w - 2 * inset, h - 2 * inset);
			}
			if (!edges) { g2.dispose(); return true; }
			int th = et.getHeight(), rw = er.getWidth();
			int bh = eb != null ? eb.getHeight() : th, lw = el != null ? el.getWidth() : rw;
			// Top and bottom edges, tiled between the corners.
			for (int x = ctl.getWidth(); x < w - ctr.getWidth(); x += et.getWidth()) {
				int span = Math.min(et.getWidth(), w - ctr.getWidth() - x);
				g2.drawImage(et, x, 0, x + span, th, 0, 0, span, th, null);
				if (eb != null) g2.drawImage(eb, x, h - bh, x + span, h, 0, 0, span, bh, null);
				else g2.drawImage(et, x, h, x + span, h - th, 0, 0, span, th, null); // mirrored top
			}
			// Left and right edges, tiled between the corners.
			for (int y = ctl.getHeight(); y < h - cbl.getHeight(); y += er.getHeight()) {
				int span = Math.min(er.getHeight(), h - cbl.getHeight() - y);
				g2.drawImage(er, w - rw, y, w, y + span, 0, 0, rw, span, null);
				if (el != null) g2.drawImage(el, 0, y, lw, y + span, 0, 0, lw, span, null);
				else g2.drawImage(er, rw, y, 0, y + span, 0, 0, rw, span, null); // mirrored right
			}
			g2.drawImage(ctl, 0, 0, null);
			g2.drawImage(ctr, w - ctr.getWidth(), 0, null);
			g2.drawImage(cbl, 0, h - cbl.getHeight(), null);
			g2.drawImage(cbr, w - cbr.getWidth(), h - cbr.getHeight(), null);
			g2.dispose();
			return true;
		}

		@Override public int hashCode() { return Objects.hash(tl, top, fillTile); }
	}

	/** The iron-riveted frame of the bank, collection log and other game windows, over the side-panel stone. */
	public static final Frame IRON = new Frame(sprite(310, "iron-rivets-corner-top-left"), sprite(311, "iron-rivets-corner-top-right"),
		sprite(312, "iron-rivets-corner-bottom-left"), sprite(313, "iron-rivets-corner-bottom-right"),
		sprite(314, "iron-rivets-edge-top"), sprite(315, "iron-rivets-edge-right"), null, null, SIDE_PANEL, null, 2);

	/** The metal-cornered button of the equipment tab (Equipment stats, Guide prices, Items kept on death). */
	public static final Frame BUTTON = new Frame(sprite(913, "equipment-button-metal-corner-top-left"), sprite(914, "equipment-button-metal-corner-top-right"),
		sprite(915, "equipment-button-metal-corner-bottom-left"), sprite(916, "equipment-button-metal-corner-bottom-right"),
		sprite(918, "equipment-button-edge-top"), sprite(919, "equipment-button-edge-right"), sprite(917, "equipment-button-edge-left"),
		sprite(920, "equipment-button-edge-bottom"), null, new Color(0x3e3529), 1);

	/** The same button hovered: also the pressed and selected face. */
	public static final Frame BUTTON_LIT = new Frame(sprite(921, "equipment-button-metal-corner-top-left-hovered"), sprite(922, "equipment-button-metal-corner-top-right-hovered"),
		sprite(923, "equipment-button-metal-corner-bottom-left-hovered"), sprite(924, "equipment-button-metal-corner-bottom-right-hovered"),
		sprite(926, "equipment-button-edge-top-hovered"), sprite(927, "equipment-button-edge-right-hovered"), sprite(925, "equipment-button-edge-left-hovered"),
		sprite(928, "equipment-button-edge-bottom-hovered"), null, new Color(0x4a3f31), 1);
}
