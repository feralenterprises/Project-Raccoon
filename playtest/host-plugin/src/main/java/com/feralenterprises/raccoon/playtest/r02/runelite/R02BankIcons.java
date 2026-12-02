package com.feralenterprises.raccoon.playtest.r02.runelite;

import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;
import javax.swing.ImageIcon;
import net.runelite.api.Client;
import net.runelite.api.Point;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/** Burrow's approved bank artwork, drawn over Raccoon's native click targets. */
final class R02BankIcons extends Overlay {
	private static final BufferedImage CHEST = load("bank-approved-normal.png");
	private static final BufferedImage HOVER = load("bank-approved-hover.png");
	private static final BufferedImage PRESSED = load("bank-approved-pressed.png");
	private static final BufferedImage DISABLED = load("bank-approved-disabled.png");
	private static final BufferedImage PRE_POT = load("prepot-raccoon.png");

	private final Client client;
	private final R02BankNative bank;

	R02BankIcons(Client client, R02BankNative bank) {
		this.client = client;
		this.bank = bank;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
	}

	@Override public Dimension render(Graphics2D graphics) {
		Rectangle chest = bank.outfitIconBounds();
		Rectangle prePot = bank.prePotIconBounds();
		java.util.List<R02BankNative.Heading> headings = bank.headings();
		if (chest == null && prePot == null && headings.isEmpty()) return null;
		Graphics2D g = (Graphics2D) graphics.create();
		for (R02BankNative.Heading h : headings) heading(g, h);
		try {
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
			if (chest != null) draw(g, chest, chestImage(chest));
			if (prePot != null) draw(g, prePot, PRE_POT);
		} finally {
			g.dispose();
		}
		return null;
	}

	/**
	 * A section heading like Bank Tags' auto layouts: the label at the left of its empty row, then a thin rule to the
	 * right edge, both clipped to the visible item area (the bank scrolls under it).
	 */
	private static void heading(Graphics2D g0, R02BankNative.Heading h) {
		Graphics2D g = (Graphics2D) g0.create();
		try {
			g.clip(h.clip);
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
			g.setFont(net.runelite.client.ui.FontManager.getRunescapeFont());
			java.awt.FontMetrics fm = g.getFontMetrics();
			int x = h.row.x + 4, base = h.row.y + h.row.height / 2 + fm.getAscent() / 2 - 1;
			g.setColor(java.awt.Color.BLACK);
			g.drawString(h.label, x + 1, base + 1);
			g.setColor(new java.awt.Color(0xd8d2c0));
			g.drawString(h.label, x, base);
			int lineX = x + fm.stringWidth(h.label) + 10, lineY = h.row.y + h.row.height / 2;
			if (lineX < h.row.x + h.row.width) {
				g.setColor(new java.awt.Color(0, 0, 0, 140));
				g.drawLine(lineX, lineY + 1, h.row.x + h.row.width, lineY + 1);
				g.setColor(new java.awt.Color(0x8f8a7c));
				g.drawLine(lineX, lineY, h.row.x + h.row.width, lineY);
			}
		} finally {
			g.dispose();
		}
	}

	private BufferedImage chestImage(Rectangle bounds) {
		if (!bank.outfitEnabled()) return DISABLED;
		Point mouse = client.getMouseCanvasPosition();
		if (mouse == null || !bounds.contains(mouse.getX(), mouse.getY())) return CHEST;
		return client.getMouseCurrentButton() == 1 ? PRESSED : HOVER;
	}

	private static void draw(Graphics2D g, Rectangle box, BufferedImage image) {
		double scale = Math.min((double) box.width / image.getWidth(), (double) box.height / image.getHeight());
		int w = (int) Math.round(image.getWidth() * scale), h = (int) Math.round(image.getHeight() * scale);
		g.drawImage(image, box.x + (box.width - w) / 2, box.y + (box.height - h) / 2, w, h, null);
	}

	private static BufferedImage load(String name) {
		try (InputStream stream = R02BankIcons.class.getResourceAsStream("/bank-controls/" + name)) {
			BufferedImage image = stream == null ? null : ImageIO.read(stream);
			if (image != null) return atHeaderSize(image);
			throw new IllegalStateException("Missing bank icon " + name);
		} catch (IOException e) {
			throw new IllegalStateException("Could not read bank icon " + name, e);
		}
	}

	/** Average the original pixels once at bank-widget resolution before RuneLite stretches the game canvas. */
	private static BufferedImage atHeaderSize(BufferedImage original) {
		double scale = (double) R02BankNative.ICON_WIDTH / Math.max(original.getWidth(), original.getHeight());
		int width = (int) Math.round(original.getWidth() * scale);
		int height = (int) Math.round(original.getHeight() * scale);
		ImageIcon icon = new ImageIcon(original.getScaledInstance(width, height, Image.SCALE_AREA_AVERAGING));
		BufferedImage raster = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = raster.createGraphics();
		try {
			graphics.drawImage(icon.getImage(), 0, 0, null);
		} finally {
			graphics.dispose();
		}
		return raster;
	}
}
